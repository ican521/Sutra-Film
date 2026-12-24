package com.ican.tvplay.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ican.tvplay.data.BUILTIN_DOUBAN_SITE
import com.ican.tvplay.data.BUILTIN_DOUBAN_SITE_KEY
import com.ican.tvplay.data.PlaySource
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.remote.DoubanHit
import com.ican.tvplay.data.remote.DoubanRoutePlay
import com.ican.tvplay.data.remote.DoubanSearchSource
import com.ican.tvplay.data.remote.SpiderManager
import com.ican.tvplay.data.remote.TvBoxConfig
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodApiClient
import com.ican.tvplay.data.remote.VodItem
import com.ican.tvplay.ui.components.siteShortName
import com.ican.tvplay.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 跨站源搜索 ViewModel：
 * - 直接使用 VodApiClient / SpiderManager 绕过 VideoRepository 的单站点 currentSite 状态
 * - 一次性加载配置里全部可用站点，并行搜索关键词
 * - selectedIndex = -1 表示「全部」站源合并视图；0..N 表示选中的具体站源
 */
class MultiSourceSearchViewModel(appContext: Context) : ViewModel() {

    private val apiClient = VodApiClient()
    private val spiderManager = SpiderManager(appContext.applicationContext)
    private val settings = SettingsRepository(appContext.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val TAG = "MultiSourceSearch"
        const val ALL_SITES_INDEX = -1
    }

    /** 条目：一个站点 + 它的 jarSpec + 搜索结果视频列表 */
    data class SiteEntry(
        val site: TvBoxSite,
        val jarSpec: String,
        val videos: List<Video>,
    )

    /** 展示用条目：Video + 它来自哪个站源（全部视图下每条视频独立带站源标签） */
    data class DisplayVideo(
        val video: Video,
        val siteName: String,
        val siteKey: String,
    )

    private val _sites = MutableStateFlow<List<SiteEntry>>(emptyList())
    val sites: StateFlow<List<SiteEntry>> = _sites.asStateFlow()

    /** 站源总数（用于左侧「全部」条目显示总条数） */
    val totalVideoCount: Int get() = _sites.value.sumOf { it.videos.size }

    /** 普通卡片列数覆盖（横屏 / 竖屏；null = 默认自适应）—— 与首页、收藏页共用同一份设置 */
    val posterColumnsLandscape: StateFlow<Int?> = settings.posterColumnsLandscape
    val posterColumnsPortrait: StateFlow<Int?> = settings.posterColumnsPortrait

    /** 网格布局大小（小/中/大），与首页同一份设置 */
    val homeLayoutSize: StateFlow<com.ican.tvplay.data.HomeLayoutSize> = settings.homeLayoutSize

    private val _selectedIndex = MutableStateFlow(ALL_SITES_INDEX)
    val selectedIndex: StateFlow<Int> = _selectedIndex.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /**
     * 结果卡片样式（竖版海报网格 / 长条形横卡），落盘于 SettingsRepository，
     * 由结果页右上角切换钮写入，重启后保持。
     */
    val cardStyle: StateFlow<com.ican.tvplay.data.SearchCardStyle> = settings.searchCardStyle

    fun toggleCardStyle() {
        settings.setSearchCardStyle(
            if (cardStyle.value == com.ican.tvplay.data.SearchCardStyle.WIDE) {
                com.ican.tvplay.data.SearchCardStyle.POSTER
            } else {
                com.ican.tvplay.data.SearchCardStyle.WIDE
            },
        )
    }

    /** 显示的视频（带站源信息） */
    private val _displayVideos = MutableStateFlow<List<DisplayVideo>>(emptyList())
    val displayVideos: StateFlow<List<DisplayVideo>> = _displayVideos.asStateFlow()

    fun selectSite(index: Int) {
        _selectedIndex.value = index
        refreshDisplay(index)
    }

    private fun refreshDisplay(index: Int) {
        _displayVideos.value = if (index == ALL_SITES_INDEX) {
            _sites.value.flatMap { entry ->
                entry.videos.map { v ->
                    DisplayVideo(
                        video = v,
                        siteName = siteShortName(entry.site.name, entry.site.key),
                        siteKey = entry.site.key,
                    )
                }
            }
        } else {
            _sites.value.getOrNull(index)?.let { entry ->
                entry.videos.map { v ->
                    DisplayVideo(
                        video = v,
                        siteName = siteShortName(entry.site.name, entry.site.key),
                        siteKey = entry.site.key,
                    )
                }
            }.orEmpty()
        }
    }

