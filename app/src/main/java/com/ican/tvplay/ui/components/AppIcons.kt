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

    /**
     * 由 Miuix 0.9.5 官方 VariableSymbol（Base91 编码 TrueType 轮廓 + gvar 变重数据）
     * 按官方算法离线解码得到的静态字形，wght=330（Regular）。
     * 视口 1330×1330 即官方 em 框，24dp 尺寸下与官方 toImageVector() 渲染一致。
     * 项目 miuix 停留在 0.9.4，0.9.5 图标以静态矢量搬运，不升级整包依赖。
     */
    private fun symbolVector(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 1330f,
            viewportHeight = 1330f,
        ).addPath(
            pathData = addPathNodes(pathData),
            pathFillType = PathFillType.NonZero,
            fill = SolidColor(Color.Black),
        ).build()

    val Home: ImageVector = vector(
        "home",
        "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z",
    )

    /** 底栏首页未选中态（镂空房子）：Miuix 0.9.5 官方 Symbol.Home 静态矢量 */
    val HomeOutline: ImageVector = symbolVector(
        "home_outline",
        "M1007,515 Q1037,541 1050.5,569.5 Q1064,598 1064,638 L1064,999 Q1064,1038 1043.5,1058.5 " +
            "Q1023,1079 984,1079 L837,1079 L836,864 Q836,810 799,772 Q762,734 703,734 L627,734 " +
            "Q568,734 531,772 Q494,810 494,864 L493,1079 L346,1079 Q307,1079 286.5,1058.5 " +
            "Q266,1038 266,999 L266,638 Q266,598 279.5,569.5 Q293,541 323,515 L614,272 " +
            "Q640,251 665.5,251 Q691,251 716,272 Z M778,217 Q722,170 665,170 Q608,170 552,217 " +
            "L275,448 Q227,489 205.5,535 Q184,581 184,644 L184,991 Q184,1074 228,1117.5 " +
            "Q272,1161 354,1161 L475,1161 Q524,1161 549.5,1135.5 Q575,1110 575,1061 L575,870 " +
            "Q575,844 589,830 Q603,816 629,816 L701,816 Q727,816 741,830 Q755,844 755,870 " +
            "L755,1061 Q755,1110 780.5,1135.5 Q806,1161 855,1161 L971,1161 Q1056,1161 1101,1116 " +
            "Q1146,1071 1146,986 L1146,644 Q1146,581 1124.5,535 Q1103,489 1055,448 Z",
    )

    /** 底栏首页选中态（实心房子）：Miuix 0.9.5 官方 Symbol.HomeFill 静态矢量 */
    val HomeFill: ImageVector = symbolVector(
        "home_fill",
        "M1125,636 Q1125,585 1107.5,547.5 Q1090,510 1051,477 L751,225 Q708,189 665,189 " +
            "Q622,189 579,225 L279,477 Q240,510 222.5,547.5 Q205,585 205,636 L205,1011 " +
            "Q205,1074 238.5,1107.5 Q272,1141 335,1141 L473,1141 Q499,1141 513.5,1127 " +
            "Q528,1113 528,1086 L528,884 Q528,833 555,806.5 Q582,780 632,780 L698,780 " +
            "Q748,780 775,806.5 Q802,833 802,884 L802,1086 Q802,1113 816.5,1127 " +
            "Q831,1141 857,1141 L995,1141 Q1058,1141 1091.5,1108 Q1125,1075 1125,1011 Z",
    )

    /** 底栏历史（时钟）未选中态：Miuix 0.9.5 官方 Symbol.Clock 静态矢量 */
    val HistoryOutline: ImageVector = symbolVector(
        "history_outline",
        "M652,335 Q638,335 630,342.5 Q622,350 622,365 L622,694 Q622,709 630,716.5 " +
            "Q638,724 652,724 L925,724 Q939,724 947,716 Q955,708 955,694 L955,669 " +
            "Q955,655 947,647 Q939,639 925,639 L708,639 L708,365 Q708,351 700,343 " +
            "Q692,335 678,335 Z M665,1175 Q804,1175 921,1106.5 Q1038,1038 1106.5,921 " +
            "Q1175,804 1175,665 Q1175,526 1106.5,409 Q1038,292 921,223 Q804,154 665,154 " +
            "Q526,154 409,223 Q292,292 223,409 Q154,526 154,665 Q154,804 223,921 " +
            "Q292,1038 409,1106.5 Q526,1175 665,1175 Z M665,1090 Q549,1090 451.5,1033 " +
            "Q354,976 297,878.5 Q240,781 240,665 Q240,549 297,451.5 Q354,354 451.5,297 " +
            "Q549,240 665,240 Q780,240 877.5,297 Q975,354 1032.5,451.5 Q1090,549 1090,665 " +
            "Q1090,781 1032.5,878.5 Q975,976 877.5,1033 Q780,1090 665,1090 Z",
    )

    /** 底栏历史（时钟）选中态（实心圆盘挖空指针）：Miuix 0.9.5 官方 Symbol.ClockFill 静态矢量 */
    val HistoryFill: ImageVector = symbolVector(
        "history_fill",
        "M665,1164 Q801,1164 915.5,1097 Q1030,1030 1097,915.5 Q1164,801 1164,665 " +
            "Q1164,530 1097,415 Q1030,300 915.5,233 Q801,166 665,166 Q529,166 414.5,233 " +
            "Q300,300 233,415 Q166,530 166,665 Q166,801 233,915.5 Q300,1030 414.5,1097 " +
            "Q529,1164 665,1164 Z M655,698 Q641,698 636.5,690 Q632,682 632,664 L632,333 " +
            "Q632,321 637.5,316 Q643,311 656,311 L674,311 Q687,311 692.5,316 Q698,321 698,333 " +
            "L698,631 L926,631 Q937,631 942.5,637 Q948,643 948,652 L948,677 Q948,686 942.5,692 " +
            "Q937,698 926,698 Z",
    )

    /** 底栏「我的」（合并模式）未选中态（镂空人形）：Miuix 0.9.5 官方 Symbol.Contacts 静态矢量 */
    val ContactsOutline: ImageVector = symbolVector(
        "contacts_outline",
        "M1031,1170 Q1070,1170 1087,1168.5 Q1104,1167 1116,1161 Q1140,1148 1150,1125 " +
            "Q1156,1113 1157.5,1096.5 Q1159,1080 1159,1040 Q1159,989 1157.5,966.5 Q1156,944 1148,923 " +
            "Q1141,903 1125,880.5 Q1109,858 1092,845 Q1075,831 1058,823.5 Q1041,816 1005,804 " +
            "Q839,748 665,748 Q490,748 325,804 Q288,816 271,823.5 Q254,831 237,845 Q220,859 204,881 " +
            "Q188,903 181,923 Q173,944 171.5,966.5 Q170,989 170,1040 Q170,1080 171.5,1096.5 " +
            "Q173,1113 179,1125 Q189,1148 213,1161 Q225,1167 242,1168.5 Q259,1170 298,1170 Z " +
            "M286,1084 Q266,1084 260.5,1079 Q255,1074 255,1054 L255,1030 Q255,998 256,983.5 " +
            "Q257,969 262,956 Q267,945 274.5,933.5 Q282,922 291,915 Q302,906 314,900 Q326,894 349,887 " +
            "Q494,833 655,833 Q742,833 825,849 Q908,865 984,895 L994,899 Q1026,912 1039,924 " +
            "Q1059,942 1067,966 Q1072,978 1073,992 Q1074,1006 1074,1037 L1074,1054 Q1074,1074 1068.5,1079 " +
            "Q1063,1084 1043,1084 Z M665,681 Q732,681 789,647.5 Q846,614 879.5,557 Q913,500 913,433 " +
            "Q913,366 879.5,308.5 Q846,251 789,217.5 Q732,184 665,184 Q597,184 540,217.5 " +
            "Q483,251 449.5,308.5 Q416,366 416,433 Q416,500 449.5,557 Q483,614 540,647.5 " +
            "Q597,681 665,681 Z M665,596 Q621,596 583,574 Q545,552 523,514.5 Q501,477 501,433 " +
            "Q501,389 523,351.5 Q545,314 583,292 Q621,270 665,270 Q709,270 746.5,292 Q784,314 806,351.5 " +
            "Q828,389 828,433 Q828,477 806,514.5 Q784,552 746.5,574 Q709,596 665,596 Z",
    )

    /** 底栏「我的」（合并模式）选中态（实心人形）：Miuix 0.9.5 官方 Symbol.ContactsFill 静态矢量 */
    val ContactsFill: ImageVector = symbolVector(
        "contacts_fill",
        "M666,696 Q734,696 792,662.5 Q850,629 883.5,571 Q917,513 917,445 Q917,377 883.5,319 " +
            "Q850,261 792,227.5 Q734,194 666,194 Q598,194 540,227.5 Q482,261 448.5,319 " +
            "Q415,377 415,445 Q415,513 448.5,571 Q482,629 540,662.5 Q598,696 666,696 Z " +
            "M214,1155 Q223,1160 243.5,1162 Q264,1164 299,1164 L1031,1164 Q1070,1164 1088,1162 " +
            "Q1106,1160 1116,1155 Q1140,1142 1151,1120 Q1156,1110 1158,1095.5 Q1160,1081 1160,1048 " +
            "Q1160,996 1158,970.5 Q1156,945 1150,929 Q1138,891 1092,853 Q1075,840 1050.5,826.5 " +
            "Q1026,813 1005,806 Q918,776 838,763.5 Q758,751 665,751 Q574,751 491.5,764.5 " +
            "Q409,778 325,806 Q302,814 278,827 Q254,840 238,853 Q213,874 199.5,891.5 Q186,909 180,929 " +
            "Q175,945 172.5,974 Q170,1003 170,1048 Q170,1085 171.5,1097.5 Q173,1110 179,1120 " +
            "Q192,1144 214,1155 Z",
    )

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

    // 收藏爱心（实心）：保留 Miuix 0.9.4 Normal 字重，不换 0.9.5 Symbol.FavoritesFill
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

    // 空心爱心：保留 Miuix 0.9.4 Normal 字重，不换 0.9.5 Symbol.Favorites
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
