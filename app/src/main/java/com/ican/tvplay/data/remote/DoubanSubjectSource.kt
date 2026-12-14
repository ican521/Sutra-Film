package com.ican.tvplay.data.remote

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "DoubanSubject"

/**
 * 卡片「类型 / 评分」的豆瓣数据源 —— 请求参数整体照抄熊猫TV（`bridge-*.js` 里的豆瓣客户端），
 * 只是换成 Kotlin + OkHttp：
 *
 * - 基址 `https://m.douban.com/rexxar/api/v2`，搜索 `search/movie?q=&start=0&count=30`；
 * - 请求头固定 iPhone Safari UA + `Referer: https://m.douban.com/movie/`
 *   （缺 Referer 会 400，用 okhttp/python UA 会 403/418，豆瓣只认浏览器特征）；
 * - 超时 9500ms，失败重试 1 次、间隔 450ms，只对 429 / 5xx / 网络错 / JSON 坏重试；
 * - 主通道挂了立刻走熊猫同款兜底：`movie.douban.com/j/subject_suggest?q=` 取 id →
 *   `rexxar/api/v2/movie/{id}` 拿 genres / rating / year / countries
 *   （实测：搜索入口被封 403 时，这两条依然是 200）；
 * - 缓存：命中 24 小时、未命中 30 分钟，落盘 `files/douban-cache.json`；
 * - 限速：最多 3 路并行（熊猫 libraryPage 也是 3 路），且相邻请求起点至少间隔 350ms ——
 *   一次性并发打过去必被 403，而且封的是 IP、要等很久才恢复。
 */
object DoubanSubjectSource {

    /** 豆瓣匹配结果：卡片副标题取 [genres]，右下角角标取 [score] */
    @Serializable
    data class Match(
        val key: String = "",
        val title: String = "",
        val genres: List<String> = emptyList(),
        val score: Double? = null,
        val year: Int = 0,
        val region: String = "",
        /** 落盘时间（判断 24 小时缓存是否过期） */
        val at: Long = 0L,
    )

    @Serializable
    private data class DiskCache(val v: Int = 1, val items: List<Match> = emptyList())

    private const val BASE = "https://m.douban.com/rexxar/api/v2"
    private const val SUGGEST = "https://movie.douban.com/j/subject_suggest?q="

    /** 熊猫同款 iPhone Safari UA（换 okhttp UA 直接 403） */
    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"
    private const val REFERER = "https://m.douban.com/movie/"
    private const val SUGGEST_REFERER = "https://movie.douban.com/"

    private const val TIMEOUT_MS = 9_500L
    private const val ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 450L
    /** 相邻豆瓣请求的最短间隔（限速；并发/连发会被 403 封 IP） */
    private const val MIN_GAP_MS = 350L
    private const val MAX_PARALLEL = 3
    private const val SEARCH_COUNT = 30

    private const val HIT_TTL_MS = 24L * 60 * 60 * 1000
    private const val MISS_TTL_MS = 30L * 60 * 1000
    /** 片名匹配最低分（100 完全相等 / 80 前缀 / 60 包含），低于它宁可不显示也不张冠李戴 */
    private const val MATCH_THRESHOLD = 60

    /** 豆瓣类型白名单（照抄熊猫 `ae` 集合）：card_subtitle 里的第二段按它过滤，避免把「中国大陆」当类型 */
    private val GENRE_WHITELIST = setOf(
        "剧情", "喜剧", "爱情", "动作", "科幻", "悬疑", "犯罪", "惊悚", "恐怖", "冒险",
        "奇幻", "战争", "历史", "传记", "音乐", "歌舞", "武侠", "灾难", "西部", "家庭",
        "运动", "动画", "纪录片", "短片", "儿童", "同性", "古装", "真人秀", "脱口秀",
        "戏曲", "舞台艺术", "黑色电影", "情色",
    )

