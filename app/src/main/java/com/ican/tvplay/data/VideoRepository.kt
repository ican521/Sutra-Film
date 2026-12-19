package com.ican.tvplay.data

import android.content.Context
import android.util.Log
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.model.VideoCategory
import com.ican.tvplay.data.model.VideoFilter
import com.ican.tvplay.data.model.VideoFilterValue
import com.ican.tvplay.data.remote.DoubanChannelSource
import com.ican.tvplay.data.remote.DoubanChannels
import com.ican.tvplay.data.remote.DoubanHomeDisk
import com.ican.tvplay.data.remote.DOUBAN_HOME_DISK_TTL_MS
import com.ican.tvplay.data.remote.FeedItem
import com.ican.tvplay.data.remote.FeedShelf
import com.ican.tvplay.data.remote.HeroItem
import com.ican.tvplay.data.remote.JxParser
import com.ican.tvplay.data.remote.LoadedSite
import com.ican.tvplay.data.remote.RankBoard
import com.ican.tvplay.data.remote.SpiderManager
import com.ican.tvplay.data.remote.TvBoxConfig
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodApiClient
import com.ican.tvplay.data.remote.VodClass
import com.ican.tvplay.data.remote.VodItem
import com.ican.tvplay.data.remote.VodStyle
import com.ican.tvplay.data.remote.parsePlayerUrl
import com.ican.tvplay.data.remote.parseStyle
import com.ican.tvplay.data.remote.styleOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val REPO_TAG = "VodApi"

/**
 * 首页「推荐」虚拟分类 id（对标 OK猫 的 my0「主页」）：
 * 卡片来自 homeContent 自带 list，不额外发 categoryContent，
 * 所以切源时「分类 + 首屏卡片」在同一个请求里一起到，不用再等一次分类请求。
 */
const val HOME_REC_CATEGORY_ID = "my0"

/**
 * 首页「内置首页」虚拟分类 id：内容是我们自己的豆瓣片单（hero + 三榜 + 五块片单），
 * **不依赖任何站源**，永远是第一个 Tab（设置里可关闭）。
 * 注意与 [HOME_REC_CATEGORY_ID] 区分：后者是站源 homeContent 自带的推荐位，归站源所有。
 */
const val HOME_BUILTIN_CATEGORY_ID = "builtin_home"

/**
 * 内置「豆瓣（内置）」站源的 key：站源选择列表置顶固定项，
 * 选中后不发配置请求，分类固定为豆瓣五频道（动漫/电影/剧集/综艺/纪录片，顺序取个性化设置）。
 */
const val BUILTIN_DOUBAN_SITE_KEY = "builtin_douban"

/** 内置「豆瓣（内置）」站源的站点信息（没有真实接口，仅作标识与展示名） */
val BUILTIN_DOUBAN_SITE = TvBoxSite(
    key = BUILTIN_DOUBAN_SITE_KEY,
    name = "豆瓣（内置）",
    api = "",
    type = 0,
    searchable = 0,
    changeable = 0,
)

/** 首页「推荐」虚拟分类名称（顶部 Tab 文案） */
private const val HOME_REC_CATEGORY_NAME = "推荐"

/** 一次播放所需的 URL 与请求头 */
data class PlaySource(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    /** 可选画质列表（fongmi Url.values）：>1 条时播放页才显示「画质」行 */
    val qualities: List<com.ican.tvplay.data.remote.PlayQuality> = emptyList(),
    /** 当前选中的画质下标（fongmi Url.position） */
    val qualityPosition: Int = 0,
    /** 站点随播放一起下发的字幕（fongmi Result.subs）：音乐源常见「歌词字幕」，直接挂成外挂字幕轨 */
    val subs: List<com.ican.tvplay.player.core.SubItem> = emptyList(),
    /** 站点随播放一起下发的封面（fongmi Result.artwork）：纯音频源没有视频轨，由 PlayerView 把封面画成画面 */
    val artwork: String = "",
    /** 站点随播放一起下发的可跳过片段（fongmi Result.skips）：片头/中段广告/片尾 */
    val skips: List<com.ican.tvplay.data.model.SkipSegment> = emptyList(),
    /** 站点给出的续播起点（fongmi Result.position，通常来自观看记录接口）：>0 时作为起播位置候选 */
    val resumeMs: Long = 0L,
    /** 站点返回的提示文案（fongmi Result.msg）：「请扫码」「需 VIP」等，非空说明这次没拿到可用地址 */
    val msg: String = "",
    /**
     * 这条地址还需要二次解析才能播（fongmi Result.needParse / jx 分支）。
     * 预加载据此放弃：后台跑一次解析可能拉起 WebView 或额外网络流程，代价不划算。
     */
    val needParse: Boolean = false,
)

/**
 * 视频仓库：从 TVBox 采集站接口拉取真实数据。
 * - 数据来源：用户在设置页导入的 config_url
 * - 站点类型自动分发：
 *   - type=3 + api=csp_Xxx → spider jar（[SpiderManager]）
 *   - type 0/1 + api 含 provide/vod → HTTP 采集站（[VodApiClient]）
 * - 配置未导入 / 加载失败时返回空数据，UI 显示空态
 */
