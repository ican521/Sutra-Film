package com.ican.tvplay.ui.home

import android.util.Log
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.ican.tvplay.data.remote.HeroItem
import com.ican.tvplay.data.remote.RankBoard
import com.ican.tvplay.ui.components.PosterImage
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.util.posterModel
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

/** hero 自动切换停留时长：7 秒（熊猫 `--hero-interval`） */
private const val HERO_INTERVAL_MS = 7_000f

/** 手势日志 tag（排查卡内横滑时用 `adb logcat -s HeroGesture`） */
private const val HERO_TAG = "HeroGesture"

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
 * - **手机**：16:9 卡（左右由首页页面边距决定），底部压渐变 + 左下标题/副标题 + 右下 5 根进度条；
 * - **平板**：卡高 260dp；宽度 ≥ 901dp 且横屏时，左侧轮播 + 右侧 260dp 剧集榜侧栏，竖屏只留整宽轮播；
 * - 每 7 秒自动切一张，**由进度条驱动**（不是独立计时器），按住或正在滑动时进度与切换一起暂停；
 * - 翻页是淡入淡出（熊猫用 opacity 交叉）：pager 只负责拖动，位移被抵消掉，只留透明度；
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
    // 卡片（含右侧榜单侧栏）在窗口里的矩形，交给首页根节点的「手势闸门」判断按下点是否落在卡内；
    // 卡片离开组合时回调 null
    onBoundsChanged: (Rect?) -> Unit = {},
) {
    val container = LocalWindowInfo.current.containerDpSize
    val phone = minOf(container.width, container.height) < 600.dp
    val showSide = heroShowsSideBoard(container) &&
        sideBoard != null &&
        sideBoard.items.isNotEmpty()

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
            HeroPager(
                items = items,
                onItemClick = onItemClick,
                modifier = Modifier
                    .weight(1f)
                    .height(HeroTabletHeight),
            )
            HeroSideBoard(
                board = sideBoard!!,
                onItemClick = onSideItemClick,
                modifier = Modifier
                    .width(HeroSideWidth)
                    .height(HeroTabletHeight),
            )
        }
    } else {
        HeroPager(
            items = items,
            onItemClick = onItemClick,
            modifier = modifier
                .fillMaxWidth()
                .then(if (phone) Modifier.aspectRatio(16f / 9f) else Modifier.height(HeroTabletHeight))
                .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) },
        )
    }
}

