package com.ican.tvplay.player.music

import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.mozilla.universalchardet.UniversalDetector
import java.io.File
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class LyricLine(val timeMs: Long, val text: String)

private enum class LrcFormat { LRC, SRT, ASS }

/**
 * 歌词加载/解析（LRC / SRT / ASS），移植自 CatTV `ui/music/MusicLrc.kt`。
 * 支持 http(s) 地址、data: URI（含 base64）、本地文件路径。
 */
object MusicLrc {

    private const val TAG = "MusicLrc"

    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val wordTag = Regex("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>")
    private val srtTime = Regex("(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->")
    private val breakTag = Regex("(?i)<br\\s*/?>")
    private val htmlTag = Regex("<[^>]{1,20}>")
    private val braceTag = Regex("\\{[^}]{0,40}\\}")
    private val assTag = Regex("\\{[^}]*\\}")
    private val assBreak = Regex("\\\\[Nn]")
    private val assDialogue = Regex("(?im)^[ \\t]*dialogue[ \\t]*:")

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/94.0.4606.54 Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun load(source: String?): List<LyricLine> {
        val path = source?.trim().orEmpty()
        if (path.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val inline = !path.startsWith("data:") &&
                !path.startsWith("http://") &&
                !path.startsWith("https://") &&
                (path.contains('\n') || timeTag.containsMatchIn(path) || path.contains("-->"))
            val raw = if (inline) {
                path
            } else {
                try {
                    read(path)
                } catch (e: CancellationException) {
                    throw e
                } catch (th: Throwable) {
                    Log.w(TAG, "lyric load failed: ${th.message}")
                    null
                }
            }
            if (raw.isNullOrBlank()) {
                Log.i(TAG, "lyric raw empty kind=${if (inline) "inline" else kindOf(path)} srcLen=${path.length}")
                emptyList()
            } else {
                val text = unwrapJson(raw)
                val lines = parse(text)
                Log.i(
                    TAG,
                    "lyric raw len=${raw.length} format=${formatOf(text)} lines=${lines.size} " +
                        "sample=${text.take(140).replace('\n', ' ')}",
                )
                lines
            }
        }
    }

    private fun kindOf(path: String): String = when {
        path.startsWith("data:") -> "data"
        path.startsWith("http://") || path.startsWith("https://") -> "http"
        else -> "file"
    }

    /**
     * 部分站源给的歌词地址返回的是 JSON / JSONP（如网易云 {lrc:{lyric:"..."}}），
     * 先解包再按 LRC 解析：兼容回调包裹、任意层级对象/数组，递归找最像歌词的字符串。
     */
    private fun unwrapJson(raw: String): String {
        var trimmed = raw.trim().removePrefix("\uFEFF").trim()
        if (trimmed.endsWith(");")) trimmed = trimmed.removeSuffix(");").trimEnd()
        val brace = trimmed.indexOfFirst { it == '{' || it == '[' }
        if (brace < 0) return raw
        if (brace > 0) {
            val prefix = trimmed.substring(0, brace).trim()
            if (prefix.isNotEmpty() && !prefix.matches(Regex("[A-Za-z_$][\\w$.]*\\("))) return raw
            trimmed = trimmed.substring(brace)
        }
        val found = ArrayList<String>()
        runCatching {
            if (trimmed.startsWith("[")) collectJsonStrings(org.json.JSONArray(trimmed), found, 0)
            else collectJsonStrings(org.json.JSONObject(trimmed), found, 0)
        }
        if (found.isEmpty()) return raw
        return found.maxByOrNull { scoreLyricText(it) }?.takeIf { scoreLyricText(it) > 0 } ?: raw
    }

