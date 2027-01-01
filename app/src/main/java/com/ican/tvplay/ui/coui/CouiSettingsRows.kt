package com.ican.tvplay.ui.coui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.LocalDarkTheme
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.DropdownArrowEndAction
import io.github.suqi8.coui.kmp.basic.DropdownDefaults
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.basic.rememberPreciseClickState
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.ArrowRight
import io.github.suqi8.coui.kmp.popup.OverlayDropdownPopup
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope

/**
 * 设置类页面统一主题作用域：与全 App 的深色开关对齐，只用 COUI 2.3.0 原生预设配色。
 *
 * @param popupBackdrop 页面内容层的 COUI 页面 backdrop；不为 null 且「凝光视效」开启时，为作用域内的
 *   COUI 下拉/列表弹窗提供 [LocalPopupMaterialBlur]，让深色菜单走 ColorOS 17 的毛玻璃材质，
 *   否则 COUI 退回不透明纯色底。
 */
@Composable
fun CouiSettingsTheme(
    popupBackdrop: LayerBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val colors = remember(dark) {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    val materialEffectsEnabled = LocalCOUIMaterialEffectEnabled.current
    val popupBlurProvider = remember(popupBackdrop, materialEffectsEnabled) {
        if (!materialEffectsEnabled || popupBackdrop == null || !isRuntimeShaderSupported()) {
            null
        } else {
            MaterialBlurProvider { spec, shape ->
                Modifier.couiMaterialBlur(
                    backdrop = popupBackdrop,
                    style = MaterialBlurStyle(
                        blurRadiusPx = spec.blurRadiusPx,
                        mixColor = spec.mixColor,
                        blendColor = spec.blendColor,
                        blendMode = when (spec.blendMode) {
                            MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
                            MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
                            MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
                            MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
                        },
                    ),
                    shape = shape,
                )
            }
        }
    }
    CompositionLocalProvider(LocalPopupMaterialBlur provides popupBlurProvider) {
        COUITheme(colors = colors, content = content)
    }
}

/**
 * 把项目里的 COUI 页面 backdrop 桥接成 COUI 组件的 [LocalMaterialBackdrop] provider（照 COUI 官方示例
 * `rememberMaterialBackdropProvider`）：ColorOS 17底栏等组件拿到后走原生背景模糊与叠色材质
 * （如底栏的 `TYPE_FRAMEWORK_BOTTOM_BAR`：25px 模糊 + 两层混合色），拿不到则退回不透明纯色胶囊。
 * 「凝光视效」关闭、backdrop 为空或系统不支持 RuntimeShader 时返回 null。
 *
 * @param backdrop 记录组件背后内容的层（不能包含组件自身，须挂在同级内容节点上）。
 */
@Composable
fun rememberCouiMaterialBackdropProvider(backdrop: LayerBackdrop?): MaterialBackdropProvider? {
    val materialEffectsEnabled = LocalCOUIMaterialEffectEnabled.current
    return remember(backdrop, materialEffectsEnabled) {
        if (!materialEffectsEnabled || backdrop == null || !isRuntimeShaderSupported()) {
            null
        } else {
            object : MaterialBackdropProvider {
                override fun materialBackdrop(spec: MaterialBackdropSpec, shape: Shape): Modifier =
                    Modifier.couiViewBlur(backdrop = backdrop, style = spec.toViewBlurStyle(), shape = shape)

                override fun animatedMaterialBackdrop(spec: () -> MaterialBackdropSpec, shape: Shape): Modifier =
                    Modifier.couiViewBlur(backdrop = backdrop, style = { spec().toViewBlurStyle() }, shape = shape)
            }
        }
    }
}

private fun MaterialBackdropSpec.toViewBlurStyle(): ViewBlurStyle = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)

private object CouiPageDefaults {
    val horizontalMargin = 16.dp
    val rowPadding = 16.dp
    val rowMinHeight = 48.dp
    val contentPadding = 10.dp
    val summarySpacing = 2.dp
    val groupSpacing = 16.dp
    val categoryTopSpacing = 12.dp
    val dividerHeight = 0.33.dp
}

