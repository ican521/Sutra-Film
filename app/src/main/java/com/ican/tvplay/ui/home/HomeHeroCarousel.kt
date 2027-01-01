package com.ican.tvplay.ui.home

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ican.tvplay.data.remote.HeroItem
import com.ican.tvplay.data.remote.RankBoard
import com.ican.tvplay.ui.components.PosterImage
import com.ican.tvplay.ui.components.couiCardSurface
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.basic.BannerDefaults
import io.github.suqi8.coui.kmp.basic.PageIndicator
import io.github.suqi8.coui.kmp.squircle.squircleClip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.floor

/** hero 自动切换停留时长：7 秒（熊猫 `--hero-interval`） */
private const val HERO_INTERVAL_MS = 7_000f

/** hero 卡高度（平板）：熊猫 `clamp(180px, 30vh, 280px)` 的中值 */
private val HeroTabletHeight = 260.dp

/** 侧栏宽度：熊猫 `clamp(240px, 25vw, 300px)` 取 260 */
private val HeroSideWidth = 260.dp

/**
 * 是否启用 hero 右侧的榜单侧栏：熊猫的门槛是「≥901px 宽 + 横屏」，
 * 我们再加一条「窗口最小边 ≥ 600dp」（即非手机，与播放页 `isPhone` 同口径）。
 *
 * 这个判定同时给 [HomeHeroCarousel] 和首页下方榜单用：侧栏占用了一榜，
 * 下方三栏就要把它剔掉，避免同一个榜在页面上出现两次。
 */
fun heroShowsSideBoard(container: DpSize): Boolean =
    minOf(container.width, container.height) >= 600.dp &&
        container.width >= 901.dp &&
        container.width > container.height

/**
 * 首页顶部大横卡（hero 轮播），样式与参数照熊猫项目 `Hero`：
 *
 * - **手机**：16:9 卡（左右由首页页面边距决定），底部压渐变 + 左下标题/副标题；
 * - **平板**：卡高 260dp；宽度 ≥ 901dp 且横屏时，左侧轮播 + 右侧 260dp 剧集榜侧栏，竖屏只留整宽轮播；
 * - 所有形态统一走 COUI Banner 横向跟手轮播（`HeroLoopBanner`）：每 7 秒自动切一张、无限循环、
 *   按住暂停，底部居中 `PageIndicator`；
 * - 没有数据时仍占住这块位置，画「空海报」（纯底色，无文字、无进度条），列表不跳。
 *
 * 数据全部来自豆瓣（见 [com.ican.tvplay.data.remote.DoubanHeroSource]），
 * 点击任一条只把片名回调出去 → 跨站源搜索页现搜片源。
 */
@Composable
fun HomeHeroCarousel(
    items: List<HeroItem>,
    sideBoard: RankBoard?,
    onItemClick: (String) -> Unit,
    onSideItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // 侧栏位是否先占住（冷启动榜单还没到）：尺寸允许时右侧按真实侧栏外壳留空位，
    // 否则 hero 会先撑满整宽、数据到达再收窄，形态会跳一次
    sidePlaceholder: Boolean = false,
    // 卡片（含右侧榜单侧栏）在窗口里的矩形，交给首页根节点的「手势闸门」判断按下点是否落在卡内；
    // 卡片离开组合时回调 null
    onBoundsChanged: (Rect?) -> Unit = {},
) {
    val container = LocalWindowInfo.current.containerDpSize
    val sideReady = sideBoard != null && sideBoard.items.isNotEmpty()
    val showSide = heroShowsSideBoard(container) && (sideReady || sidePlaceholder)

    DisposableEffect(Unit) {
        onDispose { onBoundsChanged(null) }
    }

    if (showSide) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) },
            horizontalArrangement = Arrangement.spacedBy(Spacing.cardGapH),
        ) {
            HeroBanner(
                items = items,
                onItemClick = onItemClick,
                modifier = Modifier
                    .weight(1f)
                    .height(HeroTabletHeight),
                // 左卡占满轮播槽位：不再额外内缩，右侧与榜单的间距仍由 Row 的 cardGapH 负责
                horizontalInset = 0.dp,
            )
            if (sideReady) {
                HeroSideBoard(
                    board = sideBoard!!,
                    onItemClick = onSideItemClick,
                    modifier = Modifier
                        .width(HeroSideWidth)
                        .height(HeroTabletHeight),
                )
            } else {
                HeroSideBoardPlaceholder(
                    modifier = Modifier
                        .width(HeroSideWidth)
                        .height(HeroTabletHeight),
                )
            }
        }
    } else {
        // 竖屏（手机竖屏 / 平板竖屏）走 COUI 原生 Banner：单张大卡左右各距屏幕 16dp，
        // 不露两侧预览；横屏带右侧榜单时左卡也走同一套 HeroBanner，只把左右内缩归零占满左槽。
        HeroBanner(
            items = items,
            onItemClick = onItemClick,
            modifier = modifier
                .fillMaxWidth()
                .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) },
        )
    }
}

