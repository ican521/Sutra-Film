package com.ican.tvplay.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * 「继续观看」本地截帧：退出播放页时把当前画面存成横版封面。
 *
 * 图片只放 App 私有目录，按 videoId 哈希命名，不改历史表的 cover 字段：
 * 这样既不会把本机路径带进备份/跨设备同步，也不影响原站源封面。
 */
object ContinueFrameStore {
    private const val DIR_NAME = "continue_frames"
    private const val MAX_WIDTH = 960
    private const val JPEG_QUALITY = 85

    suspend fun save(context: Context, videoId: String, bitmap: Bitmap): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val name = frameName(videoId) ?: return@runCatching false
            val dir = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
            val target = File(dir, name)
            val tmp = File(dir, "$name.tmp")
            val scaled = if (bitmap.width > MAX_WIDTH) {
                val h = (bitmap.height * (MAX_WIDTH.toFloat() / bitmap.width)).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, MAX_WIDTH, h, true)
            } else {
                bitmap
            }
            try {
                val compressed = FileOutputStream(tmp).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                }
                if (!compressed) {
                    tmp.delete()
                    return@runCatching false
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                    return@runCatching false
                }
                true
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        }.getOrDefault(false)
    }

    fun frameFile(context: Context, videoId: String): File? {
        val name = frameName(videoId) ?: return null
        val file = File(File(context.filesDir, DIR_NAME), name)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun frameUri(context: Context, videoId: String): String? =
        frameFile(context, videoId)?.let { file ->
            // 截帧每次覆盖同一个文件：带上 lastModified 版本参数，让 UI 能感知封面已更新，
            // 同时作为 Coil 的缓存键（posterModel 只取 Uri.path，query 不影响读文件）
            "${Uri.fromFile(file)}?v=${file.lastModified()}"
        }

    private fun frameName(videoId: String): String? {
        val key = videoId.trim()
        if (key.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) } + ".jpg"
    }
}