/** COUI 分组卡：一组相邻设置行共享平滑圆角，标题在卡外左侧。 */
@Composable
fun CouiSettingsGroup(
    title: String? = null,
    footer: String? = null,
    topSpacing: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val resolvedTopSpacing = topSpacing ?: if (title.isNullOrEmpty()) CouiPageDefaults.groupSpacing else CouiPageDefaults.categoryTopSpacing
    Column(modifier = Modifier.fillMaxWidth().padding(top = resolvedTopSpacing)) {
        if (!title.isNullOrEmpty()) {
            Text(
                text = title,
                modifier = Modifier
                    .padding(horizontal = 32.dp, vertical = 8.dp)
                    .heightIn(min = 16.dp),
                style = COUITheme.textStyles.description,
                color = scheme.labelSecondary,
            )
        }
        Card(
            modifier = Modifier
                .padding(horizontal = CouiPageDefaults.horizontalMargin)
                .fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrEmpty()) {
            Text(
                text = footer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 8.dp),
                style = COUITheme.textStyles.bodyXS,
                color = scheme.labelSecondary,
            )
        }
    }
}

/** 卡内分割线（默认两端内缩 16dp，与 COUI 行内留白对齐）。 */
@Composable
fun CouiSettingsDivider() {
    val thickness = with(LocalDensity.current) {
        CouiPageDefaults.dividerHeight.roundToPx().coerceAtLeast(1).toDp()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CouiPageDefaults.rowPadding, end = CouiPageDefaults.rowPadding)
            .height(thickness)
            .background(COUITheme.colorScheme.divider),
    )
}

/** 分组外的说明文字：对齐分组左右 16dp 外边距，样式同 COUI Group footer。 */
@Composable
fun CouiSettingsNote(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = CouiPageDefaults.horizontalMargin + CouiPageDefaults.contentPadding,
                end = CouiPageDefaults.horizontalMargin + CouiPageDefaults.contentPadding,
            ),
        style = COUITheme.textStyles.bodyXS,
        color = COUITheme.colorScheme.labelSecondary,
    )
}

/**
 * 底部弹窗行的按压保持控制器：对应 COUI 正式版 `EditTextPreference` 的 `isHoldDown` +
 * `holdDownState`。点击时同步 [hold]（与按压合并成同一个 active 状态），弹窗 `onHidden`
 * 完全收回后 [release]；共享同一个状态对象，避免父子重组时序导致 hold 晚一拍。
 */
@Stable
class CouiRowMaskHold {
    internal var held by mutableStateOf(false)
        private set

    fun hold() {
        held = true
    }

    fun release() {
        held = false
    }
}

@Composable
fun rememberCouiRowMaskHold(): CouiRowMaskHold = remember { CouiRowMaskHold() }

/**
 * 对齐 COUI 正式版 `COUIIndication` 的 `StateLayerAnimator`：
 * 同一时刻只有一个按压/保持状态，目标切换时保留当前速度连续重定向；
 * 手指按住期间目标为 100%（长按可到 100%），退场先走 `fadeOut(0.7)`，不足 70% 的短按不会提前反向；
 * 点击触发保持时，短按不足 70% 补到 70% 并固定，长按已超过 70% 则继续保持到 100%。
 */
@Stable
private class CouiRowPressState {
    private val progress = Animatable(0f)
    private var sampledVelocity = 0f
    private var target = 0f
    private var active = false
    private var job: Job? = null

    val value: Float get() = progress.value

    fun update(active: Boolean, scope: CoroutineScope) {
        // active 未变时不打断当前弹簧：点击/抬手重复上报保持同一条曲线，避免 70% 处重启跳变
        if (this.active == active) return
        this.active = active
        job?.cancel()
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (active) animateTo(ROW_PRESS_MAX_PROGRESS) else fadeOut(ROW_PRESS_MIN_PROGRESS)
        }
    }

    /** 点击触发保持：短按补到 70% 固定；长按已过 70% 不回落到 70%，继续保持到 100%。 */
    fun hold(scope: CoroutineScope) {
        active = true
        job?.cancel()
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (progress.value < ROW_PRESS_MIN_PROGRESS) {
                // 短按保持在 70%：清掉向上速度，避免补进度时短暂冲过 70%
                sampledVelocity = 0f
                animateTo(ROW_PRESS_MIN_PROGRESS)
            } else {
                animateTo(ROW_PRESS_MAX_PROGRESS)
            }
        }
    }

    private suspend fun animateTo(targetValue: Float) {
        val start = sampledVelocity
        target = targetValue
        if (progress.value == targetValue && start == 0f) return
        progress.animateTo(targetValue, PressSpring, start) { sampledVelocity = velocity }
        sampledVelocity = 0f
    }

    private suspend fun fadeOut(minProgress: Float) {
        if (target > 0f && progress.value < minProgress) {
            // 短按未到 70% 时按 COUI 朝 1 补到 70% 再回转，避免闪退/回弹
            val toward = if (target >= minProgress) target else minProgress
            try {
                progress.animateTo(toward, PressSpring, sampledVelocity) {
                    sampledVelocity = velocity
                    if (value >= minProgress) throw PressMinReached()
                }
            } catch (_: PressMinReached) {
                // 已越过最低可见进度，带着当前速度回转退场
            }
        }
        animateTo(0f)
    }

    fun dispose() {
        active = false
        job?.cancel()
        job = null
    }

    private class PressMinReached : CancellationException("row press reached min progress")

    private companion object {
        val PressSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 438.65f)
    }
}

