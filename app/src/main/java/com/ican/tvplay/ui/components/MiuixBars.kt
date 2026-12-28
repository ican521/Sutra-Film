package com.ican.tvplay.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.SearchBarDefaults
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