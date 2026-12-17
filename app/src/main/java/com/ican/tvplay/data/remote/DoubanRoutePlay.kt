package com.ican.tvplay.data.remote

import android.util.Log
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

    /** 单站超时：慢站不能拖住整次点击 */
    private const val SITE_TIMEOUT_MS = 2500L

    /** 整体预算：到点就带着已经回来的线路进播放页，不再等剩下的站
     *  （实测九站并行：6~7 站在 1.0~1.2 秒内返回，只有 360/无尽要 1.9~2.2 秒） */
    private const val TOTAL_BUDGET_MS = 1300L

    /** 聚合结果缓存时长（同一部片反复点、切集回看不重复搜） */
    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    /** 长活作用域：预热（点击瞬间就开跑）与按片名去重都挂在这里 */
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO,
    )

    /** 在途聚合：同一片名（预热 + 播放页）共享同一个任务，绝不重复搜两轮 */
    private val inflight =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Aggregated?>>()

    /** 豆瓣片在播放链路上的稳定 ID 前缀：`douban_<片名>` */
    const val ID_PREFIX = "douban_"

    fun idOf(title: String): String = ID_PREFIX + title.trim()

    /** 从播放 ID 反解片名（历史/收藏回放重建线路用）；不是豆瓣 ID 返回空串 */
    fun titleOf(id: String): String =
        if (id.startsWith(ID_PREFIX)) id.removePrefix(ID_PREFIX).trim() else ""

    private data class CacheEntry(val agg: Aggregated, val at: Long)

    private val cache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry>()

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
     *
     * 提速分三层：
     * 1. 点击瞬间 [warmUp] 就把聚合踢起来，播放页进来时任务已经在跑（同一片名共享 [inflight]，
     *    不会重复搜一轮）——页面看到的转圈只剩后半段。
     * 2. 每站单独超时 [SITE_TIMEOUT_MS]、整体到 [TOTAL_BUDGET_MS] 就带着已回来的线路放行，
     *    不追着 360/无尽这类慢站一起等（原来 `awaitAll()` 会拖到 8~15 秒）。
     * 3. 结果按片名缓存 [CACHE_TTL_MS]，二次点击、切集回来直接命中。
     */
    suspend fun build(title: String): Aggregated? {
        val keyword = title.trim()
        if (keyword.isBlank()) return null
        cached(keyword)?.let { return it }
        val task = inflight.computeIfAbsent(keyword) { name ->
            scope.async {
                try {
                    runBuild(name)
                } finally {
                    inflight.remove(name)
                }
            }
        }
        return runCatching { task.await() }.getOrNull()
    }

    /** 点击瞬间预热：不关心结果，只为让播放页进来时聚合已经跑了一半 */
    fun warmUp(title: String) {
        val keyword = title.trim()
        if (keyword.isBlank() || cached(keyword) != null) return
        scope.launch { runCatching { build(keyword) } }
    }

    private suspend fun runBuild(keyword: String): Aggregated? = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val sites = PandaRoutes.sites()
        if (sites.isEmpty()) return@withContext null

        val hits = java.util.concurrent.ConcurrentHashMap<String, Hit>()
        val remaining = java.util.concurrent.atomic.AtomicInteger(sites.size)

        // 这些任务**故意不挂在 coroutineScope 下**：hitOf 里是阻塞式 OkHttp 调用，
        // 协程取消掐不断它（只会等到全局 callTimeout），结构化等待会让整次点击等满 30 秒
        // （实测日志 `hit 云初令 cost=30026ms` 正是这个原因）。挂到常驻 scope 上，
        // 预算到点直接收割已经回来的线路，没回来的继续跑完并把更完整的结果写进缓存。
        sites.forEach { site ->
            scope.launch {
                try {
                    val hit = hitOf(site, keyword)
                    if (hit != null) hits[site.key] = hit
                } finally {
                    if (remaining.decrementAndGet() == 0) publishComplete(keyword, sites, hits)
                }
            }
        }

        // 到预算就收割：实测 6~7 条线路在 1.0~1.2 秒内回来，360/无尽要 1.9~2.2 秒
        val deadlineAt = System.currentTimeMillis() + TOTAL_BUDGET_MS
        while (remaining.get() > 0 && System.currentTimeMillis() < deadlineAt) delay(25)

        // 保持 PandaRoutes 的优先级顺序（sites 已排序），线路 chip 也按这个顺序排
        val ordered = sites.mapNotNull { hits[it.key] }
        if (ordered.isEmpty()) {
            Log.w(
                TAG,
                "no route hit for $keyword cost=${System.currentTimeMillis() - startedAt}ms " +
                    "pending=${remaining.get()}",
            )
            return@withContext null
        }
        val agg = aggregate(keyword, ordered)
        cache[keyword] = CacheEntry(agg, System.currentTimeMillis())
        Log.d(
            TAG,
            "hit $keyword cost=${System.currentTimeMillis() - startedAt}ms " +
                "lines=${agg.video.playSources.joinToString { it.flag }} pending=${remaining.get()}",
        )
        agg
    }

    /**
     * 全部线路都跑完后（可能晚于预算），如果比缓存里的更全就覆盖缓存：
     * 同一部片第二次点、切集回来时直接是全量线路，且 0 等待。
     */
    private fun publishComplete(keyword: String, sites: List<TvBoxSite>, hits: Map<String, Hit>) {
        runCatching {
            val ordered = sites.mapNotNull { hits[it.key] }
            if (ordered.isEmpty()) return
            if (ordered.size <= (cached(keyword)?.lineCount ?: 0)) return
            cache[keyword] = CacheEntry(aggregate(keyword, ordered), System.currentTimeMillis())
            Log.d(TAG, "publishComplete $keyword lines=${ordered.size}")
        }
    }

    /** 把命中的线路按优先级合成一个可直接进播放页的 Video */
    private fun aggregate(keyword: String, ordered: List<Hit>): Aggregated {
        val lines = ordered.map { PlayLine(flag = PandaRoutes.shortName(it.site.name), episodes = it.episodes) }
        val first = ordered.first()
        val cover = ordered.firstOrNull { it.cover.isNotBlank() }?.cover.orEmpty()
        val video = Video(
            // 用片名派生的稳定 ID：历史/收藏回放时能从 ID 反解片名重建线路（见 [titleOf]）
            id = idOf(keyword),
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
        return Aggregated(
            video = video,
            site = first.site,
            siteKey = first.site.key,
            lineCount = lines.size,
        )
    }

    /** 最近一次聚合结果（10 分钟有效）：播放页拿到视频后回写真实线路站点、二次点击秒开都靠它 */
    fun cached(title: String): Aggregated? =
        cache[title.trim()]?.takeIf { System.currentTimeMillis() - it.at < CACHE_TTL_MS }?.agg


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
        // 内置线路全是采集站，直接打 `ac=videolist&wd=`：一次请求就带 vod_play_url。
        // 通用 search() 先试 fongmi 风格、空了再退回老式参数，等于两次串行请求，是点击慢的主因。
        // 单次调用超时交给 OkHttp（协程取消掐不断阻塞中的 execute）
        // 搜索词按熊猫 [searchTerms] 的思路降级：「凡人修仙传 年番4」先搜最独特的「凡人修仙传」，
        // 没有结果才退回带后缀的原词 —— 采集站基本不长豆瓣那种季数后缀。
        var items = emptyList<VodItem>()
        for (term in searchTerms(keyword)) {
            items = api.quickSearch(site, term, timeoutMs = SITE_TIMEOUT_MS)
            if (items.isNotEmpty()) break
        }

        if (items.isEmpty()) return@runCatching null
        val best = pickBest(items, keyword) ?: return@runCatching null
        // ac=videolist 的站搜索就带 vod_play_url，省掉一次 detail；否则按需再拉详情
        val parsed = if (best.vodPlayUrl.isNotBlank()) {
            VodParse.run { best.toVideo(withEpisodes = true) }
        } else {
            val detail = api.detail(site, best.vodId, timeoutMs = SITE_TIMEOUT_MS) ?: return@runCatching null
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
     * 按「完全相同 → 去掉季数后缀后相同 → 前缀 → 包含 → 反向包含」逐级取第一个命中。
     *
     * 两个必须记住的真实 case：
     * - 豆瓣片单标题常带季数后缀（「凡人修仙传 年番4」「镇魂街 第五季」），采集站只叫
     *   「凡人修仙传」——只做「站名包含关键词」永远匹配不上，必须先剥后缀再比，最后允许反向包含。
     * - **不回退首条**：搜"云初令"时无尽资源首条是"温暖的客栈·元气篇"，拿首条会让用户点 A 播 B。
     */
    private fun pickBest(items: List<VodItem>, keyword: String): VodItem? {
        val key = normalize(keyword)
        if (key.isEmpty()) return items.firstOrNull()
        val base = normalize(stripSeasonSuffix(keyword))
        val names = items.map { it to normalize(it.vodName) }
        // 同层里先避开真人版/剧版：豆瓣动漫条目的「凡人修仙传」旁边常年躺着「凡人修仙传真人版」，
        // 只有真人版可用时才退回去用它
        fun pick(accept: (String) -> Boolean): VodItem? {
            val candidates = names.filter { accept(it.second) }
            if (candidates.isEmpty()) return null
            return (candidates.firstOrNull { !VARIANT_SUFFIX.containsMatchIn(it.second) } ?: candidates.first()).first
        }
        pick { it == key }?.let { return it }
        if (base.isNotEmpty() && base != key) pick { it == base }?.let { return it }
        pick { it.startsWith(key) }?.let { return it }
        if (base.isNotEmpty() && base != key) pick { it.startsWith(base) }?.let { return it }
        pick { it.contains(key) }?.let { return it }
        if (base.isNotEmpty() && base != key) pick { it.contains(base) }?.let { return it }
        // 反向包含：站名比关键词更短（最贴近的那条），取最长的站名避免"凡人"这种短名乱撞
        if (base.length >= 3) {
            names.filter { it.second.length >= 3 && base.contains(it.second) }
                .maxByOrNull { it.second.length }?.let { return it.first }
        }
        return null
    }

    /** 明确不是同一版本的尾缀（豆瓣动漫条目 vs 采集站真人剧） */
    private val VARIANT_SUFFIX = Regex("真人|剧版|电视剧版")

    /**
     * 搜索词序列（照熊猫 `searchTerms`，从最容易搜到到最严格）：
     * 1. 剥掉季数后缀后按分隔符切块，取最长的那块 —— 「凡人修仙传 年番4」→「凡人修仙传」；
     * 2. 剥季数但保留整句 —— 「凡人修仙传 年番」；
     * 3. 原样 —— 「凡人修仙传 年番4」。
     */
    private fun searchTerms(title: String): List<String> {
        val whole = title.trim()
        if (whole.isEmpty()) return emptyList()
        val seasonless = stripSeasonSuffix(whole)
        val longest = seasonless
            .split(Regex("[\\s·・:：!！?？,，。'\"“”‘’《》【】\\[\\]（）()_\\-—~△]+"))
            .filter { it.isNotBlank() }
            .maxByOrNull { it.length }
        val distinctive = longest != null &&
            if (Regex("[\\u3400-\\u9fff]").containsMatchIn(longest)) longest.length >= 2 else longest.length >= 4
        return buildList {
            if (distinctive) add(longest!!)
            if (seasonless != whole) add(seasonless)
            add(whole)
        }.distinct()
    }

    /** 豆瓣的季数/年番/年份后缀：「 年番4」「 第五季」「 第2部」「 Season 3」「 (2025)」 */
    private val SEASON_SUFFIX = Regex(
        "\\s*[(（]?\\s*(年番\\s*\\d*|第\\s*[一二三四五六七八九十百零\\d]+\\s*[季部]|season\\s*\\d+|s\\d{1,2}|20\\d{2})\\s*[)）]?\\s*$",
        RegexOption.IGNORE_CASE,
    )

    private fun stripSeasonSuffix(raw: String): String {
        var text = raw.trim()
        // 循环剥：「凡人修仙传 年番4 第2季」这类叠写要走两轮
        while (true) {
            val next = SEASON_SUFFIX.replace(text, "").trim()
            if (next.isEmpty() || next == text) return text
            text = next
        }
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
