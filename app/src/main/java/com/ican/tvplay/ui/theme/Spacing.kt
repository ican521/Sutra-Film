package com.ican.tvplay.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.getRoundedCorner

/** 导航栏高度为 0 时的底部兜底间距，避免悬浮元素贴死屏幕底边。 */
private val FloatingBottomFallbackGap = 20.dp

/** 有系统导航栏 / 手势热区时，悬浮元素在热区上缘之外额外留出的间隙（对齐 KernelSU 底栏的 8dp）。 */
private val FloatingBottomInsetGap = 8.dp

/**
 * 底部对齐悬浮元素（弹窗 / 胶囊底栏）距屏幕底边的距离：
 * 有系统导航栏 / 手势热区时取热区高度 + 8dp（与 KernelSU 悬浮底栏一致）；
 * 导航栏高度为 0 时兜底 20dp。
 */
fun floatingDialogBottomGap(navigationBar: Dp): Dp =
    if (navigationBar > 0.dp) navigationBar + FloatingBottomInsetGap else FloatingBottomFallbackGap

/**
 * 全局 UI 间距/圆角规范（所有 Compose 页面强制遵守，禁止硬编码魔法数字）。
 *
 * ## 间距档位表（新增间距只能从下表中挑，不得引入 3dp/5dp/15dp 这类中间值）
 * | 档位 | 用途 | 对应常量 |
 * | ---- | ---- | ---- |
 * | 2dp | 极小元素内部微调（角标上下、分类 Tab 上下） | [categoryTabVertical]、[posterBadgePaddingV] |
 * | 4dp | 小元素内部 / 胶囊内衬 / 横卡文字区上下内衬 / 小标题↔紧邻控件 | [posterTagRowTopGap]、[bottomBarInnerPadding]、[searchWideCardPaddingV]、[titleToValueGap] |
 * | 6dp | 角标级别左右内边距、卡片标题层顶部 | [posterBadgePaddingH]、[posterTitleTopGap] |
 * | 8dp | 相邻元素（标题↔chips 或正文、列表项、胶囊流式排列、叠加层外边距、卡片标题层底部） | [videoTitleContentGap]、[videoTitleToMetaGap]、[dialogItemGap]、[searchChipGap]、[siteListItemGap]、[posterOverlayMargin]、[posterTitleVisualGap]
 * | 10dp | 卡片标题层水平、历史卡片进度条底距（紧贴卡片边） | [posterTitlePaddingH]、[historyProgressBarGap] |
 * | 12dp | 页面骨架次级（页面顶部、板块标题↔内容、横卡文字区内衬） | [pageTop]、[titleContentGap]、[searchWideCardPadding] |
 * | 16dp | 页面骨架主级（页面左右、板块之间、卡片网格、弹窗边距与标题、底栏上下、顶栏组件之间） | [pageHorizontal]、[sectionSpacing]、[cardGapH]、[cardGapV]、[dialogContentMargin]、[dialogTitleGap]、[dialogItemPadding]、[bottomBarGap]、[contentBottomInset]、[topBarItemGap] 等 |
 *
 * 尺寸类（非间距，按内容或控件固定高度取值）：[chipHeight]、[episodeChipHeight]、[circleButton]、[topBarHeight]、[centeredTopBarHeight]、[bottomBarHeight]、[searchWideCardHeight]。
 *
 * ## 其他规则
 * - 页面左右边距统一 [pageHorizontal]（手机/平板均为 16dp）
 * - 页面顶部距状态栏统一 [pageTop]
 * - 大板块之间 [sectionSpacing]；板块标题与内容之间 [titleContentGap]
 * - 卡片网格横向间距 [cardGapH]、纵向间距 [cardGapV]
 * - 全局圆角统一 [corner]（圆形按钮/胶囊保持 CircleShape 不变）
 * - 圆形按钮统一尺寸 [circleButton]
 * - 1.0.79 起全局文字已 Trim 字形上下留白（见 Theme 的 inkTightTypography），布局值即视觉值，不再做额外补偿
 */
