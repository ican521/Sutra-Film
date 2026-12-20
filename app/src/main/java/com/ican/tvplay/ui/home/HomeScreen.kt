package com.ican.tvplay.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.utils.pressable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ican.tvplay.R
import com.ican.tvplay.data.BUILTIN_DOUBAN_SITE_KEY
import com.ican.tvplay.data.HOME_BUILTIN_CATEGORY_ID
import com.ican.tvplay.data.HOME_REC_CATEGORY_ID
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.model.VideoCategory
import com.ican.tvplay.data.remote.DoubanChannels
import com.ican.tvplay.data.remote.DoubanFeedSource
import com.ican.tvplay.data.remote.TvBoxSite
import com.ican.tvplay.data.remote.VodStyle
import com.ican.tvplay.ui.HomeViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.ArcStretchSpinner
import com.ican.tvplay.ui.components.EmptyState
import com.ican.tvplay.ui.components.barBackdropLayer
import com.ican.tvplay.ui.components.barBlurBackground
import com.ican.tvplay.ui.components.barContainerColor
import com.ican.tvplay.ui.components.dialogBottomMargin
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.components.siteShortName
import com.ican.tvplay.ui.components.topLevelContentPadding
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.theme.SelectionFillAlpha
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.SquircleShape
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.math.roundToInt

/** 顶部分类 Tab 行高度（与 [UnderlineTabRow] 默认高度一致，用于确定性计算顶区展开总高） */
private val TabRowHeight = 42.dp

/** 分类 Tab 选中态缩放：19sp / 16sp，保持原视觉大小，仅用绘制层缩放做过渡 */
private const val TAB_SELECTED_SCALE = 19f / 16f

/** 分类 Tab 文字选中/取消的缩放与颜色过渡时长 */
private const val TAB_TEXT_ANIM_MS = 100

/** 卡片逐个渐显：相邻卡片启动间隔（毫秒），与跨站源搜索页一致 */
private const val CARD_FADE_STAGGER_MILLIS = 60L

/** 卡片错峰索引上限：超出的卡片不再累加延迟 */
private const val CARD_FADE_MAX_STAGGER_INDEX = 6

/** 单张卡片淡入时长（毫秒），与跨站源搜索页一致 */
private const val CARD_FADE_IN_MILLIS = 200
/** 触底前预取的卡片数：还剩这么多张就开始拉下一页，不必等滑到最底部才转圈 */
private const val LOAD_MORE_PREFETCH_COUNT = 6

/** 首页等待动画最短展示时长（毫秒）：网络过快时不至于一闪而过 */
private const val LOADING_MIN_SHOW_MILLIS = 350L

/** pager 是否已停稳：不在滚动，且偏移已归位。拖动中 / 松手回弹中都为 false */
private fun PagerState.isIdle(): Boolean =
    !isScrollInProgress && abs(currentPageOffsetFraction) < 0.01f

/**
 * 把网格对齐到「折叠态顶部」：item 0 的偏移 = 折叠量。
 * 用单次 scrollToItem(index, offset) 完成，不经过「先归 0 再滚回」的中间态，
 * 避免折叠量在中间帧被读成 0，导致搜索行闪一下。
 */
private suspend fun alignGridToCollapse(gs: LazyGridState, collapsePx: Float) {
    // 正被手指拖动 / 惯性滚动的页一律不动：横滑切页后用户常常立刻在新页上竖滑，
    // 此时任何「拉回折叠位置」都会与手指抢滚动，表现为卡住 + 上下抖动
    if (gs.isScrollInProgress) return
    val target = collapsePx.roundToInt()
    if (gs.firstVisibleItemIndex == 0 && gs.firstVisibleItemScrollOffset == target) return
    // index == 0 时用同步版：dispatchRawDelta 立即生效、不会被其他滚动取消，
    // 避免切页时 scrollToItem 被并发滚动打断后静默失败（网格停在 offset=0，卡片与 Tab 之间露出空白）
    if (gs.firstVisibleItemIndex == 0) {
        mirrorGridToCollapse(gs, collapsePx)
        return
    }
    try {
        gs.scrollToItem(0, target)
    } catch (t: Throwable) {
        return
    }
}

/**
 * 同步版镜像：把停在顶部区的网格滚到折叠量。
 * 不用挂起的 scrollToItem —— 它会被更高优先级的滚动（用户拖动/惯性）打断并抛
 * CancellationException 而静默失败；dispatchRawDelta 立即生效、不会被打断。
 */
private fun mirrorGridToCollapse(gs: LazyGridState, collapsePx: Float) {
    // 同 alignGridToCollapse：拖动中的页不介入
    if (gs.isScrollInProgress) return
    if (gs.firstVisibleItemIndex != 0) return
    val delta = collapsePx.roundToInt() - gs.firstVisibleItemScrollOffset
    if (delta == 0) return
    gs.dispatchRawDelta(delta.toFloat())
}

/**
 * 沉浸式顶区的「海报露出程度」：1 = 大海报正贴在屏幕最上沿，0 = 已滚出屏（顶区回到不透明底）。
 * 只在绘制阶段读滚动位置：滑动时只重绘顶区这一层，不触发重组。
 */
