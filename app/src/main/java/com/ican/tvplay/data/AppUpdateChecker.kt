package com.ican.tvplay.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 检测到有新版本时的信息。
 *
 * @param tag Release tag，如 2026.12.15
 * @param version 去掉 v 前缀的版本号，用于比较与展示
 * @param apkUrl 交给浏览器直接下载的地址
 * @param notes 该版本的更新条目（已去掉 Markdown 记号，最多 [MAX_NOTES] 条）；抓不到时为空
 */
data class AppUpdateInfo(
    val tag: String,
    val version: String,
    val apkUrl: String,
    val notes: List<String> = emptyList(),
)

/**
 * 启动时的更新检测（只检测、不下载，下载交给系统浏览器）。
 *
 * 不访问 api.github.com（部分网络下 443 不通），全部走 github.com 主站：
 * 1. GET /releases/latest 会被 302 到 /releases/tag/<tag>，跟随重定向后取最终 URL 里的 tag；
 * 2. 再 GET /releases/tag/<tag>，从 HTML 的 `markdown-body` 区块里取出更新说明文字。
 * 下载地址按发布命名规则拼出 releases/download/<tag>/Sutra-Film-<版本>.apk，
 * GitHub 会再 302 到带签名的临时直链，由浏览器处理，因此签名会过期也不影响。
 *
 * 更新说明抓取失败不影响更新提示本身：notes 为空时弹窗退回只显示版本号。
 */
object AppUpdateChecker {

    private const val TAG = "AppUpdate"
    private const val REPO = "https://github.com/ican521/Sutra-Film"

    /** 弹窗里最多列几条，超出的丢弃（避免弹窗被撑爆） */
    private const val MAX_NOTES = 8
    /** 单条最多保留多少字 */
    private const val MAX_NOTE_CHARS = 60

    private const val PREFS = "app_update_cache"
    private const val KEY_TAG = "notes_tag"
    private const val KEY_NOTES = "notes_body"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** 有更新返回新版本信息；已是最新或检测失败（静默）返回 null */
    suspend fun check(context: Context, currentVersion: String): AppUpdateInfo? =
        withContext(Dispatchers.IO) {
            Log.d(TAG, "check start, current=$currentVersion")
            runCatching {
                val tag = fetchLatestTag() ?: return@withContext null
                val version = tag.removePrefix("v")
                val newer = isNewer(version, currentVersion)
                Log.d(TAG, "latest tag=$tag version=$version newer=$newer")
                if (!newer) return@withContext null
                AppUpdateInfo(
                    tag = tag,
                    version = version,
                    apkUrl = "$REPO/releases/download/$tag/Sutra-Film-$version.apk",
                    notes = fetchNotes(context, tag),
                )
            }.onFailure {
                Log.e(TAG, "check fail: ${it.javaClass.simpleName}: ${it.message}", it)
            }.getOrNull()
        }

    /** 跟随 /releases/latest 的 302，取最终落在 /releases/tag/<tag> 上的 tag */
    private fun fetchLatestTag(): String? {
        val request = Request.Builder()
            .url("$REPO/releases/latest")
            .header("User-Agent", "Sutra-Film-Android")
            .build()
        client.newCall(request).execute().use { response ->
            val finalUrl = response.request.url.toString()
            Log.d(TAG, "http code=${response.code} finalUrl=$finalUrl")
            if (!response.isSuccessful) return null
            return finalUrl.substringAfter("/releases/tag/", "")
                .substringBefore('/')
                .takeIf { it.isNotBlank() }
        }
    }

