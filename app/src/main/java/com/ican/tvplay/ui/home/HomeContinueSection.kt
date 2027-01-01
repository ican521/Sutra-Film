package com.ican.tvplay.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.ican.tvplay.data.EpisodeNumber
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.data.remote.DoubanHeroSource
import com.ican.tvplay.data.remote.DoubanRoutePlay
import com.ican.tvplay.ui.components.PosterCaption
import com.ican.tvplay.ui.components.PosterImage
import com.ican.tvplay.ui.components.couiCardShape
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.util.ContinueFrameStore
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import kotlin.math.roundToLong
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 已看完阈值：进度超过 95% 视为看完，不再出现在「继续观看」（与熊猫 rules.ts 同口径）。 */
private const val FINISHED_PROGRESS = 0.95

/** 「继续观看」最多展示的条数（与熊猫 ContinueShelf 的 slice(0, 14) 一致）。 */
private const val CONTINUE_LIMIT = 14

/** 过滤掉已看完的历史并按最近更新取前 [CONTINUE_LIMIT] 条。 */
internal fun continuingHistory(histories: List<HistoryEntity>): List<HistoryEntity> =
    histories.asSequence()
        .filter { history ->
            !(history.durationMs > 0 && history.positionMs.toDouble() / history.durationMs > FINISHED_PROGRESS)
        }
        .take(CONTINUE_LIMIT)
        .toList()

/**
 * 首页内置页 hero 下方、豆瓣榜单上方的「继续观看」横向卡片条。
 * 样式参考熊猫 `ContinueShelf`：16:9 宽卡 + 底部播放进度条 + 卡下片名/剩余时长，
 * 通栏横滑（卡片可滑到屏幕边缘），标题右侧「更多 ›」进历史页。
 */
@Composable
internal fun HomeContinueSection(
    items: List<HistoryEntity>,
    onItemClick: (HistoryEntity) -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect?) -> Unit = {},
) {
    DisposableEffect(Unit) {
        onDispose { onBoundsChanged(null) }
    }

    val container = LocalWindowInfo.current.containerDpSize
    val phone = minOf(container.width, container.height) < 600.dp
    val cardWidth = if (phone) {
        (container.width * 0.52f).coerceIn(188.dp, 224.dp)
    } else {
        260.dp
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.pageHorizontal),
        ) {
            DoubanShelfHeader(title = "继续观看", onMoreClick = onMoreClick)
        }
        Spacer(Modifier.height(Spacing.cardGapV))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Spacing.pageHorizontal),
            horizontalArrangement = Arrangement.spacedBy(Spacing.cardGapH),
        ) {
            items(items, key = { it.videoId }) { history ->
                ContinueCard(
                    history = history,
                    width = cardWidth,
                    onClick = { onItemClick(history) },
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(
    history: HistoryEntity,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val corner = Spacing.corner
    val context = LocalContext.current
    val zeroMargin = remember { PaddingValues(0.dp) }
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainer
    val progressColor = MiuixTheme.colorScheme.primary
    val progress = if (history.durationMs > 0) {
        (history.positionMs.toFloat() / history.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    // 封面优先级：本地退出截帧（最贴近实际看的版本）→ 豆瓣横版剧照 → 历史原封面。
    // 豆瓣来源直接用片名，普通采集站用历史里的视频名去豆瓣搜，并把分类名作为版本线索
    // （区分同名动画版与真人版；判断不了且存在同名多版本时 DoubanHeroSource 会返回空串保留原封面）
    val doubanTitle = remember(history.videoId, history.title) {
        DoubanRoutePlay.titleOf(history.videoId).ifEmpty { history.title.trim() }
    }
    var localFrame by remember(history.videoId) {
        mutableStateOf(ContinueFrameStore.frameUri(context, history.videoId))
    }
    var still by remember(history.videoId) { mutableStateOf("") }
    LaunchedEffect(history.videoId, history.updatedAt, doubanTitle, history.categoryName) {
        val local = ContinueFrameStore.frameUri(context, history.videoId)
        if (local != null) {
            localFrame = local
            still = ""
            return@LaunchedEffect
        }
        localFrame = null
        if (doubanTitle.isNotEmpty()) {
            val fetched = DoubanHeroSource.backdropForTitle(doubanTitle, history.categoryName)
            if (fetched.isNotEmpty()) still = fetched
        }
    }
    val cover = localFrame ?: still.ifBlank { history.cover }

    Column(modifier = Modifier.width(width)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .tvCardEffect(
                    onClick = onClick,
                    shape = couiCardShape(corner),
                    focusedScale = 1.03f,
                    glow = false,
                    clipContent = false,
                ),
            cornerRadius = corner,
            insideMargin = zeroMargin,
            colors = CardDefaults.defaultColors(color = surfaceColor),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PosterImage(
                    title = history.title,
                    cover = cover,
                    modifier = Modifier.fillMaxSize(),
                )
                if (history.durationMs > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp)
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
        PosterCaption(
            title = history.title,
            // 没有副标题时用空白占位，保证所有卡片总高一致：
            // 横滑到无副标题的条目时整条横滑区高度不变，下方榜单不会被挤动
            subtitle = continueSubtitle(history) ?: " ",
            titleColor = MiuixTheme.colorScheme.onSurface,
            subtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            horizontalPadding = 0.dp,
            topPadding = Spacing.posterTitleVisualGap,
            bottomPadding = 0.dp,
        )
    }
}

/** 副标题：剧集显示「第 N 集 · 剩余 X 分钟」，电影/无集名只显示「剩余 X 分钟」。 */
private fun continueSubtitle(history: HistoryEntity): String? {
    val episode = history.episodeTitle.takeIf { it.isNotBlank() }
        ?.takeIf { EpisodeNumber.parse(it) != null }
        ?.let { EpisodeNumber.episodeLabel(it) }
    val remaining = if (history.durationMs > 0) {
        val remainMs = (history.durationMs - history.positionMs).coerceAtLeast(0L)
        val minutes = (remainMs / 60_000.0).roundToLong().coerceAtLeast(1L)
        "剩余${minutes}分钟"
    } else {
        null
    }
    return listOfNotNull(episode, remaining).joinToString(" · ").takeIf { it.isNotBlank() }
}