object Spacing {
    /** 页面左右内边距（全设备统一） */
    val pageHorizontal = 16.dp

    /** 页面顶部距状态栏的间距（所有页面内容首行与顶栏/搜索栏底部的视觉间距统一 12dp） */
    val pageTop = 12.dp

    /** 大板块之间的间距（今日推荐/分类Tab/视频网格等模块之间） */
    val sectionSpacing = 16.dp

    /**
     * 首页顶部分类Tab与上（搜索栏）/下（内容区）的间距：2dp。
     * 旧版视觉 15dp = 4dp 布局 + 行内居中留白约 11dp；全局文字 Trim 后行盒变矮，
     * 行内留白自动涨到约 13dp，故补 2dp 即回到旧版 15dp 的视觉（Tab 行高固定 42dp，文字居中）。
     */
    val categoryTabVertical = 2.dp

    /** 板块内部标题与下方内容的间距（播放页底部弹窗的大标题间距也用此值） */
    val titleContentGap = 12.dp

    /**
     * 播放页板块标题↔其下方内容（线路/画质/选集/简介的标题→chips 或正文）：8dp。
     * 对齐 fongmi `activity_video.xml`：标题 marginTop 16dp + 内容 marginTop 8dp 的原始口径，
     * 不做字形留白补偿（fongmi 本身不区分「文字对文字」与「文字对 chip」）。
     */
    val videoTitleContentGap = 8.dp

    /**
     * 播放页「视频下缘 → 视频标题行」的行框间距：16dp（fongmi paddingTop 同值）。
     * 不再做字形留白补偿。
     */
    val videoTitleRowTopGap = 16.dp

    /**
     * 播放页「视频标题行 → 下方信息行」的行框间距：8dp（fongmi 逐行 marginTop 8dp）。
     */
    val videoTitleToMetaGap = 8.dp

    /**
     * 底部弹窗（全屏播放页除外）大标题距弹窗顶部 / 距下方内容的间距，上下统一。
     */
    val dialogTitleGap = 16.dp

    /**
     * 底部弹窗内容边距：内容距弹窗左右两侧 = 距弹窗底部 = 本值（固定 16dp，不分手机/平板）。
     * 除全屏播放页外的所有底部弹窗统一引用本常量；播放页弹窗
     * （OptionDialog/SubtitleDialog/EpisodeGridDialog）也复用本值。
     */
    val dialogContentMargin = 16.dp

    /** 底部弹窗距屏幕左右 / 底部的固定边距（底部由 [dialogBottomMargin] 补偿系统导航栏） */
    val dialogOutsideMargin = 16.dp

    /** 底部弹窗列表项内边距（四边统一） */
    val dialogItemPadding = 16.dp

    /** 底部弹窗列表项之间的间距 */
    val dialogItemGap = 8.dp

    /** 选集 chip 高度（四边 [dialogItemPadding] + 单行文字的最小高度）；选集网格分页与弹窗高度按此值换算 */
    val episodeChipHeight = 48.dp

    /** 居中大标题顶栏高度（状态栏以下）：52dp，与首页顶栏收起态总高（Tab 上下 5dp + 42dp）一致 */
    val centeredTopBarHeight = 52.dp

    /** 底部弹窗内并排按钮（取消/确认等）之间的间距 */
    val dialogButtonGap = 16.dp

    /** 网格卡片横向间距（首页/收藏/历史；搜索页用 [searchGridGap]） */
    val cardGapH = 16.dp

    /** 网格卡片纵向间距（首页/收藏/历史；搜索页用 [searchGridGap]） */
    val cardGapV = 16.dp

    /** 追番更新页海报圆角（连续曲率）：板块卡片内的预览小图统一使用 */
    val updateCardCorner = 10.dp

    /**
     * 海报叠加层（左上/右上角标胶囊、编辑删除钮）距海报边缘的外边距：8dp（档位表 8 档）。
     * 胶囊底是绘制出来的，没有字形下沉，布局值即视觉值。
     */
    val posterOverlayMargin = 8.dp

