package com.ican.tvplay.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val SEARCH_TAG = "DoubanSearch"

/**
 * 跨站源搜索页里「豆瓣（内置）」一路的搜索结果条目：
 * 只承载搜索卡片要展示的元数据；可播线路不在这里取，点卡片后按
 * [DoubanRoutePlay.idOf] 生成 `douban_<片名>` ID，由播放页聚合内置线路。
 */
data class DoubanHit(
    val id: String,
    val title: String,
    val poster: String,
    val year: Int,
    val score: Double,
    val region: String,
    val genre: String,
    val director: String,
    val actor: String,
    val description: String,
    /** 详情路径类型：tv / movie（搜索接口 target_type） */
    val kind: String = "movie",
)

/**
 * 豆瓣关键词搜索数据源（对齐项目既有豆瓣取数口径）：
 * - 先打 `/search/movie` 拿命中条目（标题 / 年份 / 签名小封面 / 副标题）；
 * - 再逐条**串行**拉详情 `/$kind/<id>`，取标准海报大图 `pic.large → pic.normal`，
 *   以及地区 / 类型 / 主创 / 简介；单条详情失败不拖垮整轮，退回搜索条目自带字段；
 * - 走项目既有 FallbackDns + 共享连接池，海报地址按约定拼 Referer / UA 后缀。
 */
object DoubanSearchSource {

    private const val BASE = "https://m.douban.com/rexxar/api/v2"

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    /** 豆瓣 rexxar 接口必须带 m 站 Referer，否则 403 */
    private const val REFERER = "https://m.douban.com/movie/"

    /** 一次搜索最多取多少条；每条都要补一次详情，条数控制住避免请求堆积 */
    private const val COUNT = 12

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectionPool(VodApiClient.sharedPool)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    /** 按关键词搜索豆瓣；全部失败返回空列表 */
    suspend fun search(keyword: String): List<DoubanHit> = withContext(Dispatchers.IO) {
        val key = keyword.trim()
        if (key.isEmpty()) return@withContext emptyList()
        val hits = runCatching { fetchSearch(key) }
            .onFailure { Log.e(SEARCH_TAG, "search fail: ${it.message}", it) }
            .getOrDefault(emptyList())
        if (hits.isEmpty()) return@withContext emptyList()
        // 逐条串行补详情取大图与主创：禁止并发（豆瓣按 IP 403 封禁，踩过 12 路并发被封）；
        // 单条失败退回搜索条目自带字段，不拖垮整轮
        hits.map { runCatching { enrich(it) }.getOrDefault(it) }
    }

    private fun fetchSearch(keyword: String): List<DoubanHit> {
        val url = "$BASE/search/movie?q=${encodeURIComponent(keyword)}&start=0&count=$COUNT"
        val body = request(url)
        val resp = json.decodeFromString<SearchResp>(body)
        return resp.items.mapNotNull { row ->
            val target = row.target ?: return@mapNotNull null
            val name = target.title.trim()
            val id = target.id.trim()
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            val kind = row.targetType.ifBlank { "movie" }.let { if (it == "tv") "tv" else "movie" }
            val subtitle = target.cardSubtitle.split("/").map { it.trim() }
            DoubanHit(
                id = id,
                title = name,
                poster = withImageHeaders(target.coverUrl),
                year = target.year.takeIf { it.matches(Regex("^\\d{4}$")) }?.toIntOrNull() ?: 0,
                score = (target.rating?.value ?: 0.0).coerceIn(0.0, 10.0),
                region = subtitle.getOrNull(0).orEmpty(),
                genre = subtitle.getOrNull(1).orEmpty(),
                director = "",
                actor = "",
                description = "",
                kind = kind,
            )
        }
    }

    /** 详情补全：大图海报 + 地区/类型/主创/简介；详情字段缺失时保留搜索条目原值 */
    private fun enrich(hit: DoubanHit): DoubanHit {
        val body = request("$BASE/${hit.kind}/${hit.id}")
        val detail = runCatching { json.decodeFromString<DetailResp>(body) }.getOrNull() ?: return hit
        val poster = listOf(detail.pic?.large, detail.pic?.normal, detail.coverUrl)
            .firstOrNull { !it.isNullOrBlank() }
            .orEmpty()
        val finalPoster = if (poster.isNotBlank()) withImageHeaders(poster) else hit.poster
        val region = detail.countries.joinToString(" / ").ifBlank { hit.region }
        val genre = detail.genres.firstOrNull().orEmpty().ifBlank { hit.genre }
        val director = detail.directors.joinToString(" / ") { it.name }
        val actor = detail.actors.joinToString(" / ") { it.name }
        val year = detail.year.takeIf { it.matches(Regex("^\\d{4}$")) }?.toIntOrNull() ?: hit.year
        return hit.copy(
            poster = finalPoster,
            year = year,
            region = region,
            genre = genre,
            director = director,
            actor = actor,
            description = detail.intro.trim(),
        )
    }

    private fun request(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    private fun encodeURIComponent(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

    /** 豆瓣图片 CDN 不带 Referer 直接 418：按项目约定把请求头拼进 URL，交给海报加载统一处理 */
    private fun withImageHeaders(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return ""
        return "$clean@Referer=$REFERER@User-Agent=$UA"
    }

    @Serializable
    private data class SearchResp(val items: List<SearchRow> = emptyList())

    @Serializable
    private data class SearchRow(
        val target: SearchTarget? = null,
        @SerialName("target_type") val targetType: String = "",
    )

    @Serializable
    private data class SearchTarget(
        val id: String = "",
        val title: String = "",
        val year: String = "",
        @SerialName("cover_url") val coverUrl: String = "",
        val rating: SearchRating? = null,
        @SerialName("card_subtitle") val cardSubtitle: String = "",
    )

    @Serializable
    private data class SearchRating(val value: Double = 0.0)

    @Serializable
    private data class DetailResp(
        val pic: DetailPic? = null,
        @SerialName("cover_url") val coverUrl: String = "",
        val year: String = "",
        val genres: List<String> = emptyList(),
        val countries: List<String> = emptyList(),
        val directors: List<NameRef> = emptyList(),
        val actors: List<NameRef> = emptyList(),
        val intro: String = "",
    )

    @Serializable
    private data class DetailPic(val large: String = "", val normal: String = "")

    @Serializable
    private data class NameRef(val name: String = "")
}
