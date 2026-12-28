package com.ican.tvplay.ui.collection

import com.ican.tvplay.ui.components.barBackdropLayer
import com.ican.tvplay.ui.components.barBlurBackground
import com.ican.tvplay.ui.components.barContainerColor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.SegmentButton
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import com.ican.tvplay.ui.components.PosterCaption
import com.ican.tvplay.ui.components.PosterImage
import com.ican.tvplay.data.EpisodeNumber
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.ui.CollectionViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.EmptyState
import com.ican.tvplay.ui.components.CouiConfirmDialog
import com.ican.tvplay.ui.components.LocalBarBlurEnabled
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.components.videoGridColumns
import com.ican.tvplay.ui.coui.CouiArrowRow
import com.ican.tvplay.ui.coui.CouiSecondaryTopBar
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.CouiTopBarGlow
import com.ican.tvplay.ui.coui.CouiTopBarGlowExtraHeight
import com.ican.tvplay.ui.coui.glowScrollOffsetPx
import com.ican.tvplay.ui.coui.rememberCouiPageBackdrop
import com.ican.tvplay.ui.theme.CenteredTopBarTitleStyle
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.PosterActionScrim
import com.ican.tvplay.ui.theme.PosterBadgeScrim
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.SquircleShape
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen(
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInitialized: Boolean) -> Unit,
    onUpdatesClick: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    // 与设置页同源：固定居中标题顶栏 + COUI 渐进模糊（滚动前不绘制，滚动后从顶栏顶部渐显并带 24dp 溢出带）
    val barColor = barContainerColor()
    val isDark = LocalDarkTheme.current
    val gridState = rememberLazyGridState()
    val couiBackdrop = rememberCouiPageBackdrop(LocalBarBlurEnabled.current, barColor)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val glowHeight = statusBarTop + Spacing.centeredTopBarHeight + CouiTopBarGlowExtraHeight
    val glowScrollOffsetPx = gridState.glowScrollOffsetPx()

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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(WindowInsets.statusBars.asPaddingValues())
                                    .height(Spacing.centeredTopBarHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "我的收藏",
                                    style = CenteredTopBarTitleStyle,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                            }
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(barColor)
                            .padding(WindowInsets.statusBars.asPaddingValues())
                            .height(Spacing.centeredTopBarHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "我的收藏",
                            style = CenteredTopBarTitleStyle,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                    }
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
            FavoritesContent(
                topPadding = innerPadding.calculateTopPadding(),
                onPlay = onPlay,
                onUpdatesClick = onUpdatesClick,
                gridState = gridState,
            )
        }
    }
}

/**
 * 合并页「我的」（「合并收藏与历史」开关打开时顶替单独的收藏页 / 历史页）：
 * 顶栏原来那行居中大标题换成 COUI [SegmentButton] 胶囊分段标签栏（收藏 / 历史，支持点击与跟手拖动切换），两个 Tab 的列表内容直接复用
 * [FavoritesContent] / [HistoryContent]（两者本来就是按「Tab 内复用」写的，顶部留白传内边距即可）。
 *
 * 用不跨越页序的 HorizontalPager 承载：切 Tab 不重建列表、不丢滚动位置，左右滑动也能切。
 * 页码不参与一级 pager 的页序（合并时一级只有 首页 / 我的 / 设置 三页），返回键仍由根级
 * BackHandler 回首页 Tab。
 */
@Composable
fun RecordsScreen(
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInit: Boolean) -> Unit,
    onUpdatesClick: () -> Unit = {},
) {
    val barColor = barContainerColor()
    val tabs = listOf("收藏", "历史")
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { tabs.size })
    // TabRow 的选中态跟着 pager 走（点击瞬间就切，不必等动画落位）
    var selected by remember { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) { selected = pagerState.currentPage }

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            // 顶栏高度 = COUI 胶囊标签栏 40dp + 上下各 16dp 留白（共 72dp）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .barBlurBackground(barColor)
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .padding(top = 16.dp, bottom = 16.dp),
            ) {
                CouiSettingsTheme {
                    SegmentButton(
                        items = tabs,
                        selectedIndex = selected,
                        onSelectedIndexChange = { index ->
                            selected = index
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.pageHorizontal),
                        materialEffect = false,
                        responsiveWidthEnabled = false,
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = Modifier.barBackdropLayer()) {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    0 -> FavoritesContent(
                        topPadding = innerPadding.calculateTopPadding(),
                        onPlay = onPlay,
                        onUpdatesClick = onUpdatesClick,
                    )
                    else -> HistoryContent(
                        topPadding = innerPadding.calculateTopPadding(),
                        onPlay = onPlay,
                    )
                }
            }
        }
    }
}

