package com.ican.tvplay.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalContentColor

/**
 * 链接解析输入框（COUI 风格）：
 * 打开时自动读取剪贴板内容填入输入框，支持视频直链与 TVBox 剧集格式。
 * 通过 [show] 控制显隐，容器走 [CouiBottomSheetDialog]。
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

    CouiBottomSheetDialog(
        show = show,
        title = "链接解析播放",
        onDismiss = onDismiss,
    ) {
        // COUITheme(colors = ...) 重载不提供 LocalContentColor，TextField 文字默认取它，深色下会保持黑色
        CompositionLocalProvider(LocalContentColor provides COUITheme.colorScheme.labelPrimary) {
            TextField(
                value = input,
                onValueChange = { input = it },
                label = "粘贴视频链接或剧集文本…",
                useLabelAsPlaceholder = true,
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
