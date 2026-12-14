package com.ican.tvplay.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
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

@Serializable
private data class HeroSubject(
    val id: String = "",
    val title: String = "",
    val year: String = "",
    val pic: HeroPic? = null,
    val rating: HeroRating? = null,
    @SerialName("card_subtitle") val cardSubtitle: String = "",
)

@Serializable
private data class HeroPic(val large: String = "", val normal: String = "")

@Serializable
private data class HeroRating(val value: Double = 0.0)

@Serializable
private data class HeroPhotosResp(val photos: List<HeroPhoto> = emptyList())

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
 * 首页 hero 轮播数据源（对齐熊猫项目 `src/mobile/douban.ts` 的 `feed()`）：
 *
 * - hero = 剧集热榜前 3 条 + 最新电影前 2 条，共 5 条；
 * - 横图单独补：`movie/{id}/photos?count=8`，筛「宽 ≥ 600、宽高比 1.3~2.8、非动图」，
 *   按「尺寸最接近 16:9」打分取最优（熊猫 `landscapePhoto` 同一套规则，实测剧集 id 也走同一个接口）；
 * - 缓存两级：列表 10 分钟（[LIST_TTL_MS]），横图地址 24 小时（[PHOTO_TTL_MS]，横图基本不变）；
 * - **任何失败都静默降级**：单条横图拿不到 → 该条 backdrop 为空串，界面画空海报；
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

    /** 剧集热榜取名次前 3 */
    private const val TV_COLLECTION = "tv_hot"
    private const val TV_COUNT = 3

    /** 电影取「最新」而不是榜单页用的实时热门，与熊猫 hero 一致 */
    private const val MOVIE_COLLECTION = "movie_latest"
    private const val MOVIE_COUNT = 2

    /** 列表缓存：10 分钟 */
    private const val LIST_TTL_MS = 10 * 60_000L

    /** 横图缓存：24 小时 */
    private const val PHOTO_TTL_MS = 24 * 60 * 60_000L

    /** 每次取几张剧照来挑横图（照熊猫） */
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

    /** 单条的横图地址缓存（含「确实没有」这个结论，避免每次刷新都重打 5 次 photos） */
    private val backdropCache = ConcurrentHashMap<String, Pair<Long, String>>()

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
                val tv = async { runCatching { fetchList(TV_COLLECTION, TV_COUNT) }.getOrElse { emptyList() } }
                val movie = async { runCatching { fetchList(MOVIE_COLLECTION, MOVIE_COUNT) }.getOrElse { emptyList() } }
                (tv.await() + movie.await()).mapNotNull { it.toHeroItem() }
            }
        }
        if (items.isEmpty()) return null
        // 横图逐条补（并发）：失败只是这一条没背景图，不影响列表
        val filled = withContext(Dispatchers.IO) {
            coroutineScope {
                items.map { item -> async { item.copy(backdrop = item.backdrop.ifEmpty { backdropOf(item.id) }) } }
                    .awaitAll()
            }
        }
        cache = System.currentTimeMillis() to filled
        return filled
    }

    private suspend fun fetchList(collection: String, count: Int): List<HeroSubject> {
        val url = "$BASE/subject_collection/$collection/items?start=0&count=$count"
        return request(url).let { json.decodeFromString<HeroListResp>(it).items }
    }

    /** 某条目的横图地址；拿不到返回空串（并缓存这个结论） */
    private suspend fun backdropOf(id: String): String {
        backdropCache[id]?.let { (at, url) ->
            if (System.currentTimeMillis() - at < PHOTO_TTL_MS) return url
        }
        val url = runCatching {
            val body = request("$BASE/movie/$id/photos?count=$PHOTO_COUNT")
            val photos = json.decodeFromString<HeroPhotosResp>(body).photos
            landscapePoster(photos)
        }.onFailure { Log.e(TAG, "photos $id fail", it) }.getOrDefault("")
        backdropCache[id] = System.currentTimeMillis() to url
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

    /** 豆瓣图 CDN 不带 Referer 直接 418，按项目既有约定把请求头拼进 URL（见 util/PosterImages.kt） */
    private fun withImageHeaders(url: String): String {
        if (url.isEmpty()) return ""
        return "$url@Referer=$REFERER@User-Agent=$UA"
    }

    private fun HeroSubject.toHeroItem(): HeroItem? {
        val name = title.trim()
        if (name.isEmpty()) return null
        val cover = pic?.large.orEmpty().ifBlank { pic?.normal.orEmpty() }
        return HeroItem(
            id = id.trim().ifEmpty { "douban-$name" },
            title = name,
            subtitle = subtitle(),
            score = (rating?.value ?: 0.0).coerceIn(0.0, 10.0),
            backdrop = "",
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