/**
 * hero 大卡：COUI 原生 `Banner` 的 Pager 形态。外层保留通栏宽度，卡片左右各让出
 * [horizontalInset]（默认 [Spacing.pageHorizontal] 16dp），恢复旧版单卡大小；页间距保留
 * [Spacing.cardGapH]，不显示左右预览小卡，也不做翻页缩放。指示器、自动轮播与触摸暂停走 COUI 实现。
 */
@Composable
private fun HeroBanner(
    items: List<HeroItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalInset: Dp = Spacing.pageHorizontal,
) {
    val windowSize = LocalWindowInfo.current.containerDpSize
    val wide = windowSize.width >= 600.dp
    val phone = minOf(windowSize.width, windowSize.height) < 600.dp
    val multiple = items.size > 1
    val context = LocalContext.current
    val retainedUrls = remember(items) {
        items.flatMap { listOf(it.backdrop, it.poster) }.filter { it.isNotBlank() }.toSet()
    }
    LaunchedEffect(retainedUrls) { HeroImageCache.retain(retainedUrls) }
    BoxWithConstraints(modifier = modifier) {
        val cardHorizontalInset = horizontalInset
        val cardWidth = (maxWidth - cardHorizontalInset * 2).coerceAtLeast(0.dp)
        val cardHeight = if (phone) cardWidth * (9f / 16f) else HeroTabletHeight
        if (items.isEmpty()) {
            // 空海报占位：只留底色、保持卡片位置与尺寸不跳（左右按 horizontalInset 内缩）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = cardHorizontalInset)
                    .height(cardHeight)
                    .couiCardSurface(MiuixTheme.colorScheme.surfaceContainerHigh),
            )
            return@BoxWithConstraints
        }
        val density = LocalDensity.current
        val widthPx = with(density) { cardWidth.roundToPx().coerceAtLeast(1) }
        val heightPx = with(density) { cardHeight.roundToPx().coerceAtLeast(1) }
        // 进程级缓存 + 按卡片实际像素尺寸预加载：所有页的图都在这里统一加载，
        // Banner 首尾瞬移或切页回来时直接同步拿已解码位图，不再重建 AsyncImage 等加载
        val primaryStates = items.map { item ->
            key(item.id) {
                val primaryUrl = item.backdrop.takeIf { it.isNotBlank() }
                    ?: item.poster.takeIf { it.isNotBlank() }
                val state by produceState<HeroBitmapState>(
                    initialValue = primaryUrl?.let { url ->
                        HeroImageCache.peek(url)?.let { HeroBitmapState.Ready(it) } ?: HeroBitmapState.Loading
                    } ?: HeroBitmapState.Failed,
                    primaryUrl, widthPx, heightPx,
                ) {
                    value = if (primaryUrl == null) {
                        HeroBitmapState.Failed
                    } else {
                        val bitmap = HeroImageCache.load(context, primaryUrl, widthPx, heightPx)
                        if (bitmap != null) HeroBitmapState.Ready(bitmap) else HeroBitmapState.Failed
                    }
                }
                state
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            HeroLoopBanner(
                pageCount = items.size,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight),
                autoLoop = multiple,
                showIndicator = multiple,
                loopDurationMillis = HERO_INTERVAL_MS.toLong(),
                cornerRadius = Spacing.corner,
                pageMargin = Spacing.cardGapH,
                contentInset = horizontalInset,
                startItemWidth = 0.dp,
                endItemWidth = 0.dp,
                scalePages = false,
            ) { index ->
                val item = items[index.coerceIn(0, items.lastIndex)]
                val primaryState = primaryStates[index.coerceIn(0, primaryStates.lastIndex)]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onItemClick(item.title) },
                ) {
                    HeroBannerBackdrop(
                        primaryState = primaryState,
                        primaryIsBackdrop = item.backdrop.isNotBlank(),
                        posterUrl = item.poster.takeIf { it.isNotBlank() },
                        widthPx = widthPx,
                        heightPx = heightPx,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // 底部渐变：自下而上 88% → 45%(36%) → 0(70%)，只压底下三分之一
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.30f to Color.Transparent,
                                    0.64f to Color.Black.copy(alpha = 0.45f),
                                    1.00f to Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                    )

                    // 文案：手机左右/底 14dp，平板 22/18dp；底距保持 16dp，正好让开 Banner 底部指示器
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = Spacing.pageHorizontal,
                                end = Spacing.pageHorizontal,
                                bottom = Spacing.pageHorizontal,
                            ),
                    ) {
                        Text(
                            text = item.title,
                            fontSize = if (wide) 22.sp else 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.subtitle.isNotBlank()) {
                            Text(
                                text = item.subtitle,
                                modifier = Modifier.padding(top = 4.dp),
                                fontSize = if (wide) 13.sp else 12.sp,
                                color = Color.White.copy(alpha = 0.8f),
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

private const val HERO_LOOP_CYCLES = 10_000

private val HeroBannerScrollEasing = CubicBezierEasing(0.2f, 0f, 0.1f, 1f)

/** 照搬 COUI `COUIScalePageTransformer.transformPage` 的缩放曲线。 */
private fun heroBannerPageScale(position: Float): Float {
    val min = BannerDefaults.MinPageScale
    return when {
        position < -1f || position > 1f -> min
        position < 0f -> (1f - min) * (position + 1f) + min
        else -> (1f - min) * (1f - position) + min
    }
}

/** 照搬 COUI `COUIScalePageTransformer.transformPage` 的缩放轴心。 */
private fun heroBannerPagePivotX(position: Float): Float = when {
    position < -1f -> 1f
    position > 1f -> 0f
    position < 0f -> -position * 0.5f + 0.5f
    else -> (1f - position) * 0.5f
}

@Composable
private fun HeroLoopIndicator(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    val value = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val virtualIndex = floor(value).toInt()
    val fraction = value - virtualIndex
    val realIndex = ((virtualIndex % pageCount) + pageCount) % pageCount
    PageIndicator(
        pageCount = pageCount,
        currentPage = realIndex,
        modifier = modifier,
        currentPageOffsetFraction = fraction,
        animated = false,
        colors = BannerDefaults.indicatorColors(),
    )
}

/**
 * COUI `Banner` Pager 形态的本地版：视觉、缩放、指示器、自动轮播与按住暂停全部照 COUI，
 * 只把无限循环从「首尾各 1 张虚拟复制页 + 停稳后瞬移」改成超大页码取模，
 * 快速连续左右滑不会撞到首尾边界，也不会被瞬移吞掉手势。
 */
@Composable
private fun HeroLoopBanner(
    pageCount: Int,
    modifier: Modifier = Modifier,
    autoLoop: Boolean = true,
    showIndicator: Boolean = true,
    loopDurationMillis: Long = BannerDefaults.LoopDurationMillis,
    scrollDurationMillis: Int = BannerDefaults.ScrollDurationMillis,
    cornerRadius: Dp = BannerDefaults.CornerRadius,
    pageMargin: Dp = BannerDefaults.PageMargin,
    contentInset: Dp = pageMargin,
    startItemWidth: Dp = 0.dp,
    endItemWidth: Dp = 0.dp,
    scalePages: Boolean = false,
    pageContent: @Composable (page: Int) -> Unit,
) {
    if (pageCount <= 0) return
    key(pageCount) {
        val totalPages = pageCount * HERO_LOOP_CYCLES
        val initialPage = (HERO_LOOP_CYCLES / 2) * pageCount
        val pagerState = rememberPagerState(initialPage = initialPage) { totalPages }
        var touching by remember { mutableStateOf(false) }
        var autoScrolling by remember { mutableStateOf(false) }
        val scrollScope = rememberCoroutineScope()
        val multiple = pageCount > 1

        if (autoLoop && multiple && !touching) {
            LaunchedEffect(pagerState, pageCount, loopDurationMillis, scrollDurationMillis) {
                while (true) {
                    delay(loopDurationMillis + scrollDurationMillis)
                    if (autoScrolling || pagerState.isScrollInProgress) continue
                    scrollScope.launch {
                        if (pagerState.isScrollInProgress) return@launch
                        autoScrolling = true
                        try {
                            pagerState.animateScrollToPage(
                                page = pagerState.currentPage + 1,
                                animationSpec = tween(
                                    durationMillis = scrollDurationMillis,
                                    easing = HeroBannerScrollEasing,
                                ),
                            )
                        } finally {
                            autoScrolling = false
                        }
                    }
                }
            }
        }

        Box(
            modifier = modifier.pointerInput(Unit) {
                // 照 COUI dispatchTouchEvent：只观察按下/抬起，不抢 pager 的手势
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touching = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        touching = false
                    }
                }
            },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = startItemWidth + contentInset,
                    end = endItemWidth + contentInset,
                ),
                pageSpacing = pageMargin,
                beyondViewportPageCount = 2,
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (scalePages) {
                                Modifier.graphicsLayer {
                                    val position = page - (pagerState.currentPage +
                                        pagerState.currentPageOffsetFraction)
                                    val scale = heroBannerPageScale(position)
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(
                                        heroBannerPagePivotX(position),
                                        0.5f,
                                    )
                                }
                            } else {
                                Modifier
                            },
                        )
                        .squircleClip(cornerRadius),
                ) {
                    pageContent(page % pageCount)
                }
            }
            if (showIndicator) {
                HeroLoopIndicator(
                    pagerState = pagerState,
                    pageCount = pageCount,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = BannerDefaults.IndicatorBottomMargin),
                )
            }
        }
    }
}

