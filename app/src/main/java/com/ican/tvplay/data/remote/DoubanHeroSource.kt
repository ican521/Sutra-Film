package com.ican.tvplay.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

private const val TAG = "DoubanHero"

/**
 * 首页顶部大横卡（hero 轮播）的一条：
 *
 * 数据全部来自豆瓣，和站源 `Video` **完全解耦**——点击时按 [title] 去跨站源搜索页现搜片源，
 * 与榜单条目同一套做法（见 [RankItem]）。
 */
@Serializable
data class HeroItem(
    /** 豆瓣 subject id，仅用于列表 key */
    val id: String,
    val title: String,
    /** 副标题「类型 · 年份」，缺一项就少一段 */
    val subtitle: String,
    /** 豆瓣评分（0 = 没给分，界面不画） */
    val score: Double,
    /** 16:9 横版剧照。空串 = 豆瓣没给可用横图，界面画空海报 */
    val backdrop: String,
    /** 竖版海报（横图失败时的备用底色，也是侧栏缩略图） */
    val poster: String,
)

@Serializable
private data class HeroListResp(
    @SerialName("subject_collection_items") val items: List<HeroSubject> = emptyList(),
)

/** `/tv/recommend` 的响应外壳：条目字段和 collection 那套一致，只是外壳 key 叫 `items` */
@Serializable
private data class HeroRecommendResp(val items: List<HeroSubject> = emptyList())

@Serializable
private data class HeroSubject(
    val id: String = "",
    val title: String = "",
    val year: String = "",
    val pic: HeroPic? = null,
    val rating: HeroRating? = null,
    @SerialName("card_subtitle") val cardSubtitle: String = "",
    /** 条目自带的剧照地址（推荐流每条 4 张）：熊猫直接拿第一张当大卡图 */
    val photos: List<String> = emptyList(),
)

@Serializable
private data class HeroPic(val large: String = "", val normal: String = "")

@Serializable
private data class HeroRating(val value: Double = 0.0)

@Serializable
private data class HeroPhotosResp(val photos: List<HeroPhoto> = emptyList())

@Serializable
private data class StillSearchResp(val items: List<StillSearchRow> = emptyList())

@Serializable
private data class StillSearchRow(
    val target: StillSearchTarget? = null,
    @SerialName("target_type") val targetType: String = "",
)

@Serializable
private data class StillSearchTarget(
    val id: String = "",
    val title: String = "",
    /** 豆瓣给的类型/主演摘要，如「中国大陆 / 动作 动画 奇幻 / …」；用来区分同名动画版与真人版 */
    @SerialName("card_subtitle") val cardSubtitle: String = "",
)

@Serializable
private data class HeroPhoto(val image: HeroPhotoImage? = null)

@Serializable
private data class HeroPhotoImage(
    val large: HeroPhotoSize? = null,
    @SerialName("is_animated") val isAnimated: Boolean = false,
)

@Serializable
private data class HeroPhotoSize(val url: String = "", val width: Int = 0, val height: Int = 0)

/**
 * 首页 hero 轮播数据源（对齐熊猫项目 `src/mobile/douban.ts` 的 `feed()` 与 `normalize()`）：
 *
 * - hero = 「电视剧·最热」推荐流前 3 条 + 最新电影前 2 条，共 5 条；
 * - 大卡图（[HeroItem.backdrop]）**不挑比例**，直接取条目自带的 `photos` 第一张——
 *   熊猫 `normalize()` 就是 `photos.map(imageUrl).find(Boolean)`，竖版剧照被大卡裁满；
 *   唯一偏离熊猫：剧照尺寸从 `m` 换成 `l`（见 [heroStillUrl]）；
 * - 只有电影（`movie_latest` 条目本身不带 `photos`）才补一次 `movie/{id}/photos?count=8`，
 *   筛「宽 ≥ 600、宽高比 1.3~2.8、非动图」按 16:9 接近度打分（熊猫 `landscapePhoto` 同规则）；
 * - 缓存两级：列表 10 分钟（[LIST_TTL_MS]），电影横图地址 24 小时（[PHOTO_TTL_MS]）；
 * - **任何失败都静默降级**：拿不到大卡图 → backdrop 为空串，界面改用竖海报画模糊氛围底；
 *   整个列表拿不到 → 返回 null，调用方仍渲染空海报占位（位置不跳）。
 *
 * 这个 rexxar 接口不是公开 API，靠 Referer 放行，随时可能改字段或限流，
 * 所以这里只做「拿得到就用、拿不到就没有」，绝不向上抛错。
 */
object DoubanHeroSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2"

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    private const val REFERER = "https://m.douban.com/movie/"

    /**
     * 剧集取「电视剧·最热」推荐流：熊猫 `LANES.tv` = `/tv/recommend?sort=U&tags=电视剧`，
     * 它拿第一页（count 30）切前 3 条；这里只取 14 条再切前 3，少拉点数据。
     */
    private const val TV_RECOMMEND_PATH = "tv/recommend"
    private const val TV_RECOMMEND_TAGS = "电视剧"
    private const val TV_FETCH_COUNT = 14
    private const val TV_COUNT = 3

    /** 电影取「最新」而不是榜单页用的实时热门，与熊猫 hero 一致 */
    private const val MOVIE_COLLECTION = "movie_latest"
    private const val MOVIE_COUNT = 2

    /** 列表缓存：10 分钟 */
    private const val LIST_TTL_MS = 10 * 60_000L

    /** 电影横图缓存：24 小时 */
    private const val PHOTO_TTL_MS = 24 * 60 * 60_000L

    /** 电影补横图时取几张剧照来挑（照熊猫） */
    private const val PHOTO_COUNT = 8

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

    @Volatile
    private var cache: Pair<Long, List<HeroItem>>? = null

    /** 单条电影横图地址缓存（含「确实没有」这个结论，避免每次刷新都重打一次 photos） */
    private val backdropCache = ConcurrentHashMap<String, Pair<Long, String>>()

    /** 按片名查到的横版剧照（「继续观看」封面用）：缓存含空结果，避免重复搜 */
    private val titleBackdropCache = ConcurrentHashMap<String, Pair<Long, String>>()

    /** 豆瓣对并发敏感：继续观看多张卡片同时补横图时串行查，命中缓存后即时返回 */
    private val titleBackdropMutex = Mutex()

    private const val EMPTY_TTL_MS = 10 * 60_000L

    /**
     * 取 hero 列表；[force] = true 时忽略列表缓存（下拉刷新用）。
     * 一条都拿不到返回 null。
     */
    suspend fun fetch(force: Boolean = false): List<HeroItem>? {
        cache?.let { (at, value) ->
            if (!force && System.currentTimeMillis() - at < LIST_TTL_MS) return value
        }
        val items = withContext(Dispatchers.IO) {
            coroutineScope {
                val tv = async { runCatching { fetchRecommend() }.getOrElse { emptyList() } }
                val movie = async { runCatching { fetchList(MOVIE_COLLECTION, MOVIE_COUNT) }.getOrElse { emptyList() } }
                val tvItems = tv.await().take(TV_COUNT).mapNotNull { it.toHeroItem() }
                val movieItems = movie.await().mapNotNull { it.toHeroItem() }
                // 只有电影那两条要补横图：movie_latest 的条目不携带 photos（照熊猫 enrichHeroBackdrops）
                val filledMovies = movieItems.map { item ->
                    if (item.backdrop.isNotEmpty()) item
                    else item.copy(backdrop = backdropOf("movie", item.id))
                }
                tvItems + filledMovies
            }
        }
        if (items.isEmpty()) return null
        cache = System.currentTimeMillis() to items
        return items
    }

    private suspend fun fetchList(collection: String, count: Int): List<HeroSubject> {
        val url = "$BASE/subject_collection/$collection/items?start=0&count=$count"
        return request(url).let { json.decodeFromString<HeroListResp>(it).items }
    }

    /** 剧集推荐流：`/tv/recommend?start=0&count=N&sort=U&tags=电视剧` */
    private suspend fun fetchRecommend(): List<HeroSubject> {
        val tags = URLEncoder.encode(TV_RECOMMEND_TAGS, Charsets.UTF_8.name())
        val url = "$BASE/$TV_RECOMMEND_PATH?start=0&count=$TV_FETCH_COUNT&sort=U&tags=$tags"
        return request(url).let { json.decodeFromString<HeroRecommendResp>(it).items }
    }

    /**
     * 按片名取横版剧照（对齐熊猫 `detail()` 的 `landscapePhoto`）：
     * 先查豆瓣搜索拿到 subject id / kind，再拉该条目 photos 选最优 16:9 横图。
     * [categoryHint] 是历史记录里的分类名（如「国产动漫」「国产剧」），用于区分同名动画版与真人版；
     * 找不到、网络失败、非横图、同名版本有歧义都返回空串；调用方回退海报封面。
     */
    suspend fun backdropForTitle(title: String, categoryHint: String = ""): String {
        val key = title.trim()
        if (key.isEmpty()) return ""
        val version = versionHint(key, categoryHint)
        val cacheKey = "$key|${version.name}"
        titleBackdropCache[cacheKey]?.let { (at, url) ->
            val ttl = if (url.isEmpty()) EMPTY_TTL_MS else PHOTO_TTL_MS
            if (System.currentTimeMillis() - at < ttl) return url
        }
        return withContext(Dispatchers.IO) {
            titleBackdropMutex.withLock {
                titleBackdropCache[cacheKey]?.let { (at, url) ->
                    val ttl = if (url.isEmpty()) EMPTY_TTL_MS else PHOTO_TTL_MS
                    if (System.currentTimeMillis() - at < ttl) return@withLock url
                }
                val url = runCatching {
                    val subject = searchSubject(key, version) ?: return@runCatching ""
                    backdropOf(subject.second, subject.first)
                }.onFailure { Log.e(TAG, "title backdrop $key fail", it) }.getOrDefault("")
                titleBackdropCache[cacheKey] = System.currentTimeMillis() to url
                url
            }
        }
    }

    /** 豆瓣同名作品版本：动画 / 真人 / 无法判断 */
    private enum class VersionKind { Animation, LiveAction, Unknown }

    private val animeCategoryKeywords = listOf("动漫", "动画", "番剧", "国漫", "日漫", "欧美动漫", "港台动漫")
    private val liveCategoryKeywords = listOf(
        "国产剧", "欧美剧", "日剧", "韩剧", "港剧", "台剧", "海外剧", "连续剧", "短剧",
        "剧情片", "喜剧片", "爱情片", "动作片", "科幻片", "恐怖片", "犯罪片", "悬疑片",
        "惊悚片", "战争片", "纪录片", "歌舞片", "冒险片", "奇幻片", "武侠片", "古装片", "灾难片",
    )
    private val animeTitleKeywords = listOf("年番", "动画", "动漫", "番剧", "国漫", "日漫", "剧场版", "OVA")
    private val unknownCategories = setOf("", "未知", "其他", "其它")

    /** 根据历史分类名或片名里的明确关键词推断版本；判断不了就返回 Unknown，后面按候选是否混合来保守处理 */
    private fun versionHint(title: String, categoryHint: String): VersionKind {
        val category = categoryHint.trim()
        if (category !in unknownCategories) {
            if (animeCategoryKeywords.any { category.contains(it) }) return VersionKind.Animation
            if (liveCategoryKeywords.any { category.contains(it) }) return VersionKind.LiveAction
        }
        if (animeTitleKeywords.any { title.contains(it, ignoreCase = true) }) return VersionKind.Animation
        if (title.contains("真人")) return VersionKind.LiveAction
        return VersionKind.Unknown
    }

    private fun isAnimeGenre(cardSubtitle: String): Boolean =
        cardSubtitle.contains("动画") || cardSubtitle.contains("动漫")

    private fun normalizeTitle(title: String): String =
        title.replace(Regex("""[\s\u3000·・:：\-—~～]"""), "").lowercase()

    private data class SearchCandidate(
        val title: String,
        val id: String,
        val kind: String,
        val anime: Boolean,
    )

    /**
     * 按片名轻量搜索 subject（只取搜索接口本身，不补详情）；返回 (id, kind)。
     *
     * 同名多版本防护（如「凡人修仙传」同时有动画年番和真人剧）：
     * - 只保留片名等于关键词或以其开头的候选；
     * - 有明确版本线索时，只选对应类型（动画 / 非动画）；
     * - 线索不足且候选里同时有动画和真人时，返回 null（上层保留原封面），绝不猜一个套上去。
     */
    private suspend fun searchSubject(title: String, version: VersionKind): Pair<String, String>? {
        val query = URLEncoder.encode(title, Charsets.UTF_8.name()).replace("+", "%20")
        val body = request("$BASE/search/movie?q=$query&start=0&count=8")
        val rows = json.decodeFromString<StillSearchResp>(body).items.mapNotNull { row ->
            val target = row.target ?: return@mapNotNull null
            val id = target.id.trim()
            val name = target.title.trim()
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            val kind = row.targetType.ifBlank { "movie" }.let { if (it == "tv") "tv" else "movie" }
            SearchCandidate(name, id, kind, isAnimeGenre(target.cardSubtitle))
        }
        val titleKey = normalizeTitle(title)
        val matched = rows.filter {
            val candidateKey = normalizeTitle(it.title)
            candidateKey == titleKey || candidateKey.startsWith(titleKey)
        }
        if (matched.isEmpty()) return null
        val typed = when (version) {
            VersionKind.Animation -> matched.filter { it.anime }
            VersionKind.LiveAction -> matched.filter { !it.anime }
            VersionKind.Unknown -> {
                val hasAnime = matched.any { it.anime }
                val hasLive = matched.any { !it.anime }
                if (hasAnime && hasLive) return null
                matched
            }
        }
        if (typed.isEmpty()) return null
        val pick = typed.firstOrNull { normalizeTitle(it.title) == titleKey } ?: typed.first()
        return pick.id to pick.kind
    }

    /** 某条目的横图地址；拿不到返回空串（并缓存这个结论） */
    private suspend fun backdropOf(kind: String, id: String): String {
        val cacheKey = "$kind:$id"
        backdropCache[cacheKey]?.let { (at, url) ->
            val ttl = if (url.isEmpty()) EMPTY_TTL_MS else PHOTO_TTL_MS
            if (System.currentTimeMillis() - at < ttl) return url
        }
        val url = runCatching {
            val body = request("$BASE/$kind/$id/photos?count=$PHOTO_COUNT")
            val photos = json.decodeFromString<HeroPhotosResp>(body).photos
            landscapePoster(photos)
        }.onFailure { Log.e(TAG, "photos $kind/$id fail", it) }.getOrDefault("")
        backdropCache[cacheKey] = System.currentTimeMillis() to url
        return url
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

    /**
     * 照熊猫 `landscapePhoto`：宽 ≥ 600、宽高比 1.3~2.8、非动图，
     * 打分 `min(width, 1920) - |比例 - 16/9| * 200`，取最高分。
     */
    private fun landscapePoster(photos: List<HeroPhoto>): String {
        var bestScore = Double.NEGATIVE_INFINITY
        var bestUrl = ""
        photos.forEach { photo ->
            val image = photo.image ?: return@forEach
            if (image.isAnimated) return@forEach
            val large = image.large ?: return@forEach
            val url = large.url.trim()
            val width = large.width
            val height = large.height
            if (url.isEmpty() || width <= 0 || height <= 0) return@forEach
            val ratio = width.toDouble() / height
            if (width < 600 || ratio < 1.3 || ratio > 2.8) return@forEach
            val score = min(width, 1920) - abs(ratio - 16.0 / 9.0) * 200
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return withImageHeaders(bestUrl)
    }

    /**
     * 推荐流里的剧照地址写死 `m` 尺寸（实测 540×342），手机大卡实际约 1080px 宽，
     * 直接渲染会明显发糊；同一张图换 `l` 是 1701×1080、约 146KB，代价可接受。
     */
    private fun heroStillUrl(url: String): String =
        if (url.isEmpty()) "" else url.replace("/view/photo/m/", "/view/photo/l/")

    /** 豆瓣图 CDN 不带 Referer 直接 418，按项目既有约定把请求头拼进 URL（见 util/PosterImages.kt） */
    private fun withImageHeaders(url: String): String {
        if (url.isEmpty()) return ""
        return "$url@Referer=$REFERER@User-Agent=$UA"
    }

    private fun HeroSubject.toHeroItem(): HeroItem? {
        val name = title.trim()
        if (name.isEmpty()) return null
        val cover = pic?.large.orEmpty().ifBlank { pic?.normal.orEmpty() }
        // 大卡图照熊猫：条目自带剧照的第一张，不按宽高比筛（竖图由大卡裁满）；
        // 唯一偏离熊猫的地方：把写死的 m（540px）尺寸升到 l，手机大卡才不糊
        val still = heroStillUrl(photos.firstOrNull { it.isNotBlank() }.orEmpty())
        return HeroItem(
            id = id.trim().ifEmpty { "douban-$name" },
            title = name,
            subtitle = subtitle(),
            score = (rating?.value ?: 0.0).coerceIn(0.0, 10.0),
            backdrop = withImageHeaders(still),
            poster = withImageHeaders(cover),
        )
    }

    /** 「类型 · 年份」：card_subtitle 第 3 段首词 + year 字段（缺失退回第 1 段年份） */
    private fun HeroSubject.subtitle(): String {
        val segments = cardSubtitle.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        val genre = segments.getOrNull(2)?.split(" ")?.firstOrNull()?.trim().orEmpty()
        val yearText = year.trim().ifEmpty { segments.getOrNull(0).orEmpty() }
        return listOf(genre, yearText).filter { it.isNotEmpty() }.joinToString(" · ")
    }
}
