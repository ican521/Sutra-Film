// Adapted from compose-miuix-ui example (IosLiquidGlassNavigationBar) — Apache 2.0.
// 液态玻璃分支照搬 KernelSU manager（`ui/component/FloatingBottomBar.kt`）。

package com.ican.tvplay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.LocalContentColor
import com.ican.tvplay.ui.components.animation.DampedDragAnimation
import com.ican.tvplay.ui.components.animation.InteractiveHighlight
import com.ican.tvplay.ui.components.liquid.InnerShadow
import com.ican.tvplay.ui.components.liquid.innerShadow
import com.ican.tvplay.ui.components.liquid.lens
import com.ican.tvplay.ui.components.liquid.rememberCombinedBackdrop
import com.ican.tvplay.ui.components.liquid.vibrancy
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.Spacing
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource
import top.yukonga.miuix.kmp.blur.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** 液态玻璃开启时，指示器胶囊会把底下的 tab 内容放大一点再折射，和 KernelSU 一致。 */
val LocalFloatingBottomBarTabScale = staticCompositionLocalOf { { 1f } }

/** 纯色 / 毛玻璃底栏里，手指当前按压到的 tab 下标（液态玻璃态恒为 -1）。 */
private val LocalFloatingBottomBarPressedIndex = staticCompositionLocalOf<() -> Int> { { -1 } }

// 纯色 / 毛玻璃指示器：外观沿用底栏原有尺寸（56dp 高、整格宽、与内容一起居中），
// 只借用 MIUI X 0.9.5 GlassNavigationBar / GlassNavigationIndicator 的按压与拖动动效
private val MiuixIndicatorHeight = 56.dp
private val MiuixIndicatorOverhang = 0.dp
private const val MiuixIndicatorPressedContentAlpha = 0.6f

private fun <T> miuixSpring(damping: Float, response: Float): SpringSpec<T> {
    val angularFrequency = (2.0 * PI / response).toFloat()
    return spring(dampingRatio = damping, stiffness = angularFrequency * angularFrequency)
}

private fun miuixNavIndicatorSpring(): SpringSpec<Float> = miuixSpring(0.7f, 0.4f)

private fun miuixNavIndicatorTrailSpring(): SpringSpec<Float> = miuixSpring(0.75f, 0.5f)

private fun miuixNavDragFollowSpring(): SpringSpec<Float> = miuixSpring(1f, 0.15f)

private fun miuixEdgeSpring(leading: Boolean): SpringSpec<Float> =
    if (leading) miuixNavIndicatorSpring() else miuixNavIndicatorTrailSpring()

private data class MiuixNavigationDragTarget(
    val left: Float,
    val right: Float,
    val following: Boolean,
    val movingRight: Boolean,
) {
    val leftSpring: SpringSpec<Float>
        get() = if (following) miuixNavDragFollowSpring() else miuixEdgeSpring(!movingRight)
    val rightSpring: SpringSpec<Float>
        get() = if (following) miuixNavDragFollowSpring() else miuixEdgeSpring(movingRight)
}

private fun miuixNavigationDragTarget(
    left: Float,
    width: Float,
    minLeft: Float,
    maxRight: Float,
    delta: Float,
    changedItem: Boolean,
): MiuixNavigationDragTarget {
    val start = left.coerceIn(minLeft, (maxRight - width).coerceAtLeast(minLeft))
    val end = start + width
    val trail = if (changedItem) 0f else (abs(delta) * 4f).coerceAtMost(60f)
    return MiuixNavigationDragTarget(
        left = if (delta > 0f && end < maxRight) start - trail else start,
        right = if (delta < 0f && start > minLeft) end + trail else end,
        following = !changedItem,
        movingRight = delta > 0f,
    )
}

private fun miuixNavigationIndicatorBounds(
    left: Float,
    right: Float,
    containerWidth: Float,
    inset: Float,
    endInset: Float = inset,
): Offset {
    val min = inset.coerceIn(0f, containerWidth.coerceAtLeast(0f) / 2f)
    val max = (containerWidth - endInset.coerceAtLeast(0f)).coerceAtLeast(min)
    val start = left.coerceIn(min, max)
    return Offset(start, right.coerceIn(start, max))
}

// 玻璃边缘的高光：一圈白色 BloomStroke，主光源在上方偏左，副光源在下方
private val iosIndicatorSpecular: Highlight = Highlight(
    width = 1.dp,
    alpha = 1f,
    style = BloomStroke(
        color = Color.White.copy(alpha = 0.12f),
        innerBlurRadius = 2.0.dp,
        primaryLight = LightSource(
            position = LightPosition(0.5f, -0.3f, -0.05f),
            color = Color.White,
            intensity = 1f,
        ),
        secondaryLight = LightSource(
            position = LightPosition(0.5f, 0.8f, -0.5f),
            color = Color.White,
            intensity = 0.4f,
        ),
        dualPeak = true,
    ),
)

