package com.ican.tvplay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.basic.EmptyState as CouiEmptyState
import io.github.suqi8.coui.kmp.basic.EmptyStateSizeType
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 空页面占位：使用 COUI 原生 EmptyState（插图 + 主标题 + 副标题）。
 * [text] 由各页面传入作为主标题；[action] 可选，保留在底部追加操作入口的能力。
 */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    subtitle: String? = "还没有添加任何内容",
    sizeType: EmptyStateSizeType = EmptyStateSizeType.Auto,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 页面级空态不在 CouiSettingsTheme 内，COUITheme 缺省会退回浅色色板，深色模式下文字变黑不可见
        CouiSettingsTheme {
            CouiEmptyState(
                title = text,
                subtitle = subtitle,
                actionText = actionText,
                onActionClick = onActionClick,
                sizeType = sizeType,
                modifier = Modifier.fillMaxSize(),
                illustration = { EmptyIllustration() },
            )
        }
        if (action != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Spacing.sectionSpacing),
            ) {
                action()
            }
        }
    }
}

/** COUI 示例同款空状态占位插图：圆角托盘 + 两条短线。 */
@Composable
private fun EmptyIllustration(modifier: Modifier = Modifier) {
    val tray = COUITheme.colorScheme.secondaryContainer
    val line = COUITheme.colorScheme.labelTertiary
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tray,
            topLeft = Offset(w * 0.3f, h * 0.3f),
            size = Size(w * 0.4f, h * 0.45f),
            cornerRadius = CornerRadius(h * 0.06f),
        )
        drawLine(
            color = line,
            start = Offset(w * 0.38f, h * 0.45f),
            end = Offset(w * 0.62f, h * 0.45f),
            strokeWidth = h * 0.025f,
        )
        drawLine(
            color = line,
            start = Offset(w * 0.38f, h * 0.55f),
            end = Offset(w * 0.55f, h * 0.55f),
            strokeWidth = h * 0.025f,
        )
    }
}