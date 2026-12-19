package com.ican.tvplay.data

import android.util.Log
import com.ican.tvplay.data.local.FavoriteDao
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.data.remote.SpiderManager
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodApiClient
import com.ican.tvplay.data.remote.VodItem
import com.ican.tvplay.data.remote.VodParse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

private const val TAG = "FavoriteUpdate"

/** 一条「有更新待看」的收藏（计算产物，不落库） */
data class FavoriteUpdateItem(
    val favorite: FavoriteEntity,
    val history: HistoryEntity?,
    /** 站源最新总集数 */
    val totalEpisodes: Int,
    /** 点条目进播放页的位置：历史记录所在集（有历史就续播），没有历史从头开始 */
    val resumeIndex: Int,
    /** 最近一次集数增加发生在今天 */
    val updatedToday: Boolean,
)

/** 追更计算规则：统一给收藏页入口、追更页、启动弹窗使用 */
object FavoriteUpdates {

    /**
     * 由收藏表计算「攒着未看」列表：站源最新集号比「已看到集号」大就算一条。
     * 两个集号都取自集标题文字（见 [EpisodeNumber]），不比较条目数量：
     * 「已看到集号」优先解析历史里存的那一集标题，解析不出才退回播放序号 + 1；
     * 看到最新一集（seen >= latest）就不再出现在列表里，不依赖任何手动「已看」标记。
     */
    fun compute(
        favorites: List<FavoriteEntity>,
        histories: List<HistoryEntity>,
        now: Long = System.currentTimeMillis(),
    ): List<FavoriteUpdateItem> {
        val historyById = histories.associateBy { it.videoId }
        return favorites.mapNotNull { favorite ->
            val latest = favorite.episodeCount
            if (latest <= 0) return@mapNotNull null
            val history = historyById[favorite.videoId]
            val seen = history?.let { h ->
                EpisodeNumber.parse(h.episodeTitle) ?: (h.episodeIndex + 1)
            }?.coerceIn(0, latest) ?: 0
            if (seen >= latest) return@mapNotNull null
            FavoriteUpdateItem(
                favorite = favorite,
                history = history,
                totalEpisodes = latest,
                resumeIndex = history?.episodeIndex?.coerceIn(0, latest - 1) ?: 0,
                updatedToday = isSameDay(favorite.lastUpdatedAt, now),
            )
        }.sortedWith(
            compareByDescending<FavoriteUpdateItem> { it.favorite.lastUpdatedAt }
                .thenByDescending { it.favorite.addedAt },
        )
    }

    /** 时间戳是否落在同一自然日（0 视为没有更新） */
    fun isSameDay(timestamp: Long, now: Long): Boolean {
        if (timestamp <= 0L) return false
        val a = Calendar.getInstance().apply { timeInMillis = timestamp }
        val b = Calendar.getInstance().apply { timeInMillis = now }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    /** 弹窗日期键（yyyy-MM-dd），用于「每天只弹一次」 */
    fun todayKey(now: Long = System.currentTimeMillis()): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now))

    /** 今天星期几：1=周一 … 7=周日（Calendar 的周日=1，这里归一到 7） */
    fun todayWeekday(now: Long = System.currentTimeMillis()): Int {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        return if (cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY) {
            7
        } else {
            cal.get(java.util.Calendar.DAY_OF_WEEK) - 1
        }
    }

    /** 启动弹窗标题：跟随今天星期，如「周五的更新」 */
    fun weekdayTitle(weekday: Int): String = when (weekday) {
        1 -> "周一的更新"
        2 -> "周二的更新"
        3 -> "周三的更新"
        4 -> "周四的更新"
        5 -> "周五的更新"
        6 -> "周六的更新"
        7 -> "周日的更新"
        else -> "今天的更新"
    }
}

/**
 * 收藏剧集更新检测：启动时按收藏记录的站源拉详情，比较最新总集数。
 * - 首次检测只建立基线（不当作「今天更新」，避免刚收藏就误报一次）；
 * - 集数增加时记录 lastUpdatedAt = 当前时间；
 * - 检测失败（站源失效/网络异常）不写库，下次再试。
 */
