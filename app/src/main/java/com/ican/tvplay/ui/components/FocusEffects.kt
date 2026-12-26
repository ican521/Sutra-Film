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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.LocalDarkTheme
import top.yukonga.miuix.kmp.interfaces.HoldDownInteraction
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixIndication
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
 * 2. 触摸按压：MiuixIndication 纯色蒙层（与 KernelSU 同款实现，来自 miuix 库）——
 *    按压 alpha +0.10，folmeSpring(1.0, 0.2) 渐显、folmeSpring(0.95, 0.35) 渐隐，无水波纹；
 * 3. 蒙层颜色取主题文字色（onSurface），浅色模式下为深灰、深色模式下为浅白。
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
    /** 按住保持：为 true 时向 interactionSource 发射 HoldDownInteraction.HoldDown，MiuixIndication 保持按压蒙层（alpha 0.10），
     *  为 false 时发射 Release 渐隐恢复——即 miuix BasicComponent holdDownState 的同款机制（KernelSU OverlayDropdownPreference 用法） */
    holdDownState: Boolean = false,
    /** 触摸按压蒙层开关：false 时点击仍生效但无任何按压/点击视觉反馈。
     *  用于本身带选中态的互斥选择列表（站源/线路/选集等），选中色已是足够的状态反馈 */
    pressEffect: Boolean = true,
    /** 按压蒙层颜色覆盖：null 时取主题 onSurface（浅色深灰、深色浅白，随主题适配）。
     *  视频卡片等海报类组件固定传浅黑色，保证深色模式按压特效与浅色模式完全一致 */
    pressColor: Color? = null,
    /**
     * 内容裁剪开关：false 时不套 .clip(shape)。
     * 仅用于「外层容器已经按同一圆角裁剪且这层 clip 排在调用方修饰链之内」的卡片
     * （调用方的 clip 在外侧，按压蒙层/描边都已被它裁掉）——
     * 此时这层 clip 是重复裁剪，而 squircle 这类自定义路径在 HWUI 上没有快速抗锯齿裁剪路径，
     * 逐卡裁剪是滚动时实打实的开销。默认 true，其余调用方行为不变 */
    clipContent: Boolean = true,
    /**
     * 按压下沉量：1f = 不缩放；小于 1f 时按下期间整块缩到该值、松手弹回。
     * 用途是替代 miuix `pressable + SinkFeedback`——那套是 `placeWithLayer`，会给每个卡片
     * 常驻一个 RenderNode（与聚焦缩放图层叠加，静止时也不释放）；
     * 这里的缩放和聚焦放大共用同一个「按需图层」，静止时不挂图层。
     * 动画参数与 SinkFeedback 默认值一致：spring(0.8f, 600f)、按下立即生效。
     */
    pressSinkAmount: Float = 1f,
    /**
     * COUI 风格动态按压：true 时按卡片实际尺寸动态算按压缩放目标，按下临界阻尼、
     * 松手弹性回弹，并改用 COUI 按压蒙层（浅色 12% 黑 / 深色 20% 白，response 0.3s）。
     * 此时忽略 [pressSinkAmount] 与 [pressColor]；默认 false，旧调用方保持原 MIUI X 行为。
     */
    couiPress: Boolean = false,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // 按下态：按压下沉动画的目标值靠它切换
    val pressed by interactionSource.collectIsPressedAsState()

    // 照抄 miuix HoldDownObserver：把 holdDownState 镜像到 interactionSource（HoldDown/Release），
    // 松开真实手指后由 HoldDown 接续保持按压色，状态归 false 后才释放渐隐
    var heldDown by remember { mutableStateOf<HoldDownInteraction.HoldDown?>(null) }
    LaunchedEffect(holdDownState, interactionSource) {
        suspend fun release() {
            heldDown?.let { current ->
                interactionSource.emit(HoldDownInteraction.Release(current))
                heldDown = null
            }
        }
        if (holdDownState) {
            release()
            val interaction = HoldDownInteraction.HoldDown()
            heldDown = interaction
            interactionSource.emit(interaction)
        } else {
            release()
        }
    }
    DisposableEffect(interactionSource) {
        onDispose {
            heldDown?.let { current ->
                interactionSource.tryEmit(HoldDownInteraction.Release(current))
            }
            heldDown = null
        }
    }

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
    // 按压缩放（下沉）：参数与 miuix SinkFeedback 默认值一致（spring 0.8f/600f、按下立即生效）
    val sinkScale by animateFloatAsState(
        targetValue = if (pressed && pressSinkAmount != 1f) pressSinkAmount else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 600f),
        label = "tvCardPressSink",
    )

    // COUI 动态按压：按卡片实际像素尺寸计算缩放目标、按压/回弹弹簧与按压蒙层进度
    var couiSize by remember { mutableStateOf(IntSize.Zero) }
    val latestCouiSize by rememberUpdatedState(couiSize)
    val couiScale = remember { Animatable(1f) }
    val couiMask = remember { Animatable(0f) }
    val couiDensity = LocalDensity.current.density
    if (couiPress) {
        LaunchedEffect(pressed, enabled, pressEffect) {
            val target = couiPressTarget(latestCouiSize, couiDensity)
            val candy = target?.candy == true
            if (!enabled) {
                couiScale.animateTo(1f, couiSpringSpec(response = 0.5f, bounce = if (candy) 0.5f else 0.6f))
                couiMask.animateTo(0f, couiSpringSpec(response = 0.3f))
                return@LaunchedEffect
            }
            if (pressed) {
                if (target != null) {
                    // COUI 按下从静止开始：速度归零，临界阻尼不超调
                    couiScale.animateTo(
                        targetValue = target.scale,
                        animationSpec = couiSpringSpec(response = if (candy) 0.3f else 0.25f),
                        initialVelocity = 0f,
                    )
                }
                couiMask.animateTo(if (pressEffect) 1f else 0f, couiSpringSpec(response = 0.3f))
            } else {
                // 松手带弹性回弹；长条（宽高比 > 2）用 0.5s / bounce 0.5，其余 0.5s / bounce 0.6
                couiScale.animateTo(1f, couiSpringSpec(response = 0.5f, bounce = if (candy) 0.5f else 0.6f))
                couiMask.animateTo(0f, couiSpringSpec(response = 0.3f))
            }
        }
    }
    val couiScaleActive by remember(couiPress) {
        derivedStateOf { couiPress && couiScale.value != 1f }
    }

    val accent = MiuixTheme.colorScheme.primary
    val isDark = LocalDarkTheme.current

    // KernelSU 同款按压特效：miuix 库 MiuixIndication，蒙层色默认取主题文字色（深浅色模式自动适配）；
    // pressColor 显式指定时用指定色（视频卡片固定浅黑，深色模式与浅色表现一致）
    val pressIndicationColor = pressColor ?: MiuixTheme.colorScheme.onSurface
    val pressIndication = remember(pressIndicationColor) { MiuixIndication(color = pressIndicationColor) }
    // 深色模式补强：弹窗展开期间暗遮罩（60% 黑）会把 MiuixIndication 的 10% 白蒙层压到不可见，
    // 保持态再叠一层同色 20% 蒙层（仅深色），保证「弹窗存活期卡片持续按压变色」肉眼可见
    val holdOverlayColor = pressIndicationColor
    val showHoldOverlay = holdDownState && isDark

    // 未聚焦、也没有冻结、也没在按压下沉时缩放恒为 1f：此时完全不下发 graphicsLayer。
    // 滚动浏览时一屏十几二十张卡各挂一个 RenderNode，每帧都要把子内容记录进该图层，
    // 是纯开销（scale = 1 没有任何视觉作用）。动画期间才挂上，观感与原来一致。
    val scaleActive = frozenAt != null || animatedScale != 1f ||
        (if (couiPress) couiScaleActive else sinkScale != 1f)

    return this
        .then(
            if (scaleActive) {
                // 动画值在 graphicsLayer lambda 内（绘制阶段）读取：缩放动画期间不再每帧触发重组
                Modifier.graphicsLayer {
                    val pressScale = if (couiPress) couiScale.value else sinkScale
                    val currentScale = (frozenAt ?: animatedScale) * pressScale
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
        .then(if (couiPress) Modifier.onSizeChanged { couiSize = it } else Modifier)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = if (couiPress) null else if (pressEffect) pressIndication else null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        .drawWithCache {
            // 视频卡 clipContent=false 时蒙层不会被外层 clip 裁掉；按压蒙层单独按卡片 shape 裁剪，
            // 路径只在尺寸变化时构建，避免按压动画期间每帧重新生成 squircle 路径。
            val maskClipPath = if (couiPress) {
                Path().apply {
                    addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
                }
            } else null
            onDrawWithContent {
                drawContent()

                if (couiPress) {
                    if (pressEffect) {
                        val maskProgress = couiMask.value
                        if (maskProgress > 0f) {
                            val maskColor = if (isDark) Color(0x33FFFFFF) else Color(0x1F000000)
                            if (maskClipPath != null) {
                                clipPath(maskClipPath) {
                                    drawRect(color = maskColor, alpha = maskProgress, size = size)
                                }
                            } else {
                                drawRect(color = maskColor, alpha = maskProgress, size = size)
                            }
                        }
                    }
                } else if (showHoldOverlay) {
                    drawRect(color = holdOverlayColor, alpha = 0.20f, size = size)
                }

                if (focused) {
                    val strokeWidth = 2.dp.toPx()
                    drawRect(
                        color = accent.copy(alpha = 0.95f),
                        style = Stroke(width = strokeWidth),
                    )
                }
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
