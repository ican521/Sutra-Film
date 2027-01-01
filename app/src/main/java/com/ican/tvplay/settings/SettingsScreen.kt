package com.ican.tvplay.ui.settings

import com.ican.tvplay.ui.components.barContainerColor

import android.widget.Toast
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.ican.tvplay.BuildConfig
import com.ican.tvplay.data.HomeLayoutSize
import com.ican.tvplay.data.ThemeMode
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.ui.CollectionViewModel
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.ArcStretchSpinner
import com.ican.tvplay.ui.components.CouiActionButton
import com.ican.tvplay.ui.components.CouiBottomSheetDialog
import com.ican.tvplay.ui.components.CouiConfirmDialog
import com.ican.tvplay.ui.components.PlainSegmentSelector
import com.ican.tvplay.ui.components.couiCardClip
import com.ican.tvplay.ui.components.couiCardSurface
import com.ican.tvplay.ui.components.defaultPosterColumns
import com.ican.tvplay.ui.components.defaultWideColumns
import com.ican.tvplay.ui.coui.CouiArrowRow
import com.ican.tvplay.ui.coui.CouiDropdownRow
import com.ican.tvplay.ui.coui.CouiTopBarGlow
import com.ican.tvplay.ui.coui.CouiSettingsDivider
import com.ican.tvplay.ui.coui.CouiSettingsGroup
import com.ican.tvplay.ui.components.EmptyState
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.CouiTopBarGlowExtraHeight
import com.ican.tvplay.ui.coui.CouiSwitchRow
import com.ican.tvplay.ui.coui.rememberCouiRowMaskHold
import io.github.suqi8.coui.kmp.utils.couiTouchFeedback
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.EmptyStateSizeType
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.Close
import io.github.suqi8.coui.kmp.icon.basic.Reset
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.Spacing
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.Icon

@Composable
private fun rememberCouiBackdrop(enabled: Boolean, backgroundColor: Color): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = backgroundColor)
}