class FavoriteUpdateChecker(
    private val favoriteDao: FavoriteDao,
    private val settings: SettingsRepository,
    private val spiderManager: SpiderManager,
    private val apiClient: VodApiClient = VodApiClient(),
) {

    companion object {
        /** 整轮检测时间预算：到点就收工，剩余剧留给下一轮，避免用户无限等。
         *  spider 站源改为逐部请求后，慢源（玩偶这类）需要多留一点时间给后面的剧 */
        private const val CHECK_BUDGET_MS = 90_000L

        /** 批量详情上限（同一站源合并一次拉） */
        private const val BATCH_TIMEOUT_MS = 25_000L

        /** 单部补拉上限 */
        private const val SINGLE_TIMEOUT_MS = 12_000L

        /** 连续失败到这么多次就开始退避 */
        private const val MAX_FAILS = 2

        /** 退避时长：这段时间内自动检测跳过该剧（手动「重新检查」不受限） */
        private const val BACKOFF_MS = 2 * 60 * 60_000L

        /** 连续失败计数 / 退避截止时间（进程内，重启清零） */
        private val failCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
        private val blockedUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

        private fun noteSuccess(videoId: String) {
            failCounts.remove(videoId)
            blockedUntil.remove(videoId)
        }

        private fun noteFailure(videoId: String, now: Long) {
            val fails = (failCounts[videoId] ?: 0) + 1
            failCounts[videoId] = fails
            if (fails >= MAX_FAILS) {
                blockedUntil[videoId] = now + BACKOFF_MS
                Log.d(TAG, "backoff video=$videoId fails=$fails")
            }
        }

        /** 在跑的检测任务：用户点开详情/播放时取消，详情优先（不与播放抢网络） */
        @Volatile private var runningJob: Job? = null

        fun cancelRunningCheck() {
            runningJob?.cancel()
            runningJob = null
        }

        /** 是否有检测正在跑（供恢复调度避免重复开跑） */
        fun isRunning(): Boolean = runningJob?.isActive == true
    }

    /** 恢复调度专用作用域：不随页面/ViewModel 销毁，检测被让路后延迟重跑 */
    private val resumeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 点开详情/播放页时单部补刷：复用页面已加载详情算出的最新集数回写收藏，
     * 不再发第二次详情请求（零额外流量）。不受周期节流、退避与追更开关约束——
     * 收藏副标题的集数与追番更新检测是否打开无关。
     * 仅当当前详情站点与收藏记录站点一致时回写，避免串站源覆盖；站点记录为空的旧数据兜底放行。
     */
    suspend fun refreshFavoriteOnce(videoId: String, siteKey: String, latest: Int) =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank() || latest <= 0) return@withContext
            val favorite = favoriteDao.getOne(videoId) ?: return@withContext
            if (favorite.sourceKey.isNotBlank() && siteKey.isNotBlank() &&
                favorite.sourceKey != siteKey
            ) {
                Log.d(TAG, "refresh skip site mismatch id=$videoId fav=${favorite.sourceKey} cur=$siteKey")
                return@withContext
            }
            runCatching { applyResult(favorite, latest, System.currentTimeMillis()) }
                .onFailure { Log.e(TAG, "refresh fail id=$videoId", it) }
        }

    /**
     * 详情页/播放已经进入后，恢复刚才为让路而取消的追番检测：
     * - 延迟 [delayMs] 再跑，避开详情渲染/起播缓冲的带宽峰值；
     * - 跳过 [skipWithinMs] 内已经检测过的剧，上一轮跑完的不重复拉；
     * - 期间再次进详情会再被 [cancelRunningCheck] 掐断，等下次详情就绪再恢复（不会叠加成多路）。
     */
    fun resumeAfterDetail(
        delayMs: Long = 15_000L,
        skipWithinMs: Long = 5 * 60_000L,
    ) {
        if (isRunning()) return
        if (settings.favoriteUpdatePeriod.value == SettingsRepository.PERIOD_OFF) return
        resumeScope.launch {
            delay(delayMs)
            runCatching { check(force = false, skipCheckedWithinMs = skipWithinMs) }
        }
    }

    /**
     * 执行检测。返回本次检测到「集数增加」的剧集数量。
     * [force] = true 忽略频率节流（手动「重新检查」）。
     * [skipCheckedWithinMs] 额外跳过最近这么长时间内检测过的剧（播放中恢复检测用）。
     * [onItemUpdated] 每检测到一部剧集数增加时回调一次，供调用方逐条刷新界面。
     * [onProgress] 每处理完一部剧回调一次（已处理数, 总数），供界面显示检测进度。
     */
    suspend fun check(
        force: Boolean = false,
        skipCheckedWithinMs: Long = 0L,
        onItemUpdated: (suspend () -> Unit)? = null,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): Int = withContext(Dispatchers.IO) {
        // 「关闭」只拦自动检测，手动「重新检查」（force）照旧可用
        if (!force && settings.favoriteUpdatePeriod.value == SettingsRepository.PERIOD_OFF) {
            return@withContext 0
        }
        val configUrl = settings.configUrl.value
        if (configUrl.isBlank()) return@withContext 0

        // 手动重检接管正在跑的检测，避免两路同时打站源；后台/恢复检测遇到已在跑的就不重复开
        if (force) {
            cancelRunningCheck()
        } else if (isRunning()) {
            return@withContext 0
        }

        val now = System.currentTimeMillis()
        val allFavorites = favoriteDao.getAll()
        if (allFavorites.isEmpty()) {
            settings.setFavoriteUpdateLastCheckAt(now)
            return@withContext 0
        }
        // 周期节流：每次启动 = 不节流；每天 / 每周 = 同一自然日 / 自然周内查过的不再重复拉。
        // 按单部剧节流（不是全局），检测被取消或中途失败时，已查过的剧下次启动不重复拉。
        val periodStart = currentPeriodStart(settings.favoriteUpdatePeriod.value)
        val effectiveInterval = skipCheckedWithinMs
        val periodic = if (force || periodStart <= 0L) {
            allFavorites
        } else {
            allFavorites.filter {
                it.lastCheckedAt <= 0L ||
                    it.lastCheckedAt < periodStart ||
                    (effectiveInterval > 0L && now - it.lastCheckedAt >= effectiveInterval)
            }
        }
        // 连续失败的剧退避：自动检测跳过，手动「重新检查」照常尝试
        val favorites = if (force) {
            periodic
        } else {
            periodic.filter { (blockedUntil[it.videoId] ?: 0L) <= now }
        }
        if (favorites.isEmpty()) return@withContext 0

        // 优先级：今天/昨天该更新的排前面，其次按最近更新倒序，时间预算不够时先保证这批
        val today = FavoriteUpdates.todayWeekday(now)
        val yesterday = if (today == 1) 7 else today - 1
        val orderedFavorites = favorites.sortedWith(
            compareByDescending<FavoriteEntity> { it.updateWeekday == today }
                .thenByDescending { it.updateWeekday == yesterday }
                .thenByDescending { it.lastUpdatedAt },
        )

        // 详情优先：注册本次检测任务（用户拉详情时 cancelRunningCheck 取消），完成后自动清句柄
        val job = kotlinx.coroutines.currentCoroutineContext()[Job]
        runningJob = job
        job?.invokeOnCompletion { if (runningJob === job) runningJob = null }

        val config = apiClient.loadConfig(configUrl) ?: return@withContext 0
        val defaultSite = config.sites.firstOrNull { it.key == settings.siteKey.value }

        // 同一站源的收藏合并成一次详情请求：30 部集中在 2 个站源时请求数从 30 降到 2；
        // 站源之间并发 3 路，避免单个慢站源拖住全部。
        val bySite = orderedFavorites.groupBy { it.sourceKey }
        val semaphore = Semaphore(3)
        // 进度计数：多站源并发写，用原子量累加，回调给界面「已处理/总数」
        val totalCount = orderedFavorites.size
        val doneCount = java.util.concurrent.atomic.AtomicInteger(0)
        val startedAt = System.currentTimeMillis()
        // 整轮时间预算：到点收工（已处理的部分已落库），剩余留到下一轮
        val increased = withTimeoutOrNull(CHECK_BUDGET_MS) {
            coroutineScope {
                bySite.entries.map { (sourceKey, items) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val site = config.sites.firstOrNull { it.key == sourceKey }
                                ?: defaultSite
                                ?: return@withPermit 0
                            val siteStart = System.currentTimeMillis()

                            /** 单条结果落库：成功记基线/新增，失败记一次（连续 2 次进 2h 退避） */
                            suspend fun applyOne(favorite: FavoriteEntity, latest: Int): Boolean {
                                if (latest <= 0) {
                                    noteFailure(favorite.videoId, System.currentTimeMillis())
                                    return false
                                }
                                noteSuccess(favorite.videoId)
                                val updated = applyResult(favorite, latest, System.currentTimeMillis())
                                if (updated) onItemUpdated?.invoke()
                                return updated
                            }

                            var got = 0
                            var hit = 0
                            if (site.isSpider()) {
                                // spider 的 jar 非线程安全（实例级串行锁），一次塞十几个 id 会串着跑、
                                // 往往顶满整轮预算，最后整批都记失败。改成逐部单独请求：哪部回来先落库，
                                // 慢源/坏 id 只影响自己，不拖垮同轮的其他站源。
                                items.forEach { favorite ->
                                    val latest = runCatching {
                                        fetchEpisodeCount(site, config.spider, favorite.videoId)
                                    }.onFailure {
                                        Log.d(
                                            TAG,
                                            "check fail site=$sourceKey id=${favorite.videoId}: ${it.message}",
                                        )
                                    }.getOrDefault(0)
                                    if (latest > 0) got++
                                    if (applyOne(favorite, latest)) hit++
                                    Log.d(TAG, "item done site=$sourceKey id=${favorite.videoId} latest=$latest")
                                    onProgress?.invoke(doneCount.incrementAndGet(), totalCount)
                                }
                            } else {
                                // HTTP 采集站支持多 id，一次批量拿回，再逐条落库
                                val counts = runCatching {
                                    fetchEpisodeCounts(site, config.spider, items.map { it.videoId })
                                }.onFailure {
                                    Log.d(TAG, "check fail site=$sourceKey: ${it.message}")
                                }.getOrDefault(emptyMap())
                                items.forEach { favorite ->
                                    val latest = counts[favorite.videoId] ?: 0
                                    if (latest > 0) got++
                                    if (applyOne(favorite, latest)) hit++
                                    onProgress?.invoke(doneCount.incrementAndGet(), totalCount)
                                }
                            }
                            Log.d(
                                TAG,
                                "site done key=$sourceKey items=${items.size} got=$got hit=$hit " +
                                    "elapsed=${System.currentTimeMillis() - siteStart}ms",
                            )
                            hit
                        }
                    }
                }.awaitAll().sum()
            }
        } ?: 0
        val elapsed = System.currentTimeMillis() - startedAt
        if (elapsed >= CHECK_BUDGET_MS) {
            Log.d(TAG, "check budget hit elapsed=${elapsed}ms done=${doneCount.get()}/$totalCount")
        }
        settings.setFavoriteUpdateLastCheckAt(System.currentTimeMillis())
        Log.d(
            TAG,
            "check done sites=${bySite.size} favorites=${orderedFavorites.size} " +
                "increased=$increased elapsed=${elapsed}ms",
        )
        increased
    }

    /**
     * 当前检测周期的起点（毫秒）：每次启动返回 0（不节流）；
     * 每天返回今天 00:00；每周返回本周一 00:00（自然周，周日算上一周的末尾）。
     */
    private fun currentPeriodStart(period: Int): Long {
        if (period != SettingsRepository.PERIOD_DAILY && period != SettingsRepository.PERIOD_WEEKLY) {
            return 0L
        }
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        if (period == SettingsRepository.PERIOD_DAILY) return cal.timeInMillis
        // Calendar.DAY_OF_WEEK：周日 = 1，周一 = 2 … 周六 = 7
        val daysFromMonday = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(java.util.Calendar.DAY_OF_MONTH, -daysFromMonday)
        return cal.timeInMillis
    }

    /**
     * 单部取最新集数（spider 站源逐部调用）：
     * jar 自己已有 DETAIL_TIMEOUT 硬超时，这里再包一层协程超时，避免阻塞调用把本轮拖住。
     */
    private suspend fun fetchEpisodeCount(
        site: TvBoxSite,
        configSpider: String,
        videoId: String,
    ): Int {
        if (videoId.isBlank()) return 0
        val item = withTimeoutOrNull(SINGLE_TIMEOUT_MS) {
            fetchItems(site, configSpider, listOf(videoId)).firstOrNull()
        } ?: return 0
        return episodeCountOf(item)
    }

    /**
     * 批量取一批剧的最新集数：先按站源合并拉一次详情，返回里缺的 ID 再单独补拉
     * （有的站源不认逗号分隔 ids）。整批 40s 上限，单部补拉 20s 上限。
     */
    private suspend fun fetchEpisodeCounts(
        site: TvBoxSite,
        configSpider: String,
        videoIds: List<String>,
    ): Map<String, Int> = withContext(Dispatchers.IO) {
        val wanted = videoIds.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return@withContext emptyMap()
        val result = linkedMapOf<String, Int>()
        val batchStart = System.currentTimeMillis()
        val batchItems = withTimeoutOrNull(BATCH_TIMEOUT_MS) {
            runCatching { fetchItems(site, configSpider, wanted) }.getOrDefault(emptyList())
        }.orEmpty()
        val batchElapsed = System.currentTimeMillis() - batchStart
        batchItems.forEach { item ->
            val id = item.vodId
            if (id.isBlank() || result.containsKey(id)) return@forEach
            val count = episodeCountOf(item)
            if (count > 0) result[id] = count
        }
        // 批量没覆盖到的逐个补拉（站源只认单 ID 时走这里）
        val missing = wanted.filterNot { result.containsKey(it) }
        val fallbackStart = System.currentTimeMillis()
        missing.forEach { id ->
            val single = withTimeoutOrNull(SINGLE_TIMEOUT_MS) {
                runCatching { fetchItems(site, configSpider, listOf(id)).firstOrNull() }.getOrNull()
            }
            val count = single?.let { episodeCountOf(it) } ?: 0
            if (count > 0) result[id] = count
        }
        if (missing.isNotEmpty()) {
            Log.d(
                TAG,
                "fetch site=${site.key} want=${wanted.size} batch=${batchItems.size} " +
                    "batchMs=$batchElapsed fallback=${missing.size} " +
                    "fallbackMs=${System.currentTimeMillis() - fallbackStart}",
            )
        }
        result
    }

    /** 拉详情原始条目：spider 走 detailContent，普通采集站走批量 detail */
    private suspend fun fetchItems(
        site: TvBoxSite,
        configSpider: String,
        ids: List<String>,
    ): List<VodItem> = if (site.isSpider()) {
        val jarSpec = site.jar.ifBlank { configSpider }
        val spider = spiderManager.getSpider(site, jarSpec) ?: return emptyList()
        VodParse.parseVodListJson(spiderManager.detailContent(spider, ids))
    } else {
        apiClient.detailBatch(site, ids)
    }

    /** 详情条目的最新集号：直接从 vod_play_url 扫集标题取最大值（不构造全量选集对象） */
    private fun episodeCountOf(item: VodItem): Int =
        EpisodeNumber.latestFromPlayUrl(item.vodPlayUrl)

    /** 写回检测结果；返回是否「集数增加（算一次更新）」 */
    private suspend fun applyResult(
        favorite: FavoriteEntity,
        latest: Int,
        now: Long,
    ): Boolean {
        if (favorite.episodeCount <= 0) {
            // 首次检测：只建基线，不当作更新（旧收藏/刚收藏都从当前集数开始算）
            favoriteDao.updateTracking(
                videoId = favorite.videoId,
                episodeCount = latest,
                ackEpisodeCount = latest,
                lastUpdatedAt = 0L,
                lastCheckedAt = now,
            )
            return false
        }
        val increased = latest > favorite.episodeCount
        favoriteDao.updateTracking(
            videoId = favorite.videoId,
            episodeCount = latest,
            // 集数回退时基线不超过总集数，避免「待看 = 负数」
            ackEpisodeCount = favorite.ackEpisodeCount.coerceAtMost(latest),
            lastUpdatedAt = if (increased) now else favorite.lastUpdatedAt,
            lastCheckedAt = now,
        )
        return increased
    }
}
