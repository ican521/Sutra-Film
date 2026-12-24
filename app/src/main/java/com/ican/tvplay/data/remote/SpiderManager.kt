package com.ican.tvplay.data.remote

import android.content.Context
import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import com.github.catvod.net.Net
import com.github.catvod.utils.Local
import com.ican.tvplay.ui.web.WebLogin
import dalvik.system.DexClassLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "Spider"

/** homeContent 最长等待：jar 卡死/源站挂掉时不能无限占着实例串行锁，超时后丢弃实例。
 *  好源一般 1s 内返回，10s 足够判死（荐影这类连 socket 都连不上的源不必等 20s） */
private const val HOME_CONTENT_TIMEOUT_MS = 10_000L

/** playerContent 最长等待：照 fongmi `Constant.TIMEOUT_VOD`(30s) —— 网盘 jar 取直链/扫码
 *  可能十几秒，30s 既够慢源也不至于让播放页无限转圈；超时后按解析失败处理并走换线兜底。
 *  与 homeContent 不同：超时不丢弃实例（fongmi 也不丢），保持一致。 */
private const val PLAYER_CONTENT_TIMEOUT_MS = 30_000L

/** detailContent 最长等待：jar 内部 HTTP 没有超时，慢源一次批量详情能卡到一分钟以上，
 *  并把整轮追更检测拖死。超时后丢弃实例（同 homeContent），避免僵尸调用长期占着串行锁。 */
private const val DETAIL_TIMEOUT_MS = 15_000L

/**
 * TVBox Spider（csp_Xxx）加载器：
 * - 下载伪装成 .jpg 的 jar 到私有目录（去除 `;md5;xxx` 后缀，可选 md5 校验）
 * - DexClassLoader 反射加载 `com.github.catvod.spider.Xxx`
 * - 反射调用 Spider 基类的 init/homeContent/categoryContent/detailContent/searchContent/playerContent
 *
 * 参考：D:\fongmi-tv-mycustom\app\src\main\java\com\fongmi\android\tv\api\loader\JarLoader.java
 */
class SpiderManager(private val appContext: Context) {

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectionPool(VodApiClient.sharedPool)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** spider jar 非线程安全：同一实例的全部反射调用必须串行（fongmi 用单线程执行器，这里每实例一把 Mutex） */
    private val spiderLocks = ConcurrentHashMap<Any, Mutex>()

    private fun lockOf(spider: Any): Mutex = spiderLocks.computeIfAbsent(spider) { Mutex() }

    companion object {
        /** 百分号编码用的大写十六进制表 */
        private val HEX = "0123456789ABCDEF".toCharArray()

        // 全局缓存：SpiderManager 可能随 ViewModel 重建，jar/classloader/spider 实例
        // 必须跨实例常驻（fongmi 同款做法），否则每次进搜索页全部站点重新加载 init，极慢
        private val locks = ConcurrentHashMap<String, Any>()

        /** key = md5(jarUrl) → 已加载的 DexClassLoader */
        private val loaders = ConcurrentHashMap<String, DexClassLoader>()

        /** key = md5(jarUrl) → jar 内 com.github.catvod.spider.Proxy.proxy(Map) 静态方法（可选存在） */
        private val proxyMethods = ConcurrentHashMap<String, java.lang.reflect.Method>()

        /** key = md5(jarUrl) → guard jar 的 native loader 是否就绪（非 guard jar 记 true） */
        private val guardReady = ConcurrentHashMap<String, Boolean>()

        /** key = md5(jarUrl)|siteKey → 已初始化的 Spider 实例（反射持有） */
        private val spiders = ConcurrentHashMap<String, Any>()

        /** 配置声明的 VIP 解析平台（fongmi VodConfig.getFlags()），playerContent 第三个参数用 */
        @Volatile
        private var vipFlags: List<String> = emptyList()

        fun setVipFlags(flags: List<String>) {
            vipFlags = flags.toList()
        }

        private var jarDirRef: File? = null
        private var dexOutDirRef: File? = null

        fun jarDir(ctx: Context): File =
            jarDirRef ?: File(ctx.filesDir, "spider_jars").apply { mkdirs() }.also { jarDirRef = it }

        fun dexOutDir(ctx: Context): File =
            dexOutDirRef ?: File(ctx.codeCacheDir, "spider_dex").apply { mkdirs() }.also { dexOutDirRef = it }
    }

    private val jarDir: File by lazy { jarDir(appContext) }
    private val dexOutDir: File by lazy { dexOutDir(appContext) }

    /**
     * 宿主侧 cookie 桥（fongmi JsHost + WebViewCookies 的同款职责）：
     * 全部读写 WebView 的 CookieManager —— 用户扫码登录后的登录态就存在这里，
     * jar 通过注入的 `spider.net` 读到的就是这份 cookie。
     */
    private val netCookies = object : Net.Cookies {
        override fun getCookie(url: String): String = runCatching {
            val cookie = CookieManager.getInstance().getCookie(url) ?: return ""
            // CookieManager 偶尔会吐出带换行的异常值，直接丢掉避免请求头非法
            if (cookie.contains('\r') || cookie.contains('\n')) "" else cookie
        }.getOrDefault("")

        override fun setCookie(url: String, cookie: String): Boolean = runCatching {
            val manager = CookieManager.getInstance()
            manager.setAcceptCookie(true)
            manager.setCookie(url, cookie)
            manager.flush()
            true
        }.getOrDefault(false)
    }