/** 点击后保持蒙层的短按进度：单击到 70% 后停住；长按超过 70% 则保持 100%。 */
private const val ROW_PRESS_MIN_PROGRESS = 0.7f
private const val ROW_PRESS_MAX_PROGRESS = 1f

/**
 * 纯跳转型行：标题 + 可选副标题 + 右侧箭头。
 *
 * [holdMaskOnNav] 用于「点击后 push 到下一页」的行：抬手后蒙层不再立即退去，
 * 而是保持到页面过渡动画（新页从右往左覆盖）结束、旧页退场后才自然淡掉。
 * [maskHold] 非空时用于「点击后弹出底部弹窗」的行：点击时调用 [CouiRowMaskHold.hold]
 * 保持蒙层，弹窗 [onHidden] 完全收回后调用 [CouiRowMaskHold.release] 才淡出；
 * 若点击因忙碌没真正弹窗（hold 一直未置位），则按 COUI 短按规则退场。
 * 未开启这两个开关时直接使用 COUI 2.3.0 原生 [ArrowPreference]。
 */
@Composable
fun CouiArrowRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    holdMaskOnNav: Boolean = false,
    maskHold: CouiRowMaskHold? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    if (!holdMaskOnNav && maskHold == null) {
        if (trailing != null) {
            ArrowPreference(
                title = title,
                summary = summary,
                enabled = enabled,
                endActions = { trailing() },
                onClick = onClick,
            )
        } else {
            ArrowPreference(
                title = title,
                summary = summary,
                enabled = enabled,
                onClick = onClick,
            )
        }
        return
    }

    val scheme = COUITheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val navScope = LocalNavTransitionScope.current
    val scope = rememberCoroutineScope()
    val pressState = remember { CouiRowPressState() }
    val gestureSeq = remember { intArrayOf(0) }
    var holdMask by remember { mutableStateOf(false) }
    val heldBySheet = maskHold?.held == true
    val pressTint = scheme.press

    DisposableEffect(pressState) {
        onDispose { pressState.dispose() }
    }

    // 指针按下即起蒙层：Initial 阶段直接驱动同一状态机，不等 InteractionSource 回收再重组（COUI 列表按压同拍）
    val pressObserver = Modifier.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val myGesture = ++gestureSeq[0]
            pressState.update(true, scope)
            var normalUp = false
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        normalUp = true
                        break
                    }
                    val consumedMove = change.isConsumed && change.position != change.previousPosition
                    if (consumedMove || change.position.x < 0f || change.position.y < 0f ||
                        change.position.x > size.width || change.position.y > size.height
                    ) {
                        break
                    }
                } while (true)
            } finally {
                if (normalUp) {
                    // 正常抬手先不判退场：clickable.onClick 同步置 holdMask；下一帧仍未 hold 才按短按退场
                    scope.launch {
                        withFrameNanos { }
                        if (gestureSeq[0] == myGesture && !holdMask) {
                            pressState.update(false, scope)
                        }
                    }
                } else {
                    pressState.update(false, scope)
                }
            }
        }
    }

    LaunchedEffect(holdMask, heldBySheet) {
        if (!holdMask) return@LaunchedEffect
        if (holdMaskOnNav) {
            // 等导航启动（最多 600ms，未启动说明没真正跳页，直接释放）
            val started = withTimeoutOrNull(600) {
                snapshotFlow { navScope.isRunning }.first { it }
            }
            if (started == null) {
                holdMask = false
                pressState.update(false, scope)
                return@LaunchedEffect
            }
            // 过渡动画结束（isRunning 回落到静止）后才释放，旧页此时已被盖住，淡出不可见
            snapshotFlow { navScope.isRunning }.first { !it }
            holdMask = false
            pressState.update(false, scope)
            return@LaunchedEffect
        }
        // 底部弹窗行：hold 共享状态为 true 期间蒙层保持；未真正弹窗或弹窗完全收回后才退场
        if (heldBySheet) return@LaunchedEffect
        holdMask = false
        pressState.update(false, scope)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
            .then(pressObserver)
            .drawBehind {
                val progress = pressState.value
                if (progress > 0f) {
                    drawRect(pressTint.copy(alpha = pressTint.alpha * progress))
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
            ) {
                holdMask = true
                pressState.hold(scope)
                onClick()
            }
            .padding(
                horizontal = CouiPageDefaults.rowPadding,
                vertical = CouiPageDefaults.contentPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.summarySpacing),
        ) {
            Text(
                text = title,
                style = COUITheme.textStyles.headlineXS,
                color = if (enabled) scheme.labelPrimary else scheme.disabledNeutral,
            )
            summary?.let { text ->
                Text(
                    text = text,
                    style = COUITheme.textStyles.bodyS,
                    color = if (enabled) scheme.labelSecondary else scheme.disabledNeutral,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            trailing?.invoke()
            Image(
                modifier = Modifier
                    .padding(start = if (trailing != null) 4.dp else 4.dp)
                    .size(width = 12.dp, height = 24.dp),
                imageVector = COUIIcons.Basic.ArrowRight,
                contentDescription = null,
                colorFilter = ColorFilter.tint(
                    if (enabled) scheme.labelTertiary else scheme.labelQuaternary,
                ),
            )
        }
    }
}

/** 开关行：COUI 2.3.0 原生 SwitchPreference。 */
@Composable
fun CouiSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        summary = summary,
        enabled = enabled,
    )
}

