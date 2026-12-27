package com.ican.tvplay.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.LocalDarkTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * 全局统一黑色 elevation 阴影（单点收口）：卡片/胶囊/圆钮/底栏共用同一实现。
 * 固定纯黑、与主题色脱钩（更换主题色板时阴影不跟随变化）；深色模式不画（纯黑背景上不可见）。
 */
@Composable
fun Modifier.blackElevationShadow(elevation: Dp, shape: Shape): Modifier =
    if (LocalDarkTheme.current) {
        this
    } else {
        this.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black,
            spotColor = Color.Black,
            clip = false,
        )
    }

/**
 * 全局统一的卡片交互效果（手机触屏 + TV 遥控器同一套）：
 *
 * 1. 遥控器/键盘聚焦：弹簧放大 + 主题色发光描边；
 * 2. 触摸按压：COUI 动态按压缩放（按控件实际面积/宽高比算目标，按下临界阻尼、
 *    松手弹性回弹）；按 COUI 规则有缩放反馈时不再叠加按压蒙层。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tvCardEffect(
    onClick: () -> Unit,
    shape: Shape,
    focusedScale: Float = 1.03f,
    glow: Boolean = true,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    /** 冻结缩放：为 true 时定格在当前缩放值（不归 1、不产生跳变），供下拉弹窗等依赖实时窗口坐标锚点的场景，避免缩放期间锚点漂移 */
    freezeScale: Boolean = false,
    /** 触摸按压反馈开关：true 时启用 COUI 动态按压缩放；false 时点击仍生效但无按压缩放反馈。
     *  用于本身带选中态的互斥选择列表或明确不想要按压动效的控件 */
    pressEffect: Boolean = true,
    /**
     * 内容裁剪开关：false 时不套 .clip(shape)。
     * 仅用于「外层容器已经按同一圆角裁剪且这层 clip 排在调用方修饰链之内」的卡片
     * （调用方的 clip 在外侧，聚焦描边都已被它裁掉）——
     * 此时这层 clip 是重复裁剪，而 squircle 这类自定义路径在 HWUI 上没有快速抗锯齿裁剪路径，
     * 逐卡裁剪是滚动时实打实的开销。默认 true，其余调用方行为不变 */
    clipContent: Boolean = true,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val animatedScale by animateFloatAsState(
        targetValue = if (focused) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tvCardScale",
    )
    // 冻结瞬间记录当前视觉缩放值并定格：焦点随后变化也不响应，解冻时从该值平滑恢复
    var frozenAt by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(freezeScale) {
        frozenAt = if (freezeScale) animatedScale else null
    }

    // COUI 动态按压：按控件实际像素尺寸计算缩放目标与按压/回弹弹簧（不叠按压蒙层）
    var couiSize by remember { mutableStateOf(IntSize.Zero) }
    val latestCouiSize by rememberUpdatedState(couiSize)
    val couiScale = remember { Animatable(1f) }
    val pressScope = rememberCoroutineScope()
    val couiDensity = LocalDensity.current.density
    LaunchedEffect(enabled, pressEffect) {
        if (!enabled || !pressEffect) {
            val target = couiPressTarget(latestCouiSize, couiDensity)
            val candy = target?.candy == true
            couiScale.animateTo(1f, couiSpringSpec(response = 0.5f, bounce = if (candy) 0.5f else 0.6f))
        }
    }
    // 原始指针驱动（对齐 COUI couiPressMotion）：Initial 收到按下立刻启动缩放，不等 PressInteraction；
    // Final 检测抬手、滑动被列表消费、移出控件即回弹。缩放目标与弹簧参数保持 COUI 原值。
    val pressObserver = Modifier.pointerInput(enabled, pressEffect) {
        if (!enabled || !pressEffect) return@pointerInput
        var pressed = false
        var cancelled = false

        fun startPress() {
            val target = couiPressTarget(latestCouiSize, couiDensity) ?: return
            pressed = true
            pressScope.launch {
                // COUI 按下从静止开始：速度归零，临界阻尼不超调
                couiScale.animateTo(
                    targetValue = target.scale,
                    animationSpec = couiSpringSpec(response = if (target.candy) 0.3f else 0.25f),
                    initialVelocity = 0f,
                )
            }
        }

        fun startRelease() {
            if (!pressed) return
            pressed = false
            val target = couiPressTarget(latestCouiSize, couiDensity)
            val candy = target?.candy == true
            pressScope.launch {
                // 松手带弹性回弹（保留当前速度延续动量）；长条（宽高比 > 2）用 0.5s / bounce 0.5，其余 0.5s / bounce 0.6
                couiScale.animateTo(1f, couiSpringSpec(response = 0.5f, bounce = if (candy) 0.5f else 0.6f))
            }
        }

        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val hasPointers = event.changes.any { it.pressed }
                    val nowPressed = !cancelled && hasPointers
                    if (nowPressed && !pressed) startPress()
                    if (!nowPressed && pressed) startRelease()
                    if (!hasPointers) cancelled = false
                    if (pressed) {
                        val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                        val change = finalEvent.changes.firstOrNull { it.pressed } ?: continue
                        val moved = change.position != change.previousPosition
                        val consumedMove = change.isConsumed && moved
                        val outside = change.position.x < 0f || change.position.y < 0f ||
                            change.position.x > size.width || change.position.y > size.height
                        if (consumedMove || outside) {
                            startRelease()
                            cancelled = true
                        }
                    }
                }
            }
        } finally {
            startRelease()
        }
    }
    val couiScaleActive by remember {
        derivedStateOf { couiScale.value != 1f }
    }

    val accent = MiuixTheme.colorScheme.primary

    // 未聚焦、也没有冻结、也没在按压缩放时缩放恒为 1f：此时完全不下发 graphicsLayer。
    // 滚动浏览时一屏十几二十张卡各挂一个 RenderNode，每帧都要把子内容记录进该图层，
    // 是纯开销（scale = 1 没有任何视觉作用）。动画期间才挂上，观感与原来一致。
    val scaleActive = frozenAt != null || animatedScale != 1f || couiScaleActive

    return this
        .then(pressObserver)
        .then(
            if (scaleActive) {
                // 动画值在 graphicsLayer lambda 内（绘制阶段）读取：缩放动画期间不再每帧触发重组
                Modifier.graphicsLayer {
                    val currentScale = (frozenAt ?: animatedScale) * couiScale.value
                    scaleX = currentScale
                    scaleY = currentScale
                }
            } else {
                Modifier
            },
        )
        .then(
            if (glow) {
                Modifier.blackElevationShadow(if (focused) 18.dp else 6.dp, shape)
            } else {
                Modifier
            },
        )
        .then(if (clipContent) Modifier.clip(shape) else Modifier)
        .onSizeChanged { couiSize = it }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        .drawWithContent {
            drawContent()

            if (focused) {
                val strokeWidth = 2.dp.toPx()
                drawRect(
                    color = accent.copy(alpha = 0.95f),
                    style = Stroke(width = strokeWidth),
                )
            }
        }
}