@Composable
private fun HeroPager(
    items: List<HeroItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Spacing.corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        // 空海报占位：只有底色，不画任何文字/进度条（数据没到或没网时保持位置不跳）
        if (items.isEmpty()) return@Box

        val pagerState = rememberPagerState(pageCount = { items.size })
        var pressed by remember { mutableStateOf(false) }
        var progress by remember { mutableFloatStateOf(0f) }
        val scope = rememberCoroutineScope()

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // 拖动由最上层的手势层统一接管（见文件末尾的 GestureLayer），pager 只负责动画定位，
                // 这样切不切由 40dp 阈值决定，不用拖过半页才吸附
                userScrollEnabled = false,
                beyondViewportPageCount = 1,
                key = { items[it].id },
            ) { page ->
                val offset = pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (1f - abs(offset)).coerceIn(0f, 1f)
                        },
                ) {
                    HeroBackdrop(item = items[page], modifier = Modifier.fillMaxSize())
                }
            }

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

            val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp
            val current = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]

            // 文案：手机左右/底 14dp，平板 22/18dp
            Crossfade(
                targetState = current,
                modifier = Modifier.align(Alignment.BottomStart),
                animationSpec = tween(180),
                label = "heroCaption",
            ) { item ->
                Column(
                    modifier = Modifier.padding(
                        start = if (wide) 22.dp else 14.dp,
                        end = if (wide) 22.dp else 14.dp,
                        bottom = if (wide) 18.dp else 14.dp,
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

            // 右下进度条：5 根，命中区 24×20dp、视觉 4dp 高
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, _ ->
                    val active = index == pagerState.currentPage
                    Box(
                        modifier = Modifier.width(24.dp).height(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.5f))
                                .then(
                                    if (active) {
                                        // 进度只在绘制阶段读，避免每帧重组整排指示器
                                        Modifier.drawBehind {
                                            drawRect(
                                                color = HeroGold,
                                                size = Size(size.width * progress.coerceIn(0f, 1f), size.height),
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }

            // 手势层：放在最上层（最后一个子节点），点击 / 横滑都只走这里，避免和 pager、
            // 外层一级页面抢事件。横滑松手时超过 40dp 才翻一张（照熊猫，不跟手）。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            Log.d(HERO_TAG, "down ${down.position} items=${items.size}")
                            pressed = true
                            var dx = 0f
                            var dy = 0f
                            var horizontal = false
                            var lost = false
                            var consumedByOther = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    lost = true
                                    break
                                }
                                if (!change.pressed) break
                                // 关键：位移必须用 IgnoreConsumed 版本。普通 positionChange() 在被
                                // 别的节点消费后返回 0，会导致「滑了半天 dx 还是 0」→ 当成点击。
                                if (change.isConsumed) consumedByOther = true
                                dx += change.positionChangeIgnoreConsumed().x
                                dy += change.positionChangeIgnoreConsumed().y
                                if (!horizontal && abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                                    horizontal = true
                                    Log.d(HERO_TAG, "horizontal start dx=$dx consumedByOther=$consumedByOther")
                                }
                                if (horizontal) change.consume()
                            }
                            pressed = false
                            Log.d(
                                HERO_TAG,
                                "up dx=$dx dy=$dy horizontal=$horizontal lost=$lost consumedByOther=$consumedByOther",
                            )
                            // 有过拖动就绝不当点击（哪怕没到翻页阈值），避免「一滑就进搜索」
                            val dragged = abs(dx) > viewConfiguration.touchSlop || abs(dy) > viewConfiguration.touchSlop
                            if (horizontal && abs(dx) > 40.dp.toPx()) {
                                val step = if (dx < 0) 1 else -1
                                val target = (pagerState.currentPage + step + items.size) % items.size
                                Log.d(HERO_TAG, "switch -> page $target")
                                scope.launch { pagerState.animateScrollToPage(target) }
                            } else if (!dragged && !lost) {
                                onItemClick(items[pagerState.currentPage.coerceIn(0, items.lastIndex)].title)
                            }
                        }
                    },
            )
        }

        // 7 秒进度驱动自动切页：进度跑完才翻页，按住/拖动时进度与切换一起停
        LaunchedEffect(items.size) {
            if (items.size <= 1) return@LaunchedEffect
            var elapsed = 0f
            var lastFrame = 0L
            var page = pagerState.currentPage
            while (true) {
                withFrameNanos { now ->
                    if (pagerState.currentPage != page) {
                        page = pagerState.currentPage
                        elapsed = 0f
                    }
                    val delta = if (lastFrame == 0L) 0f else (now - lastFrame) / 1_000_000f
                    lastFrame = now
                    if (!pressed && !pagerState.isScrollInProgress) {
                        elapsed = (elapsed + delta / HERO_INTERVAL_MS).coerceAtMost(1f)
                    }
                    progress = elapsed
                }
                if (elapsed >= 1f) {
                    elapsed = 0f
                    progress = 0f
                    pagerState.animateScrollToPage((page + 1) % items.size)
                    lastFrame = 0L
                }
            }
        }
    }
}

/**
 * 横图：加载失败就什么都不画，露出底下的空海报底色 —— **不用**首字色块兜底，
 * hero 上出现一个彩色大字块比空着更难看。
 */
@Composable
private fun HeroBackdrop(item: HeroItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val model = remember(context, item.backdrop) {
        if (item.backdrop.isEmpty()) null else posterModel(context, item.backdrop)
    }
    var failed by remember(item.backdrop) { mutableStateOf(false) }
    if (model != null && !failed) {
        AsyncImage(
            model = model,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            onError = { failed = true },
        )
    }
}

/** 平板侧栏：5 行（名次 / 24dp 小海报 / 片名 + 类型 / 评分），照熊猫 `.m-hero-side` */
@Composable
private fun HeroSideBoard(
    board: RankBoard,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(Spacing.corner)
    // 底色照熊猫 `.m-hero-side`：卡片底色 + 顶部一层 2.5% 纸色渐变（45% 处收干）+ 1px 描边 + 大范围软阴影
    val sheen = if (dark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.02f)
    val leaderColor = onSurface.copy(alpha = 0.08f)
    Box(
        modifier = modifier
            .shadow(elevation = 16.dp, shape = shape)
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .background(
                Brush.verticalGradient(
                    0.00f to sheen,
                    0.45f to Color.Transparent,
                ),
            )
            .border(1.dp, leaderColor, shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // 头部：最小 28dp，下边距 8dp，底部一条极细分割线（熊猫 .m-hero-side__head）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 28.dp)
                    .padding(bottom = 8.dp)
                    .drawBehind {
                        val y = size.height - 0.5.dp.toPx()
                        drawLine(
                            color = leaderColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = board.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 1,
                )
            }
            // 5 行平均吃掉剩余高度：固定 260dp 的卡里不留底部大片空白
            Column(modifier = Modifier.fillMaxSize()) {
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
                            ) { onItemClick(item.title) }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}",
                            modifier = Modifier.width(20.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroRankColor(index, onSurface),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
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
                        Spacer(Modifier.width(9.dp))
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
