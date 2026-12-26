package com.ican.tvplay.ui.components

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** miuix `MiuixIndication.PRESS_ALPHA_DELTA`：按压叠在 onBackground 上的透明度 */
private const val PRESS_ALPHA = 0.10f

/** miuix `MiuixIndication.HOVER_ALPHA_DELTA`：hover 叠在 onBackground 上的透明度 */
private const val HOVER_ALPHA = 0.06f

/**
 * COUI 规则按压蒙层，替代 miuix 默认 [top.yukonga.miuix.kmp.utils.MiuixIndication] 用于设置类卡片行。
 *
 * 与 miuix 原实现的差异（对齐 COUI）：
 * - 颜色沿用 miuix 原值：都以 `MiuixTheme.colorScheme.onBackground` 为基色，按压叠 10%、hover 叠 6%，
 *   不做 COUI 的 12% 黑 / 20% 白分色（深色主题下由 onBackground 自动变亮色系）。
 * - 弹簧：`response = 0.3s`、bounce = 0（临界阻尼），即刚度 `(2π/0.3)²`；原 miuix 为进入 0.2s / 退出 0.35s bounce 0.05。
 * - 短按 / 取消（滚动抢走手势等）：先在最低进度 70% 处推进停一下再退场，原 miuix 直接按退出弹簧渐隐。
 * - 蒙层画在内容下层，不压暗标题、副标题与开关本身（原 miuix 画在内容之上）。
 * - 圆角不单独裁剪：设置类卡片行的宿主
 *   [top.yukonga.miuix.kmp.basic.Card] 已用 squircle mask 裁剪内容，蒙层随之被切角。
 *
 * 只做按压 / 悬停蒙层，不改变尺寸（不做按压缩放）。
 */
@Immutable
class CouiPreferenceIndication(
    private val pressColor: Color,
    private val hoverColor: Color,
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        CouiPreferenceIndicationNode(interactionSource, pressColor, hoverColor)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CouiPreferenceIndication) return false
        return pressColor == other.pressColor && hoverColor == other.hoverColor
    }

    override fun hashCode(): Int = 31 * pressColor.hashCode() + hoverColor.hashCode()
}

/**
 * 在 [content] 范围内把 [LocalIndication] 换成 COUI 规则的按压蒙层。
 * 只对显式吃 [LocalIndication] 的组件生效（miuix 的 BasicComponent / ArrowPreference /
 * SwitchPreference / OverlayDropdownPreference 行都走这条链路），不影响自带 ripple 的组件。
 */
@Composable
fun ProvideCouiPreferenceIndication(content: @Composable () -> Unit) {
    // 取色沿用 miuix 原版：onBackground 叠 PRESS_ALPHA_DELTA(0.10) / hover(0.06)
    val onBackground = MiuixTheme.colorScheme.onBackground
    val indication = remember(onBackground) {
        CouiPreferenceIndication(
            pressColor = onBackground.copy(alpha = PRESS_ALPHA),
            hoverColor = onBackground.copy(alpha = HOVER_ALPHA),
        )
    }
    CompositionLocalProvider(LocalIndication provides indication, content = content)
}

