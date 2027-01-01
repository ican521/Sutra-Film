package com.ican.tvplay.player

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.IntentSliderPlaybackState

/**
 * 复刻 COUI 2.3.0 `IntentSlider` / `IntentSliderTrack` 的绘制部分（2.3.0 的 `IntentSlider.kt`），
 * 区别只有一点：COUI 原版把轨道 Canvas 高度写死为 `IntentSliderDefaults.MinHeight`（24dp）
 * 并在 Canvas 内 `clipRect`，导致 450px 高的锥形光效被上下裁掉；这里轨道仍居中画 4dp 高，
 * Canvas 交给调用方加高（例如 180dp），因此光效可以完整伸出轨道上下，其余尺寸、配色、
 * 缓冲段、进度末端白色高光渐变、双层光锥与弹簧动画参数都与 COUI 源码一致。
 * 手势不在这里处理（调用方外层统一做点击/非跟手拖动）。
 */
@Composable
internal fun CouiIntentSliderTrack(
    value: Float,
    secondaryValue: Float,
    playbackState: IntentSliderPlaybackState,
    backgroundColor: Color,
    secondaryProgressColor: Color,
    progressColor: Color,
    conicLightColor: Color,
    conicLight: Boolean,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val paddingPx = with(density) { 14.dp.toPx() }
    val trackHeightPx = with(density) { 4.dp.toPx() }
    val fraction = value.coerceIn(0f, 1f)
    val secondaryFraction = secondaryValue.coerceIn(0f, 1f)

    val conicStyle = conicLight
    val playing = playbackState == IntentSliderPlaybackState.Playing
    // COUI resolveIntentVisualState：只有播放中（或缓冲中，本项目不用）拖动才切到 DraggingConeLight。
    val conicMode = if (conicStyle) {
        when {
            isDragging && playing -> ConicLightMode.Dragging
            playing -> ConicLightMode.Playing
            else -> ConicLightMode.Off
        }
    } else {
        ConicLightMode.Off
    }
    val conic = remember { ConicLightState() }
    LaunchedEffect(conicStyle, conicMode) {
        if (conicStyle) {
            conic.transitionTo(conicMode, 0.008f, 0.014f, 0.2f)
        } else {
            conic.resetToOff()
        }
    }
    // COUI conicStyle：白色高光渐变在播放或拖动时淡入（response 0.5, bounce 0）
    val gradientVisible = conicStyle && (playing || isDragging)
    val gradientAlpha = remember { Animatable(0f) }
    LaunchedEffect(gradientVisible) {
        gradientAlpha.animateTo(
            targetValue = if (gradientVisible) 1f else 0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 157.91f, visibilityThreshold = 0.001f),
        )
    }
    val conicShader = remember(conicStyle) {
        if (conicStyle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(ConicLightShader.Source)
        } else {
            null
        }
    }
    val conicBrush = remember(conicShader) { conicShader?.let { FixedShaderBrush(it) } }
    // COUI IntentConicProgressRenderer.mCachedBGradient：透明白 → 白
    val conicGradientBrush = remember {
        FixedShaderBrush(
            LinearGradientShader(
                from = Offset.Zero,
                to = Offset(1f, 0f),
                colors = listOf(Color.White.copy(alpha = 0f), Color.White),
            ),
        )
    }
    val clip = remember { Path() }
    val lastGradientLength = remember { FloatArray(1) }

    Canvas(modifier = modifier) {
        val left = paddingPx
        val right = size.width - paddingPx
        val length = right - left
        if (length <= 0f) return@Canvas
        val height = trackHeightPx
        val radius = height / 2f
        val centerY = size.height / 2f
        val top = centerY - radius
        val corner = CornerRadius(radius)

        // 背景轨道
        drawRoundRect(
            color = backgroundColor,
            topLeft = Offset(left, top),
            size = Size(length, height),
            cornerRadius = corner,
        )

        val progressWidth = fraction * length
        val progressEnd = left + progressWidth
        clip.reset()
        clip.addRoundRect(RoundRect(left, top, right, top + height, corner))

        clipPath(clip) {
            // 缓冲段（SecondaryProgressRenderer）
            drawTrackFill(secondaryProgressColor, secondaryFraction, left, right, top, height, corner)
            if (conicStyle) {
                // IntentConicProgressRenderer.drawConicStyleProgress
                drawTrackFill(conicLightColor, fraction, left, right, top, height, corner)
                val gradientLength = when {
                    playing -> if (fraction > 0.2f) length / 5f else progressWidth
                    isDragging -> if (fraction > 0.1f) length / 10f else progressWidth
                    else -> 0f
                }
                if (gradientLength > 0f) lastGradientLength[0] = gradientLength
                val drawnLength = if (gradientLength > 0f) gradientLength else lastGradientLength[0]
                val alpha = gradientAlpha.value
                if (progressWidth > 0f && drawnLength > 0f && alpha > 0f) {
                    val start = progressEnd - drawnLength
                    withTransform({
                        translate(left = start)
                        scale(scaleX = drawnLength, scaleY = 1f, pivot = Offset.Zero)
                    }) {
                        drawRoundRect(
                            brush = conicGradientBrush,
                            topLeft = Offset(0f, top),
                            size = Size(1f, height),
                            cornerRadius = CornerRadius(radius / drawnLength, radius),
                            alpha = alpha,
                        )
                    }
                }
            } else {
                // StandardProgressRenderer
                drawTrackFill(progressColor, fraction, left, right, top, height, corner)
            }
        }

        // ConicLightEffectRenderer.drawEffect（POST_DRAW）：450px 高、两端各伸出 300px，
        // 居中于轨道，BlendMode.Screen。Canvas 已由调用方加高，这里只按 Canvas 边界裁剪。
        if (conicShader != null && conicBrush != null && conic.isVisible) {
            val lightWidth = length + 2f * ConicLightShader.HORIZONTAL_PADDING
            val process = fraction
            val heightScale = ConicLightShader.heightScale(process)
            ConicLightShader.setUniforms(
                shader = conicShader,
                width = lightWidth,
                process = process,
                trackLength = length,
                height = conic.baseHeight * heightScale,
                heightFalloff = conic.baseHeightFalloff * heightScale,
                alpha1 = conic.alpha1,
                alpha2 = conic.alpha2,
                w0 = conic.w0,
                coneK = conic.coneK,
                secondConeK = conic.secondConeK,
                isRtl = false,
                color = conicLightColor,
            )
            clipRect(0f, 0f, size.width, size.height) {
                translate(left = left - ConicLightShader.HORIZONTAL_PADDING, top = centerY - ConicLightShader.LIGHT_HEIGHT / 2f) {
                    drawRect(
                        brush = conicBrush,
                        size = Size(lightWidth, ConicLightShader.LIGHT_HEIGHT),
                        blendMode = BlendMode.Screen,
                    )
                }
            }
        }
    }
}

/** COUI IntentSliderTrack.drawFill */
private fun DrawScope.drawTrackFill(
    color: Color,
    fraction: Float,
    left: Float,
    right: Float,
    top: Float,
    height: Float,
    corner: CornerRadius,
) {
    if (fraction <= 0f) return
    val width = fraction * (right - left)
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = corner,
    )
}

/** A [ShaderBrush] that hands out one shader whatever the size it is drawn at (COUI FixedShaderBrush). */
private class FixedShaderBrush(private val shader: Shader) : ShaderBrush() {
    override fun createShader(size: Size): Shader = shader
}
