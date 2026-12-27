package com.ican.tvplay.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 底部面板动画与交互对齐 D:\coui 正式版 OverlayBottomSheet / BottomSheetContentLayout：
 * - 入场/退场弹簧 response 同正式版（0.25~0.45s / 0.18~0.37s，bounce 0）
 * - show 变化时取消上一段动画，从当前位置和速度连续反向（可打断）
 * - 面板一显示即可点遮罩/按返回打断，不再等入场结束
 * - 支持下拉关闭、内容到顶后嵌套滚动下拉、上拉阻尼回弹
 */
@Composable
internal fun CouiBottomSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    dark: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    draggable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    onHidden: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val panel = remember { BottomSheetPanelState() }
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerDpSize
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topSpacing = if (LocalConfiguration.current.smallestScreenWidthDp < 600 && statusInset > 0.dp) {
        statusInset
    } else {
        40.dp
    }
    val topInset = systemTopInset()
    val peek = 82.dp
    val geometry = SheetGeometry(
        windowHeightPx = with(density) { windowSize.height.toPx() },
        topInsetPx = with(density) { topInset.toPx() },
        peekPx = with(density) { peek.toPx() },
        pullUpMaxPx = with(density) { 28.dp.toPx() },
    )
    val currentGeometry = rememberUpdatedState(geometry)
    val currentShow = rememberUpdatedState(show)
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val currentOnHidden = rememberUpdatedState(onHidden)

    LaunchedEffect(show) {
        if (show) {
            panel.animateShow(currentGeometry.value)
        } else if (panel.visible.value) {
            panel.animateHide(currentGeometry.value)
            panel.visible.value = false
            panel.heightPx.intValue = 0
            currentOnHidden.value()
        }
    }

    if (!show && !panel.visible.value) return

    val colors = CouiDialogDefaults.themeColors(dark)
    val gestureNavigation = WindowInsets.tappableElement.getBottom(density) == 0
    val ime = WindowInsets.ime
    val parentInsets = if (gestureNavigation) {
        ime.only(WindowInsetsSides.Bottom)
    } else {
        ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)
    }

    Dialog(
        onDismissRequest = { if (currentShow.value) currentOnDismiss.value() },
        properties = DialogProperties(
            dismissOnBackPress = show,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            DisposableEffect(window) {
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setWindowAnimations(0)
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }
            SideEffect {
                val barAppearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(if (dark) 0 else barAppearance, barAppearance)
                // 退场保留窗口做位移，但立即释放触摸和焦点，避免挡住背景操作；重新打开时恢复。
                val inputFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                val targetFlags = if (show) 0 else inputFlags
                if ((window.attributes.flags and inputFlags) != targetFlags) {
                    window.setFlags(targetFlags, inputFlags)
                }
            }
        }

        val scope = rememberCoroutineScope()
        val minFlingPx = with(density) { 50.dp.toPx() }
        val currentMinFlingPxState = rememberUpdatedState(minFlingPx)
        val settlingJob = remember { mutableStateOf<Job?>(null) }
        val isSettling = remember { mutableStateOf(false) }
        val lastNestedDelta = remember { mutableFloatStateOf(0f) }
        val dragSnapChannel = remember { Channel<Float>(capacity = Channel.CONFLATED) }
        val pullUpRebound: SpringSpec<Float> = remember { spring(dampingRatio = 0.69f, stiffness = 979f) }

        val cancelSettling: () -> Unit = {
            if (isSettling.value) {
                settlingJob.value?.cancel()
                isSettling.value = false
            }
            if (panel.maskFadingOut.value) {
                panel.maskJob?.cancel()
                panel.maskFadingOut.value = false
            }
        }

        val updateDimAlpha: (Float) -> Unit = remember {
            { offset ->
                val g = currentGeometry.value
                panel.dimAlpha.floatValue = if (offset <= 0f || g.containerPx <= 0f) {
                    1f
                } else {
                    1f - (offset / g.containerPx).coerceIn(0f, 1f)
                }
            }
        }

        val moveTo: (Float) -> Unit = remember {
            { offset ->
                panel.pendingOffset = offset
                dragSnapChannel.trySend(offset)
                updateDimAlpha(offset)
            }
        }

        LaunchedEffect(panel) {
            for (target in dragSnapChannel) {
                panel.dragOffset.snapTo(target)
                if (panel.pendingOffset == target) panel.pendingOffset = Float.NaN
            }
        }

        val calculateNewOffset: (Float, Float) -> Float = remember {
            { current, delta ->
                val g = currentGeometry.value
                val heightPx = g.panelHeightPx(panel.heightPx.intValue)
                val maxPullUp = g.maxPullUpPx(heightPx)
                when {
                    delta < 0f && current <= 0f ->
                        minOf(current, maxOf(current + delta * PULL_UP_FRICTION, -maxPullUp))
                    delta < 0f -> {
                        val moved = current + delta
                        if (moved >= 0f) moved else maxOf(moved * PULL_UP_FRICTION, -maxPullUp)
                    }
                    else -> current + delta
                }
            }
        }

        val performSettle: (Float, Boolean) -> Unit = remember {
            { velocity, nested ->
                settlingJob.value?.cancel()
                isSettling.value = true
                settlingJob.value = scope.launch {
                    val g = currentGeometry.value
                    val heightPx = g.panelHeightPx(panel.heightPx.intValue)
                    val currentOffset = panel.dragOffset.value
                    try {
                        if (currentOffset < 0f) {
                            panel.dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = pullUpRebound,
                                initialVelocity = velocity,
                            )
                            panel.dimAlpha.floatValue = 1f
                            return@launch
                        }
                        val releaseVelocity = if (!nested && abs(velocity) < currentMinFlingPxState.value) 0f else velocity
                        val travelPx = g.travelPx(heightPx)
                        val shouldHide = releaseVelocity > HIDE_VELOCITY_THRESHOLD || currentOffset > travelPx / 2f
                        if (shouldHide) {
                            currentOnDismiss.value()
                            // 宿主通常同步把 show 置 false；若未隐藏则恢复原位（对齐正式版行为）
                            repeat(2) { withFrameNanos { } }
                            if (currentShow.value) {
                                panel.maskJob?.cancel()
                                panel.maskFadingOut.value = false
                                coroutineScope {
                                    launch { panel.animateDimTo(1f, SETTLE_RESPONSE) }
                                    panel.dragOffset.animateTo(0f, panelSpring(SETTLE_RESPONSE))
                                }
                                updateDimAlpha(0f)
                            }
                        } else {
                            if (abs(currentOffset) < 0.5f) {
                                panel.dragOffset.snapTo(0f)
                            } else {
                                panel.dragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = panelSpring(SETTLE_RESPONSE),
                                    initialVelocity = releaseVelocity,
                                ) {
                                    updateDimAlpha(value)
                                }
                            }
                            updateDimAlpha(0f)
                        }
                    } catch (_: CancellationException) {
                        // 被新手势或关闭打断
                    } finally {
                        isSettling.value = false
                    }
                }
            }
        }

        val nestedScrollConnection = remember(draggable) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (!draggable || !currentShow.value || source != NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                    cancelSettling()
                    val delta = available.y
                    val current = panel.currentOffset()
                    if (delta < 0f && current > 0f) {
                        val newOffset = (current + delta).coerceAtLeast(0f)
                        val consumedY = current - newOffset
                        if (consumedY != 0f) {
                            lastNestedDelta.floatValue = delta
                            moveTo(newOffset)
                            return androidx.compose.ui.geometry.Offset(0f, -consumedY)
                        }
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (!draggable || !currentShow.value || source != NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                    val delta = available.y
                    if (delta <= 0f) return androidx.compose.ui.geometry.Offset.Zero
                    cancelSettling()
                    lastNestedDelta.floatValue = delta
                    val step = if (delta > NESTED_FAST_STEP_PX) delta * 0.5f else delta
                    val newOffset = calculateNewOffset(panel.currentOffset(), step)
                    moveTo(newOffset)
                    return available
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!draggable || isSettling.value) return Velocity.Zero
                    if (panel.currentOffset() != 0f) {
                        performSettle(available.y, true)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (!draggable || isSettling.value) return Velocity.Zero
                    if (panel.currentOffset() != 0f) {
                        performSettle(available.y, true)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val dragState = rememberDraggableState { delta ->
            if (currentShow.value) moveTo(calculateNewOffset(panel.currentOffset(), delta))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { panel.windowHeightPx = it.height },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = panel.dimAlpha.floatValue * panel.progress.value
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .background(Color.Black.copy(alpha = colors.dimAmount))
                    .then(
                        if (show && dismissOnClickOutside) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { currentOnDismiss.value() },
                            )
                        } else {
                            Modifier
                        },
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(parentInsets)
                    .padding(top = topSpacing)
                    .clipToBounds(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = modifier
                        .graphicsLayer {
                            translationY = panel.slideTravel.floatValue * (1f - panel.progress.value) + panel.dragOffset.value
                        }
                        .pointerInput(Unit) { detectTapGestures { /* 拦截点击，避免穿透到遮罩 */ } }
                        .nestedScroll(nestedScrollConnection)
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            enabled = draggable && show,
                            onDragStarted = { cancelSettling() },
                            onDragStopped = { velocity -> performSettle(velocity, false) },
                        )
                        .widthIn(max = PANEL_MAX_WIDTH)
                        .fillMaxWidth()
                        .onSizeChanged { panel.heightPx.intValue = it.height }
                        .drawWithCache {
                            val path = buildTopRoundedPath(
                                width = size.width,
                                height = size.height + PANEL_BOTTOM_PADDING.toPx(),
                                radiusPx = PANEL_CORNER_RADIUS.toPx().coerceIn(0f, size.minDimension.coerceAtLeast(0f) / 2f),
                                weight = PANEL_CORNER_WEIGHT,
                            )
                            onDrawWithContent {
                                drawPath(path, colors.surface)
                                clipPath(path) { this@onDrawWithContent.drawContent() }
                            }
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
                    ) {
                        if (title.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 11.dp)
                                    .padding(horizontal = 16.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CouiText(
                                        text = title,
                                        kind = CouiTextKind.SheetTitle,
                                        color = colors.title,
                                    )
                                }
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

private class SheetGeometry(
    val windowHeightPx: Float,
    val topInsetPx: Float,
    val peekPx: Float,
    val pullUpMaxPx: Float,
) {
    val containerPx: Float get() = (windowHeightPx - topInsetPx).coerceAtLeast(0f)
    fun panelHeightPx(measuredPx: Int): Float = measuredPx.toFloat()
    fun travelPx(heightPx: Float): Float {
        if (heightPx <= 0f) return windowHeightPx
        return heightPx
    }
    fun maxPullUpPx(heightPx: Float): Float {
        if (heightPx <= 0f) return 0f
        val topSpace = (windowHeightPx - topInsetPx - heightPx).coerceAtLeast(0f)
        return minOf(pullUpMaxPx, topSpace)
    }
}

private class BottomSheetPanelState {
    val progress = Animatable(0f, visibilityThreshold = 0.0001f)
    val dragOffset = Animatable(0f)
    val slideTravel = mutableFloatStateOf(0f)
    val dimAlpha = mutableFloatStateOf(1f)
    val maskFadingOut = mutableStateOf(false)
    val heightPx = mutableIntStateOf(0)
    val visible = mutableStateOf(false)
    var maskJob: Job? = null
    var pendingOffset = Float.NaN
    var windowHeightPx = 0

    private var slideVelocity = 0f
    private var slideResponse = 0f

    fun currentOffset(): Float = if (pendingOffset.isNaN()) dragOffset.value else pendingOffset

    suspend fun animateDimTo(target: Float, response: Float) {
        val anim = Animatable(dimAlpha.floatValue, visibilityThreshold = 0.0001f)
        anim.animateTo(target, panelSpring(response)) { dimAlpha.floatValue = value }
    }

    fun fadeOutMask(scope: kotlinx.coroutines.CoroutineScope, response: Float) {
        maskJob?.cancel()
        maskFadingOut.value = true
        maskJob = scope.launch { animateDimTo(0f, response) }
    }

    suspend fun animateShow(geometry: SheetGeometry): Unit = coroutineScope {
        val wasVisible = visible.value
        maskJob?.cancel()
        maskFadingOut.value = false
        if (wasVisible) {
            if (dimAlpha.floatValue < 1f) launch { animateDimTo(1f, SETTLE_RESPONSE) }
        } else {
            progress.snapTo(0f)
            dragOffset.snapTo(0f)
            dimAlpha.floatValue = 1f
            slideVelocity = 0f
            pendingOffset = Float.NaN
            val windowPx = if (windowHeightPx > 0) windowHeightPx.toFloat() else geometry.windowHeightPx
            slideTravel.floatValue = windowPx
        }
        visible.value = true
        val measured = awaitHeight()
        val travel = if (measured > 0f) measured else {
            if (windowHeightPx > 0) windowHeightPx.toFloat() else geometry.windowHeightPx
        }
        rebaseSlide(travel = travel, offset = 0f)
        animateProgress(1f, couiPanelResponse(entering = true, travelPx = travel, geometry = geometry))
    }

    suspend fun animateHide(geometry: SheetGeometry) {
        dragOffset.stop()
        val measured = geometry.panelHeightPx(heightPx.intValue)
        val offset = dragOffset.value
        val travel = if (measured > 0f) (measured - offset).coerceAtLeast(0f) else {
            if (windowHeightPx > 0) windowHeightPx.toFloat() else geometry.windowHeightPx
        }
        rebaseSlide(travel = travel, offset = offset)
        animateProgress(0f, couiPanelResponse(entering = false, travelPx = travel, geometry = geometry))
    }

    /** 中途反向保留当前弹簧和速度，连续折返不跳变。 */
    private suspend fun animateProgress(target: Float, freshResponse: Float) {
        val response = if (slideVelocity != 0f) slideResponse else freshResponse
        slideResponse = response
        progress.animateTo(target, panelSpring(response), initialVelocity = slideVelocity) {
            slideVelocity = velocity
        }
        slideVelocity = 0f
    }

    private suspend fun rebaseSlide(travel: Float, offset: Float) {
        val oldTravel = slideTravel.floatValue
        val shift = oldTravel * (1f - progress.value) + dragOffset.value - offset
        val start = if (travel > 0f) (1f - shift / travel).coerceIn(0f, 1f) else progress.value
        slideVelocity = if (oldTravel > 0f && travel > 0f) slideVelocity * oldTravel / travel else 0f
        slideTravel.floatValue = travel
        dragOffset.snapTo(offset)
        progress.snapTo(start)
    }

    private suspend fun awaitHeight(): Float {
        withTimeoutOrNull(MEASURE_TIMEOUT_MILLIS) {
            snapshotFlow { heightPx.intValue }.first { it > 0 }
        }
        return heightPx.intValue.toFloat()
    }
}

/** 正式版同款：bounce 0 弹簧，response 秒转 stiffness。 */
private fun <T> panelSpring(response: Float): SpringSpec<T> {
    val stiffness = ((2.0 * PI / response) * (2.0 * PI / response)).toFloat()
    return spring(dampingRatio = 1f, stiffness = stiffness)
}

private fun couiPanelResponse(entering: Boolean, travelPx: Float, geometry: SheetGeometry): Float {
    val start = if (entering) 0.25f else 0.18f
    val end = if (entering) 0.45f else 0.37f
    val denominator = geometry.containerPx - geometry.peekPx
    val fraction = if (denominator > 0f) {
        ((travelPx - geometry.peekPx) / denominator).coerceIn(0f, 1f)
    } else {
        1f
    }
    return start + (end - start) * fraction
}

@Composable
private fun systemTopInset(): Dp {
    val statusBars = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val captionBar = WindowInsets.captionBar.asPaddingValues().calculateTopPadding()
    val displayCutout = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    return maxOf(statusBars, captionBar, displayCutout)
}

private const val PANEL_CORNER_WEIGHT = 3f
private val PANEL_CORNER_RADIUS = 45.dp
private val PANEL_MAX_WIDTH = 540.dp
private val PANEL_BOTTOM_PADDING = 60.dp
private const val SETTLE_RESPONSE = 0.4f
private const val PULL_UP_FRICTION = 0.2f
private const val HIDE_VELOCITY_THRESHOLD = 500f
private const val NESTED_FAST_STEP_PX = 100f
private const val MEASURE_TIMEOUT_MILLIS = 400L

/** 复制正式版 squircle 顶圆角路径（weight 3.0，底部直角）。 */
private fun buildTopRoundedPath(width: Float, height: Float, radiusPx: Float, weight: Float): Path {
    if (radiusPx <= 0f || width <= 0f || height <= 0f) {
        return Path().apply { addRect(Rect(0f, 0f, width, height)) }
    }
    val r = radiusPx
    val w = weight.toDouble()
    val diagonal = 0.5.pow(1.0 / w)
    val segments = ceil(sqrt(r * (weight - 1.0) * diagonal / (4.0 * 0.05))).toInt().coerceAtLeast(1)
    val halfCorner = DoubleArray(segments + 1) { index ->
        (1.0 - (diagonal * index / segments).pow(w)).pow(1.0 / w)
    }
    val path = Path()
    fun appendCorner(corner: Int, reversed: Boolean) {
        val count = segments * 2
        for (index in 0..count) {
            val i = if (reversed) count - index else index
            val firstHalf = i <= segments
            val halfIndex = if (firstHalf) i else segments * 2 - i
            val a = diagonal * halfIndex / segments
            val b = halfCorner[halfIndex]
            val x = (r * if (firstHalf) a else b).toFloat()
            val y = (r * if (firstHalf) b else a).toFloat()
            when (corner) {
                0 -> path.lineTo(width - r + x, r - y)
                else -> path.lineTo(r - y, r - x)
            }
        }
    }
    path.moveTo(r, 0f)
    appendCorner(0, false)
    path.lineTo(width, height)
    path.lineTo(0f, height)
    path.lineTo(0f, r)
    appendCorner(3, false)
    path.close()
    return path
}