private class CouiPreferenceIndicationNode(
    private val interactionSource: InteractionSource,
    private val pressColor: Color,
    private val hoverColor: Color,
) : Modifier.Node(), DrawModifierNode {

    private val pressChannel = CouiSpringChannel()
    private val hoverChannel = CouiSpringChannel()

    private var pressed = false
    private var hovered = false

    /** 已抬手但按压进度还没走够最低进度：先继续推进，越过阈值后再退场。 */
    private var pendingRelease = false

    private var frameJob: Job? = null
    private var lastFrameNanos = 0L

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> updatePressed(true)
                    is PressInteraction.Release, is PressInteraction.Cancel -> updatePressed(false)
                    is HoverInteraction.Enter -> {
                        hovered = true
                        startFrames()
                    }
                    is HoverInteraction.Exit -> {
                        hovered = false
                        startFrames()
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun onDetach() {
        frameJob?.cancel()
        frameJob = null
        pressChannel.reset()
        hoverChannel.reset()
    }

    private fun updatePressed(value: Boolean) {
        if (pressed == value) return
        pressed = value
        pendingRelease = !value && pressChannel.value <= MIN_PRESS_PROGRESS
        startFrames()
    }

    private fun pressTarget(): Float {
        if (pressed) return 1f
        if (pendingRelease) {
            if (pressChannel.value <= MIN_PRESS_PROGRESS) return 1f
            pendingRelease = false
        }
        return 0f
    }

    private fun startFrames() {
        if (frameJob != null) return
        frameJob = coroutineScope.launch {
            lastFrameNanos = 0L
            while (true) {
                var resting = false
                withFrameNanos { now ->
                    val dt = if (lastFrameNanos == 0L) {
                        FIRST_FRAME_SECONDS
                    } else {
                        ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(MIN_FRAME_SECONDS, MAX_FRAME_SECONDS)
                    }
                    lastFrameNanos = now
                    val pressResting = pressChannel.step(pressTarget(), OMEGA, dt)
                    val hoverResting = hoverChannel.step(if (hovered) 1f else 0f, OMEGA, dt)
                    resting = pressResting && hoverResting
                }
                if (resting) break
            }
            frameJob = null
        }
    }

    override fun ContentDrawScope.draw() {
        // 注意：不能再用 drawRect 的 alpha 参数叠加——它会和颜色自身 alpha 再乘一次（0.10×0.10 只剩 1%）。
        val hover = hoverChannel.value
        if (hover > 0f) drawRect(color = hoverColor.copy(alpha = hoverColor.alpha * hover))
        val press = pressChannel.value
        if (press > 0f) drawRect(color = pressColor.copy(alpha = pressColor.alpha * press))
        // 蒙层先画、内容后画：开关与文字不被压暗
        drawContent()
    }

    private companion object {
        /** COUI 弹簧：response = 0.3s、bounce = 0 → 临界阻尼，刚度 (2π/0.3)² */
        const val OMEGA = (2.0 * PI / 0.3).toFloat()

        /** COUI CouiStateProgress.MinimumPress = 7000 / 10000 */
        const val MIN_PRESS_PROGRESS = 0.7f

        const val FIRST_FRAME_SECONDS = 1f / 60f
        const val MIN_FRAME_SECONDS = 0.0005f
        const val MAX_FRAME_SECONDS = 0.05f
    }
}

/**
 * 临界阻尼弹簧单通道（等价 COUI `CouiSpring` + `SpringAnimation` 刚度/阻尼比配置）。
 * 用解析解逐帧推进，运行中改目标保留当前速度，静止后吸附到目标。
 */
private class CouiSpringChannel {

    private val state = mutableFloatStateOf(0f)

    /** 单位：进度/秒 */
    var velocity = 0f
        private set

    val value: Float get() = state.floatValue

    /** 返回是否已静止（已吸附到 [target]）。 */
    fun step(target: Float, omega: Float, dt: Float): Boolean {
        val v0 = velocity
        val d0 = value - target
        val c = v0 + omega * d0
        val decay = exp(-omega * dt)
        val offset = (d0 + c * dt) * decay
        val nextVelocity = (v0 - omega * (d0 + c * dt)) * decay
        state.floatValue = target + offset
        velocity = nextVelocity
        if (abs(offset) < VALUE_EPSILON && abs(nextVelocity) < VELOCITY_EPSILON) {
            state.floatValue = target
            velocity = 0f
            return true
        }
        return false
    }

    fun reset() {
        state.floatValue = 0f
        velocity = 0f
    }

    private companion object {
        const val VALUE_EPSILON = 0.0005f
        const val VELOCITY_EPSILON = 0.01f
    }
}
