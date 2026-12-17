package com.ican.tvplay.data.remote

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 一条内置播放线路。
 *
 * 来源是熊猫项目的「默认线路」清单 `resources/play-sources.json`：
 * 每一行就是一个苹果 CMS 采集站（纯 HTTP JSON 接口，不带 jar），
 * 豆瓣内置站源的卡片点击后就用这些线路并行按片名找片、拿选集。
 */
@Serializable
data class PandaRoute(
    val key: String = "",
    val name: String = "",
    val api: String = "",
    val enabled: Boolean = true,
    /** 越小越靠前（熊猫里数值越大越优先，这里排序时取反使用） */
    val priority: Int = 0,
)

@Serializable
private data class PandaRouteFile(
    val version: Int = 0,
    val sources: List<PandaRoute> = emptyList(),
)

/**
 * 内置线路清单：自带一份兜底 + 跟熊猫同一份远程清单（jsdelivr）滚动更新。
 *
 * 规则：
 * - 启动后 [refresh] 拉一次远程 `play-sources.json`，24 小时内不重复拉；
 * - 拉取/解析成功才覆盖，失败静默沿用现有清单（首次安装失败就用 [BUILTIN]）；
 * - 只采纳 `enabled=true` 且 api 为 http(s) 的条目；
 * - 站点 key 统一加前缀 [PREFIX]（`panda_<key>`），避免与用户配置里的站点 key 撞车。
 */
object PandaRoutes {

    private const val TAG = "PandaRoutes"
    const val PREFIX = "panda_"
    private const val PREFS = "panda_routes"
    private const val KEY_JSON = "routes_json"
    private const val KEY_TS = "routes_ts"
    private const val TTL_MS = 24 * 60 * 60 * 1000L

    /** 熊猫 play-sources.json（version 7 / 2026-12-02）里 enabled=true 的 9 条，作兜底 */
    val BUILTIN: List<PandaRoute> = listOf(
        PandaRoute("lzi", "量子资源", "https://cj.lzcaiji.com/api.php/provide/vod/", true, 95),
        PandaRoute("modu", "魔都资源", "https://www.mdzyapi.com/api.php/provide/vod/", true, 92),
        PandaRoute("ffzy", "非凡资源", "https://api.ffzyapi.com/api.php/provide/vod/", true, 90),
        PandaRoute("ukzy", "U酷资源", "https://api.ukuapi88.com/api.php/provide/vod/", true, 88),
        PandaRoute("hongniu", "红牛资源", "https://www.hongniuzy2.com/api.php/provide/vod/", true, 85),
        PandaRoute("ikun", "爱坤资源", "https://ikunzyapi.com/api.php/provide/vod/", true, 82),
        PandaRoute("guangsu", "光速资源", "https://api.guangsuapi.com/api.php/provide/vod/", true, 78),
        PandaRoute("wujin", "无尽资源", "https://api.wujinapi.com/api.php/provide/vod/", true, 74),
        PandaRoute("360zy", "360资源", "https://360zy.com/api.php/provide/vod/", true, 60),
    )

    /** 与熊猫 `src/shared/source-rules.ts` 的 SOURCE_RULES_URL 同一份清单 */
    private const val REFRESH_URL =
        "https://cdn.jsdelivr.net/gh/7788dev/PandaTv@master/resources/play-sources.json"

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; 26048RP6AC) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client by lazy {
        okhttp3.OkHttpClient.Builder()
            .dns(FallbackDns)
            .connectionPool(VodApiClient.sharedPool)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private var prefs: android.content.SharedPreferences? = null

    /** 当前生效的线路（按 priority 从高到低），未初始化时给内置兜底 */
    @Volatile
    private var routes: List<PandaRoute> = BUILTIN

    /** 幂等初始化：读本地缓存，只做一次 */
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val cached = runCatching {
            p.getString(KEY_JSON, null)?.let { json.decodeFromString<PandaRouteFile>(it) }
        }.getOrNull()
        cached?.let { file ->
            val usable = usable(file.sources)
            if (usable.isNotEmpty()) routes = usable
        }
        Log.d(TAG, "init routes=${routes.joinToString { it.key }}")
    }

    /** 当前线路列表（已过滤 + 按优先级排序） */
    fun routes(): List<PandaRoute> = routes

    /** 当前线路对应的 TvBoxSite（type=1 纯 HTTP 采集站，搜索/详情/播放都走现有 HTTP 分支） */
    fun sites(): List<TvBoxSite> = routes.map { it.toSite() }

    fun siteOf(siteKey: String): TvBoxSite? {
        if (!isRouteKey(siteKey)) return null
        val key = siteKey.removePrefix(PREFIX)
        return routes.firstOrNull { it.key == key }?.toSite()
    }

    fun isRouteKey(siteKey: String): Boolean = siteKey.startsWith(PREFIX)

    /** 线路在播放页「线路」chip 上的显示名：去掉「资源/影视」后缀，2~3 个字 */
    fun shortName(name: String): String = name
        .removeSuffix("资源")
        .removeSuffix("影视")
        .removeSuffix("影院")
        .ifBlank { name }

    /**
     * 跟熊猫一样从远程拉最新清单（24 小时内只拉一次）。失败静默，不影响已有线路。
     */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        val p = prefs ?: return@withContext
        val now = System.currentTimeMillis()
        val last = p.getLong(KEY_TS, 0L)
        if (!force && now - last < TTL_MS) return@withContext
        runCatching {
            val request = Request.Builder()
                .url(REFRESH_URL)
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "refresh http ${response.code}")
                    return@use
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use
                val file = json.decodeFromString<PandaRouteFile>(body)
                val usable = usable(file.sources)
                if (usable.isEmpty()) {
                    Log.w(TAG, "refresh parsed 0 usable routes, keep ${routes.size}")
                    return@use
                }
                routes = usable
                p.edit()
                    .putString(KEY_JSON, json.encodeToString(PandaRouteFile.serializer(), file))
                    .putLong(KEY_TS, now)
                    .apply()
                Log.d(TAG, "refresh ok v=${file.version} routes=${usable.joinToString { it.key }}")
            }
        }.onFailure { Log.w(TAG, "refresh fail: ${it.message}") }
    }

    private fun usable(list: List<PandaRoute>): List<PandaRoute> = list
        .filter { it.enabled && it.key.isNotBlank() && it.api.startsWith("http") }
        // 熊猫里 priority 越大越优先
        .sortedByDescending { it.priority }
        .distinctBy { it.key }

    private fun PandaRoute.toSite(): TvBoxSite = TvBoxSite(
        key = PREFIX + key,
        name = name,
        api = api,
        type = 1,
        jar = "",
        searchable = 1,
        changeable = 0,
    )
}
