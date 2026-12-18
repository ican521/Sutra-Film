package com.ican.tvplay

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.ican.tvplay.data.AppContainer
import com.ican.tvplay.data.remote.VodApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Application 入口：持有应用级依赖容器（数据库 / 设置 / 仓库）。
 */
class TvPlayApplication : Application(), SingletonImageLoader.Factory {

    companion object {

        /**
         * 图片请求默认浏览器 UA（对齐 fongmi Glide 默认值）。
         * 部分图床会拒绝 okhttp/x 这类客户端 UA；URL 自带 @User-Agent= 时以其为准。
         */
        private val imageUserAgent: String
            get() = System.getProperty("http.agent")
                ?: "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Mobile Safari/537.36"
    }

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        android.util.Log.d("Startup", "app onCreate begin")
        super.onCreate()
        container = AppContainer(this)
        // 屏蔽 spider jar 弹出的弹幕类杂音 Toast（如「弹幕加载失败」），只过滤不显示，不影响视频加载
        com.ican.tvplay.util.ToastBlocker.install()
        // 把当前配置地址同步进 jar 会读取的宿主库（databases/tv 的 Config 表），
        // 这里必须同步写：jar 若在表就绪前读过一次，会在自己进程里缓存「无配置」的结论
        com.ican.tvplay.data.HostDbCompat.syncNow(
            this,
            container.settingsRepository.configUrl.value,
        )
        android.util.Log.d("Startup", "app onCreate end")

        // 启动本地代理服务器（fongmi 同款）：spider jar 返回 127.0.0.1/proxy 地址时由本机中转拉流
        appScope.launch {
            runCatching {
                com.ican.tvplay.data.remote.LocalProxyServer.start(this@TvPlayApplication, container.spiderManager)
            }.onFailure { android.util.Log.e("Startup", "LocalProxyServer start fail", it) }
        }

        // 播放缓存预热：SimpleCache 首次创建要读索引/做一次 LRU 清理，
        // 放在起播路径上会卡主线程；这里在启动后空闲线程先建好，进播放页时直接复用。
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val mb = container.settingsRepository.playerCacheMb.value
                if (mb > 0) {
                    // 段落盘缓存与 SimpleCache 共用同一个容量档位
                    com.ican.tvplay.data.remote.SegmentCache.setLimitMb(mb)
                    val start = android.os.SystemClock.elapsedRealtime()
                    com.ican.tvplay.player.core.PlaybackCache.ensure(this@TvPlayApplication, mb)
                    android.util.Log.d(
                        "Startup",
                        "PlaybackCache warm ${android.os.SystemClock.elapsedRealtime() - start}ms",
                    )
                }
            }.onFailure { android.util.Log.w("Startup", "PlaybackCache warm fail", it) }
        }

        // 启动时预加载已保存的接口配置，拉取站点与分类
        appScope.launch {
            android.util.Log.d("Startup", "ensureLoaded launch")
            container.videoRepository.ensureLoaded()
        }

        // 每日自动备份：每天首次启动写一份到 /sdcard/鼠条备份，保留最近 7 天。
        // 延迟几秒避开冷启动的配置拉取与首页加载；未授予「所有文件访问」时静默跳过。
        appScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(5_000)
            runCatching {
                com.ican.tvplay.data.BackupManager.dailyBackupIfNeeded(this@TvPlayApplication)
            }.onSuccess { file ->
                if (file != null) android.util.Log.d("Startup", "daily backup ${file.name}")
            }.onFailure { android.util.Log.w("Startup", "daily backup fail", it) }
        }
    }

    /**
     * Coil 单例 ImageLoader：海报走专用 OkHttp，复用全局连接池；
     * 未显式携带 UA 的图片请求统一补浏览器 UA（fongmi Glide 同款行为）。
     */
    override fun newImageLoader(context: android.content.Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectionPool(VodApiClient.sharedPool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request()
                if (request.header("User-Agent").isNullOrBlank()) {
                    chain.proceed(
                        request.newBuilder().header("User-Agent", imageUserAgent).build(),
                    )
                } else {
                    chain.proceed(request)
                }
            }
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                add(GifDecoder.Factory())
            }
            // coil 默认 memory cache = maxMemory/10，OPPO Find X8 上约 180MB；显式提至 15% 让 Java 层缓存
            // 与 HardwareBitmap native buffer 回收联动，避免滑动时 HardwareBitmap 单独堆到 400MB+
            .memoryCache {
                MemoryCache.Builder().maxSizePercent(context, 0.15).build()
            }
            .build()
    }
}
