package com.ican.tvplay.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 检测到有新版本时的信息：tag 用于展示，apkUrl 交给浏览器直接下载 */
data class AppUpdateInfo(
    val tag: String,
    val version: String,
    val apkUrl: String,
)

/**
 * 启动时的更新检测（只检测、不下载，下载交给系统浏览器）。
 *
 * 不访问 api.github.com（部分网络下 443 不通），只请求 github.com 主站：
 * GET /releases/latest 会被 302 到 /releases/tag/<tag>，跟随重定向后取最终 URL 里的 tag。
 * 下载地址按发布命名规则拼出 releases/download/<tag>/Sutra-Film-<版本>.apk，
 * GitHub 会再 302 到带签名的临时直链，由浏览器处理，因此签名会过期也不影响。
 */
object AppUpdateChecker {

    private const val TAG = "AppUpdate"
    private const val REPO = "https://github.com/ican521/Sutra-Film"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** 有更新返回新版本信息；已是最新或检测失败（静默）返回 null */
    suspend fun check(currentVersion: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
        Log.d(TAG, "check start, current=$currentVersion")
        runCatching {
            val request = Request.Builder()
                .url("$REPO/releases/latest")
                .header("User-Agent", "Sutra-Film-Android")
                .build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                Log.d(TAG, "http code=${response.code} finalUrl=$finalUrl")
                if (!response.isSuccessful) return@withContext null
                val tag = finalUrl.substringAfter("/releases/tag/", "")
                    .substringBefore('/')
                    .takeIf { it.isNotBlank() } ?: return@withContext null
                val version = tag.removePrefix("v")
                val newer = isNewer(version, currentVersion)
                Log.d(TAG, "latest tag=$tag version=$version newer=$newer")
                if (!newer) return@withContext null
                AppUpdateInfo(
                    tag = tag,
                    version = version,
                    apkUrl = "$REPO/releases/download/$tag/Sutra-Film-$version.apk",
                )
            }
        }.onFailure {
            Log.e(TAG, "check fail: ${it.javaClass.simpleName}: ${it.message}", it)
        }.getOrNull()
    }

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
