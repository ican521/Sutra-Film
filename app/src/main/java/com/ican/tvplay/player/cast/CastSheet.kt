package com.ican.tvplay.player.cast

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.theme.DangerRed
import com.ican.tvplay.ui.theme.DarkDialogRow
import com.ican.tvplay.ui.theme.DarkDialogRowText
import com.ican.tvplay.ui.theme.DarkOnSurface
import com.ican.tvplay.ui.theme.DarkOnSurfaceMuted
import com.ican.tvplay.ui.theme.DarkSurfaceVariant
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.SquircleShape

/**
 * 投屏设备弹窗（照蜂米 `ui/dialog/CastDialog` + `DeviceDialog` 的交互）：
 * 底部呼出、标题「投屏到设备」、局域网 DLNA 设备列表、正在投放态与失败文案。
 *
 * 竖屏详情页跟随主题，全屏播放页强制深色档（与其它播放页弹窗一致）。
 */
@Composable
fun CastSheet(
    show: Boolean,
    forceDark: Boolean,
    video: CastVideo?,
    onDismiss: () -> Unit,
    onCasted: (CastDevice) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val container = if (forceDark) DarkSurfaceVariant else scheme.surfaceContainer
    val titleColor = if (forceDark) DarkOnSurface else scheme.onBackground
    val rowFill = if (forceDark) DarkDialogRow else scheme.secondaryVariant
    val rowText = if (forceDark) DarkDialogRowText else scheme.onSecondaryVariant
    val maxDialogHeight = with(LocalConfiguration.current) { (screenHeightDp * 0.6f).dp }

    val devices by CastManager.devices.collectAsState()
    val searching by CastManager.searching.collectAsState()
    val pending by CastManager.pending.collectAsState()
    val error by CastManager.error.collectAsState()

    var denied by remember { mutableStateOf(false) }

    // Android 17+（SDK 37）访问局域网需要运行时授权，风米 requestLocalNetwork 同款门禁
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        denied = !granted
        if (granted) CastManager.start(context)
    }

    LaunchedEffect(show) {
        if (!show) {
            CastManager.stop(context)
            denied = false
            return@LaunchedEffect
        }
        val needsPermission = Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        else CastManager.start(context)
    }

    OverlayDialog(
        show = show,
        title = null,
        backgroundColor = container,
        renderInRootScaffold = true,
        largeScreen = false,
        onDismissRequest = onDismiss,
        outsideMargin = DpSize(Spacing.dialogContentMargin, 0.dp),
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight),
        ) {
            Text(
                text = "投屏到设备",
                style = MaterialTheme.typography.titleLarge,
                color = titleColor,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.dialogTitleGap),
            )
            Spacer(modifier = Modifier.height(Spacing.dialogTitleGap))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = Spacing.dialogContentMargin)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Spacing.dialogContentMargin),
                verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
            ) {
                val pendingDevice = pending
                when {
                    // 搜索被拒：给明确原因，不假装在搜
                    denied -> CastHint(
                        text = "没有局域网权限，搜不到投屏设备。可到系统设置里给本应用开启「附近的设备 / 本地网络」权限。",
                        color = DangerRed,
                    )
                    // 正在投放：与蜂米「正在投屏到 %1$s…」同位文案
                    pendingDevice != null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowFill, SquircleShape(Spacing.corner))
                            .padding(Spacing.dialogItemPadding),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = scheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "正在投屏到 ${pendingDevice.name}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = rowText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    devices.isEmpty() && searching -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.dialogItemPadding),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = scheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "正在搜索局域网内的电视…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = rowText,
                        )
                    }
                    devices.isEmpty() -> CastHint(
                        text = "没有找到可投屏设备。确认电视已开机、与本机连着同一个 Wi-Fi。",
                        color = if (forceDark) DarkOnSurfaceMuted else scheme.onSurfaceVariantSummary,
                    )
                    else -> devices.forEach { device ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    enabled = pendingDevice == null && video != null,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { video?.let { CastManager.cast(it, device) { onCasted(device) } } }
                                .background(rowFill, SquircleShape(Spacing.corner))
                                .padding(Spacing.dialogItemPadding),
                        ) {
                            Icon(
                                imageVector = AppIcons.Cast,
                                contentDescription = null,
                                tint = rowText,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = rowText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                error?.let { CastHint(text = it, color = DangerRed) }

                // 重新搜索（蜂米弹窗右上角 refresh 同义）：搜索中或投放中不重复触发
                if (pending == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { CastManager.refresh(context) }
                            .padding(Spacing.dialogItemPadding),
                    ) {
                        Text(
                            text = "重新搜索",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** 弹窗内的一行提示文案（搜索失败原因 / 空列表 / 投放失败） */
@Composable
private fun CastHint(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.dialogItemPadding),
    )
}
