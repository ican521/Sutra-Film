package com.ican.tvplay.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.DangerRed
import com.ican.tvplay.ui.theme.PopupScrim
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全 App 黑色遮罩渐显渐隐时长（毫秒）。
 * 用于播放页自绘遮罩（详情加载蒙层、全屏选集侧边面板）。
 * 说明：弹窗（miuix OverlayDialog）遮罩走库自带 windowDim，为瞬现瞬消，不使用本常量。
 */
const val ScrimFadeMillis = 200

/**
 * 统一遮罩层：PopupScrim（黑色 40%）+ 固定 [ScrimFadeMillis] 淡入淡出。
 * 所有页面内自绘遮罩（全屏侧边面板、详情加载蒙层等）一律调用本组件，
 * 禁止再各自手写 alpha/background(PopupScrim)/动画时长。
 *
 * - [visible] 期间拦截触摸并回调 [onClick]（如点击遮罩关闭）；隐藏过程及隐藏后不拦截。
 * - [content] 居中于遮罩之上（如加载转圈）。
 */
@Composable
fun FadingScrim(
    visible: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit = {},
) {
    // 透明度唯一收口：tween(ScrimFadeMillis) + FastOutSlowInEasing
    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = ScrimFadeMillis, easing = FastOutSlowInEasing),
        label = "fadingScrim",
    )
    // 初始即隐藏时直接不组合，避免透明层常驻占位
    if (scrimAlpha == 0f && !visible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(scrimAlpha)
            .background(PopupScrim)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = visible,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * 底部弹窗三边距统一方案：底部 = max(16dp, 系统导航栏高度)。
 * outsideMargin 高度叠加在弹窗宿主的手势条避让之上，故此处补偿「16dp − 系统导航栏高度」：
 * 手势导航设备（避让 < 16dp）补足差额后底边距精确 16dp，与左右一致；
 * 三键导航设备（避让 48dp）补偿为 0，弹窗顶住系统栏——这是物理下限。
 * 全部底部弹窗统一调用本函数，勿单独写死。
 */
@Composable
internal fun dialogBottomMargin(): Dp = with(LocalDensity.current) {
    (16.dp - WindowInsets.navigationBars.getBottom(this).toDp()).coerceAtLeast(0.dp)
}

/**
 * 全 App 统一底部弹窗（全屏播放页内的弹窗除外）：
 * 标题自绘（距弹窗顶 / 距内容均为 [Spacing.dialogTitleGap]），`insideMargin` 归零，
 * 内容左右 / 底部留白 [Spacing.dialogContentMargin]，可一直显示到弹窗最底缘。
 * 列表项统一使用 [Spacing.dialogItemPadding] 内边距、[Spacing.dialogItemGap] 项间距。
 */
@Composable
fun MiuixBottomSheetDialog(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    OverlayDialog(
        show = show,
        // 标题自绘：避免库默认 insideMargin=24dp 在内容底部压出空白带
        title = null,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
        // 渲染到 AppRoot 根宿主：弹窗+遮罩层级高于底栏
        renderInRootScaffold = true,
        // 三边统一 16dp：底部由 dialogBottomMargin 补偿系统导航栏
        outsideMargin = DpSize(Spacing.dialogOutsideMargin, dialogBottomMargin()),
        insideMargin = DpSize(0.dp, 0.dp),
        // 强制「非大屏」：平板宽窗口下 miuix 会改为屏幕居中，与手机底部呼出不一致
        largeScreen = false,
        onDismissRequest = onDismiss,
    ) {
        // 标题用 titleLarge（22sp）：全局文字已 Trim 掉行盒多余行距，标题块高度即字形高度，
        // 「弹窗顶边→标题」「标题→内容」直接用规范值 dialogTitleGap(16dp)，不再扣 3dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Spacing.dialogContentMargin,
                    end = Spacing.dialogContentMargin,
                    bottom = Spacing.dialogContentMargin,
                ),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MiuixTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.dialogTitleGap),
            )
            Spacer(Modifier.height(Spacing.dialogTitleGap))
            content()
        }
    }
}

/**
 * 全局统一确认弹窗：照搬 KernelSU ConfirmDialogMiuix（miuix WindowDialog + Text + 双 TextButton）。
 * 取消在左（默认色）、确定在右（主题色）；[danger] = true 时确定钮为红色（删除等破坏性操作）。
 * [confirmEnabled] = false 时确定钮置灰不可点（如恢复摘要缺失/版本过高时的门禁）。
 */
@Composable
fun MiuixConfirmDialog(
    show: Boolean,
    title: String,
    content: String,
    confirmText: String = "确定",
    dismissText: String = "取消",
    danger: Boolean = false,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    MiuixBottomSheetDialog(
        show = show,
        title = title,
        onDismiss = onDismiss,
    ) {
        Text(text = content, color = MiuixTheme.colorScheme.onBackground)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(top = Spacing.dialogTitleGap),
        ) {
            TextButton(
                text = dismissText,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.dialogButtonGap))
            TextButton(
                text = confirmText,
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.weight(1f),
                colors = if (danger) {
                    // #D32F2F + 白字约 4.58:1，达到 WCAG AA（原 #FF5C5C 约 3.9:1）
                    ButtonDefaults.textButtonColorsPrimary(
                        color = DangerRed,
                        textColor = Color.White,
                    )
                } else {
                    ButtonDefaults.textButtonColorsPrimary()
                },
            )
        }
    }
}

/**
 * 应用更新提示弹窗：版本对比 + 更新条目清单 + 左「跳过」右「更新」。
 *
 * 清单来自 Release 页面（见 `AppUpdateChecker`），[notes] 为空时只显示版本号两行——
 * 说明抓取失败不能挡住升级本身。条目**不限字数、不限条数**，一律完整显示：
 * 清单区高度上限按窗口高度取比例（见 [listMaxHeight]），超出部分靠容器内滚动查看，
 * 既不会把下面两个按钮挤出屏幕，也不会在平板上显得过矮。
 */
@Composable
fun MiuixUpdateDialog(
    show: Boolean,
    version: String,
    currentVersion: String,
    notes: List<String>,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 清单区限高跟随窗口：中等手机约 320dp、平板约 280dp（宽屏一行字更多）、大字号下也不会越缩越窄。
    // 固定 260dp 在平板上浪费空间，字号放大后能看到的条目太少。
    val listMaxHeight = (LocalWindowInfo.current.containerDpSize.height * 0.42f)
        .coerceIn(200.dp, 560.dp)
    MiuixBottomSheetDialog(
        show = show,
        title = "发现新版本",
        onDismiss = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "最新版本：$version",
                style = MaterialTheme.typography.bodyMedium,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Text(
                text = "当前版本：$currentVersion",
                style = MaterialTheme.typography.bodySmall,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.dialogTitleGap))
                Text(
                    text = "更新内容",
                    style = MaterialTheme.typography.titleSmall,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    notes.forEach { note ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(top = Spacing.dialogTitleGap),
            ) {
                TextButton(
                    text = "跳过",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Spacing.dialogButtonGap))
                TextButton(
                    text = "更新",
                    onClick = onUpdate,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
