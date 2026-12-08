package com.ican.tvplay.player.core

import android.content.Context
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * 播放磁盘缓存（借鉴 fongmi ExoMediaSourceFactory 的共享 SimpleCache 做法）：
 *
 * - 一份进程内共享的 [SimpleCache]，LRU 淘汰，容量取「用户设置」与「剩余空间 80%」的较小值
 * - 播放数据源统一走 [CacheDataSource]：读命中磁盘直接出画，未命中回源并顺手写入
 * - 预加载（[EpisodePreloader]）与播放共用同一个 Cache，下一集预取的片段切集时直接命中
 * - 任何一步初始化失败（目录不可写 / 锁冲突）都降级成「无缓存直连」，不影响播放
 *
 * 缓存目录放 filesDir 而不是 cacheDir：cacheDir 可能被系统在空间不足时清掉，
 * 预加载的下一集会在切集时凭空消失。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object PlaybackCache {

    private const val TAG = "PlaybackCache"

    /** filesDir 下的缓存目录名 */
    private const val DIR_NAME = "video-cache"

    /** 剩余空间最多占用比例：与 fongmi CACHE_SPACE_PERCENT 同口径 */
    private const val SPACE_PERCENT = 80

    /** 缓存下限（MB）：照 fongmi，最小 128MB，缓存常开 */
    private const val MIN_CACHE_MB = 128

    @Volatile
    private var cache: SimpleCache? = null

    /** 当前 cache 实例对应的容量（字节）；0 表示未创建 */
    @Volatile
    private var currentBytes = 0L

    /** 初始化失败一次就不再重试，避免每次播放都撞一遍异常 */
    @Volatile
    private var broken = false

    /** 用户设置换算成实际可用的缓存字节数；最小 128MB，缓存常开、不存在"关闭"状态 */
    fun limitBytes(context: Context, requestedMb: Int): Long {
        val wanted = requestedMb.coerceAtLeast(MIN_CACHE_MB).toLong() * 1024L * 1024L
        val dir = File(context.filesDir, DIR_NAME)
        // 只取可用空间，不遍历已有缓存目录：缓存可能上万个分片文件，每次起播 walk 一遍会卡主线程
        val free = runCatching { dir.usableSpace }.getOrDefault(Long.MAX_VALUE)
        if (free <= 0L) return wanted
        // 剩余空间不足时按比例收缩，避免把设备写满
        return minOf(wanted, free * SPACE_PERCENT / 100)
    }

    /**
     * 取（必要时创建）共享缓存实例。
     * 容量变化时：没有播放器在用就重建，正在播放则沿用旧容量到下次启动。
     */
    @Synchronized
    fun ensure(context: Context, requestedMb: Int): SimpleCache? {
        if (broken) return null
        val bytes = limitBytes(context, requestedMb)
        if (bytes <= 0L) {
            release()
            return null
        }
        cache?.let { existing ->
            if (currentBytes == bytes) return existing
            if (Players.player != null) return existing
            runCatching { existing.release() }
            cache = null
            currentBytes = 0L
        }
        return runCatching {
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(bytes),
                StandaloneDatabaseProvider(context),
            ).also {
                cache = it
                currentBytes = bytes
                Log.i(TAG, "ready dir=${dir.absolutePath} maxMb=${bytes / 1024 / 1024} usedMb=${it.cacheSpace / 1024 / 1024}")
            }
        }.onFailure {
            broken = true
            Log.e(TAG, "init failed, fallback to direct data source", it)
        }.getOrNull()
    }

    /**
     * 本机代理地址判定（jar 的 `127.0.0.1:6677/proxy/play/…`、我们自己的 `127.0.0.1:9978/proxy?do=…`）。
     *
     * 这类地址**不幂等**：jar 的代理不做直链缓存，每来一个 HTTP 请求就重新走一遍
     * `sharepage/save` + `task` 轮询 + 取直链，同一 URL 两次请求可能落到不同副本上。
     * 所以既不能包 [CacheDataSource]（会切段重连、跨副本拼接），也不能预加载（写进去的数据和后面读到的不一致）。
     */
    fun isLocalProxy(url: String): Boolean {
        if (!url.contains("/proxy")) return false
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: return false
        return host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0" || host == "::1"
    }

    /**
     * 把上游数据源包一层缓存读。
     * 缓存不可用时原样返回上游，调用方无需分支。
     *
     * @param write 是否允许这条数据源往缓存里写。**播放路径必须传 false**：
     *   与 fongmi `ExoMediaSourceFactory.createCachedDataSourceFactory` 的
     *   `setCacheWriteDataSinkFactory(null)` 同口径——播放只读，写入统一交给预加载。
     *   播放时写缓存会在容量写满后与 LRU 逐出抢同一批 span，SimpleCache 记下的
     *   span 元数据和落盘字节一旦错位，mkv 按绝对偏移解析 EBML 就会读到非法长度
     *   （`Invalid integer size: 300`），而且 [CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR]
     *   只兜异常、不校验内容，错一次就一直错到清缓存。
     */
    fun wrap(
        upstream: DataSource.Factory,
        context: Context,
        requestedMb: Int,
        write: Boolean = false,
    ): DataSource.Factory {
        val c = ensure(context, requestedMb) ?: return upstream
        val factory = CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(upstream)
            // 缓存出错（文件被删/写满）时退回直连，不能让播放失败
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // null = 关闭写缓存（media3 里 setCacheWriteDataSinkFactory(null) 会把 cacheWriteEnabled 置 false）
        return if (write) factory else factory.setCacheWriteDataSinkFactory(null)
    }

    /**
     * 档位变更后的落点：没有播放器在用就立刻按新上限重建（下次进播放页即生效）；
     * 正在播放时不打断它，等 [Players.release] 里再落一次——那时旧实例已无人引用，重建才安全。
     */
    fun onLimitChanged(context: Context?, requestedMb: Int) {
        val ctx = context ?: return
        // 网盘源段落盘跟着同一个档位走（不依赖播放器实例，随时可调）
        com.ican.tvplay.data.remote.SegmentCache.setLimitMb(requestedMb)
        if (Players.player != null) {
            Log.i(TAG, "limit changed to ${requestedMb}MB, apply after playback released")
            return
        }
        ensure(ctx, requestedMb)
    }

    /** 已占用的缓存字节数（设置页展示用） */
    fun usedBytes(): Long = runCatching { cache?.cacheSpace ?: 0L }.getOrDefault(0L)

    /** 清空缓存（设置页「清除缓存」按钮） */
    @Synchronized
    fun clear(context: Context) {
        release()
        runCatching {
            File(context.filesDir, DIR_NAME).deleteRecursively()
            com.ican.tvplay.data.remote.SegmentCache.clear(context)
            Log.i(TAG, "cache cleared")
        }.onFailure { Log.w(TAG, "clear failed", it) }
    }

    @Synchronized
    fun release() {
        val c = cache ?: return
        cache = null
        currentBytes = 0L
        runCatching { c.release() }.onFailure { Log.w(TAG, "release failed", it) }
    }
}