/** COUI `CouiPressMotion.press(size)` 的动态缩放目标与是否长条（aspect > 2）。 */
private data class CouiPressTarget(val scale: Float, val candy: Boolean)

private val CouiAreaInterpolator = CubicBezierEasing(0f, 0f, 0f, 1f)

private fun couiPressTarget(size: IntSize, density: Float): CouiPressTarget? {
    if (size.width <= 0 || size.height <= 0 || density <= 0f) return null
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val minArea = 20f * density * 20f * density
    val maxArea = 150f * density * 150f * density
    val areaProgress = ((width * height - minArea) / (maxArea - minArea)).coerceIn(0f, 1f)
    val areaScale = 0.85f + 0.12f * CouiAreaInterpolator.transform(areaProgress)
    val aspect = max(width, height) / min(width, height)
    val candy = aspect > 2f
    val aspectScale = 0.85f + 0.15f * CouiAreaInterpolator.transform(((aspect - 2f) / 13f).coerceIn(0f, 1f))
    val target = (if (candy) (areaScale + aspectScale) * 0.5f else areaScale).coerceIn(0.4f, 1f)
    return CouiPressTarget(target, candy)
}

/** COUI 弹簧换算：stiffness = (2π / response)^2，dampingRatio = 1 - bounce。 */
private fun couiSpringSpec(response: Float, bounce: Float = 0f): AnimationSpec<Float> {
    val omega = 2.0 * PI / response
    return spring(
        dampingRatio = (1f - bounce).coerceIn(0f, 1f),
        stiffness = (omega * omega).toFloat(),
        visibilityThreshold = 0.0001f,
    )
}
