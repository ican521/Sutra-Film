package com.ican.tvplay.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ican.tvplay.data.remote.RankBoard
import com.ican.tvplay.data.remote.RankItem
import com.ican.tvplay.ui.components.PosterImage
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页「豆瓣三榜」区块（剧集榜 / 电影榜 / 动漫榜），样式照熊猫项目：
 *
 * - **手机**（窗口最小边 < 600dp）：一张卡片，顶部三个胶囊 Tab 切换榜单，下面 5 行有序列表；
 *   切榜用 180ms 淡入，名次 1/2/3 分别是金 `#F4BD62`、银 `#D9D4CB`、铜 `#CF9C74`。
 * - **平板 / 宽屏**：不带卡片外壳，三栏并排（各 1fr、列间距 12dp），
 *   每列一个 20sp 榜名 + 5 行（名次 32dp、海报 44dp、片名 15sp、评分 14sp）；前 3 名用主文字色，其余 32%。
 *
 * 宽窄判定用窗口最小边（`containerDpSize`），与播放页 `isPhone` 同一口径：
 * 分屏 / 小窗 / 折叠屏开合都会实时跟着变，不认机型。
 *
 * 点击任一行把片名回调出去（[onItemClick]），由首页接到跨站源搜索页 ——
 * 榜单是豆瓣元数据，片源要现搜，所以这里不做「直达详情」。
 */
@Composable
fun HomeRankSection(
    boards: List<RankBoard>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalWindowInfo.current.containerDpSize
    val phone = minOf(container.width, container.height) < 600.dp
    // 冷启动占位（首轮榜单还没拉到）：按真实布局占住位置，只留底色、不画文字与海报，
    // 数据到达就地替换，下方卡片不下跳；拉取失败时上游已把整块摘掉，不会走到这里。
    // 栏数与真实渲染保持一致：平板横屏且 hero 右侧带侧栏时，侧栏拿走一个榜，只画两栏
    if (boards.isEmpty()) {
        if (phone) {
            PhoneRankPlaceholder(modifier)
        } else {
            TabletRankPlaceholder(
                slots = if (heroShowsSideBoard(container)) 2 else 3,
                modifier = modifier,
            )
        }
        return
    }
    if (phone) {
        PhoneRankCard(boards, onItemClick, modifier)
    } else {
        TabletRankColumns(boards, onItemClick, modifier)
    }
}

/** 每个榜固定 5 行（与真实榜单条数一致，占位高度才对得上） */
private const val RANK_ROWS = 5

/**
 * 手机版占位：外壳与 [PhoneRankCard] 完全相同（同样的 surfaceContainer 底色、16dp 圆角、
 * 12dp 内边距），内部只留尺寸：32dp 的胶囊 Tab 位、同款分隔线、5 行（行高由 38dp 宽 5:7
 * 的缩略图位撑起，与真实行一致），不绘制任何文字、图片或色块。
 */
