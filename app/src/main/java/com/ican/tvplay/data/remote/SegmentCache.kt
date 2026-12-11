package com.ican.tvplay.data.remote

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock

/**
 * 网盘代理源的「按段落盘」缓存（对齐 fongmi 的磁盘缓存思路，但落在代理层）：
 *
 * 背景：jar 的 `/proxy/play/...` 每次 Range 请求都要重新 sharepage/save + task + 取直链，
 * 于是在 media3 的 CacheDataSource 里禁用（跨副本拼接会让 mkv 解析报 Invalid integer size）。
 * 实测（2026-12）jar 代理对同一 URL 同一偏移返回的字节是一致的、且支持 206，
 * 所以可以安全地按段取数并落盘——数据只来自一份副本，播放器只在本地文件上做 seek。
 *
 * 行为：
 * - 按 [CHUNK_BYTES] 切片存储，片号即偏移 / CHUNK_BYTES；
 * - 播放器要哪段，就确保那段在盘上（没有就向 jar 顺序要一次），然后从盘读；
 * - 同一 URL 的上游请求串行化（实测并发会拿到空响应），不同 URL 互不影响；
 * - 容量超过上限按目录最近使用时间淘汰；退出播放不清，重看不重新下。
 */
object SegmentCache {

    private const val TAG = "SegmentCache"

    /** 分片大小：4MB。1GB 的片子约 256 片，索引与文件数都不算多 */
    private const val CHUNK_BYTES = 4L * 1024L * 1024L

    /** 上游连续失败多少次后熔断：对齐 media3 DefaultLoadErrorHandlingPolicy 默认的 3 次重试语义 */
    private const val MAX_CONSECUTIVE_FAILURES = 3

    /** 熔断时长：期间不再向上游发任何请求。jar 每失败一次会弹「请求异常」，熔断才能止住刷屏 */
    private const val GIVE_UP_MS = 60_000L

    /** 预取拿不到片后的退避间隔：避免 400ms 一轮地持续打上游 */
    private const val PREFETCH_BACKOFF_MS = 2_000L

    /** key = 缓存目录（同一 URL 一路）→ 连续失败次数；成功一次清零 */
    private val failureStreak = ConcurrentHashMap<String, Int>()

    /** key = 缓存目录 → 熔断截止时刻；到期前 ensure 直接返回空，一个上游请求都不发 */
    private val giveUpUntil = ConcurrentHashMap<String, Long>()

    /** 目录名：和 PlaybackCache 的 video-cache 并列，互不干扰 */
    private const val DIR_NAME = "video-segments"

    /** 元信息文件名：记录上游总长度，用于识别「同名但换了一份文件」 */
    private const val META_NAME = "total"

    /** 容量下限（MB）：与播放缓存设置同口径 */
    private const val MIN_LIMIT_MB = 128

    /** 播放头前方异步预取的目标字节数。默认 0 = 不预取：
     *  由播放器按「预载时间 × 码率」写入（总开关关闭时保持 0），
     *  设得越大，往前预载的磁盘数据越多，拖动到这些位置越能直接读盘起播。 */
    @Volatile
    private var prefetchBytes: Long = 0L

    /** 上限：最多 32 片（128MB），防止设置过大把带宽吃满 */
    private const val MAX_PREFETCH_BYTES = 32 * CHUNK_BYTES

    /** 某个播放地址在盘上记录的上游总长度；没有记录返回 0 */
    fun totalBytes(context: Context, url: String): Long {
        val dir = File(File(context.filesDir, DIR_NAME), keyFor(url))
        if (!dir.isDirectory) return 0L
        return runCatching { File(dir, META_NAME).readText().trim().toLongOrNull() }.getOrNull() ?: 0L
    }

    /** 按「预载秒数 + 本片总时长 + 总字节」换算预取目标，越界自动夹紧 */
    fun setPrefetchTarget(totalBytes: Long, durationMs: Long, seconds: Int) {
        if (totalBytes <= 0L || durationMs <= 0L) return
        val bytesPerMs = totalBytes.toDouble() / durationMs.toDouble()
        val target = (bytesPerMs * seconds.coerceAtLeast(1).toLong() * 1000L).toLong()
        prefetchBytes = target.coerceIn(CHUNK_BYTES, MAX_PREFETCH_BYTES)
    }