class VideoRepository(
    appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val apiClient: VodApiClient = VodApiClient(),
    private val spiderManager: SpiderManager = SpiderManager(appContext),
) {

    /** 当前生效的站点；null 表示未导入配置或加载失败 */
    private val _currentSite = MutableStateFlow<LoadedSite?>(null)
    val currentSite: StateFlow<LoadedSite?> = _currentSite.asStateFlow()

    /** 当前分类 */
    private val _categories = MutableStateFlow<List<VideoCategory>>(emptyList())
    val categoriesFlow: StateFlow<List<VideoCategory>> = _categories.asStateFlow()

    /** 是否已就绪（已加载到站点） */
    val isReady: Boolean get() = _currentSite.value != null

    /**
     * 数据重载信号：备份恢复 / 导入配置等「外部整体替换数据」后 +1。
     * 首页等页面据此丢弃自己的内存缓存（分类列表等），避免旧站数据回填。
     */
    private val _reloadSignal = MutableStateFlow(0)
    val reloadSignal: StateFlow<Int> = _reloadSignal.asStateFlow()

    private val loadMutex = Mutex()

    /** 切站代数：每次 switchSite +1；旧加载在慢步骤之间检查代数，被更新的切站取代后立即作废 */
    private val siteLoadGeneration = java.util.concurrent.atomic.AtomicInteger(0)

    /** 当前正在执行的切站协程，用于「最新一次切站优先」时取消旧的加载 */
    private var siteReloadJob: kotlinx.coroutines.Job? = null

    /** 详情优先：用户开始拉详情/播放时，取消仍在跑的追番更新检测，让出网络/IO。
     *  首页全量预热已下线（分类只在被选中时加载），这里不再需要取消预热 */
    fun yieldForDetail() {
        FavoriteUpdateChecker.cancelRunningCheck()
    }

    /** 首屏分类视频缓存（key = siteKey|catId）：
     *  分类按需加载，加载成功后进内存 + 防抖落盘，回切同一分类 / 下次冷启动直接命中 */
    private val homeCache = java.util.concurrent.ConcurrentHashMap<String, List<Video>>()

    /** 首页磁盘缓存：进程被杀后冷启动秒出上次数据（内存缓存随进程丢失，磁盘不丢） */
    private val diskCacheFile: java.io.File by lazy {
        java.io.File(appContext.filesDir, "home_cache.json")
    }

    /** 配置+分类磁盘缓存：冷启动毫秒级恢复分类列表，网络全链路只在后台刷新（fongmi VodConfig 同款策略） */
    private val configFile: java.io.File by lazy {
        java.io.File(appContext.filesDir, "config_cache.json")
    }

    @kotlinx.serialization.Serializable
    private data class ConfigDiskCache(
        val siteKey: String,
        val configUrl: String,
        val loaded: com.ican.tvplay.data.remote.LoadedSite,
        val categories: List<VideoCategory>,
    )

    /** 内存缓存被后台预热刷新后的版本号；首页监听它实现静默无感刷新 */
    private val _homeCacheVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val homeCacheVersion: kotlinx.coroutines.flow.StateFlow<Int> = _homeCacheVersion.asStateFlow()

    /** 冷启动：把上次的磁盘缓存读回内存（站点不匹配则丢弃） */
    private fun loadDiskCacheIntoMemory(siteKey: String) {
        runCatching {
            if (!diskCacheFile.exists()) return
            val cache = rawJson.decodeFromString<HomeDiskCache>(diskCacheFile.readText())
            if (cache.siteKey != siteKey) {
                diskCacheFile.delete()
                return
            }
            cache.sections.forEach { s ->
                // 空分区不入缓存：历史上「spider 未就绪时取了空数据并落盘」会污染磁盘缓存，
                // 导致之后每次冷启动首页都命中空列表（表现为首次启动没有卡片）
                if (s.videos.isNotEmpty()) homeCache["${siteKey}|${s.catId}"] = s.videos
            }
            Log.d(REPO_TAG, "home disk cache loaded sections=${cache.sections.size}")
        }.onFailure { Log.d(REPO_TAG, "home disk cache miss: ${it.message}") }
    }

    /** 后台落盘协程 + 防抖句柄：分类页真正加载成功后才写盘，不做任何额外网络请求 */
    private val houseKeepingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var persistHomeJob: kotlinx.coroutines.Job? = null

    /** 按需落盘（防抖 800ms）：连续切几个分类只写最后一次，避免频繁 IO */
    private fun schedulePersistHomeCache(siteKey: String) {
        persistHomeJob?.cancel()
        persistHomeJob = houseKeepingScope.launch {
            delay(800)
            persistHomeCache(siteKey)
        }
    }

    /** 把该站已加载的分类首屏数据落盘，供下次冷启动秒出（只写内存里已有的，不触发请求） */
    private suspend fun persistHomeCache(siteKey: String) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val catNames = _categories.value.associate { it.id to it.name }
                val prefix = "$siteKey|"
                val sections = homeCache.keys
                    .filter { it.startsWith(prefix) }
                    .mapNotNull { key ->
                        val catId = key.removePrefix(prefix)
                        val videos = homeCache[key]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        HomeDiskSection(catId = catId, catName = catNames[catId] ?: catId, videos = videos)
                    }
                if (sections.isEmpty()) return@withContext
                diskCacheFile.writeText(
                    rawJson.encodeToString(
                        HomeDiskCache.serializer(),
                        HomeDiskCache(siteKey = siteKey, updatedAt = System.currentTimeMillis(), sections = sections),
                    ),
                )
                Log.d(REPO_TAG, "home disk cache persisted sections=${sections.size}")
            }
        }

    // ===== 豆瓣内置「首页」三块内容（hero / 三榜 / 五片单）磁盘缓存 =====
    // 首页冷启动秒出：这三块原本只在 HomeViewModel 的内存 StateFlow 里，进程一死就空，
    // 冷启动要等网络才出现内容。这里合成一份快照落盘，启动先读盘上屏，网络回来再静默覆盖。
    private val doubanHomeFile: java.io.File by lazy {
        java.io.File(appContext.filesDir, "douban_home.json")
    }

    /** 落盘协程 + 防抖句柄：三块任意一块刷新成功都合并写一次 */
    private var persistDoubanHomeJob: kotlinx.coroutines.Job? = null

    /** 冷启动读取上次的 hero / 榜单 / 片单；文件不存在、解析失败或超过 3 天都返回 null */
    suspend fun loadDoubanHomeDisk(): DoubanHomeDisk? = withContext(Dispatchers.IO) {
        runCatching {
            if (!doubanHomeFile.exists()) return@runCatching null
            val disk = rawJson.decodeFromString(DoubanHomeDisk.serializer(), doubanHomeFile.readText())
            if (disk.isEmpty) return@runCatching null
            val age = System.currentTimeMillis() - disk.updatedAt
            if (age > DOUBAN_HOME_DISK_TTL_MS) {
                doubanHomeFile.delete()
                Log.d(REPO_TAG, "douban home disk expired age=${age}ms")
                return@runCatching null
            }
            Log.d(
                REPO_TAG,
                "douban home disk hit age=${age}ms hero=${disk.hero.size} " +
                    "ranks=${disk.ranks.size} shelves=${disk.shelves.size}",
            )
            disk
        }.onFailure {
            // 结构变化 / 写坏都当没有，直接删掉重来，绝不因为缓存让首页崩
            Log.d(REPO_TAG, "douban home disk miss: ${it.message}")
            runCatching { doubanHomeFile.delete() }
        }.getOrNull()
    }

    /** 防抖落盘（800ms）：三块里任意一块刷新成功都合并当前全量快照写一次 */
    fun schedulePersistDoubanHome(
        hero: List<HeroItem>,
        ranks: List<RankBoard>,
        shelves: List<FeedShelf>,
    ) {
        val snapshot = DoubanHomeDisk(
            updatedAt = System.currentTimeMillis(),
            hero = hero,
            ranks = ranks,
            shelves = shelves,
        )
        if (snapshot.isEmpty) return
        persistDoubanHomeJob?.cancel()
        persistDoubanHomeJob = houseKeepingScope.launch {
            delay(800)
            persistDoubanHome(snapshot)
        }
    }

    /** 先写 .tmp 再 rename 原子替换：写一半被杀进程也不会留下半个 JSON */
    private suspend fun persistDoubanHome(snapshot: DoubanHomeDisk) =
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = java.io.File(doubanHomeFile.parentFile, "douban_home.json.tmp")
                tmp.writeText(rawJson.encodeToString(DoubanHomeDisk.serializer(), snapshot))
                if (!tmp.renameTo(doubanHomeFile)) {
                    doubanHomeFile.delete()
                    if (!tmp.renameTo(doubanHomeFile)) {
                        Log.d(REPO_TAG, "douban home disk rename failed")
                        return@withContext
                    }
                }
                Log.d(
                    REPO_TAG,
                    "douban home disk persisted hero=${snapshot.hero.size} " +
                        "ranks=${snapshot.ranks.size} shelves=${snapshot.shelves.size}",
                )
            }.onFailure { Log.d(REPO_TAG, "douban home disk persist fail: ${it.message}") }
        }

    // isLenient + coerceInputValues：兼容网盘站源返回的类型不规范字段
    // （如 vod_id 直接给数字），否则单条解码失败会被静默丢掉 —— 表现为「文件夹解析不出来」
    private val rawJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** 当前站点对应的 Spider 实例（仅 type=3 时非空） */
    @Volatile
    private var currentSpider: Any? = null

    init {
        // 内置豆瓣站源生效期间，个性化页调整片单顺序 → 顶部 Tab 立即跟着重排
        houseKeepingScope.launch {
            settingsRepository.doubanShelfOrder.collect { order ->
                if (_currentSite.value?.site?.key == BUILTIN_DOUBAN_SITE_KEY) {
                    _categories.value = DoubanChannels.categories(order)
                }
            }
        }
    }

    /** App 启动 / 业务兜底：先读配置缓存毫秒级恢复分类，网络全链路随后刷新（fongmi VodConfig 策略） */
    suspend fun ensureLoaded() {
        // 快路径（锁外）：配置缓存已恢复时直接放行，不让 sections/预热排队等后台网络刷新
        if (_currentSite.value != null) return
        loadMutex.withLock {
            if (_currentSite.value != null) return
            // 内置豆瓣站源：不依赖配置链接，直接发布（分类顺序取个性化设置）
            if (settingsRepository.siteKey.value == BUILTIN_DOUBAN_SITE_KEY) {
                applyBuiltinDoubanState()
                return
            }
            if (tryRestoreConfigCache()) {
                Log.d("Startup", "config cache restored, network refresh starts")
                refreshFromNetwork(preserveState = true)
            } else {
                refreshFromNetwork(preserveState = false)
            }
        }
    }

    /** 强制重新加载（导入新配置后调用）：缓存全部作废重建；返回是否加载成功 */
    suspend fun reload(): Boolean {
        _reloadSignal.value++
        return loadMutex.withLock {
            homeCache.clear()
            diskCacheFile.delete()
            configFile.delete()
            refreshFromNetwork(preserveState = false)
        }
    }

    /**
     * 换配置：保存后立即按新链接加载（对标 fongmi VodConfig.load）。
     * 加载失败时回滚到原链接、原站点与原分类，只把失败结果交给界面提示，不清空用户现有内容。
     * 返回是否加载成功。
     */
    suspend fun switchConfigUrl(url: String): Boolean {
        val oldUrl = settingsRepository.configUrl.value
        // 回滚快照：换配置期间界面正被加载框挡住，内存态短暂变化用户看不到
        val oldSite = _currentSite.value
        val oldCategories = _categories.value
        val oldSpider = currentSpider
        val oldSiteKey = settingsRepository.siteKey.value
        if (url != oldUrl) settingsRepository.setConfigUrl(url)
        // 停在「豆瓣（内置）」站源时换配置：必须先离开内置站源，否则 refreshFromNetwork 第一行
        // 就按内置站源提前返回 true，配置一次请求都不发，界面却弹「配置加载成功」（假成功）。
        // 这里清掉站源 key 让 reload 按新配置里的默认站点走；失败走下面的整体回滚，
        // 之后想回豆瓣内置，在站源列表里再选一次即可。
        if (oldSiteKey == BUILTIN_DOUBAN_SITE_KEY && url.isNotBlank()) {
            settingsRepository.setSiteKey("")
        } else if (url == oldUrl) {
            return reload()
        }
        val ok = reload()
        if (!ok) {
            settingsRepository.setConfigUrl(oldUrl)
            settingsRepository.setSiteKey(oldSiteKey)
            _currentSite.value = oldSite
            _categories.value = oldCategories
            currentSpider = oldSpider
            // 通知首页丢弃本次失败加载残留的缓存，重新按原配置取数
            _homeCacheVersion.value++
            Log.d(REPO_TAG, "switchConfigUrl failed, rolled back to $oldUrl")
        }
        return ok
    }

    /** 冷启动：从磁盘恢复「站点+分类+首页数据」（毫秒级），失败返回 false */
    private fun tryRestoreConfigCache(): Boolean = runCatching {
        if (!configFile.exists()) return false
        val cache = rawJson.decodeFromString<ConfigDiskCache>(configFile.readText())
        if (cache.configUrl != settingsRepository.configUrl.value) {
            configFile.delete()
            return false
        }
        _currentSite.value = cache.loaded
        _categories.value = cache.categories
        // spider 实例需运行时加载，缓存恢复不含；首页数据命中 homeCache 不依赖它
        currentSpider = null
        loadDiskCacheIntoMemory(cache.siteKey)
        _homeCacheVersion.value++
        Log.d("Startup", "config cache restored cats=${cache.categories.size}")
        true
    }.getOrDefault(false)

    /** 网络全链路：配置下载 → spider → 分类。preserveState=true 时失败/为空都保留现有缓存态。
     *  返回 true = 配置已加载且分类已发布；false = 链接为空 / 配置读取失败 / spider 起不来 */
    private suspend fun refreshFromNetwork(preserveState: Boolean): Boolean {
        // 内置豆瓣站源：不发任何配置/分类请求（手动选回内置站源时保持豆瓣五分类，
        // 配置留给切回普通站源时用）。注意：换配置链接不能走到这里——
        // switchConfigUrl 会先清掉内置 siteKey，否则就是「报成功但一次请求都没发」的假成功。
        if (settingsRepository.siteKey.value == BUILTIN_DOUBAN_SITE_KEY) {
            applyBuiltinDoubanState()
            return true
        }
        val url = settingsRepository.configUrl.value
        if (url.isBlank()) {
            if (!preserveState) {
                _currentSite.value = null
                _categories.value = emptyList()
                currentSpider = null
            }
            return false
        }
        // 站源按配置分别记（对齐 fongmi Config.home）：优先该配置上次选中的站；
        // 没有记录时沿用当前 siteKey（老版本升级上来、还没写过映射的用户不丢已选站点），
        // 两者都没有才按配置里第一个站走
        val remembered = settingsRepository.siteKeyForConfig(url)
        val preferredKey = remembered.ifBlank {
            settingsRepository.siteKey.value.takeIf { it != BUILTIN_DOUBAN_SITE_KEY }.orEmpty()
        }
        val loaded = run {
            Log.d("Startup", "reload: loadHomeSite begin preferred=$preferredKey")
            val r = apiClient.loadHomeSite(url, preferredKey)
            Log.d("Startup", "reload: loadHomeSite done site=${r?.site?.key}")
            r
        }
        if (loaded == null) {
            Log.d("Startup", "reload: loadHomeSite failed, preserveState=$preserveState")
            if (!preserveState) {
                _categories.value = emptyList()
                currentSpider = null
            }
            return false
        }
        _currentSite.value = loaded
        // 站源记录必须与实际生效站点一致：以前只在 siteKey 为空时写回，
        // 换配置后旧 key（新配置里根本没有这个站）会一直留着，站源列表高亮不到任何一项
        settingsRepository.setSiteKey(loaded.site.key)
        settingsRepository.setSiteKeyForConfig(url, loaded.site.key)
        if (loaded.site.isSpider()) {
            // spider 站：先加载 spider，再用 homeContent 拿分类
            Log.d("Startup", "reload: getSpider begin")
            val spider = spiderManager.getSpider(loaded.site, loaded.jarSpec)
            Log.d("Startup", "reload: getSpider done ok=${spider != null}")
            currentSpider = spider
            if (spider == null) {
                Log.e(REPO_TAG, "spider load fail, fallback empty")
                if (!preserveState) _categories.value = emptyList()
                return false
            }
            Log.d("Startup", "reload: homeContent begin")
            val homeJson = spiderManager.homeContent(spider, filter = true)
            val classes = parseClasses(homeJson)
            val filterMap = parseFilters(homeJson)
            Log.d("Startup", "reload: homeContent done classes=${classes.size} filterTypes=${filterMap.size}")
            val rec = homeRecVideos(spider, homeJson)
            // 空分类保险：配置下载/解析成功，但站源一个分类都没给（新链接填错、站点空壳、
            // homeContent 被拦）时不算加载成功，交给上层回滚，避免"报成功、页面却空白"
            if (classes.isEmpty() && rec.isEmpty()) {
                Log.e(REPO_TAG, "reload: empty classes & rec, treat as failure")
                if (!preserveState) {
                    _categories.value = emptyList()
                    currentSpider = null
                }
                return false
            }
            // 分类就绪后把上次落盘的首页数据读回内存（冷启动秒出）；先读盘再发布，避免旧的推荐卡片覆盖新抓的
            loadDiskCacheIntoMemory(loaded.site.key)
            publishCategories(loaded.site.key, classes.map { it.toCategory(filterMap[it.typeId]) }, rec)
            Log.d("Startup", "reload: categories published size=${_categories.value.size} rec=${rec.size}")
        } else {
            // HTTP 采集站
            currentSpider = null
            val (classes, recList) = apiClient.homeClassesAndList(loaded.site)
            val rec = recList.map {
                it.toVideo(VideoCategory(HOME_REC_CATEGORY_ID, HOME_REC_CATEGORY_NAME))
            }
            if (classes.isEmpty() && rec.isEmpty()) {
                Log.e(REPO_TAG, "reload: empty classes & rec, treat as failure")
                if (!preserveState) {
                    _categories.value = emptyList()
                    currentSpider = null
                }
                return false
            }
            loadDiskCacheIntoMemory(loaded.site.key)
            publishCategories(loaded.site.key, classes.map { it.toCategory() }, rec)
        }
        persistConfigCache(loaded)
        return true
    }

    /** 站点+分类落盘，供下次冷启动毫秒级恢复 */
    private fun persistConfigCache(loaded: com.ican.tvplay.data.remote.LoadedSite) {
        runCatching {
            configFile.writeText(
                rawJson.encodeToString(
                    ConfigDiskCache.serializer(),
                    ConfigDiskCache(
                        siteKey = loaded.site.key,
                        configUrl = settingsRepository.configUrl.value,
                        loaded = loaded,
                        categories = _categories.value,
                    ),
                ),
            )
        }
    }

    fun getCategories(): List<VideoCategory> = _categories.value

    /**
     * 首页推荐列表，对齐 fongmi SiteApi.homeContent 的两段式：
     * homeContent 给 class（分类）+ list（部分源有推荐）；很多「Guard」采集站（如 新6V）首页只给 class，
     * 卡片全在 homeVideoContent() 里 —— 这里补一次，list 非空就用它（fongmi：video list 非空则覆盖 home list）。
     */
    private suspend fun homeRecVideos(spider: Any, homeJson: String): List<Video> {
        val base = parseRecVideos(homeJson)
        if (base.isNotEmpty()) return base
        val videoJson = spiderManager.homeVideoContent(spider)
        if (videoJson.isBlank()) return base
        return parseRecVideos(videoJson)
    }

    /** homeContent 自带 list → 「推荐」卡片（对标 OK猫 my0「主页」，随分类同一次请求返回） */
    private fun parseRecVideos(json: String): List<Video> {
        val items = parseList(json)
        if (items.isEmpty()) return emptyList()
        Log.d(
            REPO_TAG,
            "rec list n=${items.size} blankId=${items.count { it.vodId.isBlank() }} dup=${items.size - items.map { it.vodId }.toSet().size}",
        )
        return items.map { it.toVideo(VideoCategory(HOME_REC_CATEGORY_ID, HOME_REC_CATEGORY_NAME)) }
    }

    /**
     * 发布分类列表：有推荐卡片时把「推荐」作为第一个 tab，并在发布时直接把卡片落进首屏缓存，
     * 于是首屏那一页不发 categoryContent，切源的就绪时间 = homeContent 一次请求。
     */
    private fun publishCategories(siteKey: String, cats: List<VideoCategory>, rec: List<Video>) {
        if (rec.isNotEmpty()) {
            homeCache["$siteKey|$HOME_REC_CATEGORY_ID"] = rec
            // 通知页面：首屏缓存换了新数据（冷启动缓存恢复后又拿到网络推荐位时，页面要重取一次）
            _homeCacheVersion.value++
            // 推荐位随 homeContent 一起到，直接落盘（不产生额外请求），下次冷启动可秒出
            schedulePersistHomeCache(siteKey)
        }
        _categories.value = if (rec.isEmpty()) {
            cats
        } else {
            listOf(VideoCategory(id = HOME_REC_CATEGORY_ID, name = HOME_REC_CATEGORY_NAME)) + cats
        }
    }

    /** 配置中全部可切换站点（spider + HTTP）；「豆瓣（内置）」固定置顶，没有配置也能选 */
    suspend fun listSites(): List<TvBoxSite> {
        val url = settingsRepository.configUrl.value
        val sites = if (url.isBlank()) emptyList() else apiClient.listSites(url)
        return listOf(BUILTIN_DOUBAN_SITE) + sites.filter { it.key != BUILTIN_DOUBAN_SITE_KEY }
    }

    /**
     * 发布「豆瓣（内置）」站源状态：当前站点用内置标识，分类表按用户排序设置生成五个豆瓣频道。
     * 必须在持有 [loadMutex] 时调用（ensureLoaded / reload / switchSite 三处共用）。
     */
    private fun applyBuiltinDoubanState() {
        currentSpider = null
        _currentSite.value = LoadedSite(BUILTIN_DOUBAN_SITE, "")
        _categories.value = DoubanChannels.categories(settingsRepository.doubanShelfOrder.value)
        Log.d(REPO_TAG, "builtin douban site ready cats=${_categories.value.joinToString { it.id }}")
    }

    /** 切到「豆瓣（内置）」：清掉旧站缓存，直接发布豆瓣五分类（不发配置请求） */
    private suspend fun switchToBuiltinDouban(gen: Int): Boolean {
        loadMutex.withLock {
            if (!isLatestSiteLoad(gen)) return false
            homeCache.clear()
            diskCacheFile.delete()
            configFile.delete()
            applyBuiltinDoubanState()
        }
        return true
    }

    /**
     * 豆瓣频道（catId = douban_<key>）分页：走 [DoubanChannelSource]，[force] 时丢弃旧游标重取；
     * [extend] 是分类筛选面板（类型/地区/年份），与普通站源同一套面板、同一套 extend 语义。
     */
    private suspend fun loadDoubanCategoryPage(
        cat: VideoCategory,
        page: Int,
        force: Boolean,
        extend: Map<String, String> = emptyMap(),
    ): VideoPage {
        val key = DoubanChannels.keyOfCategoryId(cat.id) ?: return VideoPage(emptyList(), 0)
        val items = DoubanChannelSource.page(key, page, force, extend)
        val videos = items.map { it.toDoubanVideo(cat) }
        // pageCount 固定 0：可继续翻，翻到空页自然停（与站源语义一致）
        return VideoPage(videos, 0)
    }

    /** FeedItem → 界面卡片（id 加 douban- 前缀，点卡走按片名跨站源搜索而不是详情接口） */
    private fun FeedItem.toDoubanVideo(cat: VideoCategory): Video = Video(
        id = "douban-$id",
        title = title,
        cover = poster,
        categoryId = cat.id,
        categoryName = cat.name,
        year = year,
        rating = if (score > 0.0) String.format(java.util.Locale.US, "%.1f", score) else "",
        region = region,
        description = "",
        tags = if (genre.isBlank()) emptyList() else listOf(genre),
        episodes = emptyList(),
    )

    /** 播放失败自动换源候选：站点 + jar 规格 + 带选集的完整视频 */
    data class FallbackCandidate(
        val site: TvBoxSite,
        val jarSpec: String,
        val video: Video,
    )

    /**
     * 播放失败后跨站源找同名影片（fongmi VodFallbackPolicy 语义）：
     * 仅搜「参与搜索 + 允许换源」的站点，排除已失败站点，片名精确匹配，首个命中即返回。
     */
    suspend fun searchFallbackCandidate(
        title: String,
        excludeSiteKeys: Set<String>,
    ): FallbackCandidate? = coroutineScope {
        val url = settingsRepository.configUrl.value
        if (url.isBlank()) return@coroutineScope null
        val config = apiClient.loadConfig(url) ?: return@coroutineScope null
        val candidates = config.sites.filter { s ->
            (s.isSpider() || s.api.startsWith("http")) &&
                s.key !in excludeSiteKeys &&
                settingsRepository.isSiteSearchable(s) &&
                settingsRepository.isSiteChangeable(s)
        }
        val channel = kotlinx.coroutines.channels.Channel<FallbackCandidate>(
            kotlinx.coroutines.channels.Channel.UNLIMITED,
        )
        val jobs = candidates.map { site ->
            launch(Dispatchers.IO) {
                runCatching {
                    val jarSpec = if (site.isSpider()) site.jar.ifBlank { config.spider } else ""
                    val items = if (site.isSpider()) {
                        val spider = spiderManager.getSpider(site, jarSpec) ?: return@runCatching
                        parseList(spiderManager.searchContent(spider, title, quick = true))
                    } else {
                        apiClient.search(site, title)
                    }
                    val hit = items.firstOrNull { it.vodName == title } ?: return@runCatching
                    val detail = if (site.isSpider()) {
                        val spider = spiderManager.getSpider(site, jarSpec) ?: return@runCatching
                        parseList(spiderManager.detailContent(spider, listOf(hit.vodId))).firstOrNull()
                    } else {
                        apiClient.detail(site, hit.vodId)
                    } ?: return@runCatching
                    val video = detail.toVideo(
                        VideoCategory(id = "", name = detail.typeName.ifBlank { "未知" }),
                        withEpisodes = true,
                    )
                    if (video.playSources.isNotEmpty() || video.episodes.isNotEmpty()) {
                        channel.send(FallbackCandidate(site, jarSpec, video))
                    }
                }.onFailure { Log.e(REPO_TAG, "fallback search site=${site.name} fail", it) }
            }
        }
        var result: FallbackCandidate? = null
        try {
            result = runCatching {
                kotlinx.coroutines.withTimeout(20_000L) { channel.receive() }
            }.getOrNull()
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
        result
    }

    /**
     * 链接解析播放（照搬 fongmi SiteApi.detailContent / playerContent 的 PUSH 分支）：
     * 1. Sniffer.getUrl 提取链接；
     * 2. 配置中存在 key="push_agent" 的 spider 站 → 构造元数据空壳 Video（id=链接）并缓存，
     *    完整详情（网盘多集展开）交由播放页 needAsyncDetail 异步补拉，慢站源也能秒进播放页；
     * 3. 无该站 → 本地构造直链 Vod 兜底（fongmi site.isEmpty() && PUSH 分支）。
     * 返回缓存后的 videoId（站点信息一并缓存，播放页经 playerContent 解析真实地址），null 表示无法解析。
     */
    suspend fun processPushUrl(rawText: String): String? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val url = com.ican.tvplay.ui.components.UrlPlayHelper.getUrl(rawText)
            val configUrl = settingsRepository.configUrl.value
            if (configUrl.isNotBlank()) {
                runCatching {
                    val config = apiClient.loadConfig(configUrl)
                    val pushSite = config?.sites?.firstOrNull { it.key == "push_agent" && it.isSpider() }
                    if (config != null && pushSite != null) {
                        val jarSpec = pushSite.jar.ifBlank { config.spider }
                        val spider = spiderManager.getSpider(pushSite, jarSpec)
                        if (spider != null) {
                            // 元数据空壳：id=原始链接，播放页 needAsyncDetail 会调用
                            // detailContent(spider, listOf(url)) 展开网盘多集——慢站源秒进播放页
                            val video = com.ican.tvplay.data.model.Video(
                                id = url,
                                title = "推送播放",
                                cover = "",
                                categoryId = "",
                                categoryName = "推送播放",
                                year = 0,
                                rating = "",
                                region = "",
                                description = "推送：$url",
                                tags = emptyList(),
                                episodes = emptyList(),
                                playFrom = "",
                                playSources = emptyList(),
                                sourceName = pushSite.name,
                            )
                            com.ican.tvplay.player.core.Players.cacheVideo(video, pushSite.key, pushSite, jarSpec)
                            Log.d(REPO_TAG, "processPushUrl shell ready, defer detail to PlayerScreen")
                            return@withContext url
                        }
                    }
                }.onFailure { Log.e(REPO_TAG, "processPushUrl spider setup fail", it) }
            }
            // 无 push_agent 站 / spider 初始化失败：本地直链拆分（fongmi site.isEmpty() 分支同款）
            com.ican.tvplay.ui.components.UrlPlayHelper.preparePushPlay(rawText)
        }

    /**
     * 切换站点：最新一次优先——取消上一次还没跑完的切站加载，立即开始新源加载，不排队等旧源慢接口。
     * 返回 true = 新站分类已就绪；false = 失败或被更新的切站取代（站点身份已确认时停留在新站空态）。
     */
    suspend fun switchSite(siteKey: String): Boolean {
        settingsRepository.setSiteKey(siteKey)
        val gen = siteLoadGeneration.incrementAndGet()
        siteReloadJob?.cancel()
        siteReloadJob = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
        // 「豆瓣（内置）」不走配置下载，直接发布豆瓣五分类
        if (siteKey == BUILTIN_DOUBAN_SITE_KEY) return switchToBuiltinDouban(gen)
        return reloadLatest(gen)
    }

    /**
     * 最新一次切站生效的加载：慢步骤（下载配置 / getSpider / homeContent / 解析）全部在 loadMutex 之外执行，
     * 每步之间检查代数；只有仍是最新代数时才提交状态，避免旧站慢接口覆盖新站结果。
     */
    private suspend fun reloadLatest(gen: Int): Boolean {
        // 快速段：清缓存（持锁，与冷启动 ensureLoaded / 导入配置 reload 互斥）
        loadMutex.withLock {
            if (!isLatestSiteLoad(gen)) return false
            homeCache.clear()
            diskCacheFile.delete()
            configFile.delete()
        }

        val url = settingsRepository.configUrl.value
        if (!isLatestSiteLoad(gen)) return false
        if (url.isBlank()) {
            commitLatestSiteLoad(gen) {
                _currentSite.value = null
                _categories.value = emptyList()
                currentSpider = null
            }
            return false
        }

        Log.d("Startup", "switch: loadHomeSite begin")
        val loaded = apiClient.loadHomeSite(url, settingsRepository.siteKey.value)
        Log.d("Startup", "switch: loadHomeSite done site=${loaded?.site?.key}")
        if (!isLatestSiteLoad(gen)) return false
        if (loaded == null) {
            // 连配置都没读到，目标站身份无从确认：保持原站原内容不动（失败即回滚）
            Log.w(REPO_TAG, "switch: loadHomeSite failed, keep current site")
            return false
        }

        // 乐观提交站点身份：站源列表高亮 / 顶栏归属立即与用户的点击一致，
        // 分类等 homeContent 回来再补；失败了就停在新站空态，不再出现「内容没了、选中还是旧源」
        commitLatestSiteLoad(gen) {
            _currentSite.value = loaded
            _categories.value = emptyList()
            currentSpider = null
        }

        if (loaded.site.isSpider()) {
            Log.d("Startup", "switch: getSpider begin")
            val spider = spiderManager.getSpider(loaded.site, loaded.jarSpec)
            Log.d("Startup", "switch: getSpider done ok=${spider != null}")
            if (!isLatestSiteLoad(gen)) return false
            if (spider == null) {
                Log.e(REPO_TAG, "switch: spider load fail, stay empty")
                return false
            }
            Log.d("Startup", "switch: homeContent begin")
            val homeJson = spiderManager.homeContent(spider, filter = true)
            if (!isLatestSiteLoad(gen)) return false
            // 与冷启动路径同口径：切站也必须带筛选维度。之前这里直接 toCategory()，
            // 切站后分类全变成无筛选版本，首页「更多 → 筛选」被置灰，还写进了配置缓存
            val filterMap = parseFilters(homeJson)
            val cats = parseClasses(homeJson).map { it.toCategory(filterMap[it.typeId]) }
            // 首页推荐卡片：和分类同一次请求拿到，切源不必再等一次 categoryContent
            val rec = homeRecVideos(spider, homeJson)
            // 空分类且无推荐卡片视为该源不可用：不写回分类，也不覆盖配置缓存，下次启动仍回到上一个可用源
            if (cats.isEmpty() && rec.isEmpty()) return false
            commitLatestSiteLoad(gen) {
                currentSpider = spider
                _currentSite.value = loaded
                // 实际生效站点可能是回退选出来的（点了配置里已下线的站）：记录要跟着实际站点走
                settingsRepository.setSiteKey(loaded.site.key)
                settingsRepository.setSiteKeyForConfig(url, loaded.site.key)
                loadDiskCacheIntoMemory(loaded.site.key)
                publishCategories(loaded.site.key, cats, rec)
                persistConfigCache(loaded)
            }
            Log.d("Startup", "switch: categories published size=${cats.size} rec=${rec.size}")
            return true
        } else {
            val (classes, recList) = apiClient.homeClassesAndList(loaded.site)
            if (!isLatestSiteLoad(gen)) return false
            val cats = classes.map { it.toCategory() }
            val rec = recList.map { it.toVideo(VideoCategory(HOME_REC_CATEGORY_ID, HOME_REC_CATEGORY_NAME)) }
            if (cats.isEmpty() && rec.isEmpty()) return false
            commitLatestSiteLoad(gen) {
                currentSpider = null
                _currentSite.value = loaded
                settingsRepository.setSiteKey(loaded.site.key)
                settingsRepository.setSiteKeyForConfig(url, loaded.site.key)
                loadDiskCacheIntoMemory(loaded.site.key)
                publishCategories(loaded.site.key, cats, rec)
                persistConfigCache(loaded)
            }
            Log.d("Startup", "switch: categories published size=${cats.size} rec=${rec.size}")
            return true
        }
    }

    private fun isLatestSiteLoad(gen: Int): Boolean = gen == siteLoadGeneration.get()

    private suspend inline fun commitLatestSiteLoad(gen: Int, block: () -> Unit) {
        loadMutex.withLock {
            if (isLatestSiteLoad(gen)) block()
        }
    }

    /**
     * 首页分区：categoryId == null 表示「全部」→ 返回所有分类各加载首页视频；
     * 否则只返回选中分类的视频列表（单 section）。
     */
    suspend fun getHomeSections(categoryId: String?): List<Pair<VideoCategory, List<Video>>> {
        ensureLoaded()
        val loaded = _currentSite.value ?: return emptyList()
        val cats = _categories.value
        if (cats.isEmpty()) return emptyList()

        return if (categoryId == null) {
            // 「全部」分区：所有分类并行加载（fongmi 同款），不再串行排队
            coroutineScope {
                cats.map { cat ->
                    async { cat to loadCategoryVideos(loaded, cat, page = 1) }
                }.awaitAll()
            }
        } else {
            val cat = cats.firstOrNull { it.id == categoryId } ?: return emptyList()
            listOf(cat to loadCategoryVideos(loaded, cat, page = 1))
        }
    }

    suspend fun getVideos(
        categoryId: String,
        refresh: Boolean = false,
        /** 分类筛选项（fongmi extend）；空表 = 站点默认 */
        extend: Map<String, String> = emptyMap(),
    ): List<Video> {
        ensureLoaded()
        val loaded = _currentSite.value ?: return emptyList()
        val cat = _categories.value.firstOrNull { it.id == categoryId } ?: return emptyList()
        return loadCategoryVideos(loaded, cat, page = 1, refresh = refresh, extend = extend)
    }

    /**
     * 分类列表分页（对齐 fongmi TypeFragment.getVideo(typeId, page)）：
     * page 从 1 开始；返回值带 pageCount 供触底判断（0 = 站源未给总页数，视为可一直翻）。
     * 第 1 页与 [getVideos] 共用首页缓存，翻页不缓存。
     */
    suspend fun getVideosPage(
        categoryId: String,
        page: Int,
        extend: Map<String, String> = emptyMap(),
        /** 下拉刷新：绕过首屏缓存，豆瓣内置分类同时丢弃旧分页游标 */
        force: Boolean = false,
    ): VideoPage {
        ensureLoaded()
        val loaded = _currentSite.value ?: return VideoPage(emptyList(), 0)
        val cat = _categories.value.firstOrNull { it.id == categoryId } ?: return VideoPage(emptyList(), 0)
        return loadCategoryPage(loaded, cat, page, refresh = force, extend = extend)
    }

    /**
     * 下拉刷新「推荐」tab：重拉一次 homeContent（对齐 fongmi TypeFragment.getHome → SiteApi.homeContent）。
     * 只刷新推荐位缓存与卡片，不重建分类表（否则 tab 数量/顺序会在地下拉时跳动）。
     * 失败或无结果返回空列表，不做缓存覆盖，页面据此保留旧卡片。
     */
    suspend fun refreshHomeContent(): List<Video> = runCatching {
        ensureLoaded()
        val loaded = _currentSite.value ?: return@runCatching emptyList()
        if (!loaded.site.isSpider()) return@runCatching emptyList()
        val spider = currentSpider ?: run {
            loadMutex.withLock { }
            currentSpider
        } ?: return@runCatching emptyList()
        val homeJson = spiderManager.homeContent(spider, filter = true)
        val rec = homeRecVideos(spider, homeJson)
        if (rec.isNotEmpty()) {
            homeCache["${loaded.site.key}|$HOME_REC_CATEGORY_ID"] = rec
            schedulePersistHomeCache(loaded.site.key)
        }
        rec
    }.onFailure { Log.d(REPO_TAG, "refreshHomeContent failed: ${it.message}") }.getOrDefault(emptyList())

    /**
     * 网盘目录钻取（fongmi FolderFragment.openFolder 同款）：
     * 用文件夹自身 id 当 tid 调 spider 的 categoryContent 取子目录内容 ——
     * 子目录 id 不在分类表里，所以不能复用 [getVideos]。
     * 文件夹内无筛选条件，filter 传 false。
     */
    suspend fun getFolderVideos(folderId: String): List<Video> = getFolderVideosPage(folderId, 1).videos

    /**
     * 网盘目录分页（fongmi FolderFragment 内部就是 TypeFragment，分页行为与分类页一致）：
     * page 从 1 开始，返回总页数供触底判断。
     */
    suspend fun getFolderVideosPage(folderId: String, page: Int): VideoPage {
        val tid = folderId.trim()
        if (tid.isEmpty()) return VideoPage(emptyList(), 0)
        ensureLoaded()
        val loaded = _currentSite.value ?: return VideoPage(emptyList(), 0)
        if (!loaded.site.isSpider()) return VideoPage(emptyList(), 0)
        val spider = currentSpider ?: return VideoPage(emptyList(), 0)
        val json = spiderManager.categoryContent(spider, tid, page, filter = false)
        val (items, pageCount) = parsePage(json)
        val list = items.map { it.toVideo(VideoCategory(id = tid, name = it.typeName.ifBlank { tid })) }
        Log.d(
            REPO_TAG,
            "folder[$tid] page=$page n=${list.size} pageCount=$pageCount " +
                list.take(8).joinToString { "${it.title}(${it.id})${if (it.isFolder) "[dir]" else ""}" },
        )
        return VideoPage(list, pageCount)
    }

    /**
     * 详情：补全选集 / 播放地址等。
     * 对齐 fongmi：不缓存详情，每次进详情都现拉 detailContent。
     * 网盘类 spider 的播放地址是带时效的分享凭证（sToken / share_fid_token），
     * 缓存超过几分钟就会变成「获取到无效链接」，只能现场换新 token。
     */
    suspend fun getVideo(videoId: String): Video? {
        // 详情优先：取消追番更新检测，让出网络与 IO（冷启动首次提速）
        yieldForDetail()
        ensureLoaded()
        val loaded = _currentSite.value ?: return null
        val item = fetchDetail(loaded, videoId) ?: return null
        val catName = item.typeName.ifBlank { "未知" }
        return item.toVideo(VideoCategory(id = "", name = catName), withEpisodes = true)
            // 站源名回填：详情接口通常不带站点信息，缺了就会在详情页回退显示成线路名（如「刷刷刷」）
            .copy(
                sourceName = com.ican.tvplay.ui.components.siteShortName(
                    loaded.site.name, loaded.site.key,
                ),
            )
    }

    /**
     * 按指定站点拉完整详情（spider 站走 detailContent，采集站走 VodApiClient.detail）。
     * 播放页 loadSiteDetail 走本入口；内部经 Players.detailOnce 去重，同一部剧并发请求只发一次。
     */
    suspend fun fetchSiteDetail(
        site: com.ican.tvplay.data.remote.TvBoxSite,
        siteKey: String,
        jarSpec: String,
        id: String,
    ): Video? = com.ican.tvplay.player.core.Players.detailOnce(siteKey, id) {
        // 详情优先：用户点开即取消后台追番检测，让出网络与 IO（冷启动首次提速）
        yieldForDetail()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val item = runCatching {
                if (site.isSpider()) {
                    val spider = spiderManager.getSpider(site, jarSpec)
                        ?: return@withContext null
                    com.ican.tvplay.data.remote.VodParse.parseVodListJson(
                        spiderManager.detailContent(spider, listOf(id)),
                    ).firstOrNull()
                } else {
                    apiClient.detail(site, id)
                }
            }.getOrNull() ?: return@withContext null
            with(com.ican.tvplay.data.remote.VodParse) { item.toVideo(withEpisodes = true) }
                // 站源名回填（与 getVideo 同款）：否则详情页只能拿线路名兜底，爱刷会显示成「刷刷刷」
                .copy(
                    sourceName = com.ican.tvplay.ui.components.siteShortName(site.name, siteKey),
                )
        }
    }

    /**
     * 按 sourceKey 直接定位站点与 jarSpec（只读配置缓存，不触发 ensureLoaded 的整站首页初始化）。
     * 供历史/收藏直达详情：跳过「配置刷新 + homeContent + 分类」的串行等待，与搜索卡片同链路。
     */
    suspend fun findSiteForDirectDetail(
        sourceKey: String,
        recordConfigUrl: String = "",
    ): Pair<TvBoxSite, String>? {
        // 与点播入口同一套解析：记录属于别的配置时先切配置（含失败回滚），
        // 老记录再靠配置历史探测兜底；这里只是换个名字给播放页的兜底分支用
        return resolveSiteForPlayback(sourceKey, recordConfigUrl)
    }

    /**
     * 当前已加载站点（冷启动由磁盘 config_cache 秒级恢复，含 site + jarSpec），零网络。
     * 对齐 fongmi 点历史（HistoryActivity → VideoActivity → SiteApi.detailContent 只查内存
     * VodConfig.getSite(key)）：同站源历史/收藏点播不必重新下载配置。
     * [sourceKey] 为空时直接返回当前站源（与旧逻辑 fallback 到 settings.siteKey 一致）。
     */
    fun loadedSiteFor(sourceKey: String): Pair<TvBoxSite, String>? {
        val loaded = _currentSite.value ?: return null
        if (sourceKey.isNotBlank() && loaded.site.key != sourceKey) return null
        return loaded.site to loaded.jarSpec
    }

    /**
     * 点播入口的站点定位（历史 / 收藏 / 追番更新卡片点击统一走这里）。
     *
     * [recordConfigUrl] 是这条记录保存时所在的接口配置链接（老数据为空）：
     * - 与当前配置不同 → 只把「接口配置链接」切到那份（[switchConfigUrl] 自带失败回滚），
     *   **不动首页站源 `settings.siteKey`**，切成功后再在那份配置里按 [sourceKey] 取站点给播放页用。
     *   这样播放页用的站点、spider jar、VIP flags 都来自同一份配置，首页站源也不会被这条视频顶掉。
     * - 与当前一致（或为空）→ 走当前配置快路径；老记录再从配置历史里逐份探测，命中就切过去。
     *
     * 注意：这里**不再**用「找不到就退回当前站源」兜底——那会把别的站的视频 ID
     * 丢给当前站解析，必然详情为空、页面报错。
     *
     * 返回 site + jarSpec；配置为空或找不到站点返回 null。
     */
    suspend fun resolveSiteForPlayback(
        sourceKey: String,
        recordConfigUrl: String = "",
    ): Pair<TvBoxSite, String>? {
        // 内置播放线路（panda_xxx）：不依赖接口配置，直接返回内置采集站。
        // 豆瓣条目点开播过的片会以这些 key 落到收藏/历史里，回放靠这条命中
        com.ican.tvplay.data.remote.PandaRoutes.siteOf(sourceKey)?.let { return it to "" }
        val currentUrl = settingsRepository.configUrl.value
        // 记录与当前就是同一份配置（或老数据没有配置信息）时，才允许用「已加载站点」快路径：
        // 两份配置可能都有同名 key 的站点，先命中加载态会把别的站的 api 拿来播
        val sameConfig = recordConfigUrl.isBlank() || recordConfigUrl == currentUrl
        if (sameConfig) loadedSiteFor(sourceKey)?.let { return it }
        // ① 记录属于另一份接口配置：只切配置链接，**不动首页站源（settings.siteKey）**。
        //    切完在新配置里按记录的 sourceKey 取站点给播放页用即可；
        //    首页继续按它自己选中的站源（若是默认档则由 loadHomeSite 自动挑），
        //    不会因为点了别的站的视频就把首页站源顶成那个站。
        if (recordConfigUrl.isNotBlank() && recordConfigUrl != currentUrl) {
            if (!switchConfigUrl(recordConfigUrl)) return null
            return siteInCurrentConfig(sourceKey) ?: loadedSiteFor(sourceKey)
        }
        // ② 当前配置就是记录所属配置（或老数据没有配置信息）：原地解析，零切换
        siteInCurrentConfig(sourceKey)?.let { return it }
        if (recordConfigUrl.isNotBlank() || sourceKey.isBlank()) return null
        // ③ 老记录（没存配置链接）：逐份探测别的接口链接，命中就只切配置链接再播
        val found = findSiteInOtherConfigs(sourceKey, currentUrl) ?: return null
        if (!switchConfigUrl(found.configUrl)) return null
        return found.site to found.jarSpec
    }

    /** 只读探测：在除 [excludeUrl] 之外的已保存接口链接里找 [sourceKey] 所属配置。不切换、不改当前缓存。 */
    suspend fun findSiteInOtherConfigs(sourceKey: String, excludeUrl: String): CrossConfigSite? {
        if (sourceKey.isBlank()) return null
        for (url in settingsRepository.configUrlHistory.value) {
            if (url == excludeUrl) continue
            val config = apiClient.probeConfig(url) ?: continue
            val site = config.sites.firstOrNull { it.key == sourceKey } ?: continue
            return CrossConfigSite(url, site, jarSpecOf(site, config))
        }
        return null
    }

    /** 跨配置找到的站点：所属配置链接 + 站点 + 该配置下的 spider jar */
    data class CrossConfigSite(
        val configUrl: String,
        val site: TvBoxSite,
        val jarSpec: String,
    )

    /** 在当前配置里找站点（先内存缓存、再必要时下载一次）；找不到返回 null */
    private suspend fun siteInCurrentConfig(sourceKey: String): Pair<TvBoxSite, String>? {
        val configUrl = settingsRepository.configUrl.value
        if (configUrl.isBlank()) return null
        com.ican.tvplay.data.remote.VodApiClient.cachedSite(configUrl, sourceKey)?.let { return it }
        val config = apiClient.loadConfig(configUrl) ?: return null
        val site = config.sites.firstOrNull { it.key == sourceKey } ?: return null
        return site to jarSpecOf(site, config)
    }

    /** spider 站要带 jar：站点自己声明了用站点的，否则用配置级的 spider */
    private fun jarSpecOf(site: TvBoxSite, config: TvBoxConfig): String =
        if (site.isSpider()) site.jar.ifBlank { config.spider } else ""

    suspend fun search(query: String): List<Video> {
        ensureLoaded()
        val key = query.trim()
        if (key.isEmpty()) return emptyList()
        val loaded = _currentSite.value ?: return emptyList()
        val items = if (loaded.site.isSpider()) {
            val spider = currentSpider ?: return emptyList()
            val json = spiderManager.searchContent(spider, key, quick = true)
            parseList(json)
        } else {
            apiClient.search(loaded.site, key)
        }
        return items.map {
            it.toVideo(VideoCategory(id = "", name = it.typeName.ifBlank { "未知" }))
        }
    }

    /**
     * 执行当前站点的 action 卡片操作（fongmi SiteApi.action 同款）：
     * spider 站调 jar 的 action()（jar 内部弹扫码/输入流程）。
     * 返回 JSON 中的 msg 供 Toast，空串表示无提示。
     */
    suspend fun executeSiteAction(action: String): String {
        val loaded = _currentSite.value ?: return ""
        if (!loaded.site.isSpider()) return ""
        val spider = currentSpider
            ?: spiderManager.getSpider(loaded.site, loaded.jarSpec)
            ?: return ""
        val jsonStr = spiderManager.action(spider, action)
        if (jsonStr.isBlank()) return ""
        return runCatching {
            rawJson.parseToJsonElement(jsonStr).jsonObject["msg"]?.jsonPrimitive?.content.orEmpty()
        }.getOrDefault("")
    }

    /**
     * 播放前调用：spider 站经 playerContent 解析真实 URL（可能带 header）；
     * HTTP 站直接返回原 url。flag 为所选线路标识，缺省用视频首源。
     */
    suspend fun resolvePlaySource(
        video: Video,
        episode: Episode,
        flag: String? = null,
        qualityPosition: Int = -1,
    ): PlaySource {
        val loaded = _currentSite.value ?: return PlaySource(episode.playUrl)
        // 站点级 header（fongmi Site.header）：HTTP 站直接拉流也要带上，否则防盗链站 403/空
        val siteHeaders = loaded.site.headerMap()
        if (!loaded.site.isSpider()) {
            // type=4：播放地址要再经 api?play=&flag= 换一次（fongmi loadPlayerContent type 4 分支）
            if (loaded.site.type == 4) {
                val json = apiClient.playerContentHttp(
                    loaded.site,
                    flag?.takeIf { it.isNotBlank() } ?: video.playFrom,
                    episode.playUrl,
                )
                if (!json.isNullOrBlank()) {
                    val content = parsePlayerContent(json, episode.playUrl, siteHeaders, qualityPosition)
                    if (content.url.isNotBlank()) return content
                }
            }
            return PlaySource(episode.playUrl, siteHeaders)
        }
        val spider = currentSpider ?: return PlaySource(episode.playUrl, siteHeaders)
        val resolvedFlag = flag?.takeIf { it.isNotBlank() }
            ?: video.playFrom.ifBlank { loaded.site.key }
        val json = spiderManager.playerContent(spider, resolvedFlag, episode.playUrl)
        if (json.isBlank()) return PlaySource(episode.playUrl, siteHeaders)
        return parsePlayerContent(json, episode.playUrl, siteHeaders, qualityPosition)
    }

    /**
     * 解析 playerContent 返回的 JSON → 可播放地址 + 请求头。
     * 对齐 fongmi Result：url 支持字符串/扁平数组/values 对象（[parsePlayerUrl]），
     * header 为站点 header 与返回 header 的并集（返回的优先）。
     */
    private suspend fun parsePlayerContent(
        json: String,
        fallbackUrl: String,
        siteHeaders: Map<String, String>,
        qualityPosition: Int = -1,
    ): PlaySource {
        return runCatching {
            val obj = rawJson.parseToJsonElement(json).jsonObject
            // fongmi Result.Url：全部画质 + 当前 position（切画质时由调用方指定）
            val qualities = com.ican.tvplay.data.remote.parsePlayerQualities(obj["url"])
            val pos = (if (qualityPosition >= 0) qualityPosition else com.ican.tvplay.data.remote.parsePlayerPosition(obj["url"]))
                .coerceIn(0, (qualities.size - 1).coerceAtLeast(0))
            val rawUrl = com.ican.tvplay.data.remote.parsePlayerUrl(obj["url"], pos).ifBlank { fallbackUrl }
            val headers = siteHeaders.toMutableMap()
            obj["header"]?.let { el ->
                runCatching {
                    when (el) {
                        is kotlinx.serialization.json.JsonObject -> el.entries.forEach { (k, v) ->
                            (v as? kotlinx.serialization.json.JsonPrimitive)?.let { h -> headers[k] = h.content }
                        }
                        is kotlinx.serialization.json.JsonArray -> el.mapNotNull {
                            (it as? kotlinx.serialization.json.JsonPrimitive)?.content
                        }.forEach { line ->
                            val idx = line.indexOf(':')
                            if (idx > 0) headers[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
                        }
                        else -> Unit
                    }
                }
            }
            val parse = obj["parse"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            val jx = obj["jx"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            Log.d(REPO_TAG, "playerContent url=${rawUrl.take(120)} parse=$parse jx=$jx headers=${headers.keys}")
            // parse=1/2 或 jx=1 → 需 jx 解析（很多 spider 返回的是解析页 URL 而非真实流）
            val needParse = JxParser.needsParse(rawUrl, parse, jx)
            val finalUrl = if (needParse) {
                JxParser.resolve(rawUrl, headers).ifBlank { rawUrl }
            } else {
                rawUrl
            }
            // 站点提示文案（fongmi Result.msg）：非空说明这次没给出可用地址
            val msg = obj["msg"]?.let { el ->
                runCatching { el.jsonPrimitive.content }.getOrNull()
            }?.trim().orEmpty()
            PlaySource(
                url = finalUrl.ifBlank { fallbackUrl },
                headers = headers,
                qualities = qualities,
                qualityPosition = pos,
                msg = msg,
                needParse = needParse,
            )
        }.onFailure { Log.e(REPO_TAG, "parse playerContent fail", it) }
            .getOrDefault(PlaySource(fallbackUrl, siteHeaders))
    }

    // ---- 内部：按站点类型分发数据加载 ----

    private suspend fun loadCategoryVideos(
        loaded: LoadedSite,
        cat: VideoCategory,
        page: Int,
        refresh: Boolean = false,
        /** 分类筛选项；非默认条件时绕开首页缓存（筛选结果与站点默认列表不同源，混用会互相覆盖） */
        extend: Map<String, String> = emptyMap(),
    ): List<Video> = loadCategoryPage(loaded, cat, page, refresh, extend).videos

    /** 同 [loadCategoryVideos]，额外带回总页数供触底分页判断（fongmi Result.getPageCount） */
    private suspend fun loadCategoryPage(
        loaded: LoadedSite,
        cat: VideoCategory,
        page: Int,
        refresh: Boolean = false,
        extend: Map<String, String> = emptyMap(),
    ): VideoPage {
        // 与站点默认等价的筛选（含站点 init 与空表）视为「默认态」，仍可走首屏缓存；
        // 其余条件绕开缓存与落盘，真发一次 categoryContent。
        val isDefaultExtend = extend == cat.defaultExtend()
        // 首页第一页走内存缓存（只有真正访问过的分类才在里面）；翻页不缓存。
        val result = if (page == 1 && isDefaultExtend) {
            val key = "${loaded.site.key}|${cat.id}"
            // 空结果不入缓存：spider 未就绪 / 网络异常时取到空列表若被缓存，
            // 之后首页会一直命中空缓存（历史 bug：首次启动首页没有视频卡片）
            val cached = if (refresh) null else homeCache[key]
            if (cached != null) {
                // 缓存里只有卡片、没有 pageCount：按 fongmi 语义传 0（可继续翻页，
                // 真翻到底时下一页返回空再停），不影响首屏秒开
                VideoPage(cached, 0)
            } else {
                fetchCategoryVideos(loaded, cat, page, extend, refresh).also {
                    if (it.videos.isNotEmpty()) {
                        homeCache[key] = it.videos
                        // 按需落盘：只把真正加载成功的分类写盘（不额外发请求），供下次冷启动秒出
                        schedulePersistHomeCache(loaded.site.key)
                    }
                }
            }
        } else {
            fetchCategoryVideos(loaded, cat, page, extend, refresh)
        }
        Log.d(
            REPO_TAG,
            "category[${cat.id}] page=$page n=${result.videos.size} pageCount=${result.pageCount} " +
                result.videos.take(8).joinToString { "${it.title}(${it.id})${if (it.isFolder) "[dir]" else ""}" },
        )
        return result
    }

    private suspend fun fetchCategoryVideos(
        loaded: LoadedSite,
        cat: VideoCategory,
        /** 页码，从 1 开始（fongmi CustomScroller 同款） */
        page: Int = 1,
        /** 分类筛选项（fongmi Filter.key → 选中值）；空表 = 站点默认列表 */
        extend: Map<String, String> = emptyMap(),
        /** 下拉刷新：豆瓣内置分类丢弃已缓存的分页游标重取 */
        force: Boolean = false,
    ): VideoPage {
        // 「推荐」是虚拟分类，卡片只来自 homeContent 本地缓存；缓存未命中就返回空，绝不发 categoryContent
        if (cat.id == HOME_REC_CATEGORY_ID) return VideoPage(emptyList(), 0)
        // 豆瓣内置站源的分类（douban_<key>）：走豆瓣频道数据源，支持上滑分页与类型/地区/年份筛选
        if (DoubanChannels.keyOfCategoryId(cat.id) != null) {
            return loadDoubanCategoryPage(cat, page, force = force && page == 1, extend = extend)
        }
        return if (loaded.site.isSpider()) {
            // 冷启动时「配置+分类」先由磁盘缓存恢复，spider 仍在后台加载（[ensureLoaded] 网络刷新）。
            // 此时直接取会拿到空列表，历史上还会把空列表写进缓存与磁盘 → 之后每次启动首页都空白。
            // 这里等启动刷新（持 loadMutex）走完再取，spider 就绪后正常返回数据
            val spider = currentSpider ?: run {
                loadMutex.withLock { }
                currentSpider
            } ?: return VideoPage(emptyList(), 0)
            val json = spiderManager.categoryContent(spider, cat.id, page, filter = true, extend = extend)
            val (items, pageCount) = parsePage(json)
            VideoPage(items.map { it.toVideo(cat) }, pageCount)
        } else {
            val result = apiClient.categoryVideos(loaded.site, cat.id, page)
            VideoPage(result.list.map { it.toVideo(cat) }, result.pageCount)
        }
    }

    /** 并发预下载全部站点 spider jar（fongmi 式：导入配置后即预热，后续搜索/详情/播放零首次开销） */
    suspend fun prewarmJars() {
        val url = settingsRepository.configUrl.value
        if (url.isBlank()) return
        val config = apiClient.loadConfig(url) ?: return
        val specs = config.sites.filter { it.isSpider() }.map { it.jar.ifBlank { config.spider } }
        spiderManager.prewarmJars(specs)
    }

    /**
     * 冷启动单独预热「玩偶哥哥」spider：该站首次 detailContent 要叠加 jar 加载 + spider 初始化
     * + 网盘多次跳转，常超过播放页 15s 详情超时（超时后底层请求仍在跑，重试才进得去）。
     * 启动时后台完成实例化与初始化，首次点击进入即可复用已初始化的 spider。
     * 仅初始化该站（api 含 Wogg 或名称含「玩偶」），其他站点保持按需加载。
     */
    suspend fun prewarmWoggSpider() = withContext(Dispatchers.IO) {
        val url = settingsRepository.configUrl.value
        if (url.isBlank()) return@withContext
        runCatching {
            val config = apiClient.loadConfig(url) ?: return@withContext
            val site = config.sites.firstOrNull {
                it.isSpider() && (it.api.contains("Wogg", ignoreCase = true) || it.name.contains("玩偶"))
            } ?: return@withContext
            spiderManager.getSpider(site, site.jar.ifBlank { config.spider })
        }.onFailure { Log.w(REPO_TAG, "prewarmWoggSpider failed", it) }
    }

    /**
     * 流式首页分区：每个分类加载完成立即推送一次累积列表（fongmi 式边加载边显示），
     * 快分类先上屏，不被慢分类拖住。缓存命中时几乎瞬时全部推送。
     */
    fun homeSectionsFlow(categoryId: String?): Flow<List<Pair<VideoCategory, List<Video>>>> = flow {
        ensureLoaded()
        val loaded = _currentSite.value ?: return@flow
        val cats = _categories.value
        if (cats.isEmpty()) return@flow
        val target = if (categoryId == null) cats else listOfNotNull(cats.firstOrNull { it.id == categoryId })
        if (target.isEmpty()) return@flow

        val channel = kotlinx.coroutines.channels.Channel<Pair<VideoCategory, List<Video>>>(
            kotlinx.coroutines.channels.Channel.UNLIMITED,
        )
        coroutineScope {
            // 生产者：全部分类并行加载
            launch {
                target.map { cat -> launch { channel.send(cat to loadCategoryVideos(loaded, cat, page = 1)) } }
                    .joinAll()
                channel.close()
            }
            // 消费：到达即累积发射（emit 在 flow 协程内，合法）
            val acc = ArrayList<Pair<VideoCategory, List<Video>>>(target.size)
            for (entry in channel) {
                acc.add(entry)
                emit(acc.toList())
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun fetchDetail(loaded: LoadedSite, vodId: String): VodItem? {
        return if (loaded.site.isSpider()) {
            val spider = currentSpider ?: return null
            val json = spiderManager.detailContent(spider, listOf(vodId))
            parseList(json).firstOrNull()
        } else {
            apiClient.detail(loaded.site, vodId)
        }
    }

    /** spider homeContent / categoryContent / searchContent 返回 JSON 中的 list 数组 */
    private fun parseList(json: String): List<VodItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = rawJson.parseToJsonElement(json).jsonObject
            val arr = root["list"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                runCatching { rawJson.decodeFromJsonElement(VodItem.serializer(), el) }
                    // 单条解码失败不再静默丢掉（网盘文件夹丢了就点不进去），
                    // 打日志 + 按字段宽松兜底，保证条目不缺
                    .onFailure {
                        Log.e(REPO_TAG, "parseList item fail: ${el.toString().take(400)}", it)
                        Log.d(REPO_TAG, "parseList item json=${el.toString().take(400)}")
                    }
                    .getOrElse { lenientVodItem(el) }
            }
        }.onFailure { Log.e(REPO_TAG, "parseList fail", it) }.getOrDefault(emptyList())
    }

    /** spider JSON 的 list + pagecount（对齐 fongmi Result.getPageCount：0 = 未给出，可一直翻） */
    private fun parsePage(json: String): Pair<List<VodItem>, Int> {
        if (json.isBlank()) return emptyList<VodItem>() to 0
        val pageCount = runCatching {
            rawJson.parseToJsonElement(json).jsonObject["pagecount"]
                ?.toString()?.trim('"')?.toIntOrNull() ?: 0
        }.getOrDefault(0)
        return parseList(json) to pageCount
    }

    /** 兜底解析：严格解码失败时逐字段宽松取值，避免整条被丢弃 */
    private fun lenientVodItem(el: JsonElement): VodItem? {
        val obj = el as? JsonObject ?: return null
        fun s(key: String) = (obj[key] as? JsonPrimitive)?.content.orEmpty()
        return VodItem(
            vodId = s("vod_id"),
            vodName = s("vod_name"),
            vodPic = s("vod_pic"),
            vodRemarks = s("vod_remarks"),
            vodYear = s("vod_year"),
            vodArea = s("vod_area"),
            vodDirector = s("vod_director"),
            vodActor = s("vod_actor"),
            vodContent = s("vod_content"),
            vodPlayFrom = s("vod_play_from"),
            vodPlayUrl = s("vod_play_url"),
            typeName = s("type_name"),
            action = s("action"),
            vodTag = s("vod_tag"),
            cate = obj["cate"],
            style = obj["style"],
            land = (obj["land"] as? JsonPrimitive)?.content?.toIntOrNull(),
            circle = (obj["circle"] as? JsonPrimitive)?.content?.toIntOrNull(),
            ratio = (obj["ratio"] as? JsonPrimitive)?.content?.toDoubleOrNull(),
        )
    }

    /**
     * spider homeContent 返回 JSON 中的 class 数组。
     * 对齐 fongmi bean/Class 的字段容错：type_id 可写成 id、type_name 可写成 name（用 @SerializedName alternate 的原意），
     * 并保留 land/circle/ratio/style —— 这些是「分类自带卡片样式」，fongmi 用它决定该分类的卡片形状。
     */
    private fun parseClasses(json: String): List<VodClass> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = rawJson.parseToJsonElement(json).jsonObject
            val arr = root["class"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                fun s(vararg keys: String): String = keys.firstNotNullOfOrNull { k ->
                    (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
                }.orEmpty()
                VodClass(
                    typeId = s("type_id", "id"),
                    typeName = s("type_name", "name"),
                    typeFlag = s("type_flag"),
                    style = obj["style"],
                    land = (obj["land"] as? JsonPrimitive)?.content?.toIntOrNull(),
                    circle = (obj["circle"] as? JsonPrimitive)?.content?.toIntOrNull(),
                    ratio = (obj["ratio"] as? JsonPrimitive)?.content?.toDoubleOrNull(),
                )
            }
        }.onFailure { Log.e(REPO_TAG, "parseClasses fail", it) }.getOrDefault(emptyList())
    }

    /**
     * homeContent 根级 `filters` 解析（对齐 fongmi gson/FilterAdapter）：
     * 结构是 `{ type_id: [ {key,name,init,value:[{n,v}]} ] }`，某个 type_id 也可能直接给单个对象而不是数组。
     * 返回值只保留 value 非空的维度，避免面板出现点了没反应的空行。
     */
    private fun parseFilters(json: String): Map<String, List<VideoFilter>> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val root = rawJson.parseToJsonElement(json).jsonObject
            val obj = root["filters"] as? JsonObject ?: return emptyMap()
            buildMap {
                obj.forEach { (typeId, el) ->
                    val list = when (el) {
                        is JsonArray -> el.mapNotNull { parseFilter(it) }
                        is JsonObject -> listOfNotNull(parseFilter(el))
                        else -> emptyList()
                    }.filter { it.key.isNotBlank() && it.value.isNotEmpty() }
                    if (list.isNotEmpty()) put(typeId, list)
                }
            }
        }.onFailure { Log.e(REPO_TAG, "parseFilters fail", it) }.getOrDefault(emptyMap())
    }

    private fun parseFilter(el: JsonElement): VideoFilter? {
        val obj = el as? JsonObject ?: return null
        val values = (obj["value"] as? JsonArray).orEmpty().mapNotNull { v ->
            val vo = v as? JsonObject ?: return@mapNotNull null
            VideoFilterValue(
                n = (vo["n"] as? JsonPrimitive)?.content.orEmpty(),
                v = (vo["v"] as? JsonPrimitive)?.content.orEmpty(),
            )
        }
        return VideoFilter(
            key = (obj["key"] as? JsonPrimitive)?.content.orEmpty(),
            name = (obj["name"] as? JsonPrimitive)?.content.orEmpty(),
            init = (obj["init"] as? JsonPrimitive)?.content,
            value = values,
        )
    }

    /**
     * 分类的「站点默认筛选」（对齐 fongmi：进分类时用各维度声明的 init 作为默认 extend）。
     * 没声明 init 的维度不出现在返回表里，等于该维度不传。
     */
    fun defaultExtend(categoryId: String): Map<String, String> =
        _categories.value.firstOrNull { it.id == categoryId }?.defaultExtend().orEmpty()

    private fun VideoCategory.defaultExtend(): Map<String, String> =
        filters.mapNotNull { f ->
            f.init?.takeIf { it.isNotBlank() }?.let { f.key to it }
        }.toMap()

    /** 分类模型映射：带上 fongmi Class.getStyle 的卡片样式（分类自己声明的样式优先于站点样式之外的那一层） */
    private fun VodClass.toCategory(filters: List<VideoFilter>? = null): VideoCategory {
        val st = cardStyle()
        return VideoCategory(
            id = typeId,
            name = typeName,
            typeFlag = typeFlag,
            cardStyleType = st?.normalizedType().orEmpty(),
            cardStyleRatio = st?.effectiveRatio() ?: 0f,
            filters = filters.orEmpty(),
        )
    }

    /** 把采集站返回的 VodItem 映射为项目 Video 模型 */    private fun VodItem.toVideo(category: VideoCategory, withEpisodes: Boolean = false): Video {
        val playSources = if (withEpisodes && vodPlayUrl.isNotBlank()) {
            parsePlayLines(vodPlayFrom, vodPlayUrl)
        } else {
            emptyList()
        }
        val firstPlayFrom = vodPlayFrom.split("$$$").firstOrNull()?.trim().orEmpty()
        return Video(
            id = vodId,
            title = vodName,
            cover = vodPic,
            categoryId = category.id,
            categoryName = if (typeName.isNotBlank()) typeName else category.name,
            year = vodYear.toIntOrNull() ?: 0,
            rating = vodRemarks,
            region = vodArea,
            director = vodDirector.trim(),
            actor = vodActor.trim(),
            description = vodContent.trim(),
            tags = emptyList(),
            episodes = playSources.firstOrNull()?.episodes.orEmpty(),
            playFrom = firstPlayFrom,
            playSources = playSources,
            action = action,
            // 目录判定对齐 fongmi Vod.isFolder()：vod_tag == "folder"/"cover" 或带 cate 目录元数据
            isFolder = isFolderItem(),
            // cover 类型目录用横版宽卡渲染（OK猫 flag '2'）
            isCoverFolder = isCoverItem(),
            // 条目自带样式（fongmi Vod.getStyle）：优先 style 字段，其次 land/circle/ratio 折算
            cardStyleType = (style?.let { parseStyle(it) } ?: styleOf(land, circle, ratio))?.normalizedType().orEmpty(),
            cardStyleRatio = (style?.let { parseStyle(it) } ?: styleOf(land, circle, ratio))?.effectiveRatio() ?: 0f,
            updatedAt = vodTime.trim(),
        )
    }

    /**
     * 解析 vod_play_from / vod_play_url（逐条照抄 fongmi bean/Flag.setEpisodes）：
     * ① 多线路用 $$$ 分隔，两串一一对应；
     * ② 单线路内选集用 # 分隔（整串没有 # 时整串就是唯一一集）；
     * ③ 每集按首个 $ 切成「集名$地址」，地址里允许再出现 $（因此只切 2 段）；
     * ④ 没有 $ 的段落 fongmi 不丢弃，按「第N集 + 整段作为地址」保留 —— 之前我们会把它漏掉；
     * ⑤ 完全相同的选集去重。
     */
    private fun parsePlayLines(playFrom: String, playUrl: String): List<PlayLine> {
        val flags = playFrom.split("$$$").map { it.trim() }
        val urlGroups = playUrl.split("$$$")
        return urlGroups.mapIndexedNotNull { groupIndex, group ->
            val segments = if (group.contains("#")) group.split("#") else listOf(group)
            val episodes = mutableListOf<Episode>()
            segments.forEachIndexed { index, segment ->
                val pair = segment.split("$", limit = 2)
                val title = pair.getOrNull(0)?.trim().orEmpty()
                val url = if (pair.size > 1) pair[1].trim() else segment.trim()
                if (url.isEmpty()) return@forEachIndexed
                val episode = Episode(
                    index = index,
                    title = title.ifBlank { "第${index + 1}集" },
                    playUrl = url,
                )
                if (episodes.none { it.playUrl == episode.playUrl }) episodes.add(episode)
            }
            if (episodes.isEmpty()) return@mapIndexedNotNull null
            val flag = flags.getOrNull(groupIndex)?.takeIf { it.isNotBlank() }
                ?: "线路${groupIndex + 1}"
            PlayLine(flag = flag, episodes = episodes)
        }
    }
}

/** 首页磁盘缓存：单个分类的首屏视频列表 */
@kotlinx.serialization.Serializable
private data class HomeDiskSection(
    val catId: String,
    val catName: String,
    val videos: List<Video>,
)

/** 首页磁盘缓存：冷启动秒出上次数据（进程被杀后内存缓存丢失，磁盘不丢） */
@kotlinx.serialization.Serializable
private data class HomeDiskCache(
    val siteKey: String,
    val updatedAt: Long,
    val sections: List<HomeDiskSection>,
)

/**
 * 一页分类 / 网盘目录列表（触底分页用）：
 * [pageCount] = 站源给出的总页数，0 表示未给出（fongmi 语义：可一直翻，直到某页返回空）。
 */
data class VideoPage(
    val videos: List<Video>,
    val pageCount: Int = 0,
)
