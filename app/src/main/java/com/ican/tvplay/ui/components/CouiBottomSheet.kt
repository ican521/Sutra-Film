package com.ican.tvplay.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.floatingDialogBottomGap
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme
import io.github.suqi8.coui.kmp.utils.COUIPopupUtils.Companion.DialogLayout
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 全局弹窗容器，对齐 D:\coui 正式版 ListDialog / WindowDialog 的 `DialogContentLayout`：
 * - 手机端从底部滑入/滑出：进入与退出均 250ms tween（0.3, 0, 0.1, 1 / 0.3, 0, 1, 1）
 * - 大屏居中：进入缩放 0.8→1 并渐显 250ms，退出仅渐隐 150ms
 * - 面板四角 45dp squircle（weight 3.0），左右 16dp 外边距，底部间距直接取系统手势热区 / 导航栏高度
 * - 遮罩随同一动画淡入淡出，点遮罩 / 返回键关闭
 * - 不支持拖拽下拉；保留 title + 各弹窗自定义内容与 onHidden 收回回调
 */
@Composable
internal fun CouiBottomSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    dark: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") draggable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    onHideStart: () -> Unit = {},
    onHidden: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerDpSize
    val isLargeScreen = remember(windowSize) {
        isExpandedWindow(windowSize.width, windowSize.height) ||
            isExpandedWindow(windowSize.height, windowSize.width)
    }
    val state = remember { CouiDialogState() }
    val layoutVisible = remember { mutableStateOf(false) }
    val currentShow = rememberUpdatedState(show)
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val currentOnHideStart = rememberUpdatedState(onHideStart)
    val currentOnHidden = rememberUpdatedState(onHidden)
    val currentCentered = rememberUpdatedState(isLargeScreen)

    LaunchedEffect(show) {
        val centeredAtStart = currentCentered.value
        if (show) {
            layoutVisible.value = true
            state.visible.value = true
            coroutineScope {
                launch {
                    state.dim.animateTo(1f, tween(DIALOG_ENTER_MS, easing = DialogEnterEasing))
                }
                state.progress.animateTo(1f, tween(DIALOG_ENTER_MS, easing = DialogEnterEasing))
            }
        } else if (state.visible.value) {
            // 弹窗刚开始收起就通知：行按压蒙层同步开始淡出，不等退场动画结束
            currentOnHideStart.value()
            val exitMs = if (centeredAtStart) DIALOG_CENTER_EXIT_MS else DIALOG_BOTTOM_EXIT_MS
            coroutineScope {
                launch {
                    state.dim.animateTo(0f, tween(exitMs, easing = DialogExitEasing))
                }
                state.progress.animateTo(0f, tween(exitMs, easing = DialogExitEasing))
            }
            state.dim.snapTo(0f)
            state.visible.value = false
            state.heightPx = 0
            layoutVisible.value = false
            currentOnHidden.value()
        }
    }

    if (!show && !state.visible.value) return

    val dialogColors = remember(dark) {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomGap = floatingDialogBottomGap(navBarBottom)
    val bottomAboveBars = (bottomGap - navBarBottom).coerceAtLeast(0.dp)
    val topInset = systemTopInset()
    val windowHeightPx = with(density) { windowSize.height.toPx() }
    val bottomGapPx = with(density) { bottomGap.toPx() }

    // 与 Confirm/Update 弹窗一致：注册到根级 COUIPopupHost，按打开顺序叠放，避免独立 Dialog 窗口挡住 OverlayDialog
    DialogLayout(
        visible = layoutVisible,
        enableWindowDim = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        CouiDialogTheme(forceDark = dark) {
            BackHandler(enabled = show) {
                if (currentShow.value) currentOnDismiss.value()
            }
            Box(modifier = Modifier.fillMaxSize()) {
                // 遮罩：与面板同一 250ms / 150ms tween，颜色沿用 COUI Dialog dimAmount
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = state.dim.value }
                        .background(dialogColors.mask),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(dismissOnClickOutside) {
                            detectTapGestures {
                                if (dismissOnClickOutside && currentShow.value) {
                                    currentOnDismiss.value()
                                }
                            }
                        }
                        .windowInsetsPadding(
                            WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom),
                        )
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = DIALOG_HORIZONTAL_MARGIN)
                        .padding(top = topInset, bottom = bottomAboveBars),
                    contentAlignment = if (isLargeScreen) Alignment.Center else Alignment.BottomCenter,
                ) {
                    Column(
                        modifier = modifier
                            .widthIn(max = DIALOG_MAX_WIDTH)
                            .heightIn(max = DIALOG_MAX_HEIGHT)
                            .onSizeChanged { state.heightPx = it.height }
                            .graphicsLayer {
                                val progress = state.progress.value
                                if (isLargeScreen) {
                                    val scale = if (show) 0.8f + 0.2f * progress else 1f
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = progress
                                } else {
                                    val heightPx = state.heightPx.toFloat()
                                    val distance = if (show && heightPx > 0f) {
                                        heightPx + bottomGapPx
                                    } else {
                                        windowHeightPx
                                    }
                                    translationY = (1f - progress) * distance
                                    alpha = 1f
                                }
                            }
                            .pointerInput(Unit) { detectTapGestures { /* 拦截点击，避免穿透到遮罩 */ } }
                            .drawWithCache {
                                val path = buildSquirclePath(
                                    width = size.width,
                                    height = size.height,
                                    radiusPx = DIALOG_CORNER_RADIUS.toPx()
                                        .coerceIn(0f, size.minDimension.coerceAtLeast(0f) / 2f),
                                    weight = DIALOG_CORNER_WEIGHT,
                                )
                                onDrawWithContent {
                                    drawPath(path, dialogColors.surface)
                                    clipPath(path) { this@onDrawWithContent.drawContent() }
                                }
                            },
                    ) {
                        if (title.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = DIALOG_CONTENT_PADDING,
                                        end = DIALOG_CONTENT_PADDING,
                                        top = DIALOG_TITLE_TOP,
                                        bottom = DIALOG_TITLE_BOTTOM,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = title,
                                    modifier = Modifier.fillMaxWidth(),
                                    color = dialogColors.labelPrimary,
                                    style = COUITheme.textStyles.headlineS,
                                    fontWeight = FontWeight(550),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            content = content,
                        )
                    }
                }
            }
        }
    }
}