    /** 关闭预取（预载总开关关闭）：目标字节归零，已入队的预取自然结束 */
    fun stopPrefetch() {
        prefetchBytes = 0L
    }

    /** 当前容量上限（MB），由设置页写入；0 表示尚未初始化 */
    @Volatile
    private var limitMb: Int = 4096

    /** 正在播放的 key：容量淘汰时跳过，避免把当前这集删掉 */
    private val activeKeys = ConcurrentHashMap.newKeySet<String>()

    /** 每个 URL 一把锁：上游请求必须串行，避免 jar 并发返回空响应 */
    private val locks = ConcurrentHashMap<String, ReentrantLock>()

    fun setLimitMb(mb: Int) {
        limitMb = mb.coerceAtLeast(MIN_LIMIT_MB)
    }

    fun limitMb(): Int = limitMb

    /** 清空全部段落盘（设置页「清除缓存」调用） */
    fun clear(context: Context) {
        runCatching {
            val dir = File(context.filesDir, DIR_NAME)
            dir.deleteRecursively()
            dir.mkdirs()
        }.onFailure { Log.w(TAG, "clear failed", it) }
    }

    /** 已占用字节数（设置页展示用） */
    fun usedBytes(context: Context): Long = runCatching {
        File(context.filesDir, DIR_NAME).walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    /**
     * 打开一个从 [start] 开始、按需补片的输入流。
     *
     * @param key      缓存命名空间（用 URL 路径的 hash，稳定且不含中文）
     * @param url      上游真实地址（jar 的 6677 端口）
     * @param start    起始字节偏移
     * @param fetcher  向上游取 [from, to]（含两端）的字节；返回 (总长度, 数据流)，取不到返回 null
     */
    /** 每个 key 的「第几次打开」：新打开即让旧的流停止预取与在途请求 */
    private val generations = ConcurrentHashMap<String, Int>()

    fun open(
        context: Context,
        key: String,
        url: String,
        start: Long,
        fetcher: (from: Long, to: Long) -> FetchResult?,
    ): InputStream {
        val dir = File(File(context.filesDir, DIR_NAME), key).apply { mkdirs() }
        activeKeys.add(key)
        val gen = generations.merge(key, 1) { a, _ -> a + 1 } ?: 1
        return SegmentInputStream(context, dir, key, gen, url, start.coerceAtLeast(0L), fetcher, lockFor(key))
    }

    /**
     * 预取 [start] 所在的那一小片，返回上游总长度（拿不到返回 -1）。
     * 服务器需要先拿到总长才能给出正确的 206 Content-Range。
     */
    fun prefetch(
        context: Context,
        key: String,
        url: String,
        start: Long,
        fetcher: (from: Long, to: Long) -> FetchResult?,
    ): Long {
        val dir = File(File(context.filesDir, DIR_NAME), key).apply { mkdirs() }
        val stream = SegmentInputStream(
            context, dir, key, generations[key] ?: 0, url, start.coerceAtLeast(0L), fetcher, lockFor(key),
        )
        stream.ensure(start.coerceAtLeast(0L) / CHUNK_BYTES)
        return runCatching { File(dir, META_NAME).readText().trim().toLongOrNull() }.getOrNull() ?: -1L
    }

    /** 已缓存的分片区间（字节），供播放页进度条画「真实缓存段」 */
    data class CachedSegments(val total: Long, val ranges: List<LongRange>)

    /** 读取某个播放地址已落盘的分片区间；没有缓存或没记录总长时返回 null */
    fun cachedSegments(context: Context, url: String): CachedSegments? {
        val dir = File(File(context.filesDir, DIR_NAME), keyFor(url))
        if (!dir.isDirectory) return null
        val total = runCatching { File(dir, META_NAME).readText().trim().toLongOrNull() }.getOrNull() ?: 0L
        if (total <= 0L) return null
        val indexes = ArrayList<Long>()
        dir.listFiles()?.forEach { f ->
            if (!f.isFile || f.length() <= 0L) return@forEach
            if (!f.name.endsWith(".seg")) return@forEach
            f.name.removeSuffix(".seg").toLongOrNull()?.let { indexes.add(it) }
        }
        if (indexes.isEmpty()) return CachedSegments(total, emptyList())
        indexes.sort()
        val ranges = ArrayList<LongRange>()
        var start = indexes[0]
        var prev = start
        for (i in 1 until indexes.size) {
            val idx = indexes[i]
            if (idx == prev + 1L) {
                prev = idx
                continue
            }
            ranges.add(start * CHUNK_BYTES..minOf((prev + 1L) * CHUNK_BYTES - 1L, total - 1L))
            start = idx
            prev = idx
        }
        ranges.add(start * CHUNK_BYTES..minOf((prev + 1L) * CHUNK_BYTES - 1L, total - 1L))
        return CachedSegments(total, ranges)
    }

    private fun lockFor(key: String): ReentrantLock =
        locks.getOrPut(key) { ReentrantLock() }

    /** 上游一次按段请求的结果 */
    class FetchResult(val total: Long, val stream: InputStream, val body: AutoCloseable?)

    /**
     * 顺序读、按片补的输入流。只在被读到的片上阻塞，其余片不会预取。
     */
    private class SegmentInputStream(
        private val context: Context,
        private val dir: File,
        private val activeKey: String,
        private val generation: Int,
        private val url: String,
        start: Long,
        private val fetcher: (Long, Long) -> FetchResult?,
        private val lock: ReentrantLock,
    ) : InputStream() {

        private var pos: Long = start
        private var current: FileInputStream? = null
        private var currentIndex: Long = -1L
        private var currentSkip: Int = 0
        private var finished = false

        /** 播放头最近读到的片号：预取从这里往后排 */
        @Volatile
        private var servedIndex: Long = start / CHUNK_BYTES

        /** 播放端正等着某片落盘：预取让路，别把 4MB 的请求排在它前面 */
        @Volatile
        private var playbackPending = false

        @Volatile
        private var closed = false

        init {
            Thread {
                prefetchLoop()
            }.apply {
                isDaemon = true
                name = "seg-prefetch"
            }.start()
        }

        /**
         * 播放头前方预取：把 [servedIndex] 之后、落在 [prefetchBytes] 预算内的片补齐，
         * 播放端一有请求就让路，绝不抢带宽/抢锁。
         */
        /** 该流是否已被同一 key 的更新一次打开取代（seek/换源后旧流要立刻停手） */
        private fun isStale(): Boolean = (generations[activeKey] ?: 0) != generation

        private fun prefetchLoop() {
            while (!closed) {
                try {
                    if (isStale()) return
                    if (playbackPending) {
                        Thread.sleep(120)
                        continue
                    }
                    val total = runCatching {
                        File(dir, META_NAME).readText().trim().toLongOrNull()
                    }.getOrNull() ?: 0L
                    if (total <= 0) {
                        Thread.sleep(300)
                        continue
                    }
                    val base = servedIndex
                    // 预算为 0（预载总开关关闭）时彻底不预取，只保留播放器的按需读取
                    if (prefetchBytes <= 0L) {
                        Thread.sleep(400)
                        continue
                    }
                    // 预算换算成片数：至少 1 片，最多 MAX_PREFETCH_BYTES 对应的片数
                    val aheadChunks = (prefetchBytes / CHUNK_BYTES).coerceIn(1L, MAX_PREFETCH_BYTES / CHUNK_BYTES)
                    var target = -1L
                    for (i in 1..aheadChunks) {
                        val index = base + i
                        if (index * CHUNK_BYTES >= total) break
                        val file = File(dir, "%08d.seg".format(index))
                        if (!file.isFile || file.length() <= 0) {
                            target = index
                            break
                        }
                    }
                    if (target < 0) {
                        Thread.sleep(400)
                        continue
                    }
                    // 拿不到片（上游空响应/短读/已熔断）：退避后再看，别按 400ms 节奏持续打上游
                    if (ensure(target) == null) Thread.sleep(PREFETCH_BACKOFF_MS)
                } catch (_: InterruptedException) {
                    return
                } catch (t: Throwable) {
                    Log.w(TAG, "prefetch error: ${t.message}")
                }
            }
        }

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n <= 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (finished || len <= 0) return if (finished) -1 else 0
            // 已经被新的 seek 取代：立刻断流，别再把旧位置需要的片拉下来
            if (isStale()) {
                finished = true
                return -1
            }
            val index = pos / CHUNK_BYTES
            servedIndex = index
            playbackPending = true
            val chunk = ensure(index) ?: run {
                playbackPending = false
                finished = true
                return -1
            }
            playbackPending = false
            if (currentIndex != index) {
                current?.close()
                val stream = FileInputStream(chunk)
                current = stream
                currentIndex = index
                currentSkip = (pos - index * CHUNK_BYTES).toInt()
                var skipped = 0L
                while (skipped < currentSkip) {
                    val s = stream.skip((currentSkip - skipped))
                    if (s <= 0) break
                    skipped += s
                }
            }
            val available = (chunk.length() - (pos - index * CHUNK_BYTES)).coerceAtLeast(0L).toInt()
            if (available <= 0) {
                finished = true
                return -1
            }
            val want = minOf(len, available)
            // current 在上一分支或更早的读取里已建立；为空的极端状态按断流处理，与上面一致
            val read = current?.read(b, off, want) ?: run {
                finished = true
                return -1
            }
            if (read > 0) pos += read else finished = true
            return read
        }

        /** 确保某一小片在盘上；返回该片文件，取不到返回 null（交给上层断流重试） */
        fun ensure(index: Long): File? {
            // 已过期（同一文件又开了新的一路，如 seek/重开）：不再向 上游发任何新请求
            if (isStale()) return null
            // 上游已判定给不出数据（熔断期）：直接返回空，不再打 jar —— 对齐 fongmi 出错即交给播放器
            if (System.currentTimeMillis() < (giveUpUntil[activeKey] ?: 0L)) return null
            val file = File(dir, "%08d.seg".format(index))
            if (file.isFile && file.length() > 0) return file
            val from = index * CHUNK_BYTES
            val known = runCatching { File(dir, META_NAME).readText().trim().toLongOrNull() }.getOrNull() ?: -1L
            // 越界（起点已过文件末尾）：直接判定无数据，不向上游要
            if (known in 1..from) return null
            val to = if (known > 0) minOf(from + CHUNK_BYTES - 1, known - 1) else from + CHUNK_BYTES - 1
            var attempt = 0
            while (attempt < 2) {
                attempt++
                val result = runCatching { fetchInto(file, from, to) }.getOrElse { e ->
                    Log.w(TAG, "fetch chunk $index failed (try $attempt): ${e.message} url=${url.take(120)}")
                    null
                }
                if (result == true) {
                    // 拿到数据即视为上游健康：清掉连续失败与熔断
                    failureStreak.remove(activeKey)
                    giveUpUntil.remove(activeKey)
                    trimIfNeeded(context)
                    return file.takeIf { it.isFile && it.length() > 0 }
                }
                // 上游偶尔会空响应（尤其和正在播放的流并发）：稍等再试一次
                if (attempt == 1) runCatching { Thread.sleep(400) }
            }
            // 两轮都被上游打回：累计连续失败，达到上限就熔断，止住 jar 反复弹提示
            val streak = (failureStreak[activeKey] ?: 0) + 1
            failureStreak[activeKey] = streak
            if (streak >= MAX_CONSECUTIVE_FAILURES) {
                giveUpUntil[activeKey] = System.currentTimeMillis() + GIVE_UP_MS
                failureStreak.remove(activeKey)
                Log.w(
                    TAG,
                    "upstream give up ${GIVE_UP_MS}ms after $streak consecutive failures, chunk=$index url=${url.take(120)}",
                )
            }
            return null
        }

        /**
         * 向下游要 [from, to] 这一段并原子写入 [file]。
         * 返回 true 表示落盘成功；false 表示上游给不出这一段（比如越过 EOF）。
         */
        private fun fetchInto(file: File, from: Long, to: Long): Boolean {
            lock.lock()
            try {
                // 拿到锁后再看一眼：别的线程可能刚补好
                if (file.isFile && file.length() > 0) return true
                val result = fetcher(from, to) ?: return false
                return consume(result) { r ->
                    val total = r.total
                    checkIdentity(total)
                    val tmp = File(dir, file.name + ".tmp")
                    val expected = to - from + 1
                    var aborted = false
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var written = 0L
                        while (written < expected) {
                            // seek 到别处后，旧流正在下载的这片立刻掐掉：
                            // 不只停止读取，还要关掉上游连接，让 jar 那边也停手
                            if (isStale()) {
                                aborted = true
                                runCatching { r.stream.close() }
                                break
                            }
                            val read = r.stream.read(buf, 0, minOf(buf.size.toLong(), expected - written).toInt())
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            written += read
                        }
                    }
                    if (aborted) {
                        Log.d(TAG, "chunk aborted by seek from=$from url=${url.take(120)}")
                        tmp.delete()
                        return false
                    }
                    // 短读的片不能当成完整片缓存：不然读到这里会直接 EOF，播放器报错重试死循环
                    if (tmp.length() != expected) {
                        Log.w(TAG, "chunk short read ${tmp.length()}/$expected from=$from url=${url.take(120)}")
                        tmp.delete()
                        return false
                    }
                    // 就算刚好读满，只要期间已经 seek 到别处，这片也不落户：
                    // 否则旧位置会在拖动后"多长出一格"
                    if (isStale()) {
                        tmp.delete()
                        return false
                    }
                    // 记录总长：识别同名换文件
                    runCatching {
                        val meta = File(dir, META_NAME)
                        if (!meta.isFile || meta.readText().trim().toLongOrNull() != total) {
                            meta.writeText(total.toString())
                        }
                    }
                    return tmp.renameTo(file)
                }
            } finally {
                lock.unlock()
            }
        }

