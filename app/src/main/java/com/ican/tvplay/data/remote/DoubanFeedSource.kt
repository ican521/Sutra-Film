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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private const val FEED_TAG = "DoubanFeed"

/**
 * 首页内置片单里的一条：只承载卡片要展示的字段，**与站源 [com.ican.tvplay.data.model.Video] 解耦**。
 * 片源要现搜，所以这里只留「片名 + 海报 + 年份/类型 + 评分」。
 */
data class FeedItem(
    /** 豆瓣 subject id（只用于列表 key，不参与站源详情请求） */
    val id: String,
    val title: String,
    /** 海报地址（豆瓣 pic.large，走 PosterImages 的 Referer 处理） */
    val poster: String,
    /** 年份（豆瓣没给时按 0 处理，界面不画年份角标） */
    val year: Int,
    /** 类型（card_subtitle 第 3 段的第一个词，如「剧情」），空 = 没给 */
    val genre: String,
    /** 豆瓣评分（0 = 豆瓣没给分，界面不画） */
    val score: Double,
)

/** 首页一块内置片单：界面上「一块标题 + 一排海报卡」 */
data class FeedShelf(
    /** 稳定 key（shelf 前缀，列表 key 用） */
    val key: String,
    val title: String,
    val items: List<FeedItem>,
)

private data class ShelfSpec(val key: String, val title: String, val collection: String)

@Serializable
private data class FeedResp(
    @SerialName("subject_collection_items") val items: List<FeedSubject> = emptyList(),
)

@Serializable
private data class FeedSubject(
    val id: String = "",
    val title: String = "",
    val year: String = "",
    val pic: FeedPic? = null,
    /**
     * 部分片单（`movie_latest`）不给 `pic`，海报放在 `cover` 里：
     * 可能是对象（`{ "url": ... }`）也可能是纯字符串，所以按 [JsonElement] 收。
     * 见熊猫 `src/main/data/normalize.ts` 第 80–82 行的同一条取值链。
     */
    val cover: JsonElement? = null,
    @SerialName("cover_url") val coverUrl: String = "",
    val rating: FeedRating? = null,
    @SerialName("card_subtitle") val cardSubtitle: String = "",
)

@Serializable
private data class FeedPic(val large: String = "", val normal: String = "")

@Serializable
private data class FeedRating(val value: Double = 0.0)

/**
 * 首页「推荐」的内置内容源（对齐熊猫项目 `src/main/data/douban.ts` 的 `HOME_SHELVES`）：
 *
 * - 五个豆瓣片单并发拉取：`tv_hot`（剧集）、`movie_latest`（最新电影）、
 *   `tv_variety_show`（综艺）、`tv_animation`（动漫）、`tv_documentary`（纪录片）；
 * - 每块取 [COUNT] 条，界面上按块分组、每块带标题（与熊猫首页 shelf 同形态）；
 * - 内存缓存 [TTL_MS]（10 分钟），下拉刷新时 force 绕过；
 * - **任何失败都静默降级**：某一块拉不到就少一块，五块全空返回 null。
 *
 * 这条链路**完全不依赖站源配置**：没配站源时首页也有内容可看，
 * 点击卡片按片名去跨站源搜索页现搜（与 hero / 榜单同一条路径）。
 */
object DoubanFeedSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2/subject_collection"

    /** 五块内置片单：key 用于列表 key 前缀，title 是界面上的块标题，collection 是豆瓣片单名 */
    private val SHELVES = listOf(
        ShelfSpec("tv", "剧集热榜", "tv_hot"),
        ShelfSpec("movie", "最新电影", "movie_latest"),
        ShelfSpec("variety", "综艺热榜", "tv_variety_show"),
        ShelfSpec("anime", "动漫热榜", "tv_animation"),
        ShelfSpec("doc", "纪录片", "tv_documentary"),
    )

    /** 每块请求条数：一屏 5 列时约 3 行（照熊猫 shelf 的 14 条） */
    private const val COUNT = 14

    /** 缓存有效期：10 分钟（与榜单/hero 同一口径） */
    private const val TTL_MS = 10 * 60_000L

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    /** 豆瓣片单接口必须带 m 站 Referer，否则 403 */
    private const val REFERER = "https://m.douban.com/movie/"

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
    private var cache: Pair<Long, List<FeedShelf>>? = null

    /**
     * 取五块片单；[force] = true 时忽略 10 分钟缓存（下拉刷新用）。
     * 全部为空返回 null，调用方据此让推荐页只留 hero 与榜单。
     */
    suspend fun fetch(force: Boolean = false): List<FeedShelf>? {
        cache?.let { (at, value) ->
            if (!force && System.currentTimeMillis() - at < TTL_MS) return value
        }
        val fresh = withContext(Dispatchers.IO) {
            coroutineScope {
                SHELVES.map { spec ->
                    async {
                        val items = runCatching { fetchShelf(spec.collection) }
                            .onFailure { Log.e(FEED_TAG, "fetch ${spec.collection} fail", it) }
                            .getOrDefault(emptyList())
                        FeedShelf(spec.key, spec.title, items)
                    }
                }.awaitAll()
            }
        }.filter { it.items.isNotEmpty() }
        if (fresh.isEmpty()) return null
        cache = System.currentTimeMillis() to fresh
        return fresh
    }

    private suspend fun fetchShelf(collection: String): List<FeedItem> {
        val url = "$BASE/$collection/items?start=0&count=$COUNT"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            json.decodeFromString<FeedResp>(body).items.mapNotNull { it.toFeedItem() }
        }
    }

    private fun FeedSubject.toFeedItem(): FeedItem? {
        val name = title.trim()
        if (name.isEmpty()) return null
        val segments = cardSubtitle.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        return FeedItem(
            id = id.trim().ifEmpty { "douban-$name" },
            title = name,
            poster = withImageHeaders(posterUrl()),
            year = (year.trim().ifEmpty { segments.getOrNull(0).orEmpty() }).toIntOrNull() ?: 0,
            genre = segments.getOrNull(2)?.split(" ")?.firstOrNull()?.trim().orEmpty(),
            score = (rating?.value ?: 0.0).coerceIn(0.0, 10.0),
        )
    }

    /**
     * 海报地址：剧集/综艺/动漫/纪录片这些片单给 `pic.large`（或 `pic.normal`），
     * 而 `movie_latest` 只给 `cover.url`（旧数据是 `cover` 字符串或 `cover_url`），
     * 所以按熊猫 `normalize.ts` 的顺序全部兜一遍，缺了它「最新电影」整块就没图。
     */
    private fun FeedSubject.posterUrl(): String {
        pic?.large?.takeIf { it.isNotBlank() }?.let { return it }
        pic?.normal?.takeIf { it.isNotBlank() }?.let { return it }
        coverUrl.takeIf { it.isNotBlank() }?.let { return it }
        cover?.asImageUrl()?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    /** `cover` 既可能是 `{ "url": ... }` 也可能是字符串，统一取出图片地址；其他形状一律当空 */
    private fun JsonElement.asImageUrl(): String = when (this) {
        is JsonPrimitive -> if (isString) content else ""
        is JsonObject -> this["url"]?.asImageUrl().orEmpty()
        else -> ""
    }

    /**
     * 豆瓣图片 CDN 不带 Referer 直接返回 418，所以按项目既有约定
     * （见 `util/PosterImages.kt` 的 `@Referer=` / `@User-Agent=` 后缀解析）
     * 把请求头拼进 URL，交给海报加载统一处理。
     */
    private fun withImageHeaders(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return ""
        return "$clean@Referer=$REFERER@User-Agent=$UA"
    }
}
