package com.ican.tvplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import coil3.compose.AsyncImage
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.ui.theme.LightOnSurface
import com.ican.tvplay.ui.theme.PosterCaptionText
import com.ican.tvplay.ui.theme.PosterBadgeScrim
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.SquircleShape
import com.ican.tvplay.util.posterModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.utils.pressable

/**
 * 首页 / 搜索 / 收藏复用的视频卡片（海报 + 角标 + 标题）。
 *
 * 容器为 miuix Card（insideMargin=0，16dp 统一圆角：API 33+ 为 squircle shader 裁剪，
 * 低版本自动回退 RoundedCornerShape；底色由 Card colors 提供，兼作海报加载占位色）。
 *
 * 交互分两层，与 miuix Card 可点版内部结构同构：
 * - [pressable] + SinkFeedback：按压形变（整卡缩到 0.96，spring(0.8f, 600f)，delay=null 立即下沉）。
 *   放在修饰链最前面，整卡（含内容）一起缩，不加底衬也不铺投影；
 *   轮廓靠页面底色（#EDEDED）与纯白卡片的亮度反差撑出来，缩小时露出页面底色不出现异物色块。
 * - [tvCardEffect]：焦点放大/发光描边 + MiuixIndication 按压蒙层（无水波纹）+ 遥控器点击。
 *
 * @param width 固定宽度；传 null 不限宽（跨站源搜索结果网格内撑满单元格）
 * @param showRating 是否显示右上角评分胶囊（跨站源搜索结果不显示）
 * @param topStartBadge 海报左上角胶囊文字（首页竖卡传年份、跨站源搜索结果传站源名）；null 不显示
 * @param topEndBadge 海报右上角胶囊文字；null 不显示（与 showRating 同一角位，不要同时传）
 * @param tagLine 副标题文字：titleOverlay 样式下是「类型」（如「动作 / 动画 / 奇幻」），
 *                旧样式里是海报左下角标签（跨站源搜索结果传更新状态/备注）；null 不显示
 * @param scoreBadge 海报右下角评分胶囊（对齐熊猫TV：豆瓣评分贴在封面右下角）；null 不显示
 */
