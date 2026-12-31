package com.ican.tvplay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.SearchBarDefaults
import io.github.suqi8.coui.kmp.effect.COUIMaterialEffect
import io.github.suqi8.coui.kmp.effect.COUIMaterialEffect.materialPanel
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.Search
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalContentColor

/**
 * COUI 原生胶囊搜索输入框（全局通用）。
 * 全圆角胶囊、左侧搜索图标、输入后右侧出现清除钮、IME 搜索键提交。
 * 外层包 CouiSettingsTheme 让配色跟随应用深浅主题。
 *
 * @param expanded 搜索页固定传 true（常驻展开态，无折叠逻辑）；首页假胶囊传 false + onClick。
 * @param onClick 非空时作为只读假输入框使用：视觉和配色与真实输入框一致，点击回调由外层处理，
 *   不聚焦、不弹键盘、不接收输入。
 */
@Composable
fun MiuixSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    enabled: Boolean = true,
    // 默认收起态：展开态每次重组都自动聚焦并弹键盘（擦掉小窗热恢复
    // 时搜索页重组 → 键盘把整页顶动）；收起态不聚焦，点击展开才弹键盘（对齐 fongmi）
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
    // COUI InputField 在 expanded 从 true 变 false 时会主动回调 onQueryChange("") 清空搜索词；
    // 本项目提交搜索词后需要保留 query 展示在结果页顶栏，因此搜索框一旦展开过且 query 非空，
    // 内部始终保持展开态，只让调用方通过 focusManager 收起焦点；用户点清除按钮仍可正常清空。
    val everExpanded = remember { booleanArrayOf(expanded) }
    if (expanded) everExpanded[0] = true
    val internalExpanded = expanded || (everExpanded[0] && query.isNotEmpty())
    CouiSettingsTheme {
        // COUITheme(colors = ...) 重载不提供 LocalContentColor，InputField 文字默认取它，深色下会保持黑色
        CompositionLocalProvider(LocalContentColor provides COUITheme.colorScheme.labelPrimary) {
            if (onClick != null) {
                val fakeInputColors = SearchBarDefaults.searchBarColors(
                    disabledLabelColor = COUITheme.colorScheme.labelSecondary,
                    disabledIconColor = COUITheme.colorScheme.labelSecondary,
                )
                Box(
                    modifier = modifier
                        .height(48.dp)
                        .tvCardEffect(
                            onClick = onClick,
                            shape = CircleShape,
                            focusedScale = 1.1f,
                            glow = false,
                        ),
                ) {
                    InputField(
                        query = query,
                        onQueryChange = {},
                        onSearch = {},
                        expanded = false,
                        onExpandedChange = {},
                        modifier = Modifier.fillMaxSize(),
                        label = label,
                        enabled = false,
                        material = false,
                        colors = fakeInputColors,
                    )
                }
            } else {
                InputField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSearch = onSearch,
                    expanded = internalExpanded,
                    onExpandedChange = onExpandedChange,
                    modifier = modifier.height(48.dp),
                    label = label,
                    enabled = enabled,
                )
            }
        }
    }
}

/**
 * 与 COUI InputField 同外观的搜索输入框，但改用 Compose 状态版 BasicTextField（TextFieldState）。
 * 旧版 String value 重载在点击改变光标位置时容易反复重建光标手柄；状态版同时方便把光标精确放到末尾。
 */
@Composable
fun CouiSearchInputField(
    state: TextFieldState,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    focusRequester: FocusRequester? = null,
) {
    CouiSettingsTheme {
        // COUITheme 重载不提供 LocalContentColor，输入文字默认取它
        CompositionLocalProvider(LocalContentColor provides COUITheme.colorScheme.labelPrimary) {
            val colors = SearchBarDefaults.searchBarColors()
            val material = LocalCOUIMaterialEffectEnabled.current
            val interactionSource = remember { MutableInteractionSource() }
            val clearInteractionSource = remember { MutableInteractionSource() }
            val shape = if (isSquircleEnabled()) {
                remember { SquircleShape(COUIRoundCorner.Full, COUIRoundCorner.CapsuleWeight) }
            } else {
                CircleShape
            }
            val textColor = LocalContentColor.current
            val inputTextStyle = COUITheme.textStyles.bodyXL
                .copy(fontSize = SearchBarDefaults.InputFieldFontSize)
                .copy(color = textColor)
            val labelStyle = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = SearchBarDefaults.InputFieldFontSize,
            )
            val cursorBrush = SolidColor(COUITheme.colorScheme.primary)
            val query = state.text.toString()
            val labelText = if (query.isEmpty()) label else ""
            val hintColor = colors.labelColor
            val fieldModifier = if (focusRequester != null) {
                modifier.height(48.dp).focusRequester(focusRequester)
            } else {
                modifier.height(48.dp)
            }
            BasicTextField(
                state = state,
                modifier = fieldModifier,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = inputTextStyle,
                cursorBrush = cursorBrush,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler { onSearch(state.text.toString()) },
                interactionSource = interactionSource,
                decorator = TextFieldDecorator { innerTextField ->
                    val panelModifier = if (material) {
                        Modifier.materialPanel(
                            interactionSource = interactionSource,
                            cornerRadius = COUIRoundCorner.Full,
                            // 输入框不能套按压缩放：点击已聚焦的输入框时光标手柄会随缩放层每帧重排而连闪
                            motionEnabled = false,
                            spotLightSuppressed = { false },
                            shadowProgress = { 1f },
                        )
                    } else {
                        Modifier.background(color = colors.backgroundColor, shape = shape)
                    }
                    Box(
                        modifier = panelModifier,
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = COUIIcons.Basic.Search,
                                contentDescription = null,
                                tint = colors.iconColor,
                                modifier = Modifier.padding(
                                    start = SearchBarDefaults.LeadingIconStartPadding,
                                    end = SearchBarDefaults.LeadingIconEndPadding,
                                ),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = SearchBarDefaults.EditTextEndGap)
                                    .heightIn(min = SearchBarDefaults.InputFieldMinHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (labelText.isNotEmpty()) {
                                    BasicText(
                                        text = labelText,
                                        style = labelStyle.copy(color = hintColor),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                innerTextField()
                            }
                            if (query.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(SearchBarDefaults.InnerButtonSize)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = clearInteractionSource,
                                            indication = null,
                                            onClick = onClear,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Canvas(modifier = Modifier.size(SearchBarDefaults.ClearButtonVisualSize)) {
                                        drawCircle(color = colors.clearIconColor)
                                        val half = 4.1.dp.toPx()
                                        val stroke = 1.6.dp.toPx()
                                        drawLine(
                                            color = Color.White,
                                            start = Offset(center.x - half, center.y - half),
                                            end = Offset(center.x + half, center.y + half),
                                            strokeWidth = stroke,
                                        )
                                        drawLine(
                                            color = Color.White,
                                            start = Offset(center.x - half, center.y + half),
                                            end = Offset(center.x + half, center.y - half),
                                            strokeWidth = stroke,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}