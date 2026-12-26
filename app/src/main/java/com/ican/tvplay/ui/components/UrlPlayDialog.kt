package com.ican.tvplay.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.TextField

/**
 * 链接解析输入框（MIUIX 风格）：
 * 打开时自动读取剪贴板内容填入输入框，支持视频直链与 TVBox 剧集格式。
 * 通过 [show] 控制显隐，遮罩走 miuix OverlayDialog 自带 windowDim（瞬现瞬消）。
 */
@Composable
fun UrlPlayDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (text: String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    // 弹窗变为可见时自动粘贴剪贴板内容
    LaunchedEffect(show) {
        if (show) clipboard.getText()?.text?.let { input = it }
    }

    MiuixBottomSheetDialog(
        show = show,
        title = "链接解析播放",
        onDismiss = onDismiss,
    ) {
        TextField(
            value = input,
            onValueChange = { input = it },
            label = "粘贴视频链接或剧集文本…",
            useLabelAsPlaceholder = true,
            singleLine = false,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(top = Spacing.dialogTitleGap),
        ) {
            CouiActionButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.dialogButtonGap))
            CouiActionButton(
                text = "解析播放",
                onClick = { if (input.isNotBlank()) onConfirm(input) },
                modifier = Modifier.weight(1f),
                primary = true,
            )
        }
    }
}
