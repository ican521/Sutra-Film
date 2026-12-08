package com.ican.tvplay.data

import android.util.Log
import com.ican.tvplay.data.local.FavoriteDao
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.remote.FallbackDns
import com.ican.tvplay.data.remote.SpiderManager
import com.ican.tvplay.data.remote.TvBoxConfig
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodApiClient
import com.ican.tvplay.data.remote.VodParse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "CoverRepair"

/**
 * 收藏封面自愈（换配置链接后自动跑，无按钮）：
 *
 * 收藏的 `cover` 是「收藏那一刻」从站源抄下来的地址，存库后永不更新。站源换图床后，
 * 旧地址会变成「200 + 几十字节的 4×8 占位 GIF」——Coil 判定成功，卡片一片空白（历史页因为
 * 是播放时新写入的，同样是 200，地址是新的，所以显示正常）。
 *
 * 做法：
 * 1. 先探测现有封面，能真正出图（字节数足够）的直接跳过，不动库；
 * 2. 探测失败的，优先用收藏记下的站源 key 拉一次详情取 vodPic；
 * 3. 站源 key 已不在新配置里 / 详情拿不到图，按片名在各站源搜同名作品取 pic；
 * 4. 候选地址先下载探测，确认是真图才写回 favorites.cover（Room Flow 自动刷新卡片）。
 *
 * 全程后台执行，不阻塞界面；同一时刻只跑一轮，整轮有预算上限。
 */
