package com.ican.tvplay.ui.settings

import com.ican.tvplay.ui.components.barBackdropLayer
import com.ican.tvplay.ui.components.barBlurBackground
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ican.tvplay.data.remote.DoubanChannels
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.defaultPosterColumns
import com.ican.tvplay.ui.components.defaultWideColumns
import com.ican.tvplay.ui.components.MiuixBackButton
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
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
    val blurEnabled by viewModel.blurEnabled.collectAsStateWithLifecycle()
    val glassEnabled by viewModel.glassEnabled.collectAsStateWithLifecycle()
    val immersiveHero by viewModel.immersiveHero.collectAsStateWithLifecycle()
    val bottomBarHistory by viewModel.bottomBarHistory.collectAsStateWithLifecycle()
    val mergeRecords by viewModel.mergeRecords.collectAsStateWithLifecycle()
    val themeColor by viewModel.themeColor.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val wideColumnsLand by viewModel.wideColumnsLandscape.collectAsStateWithLifecycle()
    val wideColumnsPort by viewModel.wideColumnsPortrait.collectAsStateWithLifecycle()
    val doubanShelfOrder by viewModel.doubanShelfOrder.collectAsStateWithLifecycle()

    val horizontal = pageHorizontalPadding()
    // 固定居中大标题顶栏（不透明 surface 底色），与设置页/主题色板页同构
    val barColor = barContainerColor()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .barBlurBackground(barColor)
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .height(Spacing.centeredTopBarHeight),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = horizontal),
                ) {
                    MiuixBackButton(onClick = onBack, showBackground = false)
                }
                Text(
                    text = "个性化定制",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.titleLarge,
                    color = MiuixTheme.colorScheme.onBackground,
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .barBackdropLayer(),
            contentPadding = PaddingValues(
                start = horizontal,
                end = horizontal,
                top = innerPadding.calculateTopPadding(),
                bottom = Spacing.contentBottomInset,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.sectionSpacing),
        ) {
            // ① 主题色单列一张卡、置顶：改动频率最高的一项，先给位置
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "主题色",
                        endActions = {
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "顶栏与底栏模糊",
                        summary = if (blurSupported) {
                            "顶栏和底栏背景做毛玻璃，内容滚动时透出模糊底色"
                        } else {
                            "当前系统版本不支持（需要 Android 13 及以上）"
                        },
                        checked = blurEnabled,
                        enabled = blurSupported,
                        onCheckedChange = { viewModel.setBlurEnabled(it) },
                    )
                    SwitchPreference(
                        title = "液态玻璃",
                        summary = if (blurSupported) {
                            "只作用于底栏：胶囊折射背后内容、带边缘高光与色散。开启后底栏优先走玻璃，不再显示毛玻璃"
                        } else {
                            "当前系统版本不支持（需要 Android 13 及以上）"
                        },
                        checked = glassEnabled,
                        enabled = blurSupported,
                        onCheckedChange = { viewModel.setGlassEnabled(it) },
                    )
                }
            }

            // 沉浸式海报单独一张卡：它改变的是首页顶部的整体形态，与上面几个底栏/顶栏项无关
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "沉浸式海报",
                        summary = "首页顶部改成通栏大海报：顶到状态栏后、左右通栏、底部淡出到页面底色；" +
                            "开启后所有站源的首页都会显示豆瓣海报，平板不再出右侧榜单侧栏",
                        checked = immersiveHero,
                        onCheckedChange = { viewModel.setImmersiveHero(it) },
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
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
                    SwitchPreference(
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
                Card(modifier = Modifier.fillMaxWidth()) {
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

                    OverlayDropdownPreference(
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
                    OverlayDropdownPreference(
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
                    OverlayDropdownPreference(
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
                    OverlayDropdownPreference(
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    doubanShelfOrder.forEachIndexed { index, key ->
                        BasicComponent(
                            title = "${index + 1}. ${DoubanChannels.titleOf(key)}",
                            summary = if (index == 0) {
                                "首页片单与「豆瓣（内置）」站源顶部 Tab 同步按此顺序显示"
                            } else {
                                null
                            },
                            endActions = {
                                TextButton(
                                    text = "上移",
                                    enabled = index > 0,
                                    minWidth = 44.dp,
                                    minHeight = 32.dp,
                                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    onClick = {
                                        val next = doubanShelfOrder.toMutableList()
                                        next.removeAt(index)
                                        next.add(index - 1, key)
                                        viewModel.setDoubanShelfOrder(next)
                                    },
                                )
                                // 两个按钮并排：沿用全局「并排按钮间距」，否则两个胶囊会贴在一起
                                Spacer(Modifier.width(Spacing.dialogButtonGap))
                                TextButton(
                                    text = "下移",
                                    enabled = index < doubanShelfOrder.size - 1,
                                    minWidth = 44.dp,
                                    minHeight = 32.dp,
                                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    onClick = {
                                        val next = doubanShelfOrder.toMutableList()
                                        next.removeAt(index)
                                        next.add(index + 1, key)
                                        viewModel.setDoubanShelfOrder(next)
                                    },
                                )
                            },
                        )
                    }
                    // 恢复默认顺序：动漫 → 电影 → 剧集 → 综艺 → 纪录片（DoubanChannels.DEFAULT_ORDER）
                    val isDefaultOrder = doubanShelfOrder == DoubanChannels.normalizeOrder(DoubanChannels.DEFAULT_ORDER)
                    BasicComponent(
                        title = "恢复默认顺序",
                        summary = DoubanChannels.DEFAULT_ORDER.joinToString(" → ") { DoubanChannels.titleOf(it) },
                        endActions = {
                            TextButton(
                                text = "重置",
                                enabled = !isDefaultOrder,
                                minWidth = 44.dp,
                                minHeight = 32.dp,
                                insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                onClick = {
                                    viewModel.setDoubanShelfOrder(DoubanChannels.DEFAULT_ORDER)
                                },
                            )
                        },
                    )
                }
            }

            item {
                MiuixText(
                    text = "模糊与液态玻璃会增加一点渲染开销，低配设备建议关闭。",
                    modifier = Modifier.padding(horizontal = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