    /** card_subtitle 里可能出现的中文类别词，位于段落最前面时要跳过 */
    private val SUBTITLE_TYPE_WORDS = setOf("电影", "电视剧", "综艺", "动漫", "纪录片")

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
        .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    private val semaphore = Semaphore(MAX_PARALLEL)
    private val gapLock = Mutex()
    private var lastRequestAt = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val hits = LinkedHashMap<String, Match>()
    private val misses = HashMap<String, Long>()
    private var cacheFile: File? = null
    @Volatile
    private var loaded = false
    private var saveScheduled = false

    /** 卡片副标题 / 角标的缓存键：片名 + 年份（同一部剧在不同分区只查一次） */
    fun keyOf(title: String, year: Int): String = "${title.trim().lowercase()}|$year"

    /** 启动时调用：定位缓存文件并把已有结果读进内存（不联网） */
    fun init(context: Context) {
        cacheFile = File(context.filesDir, "douban-cache.json")
        scope.launch { ensureLoaded() }
    }

    /** 内存里已经命中的结果（Compose 侧同步读取用；没有返回 null，不触发网络） */
    fun cached(title: String, year: Int): Match? {
        val key = keyOf(title, year)
        val hit = synchronized(hits) { hits[key] } ?: return null
        return hit.takeIf { System.currentTimeMillis() - it.at <= HIT_TTL_MS }
    }

    /**
     * 查询一条片名对应的豆瓣条目（类型 / 评分）。
     * 命中缓存直接返回；未命中走网络；彻底查不到返回 null，并且 30 分钟内不再重复请求。
     */
    suspend fun lookup(title: String, year: Int): Match? {
        val name = title.trim()
        if (name.isEmpty()) return null
        val key = keyOf(name, year)
        cached(name, year)?.let { return it }
        ensureLoaded()
        val now = System.currentTimeMillis()
        misses[key]?.let { if (now - it <= MISS_TTL_MS) return null }
        cached(name, year)?.let { return it }

        val found = semaphore.withPermit {
            rateLimit()
            fetchMatch(name, year)
        }
        if (found != null) {
            val stamped = found.copy(key = key, at = System.currentTimeMillis())
            synchronized(hits) { hits[key] = stamped }
            synchronized(misses) { misses.remove(key) }
            scheduleSave()
            Log.d(TAG, "hit $name -> ${stamped.genres} ${stamped.score}")
            return stamped
        }
        synchronized(misses) { misses[key] = System.currentTimeMillis() }
        Log.d(TAG, "miss $name")
        return null
    }

    /** 两次请求起点之间至少隔 [MIN_GAP_MS]，把「并发变连发」的概率降到豆瓣不封的节奏 */
    private suspend fun rateLimit() {
        gapLock.withLock {
            val wait = MIN_GAP_MS - (System.currentTimeMillis() - lastRequestAt)
            if (wait > 0) delay(wait)
            lastRequestAt = System.currentTimeMillis()
        }
    }

    /** 主通道（搜索）→ 兜底通道（suggest + 条目详情） */
    private suspend fun fetchMatch(title: String, year: Int): Match? {
        runCatching { searchMovie(title, year) }
            .onSuccess { if (it != null) return it }
            .onFailure { Log.w(TAG, "search fail, fallback to suggest: ${it.message}") }
        return runCatching { suggestThenSubject(title, year) }
            .onFailure { Log.w(TAG, "suggest fallback fail: ${it.message}") }
            .getOrNull()
    }