class FavoriteCoverRepair(
    private val favoriteDao: FavoriteDao,
    private val settings: SettingsRepository,
    private val spiderManager: SpiderManager,
    private val apiClient: VodApiClient = VodApiClient(),
) {

    companion object {
        /** 整轮时间预算：到点收工，已写回的部分保留 */
        private const val BUDGET_MS = 90_000L

        /** 同时处理的收藏条数（每条内部还会并发搜站源，别再放大） */
        private const val PARALLEL = 3

        /** 单个片名跨站源搜索的等待上限 */
        private const val SEARCH_TIMEOUT_MS = 12_000L

        /** 小于这个字节数视为占位图（真实海报普遍 10KB 以上，占位 GIF 只有 52B） */
        private const val MIN_IMAGE_BYTES = 2048

        /** 探测时最多读这么多字节判断大小 */
        private const val MAX_PROBE_BYTES = 4096

        private const val UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/110.0.0.0 Mobile Safari/537.36"

        private val running = AtomicBoolean(false)

        /** 是否有修复正在跑（避免连续保存两次配置叠两轮） */
        fun isRunning(): Boolean = running.get()
    }

    /** 独立作用域：换配置后离开设置页也继续跑完 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val client = OkHttpClient.Builder()
        .dns(FallbackDns)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** 异步触发（不等待） */
    fun repairAsync() {
        scope.launch { repair() }
    }

    /** 执行一轮修复，返回实际改写的条数 */
    suspend fun repair(): Int = mutex.withLock { withContext(Dispatchers.IO) { doRepair() } }

    private suspend fun doRepair(): Int {
        if (!running.compareAndSet(false, true)) return 0
        try {
            val configUrl = settings.configUrl.value
            if (configUrl.isBlank()) return 0
            val favorites = favoriteDao.getAll()
            if (favorites.isEmpty()) return 0
            val config = apiClient.loadConfig(configUrl) ?: return 0
            if (config.sites.isEmpty()) return 0

            val startedAt = System.currentTimeMillis()
            val semaphore = Semaphore(PARALLEL)
            val changed = withTimeoutOrNull(BUDGET_MS) {
                coroutineScope {
                    favorites.map { favorite ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit { repairOne(favorite, config) }
                        }
                    }.awaitAll().count { it }
                }
            } ?: 0
            Log.d(
                TAG,
                "done favorites=${favorites.size} changed=$changed " +
                    "elapsed=${System.currentTimeMillis() - startedAt}ms",
            )
            return changed
        } finally {
            running.set(false)
        }
    }

    /** 修复单条收藏；返回是否写库 */
    private suspend fun repairOne(favorite: FavoriteEntity, config: TvBoxConfig): Boolean {
        try {
            // 现有封面还能出图就不动（避免无意义的库写入和重组）
            if (favorite.cover.isNotBlank() && probeOk(favorite.cover)) return false

            val site = config.sites.firstOrNull { it.key == favorite.sourceKey }
                ?: config.sites.firstOrNull { sameSite(it.name, favorite.sourceName) }
            var pic = site?.let { fetchDetailPic(it, config, favorite.videoId) }.orEmpty()
            if (pic.isBlank()) pic = searchByTitle(config, favorite.title)

            if (pic.isBlank() || pic == favorite.cover) {
                Log.d(TAG, "no cover title=${favorite.title} site=${favorite.sourceKey}")
                return false
            }
            if (!probeOk(pic)) {
                Log.d(TAG, "candidate not image title=${favorite.title} pic=${pic.take(80)}")
                return false
            }
            favoriteDao.updateCover(favorite.videoId, pic)
            Log.d(TAG, "updated title=${favorite.title} site=${site?.key.orEmpty()} pic=${pic.take(80)}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "repair fail title=${favorite.title}", e)
            return false
        }
    }

    /** 按收藏记下的站源拉详情取 vodPic（spider 走 detailContent，采集站走批量 detail） */
    private suspend fun fetchDetailPic(site: TvBoxSite, config: TvBoxConfig, videoId: String): String {
        if (videoId.isBlank()) return ""
        return runCatching {
            val items = if (site.isSpider()) {
                val jarSpec = site.jar.ifBlank { config.spider }
                val spider = spiderManager.getSpider(site, jarSpec) ?: return@runCatching ""
                VodParse.parseVodListJson(spiderManager.detailContent(spider, listOf(videoId)))
            } else {
                apiClient.detailBatch(site, listOf(videoId))
            }
            items.firstOrNull { it.vodId == videoId }?.vodPic.orEmpty()
                .ifBlank { items.firstOrNull()?.vodPic.orEmpty() }
        }.onFailure {
            Log.d(TAG, "detail fail site=${site.key}: ${it.message}")
        }.getOrDefault("")
    }

    /** 按片名在各站源并发搜同名作品，取第一张可用封面（首个命中即返回） */
    private suspend fun searchByTitle(config: TvBoxConfig, title: String): String = coroutineScope {
        val want = normalize(title)
        if (want.isEmpty()) return@coroutineScope ""
        val sites = config.sites.filter { site ->
            (site.isSpider() || site.api.startsWith("http")) &&
                settings.isSiteSearchable(site) &&
                settings.isSiteChangeable(site)
        }
        if (sites.isEmpty()) return@coroutineScope ""

        val channel = Channel<String>(Channel.UNLIMITED)
        val jobs = sites.map { site ->
            launch(Dispatchers.IO) {
                runCatching {
                    val items = if (site.isSpider()) {
                        val jarSpec = site.jar.ifBlank { config.spider }
                        val spider = spiderManager.getSpider(site, jarSpec) ?: return@runCatching
                        VodParse.parseVodListJson(spiderManager.searchContent(spider, title, quick = true))
                    } else {
                        apiClient.search(site, title)
                    }
                    val hit = items.firstOrNull {
                        normalize(it.vodName) == want && it.vodPic.isNotBlank()
                    } ?: return@runCatching
                    channel.send(hit.vodPic)
                }.onFailure {
                    Log.d(TAG, "search fail site=${site.key}: ${it.message}")
                }
            }
        }
        val pic = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { channel.receive() }.orEmpty()
        jobs.forEach { it.cancel() }
        channel.close()
        pic
    }

    /**
     * 探测一个封面地址是不是真图：
     * 200 但只有几十字节的占位 GIF 也算失败；`@Referer=` 等后缀照 posterModel 的规则剥掉。
     */
    private fun probeOk(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("data:")) return true
        val url = trimmed.substringBefore('@').trim()
        if (!url.startsWith("http", ignoreCase = true)) return false
        val referer = Regex("@Referer=([^@]+)").find(trimmed)?.groupValues?.get(1)
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Range", "bytes=0-$MAX_PROBE_BYTES")
                .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val declared = response.body?.contentLength() ?: -1L
                if (declared in 1L until MIN_IMAGE_BYTES.toLong()) return@use false
                if (declared >= MIN_IMAGE_BYTES) return@use true
                var total = 0
                val buffer = ByteArray(1024)
                val input = response.body?.byteStream() ?: return@use false
                while (total < MIN_IMAGE_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                }
                total >= MIN_IMAGE_BYTES
            }
        }.onFailure {
            Log.d(TAG, "probe fail ${url.take(60)}: ${it.message}")
        }.getOrDefault(false)
    }

    /** 站源名对比：去掉表情/装饰符号后的包含关系（"👽玩偶哥哥" ↔ "👽玩偶哥哥┃4K弹幕"） */
    private fun sameSite(siteName: String, favoriteSourceName: String): Boolean {
        val a = normalize(siteName.substringBefore('|'))
        val b = normalize(favoriteSourceName.substringBefore('|'))
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    /** 片名归一：去空白与常见标点，避免「凡人修仙传：慕兰之战」与全角/半角写法对不上 */
    private fun normalize(text: String): String = TITLE_NOISE.replace(text, "").lowercase()

    private val TITLE_NOISE = Regex(
        "[\\s　:：·・\\-—_、,，.。!！?？'\"“”‘’()（）\\[\\]【】《》<>/\\\\|┃~]+",
    )
}