private sealed interface HeroBitmapState {
    data object Loading : HeroBitmapState
    data class Ready(val bitmap: ImageBitmap) : HeroBitmapState
    data object Failed : HeroBitmapState
}

@Composable
private fun HeroAmbientImage(
    bitmap: ImageBitmap,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(0.5f, -0.4f),
        colorFilter = ColorFilter.colorMatrix(HeroAmbientSaturation),
        modifier = modifier
            .graphicsLayer {
                scaleX = HERO_AMBIENT_SCALE
                scaleY = HERO_AMBIENT_SCALE
            }
            .blur(HeroAmbientBlur),
    )
}

@Composable
private fun HeroBannerBackdrop(
    primaryState: HeroBitmapState,
    primaryIsBackdrop: Boolean,
    posterUrl: String?,
    widthPx: Int,
    heightPx: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    when (val state = primaryState) {
        is HeroBitmapState.Ready -> {
            if (primaryIsBackdrop) {
                Image(
                    bitmap = state.bitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = modifier,
                )
            } else {
                HeroAmbientImage(
                    bitmap = state.bitmap,
                    contentDescription = contentDescription,
                    modifier = modifier,
                )
            }
        }
        is HeroBitmapState.Failed -> {
            if (primaryIsBackdrop && posterUrl != null) {
                val context = LocalContext.current
                val initial = remember(posterUrl) {
                    HeroImageCache.peek(posterUrl)?.let { HeroBitmapState.Ready(it) } ?: HeroBitmapState.Loading
                }
                val fallback by produceState<HeroBitmapState>(
                    initialValue = initial,
                    posterUrl, widthPx, heightPx,
                ) {
                    val bitmap = HeroImageCache.load(context, posterUrl, widthPx, heightPx)
                    value = if (bitmap != null) HeroBitmapState.Ready(bitmap) else HeroBitmapState.Failed
                }
                (fallback as? HeroBitmapState.Ready)?.let { ready ->
                    HeroAmbientImage(
                        bitmap = ready.bitmap,
                        contentDescription = contentDescription,
                        modifier = modifier,
                    )
                }
            }
        }
        else -> Unit
    }
}

