package com.ican.tvplay.data.remote

import android.util.Log
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * 豆瓣卡片 → 内置线路的聚合播放（对齐熊猫「点豆瓣条目直接进线路播放」的体验）。
 *
 * 流程：拿片名并行搜全部内置线路（[PandaRoutes]）→ 每个命中的线路拉一次详情取选集
 * → 每个线路合成一条 [PlayLine]（flag = 线路短名，播放页「线路」chip 就是它）
 * → 返回一个可直接进播放页的 [Video]（playSources 已就绪，播放页不会再拉详情）。
 *
 * 播放地址不用再解析：内置线路都是 type=1 的纯 HTTP 采集站，`vod_play_url` 就是直链，
 * `VideoRepository.resolvePlaySource` 对非 spider/非 type=4 站点原样返回。
 */
object DoubanRoutePlay {

    private const val TAG = "DoubanRoutePlay"

    /** 共享一个 HTTP 客户端实例（内部连接池是进程级共享的） */
    private val api = VodApiClient()

    /** 每个线路返回的选集数上限（防止极端站一次吐几千集） */
    private const val MAX_EPISODES = 2000

    /** 聚合结果：可播放的合成影片 + 首条线路的站点信息（缓存进 Players 用） */
    data class Aggregated(
        val video: Video,
        val site: TvBoxSite,
        val siteKey: String,
        /** 命中了几条线路，供界面提示「共 3 条线路」 */
        val lineCount: Int,
    )

    /**
     * 按片名聚合。全部线路都没找到可播条目时返回 null。
     */
    suspend fun build(title: String): Aggregated? = withContext(Dispatchers.IO) {
        val keyword = title.trim()
        if (keyword.isBlank()) return@withContext null
        val sites = PandaRoutes.sites()
        if (sites.isEmpty()) return@withContext null

        val hits = coroutineScope {
            sites.map { site -> async { hitOf(site, keyword) } }.awaitAll()
        }.filterNotNull()
        if (hits.isEmpty()) {
            Log.w(TAG, "no route hit for $keyword")
            return@withContext null
        }

        // 保持 PandaRoutes 的优先级顺序（sites 已排序），线路 chip 也按这个顺序排
        val lines = hits.map { PlayLine(flag = PandaRoutes.shortName(it.site.name), episodes = it.episodes) }
        val first = hits.first()
        val cover = hits.firstOrNull { it.cover.isNotBlank() }?.cover.orEmpty()
        val video = Video(
            id = first.vodId,
            title = first.title.ifBlank { keyword },
            cover = cover,
            categoryId = "",
            categoryName = first.categoryName,
            year = first.year,
            // 卡片副标题位置（vod_remarks）：「更新至第X集」
            rating = first.remarks,
            region = first.region,
            description = first.description,
            tags = emptyList(),
            episodes = first.episodes,
            playFrom = lines.first().flag,
            sourceName = PandaRoutes.shortName(first.site.name),
            playSources = lines,
            updatedAt = first.updatedAt,
            director = first.director,
            actor = first.actor,
        )
        Log.d(TAG, "hit $keyword lines=${lines.joinToString { it.flag }} eps=${lines.map { it.episodes.size }}")
        Aggregated(
            video = video,
            site = first.site,
            siteKey = first.site.key,
            lineCount = lines.size,
        )
    }

    private data class Hit(
        val site: TvBoxSite,
        val vodId: String,
        val title: String,
        val cover: String,
        val categoryName: String,
        val year: Int,
        val region: String,
        val remarks: String,
        val description: String,
        val director: String,
        val actor: String,
        val updatedAt: String,
        val episodes: List<Episode>,
    )

    /** 视频直链的扩展名（采集站里「分享页 / html 播放页」不能直接喂播放器，会报「格式不支持」） */
    private val PLAYABLE_EXTS = listOf(".m3u8", ".mp4", ".flv", ".ts", ".mkv", ".mov", ".mpd", ".avi")

