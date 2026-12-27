package com.ican.tvplay.ui.coui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.slider.Slider
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.ican.tvplay.ui.theme.LocalDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope

/** 设置类页面统一主题作用域：与全 App 的深色开关对齐，只用 COUI 原生预设配色。 */
@Composable
fun CouiSettingsTheme(content: @Composable () -> Unit) {
    CouiTheme(darkTheme = LocalDarkTheme.current, content = content)
}

/** COUI 分组卡：一组相邻设置行共享平滑圆角，标题在卡外左侧。 */
@Composable
fun CouiSettingsGroup(
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Group(title = title, footer = footer, content = content)
}

/** 卡内分割线（默认两端内缩 16dp，与 COUI 行内留白对齐）。 */
@Composable
fun CouiSettingsDivider() {
    Divider()
}

/** 分组外的说明文字：对齐分组左右 16dp 外边距，样式同 COUI Group footer。 */
@Composable
fun CouiSettingsNote(text: String) {
    CouiText(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = CouiPageDefaults.horizontalMargin + CouiPageDefaults.contentPadding,
                end = CouiPageDefaults.horizontalMargin + CouiPageDefaults.contentPadding,
            ),
        kind = CouiTextKind.GroupFooter,
        color = CouiTheme.colorScheme.onSurfaceVariant,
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
 * 退场先走 `fadeOut(0.7)`，不足 70% 的短按不会提前反向，避免闪退/回弹。
 */
@Stable
private class CouiRowPressState {
    private val progress = Animatable(0f)
    private var sampledVelocity = 0f
    private var target = 0f
    private var job: Job? = null

    val value: Float get() = progress.value

    fun update(active: Boolean, scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (active) animateTo(1f) else fadeOut(0.7f)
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
        if (target == 1f && progress.value < minProgress) {
            try {
                progress.animateTo(1f, PressSpring, sampledVelocity) {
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
        job?.cancel()
        job = null
    }

    private class PressMinReached : CancellationException("row press reached min progress")

    private companion object {
        val PressSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 438.65f)
    }
}

/**
 * 纯跳转型行：标题 + 可选副标题 + 右侧箭头。
 *
 * [holdMaskOnNav] 用于「点击后 push 到下一页」的行：抬手后蒙层不再立即退去，
 * 而是保持到页面过渡动画（新页从右往左覆盖）结束、旧页退场后才自然淡掉。
 * [maskHold] 非空时用于「点击后弹出底部弹窗」的行：点击时调用 [CouiRowMaskHold.hold]
 * 保持蒙层，弹窗 [onHidden] 完全收回后调用 [CouiRowMaskHold.release] 才淡出；
 * 若点击因忙碌没真正弹窗（hold 一直未置位），则按 COUI 短按规则退场。
 * 未开启这两个开关时保持 COUI [Item] 原样。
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
        Item(
            title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
            summary = summary?.let { text ->
                { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing?.invoke()
                    ChevronIcon(direction = ChevronDirection.End, color = CouiTheme.colorScheme.onSurfaceVariant)
                }
            },
            onClick = onClick,
            enabled = enabled,
        )
        return
    }

    val interaction = remember { MutableInteractionSource() }
    val navScope = LocalNavTransitionScope.current
    val scope = rememberCoroutineScope()
    val pressState = remember { CouiRowPressState() }
    var holdMask by remember { mutableStateOf(false) }
    val heldBySheet = maskHold?.held == true
    val pressTint = Color(if (CouiTheme.isDark) 0x33FFFFFF else 0x1F000000)

    DisposableEffect(pressState) {
        onDispose { pressState.dispose() }
    }

    // 指针按下即起蒙层：Initial 阶段直接驱动同一状态机，不等 InteractionSource 回收再重组（COUI 列表按压同拍）
    val pressObserver = Modifier.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            pressState.update(true, scope)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (change.position.x < 0f || change.position.y < 0f ||
                        change.position.x > size.width || change.position.y > size.height
                    ) {
                        break
                    }
                } while (true)
            } finally {
                // 抬手后若 hold 已置位则保持同一 active 状态；否则走 COUI 最低进度退场
                pressState.update(holdMask, scope)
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
                pressState.update(true, scope)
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
            CouiText(text = title, kind = CouiTextKind.ItemTitle)
            summary?.let { text ->
                CouiText(
                    text = text,
                    kind = CouiTextKind.ItemSummary,
                    color = CouiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            trailing?.invoke()
            ChevronIcon(direction = ChevronDirection.End, color = CouiTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 开关行：整行可点，开关本身只做展示（拖拽关闭，避免点击与拖拽互相抢事件）。 */
@Composable
fun CouiSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Item(
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
        summary = summary?.let { text ->
            { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
        },
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
    )
}

/**
 * 下拉选择行：右侧显示当前值 + 上下双箭头，点击弹出 COUI 菜单。
 *
 * COUI [Menu] 是 Popup 实现，没有全屏黑遮罩。行本身仿 COUI 自己的 `TextFieldSelector` 自建：
 * `couiButtonFeedback(list = true, hoverLocked = expanded)`，点击时整行出浅蒙层，
 * 菜单展开期间蒙层保持不消失（与 COUI 演示页一致），关闭后随弹簧退去。
 */
@Composable
fun CouiDropdownRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    summary: String? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    val anchor = rememberCouiMenuAnchor()
    var expanded by remember { mutableStateOf(false) }
    val actualEnabled = enabled && items.isNotEmpty()
    val current = items.getOrNull(selectedIndex) ?: items.firstOrNull().orEmpty()
    val menuItems = remember(items, selectedIndex) {
        items.mapIndexed { index, text ->
            CouiMenuItem(value = index, text = text, selected = index == selectedIndex)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    // 按压态由原始指针驱动（对齐 COUI 2.3.0 OverlayDropdownPreference：BasicComponent 的
    // couiTouchFeedback 在按下即进入按压态，不等 clickable 的 PressInteraction）；
    // 抬手、被滚动消费的位移、移出控件矩形时退出。
    var pressed by remember { mutableStateOf(false) }
    val pressObserver = Modifier.pointerInput(actualEnabled) {
        if (!actualEnabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            pressed = true
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val consumedMove = change.pressed && change.isConsumed && change.position != change.previousPosition
                    val outside = change.position.x < 0f || change.position.y < 0f ||
                        change.position.x > size.width || change.position.y > size.height
                    if (!change.pressed || consumedMove || outside) break
                } while (true)
            } finally {
                pressed = false
            }
        }
    }
    val dark = CouiTheme.isDark
    // 按压与展开共用同一个蒙层进度：抬手瞬间 pressed → expanded 接续为真，进度不回退，
    // 不会出现「按压蒙层退去、展开蒙层补上」交叉时的闪一下。颜色取 COUI 列表按压同款。
    val maskProgress by animateFloatAsState(
        targetValue = if (actualEnabled && (pressed || expanded)) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 438.65f),
        label = "couiDropdownRowMask",
    )
    val pressTint = Color(if (dark) 0x33FFFFFF else 0x1F000000)

    Box(modifier = Modifier.couiMenuAnchor(anchor)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
                .then(pressObserver)
                .drawBehind {
                    if (maskProgress > 0f) {
                        drawRect(pressTint.copy(alpha = pressTint.alpha * maskProgress))
                    }
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = actualEnabled,
                    role = Role.DropdownList,
                ) {
                    // 走 anchor.open 才会把触点位置交给菜单，弹出位置跟着手指
                    anchor.open { expanded = true }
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
                CouiText(text = title, kind = CouiTextKind.ItemTitle)
                summary?.let { text ->
                    CouiText(
                        text = text,
                        kind = CouiTextKind.ItemSummary,
                        color = CouiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText(
                    text = current,
                    kind = CouiTextKind.ItemValue,
                    color = if (actualEnabled) {
                        CouiTheme.colorScheme.onSurfaceVariant
                    } else {
                        CouiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                )
                CouiArrowUpDownIcon(
                    color = if (actualEnabled) {
                        CouiTheme.colorScheme.onSurfaceVariant
                    } else {
                        CouiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        if (actualEnabled) {
            Menu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                items = menuItems,
                onItemClick = { item ->
                    expanded = false
                    onSelectedIndexChange(item.value)
                },
                anchor = anchor,
                showSelectionCheckmark = true,
            )
        }
    }
}

/**
 * 下拉行尾指示：COUI 正式版 `COUIIcons.Basic.ArrowUpDown` 1:1 路径
 * （14x24dp 视口，两条 1.4dp 圆头描边上下箭头，对应 ColorOS coui_pop_up_next_normal.xml）。
 */
@Composable
private fun CouiArrowUpDownIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 14.dp, height = 24.dp)) {
        val s = size.width / 14f
        val stroke = Stroke(width = 1.4f * s, cap = StrokeCap.Round)
        val up = Path().apply {
            moveTo(4.199f * s, 10f * s)
            lineTo(8.328f * s, 5.413f * s)
            cubicTo(8.526f * s, 5.192f * s, 8.872f * s, 5.192f * s, 9.071f * s, 5.413f * s)
            lineTo(13.199f * s, 10f * s)
        }
        val down = Path().apply {
            moveTo(13.199f * s, 14f * s)
            lineTo(9.071f * s, 18.587f * s)
            cubicTo(8.872f * s, 18.808f * s, 8.526f * s, 18.808f * s, 8.328f * s, 18.587f * s)
            lineTo(4.199f * s, 14f * s)
        }
        drawPath(path = up, color = color, style = stroke)
        drawPath(path = down, color = color, style = stroke)
    }
}

/** 滑杆行：标题行 + 下方滑杆（COUI 设置页里滑杆独占一行内容）。 */
@Composable
fun CouiSliderRow(
    title: String,
    summary: String? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    valueText: String? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = 16.dp,
                end = 16.dp,
                top = 10.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.padding(end = 12.dp)) {
                CouiText(text = title, kind = CouiTextKind.ItemTitle)
                summary?.let {
                    CouiText(
                        text = it,
                        kind = CouiTextKind.ItemSummary,
                        color = CouiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            valueText?.let {
                CouiText(
                    text = it,
                    kind = CouiTextKind.ItemValue,
                    color = CouiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Slider(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}

/**
 * 排序行：右侧一对上/下箭头按钮。
 * 用箭头而不是胶囊按钮：COUI 按钮最小高度 44dp，两个并排会把 48dp 行撑高、还会挤掉标题。
 */
@Composable
fun CouiReorderRow(
    title: String,
    summary: String? = null,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Item(
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
        summary = summary?.let { text ->
            { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
        },
        trailing = {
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
    val actionColor = if (enabled) {
        CouiTheme.colorScheme.accent
    } else {
        CouiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Item(
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
        summary = summary?.let { text ->
            { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
        },
        trailing = {
            Box(
                modifier = Modifier
                    .clickable(enabled = enabled, role = Role.Button, onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                CouiText(text = actionText, kind = CouiTextKind.ItemValue, color = actionColor)
            }
        },
    )
}

/** 只读信息行：左侧标题、右侧一行值，不可点击。 */
@Composable
fun CouiInfoRow(title: String, value: String) {
    Item(
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
        trailing = {
            CouiText(
                text = value,
                kind = CouiTextKind.ItemValue,
                color = CouiTheme.colorScheme.onSurfaceVariant,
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
    val color = if (enabled) {
        CouiTheme.colorScheme.accent
    } else {
        CouiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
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
