package com.ican.tvplay.ui.settings

import com.ican.tvplay.ui.components.barContainerColor

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ican.tvplay.data.BottomBarStyle
import com.ican.tvplay.data.remote.DoubanChannels
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.defaultPosterColumns
import com.ican.tvplay.ui.coui.CouiArrowRow
import com.ican.tvplay.ui.coui.CouiDropdownRow
import com.ican.tvplay.ui.coui.CouiReorderRow
import com.ican.tvplay.ui.coui.CouiSecondaryTopBar
import com.ican.tvplay.ui.coui.CouiSettingsDivider
import com.ican.tvplay.ui.coui.CouiSettingsGroup
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.CouiSwitchRow
import com.ican.tvplay.ui.coui.CouiTextActionRow
import com.ican.tvplay.ui.coui.glowScrollOffsetPx
import com.ican.tvplay.ui.coui.rememberCouiPageBackdrop
import com.ican.tvplay.ui.components.defaultWideColumns
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 模糊 / 液态玻璃依赖 miuix-blur 的 RuntimeShader（Android 13 起） */
private val blurSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * 个性化定制页：把外观与底栏相关的开关集中到一处。
 * 设计照搬 KernelSU 的「颜色与样式」页：同一张卡放相关联的开关，模糊是液态玻璃的前提。
 */