    /** 是否是播放器能直接打开的地址（按 path 扩展名判断，忽略 query） */
    private fun isDirectPlayable(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return PLAYABLE_EXTS.any { path.endsWith(it) }
    }

    /**
     * 单条线路：搜片名 → 取最匹配的一条 → 拉详情 → 挑该站最值得用的一条播放线路。
     *
     * 站内线路要过两道筛：① 每集只留 http(s) 地址；② **整条线路里一集直链都没有就整条丢弃**
     * —— 量子资源这类站的第一条线路给的是 `/share/xxxx` 分享网页（text/html），
     * 直接播会报「当前视频格式暂不支持」，必须换成同站带 `index.m3u8` 的那条线路。
     */
    private suspend fun hitOf(site: TvBoxSite, keyword: String): Hit? = runCatching {
        val items = api.search(site, keyword)
        if (items.isEmpty()) return@runCatching null
        val best = pickBest(items, keyword) ?: return@runCatching null
        // ac=videolist 的站搜索就带 vod_play_url，省掉一次 detail；否则按需再拉详情
        val parsed = if (best.vodPlayUrl.isNotBlank()) {
            VodParse.run { best.toVideo(withEpisodes = true) }
        } else {
            val detail = api.detail(site, best.vodId) ?: return@runCatching null
            VodParse.run { detail.toVideo(withEpisodes = true) }
        }
        val usable = parsed.playSources.mapNotNull { line ->
            val eps = line.episodes
                .filter { it.playUrl.startsWith("http") }
                .take(MAX_EPISODES)
            if (eps.isEmpty() || eps.none { isDirectPlayable(it.playUrl) }) return@mapNotNull null
            PlayLine(flag = line.flag, episodes = eps)
        }
        // 同站多条可用线路：先比直链集数（完整度），再比总集数
        val line = usable.maxWithOrNull(
            compareBy({ l -> l.episodes.count { isDirectPlayable(it.playUrl) } }, { it.episodes.size }),
        ) ?: run {
            Log.w(TAG, "route ${site.key} has no direct-playable line, skip")
            return@runCatching null
        }
        val episodes = line.episodes
        if (episodes.isEmpty()) return@runCatching null
        Hit(
            site = site,
            vodId = parsed.id,
            title = parsed.title,
            cover = parsed.cover,
            categoryName = parsed.categoryName,
            year = parsed.year,
            region = parsed.region,
            remarks = parsed.rating,
            description = parsed.description,
            director = parsed.director,
            actor = parsed.actor,
            updatedAt = parsed.updatedAt,
            episodes = episodes,
        )
    }.onFailure { Log.w(TAG, "route ${site.key} fail: ${it.message}") }.getOrNull()

    /**
     * 采集站搜索按相关度返回，但仍会混进续作/番外，甚至完全不同的片：
     * 先取「片名完全相同」，其次「片名以关键词开头」，再次「包含关键词」。
     * **不再回退首条**——搜索"云初令"时无尽资源首条是"温暖的客栈·元气篇"，
     * 拿首条会让用户点 A 却播 B。
     */
    private fun pickBest(items: List<VodItem>, keyword: String): VodItem? {
        val key = normalize(keyword)
        if (key.isEmpty()) return items.firstOrNull()
        items.firstOrNull { normalize(it.vodName) == key }?.let { return it }
        items.firstOrNull { normalize(it.vodName).startsWith(key) }?.let { return it }
        items.firstOrNull { normalize(it.vodName).contains(key) }?.let { return it }
        return null
    }

    /** 去空格、去常见分隔符、全角转半角、小写，便于片名比较 */
    private fun normalize(raw: String): String = raw.lowercase()
        .replace(" ", "")
        .replace("　", "")
        .replace("：", ":")
        .replace("·", "")
        .replace(".", "")
        .trim()
}
