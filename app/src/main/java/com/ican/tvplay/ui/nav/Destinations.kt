package com.ican.tvplay.ui.nav

import androidx.compose.ui.graphics.vector.ImageVector
import com.ican.tvplay.ui.components.AppIcons
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Home

/** 底部胶囊导航的一个入口 */
data class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val homeDestination = TopDestination("home", "首页", MiuixIcons.Regular.Home)
private val favoritesDestination = TopDestination("favorites", "收藏", AppIcons.Favorite)
private val historyDestination = TopDestination("history", "历史", AppIcons.History)

/** 记录：收藏+历史合并入口，图标为开口圆弧时钟（缺口在右上） */
private val recordsDestination = TopDestination("records", "记录", AppIcons.Records)
private val settingsDestination = TopDestination("settings", "设置", AppIcons.Settings)

/** 默认底栏入口（「历史按钮移到底栏」关闭时）：首页 / 收藏 / 设置 */
val topDestinations = listOf(homeDestination, favoritesDestination, settingsDestination)

/**
 * 按底栏入口自定义开关返回分页列表：
 * - [historyInBar] 开启 → 首页 / 历史 / 收藏 / 设置
 * - [mergeRecords] 开启（仅在 [historyInBar] 开启时生效）→ 首页 / 记录 / 设置
 * - 全关 → [topDestinations]
 */
fun bottomDestinations(historyInBar: Boolean, mergeRecords: Boolean): List<TopDestination> =
    when {
        historyInBar && mergeRecords ->
            listOf(homeDestination, recordsDestination, settingsDestination)
        historyInBar ->
            listOf(homeDestination, historyDestination, favoritesDestination, settingsDestination)
        else -> topDestinations
    }
