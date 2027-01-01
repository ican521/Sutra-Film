package com.ican.tvplay.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.theme.BrandBlue
import com.ican.tvplay.ui.theme.BrightnessOrange
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.ListView

/**
 * 图标集合：大部分手写矢量路径（不依赖 material-icons / Leanback），
 * 收藏爱心使用 MiuixIcons.Normal（澎湃OS 风格）。
 */
object AppIcons {

    private fun vector(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(pathData),
            fill = SolidColor(Color.Black),
        ).build()

    val Home: ImageVector = vector(
        "home",
        "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z",
    )

    /**
     * ColorOS 17底栏首页未选中态（镂空房子）：与悬浮胶囊/普通样式用的实心
     * MiuixIcons.Regular.Home 同一轮廓，仅描边 1.4dp 圆角，选中态仍用原实心图标
     */
    val HomeOutline: ImageVector = ImageVector.Builder(
        name = "home_outline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M2.243,10.404 C2.125,10.848,2.125,11.328,2.125,12.286 L2.125,17.205 " +
                "C2.125,18.883,2.125,19.722,2.451,20.363 C2.738,20.927,3.196,21.386,3.761,21.673 " +
                "C4.402,22,5.241,22,6.919,22 L7.164,22 C7.836,22,8.171,22,8.428,21.869 " +
                "C8.653,21.754,8.836,21.571,8.951,21.346 C9.082,21.089,9.082,20.754,9.082,20.082 " +
                "L9.082,17.57 C9.082,15.959,10.388,14.653,11.999,14.653 C13.609,14.653,14.915,15.959,14.915,17.57 " +
                "L14.915,20.082 C14.915,20.754,14.915,21.089,15.047,21.346 C15.161,21.571,15.345,21.754,15.57,21.869 " +
                "C15.826,22,16.162,22,16.833,22 L17.08,22 C18.758,22,19.597,22,20.238,21.673 " +
                "C20.802,21.386,21.261,20.927,21.548,20.363 C21.875,19.722,21.875,18.883,21.875,17.205 " +
                "L21.875,12.286 C21.875,11.327,21.875,10.848,21.756,10.404 C21.65,10.01,21.476,9.638,21.243,9.303 " +
                "C20.979,8.926,20.611,8.619,19.877,8.002 L14.055,3.114 C13.324,2.501,12.959,2.194,12.55,2.078 " +
                "C12.19,1.974,11.808,1.974,11.449,2.078 C11.04,2.194,10.675,2.501,9.944,3.114 " +
                "L4.122,8.002 C3.387,8.619,3.02,8.926,2.756,9.303 C2.523,9.638,2.349,10.01,2.243,10.404",
        ),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.4f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    /**
     * ColorOS 17底栏历史选中态（实心时钟）：COUI `COUIIcons.Recent` 同款外圆实心，
     * 指针用 EvenOdd 挖空露出底色；未选中态直接用 COUI 原生镂空时钟
     */
    val HistoryFill: ImageVector = ImageVector.Builder(
        name = "history_fill",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M12,1.3C6.09,1.3 1.3,6.09 1.3,12C1.3,17.909 6.09,22.7 12,22.7" +
                "C17.909,22.7 22.7,17.909 22.7,12C22.7,6.09 17.909,1.3 12,1.3Z" +
                "M12,5.611C12.335,5.611 12.611,5.875 12.627,6.211L12.867,11.542L15.973,14.977" +
                "C16.199,15.227 16.189,15.609 15.952,15.847C15.714,16.084 15.332,16.094 15.082,15.869" +
                "L11.274,12.426C11.164,12.325 11.104,12.181 11.11,12.032L11.373,6.211" +
                "C11.388,5.875 11.664,5.611 12,5.611Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()

    /**
     * ColorOS 17底栏「我的」（合并模式）选中态（实心人形）：COUI `COUIIcons.Contacts`
     * 同路径填充 + 1.4dp 描边，让外沿对齐原镂空人形的描边外边界；未选中态直接用 COUI 原生 Contacts
     */
    val ContactsFill: ImageVector = ImageVector.Builder(
        name = "contacts_fill",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M20.938,19.998L19.868,16.786C19.32,15.139 17.508,13.998 15.441,13.998H8.551" +
                "C6.484,13.998 4.672,15.139 4.124,16.786L3.055,19.998H20.938ZM" +
                "M11.996,10.65C14.012,10.65 15.646,9.015 15.646,7C15.646,4.984 14.012,3.35 11.996,3.35" +
                "C9.98,3.35 8.346,4.984 8.346,7C8.346,9.015 9.98,10.65 11.996,10.65Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.4f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    val Search: ImageVector = vector(
        "search",
        "M15.5 14h-.79l-.28-.27a6.5 6.5 0 1 0-.7.7l.27.28v.79l5 4.99L20.49 19z" +
            "M9.5 14A4.5 4.5 0 1 1 14 9.5 4.5 4.5 0 0 1 9.5 14z",
    )

    /** 搜索结果卡片切换：竖版海报网格（四宫格示意） */
    val GridView: ImageVector = vector(
        "grid_view",
        "M3 3h8.5v8.5h-8.5zM12.5 3h8.5v8.5h-8.5zM3 12.5h8.5v8.5h-8.5zM12.5 12.5h8.5v8.5h-8.5z",
    )

    /** 搜索结果卡片切换：长条横卡（与四宫格同外轮廓，改用两条横缝三等分） */
    val WideCardView: ImageVector = vector(
        "wide_card_view",
        "M3 3h18v5.333h-18z" +
            "M3 9.333h18v5.334h-18z" +
            "M3 15.667h18v5.333h-18z",
    )

    // 收藏爱心（澎湃OS MIUIX Normal 粗细）
    val Favorite: ImageVector = MiuixIcons.Normal.FavoritesFill

    /**
     * 底栏「我的」入口（收藏 + 历史合并页专用）：澎湃OS 官方清单图标，
     * 与 [Favorite] 同为 Normal 字重，底栏三枚图标的线重才一致
     */
    val Mine: ImageVector = MiuixIcons.Normal.ListView

    val History: ImageVector = vector(
        "history",
        "M13 3a9 9 0 0 0-9 9H1l3.99 4.01L9 12H6a7 7 0 1 1 7 7c-1.93 0-3.68-.79-4.94-2.06" +
            "l-1.42 1.42A8.95 8.95 0 0 0 13 21a9 9 0 0 0 0-18z" +
            "M12 8v5l4.28 2.54.72-1.21-3.5-2.08V8z",
    )

    val Settings: ImageVector = vector(
        "settings",
        "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61" +
            "l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54" +
            "a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54" +
            "c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87" +
            "c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58" +
            "a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96" +
            "c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41" +
            "l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32" +
            "c.12-.22.07-.47-.12-.61z" +
            "M12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z",
    )

    val Play: ImageVector = vector("play", "M8 5v14l11-7z")

    // 文件夹图标（网盘目录行）
    val Folder: ImageVector = vector(
        "folder",
        "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8z",
    )

    // 视频文件图标（网盘文件行）
    val Movie: ImageVector = vector(
        "movie",
        "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4z",
    )

    val Pause: ImageVector = vector(
        "pause",
        "M6 19h4V5H6z M14 5v14h4V5z",
    )

    // 预览小窗暂停：双竖条由 4dp 收窄到 3dp，视觉重量与播放三角更接近
    val PauseNarrow: ImageVector = vector(
        "pause_narrow",
        "M6.5 19h3V5h-3z M14.5 5v14h3V5z",
    )

    val Check: ImageVector = vector(
        "check",
        "M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z",
    )

    // 上下箭头（unfold_more）：设置项右侧的下拉选择指示
    val Unfold: ImageVector = vector(
        "unfold",
        "M12 5.83 15.17 9l1.41-1.41L12 3 7.41 7.59 8.83 9 12 5.83zm0 12.34L8.83 15l-1.41 1.41L12 21l4.59-4.59L15.17 15 12 18.17z",
    )

    val Close: ImageVector = vector(
        "close",
        "M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 " +
            "17.59 19 19 17.59 13.41 12z",
    )

    val Delete: ImageVector = vector(
        "delete",
        "M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6z" +
            "M19 4h-3.5l-1-1h-5l-1 1H5v2h14z",
    )

    val Star: ImageVector = vector(
        "star",
        "M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z",
    )

    val Site: ImageVector = vector(
        "site",
        "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 " +
            "11.99 2zm6.93 6h-2.95c-.32-1.25-.78-2.45-1.38-3.56 1.84.63 3.37 1.91 4.33 " +
            "3.56zM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 " +
            "1.91-3.96zM4.26 14C4.1 13.36 4 12.69 4 12s.1-1.36.26-2h3.38c-.08.66-.14 " +
            "1.32-.14 2 0 .68.06 1.34.14 2H4.26zm.82 2h2.95c.32 1.25.78 2.45 1.38 " +
            "3.56-1.84-.63-3.37-1.9-4.33-3.56zm2.95-8H5.08c.96-1.66 2.49-2.93 " +
            "4.33-3.56C8.81 5.55 8.35 6.75 8.03 8zM12 19.96c-.83-1.2-1.48-2.53-1.91-3.96" +
            "h3.82c-.43 1.43-1.08 2.76-1.91 3.96zM14.34 14H9.66c-.09-.66-.16-1.32-.16-2 " +
            "0-.68.07-1.35.16-2h4.68c.09.65.16 1.32.16 2 0 .68-.07 1.34-.16 2zm.25 " +
            "5.56c.6-1.11 1.06-2.31 1.38-3.56h2.95c-.96 1.65-2.49 2.93-4.33 " +
            "3.56zM16.36 14c.08-.66.14-1.32.14-2 0-.68-.06-1.34-.14-2h3.38c.16.64.26 " +
            "1.31.26 2s-.1 1.36-.26 2h-3.38z",
    )

    // 空心爱心（澎湃OS MIUIX Normal 粗细）
    val FavoriteBorder: ImageVector = MiuixIcons.Normal.Favorites

    // ---- 播放器控制 ----

    val Speed: ImageVector = vector(
        "speed",
        "M20.38 8.57l-1.23 1.85a8 8 0 0 1-.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85-1.23" +
            "A10 10 0 0 0 3.35 19a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74-1 10 10 0 0 0-.27-10.43" +
            "zm-9.79 6.84a2 2 0 0 0 2.83 0l5.66-8.49-8.49 5.66a2 2 0 0 0 0 2.83z",
    )

    val AspectRatio: ImageVector = vector(
        "aspect_ratio",
        "M19 12h-2v3h-3v2h5zM7 9h3V7H5v5h2zm14-6H3a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h18" +
            "a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm0 16.01H3V4.99h18z",
    )

    val Memory: ImageVector = vector(
        "memory",
        "M15 9H9v6h6zm-2 4h-2v-2h2zm8-2V9h-2V7a2 2 0 0 0-2-2h-2V3h-2v2h-2V3H9v2H7a2 2 0 0 " +
            "0-2 2v2H3v2h2v2H3v2h2v2a2 2 0 0 0 2 2h2v2h2v-2h2v2h2v-2h2a2 2 0 0 0 2-2v-2h2v-2h-2v-2z" +
            "m-4 6H7V7h10z",
    )

    val Buffer: ImageVector = vector(
        "buffer",
        "M4 6h16v2H4zm0 5h16v2H4zm0 5h16v2H4z",
    )

    val AudioTrack: ImageVector = vector(
        "audio_track",
        "M12 3v10.55A4 4 0 1 0 14 17V7h4V3z",
    )

    val Subtitle: ImageVector = vector(
        "subtitle",
        "M20 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zM4 12h4v2H4z" +
            "m14 6H4v-2h14zm6-4h-4v-2h4zm0 4h-4v-2h4z",
    )

    // ---- FongMi 播放器控制 ----

    // 照搬 fongmi mobile/drawable/ic_control_cast.xml（Chromecast 标准投屏图标）
    val Cast: ImageVector = vector(
        "cast",
        "M21 3L3 3c-1.1 0 -2 0.9 -2 2v3h2L3 5h18v14h-7v2h7c1.1 0 2 -0.9 2 -2L23 5c0 -1.1 -0.9 -2 -2 -2z" +
            "M1 18v3h3c0 -1.66 -1.34 -3 -3 -3z" +
            "M1 14v2c2.76 0 5 2.24 5 5h2c0 -3.87 -3.13 -7 -7 -7z" +
            "M1 10v2c4.97 0 9 4.03 9 9h2c0 -6.08 -4.93 -11 -11 -11z",
    )

    // 照搬 fongmi mobile/res/drawable/ic_control_info.xml（描边圆环 + i，线条风格与返回键一致）
    val Info: ImageVector = vector(
        "info",
        "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
            "M12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z",
    )

    val Fullscreen: ImageVector = vector(
        "fullscreen",
        "M7 14H5v5h5v-2H7zm-2-4h2V7h3V5H5zm12 7h-3v2h5v-5h-2zM14 5v2h3v3h2V5z",
    )

    val Lock: ImageVector = vector(
        "lock",
        "M18 8h-1V6a5 5 0 0 0-10 0v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2zm-6 9a2 2 0 1 1 0-4 2 2 0 0 1 0 4zm3-9H9V6a3 3 0 0 1 6 0z",
    )

    val LockOpen: ImageVector = vector(
        "lock_open",
        // 整体上移 1（盒体 y 8..22，与 Lock 完全一致），锁孔保持在 y 13..17，消除锁定/解锁切换时的上下跳动
        "M12 1a5 5 0 0 0-5 5h2a3 3 0 1 1 6 0v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2h-1V6a5 5 0 0 0-5-5zm0 16a2 2 0 1 1 0-4 2 2 0 0 1 0 4z",
    )

    val Refresh: ImageVector = vector(
        "refresh",
        "M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08" +
            "A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4z",
    )

    val Loop: ImageVector = vector(
        "loop",
        "M12 4V1L8 5l4 4V6a6 6 0 0 1 6 6 6 6 0 0 1-6 6 6 6 0 0 1-6-6H4a8 8 0 0 0 8 8 8 8 0 0 0 8-8 8 8 0 0 0-8-8z",
    )

    val SkipPrev: ImageVector = vector(
        "skip_prev",
        "M6 6h2v12H6zm3.5 6 8.5 6.5V5.5z",
    )

    val SkipNext: ImageVector = vector(
        "skip_next",
        "M6 18l8.5-6L6 6v12zM16 6v12h2V6z",
    )

    // Material 标准 fast_rewind：两个三角均朝左
    val Rewind: ImageVector = vector(
        "rewind",
        "M11 18V6l-8.5 6 8.5 6zm.5-6l8.5 6V6l-8.5 6z",
    )

    // Material 标准 fast_forward：两个三角均朝右
    val Forward: ImageVector = vector(
        "forward",
        "M4 18l8.5-6L4 6v12zm9.5-12v12l8.5-6-8.5-6z",
    )

    // 云同步图标（收藏上传/下载同步）
    val CloudSync: ImageVector = vector(
        "cloud_sync",
        "M19.35 10.04A7.49 7.49 0 0 0 12 4C9.11 4 6.6 5.64 5.35 8.04A5.994 5.994 0 0 0 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM10 17l-3.5-3.5L8.5 11.5l1.5 1.5 3-3 1.5 1.5L10 17zm6.5-7h-2v2h3v-2h-3z",
    )

    // 电视图标（收藏同步设备列表 type=0，fongmi ic_cast_tv）
    val Tv: ImageVector = vector(
        "tv",
        "M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z",
    )

    // 手机图标（收藏同步设备列表 type=1，fongmi ic_cast_phone）
    val Phone: ImageVector = vector(
        "phone",
        "M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z",
    )

    // 澎湃OS 亮度图标（橙色实心圆 + 8 道短光芒，手写路径复刻系统控制中心样式）
    // 坐标已按 1.13 倍预缩放（围绕视口中心），让光芒末端撑满 20dp 图标外接圆
    val MiuBrightness: ImageVector = ImageVector.Builder(
        name = "miu_brightness",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes("M12 8.04a3.96 3.96 0 1 0 0 7.92 3.96 3.96 0 1 0 0-7.92z"),
        fill = SolidColor(BrightnessOrange),
    ).addPath(
        pathData = addPathNodes(
            "M12 3.64V1.38M12 20.36V22.62M3.64 12H1.38M20.36 12H22.62" +
                "M6.09 6.09L4.49 4.49M17.91 17.91l1.6 1.6" +
                "M6.09 17.91l-1.6 1.6M17.91 6.09l1.6-1.6",
        ),
        stroke = SolidColor(BrightnessOrange),
        strokeLineWidth = 2.37f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    // 澎湃OS 音量图标（蓝色喇叭 + 两道圆弧声波，手写路径复刻系统控制中心样式）
    // 坐标已按 1.18 倍预缩放（围绕视口中心），让喇叭与声波撑满 20dp 图标外接圆
    val MiuVolume: ImageVector = ImageVector.Builder(
        name = "miu_volume",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M6.81 8.46H3.03C2.12 8.46 1.38 9.2 1.38 10.11v3.78c0 .909.743 1.652 1.652 1.652" +
                "h3.78l4.77 4.28c.743.661 1.888.142 1.888-.838V5.01" +
                "c0-.979-1.145-1.499-1.888-.838L6.81 8.46z",
        ),
        fill = SolidColor(BrandBlue),
    ).addPath(
        pathData = addPathNodes("M16.25 8.7a4.25 4.25 0 0 1 0 6.6M19.55 5.63a8.73 8.73 0 0 1 0 12.74"),
        stroke = SolidColor(BrandBlue),
        strokeLineWidth = 2.36f,
        strokeLineCap = StrokeCap.Round,
    ).build()
}
