package com.ican.tvplay.ui.common

import androidx.compose.runtime.mutableStateMapOf
import com.ican.tvplay.data.remote.DoubanSubjectSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 卡片「类型 / 评分」的界面侧状态：把豆瓣查询结果放进 Compose 可观察的 Map，
 * 卡片组合时直接读，命中后自动重组替换副标题。
 *
 * - 同一片名 + 年份只发一次请求（[inFlight] 去重），已命中的不重复查；
 * - 查询本身由 [DoubanSubjectSource] 负责限速 / 重试 / 双通道兜底 / 落盘缓存；
 * - 只查「真正被组合出来」的卡片（LazyGrid 只组合可见项），滚走的不会再发请求。
 */
object DoubanCardTypes {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val matches = mutableStateMapOf<String, DoubanSubjectSource.Match>()
    private val inFlight = HashSet<String>()
    private val lock = Any()

    /** 组合期读取：已经拿到的豆瓣结果（内存或磁盘缓存），没有就返回 null */
    fun matchOf(title: String, year: Int): DoubanSubjectSource.Match? {
        if (title.isBlank()) return null
        val key = DoubanSubjectSource.keyOf(title, year)
        return matches[key] ?: DoubanSubjectSource.cached(title, year)
    }

    /** 卡片出现在屏幕上时调用：触发一次（合并后的）豆瓣查询 */
    fun request(title: String, year: Int) {
        if (title.isBlank()) return
        val key = DoubanSubjectSource.keyOf(title, year)
        if (matches.containsKey(key)) return
        // 磁盘缓存已经有结果：直接放进可观察 Map（否则冷启动时首帧读到 null、之后没有重组机会）
        DoubanSubjectSource.cached(title, year)?.let {
            matches[key] = it
            return
        }
        synchronized(lock) { if (!inFlight.add(key)) return }
        scope.launch {
            try {
                DoubanSubjectSource.lookup(title, year)?.let { matches[key] = it }
            } finally {
                synchronized(lock) { inFlight.remove(key) }
            }
        }
    }
}
