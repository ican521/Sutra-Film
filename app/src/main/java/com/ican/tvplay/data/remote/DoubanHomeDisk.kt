package com.ican.tvplay.data.remote

import kotlinx.serialization.Serializable

/**
 * 豆瓣内置「首页」三块内容（顶部 hero / 三榜 / 五片单）的磁盘快照。
 *
 * 三块数据原本只在 [com.ican.tvplay.ui.HomeViewModel] 的三个 StateFlow 里，
 * 进程一结束就没了，冷启动必须等网络才有内容。这里把它们合成一份快照落到
 * `filesDir/douban_home.json`：冷启动先读盘直接上屏，网络回来再静默覆盖。
 *
 * @property updatedAt 写入时间戳（毫秒）；超过 [DOUBAN_HOME_DISK_TTL_MS] 视为过期不采用
 */
@Serializable
data class DoubanHomeDisk(
    val updatedAt: Long = 0L,
    val hero: List<HeroItem> = emptyList(),
    val ranks: List<RankBoard> = emptyList(),
    val shelves: List<FeedShelf> = emptyList(),
) {
    /** 三块都空 = 无效快照，既不落盘也不回灌（避免把一次全失败刷成空缓存） */
    val isEmpty: Boolean get() = hero.isEmpty() && ranks.isEmpty() && shelves.isEmpty()
}

/** 磁盘快照有效期：3 天。豆瓣内容日更，太久的数据只会在首页误导用户 */
const val DOUBAN_HOME_DISK_TTL_MS: Long = 3L * 24 * 60 * 60 * 1000
