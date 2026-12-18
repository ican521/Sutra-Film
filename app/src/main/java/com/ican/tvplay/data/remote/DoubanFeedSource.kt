package com.ican.tvplay.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
@Serializable
data class FeedItem(
    /** 豆瓣 subject id（只用于列表 key，不参与站源详情请求） */
    val id: String,
    val title: String,
    /** 海报地址（豆瓣 pic.large → pic.normal → cover.url，走 PosterImages 的 Referer 处理） */
    val poster: String,
    /** 年份（豆瓣没给时按 0 处理，界面不画年份角标） */
    val year: Int,
    /** 类型（第一个正式类型词，如「剧情」），空 = 没给 */
    val genre: String,
    /** 豆瓣评分（0 = 豆瓣没给分，界面不画） */
    val score: Double,
    /** 地区（豆瓣 countries 或副标题地区段，空 = 没给）；「地区」筛选二次校验用，卡片不画 */
    val region: String = "",
)

/** 首页一块内置片单：界面上「一块标题 + 一排海报卡」 */
@Serializable
data class FeedShelf(
    /** 稳定 key：与内置豆瓣站源的频道 key 一致（见 [DoubanChannels]），顺序设置与「更多」跳转都按它对齐 */
    val key: String,
    val title: String,
    val items: List<FeedItem>,
)

private data class ShelfSpec(
    val key: String,
    val title: String,
    /** 非空 = 走豆瓣 subject_collection 集合片单；空 = 走 recommend 频道热榜 */
    val collection: String = "",
    /** 集合片单一次拉多少条（最新电影照熊猫拉 20 条再取前 14） */
    val fetchCount: Int = 14,
    /** 失败重试（照熊猫 again()：综艺 / 动漫 / 纪录片重试两次，间隔 2s、6s） */
    val retry: Boolean = false,
)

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
 * 首页内置「首页」的五块片单，取数口径完全对齐熊猫项目 `src/main/data/douban.ts` 的 `readHome`：
 *
 * - 热播剧集：`listChannel('tv')` 热榜前 14（recommend `tv/recommend?sort=U&tags=电视剧`，失败退 `tv_hot`）；
 * - 最新电影：`movie_latest` 集合拉 20 条取前 14；
 * - 综艺、动漫、纪录片：同样走 recommend 频道热榜（动漫 / 纪录片为 tv + movie 双路交替合并），
 *   失败时照熊猫重试两次（2s、6s），再失败退各自的集合片单；
 * - 标题也照熊猫：热播剧集 / 最新电影 / 综艺 / 动漫 / 纪录片；
 * - 内存缓存 [TTL_MS]（10 分钟），下拉刷新时 force 绕过；
 * - **任何失败都静默降级**：某一块拉不到就少一块，五块全空返回 null。
 *
 * 返回顺序固定为「剧集、电影、综艺、动漫、纪录片」这一规范顺序，
 * 界面显示顺序由调用方按用户设置（`SettingsRepository.doubanShelfOrder`）重排。
 *
 * 这条链路**完全不依赖站源配置**：没配站源时首页也有内容可看，
 * 点击卡片按片名去跨站源搜索页现搜（与 hero / 榜单同一条路径）。
 */
object DoubanFeedSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2/subject_collection"

    /**
     * 每块取多少条：30。界面按当前网格列数截断到「整行」显示（至少留 3 行），
     * 所以这里要按最大列数多备一点——平板 7 列 × 3 行 = 21，30 条够用；
     * 单路一次请求就是 30 条（`DoubanChannelSource.LANE_COUNT`），不会因此多发请求。
     */
    private const val COUNT = 30

    /** 首页片单块固定显示几行（尾行不满时按列数截断，保证最后一行排满） */
    const val SHELF_ROWS = 3

    /** 照熊猫 again() 的重试间隔：最多两次 */
    private val RETRY_DELAYS = longArrayOf(2_000L, 6_000L)

    /**
     * 五块内置片单：key 与内置豆瓣站源频道 key 一致（[DoubanChannels]），
     * title 照熊猫的块标题，collection 非空 = 集合片单，否则 = recommend 频道热榜。
     */
    private val SHELVES = listOf(
        ShelfSpec(DoubanChannels.TV, "热播剧集"),
        ShelfSpec(DoubanChannels.MOVIE, "最新电影", collection = "movie_latest", fetchCount = COUNT),
        ShelfSpec(DoubanChannels.VARIETY, "综艺", retry = true),
        ShelfSpec(DoubanChannels.ANIME, "动漫", retry = true),
        ShelfSpec(DoubanChannels.DOC, "纪录片", retry = true),
    )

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
     * 取五块片单（规范顺序）；[force] = true 时忽略 10 分钟缓存（下拉刷新用）。
     * 全部为空返回 null，调用方据此让首页只留 hero 与榜单。
     */
    suspend fun fetch(force: Boolean = false): List<FeedShelf>? {
        cache?.let { (at, value) ->
            if (!force && System.currentTimeMillis() - at < TTL_MS) return value
        }
        val fresh = withContext(Dispatchers.IO) {
            coroutineScope {
                SHELVES.map { spec ->
                    async {
                        val items = runCatching { fetchShelf(spec) }
                            .onFailure { Log.e(FEED_TAG, "fetch ${spec.key} fail", it) }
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

    private suspend fun fetchShelf(spec: ShelfSpec): List<FeedItem> {
        if (spec.collection.isNotEmpty()) {
            return fetchCollection(spec.collection, spec.fetchCount).take(COUNT)
        }
        val delays = if (spec.retry) RETRY_DELAYS else longArrayOf()
        return retrying(delays) { DoubanChannelSource.hot(spec.key, COUNT) }
    }

    /** 照熊猫 again()：失败按 [delays] 依次等待后重试，全部用完仍失败则抛出 */
    private suspend fun <T> retrying(delays: LongArray, block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: Throwable) {
                if (attempt >= delays.size) throw e
                delay(delays[attempt])
                attempt++
            }
        }
    }

    private fun fetchCollection(collection: String, count: Int): List<FeedItem> {
        val url = "$BASE/$collection/items?start=0&count=$count"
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