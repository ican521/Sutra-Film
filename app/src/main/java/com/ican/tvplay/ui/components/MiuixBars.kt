package com.ican.tvplay.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import io.github.suqi8.coui.kmp.basic.InputField

/**
 * COUI 原生胶囊搜索输入框（全局通用）。
 * 全圆角胶囊、左侧搜索图标、输入后右侧出现清除钮、IME 搜索键提交。
 * 外层包 CouiSettingsTheme 让配色跟随应用深浅主题。
 *
 * @param expanded 搜索页固定传 true（常驻展开态，无折叠逻辑）；首页假胶囊传 false + enabled=false。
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
) {
    CouiSettingsTheme {
        InputField(
            query = query,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            modifier = modifier,
            label = label,
            enabled = enabled,
        )
    }
}