    /** 海报角标内边距（水平） */
    val posterBadgePaddingH = 6.dp

    /** 海报角标内边距（垂直）：4dp（档位表 4 档） */
    val posterBadgePaddingV = 4.dp

    /**
     * 海报底部标题层内边距（水平）：10dp（档位表 10 档）。
     * 汉字左侧字面约 1.3dp、基线下墨迹约 3.1dp，故 水平 10 + 上下 8 才能让墨迹
     * 到左边 ≈ 11.3dp、到底边 ≈ 11.1dp，四边视觉齐平。
     */
    val posterTitlePaddingH = 10.dp

    /**
     * 海报底部标题层底部留白：8dp（档位表 8 档）。
     * 全局文字已 Trim 掉行盒留白，但汉字墨迹仍在基线下约 3dp，故 8dp 布局 ≈ 墨迹离卡片底边 10dp，
     * 与水平 10dp 在视觉上齐平。
     */
    val posterTitleVisualGap = 8.dp

    /**
     * 海报底部标题层顶部留白：6dp（档位表 6 档）。
     * 上方紧邻标签胶囊，胶囊自带 2dp 垂直内衬，留白收得比底部（8dp）更紧，
     * 墨迹距离 ≈ 9.3dp，视觉上标题更贴近上方的标签胶囊。
     */
    val posterTitleTopGap = 6.dp

    /**
     * 播放历史卡片底部播放进度条距卡片底边的距离：10dp（档位表 10 档）。
     * 进度条是绘制元素、没有字形下沉，故布局值即视觉值。
     */
    val historyProgressBarGap = 10.dp

    /** 海报标签行（标题上方胶囊）与上方内容的间距 */
    val posterTagRowTopGap = 4.dp

    /** 小标题与紧邻控件（数值 / 滑杆当前值等）之间：4dp（档位表 4 档） */
    val titleToValueGap = 4.dp

    /**
     * 卡片底部标题行固定高度：32dp（8dp 上衬 + 14sp 文字 + 8dp 下衬，另留 2dp 余量）。
     * 整卡按 7:10 定高后，海报高度 = 卡高 - 该值，保证标题永远一行、卡片比例恒定。
     */
    val posterTitleBandHeight = 32.dp
    /** 海报内标题样式（标题直接压在海报上）的文字块内边距：左右 / 上 10dp */
    val posterCaptionPadding = 10.dp
    /** 文字块底边内边距：比左右小一档（8dp），用来抵消字体行框下方 descent 的空白，使视觉上与左边 10dp 齐平 */
    val posterCaptionPaddingBottom = 8.dp

    /** 浅色模式下卡片外圈投影高度：12dp（只在浅色模式生效，卡片浮起感更强） */
    val cardShadowElevation = 12.dp

    /**
     * 搜索结果页专属网格间距：卡片横向、卡片纵向、左侧站源列表与卡片网格之间的间距统一用本值。
     * 搜索页内容密度高（左站源列表 + 右网格），间距独立于 [cardGapH]/[cardGapV]，不随主网格调整。
     */
    val searchGridGap = 16.dp

    /** 搜索首页历史 / 推荐词条胶囊的流式排列间距（横向、纵向同值） */
    val searchChipGap = 8.dp

    /** 词条胶囊固定高度（上下留白由高度居中产生，左右用 16dp 内边距） */
    val chipHeight = 40.dp

    /** 搜索结果页左侧站源列表的项间距（纵向） */
    val siteListItemGap = 8.dp

    /** 跨站源搜索结果「长条横卡」高度（尺寸类，对齐 fongmi adapter_search 的 128dp 视觉，留 3:4 海报 84×112） */
    val searchWideCardHeight = 112.dp

    /** 跨站源搜索结果「长条横卡」文字区左右内边距（12 档） */
    val searchWideCardPadding = 12.dp

    /** 跨站源搜索结果「长条横卡」文字区上下内边距（4dp：与站源胶囊内的行距感觉一致） */
    val searchWideCardPaddingV = 4.dp