/** 下拉选择行：保留 COUI 2.3.0 浮层菜单与行样式，但按压蒙层走项目统一状态机（70% 保持）。 */
@Composable
fun CouiDropdownRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    summary: String? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val actualEnabled = enabled && items.isNotEmpty()
    val scope = rememberCoroutineScope()
    val pressState = remember { CouiRowPressState() }
    val gestureSeq = remember { intArrayOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var menuHeld by remember { mutableStateOf(false) }
    val preciseClickState = rememberPreciseClickState()
    val pressTint = scheme.press

    DisposableEffect(pressState) {
        onDispose { pressState.dispose() }
    }

    // 与 CouiArrowRow 同构：手指按住期间朝 100% 起蒙层（长按可到 100%）；点击展开时
// 短按补到 70% 并保持，长按已超过 70% 则保持到 100%；菜单收起才回转淡出。
    val pressObserver = Modifier.pointerInput(actualEnabled) {
        if (!actualEnabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val myGesture = ++gestureSeq[0]
            pressState.update(true, scope)
            var normalUp = false
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        normalUp = true
                        break
                    }
                    val consumedMove = change.isConsumed && change.position != change.previousPosition
                    if (consumedMove || change.position.x < 0f || change.position.y < 0f ||
                        change.position.x > size.width || change.position.y > size.height
                    ) {
                        break
                    }
                } while (true)
            } finally {
                if (normalUp) {
                    scope.launch {
                        withFrameNanos { }
                        if (gestureSeq[0] == myGesture && !menuHeld) {
                            pressState.update(false, scope)
                        }
                    }
                } else {
                    pressState.update(false, scope)
                }
            }
        }
    }

    val entry = DropdownEntry(
        items = items.mapIndexed { index, text ->
            DropdownItem(
                text = text,
                selected = index == selectedIndex,
                onClick = { onSelectedIndexChange(index) },
            )
        },
    )
    val selectedText = items.getOrNull(selectedIndex)
    val actionColor = if (actualEnabled) scheme.labelTertiary else scheme.labelQuaternary
    val valueColor = if (actualEnabled) scheme.labelSecondary else scheme.labelTertiary
    val noIndication = remember { CouiRowNoIndication() }

    CompositionLocalProvider(LocalIndication provides noIndication) {
        BasicComponent(
            modifier = Modifier
                .fillMaxWidth()
                .preciseClickAnchor(preciseClickState)
                .then(pressObserver)
                .drawBehind {
                    val progress = pressState.value
                    if (progress > 0f) {
                        drawRect(pressTint.copy(alpha = pressTint.alpha * progress))
                    }
                },
            title = title,
            summary = summary,
            endActions = {
                if (!selectedText.isNullOrBlank()) {
                    Text(
                        text = selectedText,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .align(Alignment.CenterVertically)
                            .weight(1f, fill = false),
                        style = COUITheme.textStyles.bodyS,
                        color = valueColor,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DropdownArrowEndAction(actionColor = actionColor)
                OverlayDropdownPopup(
                    entry = entry,
                    show = expanded,
                    onDismiss = {
                        expanded = false
                        // 菜单刚开始收起就让蒙层同步退场，不等收起动画结束
                        menuHeld = false
                        pressState.update(false, scope)
                    },
                    onDismissFinished = {
                        expanded = false
                        menuHeld = false
                        pressState.update(false, scope)
                        preciseClickState.clear()
                    },
                    maxHeight = null,
                    dropdownColors = DropdownDefaults.dropdownColors(),
                    renderInRootScaffold = true,
                    collapseOnSelection = true,
                    preciseClickState = preciseClickState,
                )
            },
            onClick = {
                if (!expanded) {
                    menuHeld = true
                    pressState.hold(scope)
                    expanded = true
                } else {
                    expanded = false
                }
            },
            role = Role.DropdownList,
            enabled = actualEnabled,
        )
    }
}

/** 下拉行关闭后再淡出：禁用 BasicComponent 自带指示，避免先冲 100% 再回落 70%。 */
private class CouiRowNoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** 滑杆行：COUI 2.3.0 原生 SliderPreference。 */
@Composable
fun CouiSliderRow(
    title: String,
    summary: String? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
    valueText: String? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
) {
    SliderPreference(
        value = value,
        onValueChange = onValueChange,
        title = title,
        summary = summary,
        valueText = valueText,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        material = LocalCOUIMaterialEffectEnabled.current,
    )
}

/** 排序行：右侧一对上/下箭头按钮。 */
@Composable
fun CouiReorderRow(
    title: String,
    summary: String? = null,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChevronButton(
                    direction = ChevronDirection.Top,
                    enabled = canMoveUp,
                    onClick = onMoveUp,
                )
                ChevronButton(
                    direction = ChevronDirection.Bottom,
                    enabled = canMoveDown,
                    onClick = onMoveDown,
                )
            }
        },
    )
}

