package com.ican.tvplay.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.basic.SegmentButton
import io.github.suqi8.coui.kmp.basic.SegmentButtonDefaults

/**
 * COUI 胶囊分段按钮封装：供设置页「收藏同步」等场景使用。
 * 保留原有调用签名；内部对齐 COUI `SegmentButton` 默认规格（普通 40dp / Tiny 32dp），
 * 关闭材质效果与响应式宽度上限，保证弹窗内紧凑行与铺满宽度两种布局语义稳定。
 */
@Composable
fun SegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    compact: Boolean = false,
) {
    SegmentButton(
        items = labels,
        selectedIndex = selectedIndex,
        onSelectedIndexChange = onSelect,
        modifier = if (fillWidth) modifier.fillMaxWidth() else modifier,
        materialEffect = false,
        responsiveWidthEnabled = false,
        height = if (compact) SegmentButtonDefaults.HeightSmall else SegmentButtonDefaults.Height,
        padding = if (compact) SegmentButtonDefaults.PaddingSmall else SegmentButtonDefaults.Padding,
    )
}