    /**
     * 取该 tag 的更新说明：同一个 tag 命中缓存就不再请求（每次冷启动都抓一遍页面没必要）。
     */
    private fun fetchNotes(context: Context, tag: String): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_TAG, null) == tag) {
            val cached = prefs.getString(KEY_NOTES, null)
            if (!cached.isNullOrBlank()) {
                return cached.split('\n').filter { it.isNotBlank() }
            }
        }
        val notes = fetchReleaseNotes(tag)
        if (notes.isNotEmpty()) {
            prefs.edit().putString(KEY_TAG, tag).putString(KEY_NOTES, notes.joinToString("\n")).apply()
        }
        return notes
    }

    /** 抓 Release 页面 HTML，提取描述区块并清洗成条目列表 */
    private fun fetchReleaseNotes(tag: String): List<String> = runCatching {
        val request = Request.Builder()
            .url("$REPO/releases/tag/$tag")
            .header("User-Agent", "Sutra-Film-Android")
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.d(TAG, "notes http code=${response.code}")
                return emptyList()
            }
            response.body?.string().orEmpty()
        }
        val parsed = parseNotes(html)
        Log.d(TAG, "notes count=${parsed.size}")
        parsed
    }.onFailure {
        Log.e(TAG, "notes fail: ${it.javaClass.simpleName}: ${it.message}", it)
    }.getOrDefault(emptyList())

    /**
     * 从页面里截出 `markdown-body` 区块再逐行清洗。
     *
     * 只做「够用」的处理：优先取 `<li>` 列表项（发布说明基本都是列表），
     * 没有列表时退回按纯文本行取；标题（`<h2>`「本次更新」这类）一律丢弃，
     * 列表符号、粗体、行内代码记号去掉，链接只留文字。
     * GitHub 的 Release 描述是服务端渲染的、结构稳定，所以用字符串截取而不是引入 HTML 解析库。
     */
    private fun parseNotes(html: String): List<String> {
        val start = html.indexOf("markdown-body")
        if (start < 0) return emptyList()
        val bodyStart = html.indexOf('>', start)
        if (bodyStart < 0) return emptyList()
        // 描述区块的结束点：下一个 </div> 之前的内容足够覆盖列表
        val end = html.indexOf("</div>", bodyStart).takeIf { it > bodyStart } ?: html.length
        val body = html.substring(bodyStart + 1, end)

        val listItems = Regex("<li[^>]*>(.*?)</li>", RegexOption.DOT_MATCHES_ALL)
            .findAll(body)
            .map { it.groupValues[1] }
            .toList()
        // 有列表就只取列表项；没有列表（纯段落写法的发布说明）退回按行取
        val rawLines = listItems.ifEmpty { body.split('\n') }

        return rawLines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { !it.startsWith("<h", ignoreCase = true) }   // <h2>本次更新</h2> 这类小标题
            .filter { !it.startsWith("<ul") && !it.startsWith("<ol") && !it.startsWith("</") }
            .map { stripHtml(it) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.removePrefix("- ").removePrefix("* ").removePrefix("• ").trim() }
            .map { it.replace("**", "").replace("__", "").replace("`", "") }
            .map { it.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1") }
            .filter { it.isNotEmpty() && it != "本次更新" && !it.endsWith("：") }
            .map { if (it.length > MAX_NOTE_CHARS) it.take(MAX_NOTE_CHARS) + "…" else it }
            .take(MAX_NOTES)
            .toList()
    }

    private fun stripHtml(line: String): String = line
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")

    /**
     * 版本号规则：主段为发布日期（2026.12.11），同日多次发布追加 -2、-3。
     * 先按段比日期，再比同日序号（无序号视为 1）。
     */
    private fun isNewer(remote: String, local: String): Boolean {
        fun parse(v: String): Pair<List<Int>, Int> {
            val date = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val seq = v.substringAfter('-', "1").toIntOrNull() ?: 1
            return date to seq
        }
        val (remoteDate, remoteSeq) = parse(remote)
        val (localDate, localSeq) = parse(local)
        for (i in 0 until maxOf(remoteDate.size, localDate.size)) {
            val r = remoteDate.getOrElse(i) { 0 }
            val l = localDate.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return remoteSeq > localSeq
    }
}