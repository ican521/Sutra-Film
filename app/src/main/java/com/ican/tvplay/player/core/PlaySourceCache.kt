package com.ican.tvplay.player.core

import android.util.Log
import com.ican.tvplay.data.PlaySource
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 下一集的解析结果（对齐 fongmi VodPlaybackState 的单条 PreloadEntry，但存的是「进行中的任务」）。
 *
 * 存 [Deferred] 而不是存结果，是为了让「点了下一集但解析还没回来」这种情况也能受益：
 * 切集时直接 await 已经在飞的那一次 playerContent，而不是再发一次——网盘站单次要 5~6 秒，
 * 重复发等于把等待时间翻倍。
 *
 * 只留一条：预加载只盯「下一集」，多条只会让旧直链滞留在内存里。
 */
object PlaySourceCache {

    private const val TAG = "PlaySourceCache"

    /** 任务没回来时最多等这么久，超时就退回正常解析，避免卡在一条死掉的请求上 */
    private const val AWAIT_TIMEOUT_MS = 15_000L

    /**
     * 条目有效期：与上面的等待超时是两回事。
     * 解析完的地址在用户切集前会一直留着（实测常常要十几秒后才点下一集），
     * 网盘直链按小时计有效，这里给 10 分钟足够保守。
     */
    private const val TTL_MS = 10 * 60 * 1000L

    private data class Entry(val key: String, val task: Deferred<PlaySource?>, val at: Long)

    private var entry: Entry? = null

    /** 缓存键：与播放页解析请求一一对应（片/站源/线路/集/画质），任何一项不同都不算命中 */
    fun key(
        videoId: String,
        siteKey: String,
        flag: String,
        episodeIndex: Int,
        quality: Int,
    ): String = "$videoId|$siteKey|$flag|$episodeIndex|$quality"

    @Synchronized
    fun put(key: String, task: Deferred<PlaySource?>) {
        // 换掉旧任务时把旧的取消掉：预加载只服务「当前这一集的下一集」，旧任务已无意义
        entry?.task?.takeIf { it.isActive }?.cancel()
        entry = Entry(key, task, System.currentTimeMillis())
        Log.i(TAG, "put key=$key")
    }

    /**
     * 切集时调用：命中就等它跑完（可能已经在飞），命中不了返回 null 走正常解析。
     * 无论成功与否都消费掉这一条，同一份解析结果只用一次。
     */
    suspend fun await(key: String): PlaySource? {
        val e = synchronized(this) {
            val cur = entry ?: return null
            if (cur.key != key) return null
            entry = null
            cur
        }
        if (System.currentTimeMillis() - e.at > TTL_MS) {
            Log.i(TAG, "stale key=$key")
            e.task.cancel()
            return null
        }
        val source = runCatching {
            withTimeoutOrNull(AWAIT_TIMEOUT_MS) { e.task.await() }
        }.getOrNull()
        Log.i(TAG, if (source != null) "hit key=$key" else "miss key=$key")
        return source?.takeIf { it.url.isNotBlank() }
    }

    @Synchronized
    fun clear() {
        entry?.task?.takeIf { it.isActive }?.cancel()
        entry = null
    }
}