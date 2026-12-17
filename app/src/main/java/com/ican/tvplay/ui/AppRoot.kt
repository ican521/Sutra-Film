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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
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
import com.ican.tvplay.ui.components.ArcStretchSpinner
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.BarBlurHost
import com.ican.tvplay.ui.components.FloatingBottomBar
import com.ican.tvplay.ui.components.FloatingBottomBarItem
import com.ican.tvplay.ui.components.LocalBarBlurEnabled
import com.ican.tvplay.ui.components.MiuixConfirmDialog
import com.ican.tvplay.ui.components.MiuixUpdateDialog
import com.ican.tvplay.ui.components.dialogBottomMargin
import com.ican.tvplay.ui.components.rememberMainPagerState
import com.ican.tvplay.ui.home.HomeScreen
import com.ican.tvplay.ui.nav.Route
import com.ican.tvplay.ui.nav.bottomTabs
import com.ican.tvplay.ui.nav.mainPagerPages
import com.ican.tvplay.ui.nav.rememberNavigator
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.ui.search.SearchHomeScreen
import com.ican.tvplay.ui.settings.ColorPaletteScreen
import com.ican.tvplay.ui.settings.PersonalizationScreen
import com.ican.tvplay.ui.settings.PlaybackSettingsScreen
import com.ican.tvplay.ui.settings.SettingsScreen
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.TvPlayTheme
import com.ican.tvplay.ui.theme.appMiuixColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.overlay.OverlayDialog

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
    // 底栏入口自定义：「历史按钮移到底栏」
    val bottomBarHistory by appViewModel.bottomBarHistory.collectAsStateWithLifecycle()
    // 底栏入口自定义：「合并收藏与历史」（与上一项互斥；合并后底栏只留一个「我的」）
    val mergeRecords by appViewModel.mergeRecords.collectAsStateWithLifecycle()
    // 个性化：顶栏/底栏模糊、底栏液态玻璃（都默认关，关掉时视觉与加入前一致）
    val blurEnabled by appViewModel.blurEnabled.collectAsStateWithLifecycle()
    val glassEnabled by appViewModel.glassEnabled.collectAsStateWithLifecycle()
    // 检查更新开关（默认开；关掉后启动时不请求任何更新信息）
    val checkUpdateEnabled by appViewModel.checkUpdateEnabled.collectAsStateWithLifecycle()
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
    // 豆瓣条目点开后的「内置线路匹配中」状态（非空 = 正在聚合，弹窗显示片名）
    var routeResolvingTitle by remember { androidx.compose.runtime.mutableStateOf("") }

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

        // 底栏（悬浮胶囊）复用「当前页」的采样层：页面各自由 BarBlurHost 创建一份，
        // 这里只记住每个一级页面的那一份，不再在 Pager 上额外登记。
        // 原来两套采样层意味着滚动时整页内容每帧被离屏录制两遍，这是开玻璃后掉帧的主要来源。
        // 每页一份仍然遵守「一个 backdrop 同时只能被一个 layerBackdrop 登记」，
        // 只是把底栏的采样对象换成了当前页的那份。
        val pageBackdrops = remember { androidx.compose.runtime.mutableStateMapOf<Int, LayerBackdrop>() }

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

        /**
         * 豆瓣条目 → 内置线路直接播放（对齐熊猫：点豆瓣条目直接进有线路的播放页）。
         *
         * 不经过跨站源搜索页：先按片名并行搜全部内置线路（[com.ican.tvplay.data.remote.DoubanRoutePlay]），
         * 每条命中的线路合成一条播放线路（量子/魔都/…），播放页「线路」chip 就是它们，
         * 切换线路走播放页现成的 LineSection。匹配期间用弹窗给出明确反馈。
         */
        fun openDoubanTitle(title: String) {
            val keyword = title.trim()
            if (keyword.isEmpty() || routeResolvingTitle.isNotEmpty()) return
            routeResolvingTitle = keyword
            urlParseScope.launch {
                val result = runCatching {
                    com.ican.tvplay.data.remote.DoubanRoutePlay.build(keyword)
                }.getOrNull()
                routeResolvingTitle = ""
                if (result == null) {
                    Toast.makeText(context, "没有找到可播放线路", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                Players.cacheVideo(result.video, result.siteKey, result.site, "")
                openPlayer(
                    videoId = result.video.id,
                    episodeIndex = 0,
                    flag = result.video.playFrom,
                )
            }
        }

        // LocalContentColor 照搬 KernelSU MiuixKernelSUTheme：
        // miuix TextField/Text/Icon 默认内容色取自该 Local（库默认值为 Black），
        // 不提供则深色模式下导入配置弹窗输入文字为黑色
        CompositionLocalProvider(
            LocalContentColor provides MiuixTheme.colorScheme.onBackground,
            LocalBarBlurEnabled provides blurEnabled,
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

        // 每次启动检测应用更新（只访问 github.com 主站）：有更新才弹窗，失败静默不打扰。
// 设置里的「检查更新」关掉后完全不发请求。
        LaunchedEffect(checkUpdateEnabled) {
            if (!checkUpdateEnabled) {
                appUpdate = null
                return@LaunchedEffect
            }
            appUpdate = AppUpdateChecker.check(currentVersion)
        }

        // 一级页面放进 HorizontalPager，底栏指示器与页面滑动双向联动。
        // 页序固定不重排（首页0/收藏1/历史2/设置3，见 mainPagerPages），「历史按钮移到底栏」开关
        // 只改「可见 Tab 列表」（Tab 下标 ↔ 页码映射见 bottomTabs）：开关切换不改页码含义，
        // 也就没有「同下标内容互换」「指示器初值越界」「滚动请求竞态」等联动问题
        val tabPages = remember(bottomBarHistory, mergeRecords) {
            bottomTabs(bottomBarHistory, mergeRecords)
        }
        val pagerState = rememberPagerState(pageCount = { mainPagerPages.size })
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
                        // 四个一级页面全部常驻组合（视口两侧各 4 页 = 覆盖全部页序）：
                        // 切 Tab 回来时不重建页面、不重播卡片动画；页序固定后任意 Tab 跳转
                        //（如 设置页→收藏页相隔 2 页）也不会在滚动途中临时组合卡帧
                        beyondViewportPageCount = 4,
                    ) { page ->
                        BarBlurHost(
                            // 采样层：模糊或玻璃任一开启就建，底栏玻璃要用同一份
                            enabled = blurEnabled || glassEnabled,
                            onBackdrop = { created ->
                                if (created != null) pageBackdrops[page] = created else pageBackdrops.remove(page)
                            },
                        ) {
                        when (mainPagerPages[page].route) {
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
                                // 豆瓣条目：按片名并行搜全部内置线路，直接进播放页（线路 chip 可切换），
                                // 不再绕到跨站源搜索页
                                onRankTitleClick = { title -> openDoubanTitle(title) },
                                onHistoryClick = { navigator.push(Route.History) },
                                onUrlPlayClick = { showUrlDialog = true },
                                // 「历史按钮移到底栏」或「合并收藏与历史」开启时首页顶部历史圆钮不渲染，
                                // 搜索胶囊自动拓宽（两个开关互斥，任一开着历史都已不在这里）
                                showHistoryButton = !bottomBarHistory && !mergeRecords,
                                // 对齐 fongmi：站源未就绪时首页只显示加载态，不出可点卡片
                                siteReady = configReady,
                            )

                            "favorites" -> if (mergeRecords) {
                                // 合并页「我的」：同一页里用顶部 Tab 切收藏 / 历史
                                RecordsScreen(
                                    onPlay = { videoId, episodeIndex, flag, preInit ->
                                        if (guardConfig()) {
                                            openPlayer(videoId, episodeIndex, flag, preInit)
                                        }
                                    },
                                    onUpdatesClick = { pushCardRouteThrottled(Route.Updates) },
                                )
                            } else {
                                FavoritesScreen(
                                    onPlay = { videoId, episodeIndex, flag, preInit ->
                                        // 收藏记录自带 sourceKey，播放页独立拉详情，不等首页站源就绪
                                        if (guardConfig()) {
                                            openPlayer(videoId, episodeIndex, flag, preInit)
                                        }
                                    },
                                    onUpdatesClick = { pushCardRouteThrottled(Route.Updates) },
                                    onBack = { mainPagerState.animateToPage(0) },
                                )
                            }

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

                            "settings" -> SettingsScreen(
                                onPersonalizationClick = { navigator.push(Route.Personalization) },
                                onPlaybackSettingsClick = { navigator.push(Route.PlaybackSettings) },
                                onBack = { mainPagerState.animateToPage(0) },
                            )
                        }
                        }
                    }
                }
                entry<Route.Personalization>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
                        PersonalizationScreen(
                            onBack = { navigator.pop() },
                            onColorPaletteClick = { navigator.push(Route.ColorPalette) },
                        )
                    }
                }
                entry<Route.ColorPalette>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
                        ColorPaletteScreen(onBack = { navigator.pop() })
                    }
                }
                entry<Route.PlaybackSettings>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
                        PlaybackSettingsScreen(onBack = { navigator.pop() })
                    }
                }
                entry<Route.Search>(swipeDismiss = NavSwipeDirection.None) { key ->
                    BarBlurHost {
                        SearchHomeScreen(
                            initialQuery = key.initialQuery,
                            onBack = { navigator.pop() },
                            onPlay = { videoId, episodeIndex, flag, preInit ->
                                openPlayer(videoId, episodeIndex, flag, preInit)
                            },
                        )
                    }
                }
                entry<Route.History>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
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
                }
                entry<Route.Updates>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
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
                }
                entry<Route.UpdateSchedule>(swipeDismiss = NavSwipeDirection.None) {
                    BarBlurHost {
                        com.ican.tvplay.collection.UpdateScheduleScreen(
                            onBack = { navigator.pop() },
                        )
                    }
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
                // 当前选中页对应的可见 Tab 下标（页码 → Tab 位，永远合法，避免指示器初值越界）
                val currentTab = tabPages.indexOf(mainPagerState.selectedPage)
                    .coerceIn(0, tabPages.lastIndex)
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
                    selectedIndex = currentTab,
                    onSelected = { tab ->
                        // 底栏切换分页时使用系统触感反馈（不自行定制震动，仅在真正切页时触发一次）
                        if (tab != currentTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        }
                        mainPagerState.animateToPage(tabPages[tab])
                    },
                    tabsCount = tabPages.size,
                    backdrop = pageBackdrops[pagerState.currentPage],
                    blurEnabled = blurEnabled,
                    glassEnabled = glassEnabled,
                ) { activateTab ->
                    tabPages.forEachIndexed { tab, pageIndex ->
                        val destination = mainPagerPages[pageIndex]
                        // 合并模式下收藏页变成「我的」：标题与图标换成清单，
                        // 页码/页序不变，只改这一项的外观（底栏仍是 首页 / 我的 / 设置）
                        val merged = mergeRecords && destination.route == "favorites"
                        val label = if (merged) "我的" else destination.label
                        FloatingBottomBarItem(
                            selected = mainPagerState.selectedPage == pageIndex,
                            onClick = { activateTab(tab) },
                            modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                        ) {
                            // 颜色不手动指定，由 FloatingBottomBar 的 LocalContentColor 自动着色
                            Icon(
                                imageVector = if (merged) AppIcons.Mine else destination.icon,
                                contentDescription = label,
                            )
                            Text(
                                text = label,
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

            // 应用更新提示：版本对比 + 更新内容清单，左「跳过」右「更新」，
            // 点更新跳浏览器直达 APK 下载地址
            MiuixUpdateDialog(
                show = appUpdate != null,
                version = appUpdate?.version.orEmpty(),
                currentVersion = currentVersion,
                notes = appUpdate?.notes.orEmpty(),
                onUpdate = {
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

            // 豆瓣条目 → 内置线路：并行搜全部线路需要 1~3 秒，期间给明确加载反馈。
            // 不可取消（一取消本次匹配结果就作废，只能重头再搜）
            OverlayDialog(
                show = routeResolvingTitle.isNotEmpty(),
                title = null,
                backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
                renderInRootScaffold = true,
                outsideMargin = DpSize(Spacing.dialogOutsideMargin, dialogBottomMargin()),
                insideMargin = DpSize(0.dp, 0.dp),
                largeScreen = false,
                onDismissRequest = { },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = Spacing.dialogContentMargin,
                            end = Spacing.dialogContentMargin,
                            top = Spacing.dialogTitleGap,
                            bottom = Spacing.dialogContentMargin,
                        ),
                ) {
                    ArcStretchSpinner(size = 30.dp)
                    Spacer(modifier = Modifier.height(Spacing.dialogItemGap))
                    Text(
                        text = "正在匹配线路",
                        style = MaterialTheme.typography.titleMedium,
                        color = MiuixTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = routeResolvingTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

        }
        }
        }
        }
    }
}
