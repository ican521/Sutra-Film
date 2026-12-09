package com.ican.tvplay.player.core

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.preload.PreCacheHelper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 当前集磁盘预载（对齐 fongmi ExoDiskPreload）：
 *
 * fongmi 用 media3 的 DiskPreloadManager 跟踪播放位置、把当前集往后 N 秒写进磁盘缓存；
 * 本项目依赖的 media3 1.11.1 已无 DiskPreloadManager，改用同包的 [PreCacheHelper]：
 * 指定「起点 + 时长」把这一段读进 [PlaybackCache]，由 Players 在播放位置越过窗口一半或拖动时重建。
 *
 * 线程数由设置「预载线程」控制（fongmi PreloadSetting.getThreads）：下载任务跑在固定大小线程池里。
 * 本机代理源不预载（每次请求重新转存，写入的分片和播放读到的不是同一份数据）。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object CurrentItemPreloader {

    private const val TAG = "PreloadCurrent"

    @Volatile
    private var helper: PreCacheHelper? = null

    @Volatile
    private var looperThread: HandlerThread? = null

    @Volatile
    private var executor: ExecutorService? = null

    @Volatile
    private var sessionKey: String = ""

    /** 是否已有一个在跑的预载任务 */
    fun isRunning(): Boolean = helper != null

    /**
     * 从 [startPositionMs] 起把 [seconds] 秒读进磁盘缓存。
     * 重复调用会先停掉上一轮（由调用方按位置/设置变化决定何时重建）。
     */
    fun start(
        context: Context,
        key: String,
        url: String,
        headers: Map<String, String>,
        cacheMb: Int,
        startPositionMs: Long,
        seconds: Int,
        threads: Int,
    ) {
        if (url.isBlank() || seconds <= 0) {
            stop()
            return
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            stop()
            return
        }
        if (PlaybackCache.isLocalProxy(url)) {
            stop()
            return
        }
        val cache = PlaybackCache.ensure(context, cacheMb) ?: return
        stop()
        runCatching {
            val ht = HandlerThread("current-preload").apply { start() }
            val looper = ht.looper
            val exec = Executors.newFixedThreadPool(threads.coerceIn(1, 10)) { r ->
                Thread(r, "current-preload-dl").apply { isDaemon = true }
            }
            // PreCacheHelper 内部会自己包 CacheDataSource（写入），这里给上游 OkHttp 即可
            val upstream = DefaultDataSource.Factory(
                context,
                OkHttpDataSource.Factory(Players.okHttpClient)
                    .setDefaultRequestProperties(MediaItemFactory.checkUa(headers)),
            )
            val item = MediaItem.Builder().setUri(url).build()
            val h = PreCacheHelper.Factory(context, cache, upstream, looper)
                .setDownloadExecutor(exec)
                .create(item)
            // preCache 在 helper 自己的 looper 上调用，避免跨线程状态问题
            Handler(looper).post {
                runCatching { h.preCache(startPositionMs.coerceAtLeast(0L), seconds * 1000L) }
                    .onFailure { Log.w(TAG, "preCache failed", it) }
            }
            helper = h
            looperThread = ht
            executor = exec
            sessionKey = key
            Log.i(TAG, "start key=$key pos=$startPositionMs sec=$seconds threads=$threads")
        }.onFailure {
            Log.w(TAG, "start failed", it)
            stop()
        }
    }

    /** 停止当前预载（切集/退出/关掉总开关时调用，立刻把带宽让给播放） */
    fun stop() {
        val h = helper
        val exec = executor
        val ht = looperThread
        helper = null
        executor = null
        looperThread = null
        sessionKey = ""
        if (h == null && exec == null && ht == null) return
        if (ht != null) {
            // quitSafely 会先把已入队的释放消息跑完再退出
            Handler(ht.looper).post {
                runCatching {
                    h?.stop()
                    h?.release(true)
                }
            }
            runCatching { ht.quitSafely() }
        } else {
            runCatching { h?.release(true) }
        }
        runCatching { exec?.shutdownNow() }
    }
}