@Composable
fun VideoCard(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 148.dp,
    showRating: Boolean = true,
    topStartBadge: String? = null,
    topEndBadge: String? = null,
    tagLine: String? = null,
    scoreBadge: String? = null,
    /** 整卡宽高比：默认 5:7 竖版（卡片底部固定一行标题，海报高度已扣出标题行）；传 4:3 即「横过来的宽卡」 */
    aspectRatio: Float = 5f / 7f,
    /**
     * 海报内标题样式（首页在用）：
     * true = 海报铺满整卡，标题 + 副标题直接压在底部 easeOut 渐变压暗上（无白底标题条、无胶囊底）；
     * false = 旧样式，海报下方留 32dp 标题行。
     */
    titleOverlay: Boolean = false,
) {
    // 全局统一 16dp 连续曲率角（SquircleShape，与 miuix Card/弹窗同曲线风格，全 API 生效）
    val corner = Spacing.corner
    val shape = SquircleShape(corner)
    // 卡片底色：Card 背景色，兼作海报加载占位色
    val cardColor = MiuixTheme.colorScheme.surfaceContainer
    // 底部标题条：与搜索胶囊完全同源 —— 底 = surfaceContainerHigh（搜索胶囊底色），
    // 字 = onSurface（InputField 输入文字的实际取色，深色下即白色）
    val bandColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val bandTextColor = MiuixTheme.colorScheme.onSurface
    // 外层：卡片（海报）+ 卡片外部底部的标题行。宽度统一由外层控制，卡内只负责 5:7 海报比例
    Column(
        modifier = modifier.then(if (width != null) Modifier.width(width) else Modifier),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                // 按压下沉放在最外层：整卡连同内容一起缩到 0.96（默认 0.94，这里调轻一档试手感）
                .pressable(
                    interactionSource = null,
                    indication = SinkFeedback(sinkAmount = 0.96f),
                    delay = null,
                )
                // 不铺投影：轮廓靠页面底色（#EDEDED）与纯白卡片的亮度反差撑出来，
                // 按压下沉时也不会出现投影原位残留的一圈灰
                // 按压蒙层固定浅色模式同款浅黑(#15161D)：深色模式不再出现浅白按压块，两套模式完全一致
                // shape 用 SquircleShape 连续曲率角，与 Card 自带 squircleSurface 轮廓一致
                .tvCardEffect(
                    onClick = onClick,
                    shape = SquircleShape(corner),
                    glow = false,
                    pressColor = LightOnSurface,
                ),
            cornerRadius = corner,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = cardColor),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 海报区：占满「整卡高度 - 标题行」，卡片仍是 7:10 整体比例
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    PosterImage(
                        title = video.title,
                        cover = video.cover,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // 左上角：年份（首页竖卡）/ 站源名（跨站源搜索结果）
                    if (topStartBadge != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                        ) {
                            Text(
                                text = topStartBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // 右上角：顶部角标胶囊（当前无调用方使用，保留角位）
                    if (topEndBadge != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                        ) {
                            Text(
                                text = topEndBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // 左下角：状态/备注标签胶囊（跨站源搜索结果用；海报内标题样式下改为标题下方的纯文字，不画胶囊）
                    if (!titleOverlay && tagLine != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                        ) {
                            Text(
                                text = tagLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // 右下角：豆瓣评分胶囊（对齐熊猫TV 卡片：评分压在封面右下角，与左上角年份对角）
                    if (scoreBadge != null) {
                        Text(
                            text = scoreBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(
                                    horizontal = Spacing.posterBadgePaddingH,
                                    vertical = Spacing.posterBadgePaddingV,
                                ),
                        )
                    }

                    // 右上角：评分胶囊
                    if (showRating) {
                        Text(
                            text = video.rating,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.posterOverlayMargin)
                                .background(PosterBadgeScrim, RoundedCornerShape(percent = 50))
                                .padding(horizontal = Spacing.posterBadgePaddingH, vertical = Spacing.posterBadgePaddingV),
                        )
                    }

                }

                if (!titleOverlay) {
                    // 旧样式：卡片底部标题行，底 = surfaceContainerHigh（搜索胶囊同款），字 = onSurface，
                    // 固定高度、单行、放不下结尾省略
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Spacing.posterTitleBandHeight)
                            .background(bandColor)
                            .padding(horizontal = Spacing.posterTitlePaddingH),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = bandTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 海报内标题样式（实验）：标题 + 小标签不再压在海报上，改为卡片外部下方一行
        // 卡内不再有压暗层（posterCaptionScrim 已从本卡片移除，收藏/历史页仍各自保留）
        // 文字色改用主题前景色：卡外是页面底色，白字在浅色模式下会看不见
        if (titleOverlay) {
            PosterCaption(
                title = video.title,
                subtitle = tagLine,
                titleColor = MiuixTheme.colorScheme.onSurface,
                subtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                horizontalPadding = 0.dp,
                topPadding = Spacing.posterTitleVisualGap,
                bottomPadding = 0.dp,
            )
        }
    }
}

/**
 * 海报底部标题压暗渐变（标尺 t：0 = 卡顶，1 = 卡底）：
 * 单层：底边 85% 黑 → 往上到底部一段保持等浓度平台 → 到「卡高 [span]」处归零，上方完全透明。
 * 曲线取 smoothstep 的补（1 - (3q² - 2q³)，q：0 = 卡底，1 = span 处）：
 * 底部是等浓度平台（没有峰值色带），两端斜率都趋零，归零处淡出自然、无横向分界线。
 *
 * @param span 归零位置占卡高的比例：竖卡 0.4；横版宽卡（4:3）0.5 —— 宽卡更矮，
 *             压暗区要往上延伸更多，才能把两行文字都罩住。
 */
internal fun posterCaptionScrim(span: Float = 0.4f): Brush {
    val stops = Array(33) { i ->
        val t = i / 32f
        val q = ((1f - t) / span).coerceIn(0f, 1f)
        val f = 1f - (3f * q * q - 2f * q * q * q)
        t to Color.Black.copy(alpha = 0.85f * f)
    }
    return Brush.verticalGradient(colorStops = stops)
}

/**
 * 标题 + 可选副标题，默认贴在海报左下角（卡内样式）：
 * 左右 12dp、底 10dp；标题 15sp / Medium，副标题 12sp，上距 4dp。
 * 首页 / 收藏 / 历史 / 跨站源搜索共用 —— 样式改动只需改这一处。
 *
 * 移到卡片外部时会传 [titleColor] / [subtitleColor] 与外部内边距：卡外是页面底色，
 * 卡内那套白色文字在浅色模式下会看不见，必须换成主题前景色。
 */
@Composable
fun PosterCaption(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    /** 标题色：卡内默认白色（压在压暗层上）；卡外传 onSurface */
    titleColor: Color = Color.White,
    /** 副标题色：卡内默认 [PosterCaptionText]；卡外传 onSurfaceVariantSummary */
    subtitleColor: Color = PosterCaptionText,
    horizontalPadding: Dp = Spacing.posterCaptionPadding,
    topPadding: Dp = Spacing.posterCaptionPadding,
    bottomPadding: Dp = Spacing.posterCaptionPaddingBottom,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topPadding,
                bottom = bottomPadding,
            ),
    ) {
        Text(
            text = title,
            color = titleColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.posterTagRowTopGap),
            )
        }
    }
}