// 照搬 KernelSU：主光源跟随重力（量化到 3°，避免细碎抖动），
// 让玻璃边的高光随设备倾斜方向转，静止平放时落在正上方
private const val LIGHT_REF_X = 0.5f
private const val LIGHT_REF_Y = 0.7f
private const val GRAVITY_DIR_THRESHOLD_SQ = 0.01f
private const val GRAVITY_ANGLE_STEP_RAD = (3.0 * PI / 180.0).toFloat()

@Composable
private fun rememberQuantizedGravityAngle(): State<Float> {
    val tiltState = rememberDeviceTilt()
    return remember(tiltState) {
        derivedStateOf {
            val tilt = tiltState.value
            val magnitudeSquared = tilt.gravityX * tilt.gravityX + tilt.gravityY * tilt.gravityY
            if (magnitudeSquared > GRAVITY_DIR_THRESHOLD_SQ) {
                (atan2(tilt.gravityY, tilt.gravityX) / GRAVITY_ANGLE_STEP_RAD).roundToInt() *
                    GRAVITY_ANGLE_STEP_RAD
            } else {
                (-PI / 2).toFloat()
            }
        }
    }
}

@Composable
private fun rememberGravityRotatedHighlight(
    base: Highlight,
    extraDegrees: Float = 0f,
): State<Highlight> {
    val baseStyle = base.style as BloomStroke
    val angle = rememberQuantizedGravityAngle()
    return remember(angle, base, extraDegrees) {
        derivedStateOf {
            val basePrimary = baseStyle.primaryLight
            val rad = angle.value + (extraDegrees * PI / 180.0).toFloat()
            base.copy(
                style = baseStyle.copy(
                    primaryLight = basePrimary.copy(
                        position = LightPosition(
                            x = LIGHT_REF_X + cos(rad),
                            y = LIGHT_REF_Y + sin(rad),
                            z = basePrimary.position.z,
                        ),
                    ),
                ),
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun RowScope.FloatingBottomBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    normalStyle: Boolean = false,
    tabIndex: Int = -1,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalFloatingBottomBarTabScale.current
    val pressedIndexProvider = LocalFloatingBottomBarPressedIndex.current
    val isPressed by remember(tabIndex, pressedIndexProvider) {
        derivedStateOf { tabIndex >= 0 && pressedIndexProvider() == tabIndex }
    }
    val pressAlphaState = animateFloatAsState(
        targetValue = if (isPressed) MiuixIndicatorPressedContentAlpha else 1f,
        animationSpec = tween(
            durationMillis = 150,
            easing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f),
        ),
        label = "floatingBottomBarPressAlpha",
    )
    // 静止时缩放恒为 1f、透明度恒为 1f：不挂 graphicsLayer，避免每个 tab 常驻一个 RenderNode 图层每帧参与绘制
    val needsLayer by remember(scale, pressAlphaState) {
        derivedStateOf { scale() != 1f || pressAlphaState.value != 1f }
    }
    val inheritedContentColor = LocalContentColor.current
    val itemContentColor = if (normalStyle) {
        if (selected) {
            MiuixTheme.colorScheme.primary
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        }
    } else {
        inheritedContentColor
    }
    CompositionLocalProvider(LocalContentColor provides itemContentColor) {
        Column(
            modifier
                .semantics(mergeDescendants = true) {
                    this.selected = selected
                    role = Role.Tab
                    onClick {
                        onClick()
                        true
                    }
                }
                .onKeyEvent { event ->
                    val activationKey = event.key == Key.Enter ||
                            event.key == Key.NumPadEnter || event.key == Key.Spacebar
                    if (activationKey) {
                        if (event.type == KeyEventType.KeyUp) onClick()
                        true
                    } else false
                }
                .focusable()
                .fillMaxHeight()
                .weight(1f)
                .then(
                    if (needsLayer) {
                        Modifier.graphicsLayer {
                            val s = scale()
                            scaleX = s
                            scaleY = s
                            alpha = pressAlphaState.value
                        }
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

/** 普通样式底栏：铺满全宽直角矩形、无悬浮胶囊/指示器/滑动高亮，选中态只换主题色。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NormalBottomBar(
    modifier: Modifier = Modifier,
    selectedIndex: Int,
    onSelected: (index: Int) -> Unit,
    tabsCount: Int,
    backdrop: Backdrop?,
    blurEnabled: Boolean,
    bottomInset: Dp,
    content: @Composable RowScope.((Int) -> Unit) -> Unit,
) {
    val opaqueContainerColor = MiuixTheme.colorScheme.surfaceContainer
    val frostedBlend = remember(opaqueContainerColor) {
        listOf(BlendColorEntry(opaqueContainerColor.copy(alpha = 0.6f)))
    }
    val frosted = blurEnabled && backdrop != null
    val onSelectedUpdated by rememberUpdatedState(onSelected)
    val barHeight = Spacing.bottomBarHeight - Spacing.bottomBarInnerPadding * 2

    fun activateTab(index: Int) {
        if (index !in 0 until tabsCount) return
        if (index != selectedIndex) onSelectedUpdated(index)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (frosted) {
                    Modifier.textureBlur(
                        backdrop = backdrop!!,
                        shape = RectangleShape,
                        blurRadius = 25f,
                        colors = BlurDefaults.blurColors(blendColors = frostedBlend),
                        highlight = null,
                    )
                } else {
                    Modifier.background(opaqueContainerColor, RectangleShape)
                },
            )
            .padding(bottom = bottomInset),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .selectableGroup()
                .pointerInput(tabsCount, selectedIndex) {
                    detectTapGestures { offset ->
                        if (tabsCount <= 0 || size.width <= 0) return@detectTapGestures
                        val index = (offset.x / size.width * tabsCount)
                            .toInt()
                            .coerceIn(0, tabsCount - 1)
                        activateTab(index)
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MiuixTheme.colorScheme.onSurfaceVariantSummary,
            ) {
                content(::activateTab)
            }
        }
        // 顶部细分割线：普通安卓底栏的常见边界，直角贴合、不带圆角
        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MiuixTheme.colorScheme.dividerLine),
        )
    }
}

/**
 * 悬浮胶囊底栏。
 *
 * @param backdrop 底栏后面的内容层（`LayerBackdrop`）。只有 [blurEnabled] 为 true 且不为 null 时才会
 *   走液态玻璃的 backdrop 采样；否则走原来的不透明胶囊 + 主题色指示器，视觉与本开关加入前完全一致。
 * @param blurEnabled 「模糊」开关：胶囊半透明 + 背景毛玻璃 + 边缘折射。
 * @param glassEnabled 「液态玻璃」开关：在模糊之上再叠折射 / 色散 / 高光，指示器变成玻璃胶囊。
 *   blurEnabled 为 false 时本开关无效（玻璃离不开 backdrop 模糊）。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FloatingBottomBar(
    modifier: Modifier = Modifier,
    selectedIndex: Int,
    onSelected: (index: Int) -> Unit,
    tabsCount: Int,
    backdrop: Backdrop? = null,
    blurEnabled: Boolean = false,
    glassEnabled: Boolean = false,
    normalStyle: Boolean = false,
    bottomInset: Dp = 0.dp,
    content: @Composable RowScope.((Int) -> Unit) -> Unit
) {
    if (normalStyle) {
        NormalBottomBar(
            modifier = modifier,
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            tabsCount = tabsCount,
            backdrop = backdrop,
            blurEnabled = blurEnabled,
            bottomInset = bottomInset,
            content = content,
        )
        return
    }
    // 用 App 内主题模式的实际深浅色状态，而非系统深浅色（App 内可独立切换浅色/深色）
    val isInDark = LocalDarkTheme.current
    val pillShape = remember { CircleShape }
    val accentColor = MiuixTheme.colorScheme.primary
    // 浅色模式：未选中图标文字用纯黑（对齐 KernelSU 浅色模式）
    val tabContentColor = if (!isInDark) Color.Black else MiuixTheme.colorScheme.onSurface
    // 胶囊本体底色：与 KernelSU 一致，取主题 surfaceContainer
    // （本项目 surfaceContainer 深色 #242424 / 浅色 #FFFFFF，与关掉模糊时的胶囊一致）
    val opaqueContainerColor = MiuixTheme.colorScheme.surfaceContainer
    // 纯色 / 毛玻璃指示器：沿用原有主题色 15% 静息观感，按压时略微加深
    val plainIndicatorColor = accentColor.copy(alpha = 0.15f)
    val pressedIndicatorColor = accentColor.copy(alpha = if (isInDark) 0.30f else 0.26f)

    // 两个开关互相独立：
    // - 液态玻璃：只管底栏。开且拿到 backdrop → 底栏走玻璃（KernelSU 那套 vibrancy+blur+lens），
    //   此时优先于毛玻璃，不再按「只模糊」那套半透明处理；
    // - 模糊：管顶栏 + 底栏。玻璃没开时底栏就是一块毛玻璃。
    val glassActive = glassEnabled && backdrop != null
    val frosted = !glassActive && blurEnabled && backdrop != null

    // 胶囊底色：
    // - 玻璃态取 KernelSU 原值 surfaceContainer 40%（玻璃本身有折射和高光撑着视觉厚度）；
    // - 纯毛玻璃态不再自己铺一块半透明色，颜色交给 textureBlur 的 blendColors（见下），
    //   与 MIUI X 悬浮胶囊同一套管线；
    // - 两个开关都关：实心 surfaceContainer。
    val containerColor = if (glassActive) opaqueContainerColor.copy(alpha = 0.4f) else opaqueContainerColor

    // 毛玻璃态严格照 MIUI X 的悬浮导航栏（example/AppContent.kt 的 FloatingNavigationBar 分支）：
    // textureBlur(25dp) + surfaceContainer @0.6 叠色 + GlassStrokeMiddle 描边高光（浅/深各一套）。
    // 0.6 比旧实现的 0.85 透得多，这是 MIUI X 原值，观感是「强糊 + 薄底 + 一圈玻璃高光」。
    val frostedBlend = remember(opaqueContainerColor) {
        listOf(BlendColorEntry(opaqueContainerColor.copy(alpha = 0.6f)))
    }
    val frostedHighlight = if (isInDark) Highlight.GlassStrokeMiddleDark else Highlight.GlassStrokeMiddleLight

    val tabsBackdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()
    val contentPaddingPx = with(density) { Spacing.bottomBarInnerPadding.toPx() }
    val indicatorOverhangPx = with(density) { MiuixIndicatorOverhang.toPx() }
    val indicatorEdgeInsetPx = contentPaddingPx
    val indicatorHeightPx = with(density) { MiuixIndicatorHeight.toPx() }
    val indicatorPressScale = remember(indicatorHeightPx, density) {
        val insetPx = with(density) { 10.dp.toPx() }
        maxOf((indicatorHeightPx - insetPx) / indicatorHeightPx.coerceAtLeast(1f), 0.9f)
    }

    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        derivedStateOf {
            if (totalWidthPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }
    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    val onSelectedUpdated by rememberUpdatedState(onSelected)

    // 纯色 / 毛玻璃态的指示器状态与动画（照搬 MIUI X 0.9.5 GlassNavigationBar / GlassNavigationIndicator）
    val indicatorLeft = remember { Animatable(0f) }
    val indicatorRight = remember { Animatable(0f) }
    val pressedIndexState = remember { mutableIntStateOf(-1) }
    val indicatorDragging = remember { mutableStateOf(false) }
    var settleGeneration by remember { mutableIntStateOf(0) }
    val indicatorPressed by remember { derivedStateOf { pressedIndexState.intValue >= 0 } }
    val indicatorPressDownSpec = remember { miuixSpring<Float>(0.99f, 0.15f) }
    val indicatorPressUpSpec = remember { miuixSpring<Float>(0.99f, 0.30f) }
    val indicatorPressEnterSpec = remember { miuixSpring<Color>(1f, 0.2f) }
    val indicatorPressExitSpec = remember { miuixSpring<Color>(0.95f, 0.35f) }
    val indicatorScaleState = animateFloatAsState(
        targetValue = if (indicatorPressed) indicatorPressScale else 1f,
        animationSpec = if (indicatorPressed) indicatorPressDownSpec else indicatorPressUpSpec,
        label = "floatingBottomBarIndicatorScale",
    )
    val indicatorFillState = animateColorAsState(
        targetValue = if (indicatorPressed) pressedIndicatorColor else plainIndicatorColor,
        animationSpec = if (indicatorPressed) indicatorPressEnterSpec else indicatorPressExitSpec,
        label = "floatingBottomBarIndicatorFill",
    )

    fun animateIndicator(
        newLeft: Float,
        newRight: Float,
        leftSpring: SpringSpec<Float> = if (newLeft <= indicatorLeft.value) {
            miuixNavIndicatorSpring()
        } else {
            miuixNavIndicatorTrailSpring()
        },
        rightSpring: SpringSpec<Float> = if (newLeft > indicatorLeft.value) {
            miuixNavIndicatorSpring()
        } else {
            miuixNavIndicatorTrailSpring()
        },
    ) {
        if (indicatorLeft.targetValue == newLeft && indicatorRight.targetValue == newRight) return
        animationScope.launch { indicatorLeft.animateTo(newLeft, leftSpring) }
        animationScope.launch { indicatorRight.animateTo(newRight, rightSpring) }
    }

    fun indexAt(positionX: Float): Int {
        if (tabWidthPx == 0f) return currentIndex
        val horizontalPaddingPx = with(density) { 4.dp.toPx() }
        val logicalX = if (isLtr) positionX else totalWidthPx - positionX
        return ((logicalX - horizontalPaddingPx) / tabWidthPx)
            .toInt()
            .coerceIn(0, tabsCount - 1)
    }

    val dampedDragAnimation = remember(animationScope, tabsCount, density, isLtr, glassActive) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex.toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            // 按压缩放只在液态玻璃开启时启用（玻璃的折射/高光/内阴影都乘 pressProgress，
            // 关掉 press 反馈这些值永远是 0，玻璃就成了一个死块）。关闭玻璃时保持原样、不缩放
            pressFeedbackEnabled = glassActive,
            canDrag = { offset ->
                offset.x in 0f..totalWidthPx
            },
            onDragStarted = { position ->
                updateValue(indexAt(position.x).toFloat())
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                if (currentIndex != targetIndex) {
                    currentIndex = targetIndex
                    onSelectedUpdated(targetIndex)
                }
                updateValue(targetIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDragCancelled = {
                updateValue(currentIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                if (tabWidthPx > 0f && dragAmount.x != 0f) {
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .coerceIn(0f, (tabsCount - 1).toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            }
        )
    }

    LaunchedEffect(selectedIndex) {
        if (currentIndex != selectedIndex) {
            currentIndex = selectedIndex
            if (glassActive) dampedDragAnimation.animateToValue(selectedIndex.toFloat())
        }
    }

    fun activateTab(index: Int) {
        if (index !in 0 until tabsCount) return
        if (currentIndex != index) {
            currentIndex = index
            onSelectedUpdated(index)
        }
        if (glassActive) {
            dampedDragAnimation.animateToValue(index.toFloat())
        } else {
            settleGeneration++
        }
    }

    // 纯色 / 毛玻璃：松手或外部切页后，指示器从当前位置与速度吸附到目标 tab
    LaunchedEffect(
        glassActive,
        currentIndex,
        settleGeneration,
        tabsCount,
        totalWidthPx,
        contentPaddingPx,
        indicatorOverhangPx,
    ) {
        if (glassActive) return@LaunchedEffect
        if (totalWidthPx <= contentPaddingPx * 2f || tabsCount <= 0) return@LaunchedEffect
        if (indicatorDragging.value) return@LaunchedEffect
        val slotWidth = ((totalWidthPx - contentPaddingPx * 2f) / tabsCount).coerceAtLeast(0f)
        val targetLeft = contentPaddingPx - indicatorOverhangPx + currentIndex * slotWidth
        val targetRight = contentPaddingPx + indicatorOverhangPx + (currentIndex + 1) * slotWidth
        if (indicatorRight.value <= indicatorLeft.value) {
            indicatorLeft.snapTo(targetLeft)
            indicatorRight.snapTo(targetRight)
        } else {
            animateIndicator(targetLeft, targetRight)
        }
    }

    // 纯色 / 毛玻璃：照搬 MIUI X 0.9.5 GlassNavigationBar 的指针逻辑
    val nonGlassDragModifier = if (glassActive) {
        Modifier
    } else {
        Modifier.pointerInput(
            tabsCount,
            density,
            isLtr,
            contentPaddingPx,
            indicatorOverhangPx,
        ) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width = size.width.toFloat()
                if (width <= contentPaddingPx * 2f) return@awaitEachGesture
                val slotWidth = (width - contentPaddingPx * 2f) / tabsCount
                fun logicalX(x: Float): Float = if (isLtr) x else width - x
                fun indexAt(x: Float): Int = ((x - contentPaddingPx) / slotWidth)
                    .toInt()
                    .coerceIn(0, tabsCount - 1)
                val minLeft = contentPaddingPx - indicatorOverhangPx
                val downX = logicalX(down.position.x)
                var selectionX = downX
                var current = indexAt(downX)
                pressedIndexState.intValue = current
                indicatorDragging.value = true
                val pressedLeft = minLeft + current * slotWidth
                animateIndicator(pressedLeft, pressedLeft + slotWidth + indicatorOverhangPx * 2f)
                var grabOffset = Float.NaN
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        if (!change.pressed) {
                            if (change.changedToUp()) {
                                val releaseDelta = change.position.x - change.previousPosition.x
                                selectionX += if (isLtr) releaseDelta else -releaseDelta
                                val targetIndex = indexAt(selectionX)
                                if (currentIndex != targetIndex) {
                                    currentIndex = targetIndex
                                    onSelectedUpdated(targetIndex)
                                }
                                change.consume()
                            }
                            break
                        }
                        // 布局在手势中途仍可能被外部尺寸变化拉动
                        val travelStart = contentPaddingPx - contentPaddingPx
                        val chipWidth = slotWidth + indicatorOverhangPx * 2f
                        val maxLeft = (width - chipWidth).coerceAtLeast(travelStart)
                        val x = logicalX(change.position.x)
                        val pointerDelta = change.position.x - change.previousPosition.x
                        val delta = if (isLtr) pointerDelta else -pointerDelta
                        selectionX += delta
                        if (grabOffset.isNaN()) {
                            if (abs(selectionX - downX) < viewConfiguration.touchSlop) {
                                pressedIndexState.intValue = indexAt(selectionX)
                                continue
                            }
                            // 记住按下时的抓取点，避免指示器瞬移到手指中心
                            grabOffset = downX - pressedLeft
                        }
                        val chipLeft = (x - grabOffset).coerceIn(travelStart, maxLeft)
                        val next = indexAt(selectionX)
                        val target = miuixNavigationDragTarget(
                            left = chipLeft,
                            width = chipWidth,
                            minLeft = travelStart,
                            maxRight = width,
                            delta = delta,
                            changedItem = next != current,
                        )
                        animateIndicator(target.left, target.right, target.leftSpring, target.rightSpring)
                        current = next
                        pressedIndexState.intValue = next
                        change.consume()
                        if (pointerDelta != 0f) {
                            animationScope.launch {
                                offsetAnimation.snapTo(offsetAnimation.value + pointerDelta)
                            }
                        }
                    }
                } finally {
                    pressedIndexState.intValue = -1
                    indicatorDragging.value = false
                    settleGeneration++
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                }
            }
        }
    }

    // 交互高光：手指按住时一团柔光跟着指针走（照搬 KernelSU，只在玻璃态挂）。
    // 构造时会创建 RuntimeShader（AGSL，Android 13 / API 33 起才有这个类）：
    // 低版本必须在这里就门禁掉，否则首帧构造直接 NoClassDefFoundError 闪退（反馈过的低版本启动闪退）
    val interactiveHighlight = remember(animationScope, tabWidthPx, dampedDragAnimation) {
        if (!isRuntimeShaderSupported()) {
            null
        } else {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) {
                            (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                        } else {
                            size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                        },
                        size.height / 2f,
                    )
                },
            )
        }
    }

    // 高光光源跟随重力：胶囊 -45°、指示器 +90°（与 KernelSU 完全一致）
    val baseHighlight = rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = -45f)
    val pillHighlight = rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = 90f)
    // 照搬 KernelSU：底栏玻璃层 + 指示器要采的 tab 副本层，两块叠一起给指示器采样
    val combinedBackdrop: Backdrop = if (backdrop != null) {
        rememberCombinedBackdrop(backdrop, tabsBackdrop)
    } else {
        tabsBackdrop
    }

    val pressedIndexProvider: () -> Int = remember(glassActive, pressedIndexState) {
        { if (glassActive) -1 else pressedIndexState.intValue }
    }
    CompositionLocalProvider(LocalFloatingBottomBarPressedIndex provides pressedIndexProvider) {
    Box(
        modifier = modifier.width(IntrinsicSize.Min),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            Modifier
                .onGloballyPositioned { coords ->
                    totalWidthPx = coords.size.width.toFloat()
                    val contentWidthPx = totalWidthPx - with(density) { 8.dp.toPx() }
                    tabWidthPx = (contentWidthPx / tabsCount).coerceAtLeast(0f)
                }
                .selectableGroup()
                // 照搬 KernelSU：平移层常驻（只在两端回弹时有非零位移）
                .graphicsLayer { translationX = panelOffset }
                // 阴影照搬 KernelSU：dropShadow 一圈对称模糊（radius 10dp，黑，浅色 0.1 / 深色 0.2）
                .dropShadow(
                    shape = pillShape,
                    shadow = Shadow(
                        radius = 10.dp,
                        color = Color.Black,
                        alpha = if (isInDark) 0.2f else 0.1f,
                    ),
                )
                .then(
                    when {
                        // 液态玻璃：KernelSU 那套 vibrancy + blur + lens + 跟手高光，参数不动
                        glassActive -> Modifier.drawBackdrop(
                            backdrop = backdrop!!,
                            shape = { pillShape },
                            effects = {
                                // 采样扩边 12dp：4dp 模糊只需要 ≥4dp 外扩就不出边缘拉丝
                                padding = maxOf(padding, 12.dp.toPx())
                                vibrancy()
                                // 糊度 4dp（对齐 KernelSU 原值，原 8dp 更糊但采样量更大）
                                blur(4.dp.toPx(), 4.dp.toPx())
                                lens(
                                    refractionHeight = 24.dp.toPx(),
                                    refractionAmount = 24.dp.toPx(),
                                )
                            },
                            highlight = { baseHighlight.value.copy(alpha = 0.75f) },
                            // 按住胶囊时整条微放大（照搬 KernelSU：+16dp 宽度占比，约 1.5%）
                            layerBlock = {
                                val width = size.width.coerceAtLeast(1f)
                                val s = lerp(
                                    1f,
                                    1f + 16.dp.toPx() / width,
                                    dampedDragAnimation.pressProgress,
                                )
                                scaleX = s
                                scaleY = s
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        // 毛玻璃（只开「模糊」）：MIUI X 悬浮胶囊参数，无折射、无跟手效果
                        frosted -> Modifier.textureBlur(
                            backdrop = backdrop!!,
                            shape = pillShape,
                            blurRadius = 25f,
                            colors = BlurDefaults.blurColors(blendColors = frostedBlend),
                            highlight = frostedHighlight,
                        )
                        else -> Modifier.background(containerColor, pillShape)
                    },
                )
                .then(
                    if (glassActive) {
                        // 跟手高光也算液态玻璃的一部分，只开模糊时不挂
                        interactiveHighlight?.let { it.modifier.then(it.gestureModifier) } ?: Modifier
                    } else {
                        Modifier
                    },
                )
                .then(if (glassActive) dampedDragAnimation.modifier else nonGlassDragModifier)
                .height(Spacing.bottomBarHeight)
                .padding(Spacing.bottomBarInnerPadding)
                // 非玻璃态：底层内容按「指示器胶囊以外」的区域裁切，与上层主题色副本（裁到胶囊内）互补，
                // 两块互不重叠，既不会叠色黑边，分界线也跟随胶囊曲边，不会出现竖直直切。
                // 玻璃态不需要这层裁切：指示器是独立的玻璃胶囊，靠 backdrop 叠上来。
                .then(
                    if (glassActive) {
                        Modifier
                    } else {
                        Modifier.drawWithContent {
                            if (tabWidthPx <= 0f) {
                                this@drawWithContent.drawContent()
                            } else {
                                val containerWidth = size.width + contentPaddingPx * 2f
                                val bounds = miuixNavigationIndicatorBounds(
                                    indicatorLeft.value,
                                    indicatorRight.value,
                                    containerWidth,
                                    indicatorEdgeInsetPx,
                                    indicatorEdgeInsetPx,
                                )
                                val indicatorWidth = (bounds.y - bounds.x).coerceAtLeast(0f)
                                if (indicatorWidth <= 0f) {
                                    this@drawWithContent.drawContent()
                                } else {
                                    val physicalLeft = if (isLtr) bounds.x else containerWidth - bounds.y
                                    val pill = Path().apply {
                                        addOutline(
                                            pillShape.createOutline(
                                                Size(indicatorWidth, indicatorHeightPx),
                                                layoutDirection,
                                                this@drawWithContent,
                                            )
                                        )
                                        translate(
                                            Offset(
                                                physicalLeft - contentPaddingPx,
                                                (size.height - indicatorHeightPx) / 2f,
                                            )
                                        )
                                    }
                                    clipPath(pill, ClipOp.Difference) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            }
                        }
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides tabContentColor) {
                content(::activateTab)
            }
        }

        // 玻璃态：把同一份 tab 内容再画一份到独立图层（不可见），供指示器胶囊采样。
        // 照搬 KernelSU：这份副本自己也要走一遍 backdrop（vibrancy + blur + lens），
        // 指示器采样到的才是「已经过玻璃」的图标，而不是原始图标
        if (glassActive) {
            CompositionLocalProvider(
                LocalFloatingBottomBarTabScale provides {
                    lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
                },
                LocalContentColor provides accentColor,
            ) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop!!,
                            shape = { pillShape },
                            effects = {
                                vibrancy()
                                // 与主 backdrop 同步：4dp，两张图不一致会看出错位
                                blur(4.dp.toPx(), 4.dp.toPx())
                                lens(
                                    refractionHeight = 24.dp.toPx(),
                                    refractionAmount = 24.dp.toPx(),
                                )
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .then(interactiveHighlight?.modifier ?: Modifier)
                        // 照搬 KernelSU：56dp 高 + 只有横向 4dp 内衬。
                        // 之前写成 height(64dp)+四周 4dp 内衬，内容高度同样是 56dp、看着没差，
                        // 但登记给 tabsBackdrop 的图层是 64dp 高：指示器（56dp）采样它时纵向 UV 差 ~14%，
                        // 长按折射边缘会错位、看着「不贴」。
                        .height(56.dp)
                        .padding(horizontal = Spacing.bottomBarInnerPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    content = { content(::activateTab) }
                )
            }
        }

        if (tabWidthPx > 0f) {
            val tabWidthDp = with(density) { tabWidthPx.toDp() }
            if (glassActive) {
                Box(
                    Modifier
                        .padding(horizontal = Spacing.bottomBarInnerPadding)
                        .graphicsLayer {
                            val progressOffset = dampedDragAnimation.value * tabWidthPx
                            translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                        }
                        .drawBackdrop(
                            // 照搬 KernelSU：采「底栏玻璃层 + tab 副本层」的合成图，
                            // 选中那格的图标是从副本里采样出来的
                            backdrop = combinedBackdrop,
                            shape = { pillShape },
                            effects = {
                                // 关键：液态参数全部乘 pressProgress（照搬 KernelSU）。
                                // 静止时 progress = 0 → lens 直接返回、什么都不做，指示器只是一层平涂；
                                // 按住 / 拖动时才浮出折射与色散，松手再化回平涂
                                val progress = dampedDragAnimation.pressProgress
                                lens(
                                    refractionHeight = 10.dp.toPx() * progress,
                                    refractionAmount = 14.dp.toPx() * progress,
                                    depthEffect = true,
                                    chromaticAberration = 0.5f,
                                )
                            },
                            highlight = {
                                // 静止时 alpha 恒为 0：直接返回 null，省掉一遍 BloomStroke AGSL
                                val progress = dampedDragAnimation.pressProgress
                                if (progress > 0.001f) pillHighlight.value.copy(alpha = progress) else null
                            },
                            // 指示器跟随按压缩放，并按拖动速度做一点挤压
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val velocity = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                // 静止：浅色黑 10% / 深色白 10% 的平涂；按住时淡出，换成一点压暗
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(
                                    color = if (!isInDark) {
                                        Color.Black.copy(alpha = 0.1f)
                                    } else {
                                        Color.White.copy(alpha = 0.1f)
                                    },
                                    alpha = 1f - progress,
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            },
                        )
                        .innerShadow(shape = pillShape) {
                            // 静止时 radius / alpha 都是 0，看不见却仍要录一层离屏图层：直接不给
                            val progress = dampedDragAnimation.pressProgress
                            if (progress > 0.001f) {
                                InnerShadow(
                                    radius = 8.dp * progress,
                                    color = Color.Black.copy(alpha = 0.15f),
                                    alpha = progress,
                                )
                            } else {
                                null
                            }
                        }
                        // 照搬 KernelSU：不裁切，图标由 combinedBackdrop 采样得到
                        .height(56.dp)
                        .width(tabWidthDp),
                )
            } else {
                // 纯色 / 毛玻璃指示器：外观沿用原底栏尺寸，仅按压 / 拖动动效对齐 MIUI X 0.9.5
                Box(
                    Modifier
                        .matchParentSize()
                        .layout { measurable, constraints ->
                            // 外层 Box 用 IntrinsicSize.Min 定宽，intrinsic 测量阶段 constraints 无界：
                            // 指示器覆盖层不参与固有尺寸，直接返回 0，避免把 Infinity 当尺寸抛异常
                            if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
                                return@layout layout(0, 0) {}
                            }
                            val containerWidth = constraints.maxWidth.toFloat()
                            val bounds = miuixNavigationIndicatorBounds(
                                indicatorLeft.value,
                                indicatorRight.value,
                                containerWidth,
                                indicatorEdgeInsetPx,
                                indicatorEdgeInsetPx,
                            )
                            val start = bounds.x.roundToInt()
                            val indicatorWidthPx = (bounds.y.roundToInt() - start).coerceAtLeast(0)
                            val placeable = measurable.measure(
                                Constraints.fixed(indicatorWidthPx, indicatorHeightPx.roundToInt()),
                            )
                            val physicalStart = if (isLtr) bounds.x else containerWidth - bounds.y
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val top = ((constraints.maxHeight - placeable.height) / 2f).roundToInt()
                                placeable.place((physicalStart + panelOffset).roundToInt(), top)
                            }
                        }
                ) {
                    // 背景胶囊单独做按压缩放；图标 / 文字副本不跟着缩放
                    Box(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val scale = indicatorScaleState.value
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(pillShape)
                            .drawBehind { drawRect(indicatorFillState.value) },
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(pillShape),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides accentColor) {
                            Row(
                                Modifier
                                    .clearAndSetSemantics {}
                                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                    .requiredWidth(
                                        with(density) {
                                            (totalWidthPx - contentPaddingPx * 2f).toDp()
                                        }
                                    )
                                    .height(MiuixIndicatorHeight)
                                    .graphicsLayer {
                                        val containerWidth = totalWidthPx
                                        val bounds = miuixNavigationIndicatorBounds(
                                            indicatorLeft.value,
                                            indicatorRight.value,
                                            containerWidth,
                                            indicatorEdgeInsetPx,
                                            indicatorEdgeInsetPx,
                                        )
                                        val physicalStart = if (isLtr) bounds.x else containerWidth - bounds.y
                                        translationX = contentPaddingPx - physicalStart
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                content = { content(::activateTab) },
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
