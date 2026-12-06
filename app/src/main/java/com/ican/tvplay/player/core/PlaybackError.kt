package com.ican.tvplay.player.core

import android.content.Context
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.ParserException
import androidx.media3.datasource.HttpDataSource
import java.io.File
import java.io.FileWriter
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 错误归一化（借鉴 fongmi ExoErrorMessageProvider 的思路）：
 *
 * 把「内核异常 / 网络异常 / 解析异常」映射成两样东西——
 * 一句用户看得懂的话，**外加一个建议动作**。播放页据此把动作做成一键按钮
 * （换线路 / 切软解 / 换站源），而不是只丢一句「播放失败」让用户自己猜。
 *
 * 判定顺序：先沿 cause 链找网络层最具体的异常（HTTP 码/DNS/超时），
 * 再按 [PlaybackException.errorCode] 兜底，最后才是原始异常信息。
 */
enum class ErrorAction(val label: String) {
    RETRY("重试"),
    SWITCH_LINE("换线路"),
    SWITCH_SITE("换站源"),
    SOFT_DECODE("切软解"),
    CHECK_NETWORK("检查网络"),
    NONE(""),
}

data class ErrorGuide(val message: String, val action: ErrorAction)

object PlaybackErrorCatalog {

    fun guideOf(t: Throwable): ErrorGuide {
        var c: Throwable? = t
        while (c != null) {
            when (c) {
                is HttpDataSource.InvalidResponseCodeException -> return when (c.responseCode) {
                    401, 403 -> ErrorGuide(
                        "视频地址鉴权失败（HTTP ${c.responseCode}），该站源可能需要权限、Cookie 或已失效",
                        ErrorAction.SWITCH_LINE,
                    )
                    404 -> ErrorGuide("视频地址不存在（HTTP 404），该资源可能已下架", ErrorAction.SWITCH_SITE)
                    in 500..599 -> ErrorGuide(
                        "源站服务器异常（HTTP ${c.responseCode}），请稍后重试或切换站源",
                        ErrorAction.SWITCH_LINE,
                    )
                    else -> ErrorGuide(
                        "源站拒绝访问（HTTP ${c.responseCode}），请切换线路或站源",
                        ErrorAction.SWITCH_LINE,
                    )
                }
                is UnknownHostException -> ErrorGuide(
                    "无法连接视频源站（域名解析失败），请检查网络后重试",
                    ErrorAction.CHECK_NETWORK,
                )
                is SocketTimeoutException -> ErrorGuide(
                    "连接视频源站超时，请切换网络或站源后重试",
                    ErrorAction.RETRY,
                )
                is ParserException -> ErrorGuide(
                    "视频内容解析失败，地址可能已失效或不是真实播放地址",
                    ErrorAction.SWITCH_LINE,
                )
                is ClassNotFoundException, is NoClassDefFoundError -> ErrorGuide(
                    "当前视频格式缺少播放组件支持，请更新 App 后重试",
                    ErrorAction.NONE,
                )
            }
            c = c.cause
        }
        val pe = t as? PlaybackException
        return when (pe?.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> ErrorGuide("网络连接失败，请检查网络或稍后重试", ErrorAction.CHECK_NETWORK)

            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
                ErrorGuide("返回内容不是视频流（可能是网页或验证页），该站源解析失败", ErrorAction.SWITCH_LINE)

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                ErrorGuide("源站拒绝访问该视频地址，请切换线路或站源", ErrorAction.SWITCH_LINE)

            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                ErrorGuide("没有网络访问权限，请检查 App 联网设置", ErrorAction.NONE)

            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                ErrorGuide("该站源使用不安全的明文 HTTP 地址，无法播放", ErrorAction.SWITCH_LINE)

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            -> ErrorGuide("当前视频格式暂不支持，请切换线路或站源", ErrorAction.SWITCH_LINE)

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            -> ErrorGuide("视频数据损坏或地址已失效，请切换线路重试", ErrorAction.SWITCH_LINE)

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            -> ErrorGuide("视频解码失败，可切到软解后重试", ErrorAction.SOFT_DECODE)

            PlaybackException.ERROR_CODE_TIMEOUT ->
                ErrorGuide("视频加载超时，请切换网络或站源后重试", ErrorAction.RETRY)

            else -> {
                val name = pe?.errorCodeName
                val msg = t.message?.takeIf { it.isNotBlank() }?.let { "播放失败：${it.take(60)}" }
                ErrorGuide(
                    when {
                        name != null -> "播放失败：$name"
                        msg != null -> msg
                        else -> "播放失败，请切换线路或站源重试"
                    },
                    ErrorAction.SWITCH_LINE,
                )
            }
        }
    }
}

/**
 * 播放日志（借鉴 fongmi PlaybackLog）：内存环形缓冲 + 落盘轮转。
 *
 * 目的：出错时不用连 adb 抓 logcat——日志就在 App 私有目录里，
 * 设置页/调试入口可以直接读出来排障。「为什么这一集失败」的现场（URL、内核、错误码、重试次数）
 * 在 30 秒后就再也复现不了了，必须当场记下来。
 */
object PlaybackLog {

    private const val TAG = "PlaybackLog"
    private const val FILE_NAME = "playback.log"
    private const val MAX_BYTES = 256L * 1024L
    private const val RING_SIZE = 200

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val ring = ArrayDeque<String>(RING_SIZE)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "playback-log").apply { isDaemon = true }
    }

    @Volatile
    private var dir: File? = null

    /** 由 [Players] 在拿到 Context 后调用一次即可，重复调用无副作用 */
    fun init(context: Context) {
        if (dir != null) return
        dir = runCatching { context.filesDir }.getOrNull()
    }

    @Synchronized
    fun record(tag: String, message: String) {
        val line = "${timeFormat.format(Date())} [$tag] $message"
        if (ring.size >= RING_SIZE) ring.removeFirst()
        ring.addLast(line)
        val target = dir ?: return
        executor.execute { append(target, line) }
    }

    /** 最近日志（内存环形缓冲，供设置页/调试入口展示） */
    @Synchronized
    fun dump(): String = ring.joinToString("\n")

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun clear(context: Context) {
        runCatching { file(context).delete() }
        synchronized(this) { ring.clear() }
    }

    private fun append(dir: File, line: String) {
        runCatching {
            val f = File(dir, FILE_NAME)
            // 超过上限就整体轮转：只保留一份旧日志，避免无限增长
            if (f.length() > MAX_BYTES) {
                val old = File(dir, "$FILE_NAME.1")
                runCatching { old.delete() }
                f.renameTo(old)
            }
            FileWriter(f, true).use { it.append(line).append('\n') }
        }.onFailure { Log.w(TAG, "write failed", it) }
    }
}