    /** 全局统一圆角（卡片/按钮/输入框/弹窗）；圆形按钮与胶囊用 CircleShape，不适用此值 */
    val corner = 16.dp

    /** 右侧滑出面板（选集/字幕设置侧边栏）外围圆角：只圆左两角，与 miuix 底部弹窗本体 32dp 同值 */
    val sideSheetCorner = 32.dp

    /**
     * miuix 弹窗同款动态圆角：跟随设备屏幕物理圆角，公式与 miuix OverlayDialog 完全一致
     * （getRoundedCorner() − 弹窗外边距 [dialogContentMargin]，钳制 32~48dp），换设备自动适配。
     * 视频卡片等需要与底部弹窗圆角保持一致的组件统一引用本值。
     */
    val dialogDeviceCorner: Dp
        @Composable get() = (getRoundedCorner() - dialogContentMargin).coerceIn(32.dp, 48.dp)

    /** 圆形按钮统一尺寸 */
    val circleButton = 48.dp

    /** 顶栏行高（返回钮 / 搜索栏 / 圆形按钮所在行） */
    val topBarHeight = 48.dp

    /** 顶栏内部组件之间的间距（搜索栏 ↔ 返回钮、站源钮、历史钮等） */
    val topBarItemGap = 16.dp

    /** 首页触底「加载更多」整行高度（三圆点居中，留出与卡片行距相近的呼吸空间） */
    val loadMoreRowHeight = 72.dp

    /** 加载更多指示器圆点直径 */
    val loadMoreDotSize = 7.dp

    /** 加载更多指示器圆点间距 */
    val loadMoreDotGap = 6.dp

    /**
     * 底部内容避让悬浮胶囊导航的高度（保证底部卡片距底栏顶部恰好 [bottomBarGap]）：
     * 胶囊容器高度 [bottomBarHeight] + 胶囊距屏幕底部（按 [floatingDialogBottomGap] 随系统导航栏变化）
     * + 内容与胶囊顶部间距 [bottomBarGap]。与 AppRoot 中底栏定位使用同一规则。
     */
    val bottomBarInset: Dp
        @Composable get() {
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val barBottom = floatingDialogBottomGap(navBottom)
            return barBottom + bottomBarHeight + bottomBarGap
        }

    /** 悬浮胶囊导航距屏幕底部的基础距离（直接跟随系统导航栏 / 手势热区高度） */
    val bottomBarBottom: Dp
        get() = FloatingBottomFallbackGap

    /** 悬浮胶囊导航距屏幕左右边缘的距离（底栏比内容区窄，两侧各留 28dp） */
    val bottomBarHorizontalInset = 28.dp

    /** 悬浮胶囊导航容器高度（可见胶囊高度，含四周 4dp 内边距） */
    val bottomBarHeight = 60.dp

    /** 页面底部内容与悬浮胶囊导航顶部的间距 */
    val bottomBarGap = 16.dp

    /** 悬浮底栏胶囊内部的内边距（内容区上下、指示器四周） */
    val bottomBarInnerPadding = 4.dp

    /** 悬浮底栏内容区高度 = 胶囊高度 - 上下各 4dp 内衬（图标/指示器/玻璃副本层统一 52dp） */
    val bottomBarContentHeight = bottomBarHeight - bottomBarInnerPadding * 2

    /**
     * 无悬浮底栏页面的列表/网格内容底部留白（滚动到底时最后一行与屏幕底部之间）：
     * 搜索结果页的站源列表与卡片网格统一引用本值。
     * 带悬浮底栏的一级页（首页/收藏/历史/设置）底部改用 [bottomBarInset]。
     */
    val contentBottomInset = 16.dp

    /** 选项描边宽度（播放页弹窗选项与选集「更多」选项共用，全局统一） */
    val optionBorder = 1.dp

    // ===== 页面局部尺寸 =====
    // 以下值只服务单一页面/单一组件，语义与上表全局档位不同（或不在档位表内），
    // 因此不复用 [titleContentGap] 等全局常量——避免全局调档时把本页布局带偏。
    // 新增同类值时请加在本段；本文件即间距数值的唯一来源，无需再同步其他文档。

