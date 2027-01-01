package com.ican.tvplay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.components.animation.DampedDragAnimation
import io.github.suqi8.coui.kmp.basic.SegmentButtonColors
import io.github.suqi8.coui.kmp.basic.SegmentButtonDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.addSquircleRect
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 普通胶囊分段选择器（无材质效果）。
 *
 * 外观沿用 COUI SegmentButton 的普通态：胶囊轨道、内缩指示器与 COUI 弹簧回弹；
 * 交互与悬浮底栏普通态一致：外胶囊全程固定不动，只有指示器按 DampedDragAnimation 跟手连续移动，
 * 拖动可以停在任意中间位置，松手后自动吸附到最近一段。
 * 指示器动效对齐纯色悬浮底栏终版：拖动时按 MIUI X 双沿弹簧微微拉长、停下收缩（水滴感），
 * 按住拖动期间指示器（含阴影）缩到 0.9、文字不缩，松手回弹；文字颜色仍只按 currentIndex 切换。
 */
@Composable
fun PlainSegmentSelector(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    fillWidth: Boolean = true,
    height: Dp = if (compact) SegmentButtonDefaults.HeightSmall else SegmentButtonDefaults.Height,
    padding: Dp = if (compact) SegmentButtonDefaults.PaddingSmall else SegmentButtonDefaults.Padding,
    colors: SegmentButtonColors = SegmentButtonDefaults.segmentButtonColors(),
    textStyle: TextStyle = SegmentButtonDefaults.textStyle(),
) {
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val isDark = COUITheme.colorScheme.isDark
    val squircleEnabled = isSquircleEnabled()
    val onSelectedUpdated by rememberUpdatedState(onSelectedIndexChange)

    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var currentIndex by remember { mutableIntStateOf(selectedIndex.coerceIn(0, items.lastIndex)) }

    // 指示器按压缩放（与纯色底栏一致）：按住拖动缩到 0.9、拖动全程保持、松手回弹
    var indicatorPressed by remember { mutableStateOf(false) }
    val indicatorScale by animateFloatAsState(
        targetValue = if (indicatorPressed) 0.9f else 1f,
        animationSpec = if (indicatorPressed) SegmentIndicatorPressDownSpring else SegmentIndicatorPressUpSpring,
        label = "plainSegmentIndicatorPress",
    )

    // 指示器左右边（内容区逻辑坐标 px，照抄纯色底栏 / MIUI X GlassNavigationBar 的双沿弹簧模型）：
    // 拖动时前导边快、拖尾边慢并按位移加拖尾拉长，停下时拖尾追上并轻微收缩（水滴感）
    val indicatorLeft = remember { Animatable(0f) }
    val indicatorRight = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var settleGeneration by remember { mutableIntStateOf(0) }
    var dragDownLogicalX by remember { mutableFloatStateOf(0f) }
    var dragPressedItem by remember { mutableIntStateOf(0) }
    var dragPointerItem by remember { mutableIntStateOf(0) }
    var dragLogicalDelta by remember { mutableFloatStateOf(0f) }

    fun indexAt(positionX: Float): Int {
        if (tabWidthPx <= 0f) return currentIndex
        val paddingPx = with(density) { padding.toPx() }
        val logicalX = if (isLtr) positionX else totalWidthPx - positionX
        return ((logicalX - paddingPx) / tabWidthPx)
            .toInt()
            .coerceIn(0, items.lastIndex)
    }

    // 指针物理坐标 → 内容区逻辑坐标（已扣除左右内衬）
    fun logicalContentX(positionX: Float): Float {
        val paddingPx = with(density) { padding.toPx() }
        return if (isLtr) positionX - paddingPx else totalWidthPx - positionX - paddingPx
    }

    fun edgeSpring(leading: Boolean): SpringSpec<Float> =
        if (leading) SegmentNavIndicatorSpring else SegmentNavIndicatorTrailSpring

    fun animateIndicator(
        newLeft: Float,
        newRight: Float,
        leftSpring: SpringSpec<Float> = edgeSpring(newLeft <= indicatorLeft.value),
        rightSpring: SpringSpec<Float> = edgeSpring(newLeft > indicatorLeft.value),
    ) {
        if (indicatorLeft.targetValue == newLeft && indicatorRight.targetValue == newRight) return
        scope.launch { indicatorLeft.animateTo(newLeft, leftSpring) }
        scope.launch { indicatorRight.animateTo(newRight, rightSpring) }
    }

    val dampedDragAnimation = remember(scope, items.size, density, isLtr, enabled, padding) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = currentIndex.toFloat(),
            valueRange = 0f..items.lastIndex.toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1f,
            // 普通样式：不接材质反馈；按压缩放由上面的 indicatorPressed 单独驱动（只缩指示器胶囊）
            pressFeedbackEnabled = false,
            canDrag = { true },
            onDragStarted = { position ->
                if (enabled) {
                    if (tabWidthPx > 0f) {
                        dragging = true
                        indicatorPressed = true
                        val logicalX = logicalContentX(position.x)
                        val pressedItem = (logicalX / tabWidthPx).toInt().coerceIn(0, items.lastIndex)
                        dragDownLogicalX = logicalX
                        dragPressedItem = pressedItem
                        dragPointerItem = pressedItem
                        dragLogicalDelta = 0f
                        // 照抄底栏 / MIUI X：按下先让指示器用双沿弹簧落到手指所在那段
                        val pressedLeft = pressedItem * tabWidthPx
                        animateIndicator(pressedLeft, pressedLeft + tabWidthPx)
                    }
                    updateValue(indexAt(position.x).toFloat())
                }
            },
            onDragStopped = {
                indicatorPressed = false
                dragging = false
                settleGeneration++
                if (enabled) {
                    val targetIndex = targetValue.roundToInt().coerceIn(0, items.lastIndex)
                    if (currentIndex != targetIndex) {
                        currentIndex = targetIndex
                        onSelectedUpdated(targetIndex)
                    }
                    updateValue(targetIndex.toFloat())
                }
            },
            onDragCancelled = {
                indicatorPressed = false
                dragging = false
                settleGeneration++
                updateValue(currentIndex.toFloat())
            },
            onDrag = { _, dragAmount ->
                if (enabled && tabWidthPx > 0f && dragAmount.x != 0f) {
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .coerceIn(0f, items.lastIndex.toFloat()),
                    )
                    // 照抄 MIUI X navigationDragTarget：
                    // 同一段内拖动：拖尾边按位移比例拉长（|delta|*4，上限 60px 原始像素），两边用跟手弹簧；
                    // 跨到相邻段：拖尾归零，前导边快、拖尾边慢，指示器行进中被拉长、停下收缩
                    val deltaLogical = dragAmount.x * if (isLtr) 1f else -1f
                    dragLogicalDelta += deltaLogical
                    val chipW = tabWidthPx
                    val minLeft = 0f
                    val maxRight = tabWidthPx * items.size
                    val chipLeft = (dragPressedItem * tabWidthPx + dragLogicalDelta)
                        .coerceIn(minLeft, (maxRight - chipW).coerceAtLeast(minLeft))
                    val pointerX = dragDownLogicalX + dragLogicalDelta
                    val nextItem = (pointerX / tabWidthPx).toInt().coerceIn(0, items.lastIndex)
                    val changedItem = nextItem != dragPointerItem
                    dragPointerItem = nextItem
                    val start = chipLeft
                    val end = start + chipW
                    val trail = if (changedItem) 0f else (abs(deltaLogical) * 4f).coerceAtMost(60f)
                    val newLeft = if (deltaLogical > 0f && end < maxRight) start - trail else start
                    val newRight = if (deltaLogical < 0f && start > minLeft) end + trail else end
                    val following = !changedItem
                    val movingRight = deltaLogical > 0f
                    val leftSpring = if (following) {
                        SegmentNavDragFollowSpring
                    } else {
                        edgeSpring(!movingRight)
                    }
                    val rightSpring = if (following) {
                        SegmentNavDragFollowSpring
                    } else {
                        edgeSpring(movingRight)
                    }
                    animateIndicator(newLeft, newRight, leftSpring, rightSpring)
                }
            },
        )
    }

    fun selectFromAccessibility(index: Int) {
        if (!enabled || index !in items.indices) return
        if (currentIndex != index) {
            currentIndex = index
            onSelectedUpdated(index)
        }
        dampedDragAnimation.animateToValue(index.toFloat())
    }

    LaunchedEffect(selectedIndex) {
        val target = selectedIndex.coerceIn(0, items.lastIndex)
        if (currentIndex != target) {
            currentIndex = target
            dampedDragAnimation.animateToValue(target.toFloat())
        }
    }

    // 选中项变化 / 松手吸附时，指示器左右边用双沿弹簧收回这一段
    LaunchedEffect(currentIndex, settleGeneration, tabWidthPx, items.size) {
        if (tabWidthPx <= 0f || dragging) return@LaunchedEffect
        val targetLeft = currentIndex.coerceIn(0, items.lastIndex) * tabWidthPx
        val targetRight = targetLeft + tabWidthPx
        if (indicatorRight.value <= indicatorLeft.value) {
            indicatorLeft.snapTo(targetLeft)
            indicatorRight.snapTo(targetRight)
        } else {
            animateIndicator(targetLeft, targetRight)
        }
    }

    Box(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            .onGloballyPositioned { coords ->
                totalWidthPx = coords.size.width.toFloat()
                val paddingPx = with(density) { padding.toPx() }
                tabWidthPx = ((totalWidthPx - 2f * paddingPx) / items.size).coerceAtLeast(0f)
            }
            .selectableGroup()
            .then(dampedDragAnimation.modifier)
            .drawWithCache {
                val paddingPx = padding.toPx()
                val radius = height.toPx() / 2f
                val trackPath = Path().apply {
                    addSquircleRect(size.width, size.height, radius, COUIRoundCorner.CapsuleWeight, squircleEnabled)
                }
                val indicatorPath = Path()
                val shadowOffset = PaddingShadowOffset.toPx()
                onDrawWithContent {
                    // 固定轨道：不随按压或拖动缩放、位移
                    drawPath(trackPath, colors.backgroundColor)

                    val availableWidth = (size.width - 2f * paddingPx).coerceAtLeast(0f)
                    val indicatorHeight = (size.height - 2f * paddingPx).coerceAtLeast(0f)
                    if (availableWidth > 0f && indicatorHeight > 0f) {
                        val left = indicatorLeft.value.coerceIn(0f, availableWidth)
                        val right = indicatorRight.value.coerceIn(left, availableWidth)
                        val capsuleWidth = right - left
                        if (capsuleWidth > 0f) {
                            val physX = if (isLtr) paddingPx + left else size.width - paddingPx - right
                            // 按压缩放只缩指示器（含阴影），文字不缩放
                            val s = indicatorScale
                            val scaledWidth = capsuleWidth * s
                            val scaledHeight = indicatorHeight * s
                            val scaledLeft = physX + (capsuleWidth - scaledWidth) / 2f
                            val scaledTop = paddingPx + (indicatorHeight - scaledHeight) / 2f
                            val rect = Rect(
                                left = scaledLeft,
                                top = scaledTop,
                                right = scaledLeft + scaledWidth,
                                bottom = scaledTop + scaledHeight,
                            )
                            val indicatorRadius = rect.height / 2f
                            indicatorPath.rewind()
                            indicatorPath.addSquircleRect(
                                rect = rect,
                                cornerRadius = indicatorRadius,
                                weight = COUIRoundCorner.CapsuleWeight,
                                squircleEnabled = squircleEnabled,
                            )
                            drawPlainIndicatorShadow(
                                rect = rect,
                                radius = indicatorRadius,
                                indicatorPath = indicatorPath,
                                bottom = size.height,
                                offset = shadowOffset,
                                shadowColor = colors.indicatorShadowColor,
                                shadowEndColor = colors.indicatorShadowEndColor,
                                isDark = isDark,
                            )
                            drawPath(indicatorPath, colors.indicatorColor)
                        }
                    }
                    drawContent()
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (fillWidth) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxHeight().wrapContentWidth(Alignment.Start)
                    },
                )
                .padding(horizontal = padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, label ->
                val textColor by animateColorAsState(
                    targetValue = if (index == currentIndex) colors.selectedTextColor else colors.unselectedTextColor,
                    animationSpec = tween(300, easing = MoveEase),
                    label = "plainSegmentTextColor",
                )
                Box(
                    modifier = Modifier
                        .then(
                            if (fillWidth) {
                                Modifier.weight(1f).fillMaxHeight()
                            } else {
                                Modifier.fillMaxHeight().defaultMinSize(minWidth = SegmentButtonDefaults.SegmentMinWidth)
                            },
                        )
                        .semantics {
                            role = Role.Tab
                            selected = index == currentIndex
                            if (!enabled) disabled()
                            onClick {
                                selectFromAccessibility(index)
                                true
                            }
                        }
                        .onKeyEvent { event ->
                            val confirm = event.key == Key.Enter ||
                                event.key == Key.NumPadEnter ||
                                event.key == Key.DirectionCenter
                            if (confirm && event.type == KeyEventType.KeyUp && enabled) {
                                selectFromAccessibility(index)
                            }
                            false
                        }
                        .focusable(enabled = enabled),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = SegmentButtonDefaults.SegmentPaddingHorizontal),
                        color = textColor,
                        style = textStyle,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val PaddingShadowOffset = 2.dp
private val MoveEase = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

// 指示器按压缩放弹簧（照抄纯色底栏 / MIUI X GlassNavigationIndicator）：按下 0.99/0.15s，松手 0.99/0.30s
private val SegmentIndicatorPressDownSpring = spring<Float>(dampingRatio = 0.99f, stiffness = 1754f)
private val SegmentIndicatorPressUpSpring = spring<Float>(dampingRatio = 0.99f, stiffness = 439f)

// 照抄 MIUI X folmeSpring：damping 阻尼比 + response 响应时间（秒），stiffness = (2π / response)²
private fun <T> segmentFolmeSpring(damping: Float, response: Float): SpringSpec<T> {
    val angularFrequency = (2.0 * PI / response).toFloat()
    return spring(dampingRatio = damping, stiffness = angularFrequency * angularFrequency)
}

// 指示器拖动双沿弹簧（照抄 MIUI X GlassMotion）：前导边 0.7/0.4s 快、拖尾边 0.75/0.5s 慢，
// 同段跟手 1.0/0.15s 临界阻尼 → 行进时拉长、停下时拖尾追上并轻微过冲收缩（水滴感）
private val SegmentNavIndicatorSpring = segmentFolmeSpring<Float>(damping = 0.7f, response = 0.4f)
private val SegmentNavIndicatorTrailSpring = segmentFolmeSpring<Float>(damping = 0.75f, response = 0.5f)
private val SegmentNavDragFollowSpring = segmentFolmeSpring<Float>(damping = 1f, response = 0.15f)

/** 与 COUI SegmentButton 相同的底部渐变指示器阴影，仅保留普通态所需部分。 */
private fun DrawScope.drawPlainIndicatorShadow(
    rect: Rect,
    radius: Float,
    indicatorPath: Path,
    bottom: Float,
    offset: Float,
    shadowColor: Color,
    shadowEndColor: Color,
    isDark: Boolean,
) {
    if (rect.width <= 0f || rect.height <= 0f) return
    val topLeft = Offset(rect.left, rect.top + offset)
    val shadowSize = Size(rect.width, bottom - topLeft.y)
    if (shadowSize.height <= 0f) return
    clipPath(indicatorPath, ClipOp.Difference) {
        if (isDark) {
            drawRoundRect(
                color = shadowColor,
                topLeft = topLeft,
                size = shadowSize,
                cornerRadius = CornerRadius(radius),
            )
        } else {
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(shadowColor, shadowEndColor),
                    center = rect.center,
                    radius = rect.width / 2f,
                    tileMode = TileMode.Clamp,
                ),
                topLeft = topLeft,
                size = shadowSize,
                cornerRadius = CornerRadius(radius),
            )
        }
    }
}
