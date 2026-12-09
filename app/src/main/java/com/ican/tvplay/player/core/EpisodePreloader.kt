package com.ican.tvplay.player.core

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadManagerListener
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl

/**
 * 下一集预加载（借鉴 fongmi ExoPlayerSession 的 DefaultPreloadManager + PRELOAD_DURATION_MS）：
 *
 * 用 media3 自带的 [DefaultPreloadManager] 在后台建一个「无画面播放器」，
 * 把下一集开头 [DURATION_MS] 的数据提前灌进 [PlaybackCache] 的磁盘缓存。
 * 切集时播放器走同一个 CacheDataSource，前几十秒直接读盘出画，首帧不用等网络。
 *
 * 只预加载「直链」源（HTTP 采集站 / 推送地址）：spider jar 的 playerContent 可能弹扫码窗、
 * 也可能一次拉几十 MB 清单，不能在后台偷偷调用，这类源由调用方跳过。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object EpisodePreloader {

    private const val TAG = "Preload"

    /** 预加载时长（毫秒）：由设置页「预载时长」写入，与 fongmi PreloadSetting.getDurationMs 同语义 */
    @Volatile
    private var durationMs: Long = 15_000L

    /** 预加载用的 key（DefaultPreloadManager 泛型参数，单任务固定 0） */
    private const val KEY = 0

    private var manager: DefaultPreloadManager? = null

    /** 当前预加载对应的唯一标识：同一集重复调用直接跳过 */
    private var currentKey: String = ""

    private val statusControl =
        TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> {
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(0L, durationMs)
        }

    private val listener = object : PreloadManagerListener {
        override fun onCompleted(mediaItem: MediaItem) {
            Log.i(TAG, "completed uri=${mediaItem.localConfiguration?.uri?.toString()?.take(120)}")
        }

        override fun onError(preloadException: PreloadException) {
            Log.w(TAG, "error ${preloadException.message}")
        }
    }

    /**
     * 开始预加载某一集。重复调用同一集会被忽略；参数不同则先取消上一个任务。
     *
     * @param format 容器格式提示（m3u8/mp4），与正式播放时的 ContentTypeProbe 结果保持一致
     */
    fun preload(
        context: Context,
        key: String,
        url: String,
        headers: Map<String, String>,
        format: String?,
        cacheMb: Int,
        preloadSeconds: Int = 60,
    ) {
        if (url.isBlank() || cacheMb <= 0) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        // 预载时长先落到字段上：statusControl 里读的就是它
        durationMs = preloadSeconds.coerceAtLeast(1) * 1000L
        if (key == currentKey) return
        cancel()
        val cache = PlaybackCache.ensure(context, cacheMb) ?: return
        runCatching {
            val item = MediaItem.Builder()
                .setUri(url)
                .setMimeType(format)
                .build()
            // 数据源与播放共用同一个 OkHttp 实例（对齐 fongmi：预加载与播放同走一套
            // ExoMediaSourceFactory）。预加载是唯一往缓存写入的路径，用 HttpURLConnection
            // 会在「全量 Content-Length + chunked」的畸形响应上按错误长度截断，把坏数据写进缓存，
            // 播放读缓存时 mkv 绝对偏移解析就报 Invalid integer size。
            val upstream = DefaultDataSource.Factory(
                context,
                OkHttpDataSource.Factory(Players.okHttpClient)
                    .setDefaultRequestProperties(MediaItemFactory.checkUa(headers)),
            )
            // 预加载是唯一允许写缓存的地方（对齐 fongmi：播放只读、预加载写入）
            val ds = PlaybackCache.wrap(upstream, context, cacheMb, write = true)
            // 不要调 setPreloadLooper：它内部要求传入的 looper != 主线程 looper，
            // 传主线程会直接 IllegalStateException。Builder 默认自带一个后台 HandlerThread，
            // 预加载本来就该在那个线程上跑。
            val m = DefaultPreloadManager.Builder(context, statusControl)
                .setDataSourceFactory(ds)
                .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
                .setRenderersFactory(DefaultRenderersFactory(context))
                .setCache(cache)
                .build()
            m.addListener(listener)
            m.add(item, KEY)
            // 必须 invalidate：add 只是把 item 挂进列表，不会自己开始调度。
            // 少了这一行就完全静默——没有请求、没有 completed、也不报错（踩过一次）。
            m.invalidate()
            manager = m
            currentKey = key
            Log.i(TAG, "start key=$key format=$format url=${url.take(120)}")
        }.onFailure {
            Log.w(TAG, "start failed", it)
            cancel()
        }
    }

    /** 取消当前预加载（切集/退出播放时调用，及时把带宽让给正在播的这一集） */
    fun cancel() {
        val m = manager ?: return
        manager = null
        currentKey = ""
        runCatching {
            m.reset()
            m.release()
        }.onFailure { Log.w(TAG, "cancel failed", it) }
    }
}