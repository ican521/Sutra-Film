package com.ican.tvplay.ui.coui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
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

/** 纯跳转型行：标题 + 可选副标题 + 右侧箭头。 */
@Composable
fun CouiArrowRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Item(
        title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
        summary = summary?.let { text ->
            { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
        },
        trailing = { ChevronIcon(direction = ChevronDirection.End, color = CouiTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
        enabled = enabled,
    )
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
 * 下拉选择行：右侧显示当前值 + 下箭头，点击弹出 COUI 菜单。
 *
 * COUI [Menu] 是 Popup 实现，没有全屏黑遮罩，只保留该行自身的按压态，正好对上原生的观感。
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

    Box(modifier = Modifier.couiMenuAnchor(anchor)) {
        Item(
            title = { CouiText(text = title, kind = CouiTextKind.ItemTitle) },
            summary = summary?.let { text ->
                { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = CouiTheme.colorScheme.onSurfaceVariant) }
            },
            trailing = {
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
                    ChevronIcon(
                        direction = ChevronDirection.Bottom,
                        color = CouiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            },
            onClick = {
                if (actualEnabled) {
                    // 走 anchor.open 才会把触点位置交给菜单，弹出位置跟着手指
                    anchor.open { expanded = true }
                }
            },
            enabled = actualEnabled,
        )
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

private enum class ChevronDirection { End, Bottom }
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
            }
        }
        drawPath(path = path, color = color, style = Stroke(width = stroke))
    }
}
