package com.ican.tvplay.data.remote

import android.util.Log
import com.ican.tvplay.data.model.VideoCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val CHANNEL_TAG = "DoubanChannel"

/**
 * 内置「豆瓣（内置）」站源的五个频道 key 与显示顺序：
 * - 首页五块片单（见 [DoubanFeedSource]）与豆瓣站源的顶部 Tab 共用这一套 key 和顺序；
 * - 顺序存 `SettingsRepository.doubanShelfOrder`，默认 动漫 → 电影 → 剧集 → 综艺 → 纪录片。
 */
object DoubanChannels {
    /** 分类 id 前缀：站源分类表里用 `douban_<key>` 标识豆瓣分类 */
    const val PREFIX = "douban_"

    const val TV = "tv"
    const val MOVIE = "movie"
    const val VARIETY = "variety"
    const val ANIME = "anime"
    const val DOC = "doc"

    /** 全部 key（规范顺序，不含用户排序） */
    val ALL = listOf(TV, MOVIE, VARIETY, ANIME, DOC)

    /** 默认显示顺序：动漫 → 电影 → 剧集 → 综艺 → 纪录片 */
    val DEFAULT_ORDER = listOf(ANIME, MOVIE, TV, VARIETY, DOC)

    /** 顶部 Tab / 片单分块标题（照熊猫：动漫、电影、剧集、综艺、纪录片） */
    fun titleOf(key: String): String = when (key) {
        ANIME -> "动漫"
        MOVIE -> "电影"
        TV -> "剧集"
        VARIETY -> "综艺"
        DOC -> "纪录片"
        else -> key
    }

    /** 清洗顺序：只留合法 key、去重，缺的按默认顺序补在末尾 */
    fun normalizeOrder(keys: List<String>): List<String> {
        val valid = keys.filter { it in ALL }.distinct()
        return valid + DEFAULT_ORDER.filter { it !in valid }
    }

    /** 从 SharedPreferences 存的逗号串解析顺序；null/空串用默认顺序 */
    fun parseOrder(csv: String?): List<String> =
        if (csv.isNullOrBlank()) DEFAULT_ORDER else normalizeOrder(csv.split(",").map { it.trim() })

    fun categoryIdOf(key: String): String = PREFIX + key

    /** catId → 频道 key；不是豆瓣分类返回 null */
    fun keyOfCategoryId(categoryId: String): String? {
        if (!categoryId.startsWith(PREFIX)) return null
        return categoryId.removePrefix(PREFIX).takeIf { it in ALL }
    }

    /** 按用户顺序生成豆瓣站源分类表（catId = douban_<key>，name = 中文标题） */
    fun categories(order: List<String>): List<VideoCategory> =
        normalizeOrder(order).map { VideoCategory(id = categoryIdOf(it), name = titleOf(it)) }
}

/**
 * 豆瓣频道数据源（对齐熊猫项目 `src/main/data/douban.ts` 的 `listChannel` 默认态）：
 *
 * - 五个频道各走 `/rexxar/api/v2/{kind}/recommend?sort=U&tags=...`，与熊猫 `LANES` 一致：
 *   剧集=`tv`(电视剧)、电影=`movie`(无标签)、综艺=`tv`(综艺)、
 *   动漫=`tv`(动画)+`movie`(动画)、纪录片=`tv`(纪录片)+`movie`(纪录片)；
 * - 多路结果按「轮次交替」合并（第 1 路的第 1 条 → 第 2 路的第 1 条 → 第 1 路的第 2 条…）并按豆瓣 id 去重；
 * - 按 `normalize.ts` 的规则归类（动画→动漫、综艺/真人秀/脱口秀→综艺、纪录片→纪录片）后按频道过滤；
 * - 单路失败不致命：只要有别的路出了结果就继续；首轮全部失败时退回 `CHANNEL_FALLBACK_COLLECTIONS` 的集合片单；
 * - 分页：每页 [PAGE_SIZE] 条，按路维护 offset / 是否读完，一路读完自动换下一路；内存缓存 [TTL_MS]。
 */
object DoubanChannelSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2"

    /** 每页交付条数（熊猫 PAGE_TARGET = 18） */
    private const val PAGE_SIZE = 18

    /** 每路一次请求条数（熊猫 PAGE_SIZE = 30） */
    private const val LANE_COUNT = 30

    /** 单次取数最多往返几轮（熊猫 PAGE_ROUNDS = 4） */
    private const val MAX_ROUNDS = 4

    /** 缓存有效期：10 分钟（与首页榜单/hero 同一口径） */
    private const val TTL_MS = 10 * 60_000L

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    private const val REFERER = "https://m.douban.com/movie/"

    /** 一路推荐流（熊猫 Lane：kind + tags） */
    private data class Lane(val kind: String, val tags: String)

    /** 各频道的数据路（照熊猫 taxonomy.ts 的 LANES） */
    private val LANES: Map<String, List<Lane>> = mapOf(
        DoubanChannels.TV to listOf(Lane("tv", "电视剧")),
        DoubanChannels.MOVIE to listOf(Lane("movie", "")),
        DoubanChannels.VARIETY to listOf(Lane("tv", "综艺")),
        DoubanChannels.ANIME to listOf(Lane("tv", "动画"), Lane("movie", "动画")),
        DoubanChannels.DOC to listOf(Lane("tv", "纪录片"), Lane("movie", "纪录片")),
    )

    /** 推荐流全部失败时的兜底集合（照熊猫 CHANNEL_FALLBACK_COLLECTIONS 的 hot 档） */
    private val FALLBACK_HOT: Map<String, List<String>> = mapOf(
        DoubanChannels.MOVIE to listOf("movie_hot_gaia", "movie_latest"),
        DoubanChannels.TV to listOf("tv_hot"),
        DoubanChannels.VARIETY to listOf("tv_variety_show"),
        DoubanChannels.ANIME to listOf("tv_animation"),
        DoubanChannels.DOC to listOf("tv_documentary"),
    )

    /** 照熊猫 normalize.ts 的 FORMAL_GENRES：只有这些词才算「类型」 */
    private val FORMAL_GENRES = setOf(
        "剧情", "喜剧", "爱情", "动作", "科幻", "悬疑", "犯罪", "惊悚", "恐怖", "冒险", "奇幻", "战争",
        "历史", "传记", "音乐", "歌舞", "武侠", "灾难", "西部", "家庭", "运动", "动画", "纪录片", "短片",
        "儿童", "同性", "古装", "真人秀", "脱口秀", "戏曲", "舞台艺术", "黑色电影", "情色",
    )

    /** card_subtitle 首段若是电影/电视剧这类类别词（老数据），取年份时要跳过（照熊猫 subtitleParts） */
    private val LEADING_TYPE_WORDS = setOf("电影", "电视剧", "综艺", "动漫", "纪录片")

    private val YEAR_RE = Regex("^\\d{4}$")
    private val ID_RE = Regex("^\\d{1,16}$")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectionPool(VodApiClient.sharedPool)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    @Serializable
    private data class RecommendResp(
        val items: List<RecommendSubject> = emptyList(),
        val count: Int = 0,
        val total: Int = 0,
    )

    @Serializable
    private data class CollectionResp(
        @SerialName("subject_collection_items") val items: List<RecommendSubject> = emptyList(),
    )

    @Serializable
    private data class RecommendSubject(
        val id: String = "",
        val title: String = "",
        /** 内容形态：tv / movie（recommend 接口自带，collection 条目也有） */
        val type: String = "",
        val year: String = "",
        val pic: SubjectPic? = null,
        val cover: JsonElement? = null,
        @SerialName("cover_url") val coverUrl: String = "",
        val rating: SubjectRating? = null,
        @SerialName("card_subtitle") val cardSubtitle: String = "",
        val genres: List<String> = emptyList(),
        @SerialName("is_show") val isShow: Boolean? = null,
    )

    @Serializable
    private data class SubjectPic(val large: String = "", val normal: String = "")

    @Serializable
    private data class SubjectRating(val value: Double = 0.0)

    /**
     * 归一化结果：除了展示字段，还带分类判定要用的两项
     * - [kind]：豆瓣内容形态（tv / movie）
     * - [channelType]：按熊猫 mediaType() 归出的频道（tv / movie / variety / anime / doc）
     */
    private data class Normalized(
        val item: FeedItem,
        val kind: String,
        val channelType: String,
    )

    /** 一个频道的分页状态（照熊猫 listChannel 的 Cursor：每路 offset + done + 已合并条目） */
    private class ChannelState(val type: String) {
        val lanes: List<Lane> = LANES.getValue(type)
        val offsets = IntArray(lanes.size)
        val done = BooleanArray(lanes.size)
        val seen = HashSet<String>()
        val items = ArrayList<FeedItem>()
        var exhausted = false
        var fallbackUsed = false
        var at = 0L
        val mutex = Mutex()
    }

    private val states = java.util.concurrent.ConcurrentHashMap<String, ChannelState>()

    /**
     * 频道分页：返回第 [page] 页（从 1 开始）的条目；没有更多返回空列表。
     * [force] = true 时丢弃该频道已有分页状态重新取（下拉刷新用）。
     */
    suspend fun page(type: String, page: Int, force: Boolean = false): List<FeedItem> {
        if (type !in DoubanChannels.ALL || page < 1) return emptyList()
        val state = states.computeIfAbsent(type) { ChannelState(it) }
        return state.mutex.withLock {
            if (force || (state.at > 0 && System.currentTimeMillis() - state.at > TTL_MS)) resetLocked(state)
            val target = page * PAGE_SIZE
            var rounds = 0
            while (!state.exhausted && state.items.size < target && rounds < MAX_ROUNDS) {
                val ok = runCatching { fetchRound(state) }
                    .onFailure { Log.e(CHANNEL_TAG, "page $type round fail", it) }
                    .isSuccess
                rounds++
                if (!ok && state.items.size <= (page - 1) * PAGE_SIZE) break
                if (!ok) break
            }
            if (rounds > 0) state.at = System.currentTimeMillis()
            val from = (page - 1) * PAGE_SIZE
            if (from >= state.items.size) {
                emptyList()
            } else {
                state.items.subList(from, minOf(target, state.items.size)).toList()
            }
        }
    }

    /**
     * 频道热榜前 [limit] 条（首页片单用，照熊猫 `hot(type)` = listChannel({sort:'hot'}).slice(0,14)）：
     * 每次用独立状态现取，不占用频道分页的游标；推荐流拿不到时自动退回兜底集合。
     * 一条都拿不到时抛异常（调用方据此重试 / 决定该块不显示）。
     */
    suspend fun hot(type: String, limit: Int = 14): List<FeedItem> {
        if (type !in DoubanChannels.ALL) return emptyList()
        val state = ChannelState(type)
        var rounds = 0
        while (!state.exhausted && state.items.size < limit && rounds < MAX_ROUNDS) {
            fetchRound(state)
            rounds++
        }
        if (state.items.isEmpty()) throw IllegalStateException("douban hot $type empty")
        return state.items.take(limit)
    }

    private fun resetLocked(state: ChannelState) {
        state.offsets.fill(0)
        state.done.fill(false)
        state.seen.clear()
        state.items.clear()
        state.exhausted = false
        state.fallbackUsed = false
        state.at = 0L
    }

    /**
     * 取一轮：对每条还没读完的路并发请求一次，按路顺序交替合并（照熊猫 listChannel 的一轮）。
     * 首轮全部失败且没有任何结果时退回兜底集合；仍失败则抛出异常。
     */
    private suspend fun fetchRound(state: ChannelState) {
        if (state.fallbackUsed) {
            state.exhausted = true
            return
        }
        val open = state.lanes.indices.filter { !state.done[it] }
        if (open.isEmpty()) {
            state.exhausted = true
            return
        }
        val results = withContext(Dispatchers.IO) {
            open.map { i ->
                runCatching { fetchLane(state.lanes[i], state.offsets[i]) }
                    .onFailure { Log.e(CHANNEL_TAG, "${state.type} lane ${state.lanes[i].kind} fail", it) }
            }
        }
        val buckets = ArrayList<List<Normalized>>()
        var failed = false
        results.forEachIndexed { idx, r ->
            val i = open[idx]
            r.onSuccess { lane ->
                state.offsets[i] = lane.next
                if (lane.items.isEmpty() || lane.total <= 0 || lane.next >= lane.total) state.done[i] = true
                buckets.add(lane.items.filter { it.matches(state.type) })
            }.onFailure { failed = true }
        }
        if (failed && state.items.isEmpty() && buckets.all { it.isEmpty() }) {
            val lastError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (tryFallback(state)) return
            throw lastError ?: IllegalStateException("douban channel ${state.type} empty")
        }
        // 交替合并：外层按下标、内层按路顺序取（熊猫：for i in max(...) for bucket of buckets）
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                val v = bucket.getOrNull(i) ?: continue
                if (state.seen.add(v.item.id)) state.items.add(v.item)
            }
        }
        // 有路失败就停（熊猫：if (failed.length) break），后续页不再硬凑
        if (failed) state.exhausted = true
        if (state.done.all { it }) state.exhausted = true
    }

    private data class LaneResult(val items: List<Normalized>, val next: Int, val total: Int)

    private fun fetchLane(lane: Lane, start: Int): LaneResult {
        val tags = if (lane.tags.isBlank()) "" else "&tags=${URLEncoder.encode(lane.tags, "UTF-8")}"
        val url = "$BASE/${lane.kind}/recommend?start=$start&count=$LANE_COUNT&sort=U$tags"
        val resp = json.decodeFromString<RecommendResp>(request(url))
        val norm = resp.items.mapNotNull { it.normalize() }
        val next = start + if (resp.count > 0) resp.count else LANE_COUNT
        return LaneResult(norm, next, resp.total)
    }

    /** 推荐流首轮全失败：按熊猫 CHANNEL_FALLBACK_COLLECTIONS 的顺序试集合片单，成功返回 true */
    private suspend fun tryFallback(state: ChannelState): Boolean = withContext(Dispatchers.IO) {
        for (collection in FALLBACK_HOT[state.type].orEmpty()) {
            val rows = runCatching {
                val url = "$BASE/subject_collection/$collection/items?start=0&count=$LANE_COUNT"
                val resp = json.decodeFromString<CollectionResp>(request(url))
                resp.items.mapNotNull { it.normalize() }
            }.onFailure { Log.e(CHANNEL_TAG, "fallback $collection fail", it) }.getOrNull().orEmpty()
            if (rows.isNotEmpty()) {
                rows.forEach { if (state.seen.add(it.item.id)) state.items.add(it.item) }
                state.fallbackUsed = true
                state.exhausted = true
                Log.w(CHANNEL_TAG, "${state.type} recommend fail, fallback to $collection n=${rows.size}")
                return@withContext true
            }
        }
        false
    }

    private fun request(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
    }

    /** 频道归属过滤（照熊猫 readLane 末尾）：电影频道只看 kind=movie；其余看归类后的频道 */
    private fun Normalized.matches(channelType: String): Boolean =
        if (channelType == DoubanChannels.MOVIE) kind == "movie" else channelType == this.channelType

    /**
     * 单条归一化（照熊猫 normalize.ts）：
     * 取 id/title/year/海报/评分/类型，按 mediaType() 定频道；含「情色」类型的整条丢弃。
     */
    private fun RecommendSubject.normalize(): Normalized? {
        val rawId = id.trim()
        val name = title.trim()
        if (!ID_RE.matches(rawId) || name.isEmpty() || name.length > 300) return null
        val rawKind = type.trim().ifEmpty { "movie" }
        if (rawKind != "movie" && rawKind != "tv") return null

        // subtitleParts：首段 4 位数字是年份；若首段是类别词则跳过；其后依次是地区、类型
        val parts = cardSubtitle.split("/").map { it.trim() }
        var idx = 0
        var subYear: Int? = null
        parts.getOrNull(idx)?.takeIf { YEAR_RE.matches(it) }?.let {
            subYear = it.toIntOrNull()
            idx++
        }
        if (parts.getOrNull(idx) in LEADING_TYPE_WORDS) idx++
        val subGenres = parts.getOrNull(idx + 1)
            ?.split(Regex("\\s+"))
            ?.filter { it in FORMAL_GENRES }
            .orEmpty()
        val allGenres = (genres + subGenres).distinct()
        if ("情色" in allGenres) return null

        val channelType = when {
            "动画" in allGenres -> DoubanChannels.ANIME
            isShow == true || allGenres.any { it == "真人秀" || it == "脱口秀" || it == "综艺" } -> DoubanChannels.VARIETY
            "纪录片" in allGenres -> DoubanChannels.DOC
            else -> rawKind // "movie" / "tv"
        }
        val poster = posterUrl()
        val yearInt = (year.trim().ifEmpty { subYear?.toString().orEmpty() })
            .takeIf { YEAR_RE.matches(it) }?.toIntOrNull() ?: 0
        val score = (rating?.value ?: 0.0).let { if (it > 0.0 && it <= 10.0) it else 0.0 }
        return Normalized(
            item = FeedItem(
                id = rawId,
                title = name,
                poster = withImageHeaders(poster),
                year = yearInt,
                genre = allGenres.firstOrNull().orEmpty(),
                score = score,
            ),
            kind = rawKind,
            channelType = channelType,
        )
    }

    /** 海报取值链照熊猫 normalize.ts：pic.large → pic.normal → cover_url → cover → cover.url */
    private fun RecommendSubject.posterUrl(): String {
        pic?.large?.takeIf { it.isNotBlank() }?.let { return it }
        pic?.normal?.takeIf { it.isNotBlank() }?.let { return it }
        coverUrl.takeIf { it.isNotBlank() }?.let { return it }
        cover?.asImageUrl()?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    /** `cover` 既可能是 `{ "url": ... }` 也可能是字符串，统一取出图片地址 */
    private fun JsonElement.asImageUrl(): String = when (this) {
        is JsonPrimitive -> if (isString) content else ""
        is JsonObject -> this["url"]?.asImageUrl().orEmpty()
        else -> ""
    }

    /** 豆瓣图片 CDN 不带 Referer 直接 418：按项目约定把请求头拼进 URL，交给海报加载统一处理 */
    private fun withImageHeaders(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return ""
        return "$clean@Referer=$REFERER@User-Agent=$UA"
    }
}