/**
 * 收藏页内容（顶栏以下部分，含编辑模式/下拉刷新/清空弹窗）：
 * 记录页「收藏」Tab 复用；[topPadding] 为内容区顶部留白（记录页 Tab 下方传 0.dp）。
 */
@Composable
private fun FavoritesContent(
    topPadding: Dp,
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInitialized: Boolean) -> Unit,
    onUpdatesClick: () -> Unit,
    gridState: LazyGridState? = null,
) {
    val viewModel = appViewModel { CollectionViewModel(this) }
    val updatesViewModel = appViewModel { com.ican.tvplay.ui.UpdatesViewModel(this) }
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    // 追番入口只关心「攒着未看」的总数（今日/往日更新已合并为一个板块）
    val updates by updatesViewModel.allUpdates.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    // 普通卡片列数跟随设置（横屏/竖屏各一份），与首页共用同一份偏好
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // 编辑模式：长按卡片进入（卡片显示叉号）；编辑模式内再长按 → 清空全部确认弹窗；返回键退出
    var editMode by remember { mutableStateOf(false) }
    // 清空确认弹窗
    var showConfirm by remember { mutableStateOf(false) }
    // 下拉刷新：触发一轮收藏封面自愈（失效海报换新地址，修好一条写库一条、Room Flow 自动刷卡片），
    // 同时把海报重载代数 +1 让全部海报绕开缓存重新走加载链（图床风控假图靠 PosterImage 重试恢复）
    var refreshing by remember { mutableStateOf(false) }
    var posterEpoch by remember { mutableIntStateOf(0) }
    val internalGridState = rememberLazyGridState()
    val effectiveGridState = gridState ?: internalGridState

    // 编辑模式下按返回 = 取消编辑（不退出页面）；清空弹窗打开时返回由弹窗自行消费
    BackHandler(enabled = editMode && !showConfirm) { editMode = false }

    Box {
            if (favorites.isEmpty()) {
                // 空收藏时「追番更新」入口仍常驻（否则入口会随空态一起消失）
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadding)
                        .padding(horizontal = pageHorizontalPadding()),
                ) {
                    UpdatesEntry(
                        count = updates.size,
                        onClick = onUpdatesClick,
                    )
                    EmptyState(
                        text = "还没有收藏的视频",
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = Spacing.bottomBarInset),
                    )
                }
            } else {
                PullToRefresh(
                    isRefreshing = refreshing,
                    onRefresh = {
                        if (!refreshing) {
                            refreshing = true
                            // 海报全部绕缓存重载：真图缓存秒回，假图走 PosterImage 重试链即时恢复
                            posterEpoch++
                            // 自愈一轮后台跑（逐条修复写库，Room Flow 自动推送，不等整轮结束）
                            viewModel.repairCoversAsync { changed ->
                                if (changed > 0) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "已修复 $changed 张失效封面",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                            // 指示器只做轻量反馈：修复在后台继续，海报修好一张自动恢复一张
                            scope.launch {
                                delay(1500)
                                refreshing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    // 与首页一致：Miuix 的 contentPadding 只用于把指示器整体下移（不改变内容布局），
                    // 传顶栏高度让「圆 + 小点」落在「我的收藏」顶栏下沿，不会被顶栏盖住
                    contentPadding = PaddingValues(top = topPadding),
                    refreshTexts = listOf("下拉刷新", "松开刷新", "正在修复封面", "刷新完成"),
                ) {
                LazyVerticalGrid(
                    state = effectiveGridState,
                    columns = videoGridColumns(
                        homeLayoutSize,
                        com.ican.tvplay.ui.components.posterColumnsForCurrentOrientation(
                            posterColumnsLand,
                            posterColumnsPort,
                        ),
                    ),
                    modifier = Modifier
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = pageHorizontalPadding(),
                        end = pageHorizontalPadding(),
                        top = topPadding,
                        bottom = Spacing.bottomBarInset,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.cardGapH),
                    verticalArrangement = Arrangement.spacedBy(Spacing.cardGapV),
                ) {
                item(contentType = "updates_entry", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    UpdatesEntry(
                        count = updates.size,
                        onClick = onUpdatesClick,
                    )
                }
                items(favorites, key = { it.videoId }, contentType = { "favorite" }) { item ->
                    FavoriteCard(
                        entity = item,
                        editMode = editMode,
                        imageReloadKey = posterEpoch,
                        onClick = {
                            // 编辑模式下点卡片本体不响应，仅右上角叉号可删除
                            if (!editMode) {
                                // 按收藏记录的站源拉详情并直接进播放页（与搜索页点击卡片同链路）
                                scope.launch {
                                    val prepared = viewModel.prepareFavoritePlay(item)
                                    if (prepared == null) {
                                        android.widget.Toast.makeText(
                                            context,
                                            "视频加载失败，站源可能已失效",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        playPrepared(prepared, onPlay)
                                    }
                                }
                            }
                        },
                        onDelete = { viewModel.removeFavorite(item.videoId) },
                        onLongClick = {
                            // 非编辑模式：长按进入编辑模式并 Toast 提示；编辑模式内再长按：弹出清空全部确认
                            if (editMode) {
                                showConfirm = true
                            } else {
                                editMode = true
                                android.widget.Toast.makeText(
                                    context,
                                    "再次长按可全部清空",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
                }
                }
            }
        }

    // 清空全部确认弹窗（COUI OverlayDialog）
    CouiConfirmDialog(
        show = showConfirm,
        title = "删除全部收藏",
        content = "确定要清空所有收藏吗？此操作不可恢复。",
        danger = true,
        onConfirm = {
            viewModel.clearFavorites()
            showConfirm = false
            editMode = false
        },
        onDismiss = {
            // 取消 → 关闭弹窗 + 退出编辑模式
            showConfirm = false
            editMode = false
        },
    )
}


/**
 * 收藏页顶部的「追番更新」入口：只汇总「攒着未看」的总数，
 * 点击进入追番更新页。没有任何更新时也保留入口（说明文字改为引导语）。
 *
 * 使用 COUI 2.3.0 原生 ArrowPreference + Card，与已迁移的设置页入口同款。
 */
@Composable
private fun UpdatesEntry(
    count: Int,
    onClick: () -> Unit,
) {
    CouiSettingsTheme {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            CouiArrowRow(
                title = "追番更新",
                summary = if (count == 0) "收藏的剧集有更新时会在这里提醒" else "攒着 $count 部未看",
                holdMaskOnNav = true,
                onClick = onClick,
            )
        }
    }
}

/** 收藏卡片：与首页 [VideoCard] 同款（整卡 5:7 海报铺满、标题 + 副标题在卡片外部下方）；
 *  左上角站源胶囊，编辑模式下隐藏并在右上角显示删除叉号。 */
@Composable
private fun FavoriteCard(
    entity: FavoriteEntity,
    editMode: Boolean,
    /** 海报重载代数：下拉刷新时递增，海报绕开缓存重新走加载链 */
    imageReloadKey: Any? = null,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit,
) {
    val corner = Spacing.corner
    // 外层：卡片（海报）+ 卡片外部下方的标题行（与首页 VideoCard 同款）
    Column(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(5f / 7f)
                // COUI 动态按压缩放统一由 tvCardEffect 提供
                .tvCardEffect(
                    onClick = onClick,
                    shape = SquircleShape(corner),
                    focusedScale = 1.03f,
                    glow = false,
                    onLongClick = onLongClick,
                ),
            cornerRadius = corner,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 海报区：占满「整卡高度 - 标题行」
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    PosterImage(
                        title = entity.title,
                        cover = entity.cover,
                        modifier = Modifier.fillMaxSize(),
                        reloadKey = imageReloadKey,
                    )

                    // 左上角：站源胶囊（编辑模式下隐藏，避免与右上角叉号冲突）
                    if (!editMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                        ) {
                            Text(
                                text = entity.sourceName.ifBlank { "来源" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // 右上角：编辑模式删除叉号
                    if (editMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.posterOverlayMargin)
                                .size(30.dp)
                                .tvCardEffect(
                                    onClick = onDelete,
                                    shape = CircleShape,
                                    focusedScale = 1.10f,
                                    glow = false,
                                )
                                .background(PosterActionScrim, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Demibold.Close,
                                contentDescription = "删除",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                }
            }
        }

        // 标题 + 副标题移到卡片外部下方（与首页 VideoCard 同款）：卡外是页面底色，必须换成主题前景色
        PosterCaption(
            title = entity.title,
            subtitle = if (entity.episodeCount > 0) "共 ${entity.episodeCount} 集" else null,
            titleColor = MiuixTheme.colorScheme.onSurface,
            subtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            horizontalPadding = 0.dp,
            topPadding = Spacing.posterTitleVisualGap,
            bottomPadding = 0.dp,
        )
    }
}

/** 历史卡片逐个渐显：相邻卡片启动间隔（毫秒） */
private const val HISTORY_CARD_FADE_STAGGER_MILLIS = 40L

/** 历史卡片错峰索引上限：需覆盖平板横屏一屏可见卡片数（5 列约 20 张），
 *  否则上限之后的卡片同批 reveal、同帧解码掉帧（此前上限 6 导致第 7~20 张挤在同一时刻加载） */
private const val HISTORY_CARD_FADE_MAX_STAGGER_INDEX = 20

/** 历史卡片错峰起点延迟（毫秒）：等滑入转场动画过了主体阶段再开始错峰解码 */
private const val HISTORY_CARD_STAGGER_START_DELAY_MILLIS = 120L

/** 单张历史卡片淡入时长（毫秒），与首页一致 */
private const val HISTORY_CARD_FADE_IN_MILLIS = 200

/**
 * 历史卡片底部的播放进度条是否挂载。
 * 已用实验版验证：关掉它帧率没有变化，帧率差来自无封面卡片的绘制方式，与进度条无关，
 * 因此恢复常显；保留开关方便以后再单独隔离变量做 A/B。
 */
private const val HISTORY_CARD_SHOW_PROGRESS = true

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInit: Boolean) -> Unit,
    onBack: () -> Unit = {},
    /** 是否显示顶栏返回钮：作为底栏 Tab 页时传 false（系统返回键由根级 BackHandler 回首页 Tab） */
    showBack: Boolean = true,
) {
    // 带返回键的二级页：COUI 固定小标题 + 渐进模糊；底栏 Tab 页保留原居中顶栏
    val barColor = barContainerColor()
    val couiBackdrop = rememberCouiPageBackdrop(showBack && LocalBarBlurEnabled.current, barColor)
    val historyGridState = rememberLazyGridState(
        cacheWindow = androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow(
            aheadFraction = 1f,
            behindFraction = 0.5f,
        ),
    )

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            if (showBack) {
                CouiSecondaryTopBar(
                    title = "播放历史",
                    onBack = onBack,
                    backdrop = couiBackdrop,
                    scrollOffsetPx = historyGridState.glowScrollOffsetPx(),
                    barColor = barColor,
                )
            } else {
                Box {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .barBlurBackground(barColor)
                            .padding(WindowInsets.statusBars.asPaddingValues())
                            .height(Spacing.centeredTopBarHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "播放历史",
                            style = CenteredTopBarTitleStyle,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = when {
                showBack && couiBackdrop != null -> Modifier.layerBackdrop(couiBackdrop)
                showBack -> Modifier
                else -> Modifier.barBackdropLayer()
            },
        ) {
            HistoryContent(
                // 二级页与底栏 Tab 均紧贴上方栏底边（二级页统一 0dp 顶距）
                topPadding = innerPadding.calculateTopPadding(),
                onPlay = onPlay,
                gridStateOverride = if (showBack) historyGridState else null,
            )
        }
    }
}

/**
 * 历史页内容（顶栏以下部分，含编辑模式/错峰渐显/清空弹窗）：
 * 记录页「历史」Tab 复用；[topPadding] 为内容区顶部留白（记录页 Tab 下方传 0.dp）。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HistoryContent(
    topPadding: Dp,
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInit: Boolean) -> Unit,
    gridStateOverride: LazyGridState? = null,
) {
    val viewModel = appViewModel { CollectionViewModel(this) }
    val histories by viewModel.histories.collectAsStateWithLifecycle()
    val mergeRecords by viewModel.mergeRecords.collectAsStateWithLifecycle()
    val homeLayoutSize by viewModel.homeLayoutSize.collectAsStateWithLifecycle()
    // 普通卡片列数跟随设置（横屏/竖屏各一份），与首页共用同一份偏好
    val posterColumnsLand by viewModel.posterColumnsLandscape.collectAsStateWithLifecycle()
    val posterColumnsPort by viewModel.posterColumnsPortrait.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 预取窗口：默认只向前预取视口 10%~50%、向后 0 像素，快滑时每张卡都是「滚到眼前才开始组合」，
    // 组合峰值直接压在帧预算上。开大窗口后卡片在滚动途中/空闲期就被提前组合与预测量，
    // 滑到眼前只剩贴图（官方 LazyLayoutCacheWindow；Meta 与 Google 联合实测可降约 8% 大卡顿）
    val defaultGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(
        cacheWindow = androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow(
            aheadFraction = 1f,
            behindFraction = 0.5f,
        ),
    )
    val gridState = gridStateOverride ?: defaultGridState

    // 编辑模式：长按卡片进入（卡片显示叉号）；编辑模式内再长按 → 清空全部确认弹窗；返回键退出
    var editMode by remember { mutableStateOf(false) }
    // 清空确认弹窗
    var showConfirm by remember { mutableStateOf(false) }
    // 渐显基准时刻：数据首次到达后 delay 120ms 起算。
    // 用「绝对时间戳」代替原来的「全局已揭示索引集合」——后者每 40ms 更新一次 Set，
    // 而每张卡片都在组合期读取它，等于每 40ms 让整屏卡片全部重组一遍（进入页面后立刻快速滑动就掉帧）。
    // 改成时间戳后，每张卡片只在轮到自己的那一刻更新自身状态，只重组自己。
    var revealBase by remember { mutableStateOf(0L) }
    LaunchedEffect(histories.isNotEmpty()) {
        if (histories.isNotEmpty() && revealBase == 0L) {
            // 方案B：等滑入转场结束再开始错峰，转场帧上不做任何海报解码
            revealBase = System.currentTimeMillis() + HISTORY_CARD_STAGGER_START_DELAY_MILLIS
        }
    }

    // 编辑模式下按返回 = 取消编辑（留在页面）；清空弹窗打开时返回由弹窗自行消费，
    // 非编辑模式不拦截，保持原有返回上一页行为
    BackHandler(enabled = editMode && !showConfirm) { editMode = false }

    Box {
            if (histories.isEmpty()) {
                EmptyState(text = "还没有观看记录")
            } else {
                LazyVerticalGrid(
                    columns = videoGridColumns(
                        homeLayoutSize,
                        com.ican.tvplay.ui.components.posterColumnsForCurrentOrientation(
                            posterColumnsLand,
                            posterColumnsPort,
                        ),
                    ),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = pageHorizontalPadding(),
                        end = pageHorizontalPadding(),
                        top = topPadding,
                        bottom = Spacing.bottomBarInset,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.cardGapH),
                    verticalArrangement = Arrangement.spacedBy(Spacing.cardGapV),
                ) {
                itemsIndexed(histories, key = { _, it -> it.videoId }, contentType = { _, _ -> "history" }) { index, history ->
                    // 逐个渐显：每张卡片自己按时间戳等待（自己一个协程、只置自己的状态），
                    // 不再由列表级 Set 统一推进，避免每 40ms 整屏卡片一起重组。
                    // 初始值同步按时间判断：页面停留后新滚入的卡片直接全显，不会补一次淡入（与旧行为一致）
                    //
                    // 「合并收藏与历史」开启时完全不渐显：合并页是底栏一级入口，
                    // 进页就该是完整列表，逐个淡入反而像卡顿。关掉时保留原来的错峰。
                    val skipStagger = mergeRecords
                    val staggerIndex = index.coerceAtMost(HISTORY_CARD_FADE_MAX_STAGGER_INDEX)
                    var revealed by remember(history.videoId, skipStagger) {
                        val base = revealBase
                        mutableStateOf(
                            skipStagger ||
                                (base != 0L &&
                                    System.currentTimeMillis() >=
                                    base + staggerIndex * HISTORY_CARD_FADE_STAGGER_MILLIS),
                        )
                    }
                    LaunchedEffect(history.videoId, revealBase, skipStagger) {
                        if (skipStagger) {
                            revealed = true
                            return@LaunchedEffect
                        }
                        if (revealed) return@LaunchedEffect
                        val base = revealBase.takeIf { it != 0L } ?: System.currentTimeMillis()
                        val wait = base + staggerIndex * HISTORY_CARD_FADE_STAGGER_MILLIS -
                            System.currentTimeMillis()
                        if (wait > 0) delay(wait)
                        revealed = true
                    }
                    // 逐个渐显：alpha 只挂在卡片自身的 modifier 上，不新增布局层，尺寸/位置/间距不变
                    val cardAlpha by animateFloatAsState(
                        targetValue = if (revealed) 1f else 0f,
                        animationSpec = tween(HISTORY_CARD_FADE_IN_MILLIS),
                        label = "historyCardFade",
                    )
                    HistoryCard(
                        history = history,
                        editMode = editMode,
                        revealed = revealed,
                        // 渐显结束（alpha 已到 1f）后不再挂 alpha：否则每张卡常驻一个离屏图层，
                        // 滚动时一层层合成纯属浪费；渐显进行中才挂，观感与原来一致。
                        // 不渐显（合并页）时一次都不挂
                        modifier = if (!skipStagger && cardAlpha < 1f) Modifier.alpha(cardAlpha) else Modifier,
                        onClick = {
                            // 编辑模式下点卡片本体不响应，仅右上角叉号可删除
                            if (!editMode) {
                                // 按历史记录的站源拉详情并直接续播（与收藏页同链路），进度/集数由播放页自动恢复
                                scope.launch {
                                    val prepared = viewModel.prepareHistoryPlay(history)
                                    if (prepared == null) {
                                        android.widget.Toast.makeText(
                                            context,
                                            "视频加载失败，站源可能已失效",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        playPrepared(prepared, onPlay)
                                    }
                                }
                            }
                        },
                        onDelete = { viewModel.removeHistory(history.videoId) },
                        onLongClick = {
                            // 非编辑模式：长按进入编辑模式并 Toast 提示；编辑模式内再长按：弹出清空全部确认
                            if (editMode) {
                                showConfirm = true
                            } else {
                                editMode = true
                                android.widget.Toast.makeText(
                                    context,
                                    "再次长按可全部清空",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
                }
            }
        }

    // 清空全部确认弹窗（与收藏页同款 COUI OverlayDialog）
    CouiConfirmDialog(
        show = showConfirm,
        title = "删除全部播放历史",
        content = "确定要清空所有播放记录吗？此操作不可恢复。",
        danger = true,
        onConfirm = {
            viewModel.clearHistory()
            showConfirm = false
            editMode = false
        },
        onDismiss = {
            showConfirm = false
            editMode = false
        },
    )
}

/**
 * 历史卡片：与首页 / 收藏页同款（整卡 5:7、海报铺满整卡、标题 + 副标题在卡片外部下方，
 * 副标题即当前集数，去掉了原来的集数胶囊）；
 * 左上角站源胶囊（编辑模式下隐藏），右上角编辑模式删除叉号；
 * 海报内叠加层只剩自下而上的播放进度细条，贴海报最底。
 */
@Composable
private fun HistoryCard(
    history: HistoryEntity,
    editMode: Boolean,
    revealed: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit,
) {
    val progress = if (history.durationMs > 0) {
        (history.positionMs.toFloat() / history.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    // 进度条高度与「胶囊到进度条」的间距：4dp 条高 + 8dp 常规叠加层边距
    val progressBarHeight = 4.dp
    val corner = Spacing.corner
    // shape / 渐变 Brush / 按压指示器 / 卡片配色 / 内边距 / 胶囊圆角 全部缓存：
    // 滚动时卡片会反复重组，每次新建实例都会让对应修饰符节点失效重配，属于纯开销
    // shape 用圆角矩形而不是 Squircle：Card 自身已按同一半径裁掉了海报，这层 clip 只用来
    // 把聚焦描边裁出圆角；而 RoundedCornerShape 的 outline 走 HWUI 的 clipRRect 快路径，
    // squircle 的自定义 Path 只能走 stencil，逐卡裁剪是滚动里的实打实开销
    val cardShape = remember(corner) { RoundedCornerShape(corner) }
    val badgeShape = remember { RoundedCornerShape(percent = 50) }
    val zeroMargin = remember { PaddingValues(0.dp) }
    // 卡片配色只能在组合里取（CardDefaults.defaultColors 是 @Composable），无法 remember
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainer
    // 进度条填充色提前取出：底色条与进度条合并成一次绘制后，不再在 Box 内读主题
    val progressColor = MiuixTheme.colorScheme.primary
    // 外层：卡片（海报）+ 卡片外部下方的标题行（与首页 VideoCard 同款）
    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(5f / 7f)
                // COUI 动态按压缩放统一由 tvCardEffect 提供
                .tvCardEffect(
                    onClick = onClick,
                    // shape 缓存：每次重组新建会让裁剪路径无法复用（滚动时反复构建 Squircle 路径）
                    shape = cardShape,
                    focusedScale = 1.03f,
                    glow = false,
                    onLongClick = onLongClick,
                ),
            cornerRadius = corner,
            insideMargin = zeroMargin,
            colors = CardDefaults.defaultColors(color = surfaceColor),
        ) {
            // 海报区直接铺满整卡：原先外层套了一层 Column + weight(1f)，但只有一个子项，
            // 每次测量都要多走一次带权重的布局；去掉后排版结果完全一致
            Box(modifier = Modifier.fillMaxSize()) {
                PosterImage(
                    title = history.title,
                    // 错峰渐显轮到该卡片时才真正加载海报：把首屏 20 张海报的解码摊到错峰窗口内，
                    // 避免进入页面首帧同时解码全部封面造成掉帧（未轮到时显示 Card 自带底色）
                    cover = if (revealed) history.cover else null,
                    modifier = Modifier.fillMaxSize(),
                )

                // 左上角：站源胶囊（与收藏卡片同款，编辑模式下隐藏避免与右上角叉号冲突）
                if (!editMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.posterOverlayMargin)
                            .background(PosterBadgeScrim, badgeShape)
                            .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                    ) {
                        Text(
                            text = history.sourceName.ifBlank { "来源" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 右上角：编辑模式删除叉号（与收藏卡片一致）
                if (editMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(Spacing.posterOverlayMargin)
                            .size(30.dp)
                            .tvCardEffect(
                                onClick = onDelete,
                                shape = CircleShape,
                                focusedScale = 1.10f,
                                glow = false,
                            )
                            .background(PosterActionScrim, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Demibold.Close,
                            contentDescription = "删除",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                // 播放进度细条：贴海报最底部，通栏（标题已移到卡外，海报上不再有压暗层）
                // 底色条 + 进度条原本是两个 Box（多层测量 + 一层 fillMaxWidth 分数布局），
                // 合并成一次绘制，像素结果一致
                //
                // 实验版：整条不挂载，用于验证「历史页比首页视频卡片少 10 帧左右」是否由进度条造成。
                // 关掉后卡片少一个布局节点 + 一次双矩形绘制；改回 true 即恢复原样
                if (HISTORY_CARD_SHOW_PROGRESS) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(progressBarHeight)
                            .drawBehind {
                                drawRect(Color(0x44FFFFFF))
                                if (progress > 0f) {
                                    drawRect(
                                        color = progressColor,
                                        size = Size(size.width * progress, size.height),
                                    )
                                }
                            },
                    )
                }
            }
        }

        // 标题 + 副标题移到卡片外部下方（与首页 VideoCard 同款）：卡外是页面底色，必须换成主题前景色。
        // 播放进度条仍留在卡片内、贴海报底边，属于海报叠加层
        PosterCaption(
            title = history.title,
            subtitle = history.episodeTitle
                .takeIf { it.isNotBlank() }
                ?.let { EpisodeNumber.episodeLabel(it) },
            titleColor = MiuixTheme.colorScheme.onSurface,
            subtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            horizontalPadding = 0.dp,
            topPadding = Spacing.posterTitleVisualGap,
            bottomPadding = 0.dp,
        )
    }
}

/**
 * 收藏/历史卡片点击的公共收尾：把「按记录站源准备好的视频」交给播放页并跳转。
 * 两处（收藏页 L23x / 历史页 L58x）原先各复制了一份 cacheVideo + onPlay，改一处容易漏另一处。
 */
private fun playPrepared(
    prepared: com.ican.tvplay.ui.CollectionViewModel.PreparedFavoritePlay,
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInit: Boolean) -> Unit,
) {
    com.ican.tvplay.player.core.Players.cacheVideo(
        prepared.video,
        prepared.siteKey,
        prepared.site,
        prepared.jarSpec,
    )
    onPlay(prepared.video.id, 0, prepared.firstFlag, false)
}