    /**
     * 是否已有该关键词的有效搜索结果：播放页返回本页时用于跳过重复搜索，
     * 避免清空列表导致重新加载与滚动位置丢失
     */
    fun hasResultsFor(keyword: String): Boolean {
        val key = keyword.trim()
        return key.isNotEmpty() && _query.value == key && (_sites.value.isNotEmpty() || _loading.value)
    }

    /**
     * 跨全部站点并行搜索，结果流式上屏：每个站点一返回立即合入列表（fongmi 式"边搜边出"），
     * 慢站/坏站不拖住其他站点结果的展示。
     */
    fun searchAll(keyword: String) {
        val key = keyword.trim()
        _query.value = key
        if (key.isEmpty()) {
            _sites.value = emptyList()
            _displayVideos.value = emptyList()
            return
        }
        // 记录搜索历史（搜索首页提交 / 结果页改词搜索都会走这里）
        settings.addSearchHistory(key)

        viewModelScope.launch {
            _loading.value = true
            _sites.value = emptyList()
            _displayVideos.value = emptyList()
            _selectedIndex.value = ALL_SITES_INDEX
            try {
                val configUrl = settings.configUrl.value
                // 配置链接可能为空：内置豆瓣一路独立跑，配置站搜索仅在有配置时进行
                var config: TvBoxConfig? = null
                var validSites: List<TvBoxSite> = emptyList()
                if (configUrl.isNotBlank()) {
                    config = apiClient.loadConfig(configUrl)
                    // fongmi 同款：过滤在站源选择弹窗里被关掉「参与搜索」的站点
                    validSites = config?.sites.orEmpty().filter {
                        (it.isSpider() || it.api.startsWith("http")) && settings.isSiteSearchable(it)
                    }
                }

                // 收集协程：站点结果到达即合并上屏（单线程合并，避免并发写丢条目）
                val channel = kotlinx.coroutines.channels.Channel<SiteEntry>(kotlinx.coroutines.channels.Channel.UNLIMITED)
                val collector = launch {
                    for (entry in channel) {
                        // 内置豆瓣伪站源固定置顶（紧随「全部」），配置站按到达顺序追加
                        _sites.value = if (entry.site.key == BUILTIN_DOUBAN_SITE_KEY) {
                            listOf(entry) + _sites.value
                        } else {
                            _sites.value + entry
                        }
                        val sel = _selectedIndex.value
                        // 全部视图：每到一个站源即刷新合并列表（流式上屏）；单站视图：仅选中站点到达时刷新
                        if (sel == ALL_SITES_INDEX || _sites.value.getOrNull(sel)?.site?.key == entry.site.key) {
                            refreshDisplay(sel)
                        }
                    }
                }

                val jobs = mutableListOf<kotlinx.coroutines.Job>()

                // 配置站并行搜索
                jobs += validSites.map { site ->
                    launch(Dispatchers.IO) {
                        val jarSpec = if (site.isSpider()) site.jar.ifBlank { config?.spider.orEmpty() } else ""
                        val vodItems = runCatching {
                            if (site.isSpider()) {
                                val spider = spiderManager.getSpider(site, jarSpec)
                                if (spider != null) {
                                    val json = spiderManager.searchContent(spider, key, quick = true)
                                    parseVodListJson(json)
                                } else emptyList()
                            } else {
                                apiClient.search(site, key)
                            }
                        }.onFailure { Log.e(TAG, "search site=${site.name} fail", it) }
                            .getOrDefault(emptyList())

                        if (vodItems.isNotEmpty()) {
                            channel.send(SiteEntry(site, jarSpec, vodItems.map { it.toVideo() }))
                        }
                    }
                }

                // 内置豆瓣独立一路：不依赖配置链接，无站源也能搜
                jobs += launch(Dispatchers.IO) {
                    val hits = runCatching { DoubanSearchSource.search(key) }
                        .onFailure { Log.e(TAG, "search builtin douban fail", it) }
                        .getOrDefault(emptyList())
                    if (hits.isNotEmpty()) {
                        channel.send(SiteEntry(BUILTIN_DOUBAN_SITE, "", hits.map { it.toVideo() }))
                    }
                }

                jobs.joinAll()
                channel.close()
                collector.join()
            } finally {
                _loading.value = false
            }
        }
    }
    /**
     * 选中站点后拉取完整详情（带 episodes / playSources），用于进入播放页
     */
    suspend fun getDetail(siteKey: String, videoId: String): Video? =
        withContext(Dispatchers.IO) {
            val entry = _sites.value.firstOrNull { it.site.key == siteKey }
                ?: return@withContext null
            val item = runCatching {
                if (entry.site.isSpider()) {
                    val spider = spiderManager.getSpider(entry.site, entry.jarSpec)
                    if (spider != null) {
                        val json = spiderManager.detailContent(spider, listOf(videoId))
                        parseVodListJson(json).firstOrNull()
                    } else null
                } else {
                    apiClient.detail(entry.site, videoId)
                }
            }.getOrNull()
            item?.toVideo(withEpisodes = true)?.copy(
                sourceName = siteShortName(entry.site.name, entry.site.key),
            )
        }