/**
 * 海报统一渲染入口（首页 / 搜索 / 收藏 / 历史共用）。
 *
 * 封面缺失或加载失败时，按 fongmi `ImgUtil.getTextDrawable` 画「首字色块」占位：
 * 取标题首字，底色取 Material 400 调色板（19 色），与 fongmi 无海报卡片观感一致。
 *
 * @param cover null 表示「还没轮到加载」（历史页错峰渐显）：保持容器底色，不提前闪色块；
 *              空串表示「确实没有封面」：直接画首字色块。
 * @param reloadKey 海报重载代数：变化时重置加载链（remember key），
 *                  收藏页下拉刷新用它把海报重新加载一遍。
 */
@Composable
fun PosterImage(
    title: String,
    cover: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    reloadKey: Any? = null,
) {
    val context = LocalContext.current
    // 请求对象按 cover 缓存：posterModel 内含 @Headers/@Cookie/@Referer 后缀解析（JSONObject 解析），
    // 每次重组都重建等于在滑动中反复解析同一串 URL
    val model = remember(context, cover, reloadKey) { posterModel(context, cover) }
    // 轻量 AsyncImage（替代 SubcomposeAsyncImage：去掉子组合的二次测量开销）；
    // 加载失败叠首字色块兜底（remember key 到 cover：换封面后重置失败态）
    var failed by remember(cover, reloadKey) { mutableStateOf(false) }
    Box(modifier = modifier) {
        // 未轮到揭示：只留卡片底色（历史页首屏错峰渐显用 null 表达这个状态）
        if (cover == null) return@Box
        if (model != null && !failed) {
            AsyncImage(
                model = model,
                contentDescription = title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { failed = false },
                onError = { failed = true },
            )
        }
        // 空地址 / 脏地址解析不出请求 / 加载失败：都回落到首字色块（fongmi 同款行为）
        if (model == null || failed) {
            PosterTextFallback(title)
        }
    }
}