private class CouiDialogState {
    val progress = Animatable(0f, visibilityThreshold = 0.0001f)
    val dim = Animatable(0f, visibilityThreshold = 0.0001f)
    val visible = mutableStateOf(false)
    var heightPx by mutableIntStateOf(0)
}

/** COUI android_alert_dialog_enter: pathInterpolator(0.3, 0, 0.1, 1). */
private val DialogEnterEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** COUI android_alert_dialog_exit: pathInterpolator(0.3, 0, 1, 1). */
private val DialogExitEasing = CubicBezierEasing(0.3f, 0f, 1f, 1f)

private const val DIALOG_ENTER_MS = 250
private const val DIALOG_BOTTOM_EXIT_MS = 250
private const val DIALOG_CENTER_EXIT_MS = 150

private val DIALOG_MAX_WIDTH = 360.dp
private val DIALOG_MAX_HEIGHT = 600.dp
private val DIALOG_CORNER_RADIUS = 45.dp
private const val DIALOG_CORNER_WEIGHT = 3f
private val DIALOG_HORIZONTAL_MARGIN = 16.dp
private val DIALOG_CONTENT_PADDING = 24.dp
private val DIALOG_TITLE_TOP = 16.dp
private val DIALOG_TITLE_BOTTOM = 16.dp

/** COUI `WindowTotalSizeClass == Expanded` 判定：大屏弹窗居中。 */
private fun isExpandedWindow(width: Dp, height: Dp): Boolean {
    if (width < 840.dp || height < 480.dp) return false
    return height < 900.dp || !(height > width && width < 960.dp)
}


@Composable
private fun systemTopInset(): Dp {
    val statusBars = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val captionBar = WindowInsets.captionBar.asPaddingValues().calculateTopPadding()
    val displayCutout = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    return maxOf(statusBars, captionBar, displayCutout)
}

/** 四角 squircle 路径（weight 3.0，对齐 COUI `COUIRoundCorner.Large`）。 */
private fun buildSquirclePath(width: Float, height: Float, radiusPx: Float, weight: Float): Path {
    val r = radiusPx.coerceIn(0f, minOf(width, height).coerceAtLeast(0f) / 2f)
    if (r <= 0f || width <= 0f || height <= 0f) {
        return Path().apply { addRect(Rect(0f, 0f, width, height)) }
    }
    val w = weight.toDouble()
    val diagonal = 0.5.pow(1.0 / w)
    val segments = ceil(sqrt(r * (weight - 1.0) * diagonal / (4.0 * 0.05))).toInt().coerceAtLeast(1)
    val halfCorner = DoubleArray(segments + 1) { index ->
        (1.0 - (diagonal * index / segments).pow(w)).pow(1.0 / w)
    }
    val path = Path()
    fun appendCorner(corner: Int) {
        val count = segments * 2
        for (index in 0..count) {
            val firstHalf = index <= segments
            val halfIndex = if (firstHalf) index else segments * 2 - index
            val a = diagonal * halfIndex / segments
            val b = halfCorner[halfIndex]
            val x = (r * if (firstHalf) a else b).toFloat()
            val y = (r * if (firstHalf) b else a).toFloat()
            when (corner) {
                0 -> path.lineTo(width - r + x, r - y)
                1 -> path.lineTo(width - r + y, height - r + x)
                2 -> path.lineTo(r - x, height - r + y)
                else -> path.lineTo(r - y, r - x)
            }
        }
    }
    path.moveTo(r, 0f)
    appendCorner(0)
    appendCorner(1)
    appendCorner(2)
    appendCorner(3)
    path.close()
    return path
}