@Composable
private fun PhoneRankPlaceholder(modifier: Modifier = Modifier) {
    val cardFill = MiuixTheme.colorScheme.surfaceContainer
    val hairline = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val shape = RoundedCornerShape(Spacing.corner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .height(1.dp)
                    .background(hairline),
            )
            repeat(RANK_ROWS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Spacer(Modifier.width(38.dp).aspectRatio(5f / 7f))
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 平板 / 宽屏版占位：外壳与 [TabletRankColumns] 相同（同底色、16dp 圆角、页面边距），
 * 内部按 [slots] 栏并排，每栏一个 20sp 榜名位 + 5 行（行高由 44dp 宽 5:7 的缩略图位撑起），
 * 不绘制任何内容。
 */
@Composable
private fun TabletRankPlaceholder(slots: Int, modifier: Modifier = Modifier) {
    val cardFill = MiuixTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(Spacing.corner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .padding(Spacing.pageHorizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(slots) {
                Column(modifier = Modifier.weight(1f)) {
                    // 榜名位：透明文字，只为拿到与真实榜名（20sp）完全一致的行高
                    Text(
                        text = "占位",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Transparent,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    repeat(RANK_ROWS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.width(32.dp))
                            Spacer(Modifier.width(14.dp))
                            Spacer(Modifier.width(44.dp).aspectRatio(5f / 7f))
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ---- 手机：顶部 Tab 切换的卡片 ----

@Composable
private fun PhoneRankCard(
    boards: List<RankBoard>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember(boards) { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, boards.lastIndex)
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    // 选中胶囊：浅色用 surfaceContainerHigh（#E8E8E8 压在纯白卡片上）；
    // 深色那档和卡片同为 #242424，胶囊会彻底消失，改叠一层 onSurface 12% 把它浮起来
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val pillFill = if (dark) onSurface.copy(alpha = 0.12f) else MiuixTheme.colorScheme.surfaceContainerHigh
    val hairline = onSurface.copy(alpha = 0.08f)
    // 手机榜单：底色与设置页卡片/行同色（miuix Card = surfaceContainer，浅色白、深色 #242424），16dp 圆角，不描边
    val cardFill = MiuixTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(Spacing.corner)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            // 榜名胶囊 Tab：选中用 surfaceContainerHigh 底 + 主文字色半粗（照熊猫 --c-fill-2 选中态）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                boards.forEachIndexed { i, board ->
                    val active = i == index
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(if (active) pillFill else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { selected = i }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = board.title,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) onSurface else secondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            // 头部与列表之间的分隔线
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .height(1.dp)
                    .background(hairline),
            )
            Crossfade(
                targetState = index,
                animationSpec = tween(180),
                label = "rankBoardSwitch",
            ) { active ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    boards[active].items.forEachIndexed { row, item ->
                        PhoneRankRow(row, item, onItemClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneRankRow(index: Int, item: RankItem, onItemClick: (String) -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onItemClick(item.title) }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            modifier = Modifier.width(22.dp),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = rankNumberColor(index),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(Modifier.width(10.dp))
        RankThumb(item = item, width = 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.sub.isNotBlank()) {
                Text(
                    text = item.sub,
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 11.5.sp,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.score > 0) {
            Spacer(Modifier.width(8.dp))
            RankScore(item.score)
        }
    }
}

// ---- 平板 / 宽屏：三栏并排 ----

@Composable
private fun TabletRankColumns(
    boards: List<RankBoard>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    // 平板榜单整体包一块方框（剧集榜/电影榜，无侧栏时连动漫榜一起包进来）：
    // 底色与设置页卡片/行同色（surfaceContainer），16dp 圆角，不描边
    val cardFill = MiuixTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(Spacing.corner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .padding(Spacing.pageHorizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            boards.forEach { board ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = board.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    board.items.forEachIndexed { index, item ->
                        TabletRankRow(index, item, onItemClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabletRankRow(index: Int, item: RankItem, onItemClick: (String) -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onItemClick(item.title) }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            modifier = Modifier.width(32.dp),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = rankNumberColor(index),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(Modifier.width(14.dp))
        RankThumb(item = item, width = 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.sub.isNotBlank()) {
                Text(
                    text = item.sub,
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 12.sp,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.score > 0) {
            Spacer(Modifier.width(8.dp))
            RankScore(item.score)
        }
    }
}

// ---- 共用零件 ----

/** 榜单小海报：宽由行决定，5:7 竖版，圆角 4dp（与熊猫 `.rank__thumb` 同观感） */
@Composable
private fun RankThumb(item: RankItem, width: Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(5f / 7f)
            .clip(RoundedCornerShape(4.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        // 复用海报统一入口：豆瓣图带的 @Referer/@User-Agent 后缀由 posterModel 处理
        PosterImage(
            title = item.title,
            cover = item.poster,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 豆瓣评分：熊猫用琥珀金；浅色底上原金色对比度不足，降到同色系加深值 */
@Composable
private fun RankScore(score: Double) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    Text(
        text = String.format(java.util.Locale.US, "%.1f", score),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (dark) RankGold else RankScoreLight,
        maxLines = 1,
    )
}

/** 名次配色：1/2/3 = 金银铜，其余 32% 白（手机与平板统一，与 hero 侧栏动漫榜一致） */
@Composable
private fun rankNumberColor(index: Int): Color {
    val onSurface = MiuixTheme.colorScheme.onSurface
    return when (index) {
        0 -> RankGold
        1 -> RankSilver
        2 -> RankBronze
        else -> onSurface.copy(alpha = 0.32f)
    }
}

/** 熊猫 `--amber-400`，榜单首名与评分色 */
private val RankGold = Color(0xFFF4BD62)

/** 熊猫手机榜第 2 名 */
private val RankSilver = Color(0xFFD9D4CB)

/** 熊猫手机榜第 3 名 */
private val RankBronze = Color(0xFFCF9C74)

/** 浅色主题下的评分色：金色在白底上看不清，同色系压深 */
private val RankScoreLight = Color(0xFFB87A0F)