/** 行尾文字操作（如「重置」）：用强调色小字，避免胶囊按钮撑高行。 */
@Composable
fun CouiTextActionRow(
    title: String,
    summary: String? = null,
    actionText: String,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Box(
                modifier = Modifier
                    .clickable(enabled = enabled, role = Role.Button, onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionText,
                    style = COUITheme.textStyles.bodyM,
                    color = if (enabled) scheme.primary else scheme.disabledNeutral,
                )
            }
        },
    )
}

/** 只读信息行：左侧标题、右侧一行值，不可点击。 */
@Composable
fun CouiInfoRow(title: String, value: String) {
    BasicComponent(
        title = title,
        endActions = {
            Text(
                text = value,
                style = COUITheme.textStyles.bodyM,
                color = COUITheme.colorScheme.labelSecondary,
            )
        },
    )
}

private enum class ChevronDirection { End, Bottom, Top }

/** 行尾箭头按钮：32dp 触控区，禁用态降不透明度，不做按压缩放（与 COUI 小图标一致）。 */
@Composable
private fun ChevronButton(
    direction: ChevronDirection,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val color = if (enabled) scheme.primary else scheme.disabledNeutral
    Box(
        modifier = Modifier
            .size(32.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ChevronIcon(direction = direction, color = color)
    }
}

/** 自绘小箭头：COUI 行尾统一用细描边 V 形，不额外引入图标依赖。 */
@Composable
private fun ChevronIcon(
    direction: ChevronDirection,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            when (direction) {
                ChevronDirection.End -> {
                    moveTo(w * 0.34f, h * 0.18f)
                    lineTo(w * 0.68f, h * 0.5f)
                    lineTo(w * 0.34f, h * 0.82f)
                }
                ChevronDirection.Bottom -> {
                    moveTo(w * 0.18f, h * 0.34f)
                    lineTo(w * 0.5f, h * 0.68f)
                    lineTo(w * 0.82f, h * 0.34f)
                }
                ChevronDirection.Top -> {
                    moveTo(w * 0.18f, h * 0.66f)
                    lineTo(w * 0.5f, h * 0.32f)
                    lineTo(w * 0.82f, h * 0.66f)
                }
            }
        }
        drawPath(path = path, color = color, style = Stroke(width = stroke))
    }
}