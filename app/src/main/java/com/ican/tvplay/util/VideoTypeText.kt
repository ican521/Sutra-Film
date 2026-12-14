package com.ican.tvplay.util

/**
 * 卡片副标题用的「类型」文案（对齐熊猫TV 卡片：标题下方一行，形如「动作 / 动画 / 奇幻」）。
 *
 * 站源的类型写法不统一，和播放页信息行同一套口径：
 * - 花卷类用「，」「,」，玩偶哥哥用半角空格（「国产动漫 古装 动画 剧情 情」），还有用「/」「|」「、」的；
 *   所以顿号、逗号、斜杠、竖线、空白全部当分隔符；
 * - 拆开后去空、去「未知」、去重；
 * - 碎片单字（「剧情 情」里的「情」）是源里被截断的重复标签，只要它出现在别的标签里就不单独显示，
 *   独立的单字类型照常保留；
 * - 项之间统一用「 / 」连接（比播放页的「/」多两侧空格，卡片里更好读）。
 *
 * 一条有效类型都没有时返回 null：调用方据此整条副标题不显示，而不是留一行空白或「未知」。
 */
fun videoTypeText(raw: String): String? {
    val tokens = raw
        .split(Regex("[、，,/／|]+|\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "未知" }
        .distinct()
    return tokens
        .filter { token ->
            token.length > 1 || tokens.none { other -> other != token && other.contains(token) }
        }
        .joinToString(" / ")
        .takeIf { it.isNotEmpty() }
}
