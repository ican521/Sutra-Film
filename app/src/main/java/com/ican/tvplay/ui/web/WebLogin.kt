package com.ican.tvplay.ui.web

import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 扫码登录等待桥：SpiderManager 在 jar 下发 `web` 字段时 await 这里，
 * WebActivity 关闭时 finish() 唤醒。cookie 本身走系统 CookieManager，不经过这个类。
 */
object WebLogin {

    private const val TAG = "WebLogin"

    /** 用户可能要去手机上扫码，给足 5 分钟；超时按「未登录」继续原流程 */
    private const val TIMEOUT_MS = 5 * 60_000L

    @Volatile
    private var pending: CompletableDeferred<Boolean>? = null

    suspend fun await(context: Context, url: String, title: String = ""): Boolean {
        if (url.isBlank()) return false
        val deferred = CompletableDeferred<Boolean>()
        pending = deferred
        Log.d(TAG, "open web login: $url")
        withContext(Dispatchers.Main) {
            val intent = Intent(context, WebActivity::class.java).apply {
                putExtra(WebActivity.EXTRA_URL, url)
                putExtra(WebActivity.EXTRA_TITLE, title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { Log.e(TAG, "start WebActivity fail", it) }
        }
        val result = withTimeoutOrNull(TIMEOUT_MS) { deferred.await() } ?: false
        if (pending === deferred) pending = null
        Log.d(TAG, "web login closed: completed=$result")
        return result
    }

    fun finish(completed: Boolean) {
        pending?.complete(completed)
    }
}
