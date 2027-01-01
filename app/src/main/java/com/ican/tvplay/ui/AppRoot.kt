package com.ican.tvplay.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import com.ican.tvplay.data.BottomBarStyle
import com.ican.tvplay.data.FavoriteUpdateItem
import com.ican.tvplay.ui.collection.FavoritesScreen
import com.ican.tvplay.ui.collection.HistoryScreen
import com.ican.tvplay.ui.collection.RecordsScreen
import com.ican.tvplay.ui.collection.UpdatePopupDialog
import com.ican.tvplay.ui.collection.UpdateScreen
import com.ican.tvplay.ui.components.ArcStretchSpinner
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.BarBlurHost
import com.ican.tvplay.ui.components.rememberBarBlurBackdrop
import com.ican.tvplay.ui.components.FloatingBottomBar
import com.ican.tvplay.ui.components.FloatingBottomBarItem
import com.ican.tvplay.ui.components.LocalBarBlurEnabled
import com.ican.tvplay.ui.components.CouiConfirmDialog
import com.ican.tvplay.ui.components.CouiUpdateDialog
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
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.components.CouiDialogTheme
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.rememberCouiMaterialBackdropProvider
import com.ican.tvplay.ui.coui.rememberCouiPageBackdrop
import io.github.suqi8.coui.kmp.blur.layerBackdrop as couiLayerBackdrop
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Contacts
import io.github.suqi8.coui.kmp.icon.extended.Favorites
import io.github.suqi8.coui.kmp.icon.extended.FavoritesFill
import io.github.suqi8.coui.kmp.icon.extended.Recent
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.icon.extended.SettingsFill
import io.github.suqi8.coui.kmp.utils.COUIPopupUtils.Companion.COUIPopupHost
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.TvPlayTheme
import com.ican.tvplay.ui.theme.appMiuixColors
import com.ican.tvplay.ui.theme.floatingDialogBottomGap
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