@Composable
fun PersonalizationScreen(
    onBack: () -> Unit,
    onColorPaletteClick: () -> Unit,
) {
    val viewModel = appViewModel { SettingsViewModel(this) }
    val topBarBlurEnabled by viewModel.topBarBlurEnabled.collectAsStateWithLifecycle()
    val blurEnabled by viewModel.blurEnabled.collectAsStateWithLifecycle()
    val glassEnabled by viewModel.glassEnabled.collectAsStateWithLifecycle()
    val couiMaterialEffectsEnabled by viewModel.couiMaterialEffectsEnabled.collectAsStateWithLifecycle()
    val bottomBarHistory by viewModel.bottomBarHistory.collectAsStateWithLifecycle()
    val mergeRecords by viewModel.mergeRecords.collectAsStateWithLifecycle()
    val bottomBarStyle by viewModel.bottomBarStyle.collectAsStateWithLifecycle()
    val themeColor by viewModel.themeColor.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val wideColumnsLand by viewModel.wideColumnsLandscape.collectAsStateWithLifecycle()
    val wideColumnsPort by viewModel.wideColumnsPortrait.collectAsStateWithLifecycle()
    val doubanShelfOrder by viewModel.doubanShelfOrder.collectAsStateWithLifecycle()

    // COUI 固定小标题顶栏 + 渐进模糊
    val barColor = barContainerColor()
    val couiBackdrop = rememberCouiPageBackdrop(true, barColor)
    val listState = rememberLazyListState()

    CouiSettingsTheme {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            CouiSecondaryTopBar(
                title = "个性化定制",
                onBack = onBack,
                backdrop = couiBackdrop,
                scrollOffsetPx = listState.glowScrollOffsetPx(),
                barColor = barColor,
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (couiBackdrop != null) Modifier.layerBackdrop(couiBackdrop) else Modifier),
        ) {
        // 内容整体走 COUI 组件（分组卡自带左右 16dp 外边距与组间距）
        CouiSettingsTheme(popupBackdrop = couiBackdrop) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = Spacing.contentBottomInset,
            ),
            verticalArrangement = Arrangement.Top,
        ) {
            // ① 主题色单列一张卡、置顶：改动频率最高的一项，先给位置
            item {
                CouiSettingsGroup(topSpacing = 0.dp) {
                    CouiArrowRow(
                        title = "主题色",
                        holdMaskOnNav = true,
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .padding(end = Spacing.colorDotEndGap)
                                    .size(14.dp)
                                    .background(
                                        if (themeColor == 0) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            Color(themeColor)
                                        },
                                        CircleShape,
                                    ),
                            )
                        },
                        onClick = onColorPaletteClick,
                    )
                }
            }

            item {
                CouiSettingsGroup {
                    CouiDropdownRow(
                        title = "底栏样式",
                        // 副标题按当前选中的样式显示对应说明
                        summary = when (bottomBarStyle) {
                            BottomBarStyle.COUI_FLOATING -> "ColorOS 17复刻悬浮胶囊：按住有跟随手指的光效，拖动带形变"
                            BottomBarStyle.NORMAL -> "铺满全宽直角底栏，无选中指示器"
                            else -> "经典悬浮胶囊底栏：指示器可跟手拖动，支持毛玻璃与液态玻璃"
                        },
                        items = listOf("悬浮胶囊", "ColorOS 17底栏", "普通样式"),
                        selectedIndex = when (bottomBarStyle) {
                            BottomBarStyle.COUI_FLOATING -> 1
                            BottomBarStyle.NORMAL -> 2
                            else -> 0
                        },
                        onSelectedIndexChange = { index ->
                            viewModel.setBottomBarStyle(
                                when (index) {
                                    1 -> BottomBarStyle.COUI_FLOATING
                                    2 -> BottomBarStyle.NORMAL
                                    else -> BottomBarStyle.FLOATING
                                },
                            )
                        },
                    )
                    CouiSettingsDivider()
                    CouiSwitchRow(
                        title = "顶栏毛玻璃",
                        summary = if (blurSupported) {
                            "只作用于顶部栏和二级页顶栏背景，内容滚动时透出模糊底色"
                        } else {
                            "当前系统版本不支持（需要 Android 13 及以上）"
                        },
                        checked = topBarBlurEnabled,
                        enabled = blurSupported,
                        onCheckedChange = { viewModel.setTopBarBlurEnabled(it) },
                    )
                    // ColorOS 17底栏自带 COUI 材质（聚光/边缘光，受下方「凝光视效」开关控制），
                    // 不吃 miuix 底栏毛玻璃与液态玻璃：选它时两行都收起
                    if (bottomBarStyle != BottomBarStyle.COUI_FLOATING) {
                        CouiSettingsDivider()
                        CouiSwitchRow(
                            title = "底栏毛玻璃",
                            summary = if (blurSupported) {
                                "只作用于底栏背景，内容滚动时透出模糊底色（与液态玻璃互斥）"
                            } else {
                                "当前系统版本不支持（需要 Android 13 及以上）"
                            },
                            checked = blurEnabled,
                            enabled = blurSupported,
                            onCheckedChange = { viewModel.setBlurEnabled(it) },
                        )
                    }
                    // 液态玻璃只作用于「悬浮胶囊」样式：普通样式与 ColorOS 17底栏下整行收起
                    if (bottomBarStyle == BottomBarStyle.FLOATING) {
                        CouiSettingsDivider()
                        CouiSwitchRow(
                            title = "液态玻璃",
                            summary = if (blurSupported) {
                                "只作用于悬浮胶囊底栏：胶囊折射背后内容、带边缘高光与色散（与底栏毛玻璃互斥）"
                            } else {
                                "当前系统版本不支持（需要 Android 13 及以上）"
                            },
                            checked = glassEnabled,
                            enabled = blurSupported,
                            onCheckedChange = { viewModel.setGlassEnabled(it) },
                        )
                    }
                    CouiSettingsDivider()
                    CouiSwitchRow(
                        title = "凝光视效",
                        summary = "控制弹窗、按钮的模糊发光边缘与触摸聚光，以及 ColorOS 17底栏的触摸聚光与材质；关闭可减少特效开销",
                        checked = couiMaterialEffectsEnabled,
                        onCheckedChange = { viewModel.setCouiMaterialEffectsEnabled(it) },
                    )
                }
            }

            item {
                CouiSettingsGroup {
                    CouiSwitchRow(
                        title = "历史按钮移到底栏",
                        summary = if (mergeRecords) {
                            "与「合并收藏与历史」互斥，先关掉它才能打开"
                        } else {
                            "首页顶部历史按钮移到底栏，搜索栏自动拓宽"
                        },
                        checked = bottomBarHistory,
                        enabled = !mergeRecords,
                        onCheckedChange = { viewModel.setBottomBarHistory(it) },
                    )
                    CouiSettingsDivider()
                    CouiSwitchRow(
                        title = "合并收藏与历史",
                        summary = if (bottomBarHistory) {
                            "与「历史按钮移到底栏」互斥，先关掉它才能打开"
                        } else {
                            "底栏只留一个「我的」入口，页内用顶部 Tab 切收藏与历史；首页搜索栏自动拓宽"
                        },
                        checked = mergeRecords,
                        enabled = !bottomBarHistory,
                        onCheckedChange = { viewModel.setMergeRecords(it) },
                    )
                }
            }

            // ④ 首页/收藏/历史三处共用的卡片列数（从设置页搬过来，取值与默认档算法原样不动）
            item {
                CouiSettingsGroup {
                    val conf = LocalConfiguration.current
                    val isLandscape = conf.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val widthLand = if (isLandscape) conf.screenWidthDp else conf.screenHeightDp
                    val widthPort = if (isLandscape) conf.screenHeightDp else conf.screenWidthDp
                    val defaultPosterLand = defaultPosterColumns(widthLand, homeLayoutSize)
                    val defaultPosterPort = defaultPosterColumns(widthPort, homeLayoutSize)
                    val defaultWideLand = defaultWideColumns(widthLand, homeLayoutSize)
                    val defaultWidePort = defaultWideColumns(widthPort, homeLayoutSize)
                    val posterLandItems = columnOptions(defaultPosterLand, posterColumnsLand)
                    val posterPortItems = columnOptions(defaultPosterPort, posterColumnsPort)
                    val wideLandItems = columnOptions(defaultWideLand, wideColumnsLand)
                    val widePortItems = columnOptions(defaultWidePort, wideColumnsPort)

                    CouiDropdownRow(
                        title = "普通卡片列数（横屏）",
                        items = posterLandItems,
                        selectedIndex = posterLandItems
                            .indexOf(posterColumnsLand?.toString() ?: "默认").coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            viewModel.setPosterColumnsLandscape(
                                if (index == 0) null else posterLandItems[index].toIntOrNull(),
                            )
                        },
                    )
                    CouiSettingsDivider()
                    CouiDropdownRow(
                        title = "普通卡片列数（竖屏）",
                        items = posterPortItems,
                        selectedIndex = posterPortItems
                            .indexOf(posterColumnsPort?.toString() ?: "默认").coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            viewModel.setPosterColumnsPortrait(
                                if (index == 0) null else posterPortItems[index].toIntOrNull(),
                            )
                        },
                    )
                    CouiSettingsDivider()
                    CouiDropdownRow(
                        title = "宽卡列数（横屏）",
                        items = wideLandItems,
                        selectedIndex = wideLandItems
                            .indexOf(wideColumnsLand?.toString() ?: "默认").coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            viewModel.setWideColumnsLandscape(
                                if (index == 0) null else wideLandItems[index].toIntOrNull(),
                            )
                        },
                    )
                    CouiSettingsDivider()
                    CouiDropdownRow(
                        title = "宽卡列数（竖屏）",
                        items = widePortItems,
                        selectedIndex = widePortItems
                            .indexOf(wideColumnsPort?.toString() ?: "默认").coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            viewModel.setWideColumnsPortrait(
                                if (index == 0) null else widePortItems[index].toIntOrNull(),
                            )
                        },
                    )
                }
            }

            // ⑤ 豆瓣内容显示顺序：首页五块片单与「豆瓣（内置）」站源顶部 Tab 共用这一份顺序
            item {
                CouiSettingsGroup {
                    doubanShelfOrder.forEachIndexed { index, key ->
                        CouiReorderRow(
                            title = "${index + 1}. ${DoubanChannels.titleOf(key)}",
                            summary = if (index == 0) {
                                "首页片单与「豆瓣（内置）」站源顶部 Tab 同步按此顺序显示"
                            } else {
                                null
                            },
                            canMoveUp = index > 0,
                            canMoveDown = index < doubanShelfOrder.size - 1,
                            onMoveUp = {
                                val next = doubanShelfOrder.toMutableList()
                                next.removeAt(index)
                                next.add(index - 1, key)
                                viewModel.setDoubanShelfOrder(next)
                            },
                            onMoveDown = {
                                val next = doubanShelfOrder.toMutableList()
                                next.removeAt(index)
                                next.add(index + 1, key)
                                viewModel.setDoubanShelfOrder(next)
                            },
                        )
                        CouiSettingsDivider()
                    }
                    // 恢复默认顺序：动漫 → 电影 → 剧集 → 综艺 → 纪录片（DoubanChannels.DEFAULT_ORDER）
                    val isDefaultOrder = doubanShelfOrder == DoubanChannels.normalizeOrder(DoubanChannels.DEFAULT_ORDER)
                    CouiTextActionRow(
                        title = "恢复默认顺序",
                        summary = DoubanChannels.DEFAULT_ORDER.joinToString(" → ") { DoubanChannels.titleOf(it) },
                        actionText = "重置",
                        enabled = !isDefaultOrder,
                        onAction = {
                            viewModel.setDoubanShelfOrder(DoubanChannels.DEFAULT_ORDER)
                        },
                    )
                }
            }

        }
        }
        }
    }
    }
}