    /** 按 siteKey 查站点条目（播放页延迟解析需要 site + jarSpec） */
    fun siteEntry(siteKey: String): SiteEntry? = _sites.value.firstOrNull { it.site.key == siteKey }

    // 原「点击卡片预取详情（prefetchDetail）」已移除：网盘类 jar 的 detailContent 失败时会
    // 反射拿到栈顶 Activity 并 finish()，搜索页预取 + 播放页补拉会连关两个 Activity，
    // 首页宿主 MainActivity 被第二次关掉直接回桌面。与 fongmi 一致，详情只由播放页拉一次。

    /**
     * 执行指定站点 action 卡片的 jar 操作（fongmi SiteApi.action 同款：网盘配置等），
     * 完成后主线程回调 msg（空串不提示）。
     */
    fun executeAction(siteKey: String, action: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val msg = runCatching {
                val entry = _sites.value.firstOrNull { it.site.key == siteKey } ?: return@runCatching ""
                if (!entry.site.isSpider()) return@runCatching ""
                val spider = spiderManager.getSpider(entry.site, entry.jarSpec) ?: return@runCatching ""
                val jsonStr = spiderManager.action(spider, action)
                if (jsonStr.isBlank()) ""
                else runCatching {
                    json.parseToJsonElement(jsonStr).jsonObject["msg"]?.jsonPrimitive?.content.orEmpty()
                }.getOrDefault("")
            }.getOrDefault("")
            withContext(Dispatchers.Main) { onDone(msg) }
        }
    }

    /**
     * 对指定站点解析播放地址：spider 走 playerContent + 可选 jx 解析，HTTP 直接返回原 URL
     */
    suspend fun resolvePlaySourceForSite(siteKey: String, playUrl: String, flag: String): PlaySource? =
        withContext(Dispatchers.IO) {
            val entry = _sites.value.firstOrNull { it.site.key == siteKey }
                ?: return@withContext null
            if (!entry.site.isSpider()) return@withContext PlaySource(playUrl)
            val spider = spiderManager.getSpider(entry.site, entry.jarSpec)
                ?: return@withContext PlaySource(playUrl)
            val jsonStr = spiderManager.playerContent(spider, flag.ifBlank { entry.site.key }, playUrl)
            if (jsonStr.isBlank()) return@withContext PlaySource(playUrl)
            runCatching {
                val obj = json.parseToJsonElement(jsonStr).jsonObject
                val rawUrl = obj["url"]?.jsonPrimitive?.content ?: playUrl
                val headers = mutableMapOf<String, String>()
                obj["header"]?.let { el ->
                    runCatching {
                        el.jsonObject.entries.forEach { (k, v) ->
                            headers[k] = v.jsonPrimitive.content
                        }
                    }
                }
                val parse = obj["parse"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val jx = obj["jx"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                Log.d(TAG, "playerContent rawUrl=$rawUrl parse=$parse jx=$jx")
                val finalUrl = if (com.ican.tvplay.data.remote.JxParser.needsParse(rawUrl, parse, jx)) {
                    com.ican.tvplay.data.remote.JxParser.resolve(rawUrl, headers).ifBlank { rawUrl }
                } else {
                    rawUrl
                }
                PlaySource(url = finalUrl.ifBlank { playUrl }, headers = headers)
            }.getOrNull()
        }

    // ========== 内部解析（共享工具 VodParse）==========

    private fun parseVodListJson(jsonStr: String): List<VodItem> =
        com.ican.tvplay.data.remote.VodParse.parseVodListJson(jsonStr)

    private fun VodItem.toVideo(withEpisodes: Boolean = false): Video =
        com.ican.tvplay.data.remote.VodParse.run { toVideo(withEpisodes) }

    /** 豆瓣搜索命中 → 卡片 Video：线路不在此取，播放页按 douban_ 前缀聚合内置线路 */
    private fun DoubanHit.toVideo(): Video = Video(
        id = DoubanRoutePlay.idOf(title),
        title = title,
        cover = poster,
        categoryId = "",
        categoryName = genre,
        year = year,
        rating = if (score > 0.0) String.format("%.1f", score) else "",
        region = region,
        description = description,
        tags = emptyList(),
        episodes = emptyList(),
        sourceName = "豆瓣",
        director = director,
        actor = actor,
    )
}