// ColorOS 17底栏（COUI FloatingNavigationBar）在项目内的等比放大系数：胶囊 56dp → 60dp
private const val COUI_BAR_SCALE = 60f / 56f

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
    val bottomBarStyle by appViewModel.bottomBarStyle.collectAsStateWithLifecycle()
    // 个性化：顶栏毛玻璃、底栏模糊、底栏液态玻璃（都默认关，关掉时视觉与加入前一致）
    val topBarBlurEnabled by appViewModel.topBarBlurEnabled.collectAsStateWithLifecycle()
    val blurEnabled by appViewModel.blurEnabled.collectAsStateWithLifecycle()
    val glassEnabled by appViewModel.glassEnabled.collectAsStateWithLifecycle()
    val couiMaterialEffectsEnabled by appViewModel.couiMaterialEffectsEnabled.collectAsStateWithLifecycle()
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

    TvPlayTheme(
        themeMode = themeMode,
        themeColor = themeColor,
    ) {
        // miuix 主题：色板对齐 COUI（页面根底浅 #F0F1F2 / 深 #000000，卡片叠白，windowDimming 固定 PopupScrim）；
        // 强调色系（primary 家族）随主题色板种子色派生，换色即时生效。
        val isDark = LocalDarkTheme.current
        MiuixTheme(
            colors = appMiuixColors(themeColor, isDark),
        ) {
        // miuix-nav 导航（照搬 KernelSU MainActivity：NavDisplay + 圆角裁剪 + 边缘滑动返回）
        val navigator = rememberNavigator(Route.Main)


        // 底栏液态玻璃的采样层照搬 KernelSU：只建一份，登记在 HorizontalPager 本体上
        // （KernelSU MainActivity 的 `Modifier.layerBackdrop(backdrop)`），节点常驻不重建，
        // 不再借用各页 BarBlurHost 的图层。借页面的那份会随页面切换换身份，
        // 指示器一帧采不到就整格空白（主人截图反馈过）。
        val bottomBarBackdrop = rememberBarBlurBackdrop(
            (blurEnabled && bottomBarStyle != BottomBarStyle.COUI_FLOATING) ||
                (glassEnabled && bottomBarStyle == BottomBarStyle.FLOATING),
        )
        // ColorOS 17底栏的 COUI 原生背景模糊（TYPE_FRAMEWORK_BOTTOM_BAR，25px 模糊 + 两层混合色）：
        // COUI 组件只有拿到 LocalMaterialBackdrop 才绘制毛玻璃，否则退回不透明胶囊。
        // 仅「ColorOS 17底栏」且「凝光视效」开启时录制页面内容；与 bottomBarBackdrop 的条件互斥，
        // 两套采样层不会同时创建。
        val couiBottomBarBackdrop = rememberCouiPageBackdrop(
            enabled = bottomBarStyle == BottomBarStyle.COUI_FLOATING && couiMaterialEffectsEnabled,
            backgroundColor = MiuixTheme.colorScheme.surface,
        )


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
         * 不经过跨站源搜索页，也**不在首页等线路匹配**：只把片名/封面当成元数据塞进播放器缓存，
         * 立刻打开播放页；播放页先出框架（骨架 + 小窗转圈），线路聚合成在页内异步完成
         * （`PlayerScreen.loadSiteDetail` 识别 `douban_` ID 后调 [com.ican.tvplay.data.remote.DoubanRoutePlay.build]）。
         * 和搜索卡片「点击立即跳转、详情页内补拉」是同一条链路。
         */
        fun openDoubanTitle(title: String, cover: String = "") {
            val keyword = title.trim()
            if (keyword.isEmpty()) return
            // 点击瞬间开始聚合（不等结果）：播放页要几百毫秒后才进到「补拉详情」那一步，
            // 这段时间正好用来搜线路，页面上能看到的转圈只剩后半段
            com.ican.tvplay.data.remote.DoubanRoutePlay.warmUp(keyword)
            val id = com.ican.tvplay.data.remote.DoubanRoutePlay.idOf(keyword)
            val meta = com.ican.tvplay.data.model.Video(
                id = id,
                title = keyword,
                cover = cover,
                categoryId = "",
                categoryName = "",
                year = 0,
                rating = "",
                region = "",
                description = "",
                tags = emptyList(),
                episodes = emptyList(),
                sourceName = "豆瓣",
            )
            // site 必须非空：播放页只有认出「有待补拉的站点」才会走页内加载分支
            Players.cacheVideo(
                meta,
                com.ican.tvplay.data.BUILTIN_DOUBAN_SITE_KEY,
                com.ican.tvplay.data.remote.TvBoxSite(
                    key = com.ican.tvplay.data.BUILTIN_DOUBAN_SITE_KEY,
                    name = "豆瓣线路",
                    api = "",
                    type = 1,
                ),
                "",
            )
            openPlayer(videoId = id, episodeIndex = 0, flag = "", titleHint = keyword)
        }

        // LocalContentColor 照搬 KernelSU MiuixKernelSUTheme：
        // miuix TextField/Text/Icon 默认内容色取自该 Local（库默认值为 Black），
        // 不提供则深色模式下导入配置弹窗输入文字为黑色
        CompositionLocalProvider(
            LocalContentColor provides MiuixTheme.colorScheme.onBackground,
            LocalBarBlurEnabled provides topBarBlurEnabled,
            LocalCOUIMaterialEffectEnabled provides couiMaterialEffectsEnabled,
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

        // 播放页「内置线路没有这部片」→ 回主页打开跨站源搜索（带片名直接搜）
        LaunchedEffect(Unit) {
            Players.searchRequest.collect { req ->
                if (req != null) navigator.push(Route.Search(req.keyword))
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
                    // 对齐 KernelSU MainScreen：底栏是 Main 路由内部的常驻子节点（原 Scaffold bottomBar 位置），
                    // 与 Pager 同属一个 NavEntryHost 转场图层。二级页压上时由上层 entry 直接盖住，
                    // 返回时原样露出——不卸载、不重建，也不需要任何显隐代码。
                    Box(modifier = Modifier.fillMaxSize()) {
                    // 根路由关闭 miuix 边缘拖出：否则边缘手势被根页面消费，返回事件不派发。
                    // 收藏/设置 Tab 下返回手势回到首页 Tab；首页 Tab 下交还系统处理
                    BackHandler(enabled = pagerState.currentPage != 0) {
                        mainPagerState.animateToPage(0)
                    }
                    HorizontalPager(
                        state = pagerState,
                        // 照搬 KernelSU：底栏玻璃的采样层登记在 Pager 本体上，一层覆盖所有页
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                when {
                                    bottomBarBackdrop != null -> Modifier.layerBackdrop(bottomBarBackdrop)
                                    couiBottomBarBackdrop != null -> Modifier.couiLayerBackdrop(couiBottomBarBackdrop)
                                    else -> Modifier
                                },
                            ),
                        userScrollEnabled = false,
                        // 四个一级页面全部常驻组合（视口两侧各 4 页 = 覆盖全部页序）：
                        // 切 Tab 回来时不重建页面、不重播卡片动画；页序固定后任意 Tab 跳转
                        //（如 设置页→收藏页相隔 2 页）也不会在滚动途中临时组合卡帧
                        beyondViewportPageCount = 4,
                    ) { page ->
                        BarBlurHost(
                            // 页面级采样层只服务顶栏毛玻璃；底栏玻璃另有一份登记在 Pager 上
                            enabled = topBarBlurEnabled,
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
                                // 豆瓣条目（首页 hero / 榜单 / 片单 / 豆瓣分类网格）：点击直接跳跨站源搜索页，
                                // 按片名自动搜索，不再直接走内置线路
                                onRankTitleClick = { title ->
                                    if (title.isNotBlank()) pushCardRouteThrottled(Route.Search(title))
                                },
                                onHistoryClick = { navigator.push(Route.History) },
                                onHistoryPlay = { videoId, episodeIndex, flag, preInit ->
                                    if (guardConfig()) {
                                        openPlayer(videoId, episodeIndex, flag, preInit)
                                    }
                                },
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
                    // 底部悬浮液态玻璃导航：对齐 KernelSU MainScreen 的 Scaffold(bottomBar)——
                    // 直接摆在页面 Box 底部，不套 AnimatedVisibility / alpha / 位移动画
                    //（离屏图层会搅乱 layerBackdrop 的坐标与录制时机，踩过选中 tab 变空洞）；
                    // 二级页压上时由上层 entry 直接盖住，底栏一直留在组合里不重建。
                    // 底栏底距与弹窗共用算法：直接取系统手势热区 / 导航栏高度，底栏底边贴着热区上缘
                    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomPadding = floatingDialogBottomGap(navBottom)
                    val normalBottomBar = bottomBarStyle == BottomBarStyle.NORMAL
                    // 当前选中页对应的可见 Tab 下标（页码 → Tab 位，永远合法，避免指示器初值越界）
                    val currentTab = tabPages.indexOf(mainPagerState.selectedPage)
                        .coerceIn(0, tabPages.lastIndex)
                    val selectTab: (Int) -> Unit = { tab ->
                        // 底栏切换分页时使用系统触感反馈（不自行定制震动，仅在真正切页时触发一次）
                        if (tab != currentTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        }
                        mainPagerState.animateToPage(tabPages[tab])
                    }
                    if (bottomBarStyle == BottomBarStyle.COUI_FLOATING) {
                        // ColorOS 17底栏：ColorOS 17复刻悬浮胶囊（触摸聚光跟随手指 + 胶囊按压/拖动形变），
                        // 光效与材质由「凝光视效」总开关（couiMaterialEffectsEnabled）控制；
                        // Tab 数据/图标/合并模式「我的」/触感与其它样式共用同一套 tabPages 逻辑
                        CouiSettingsTheme {
                            CompositionLocalProvider(
                                LocalMaterialBackdrop provides rememberCouiMaterialBackdropProvider(couiBottomBarBackdrop),
                            ) {
                            // 外层保留全宽触摸拦截（与之前 fillMaxWidth 的底栏一致，拦住底栏区域空白处点击）；
                            // 内层 FloatingNavigationBar 约束宽度对齐悬浮胶囊：悬浮胶囊宽 = tab 数×76dp + 左右各 4dp
                            // （不超过屏幕宽减去左右 28dp 安全边距）。COUI 原生测量在项放不下时会把各项等宽收窄到该宽度，
                            // 再经 60/56 等比放大，视觉胶囊宽 = 悬浮胶囊宽、高仍 60dp，图标/文字尺寸不变。
                            BoxWithConstraints(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectTapGestures { }
                                    },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                            val couiBarWidth = (
                                76.dp * tabPages.size + Spacing.bottomBarInnerPadding * 2f
                                ).coerceAtMost(maxWidth - Spacing.bottomBarHorizontalInset * 2f)
                            FloatingNavigationBar(
                                modifier = Modifier
                                    // COUI 胶囊高度在库里写死 56dp 且无对外参数（不改 COUI 源码），
                                    // 在项目里把整条底栏等比放大 60/56：胶囊 56→60dp，图标/文字/间距同比
                                    // 放大不变形，COUI 原生描边/聚光/按压形变/毛玻璃全部保留。
                                    // 变换原点钉在胶囊底边中心，只向上多长出 4dp，水平居中不变；
                                    // 命中区跟随图层变换同步放大。
                                    // 底距对齐悬浮胶囊：COUI 原生胶囊底边距导航栏 NavigationBarDistance(8dp)，
                                    // 悬浮胶囊贴导航热区上缘（无导航栏时兜底 20dp），按两者差值平移对齐。
                                    // 宽度先按 缩放前宽度约束，缩放后可见胶囊最外层总宽 = 悬浮胶囊宽。
                                    // FloatingNavigationBar 内部自带 `.padding(horizontal = HorizontalOutSidePadding=16dp)`
                                    // （缩放前、左右各一份，会吃掉传入宽度 32dp），所以传入宽度要补回这 32dp。
                                    .width(
                                        couiBarWidth / COUI_BAR_SCALE +
                                            FloatingNavigationBarDefaults.HorizontalOutSidePadding * 2f
                                    )
                                    .graphicsLayer {
                                        val scale = COUI_BAR_SCALE
                                        scaleX = scale
                                        scaleY = scale
                                        val insetPad = (navBottom - FloatingNavigationBarDefaults.NavigationBarDistance)
                                            .coerceAtLeast(0.dp)
                                        if (size.height > 0) {
                                            val capsuleBottom = size.height -
                                                insetPad.toPx() -
                                                FloatingNavigationBarDefaults.VerticalOutSidePadding.toPx()
                                            transformOrigin = TransformOrigin(0.5f, capsuleBottom / size.height)
                                        }
                                        val actualGap = insetPad + FloatingNavigationBarDefaults.VerticalOutSidePadding
                                        translationY = (actualGap - floatingDialogBottomGap(navBottom)).toPx()
                                    },
                                materialEffect = couiMaterialEffectsEnabled,
                            ) {
                                tabPages.forEachIndexed { tab, pageIndex ->
                                    val destination = mainPagerPages[pageIndex]
                                    val merged = mergeRecords && destination.route == "favorites"
                                    // ColorOS 17底栏图标（icon 未选中镂空 / selectedIcon 选中填充）：
                                    // 收藏、设置、历史、我的（合并）用 COUI 图标 + 自绘实心变体；
                                    // 首页未选中用自绘镂空房子，选中沿用悬浮胶囊/普通样式的实心 Miuix Home
                                    val (icon, selectedIcon) = when (destination.route) {
                                        "home" -> AppIcons.HomeOutline to destination.icon
                                        "favorites" -> if (merged) {
                                            COUIIcons.Contacts to AppIcons.ContactsFill
                                        } else {
                                            COUIIcons.Favorites to COUIIcons.FavoritesFill
                                        }
                                        "history" -> COUIIcons.Recent to AppIcons.HistoryFill
                                        "settings" -> COUIIcons.Settings to COUIIcons.SettingsFill
                                        else -> {
                                            val fallback = if (merged) AppIcons.Mine else destination.icon
                                            fallback to fallback
                                        }
                                    }
                                    FloatingNavigationBarItem(
                                        selected = mainPagerState.selectedPage == pageIndex,
                                        onClick = { selectTab(tab) },
                                        icon = icon,
                                        label = if (merged) "我的" else destination.label,
                                        selectedIcon = selectedIcon,
                                    )
                                }
                            }
                            }
                            }
                        }
                    } else {
                    FloatingBottomBar(
                        modifier = if (normalBottomBar) {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectTapGestures { }
                                }
                        } else {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .pointerInput(Unit) {
                                    detectTapGestures { }
                                }
                                .padding(
                                    start = Spacing.bottomBarHorizontalInset,
                                    end = Spacing.bottomBarHorizontalInset,
                                    bottom = bottomPadding,
                                )
                        },
                        selectedIndex = currentTab,
                        onSelected = { tab -> selectTab(tab) },
                        tabsCount = tabPages.size,
                        backdrop = bottomBarBackdrop,
                        blurEnabled = blurEnabled,
                        glassEnabled = glassEnabled,
                        normalStyle = normalBottomBar,
                        bottomInset = if (normalBottomBar) navBottom else 0.dp,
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
                                normalStyle = normalBottomBar,
                            ) {
                                // 颜色不手动指定，由 FloatingBottomBar 的 LocalContentColor 自动着色
                                Icon(
                                    imageVector = if (merged) AppIcons.ContactsFill else destination.icon,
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
            CouiUpdateDialog(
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

            // COUI 全局浮层宿主：OverlayDropdownPreference 的下拉菜单等通过全局弹窗状态渲染，
            // 必须挂在根级全屏层（且在 COUI 主题内），否则点击下拉行只改状态、屏幕上看不到菜单
            CouiDialogTheme {
                COUIPopupHost()
            }

        }
        }
        }
        }
    }
}