    /** 主通道：search/movie，一次请求就带回类型（card_subtitle 第二段）、评分、年份、地区 */
    private suspend fun searchMovie(title: String, year: Int): Match? {
        val url = "$BASE/search/movie?q=${encode(title)}&start=0&count=$SEARCH_COUNT"
        val body = get(url, REFERER) ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val items = (root["items"] as? JsonArray) ?: return null
        val candidates = items.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            // 豆瓣会把广告/人物卡也塞进 items，只认 card == subject 或干脆没标 card 的
            val card = obj.str("card")
            if (card.isNotEmpty() && card != "subject") return@mapNotNull null
            val target = (obj["target"] as? JsonObject) ?: obj
            val name = target.str("title")
            if (name.isEmpty()) return@mapNotNull null
            val targetType = target.str("target_type").ifEmpty { target.str("type") }
            if (targetType.isNotEmpty() && targetType != "movie" && targetType != "tv") {
                return@mapNotNull null
            }
            val subtitle = parseCardSubtitle(target.str("card_subtitle"))
            val genres = (target.strList("genres") + subtitle.genres).distinct()
            val candidateYear = target.str("year").toIntOrNull() ?: subtitle.year
            val region = target.strList("countries").firstOrNull() ?: subtitle.region
            val score = (target["rating"] as? JsonObject)?.double("value")
                ?: target.doubleOrNull("rate")
            Match(
                title = name,
                genres = genres,
                score = score,
                year = candidateYear,
                region = region,
            )
        }
        return pickBest(candidates, title, year)
    }

    /** 兜底通道：subject_suggest 拿 id（这条在搜索被封时仍是 200）→ 条目详情拿 genres / rating */
    private suspend fun suggestThenSubject(title: String, year: Int): Match? {
        val body = get(SUGGEST + encode(title), SUGGEST_REFERER) ?: return null
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return null
        data class Suggest(val id: String, val title: String, val year: Int)

        val list = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.str("id")
            val name = obj.str("title")
            if (id.isEmpty() || !id.all { it.isDigit() } || name.isEmpty()) return@mapNotNull null
            Suggest(id, name, obj.str("year").toIntOrNull() ?: 0)
        }
        val best = list.maxByOrNull { titleScore(it.title, title, it.year, year) } ?: return null
        if (titleScore(best.title, title, best.year, year) < MATCH_THRESHOLD) return null

        val subjectBody = get("$BASE/movie/${best.id}", REFERER) ?: return null
        val subject = runCatching { json.parseToJsonElement(subjectBody).jsonObject }.getOrNull()
            ?: return null
        val genres = subject.strList("genres")
        if (genres.isEmpty()) return null
        return Match(
            title = subject.str("title").ifEmpty { best.title },
            genres = genres,
            score = (subject["rating"] as? JsonObject)?.double("value"),
            year = subject.str("year").toIntOrNull() ?: best.year,
            region = subject.strList("countries").firstOrNull().orEmpty(),
        )
    }

    /** 候选评分：片名完全相等 > 前缀（「遮天」↔「遮天 年番1」）> 包含；年份相同加分、差 2 年以上扣分 */
    private fun pickBest(candidates: List<Match>, title: String, year: Int): Match? {
        val ranked = candidates
            .map { it to titleScore(it.title, title, it.year, year) }
            .filter { it.second >= MATCH_THRESHOLD }
            .sortedByDescending { it.second }
        return ranked.firstOrNull()?.first
    }

    private fun titleScore(candidate: String, query: String, candidateYear: Int, queryYear: Int): Int {
        val a = normalizeTitle(candidate)
        val b = normalizeTitle(query)
        if (a.isEmpty() || b.isEmpty()) return 0
        val base = when {
            a == b -> 100
            a.startsWith(b) || b.startsWith(a) -> 80
            a.contains(b) || b.contains(a) -> 60
            else -> 0
        }
        if (base == 0) return 0
        if (candidateYear > 0 && queryYear > 0) {
            val diff = kotlin.math.abs(candidateYear - queryYear)
            return base + when {
                diff == 0 -> 10
                diff == 1 -> 2
                diff >= 2 -> -20
                else -> 0
            }
        }
        return base
    }

    /** 片名归一化：去空白 / 书名号 / 标点 / 季数番外后缀，只留字母数字汉字 */
    private fun normalizeTitle(raw: String): String {
        var s = raw.lowercase()
        s = s.replace(Regex("[\\s《》〈〉「」『』·:：,，.。!！?？'\"“”‘’()（）\\[\\]【】—\\-–_/\\\\|]+"), "")
        s = s.replace(Regex("(年番|第\\d+季|season\\d+|s\\d{1,2})"), "")
        return s.trim()
    }

    /** 解析 card_subtitle：「中国大陆 / 动作 动画 奇幻 / 王裕仁 林宇航 / …」，第二段才是类型 */
    private fun parseCardSubtitle(raw: String): SubtitleInfo {
        if (raw.isBlank()) return SubtitleInfo()
        val parts = raw.split("/").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        var year = 0
        parts.firstOrNull()?.toIntOrNull()?.let { if (it in 1900..2100) { year = it; parts.removeAt(0) } }
        parts.firstOrNull()?.let { if (it in SUBTITLE_TYPE_WORDS) parts.removeAt(0) }
        val region = parts.getOrNull(0).orEmpty()
        val genres = parts.getOrNull(1)
            ?.split(Regex("\\s+"))
            ?.map { it.trim() }
            ?.filter { it in GENRE_WHITELIST }
            .orEmpty()
        return SubtitleInfo(year = year, region = region, genres = genres)
    }

    private data class SubtitleInfo(
        val year: Int = 0,
        val region: String = "",
        val genres: List<String> = emptyList(),
    )

    /** 带重试的 GET：429 / 5xx / 网络错 / JSON 坏才重试，其它（403、400）直接失败交给兜底通道 */
    private suspend fun get(url: String, referer: String): String? = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(ATTEMPTS) { attempt ->
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Referer", referer)
                    .header("User-Agent", UA)
                    .build()
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    when {
                        code == 404 -> return@withContext null
                        code == 429 || code >= 500 -> throw RetryableHttpException(code)
                        code in 200..299 -> return@withContext response.body?.string().orEmpty()
                        else -> throw IllegalStateException("HTTP $code")
                    }
                }
            } catch (e: Exception) {
                lastError = e
                if (e !is RetryableHttpException && e !is java.io.IOException) throw e
                if (attempt < ATTEMPTS - 1) delay(RETRY_DELAY_MS)
            }
        }
        Log.w(TAG, "get fail after retry: $url (${lastError?.message})")
        null
    }

    private class RetryableHttpException(code: Int) : IllegalStateException("HTTP $code")

    // ---- 缓存落盘 ----

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            val file = cacheFile ?: return
            runCatching {
                if (!file.exists()) return
                val cache = json.decodeFromString<DiskCache>(file.readText())
                val now = System.currentTimeMillis()
                synchronized(hits) {
                    cache.items
                        .filter { it.key.isNotEmpty() && now - it.at <= HIT_TTL_MS }
                        .forEach { hits[it.key] = it }
                }
                Log.d(TAG, "cache loaded ${hits.size}")
            }.onFailure { Log.w(TAG, "cache load fail", it) }
        }
    }

    /** 落盘防抖 1.5 秒：一屏卡片连续命中时只写一次 */
    private fun scheduleSave() {
        synchronized(this) {
            if (saveScheduled) return
            saveScheduled = true
        }
        scope.launch {
            delay(1_500)
            synchronized(this@DoubanSubjectSource) { saveScheduled = false }
            runCatching {
                val file = cacheFile ?: return@runCatching
                val now = System.currentTimeMillis()
                val items = synchronized(hits) {
                    hits.values
                        .filter { now - it.at <= HIT_TTL_MS }
                        .sortedByDescending { it.at }
                        .take(600)
                }
                file.writeText(json.encodeToString(DiskCache(items = items)))
            }.onFailure { Log.w(TAG, "cache save fail", it) }
        }
    }

    // ---- JSON 取值小工具 ----

    private fun encode(raw: String): String =
        java.net.URLEncoder.encode(raw, "UTF-8")

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.content.orEmpty()

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()

    private fun JsonObject.double(key: String): Double? = doubleOrNull(key)

    private fun JsonObject.strList(key: String): List<String> =
        (this[key] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
}
