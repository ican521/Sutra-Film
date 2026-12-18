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
import java.util.concurrent.TimeUnit

private const val TAG = "DoubanChart"

/**
 * 榜单条目：只承载首页榜单要展示的字段，**与站源 [com.ican.tvplay.data.model.Video] 完全解耦**。
 * 站源没有「热门榜」这种排序能力，榜单是豆瓣的元数据，点击后按 [title] 去跨站源搜索页找片源。
 */
@Serializable
data class RankItem(
    /** 豆瓣 subject id（只用于列表 key，不参与站源详情请求） */
    val id: String,
    val title: String,
    /** 海报地址（豆瓣 pic.large，走 PosterImages 的 Referer 处理） */
    val poster: String,
    /** 副标题：「类型 · 年份」，缺一项就少一段，都缺为空串 */
    val sub: String,
    /** 豆瓣评分（0 = 豆瓣没给分，界面不画） */
    val score: Double,
)

/** 一个榜：剧集榜 / 电影榜 / 动漫榜 */
@Serializable
data class RankBoard(val title: String, val items: List<RankItem>)

private data class BoardSpec(val title: String, val collection: String)

@Serializable
private data class ChartResp(
    @SerialName("subject_collection_items") val items: List<ChartSubject> = emptyList(),
)

@Serializable
private data class ChartSubject(
    val id: String = "",
    val title: String = "",
    val year: String = "",
    val pic: ChartPic? = null,
    val rating: ChartRating? = null,
    @SerialName("card_subtitle") val cardSubtitle: String = "",
)

@Serializable
private data class ChartPic(val large: String = "", val normal: String = "")

@Serializable
private data class ChartRating(val value: Double = 0.0)

/**
 * 首页「豆瓣三榜」数据源（对齐熊猫项目 `src/mobile/douban.ts` 的片单做法）：
 *
 * - 三个片单并发拉取：`tv_hot`（剧集）、`movie_real_time_hotest`（电影）、`tv_animation`（动漫）；
 * - 每个榜取 [COUNT] 条，界面显示 5 条（余下 1 条做切换缓冲）；
 * - 内存缓存 [TTL_MS]（10 分钟），下拉刷新时 force 绕过；
 * - **任何失败都静默降级**：单个榜拉不到就少显示一个榜，三个都空返回 null，首页其余内容照常。
 *
 * 豆瓣这个 rexxar 接口不是公开 API，没有 key、靠 Referer 放行，随时可能限流或改字段 ——
 * 所以这里只做「拿得到就用、拿不到就没有」，绝不向上抛错。
 */
object DoubanChartSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2/subject_collection"

    /** 三个榜的片单名与显示标题（标题照豆瓣，与熊猫一致） */
    private val BOARDS = listOf(
        BoardSpec("剧集榜", "tv_hot"),
        BoardSpec("电影榜", "movie_real_time_hotest"),
        BoardSpec("动漫榜", "tv_animation"),
    )

    /** 每个榜请求条数：界面固定显示 5 条（照熊猫 `slice(0,5)`），不多取第 6 条 */
    private const val COUNT = 5

    /** 缓存有效期：10 分钟 */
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
    private var cache: Pair<Long, List<RankBoard>>? = null

    /**
     * 取三个榜；[force] = true 时忽略 10 分钟缓存（下拉刷新 / 手动重试）。
     * 全部为空返回 null，调用方据此不渲染整块。
     */
    suspend fun fetch(force: Boolean = false): List<RankBoard>? {
        cache?.let { (at, value) ->
            if (!force && System.currentTimeMillis() - at < TTL_MS) return value
        }
        val fresh = withContext(Dispatchers.IO) {
            coroutineScope {
                BOARDS.map { spec ->
                    async {
                        val items = runCatching { fetchBoard(spec.collection) }
                            .onFailure { Log.e(TAG, "fetch ${spec.collection} fail", it) }
                            .getOrDefault(emptyList())
                        spec.title to items
                    }
                }.awaitAll()
            }
        }.mapNotNull { (title, items) ->
            items.takeIf { it.isNotEmpty() }?.let { RankBoard(title, it) }
        }
        if (fresh.isEmpty()) return null
        cache = System.currentTimeMillis() to fresh
        return fresh
    }

    private suspend fun fetchBoard(collection: String): List<RankItem> {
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
            json.decodeFromString<ChartResp>(body).items.mapNotNull { it.toRankItem() }
        }
    }

    private fun ChartSubject.toRankItem(): RankItem? {
        val name = title.trim()
        if (name.isEmpty()) return null
        val cover = pic?.large.orEmpty().ifBlank { pic?.normal.orEmpty() }
        return RankItem(
            id = id.trim().ifEmpty { "douban-$name" },
            title = name,
            poster = withImageHeaders(cover),
            sub = subtitle(),
            score = (rating?.value ?: 0.0).coerceIn(0.0, 10.0),
        )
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

    /**
     * 副标题对齐熊猫的 `rankSub`（类型 + 年份）：
     * card_subtitle 形如「2026 / 中国大陆 / 剧情 古装 / 张黎 / 成毅 林更新」，
     * 取第 3 段的第一个词做类型、年份用 `year` 字段（缺失时退回第 1 段）。
     */
    private fun ChartSubject.subtitle(): String {
        val segments = cardSubtitle.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        val genre = segments.getOrNull(2)?.split(" ")?.firstOrNull()?.trim().orEmpty()
        val yearText = year.trim().ifEmpty { segments.getOrNull(0).orEmpty() }
        return listOf(genre, yearText).filter { it.isNotEmpty() }.joinToString(" · ")
    }
}