/** 设置首页固定顶栏：52dp 栏高 + 垂直居中标题（沿用原 24dp 字号），无返回按钮、不折叠 */
@Composable
private fun SettingsHomeTopBar(
    title: String,
    color: Color,
    fontSize: TextUnit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(color)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .height(52.dp),
    ) {
        val windowHeightPx = LocalWindowInfo.current.containerSize.height
        val windowHeight = with(LocalDensity.current) { windowHeightPx.toDp() }
        val horizontalPadding = TopAppBarDefaults.horizontalPadding(maxWidth, windowHeight)
        androidx.compose.material3.Text(
            text = title,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = horizontalPadding),
            color = MiuixTheme.colorScheme.onBackground,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            style = COUITheme.textStyles.bodyXL.copy(
                lineHeight = TextUnit.Unspecified,
                lineHeightStyle = null,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}

@Composable
fun SettingsScreen(
    onPersonalizationClick: () -> Unit = {},
    onPlaybackSettingsClick: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    val viewModel = appViewModel { SettingsViewModel(this) }
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val favoriteUpdatePeriod by viewModel.favoriteUpdatePeriod.collectAsStateWithLifecycle()
    val favoriteUpdatePopupMode by viewModel.favoriteUpdatePopupMode.collectAsStateWithLifecycle()
    // 底栏入口自定义：历史按钮移到底栏
    val bottomBarHistory by viewModel.bottomBarHistory.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    // 首页列数自定义（null = 默认自动）：横屏 / 竖屏各自一套
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val wideColumnsLand by viewModel.wideColumnsLandscape.collectAsStateWithLifecycle()
    val wideColumnsPort by viewModel.wideColumnsPortrait.collectAsStateWithLifecycle()
    val configUrl by viewModel.configUrl.collectAsStateWithLifecycle()
    // 接口配置历史（最近成功加载过的链接，最新置顶）
    val configUrlHistory by viewModel.configUrlHistory.collectAsStateWithLifecycle()
    val siteName by viewModel.siteName.collectAsStateWithLifecycle()
    val currentSiteKey by viewModel.currentSiteKey.collectAsStateWithLifecycle()
    val siteToggleVersion by viewModel.siteToggleVersion.collectAsStateWithLifecycle()
    // 检查更新开关（默认开；关掉后启动不再请求更新信息）
    val checkUpdateEnabled by viewModel.checkUpdateEnabled.collectAsStateWithLifecycle()
    var showConfigDialog by remember { mutableStateOf(false) }
    // 配置加载中：确认后弹不可取消的加载框，加载完再给成功 / 失败提示
    var configBusy by remember { mutableStateOf(false) }
    var showSiteDialog by remember { mutableStateOf(false) }
    // 收藏同步弹窗（从收藏页迁移：局域网设备列表 + 双向/上传/下载模式）
    var showSyncDialog by remember { mutableStateOf(false) }
    // 4 个底部弹窗行的按压蒙层保持状态：弹窗完全收回（onHidden）后才 release
    val configMaskHold = rememberCouiRowMaskHold()
    val siteMaskHold = rememberCouiRowMaskHold()
    val restoreMaskHold = rememberCouiRowMaskHold()
    val syncMaskHold = rememberCouiRowMaskHold()
    // 恢复数据前先暂存来源（本地文件 / SAF uri）+ 解析出的摘要，二次确认后再执行
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingRestoreFile by remember { mutableStateOf<java.io.File?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<com.ican.tvplay.data.BackupManager.BackupSummary?>(null) }
    // 本地备份列表弹窗（/sdcard/鼠条备份）
    var showRestoreList by remember { mutableStateOf(false) }
    var restoreList by remember { mutableStateOf<List<com.ican.tvplay.data.BackupManager.LocalBackup>>(emptyList()) }
    // 长按备份项要删除的目标（弹确认框，确认后才真删）
    var deleteTarget by remember { mutableStateOf<com.ican.tvplay.data.BackupManager.LocalBackup?>(null) }
    // 备份/恢复进行中：按钮文案跟着变、点击不再响应，避免大库时连点触发两次并发恢复
    var backupBusy by remember { mutableStateOf(false) }
    var restoreBusy by remember { mutableStateOf(false) }
    var siteList by remember { mutableStateOf<List<TvBoxSite>>(emptyList()) }
    LaunchedEffect(showSiteDialog) {
        if (showSiteDialog) siteList = viewModel.listSites()
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 备份与恢复：本地固定目录 + SAF（仅「从文件选择」导入）
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        // 不立即恢复：先解析摘要、再弹二次确认，避免误选文件直接清空收藏/历史
        uri?.let {
            scope.launch {
                pendingRestoreFile = null
                pendingRestoreSummary = com.ican.tvplay.data.BackupManager.peek(context, it)
                pendingRestoreUri = it
            }
        }
    }
    // 「所有文件访问」授权页（写 /sdcard/鼠条备份 需要；Manifest 已声明，设备上默认未授予）
    val storagePermLauncher = rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { /* 回到设置页后用户再点一次备份/恢复 */ }

    fun requestStorageAccess() {
        val ok = runCatching {
            storagePermLauncher.launch(
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}"),
                ),
            )
        }.isSuccess
        if (!ok) {
            runCatching {
                storagePermLauncher.launch(
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            }
        }
    }

    // 固定 COUI 顶栏：与二级页同为 52dp 栏高，标题保留 24dp 字号、在栏内垂直居中、不随滚动折叠。
    // 顶部渐进模糊按当前 52dp 栏体对齐，并带 COUI 原生 24dp 溢出渐隐带，
    // 透明端落在栏底下方 24dp。
    val barColor = barContainerColor()
    val isDark = LocalDarkTheme.current
    val listState = rememberLazyListState()
    val couiBackdrop = rememberCouiBackdrop(true, barColor)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val glowHeight = statusBarTop + 52.dp + CouiTopBarGlowExtraHeight
    // 设置首页标题字号：沿用 24dp（按密度转 sp，不跟字体缩放）
    val settingsTitleFontSize = with(LocalDensity.current) { 24.dp.toSp() }
    val glowScrollOffsetPx: () -> Float = {
        if (listState.firstVisibleItemIndex > 0) {
            Float.MAX_VALUE
        } else {
            listState.firstVisibleItemScrollOffset.toFloat()
        }
    }

    CouiSettingsTheme {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            CouiSettingsTheme {
                if (couiBackdrop != null) {
                    Layout(
                        content = {
                            CouiTopBarGlow(
                                backdrop = couiBackdrop,
                                scrollOffsetPx = glowScrollOffsetPx,
                                isDark = isDark,
                                baseColor = barColor,
                            )
                            SettingsHomeTopBar(
                                title = "设置",
                                color = Color.Transparent,
                                fontSize = settingsTitleFontSize,
                            )
                        },
                    ) { measurables, constraints ->
                        val glowPlaceable = measurables.first().measure(
                            Constraints.fixed(constraints.maxWidth, glowHeight.roundToPx()),
                        )
                        val barPlaceable = measurables.last().measure(constraints)
                        layout(barPlaceable.width, barPlaceable.height) {
                            glowPlaceable.placeRelative(0, 0)
                            barPlaceable.placeRelative(0, 0)
                        }
                    }
                } else {
                    SettingsHomeTopBar(
                        title = "设置",
                        color = barColor,
                        fontSize = settingsTitleFontSize,
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier.then(
                if (couiBackdrop != null) Modifier.layerBackdrop(couiBackdrop) else Modifier,
            ),
        ) {
        // 设置内容整体走 COUI 组件（分组卡自带左右 16dp 外边距与组间距，故这里只留上下）
        CouiSettingsTheme(popupBackdrop = couiBackdrop) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = Spacing.bottomBarInset,
            ),
            verticalArrangement = Arrangement.Top,
        ) {
        item {
        CouiSettingsGroup(topSpacing = 0.dp) {
            CouiArrowRow(
                title = "接口配置",
                summary = configUrl.ifEmpty { "未设置" },
                maskHold = configMaskHold,
                onClick = {
                    configMaskHold.hold()
                    showConfigDialog = true
                },
            )
            CouiSettingsDivider()
            CouiArrowRow(
                title = "首页站源",
                summary = siteName,
                maskHold = siteMaskHold,
                onClick = {
                    siteMaskHold.hold()
                    showSiteDialog = true
                },
            )
        }
        }

        item {
            CouiSettingsGroup {
                CouiArrowRow(
                    title = "个性化定制",
                    summary = "主题色、模糊与液态玻璃、底栏入口、卡片列数",
                    holdMaskOnNav = true,
                    onClick = onPersonalizationClick,
                )
                CouiSettingsDivider()
                CouiDropdownRow(
                    title = "主题模式",
                    items = listOf("跟随系统", "浅色", "深色"),
                    selectedIndex = when (themeMode) {
                        ThemeMode.SYSTEM -> 0
                        ThemeMode.LIGHT -> 1
                        ThemeMode.DARK -> 2
                    },
                    onSelectedIndexChange = { index ->
                        viewModel.setThemeMode(
                            when (index) {
                                0 -> ThemeMode.SYSTEM
                                1 -> ThemeMode.LIGHT
                                else -> ThemeMode.DARK
                            },
                        )
                    },
                )
            }
        }

        item {
            CouiSettingsGroup {
                // 追番更新检测：查收藏剧集所有线路里的最新集号，判断是否还有没看到的最新一集
                // 下标 → 存储值：关闭=3 / 每次启动=0 / 每天=1 / 每周=2（沿用旧值的含义）
                val periodValues = listOf(3, 0, 1, 2)
                CouiDropdownRow(
                    title = "追番更新检测",
                    summary = "检测收藏视频是否看到最新一集",
                    items = listOf("关闭", "每次启动", "每天", "每周"),
                    selectedIndex = periodValues.indexOf(favoriteUpdatePeriod).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        viewModel.setFavoriteUpdatePeriod(periodValues[index])
                    },
                )
                CouiSettingsDivider()
                // 追番更新弹窗：内容来自「追番更新」里为每部剧设置的周几，只在当天弹；这里控制频率
                // 下标 → 存储值：关闭=0 / 每次启动=2 / 每天=1
                // 更新检测关闭（=3）时，弹窗没有数据来源，这一项置灰不可点
                val popupModes = listOf(0, 2, 1)
                val updateCheckOff = favoriteUpdatePeriod == 3
                CouiDropdownRow(
                    title = "追番更新弹窗",
                    summary = if (updateCheckOff) {
                        "追番更新检测已关闭，弹窗不会触发"
                    } else {
                        "提醒当天更新了哪些视频（更新日在追番更新页设置）"
                    },
                    enabled = !updateCheckOff,
                    items = listOf("关闭", "每次启动", "每天"),
                    selectedIndex = popupModes.indexOf(favoriteUpdatePopupMode).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        viewModel.setFavoriteUpdatePopupMode(popupModes[index])
                    },
                )
            }
        }

        item {
            CouiSettingsGroup {
                CouiArrowRow(
                    title = "播放设置",
                    summary = "渲染、后台播放、预加载与缓存",
                    holdMaskOnNav = true,
                    onClick = onPlaybackSettingsClick,
                )
            }
        }

        item {
        CouiSettingsGroup {
            CouiArrowRow(
                title = "备份数据",
                summary = "保存到 /sdcard/鼠条备份（含每日自动备份、恢复前快照）",
                onClick = {
                    if (!backupBusy) {
                        if (!com.ican.tvplay.data.BackupManager.storageReady()) {
                            requestStorageAccess()
                            Toast.makeText(
                                context,
                                "需要「所有文件访问」权限才能写入 鼠条备份目录",
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            backupBusy = true
                            scope.launch {
                                val file = com.ican.tvplay.data.BackupManager.backupToLocal(context)
                                backupBusy = false
                                Toast.makeText(
                                    context,
                                    if (file != null) "已备份到 ${file.absolutePath}"
                                    else "备份失败（检查存储权限或空间）",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    }
                },
            )
            CouiSettingsDivider()
            CouiArrowRow(
                title = "恢复数据",
                summary = "从本机备份列表选择，或从文件导入",
                maskHold = restoreMaskHold,
                onClick = {
                    if (!restoreBusy) {
                        restoreMaskHold.hold()
                        restoreList = com.ican.tvplay.data.BackupManager.listLocalBackups()
                        showRestoreList = true
                    }
                },
            )
            CouiSettingsDivider()
            CouiArrowRow(
                title = "收藏同步",
                summary = "局域网设备间同步收藏（双向/上传/下载）",
                maskHold = syncMaskHold,
                onClick = {
                    syncMaskHold.hold()
                    showSyncDialog = true
                },
            )
        }
        }

        item {
        CouiSettingsGroup {
            CouiSwitchRow(
                title = "检查更新",
                summary = if (checkUpdateEnabled) {
                    "启动时检测 GitHub 上的新版本，有更新时弹窗提示"
                } else {
                    "已关闭，启动时不会连接 GitHub 检测更新"
                },
                checked = checkUpdateEnabled,
                onCheckedChange = { viewModel.setCheckUpdateEnabled(it) },
            )
            CouiSettingsDivider()
            CouiArrowRow(
                title = "GitHub项目地址",
                summary = "https://github.com/ican521/Sutra-Film",
                onClick = { openLink(context, "https://github.com/ican521/Sutra-Film") },
            )
            CouiSettingsDivider()
            CouiInfoRow("应用名称", stringResource(com.ican.tvplay.R.string.app_name))
            CouiSettingsDivider()
            CouiInfoRow("版本", BuildConfig.VERSION_NAME)
        }
        }
        }
        }
        }
    }
    }

    ConfigImportDialog(
        show = showConfigDialog,
        initialUrl = configUrl,
        // 正在使用的那条不出现在历史里（它已经在输入框），切走之后会重新出现
        history = configUrlHistory.filter { it != configUrl.trim() },
        onDeleteHistory = { viewModel.removeConfigUrlHistory(it) },
        onHideStart = { configMaskHold.release() },
        onConfirm = {
            // 对标 fongmi：确认即加载，加载框挡住期间给出成功 / 失败结果，不再只弹「已保存」
            showConfigDialog = false
            configBusy = true
            scope.launch {
                val ok = runCatching { viewModel.setConfigUrl(it) }.getOrDefault(false)
                configBusy = false
                Toast.makeText(
                    context,
                    if (ok) "配置加载成功" else "配置加载失败，已保留原配置",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        },
        onDismiss = { showConfigDialog = false },
    )

    // 加载中：不可取消（点遮罩 / 返回键都无效），避免用户以为已经保存好而离开
    CouiBottomSheetDialog(
        show = configBusy,
        title = "正在加载配置",
        onDismiss = {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArcStretchSpinner(size = 22.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "正在读取站点与分类，请稍候…",
                color = MiuixTheme.colorScheme.onBackground,
            )
        }
    }

    com.ican.tvplay.ui.home.SitePickerDialog(
        show = showSiteDialog,
        sites = siteList,
        currentKey = currentSiteKey,
        onSelect = { site ->
            viewModel.switchSite(site.key)
            showSiteDialog = false
        },
        onDismiss = { showSiteDialog = false },
        onHideStart = { siteMaskHold.release() },
        isSearchable = { viewModel.isSiteSearchable(it) },
        isChangeable = { viewModel.isSiteChangeable(it) },
        onToggleSearchable = { viewModel.toggleSiteSearchable(it) },
        onToggleChangeable = { viewModel.toggleSiteChangeable(it) },
        toggleVersion = siteToggleVersion,
    )

    // 收藏同步弹窗（由收藏页整体迁移至此）
    FavoriteSyncDialog(
        show = showSyncDialog,
        onDismiss = { showSyncDialog = false },
        onHideStart = { syncMaskHold.release() },
    )

    // 本地备份列表：先选文件，再走同一个摘要确认弹窗
    val backupTimeFmt = remember { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()) }
    fun sizeText(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(java.util.Locale.US, bytes / 1048576f)
        bytes >= 1024 -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }
    CouiBottomSheetDialog(
        show = showRestoreList,
        title = "选择备份",
        onDismiss = { showRestoreList = false },
        onHideStart = { restoreMaskHold.release() },
    ) {
        val storageReady = com.ican.tvplay.data.BackupManager.storageReady()
        if (restoreList.isEmpty()) {
            EmptyState(
                text = if (storageReady) "还没有备份文件" else "无法读取本机备份",
                subtitle = if (storageReady) "「鼠条备份」里还没有备份文件"
                else "需要「所有文件访问」权限才能读取本机备份",
                sizeType = EmptyStateSizeType.Small,
                actionText = if (storageReady) null else "去授权",
                onActionClick = if (storageReady) null else ({ requestStorageAccess() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                restoreList.forEach { item ->
                    BasicComponent(
                        title = when {
                            item.auto -> "自动快照"
                            item.daily -> "每日备份"
                            else -> "手动备份"
                        } + " · " + backupTimeFmt.format(java.util.Date(item.modified)),
                        summary = sizeText(item.sizeBytes) + " · " + item.file.name,
                        onClick = {
                            showRestoreList = false
                            scope.launch {
                                // 先读出摘要再打开确认框，避免出现「摘要加载中」的误报
                                val summary = com.ican.tvplay.data.BackupManager.peekFile(item.file)
                                pendingRestoreUri = null
                                pendingRestoreFile = item.file
                                pendingRestoreSummary = summary
                            }
                        },
                        endActions = {
                            // COUI BasicComponent 没有 onLongClick，删除入口放行尾图标
                            IconButton(onClick = { deleteTarget = item }, material = false) {
                                CouiIcon(
                                    imageVector = COUIIcons.Basic.Close,
                                    contentDescription = "删除备份",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
        CouiActionButton(
            text = "从文件选择…",
            onClick = {
                showRestoreList = false
                restoreLauncher.launch(
                    arrayOf("application/json", "application/octet-stream", "text/plain"),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }

    // 备份项长按删除：二次确认，删完刷新列表
    CouiConfirmDialog(
        show = deleteTarget != null,
        title = "删除备份",
        content = "确定删除「${deleteTarget?.file?.name.orEmpty()}」？删除后无法恢复。",
        confirmText = "删除",
        danger = true,
        onConfirm = {
            val target = deleteTarget
            deleteTarget = null
            if (target != null) {
                val ok = runCatching { target.file.delete() }.getOrDefault(false)
                restoreList = com.ican.tvplay.data.BackupManager.listLocalBackups()
                Toast.makeText(context, if (ok) "已删除" else "删除失败", Toast.LENGTH_SHORT).show()
            }
        },
        onDismiss = { deleteTarget = null },
    )

    // 恢复数据二次确认：先展示备份摘要（时间/配置/条数），确认后才清空并覆盖当前数据
    val pendingRestore = pendingRestoreUri != null || pendingRestoreFile != null
    val restoreSummaryText = remember(pendingRestore, pendingRestoreSummary) {
        val s = pendingRestoreSummary
        buildString {
            if (pendingRestore && s == null) {
                append("无法读取该文件的备份信息（可能不是本 App 的备份或文件已损坏）。\n\n")
            } else if (s != null) {
                val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(s.timestamp))
                append("备份时间：$time\n")
                if (s.configUrl.isNotBlank()) append("配置：${s.configUrl}\n")
                append("收藏 ${s.favoriteCount} 条 · 历史 ${s.historyCount} 条\n")
                if (s.version > com.ican.tvplay.data.BackupManager.CURRENT_VERSION) {
                    append("版本 ${s.version} 高于当前支持版本，恢复会被拒绝。\n")
                } else if (s.favoriteCount == 0 && s.historyCount == 0) {
                    append("该备份不含收藏与历史，恢复后这两项会被清空。\n")
                }
                append("\n")
            }
            append("将用备份覆盖当前的设置、收藏和历史，原有数据会被清空且无法恢复。")
        }
    }
    CouiConfirmDialog(
        show = pendingRestore,
        title = "恢复数据",
        content = restoreSummaryText,
        confirmText = "恢复",
        danger = true,
        // 摘要读不出来（不是本 App 备份/文件损坏）或版本高于当前支持时，直接禁用「恢复」
        confirmEnabled = pendingRestoreSummary?.let {
            it.version <= com.ican.tvplay.data.BackupManager.CURRENT_VERSION
        } ?: false,
        onConfirm = {
            val uri = pendingRestoreUri
            val file = pendingRestoreFile
            pendingRestoreUri = null
            pendingRestoreFile = null
            pendingRestoreSummary = null
            if (uri != null || file != null) {
                restoreBusy = true
                scope.launch {
                    // 恢复前自动快照一份（失败不阻断恢复，只提示）
                    val snapshot = com.ican.tvplay.data.BackupManager.autoSnapshot(context)
                    val result = if (file != null) {
                        com.ican.tvplay.data.BackupManager.restoreFile(context, file)
                    } else {
                        com.ican.tvplay.data.BackupManager.restore(context, uri!!)
                    }
                    restoreBusy = false
                    if (result is com.ican.tvplay.data.BackupManager.RestoreResult.Success) {
                        // fongmi 同款：恢复成功后立即重载配置与设置，无需重启 APP
                        viewModel.applyRestoredBackup()
                    }
                    val message = when (result) {
                        com.ican.tvplay.data.BackupManager.RestoreResult.Success -> "恢复成功"
                        com.ican.tvplay.data.BackupManager.RestoreResult.Empty -> "该备份是空的，已取消恢复"
                        com.ican.tvplay.data.BackupManager.RestoreResult.VersionTooNew -> "备份来自更新版本，无法恢复"
                        com.ican.tvplay.data.BackupManager.RestoreResult.TooLarge -> "备份文件过大，无法读取"
                        com.ican.tvplay.data.BackupManager.RestoreResult.Invalid -> "备份文件无法读取或已损坏"
                    }
                    val suffix = if (snapshot == null) "（恢复前快照失败）" else ""
                    Toast.makeText(context, message + suffix, Toast.LENGTH_LONG).show()
                }
            }
        },
        onDismiss = {
            pendingRestoreUri = null
            pendingRestoreFile = null
            pendingRestoreSummary = null
        },
    )
}

@Composable
private fun CouiInfoRow(label: String, value: String) {
    com.ican.tvplay.ui.coui.CouiInfoRow(title = label, value = value)
}

/** 用系统默认方式打开外部链接：有对应 App（如酷安注册了 App Link）则跳 App，否则浏览器 */
private fun openLink(context: android.content.Context, url: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
    try {
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        Toast.makeText(context, "没有可打开该链接的应用", Toast.LENGTH_SHORT).show()
    }
}

/** 导入配置对话框：COUI 底部弹窗 + TextField，保留原有配置导入结构。
 *  通过 [show] 控制显隐，内部处理进入/退出动画。 */
@Composable
private fun ConfigImportDialog(
    show: Boolean,
    initialUrl: String,
    history: List<String>,
    onDeleteHistory: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    onHideStart: () -> Unit = {},
) {
    var url by remember { mutableStateOf(initialUrl) }
    // 每次打开都用「当前接口配置」重置输入框：弹窗的 compose 不会被销毁，
    // 否则上次点历史回填/手输的内容会残留，看起来像是没切过来
    LaunchedEffect(show) {
        if (show) url = initialUrl
    }
    CouiBottomSheetDialog(
        show = show,
        title = "导入配置",
        onDismiss = onDismiss,
        onHideStart = onHideStart,
    ) {
        top.yukonga.miuix.kmp.basic.TextField(
            value = url,
            onValueChange = { url = it },
            label = "输入配置链接（http/https）…",
            useLabelAsPlaceholder = true,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // 历史配置：只放加载成功过的链接（失败的不入历史）。点整行 = 回填到输入框，
        // 右侧圆形叉按钮删除单条；列表超高内部滚动，不把弹窗顶出屏幕
        if (history.isNotEmpty()) {
            Text(
                text = "历史配置",
                style = MaterialTheme.typography.bodyMedium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = Spacing.dialogTitleGap),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 208.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                history.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = item,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .weight(1f)
                                // 缩小版搜索框：按压水波纹裁成 COUI 超椭圆圆角（底色沿用默认按压反馈，不改色），
                                // 靠左右 12dp 内衬让高亮区域像一个小输入框，而不是整条方形高亮
                                .couiCardClip(Spacing.corner)
                                .clickable { url = item }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { onDeleteHistory(item) }, material = false) {
                            CouiIcon(
                                imageVector = COUIIcons.Basic.Close,
                                contentDescription = "删除这条历史",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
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
                text = "确认",
                onClick = { onConfirm(url) },
                modifier = Modifier.weight(1f),
                primary = true,
            )
        }
    }
}

/**
 * 收藏同步弹窗（由收藏页顶栏云同步按钮整体迁移至此）：
 * 照搬 fongmi SyncDialog——标题 + 模式切换 + 刷新 + 设备列表；
 * 点设备按当前模式同步，长按且模式非双向时强制同步（接收端先清空再写入）。
 * 与其他弹窗统一：miuix OverlayDialog（根宿主渲染 + 库自带 windowDim 遮罩）。
 */
@Composable
private fun FavoriteSyncDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onHideStart: () -> Unit = {},
) {
    val viewModel = appViewModel { CollectionViewModel(this) }
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val syncMode by viewModel.syncMode.collectAsStateWithLifecycle()
    var scanning by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 打开同步弹窗：无历史设备时自动扫描（fongmi SyncDialog.getDevice）
    LaunchedEffect(show) {
        if (show && devices.isEmpty() && !scanning) {
            scanning = true
            viewModel.rescanDevices(context)
            scanning = false
        }
    }

    CouiBottomSheetDialog(
        show = show,
        title = "选择设备",
        onDismiss = onDismiss,
        onHideStart = onHideStart,
    ) {
            // 操作行：模式分段按钮（左）| 重新扫描（右）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 同步模式分段按钮：双向 / 上传 / 下载，普通胶囊样式（外轨道固定，仅指示器跟手拖动吸附）
                PlainSegmentSelector(
                    items = listOf("双向", "上传", "下载"),
                    selectedIndex = when (syncMode) {
                        com.ican.tvplay.data.FavoriteSync.MODE_TWO_WAY -> 0
                        com.ican.tvplay.data.FavoriteSync.MODE_UPLOAD -> 1
                        else -> 2
                    },
                    onSelectedIndexChange = { index ->
                        viewModel.setSyncMode(
                            when (index) {
                                0 -> com.ican.tvplay.data.FavoriteSync.MODE_TWO_WAY
                                1 -> com.ican.tvplay.data.FavoriteSync.MODE_UPLOAD
                                else -> com.ican.tvplay.data.FavoriteSync.MODE_DOWNLOAD
                            },
                        )
                    },
                    compact = true,
                    fillWidth = false,
                )
                Spacer(modifier = Modifier.width(Spacing.titleContentGap))
                IconButton(
                    onClick = {
                        if (!scanning) {
                            scope.launch {
                                scanning = true
                                viewModel.rescanDevices(context)
                                scanning = false
                            }
                        }
                    },
                    material = false,
                ) {
                    CouiIcon(
                        imageVector = COUIIcons.Basic.Reset,
                        contentDescription = "重新扫描",
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.dialogTitleGap))

            when {
                scanning && devices.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.deviceListEmptyPaddingV),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArcStretchSpinner(
                            size = 20.dp,
                            strokeWidth = 1.5.dp,
                            color = MiuixTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(Spacing.titleContentGap))
                        Text(
                            "正在扫描局域网设备…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                devices.isEmpty() -> {
                    EmptyState(
                        text = "未发现设备",
                        subtitle = "请确保其他设备已打开本应用",
                        sizeType = EmptyStateSizeType.Small,
                        actionText = "重新扫描",
                        onActionClick = {
                            if (!scanning) {
                                scope.launch {
                                    scanning = true
                                    viewModel.rescanDevices(context)
                                    scanning = false
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                    )
                }
                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                    ) {
                        devices.forEach { device ->
                            val interactionSource = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .couiCardSurface(
                                        // 与站源选择列表的未选中项同色（secondaryVariant：深 #434343 / 浅 #F0F0F0）
                                        MiuixTheme.colorScheme.secondaryVariant,
                                    )
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                    ) {
                                        // fongmi SyncDialog.onItemClick
                                        scope.launch {
                                            val ok = com.ican.tvplay.data.FavoriteSync
                                                .send(context, device, syncMode, false)
                                            android.widget.Toast.makeText(
                                                context,
                                                if (ok) "已发送到 ${device.name}" else "发送失败",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                            if (ok) onDismiss()
                                        }
                                    }
                                    .couiTouchFeedback(interactionSource)
                                    // 列表项内边距统一 16dp
                                    .padding(Spacing.dialogItemPadding),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 设备类型图标（fongmi adapter_device：type）
                                Icon(
                                    imageVector = if (device.type == 0) AppIcons.Tv else AppIcons.Phone,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = device.ip,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
}

/**
 * 「普通卡片列数」/「宽卡列数」的候选列表：首项固定「默认」（自动按屏幕宽度算），
 * 其余为默认值上下各 3 档，最小 2 列；已存值若不在该区间也并进来，避免下拉显示「默认」但其实仍生效。
 */
internal fun columnOptions(default: Int, current: Int?): List<String> {
    val from = (default - 3).coerceAtLeast(2)
    val to = default + 3
    val values = (from..to).toMutableSet()
    current?.let { values.add(it) }
    return listOf("默认") + values.sorted().map { it.toString() }
}