/** fongmi `ColorGenerator.PALETTE_400`：19 色 Material 400 档，颜色值取 MDColor 常量 */
private val POSTER_FALLBACK_PALETTE = intArrayOf(
    0xFFEF5350.toInt(), // Red
    0xFFEC407A.toInt(), // Pink
    0xFFAB47BC.toInt(), // Purple
    0xFF7E57C2.toInt(), // Deep Purple
    0xFF5C6BC0.toInt(), // Indigo
    0xFF42A5F5.toInt(), // Blue
    0xFF29B6F6.toInt(), // Light Blue
    0xFF26C6DA.toInt(), // Cyan
    0xFF26A69A.toInt(), // Teal
    0xFF66BB6A.toInt(), // Green
    0xFF9CCC65.toInt(), // Light Green
    0xFFD4E157.toInt(), // Lime
    0xFFFFEE58.toInt(), // Yellow
    0xFFFFCA28.toInt(), // Amber
    0xFFFFA726.toInt(), // Orange
    0xFFFF7043.toInt(), // Deep Orange
    0xFF8D6E63.toInt(), // Brown
    0xFFBDBDBD.toInt(), // Grey
    0xFF78909C.toInt(), // Blue Grey
)

/**
 * 无海报占位（对齐 fongmi `ImgUtil.getTextDrawable` + `ColorGenerator.get400`）：
 * 直角色块 + 居中白字，字为标题首字（标题为空时取「！」）；
 * 取色 `(首字.hashCode() and MAX_VALUE) % 19` —— 与 fongmi 完全同一套映射，同一部片颜色一致。
 */
@Composable
private fun PosterTextFallback(title: String) {
    val key = title.ifEmpty { "！" }.take(1)
    val color = remember(key) {
        Color(POSTER_FALLBACK_PALETTE[(key.hashCode() and Int.MAX_VALUE) % POSTER_FALLBACK_PALETTE.size])
    }
    // 只有一个纯色 Box + 一次绘制。
    // 原实现是 BoxWithConstraints（SubcomposeLayout）：每张兜底卡都要在测量阶段额外做一次
    // 子组合 + 一次测量，一屏八张就是八次；边滑边重新组合时这部分是主要耗帧点。
    // 现在改成 drawWithCache 里按当前尺寸算一次文本布局（只有尺寸/字号变化才重算），
    // 之后每帧只做一次 drawText，字形的栅格化交给系统的字形缓存。
    // fongmi TextDrawable 的字号规则不变：短边 / 2.5；除掉系统字体缩放，
    // 保证「大字号」设置下色块里的字不会撑爆卡片（它只是图形，不是可读文本）
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color)
            .drawWithCache {
                val fontPx = minOf(size.width, size.height) / 2.5f
                val fontSize = with(density) { (fontPx / density.fontScale).toSp() }
                val layout = measurer.measure(
                    text = key,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                val left = (size.width - layout.size.width) / 2f
                val top = (size.height - layout.size.height) / 2f
                onDrawBehind {
                    drawText(layout, topLeft = Offset(left, top))
                }
            },
    )
}

/**
 * 圆形卡（完全对齐 fongmi `adapter_vod_oval.xml` + `VodOvalHolder`）：
 * 站点声明 `circle:1`（Style.isOval）时整页用它，不用白底卡片、不压暗、不加角标。
 *
 * - 外层 8dp 内边距（fongmi RelativeLayout margin 8dp + image margin 8dp），
 *   所以圆图比同列竖卡的海报窄一档，列数仍与竖卡相同（`Product.getColumn` 只在 isLand 时减列）
 * - 图 1:1 裁成圆形（ShapeableImageView + Vod.Circle），加载中/失败底色沿用卡片占位色
 * - 名字在图正下方居中单行（fongmi mobile 版 14sp、无上距；深色底上是白字，
 *   我们是浅色页面，改用主题 onSurface 保持可读）
 */
@Composable
fun CircleVideoCard(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        // 注意：这里绝不能再套 tvCardEffect(shape = CircleShape) —— 它内部是 .clip(shape)，
        // 会把图下方的标题一起裁进圆里（文字被切成半截）。圆形裁剪与点击/按压/聚焦都下沉到图片那一层。
        modifier = modifier.padding(Spacing.posterOverlayMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .tvCardEffect(onClick = onClick, shape = CircleShape, glow = false),
        ) {
            PosterImage(
                title = video.title,
                cover = video.cover,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = video.title,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.posterTagRowTopGap)
                // 图下的标题区域也要能点：无按压蒙层，点击直接透传到同一个 onClick
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
        )
    }
}

