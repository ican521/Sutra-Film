package com.ican.tvplay.ui.nav

import androidx.compose.ui.graphics.vector.ImageVector
import com.ican.tvplay.ui.components.AppIcons
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Home

/** 底部胶囊导航的一个入口（route 同时是 pager 内容分派键） */
data class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val homeDestination = TopDestination("home", "首页", MiuixIcons.Regular.Home)
private val favoritesDestination = TopDestination("favorites", "收藏", AppIcons.Favorite)
private val historyDestination = TopDestination("history", "历史", AppIcons.History)
private val settingsDestination = TopDestination("settings", "设置", AppIcons.Settings)

/**
 * HorizontalPager 固定分页（下标即页码，永不重排）：首页0 收藏1 历史2 设置3。
 *
 * 一级页码与底栏 Tab 位解耦：底栏入口自定义开关切换只改 [bottomTabs] 返回的「可见 Tab 列表」，
 * 页码含义恒定。这样开关切换瞬间不会出现「同下标内容互换」（旧实现：设置从页 2 变页 3 的瞬间
 * 页 2 立刻渲染成收藏，页面闪变）、也不会让 MainPagerState.selectedPage 与重建后的
 * DampedDragAnimation 初值越界（旧实现：4→3 个 Tab 时指示器卡死不动、之后点按拖动失灵）。
 */
val mainPagerPages = listOf(
    homeDestination,
    favoritesDestination,
    historyDestination,
    settingsDestination,
)

/**
 * 底栏 Tab 的可见页码序列（Tab 下标 → pager 页码），由「历史按钮移到底栏」开关决定：
 * - [historyInBar] 开启 → 首页 / 收藏 / 历史 / 设置（与固定页序完全一致，单调递增，
 *   任意两个 Tab 互切时页面的滑动方向都与 Tab 方向一致，不会出现反向滑入）
 * - 关闭 → 首页 / 收藏 / 设置
 */
fun bottomTabs(historyInBar: Boolean): List<Int> =
    if (historyInBar) listOf(0, 1, 2, 3) else listOf(0, 1, 3)