    /**
     * 获取指定站点的 Spider 实例；失败返回 null（上层降级为空态）。
     * @param site 站点配置（需 type=3 且 api=csp_Xxx）
     * @param jarSpec 完整 spider 字段（可能含 `;md5;xxx` 后缀）
     */
    suspend fun getSpider(site: TvBoxSite, jarSpec: String): Any? {
        if (site.type != 3) return null
        // type=3 但 api 不是 csp_Xxx 的是 js/py/node 蜘蛛（fongmi 用 quickjs/chaquopy 加载），
        // 我们只有 jar 加载器：这里明确记一条日志，避免被误当成 JSON 站静默失败
        if (!site.api.startsWith("csp_")) {
            Log.w(TAG, "unsupported spider api (js/py/node): site=${site.key} api=${site.api.take(60)}")
            return null
        }
        if (jarSpec.isBlank()) return null
        val jarUrl = jarSpec.substringBefore(";md5;").trim()
        if (jarUrl.isBlank()) return null
        val spKey = md5(jarUrl) + "|" + site.key
        spiders[spKey]?.let { return it }
        val loaderKey = md5(jarUrl)
        val loader = ensureLoader(jarSpec) ?: return null
        // guard jar 的 native loader 未就绪时实例化 Guard 类会触发 JNI SIGABRT，必须跳过
        if (guardReady[loaderKey] == false) {
            Log.e(TAG, "skip guarded spider ${site.api}: native loader unavailable")
            return null
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                // 同一站点实例化串行化：init 不能并发进 jar（并发 init 会触发 jar 内部崩溃）
                val instanceLock = locks.computeIfAbsent("init|$spKey") { Any() }
                synchronized(instanceLock) {
                    spiders[spKey]?.let { return@synchronized it }
                    val className = "com.github.catvod.spider." + site.api.removePrefix("csp_")
                    Log.d(TAG, "loadSpider class=$className key=${site.key}")
                    val cls = loader.loadClass(className)
                    val instance = cls.getDeclaredConstructor().newInstance()
                    Log.d(TAG, "spider instantiated: $className")
                    // 与 fongmi JarLoader 一致：设置 Spider.siteKey 公共字段
                    runCatching {
                        cls.getField("siteKey").set(instance, site.key)
                    }.onFailure { Log.w(TAG, "set siteKey fail", it) }
                    // 注入 net（cookie 桥接）与 local（站点 KV）：网盘类 jar 扫码登录/转存全靠这两个字段，
                    // 且 jar 通常在 init() 里就读它们，所以必须在 init 之前设好
                    runCatching {
                        cls.getField("net").set(instance, Net(netCookies, site.key))
                        Log.d(TAG, "inject net ok: site=${site.key} api=${site.api}")
                    }.onFailure { Log.w(TAG, "inject net fail", it) }
                    runCatching {
                        cls.getField("local").set(instance, Local(appContext, site.key))
                        Log.d(TAG, "inject local ok: site=${site.key} api=${site.api}")
                    }.onFailure { Log.w(TAG, "inject local fail", it) }
                    val extString = site.extAsString()
                    // 优先 init(Context, String)；失败回退 init(Context)
                    runCatching {
                        cls.getMethod("init", Context::class.java, String::class.java)
                            .invoke(instance, appContext, extString)
                        Log.d(TAG, "spider init(ctx,ext) done: $className")
                    }.onFailure { t1 ->
                        Log.w(TAG, "init(ctx, ext) fail, fallback init(ctx)", t1)
                        runCatching {
                            cls.getMethod("init", Context::class.java).invoke(instance, appContext)
                        }.onFailure { t2 ->
                            Log.e(TAG, "init(ctx) fail", t2)
                        }
                    }
                    spiders[spKey] = instance
                    instance
                }
            }.onFailure { Log.e(TAG, "getSpider fail", it) }.getOrNull()
        }
    }

    /**
     * 并发预下载并加载全部站点 jar（fongmi 式预加载）：导入配置后调用，
     * 之后任意站点的搜索/详情/播放不再有 jar 下载与类加载的首次开销。
     */
    suspend fun prewarmJars(jarSpecs: Collection<String>) {
        val specs = jarSpecs.filter { it.isNotBlank() }.distinct()
        if (specs.isEmpty()) return
        coroutineScope {
            specs.map { spec -> async(Dispatchers.IO) { runCatching { ensureLoader(spec) } } }.awaitAll()
        }
        Log.d(TAG, "prewarmJars done count=${specs.size}")
    }

    /**
     * homeContent(boolean filter) → JSON {class, list, filters}
     *
     * 错误处理完全照抄 fongmi 这一条链（ViewModelTaskRunner.execute → SiteViewModel.handleError）：
     * ① 调用带超时（fongmi Constant.TIMEOUT_VOD），超时就丢弃实例，避免僵尸调用一直占着 jar 的串行锁；
     * ② jar 抛出的任何 Throwable 都不许外抛 —— 记录后返回空串，上层按「空结果」渲染（fongmi post Result.empty()）；
     * ③ 被新任务顶掉（协程取消）的旧调用静默丢弃（fongmi：error instanceof CancellationException 直接 return）。
     * 之前这里在「协程已不活跃」分支里 rethrow 了原异常，等于把 jar 内部的 JSONException
     * 抛到主线程 → FATAL EXCEPTION 闪退。
     */
    suspend fun homeContent(spider: Any, filter: Boolean = true): String = withContext(Dispatchers.IO) {
        try {
            lockOf(spider).withLock {
                withTimeout(HOME_CONTENT_TIMEOUT_MS) {
                    runInterruptible {
                        val result = spider.javaClass.getMethod("homeContent", Boolean::class.javaPrimitiveType)
                            .invoke(spider, filter) as? String ?: ""
                        Log.d(TAG, "homeContent bytes=${result.length} head=${result.take(120)}")
                        result
                    }
                }
            }
        } catch (t: Throwable) {
            when {
                t is TimeoutCancellationException -> {
                    discardSpider(spider)
                    Log.w(TAG, "homeContent timeout(${HOME_CONTENT_TIMEOUT_MS}ms), spider discarded")
                    ""
                }
                t is CancellationException -> {
                    Log.w(TAG, "homeContent superseded by newer request, dropped")
                    ""
                }
                else -> {
                    Log.e(TAG, "homeContent fail: ${spiderErrorText(t)}")
                    ""
                }
            }
        }
    }

    /** 丢弃指定 spider 实例缓存（连同它的串行锁），下次 getSpider 会新建实例，不再被僵尸调用堵住 */
    private fun discardSpider(spider: Any) {
        spiders.entries.removeAll { it.value === spider }
        spiderLocks.remove(spider)
        Log.w(TAG, "spider instance discarded from cache")
    }

    /** 把反射包装层剥掉，日志里直接看到 jar 内部真正的失败原因 */
    private fun spiderErrorText(t: Throwable): String {
        val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
        return "${cause.javaClass.simpleName}: ${cause.message}"
    }

    /** categoryContent(tid, pg, filter, HashMap extend) → JSON {list, page, pagecount, ...} */
    suspend fun categoryContent(
        spider: Any,
        tid: String,
        pg: Int,
        filter: Boolean = true,
        /** 分类筛选项（fongmi Filter.key → 选中值）：空表等于站点默认 */
        extend: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        lockOf(spider).withLock {
            runCatching {
                spider.javaClass.getMethod(
                    "categoryContent",
                    String::class.java,
                    String::class.java,
                    Boolean::class.javaPrimitiveType,
                    HashMap::class.java,
                ).invoke(spider, tid, pg.toString(), filter, HashMap(extend)) as? String ?: ""
            }.onSuccess { res ->
                // 排查「jar 调通了但这页是空的」：记录原始返回体，判断是 jar 返回空还是我们解析丢了
                Log.d(TAG, "categoryContent tid=$tid pg=$pg bytes=${res.length} head=${res.take(240)}")
            }.onFailure {
                // 方法签名不匹配时把 jar 里所有 categoryContent 重载打出来，便于定位真实签名
                val overloads = spider.javaClass.methods
                    .filter { it.name == "categoryContent" }
                    .joinToString(" | ") { m -> m.parameterTypes.joinToString(",") { p -> p.simpleName } }
                Log.e(
                    TAG,
                    "categoryContent fail tid=$tid pg=$pg overloads=[$overloads]: ${spiderErrorText(it)}",
                )
            }
        }.getOrDefault("")
    }

    /** detailContent(List ids) → JSON {list} */
    suspend fun detailContent(spider: Any, ids: List<String>): String = withContext(Dispatchers.IO) {
        // 临时诊断（仅 debug 包）：记录每次调用的来源栈。
        // 背景：网盘 jar 详情失败时会反射取栈顶 Activity 并 finish()，一次点击里详情被调两次就会
        // 连关播放页和首页（直接回桌面），这里用来找出第二处调用方，定位完删除。
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            Log.d("ICAN_DETAIL", "detailContent ids=$ids 调用栈:\n" + Log.getStackTraceString(Throwable()))
        }
        try {
            lockOf(spider).withLock {
                withTimeout(DETAIL_TIMEOUT_MS) {
                    runInterruptible {
                        spider.javaClass.getMethod("detailContent", List::class.java)
                            .invoke(spider, ids) as? String ?: ""
                    }.also { result ->
                        if (com.ican.tvplay.BuildConfig.DEBUG) {
                            Log.d("ICAN_DETAIL", "detailContent result ids=$ids: ${result.take(6000)}")
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            when {
                t is TimeoutCancellationException -> {
                    discardSpider(spider)
                    Log.w(
                        TAG,
                        "detailContent timeout(${DETAIL_TIMEOUT_MS}ms) ids=${ids.size}, spider discarded",
                    )
                    ""
                }
                else -> {
                    Log.e(TAG, "detailContent fail", t)
                    ""
                }
            }
        }
    }

    /**
     * searchContent(key, quick[, page]) → JSON {list}
     * 对齐 fongmi SiteApi.searchContent：第 2 页起调三参 `searchContent(key, quick, pg)`（支持翻页的 spider），
     * spider 没有三参方法时回退两参。
     */
    suspend fun searchContent(spider: Any, key: String, quick: Boolean = true, page: Int = 1): String =
        withContext(Dispatchers.IO) {
            lockOf(spider).withLock {
                runCatching {
                    var result: String? = null
                    if (page > 1) {
                        val threeArg = runCatching {
                            spider.javaClass.getMethod(
                                "searchContent",
                                String::class.java,
                                Boolean::class.javaPrimitiveType,
                                String::class.java,
                            )
                        }.getOrNull()
                        if (threeArg != null) {
                            result = threeArg.invoke(spider, key, quick, page.toString()) as? String
                        }
                    }
                    result ?: (
                        spider.javaClass.getMethod(
                            "searchContent",
                            String::class.java,
                            Boolean::class.javaPrimitiveType,
                        ).invoke(spider, key, quick) as? String ?: ""
                        )
                }
            }.onFailure { Log.e(TAG, "searchContent fail key=$key page=$page", it) }.getOrDefault("")
        }

    /**
     * playerContent(flag, id, List vipFlags) → JSON {url, header, parse, jx}
     *
     * 超时对齐 fongmi：`Constant.TIMEOUT_VOD`(30s) 的 `Task.submit(callable, timeout)`
     * —— 到点让上层拿到超时错误（播放页错误态 + 换线兜底），并用 `cancel(true)` 中断
     * 还卡在 jar 里的线程；这里用 `withTimeout` + `runInterruptible` 实现同一效果。
     * 超时抛 IOException 而不是 CancellationException：CancellationException 会被播放页
     * 当成「请求被新一轮顶掉」直接吞掉，不能变成可重试的错误。
     * 注意：fongmi 超时后不重建 jar 实例，这里也保持一致（不 discardSpider）——若 jar 内部
     * 卡在不可中断的 ReentrantLock 上，换线路仍会排队，需重进播放页/App 才能恢复。
     */
    suspend fun playerContent(spider: Any, flag: String, id: String): String =
        withContext(Dispatchers.IO) {
            // 临时诊断（仅 debug 包）：网盘 jar 在详情/解析失败时会反射 finish 栈顶 Activity，
            // 这里记录每次解析来源栈，定位是哪一次调用把首页关掉的，定位完删除。
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                Log.d("ICAN_SPIDER", "playerContent flag=$flag id=$id 调用栈:\n" + Log.getStackTraceString(Throwable()))
            }
            val self = Thread.currentThread()
            val selfJob = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
            var cancelHandle: kotlinx.coroutines.DisposableHandle? = null
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                Log.d("ICAN_SPIDER", "enter thread=${self.name} interrupted=${self.isInterrupted} active=${selfJob?.isActive}")
                cancelHandle = selfJob?.invokeOnCompletion { cause ->
                    Log.w("ICAN_SPIDER", "job completed/cancelled flag=$flag cause=$cause", Throwable("cancel-origin"))
                }
            }
            try {
                withTimeout(PLAYER_CONTENT_TIMEOUT_MS) {
                    lockOf(spider).withLock {
                        // runInterruptible：协程被取消/超时时打断阻塞在 jar 里的线程
                        runInterruptible(Dispatchers.IO) {
                            val th = Thread.currentThread()
                            if (com.ican.tvplay.BuildConfig.DEBUG) {
                                Log.d("ICAN_SPIDER", "invoke start thread=${th.name} interrupted=${th.isInterrupted} active=${selfJob?.isActive}")
                            }
                            try {
                                spider.javaClass.getMethod(
                                    "playerContent",
                                    String::class.java,
                                    String::class.java,
                                    List::class.java,
                                ).invoke(spider, flag, id, vipFlags) as? String ?: ""
                            } finally {
                                if (com.ican.tvplay.BuildConfig.DEBUG) {
                                    Log.d("ICAN_SPIDER", "invoke end thread=${th.name} interrupted=${th.isInterrupted} active=${selfJob?.isActive}")
                                }
                            }
                        }
                    }
                }
            } catch (t: TimeoutCancellationException) {
                Log.w(TAG, "playerContent timeout(${PLAYER_CONTENT_TIMEOUT_MS}ms) flag=$flag id=${id.take(120)}")
                throw java.io.IOException("playerContent timeout after ${PLAYER_CONTENT_TIMEOUT_MS}ms")
            } catch (t: kotlinx.coroutines.CancellationException) {
                // 被新一轮解析顶掉（换集/换线/下拉刷新）属正常取消，原样上抛给播放页处理
                throw t
            } catch (t: Throwable) {
                Log.e(TAG, "playerContent fail flag=$flag id=$id", t)
                ""
            } finally {
                cancelHandle?.dispose()
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    Log.d("ICAN_SPIDER", "exit thread=${Thread.currentThread().name} interrupted=${Thread.currentThread().isInterrupted} active=${selfJob?.isActive}")
                }
            }
        }

    /**
     * homeVideoContent() → JSON {list}：fongmi SiteApi.homeContent 对 type 3 站源会额外调它
     * （首页 class 由 homeContent 给，推荐卡片常在 homeVideoContent 里，list 非空就覆盖首页列表）。
     */
    suspend fun homeVideoContent(spider: Any): String = withContext(Dispatchers.IO) {
        runCatching {
            spider.javaClass.getMethod("homeVideoContent")
                .invoke(spider) as? String ?: ""
        }.onSuccess { res ->
            Log.d(TAG, "homeVideoContent bytes=${res.length} head=${res.take(160)}")
        }.onFailure {
            // 有的 jar 没实现这个方法，属正常情况
            Log.d(TAG, "homeVideoContent unavailable: ${spiderErrorText(it)}")
        }.getOrDefault("")
    }

    /**
     * action(String) → jar 自定义操作（fongmi SiteApi.action 同款）：
     * 网盘配置类卡片点击时调用，jar 内部弹扫码/输入流程，返回 JSON {msg} 供 Toast。
     * 基类默认返回 null，不支持 action 的 jar 返回空串。
     */
    suspend fun action(spider: Any, action: String): String {
        val body = actionOnce(spider, action)
        val web = parseWeb(body) ?: return body
        // jar 要求先登录网盘（fongmi Result.takeWeb 同款）：拉起扫码页，完成后重试一次
        Log.d(TAG, "action requires web login: action=$action url=${web.url}")
        val ok = WebLogin.await(appContext, web.url, web.title)
        Log.d(TAG, "action web login closed: action=$action completed=$ok")
        return actionOnce(spider, action).ifBlank { body }
    }

    private suspend fun actionOnce(spider: Any, action: String): String =
        withContext(Dispatchers.IO) {
            lockOf(spider).withLock {
                runCatching {
                    spider.javaClass.getMethod("action", String::class.java)
                        .invoke(spider, action) as? String ?: ""
                }.onFailure { Log.e(TAG, "action fail action=$action", it) }
                    .onSuccess { Log.d(TAG, "action return action=$action body=$it") }
                    .getOrDefault("")
            }
        }

    /** jar 下发 `web` 字段（网盘扫码登录）时的站点行为。 */
    private data class SiteWeb(val url: String, val title: String)

    /**
     * 解析 action / playerContent 返回体里的 `web` 字段（fongmi bean/Web：url / mode / cookie）。
     * 我们只用 url（mode 决定是二维码页还是登录页，都是 WebView 加载，不区分）。
     */
    private fun parseWeb(body: String?): SiteWeb? {
        if (body.isNullOrBlank()) return null
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val obj = Json.parseToJsonElement(trimmed).jsonObject
            val element = obj["web"] ?: return null
            val web = if (element is JsonPrimitive) {
                Json.parseToJsonElement(element.content).jsonObject
            } else {
                element.jsonObject
            }
            val url = web["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (url.isBlank()) return null
            val title = obj["msg"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            SiteWeb(url, title)
        }.getOrNull()
    }

    /** 探测并缓存 jar 内 com.github.catvod.spider.Proxy.proxy(Map) 静态方法（fongmi JarLoader.invokeProxy 同款） */
    private fun invokeProxy(loaderKey: String, loader: DexClassLoader) {
        runCatching {
            val clz = loader.loadClass("com.github.catvod.spider.Proxy")
            val method = clz.getMethod("proxy", Map::class.java)
            proxyMethods[loaderKey] = method
            Log.d(TAG, "jar proxy method found: $loaderKey")
        }
    }

    /**
     * 本地代理服务器收到 /proxy 请求时回调：把参数透传给 jar 的 Proxy.proxy(Map)。
     * 优先调用最近加载的 jar（当前播放的站源），失败则遍历其余已加载 jar。
     * 返回 jar 约定的 Array：{状态码(Int), MIME类型(String), InputStream, [可选]响应头Map}。
     */
    fun callProxy(params: Map<String, String>): Array<*>? {
        if (proxyMethods.isEmpty()) return null
        val method = proxyMethods.entries.first().value
        runCatching {
            val result = method.invoke(null, params) as? Array<*>
            if (result != null) return result
        }.onFailure { Log.w(TAG, "jar proxy fail (primary)", it) }
        for (m in proxyMethods.values) {
            if (m === method) continue
            runCatching {
                val result = m.invoke(null, params) as? Array<*>
                if (result != null) return result
            }
        }
        return null
    }

    /**
     * 把 jar 返回的本机代理地址改写为本机 LocalProxyServer 端口。
     * 处理两种情形：
     * 1. jar 未读取 Proxy.getPort() 直接写死 -1 → 用当前启动端口替换
     * 2. jar 写死了自己的代理端口（catvod spider 常见 6677）：多个影视 App 的 jar 抢同一段端口时，
     *    播放器直连会落到对面进程的代理上（那边没有本进程的任务，404 / 挂住）。
     *    统一改到本机端口，由 LocalProxyServer 的 /proxy/ 子路径在本进程内转发给自己 jar。
     */
    private fun fixProxyUrl(url: String): String {
        if (url.isBlank() || !url.startsWith("http://127.0.0.1")) return url
        val port = com.github.catvod.Proxy.getPort()
        if (port <= 0) return url
        if (url.contains("127.0.0.1:-1")) {
            return url.replace("127.0.0.1:-1", "127.0.0.1:$port")
        }
        // 只改代理路径，普通本机地址（比如 jar 返回的其它本机服务）不动
        if (!url.contains("/proxy")) return url
        return url.replace(Regex("^http://127\\.0\\.0\\.1:\\d+"), "http://127.0.0.1:$port")
    }

    /**
     * playerContent 返回体解析的唯一实现（对齐 fongmi `Result` + `SiteApi.loadPlayerContent` + `Source.fetch`）：
     * spider 站、type=4 站、跨站源缓存播放全部共用这一份，不做单站特判。
     * - url：字符串 / 扁平 [名,址] 数组 / {values,position} 对象（UrlAdapter）
     * - playUrl：非空时拼在地址前（fongmi Result.getRealUrl = playUrl + url）
     * - header：站点 header 打底、返回体 header 覆盖（fongmi Result.setHeader(site.getHeader())）
     * - parse/jx/flag：needParse = parse==1 || jx==1 || isUseParse（线路 flag 属于配置 flags 且 playUrl 为空）
     * - format：容器/音频 MIME 提示 → Exo MediaItem.setMimeType（fongmi PlaySpec.getFormat）
     * - subs/artwork/skips/position/msg：与 fongmi Result 同名字段一一对应
     */
    suspend fun parsePlayerContentJson(
        jsonStr: String,
        fallbackUrl: String,
        flag: String,
        siteHeaders: Map<String, String> = emptyMap(),
        qualityPosition: Int = -1,
    ): com.ican.tvplay.data.PlaySource {
        val json = Json { ignoreUnknownKeys = true }
        val obj = json.parseToJsonElement(jsonStr).jsonObject
        // 临时诊断：确认 jar 是否下发 web（网盘扫码登录）字段
        if (obj.containsKey("web")) Log.d(TAG, "playerContent WEB field: ${obj["web"]}")
        // 对齐 fongmi Result.Url：先取全部画质，再按 position/override 选中一条
        val qualities = parsePlayerQualities(obj["url"])
        val pos = (if (qualityPosition >= 0) qualityPosition else parsePlayerPosition(obj["url"]))
            .coerceIn(0, (qualities.size - 1).coerceAtLeast(0))
        val rawUrl = parsePlayerUrl(obj["url"], pos).ifBlank { fallbackUrl }
        // fongmi Result.playUrl：非空时作为前缀拼在地址前（getRealUrl）
        val playUrlPrefix = obj["playUrl"]?.let { el ->
            runCatching { el.jsonPrimitive.content }.getOrNull()
        }?.trim().orEmpty()
        // header：站点 header 打底，返回体里的覆盖（fongmi Result.setHeader(site.getHeader())）
        val headers = mutableMapOf<String, String>()
        headers.putAll(siteHeaders)
        obj["header"]?.let { el -> parseHeaderElement(el, headers) }
        // 站点随播放下发的字幕与封面（fongmi Result.subs / Result.artwork）：
        // 音乐源（如易听）只有音频轨，靠这两样才有「画面 + 歌词」。
        val subs = parseSubs(obj["subs"])
        val artwork = obj["artwork"]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?.trim().orEmpty()
        // 音乐源歌词（对齐 CatTV PlaybackFetch：lyric / lyrics[0] / 名称像歌词的 subs，含 base64 data）
        val lyric = parseLyric(obj)
        // 站点随播放下发的片头/中段/片尾片段（fongmi Result.skips）与续播起点（Result.position）
        val skips = parseSkips(obj["skips"])
        val resumeMs = obj["position"]?.let { el ->
            runCatching { el.jsonPrimitive.longOrNull }.getOrNull()
        } ?: 0L
        val parse = obj["parse"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
        val jx = obj["jx"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
        // fongmi SiteApi.loadPlayerContent：result.flag 为空时用当前线路 flag
        val resultFlag = obj["flag"]?.let { el ->
            runCatching { el.jsonPrimitive.content }.getOrNull()
        }?.trim().orEmpty().ifBlank { flag }
        // 容器/音频格式提示（fongmi Result.format → MediaItem.setMimeType）
        val format = obj["format"]?.let { el ->
            runCatching { el.jsonPrimitive.content }.getOrNull()
        }?.trim().orEmpty()
        // fongmi Result.needParse = parse==1 || jx==1；isUseParse = jx==1 或（playUrl 为空且线路 flag 在配置 flags 里）
        val useParse = jx == 1 ||
            (playUrlPrefix.isEmpty() && resultFlag.isNotEmpty() && vipFlags.contains(resultFlag))
        val needParse = parse == 1 || jx == 1 || useParse
        // 站点提示文案（fongmi Result.msg）：非空说明这次没给出可用地址
        val msg = obj["msg"]?.let { el -> runCatching { el.jsonPrimitive.content }.getOrNull() }
            ?.trim().orEmpty()
        val composedUrl = if (playUrlPrefix.isNotEmpty()) playUrlPrefix + rawUrl else rawUrl
        Log.d(
            TAG,
            "parsePlayerContent rawUrl=$composedUrl format=$format parse=$parse jx=$jx needParse=$needParse " +
                "flag=$resultFlag pos=$pos/${qualities.size} headers=${headers.keys}",
        )
        val fixedUrl = fixProxyUrl(composedUrl)
        if (fixedUrl != composedUrl) Log.d(TAG, "resolvePlayUrl proxy fixed: $fixedUrl")
        val finalUrl = if (needParse) {
            com.ican.tvplay.data.remote.JxParser.resolve(fixedUrl, headers).ifBlank { fixedUrl }
        } else {
            fixedUrl
        }
        // 每个画质条目也要走一遍代理端口修正，播放页切画质时直接用（省一次 jar 解析）
        val fixedQualities = qualities.map { q ->
            val qUrl = if (playUrlPrefix.isNotEmpty()) playUrlPrefix + q.url else q.url
            q.copy(url = fixProxyUrl(qUrl))
        }
        return com.ican.tvplay.data.PlaySource(
            url = percentEncodeUrl(finalUrl.ifBlank { fallbackUrl }),
            headers = headers,
            qualities = fixedQualities,
            qualityPosition = pos,
            subs = subs,
            artwork = artwork,
            lyric = lyric,
            skips = skips,
            resumeMs = resumeMs,
            msg = msg,
            needParse = needParse,
            format = format,
        )
    }

    /** 完整播放地址解析：spider 走 playerContent + 可选 jx/parse 二次解析，HTTP 站直接返回原 URL。
     * 供播放页延迟解析使用（某些网盘 jar 在 playerContent 时触发扫码弹窗，须在进入播放页后调用）。
     * @param qualityPosition 指定画质下标（播放页切画质时传入，fongmi SiteApi.playerContent 的 qualityPosition）；
     *   <0 表示按返回体里自带的 position
     */
    suspend fun resolvePlayUrl(
        site: TvBoxSite,
        jarSpec: String,
        playUrl: String,
        flag: String,
        qualityPosition: Int = -1,
        allowWeb: Boolean = true,
    ): com.ican.tvplay.data.PlaySource = withContext(Dispatchers.IO) {
        // fongmi Source.fetch：处理特殊协议（video://、push://等）
        val fixedPlayUrl = fixSpecialProtocol(playUrl)
        if (!site.isSpider()) return@withContext com.ican.tvplay.data.PlaySource(fixedPlayUrl)
        val spider = getSpider(site, jarSpec)
            ?: return@withContext com.ican.tvplay.data.PlaySource(fixedPlayUrl)
        Log.d(TAG, "playerContent in site=${site.key} flag=$flag id=${fixedPlayUrl.take(160)}")
        val jsonStr = playerContent(spider, flag.ifBlank { site.key }, fixedPlayUrl)
        // 排查内存：网盘类 jar 的 playerContent 会拉整份文件清单，单次响应可能极大，
        // 记录响应体积与当前堆占用，便于定位 OOM 是「单次解析太大」还是「多次解析累积」
        runCatching {
            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024
            Log.d(TAG, "playerContent size=${jsonStr.length} heapUsed=${usedMb}MB site=${site.key} body=${jsonStr.take(200)}")
        }
        // 对齐 fongmi SiteApi.loadPlayerContent：jar 返回空就是空，不把 id 串冒充播放地址。
        // 空 body 直接判「无源」，交给播放页的换线/换源兜底（VodFallbackPolicy），
        // 否则这里返回原 id（形如 {"pg":"1","sToken":...}）会让播放器必然加载失败。
        if (jsonStr.isBlank()) {
            Log.w(TAG, "playerContent empty body, treat as no source site=${site.key}")
            throw PlayUrlUnavailableException("", site.key)
        }
        // jar 要求先登录网盘（fongmi Result.takeWeb）：拉起扫码页，登录完成后重试一次解析
        if (allowWeb) {
            parseWeb(jsonStr)?.let { web ->
                Log.d(TAG, "playerContent requires web login: site=${site.key} url=${web.url}")
                val ok = WebLogin.await(appContext, web.url, web.title)
                Log.d(TAG, "playerContent web login closed: site=${site.key} completed=$ok")
                return@withContext resolvePlayUrl(site, jarSpec, playUrl, flag, qualityPosition, allowWeb = false)
            }
        }
        val source = runCatching {
            parsePlayerContentJson(
                jsonStr = jsonStr,
                fallbackUrl = fixedPlayUrl,
                flag = flag,
                siteHeaders = site.headerMap(),
                qualityPosition = qualityPosition,
            )
        }.onFailure { Log.e(TAG, "playerContent json parse fail site=${site.key}", it) }.getOrNull()
        if (source == null) {
            // 解析不出 JSON（或 job 抛错）同样按「无源」处理，对齐 fongmi Result.fromJson 抛异常 → onError
            Log.w(TAG, "playerContent parse fail, treat as no source site=${site.key}")
            throw PlayUrlUnavailableException("", site.key)
        }
        // 网盘分享描述（形如 {"pg":"1","sToken":...}）不是可播放地址：
        // jar 返回它说明「没解析出真实直链」，把它交给播放器只会得到一个必然失败的加载。
        // 直接判失败，交给上层的换线路兜底逻辑处理。
        if (source.url.isBlank() || source.url.startsWith("{")) {
            Log.w(TAG, "resolvePlayUrl invalid url: ${source.url.take(120)} msg=${source.msg.take(80)}")
            // 站点给了原因就带上（fongmi Result.msg，如「夸克盘容量不足」「请扫码登录」）：
            // 播放页优先显示这句话，用户才知道该去清网盘 / 扫码，而不是干看转圈
            throw PlayUrlUnavailableException(source.msg, site.key)
        }
        // jar 内置代理预检：部分 jar 返回指向其内置服务器的本机 URL（如 127.0.0.1:6677），但该服务器
        // 未必真的起来了。提前抛错走线路兜底换下一条，与 fongmi 表现一致
        if (!awaitLocalProxyAlive(source.url)) {
            Log.w(TAG, "resolvePlayUrl local proxy dead: ${source.url.take(80)}")
            throw java.io.IOException("local proxy not alive")
        }
        source
    }

    /**
     * 解析 jar 返回的 subs（对齐 fongmi Result.subs / bean.Sub）：
     * 1. 对象数组：[{"url":"...","name":"歌词","lang":"zh","format":"application/x-subrip"}]
     * 2. 字符串数组：["https://.../a.ass"]
     * 3. 单个字符串："https://.../a.srt"
     * 缺 name 时按序号补，保证字幕轨有可读标签。
     */
    private fun parseLyric(obj: JsonObject): String {
        fun asNonBlankString(el: JsonElement?): String? {
            if (el == null) return null
            return runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }
        // 0) lyrics 数组/对象（对齐 CatTV PlaybackFetch：存在 lyrics 时优先取第一条，覆盖顶层 lyric）
        fun fromLyricItem(item: JsonElement): String? {
            asNonBlankString(item)?.let { return it }
            if (item is JsonObject) {
                val url = asNonBlankString(item["url"]).orEmpty()
                val data = asNonBlankString(item["data"])
                if (!data.isNullOrEmpty() && (url.isEmpty() || isLocalProxyUrl(url))) {
                    return dataToLyricUri(data)
                }
                if (url.isNotEmpty()) return url
                data?.let { return dataToLyricUri(it) }
                asNonBlankString(item["lyric"])?.let { return it }
            }
            return null
        }
        val lyricsEl = obj["lyrics"]
        if (lyricsEl is JsonArray) {
            lyricsEl.forEach { item -> fromLyricItem(item)?.let { return it } }
        } else if (lyricsEl != null) {
            fromLyricItem(lyricsEl)?.let { return it }
        }
        // 1) 顶层 lyric / lrc 字符串
        listOf("lyric", "lrc").forEach { key ->
            asNonBlankString(obj[key])?.let { return it }
        }
        // 3) subs 里名字/格式像歌词的条目（歌词/LRC/lyric/ktv），支持 data base64
        fun isLyricSub(name: String?, url: String?, format: String?): Boolean {
            val joined = listOfNotNull(name, url, format).joinToString(" ").lowercase()
            return listOf("歌词", "lyric", "lrc", "ktv").any { joined.contains(it) }
        }
        fun fromSub(o: JsonObject): String? {
            val url = asNonBlankString(o["url"]).orEmpty()
            val name = asNonBlankString(o["name"])
            val format = asNonBlankString(o["format"])
            if (!isLyricSub(name, url.ifEmpty { null }, format)) return null
            val data = asNonBlankString(o["data"])
            if (!data.isNullOrEmpty() && (url.isEmpty() || isLocalProxyUrl(url))) {
                return dataToLyricUri(data)
            }
            if (url.isNotEmpty()) return url
            return data?.let { dataToLyricUri(it) }
        }
        val subsEl = obj["subs"]
        if (subsEl is JsonArray) {
            subsEl.forEach { item ->
                if (item is JsonObject) fromSub(item)?.let { return it }
                if (item is JsonPrimitive) {
                    val s = item.contentOrNull?.trim().orEmpty()
                    if (s.isNotEmpty() && isLyricSub(null, s, null)) return s
                }
            }
        } else if (subsEl is JsonObject) {
            fromSub(subsEl)?.let { return it }
        }
        return ""
    }

    private fun isLocalProxyUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("127.0.0.1") || lower.contains("localhost") || lower.contains("0.0.0.0")
    }

    private fun dataToLyricUri(data: String): String {
        if (data.startsWith("data:")) return data
        val cleaned = data.trim()
        // 形如 "base64,xxxx" 的兼容写法
        if (cleaned.startsWith("base64,")) return "data:text/plain;base64," + cleaned.substring(7)
        // 对齐 CatTV PlaybackFetch.getSubtitleUrl：data 字段是歌词原文（UTF-8），
        // 需要先按 UTF-8 做 Base64 编码，不能把原文直接当 Base64 塞进 data URI。
        val rawBase64 = cleaned.matches(Regex("^[A-Za-z0-9+/]{200,}={0,2}$"))
        val encoded = if (rawBase64) {
            cleaned
        } else {
            Base64.encodeToString(cleaned.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
        return "data:text/plain;base64,$encoded"
    }

    private fun parseSubs(el: JsonElement?): List<com.ican.tvplay.player.core.SubItem> {
        if (el == null) return emptyList()
        val out = mutableListOf<com.ican.tvplay.player.core.SubItem>()
        fun addFromObject(o: JsonObject) {
            val url = runCatching { o["url"]?.jsonPrimitive?.contentOrNull }.getOrNull()?.trim().orEmpty()
            if (url.isEmpty()) return
            val name = runCatching { o["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()?.trim()
            val lang = runCatching { o["lang"]?.jsonPrimitive?.contentOrNull }.getOrNull()?.trim()
            val format = runCatching { o["format"]?.jsonPrimitive?.contentOrNull }.getOrNull()?.trim()
            out += com.ican.tvplay.player.core.SubItem(
                name = name?.takeIf { it.isNotEmpty() } ?: "字幕${out.size + 1}",
                url = url,
                mimeType = format?.takeIf { it.isNotEmpty() },
                lang = lang?.takeIf { it.isNotEmpty() },
            )
        }
        fun addFromString(s: String) {
            val url = s.trim()
            if (url.isEmpty()) return
            out += com.ican.tvplay.player.core.SubItem(name = "字幕${out.size + 1}", url = url)
        }
        when (el) {
            is JsonArray -> el.forEach { item ->
                when (item) {
                    is JsonObject -> addFromObject(item)
                    is JsonPrimitive -> item.contentOrNull?.let { addFromString(it) }
                    else -> Unit
                }
            }
            is JsonObject -> addFromObject(el)
            is JsonPrimitive -> el.contentOrNull?.let { addFromString(it) }
            else -> Unit
        }
        return out
    }

    /**
     * 解析 jar 返回的 skips（对齐 fongmi bean/SkipSegment）：
     * [{"type":"opening","start":0,"end":90000},{"type":"middle","start":600000,"end":660000},{"type":"ending","start":2400000}]
     * 单位毫秒；end 缺省只对 ending 有意义（表示一直到片尾）。类型不认识或区间非法的条目直接丢弃。
     */
    private fun parseSkips(el: JsonElement?): List<com.ican.tvplay.data.model.SkipSegment> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            val type = runCatching { o["type"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                ?.trim().orEmpty()
            if (type.isEmpty()) return@mapNotNull null
            val start = runCatching { o["start"]?.jsonPrimitive?.longOrNull }.getOrNull()
                ?: return@mapNotNull null
            val end = runCatching { o["end"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: -1L
            com.ican.tvplay.data.model.SkipSegment(type = type, startMs = start, endMs = end)
                .takeIf { it.isValid() }
        }
    }

    /**
     * 解析 jar 返回的 header 字段。三种形态都要吃下：
     * 1. JSON 对象：{"User-Agent":"..."}
     * 2. JSON 字符串（网盘类 jar 最常见）："{\"cookie\":\"__puus=...\",\"Referer\":\"https://pan.quark.cn/\"}"
     *    —— 夸克等网盘直链必须带这里的 cookie/UA/Referer 才能过 CDN 鉴权，漏解析就等于裸请求（412）。
     * 3. 纯文本多行："k: v" 或 "k=v"
     */
    private fun parseHeaderElement(el: kotlinx.serialization.json.JsonElement, out: MutableMap<String, String>) {
        if (el is kotlinx.serialization.json.JsonObject) {
            el.entries.forEach { (k, v) -> out[k] = v.jsonPrimitive.content }
            return
        }
        val text = runCatching { el.jsonPrimitive.content }.getOrNull()?.trim().orEmpty()
        if (text.isEmpty()) return
        val inner = runCatching { Json.parseToJsonElement(text) }.getOrNull()
        if (inner is kotlinx.serialization.json.JsonObject) {
            inner.entries.forEach { (k, v) -> out[k] = v.jsonPrimitive.content }
            return
        }
        text.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val i = line.indexOfFirst { it == ':' || it == '=' }
            if (i > 0) out[line.substring(0, i).trim()] = line.substring(i + 1).trim()
        }
    }

    /**
     * mpv 走 libcurl，「URL 里带空格或中文」会被直接判为格式非法并瞬间失败
     * （日志表现为 Opening 与 Failed to open 同一毫秒），而网盘类 jar 返回的路径常带中文片名与空格。
     * 只对非 ASCII 和空格做百分号编码，其余 ASCII 原样保留（已编码的 %xx 不受影响）。
     */
    private fun percentEncodeUrl(url: String): String {
        if (url.none { it == ' ' || it.code > 127 }) return url
        val sb = StringBuilder(url.length + 32)
        for (ch in url) {
            if (ch.code in 33..126) {
                sb.append(ch)
            } else {
                ch.toString().toByteArray(Charsets.UTF_8).forEach { b ->
                    sb.append('%').append(HEX[(b.toInt() shr 4) and 0x0F]).append(HEX[b.toInt() and 0x0F])
                }
            }
        }
        return sb.toString()
    }

    /**
     * 本机代理 URL 活性预检：非本机地址直接放行；本机地址做 TCP 连接测试，
     * 连不上时按「服务器可能慢启动」重试 3 次（每次间隔 400ms），全部失败判死。
     * 改写后的地址指向自己的 LocalProxyServer（常驻，连接恒通），这时真正要确认的是
     * 本进程 jar 代理端是否就绪 —— 没就绪就让上层走换线路，与旧行为一致。
     */
    private suspend fun awaitLocalProxyAlive(url: String): Boolean {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return true
        val host = uri.host ?: return true
        if (host != "127.0.0.1" && host != "localhost") return true
        val port = uri.port
        if (port <= 0) return true
        if (port == LocalProxyServer.localPort() && url.contains("/proxy/")) {
            return LocalProxyServer.jarProxyReady()
        }
        repeat(3) { attempt ->
            val ok = runCatching {
                java.net.Socket().use { s ->
                    s.connect(java.net.InetSocketAddress(host, port), 800)
                }
                true
            }.getOrDefault(false)
            if (ok) return true
            if (attempt < 2) kotlinx.coroutines.delay(400)
        }
        return false
    }
    /** fongmi Source.fetch：处理特殊协议（video:// 去前缀，其他协议暂时直接返回） */
    private fun fixSpecialProtocol(url: String): String {
        return when {
            url.startsWith("video://") -> url.substring(8)
            url.startsWith("push://") -> url.substring(7)
            else -> url
        }
    }

    // ---- 内部：jar 下载 / 校验 / 加载 ----

    private suspend fun ensureLoader(jarSpec: String): DexClassLoader? = withContext(Dispatchers.IO) {
        runCatching {
            val jarUrl = jarSpec.substringBefore(";md5;").trim()
            val expectedMd5 = jarSpec.substringAfter(";md5;", "").trim().lowercase()
            val loaderKey = md5(jarUrl)
            loaders[loaderKey]?.let { return@withContext it }

            val lock = locks.computeIfAbsent(loaderKey) { Any() }
            synchronized(lock) {
                loaders[loaderKey]?.let { return@synchronized it }
                val jarFile = File(jarDir, "$loaderKey.jar")

                val cacheValid = jarFile.exists() &&
                    (expectedMd5.isEmpty() || md5(jarFile).equals(expectedMd5, ignoreCase = true))
                if (!cacheValid) {
                    Log.d(TAG, "download jar url=$jarUrl expectMd5=$expectedMd5")
                    runCatching { download(jarUrl, jarFile) }
                        .onFailure {
                            Log.e(TAG, "download jar fail", it)
                            jarFile.delete()
                            return@synchronized null
                        }
                    if (expectedMd5.isNotEmpty()) {
                        val actual = md5(jarFile)
                        if (!actual.equals(expectedMd5, ignoreCase = true)) {
                            Log.e(TAG, "jar md5 mismatch expect=$expectedMd5 actual=$actual")
                            jarFile.delete()
                            return@synchronized null
                        }
                    }
                } else {
                    Log.d(TAG, "use cached jar ${jarFile.absolutePath}")
                }

                // Android 14+ (API 34) 要求动态加载的 jar/apk 为只读
                jarFile.setReadOnly()

                val loader = DexClassLoader(
                    jarFile.absolutePath,
                    dexOutDir.absolutePath,
                    dexOutDir.absolutePath,
                    appContext.classLoader,
                )
                // 与 fongmi JarLoader 一致：加载后立即调用 com.github.catvod.spider.Init.init(Context)
                // （饭太硬等 guard jar 需要借此初始化 native loader；普通 jar 无该类则忽略）
                invokeInit(loader)
                invokeProxy(loaderKey, loader)
                guardReady[loaderKey] = checkGuardReady(loader, loaderKey)
                loaders[loaderKey] = loader
                Log.d(TAG, "jar loaded: ${jarFile.absolutePath}")
                loader
            }
        }.onFailure { Log.e(TAG, "ensureLoader fail", it) }.getOrNull()
    }

    /** 调用 jar 内 com.github.catvod.spider.Init.init(Context)（静态方法，可选存在） */
    private fun invokeInit(loader: DexClassLoader) {
        // 宿主全局 Context：jar 若直接用 com.github.catvod.Runtime.context() 也能拿到
        runCatching { com.github.catvod.Runtime.init(appContext) }
            .onFailure { Log.w(TAG, "Runtime.init fail: ${it.message}") }
        // guard jar（饭太硬系）Init.init 会只读打开宿主 App 的 databases/tv 数据库
        // （fongmi/TVBox 宿主的 Room 库名即 tv）；宿主无此文件时 jar 内部错误分支会
        // post 一个携带 null Throwable 的 Runnable 到主线程导致闪退，这里对齐 fongmi 宿主环境
        runCatching {
            appContext.openOrCreateDatabase("tv", Context.MODE_PRIVATE, null).close()
        }.onFailure { Log.w(TAG, "ensure host tv database fail: ${it.message}") }
        runCatching {
            val clz = loader.loadClass("com.github.catvod.spider.Init")
            clz.getMethod("init", Context::class.java).invoke(null, appContext)
            Log.d(TAG, "Init.init done")
            if (com.ican.tvplay.BuildConfig.DEBUG) runCatching { dumpInnerDex(clz) }
                .onFailure { Log.w(TAG, "dumpInnerDex fail: ${it.message}") }
        }.onFailure { Log.w(TAG, "Init.init fail (plain jar?) : ${it.javaClass.simpleName}") }
    }

    /** DEBUG 临时：反射 Init.loader() 把 guard jar 内存解密 dex 落到外部目录，便于反编译排查 */
    private fun dumpInnerDex(initCls: Class<*>) {
        val inner = runCatching { initCls.getMethod("loader").invoke(null) }.getOrNull() ?: return
        Log.d(TAG, "inner loader=${inner.javaClass.name}")
        var k: Class<*>? = inner.javaClass
        val outDir = java.io.File(appContext.getExternalFilesDir(null), "spider_dump").apply { mkdirs() }
        while (k != null) {
            for (f in k.declaredFields) {
                f.isAccessible = true
                val v = runCatching { f.get(inner) }.getOrNull()
                Log.d(TAG, "loader field ${k.name}.${f.name} = ${v?.javaClass?.name ?: "null"}")
                if (v != null && v.javaClass.name.contains("DexPathList")) {
                    val ef = v.javaClass.getDeclaredField("dexElements").apply { isAccessible = true }
                    val arr = ef.get(v) as? Array<*> ?: continue
                    arr.forEachIndexed { idx, e ->
                        if (e == null) return@forEachIndexed
                        for (fe in e.javaClass.declaredFields) {
                            fe.isAccessible = true
                            val fv = runCatching { fe.get(e) }.getOrNull()
                            Log.d(TAG, "  element[$idx].${fe.name} = ${fv?.javaClass?.name ?: "null"}")
                            if (fv is java.io.File) {
                                Log.d(TAG, "  element[$idx] file=${fv.absolutePath} exists=${fv.exists()} len=${fv.length()}")
                                runCatching {
                                    val dst = java.io.File(outDir, "inner_$idx.dex")
                                    fv.inputStream().use { inp -> dst.outputStream().use { out -> inp.copyTo(out) } }
                                    Log.d(TAG, "dumped ${dst.absolutePath} len=${dst.length()}")
                                }.onFailure { Log.w(TAG, "dump element fail: ${it.message}") }
                            }
                            if (fv != null && fv.javaClass.name.contains("DexFile")) {
                                for (ff in fv.javaClass.declaredFields) {
                                    ff.isAccessible = true
                                    val ffv = runCatching { ff.get(fv) }.getOrNull()
                                    if (ffv != null && (ffv is String || ffv is java.io.File)) Log.d(TAG, "    dexfile.${ff.name} = $ffv")
                                }
                            }
                        }
                    }
                }
            }
            k = k.superclass
        }
    }

    /**
     * guard jar 就绪检测：jar 内含 com.github.catvod.spider.Init 时（饭太硬系加壳 jar），
     * 其 native getLoader 必须返回非空 DexClassLoader，否则实例化 Guard 类会 JNI 崩溃。
     * 返回 true = 可安全实例化（含非 guard jar）。
     */
    private fun checkGuardReady(loader: DexClassLoader, loaderKey: String): Boolean {
        val initCls = runCatching { loader.loadClass("com.github.catvod.spider.Init") }.getOrNull()
        if (initCls == null) {
            Log.d(TAG, "plain jar (no Init), safe to instantiate")
            return true
        }
        repeat(3) { attempt ->
            val nativeLoader = runCatching { initCls.getMethod("loader").invoke(null) }.getOrNull()
            if (nativeLoader != null) {
                Log.d(TAG, "guard native loader ready (attempt ${attempt + 1}): $nativeLoader")
                return true
            }
            Log.w(TAG, "guard native loader null, retry Init.init (attempt ${attempt + 1})")
            runCatching { initCls.getMethod("init", Context::class.java).invoke(null, appContext) }
            Thread.sleep(300)
        }
        Log.e(TAG, "guard native loader NOT ready for jar $loaderKey (native getLoader 失败，疑似签名/系统版本不兼容)，跳过该 jar 的 Guard 类实例化")
        return false
    }

    private fun download(url: String, dest: File) {
        val req = Request.Builder()
            .url(url)
            // 与 fongmi 默认 UA 一致（okhttp 默认）；某些站点对浏览器 UA 返回伪装 HTML
            .header("User-Agent", "okhttp/4.12.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} $url")
            val body = resp.body ?: throw IllegalStateException("empty body $url")
            dest.outputStream().use { out -> body.byteStream().copyTo(out) }
        }
    }

    private fun md5(input: String): String =
        MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun md5(file: File): String =
        MessageDigest.getInstance("MD5")
            .digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
}
