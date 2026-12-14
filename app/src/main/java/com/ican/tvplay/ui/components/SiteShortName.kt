package com.ican.tvplay.ui.components

/**
 * 站源显示名：返回完整站源名（仅 trim，不做任何截断/屏蔽），
 * 名称为空时回退 [fallback]（通常传 site.key）。
 *
 * 历史说明：早期会在 ┃｜| 等分隔符处截断、只显示分隔符前的短名，
 * 2026-12-14 按用户要求移除该屏蔽规则，所有位置恢复显示完整站源名。
 */
fun siteShortName(name: String, fallback: String = ""): String {
    return name.trim().ifBlank { fallback }
}
