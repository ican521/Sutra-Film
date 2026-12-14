package com.ican.tvplay.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ican.tvplay.BuildConfig
import com.ican.tvplay.data.AppUpdateChecker
import com.ican.tvplay.data.AppUpdateInfo
import com.ican.tvplay.data.FavoriteUpdateItem
import com.ican.tvplay.ui.collection.FavoritesScreen
import com.ican.tvplay.ui.collection.HistoryScreen
import com.ican.tvplay.ui.collection.RecordsScreen
import com.ican.tvplay.ui.collection.UpdatePopupDialog
import com.ican.tvplay.ui.collection.UpdateScreen
import com.ican.tvplay.ui.components.FloatingBottomBar
import com.ican.tvplay.ui.components.FloatingBottomBarItem
import com.ican.tvplay.ui.components.MiuixConfirmDialog
import com.ican.tvplay.ui.components.rememberMainPagerState
import com.ican.tvplay.ui.home.HomeScreen
import com.ican.tvplay.ui.nav.Route
import com.ican.tvplay.ui.nav.bottomDestinations
import com.ican.tvplay.ui.nav.rememberNavigator
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.ui.search.SearchHomeScreen
import com.ican.tvplay.ui.settings.ColorPaletteScreen
import com.ican.tvplay.ui.settings.PlaybackSettingsScreen
import com.ican.tvplay.ui.settings.SettingsScreen
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.TvPlayTheme
import com.ican.tvplay.ui.theme.appMiuixColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppRoot() {
    val appViewModel = appViewModel { AppViewModel(this) }
    val updatesViewModel = appViewModel { UpdatesViewModel(this) }

    // 启动自动弹出的「今日更新」面板（当天有更新且今天还没弹过时展示一次）
    var updatePopupItems by remember {
        androidx.compose.runtime.mutableStateOf<List<FavoriteUpdateItem>>(emptyList())
    }
    var showUpdatePopup by remember { androidx.compose.runtime.mutableStateOf(false) }
    // 启动检测到的应用新版本（只检测，下载交给浏览器）；null 表示无更新或尚未检测完
    var appUpdate by remember { androidx.compose.runtime.mutableStateOf<AppUpdateInfo?>(null) }
    // 本机版本（编译日期，与线上最新 tag 比较）
    val currentVersion = BuildConfig.VERSION_NAME
    val themeMode by appViewModel.themeMode.collectAsStateWithLifecycle()
    val themeColor by appViewModel.themeColor.collectAsStateWithLifecycle()
    // 底栏入口自定义：「历史按钮移到底栏」/「合并收藏和历史为记录」
    val bottomBarHistory by appViewModel.bottomBarHistory.collectAsStateWithLifecycle()
    val mergeRecords by appViewModel.mergeRecords.collectAsStateWithLifecycle()
    // 仅用于首页「站源未就绪只显示加载态」的卡片门槛，不再作为播放拦截条件
    val configReady by appViewModel.configReady.collectAsStateWithLifecycle()
    val context = LocalContext.current

    /**
     * 播放入口的拦截：只看接口链接是否已填。
     * 首页卡片也用它——首页数据来自上一次的配置缓存，冷启动时当前站源可能还在加载
     * （甚至加载失败），用 configReady 判断会在启动窗口期把点击静默吞掉。
     * 播放页会自己 ensureLoaded() 等待站源就绪，不需要在这里提前拦。
     */
    val guardConfig: () -> Boolean = {
        if (!appViewModel.hasConfig) {
            Toast.makeText(context, "当前未配置接口", Toast.LENGTH_SHORT).show()
            false
        } else {
            true
        }
    }

    // 链接解析播放弹窗状态
    var showUrlDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    val urlParseScope = androidx.compose.runtime.rememberCoroutineScope()

    TvPlayTheme(
        themeMode = themeMode,
        themeColor = themeColor,
    ) {
        // miuix 主题：为 KernelSU 同款组件提供色板。
        // 表面色固定（surfaceContainer 深色 #242424 / 浅色 #FFFFFF，windowDimming 固定 PopupScrim）；
        // 强调色系（primary 家族）随主题色板种子色派生，换色即时生效。
        val isDark = LocalDarkTheme.current
        MiuixTheme(
            colors = appMiuixColors(themeColor, isDark),
        ) {
        // miuix-nav 导航（照搬 KernelSU MainActivity：NavDisplay + 圆角裁剪 + 边缘滑动返回）
        val navigator = rememberNavigator(Route.Main)

        // 卡片点击防连点：快速连点只响应第一次（600ms 窗口），避免重复 push 叠页面
        val lastCardNavAt = remember { mutableLongStateOf(0L) }
        fun pushCardRouteThrottled(route: Route) {
            val now = System.currentTimeMillis()
            if (now - lastCardNavAt.longValue < 600L) return
            lastCardNavAt.longValue = now
            navigator.push(route)
        }

        /** 播放页独立 Activity（fongmi 结构）：同样做 600ms 防连点，避免重复启动两个播放页 */
        fun openPlayer(
            videoId: String,
            episodeIndex: Int,
            flag: String = "",
            preInit: Boolean = false,
            forceStart: Boolean = false,
            titleHint: String = "",
        ) {
            val now = System.currentTimeMillis()
            if (now - lastCardNavAt.longValue < 600L) return
            lastCardNavAt.longValue = now
            com.ican.tvplay.player.PlayerLauncher.start(
                context = context,
                videoId = videoId,
                episodeIndex = episodeIndex,
                flag = flag,
                preInit = preInit,
                forceStart = forceStart,
                titleHint = titleHint,
            )
        }

        // LocalContentColor 照搬 KernelSU MiuixKernelSUTheme：
        // miuix TextField/Text/Icon 默认内容色取自该 Local（库默认值为 Black），
        // 不提供则深色模式下导入配置弹窗输入文字为黑色
        CompositionLocalProvider(
            LocalContentColor provides MiuixTheme.colorScheme.onBackground,
        ) {

        // 通知栏点击 → 恢复播放页（后台续播场景）：播放页是独立 Activity，直接启动
        LaunchedEffect(Unit) {
            Players.openPlayerRequest.collect { req ->
                if (req != null) {
                    com.ican.tvplay.player.PlayerLauncher.start(
                        context = context,
                        videoId = req.videoId,
                        episodeIndex = req.episodeIndex,
                        flag = req.flag,
                    )
                }
            }
        }

        // 启动追番检测：先按库里已有数据立即判断是否弹面板，追更检测放后台跑，跑完再刷新面板内容
        LaunchedEffect(Unit) {
            val todayItems = updatesViewModel.startupTodayUpdates()
            if (todayItems.isNotEmpty()) {
                updatePopupItems = todayItems
                // 先让弹窗以 show=false 完成首次组合，再显示：
                // 若首次组合就是 show=true，miuix 会跳过进入/退出动画
                withFrameNanos { }
                showUpdatePopup = true
                updatesViewModel.markPopupShown()
            }
            // 后台检测只更新追番更新页的数据，与启动面板无关
        }

        // 每次启动检测应用更新（只访问 github.com 主站）：有更新才弹窗，失败静默不打扰
        LaunchedEffect(Unit) {
            appUpdate = AppUpdateChecker.check(currentVersion)
        }

        // 一级页面放进 HorizontalPager，底栏指示器与页面滑动双向联动；
        // 分页列表由底栏入口自定义开关决定（默认 首页/收藏/设置，可加 历史/记录）
        val bottomPages = remember(bottomBarHistory, mergeRecords) {
            bottomDestinations(bottomBarHistory, mergeRecords)
        }
        val pagerState = rememberPagerState(pageCount = { bottomPages.size })
        val mainPagerState = rememberMainPagerState(pagerState)
        val haptic = LocalHapticFeedback.current

        // 手势滑动页面后同步底栏指示器
        val settledPage = pagerState.settledPage
        LaunchedEffect(settledPage) {
            mainPagerState.syncPage()
        }
        val currentPage = pagerState.currentPage
        LaunchedEffect(currentPage) {
            mainPagerState.syncPage()
        }

        // 底栏入口变化（设置页开关切换 / 恢复备份重载）后，把当前页对齐到新列表中的「设置」：
        // 开关只在设置页里改，切换瞬间正停留在设置页；首次组合跳过，避免启动时误跳页。
        // 注意不能用 animateScrollToPage：页数刚变化时 pager 布局还是旧的（仍按旧页数测量），
        // 滚动会按旧布局钳位、滚不到新下标（表现为底栏切不动、设置页点不进去）；
        // requestScrollToPage 把滚动推迟到下一次 remeasure（拿到新页数布局后）再应用，无竞态。
        // 应用后 currentPage 变化由上方 LaunchedEffect(currentPage)→syncPage 同步底栏指示器
        var pagesRemapFirstRun by remember { androidx.compose.runtime.mutableStateOf(true) }
        LaunchedEffect(bottomPages) {
            if (pagesRemapFirstRun) {
                pagesRemapFirstRun = false
                return@LaunchedEffect
            }
            val settingsIndex = bottomPages.indexOfFirst { it.route == "settings" }
            if (settingsIndex >= 0 && pagerState.currentPage != settingsIndex) {
                pagerState.requestScrollToPage(settingsIndex)
            }
        }

        // miuix 根 Scaffold（照搬 KernelSU MainActivity）：内部提供根级弹窗状态列表与默认弹窗宿主，
        // renderInRootScaffold=true 的弹窗渲染在其宿主层，层级高于底栏，遮罩覆盖全屏
        // 画中画进出过渡：根底色转黑、关闭导航自绘圆角。
        // 退出小窗时系统先放大窗口、配置晚一帧，播放页仍按小窗尺寸布局，
        // 若不处理会露出浅色根底（底部白条）和导航自绘的小圆角
        val pipTransition by Players.pipTransition.collectAsStateWithLifecycle()
        // 视频铺满全屏/画中画时根底色也保持黑色：全屏下窗口底部最后约 1px 由根底色绘制，
        // 仅靠 pipTransition（进出过渡）覆盖不到稳态全屏，浅色主题会露出底部白色细线
        val videoPresent by Players.videoPresent.collectAsStateWithLifecycle()
        val rootBackground =
            if (pipTransition || videoPresent) androidx.compose.ui.graphics.Color.Black
            else MiuixTheme.colorScheme.surface
        val navCornerRadius = if (pipTransition) 0.dp else rememberNavSystemCornerRadius()
        Scaffold(
            containerColor = rootBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBackground),
        ) {
            NavDisplay(
                backStack = navigator.backStack,
                modifier = Modifier
                    .fillMaxSize(),
                effects = NavDisplayEffects(cornerClipRadius = navCornerRadius),
                onBack = {
                    navigator.pop()
                },
            ) {
                entry<Route.Main>(swipeDismiss = NavSwipeDirection.None) {
                    // 根路由关闭 miuix 边缘拖出：否则边缘手势被根页面消费，返回事件不派发。
                    // 收藏/设置 Tab 下返回手势回到首页 Tab；首页 Tab 下交还系统处理
                    BackHandler(enabled = pagerState.currentPage != 0) {
                        mainPagerState.animateToPage(0)
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = false,
                        // 三个一级页面常驻组合：切 Tab 回来时不重建页面，不重播卡片动画、不重新加载
                        beyondViewportPageCount = 2,
                    ) { page ->
                        when (bottomPages[page].route) {
                            "home" -> HomeScreen(
                                // 卡片点击对齐 OK猫 GridFragment：有 id 直接进详情/播放页（当前站源），
                                // 只有 id 为空或 msearch: 前缀（源站没有真实条目）才退回聚合搜索兜底。
                                // 目录卡（folder/cover）在 HomeScreen 内已被拦下钻进子目录，不会到这里
                                onVideoClick = { video ->
                                    val id = video.id.trim()
                                    if (id.isEmpty() || id.startsWith("msearch:")) {
                                        pushCardRouteThrottled(Route.Search(video.title))
                                    } else if (guardConfig()) {
                                        // 带上卡片标题：详情接口不给标题的源（爱刷频道卡）靠它兜底
                                        openPlayer(id, 0, titleHint = video.title)
                                    }
                                },
                                onSearchClick = { navigator.push(Route.Search()) },
                                onHistoryClick = { navigator.push(Route.History) },
                                onUrlPlayClick = { showUrlDialog = true },
                                // 「历史按钮移到底栏」开启时首页顶部历史圆钮不渲染，搜索胶囊自动拓宽
                                showHistoryButton = !bottomBarHistory,
                                // 对齐 fongmi：站源未就绪时首页只显示加载态，不出可点卡片
                                siteReady = configReady,
                            )

                            "favorites" -> FavoritesScreen(
                                onPlay = { videoId, episodeIndex, flag, preInit ->
                                    // 收藏记录自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                                    if (guardConfig()) {
                                        openPlayer(videoId, episodeIndex, flag, preInit)
                                    }
                                },
                                onUpdatesClick = { pushCardRouteThrottled(Route.Updates) },
                                onBack = { mainPagerState.animateToPage(0) },
                            )

                            "history" -> HistoryScreen(
                                onPlay = { videoId, episodeIndex, flag, preInit ->
                                    // 历史记录自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                                    if (guardConfig()) {
                                        openPlayer(videoId, episodeIndex, flag, preInit)
                                    }
                                },
                                // 底栏 Tab 页无顶栏返回钮；返回键走根级 BackHandler 回首页 Tab
                                showBack = false,
                            )

                            "records" -> RecordsScreen(
                                onPlay = { videoId, episodeIndex, flag, preInit ->
                                    // 收藏/历史记录自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                                    if (guardConfig()) {
                                        openPlayer(videoId, episodeIndex, flag, preInit)
                                    }
                                },
                                onUpdatesClick = { pushCardRouteThrottled(Route.Updates) },
                            )

                            "settings" -> SettingsScreen(
                                onColorPaletteClick = { navigator.push(Route.ColorPalette) },
                                onPlaybackSettingsClick = { navigator.push(Route.PlaybackSettings) },
                                onBack = { mainPagerState.animateToPage(0) },
                            )
                        }
                    }
                }
                entry<Route.ColorPalette>(swipeDismiss = NavSwipeDirection.None) {
                    ColorPaletteScreen(onBack = { navigator.pop() })
                }
                entry<Route.PlaybackSettings>(swipeDismiss = NavSwipeDirection.None) {
                    PlaybackSettingsScreen(onBack = { navigator.pop() })
                }
                entry<Route.Search>(swipeDismiss = NavSwipeDirection.None) { key ->
                    SearchHomeScreen(
                        initialQuery = key.initialQuery,
                        onBack = { navigator.pop() },
                        onPlay = { videoId, episodeIndex, flag, preInit ->
                            openPlayer(videoId, episodeIndex, flag, preInit)
                        },
                    )
                }
                entry<Route.History>(swipeDismiss = NavSwipeDirection.None) {
                    HistoryScreen(
                        onPlay = { videoId, episodeIndex, flag, preInit ->
                            // 历史记录自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                            if (guardConfig()) {
                                openPlayer(videoId, episodeIndex, flag, preInit)
                            }
                        },
                        onBack = { navigator.pop() },
                    )
                }
                entry<Route.Updates>(swipeDismiss = NavSwipeDirection.None) {
                    UpdateScreen(
                        onPlay = { videoId, episodeIndex, flag, preInit ->
                            // 追番条目同样自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                            if (guardConfig()) {
                                openPlayer(
                                    videoId, episodeIndex, flag, preInit,
                                    forceStart = true,
                                )
                            }
                        },
                        onBack = { navigator.pop() },
                        onScheduleClick = { navigator.push(Route.UpdateSchedule) },
                    )
                }
                entry<Route.UpdateSchedule>(swipeDismiss = NavSwipeDirection.None) {
                    com.ican.tvplay.collection.UpdateScheduleScreen(
                        onBack = { navigator.pop() },
                    )
                }
            }

            // 底部悬浮液态玻璃导航：仅一级页面（Main）显示
            AnimatedVisibility(
                visible = navigator.current() is Route.Main,
                // 进场不加 fadeIn：淡入会把底栏合成到带 alpha 的离屏层，超出边界的模糊阴影被裁掉，
                // 导致动画结束后阴影才「弹」出来；只保留上滑
                enter = slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                // 底栏距屏幕底部固定 16dp；系统导航栏更高时取导航栏高度，避免压住手势条/三键按键
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val bottomPadding = maxOf(Spacing.bottomBarBottom, navBottom)
                FloatingBottomBar(
                    modifier = Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { }
                        }
                        .padding(
                            start = Spacing.bottomBarHorizontalInset,
                            end = Spacing.bottomBarHorizontalInset,
                            bottom = bottomPadding,
                        ),
                    selectedIndex = mainPagerState.selectedPage,
                    onSelected = { index ->
                        // 底栏切换分页时使用系统触感反馈（不自行定制震动，仅在真正切页时触发一次）
                        if (index != mainPagerState.selectedPage) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        }
                        mainPagerState.animateToPage(index)
                    },
                    tabsCount = bottomPages.size,
                ) { activateTab ->
                    bottomPages.forEachIndexed { index, destination ->
                        FloatingBottomBarItem(
                            selected = mainPagerState.selectedPage == index,
                            onClick = { activateTab(index) },
                            modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                        ) {
                            // 颜色不手动指定，由 FloatingBottomBar 的 LocalContentColor 自动着色
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label,
                            )
                            Text(
                                text = destination.label,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible,
                            )
                        }
                    }
                }
            }

            // 链接解析播放弹窗（fongmi PushActivity 同款）：show 驱动 OverlayDialog 进/退动画
            com.ican.tvplay.ui.components.UrlPlayDialog(
                show = showUrlDialog,
                onDismiss = { showUrlDialog = false },
                onConfirm = { text ->
                    showUrlDialog = false
                    // fongmi push 流程：processPushUrl 仅做空壳缓存（毫秒级），
                    // 网盘多集展开由播放页 needAsyncDetail 异步补拉，慢站源也能秒进播放页
                    urlParseScope.launch {
                        val videoId = appViewModel.processPushUrl(text)
                        if (videoId != null) {
                            openPlayer(videoId = videoId, episodeIndex = 0)
                        } else {
                            Toast.makeText(context, "暂不支持此链接格式", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )

            // 启动「今日更新」面板：点击条目直接进播放页并选中第一条未看集
            UpdatePopupDialog(
                show = showUpdatePopup,
                items = updatePopupItems,
                title = updatesViewModel.updatePopupTitle(),
                onDismiss = { showUpdatePopup = false },
                onOpenAll = {
                    showUpdatePopup = false
                    navigator.push(Route.Updates)
                },
                onPlay = { item ->
                    showUpdatePopup = false
                    urlParseScope.launch {
                        val prepared = updatesViewModel.preparePlay(item)
                        if (prepared == null) {
                            Toast.makeText(context, "视频加载失败，站源可能已失效", Toast.LENGTH_SHORT).show()
                        } else if (guardConfig()) {
                            Players.cacheVideo(
                                prepared.video,
                                prepared.siteKey,
                                prepared.site,
                                prepared.jarSpec,
                            )
                            openPlayer(
                                videoId = prepared.video.id,
                                episodeIndex = item.resumeIndex,
                                flag = prepared.flag,
                                forceStart = true,
                            )
                        }
                    }
                },
            )

            // 应用更新提示：左「跳过」右「更新」，点更新跳浏览器直达 APK 下载地址
            MiuixConfirmDialog(
                show = appUpdate != null,
                title = "发现新版本",
                content = appUpdate?.let {
                    "最新版本：${it.version}\n当前版本：$currentVersion"
                } ?: "",
                confirmText = "更新",
                dismissText = "跳过",
                onConfirm = {
                    val url = appUpdate?.apkUrl
                    appUpdate = null
                    if (url != null) {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (e: Exception) {
                            Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { appUpdate = null },
            )

        }
        }
        }
        }
    }
}
