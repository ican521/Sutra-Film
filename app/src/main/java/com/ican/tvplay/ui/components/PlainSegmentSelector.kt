package com.ican.tvplay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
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
import kotlin.math.roundToInt

/**
 * 普通胶囊分段选择器（无材质效果）。
 *
 * 外观沿用 COUI SegmentButton 的普通态：胶囊轨道、内缩指示器与 COUI 弹簧回弹；
 * 交互与悬浮底栏一致：外胶囊全程固定不动，只有指示器按 DampedDragAnimation 跟手连续移动，
 * 拖动可以停在任意中间位置，松手后自动吸附到最近一段。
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

    fun indexAt(positionX: Float): Int {
        if (tabWidthPx <= 0f) return currentIndex
        val paddingPx = with(density) { padding.toPx() }
        val logicalX = if (isLtr) positionX else totalWidthPx - positionX
        return ((logicalX - paddingPx) / tabWidthPx)
            .toInt()
            .coerceIn(0, items.lastIndex)
    }

    val dampedDragAnimation = remember(scope, items.size, density, isLtr, enabled, padding) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = currentIndex.toFloat(),
            valueRange = 0f..items.lastIndex.toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1f,
            // 普通样式：不需要按压缩放 / 材质反馈，外胶囊保持纹丝不动
            pressFeedbackEnabled = false,
            canDrag = { true },
            onDragStarted = { position ->
                if (enabled) updateValue(indexAt(position.x).toFloat())
            },
            onDragStopped = {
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
                updateValue(currentIndex.toFloat())
            },
            onDrag = { _, dragAmount ->
                if (enabled && tabWidthPx > 0f && dragAmount.x != 0f) {
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .coerceIn(0f, items.lastIndex.toFloat()),
                    )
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

                    val count = items.size
                    val availableWidth = (size.width - 2f * paddingPx).coerceAtLeast(0f)
                    val indicatorWidth = availableWidth / count
                    val indicatorHeight = (size.height - 2f * paddingPx).coerceAtLeast(0f)
                    if (indicatorWidth > 0f && indicatorHeight > 0f) {
                        val left = paddingPx + dampedDragAnimation.value * indicatorWidth
                        val rect = Rect(
                            left = left,
                            top = paddingPx,
                            right = left + indicatorWidth,
                            bottom = paddingPx + indicatorHeight,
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