    private fun collectJsonStrings(value: Any?, out: MutableList<String>, depth: Int) {
        if (value == null || depth > 6) return
        when (value) {
            is String -> {
                val text = value
                if (text.length >= 2 && text.contains('\n')) out.add(text)
                val nested = text.trim()
                if (nested.startsWith("{") || nested.startsWith("[")) {
                    runCatching {
                        if (nested.startsWith("[")) collectJsonStrings(org.json.JSONArray(nested), out, depth + 1)
                        else collectJsonStrings(org.json.JSONObject(nested), out, depth + 1)
                    }
                }
            }
            is org.json.JSONObject -> {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectJsonStrings(value.opt(key), out, depth + 1)
                }
            }
            is org.json.JSONArray -> {
                for (i in 0 until value.length()) collectJsonStrings(value.opt(i), out, depth + 1)
            }
        }
    }

    private fun scoreLyricText(text: String): Int {
        if (text.isBlank()) return -1
        val tags = timeTag.findAll(text).count()
        if (tags > 0) return tags * 100 + text.length
        if (text.contains("-->") || isAss(text)) return 100 + text.length
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 2) return -1
        val lower = text.lowercase()
        if (lower.contains("<html") || lower.contains("<!doctype") || lower.contains("<script")) return -1
        return lines.size * 10 + text.length
    }

    private fun formatOf(raw: String): LrcFormat = when {
        raw.contains("-->") -> LrcFormat.SRT
        isAss(raw) -> LrcFormat.ASS
        else -> LrcFormat.LRC
    }

    private fun isAss(raw: String): Boolean =
        raw.contains("[Script Info]", ignoreCase = true) || assDialogue.containsMatchIn(raw)

    fun parse(raw: String): List<LyricLine> {
        val format = formatOf(raw)
        return when (format) {
            LrcFormat.SRT -> parseSrt(raw)
            LrcFormat.ASS -> parseAss(raw)
            LrcFormat.LRC -> parseLrc(raw)
        }
    }

    private fun parseAss(raw: String): List<LyricLine> {
        val lines = ArrayList<LyricLine>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) continue
            val fields = trimmed.substringAfter(':').split(",", limit = 10)
            if (fields.size < 10) continue
            val start = assTimeMs(fields[1]) ?: continue
            val text = fields[9]
                .replace(assTag, "")
                .replace(assBreak, "\n")
                .replace("\\h", " ")
                .trim()
            if (text.isEmpty()) continue
            lines.add(LyricLine(start, text))
        }
        lines.sortBy { it.timeMs }
        return lines
    }

    private fun assTimeMs(value: String): Long? {
        val parts = value.trim().split(':')
        if (parts.size < 3) return null
        val hour = parts[0].toLongOrNull() ?: return null
        val minute = parts[1].toLongOrNull() ?: return null
        val second = parts[2].toDoubleOrNull() ?: return null
        return hour * 3_600_000 + minute * 60_000 + (second * 1000).roundToLong()
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val lines = ArrayList<LyricLine>()
        for (line in raw.lineSequence()) {
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val text = wordTag.replace(line.substring(tags.last().range.last + 1), "").trim()
            if (text.isEmpty()) continue
            for (tag in tags) {
                val minute = tag.groupValues[1].toLongOrNull() ?: continue
                val second = tag.groupValues[2].toLongOrNull() ?: continue
                lines.add(LyricLine(minute * 60_000 + second * 1000 + fractionMs(tag.groupValues[3]), text))
            }
        }
        lines.sortBy { it.timeMs }
        return lines
    }

    private fun parseSrt(raw: String): List<LyricLine> {
        val lines = ArrayList<LyricLine>()
        for (block in raw.split(Regex("\\r?\\n\\s*\\r?\\n"))) {
            val rows = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timeRow = rows.indexOfFirst { srtTime.containsMatchIn(it) }
            if (timeRow < 0) continue
            val match = srtTime.find(rows[timeRow]) ?: continue
            val text = rows.drop(timeRow + 1).joinToString("\n")
                .let { breakTag.replace(it, "\n") }
                .let { htmlTag.replace(braceTag.replace(it, ""), "") }
                .trim()
            if (text.isEmpty()) continue
            val hour = match.groupValues[1].toLong()
            val minute = match.groupValues[2].toLong()
            val second = match.groupValues[3].toLong()
            val ms = match.groupValues[4].padEnd(3, '0').take(3).toLong()
            lines.add(LyricLine(hour * 3_600_000 + minute * 60_000 + second * 1000 + ms, text))
        }
        lines.sortBy { it.timeMs }
        return lines
    }

    private fun fractionMs(value: String): Long = when (value.length) {
        0 -> 0L
        1 -> value.toLongOrNull().orZero() * 100
        2 -> value.toLongOrNull().orZero() * 10
        else -> value.take(3).toLongOrNull().orZero()
    }

    private fun Long?.orZero(): Long = this ?: 0L

    private suspend fun read(source: String): String? = when {
        source.startsWith("data:") -> decodeDataUri(source)
        source.startsWith("http://") || source.startsWith("https://") -> fetch(source.substringBefore('#'))
        else -> {
            val file = File(source)
            if (file.exists()) decode(file.readBytes()) else null
        }
    }

    private fun decodeDataUri(source: String): String? {
        val comma = source.indexOf(',')
        if (comma < 0) return null
        val fragment = source.indexOf('#', comma + 1)
        val meta = source.substring(5, comma).lowercase()
        val payload = source.substring(comma + 1, if (fragment < 0) source.length else fragment)
        val bytes = if (meta.contains(";base64")) {
            Base64.decode(payload, Base64.DEFAULT)
        } else {
            Uri.decode(payload).toByteArray(Charsets.UTF_8)
        }
        return decode(bytes)
    }

    private fun fetch(url: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return decode(resp.body?.bytes() ?: return null)
        }
    }

    /** 对齐 CatTV MusicLrc.decode：优先按 BOM / UniversalDetector 检测编码，检测不到再按 UTF-8 */
    private fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val name = runCatching {
            val detector = UniversalDetector(null)
            detector.handleData(bytes, 0, bytes.size)
            detector.dataEnd()
            val detected = detector.detectedCharset
            detector.reset()
            detected
        }.getOrNull()
        if (!name.isNullOrEmpty()) {
            val charset = runCatching { Charset.forName(name) }.getOrNull()
            if (charset != null) return String(bytes, charset)
        }
        return String(bytes, Charsets.UTF_8)
    }
}