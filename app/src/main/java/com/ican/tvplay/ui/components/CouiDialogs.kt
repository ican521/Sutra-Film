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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.PopupScrim
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.floatingDialogBottomGap
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogButtonBarDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全 App 黑色遮罩渐显渐隐时长（毫秒）。
 * 用于播放页自绘遮罩（详情加载蒙层、全屏选集侧边面板）。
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

/** COUI 弹窗统一外距：左右 16dp；底部跟随系统导航热区高度（0 时兜底 20dp）。 */
@Composable
private fun couiDialogOutsideMargin(): DpSize {
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return DpSize(
        Spacing.dialogOutsideMargin,
        floatingDialogBottomGap(navigationBarBottom),
    )
}

/**
 * 弹窗专用 COUI 主题：底色/文字/按钮全部取 COUI 2.3.0 色板，
 * 强调色沿用 App 当前主题色（默认即 COUI 蓝）。forceDark = true 时固定深色档（播放页全屏弹窗）。
 */
@Composable
internal fun CouiDialogTheme(
    forceDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = forceDark || LocalDarkTheme.current
    val accent = MiuixTheme.colorScheme.primary
    val colors = remember(dark, accent) {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = accent,
            primaryText = accent,
            labelTheme = accent,
            link = accent,
            containerTheme = accent,
        )
    }
    COUITheme(colors = colors, content = content)
}

/**
 * COUI 胶囊操作按钮的通用封装：主操作 Primary、次操作 Secondary、危险操作使用 COUI error 红。
 * 配色全部来自 COUI 2.3.0 主题（ButtonDefaults / colorScheme）。
 */
@Composable
fun CouiActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
) {
    val scheme = COUITheme.colorScheme
    val colors = when {
        danger -> ButtonDefaults.buttonColorsPrimary(
            color = scheme.error,
            disabledColor = scheme.error.copy(alpha = 0.3f),
            contentColor = scheme.onError,
            disabledContentColor = scheme.onError.copy(alpha = 0.6f),
        )
        primary -> ButtonDefaults.buttonColorsPrimary()
        else -> ButtonDefaults.buttonColors()
    }
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
    ) {
        Text(text = text, style = COUITheme.textStyles.buttonL)
    }
}

/**
 * 全 App 统一底部弹窗（COUI BottomSheet）：
 * 标题走 COUI headlineS，内容区左右 16dp；常规弹窗底部保留 16dp。
 * [extendContentToBottom] = true 供滚动列表类弹窗使用：去掉容器底部固定内边距，
 * 让列表视口延伸到弹窗最底边，由列表自身在滚动内容末尾保留 16dp 底部边距。
 * 通过 [show] 控制显隐，退场由容器内部动画驱动。
 */
@Composable
fun CouiBottomSheetDialog(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    forceDark: Boolean = false,
    onHideStart: () -> Unit = {},
    onHidden: () -> Unit = {},
    extendContentToBottom: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    CouiDialogTheme(forceDark = forceDark) {
        CouiBottomSheet(
            show = show,
            onDismiss = onDismiss,
            dark = COUITheme.colorScheme.isDark,
            title = title,
            onHideStart = onHideStart,
            onHidden = onHidden,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.dialogContentMargin)
                    .then(
                        if (extendContentToBottom) Modifier
                        else Modifier.padding(bottom = Spacing.dialogContentMargin),
                    ),
            ) {
                content()
            }
        }
    }
}

/**
 * 全局统一确认弹窗（COUI OverlayDialog）：标题 + 正文 + 取消（左 Secondary）/ 确定（右 Primary）。
 * [danger] = true 时确定钮使用 COUI error 红色；[confirmEnabled] = false 时置灰不可点。
 * 由根 COUIPopupHost 承载，统一走全局导航热区底距。
 */
@Composable
fun CouiConfirmDialog(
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
    CouiDialogTheme {
        val scheme = COUITheme.colorScheme
        val outsideMargin = couiDialogOutsideMargin()
        OverlayDialog(
            show = show,
            title = title,
            summary = content,
            outsideMargin = outsideMargin,
            onDismissRequest = onDismiss,
            content = {
                DialogButtonBar(
                    negative = DialogButtonBarAction(
                        text = dismissText,
                        onClick = onDismiss,
                    ),
                    positive = DialogButtonBarAction(
                        text = confirmText,
                        enabled = confirmEnabled,
                        recommended = true,
                        onClick = onConfirm,
                    ),
                    recommendedColors = if (danger) {
                        DialogButtonBarDefaults.recommendedButtonColors(
                            color = scheme.error,
                            disabledColor = scheme.error.copy(alpha = 0.3f),
                            textColor = scheme.onError,
                            disabledTextColor = scheme.onError.copy(alpha = 0.6f),
                        )
                    } else {
                        DialogButtonBarDefaults.recommendedButtonColors()
                    },
                )
            },
        )
    }
}

/**
 * 应用更新提示弹窗（COUI OverlayDialog）：版本对比 + 更新条目清单 + 左「跳过」右「更新」。
 */
@Composable
fun CouiUpdateDialog(
    show: Boolean,
    version: String,
    currentVersion: String,
    notes: List<String>,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    CouiDialogTheme {
        val scheme = COUITheme.colorScheme
        val outsideMargin = couiDialogOutsideMargin()
        OverlayDialog(
            show = show,
            title = "发现新版本",
            summary = "最新版本：$version\n当前版本：$currentVersion",
            outsideMargin = outsideMargin,
            onDismissRequest = onDismiss,
            customContent = if (notes.isNotEmpty()) {
                {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "更新内容",
                            style = COUITheme.textStyles.headlineXS,
                            color = scheme.labelPrimary,
                        )
                        notes.forEach { note ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = "•",
                                    style = COUITheme.textStyles.bodyS,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                                Text(
                                    text = note,
                                    style = COUITheme.textStyles.bodyS,
                                    color = scheme.labelSecondary,
                                )
                            }
                        }
                    }
                }
            } else {
                null
            },
            content = {
                DialogButtonBar(
                    negative = DialogButtonBarAction(
                        text = "跳过",
                        onClick = onDismiss,
                    ),
                    positive = DialogButtonBarAction(
                        text = "更新",
                        recommended = true,
                        onClick = onUpdate,
                    ),
                )
            },
        )
    }
}