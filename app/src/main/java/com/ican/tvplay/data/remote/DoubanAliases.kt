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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 豆瓣长番的「集数区间」（照熊猫 `service.ts` 的 `episodeRange` / `runOf`）。
 *
 * 豆瓣把超长连载番每一段单独做成一个条目，并在别名里写明这一段覆盖第几集到第几集：
 * 「凡人修仙传 第177-228集」「吞噬星空131-156集」「仙逆 第077-128集」；
 * 而采集站只有一条整部记录，从第 1 集编号。定位到「年番4」这类条目要走的链路是：
 *
 * 标题 → 豆瓣搜索（`search/movie`）取 subject id → 详情（`tv/<id>` 或 `movie/<id>`）取 `aka`
 * → 解析出区间 → 由 [DoubanRoutePlay] 把命中线路的选集裁到这一段并重新从 1 编号。
 *
 * 只在标题**带季数/年番后缀**时才查（不带后缀的条目本身就是第一段，不需要区间），
 * 且整条链路与采集站搜索并行，不占点击的关键路径。
 */
object DoubanAliases {

    private const val TAG = "DoubanRoutePlay"
    private const val BASE = "https://m.douban.com/rexxar/api/v2"

    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    /** 豆瓣 rexxar 接口必须带 m 站 Referer，否则 403 */
    private const val REFERER = "https://m.douban.com/movie/"

    /** 结果缓存：同一部片反复点、切集回看不重复查（区间是标题的纯函数） */
    private const val TTL_MS = 30 * 60_000L

    /**
     * 查不到时的缓存：只留 2 分钟。豆瓣接口限流、网络抖一下都会查不到，
     * 若和命中的一样缓存半小时，这部片半小时内都会退回播第 1 集。
     */
    private const val MISS_TTL_MS = 2 * 60_000L

    /** 一个区间：别名里的段名 + 起止集号（采集站整部记录里的真实集号） */
    data class Range(val name: String, val first: Int, val last: Int) {
        /** 这一段一共几集（选集列表的长度） */
        val count: Int get() = last - first + 1
    }

    private class Entry(val range: Range?, val at: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    /**
     * 按片名解析集数区间；没有季数后缀、查不到、或别名里没有区间都返回 null
     * （调用方据此按整部全集播放，与改动前一致）。
     */
    suspend fun rangeOf(title: String): Range? = withContext(Dispatchers.IO) {
        val keyword = title.trim()
        if (keyword.isEmpty()) return@withContext null
        // 不带季数/年番后缀 = 这一段就是整部的开头，不需要截取
        val base = DoubanRoutePlay.stripSeasonSuffix(keyword)
        if (base == keyword) return@withContext null
        cache[keyword]?.let { entry ->
            val ttl = if (entry.range != null) TTL_MS else MISS_TTL_MS
            if (System.currentTimeMillis() - entry.at < ttl) return@withContext entry.range
        }
        val range = runCatching { query(keyword, base) }
            .onFailure { Log.w(TAG, "alias $keyword fail: ${it.message}") }
            .getOrNull()
        cache[keyword] = Entry(range, System.currentTimeMillis())
        if (range != null) {
            Log.d(TAG, "alias $keyword -> ${range.name} ${range.first}-${range.last}")
        }
        range
    }

    /** 搜索 → 详情 → 别名区间，任一环节拿不到就返回 null */
    private fun query(keyword: String, base: String): Range? {
        val searchUrl = "$BASE/search/movie?q=${encodeURIComponent(keyword)}&start=0&count=6"
        val hits = get(searchUrl)?.let { json.decodeFromString<SearchResp>(it).items }.orEmpty()
        if (hits.isEmpty()) return null
        val baseKey = DoubanRoutePlay.normalize(base)
        val targets = hits.mapNotNull { row ->
            val target = row.target ?: return@mapNotNull null
            if (target.id.isBlank() || target.title.isBlank()) return@mapNotNull null
            Triple(target.id, target.title.trim(), row.targetType.ifBlank { "tv" })
        }
        // 先认标题完全一致的那条（搜「凡人修仙传 年番4」第一条就是它），再退回同一 base 的第一条
        val target = targets.firstOrNull { it.second == keyword }
            ?: targets.firstOrNull {
                DoubanRoutePlay.normalize(DoubanRoutePlay.stripSeasonSuffix(it.second)) == baseKey
            }
            ?: return null

        val kinds = if (target.third == "tv") listOf("tv", "movie") else listOf("movie", "tv")
        for (kind in kinds) {
            val detail = get("$BASE/$kind/${target.first}")
                ?.let { runCatching { json.decodeFromString<Detail>(it) }.getOrNull() }
                ?: continue
            val range = detail.aka.asSequence()
                .mapNotNull { parseRange(it) }
                .firstOrNull { DoubanRoutePlay.normalize(it.name) == baseKey }
                ?: continue
            // 段被延长过时别名与总集数会打架，取更长的那个（熊猫同口径）
            val extended = if (detail.episodesCount > 0) range.first + detail.episodesCount - 1 else 0
            return range.copy(last = maxOf(range.last, extended))
        }
        return null
    }

    /** 「凡人修仙传 第177-228集」「吞噬星空131-156集」「仙逆 第077-128集」 */
    private val RANGE = Regex("""^(.+?)\s*第?\s*(\d{1,4})\s*[-—~至]\s*(\d{1,4})\s*[集话]$""")

    private fun parseRange(alias: String): Range? {
        val match = RANGE.find(alias.trim()) ?: return null
        val name = match.groupValues[1].trim()
        if (name.isEmpty() || name == "第") return null
        val first = match.groupValues[2].toIntOrNull() ?: return null
        val last = match.groupValues[3].toIntOrNull() ?: return null
        return if (first >= 1 && last >= first) Range(name, first, last) else null
    }

    private fun get(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body?.string()
        }
    }.getOrNull()

    private fun encodeURIComponent(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

    @Serializable
    private data class SearchResp(val items: List<SearchRow> = emptyList())

    @Serializable
    private data class SearchRow(
        val target: Target? = null,
        @SerialName("target_type") val targetType: String = "",
    )

    @Serializable
    private data class Target(val id: String = "", val title: String = "")

    @Serializable
    private data class Detail(
        val aka: List<String> = emptyList(),
        @SerialName("episodes_count") val episodesCount: Int = 0,
    )
}