private fun heroBandReveal(state: LazyGridState, heroHeightPx: Float): Float {
    if (heroHeightPx <= 0f) return 0f
    if (state.firstVisibleItemIndex != 0) return 0f
    return (1f - state.firstVisibleItemScrollOffset / heroHeightPx).coerceIn(0f, 1f)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onVideoClick: (Video) -> Unit,
    onSearchClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onUrlPlayClick: () -> Unit,
    /** 榜单条目点击：把片名交给跨站源搜索页（榜单是豆瓣元数据，片源要现搜） */
    onRankTitleClick: (String) -> Unit = {},
    /** 历史按钮是否显示在首页顶栏：「历史按钮移到底栏」开启时为 false，搜索胶囊自动向右拓宽 */
    showHistoryButton: Boolean = true,
    /** 首页当前站源是否已加载完成（fongmi VodConfig.load 回调同语义）：未就绪时不出卡片、只显示加载态 */
    siteReady: Boolean = true,
) {
    val viewModel = appViewModel { HomeViewModel(this) }
    // 预加载收藏页：首页加载期间同步建好 CollectionViewModel 并等首条收藏数据，
    // 之后进入收藏页可直接拿到已就绪的卡片列表，不再等数据库首帧查询
    val collectionPrefetch = appViewModel { com.ican.tvplay.ui.CollectionViewModel(this) }
    LaunchedEffect(collectionPrefetch) {
        collectionPrefetch.favorites.first()
    }
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    val contentPadding = topLevelContentPadding()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    // 首屏缓存版本：首页「推荐」卡片晚到（启动先读磁盘、网络随后刷新）时，页面靠它重取一次
    val homeCacheVersion by viewModel.homeCacheVersion.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    // 豆瓣三榜（剧集/电影/动漫）：异步拉取，空列表时首页不留空白
    val rankBoards by viewModel.rankBoards.collectAsStateWithLifecycle()
    // 首轮榜单请求是否还没收尾：未收尾时先按真实布局画占位块，拉取失败才整块消失
    val rankPending by viewModel.rankPending.collectAsStateWithLifecycle()
    // 推荐页的内置片单（豆瓣，见 DoubanFeedSource）：不依赖站源，没配站源也有内容
    val doubanShelves by viewModel.doubanShelves.collectAsStateWithLifecycle()
    // 顶部大横卡轮播（剧集热榜前 3 + 最新电影前 2）：空列表时显示空海报占位，不隐藏
    val heroItems by viewModel.heroItems.collectAsStateWithLifecycle()
    // 个性化「沉浸式海报」：开 = 每个站源第一个分类页顶部铺通栏大海报，平板不出侧栏；
    // 关 = 维持原样式（只有豆瓣内置首页有 hero，平板带右侧榜单侧栏）
    val immersiveHero by viewModel.immersiveHero.collectAsStateWithLifecycle()
    // 平板横屏时 hero 右侧会占用一榜（动漫榜；缺失时退到最后一个榜）：
    // 这一榜要从下方榜单里剔掉，否则同一个榜在页面上出现两次。
    // 沉浸式没有侧栏，这一榜留在下方三榜里，不剔
    val heroSideBoard = remember(rankBoards) {
        rankBoards.firstOrNull { it.title == "动漫榜" } ?: rankBoards.lastOrNull()
    }
    // 侧栏位：尺寸允许（平板横屏宽屏）就先留出；真实侧栏要等榜单数据
    val heroSideSlot = !immersiveHero && heroShowsSideBoard(LocalWindowInfo.current.containerDpSize)
    val heroSideEnabled = heroSideSlot && heroSideBoard != null
    // 侧栏占位：尺寸允许、榜单还没到、首轮请求也没收尾 → 右侧先画空侧栏，
    // 让冷启动首帧就是「hero 窄卡 + 侧栏 + 下方榜单」三块，数据到达就地替换
    val heroSidePlaceholder = heroSideSlot && !heroSideEnabled && rankPending
    val pageRankBoards =
        if (heroSideEnabled) rankBoards.filterNot { it === heroSideBoard } else rankBoards
    // 首页列数自定义（null = 默认自适应）：普通卡 / 宽卡，横屏与竖屏各自一套
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val wideColumnsLand by viewModel.wideColumnsLandscape.collectAsStateWithLifecycle()
    val wideColumnsPort by viewModel.wideColumnsPortrait.collectAsStateWithLifecycle()
    // 当前站源 key：切站后即使新旧站分类 id 完全相同，也要强制各页重新取数（修复切站后首页内容不刷新）
    val currentSiteKey by viewModel.currentSiteKey.collectAsStateWithLifecycle()
    // 站点声明的卡片样式（fongmi Site.style）：一直播整站宽卡就来自这个字段
    val siteStyle by viewModel.siteStyle.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // 切站源加载态（统一「缓冲」阶段）：选新站先淡出旧内容，分类 Tab 与首页首屏卡片都就绪后一起淡入。
    // 两条规则：① 300ms 内就绪 → 直接淡入，不出现转圈；② 超过 1.2s 仍未就绪 → 先把 Tab 放出来（导航可用），
    // 卡片区继续转圈，等卡片就绪后再淡入内容
    var switching by remember { mutableStateOf(false) }
    var categoriesReady by remember { mutableStateOf(false) }
    var firstPageReady by remember { mutableStateOf(false) }
    var tabsPeeking by remember { mutableStateOf(false) }
    var showSwitchSpinner by remember { mutableStateOf(false) }
    // 站源空态（分类为空）的下拉刷新态：与首页网格的 refreshing 分开，互不影响
    var emptyRefreshing by remember { mutableStateOf(false) }
    var pendingSiteKey by remember { mutableStateOf<String?>(null) }
    val tabsSwitchAlpha by animateFloatAsState(
        targetValue = if (switching && !tabsPeeking) 0f else 1f,
        animationSpec = tween(150),
        label = "tabsSwitchAlpha",
    )
    val contentSwitchAlpha by animateFloatAsState(
        targetValue = if (switching) 0f else 1f,
        animationSpec = tween(150),
        label = "contentSwitchAlpha",
    )
    // 只有淡入淡出真正在播（alpha != 1）时才挂 graphicsLayer：
    // 平时 alpha=1 挂着的图层纯属每帧多一次离屏记录 + 合成的开销
    val contentFading by remember { derivedStateOf { contentSwitchAlpha != 1f } }
    val tabsFading by remember { derivedStateOf { tabsSwitchAlpha != 1f } }

    // 卡片逐条渐显只在「App 启动首次加载」和「切换站源后的首次加载」播放；
    // 分类 Tab 切换（点击 chip 翻页 / 手势滑动）不播：pager 一旦发生用户滚动就关闭，
    // 直到再次切换站源才重新开启。开关存放在 ViewModel 中，页面被回收重建也不会重播
    val animateNewCards by viewModel.animateCards.collectAsStateWithLifecycle()

    // 顶部 Tab 列表：
    // ① 内置「首页」（我们自己的豆瓣大卡 + 三榜 + 五块片单）只属于「豆瓣（内置）」站源，
    //    普通配置站源下不出现，进去直接是站源自己的「推荐」位 / 分类；
    // ② 默认站源就是「豆瓣（内置）」（见 SettingsRepository.siteKey），所以冷启动首帧
    //    currentSiteKey 一上来就是内置 key，不再需要「key 为空时凭空补一页首页」的兜底；
    // ③ 其余情况 = 纯站源分类。
    val tabs = remember(categories, currentSiteKey) {
        val builtin = if (currentSiteKey == BUILTIN_DOUBAN_SITE_KEY) {
            listOf(VideoCategory(id = HOME_BUILTIN_CATEGORY_ID, name = "首页"))
        } else {
            emptyList()
        }
        builtin + categories
    }
    // 默认选中第一个 Tab；已选中的分类在新 tabs 里不存在（关掉内置页 / 切站）时回落到第一个
    LaunchedEffect(tabs, selectedCategory) {
        if (tabs.isEmpty()) return@LaunchedEffect
        if (tabs.none { it.id == selectedCategory }) {
            viewModel.selectCategory(tabs.first().id)
        }
    }

    // 淡入只有一个触发点：分类就绪 + 首屏第一页卡片就绪，两端都满足才结束切换（Tab 与卡片一起淡入）
    LaunchedEffect(switching, categoriesReady, firstPageReady) {
        if (switching && categoriesReady && firstPageReady) {
            switching = false
            tabsPeeking = false
            pendingSiteKey = null
        }
    }

    // 时间阈值 + 最后保险：
    // ① 300ms 后才显示转圈（快源直接淡入，不闪一下转圈）；
    // ② 累计 1.2s 仍未就绪 → 先放 Tab 出来，卡片区继续转圈；
    // ③ 累计约 25s 兜底结束切换，避免站源异常时首页被锁死
    LaunchedEffect(switching) {
        if (!switching) {
            showSwitchSpinner = false
            tabsPeeking = false
            return@LaunchedEffect
        }
        delay(300)
        if (switching) showSwitchSpinner = true
        delay(900)
        if (switching) tabsPeeking = true
        delay(23_500)
        if (switching) {
            switching = false
            pendingSiteKey = null
        }
    }

    // 顶部分类 pager：每个分类一页（第 0 页 = 第一个分类）
    val pagerState = rememberPagerState(pageCount = { tabs.size })

    // 用户一旦滚动 / 翻页 pager（点 chip 或手势），本次会话就不再播放逐条渐显
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .filter { it }
            .collect { viewModel.stopCardStagger() }
    }

    // pager 滑动停止后 → 同步分类选中态到 ViewModel
    LaunchedEffect(pagerState.settledPage) {
        val index = pagerState.settledPage
        val id = tabs.getOrNull(index)?.id
        if (id != selectedCategory) {
            viewModel.selectCategory(id)
        }
    }

    // 点击 chip → pager 平移翻页（非瞬跳）；点击瞬间记录目标 index，高亮立即响应
    var tappedChipIndex by remember { mutableStateOf<Int?>(null) }
    val onChipClick: (Int) -> Unit = { index ->
        tappedChipIndex = index
        scope.launch { pagerState.animateScrollToPage(index) }
    }
    // 「更多 ›」是页面内部（列表里）的点击：抬手时 pager 的手势链还没释放，
    // 同帧调 animateScrollToPage 会被用户输入的滚动优先级取消 —— 表现就是顶部高亮切了、页面没动。
    // 先让出一帧再滚；滚完校验落点，没到位就硬跳兜底，保证一定切到目标分类。
    val onMoreToCategory: (Int) -> Unit = { index ->
        tappedChipIndex = index
        scope.launch {
            withFrameNanos { }
            runCatching { pagerState.animateScrollToPage(index) }
            if (pagerState.settledPage != index) pagerState.scrollToPage(index)
        }
    }
    // pager 滑动停止（含点击翻页完成、手势滑动）→ 清除点击态，指示器回归跟随 pager
    LaunchedEffect(pagerState.settledPage) {
        tappedChipIndex = null
    }

    // 站源选择弹窗：功能菜单里的「站源」呼出；数据与开关逻辑复用 HomeViewModel
    val siteToggleVersion by viewModel.siteToggleVersion.collectAsStateWithLifecycle()
    var showSitePicker by remember { mutableStateOf(false) }
    var siteList by remember { mutableStateOf<List<TvBoxSite>>(emptyList()) }
    LaunchedEffect(showSitePicker) {
        if (showSitePicker) siteList = viewModel.listSites()
    }

    // 左上角圆形按钮的功能菜单（站源 / 链接解析 / 筛选）与分类筛选面板
    var showQuickMenu by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    // 每个分类当前生效的筛选条件（fongmi extend）。key = "站点key|分类id"，切站/切分类互不干扰；
    // 没有记录时回落到站点声明的 init 默认值（fongmi 进分类即带 init）
    val filterExtends = remember { mutableStateMapOf<String, Map<String, String>>() }
    val currentCategory = remember(tabs, selectedCategory) {
        tabs.firstOrNull { it.id == selectedCategory }
    }

    val density = LocalDensity.current

    // 搜索行滚动折叠（严格 glued：折叠量 = 列表滚动量）：
    // 上滑列表滚多少收多少、下滑滚多少展多少，卡片始终贴着搜索行底缘，栏无任何自主运动；
    // 列表已在顶部时下拉过界量也用于展开；只改顶区高度、不碰网格布局，无反馈回路
    // 搜索行上方留白（状态栏下缘 → 搜索胶囊顶）：16dp
    val homeSearchTopGap = 16.dp
    // 最大收起量 = 搜索行上方留白 16dp + HomeTopBar 固定 48dp（不含状态栏：状态栏由固定 Spacer 占位
    // 不折叠，否则收起后 Tab 行顶到屏幕最顶端与状态栏重叠），直接计算（不做实测回写，杜绝测量振荡）。
    // 量化成整像素：折叠量同时驱动「顶栏 Layout 的 shift（roundToInt）」和「网格 contentPadding 对齐」，
    // 若保留小数（如 170.5，Layout 取 171 而网格取 170）新页卡片顶部会比 Tab 行底缘低 1px，露出 1px 缝隙
    val searchRowMaxCollapsePx = with(density) {
        (homeSearchTopGap + 48.dp).toPx()
    }.roundToInt().toFloat()
    // 顶区「展开状态」总高度 → 每页网格固定顶部 contentPadding。
    // 确定性计算，不做实测回写：实测值会受「顶栏毛玻璃」开关引起的重排影响出现瞬时偏差，
    // 从而抖动网格 padding 并导致搜索行折叠短时卡住 / 内容错位
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeightPx = with(density) {
        statusBarTopDp.toPx() + searchRowMaxCollapsePx +
            (Spacing.categoryTabVertical * 2 + TabRowHeight).toPx()
    }.roundToInt().toFloat()
    var searchRowCollapsePx by remember { mutableFloatStateOf(0f) }
    // 折叠量的「非 State 快照」：滑动时 searchRowCollapsePx 每帧都在变，只有必须在组合阶段
    // 一次性取初值的地方（新建 LazyGridState 的初始滚动位置）才读它。
    // 若在页面组合里直接读该 state，折叠量一变整页内容 lambda 就重组 —— LazyGrid 的 item 内容 lambda
    // 每帧换一个实例，会让所有可见卡片一起重组（快速滑动掉帧的主因之一）。
    val collapseSnapshotPx = remember { intArrayOf(0) }
    // 各页网格状态表：切页时用于把目标页滚动位置对齐折叠量
    val gridStates = remember { mutableStateMapOf<Int, LazyGridState>() }
    // 网格写串行锁：三个钩子（数据装载 / 横向逐帧同步 / settle 对齐）对同一页网格的
    // scrollToItem 串行化，杜绝互相打断滚动中间态，导致某页「网格 offset 与折叠量脱钩」
    val gridLock = remember { Mutex() }

    // 折叠量改为「滚动增量驱动」：不管列表滚到多深，向下拖动都立即展开搜索行、向上拖动立即收起
    //（旧做法把折叠量绑在网格位置 index==0 的 offset 上，必须先滚回最顶部才可能展开）。
    // 用网格真实消费的增量 consumed.y（而不是 available.y）：miuix 跨轴手势层在横向切页时
    // 转发的纵向增量并没有被网格消费，consumed.y == 0，天然不会污染折叠量。
    // collapseRaw 保留小数累积，避免每帧取整把 <1px 的增量吃掉导致收不满 / 展不回。
    var collapseRaw by remember { mutableFloatStateOf(0f) }
    // 统一入口：按「展开像素」增减折叠量（正数=展开），并回写成整像素
    //（顶栏 shift 与网格 offset 必须用同一个整数，否则新页卡片顶部会露出 1px 缝隙）
    fun applyCollapseExpand(expandPx: Float) {
        collapseRaw = (collapseRaw - expandPx).coerceIn(0f, searchRowMaxCollapsePx)
        val c = collapseRaw.roundToInt().toFloat()
        if (c != searchRowCollapsePx) {
            searchRowCollapsePx = c
            collapseSnapshotPx[0] = c.toInt()
        }
    }
    val gridScrollSync = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.y != 0f) applyCollapseExpand(consumed.y)
                return Offset.Zero
            }
        }
    }

    // 「网格顶部滚动量 = 折叠量」不变量：所有已组合的页（含 beyondViewport 预渲染的邻页）
    // 只要停在顶部区（firstVisibleItemIndex == 0）就必须严格等于当前折叠量，且双向维持。
    // 该不变量由两个钩子维持：
    //   ① 非当前页在「组合 / 数据装载完成」后立即对齐 → 预渲染邻页滑入前已就位；
    //   ② 横向拖动 / 翻页期间逐帧把「本次起页以外」的页对齐到当前折叠量 → 真正切过去时目标页
    //      在进入可视区前就已就位；起页全程不参与，故「拖向另一页但没切过去、又滑回」不会丢进度。
    // 不再使用「settle 后重置当前页」：pager 越半回弹的取消拖动也会触发 settle，
    // 会把用户留在本页的滚动进度清掉。

    // 折叠纯跟手、松手无吸附：手指停在哪，搜索行就停在哪（对齐 fongmi）

    // 钩子②：横向拖动 / 翻页（含点击 chip 的翻页动画）期间，持续把离屏页对齐到当前折叠量。
    // 关键覆盖：用户先纵向滚动改变折叠量、松手后又横向切页——
    // 邻页必须跟着吸附动画逐帧同步，否则滑入瞬间顶部会空出折叠量像素。
    // 对齐函数在「已对齐」时直接返回，故静止/已对齐状态下不产生任何额外滚动与布局开销
    LaunchedEffect(Unit) {
        var wasMoving = false
        snapshotFlow { !pagerState.isIdle() }
            .collect { moving ->
                if (moving == wasMoving) return@collect
                wasMoving = moving
                if (!moving) return@collect
                // 记录本次拖动/翻页的起页：整个过程中它都不参与对齐，
                // 这样「向另一页拖动但没切过去、又滑回本页」时，本页的滚动进度原样保留
                val origin = pagerState.currentPage
                while (!pagerState.isIdle()) {
                    val collapse = searchRowCollapsePx
                    gridLock.withLock {
                        for ((p, gs) in gridStates) {
                            if (p == origin) continue
                            // 落点页（正在滑入屏幕的那页）也不参与逐帧对齐：settle 动画期间
                            // 用户可能已经把手指落在它上面开始竖滑，逐帧拉回会与之抢滚动
                            if (p == pagerState.targetPage) continue
                            // 不限于「停在顶部区」的页：离屏邻页（哪怕已深度滚动）也在拖动开始时
                            // 立刻回到「折叠态顶部」。这样真正切过去时目标页在进入可视区前就已就位，
                            // 松手后不会再有可见的跳一下。
                            alignGridToCollapse(gs, collapse)
                        }
                    }
                    withFrameNanos { }
                }
            }
    }

    // 折叠纯跟手（对齐 fongmi）：松手不做吸附，手指停在哪搜索行就停在哪

    // 钩子③：翻页停稳后按「最终落点页」统一对齐：
    // ① 真正切到别的页 → 所有页（含新落点页）回到折叠态顶部，离开的页不保留旧滚动进度，
    //    返回上一页时进度已重置；同时修正预渲染邻页可能停在 offset=0、与折叠量脱钩导致的
    //    「卡片与 Tab 之间一大片空白、下拉也无法展开搜索栏」的问题
    // ② 越半回弹取消拖动（落点页未变）→ 保留当前页进度，只对齐离屏邻页
    var lastSettledPage by remember { mutableIntStateOf(pagerState.settledPage) }
    LaunchedEffect(Unit) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            val pageChanged = settled != lastSettledPage
            lastSettledPage = settled
            val collapse = searchRowCollapsePx
            gridLock.withLock {
                for ((p, gs) in gridStates) {
                    if (!pageChanged && p == settled) continue
                    // 落点页可能就是用户手指正在竖滑的那页：改用同步镜像（dispatchRawDelta），
                    // 它是瞬时位移而不是挂起滚动，不会打断用户拖动；不在顶部区时自动 no-op
                    if (pageChanged && p == settled) {
                        mirrorGridToCollapse(gs, collapse)
                        continue
                    }
                    alignGridToCollapse(gs, collapse)
                }
            }
        }
    }

    // hero 大卡在窗口里的矩形（由卡片布局后上报），给下面的「手势闸门」判断按下点是否落在卡内。
    // 没上报（还没布局 / 当前分类没有 hero）时为 null，闸门一律不介入，切 Tab 完全不受影响。
    var heroWindowRect by remember { mutableStateOf<Rect?>(null) }
    // 本节点在窗口里的原点：指针事件坐标是节点本地坐标，换算成窗口坐标才能和 hero 矩形比较
    var selfOrigin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .onGloballyPositioned { selfOrigin = it.boundsInWindow().topLeft }
            // 手势闸门：只在「按在 hero 大卡上」时介入。横向位移超过 touchSlop 就 consume，
            // 让 miuix 的 CrossAxisInterceptor 看到 isConsumed 后放弃切 Tab（它内部有这段判断），
            // 卡内横滑才能只翻卡片；竖向先到阈值就直接退出，把滚动完整让给首页列表。
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val rect = heroWindowRect ?: return@awaitEachGesture
                    if (!rect.contains(down.position + selfOrigin)) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    var blocking = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        // 用未消费位移：这里本身就可能是被上游消费过的串（例如别的识别器）
                        dx += change.positionChangeIgnoreConsumed().x
                        dy += change.positionChangeIgnoreConsumed().y
                        if (!blocking) {
                            val ax = abs(dx)
                            val ay = abs(dy)
                            if (ax > slop && ax > ay) {
                                blocking = true
                            } else if (ay > slop) {
                                // 竖向意图：让列表接管
                                break
                            }
                        }
                        if (blocking) change.consume()
                    }
                }
            },
    ) {
        // 禁用分类 Tab 栏 + 内容 Pager 的边界 overscroll 回弹效果
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {

        // 内容层（切站源时与顶部 Tab 一起淡出旧卡片，新内容就绪后一起淡入）
        // 毛玻璃：这一层同时登记给顶区 backdrop 采样（首页顶区是通栏毛玻璃，内容从下面滚过）
        Box(
            modifier = Modifier
                .barBackdropLayer()
                .then(
                    if (contentFading) {
                        Modifier.graphicsLayer { alpha = contentSwitchAlpha }
                    } else {
                        Modifier
                    },
                ),
        ) {

        // 内容区 pager：相邻页预渲染（beyondViewportPageCount=1）；
        // 每页数据完全独立于 selectedCategory（按 page index 从 categories 直接取对应分类 + 独立缓存），
        // 不再等 settle 同步后才更新 — 避免「目标页先显示旧内容再刷新」
        // 手势：分类切页仍用 miuix 跨轴拦截（CrossAxisInterceptor）识别横滑，保留「横滑切 Tab」；
        // 但页面根节点上还有一道闸门（heroShield）——手指按在首页 hero 大卡上时由闸门先消费，
        // 识别器检测到 change.isConsumed 就自动放弃，于是卡内横滑只翻卡片、不切 Tab
        val pagerFling = PagerDefaults.flingBehavior(pagerState, snapAnimationSpec = PagerNavigationSpringSpec)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .pagerGestureOverride(pagerState, PagerInterceptionMode.CrossAxisInterceptor),
            beyondViewportPageCount = 0,
            userScrollEnabled = false,
            flingBehavior = pagerFling,
            pageNestedScrollConnection = PagerGestureNestedScrollConnection,
        ) { page ->
            val pageContentPadding = PaddingValues(
                start = contentPadding.calculateLeftPadding(LayoutDirection.Ltr),
                end = contentPadding.calculateRightPadding(LayoutDirection.Ltr),
                // 顶部 = 展开态顶区高度（固定值，不随折叠变化）：内容可滚动到顶区下方，被毛玻璃透出
                top = with(density) { topBarHeightPx.toDp() },
                bottom = contentPadding.calculateBottomPadding(),
            )

            // 每页对应一个分类：按 page 直接取 categories，独立加载该分类数据
            // key 含 currentSiteKey：切站后分类 id 相同时也强制重载新站内容
            val pageCategory = tabs.getOrNull(page)
            // 初始值同步查全局缓存：切 tab 回来时直接铺卡片，不走转圈（fongmi 同款）
            val pageVideos = remember(page, pageCategory?.id, currentSiteKey) {
                val cached = pageCategory?.id?.let { viewModel.cachedCategoryVideosSync(it) }
                mutableStateOf(cached ?: emptyList())
            }
            // 网盘目录钻取栈：每项 = (文件夹 id, 文件夹名)。进入子目录压栈，返回键退栈
            // （对齐 fongmi FolderFragment.openFolder 的 hide+add+addToBackStack）
            val folderStack = remember(page, pageCategory?.id, currentSiteKey) {
                mutableStateOf<List<Pair<String, String>>>(emptyList())
            }
            // 分类筛选（fongmi extend）：站点声明的 init 是默认值，用户改过就用用户的选择。
            // 与默认值等价时仍走首屏缓存，只有真正换了条件才直连站点。
            val defaultExtend = remember(pageCategory?.id, pageCategory?.filters) {
                pageCategory?.filters.orEmpty().mapNotNull { f ->
                    f.init?.takeIf { it.isNotBlank() }?.let { f.key to it }
                }.toMap()
            }
            val pageExtend = pageCategory?.id
                ?.let { filterExtends["$currentSiteKey|$it"] }
                ?: defaultExtend
            val isDefaultExtend = pageExtend == defaultExtend
            // 卡片形状：完全按 fongmi 的语义，不做任何内容猜测。完整优先级链（逐行对应 fongmi）：
            // ① TypeFragment.getStyle()：目录钻取页 → Style.list()；
            // ② Site.getStyle(classStyle)：站点 style 优先，其次分类 style（bean/Class.getStyle），最后 Style.rect()；
            // ③ Vod.getStyle(baseStyle)：本页首条自带的 style/land/circle/ratio 再覆盖上面两层；
            // ④ setStyle()：isList() → 单列，isLand()（rect 且 ratio>1）→ 宽卡，其余 → 5:7 竖卡网格。
            // 以前按 type_flag、目录卡、外链 id 去猜形状的规则全部删除 —— 那会把真影视内容误切成 4:3 宽卡
            val folderPage = folderStack.value.isNotEmpty()
            // 内置「首页」：hero 大卡、三榜、五块片单各有自己的灰色占位（数据到了原地替换），
            // 这一页不再叠居中转圈 —— 只有这一页，站源分类页仍然靠转圈做首次加载反馈
            val builtinHomePage = pageCategory?.id == HOME_BUILTIN_CATEGORY_ID && !folderPage
            val categoryStyle = remember(pageCategory?.cardStyleType, pageCategory?.cardStyleRatio) {
                pageCategory
                    ?.takeIf { it.cardStyleType.isNotBlank() }
                    ?.let { VodStyle(it.cardStyleType, it.cardStyleRatio.toDouble()) }
            }
            // fongmi Class.isFolder()：分类自己声明 type_flag == "1" 时它本身就是目录型分类，
            // FolderFragment 以 folder=true 建 TypeFragment，getStyle() 直接返回 Style.list()，
            // 站点级 style（我的云盘那种 oval）会被跳过
            val classIsFolder = pageCategory?.typeFlag?.trim() == "1"
            // 卡片形状在组合阶段直接推导，不再存成独立 State：
            // 存状态时 remember 的 key 带 folderPage，按返回键退栈会让它重建回默认 GRID，
            // 而 pageVideos 里的旧列表还在 —— 于是先用海报网格画一帧、LaunchedEffect 再把形状改回 list，
            // 表现就是返回时闪一下（图一）。推导值永远和「声明 + 当前列表」同帧一致，没有中间帧。
            val itemStyle = pageVideos.value.firstOrNull()
                ?.takeIf { it.cardStyleType.isNotBlank() }
                ?.let { VodStyle(it.cardStyleType, it.cardStyleRatio.toDouble()) }
            val baseStyle = when {
                folderPage || classIsFolder -> VodStyle("list", 0.0)
                else -> siteStyle ?: categoryStyle ?: VodStyle("rect", 0.75)
            }
            // fongmi Result.getStyle(base)：本页首条自带 style 覆盖基线
            val declared = itemStyle ?: baseStyle
            // 四态（对齐 fongmi Style → ViewType）：竖卡网格 / 横版宽卡 / 单行列表 / 圆形卡
            val cardShape = when {
                declared.isList() -> HomeCardShape.LIST
                declared.isOval() -> HomeCardShape.OVAL
                declared.isLand() -> HomeCardShape.WIDE
                else -> HomeCardShape.GRID
            }
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                LaunchedEffect(pageCategory?.id, cardShape, pageVideos.value.size) {
                    val src = when {
                        itemStyle != null -> "item"
                        folderPage || classIsFolder -> "folder"
                        siteStyle != null -> "site"
                        categoryStyle != null -> "category"
                        else -> "default"
                    }
                    android.util.Log.i(
                        "HomeCardMode",
                        "cat=${pageCategory?.id} src=$src " +
                            "flag=${pageCategory?.typeFlag} " +
                            "type=${declared.normalizedType()} ratio=${declared.effectiveRatio()} " +
                            "list=${declared.isList()} oval=${declared.isOval()} " +
                            "land=${declared.isLand()} " +
                            "n=${pageVideos.value.size} folders=${pageVideos.value.count { it.isFolder }}",
                    )
                }
            }
            // 已渐显的卡片索引：计时放在父层，卡片滑出屏幕被回收再滑回来不会重播。
            // 切站源 / 换分类 / 进出子目录都会重建该集合，从而重播一次逐个渐显
            var revealedCards by remember(page, pageCategory?.id, currentSiteKey, folderStack.value) {
                mutableStateOf<Set<Int>>(emptySet())
            }
            // 本次加载是否要播「错峰渐显」：只有真的转圈等过网络的那一轮才播。
            // 缓存命中（秒出）不播，下拉刷新（旧卡还在屏上，重播会闪）也不播
            var staggerLoad by remember(page, pageCategory?.id, currentSiteKey, folderStack.value) {
                mutableStateOf(false)
            }
            // 渐显总开关：启动 / 切站源仍走 ViewModel 的一次性开关，本次转圈加载也走同一套动画
            val staggerCards = animateNewCards || staggerLoad
            // 目录层级数据缓存（key = 目录栈拼成的路径，根目录为 ""）：
            // 按返回键退回上一级时直接复用已经加载过的列表，不再重新请求 ——
            // 否则退栈会让 LaunchedEffect 重跑，先转一下圈才把上一页内容铺出来
            val levelCache = remember(page, pageCategory?.id, currentSiteKey) {
                mutableStateMapOf<String, List<Video>>()
            }
            // 该页是否正在加载：显示居中等待动画，数据到达后关闭。
            // 不能用 folderStack 做 key：退栈会把它重置成 true，于是返回时必转一次圈。
            // 内置「首页」从不走站源加载（内容由豆瓣片单铺），初始就不必置 true。
            // 已有全局缓存时也不置 true：切 tab 回来直接铺卡片，不走转圈（fongmi 同款）
            var pageLoading by remember(page, pageCategory?.id, currentSiteKey) {
                val needLoading = pageCategory?.id != HOME_BUILTIN_CATEGORY_ID
                val hasCached = pageCategory?.id?.let { viewModel.cachedCategoryVideosSync(it) } != null
                mutableStateOf(needLoading && !hasCached)
            }
            // 空态「重新加载」的触发计数：自增后重跑下方加载 LaunchedEffect
            var reloadToken by remember(page, pageCategory?.id, currentSiteKey) {
                mutableStateOf(0)
            }
            // 下拉刷新：照抄 fongmi TypeFragment —— 动手时 setRefreshing(true)（见 onRefresh），
            // 数据回落时 setRefreshing(false)（见加载 effect 的 finally）。中间不做任何额外计时。
            var refreshing by remember(page, pageCategory?.id, currentSiteKey) {
                mutableStateOf(false)
            }
            // 本次加载是否必须绕过缓存（下拉刷新 / 空态重试都要真的重新请求，不能吃旧缓存）
            var bypassCache by remember(page, pageCategory?.id, currentSiteKey) {
                mutableStateOf(false)
            }
            // 触底分页（对齐 fongmi CustomScroller）：pageIndex 从 1 开始；
            // hasMore 由站源返回的 pageCount 决定（0 = 未给出，视为可一直翻，翻到空页再停）
            var pageIndex by remember(page, pageCategory?.id, currentSiteKey, folderStack.value, pageExtend) {
                mutableIntStateOf(1)
            }
            var hasMore by remember(page, pageCategory?.id, currentSiteKey, folderStack.value, pageExtend) {
                mutableStateOf(true)
            }
            var loadingMore by remember(page, pageCategory?.id, currentSiteKey, folderStack.value, pageExtend) {
                mutableStateOf(false)
            }
            // 分页追加标记：追加也会改变 pageVideos 列表，但此时绝不能执行「对齐到折叠位」，
            // 否则每次加载下一页都会把网格拉回第一页顶部（钩子①消费一次即清）
            var pagingAppended by remember { mutableStateOf(false) }
            LaunchedEffect(pageVideos.value, staggerCards) {
                // 不需要错峰渐显（缓存命中秒出 / 下拉刷新 / 常态滚动）：直接标记全部已显示
                if (!staggerCards) {
                    revealedCards = pageVideos.value.indices.toSet()
                    return@LaunchedEffect
                }
                // 转圈中、数据还没落地：等列表变化后的下一轮再播，
                // 不能在这里把 staggerLoad 清掉，否则数据到达时动画已经被关掉
                if (pageVideos.value.isEmpty()) return@LaunchedEffect
                val base = System.currentTimeMillis()
                pageVideos.value.indices
                    .filter { it !in revealedCards }
                    .forEachIndexed { idx, index ->
                        // 前若干张错峰，其后同批一起出现；用绝对时间计算，避免逐个累加
                        val wait = base +
                            idx.coerceAtMost(CARD_FADE_MAX_STAGGER_INDEX) * CARD_FADE_STAGGER_MILLIS -
                            System.currentTimeMillis()
                        if (wait > 0) delay(wait)
                        revealedCards = revealedCards + index
                    }
                // 一轮错峰只播一次：播完复位，之后滚动新进视口的卡片直接出现
                staggerLoad = false
            }
            // 首次进入该页、分类变化、切换筛选条件、切站源或进出子目录时触发加载
            LaunchedEffect(pageCategory?.id, currentSiteKey, siteReady, siteStyle, folderStack.value, reloadToken, homeCacheVersion, pageExtend) {
                if (pageCategory == null) {
                    pageLoading = false
                    refreshing = false
                    return@LaunchedEffect
                }
                // 内置「首页」= 我们自己的豆瓣片单（见 DoubanFeedSource），完全不依赖站源：
                // 站源没就绪也要能铺内容，不能像站源分类那样卡在加载态
                val builtinPage = pageCategory.id == HOME_BUILTIN_CATEGORY_ID
                // 冷启动站源未就绪（fongmi VodFragment.homeContent 的 showProgress + setCategories(empty)）：
                // 不铺缓存卡片、不发请求，只保持加载态；站源就绪后 currentSiteKey 变化会重启本 effect 再取数
                if (!siteReady && !builtinPage) {
                    pageLoading = true
                    refreshing = false
                    pageVideos.value = emptyList()
                    return@LaunchedEffect
                }
                // 本次是否强制走网络：下拉刷新 / 空态重试都置了这个标记，消费一次即清
                val forceNetwork = bypassCache
                bypassCache = false
                // 内置首页不取站源数据：卡片由 doubanShelves 按块渲染，这里只负责收掉加载态
                if (builtinPage) {
                    if (forceNetwork) viewModel.refreshDoubanFeed(force = true)
                    pageVideos.value = emptyList()
                    pageLoading = false
                    pageIndex = 1
                    hasMore = false
                    if (forceNetwork && currentCoroutineContext().isActive) refreshing = false
                    if (page == 0) firstPageReady = true
                    return@LaunchedEffect
                }
                val folder = folderStack.value.lastOrNull()
                val pathKey = folderStack.value.joinToString("/") { it.first }
                // 主动刷新时把该层旧数据作废（含之前写进去的空列表），保证重试 / 刷新真的重新请求
                if (forceNetwork) levelCache.remove(pathKey)
                // 目录层级缓存优先（退栈返回时命中）：直接铺卡片，连等待动画都不出现。
                // 筛选态不用也不写这层缓存：它只对应当前页的站点默认列表
                val levelCached = if (forceNetwork || !isDefaultExtend) null else levelCache[pathKey]
                if (levelCached != null) {
                    revealedCards = levelCached.indices.toSet()
                    pageVideos.value = levelCached
                    pageLoading = false
                    refreshing = false
                    pageIndex = 1
                    // 层级缓存只存已加载的卡片，不知道总页数：非推荐页保持可继续翻（翻到空页即停）
                    hasMore = pageCategory.id != HOME_REC_CATEGORY_ID
                    if (page == 0 && folder == null) firstPageReady = true
                    return@LaunchedEffect
                }
                // 命中启动预取缓存：直接铺卡片，不显示等待动画
                if (folder == null && !forceNetwork && isDefaultExtend) {
                    val cached = viewModel.cachedCategoryVideos(pageCategory.id)
                    if (cached != null) {
                        levelCache[pathKey] = cached
                        revealedCards = cached.indices.toSet()
                        pageVideos.value = cached
                        pageLoading = false
                        refreshing = false
                        pageIndex = 1
                        hasMore = pageCategory.id != HOME_REC_CATEGORY_ID
                        // 首屏第一页命中缓存即视为「卡片就绪」，切站缓冲据此结束
                        if (page == 0) firstPageReady = true
                        return@LaunchedEffect
                    }
                }
                // 下拉刷新时不清空、不盖居中转圈：旧卡片留在原地，指示器已经说明在刷新
                if (!forceNetwork) {
                    pageLoading = true
                    // 这一轮真的要转圈等网络（缓存分支上面已经 return 了）→ 出卡片时播错峰渐显
                    staggerLoad = true
                }
                val startedAt = System.currentTimeMillis()
                try {
                    val recTab = pageCategory.id == HOME_REC_CATEGORY_ID
                    var pageCount = 0
                    val list = when {
                        // 网盘目录：与分类页同款分页（fongmi FolderFragment → TypeFragment）
                        folder != null -> {
                            val p = viewModel.getFolderVideosPage(folder.first, 1)
                            pageCount = p.pageCount
                            p.videos
                        }
                        // 站源的「推荐」位是虚拟分类（卡片来自 homeContent）：下拉刷新重拉 homeContent；
                        // 普通分类下拉则绕开已访问缓存真发一次 categoryContent（对齐 fongmi）
                        recTab && forceNetwork -> viewModel.refreshHomeContent()
                        recTab -> viewModel.getCategoryVideos(
                            pageCategory.id,
                            refresh = forceNetwork,
                            extend = pageExtend,
                        )
                        else -> {
                            val p = viewModel.getCategoryVideosPage(pageCategory.id, 1, pageExtend, force = forceNetwork)
                            pageCount = p.pageCount
                            p.videos
                        }
                    }
                    // 第一页落地：重置页码，按 pageCount 决定是否还能继续翻（0 = 未给出，可继续）
                    pageIndex = 1
                    hasMore = !recTab && pageCount != 1
                    // 刷新拿到空结果（网络异常 / 源本身返回空）：保留旧卡片不清屏，
                    // 与「刷新时不清空」的既有观感一致
                    if (forceNetwork && list.isEmpty() && pageVideos.value.isNotEmpty()) {
                        android.util.Log.d("HomeRefresh", "refresh empty, keep ${pageVideos.value.size} cards")
                        return@LaunchedEffect
                    }
                    // 内容判定与缓存分支共用同一套规则（目录卡优先，其次频道卡）
                    // 最短展示时长：数据来得太快时也让等待动画完整走一小段，避免闪烁
                    val remain = LOADING_MIN_SHOW_MILLIS - (System.currentTimeMillis() - startedAt)
                    if (remain > 0 && !forceNetwork) delay(remain)
                    // 记进层级缓存：下次从子目录退回这一层时直接复用，不重新请求。
                    // 空结果不入缓存 —— 否则空态「重新加载」会命中空缓存，点多少次都不重试。
                    // 筛选态不碰这层缓存：里面存的必须是站点默认列表
                    if (folder == null && !isDefaultExtend) {
                        // 筛选结果只上屏，不进缓存
                    } else if (list.isEmpty()) {
                        levelCache.remove(pathKey)
                    } else {
                        levelCache[pathKey] = list
                    }
                    pageVideos.value = list
                    // 有内容且要播逐条渐显时，等第一张卡片淡入完成再收起等待动画；
                    // 下拉刷新不重播渐显（旧卡片本来就在屏上，重播会闪）
                    if (forceNetwork) {
                        revealedCards = list.indices.toSet()
                    } else if (list.isNotEmpty() && staggerLoad) {
                        // 和启动首屏一致：等第一张淡入完成再收转圈，避免「圈没了但卡片还是透明的」
                        delay(CARD_FADE_IN_MILLIS.toLong())
                    }
                } finally {
                    pageLoading = false
                    // fongmi setAdapter → swipeLayout.setRefreshing(false)：
                    // 只有本次刷新真正跑完才收圈；被取消（用户又拉了一次）时不收，
                    // 交给新一轮刷新自己收，避免上一轮的收尾把这一轮掐掉
                    if (forceNetwork && currentCoroutineContext().isActive) refreshing = false
                    // 首屏第一页的数据（含空结果）一落地就算就绪
                    if (page == 0 && folder == null) firstPageReady = true
                }
            }
            // 子目录内按返回键退回上一级（fongmi FolderFragment.goBack → popBackStack）
            BackHandler(enabled = folderStack.value.isNotEmpty()) {
                folderStack.value = folderStack.value.dropLast(1)
            }
            // 卡片点击：fongmi onItemClick 顺序 —— action → folder → 播放
            val onItemClick: (Video) -> Unit = { video ->
                when {
                    // 网盘配置入口：执行 SiteApi.action → Toast 返回 msg
                    video.action.isNotBlank() -> viewModel.executeDriveAction(video.action) { msg ->
                        if (msg.isNotBlank()) {
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    // 网盘文件夹：进入该目录（压栈），不再跳搜索/详情
                    video.isFolder -> folderStack.value = folderStack.value + (video.id to video.title)
                    // 豆瓣内置条目（首页内置片单 / 「豆瓣（内置）」站源分类）：没有站源 detail 接口，按片名去跨站源搜索
                    video.id.startsWith("douban-") ->
                        if (video.title.isNotBlank()) onRankTitleClick(video.title)
                    // 直达播放页：先把卡片元数据 + 当前站点缓存进 Players（与搜索页点卡片同款），
                    // 播放页一进去就是「顶部预览小窗 + 底部详情骨架」；
                    // 否则要等整站初始化 + 详情接口，期间只有黑屏和中间一个转圈
                    else -> {
                        viewModel.cacheCardForPlayer(video)
                        onVideoClick(video)
                    }
                }
            }
            // 只读非 State 快照：这里在页面组合阶段执行，读 searchRowCollapsePx 会被登记成
            // 「组合期读取」，折叠量一变（滑动时逐帧）整页内容就重组，可见卡片全部跟着重组
            val initialCollapse = collapseSnapshotPx[0]
            val gridState = remember(page) {
                LazyGridState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = initialCollapse)
            }
            // 注册到页表：切页/同步时按页取用；页面销毁时一并移除，避免残留 stale state 被同步逻辑空转
            DisposableEffect(page) {
                gridStates[page] = gridState
                // 新组合的页立即镜像到当前折叠量：initialCollapse 只在创建时快照一次，
                // 若此后折叠量已变（或创建时快照值已过期），该页会停在错的滚动位置（卡片不贴 Tab）
                if (page != pagerState.currentPage) {
                    mirrorGridToCollapse(gridState, collapseSnapshotPx[0].toFloat())
                }
                onDispose { gridStates.remove(page) }
            }
            // 钩子①：数据装载完成后立即把网格对齐到折叠量（不管是否当前页）
            // 快速滑动切页时，新页数据刚加载就同步，避免 grid 从 0 位置布局出现空白
            LaunchedEffect(pageVideos.value) {
                if (pageVideos.value.isEmpty()) return@LaunchedEffect
                // 分页追加：保持用户当前滚动位置，不做折叠对齐（否则会跳回第一页顶部）
                if (pagingAppended) {
                    pagingAppended = false
                    return@LaunchedEffect
                }
                gridLock.withLock { alignGridToCollapse(gridState, searchRowCollapsePx) }
            }
            // 钩子②：触底自动加载下一页（对齐 fongmi CustomScroller —— 滚到底才拉；
            // 内容不足一屏时，追加后仍到底会继续拉，直到填满一屏或站源没有更多）。
            // 观察键里带卡片数量：每次追加都会重新判定一次，等效 fongmi 的 checkMore。
            LaunchedEffect(pageCategory?.id, currentSiteKey, folderStack.value, pageExtend) {
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    // 提前 LOAD_MORE_PREFETCH_COUNT 张触发：让下一页在用户滑到底前就准备好，
                    // 避免到底才开始请求、底部转圈等
                    pageVideos.value.size to (
                        info.totalItemsCount > 0 &&
                            last >= info.totalItemsCount - 1 - LOAD_MORE_PREFETCH_COUNT
                        )
                }.collect { (_, nearBottom) ->
                    if (!nearBottom || !hasMore || loadingMore || pageLoading) return@collect
                    val cat = pageCategory ?: return@collect
                    val folder = folderStack.value.lastOrNull()
                    // 「推荐」来自 homeContent，无分页
                    if (folder == null && cat.id == HOME_REC_CATEGORY_ID) {
                        hasMore = false
                        return@collect
                    }
                    loadingMore = true
                    try {
                        val next = pageIndex + 1
                        val page = if (folder == null) {
                            viewModel.getCategoryVideosPage(cat.id, next, pageExtend)
                        } else {
                            viewModel.getFolderVideosPage(folder.first, next)
                        }
                        if (page.videos.isEmpty()) {
                            // 空页 = 到底（fongmi endLoading：空列表时页码回退，这里直接判定无更多）
                            hasMore = false
                        } else {
                            pageIndex = next
                            val old = pageVideos.value
                            val merged = old + page.videos
                            pagingAppended = true
                            pageVideos.value = merged
                            // 只把新增的卡片加进「已浮现」集合，新页仍沿用逐张浮现效果
                            revealedCards = revealedCards + (old.size until merged.size)
                            // 同步该层缓存：退栈返回时不会丢掉已翻出来的页
                            levelCache[folderStack.value.joinToString("/") { it.first }] = merged
                            hasMore = if (page.pageCount > 0) next < page.pageCount else true
                        }
                    } finally {
                        loadingMore = false
                    }
                }
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MiuixTheme.colorScheme.surface),
            ) {
                // 普通分类：列数由「设置-普通卡片列数（横屏/竖屏）」驱动（默认档 = 按屏幕宽度自适应）
                // 横版宽卡（爱刷/易直播这类源）：由「设置-宽卡列数（横屏/竖屏）」驱动，默认档 = 普通卡列的 0.6 倍
                // 圆形卡（站点声明 circle:1）：列数与竖卡一致（fongmi Product.getColumn 只在 isLand 时减列）
                // 网盘分类：单列固定 —— 行宽贴首页左右边距、屏宽越大整行越宽
                val landscape = LocalConfiguration.current.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val gridCells = when (cardShape) {
                    HomeCardShape.LIST -> GridCells.Fixed(1)
                    HomeCardShape.WIDE -> com.ican.tvplay.ui.components.wideCardGridColumns(
                        homeLayoutSize,
                        if (landscape) wideColumnsLand else wideColumnsPort,
                    )
                    HomeCardShape.GRID, HomeCardShape.OVAL ->
                        com.ican.tvplay.ui.components.videoGridColumns(
                            homeLayoutSize,
                            if (landscape) posterColumnsLand else posterColumnsPort,
                        )
                }
                // 网格的真实列数（Int）：自适应列数与 GridCells.Adaptive 同一套公式，
                // 首页豆瓣片单块要按它把每块裁成「整行」，否则尾行会缺格子
                val autoPosterCols = com.ican.tvplay.ui.components.defaultPosterColumns(homeLayoutSize)
                val autoWideCols = com.ican.tvplay.ui.components.defaultWideColumns(homeLayoutSize)
                val gridColumnCount = when (cardShape) {
                    HomeCardShape.LIST -> 1
                    HomeCardShape.WIDE ->
                        (if (landscape) wideColumnsLand else wideColumnsPort) ?: autoWideCols
                    HomeCardShape.GRID, HomeCardShape.OVAL ->
                        (if (landscape) posterColumnsLand else posterColumnsPort) ?: autoPosterCols
                }
                // 只包住可滚动网格本身，空态 / 居中等待动画仍在外层，互不干扰。
                // contentPadding 在 Miuix 里只用于把指示器整体下移（不改变内容布局）——
                // 这里传顶栏高度，让圆点落在毛玻璃顶区下沿，不会被挡住。
                PullToRefresh(
                    isRefreshing = refreshing,
                    onRefresh = {
                        // 照抄 fongmi onRefresh → getVideo()：先亮圈，再重拉当前层数据；
                        // 已在刷新中就不重复触发（避免连环取消）
                        if (!refreshing) {
                            refreshing = true
                            bypassCache = true
                            reloadToken++
                            // 榜单、顶部轮播与推荐片单一起刷：force 绕过数据源的 10 分钟缓存
                            viewModel.refreshRanks(force = true)
                            viewModel.refreshHero(force = true)
                            viewModel.refreshDoubanFeed(force = true)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = with(density) { topBarHeightPx.toDp() }),
                    refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新", "刷新完成"),
                ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = gridCells,
                        // 折叠量跟随网格真实滚动增量（任意位置双向同步，见 gridScrollSync）
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(gridScrollSync),
                        contentPadding = pageContentPadding,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.cardGapH),
                        verticalArrangement = Arrangement.spacedBy(Spacing.cardGapV),
                    ) {
                        // 顶部大横卡（hero 轮播）：整块占满一行。
                        // 普通态只在「豆瓣（内置）」首页出现；沉浸式下每个站源的第一个分类页都铺一块。
                        // 数据没到 / 没网时仍占位显示空海报，列表位置不跳；目录页不显示
                        if (!folderPage && if (immersiveHero) {
                                page == 0
                            } else {
                                pageCategory?.id == HOME_BUILTIN_CATEGORY_ID
                            }
                        ) {
                            item(
                                key = "home_hero",
                                contentType = "hero",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                HomeHeroCarousel(
                                    items = heroItems,
                                    sideBoard = if (heroSideEnabled) heroSideBoard else null,
                                    sidePlaceholder = heroSidePlaceholder,
                                    onItemClick = onRankTitleClick,
                                    onSideItemClick = onRankTitleClick,
                                    modifier = Modifier.fillMaxWidth(),
                                    // 上报卡片窗口矩形：根节点的手势闸门据此判断「按在卡上」，
                                    // 让卡内横滑优先于分类切页
                                    onBoundsChanged = { heroWindowRect = it },
                                    immersive = immersiveHero,
                                    // 通栏出血量 = 首页页面左右边距；顶部出血量 = 顶栏展开高度
                                    bleedHorizontal = contentPadding.calculateLeftPadding(LayoutDirection.Ltr),
                                    topBleed = with(density) { topBarHeightPx.toDp() },
                                )
                            }
                        }
                        // 内置「首页」插入豆瓣三榜（剧集/电影/动漫）：整块占满一行，目录页与站源分类不显示。
                        // 平板横屏时被 hero 侧栏占用的一榜已从 pageRankBoards 里剔除；
                        // 首轮请求未收尾时先占位（列表位置不跳），拉取失败（空且已收尾）才整块不渲染
                        if (!folderPage && pageCategory?.id == HOME_BUILTIN_CATEGORY_ID &&
                            (pageRankBoards.isNotEmpty() || rankPending)
                        ) {
                            item(
                                key = "home_rank_boards",
                                contentType = "rank_boards",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                HomeRankSection(
                                    boards = pageRankBoards,
                                    onItemClick = onRankTitleClick,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        // 内置「首页」卡片墙 = 豆瓣片单（按块渲染：一块标题 + 该块卡片行），
                        // 完全不依赖站源；点卡片按片名去跨站源搜索页现搜（与 hero/榜单同路径）
                        if (!folderPage && pageCategory?.id == HOME_BUILTIN_CATEGORY_ID) {
                            // 片单块按当前网格真实列数取「整行」显示：5 列 × 3 行 = 15 条，
                            // 而不是固定 14 条把尾行缺一格（列数随屏宽/设置变化，见 gridColumnCount）
                            doubanShelves.forEach { shelf ->
                                val limit = gridColumnCount * DoubanFeedSource.SHELF_ROWS
                                val taken = minOf(shelf.videos.size, limit)
                                // 尾行排满：按列数向下取整（连一整行都凑不满时原样显示）
                                val filled = if (taken >= gridColumnCount) {
                                    taken / gridColumnCount * gridColumnCount
                                } else {
                                    taken
                                }
                                val shelfVideos = if (filled >= shelf.videos.size) {
                                    shelf.videos
                                } else {
                                    shelf.videos.subList(0, filled)
                                }
                                // 「更多 ›」只在当前站源是「豆瓣（内置）」时显示：
                                // 只切到该站源顶部 Tab 的对应分类，不自动切站源（普通站源下不显示）
                                val moreIndex = if (currentSiteKey == BUILTIN_DOUBAN_SITE_KEY) {
                                    tabs.indexOfFirst { it.id == DoubanChannels.categoryIdOf(shelf.key) }
                                } else {
                                    -1
                                }
                                item(
                                    key = "shelf_h_${shelf.key}",
                                    contentType = "shelf_header",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    DoubanShelfHeader(
                                        title = shelf.title,
                                        onMoreClick = if (moreIndex >= 0) {
                                            { onMoreToCategory(moreIndex) }
                                        } else {
                                            null
                                        },
                                    )
                                }
                                gridItemsIndexed(
                                    shelfVideos,
                                    key = { index, v -> "${shelf.key}|${v.id}#$index" },
                                    contentType = { _, _ -> "douban" },
                                ) { _, video ->
                                    VideoCardItem(
                                        video = video,
                                        onClick = {
                                            if (video.title.isNotBlank()) onRankTitleClick(video.title)
                                        },
                                    )
                                }
                            }
                        } else {
                        gridItemsIndexed(
                            pageVideos.value,
                            // key 必须唯一：部分源首页推荐位的 vod_id 为空或重复，纯 id 做 key 会直接抛
                            // 「Key "" was already used」把整个首页打崩，所以拼上索引兜底
                            key = { index, v -> "${v.id}#$index" },
                            contentType = { _, _ ->
                                when (cardShape) {
                                    HomeCardShape.LIST -> "drive"
                                    HomeCardShape.WIDE -> "cover"
                                    HomeCardShape.OVAL -> "oval"
                                    HomeCardShape.GRID -> "video"
                                }
                            },
                        ) { index, video ->
                            // 逐个渐显：alpha 只在绘制层读取，淡入全程不重组卡片；
                            // 动画播完把图层整层摘掉，静止滚动时每张卡不额外挂 RenderNode
                            // （与 tvCardEffect 的缩放层同一套做法）。尺寸/位置/间距不变
                            val revealed = !staggerCards || index in revealedCards
                            // 已揭示的新卡（常态滚动）不创建渐显状态/副作用，直接不下发修饰符
                            val fadeModifier = revealFadeModifier(revealed)
                            when (cardShape) {
                                HomeCardShape.LIST -> DriveRowItem(
                                    video = video,
                                    onClick = { onItemClick(video) },
                                    modifier = fadeModifier,
                                )
                                HomeCardShape.OVAL -> com.ican.tvplay.ui.components.CircleVideoCard(
                                    video = video,
                                    onClick = { onItemClick(video) },
                                    modifier = fadeModifier,
                                )
                                else -> VideoCardItem(
                                    video = video,
                                    onClick = { onItemClick(video) },
                                    modifier = fadeModifier,
                                    wide = cardShape == HomeCardShape.WIDE,
                                )
                            }
                        }
                        }
                        // 触底加载更多：底部一行三圆点呼吸动画（占整行，与卡片同边距）。
                        // 只在追加请求进行中显示；没有更多时整行移除，不留空白
                        if (loadingMore) {
                            item(
                                key = "loading_more",
                                contentType = "loading_more",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(Spacing.loadMoreRowHeight),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BreathingDots()
                                }
                            }
                        }
                        // 网盘文件夹页短列表兜底：让「最大可上滑距离」恰好 = 搜索行最大折叠量（48dp）。
                        // 完全上滑后第一行贴着分类 Tab 下缘完整显示，不能再往上滑。
                        // 纯确定性计算（不读 layoutInfo，避免与 Spacer 高度互相循环）：
                        //   内容总高 = 项数×行高 + (项数-1)×行间距
                        //   网格可视区高 = BoxWithConstraints.maxHeight（外层容器高，不含 contentPadding）
                        //   顶栏占位 = topBarHeightPx（contentPadding.top），底部占位 = contentPadding.bottom
                        //   可滚距离 = (内容总高 + Spacer高 + cardGapV) - (可视区高 - 顶栏占位 - 底部占位)
                        //   令其 = searchRowMaxCollapsePx，反解 Spacer 高
                        if (cardShape == HomeCardShape.LIST && pageVideos.value.isNotEmpty()) {
                            item(key = "drive_bottom_spacer", contentType = "spacer", span = { GridItemSpan(maxLineSpan) }) {
                                val itemCount = pageVideos.value.size
                                val rowHeightPx = with(density) { 64.dp.toPx() }
                                val gapPx = with(density) { Spacing.cardGapV.toPx() }
                                val topPadPx = with(density) { pageContentPadding.calculateTopPadding().toPx() }
                                val bottomPadPx = with(density) { pageContentPadding.calculateBottomPadding().toPx() }
                                // constraints 来自 BoxWithConstraints 作用域
                                val viewportPx = constraints.maxHeight.toFloat()
                                val contentHeightPx = itemCount * rowHeightPx + (itemCount - 1).coerceAtLeast(0) * gapPx
                                val spacerPx =
                                    (searchRowMaxCollapsePx + viewportPx - topPadPx - bottomPadPx - contentHeightPx - gapPx)
                                        .coerceAtLeast(0f)
                                Spacer(
                                    Modifier
                                        .height(with(density) { spacerPx.toDp() })
                                        .fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                // 分类无内容 / 加载失败：给出空态与重试入口（避免纯白屏）。
                // 内置「首页」除外：它的卡片来自豆瓣片单，`pageVideos` 本来就是空，
                // 不能据此报「这个分类暂无内容」；片单全空时页面就只留 hero 与榜单
                if (!pageLoading && pageVideos.value.isEmpty() &&
                    pageCategory?.id != HOME_BUILTIN_CATEGORY_ID
                ) {
                    EmptyState(
                        text = "这个分类暂无内容",
                        modifier = Modifier.padding(
                            top = with(density) { topBarHeightPx.toDp() },
                            bottom = contentPadding.calculateBottomPadding(),
                        ),
                        action = {
                            TextButton(
                                text = "重新加载",
                                onClick = {
                                    // 重试必须真的重新请求：先作废该层缓存，再触发加载
                                    bypassCache = true
                                    reloadToken++
                                },
                            )
                        },
                    )
                }
                // 等待动画：一直显示到第一张卡片淡入完成（pageLoading 会在首卡淡入结束后才关闭）。
                // 内置首页不画：它已经有 hero / 榜单 / 片单占位在显示「正在加载」
                if (pageLoading && !builtinHomePage) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArcStretchSpinner()
                    }
                }
            }
        }

        // 站源没有任何分类（该源加载失败 / 源站不可达）：给居中空态，避免整片白屏。
        // 切站期间不渲染（那时分类已被乐观清空），只有切换结束且分类仍为空才显示。
        // 支持下拉刷新重试：PullToRefresh 靠子容器的嵌套滚动接手势，所以内部放一个
        // 单条目、占满可视区的 LazyColumn（内容在顶栏与底栏之间居中，与原来位置一致）
        // 注意：判断用 [tabs] 而不是 categories —— 后者为空时首页靠内置「推荐」兜底，不再走这块空态
        if (!switching && tabs.isEmpty()) {
            PullToRefresh(
                isRefreshing = emptyRefreshing,
                onRefresh = {
                    // 已在刷新中不重复触发；重试 = 按当前站源重新加载一次
                    if (!emptyRefreshing) {
                        emptyRefreshing = true
                        scope.launch {
                            try {
                                viewModel.reloadCurrentSite()
                            } finally {
                                emptyRefreshing = false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = with(density) { topBarHeightPx.toDp() }),
                refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新", "刷新完成"),
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        EmptyState(
                            text = "该站源暂无内容，可换源重试",
                            modifier = Modifier
                                .fillParentMaxHeight()
                                .padding(
                                    top = with(density) { topBarHeightPx.toDp() },
                                    bottom = contentPadding.calculateBottomPadding(),
                                ),
                        )
                    }
                }
            }
        }
        }

        // 切站缓冲中的整页转圈：内容层此时 alpha=0，这里独立显示，保证等待期间有明确反馈。
        // 内置首页除外：它的占位本身就在页面上，切过来时不需要再转一个圈。
        // （这里在页外，取不到页内的 pageCategory，按 pager 当前页直接看 tabs）
        val onBuiltinHomePage = tabs.getOrNull(pagerState.currentPage)?.id == HOME_BUILTIN_CATEGORY_ID
        if (switching && showSwitchSpinner && !onBuiltinHomePage) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ArcStretchSpinner()
            }
        }

        // 顶区悬浮层：搜索 + 历史 / 分类 Tab
        //
        // 性能：折叠量在滑动时逐帧变化，这里组合阶段完全不读它 ——
        // ① 玻璃层尺寸恒为展开态高度，只被外层「裁剪窗口」裁掉底部：miuix 模糊节点一旦 measure
        //    结果变化就要 releaseGraphicsLayers 重建 GPU 图层，跟着折叠逐帧改高度等于每帧重建一次；
        // ② 裁剪窗口高度只在 measure 阶段读（Modifier.layout）；
        // ③ 内容上移量只在 layout 阶段读（Modifier.offset 的 lambda）。
        // 于是滑动时顶栏（含分类 Tab 的 LazyRow）不再逐帧重组 / 重新测量，只做一次廉价的裁剪与位移。
        val gapPx = with(density) { Spacing.categoryTabVertical.toPx() }
        val tabRowPx = with(density) { TabRowHeight.toPx() }
        // 顶区展开态总高（含状态栏）：玻璃层固定按此尺寸测量
        val bandHeightPx = topBarHeightPx.roundToInt()
        val bandHeightDp = with(density) { bandHeightPx.toDp() }
        // 状态栏以下的可折叠高度（搜索行最大收起量 + 上下余量 + Tab 行）
        val collapsiblePx = searchRowMaxCollapsePx + gapPx * 2 + tabRowPx
        val collapsibleDp = with(density) { collapsiblePx.toDp() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 裁剪必须排在 Modifier.layout 之外（先于它）：clipToBounds 只按「自身尺寸」裁，
                // 而 Modifier.layout 只改「上报给父级的高度」、不改子节点尺寸 ——
                // 若把裁剪放在 layout 内侧，裁到的是定高的玻璃层（等于没裁），
                // 玻璃会一直保持展开态高度，表现为「顶栏不收缩、留一大块空白」
                .clipToBounds()
                .layout { measurable, constraints ->
                    // 玻璃层按展开态高度测量：尺寸恒定，模糊图层不会被反复重建
                    val placeable = measurable.measure(
                        Constraints(
                            maxWidth = constraints.maxWidth,
                            maxHeight = bandHeightPx,
                        ),
                    )
                    // 可见高度 = 展开态高度 - 折叠量：只在 measure 阶段读 state
                    val visible = (bandHeightPx - searchRowCollapsePx.roundToInt())
                        .coerceIn(0, placeable.height)
                    layout(constraints.maxWidth, visible) { placeable.place(0, 0) }
                },
        ) {
            Box {
                // 沉浸式：顶区不再铺不透明底 —— 海报在屏时只画一段同色渐变压暗（上浓下透），
                // 让大海报从后面透出来；海报滚出屏后自动回到不透明底，内容不会在后面乱穿。
                // 透明度在绘制阶段读滚动位置，滑动时只重绘这一层，不触发重组。
                val bandColor = barContainerColor()
                val bandHeroState = if (immersiveHero) gridStates[0] else null
                val bandHeroPx = with(density) {
                    heroImmersiveHeight(LocalConfiguration.current.screenHeightDp).toPx()
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bandHeightDp)
                        .then(
                            if (bandHeroState != null) {
                                Modifier.drawBehind {
                                    val reveal = heroBandReveal(bandHeroState, bandHeroPx)
                                    val topAlpha = 1f - 0.12f * reveal
                                    val bottomAlpha = 1f - reveal
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to bandColor.copy(alpha = topAlpha),
                                            0.55f to bandColor.copy(
                                                alpha = (topAlpha + bottomAlpha) / 2f,
                                            ),
                                            1f to bandColor.copy(alpha = bottomAlpha),
                                        ),
                                    )
                                }
                            } else {
                                // 顶区毛玻璃：与底栏毛玻璃同一套参数（vibrancy 1.5 + blur 4dp + 85% 底色）
                                Modifier.barBlurBackground(bandColor)
                            },
                        ),
                ) {
                    // 状态栏固定占位：不随折叠收起，收起后 Tab 行停在状态栏下缘而非屏幕最顶端
                    Spacer(Modifier.height(contentPadding.calculateTopPadding() - Spacing.pageTop))

                    // 固定裁剪窗口（上沿贴状态栏下缘、高度恒为展开态）：顶区（搜索行 + 分类 Tab）只做
                    // layout 阶段上移，上移后超出窗口上沿的搜索行（滑进状态栏后面）被裁掉。
                    // 搜索行整体按折叠量上移、Tab 行始终跟在搜索行底缘下方固定间距处 ——
                    // 折叠到底时 Tab 行停在状态栏下缘，不会被一起藏掉。
                    // 不用「Box + 收缩高度」：父容器比内容矮时，Compose 会按对齐把搜索行额外上移并压扁
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .height(collapsibleDp),
                    ) {
                        Layout(
                            modifier = Modifier
                                .fillMaxWidth()
                                // 上移量在 layout 阶段读取：只触发摆放，不触发重组 / 重新测量
                                .offset { IntOffset(0, -searchRowCollapsePx.roundToInt()) },
                            content = {
                                // 0：搜索行（状态栏下缘留白 16dp 由本行顶部 padding 提供，随搜索行一起折叠）
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = homeSearchTopGap)
                                        // 折叠状态下在搜索行上向下滑动 → 把拖动转给当前页网格回滚，
                                        // 搜索行跟着展开（折叠量唯一真源是网格滚动位置，不直接改折叠量）
                                        .pointerInput(Unit) {
                                            detectVerticalDragGestures { change, dragAmount ->
                                                change.consume()
                                                // dispatchRawDelta 不走嵌套滚动链，所以这里手动同步折叠量：
                                                // 网格消费多少就把折叠量同步展开/收起多少，保持卡片贴着搜索行底缘
                                                val consumed = gridStates[pagerState.currentPage]
                                                    ?.dispatchRawDelta(-dragAmount) ?: 0f
                                                if (consumed != 0f) applyCollapseExpand(-consumed)
                                            }
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = contentPadding.calculateLeftPadding(LayoutDirection.Ltr),
                                                end = contentPadding.calculateRightPadding(LayoutDirection.Ltr),
                                            ),
                                    ) {
                                        HomeTopBar(
                                            contentAlpha = 1f,
                                            onSearchClick = onSearchClick,
                                            onHistoryClick = onHistoryClick,
                                            onUrlPlayClick = onUrlPlayClick,
                                            onMenuClick = { showQuickMenu = true },
                                            showHistory = showHistoryButton,
                                        )
                                    }
                                }
                                // 1：固定分类 Tab：通栏可滑至屏幕最左/最右缘，静止时首个/末个 Tab 由内部 contentPadding 对齐卡片圆角/直线交界处（左右对称）
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (tabsFading) {
                                                Modifier.graphicsLayer { alpha = tabsSwitchAlpha }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    CategoryChips(
                                        categories = tabs,
                                        pagerState = pagerState,
                                        tappedIndex = tappedChipIndex,
                                        onSelect = onChipClick,
                                    )
                                }
                            },
                        ) { measurables, constraints ->
                            val search = measurables[0].measure(Constraints(maxWidth = constraints.maxWidth))
                            val tabs = measurables[1].measure(Constraints(maxWidth = constraints.maxWidth))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                // 内容高度恒定（展开态），上移由外层 offset 完成，这里只按展开态摆放
                                search.place(0, 0)
                                tabs.place(0, search.height + gapPx.roundToInt())
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // 站源选择弹窗（GIF 按钮单击呼出）：选中后切换站源并关闭；开关项与设置页共用逻辑
    SitePickerDialog(
        show = showSitePicker,
        sites = siteList,
        currentKey = currentSiteKey,
        onSelect = { site ->
            if (site.key != currentSiteKey) {
                // 进入切站缓冲：淡出旧内容，等「分类 + 首屏卡片」双就绪再淡入
                pendingSiteKey = site.key
                categoriesReady = false
                firstPageReady = false
                switching = true
            }
            showSitePicker = false
            // 分类结果回来：成功则等首屏卡片就绪后统一淡入；失败立刻结束切换 → 新站空态 + 提示
            scope.launch {
                val ok = viewModel.switchSite(site.key)
                if (ok) {
                    categoriesReady = true
                } else {
                    switching = false
                    tabsPeeking = false
                    pendingSiteKey = null
                    android.widget.Toast.makeText(
                        context,
                        "「${site.name}」加载失败，可换源重试",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        },
        onDismiss = { showSitePicker = false },
        isSearchable = { viewModel.isSiteSearchable(it) },
        isChangeable = { viewModel.isSiteChangeable(it) },
        onToggleSearchable = { viewModel.toggleSiteSearchable(it) },
        onToggleChangeable = { viewModel.toggleSiteChangeable(it) },
        toggleVersion = siteToggleVersion,
    )

    // 左上角按钮的功能菜单：站源 / 筛选（链接解析走长按，不进菜单）
    HomeQuickMenuDialog(
        show = showQuickMenu,
        canFilter = currentCategory?.filters?.isNotEmpty() == true,
        onSite = {
            showQuickMenu = false
            showSitePicker = true
        },
        onFilter = {
            showQuickMenu = false
            showFilterSheet = true
        },
        onDismiss = { showQuickMenu = false },
    )

    // 分类筛选面板（对齐 fongmi 手机版 FilterDialog）：只对首页当前分类生效
    val filterCategory = currentCategory
    if (filterCategory != null) {
        FilterSheetDialog(
            show = showFilterSheet,
            category = filterCategory,
            extend = filterExtends["$currentSiteKey|${filterCategory.id}"]
                ?: defaultExtendOf(filterCategory),
            onChange = { updated ->
                filterExtends["$currentSiteKey|${filterCategory.id}"] = updated
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

/** 分类的站点默认筛选（fongmi：各维度 init 作为默认 extend） */
private fun defaultExtendOf(category: VideoCategory?): Map<String, String> =
    category?.filters.orEmpty().mapNotNull { f ->
        f.init?.takeIf { it.isNotBlank() }?.let { f.key to it }
    }.toMap()

/** 左上角圆形按钮的功能菜单：站源弹窗 / 筛选（链接解析由长按按钮直达，不放进菜单） */
@Composable
private fun HomeQuickMenuDialog(
    show: Boolean,
    canFilter: Boolean,
    onSite: () -> Unit,
    onFilter: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = null,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
        renderInRootScaffold = true,
        outsideMargin = DpSize(Spacing.dialogOutsideMargin, dialogBottomMargin()),
        insideMargin = DpSize(0.dp, 0.dp),
        largeScreen = false,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "更多",
                style = MaterialTheme.typography.titleLarge,
                color = MiuixTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.dialogTitleGap),
            )
            Spacer(modifier = Modifier.height(Spacing.dialogTitleGap))
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                modifier = Modifier.padding(
                    start = Spacing.dialogContentMargin,
                    end = Spacing.dialogContentMargin,
                    bottom = Spacing.dialogContentMargin,
                ),
            ) {
                QuickMenuRow("站源弹窗", "切换配置里的其它站点", onClick = onSite)
                // 当前分类没有筛选维度时不隐藏而是置灰：位置固定，一眼能看出「这里能筛，但这个分类不支持」
                QuickMenuRow(
                    title = "筛选",
                    desc = if (canFilter) "按年份 / 类型 / 地区筛选当前分类" else "当前分类不支持筛选",
                    enabled = canFilter,
                    onClick = onFilter,
                )
            }
        }
    }
}

@Composable
private fun QuickMenuRow(
    title: String,
    desc: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = SquircleShape(Spacing.corner)
    // 不可点：底色压暗 + 文字转次要在弱化（与站源弹窗里锁定开关的观感一致）
    val titleColor = if (enabled) MiuixTheme.colorScheme.onSurface
    else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
    val descColor = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantSummary
    else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.3f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .tvCardEffect(
                onClick = onClick,
                shape = shape,
                focusedScale = 1.03f,
                glow = false,
                enabled = enabled,
            )
            .background(
                if (enabled) MiuixTheme.colorScheme.secondaryVariant
                else MiuixTheme.colorScheme.secondaryVariant.copy(alpha = 0.45f),
                shape,
            )
            .padding(Spacing.dialogItemPadding),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = titleColor,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = descColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 分类筛选面板（对齐 fongmi 手机版 FilterDialog）：每个维度一行横向 chip，
 * 点一项立即生效（面板不关），再点同一项取消该维度、回到站点默认。
 */
@Composable
private fun FilterSheetDialog(
    show: Boolean,
    category: VideoCategory,
    extend: Map<String, String>,
    onChange: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = null,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
        renderInRootScaffold = true,
        outsideMargin = DpSize(Spacing.dialogOutsideMargin, dialogBottomMargin()),
        insideMargin = DpSize(0.dp, 0.dp),
        largeScreen = false,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "筛选 · ${category.name}",
                style = MaterialTheme.typography.titleLarge,
                color = MiuixTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.dialogTitleGap),
            )
            Spacer(modifier = Modifier.height(Spacing.dialogTitleGap))
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                modifier = Modifier
                    .padding(bottom = Spacing.dialogContentMargin)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                category.filters.forEach { filter ->
                    // 只有 chip 行通栏；维度标题仍保留正文缩进，和弹窗其它文字对齐
                    Text(
                        text = filter.name.ifBlank { filter.key },
                        style = MaterialTheme.typography.titleSmall,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = Spacing.dialogContentMargin),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        // 左右留白放进滚动内容里（horizontalScroll 之后再 padding）：
                        // chip 能一直滑到弹窗最左/最右边缘，首项缩进随滑动滑走
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.dialogContentMargin),
                    ) {
                        filter.value.forEach { value ->
                            val selected = extend[filter.key] == value.v
                            val shape = CircleShape
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .tvCardEffect(
                                        onClick = {
                                            val updated = extend.toMutableMap()
                                            // 再点一次取消该维度（fongmi ValueAdapter.onItemClick 同款）
                                            if (selected) updated.remove(filter.key)
                                            else updated[filter.key] = value.v
                                            onChange(updated)
                                        },
                                        shape = shape,
                                        focusedScale = 1.05f,
                                        glow = false,
                                    )
                                    .background(
                                        if (selected) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.secondaryVariant,
                                        shape,
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = value.n.ifBlank { value.v },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) MiuixTheme.colorScheme.onPrimary
                                    else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 站源选择对话框：列出配置里全部可用站点（spider + HTTP），高亮当前站；
 *  每项右侧带 fongmi 同款两个开关：放大镜=是否参与搜索，循环箭头=播放失败是否自动换源。
 *  开=主题色，关=灰色；配置写死不支持（值为0）的开关锁定为灰色不可点。 */
@Composable
fun SitePickerDialog(
    show: Boolean,
    sites: List<TvBoxSite>,
    currentKey: String,
    onSelect: (TvBoxSite) -> Unit,
    onDismiss: () -> Unit,
    isSearchable: (TvBoxSite) -> Boolean = { true },
    isChangeable: (TvBoxSite) -> Boolean = { true },
    onToggleSearchable: (TvBoxSite) -> Unit = {},
    onToggleChangeable: (TvBoxSite) -> Unit = {},
    toggleVersion: Int = 0,
) {
    OverlayDialog(
        show = show,
        // 标题自绘 + insideMargin 归零：与全屏播放页底部功能弹窗一致，
        // 列表可一直显示/滚动到弹窗最底缘，不再被 miuix 默认 24dp 内边距留出空白带
        title = null,
        // 弹窗底色与设置页导入配置弹窗一致（miuix surfaceContainer：深 #242424 / 浅 #FFFFFF）
        backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
        // 渲染到 AppRoot 根宿主：弹窗+遮罩层级高于底栏
        renderInRootScaffold = true,
        // 三边统一 16dp：底部 = max(16dp, 系统导航栏高度)，跨设备自适应
        outsideMargin = DpSize(Spacing.dialogOutsideMargin, dialogBottomMargin()),
        insideMargin = DpSize(0.dp, 0.dp),
        // 强制「非大屏」：平板宽窗口下 miuix 会改为屏幕居中，与手机底部呼出不一致
        largeScreen = false,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 标题距弹窗顶部 = 标题距下方列表 = dialogTitleGap
            Text(
                text = "选择站源",
                style = MaterialTheme.typography.titleLarge,
                color = MiuixTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.dialogTitleGap),
            )
            Text(
                text = "左侧图标：参与跨站搜索；右侧图标：播放失败自动换源",
                style = MaterialTheme.typography.bodySmall,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = Spacing.titleToValueGap,
                        start = Spacing.dialogContentMargin,
                        end = Spacing.dialogContentMargin,
                    ),
            )
            Spacer(modifier = Modifier.height(Spacing.dialogTitleGap))
            if (sites.isEmpty()) {
                Text(
                    text = "未获取到可用站点",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = Spacing.dialogContentMargin),
                )
            } else {
                // 打开即定位到当前已选站源（不从头开始滚，长列表也不用找）；
                // 站点列表异步到达 / 当前项变化时再补一次定位
                val listState = rememberLazyListState()
                val currentIndex = remember(sites, currentKey) {
                    sites.indexOfFirst { it.key == currentKey }
                }
                LaunchedEffect(show, currentIndex) {
                    if (!show || currentIndex < 0) return@LaunchedEffect
                    // 往上带两项：选中项落在列表中部附近，既能看到上方邻居也不会贴顶突然
                    listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
                }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                    // 左右 / 底部 16dp 随内容滚动，滑到底时末项仍与弹窗底缘留 16dp
                    contentPadding = PaddingValues(
                        start = Spacing.dialogContentMargin,
                        end = Spacing.dialogContentMargin,
                        bottom = Spacing.dialogContentMargin,
                    ),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 380.dp),
                ) {
                    items(sites, key = { it.key }, contentType = { "site" }) { site ->
                        val isCurrent = site.key == currentKey
                        val shape = SquircleShape(Spacing.corner)
                        // toggleVersion 仅作重组触发key：开关切换后重读开关状态刷新图标着色
                        val searchOn = remember(site.key, toggleVersion) { isSearchable(site) }
                        val changeOn = remember(site.key, toggleVersion) { isChangeable(site) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvCardEffect(
                                    onClick = { onSelect(site) },
                                    shape = shape,
                                    focusedScale = 1.03f,
                                    glow = false,
                                )
                                .background(
                                    // 当前项高亮用主题色 primary（与搜索页站源胶囊选中态一致，对比度高于 primaryContainer）；
                                    // 未选中项 = secondaryVariant（与导入配置弹窗取消按钮同色：深 #434343 / 浅 #F0F0F0，与弹窗底形成分层）
                                    if (isCurrent) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.secondaryVariant,
                                    shape,
                                )
                                // 项内边距：四边统一 16dp；上下项间距由 LazyColumn 的 8dp 负责
                                .padding(Spacing.dialogItemPadding),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = siteShortName(site.name, site.key),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // 参与搜索开关（放大镜）；配置 searchable=0 锁定不可点
                            // 内置「豆瓣（内置）」站源没有真实接口，不参与搜索/换源，不画两个开关
                            if (site.key != BUILTIN_DOUBAN_SITE_KEY) {
                                SiteToggleIcon(
                                    icon = AppIcons.Search,
                                    enabled = searchOn,
                                    locked = site.searchable == 0,
                                    selected = isCurrent,
                                    desc = if (searchOn) "关闭该源搜索" else "开启该源搜索",
                                    onClick = { onToggleSearchable(site) },
                                )
                                Spacer(Modifier.width(6.dp))
                                // 自动换源开关（循环箭头）；配置 changeable=0 锁定不可点
                                SiteToggleIcon(
                                    icon = AppIcons.Loop,
                                    enabled = changeOn,
                                    locked = site.changeable == 0,
                                    selected = isCurrent,
                                    desc = if (changeOn) "关闭自动换源" else "开启自动换源",
                                    onClick = { onToggleChangeable(site) },
                                )
                            }
                            if (isCurrent) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "当前站源",
                                    // 主题色底上用 onPrimary（按亮度自适应黑/白）
                                    tint = MiuixTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 站源行内小开关图标：开=主题色，关/锁定=灰色；锁定时不响应点击。
 *  [selected] = 所在行为当前选中项（主题色底）：图标基色换 onPrimary（黑/白自适应），未启用/锁定用透明度区分 */
@Composable
private fun SiteToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    locked: Boolean,
    selected: Boolean,
    desc: String,
    onClick: () -> Unit,
) {
    val tint = when {
        selected && enabled -> MiuixTheme.colorScheme.onPrimary
        selected -> MiuixTheme.colorScheme.onPrimary.copy(alpha = if (locked) 0.25f else 0.45f)
        enabled -> MiuixTheme.colorScheme.primary
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = if (locked) 0.25f else 0.45f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            // 触控区改为 20dp 正方形（与站名行高一致，不撑高整行），
            // 保证 CircleShape 裁剪与按压蒙层仍是正圆、不再变扁
            .size(20.dp)
            .clip(CircleShape)
            .clickable(enabled = !locked, onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun HomeTopBar(
    contentAlpha: Float,
    onSearchClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onUrlPlayClick: () -> Unit,
    onMenuClick: () -> Unit,
    /** 历史圆钮是否显示：「历史按钮移到底栏」开启时不渲染，搜索胶囊 weight(1f) 自动占满剩余宽度 */
    showHistory: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // 搜索胶囊左右与圆形按钮的间距 16dp：仅靠加大间距让胶囊变窄，按钮尺寸/位置不变
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().height(Spacing.topBarHeight),
    ) {
        // 嫌弃 GIF 按钮：单击=功能菜单（站源 / 链接解析 / 筛选），长按=链接解析（保留旧快捷方式）；
        // 透明底循环播放；无圆底背景，GIF 缩到 40dp 居中，完整落在 48dp 圆形点击区内，不被圆形容器边缘裁切；
        // 按压去掉黑色蒙层（pressEffect=false），仅保留 pressable+SinkFeedback 的缩放效果
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(Spacing.circleButton)
                .pressable(
                    interactionSource = null,
                    indication = SinkFeedback(),
                    delay = null,
                )
                .tvCardEffect(
                    onClick = onMenuClick,
                    onLongClick = onUrlPlayClick,
                    shape = CircleShape,
                    focusedScale = 1.1f,
                    glow = false,
                    pressEffect = false,
                ),
        ) {
            AsyncImage(
                model = R.raw.xianqi,
                contentDescription = "站源",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(40.dp),
            )
        }

        // 胶囊搜索框：自绘假胶囊（视觉照搬 KernelSU SearchBarFake：左 16dp 起 20dp 放大镜 + 8dp 间距占位字），
        // 点击进入搜索页；胶囊底不渐隐，仅内部占位文字与放大镜按 contentAlpha 渐隐。
        // 不加 pressable(SinkFeedback) 按压缩放：搜索胶囊超宽（weight(1f) 占满顶栏），
        // 0.94 缩放在平板横屏下左右两端位移过大，视觉突兀；按压反馈走 tvCardEffect 自带变色蒙层
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .tvCardEffect(onClick = onSearchClick, shape = CircleShape, focusedScale = 1.1f, glow = false)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .padding(start = Spacing.chipPaddingH),
        ) {
            Icon(
                // 与搜索页搜索栏（miuix 官方 Search 图标）保持一致：图标、颜色、尺寸完全对齐
                imageVector = MiuixIcons.Basic.Search,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceContainerHigh,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "搜索影片、剧集",
                color = MiuixTheme.colorScheme.onSurfaceContainerHigh,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 历史按钮：圆形底不渐隐，仅图标按 contentAlpha 渐隐；移到底栏开关开启时不渲染
        if (showHistory) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(Spacing.circleButton)
                    .pressable(
                        interactionSource = null,
                        indication = SinkFeedback(),
                        delay = null,
                    )
                    .tvCardEffect(onClick = onHistoryClick, shape = CircleShape, focusedScale = 1.1f, glow = false)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            ) {
                Icon(
                    imageVector = AppIcons.History,
                    contentDescription = "历史",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryChips(
    categories: List<VideoCategory>,
    pagerState: PagerState,
    tappedIndex: Int?,
    onSelect: (Int) -> Unit,
) {
    // Tab 名字只在分类真的变化时生成一次：原来每帧新建 List，会让
    // UnderlineTabRow 里 remember(tabs)/LaunchedEffect(tabWidths) 全部逐帧失效，
    // 横滑期间每帧重测全部 Tab 文字并反复重启滚动动画（实测 UI 线程 0.7→3.6ms）
    val names = remember(categories) { categories.map { it.name } }
    // 高亮目标：点击瞬间切换；手势滑动时跟随 pager 最近页。
    // offsetFraction 每帧都在变，包进 derivedStateOf 后只有「跨过半页、下标真变化」才触发重组
    val swipeIndex by remember(pagerState, categories.size) {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction.toInt())
                .coerceIn(0, (categories.size - 1).coerceAtLeast(0))
        }
    }
    val colorTargetIndex = tappedIndex ?: swipeIndex

    UnderlineTabRow(
        tabs = names,
        selectedTabIndex = colorTargetIndex,
        onTabSelected = onSelect,
        pagerState = pagerState,
    )
}

/** 分类 Tab 行：无下划线指示器，选中态靠字号+加粗区分；文字贴合宽度，首个/末个 Tab 默认初始位置均落在下方视频卡片「圆角与直线交界处」（页面基线 + 卡片圆角半径，左右对称） */
@Composable
private fun UnderlineTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    itemSpacing: Dp = 16.dp,
    height: Dp = TabRowHeight,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(height)) {
        val availableWidth = this.maxWidth
        val listState = rememberLazyListState()
        // 左右基准对称：首个/末个 Tab 的默认初始位置 = 页面基线 + 卡片圆角半径（Spacing.corner），
        // 分别落在下方视频卡片左/右「圆角与直线交界处」（与选集「更多」弹窗 Tab 对齐逻辑同源）
        val edgePadding = pageHorizontalPadding()
        val tabStartPadding = edgePadding + Spacing.corner
        val tabEndPadding = edgePadding + Spacing.corner
        var lastSettledIndex by remember { mutableIntStateOf(-1) }

        // 各 tab 文字宽度：用 TextMeasurer 一次性把「全部下标」量出来（仅用于算滚动位移，不参与排版）。
        // 屏外/未组合的 tab 也能精确算出「滚到离屏幕边缘留 itemSpacing/2」需要滚多少，避免左对齐滚到底。
        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val tabTextStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp)
        val spacingPx = with(density) { itemSpacing.toPx() }
        val marginPx = spacingPx / 2f
        val startPaddingPx = with(density) { tabStartPadding.toPx() }
        val viewportWidthPx = with(density) { availableWidth.toPx() }
        val tabWidths = remember(tabs, tabTextStyle) {
            tabs.map { text ->
                textMeasurer.measure(AnnotatedString(text), tabTextStyle, maxLines = 1)
                    .size.width.coerceAtLeast(1)
            }
        }
        // 每个 tab 在「滚动位置=0」时的起点（含起始 contentPadding），用于反推当前滚动偏移与屏外项位置
        val tabStartOffsets = remember(tabWidths, startPaddingPx, spacingPx) {
            val offsets = FloatArray(tabs.size)
            var acc = startPaddingPx
            for (i in tabs.indices) {
                offsets[i] = acc
                acc += tabWidths[i] + spacingPx
            }
            offsets
        }

        // 滚动规则（首尾 tab 不特殊处理，全统一）：
        // 选中 tab 视觉上完全在屏内（左右距屏幕边缘都 ≥ itemSpacing/2）就不滚；
        // 被截断/在屏外时，滚到「视觉边缘离屏幕边缘正好留 itemSpacing/2」。
        // 视觉边缘要算 19/16 绘制层放大溢出，否则放大文字会贴边/被裁。
        LaunchedEffect(selectedTabIndex, tabWidths, viewportWidthPx) {
            if (tabs.isEmpty() || selectedTabIndex !in tabs.indices) return@LaunchedEffect
            snapshotFlow { listState.layoutInfo.totalItemsCount }
                .filter { it > selectedTabIndex }
                .first()
            val isInitial = lastSettledIndex < 0
            lastSettledIndex = selectedTabIndex
            val info = listState.layoutInfo
            val viewportStart = info.viewportStartOffset.toFloat()
            val viewportEnd = info.viewportEndOffset.toFloat()
            val item = info.visibleItemsInfo.firstOrNull { it.index == selectedTabIndex }
            val firstVisible = info.visibleItemsInfo.firstOrNull()
            // 当前实际滚动偏移 = 首个可见项「滚动位置=0 时的起点」- 它现在的真实 offset
            val currentScroll = firstVisible?.let { tabStartOffsets[it.index] - it.offset.toFloat() } ?: 0f
            val itemLeft = if (item != null) item.offset.toFloat()
                else tabStartOffsets[selectedTabIndex] - currentScroll
            val itemWidth = if (item != null) item.size.toFloat()
                else tabWidths[selectedTabIndex].toFloat()
            val overflow = (TAB_SELECTED_SCALE - 1f) * itemWidth / 2f
            val leftCut = itemLeft - viewportStart - marginPx - overflow
            val rightCut = itemLeft + itemWidth - viewportEnd + marginPx + overflow
            if (item != null && leftCut >= 0f && rightCut <= 0f) return@LaunchedEffect
            val delta = when {
                leftCut < 0f -> leftCut
                rightCut > 0f -> rightCut
                else -> 0f
            }
            if (delta == 0f) return@LaunchedEffect
            if (isInitial) listState.scrollBy(delta) else listState.animateScrollBy(delta)
        }

        val hasScrollRange by remember {
            derivedStateOf { listState.canScrollBackward || listState.canScrollForward }
        }

        Box(Modifier.fillMaxSize().clipToBounds()) {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(start = tabStartPadding, end = tabEndPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                overscrollEffect = null,
                userScrollEnabled = hasScrollRange,
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(tabs, contentType = { _, _ -> "tab" }) { index, tabText ->
                    val selected = selectedTabIndex == index
                    // 文字垂直居中于 42dp 行内：因 Tab 行本身已居中于「搜索框底→卡片顶」的
                    // （上方 categoryTabVertical + 行高42dp + 下方同值余量）区间，
                    // 行内居中即保证「tab文字底→卡片顶」=「tab文字顶→搜索框底」，且不随字号变化破坏等式
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            // 文字贴合宽度：不再等宽居中，首个/末个 Tab 均落在卡片圆角/直线交界处（左右对称）
                            // 纯点击无任何按压/长按特效（无水波纹、无蒙层、无缩放）
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(index) },
                            ),
                    ) {
                        // 选中态：字号保持 16sp 不变，靠绘制层缩放放大到原先 19sp 的视觉大小，
                        // 切换时 scale/颜色各做 200ms 过渡（切走反向缩回），tab 宽度不逐帧变化，
                        // 相邻 tab 不会位移（动画只作用绘制层，符合 UI 规范）
                        val textScale by animateFloatAsState(
                            targetValue = if (selected) TAB_SELECTED_SCALE else 1f,
                            animationSpec = tween(TAB_TEXT_ANIM_MS),
                            label = "tabTextScale",
                        )
                        // 未缩放的 tab 不挂 graphicsLayer：一屏所有 tab 各挂一层纯属每帧多一次图层绘制
                        val textScaled by remember { derivedStateOf { textScale != 1f } }
                        val textColor by animateColorAsState(
                            targetValue = if (selected) {
                                // 选中态用主题蓝（主色），未选中保持次要文字色
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                            animationSpec = tween(TAB_TEXT_ANIM_MS),
                            label = "tabTextColor",
                        )
                        Text(
                            text = tabText,
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 16.sp,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.then(
                                if (textScaled) {
                                    Modifier.graphicsLayer {
                                        scaleX = textScale
                                        scaleY = textScale
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 首页分类页的卡片形状（完全对齐 fongmi Style → ViewType）：
 * [GRID] 竖卡网格（默认 rect 0.75）、[WIDE] 横版宽卡（rect 且 ratio>1）、
 * [LIST] 单行列表（网盘目录行）、[OVAL] 圆形卡（站点声明 circle:1）
 */
private enum class HomeCardShape { GRID, WIDE, LIST, OVAL }

/**
 * 首页网格卡片逐条渐显的透明度修饰符。
 * 首次组合时已经「已揭示」的卡片（常态滚动 / 切 tab 后新进视口的卡片全部如此）不创建
 * Animatable、状态和 LaunchedEffect，直接返回空 Modifier，减少新卡首次组合的固定开销。
 */
@Composable
private fun revealFadeModifier(revealed: Boolean): Modifier {
    val needFade = remember { !revealed }
    if (!needFade) return Modifier
    val fade = remember { Animatable(0f) }
    var fading by remember { mutableStateOf(true) }
    LaunchedEffect(revealed) {
        if (!revealed) return@LaunchedEffect
        fade.animateTo(1f, tween(CARD_FADE_IN_MILLIS))
        fading = false
    }
    return if (fading) Modifier.graphicsLayer { alpha = fade.value } else Modifier
}

@Composable
private fun VideoCardItem(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    com.ican.tvplay.ui.components.VideoCard(
        video = video,
        onClick = onClick,
        modifier = modifier,
        // 横版宽卡：样式完全沿用普通海报卡，只把 5:7 变成 4:3（等于「旋转 90 度」）
        aspectRatio = if (wide) 4f / 3f else 5f / 7f,
        // 首页使用海报内标题样式：标题 + 副标题排在卡片下方（与熊猫TV 同一排布）
        titleOverlay = true,
        // 右上角评分胶囊去掉：备注文字在标题下方那行
        showRating = false,
        // 副标题是站源备注（vod_remarks，如「更新至第15集」「HD」），空则不显示
        tagLine = video.rating.ifBlank { null },
        // 左上角年份胶囊：只给 5:7 竖卡，4:3 横版宽卡保持原样不加
        topStartBadge = if (wide) null else video.year.takeIf { it > 0 }?.toString(),
    )
}

/**
 * 网盘文件 / 目录行（对齐 fongmi adapter_vod_list.xml 的列表行）：
 * 单列全宽、固定 64dp 高（上下各 12dp padding + 40dp 图标），
 * 左侧文件夹（目录）/ 影片（文件）图标，右侧标题 + 备注（vod_remarks）。
 *
 * 宽度不写死：由所在网格的 contentPadding 决定 —— 左右贴首页页面边距，
 * 屏宽越大整行越宽（自适应）。
 */
@Composable
private fun DriveRowItem(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .semantics(mergeDescendants = true) {}
            .tvCardEffect(onClick = onClick, shape = SquircleShape(Spacing.corner), glow = false),
        insideMargin = PaddingValues(0.dp),
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.listRowPaddingH),
        ) {
            Icon(
                imageVector = if (video.isFolder) AppIcons.Folder else AppIcons.Movie,
                contentDescription = null,
                tint = if (video.isFolder) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.rating.isNotBlank()) {
                    Text(
                        text = video.rating,
                        style = MaterialTheme.typography.labelSmall,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Spacing.listRowSubtitleTopGap),
                    )
                }
            }
        }
    }
}

/**
 * 首页触底「加载更多」指示器：三个小圆点依次呼吸（淡入淡出 + 轻微缩放）。
 * 用户从四个候选动效中选定此款（保持安静、无位移）；颜色取标题副标题同款弱化色，不抢卡片视觉。
 */
@Composable
private fun BreathingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "loadMoreDots")
    val color = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.loadMoreDotGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            val progress by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 600,
                        delayMillis = index * 200,
                        easing = FastOutSlowInEasing,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "loadMoreDot$index",
            )
            Box(
                modifier = Modifier
                    .size(Spacing.loadMoreDotSize)
                    .graphicsLayer {
                        alpha = 0.2f + 0.8f * progress
                        val scale = 0.85f + 0.15f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

/**
 * 首页内置片单的分块标题（热播剧集 / 最新电影 / 综艺 / 动漫 / 纪录片）。
 * 字号与豆瓣三榜的榜名一致（20sp SemiBold），让分块标题与榜单标题同层级。
 * [onMoreClick] 非空时在右侧显示「更多 ›」（仅「豆瓣（内置）」站源下提供）。
 */
@Composable
private fun DoubanShelfHeader(title: String, onMoreClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.pageHorizontal, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (onMoreClick != null) {
            androidx.compose.material3.Text(
                text = "更多 ›",
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
    }
}