    /** 搜索栏页固定顶栏的上下内衬（状态栏下缘→搜索栏顶、搜索栏底→顶栏底）：16dp，与首页搜索栏一致 */
    val searchBarVerticalGap = 16.dp

    /** 词条胶囊左右内衬（高度由 [chipHeight] 居中产生，故只写水平方向） */
    val chipPaddingH = 16.dp

    /** 追番更新页：板块标题行（标题 + 「x 部」）底部间距 8dp，比全局 [titleContentGap] 紧一档 */
    val updateSectionTitleBottomGap = 8.dp

    /** 追番更新页：板块大卡片底部留白 8dp，与卡片顶部 16dp 内衬在视觉上配平 */
    val updateCardBottomGap = 8.dp

    /** 追番更新页：更新条目行上下内衬 8dp（相邻条目视觉间距 = 两个 8dp，呈连体列表） */
    val updateRowPaddingV = 8.dp

    /** 追番更新页：条目内海报缩略图宽度（3:4 竖版，配合 [updateRowCoverHeight]） */
    val updateRowCoverWidth = 56.dp

    /** 追番更新页：条目内海报缩略图高度，同时是右侧 4 行文字列的对齐高度 */
    val updateRowCoverHeight = 76.dp

    /** 追番更新页：「更新提醒」弹窗内列表的最大高度，超出后列表内部滚动 */
    val updatePopupMaxHeight = 320.dp

    /** 偏好项（miuix 偏好行）内部四边内衬 16dp：标题文字左缘与选项值左缘都对齐此值 */
    val preferenceRowInsideMargin = 16.dp

    /** 偏好项标题右侧预留 96dp：给右侧选项文字留出空间，避免长标题与选项重叠 */
    val preferenceRowTrailingReserve = 96.dp

    /** 设置类卡片（Card 内只有一列开关/说明）的内容四边内衬 16dp */
    val cardInnerPadding = 16.dp

    /** 设置项标题与其下方说明文字之间：8dp（说明段落折行时行间仍走正常行高） */
    val settingSummaryTopGap = 8.dp

    /** 单行横卡（首页「继续观看」类 64dp 列表行）文字区左右内衬 12dp */
    val listRowPaddingH = 12.dp

    /** 单行横卡内「标题 ↔ 副标题（评分/集数）」的上间距 2dp（文字已 Trim，布局值即视觉值） */
    val listRowSubtitleTopGap = 2.dp

    /** 设置项右侧小色点（主题色预览圆点）与箭头之间的间距 6dp */
    val colorDotEndGap = 6.dp

    /** 局域网设备列表的空态/加载态占位区上下内衬 24dp */
    val deviceListEmptyPaddingV = 24.dp

    /** 分段按钮（SegmentedTabs）等宽模式下的段内左右内衬 8dp */
    val segmentedTabPadding = 8.dp

    /**
     * 播放页「视频信息」浮层的上下内衬 12dp。
     * 左右走 cardInnerPadding(16dp)；上下取 12dp 是为了补掉文字行盒自带的
     * 首行/末行空隙（约 2–3dp），让四边的视觉留白接近等宽。
     */
    val infoPanelPaddingV = 12.dp
}

/**
 * 选项描边颜色（选集「更多」选项与播放页功能弹窗选项共用）：
 * 选中用主题色，未选中描 12% 中性色（深色模式白、浅色模式黑）。
 * 播放页功能弹窗仅在深色模式下描边——浅色模式底与选项底色对比已足够；
 * 选集「更多」选项沿用原有「两种模式都描边」的表现。
 */
@Composable
fun optionBorderColor(selected: Boolean): Color = when {
    selected -> MiuixTheme.colorScheme.primary
    LocalDarkTheme.current -> Color.White.copy(alpha = 0.12f)
    else -> Color.Black.copy(alpha = 0.12f)
}
