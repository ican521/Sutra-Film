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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.PopupScrim
import com.ican.tvplay.ui.theme.Spacing
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme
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

/**
 * 底部弹窗三边距统一方案：底部 = max(16dp, 系统导航栏高度)。
 * outsideMargin 高度叠加在弹窗宿主的手势条避让之上，故此处补偿「16dp − 系统导航栏高度」：
 * 手势导航设备（避让 < 16dp）补足差额后底边距精确 16dp，与左右一致；
 * 三键导航设备（避让 48dp）补偿为 0，弹窗顶住系统栏——这是物理下限。
 */
@Composable
internal fun dialogBottomMargin(): Dp = with(LocalDensity.current) {
    (16.dp - WindowInsets.navigationBars.getBottom(this).toDp()).coerceAtLeast(0.dp)
}

/**
 * 弹窗专用 COUI 主题：底色/文字/按钮全部取 COUI 色板（CouiPresets），
 * 强调色沿用 App 当前主题色（默认即 COUI 蓝）。forceDark = true 时固定深色档（播放页全屏弹窗）。
 */
@Composable
internal fun CouiDialogTheme(
    forceDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = forceDark || LocalDarkTheme.current
    val preset = if (dark) CouiPresets.Dark else CouiPresets.Light
    val accent = MiuixTheme.colorScheme.primary
    val scheme = preset.copy(
        accent = accent,
        accentOnSurface = accent,
        checkboxAccent = accent,
        menuCheckboxAccent = accent,
    )
    CouiTheme(darkTheme = dark, colorScheme = scheme, content = content)
}

/**
 * COUI 胶囊操作按钮的通用封装：主操作 Primary、次操作 Secondary、危险操作使用 COUI 的 destructive 红。
 * 配色全部来自 COUI 主题（CouiButtonDefaults / CouiDialogDefaults），不再用 miuix TextButton。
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
    val dark = CouiTheme.isDark
    val style = if (primary || danger) CouiButtonStyle.Primary else CouiButtonStyle.Secondary
    val colors = if (danger) {
        CouiButtonDefaults.primaryColors(CouiDialogDefaults.colors(dark).destructive)
    } else {
        when (style) {
            CouiButtonStyle.Primary -> CouiButtonDefaults.primaryColors(dark)
            CouiButtonStyle.Secondary -> CouiButtonDefaults.secondaryColors(dark)
            CouiButtonStyle.Transparent -> CouiButtonDefaults.transparentColors(dark)
        }
    }
    Button(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        style = style,
        colors = colors,
    ) {
        CouiText(text = text, kind = CouiTextKind.Button)
    }
}

/**
 * 全 App 统一底部弹窗（COUI BottomSheet）：
 * 标题走 COUI SheetTitle，内容区左右 / 底部 16dp；保留现有业务内容与滚动逻辑。
 * 通过 [show] 控制显隐，退场由 COUI BottomSheet 内部弹簧驱动。
 */
@Composable
fun MiuixBottomSheetDialog(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    forceDark: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visible = remember { mutableStateOf(show) }
    LaunchedEffect(show) { visible.value = show }
    CouiDialogTheme(forceDark = forceDark) {
        BottomSheet(
            visible = visible,
            onDismissRequest = onDismiss,
            dark = CouiTheme.isDark,
            material = null,
            showDragHandle = false,
            draggable = true,
            dismissOnClickOutside = true,
            scrollableContent = false,
            nestedScrollEnabled = true,
            titleContent = if (title.isNotBlank()) {
                { CouiText(text = title, kind = CouiTextKind.SheetTitle) }
            } else {
                null
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.dialogContentMargin)
                    .padding(bottom = Spacing.dialogContentMargin),
            ) {
                content()
            }
        }
    }
}

/**
 * 全局统一确认弹窗（COUI Dialog）：标题 + 正文 + 取消（左 Secondary）/ 确定（右 Primary）。
 * [danger] = true 时确定钮使用 COUI destructive 红色；[confirmEnabled] = false 时置灰不可点。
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
    val visible = remember { mutableStateOf(show) }
    LaunchedEffect(show) { visible.value = show }
    CouiDialogTheme {
        val dark = CouiTheme.isDark
        val destructive = CouiDialogDefaults.colors(dark).destructive
        CouiDialog(
            visible = visible.value,
            onDismissRequest = onDismiss,
            title = title,
            message = content,
            dismissAction = CouiDialogAction(
                text = dismissText,
                onClick = onDismiss,
                style = CouiDialogActionStyle.Secondary,
            ),
            confirmAction = CouiDialogAction(
                text = confirmText,
                onClick = onConfirm,
                enabled = confirmEnabled,
                style = CouiDialogActionStyle.Primary,
                colors = if (danger) CouiButtonDefaults.primaryColors(destructive) else null,
            ),
        )
    }
}

/**
 * 应用更新提示弹窗（COUI Dialog）：版本对比 + 更新条目清单 + 左「跳过」右「更新」。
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
    val visible = remember { mutableStateOf(show) }
    LaunchedEffect(show) { visible.value = show }
    CouiDialogTheme {
        val scheme = CouiTheme.colorScheme
        CouiDialog(
            visible = visible.value,
            onDismissRequest = onDismiss,
            title = "发现新版本",
            message = "最新版本：$version\n当前版本：$currentVersion",
            dismissAction = CouiDialogAction(
                text = "跳过",
                onClick = onDismiss,
                style = CouiDialogActionStyle.Secondary,
            ),
            confirmAction = CouiDialogAction(
                text = "更新",
                onClick = onUpdate,
                style = CouiDialogActionStyle.Primary,
            ),
        ) {
            if (notes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CouiText(
                        text = "更新内容",
                        kind = CouiTextKind.ItemTitle,
                        color = scheme.onSurface,
                    )
                    notes.forEach { note ->
                        Row(verticalAlignment = Alignment.Top) {
                            CouiText(
                                text = "•",
                                kind = CouiTextKind.ItemSummary,
                                color = scheme.accent,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            CouiText(
                                text = note,
                                kind = CouiTextKind.ItemSummary,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}