        /** 同名但总长度变了 → 判定换了一份文件，清空本目录重来 */
        private fun checkIdentity(total: Long) {
            if (total <= 0) return
            val meta = File(dir, META_NAME)
            val recorded = runCatching { meta.readText().trim().toLongOrNull() }.getOrNull()
            if (recorded != null && recorded > 0 && recorded != total) {
                Log.w(TAG, "upstream file changed ($recorded -> $total), reset segment cache url=${url.take(120)}")
                dir.listFiles()?.forEach { it.delete() }
            }
        }

        override fun close() {
            closed = true
            activeKeys.remove(activeKey)
            runCatching { current?.close() }
            current = null
        }
    }

    /** 容量超限时按目录最近修改时间淘汰（正在播放的目录跳过） */
    @Synchronized
    fun trimIfNeeded(context: Context) {
        val root = File(context.filesDir, DIR_NAME)
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return
        var total = dirs.sumOf { d -> d.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        val limit = limitMb.toLong() * 1024L * 1024L
        if (total <= limit) return
        dirs.sortedBy { it.lastModified() }.forEach { d ->
            if (total <= limit) return
            if (d.name in activeKeys) return@forEach
            val size = d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (d.deleteRecursively()) {
                total -= size
                Log.i(TAG, "evict ${d.name} ${size / 1024 / 1024}MB, total=${total / 1024 / 1024}MB")
            }
        }
    }

    /**
     * 判断某个本机代理地址的 key（用路径部分，去掉端口差异与查询串噪声）。
     *
     * 同一路径有两种写法：NanoHTTPD 收到的 uri 是解码后的中文，
     * 播放器手里的 URL 是百分号编码的 ASCII。两者必须落到同一个目录，
     * 所以统一先解码再算 hash，否则进度条查不到已缓存区间。
     */
    fun keyFor(url: String): String {
        var path = url.substringAfter("://", url).substringAfter('/', "")
        path = path.substringBefore('?')
        // jar 每次起播都会给一个新的一次性 owner 串：/_catvod_owner/<随机hash>/proxy/play/...
        // 它跟片源无关，必须剥掉，否则每次重开 App 都算成新文件，缓存永远复用不上
        if (path.startsWith("_catvod_owner/")) {
            path = path.substringAfter('/', "").substringAfter('/', "")
        }
        val decoded = runCatching { java.net.URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
        return "k" + Integer.toHexString(decoded.hashCode())
    }

    /** 一次按段请求：无论成功与否都要关掉数据流与响应体 */
    private inline fun consume(result: FetchResult, block: (FetchResult) -> Boolean): Boolean {
        return try {
            block(result)
        } finally {
            runCatching { result.stream.close() }
            runCatching { result.body?.close() }
        }
    }
}
