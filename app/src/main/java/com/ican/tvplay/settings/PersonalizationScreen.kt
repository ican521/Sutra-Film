package com.ican.tvplay.ui.settings

import com.ican.tvplay.ui.components.barBackdropLayer
import com.ican.tvplay.ui.components.barBlurBackground
import com.ican.tvplay.ui.components.barContainerColor

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.MiuixBackButton
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.ArrowPreference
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
    val barScrimEnabled by viewModel.barScrimEnabled.collectAsStateWithLifecycle()
    val bottomBarHistory by viewModel.bottomBarHistory.collectAsStateWithLifecycle()
    val mergeRecords by viewModel.mergeRecords.collectAsStateWithLifecycle()
    val themeColor by viewModel.themeColor.collectAsStateWithLifecycle()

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
                        title = "顶栏渐隐遮罩",
                        summary = "只作用于收藏页顶栏：不模糊，顶部盖一层不透明底色、向下渐渐透明；" +
                            "上滑时逐渐加深，回到顶部恢复淡态。与上面两个开关各自独立",
                        checked = barScrimEnabled,
                        onCheckedChange = { viewModel.setBarScrimEnabled(it) },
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