/** 氛围底的饱和度增益：熊猫 `.hero__img[data-ambient] { filter: blur(56px) saturate(1.35) }` */
private val HeroAmbientSaturation = ColorMatrix().apply { setToSaturation(1.35f) }

/** 氛围底的模糊半径：熊猫 `blur(56px)` */
private val HeroAmbientBlur = 56.dp

/** 氛围底的放大倍数：熊猫 `scale: 1.5` */
private const val HERO_AMBIENT_SCALE = 1.5f

/** 平板侧栏：5 行（名次 / 24dp 小海报 / 片名 + 类型 / 评分），照熊猫 `.m-hero-side` */
@Composable
private fun HeroSideBoard(
    board: RankBoard,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    // 侧栏底色与设置页卡片/行同色（miuix Card = surfaceContainer），16dp 圆角，不描边不加阴影
    val leaderColor = onSurface.copy(alpha = 0.08f)
    Box(
        modifier = modifier
            .couiCardSurface(MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.pageHorizontal),
        ) {
            // 头部：标题 → 10dp → 1px 分割线 → 6dp → 列表。
            // 上宽下紧：标题与线分开，线和第一行贴成一组（原来是 6/6 等距，标题上还垫 2dp）
            Text(
                text = board.title,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(leaderColor),
            )
            Spacer(Modifier.height(6.dp))
            // 5 行平均吃掉剩余高度：固定 260dp 的卡里不留底部大片空白
            Column(
                modifier = Modifier
                    .fillMaxSize(),
            ) {
                board.items.take(5).forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onItemClick(item.title) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 序号独占一列（14dp 宽 + 右侧 10dp）：数字本身才 7dp 宽，列宽再大就只剩白；
                        // 行内不留左右边距，序号左缘与上面的榜名单标题落在同一条线上
                        Text(
                            text = "${index + 1}",
                            modifier = Modifier.width(14.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroRankColor(index, onSurface),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .aspectRatio(5f / 7f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MiuixTheme.colorScheme.surface),
                        ) {
                            PosterImage(
                                title = item.title,
                                cover = item.poster,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.sub.isNotBlank()) {
                                Text(
                                    text = item.sub,
                                    fontSize = 11.sp,
                                    color = secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (item.score > 0) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", item.score),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HeroGold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 侧栏位占位（冷启动榜单还没到）：外壳与 [HeroSideBoard] 完全一致——
 * 同宽高、同 `surfaceContainer` 底色、同 16dp 圆角、同 `pageHorizontal` 内边距；
 * 内部只留尺寸：14sp 榜名位（透明文字只为拿行高）、同款分割线、5 行等高
 * （行高由 24dp 宽 5:7 的缩略图位撑起，与真实行一致），不画文字、不加载图片。
 */
@Composable
private fun HeroSideBoardPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .couiCardSurface(MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.pageHorizontal),
        ) {
            Text(
                text = "占位",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Transparent,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            // 占位期不画分割线：空块里这条线是唯一可见内容，太扎眼。
            // 用等高的 1dp 透明空位顶上，头部总高与真实侧栏一致，数据到达后行位置不位移
            Spacer(Modifier.height(1.dp))
            Spacer(Modifier.height(6.dp))
            Column(modifier = Modifier.fillMaxSize()) {
                repeat(5) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .heightIn(min = 36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(14.dp))
                        Spacer(Modifier.width(10.dp))
                        Spacer(Modifier.width(24.dp).aspectRatio(5f / 7f))
                        Spacer(Modifier.width(8.dp))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** 侧栏名次配色：1 金 / 2 银 / 3 铜，其余 32%（照熊猫） */
@Composable
private fun heroRankColor(index: Int, onSurface: Color): Color = when (index) {
    0 -> HeroGold
    1 -> HeroSilver
    2 -> HeroBronze
    else -> onSurface.copy(alpha = 0.32f)
}

/** 熊猫 `--amber-400`：进度条与侧栏首名/评分 */
private val HeroGold = Color(0xFFF4BD62)
private val HeroSilver = Color(0xFFD9D4CB)
private val HeroBronze = Color(0xFFCF9C74)
