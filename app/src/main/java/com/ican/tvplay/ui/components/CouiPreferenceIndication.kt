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
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import com.ican.tvplay.ui.theme.LocalDarkTheme

/** COUI 正式版 `COUIIndication.kt` 的 couiColorPress：浅 12% 黑 / 深 20% 白。 */
private val PressLight = Color(0x1F000000)
private val PressDark = Color(0x33FFFFFF)

/** COUI 正式版 `COUIIndication.kt` 的 couiColorHover：浅 8% 黑 / 深 15% 白。 */
private val HoverLight = Color(0x14000000)
private val HoverDark = Color(0x26FFFFFF)

/**
 * COUI 规则按压蒙层，替代 miuix 默认 [top.yukonga.miuix.kmp.utils.MiuixIndication] 用于设置类卡片行。
 *
 * 按压状态**由原始指针驱动**（与 COUI `CouiListPressMask` 同构），不再以 `PressInteraction` 为准：
 * - `PointerEventPass.Initial` 收到按下立刻启动蒙层，长按期间保持不动，不会被交互事件重派发打断而闪烁；
 * - `PointerEventPass.Final` 里检测抬手、被滚动手势消费的位移、移出控件矩形，任一条件即收尾；
 * - `onCancelPointerInput`（手势被抢走）同样收尾；
 * - `PressInteraction` 只作为键盘 / 无障碍点击的兜底（触摸时原始指针优先，交互事件翻动不影响蒙层）。
 *
 * 其余对齐 COUI：
 * - 颜色取 COUI 正式版 `COUIIndication.kt`：press `#1F000000` / `#33FFFFFF`，
 *   hover `#14000000` / `#26FFFFFF`（浅 / 深）。
 * - 弹簧 `response = 0.3s`、bounce = 0（临界阻尼，刚度 `(2π/0.3)² ≈ 438.65`），解析解逐帧推进，运行中改目标保留速度。
 * - 短按 / 取消：先在最低进度 70% 处推进停一下再退场。
 * - 蒙层画在内容下层，不压暗标题、副标题与开关本身。
 * - 圆角不单独裁剪：宿主 [top.yukonga.miuix.kmp.basic.Card] 已用 squircle mask 裁剪内容，蒙层随之被切角。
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
    // 颜色对齐 COUI 正式版 couiColorPress / couiColorHover（不再取 miuix onBackground + 10%/6%）
    val dark = LocalDarkTheme.current
    val indication = remember(dark) {
        CouiPreferenceIndication(
            pressColor = if (dark) PressDark else PressLight,
            hoverColor = if (dark) HoverDark else HoverLight,
        )
    }
    CompositionLocalProvider(LocalIndication provides indication, content = content)
}

private class CouiPreferenceIndicationNode(
    private val interactionSource: InteractionSource,
    private val pressColor: Color,
    private val hoverColor: Color,
) : Modifier.Node(), DrawModifierNode, PointerInputModifierNode {

    private val pressChannel = CouiSpringChannel()
    private val hoverChannel = CouiSpringChannel()

    /** 原始指针按住中（含长按），长按期间不因交互事件变化而重启动画 */
    private var touched = false
    private var activePointerId: PointerId? = null

    /** 键盘 / 无障碍点击兜底用 */
    private var semanticPressed = false
    private var awaitingSemanticRelease = false

    private var hovered = false

    /** 是否处于「按下 / 保持」态（原始指针或语义按压任一为真） */
    private var active = false

    /** 已抬手但按压进度还没到最低进度：先继续推进，越过阈值后再退场。 */
    private var pendingRelease = false

    private var frameJob: Job? = null
    private var lastFrameNanos = 0L

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> updateSemanticPressed(true)
                    is PressInteraction.Release, is PressInteraction.Cancel -> updateSemanticPressed(false)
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

    // ---- 原始指针（COUI CouiListPressMask 同构） ----

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        when (pass) {
            PointerEventPass.Initial -> {
                if (!touched) {
                    val down = pointerEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                    if (down != null) {
                        activePointerId = down.id
                        touch(true)
                    }
                }
            }
            PointerEventPass.Final -> {
                if (!touched) return
                val change = pointerEvent.changes.firstOrNull { it.id == activePointerId }
                if (change == null) {
                    touch(false)
                    return
                }
                val moved = change.position != change.previousPosition
                // 滑动列表抢走手势（位移被消费）、抬手、移出控件矩形，任一条件即收尾
                val consumedMove = change.pressed && change.isConsumed && moved
                val outside = !inBounds(change.position.x, change.position.y, bounds)
                if (!change.pressed || consumedMove || outside) {
                    touch(false)
                }
            }
            else -> Unit
        }
    }

    override fun onCancelPointerInput() {
        touch(false)
    }

    override fun interceptOutOfBoundsChildEvents(): Boolean = false

    override fun sharePointerInputWithSiblings(): Boolean = false

    private fun inBounds(x: Float, y: Float, bounds: IntSize): Boolean =
        x >= 0f && y >= 0f && x < bounds.width && y < bounds.height

    private fun touch(value: Boolean) {
        if (touched == value) return
        touched = value
        if (!value) activePointerId = null
        // 抬手后等语义按压的 Release，别让残留的 Press 把蒙层又顶起来
        awaitingSemanticRelease = !value
        updateActive()
    }

    private fun updateSemanticPressed(value: Boolean) {
        if (!value) awaitingSemanticRelease = false
        semanticPressed = value && !awaitingSemanticRelease
        updateActive()
    }

    private fun updateActive() {
        val next = touched || (semanticPressed && !awaitingSemanticRelease)
        if (active == next) return
        active = next
        if (next) {
            pendingRelease = false
        } else {
            // 短按 / 取消：不足最低进度时先推进到阈值再退场
            pendingRelease = pressChannel.value <= MIN_PRESS_PROGRESS
        }
        startFrames()
    }

    // ---- 弹簧逐帧推进 ----

    private fun pressTarget(): Float {
        if (active) return 1f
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
                        ((now - lastFrameNanos) / 1_000_000_000f)
                            .coerceIn(MIN_FRAME_SECONDS, MAX_FRAME_SECONDS)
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
        // 临界阻尼解析解：d(t) = (d0 + c·t)e^{-ωt}，v(t) = e^{-ωt}(v0 − ω c t)
        val nextVelocity = (v0 - omega * c * dt) * decay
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
        const val VALUE_EPSILON = 0.002f
        const val VELOCITY_EPSILON = 0.02f
    }
}
