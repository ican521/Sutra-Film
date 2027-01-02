package com.ican.tvplay.player

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Point
import android.os.Build
import android.media.AudioManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TabRowDefaults
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import coil3.asDrawable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.State
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import io.github.suqi8.coui.kmp.basic.IntentSliderPlaybackState
import io.github.suqi8.coui.kmp.basic.Slider
import io.github.suqi8.coui.kmp.basic.SliderDefaults
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import com.ican.tvplay.data.BACKGROUND_OFF
import com.ican.tvplay.data.EpisodeNumber
import com.ican.tvplay.data.SettingsRepository
import com.ican.tvplay.data.BACKGROUND_ON
import com.ican.tvplay.data.SUBTITLE_MAX_POSITION
import com.ican.tvplay.data.SUBTITLE_MAX_SCALE
import com.ican.tvplay.data.SUBTITLE_MIN_POSITION
import com.ican.tvplay.data.SUBTITLE_MIN_SCALE
import com.ican.tvplay.data.SUBTITLE_OFFSET_MAX_MS
import com.ican.tvplay.data.SUBTITLE_OFFSET_STEP_MS
import com.ican.tvplay.data.local.FavoriteEntity
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.data.local.upsertKeepingCover
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.remote.SegmentCache
import com.ican.tvplay.player.core.PlaybackCache
import com.ican.tvplay.player.core.PlaybackService
import com.ican.tvplay.player.core.PlaySourceCache
import com.ican.tvplay.player.core.PlaybackAction
import com.ican.tvplay.player.core.PlaybackIntent
import com.ican.tvplay.player.core.PlaySpec
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.player.core.SubItem
import com.ican.tvplay.player.core.SubtitleStyle
import com.ican.tvplay.player.music.LyricLine
import com.ican.tvplay.player.music.MusicLrc
import com.ican.tvplay.player.music.MusicPlayMode
import com.ican.tvplay.player.music.MusicPlayerHost
import com.ican.tvplay.player.music.looksLikeAudioUrl
import com.ican.tvplay.player.music.looksLikeVideoUrl
import com.ican.tvplay.player.music.lyricFromSubs
import com.ican.tvplay.player.core.MediaItemFactory
import com.ican.tvplay.player.cast.CastSheet
import com.ican.tvplay.player.cast.CastVideo
import com.ican.tvplay.ui.appContainer
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.ArcStretchSpinner
import com.ican.tvplay.ui.components.CouiBottomSheetDialog
import com.ican.tvplay.ui.components.couiCardClip
import com.ican.tvplay.ui.components.couiCardShape
import com.ican.tvplay.ui.components.couiCardSurface
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.components.siteShortName
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.coui.CouiBackButton
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.components.CouiDialogTheme
import com.ican.tvplay.ui.components.PlainSegmentSelector
import io.github.suqi8.coui.kmp.basic.SegmentButtonColors
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.ChevronBackward
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import com.ican.tvplay.ui.theme.BrandPink
import com.ican.tvplay.ui.theme.DarkDialogRow
import com.ican.tvplay.ui.theme.DarkDialogRowText
import com.ican.tvplay.ui.theme.DarkOnSurface
import com.ican.tvplay.ui.theme.DarkOnSurfaceMuted
import com.ican.tvplay.ui.theme.DarkSurfaceVariant
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.chipTintedFill
import com.ican.tvplay.ui.theme.chipTintedText
import com.ican.tvplay.ui.theme.playerDarkMiuixColors
import com.ican.tvplay.ui.theme.sideSheetScrimBrush
import com.ican.tvplay.ui.theme.SideSheetActionTextAlpha
import com.ican.tvplay.ui.theme.SideSheetFillAlpha
import com.ican.tvplay.ui.theme.SideSheetMutedTextAlpha
import com.ican.tvplay.ui.theme.SideSheetSectionTextAlpha
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.util.ContinueFrameStore
import com.ican.tvplay.ui.theme.SquircleShape
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/** 等待画中画→全屏放大动画收敛（替代固定 delay）。
 *  系统 PiP→全屏放大动画时长不固定（负载高时会超过 900ms），固定延时会在动画未结束时
 *  把根底色提前翻回浅色，窗口底部最后 1px 仍由根底色绘制，露出 #F9F9F9 白色闪条。
 *  改为轮询 decorView 尺寸：连续 3 帧铺满物理屏（容 2px 舍入误差）即视为动画收敛并返回；
 *  带 2s 超时兜底，极端情况下也不会卡住过渡。 */
private suspend fun waitForPipExpansion(activity: Activity) {
    val decorView = activity.window.decorView
    val fullW: Int
    val fullH: Int
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = activity.windowManager.maximumWindowMetrics.bounds
        fullW = bounds.width()
        fullH = bounds.height()
    } else {
        val point = Point()
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay.getRealSize(point)
        fullW = point.x
        fullH = point.y
    }
    var lastW = -1
    var lastH = -1
    var stable = 0
    val start = SystemClock.elapsedRealtime()
    while (true) {
        val w = decorView.width
        val h = decorView.height
        val reachedFull = w >= fullW - 2 && h >= fullH - 2
        stable = if (reachedFull && w == lastW && h == lastH) stable + 1 else 0
        lastW = w
        lastH = h
        if (stable >= 3) break
        if (SystemClock.elapsedRealtime() - start > 2000) break // 兜底
        delay(16)
    }
}

/** 音乐源待判定的中性加载过渡：底色跟深浅主题（浅色纯白 / 深色黑底），转圈用主题前景色 */
@Composable
private fun NeutralLoadingTransition() {
    val dark = LocalDarkTheme.current
    Box(
        modifier = Modifier.fillMaxSize().background(if (dark) Color.Black else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        ArcStretchSpinner(size = 36.dp, strokeWidth = 3.dp)
    }
}

/**
 * FongMi 风格播放界面：
 * - 默认模式（竖屏）：顶部 16:9 视频区 + 下方可滚动详情信息流（标题/线路/选集/简介）
 * - 全屏模式：点击全屏按钮进入横屏全屏，视频占满屏幕 + 叠加控制层
 */
@Composable
fun PlayerScreen(
    videoId: String,
    startEpisode: Int,
    startFlag: String = "",
    preInitialized: Boolean = false,
    /** 追番更新入口：仅在「这部片没有任何历史记录」时从 [startEpisode] 开播；有历史则与历史页同口径续播 */
    forceStart: Boolean = false,
    /** 卡片标题提示：详情接口 vod_name 为空时（如爱刷频道卡）用它兜底标题行 */
    titleHint: String = "",
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val container = appContainer()
    val scope = rememberCoroutineScope()

    // 添加字幕：直接调起原生文件管理器（AOSP DocumentsUI），fongmi 同款 Intent
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val uri = data?.data
        if (uri != null) {
            // 持久化读取权限：addSubtitle 会重新 prepare 播放器，若不持久化则无法再次读取该 Uri
            val flags = data.flags
            if (flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            val name = runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "外挂字幕"
            // 按文件名扩展名猜 mime，避免 content:// Uri 的 path 无扩展名导致解析失败
            val mime = MediaItemFactory.guessSubtitleMime(name)
            Players.addSubtitle(SubItem(name = name, url = uri.toString(), mimeType = mime))
        }
    }
    val launchSubtitlePicker = {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_MIME_TYPES, SUBTITLE_MIME_TYPES)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            .putExtra("android.content.extra.SHOW_ADVANCED", true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        // 直接指定原生 DocumentsUI 的 PickActivity，绕过 MIUI 等定制 ROM 的文件管理器拦截
        val nativePkg = listOf("com.google.android.documentsui", "com.android.documentsui")
            .firstOrNull { pkg ->
                runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            }
        if (nativePkg != null) {
            intent.setClassName(nativePkg, "com.android.documentsui.picker.PickActivity")
        }
        subtitlePicker.launch(intent)
    }

    val playerState by Players.state.collectAsStateWithLifecycle()

    // 设置持久化
    val settings = container.settingsRepository
    val savedSpeed by settings.playerSpeed.collectAsStateWithLifecycle()
    val savedScale by settings.playerScale.collectAsStateWithLifecycle()
    val savedAutoNext by settings.playerAutoNext.collectAsStateWithLifecycle()
    val savedEngine by settings.playerEngine.collectAsStateWithLifecycle()
    val savedRender by settings.playerRender.collectAsStateWithLifecycle()
    val savedBuffer by settings.playerBuffer.collectAsStateWithLifecycle()
    val savedDecode by settings.playerDecode.collectAsStateWithLifecycle()
    val savedAacFirst by settings.playerAacFirst.collectAsStateWithLifecycle()
    val savedTunnel by settings.playerTunnel.collectAsStateWithLifecycle()
    val savedSubtitleScale by settings.subtitleScale.collectAsStateWithLifecycle()
    val savedSubtitlePosition by settings.subtitlePosition.collectAsStateWithLifecycle()
    val savedSubtitleStyle by settings.subtitleStyle.collectAsStateWithLifecycle()
    val savedMusicPlayMode by settings.musicPlayMode.collectAsStateWithLifecycle()
    val savedMusicLyricScale by settings.musicLyricScale.collectAsStateWithLifecycle()

    var video by remember { mutableStateOf<Video?>(null) }
    // 入口缓存快照：音乐站源点击播放时首帧即可判定音乐模式，直接渲染音乐播放器加载态，
    // 不再先画视频播放详情页骨架再切页面
    val entryMusicCache = remember(videoId) {
        Players.cachedVideo?.takeIf { it.video.id == videoId }
    }
    val entryMusicHint = entryMusicCache?.video?.isMusic == true ||
        entryMusicCache?.site?.looksLikeMusicSource() == true
    // 画面比例的重置放在下面的 LaunchedEffect(videoId) 里（加载入口、续播分支之后）：
    // 不能在 video?.id 变化时重置——那是详情拉完才赋值，会让进页面先按上一部片的比例
    // 撑高小窗、再缩回 16:9 来回跳两帧。
    var episodeIndex by remember { mutableIntStateOf(startEpisode) }
    var initialized by remember { mutableStateOf(false) }
    // 完整详情（标题下方的站源/年份/地区/类型/更新至X集/简介等）已就绪：用于整块渐显
    var detailReady by remember { mutableStateOf(false) }
    // 本地历史读取完成前禁止写历史：慢站源进页要异步拉详情（几秒到十几秒），
    // 这期间 episodeIndex/openingMs 还是默认值，周期保存/开播锚点/退出保存
    // 会用「第 0 集 + 进度 0 + 片头 0」把旧记录整条覆盖，表现为续播丢失
    var historyLoaded by remember { mutableStateOf(false) }
    // 本次页面会话是否真正开始过播放：详情已出（历史已加载）但播放地址还没解析完就返回时，
    // player 为空，此时落库会把进度/时长写成 0（覆盖旧记录），必须等真正开播后才允许写
    var playbackStarted by remember { mutableStateOf(false) }
    // 片尾自动跳集：到点先暂停旧集、立即切集，但「已跳过片尾」提示要等下一集真正开播
    // （Players.start 执行完、playbackStarted 置位那一刻）才弹，避免提示与画面不一致
    var endingSkipPending by remember { mutableStateOf(false) }
    var endingSkipNotice by remember { mutableIntStateOf(0) }
    var pendingPosition by remember { mutableLongStateOf(0L) }
    // 片头/片尾标记（ms；片尾存"距结尾时长"，fongmi History.opening/ending 同款）
    var openingMs by remember { mutableLongStateOf(0L) }
    var endingMs by remember { mutableLongStateOf(0L) }
    // 站源下发的片尾绝对起点（fongmi SkipSegment ending.start）：拿到总时长后再折算成 endingMs
    var jarEndingStartMs by remember(episodeIndex) { mutableLongStateOf(0L) }
    val skipFirstStart = remember { mutableStateOf(preInitialized) }

    // 线路切换
    var lineFlag by remember { mutableStateOf(startFlag) }
    val playLine = video?.playSources
        ?.let { sources -> sources.firstOrNull { it.flag == lineFlag } ?: sources.firstOrNull() }
    val lineEpisodes = playLine?.episodes ?: video?.episodes.orEmpty()

    // 画质（fongmi QualityAdapter + Url.values）：只有 playerContent 返回多画质时才显示这一行。
    // 切线路/切集都会重置为空（fongmi selectFlag/selectEpisode 里 renderQualityVisible(false)）
    var qualities by remember { mutableStateOf<List<com.ican.tvplay.data.remote.PlayQuality>>(emptyList()) }
    var qualityPosition by remember { mutableIntStateOf(0) }
    // 画质切换请求：-1 表示不指定（按 playerContent 返回体自带的 position）。
    // 单独作为重解析的触发键，避免「解析结果回写 qualityPosition」再触发一次重解析（网盘 jar 重解析很贵）
    var qualityRequest by remember { mutableIntStateOf(-1) }
    // 播放中显示用的封面（纯音频源靠它顶替画面）：站点下发的 artwork 优先，回退详情页封面
    var artworkUrl by remember { mutableStateOf("") }
    // 音乐/纯音频播放（对齐 CatTV 独立音乐播放器页）：站源 genre=music 或播放结果为音频时进入
    var audioOnlySource by remember { mutableStateOf(false) }
    // 播放结果明确是视频（MV 等）：音乐站源内命中视频则走视频播放，不进音乐播放器
    var explicitVideoSource by remember { mutableStateOf(false) }
    // 播放地址已解析出结果：musicMode 必须等结果就绪后才判定，避免入口凭站源提示提前进音乐页
    var playResultReady by remember { mutableStateOf(false) }
    var lyricUrl by remember { mutableStateOf("") }
    var lyricLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    // 歌词重载计数：切歌解析完成才递增触发加载，解析途中保留旧歌词不闪「暂无歌词」占位
    var lyricLoadNonce by remember { mutableIntStateOf(0) }
    // 音乐会话：同一视频已确认进入音乐播放后，切歌解析期间保持音乐页（不落回整屏转圈）
    var musicSessionVideoId by remember { mutableStateOf<String?>(null) }
    var musicCollected by remember { mutableStateOf(false) }

    // 控制层状态：进入播放页默认隐藏，用户单击预览小窗后才呼出
    var controlsVisible by remember { mutableStateOf(false) }
    // 控制层交互计数：动作栏按钮点击时自增，重置 5 秒自动隐藏计时（fongmi setR1Callback 同款）
    var controlsTick by remember { mutableIntStateOf(0) }
    // 正在拖动进度条（小窗/全屏共用）：拖动期间挂起自动隐藏计时，松手后重新计 5 秒
    var seekDragging by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    // 全屏挂起状态（fongmi 同款时序：先请求系统旋转，旋转完成后再切换布局）
    // true=等待旋转进全屏 false=等待旋转退全屏 null=无挂起，
    // 避免"竖屏先铺满再旋转"的割裂感
    var pendingFullscreen by remember { mutableStateOf<Boolean?>(null) }
    // 平板已处于横屏时进入全屏：不会触发方向配置变化，无需等待旋转，退出时也不请求旋转
    var landscapeFullscreen by remember { mutableStateOf(false) }
    // 竖屏全屏：OK猫 PlayFragment.changedLandscape 同款——视频是竖屏时进全屏只把播放器放大铺满，
    // 完全不请求旋转（设备保持竖屏），退出时也不等旋转
    var portraitFullscreen by remember { mutableStateOf(false) }
    // 竖屏小窗↔竖屏全屏的缩放过渡：照抄横屏那套 expandTransition 做法
    // （竖屏片源进全屏不旋转，旧实现是 fullscreen 直接跳变，画面/信息流瞬间瞬移，没有过渡）
    var portraitZooming by remember { mutableStateOf(false) }
    var portraitZoomToken by remember { mutableIntStateOf(0) }
    // 字幕设置侧边栏：根级渲染，保证竖屏/全屏/横屏都能全高覆盖
    var showSubtitleSettings by remember { mutableStateOf(false) }
    // 投屏设备弹窗 + 本次要投的内容（打开弹窗那一刻的快照：地址/进度/片名）
    var showCast by remember { mutableStateOf(false) }
    var castTarget by remember { mutableStateOf<CastVideo?>(null) }
    // 横屏小窗↔全屏放大/缩回动画进行中：期间只渲染纯视频，不挂任何覆盖层
    var landZooming by remember { mutableStateOf(false) }
    // 缩放会话令牌：每次进入/退出全屏自增，作为收敛监听 LaunchedEffect 的 key，
    // 避免协程体内把 landZooming 置 false 导致自身被取消、渐显逻辑丢失
    var landZoomToken by remember { mutableIntStateOf(0) }
    // 缩放动画开始时刻：动画本身只有几百毫秒，若因配置变化（深浅色切换等）打断收敛协程卡住，
    // 用它可以判断「动画是不是真的卡了」，避免 landZooming 残留 true 把返回永久吞掉
    var zoomStartedAt by remember { mutableLongStateOf(0L) }
    // 退全屏等旋转期间：视频保持铺满，但不切到「当前方向的横版小窗」（否则会先闪一下平板样式），
    // 系统栏在这段时间已恢复，系统才会接受方向请求
    var exitRotating by remember { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    // 布局档位按「当前屏幕横竖」定：平板竖着走竖屏小窗、横着走横版；
    // 手机一律不落横版分支（竖屏小窗、横屏自动进全屏，见下方 checkLand 同款 effect）——
    // 手机横过来那一帧 fullscreen 还没落位，若按 isLandscape 直接判档会闪一帧横版小窗
    // 「手机档」按当前窗口最小边判定，不认机型：分屏 / 小窗 / 折叠屏开合都实时跟随。
    // 手机 393×851 横竖屏最小边都是 393dp → 判手机，横屏强制全屏；
    // 平板 668dp 最小边 → 判平板走横版侧栏；平板分屏窄到 600dp 以下自动落回手机档，不会硬塞侧栏
    val windowMinSide = minOf(
        androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width,
        androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.height,
    )
    val isPhone = windowMinSide < 600.dp
    val landLayout = isLandscape && !isPhone
    // 渲染用的「全屏」：手机从横屏全屏竖回竖屏的那一瞬间，fullscreen 状态要等下面的
    // LaunchedEffect 下一帧才清掉；若照旧按 fullscreen 画，会多出 100~200ms 的
    // 「竖屏窗口 + 全屏分支」中间态——视频铺满整个 1080x2400、画面被 FIT 居中到屏幕中间，
    // 随后才一帧内缩回小窗，就是肉眼看到的「跳一下」。
    // 对齐 fongmi：VideoActivity.exitFullscreen 里 setFullscreen(false)/setVideoView(false)
    // 是在 onConfigurationChanged 里同步做完的，配置变化那一帧画出来就已经是小窗形态。
    // 所以这里在渲染期派生一次，同一帧就收敛，状态清理仍交给 LaunchedEffect。
    // 手机已横过来、fullscreen 还没被下面 LaunchedEffect 置位的那一帧，也直接按全屏渲染：
    // 否则会先落一帧「竖屏布局横躺」，Surface 多 resize 一次、视觉上先顿一下
    val enteringLandFullscreen = isPhone && isLandscape && !fullscreen &&
        pendingFullscreen == null && !exitRotating && !landZooming &&
        !portraitZooming && !landscapeFullscreen && !portraitFullscreen
    val renderFullscreen = (fullscreen || enteringLandFullscreen) &&
        !(isPhone && !isLandscape && !portraitFullscreen && !landscapeFullscreen &&
            !landZooming && !portraitZooming)
    LaunchedEffect(isLandscape) {
        when {
            // 旋转进入全屏后保持纯净画面，工具栏由用户单击唤出
            pendingFullscreen == true && isLandscape -> {
                fullscreen = true; pendingFullscreen = null; controlsVisible = false; exitRotating = false
            }
            // 转回竖屏：退全屏的过渡结束，交给竖屏布局
            !isLandscape -> {
                exitRotating = false
                // 手机从「横屏全屏」竖回竖屏：自动退全屏回详情页
                // （fongmi onConfigurationChanged：isAutoRotate && isPort && PORTRAIT && !isRotate && !isLock → exitFullscreen）
                if (isPhone && fullscreen && !locked && !portraitFullscreen && !landscapeFullscreen &&
                    !landZooming && !portraitZooming
                ) {
                    // 照搬 fongmi VideoActivity.exitFullscreen 的顺序（自动退全屏也走同一套）：
                    // setFullscreen(false) → setRequestedOrientation(USER_PORTRAIT) → 2 秒后 setOrient() 回 FULL_USER。
                    // fullscreen 立刻落 false，配合上面的 renderFullscreen，这一帧就画成竖屏详情页；
                    // 方向先钉成 USER_PORTRAIT，避免手机还歪着时 FULL_USER 允许系统再转回横屏造成二次旋转
                    fullscreen = false
                    controlsVisible = false
                    val activity = context as? Activity ?: return@LaunchedEffect
                    activity.window.decorView.post {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
                        activity.window.decorView.postDelayed({
                            // 这两秒里又进了全屏就别抢方向（进全屏自己会请求 SENSOR_LANDSCAPE）
                            if (!fullscreen && pendingFullscreen == null &&
                                !landscapeFullscreen && !portraitFullscreen
                            ) {
                                activity.restoreDefaultOrientation()
                            }
                        }, 2000)
                    }
                }
            }
        }
    }
    // 手机横屏自动进全屏（照搬 fongmi checkLand：isPort() && ResUtil.isLand(this) → enterFullscreen）。
    // 手机布局固定是竖屏小窗，横着拿若不进全屏，竖屏布局会横躺，所以此时直接铺满进全屏
    LaunchedEffect(isLandscape, isPhone) {
        if (isPhone && isLandscape && !fullscreen && pendingFullscreen == null && !exitRotating &&
            !landZooming && !portraitZooming && !landscapeFullscreen && !portraitFullscreen
        ) {
            fullscreen = true
            controlsVisible = false
        }
    }
    // 退全屏转屏兜底：1 秒还横着就当系统真的不肯转，撤掉「铺满视频」态让当前方向的布局接手，
    // 免得停在「有系统栏的全屏画面」上没法操作
    LaunchedEffect(exitRotating) {
        if (!exitRotating) return@LaunchedEffect
        delay(1000)
        if (exitRotating && isLandscape) exitRotating = false
    }
    // 进全屏挂起超时兜底：等不到旋转就别停在什么都不画的 pending 空白态，
    // 撤销挂起退回当前方向的小窗布局（退全屏不再走 pending，见 exitFullscreen）
    LaunchedEffect(pendingFullscreen) {
        if (pendingFullscreen == true) {
            delay(1200)
            if (pendingFullscreen == true) {
                pendingFullscreen = null
                fullscreen = false
                controlsVisible = false
                (context as? Activity).restoreDefaultOrientation()
            }
        }
    }

    // 共享 PlayerView（fongmi 同思路：全屏/竖屏只是改容器尺寸，PlayerView 从不销毁重建）。
    // 常驻唯一 AndroidView，竖屏↔全屏↔画中画切换时 Surface 不销毁，消除切换黑屏。
    // 渲染方式来自设置（设置→播放设置→视频渲染）：
    //   SURFACE（默认）由系统合成器独立出层，HDR 片源的 10bit/PQ 直通（缩放动画可能滞后一帧）；
    //   TEXTURE 画面参与 View 合成，缩放跟手、播完能抓静帧，但 HDR 会被压成 SDR。
    //   （两种渲染的圆角都能裁：小窗档统一用 graphicsLayer(Offscreen) 离屏合成兜住 Surface）
    // 另：HDR 片源（EXO 读到 PQ/HLG）粘滞置位 playerState.forceSurface，本片源强制走 Surface 直通。
    // media3 的 surface_type 只在 inflate 时读 attrs、运行期改不了，所以切换时按设置重建这一个
    // PlayerView（Player 实例不动，音频继续，画面重新 attach）；AndroidView 节点用 key 强制重建。
    val renderSurface = savedRender == com.ican.tvplay.data.SettingsRepository.RENDER_SURFACE ||
        playerState.forceSurface
    val sharedPlayerView = remember(renderSurface) {
        android.view.LayoutInflater.from(context)
            .inflate(
                if (renderSurface) {
                    com.ican.tvplay.R.layout.player_view_surface
                } else {
                    com.ican.tvplay.R.layout.player_view
                },
                null,
            ) as PlayerView
    }.apply {
        Players.bindPlayerView(this)
        // fongmi VideoActivity 同款：视频区矩形变化即同步 sourceRectHint，
        // 系统进/出画中画动画（含圆角插值）以最新矩形计算
        addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val rect = android.graphics.Rect()
            if (v.getGlobalVisibleRect(rect)) {
                // 诊断日志：仅 debug 构建保留（release 自动剔除），排查画中画进出动画用
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    // 同时打出内部画面容器的尺寸：播完后画面缩在左上角这类问题，
                    // 需要区分「PlayerView 没变大」还是「内部 AspectRatioFrameLayout 没重排」
                    val child = (v as? android.view.ViewGroup)?.let { g ->
                        (0 until g.childCount).map { g.getChildAt(it) }
                            .firstOrNull { it.visibility == android.view.View.VISIBLE }
                    }
                    android.util.Log.i(
                        "PipTrace",
                        "videoRect=${rect.width()}x${rect.height()}@${rect.left},${rect.top} " +
                            "pv=${v.width}x${v.height} " +
                            "inner=${child?.javaClass?.simpleName}@${child?.left},${child?.top} " +
                            "${child?.width}x${child?.height}",
                    )
                }
                (context as? PlayerHost)?.syncPipSourceRect(rect)
            }
        }
    }
    DisposableEffect(sharedPlayerView) {
        onDispose {
            Players.unbindPlayerView(sharedPlayerView)
            sharedPlayerView.setDefaultArtwork(null)
        }
    }

    // 纯音频源（音乐站源等）没有视频轨：照 fongmi VideoActivity.setArtwork 做法，
    // 把封面设成 PlayerView 的 defaultArtwork。media3 只在「没有视频轨」时画这张图，
    // 有视频轨的片子完全不受影响。
    // 对齐 fongmi VodPlaybackMedia.artwork：播放结果下发 artwork 优先，否则回退详情/历史封面。
    // 封面图对视频源无影响（有视频轨时 media3 会隐藏 artwork），只在整个播放过程没有视频轨的
    // 纯音频源（音乐站源）里露出来当作画面。
    LaunchedEffect(artworkUrl, video?.cover) {
        val url = artworkUrl.trim().ifBlank { video?.cover.orEmpty().trim() }
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d("PlayerScreen", "artworkEffect url=$url artworkUrl=$artworkUrl cover=${video?.cover}")
        }
        if (url.isEmpty()) {
            sharedPlayerView.setDefaultArtwork(null)
            return@LaunchedEffect
        }
        val model = com.ican.tvplay.util.posterModel(context, url)
        if (model == null) {
            sharedPlayerView.setDefaultArtwork(null)
            return@LaunchedEffect
        }
        // posterModel 返回的本身就是 ImageRequest：直接交给 ImageLoader 执行。
        // 不能再套一层 `Builder(context).data(model)`——Coil 不认 ImageRequest 作为 data，加载必失败。
        val request = model as? coil3.request.ImageRequest
            ?: coil3.request.ImageRequest.Builder(context).data(model).build()
        val drawable = withContext(Dispatchers.IO) {
            runCatching {
                coil3.SingletonImageLoader.get(context).execute(request).image
                    ?.asDrawable(context.resources)
            }.onFailure {
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.w("PlayerScreen", "artwork load fail url=$url", it)
                }
            }.getOrNull()
        }
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d(
                "PlayerScreen",
                "artworkEffect loaded drawable=${drawable?.javaClass?.simpleName} " +
                    "intrinsic=${drawable?.intrinsicWidth}x${drawable?.intrinsicHeight} " +
                    "mode=${sharedPlayerView.artworkDisplayMode} useArtwork=${sharedPlayerView.useArtwork}",
            )
        }
        if (drawable != null) sharedPlayerView.setDefaultArtwork(drawable)
    }

    // 音乐播放器页歌词：解析完成后按 nonce 拉取（LRC/SRT/ASS），空则清空；
    // 切歌途中不再清空 lyricUrl，旧歌词保留到新结果到达后再渐隐替换
    LaunchedEffect(lyricLoadNonce) {
        lyricLines = if (lyricUrl.isBlank()) emptyList() else MusicLrc.load(lyricUrl)
    }

    // 应用持久化设置到 Players（统一走命令层 PlaybackAction，命令可打日志、可复用给通知栏/遥控器）
    LaunchedEffect(savedSpeed) { PlaybackAction.dispatch(PlaybackIntent.SetSpeed(savedSpeed)) }
    LaunchedEffect(savedScale) {
        PlaybackAction.dispatch(
            PlaybackIntent.SetScale(
                Players.ScaleMode.entries.firstOrNull { it.name == savedScale }
                    ?: Players.ScaleMode.FIT,
            ),
        )
    }
    LaunchedEffect(savedEngine) {
        PlaybackAction.dispatch(
            PlaybackIntent.SetKernel(
                Players.Kernel.entries.firstOrNull { it.name == savedEngine }
                    ?: Players.Kernel.EXO,
            ),
        )
    }
    LaunchedEffect(savedBuffer) {
        PlaybackAction.dispatch(
            PlaybackIntent.SetBufferTier(Players.BufferTier.of(savedBuffer)),
        )
    }
    LaunchedEffect(savedDecode) {
        val decode = Players.Decode.entries.firstOrNull { it.name == savedDecode } ?: Players.Decode.AUTO
        if (Players.state.value.decode != decode) PlaybackAction.dispatch(PlaybackIntent.SetDecode(decode))
    }
    // 输出设置（仿 fongmi）：AAC 优先只重选音轨，隧道模式重建渲染管线
    LaunchedEffect(savedAacFirst) { Players.setAacFirst(savedAacFirst) }
    LaunchedEffect(savedTunnel) { Players.setTunnel(savedTunnel) }
    // 字幕字号/位置（持久化，仿 fongmi SubtitleSetting）：修改后实时作用到当前 Player
    LaunchedEffect(savedSubtitleScale) { Players.setSubtitleScale(savedSubtitleScale) }
    LaunchedEffect(savedSubtitlePosition) { Players.setSubtitlePosition(savedSubtitlePosition) }
    LaunchedEffect(savedSubtitleStyle) { Players.setSubtitleStyle(savedSubtitleStyle) }

    // 后台播放（设置三态：关闭/开启/画中画）：非关闭时退出播放页转交前台服务后台续播
    var backgroundMode by remember { mutableIntStateOf(BACKGROUND_OFF) }
    LaunchedEffect(Unit) {
        backgroundMode = container.settingsRepository.playerBackgroundPlay.first()
        PlaybackService.startIfNeeded(context, backgroundMode)
    }
    // PiP 画中画模式（全屏播放时切后台触发）
    val inPip by Players.pipMode.collectAsStateWithLifecycle()
    // 进 PiP 时收起控制层（对齐 fongmi onEnterPictureInPicture → hideControl）：
    // 否则双击小窗放大回全屏时，缩放动画第一帧会带上控制层，
    // 看上去像「全屏画面的缩小版」而不是当前小窗画面直接放大
    // 退出 PiP 的过渡保护：系统放大动画期间继续只渲染纯视频（同 PiP 态）。
    // 若立即挂载全屏控制层，首帧要同步完成整套 UI 的首组合，主线程被占满，
    // 窗口已放大但视频 Surface 仍停在小窗尺寸（贴左上角），看上去「先小后大」
    var pipExitHold by remember { mutableStateOf(false) }
    var wasInPip by remember { mutableStateOf(false) }
    LaunchedEffect(inPip) {
        if (inPip) {
            controlsVisible = false
            wasInPip = true
        } else if (wasInPip) {
            wasInPip = false
            pipExitHold = true
            // 不固定延时，改为等窗口真正放大到全屏尺寸再释放保护期：
            // 系统 PiP→全屏放大动画时长不固定（负载高时会超过 900ms），
            // 固定 delay(900) 会在动画还没结束时把根底色翻回浅色，
            // 窗口底部最后 1px 仍由根底色绘制，露出 #F9F9F9 白色闪条。
            // 改为轮询 decorView 尺寸：连续多帧铺满物理屏（动画收敛）才释放，
            // 带超时兜底，极端情况也不会卡住过渡。
            (context as? Activity)?.let { waitForPipExpansion(it) }
            pipExitHold = false
        }
    }
    // 后台续播返回本页时跳过重新解析（直接接管在播的播放器）。
    // 解析 effect 可能因状态回填/重组连续启动，用已处理的请求键拦住同一次后台恢复。
    var resumeFromBackground by remember { mutableStateOf(false) }
    var backgroundResumeRequestKey by remember { mutableStateOf<String?>(null) }
    // 画中画进出过渡（含退出保护期）上报给 AppRoot：根底色转黑、关闭导航圆角裁剪，
    // 避免退出放大时配置晚一帧造成的浅色根底（底部白条）与自绘小圆角
    LaunchedEffect(inPip, pipExitHold) {
        Players.setPipTransition(inPip || pipExitHold)
    }
    // 视频铺满全屏/画中画（含过渡期）时上报给 AppRoot：根底色保持黑色。
    // 仅靠 pipTransition（进出过渡）覆盖不到稳态全屏——全屏下窗口底部最后约 1px
    // 仍由根底色绘制，浅色主题会露出一条白色细线。
    val videoPresent = inPip || pipExitHold || renderFullscreen || exitRotating || pendingFullscreen != null
    LaunchedEffect(inPip, pipExitHold, renderFullscreen, exitRotating, pendingFullscreen) {
        Players.setVideoPresent(videoPresent)
    }
    // 画中画窗口在 HyperOS 上是透明表面（fongmi 同样透明，但它内容铺满 100%）：
    // 应用内容只要没稳定铺满整个窗口，底部缝隙就会透过透明窗口露出浅色桌面/白线。
    // 设 decorView.setBackgroundColor 不影响 HyperOS 画中画窗口的表面透明与否——
    // 决定它的是 window 背景。视频铺满全屏/画中画期间把 window 背景设成不透明黑色，
    // 任何未覆盖缝隙都显示黑色；退出后恢复原窗口背景。
    val activityWindow = (context as? Activity)?.window
    // HyperOS 画中画窗口是透明表面，透明与否由 window 背景决定（decorView 背景无效）。
    // 视频铺满全屏/画中画期间把 window 背景设成不透明黑色，任何未覆盖缝隙都显示黑色；
    // 退出后恢复主题根底色。
    val themeWindowBg = MiuixTheme.colorScheme.surface.toArgb()
    LaunchedEffect(videoPresent) {
        val window = activityWindow ?: return@LaunchedEffect
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (videoPresent) android.graphics.Color.BLACK else themeWindowBg,
            ),
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            if (com.ican.tvplay.BuildConfig.DEBUG) android.util.Log.d("PlayerScreen", "dispose videoId=$videoId")
            Players.setPipTransition(false)
            Players.setVideoPresent(false)
            activityWindow?.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(themeWindowBg),
            )
        }
    }

    /**
     * 豆瓣条目点开后的聚合结果（本次播放用）：播放页拿到线路后要把真实线路站点写回缓存，
     * 否则历史/收藏会记成「豆瓣（内置）」这个空 api 的占位站点，回放定位不到线路。
     * 用 AtomicReference 而非 State：只在赋值后读一次，不该触发重组。
     */
    val doubanAggRef = remember {
        java.util.concurrent.atomic.AtomicReference<
            com.ican.tvplay.data.remote.DoubanRoutePlay.Aggregated?>(null)
    }

    // 按站点补拉完整详情（spider 站走 detailContent，采集站走 VodApiClient.detail）：
    // 搜索页点击卡片不再阻塞等详情，详情下沉到播放页内异步加载（慢站源也能秒进播放页）。
    // 实现委托给 VideoRepository.fetchSiteDetail：与「点击即预取」共用同一个
    // Players.detailOnce(siteKey|videoId) 在途请求，预取先发出时这里直接复用。
    //
    // 豆瓣内置线路走另一条分支：ID 形如 `douban_<片名>`（没有站点 ID 可查），
    // 页内按片名并行聚合内置线路（[com.ican.tvplay.data.remote.DoubanRoutePlay]，
    // 单站超时 + 整体预算，最慢的站不会拖住页面）。
    suspend fun loadSiteDetail(
        site: com.ican.tvplay.data.remote.TvBoxSite,
        siteKey: String,
        jarSpec: String,
        id: String,
    ): Video? {
        val doubanTitle = com.ican.tvplay.data.remote.DoubanRoutePlay.titleOf(id)
        if (doubanTitle.isNotEmpty()) {
            val startedAt = System.currentTimeMillis()
            val agg = runCatching {
                com.ican.tvplay.data.remote.DoubanRoutePlay.build(doubanTitle)
            }.getOrNull()
            // 排障用：从进播放页到线路就绪的真实耗时（预热命中时通常只剩几百毫秒）
            android.util.Log.d(
                "DoubanRoute",
                "siteDetail $doubanTitle cost=${System.currentTimeMillis() - startedAt}ms " +
                    "lines=${agg?.lineCount ?: 0}",
            )
            doubanAggRef.set(agg)
            return agg?.video
        }
        return container.videoRepository.fetchSiteDetail(site, siteKey, jarSpec, id)
    }

    // 加载视频信息 + 历史进度
    LaunchedEffect(videoId) {
        // 后台续播返回：播放器仍在播同一部剧同一集 → 直接接管，不重新解析
        val alive = Players.playbackContext?.takeIf {
            Players.isAlive() && it.video.id == videoId
        }
        val episodeMatch = alive != null && startEpisode == alive.episodeIndex
        val flagMatch = alive != null && (startFlag.isEmpty() || startFlag == alive.lineFlag)
        if (alive != null && episodeMatch && flagMatch) {
            video = alive.video
            episodeIndex = alive.episodeIndex
            lineFlag = alive.lineFlag
            openingMs = alive.openingMs
            endingMs = alive.endingMs
            artworkUrl = alive.artworkUrl.ifBlank { alive.video.cover }
            audioOnlySource = alive.audioOnlySource
            explicitVideoSource = alive.explicitVideoSource
            playResultReady = true
            musicSessionVideoId = if (!alive.explicitVideoSource &&
                (alive.video.isMusic || alive.audioOnlySource || entryMusicHint)
            ) {
                alive.video.id
            } else {
                null
            }
            lyricUrl = alive.lyricUrl
            lyricLoadNonce++
            qualities = alive.qualities
            qualityPosition = alive.qualityPosition
            resumeFromBackground = true
            backgroundResumeRequestKey = null
            initialized = true
            // 状态直接来自存活播放上下文（等价于历史已就绪），允许继续落库
            historyLoaded = true
            playbackStarted = true
            detailReady = true
            return@LaunchedEffect
        }
        // 开新片：把播放器实例里上一部片的画面比例退回 16:9（播放器全局复用，不清的话
        // 详情页第一帧会沿用上一部片的高度，随后再缩回默认值，观感是"变高→缩回"跳两帧）。
        // 放在加载入口而不是 video 赋值之后：进页第一帧的小窗高度就与 16:9 的加载骨架一致。
        // 后台续播（上方提前 return）不重置，沿用播放器已报出的比例。
        Players.resetVideoAspectRatio()
        // 同上：换片时先清掉上一部片的封面，避免加载期先闪一下旧封面
        artworkUrl = ""
        // 每次重新进入观看视频：倍速重置为 1 倍速（用户要求），不沿用上次会话的设定值；
        // 同步写回设置，保证全屏长按快进松手恢复的 playbackSpeed（实时读取设置）与此一致；
        // 切集（videoId 不变）与后台续播返回（上方提前 return）不受影响
        PlaybackAction.dispatch(PlaybackIntent.SetSpeed(1f))
        settings.setPlayerSpeed(1f)
        // 跨站源场景优先：MultiSourceSearchScreen 提前 cache 的视频直接命中，
        // 避免先在 VideoRepository 的当前站点上发起慢查询（错站查询既慢又可能查错视频）
        val entryCached = Players.consumeCachedVideo(videoId)
        // 对齐 fongmi：跨页只传「元数据」（id/标题/封面/站点/jarSpec），选集与播放地址基本都进播放页现拉。
        // entryCached 里可能是上一次进详情时缓存下来的完整详情，网盘类站源的分享 token
        // （sToken / share_fid_token）几十分钟就失效，复用只会拿回「获取到无效链接」。
        // 唯一例外：刚拉到的（60s 内，例如追番弹窗点播放时已经现拉过一次）直接沿用，
        // 否则会把网盘 jar 的 detailContent 连调两次（该 jar 连调两次会弹窗互踢、甚至 finish 掉页面）。
        // site == null 的是推送/直链临时视频，episode.playUrl 就是真实地址，必须原样保留。
        var v = entryCached?.video?.let { item ->
            val stale = System.currentTimeMillis() - entryCached.fetchedAt > CACHED_DETAIL_FRESH_MS
            if (entryCached.site != null && stale) {
                item.copy(playSources = emptyList(), episodes = emptyList())
            } else {
                item
            }
        }
        // 库里已有的这条记录：续播状态与封面回填都读这一份（fongmi 从历史续播时把
        // history.getVodPic() 带进播放页，详情再拿 checkPic 单向补空）
        val savedHistory = container.historyDao.observeOne(videoId).first()
        // 入口带进来的封面（卡片封面 / 库里已存封面）：详情不吐 cover 时用它回填
        val entryCover = Players.cachedVideo
            ?.takeIf { it.video.id == videoId }
            ?.video?.cover
            ?.takeIf { it.isNotBlank() }
            ?: savedHistory?.cover?.takeIf { it.isNotBlank() }.orEmpty()
        // 搜索元数据不含选集（点击卡片立即跳转）：先把元数据挂上屏（页面骨架立刻可见，
        // 小窗与详情区各转一个圈，对齐 fongmi VideoActivity 的 progress + progressLayout），
        // 再在播放页内补拉完整详情；拉取失败 → v=null 走错误页
        val metaEntry = Players.cachedVideo?.takeIf { it.video.id == videoId }
        // 用局部不可变引用承载非空判断：Kotlin 无法从「needAsyncDetail 为 true」反向 smart cast
        // 到 v/metaEntry，闭包里只能写 !!；改局部 val 后两者都能安全访问
        val detailSite = metaEntry?.site
        val detailKey = metaEntry?.siteKey.orEmpty()
        val detailJar = metaEntry?.jarSpec.orEmpty()
        val entryVideo = v
        if (entryVideo != null && detailSite != null &&
            entryVideo.playSources.isEmpty() && entryVideo.episodes.isEmpty()
        ) {
            video = entryVideo
            initialized = true
            var detailTimedOut = false
            val full = runCatching {
                // 首等 15s；只有「真的超时」才复用同一在途请求继续等 45s。
                // 详情返回 null（站源失效 / 解析失败）是终态，绝不能再发第二次请求：
                // 网盘类 jar（BpanSo/Pan）详情失败时会反射取栈顶 Activity 并 finish()，
                // 调两次就会连关播放页和首页（直接回桌面）。fongmi 全流程只调一次详情。
                val first = try {
                    kotlinx.coroutines.withTimeout(DETAIL_TIMEOUT_MS) {
                        loadSiteDetail(detailSite, detailKey, detailJar, entryVideo.id)
                    }
                } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                    detailTimedOut = true
                    // 慢站源（玩偶哥哥这类网盘 spider）15s 还没返回时给一条提示，
                    // 否则用户只看到骨架一直转圈，以为点了没反应。
                    // 这里直接弹不调 toastMsg：局部函数不能前向引用（它定义在本函数后面）
                    android.widget.Toast.makeText(
                        context, "站源较慢，仍在加载…", android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    null
                }
                if (detailTimedOut) {
                    kotlinx.coroutines.withTimeout(DETAIL_SLOW_TIMEOUT_MS) {
                        loadSiteDetail(detailSite, detailKey, detailJar, entryVideo.id)
                    }
                } else {
                    first
                }
            }.getOrNull()
            v = if (full != null) {
                val merged = full.copy(
                    // 详情标题为空时沿用卡片标题（爱刷这类源详情不给 vod_name）
                    title = full.title.ifBlank { entryVideo.title },
                    // 封面同理：详情不吐 cover 时用入口封面补上（fongmi Vod.checkPic）
                    cover = full.cover.ifBlank { entryVideo.cover.ifBlank { entryCover } },
                    sourceName = entryVideo.sourceName.ifBlank {
                        com.ican.tvplay.ui.components.siteShortName(
                            detailSite.name, detailKey,
                        )
                    },
                )
                // 缓存升级为完整详情：后续解析播放地址/失败自动换站源都读这份。
                // 豆瓣条目换成真实命中的那条线路站点：历史/收藏回放靠它定位（内置线路 key 为 panda_*）
                val agg = doubanAggRef.get()
                Players.cacheVideo(
                    merged,
                    agg?.siteKey ?: detailKey,
                    agg?.site ?: detailSite,
                    detailJar,
                )
                merged
            } else {
                null
            }
        } else if (v == null) {
            // 历史/收藏直达：用历史记录的站源直接拉详情，不等 ensureLoaded 的整站首页初始化
            // （配置刷新 + homeContent + 分类的串行等待），与搜索卡片点击同链路；
            // 查不到站点（URL 播放等）才回退 getVideo
            val historySite = savedHistory
                ?.sourceKey?.takeIf { it.isNotBlank() }
                ?.let { container.videoRepository.findSiteForDirectDetail(it) }
            v = if (historySite != null) {
                val (site, jarSpec) = historySite
                loadSiteDetail(site, site.key, jarSpec, videoId)?.also {
                    Players.cacheVideo(it, site.key, site, jarSpec)
                }
            } else {
                container.videoRepository.getVideo(videoId)
            }
        }
        // 详情缺标题/站源时的兜底：标题用卡片标题（titleHint），站源用当前站源短名。
        // 部分源（爱刷这类频道卡）详情返回的 vod_name 为空、详情缓存里也可能没有 sourceName
        val fallbackSiteName = com.ican.tvplay.ui.components.siteShortName(
            Players.cachedVideo
                ?.takeIf { it.video.id == videoId }
                ?.let { it.site?.name.orEmpty() }
                .orEmpty(),
        )
        video = v?.let { item ->
            item.copy(
                title = item.title.ifBlank { titleHint },
                sourceName = item.sourceName.ifBlank { fallbackSiteName },
                // 封面单向回填（fongmi Vod.checkPic 语义）：只在详情封面为空时补入口封面，
                // 非空一律以详情为准 —— 宽卡源详情 cover 为空，不补的话历史卡片就是空海报
                cover = item.cover.ifBlank { entryCover },
            )
        }
        if (v != null) {
            detailReady = true
            // 详情已就绪（详情页/播放页已完整进入）：恢复刚才为让路而取消的追番检测。
            // 延迟 15s 避开起播缓冲，5 分钟内已检测过的剧不重复拉；下次再进详情会重新让路再恢复
            container.favoriteUpdateChecker.resumeAfterDetail()
            val history = savedHistory
            // 恢复上次所选线路：调用方未指定线路（搜索页等）或指定的线路在新详情中不存在时，
            // 用历史记录的 lineFlag 兜底；都没有才落回首条线路。
            // 否则 eps 会取错线路的选集列表，history.episodeIndex 越界被丢弃，表现为"集数重置"。
            val currentFlagExists = v.playSources.any { it.flag == lineFlag }
            if (!currentFlagExists && history != null && history.lineFlag.isNotBlank() &&
                v.playSources.any { it.flag == history.lineFlag }
            ) {
                lineFlag = history.lineFlag
            }
            // 都没有（豆瓣内置线路首进、或线路已被站点下线）时明确落到首条：
            // 线路 chip 的高亮跟着 lineFlag 走，不置会被「线路」那排全部不着色
            if (!v.playSources.any { it.flag == lineFlag }) {
                v.playSources.firstOrNull()?.flag?.takeIf { it.isNotBlank() }?.let { lineFlag = it }
            }
            val eps = v.playSources
                .let { s -> s.firstOrNull { it.flag == lineFlag } ?: s.firstOrNull() }
                ?.episodes ?: v.episodes
            // 历史优先：不管从哪进（历史页 / 追番更新页 / 追番弹窗），有历史就恢复
            // 「上次那一集 + 续播进度」；追番入口只在完全没有历史时才用传入的未看集从 0 开播。
            // 这里以前带 !forceStart，追番进来的 pendingPosition 会一直留在 0，
            // 表现为「集号对上了但进度从头开始」
            if (history != null && (eps.isEmpty() || history.episodeIndex in eps.indices)) {
                episodeIndex = history.episodeIndex.coerceIn(0, (eps.size - 1).coerceAtLeast(0))
                // 续播位置一律用历史进度：不再有「距结尾 5 秒内就归零重播」的例外，
                // 否则上一集看到 99% 的人（历史页/追番页进来）都会被弹回开头
                // fongmi: startPositionMs = max(opening, 续播位置)，每次开播自动跳过片头
                pendingPosition = maxOf(history.positionMs, history.openingMs)
            }
            // 追番入口：只有「没有历史记录」时才落到传入的未看集并从 0 开播。
            // 有历史一律按上面的历史续播走（同一集 + 同一进度），与历史页点卡片完全同口径：
            // 之前无条件覆盖 episodeIndex、pendingPosition 留在 0，追番进来看同一部片
            // 会落在另一集/从头播，和从历史页进来的进度对不上
            if (forceStart && history == null && eps.isNotEmpty()) {
                episodeIndex = startEpisode.coerceIn(0, eps.size - 1)
            }
            // 片头/片尾标记（按剧存储，fongmi History.opening/ending 同款）
            openingMs = history?.openingMs ?: 0L
            endingMs = history?.endingMs ?: 0L
            // 历史已应用到页面状态，此后才允许写库（避免默认值覆盖旧记录）
            historyLoaded = true
        }
        initialized = true
        // 点开即补刷这部收藏的集数：复用当前详情已加载的选集算集数，不再发第二次详情请求；
        // 站点与收藏记录不一致时 checker 内部不回写。收藏副标题集数不随追更开关关闭。
        // 必须放在 video/episodeIndex/lineFlag 全部落定之后：refreshFavoriteOnce 内有 IO 挂起点，
        // 放在 video=v 与历史恢复之间会让选集先以默认第 0 集画一帧、再跳到历史集（选集闪烁）。
        if (v != null) {
            val refreshSiteKey = Players.cachedVideo?.takeIf { it.video.id == videoId }?.siteKey.orEmpty()
            container.favoriteUpdateChecker.refreshFavoriteOnce(
                videoId,
                refreshSiteKey,
                com.ican.tvplay.data.EpisodeNumber.latest(v),
            )
        }
    }

    // ---- 播放失败自动切换（fongmi VodFallbackPolicy：先换线路，再换站源） ----
    // 已失败的线路/站点：本次播放会话内不再重试，避免循环。
    // 作用域必须是整个 PlayerScreen 实例（remember 无 key）：若按 videoId 记忆，
    // 自动换站源后 video 一变集合就被重置，会在两个坏站之间无限乒乓（每轮都调 jar 解析，
    // 网盘 jar 每次拉取几百 KB JSON，高频循环几十秒即可耗尽堆内存 OOM 闪退）。
    // 该名单在换站时也不清空，否则旧站坏线路会重新可点，同样形成死循环。
    val failedFlags = remember { mutableStateOf(setOf<String>()) }
    val failedSiteKeys = remember { mutableStateOf(setOf<String>()) }
    var fallbackInProgress by remember { mutableStateOf(false) }
    // 本会话已自动兜底次数（换线路 + 换站源合计），用于给解析开销封顶
    var autoFallbackCount by remember { mutableIntStateOf(0) }

    // 错误态下拉刷新（fongmi VideoActivity：正常播放 swipeLayout=disabled，
    // 只有 resetPlaybackForError / showEmpty 才启用）：
    // 触发后把当前集重新解析一遍（mVod.refresh() 同义），刷新期间亮圈，解析结束收圈
    var refreshNonce by remember { mutableIntStateOf(0) }
    var errorRefreshing by remember { mutableStateOf(false) }
    // HTTP 403/404 自动重取地址的次数（同一片/同一集/同一线路各自独立）：
    // 直链过期、网盘文件被回收都会落到这个错误码，重取一次通常就能续上；
    // 但同一集反复重取会把 jar 的解析开销叠起来，所以封顶，超过就交给换线/换源
    var httpRefreshCount by remember(video?.id, episodeIndex, lineFlag) { mutableIntStateOf(0) }
    // 「该站源只给磁力/BT 地址」的提示态：非空时预览区画提示卡，并且不启动播放器、
    // 不触发自动换线/换站兜底（换多少条线路都还是磁力链接，只有换站源才有意义，
    // 交给用户自己决定，免得在坏源之间反复解析烧内存）
    var btBlockedMsg by remember { mutableStateOf<String?>(null) }
    val onRefreshErrorPlayback: () -> Unit = {
        if (!errorRefreshing) {
            errorRefreshing = true
            // 记住当前位置，在原位置续播（fongmi refresh 也是保留进度重解析）
            pendingPosition = Players.progress.value.positionMs
            // 清掉当前线路的失败标记，否则刷新成功后可能立刻被自动兜底再切走
            val curFlag = playLine?.flag ?: video?.playFrom.orEmpty()
            failedFlags.value = failedFlags.value - curFlag
            // 先停当前画面进入加载态（与切线路同款），避免解析期间旧错误画面继续挂着
            Players.beginSwitch()
            refreshNonce++
        }
    }

    // 解析请求去重（对齐 fongmi VodPlaybackState 的 pendingRequest / isDetailRequested：
    // 同一份「站 + 片 + 线路 + 集 + 画质 + 刷新轮次」只允许发起一次 playerContent）。
    // 详情/历史回填会重新给 video 赋值（同 id、新对象），若把 video 实体当 effect key，
    // LaunchedEffect 会为同一集再解析一次；网盘类 jar 每次 playerContent 都重弹扫码窗，
    // 后一个把前一个顶掉，表现就是进播放页时扫码窗闪一下。
    var activeParseKey by remember { mutableStateOf("") }
    // 发起当前 activeParseKey 的那一轮解析协程：key 相同的 effect 重启时用它区分
    // 「上一轮还在跑（去重跳过）」和「上一轮已被取消（必须重试）」。
    // 对齐 fongmi：新请求顶掉旧请求后旧请求作废，但不会把新一轮也当成重复请求吞掉。
    var activeParseJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // 解析并播放（换站源/换线路/换集时 key 变化才重解析，同一份请求不重复解析）
    LaunchedEffect(
        initialized, historyLoaded, video?.id, episodeIndex, lineFlag, qualityRequest, refreshNonce,
    ) {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d(
                "PlayerScreen",
                "parseEffect start init=$initialized hist=$historyLoaded vid=${video?.id} ep=$episodeIndex flag=$lineFlag q=$qualityRequest n=$refreshNonce activeKey=$activeParseKey",
            )
        }
        if (!initialized) return@LaunchedEffect
        // 历史进度/所选线路还没还原就解析，会先用「第 0 集 + 空线路」白解析一次，
        // 等历史回来再重启解析——网盘类 jar 被连调两次，第一次弹出的扫码窗会被第二次
        // 关掉重建，表现为进详情页时闪一下扫码弹窗。这里等历史落定后再解析，只解析一次。
        if (!historyLoaded) return@LaunchedEffect
        val v = video ?: return@LaunchedEffect
        val episode = lineEpisodes.getOrNull(episodeIndex) ?: return@LaunchedEffect
        val cached = Players.cachedVideo?.takeIf { it.video.id == v.id }
        val curFlag = playLine?.flag ?: v.playFrom
        // 同一次解析请求（站/片/线路/集/画质/刷新轮次全相同）直接跳过，避免 jar 被连调两次
        val parseKey = listOf(
            v.id, cached?.site?.key.orEmpty(), curFlag,
            episodeIndex.toString(), qualityRequest.toString(), refreshNonce.toString(),
        ).joinToString("|")
        if (resumeFromBackground) {
            val aliveCtx = Players.playbackContext
            val sameAlivePlayback = Players.isAlive() &&
                aliveCtx != null &&
                aliveCtx.video.id == v.id &&
                aliveCtx.episodeIndex == episodeIndex &&
                aliveCtx.lineFlag == curFlag
            // 画质/刷新轮次属于明确的新解析请求；切集/线路会让存活上下文不再匹配。
            // 同一次后台恢复因状态回填或重组重复进入时，只按当前请求键拦截。
            val resumeRequestKey = listOf(
                v.id, curFlag, episodeIndex.toString(),
                qualityRequest.toString(), refreshNonce.toString(),
            ).joinToString("|")
            if (sameAlivePlayback && backgroundResumeRequestKey == resumeRequestKey) {
                return@LaunchedEffect
            }
            if (sameAlivePlayback && backgroundResumeRequestKey == null) {
                backgroundResumeRequestKey = resumeRequestKey
                return@LaunchedEffect
            }
            // 请求键变化或存活上下文已不匹配：这是真实切集/线路/画质/刷新，结束后台恢复守卫。
            resumeFromBackground = false
            backgroundResumeRequestKey = null
        }
        // 同一次解析请求（站/片/线路/集/画质/刷新轮次全相同）：上一轮仍在跑或已正常结束时跳过，
        // 避免 jar 被连调两次；上一轮已被取消（被新一轮顶掉 / 组合重启）时必须重新发起，
        // 否则取消发生得比新 effect 启动晚时，新 effect 会被去重标记直接吞掉、页面永远卡住。
        val prevJob = activeParseJob
        if (parseKey == activeParseKey && prevJob?.isCancelled != true) {
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                android.util.Log.d("PlayerScreen", "parseEffect skip key=$parseKey prevActive=${prevJob?.isActive} prevCancelled=${prevJob?.isCancelled}")
            }
            return@LaunchedEffect
        }
        activeParseKey = parseKey
        val thisParseJob = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        activeParseJob = thisParseJob
        val pos = pendingPosition
        pendingPosition = 0L
        // 新一轮解析前清掉上一轮的音视频判定，结果就绪前不进音乐播放器
        audioOnlySource = false
        explicitVideoSource = false
        playResultReady = false

        // 预加载命中（对齐 fongmi seekToPreloaded）：这一集的地址已提前解析过、或正在解析中，
        // 直接等它，不再调 jar 的 playerContent——网盘类源这里省掉的就是五六秒。
        val preloaded = if (qualityRequest < 0) {
            PlaySourceCache.await(
                PlaySourceCache.key(
                    v.id, cached?.site?.key.orEmpty(), curFlag, episodeIndex, qualityRequest,
                ),
            )
        } else {
            null
        }

        try {
            val source = when {
                preloaded != null -> {
                    android.util.Log.i("PlayerScreen", "play source from preload: ${preloaded.url.take(80)}")
                    preloaded
                }
                cached?.site != null -> {
                    // 跨站源：在播放页内解析（某些网盘 jar 在 playerContent 时触发扫码弹窗，
                    // 解析必须发生在进入播放页之后，弹窗时机才正确）
                    container.spiderManager.resolvePlayUrl(
                        site = cached.site,
                        jarSpec = cached.jarSpec,
                        playUrl = episode.playUrl,
                        flag = curFlag,
                        qualityPosition = qualityRequest,
                    )
                }
                cached != null -> {
                    // 推送/直链视频（fongmi playerContent PUSH 分支同款）：episode.playUrl 即真实地址，
                    // 直接播放，不经过站点 spider 解析
                    com.ican.tvplay.data.PlaySource(episode.playUrl)
                }
                else -> {
                    container.videoRepository.resolvePlaySource(
                        v, episode, curFlag, qualityRequest,
                    )
                }
            }
            // 画质行数据（fongmi renderQuality：values.size > 1 才 setQualityVisible(true)）
            qualities = source.qualities
            qualityPosition = source.qualityPosition
            // 磁力/BT 源拦截（本机没有 BT 引擎，magnet 交给 MPV 必然黑屏）：
            // 停在提示态，不创建播放器实例，也不走下面的开播/写历史逻辑
            if (isTorrentOnlyLink(source.url)) {
                btBlockedMsg = "该站源为磁力/BT 源，当前版本暂不支持播放\n请切换其他线路，或在其他站源中观看"
                android.util.Log.w("PlayerScreen", "unsupported bt link: ${source.url}")
                Players.showUnsupported(btBlockedMsg.orEmpty())
                return@LaunchedEffect
            }
            btBlockedMsg = null
            // 站点下发的字幕（fongmi Result.subs，音乐源的歌词）随播放一起挂上；
            // artwork 决定纯音频源显示什么画面（没有则回退详情页封面）
            artworkUrl = source.artwork.ifBlank { v.cover }
            // 音乐模式判定兜底：播放结果声明音频 MIME 或地址是音频后缀（站源 genre=music 由 video.isMusic 负责）
            audioOnlySource = source.format.startsWith("audio/", ignoreCase = true) ||
                looksLikeAudioUrl(source.url)
            // 命中视频（MV）：音频已命中时不再判视频，二者互斥
            explicitVideoSource = !audioOnlySource && (
                source.format.startsWith("video/", ignoreCase = true) ||
                    looksLikeVideoUrl(source.url)
                )
            playResultReady = true
            val isMusicResult = !explicitVideoSource && (v.isMusic || audioOnlySource || entryMusicHint)
            musicSessionVideoId = if (isMusicResult) v.id else null
            // 歌词：优先站点下发的 lyric/lyrics，其次名称像歌词的 subs
            lyricUrl = source.lyric.ifBlank { lyricFromSubs(source.subs) }
            lyricLoadNonce++
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                android.util.Log.d(
                    "PlayerScreen",
                    "parseEffect source artwork=${source.artwork} cover=${v.cover} format=${source.format} " +
                        "url=${source.url} lyric=${lyricUrl.take(100)} audioOnly=$audioOnlySource",
                )
            }
            // 站源下发的可跳过片段（fongmi Result.skips）：
            // 片头 → 换算成既有的 openingMs（比手动标记的准，且写回历史下次直接生效）
            // 片尾 → 记下绝对起点，等播放器报出总时长后换算成 endingMs（见下方 effect）
            // 中段广告/前情 → 交给 Players 在播放中给「跳过」按钮
            val jarSkips = source.skips
            val jarOpening = jarSkips.firstOrNull { it.isOpening && !it.isToEnd }?.endMs ?: 0L
            if (jarOpening > openingMs) {
                openingMs = jarOpening
                android.util.Log.i("PlayerScreen", "skip: jar opening -> ${jarOpening}ms")
            }
            jarEndingStartMs = jarSkips.firstOrNull { it.isEnding }?.startMs ?: 0L
            val spec = PlaySpec(
                url = source.url,
                headers = source.headers,
                subs = source.subs,
                // fongmi Result.format → MediaItem.setMimeType：音乐源/无扩展名地址靠它正确起播
                format = source.format.takeIf { it.isNotBlank() },
            )
            // 注册播放上下文：通知栏展示 / 上一集下一集 / 后台片尾自动切集依赖
            Players.playbackContext = Players.PlaybackContext(
                video = v,
                lineFlag = curFlag,
                episodes = lineEpisodes,
                episodeIndex = episodeIndex,
                openingMs = openingMs,
                endingMs = endingMs,
                artworkUrl = artworkUrl,
                lyricUrl = lyricUrl,
                audioOnlySource = audioOnlySource,
                explicitVideoSource = explicitVideoSource,
                qualities = qualities,
                qualityPosition = qualityPosition,
            )
            // start 内部已兜底同步异常；这里再包一层防止 spider/jx 解析或上下文构造异常导致闪退
            // 每次开播（含换集）都跳过片头：startPositionMs = max(续播位置, openingMs, 站点给的续播点)
            val finalStartPositionMs = maxOf(pos, openingMs, source.resumeMs)
            Players.start(
                context = context,
                spec = spec,
                startPositionMs = finalStartPositionMs,
            )
            // 真正开播后才允许写历史（此前 player 为空，落库会把进度清零）
            playbackStarted = true
            // 片尾自动跳集：上一集已暂停并在片尾结束，新集真正开播的这一刻才提示「已跳过片尾」
            if (endingSkipPending) {
                endingSkipPending = false
                endingSkipNotice++
            }
            // 中段跳过提示的片段来源（片头/片尾已在上方折算，这里整份塞进去，中段由 ticker 判区间）
            Players.setSkipSegments(jarSkips)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) {
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.w(
                        "PlayerScreen",
                        "parseEffect cancelled key=$parseKey now: init=$initialized hist=$historyLoaded vid=${video?.id} ep=$episodeIndex flag=$lineFlag q=$qualityRequest n=$refreshNonce activeKey=$activeParseKey",
                        t,
                    )
                }
                // 本轮解析被新一轮请求取消：只清理仍属于本轮的去重标记，避免迟到的取消把新轮标记清掉
                if (activeParseJob === thisParseJob) {
                    activeParseKey = ""
                    activeParseJob = null
                }
                throw t
            }
            android.util.Log.e("PlayerScreen", "resolve/play fail: ${v.id} ep=$episodeIndex", t)
            // 切集失败：本次片尾跳集没有真正完成，清掉待提示标记，避免下次开播误弹「已跳过片尾」
            endingSkipPending = false
            // 站点明确回了原因（fongmi Result.msg：网盘容量不足 / 请扫码登录 / 需要 VIP）时直接展示，
            // 不要退回「该站源可能不支持此影片」的通用文案——那句话把可执行的原因吞掉了。
            // 同时不给「建议」：原因本身已经说清怎么处理，再叠一句「换线路」会误导
            // （同站源的夸父原1/2 共用同一个网盘账号，换过去照样容量不足）
            val siteMsg = (t as? com.ican.tvplay.data.remote.PlayUrlUnavailableException)
                ?.siteMsg.orEmpty()
            if (siteMsg.isNotBlank()) {
                Players.notifyError(siteMsg, action = "")
            } else {
                Players.notifyError("播放地址解析失败，该站源可能不支持此影片，请切换线路或站源重试")
            }
        } finally {
            // 错误态下拉刷新的收圈时机：解析跑完（成功或失败）就收（对齐 fongmi 在回调里 setRefreshing(false)）；
            // 被取消（用户又拉了一次）时不收，交给新一轮自己的收尾
            if (errorRefreshing && currentCoroutineContext().isActive) errorRefreshing = false
        }
    }

    // ---- 播放失败自动切换（fongmi VodFallbackPolicy：先换线路，再换站源）----

    fun toastMsg(msg: String) {
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    // 片尾跳集提示：由「新集开播」处自增计数触发，保证提示出现在上一集结束、新集开始之后
    LaunchedEffect(endingSkipNotice) {
        if (endingSkipNotice > 0) toastMsg("准备播放下一集")
    }

    LaunchedEffect(playerState.error) {
        if (playerState.error == null || fallbackInProgress) return@LaunchedEffect
        // 磁力/BT 提示态：不是解码/网络失败，换线换站兜底只会反复解析同一批磁力链接
        if (btBlockedMsg != null) return@LaunchedEffect
        // 当前已在正常播放：错误必来自「已被替换的旧源」的迟到事件（如死代理地址秒判失败后
        // 其 mpv EndFile 错误晚到），直接丢弃——否则会把正在播放的好源切走，
        // 并触发换线/换站连锁循环
        if (playerState.playing) {
            Players.clearError()
            return@LaunchedEffect
        }
        val v = video ?: return@LaunchedEffect
        // HTTP 403/404（fongmi ExoPlayerEngine: ErrorAction.REFRESH）：
        // 直链过期、网盘文件被回收都表现为坏状态码。先重取一次地址、在原位置续播，
        // 不换线路也不换站源；重取会顺带让网盘 jar 重新转存一份，文件被回收也能拿到新直链。
        // 同一集最多自动重取 MAX_HTTP_AUTO_REFRESH 次，仍失败才走下面的换线/换源兜底。
        if (playerState.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
            httpRefreshCount < MAX_HTTP_AUTO_REFRESH
        ) {
            httpRefreshCount++
            android.util.Log.i(
                "PlayerScreen",
                "http error, refresh url at pos=${Players.progress.value.positionMs} " +
                    "try=$httpRefreshCount/$MAX_HTTP_AUTO_REFRESH",
            )
            toastMsg("播放地址失效，正在重新获取")
            onRefreshErrorPlayback()
            return@LaunchedEffect
        }
        // 自动兜底次数上限：每次兜底都要让 jar 重新解析（网盘类要拉整份文件清单，单次数十 MB），
        // 不限次数会沿站源链一路解析下去，几十秒就能把 256MB 堆耗尽闪退
        if (autoFallbackCount >= MAX_AUTO_FALLBACK) {
            toastMsg("所有线路均播放失败，请手动选择其他线路")
            return@LaunchedEffect
        }
        // 无论是否自动兜底，先把出错线路记入会话失败集合：
        // 手动反复点同一条放不了的线路会并行堆起大量代理拉流线程耗尽内存，
        // 记入后该线路在本次会话内不再重复发起（requestLineChange 拦截）
        val curFlag = playLine?.flag ?: v.playFrom
        failedFlags.value = failedFlags.value + curFlag
        // 当前站点（跨站源缓存优先，兜底首页当前站）
        val cached = Players.cachedVideo?.takeIf { it.video.id == v.id }
        val curSite = cached?.site ?: container.videoRepository.currentSite.value?.site
        // 当前站源未开「自动切换站源」→ 不兜底，走原错误提示
        if (curSite == null || !container.settingsRepository.isSiteChangeable(curSite)) {
            return@LaunchedEffect
        }

        // 1) 换下一条线路（同站源内）
        val flags = v.playSources.map { it.flag }
        if (flags.size > 1) {
            val nextFlag = flags.dropWhile { it != curFlag }.drop(1)
                .firstOrNull { it !in failedFlags.value }
            if (nextFlag != null) {
                toastMsg("播放失败，自动切换线路：$nextFlag")
                autoFallbackCount++
                lineFlag = nextFlag
                return@LaunchedEffect
            }
        }

        // 2) 换站源：跨站搜同名影片（仅「参与搜索 + 允许换源」的站点）
        fallbackInProgress = true
        try {
            val curKey = cached?.siteKey ?: curSite.key
            val candidate = container.videoRepository.searchFallbackCandidate(
                title = v.title,
                excludeSiteKeys = failedSiteKeys.value + curKey,
            )
            if (candidate != null) {
                failedSiteKeys.value = failedSiteKeys.value + curKey
                autoFallbackCount++
                // 注意：这里不能清空 failedFlags。清空会让旧站的坏线路重新可点，
                // 用户手点回去 → jar 重新解析 → 失败 → 又自动换站 → 名单再清空，
                // 形成死循环并在几十秒内刷爆堆内存闪退。
                // 代价仅是「新站同名线路被误拦一条」，远小于 OOM 风险。
                val newVideo = candidate.video
                android.util.Log.i(
                    "AutoNext",
                    "by site-fallback ep=$episodeIndex from=${curKey} to=${candidate.site.key} " +
                        "count=$autoFallbackCount err=${Players.state.value.error}",
                )
                toastMsg("播放失败，自动切换站源：${siteShortName(candidate.site.name, candidate.site.key)}")
                // 缓存新站点信息：解析 LaunchedEffect 据此走新站的 playerContent 延迟解析
                Players.cacheVideo(newVideo, candidate.site.key, candidate.site, candidate.jarSpec)
                val newEps = newVideo.playSources.firstOrNull()?.episodes ?: newVideo.episodes
                episodeIndex = episodeIndex.coerceIn(0, (newEps.size - 1).coerceAtLeast(0))
                lineFlag = ""
                video = newVideo
            }
            // 无候选：保留原错误提示（error 未被清除，effect 不会重复触发）
        } finally {
            fallbackInProgress = false
        }
    }

    fun saveProgress() {
        // 历史尚未从本地读出：此时的 episodeIndex/openingMs 都是默认值，
        // 写库会把旧记录（集数/进度/片头）整条覆盖，必须直接跳过
        if (!historyLoaded) return
        val v = video ?: return
        // 本次会话还没真正开播（详情已出、播放地址仍在解析）：player 为空，
        // 位置/时长都是 0，落库会把旧进度清零，必须跳过
        if (!playbackStarted) return
        // 集标题：从实际播放上下文里取（页面 lineEpisodes 可能为空，playbackContext 才是真实数据）
        val epTitle = Players.playbackContext
            ?.takeIf { it.video.id == v.id }
            ?.episodes?.getOrNull(episodeIndex)?.title.orEmpty()
        // 直接从 player 读当前位置，不依赖 state（release 会重置 state，导致最后一次保存读到 0）
        val pos = Players.currentPositionMs()
        val dur = Players.durationMs()
        // 同步片头/片尾标记到播放上下文（后台切集/通知栏用）
        Players.playbackContext?.takeIf { it.video.id == v.id }?.let {
            Players.playbackContext = it.copy(openingMs = openingMs, endingMs = endingMs)
        }
        // 必须走应用级 scope：onDispose（退出页面/切后台）时 rememberCoroutineScope 已取消，
        // 用它 launch 会导致最后一次历史保存被静默丢弃（历史页空记录的根因）
        container.appScope.launch {
            runCatching {
                // 记录视频所在站源：点击历史时按此站源拉详情并续播（与收藏同款）
                val cached = Players.cachedVideo
                val siteKey = cached?.takeIf { it.video.id == v.id }?.siteKey ?: ""
                val siteName = v.sourceName.ifBlank {
                    com.ican.tvplay.ui.components.siteShortName(
                        cached?.takeIf { it.video.id == v.id }?.site?.name.orEmpty(),
                        siteKey,
                    )
                }
                container.historyDao.upsertKeepingCover(
                    HistoryEntity(
                        videoId = v.id,
                        title = v.title,
                        cover = v.cover,
                        categoryName = v.categoryName,
                        episodeIndex = episodeIndex,
                        episodeTitle = epTitle,
                        positionMs = pos,
                        durationMs = dur,
                        updatedAt = System.currentTimeMillis(),
                        openingMs = openingMs,
                        endingMs = endingMs,
                        sourceKey = siteKey,
                        sourceName = siteName,
                        // 记住当前所选线路：从历史续播时恢复同一条线路。
                        // lineFlag 优先（切换线路后状态即时更新），为空时兜底 playLine（首条线路）
                        lineFlag = lineFlag.takeIf { it.isNotBlank() } ?: playLine?.flag.orEmpty(),
                        // 记下这条历史属于哪份接口配置：以后点击时要先切回同一份配置再播
                        configUrl = container.settingsRepository.configUrl.value,
                    ),
                )
            }.onFailure {
                android.util.Log.e("PlayerScreen", "history upsert failed: ${v.id} ep=$episodeIndex", it)
            }
        }
    }

    /**
     * 手动切线统一入口。
     * 不能把失败线路永久拉黑：线路一旦判失败就永久不可用，会导致「同一个线路名在其他集/其他片全部播不了」，
     * 而用户手动点它本就是明确的「再试一次」意图。因此这里只做 400ms 防连点误触，不限制重试次数。
     */
    var lastLineChangeAt by remember { mutableLongStateOf(0L) }
    val requestLineChange: (String) -> Unit = { flag ->
        if (flag != lineFlag) {
            val now = android.os.SystemClock.elapsedRealtime()
            // 仅防连点误触（400ms），不再限制重试次数：用户点线路就是明确的「切过去试一下」意图
            if (now - lastLineChangeAt >= 400L) {
                lastLineChangeAt = now
                // 立即停掉当前画面进入加载态（对齐 fongmi 详情页切线路：先 stopPlaybackForRefresh 再解析），
                // 否则解析新线路（网盘类 jar 秒级）期间旧画面继续播，看起来像"点了没反应"
                Players.beginSwitch()
                lineFlag = flag
                // 切线路后画质列表作废（fongmi selectFlag → renderQualityVisible(false)）
                qualities = emptyList()
                qualityPosition = 0
                qualityRequest = -1
                saveProgress()
            }
        }
    }

    /**
     * 选集统一切换入口：与切线路同款「先停当前再解析」。
     * 点选集立即停掉当前画面进入加载态，避免解析新集（网盘类 jar 秒级）期间旧画面继续播，
     * 看起来像「点了延迟一会才开始加载」。
     */
    val requestEpisodeChange: (Int) -> Unit = { idx ->
        if (idx != episodeIndex) {
            Players.beginSwitch()
            saveProgress()
            // 换集后画质列表作废（fongmi selectEpisode → renderQualityVisible(false)）
            qualities = emptyList()
            qualityPosition = 0
            qualityRequest = -1
            episodeIndex = idx
        }
    }

    /**
     * 切换画质（fongmi VodPlaybackController.selectQuality）：
     * 记住当前播放位置 → 停播进加载态 → 带新的 qualityPosition 重新请求 playerContent，
     * 新源在原位置继续播。只在多画质（qualities.size > 1）时才可能被点到。
     */
    val requestQualityChange: (Int) -> Unit = { pos ->
        if (pos != qualityPosition) {
            // 切换前抓当前进度：fongmi 用 host.getPlayerPosition() 作为 startPositionMs
            pendingPosition = Players.progress.value.positionMs
            Players.beginSwitch()
            qualityRequest = pos
        }
    }

    // ========== 片头/片尾标记（fongmi: onOpening/onEnding 同款规则） ==========

    /** 标记允许的时限：视频 <15 分钟→3 分钟；<30 分钟→6 分钟；否则→10 分钟 */
    fun opEdLimit(duration: Long): Long = when {
        duration < 15 * 60_000L -> 3 * 60_000L
        duration < 30 * 60_000L -> 6 * 60_000L
        else -> 10 * 60_000L
    }

    /** 短按片头：把当前进度标记为片头（fongmi: canSetOpening + setOpening(position)） */
    fun markOpening() {
        val prog = Players.progress.value
        val limit = opEdLimit(prog.durationMs)
        android.util.Log.i("OpEd", "markOpening pos=${prog.positionMs} dur=${prog.durationMs} limit=$limit")
        when {
            prog.durationMs <= 0L || prog.positionMs <= 0L ->
                toastMsg("视频进度未就绪，暂无法标记片头")
            prog.positionMs > limit ->
                toastMsg("当前位置距片头 ${formatMs(prog.positionMs)}，超过标记上限 ${formatMs(limit)}，请靠近片头后再标")
            else -> {
                openingMs = prog.positionMs
                saveProgress()
                // 标记成功不再弹 toast（主人要求），保留上面的未就绪/超限提示
            }
        }
    }

    /** 短按片尾：把当前进度距结尾的时长标记为片尾（fongmi: setEnding(duration - position)） */
    fun markEnding() {
        val prog = Players.progress.value
        val remain = prog.durationMs - prog.positionMs
        val limit = opEdLimit(prog.durationMs)
        android.util.Log.i("OpEd", "markEnding pos=${prog.positionMs} dur=${prog.durationMs} remain=$remain limit=$limit")
        when {
            prog.durationMs <= 0L || prog.positionMs <= 0L ->
                toastMsg("视频进度未就绪，暂无法标记片尾")
            remain !in 1..limit ->
                toastMsg("距片尾还有 ${formatMs(remain)}，超过标记上限 ${formatMs(limit)}，请靠近片尾后再标")
            else -> {
                endingMs = remain
                saveProgress()
                // 标记成功不再弹 toast（主人要求），保留上面的未就绪/超限提示
            }
        }
    }

    // 片尾自动切下一集（fongmi: onTimeChanged → nextEpisode）
    // 防重标记对齐 fongmi VodPlaybackController.manualEndingTriggered：
    // 会话级（remember 无 key）而非 per-episode —— 旧实现 remember(episodeIndex) 在切集瞬间清零，
    // 而此时 Players.progress 还持有上一集的旧进度（pos≈dur），条件再次命中 → 每切一集弹一次
    // 「已跳过片尾」一路连跳到最后一集。fongmi 同款解除条件：只有观测到「片尾区之外」的播放
    // 位置（新集真正开播）才重新武装；旧集残留的尾部进度永远在片尾区内，无法解除。
    var endingAutoNextArmed by remember { mutableStateOf(true) }
    // lineEpisodes 在组合期是普通计算值：搜索进入时详情未回、首次组合拿到的是空列表，
    // 而 LaunchedEffect(episodeIndex) 只在切集时重启 —— 旧闭包会永久持有空列表，
    // 守卫 episodeIndex < lineEpisodes.size - 1 恒为 false，片尾跳过静默失效。
    // rememberUpdatedState 让 collect 每次都读到最新列表（标记/触发的其余状态本就是 State 委托，读的即是新值）
    val triggerLineEpisodes by rememberUpdatedState(lineEpisodes)
    LaunchedEffect(episodeIndex) {
        android.util.Log.i(
            "AutoNext",
            "watch ep=$episodeIndex armed=$endingAutoNextArmed endingMs=$endingMs total=${lineEpisodes.size}",
        )
        Players.progress.collect { prog ->
            val dur = prog.durationMs
            if (!endingAutoNextArmed && dur > 0 && endingMs > 0 &&
                prog.positionMs < dur - endingMs
            ) {
                // 离开片尾区（新集已开播）→ 重新武装，本集片尾允许触发一次
                endingAutoNextArmed = true
            }
            if (endingAutoNextArmed && endingMs > 0 && dur > 0 &&
                endingMs + prog.positionMs >= dur
            ) {
                if (episodeIndex < triggerLineEpisodes.size - 1) {
                    endingAutoNextArmed = false
                    android.util.Log.i(
                        "AutoNext",
                        "by ending-skip ep=$episodeIndex pos=${prog.positionMs} dur=$dur endingMs=$endingMs armed=was-true",
                    )
                    // 到点先暂停旧集（不再继续播片尾剩余内容），并停留 150ms 让暂停帧真正显示出来：
                    // 立即切集时 pause 到 start 只有几毫秒，画面来不及定格，等于没暂停；
                    // 150ms 是人眼可感知的下限，相对切集解析耗时（几百 ms 起）可以忽略。
                    // 「已跳过片尾」提示延后到新集真正开播时（见 playbackStarted 置位处）
                    Players.pause()
                    delay(ENDING_PAUSE_BEFORE_SWITCH_MS)
                    endingSkipPending = true
                    episodeIndex++
                }
            }
        }
    }

    // 站源给了片尾起点（fongmi SkipSegment ending）：等播放器报出总时长再折算成「距片尾 ms」
    // 写进 endingMs，片尾自动切集直接复用上面的老判定，不再引入第二套触发条件。
    LaunchedEffect(episodeIndex, jarEndingStartMs) {
        if (jarEndingStartMs <= 0L) return@LaunchedEffect
        // 用户手动标过片尾时以用户为准
        if (endingMs > 0L) return@LaunchedEffect
        val dur = Players.progress.first { it.durationMs > 0L }.durationMs
        endingMs = (dur - jarEndingStartMs).coerceIn(1L, dur)
        android.util.Log.i("PlayerScreen", "skip: jar ending start=${jarEndingStartMs}ms remain=${endingMs}ms")
        saveProgress()
    }

    // 下集预载（对齐 fongmi VodPreloader）：
    // 1) 总开关 + 预载下集 + EXO 内核才做（fongmi canPreloadNext）；
    // 2) 累计播放满 15 秒才动手（fongmi PRELOAD_DELAY_MS），避免和首缓抢带宽；
    // 3) 网盘 / 本机代理源直接跳过：jar 的 /proxy/play/ 有状态，解析 N+1 会改写代理指向，
    //    当前这集拖动 seek 时就会拿回下一集的数据（详见下方 guard）；
    // 4) 其余源按结果把关：需要二次解析、带 msg（扫码/需 VIP 提示）、非 http(s)、磁力链，
    //    一律不预加载；当前集能正常播，说明这条线路的 playerContent 不需要交互；
    // 5) 解析出的地址存进 PlaySourceCache 并预取首段，切集时命中缓存不再调 jar。
    LaunchedEffect(episodeIndex, lineFlag, playbackStarted) {
        if (!playbackStarted) return@LaunchedEffect
        // 对齐 fongmi canPreloadNext：总开关 + 预载下集 + EXO 内核
        if (!container.settingsRepository.playerPreload.value) return@LaunchedEffect
        if (!container.settingsRepository.playerPreloadNext.value) return@LaunchedEffect
        if (Players.state.value.kernel != Players.Kernel.EXO) return@LaunchedEffect
        val v = video ?: return@LaunchedEffect
        val next = lineEpisodes.getOrNull(episodeIndex + 1) ?: return@LaunchedEffect
        val cachedNow = Players.cachedVideo?.takeIf { it.video.id == v.id }
        val curFlag = playLine?.flag ?: v.playFrom
        // 等本集真正 ready 再发；报错或等太久就放弃这一轮，别在错误挂起后空转
        val st = withTimeoutOrNull(PRELOAD_READY_TIMEOUT_MS) {
            Players.state.first { (it.ready && !it.switching) || it.error != null }
        } ?: return@LaunchedEffect
        if (st.error != null) return@LaunchedEffect
        // 累计播放满 15 秒再预载（fongmi VodPreloader：只在 playing 期间累计，暂停不计时）
        var playedMs = 0L
        while (playedMs < PRELOAD_START_DELAY_MS) {
            val s = Players.state.value
            if (s.error != null || !s.ready) return@LaunchedEffect
            if (s.playing) playedMs += PRELOAD_POLL_MS
            delay(PRELOAD_POLL_MS)
        }
        // 直播流不预载下集（fongmi canPreloadNext：!player.isCurrentMediaItemLive()）
        // 直播 duration 恒为 C.TIME_UNSET → durationMs() == 0，没有"下一集"概念
        if (Players.durationMs() <= 0L) {
            android.util.Log.i("PlayerScreen", "preload skip: live stream (duration unset)")
            return@LaunchedEffect
        }
        // 网盘 / 本机代理源一律不提前解析：jar 的 /proxy/play/ 有状态（按最近一次 playerContent 的分享出数据），
        // 解析 N+1 会把代理内部指向改过去，之后拖动触发 Range 重连就拿回下一集的数据——
        // 进度条不动、内容却变成下一集。前面的 preload 判断在解析之后，那时伤害已经发生，必须挡在这里。
        if (Players.isCurrentSourceLocalProxy()) {
            android.util.Log.i("PlayerScreen", "preload skip: current source is local proxy")
            return@LaunchedEffect
        }
        val cacheKey = PlaySourceCache.key(
            v.id, cachedNow?.site?.key.orEmpty(), curFlag, episodeIndex + 1, -1,
        )
        // 解析扔到应用级 scope 并发跑：用户若在解析途中就点了下一集，切集那侧能 await 同一个任务，
        // 不会重复调一次 playerContent（网盘站一次 5~6 秒，重复发等于把等待翻倍）
        val task = container.appScope.async {
            val src = runCatching {
                when {
                    cachedNow?.site != null -> container.spiderManager.resolvePlayUrl(
                        site = cachedNow.site,
                        jarSpec = cachedNow.jarSpec,
                        playUrl = next.playUrl,
                        flag = curFlag,
                        qualityPosition = -1,
                    )
                    cachedNow != null -> com.ican.tvplay.data.PlaySource(next.playUrl)
                    else -> container.videoRepository.resolvePlaySource(v, next, curFlag, -1)
                }
            }.getOrNull() ?: return@async null
            // fongmi isPreloadable：结果不干净就当没有，切集时照常重新解析
            val skipReason = when {
                src.needParse -> "needParse"
                src.msg.isNotBlank() -> "msg=${src.msg.take(40)}"
                src.url.isBlank() -> "empty url"
                !src.url.startsWith("http") -> "not http"
                isTorrentOnlyLink(src.url) -> "torrent"
                // ISO 光盘镜像不预载（fongmi canPreloadNext：!IsoDiscPreparation.isIso(...)）
                src.url.substringBefore('?').substringBefore('#').lowercase().endsWith(".iso") -> "iso"
                else -> null
            }
            if (skipReason != null) {
                android.util.Log.i("PlayerScreen", "preload skip: $skipReason")
                null
            } else {
                src
            }
        }
        PlaySourceCache.put(cacheKey, task)
        val src = runCatching { task.await() }.getOrNull() ?: return@LaunchedEffect
        Players.preloadNextEpisode(
            key = "${v.id}|$curFlag|${episodeIndex + 1}",
            spec = PlaySpec(
                url = src.url,
                headers = src.headers,
                subs = src.subs,
                format = src.format.takeIf { it.isNotBlank() },
            ),
            format = src.format.takeIf { it.isNotBlank() },
        )
    }

    // 连播：一集播完（STATE_ENDED）后自动进下一集；关掉则停在最后一帧等手动切
    // 音乐模式不在这里切：由音乐播放器自己的播放模式（顺序/列表/单曲）处理
    LaunchedEffect(playerState.ended, savedAutoNext, episodeIndex) {
        if (!playerState.ended || !savedAutoNext) return@LaunchedEffect
        if ((video?.isMusic == true || audioOnlySource) && !explicitVideoSource) return@LaunchedEffect
        if (episodeIndex >= lineEpisodes.size - 1) return@LaunchedEffect
        delay(AUTO_NEXT_DELAY_MS)
        // 停顿期间用户可能手动切集/关连播/退出，结束态已变就放弃
        if (playerState.ended && savedAutoNext) {
            android.util.Log.i(
                "AutoNext",
                "by ended ep=$episodeIndex pos=${Players.progress.value.positionMs} " +
                    "dur=${Players.progress.value.durationMs} err=${Players.state.value.error}",
            )
            episodeIndex++
        }
    }

    // 周期性保存进度
    LaunchedEffect(videoId) {
        while (isActive) {
            delay(PROGRESS_SAVE_INTERVAL_MS)
            if (initialized) saveProgress()
        }
    }

    // 开播即落一条历史（进度可为 0）：防止停留不足一个保存周期就退出导致历史页无记录。
    // 每集只锚定一次；saveProgress 内部走应用级 scope，composition 销毁也能写完。
    var historyAnchorKey by remember { mutableStateOf("") }
    LaunchedEffect(initialized, video?.id, episodeIndex, lineFlag, playerState.playing) {
        val v = video
        if (initialized && v != null && playerState.playing) {
            val key = "${v.id}#$episodeIndex#${lineFlag}"
            if (historyAnchorKey != key) {
                historyAnchorKey = key
                saveProgress()
            }
        }
    }

    // 自动隐藏控制层（fongmi 同款：显示后 5 秒无操作隐藏，交互重置计时）
    // seekDragging 也是 key：拖动开始即挂起倒计时，松手(false)使本 effect 重启重新计 5 秒
    LaunchedEffect(controlsVisible, locked, playerState.playing, controlsTick, seekDragging) {
        if (!controlsVisible || locked || seekDragging) return@LaunchedEffect
        if (playerState.playing) {
            delay(HIDE_DELAY_MS)
            if (playerState.playing && !locked) controlsVisible = false
        }
    }

    // 全屏/放大动画期间自动收起状态栏，缩回小窗收敛后恢复（旋转请求在挂起触发处先行发出）；
    // 进入全屏后的旋转等待期（pendingFullscreen）也要收起系统栏，否则旋转动画中顶部/底部
    // 会露出浅色状态栏/导航栏，看着像视频头尾由白色渐变成黑色
    val immersive = renderFullscreen || landscapeFullscreen || landZooming || portraitZooming ||
        pendingFullscreen != null
    LaunchedEffect(immersive) {
        Players.isFullscreen = immersive
        val activity = context as? Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (immersive) {
            // 沉浸式：隐藏状态栏与导航栏，从边缘上滑可临时唤出
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // 状态栏图标颜色按「状态栏底下实际是什么底色」定，不能无脑跟主题：
    // 竖屏预览页顶部是「状态栏高度」的黑条（PortraitPlayLayout 与视频区统一黑底），
    // 浅色主题下若把图标设成深色就直接糊进黑条里看不见（用户实测返修）。
    // 横屏小窗顶部是主题底色 → 跟主题走；全屏/挂起/缩放动画中系统栏本就是隐藏的，保持浅色图标。
    // 用 SideEffect 每次重组都重设，进出全屏、深浅色切换后都会被纠正，
    // 不会被 enableEdgeToEdge 的配置回调覆盖。
    val darkTheme = LocalDarkTheme.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = landLayout && !immersive && !darkTheme
    }

    // 页面销毁时恢复状态栏（防止全屏中直接退出后状态栏缺失）
    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // 通知栏/后台切集导航：页面存活时通过 episodeIndex 驱动页面解析流
    DisposableEffect(Unit) {
        Players.uiEpisodeNavigator = { target ->
            if (target != episodeIndex) episodeIndex = target
        }
        onDispose { Players.uiEpisodeNavigator = null }
    }

    DisposableEffect(Unit) {
        // X 关闭画中画小窗：Activity 后台触发退出播放页（不销毁 App，回到首页）
        Players.uiExitNavigator = { onBack() }
        onDispose { Players.uiExitNavigator = null }
    }

    // 返回前先暂停：独立 Activity 退场时视频若继续按片源帧率（约 25fps）出帧，
    // 会让系统窗口转场观感被拉低到 25fps；暂停后转场按屏幕刷新率播放。
    // 后台续播模式不暂停，否则退出后会打断「后台播放」。


    // Surface 生命周期
    DisposableEffect(Unit) {
        // 监听 Activity 生命周期：切后台自动 pause（仅「全屏 + 已进 PiP」与后台续播模式除外），回前台 resume
        // 是否从后台（完全不可见）回来：回前台据此决定要不要自动从进度重新解析
        var cameBackFromBackground = false
        val activity = context as? android.app.Activity
        val lifecycle = (activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onPause(owner: LifecycleOwner) {
                // 只有「全屏 + 已在 PiP」才保持播放；预览小窗（非全屏）回桌面一律暂停，
                // 即使后台播放设为「画中画」也不例外（画中画仅全屏时触发，非全屏不回退会留在后台继续播）
                val pipPlaying = activity?.isInPictureInPictureMode == true && Players.isFullscreen
                if (!pipPlaying && backgroundMode != BACKGROUND_ON) {
                    Players.onPause()
                }
            }
            // 平板横屏预览小窗上滑回桌面时，部分 ROM 只走 onStop 不走 onPause 兜底：
            // Activity 完全不可见时强制 pause（与 onPause 同条件，幂等无副作用）
            override fun onStop(owner: LifecycleOwner) {
                val pipPlaying = activity?.isInPictureInPictureMode == true && Players.isFullscreen
                if (!pipPlaying && backgroundMode != BACKGROUND_ON) {
                    Players.onPause()
                    cameBackFromBackground = true
                }
            }
            // 后台期间播放器的重试会耗尽恢复预算（httpRefreshCount / autoFallbackCount），
            // 回前台就只剩错误页、无法续播。这里重置预算并从上次进度重新解析，
            // 等价于错误页下拉刷新，用户不用手动操作
            override fun onResume(owner: LifecycleOwner) {
                Players.onResume()
                if (!cameBackFromBackground) return
                cameBackFromBackground = false
                if (playerState.error != null) {
                    httpRefreshCount = 0
                    autoFallbackCount = 0
                    onRefreshErrorPlayback()
                }
            }
        }
        lifecycle?.addObserver(lifecycleObserver)

        onDispose {
            lifecycle?.removeObserver(lifecycleObserver)
            val isConfigChange = activity?.isChangingConfigurations == true
            // 屏幕旋转：只保存进度 + 解锁方向，不 release 播放器（单例保持播放）
            if (isConfigChange) {
                activity.restoreDefaultOrientation()
                saveProgress()
            } else {
                // 真正退出：保存进度；仅「后台播放」模式转交前台服务后台续播（不销毁播放器）；
                // 「画中画」只负责全屏切后台自动进小窗，返回退出播放页应直接停止
                saveProgress()
                if (backgroundMode == BACKGROUND_ON && Players.isAlive()) {
                    Players.detachForBackground()
                } else {
                    Players.release()
                    PlaybackService.stop(context)
                }
                // 清全屏标记：否则退出后 isFullscreen 残留 true，首页按 Home 会误触自动画中画
                Players.isFullscreen = false
                activity.restoreDefaultOrientation()
            }
        }
    }

    // 退全屏（返回键 / 预测返回手势共用）：只负责把「全屏 → 小窗」这一段动画起起来
    fun exitFullscreen() {
        if (landscapeFullscreen) {
            // 平板横屏直进的全屏：立即卸载全屏覆盖层，PlayerView 执行缩回动画，
            // 动画期间只有纯视频，结束后恢复横版小窗（同样不弹工具栏）
            fullscreen = false
            controlsVisible = false
            landscapeFullscreen = false
            landZooming = true
            zoomStartedAt = android.os.SystemClock.elapsedRealtime()
            landZoomToken++
        } else if (portraitFullscreen) {
            // 竖屏全屏：不旋转，播放器缩回预览小窗（缩放动画），收敛后再挂详情信息流
            fullscreen = false
            controlsVisible = false
            portraitFullscreen = false
            portraitZooming = true
            zoomStartedAt = android.os.SystemClock.elapsedRealtime()
            portraitZoomToken++
        } else if (pendingFullscreen == true) {
            // 还在等旋转进全屏（画面尚未铺满）：直接撤销挂起并恢复方向，别让它继续转成全屏
            (context as? Activity).restoreDefaultOrientation()
            pendingFullscreen = null
        } else {
            // 照搬 fongmi VideoActivity.exitFullscreen 的顺序：
            // 1) 先立即退全屏（系统栏回来、解掉 MIUI「视频全屏」的方向锁）；
            // 2) 再请求 USER_PORTRAIT 把屏幕转回竖屏（不等旋转落地才收敛，返回随时可用）；
            // 3) 2 秒后把方向控制权还给系统（fongmi 的 App.post(setOrient, 2000) → FULL_USER）。
            // 之前「等旋转 + 超时兜底」的问题是系统不转屏时会落在横版小窗，而 pending 还会吞掉返回。
            fullscreen = false
            controlsVisible = false
            pendingFullscreen = null
            // 转屏到位前继续铺满视频、不切当前方向的布局（否则竖屏入口返回时会先闪一下平板横版样式）
            exitRotating = true
            val activity = context as? Activity ?: return
            activity.window.decorView.post {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
                activity.window.decorView.postDelayed({
                    // 这 2 秒里又进了全屏就别抢方向（进全屏自己会请求 SENSOR_LANDSCAPE）
                    if (!fullscreen && pendingFullscreen == null) activity.restoreDefaultOrientation()
                }, 2000)
            }
        }
    }

    // 退出播放页时抓当前画面当「继续观看」横图：挂到 PlayerActivity.finish() 统一触发，
    // 覆盖系统返回手势/顶部返回/画中画关闭等所有出口，抓帧落盘后再真正 finish
    fun captureContinueFrameBeforeExit(onDone: () -> Unit) {
        // 暂停放在抓帧落盘之后：避免 SurfaceView 已暂停导致 PixelCopy 读不到当前帧；
        // 退出前暂停仍能保持原效果（转场按屏幕刷新率播放，后台续播模式不暂停）
        val done = {
            if (backgroundMode != BACKGROUND_ON) Players.onPause()
            onDone()
        }
        val v = video
        val audioOnly = (v?.isMusic == true || audioOnlySource) && !explicitVideoSource
        if (v == null || v.id.isBlank() || audioOnly || !playbackStarted) {
            done()
            return
        }
        captureExitFrame(sharedPlayerView, playerState.videoAspectRatio) { frame ->
            if (frame == null) {
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.d("ContinueFrame", "capture failed video=${v.id}")
                }
                done()
            } else {
                container.appScope.launch {
                    val saved = runCatching { ContinueFrameStore.save(context, v.id, frame) }
                        .getOrDefault(false)
                    if (com.ican.tvplay.BuildConfig.DEBUG) {
                        android.util.Log.d(
                            "ContinueFrame",
                            "saved=$saved video=${v.id} ${frame.width}x${frame.height}",
                        )
                    }
                    withContext(Dispatchers.Main) { done() }
                }
            }
        }
    }
    val latestCaptureBeforeExit = rememberUpdatedState { onDone: () -> Unit ->
        captureContinueFrameBeforeExit(onDone)
    }
    val playerActivity = context as? PlayerActivity
    DisposableEffect(playerActivity) {
        playerActivity?.beforeFinish = { done -> latestCaptureBeforeExit.value(done) }
        onDispose {
            playerActivity?.beforeFinish = null
        }
    }

    fun handleBack() {
        // 锁定状态下屏蔽返回（对齐 fongmi isLock() 拦截语义），
        // 系统侧滑/返回键不退出全屏、不退出页面，解锁后恢复
        if (locked) return
        // 退全屏的转屏过渡期（约 200~300ms）：返回先消费掉，别在过渡中把播放页一起退出
        if (exitRotating) return
        // 放大/缩回动画进行中忽略返回，避免动画中途退出页面；
        // 但动画卡住（配置变化打断收敛协程）超过 400ms 就强制回到小窗稳态，
        // 否则 landZooming/portraitZooming 残留 true 会把返回永久吞掉（这一下仍算被消费，下次返回即生效）
        if (landZooming || portraitZooming) {
            if (android.os.SystemClock.elapsedRealtime() - zoomStartedAt < 400L) return
            landZooming = false
            portraitZooming = false
            landscapeFullscreen = false
            portraitFullscreen = false
            fullscreen = false
            controlsVisible = false
            (context as? Activity).restoreDefaultOrientation()
            return
        }
        // 全屏相关状态一律先退全屏：之前只判 fullscreen，
        // 旋转挂起（pendingFullscreen 非空）时返回被 BackHandler 吞掉、又走不到退页面 → 返回失效
        if (fullscreen || pendingFullscreen != null || landscapeFullscreen || portraitFullscreen) {
            exitFullscreen()
            return
        }
        // release / 后台续播转交由 onDispose 统一处理（popBackStack 后触发）；
        // 退出前的抓帧、暂停都在 PlayerActivity.finish() 的 beforeFinish 钩子里做
        onBack()
    }
    // 返回键 / 三键导航：退回最稳的 BackHandler（手势导航那一侧由下面的预测返回接管）
    // 挂起态也要接管：否则旋转等待中按返回会直接退出播放页
    BackHandler(
        enabled = fullscreen || pendingFullscreen != null || exitRotating || landZooming || portraitZooming,
    ) { handleBack() }

    // 手势导航的预测返回：targetSdk 37 在 Android 16 上预测返回已无法关闭
    // （manifest 的 enableOnBackInvokedCallback=false 从 36 起失效），只挂 BackHandler 时
    // 系统会先自播一段「窗口缩小 + 变暗 + 左侧手势箭头」的关闭预览，抬手被我们消费掉再弹回，
    // 再跑自己的 zoom-out → 两段动画叠在一起（录屏 6.30s 整屏变暗帧）。
    // 这里只消费系统进度、不提前动画面：手势过程中画面完全静默（系统也不再自播关闭预览），
    // 抬手越过阈值（flow 正常结束）才走原 handleBack 逻辑；
    // 手势取消则什么都不做——不能像上一版那样「进度一出现就缩放、取消再反向弹回」，
    // 否则用户看到的是滑一下闪一下、实际没退出去。
    PredictiveBackHandler(
        enabled = fullscreen || pendingFullscreen != null || exitRotating || landZooming || portraitZooming,
    ) { progress ->
        try {
            progress.collect { p ->
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.i("PbTrace", "predictive progress=$p")
                }
            }
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                android.util.Log.i("PbTrace", "predictive committed → handleBack")
            }
            handleBack()
        } catch (cancelled: CancellationException) {
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                android.util.Log.i("PbTrace", "predictive cancelled: ${cancelled.message}")
            }
        }
    }

    // 播完（STATE_ENDED）后进/退全屏：播放器不再输出新帧，尺寸变化后上一帧仍按旧尺寸渲染，
    // 表现为「全屏里缩着一个小画面」。这里只强制一次重排让 media3 重算 contentFrame；
    // 视频层本身已恒等于片源比例，重排后旧帧是等比放大，不会缩在角落。
    // 不再 seekTo(结尾前一帧)：MTK 解码器在越界位置上会吐一个未写满的空缓冲，
    // 表现为整块纯蓝（#000D7F）盖住视频区（用户实测：播完后双击进全屏必现）。
    fun refreshEndedFrame() {
        sharedPlayerView.requestLayout()
    }

    // PiP 画中画：系统会把整个 Activity 窗口直接缩小，因此不切换视图子树
    // （同一个 PlayerView 跨 AndroidView 节点 reparent 有崩溃风险），
    // 只在原布局上让视频铺满、隐藏全部覆盖层与信息流（对齐 fongmi 行为）

    val current = video
    // 音乐播放器模式：等播放结果就绪后再判定；命中明确视频（MV）则走视频播放。
    // 同一视频已确认是音乐源后（musicSessionVideoId），切歌解析期间保持音乐模式不退出，
    // 避免页面落回整屏转圈、控件重新渐显。
    val musicSession = current != null && musicSessionVideoId == current.id
    val musicMode = current != null && !explicitVideoSource &&
        ((playResultReady && (current.isMusic || audioOnlySource || entryMusicHint)) || musicSession)
    // 音乐源条目在播放结果就绪前的中性过渡：既不先暴露视频骨架，也不提前进音乐页
    val pendingMusicEntry = !playResultReady && !musicSession && !inPip && !renderFullscreen &&
        pendingFullscreen == null && !exitRotating &&
        (entryMusicHint || current?.isMusic == true)
    val musicPlayMode = MusicPlayMode.of(savedMusicPlayMode)

    // 音乐收藏状态同步
    LaunchedEffect(musicMode, current?.id) {
        val v = current
        if (musicMode && v != null) {
            musicCollected = runCatching { container.favoriteDao.isFavorite(v.id) }.getOrDefault(false)
        }
    }

    // 音乐播完按播放模式处理（对齐 CatTV MusicPlayerViewModel.songCompletedAction）：
    // 单曲循环重播 / 列表循环下一首（到底回第一首）/ 顺序播放下一首（到尾停）
    LaunchedEffect(musicMode, playerState.ended, musicPlayMode, episodeIndex, lineEpisodes.size) {
        if (!musicMode || !playerState.ended) return@LaunchedEffect
        delay(300L)
        when (musicPlayMode) {
            MusicPlayMode.SINGLE -> {
                PlaybackAction.dispatch(PlaybackIntent.SeekTo(0L))
                Players.onResume()
            }
            MusicPlayMode.LIST -> if (lineEpisodes.isNotEmpty()) {
                requestEpisodeChange((episodeIndex + 1) % lineEpisodes.size)
            }
            MusicPlayMode.ORDER -> if (episodeIndex < lineEpisodes.size - 1) {
                requestEpisodeChange(episodeIndex + 1)
            }
        }
    }

    // video 加载中 → 黑底转圈过渡页（LaunchedEffect 是异步的，初始帧 video 必为 null，
    // 不能立即渲染错误页，否则加载期间会闪错误页）
    if (current == null) {
        // PiP 理论上只在播放中（current 非空）进入；极端时序下给纯黑兜底，
        // 避免空数据把错误页/信息流投进画中画
        if (inPip || !initialized) {
            // 音乐源入口在详情在途阶段走中性转圈，不画竖屏视频骨架
            if (!inPip && entryMusicHint) {
                NeutralLoadingTransition()
                return
            }
            if (landLayout) {
                // 横版档位（平板，含平板竖屏）/ 转屏挂起期：沿用原来的整屏黑兜底
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!inPip) {
                        ArcStretchSpinner(size = 36.dp, strokeWidth = 3.dp, color = Color.White)
                    }
                }
                return
            }
            // 竖屏加载期骨架：与详情页同款（状态栏黑条 + 满宽 16:9 黑窗 + 下方主题色信息区），
            // 转圈画在黑窗里。此前这里是整屏黑过渡页，详情回来后整块黑"收成小窗"，
            // 观感上像预览区先铺满整屏再缩回去；改成骨架后首帧小窗就是最终尺寸。
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface),
            ) {
                val density = LocalDensity.current
                val screenW = maxWidth
                val screenH = maxHeight
                val topInset = rememberStatusBarTopDp()
                // 小窗被两指缩到极小时，「预览区高度上限」可能低于 150dp（实测 138.67dp），
                // coerceIn 的下限大于上限会直接抛 IllegalArgumentException 闪退：
                // 先夹住上限，再把下限压到上限以内（窗极小的时候按可用高度取满）。
                val previewMaxH = ((screenH - topInset) / 2f).coerceAtLeast(0.dp)
                val previewH = with(density) {
                    (screenW.toPx() * (1f / Players.DEFAULT_VIDEO_ASPECT_RATIO)).toDp()
                }.coerceIn(minOf(150.dp, previewMaxH), previewMaxH)
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(topInset)
                            .background(Color.Black),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewH)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!inPip) {
                            ArcStretchSpinner(size = 36.dp, strokeWidth = 3.dp, color = Color.White)
                        }
                    }
                }
            }
            return
        }
        PlayerErrorScreen(
            playerError = playerState.error,
            // 豆瓣条目（内置线路）走到这里 = 九条线路都没有这部片，只剩「返回」就没有出路了：
            // 把片名交给主页去开跨站源搜索
            searchKeyword = com.ican.tvplay.data.remote.DoubanRoutePlay.titleOf(videoId).ifBlank { null },
            onSearch = { keyword ->
                Players.requestSearch(keyword)
                handleBack()
            },
            onBack = { handleBack() },
        )
        return
    }

    // 根：视频 View 常驻最底层，不随布局切换重建（Surface 不销毁 → 切换无黑屏），
    // 竖屏控制层/信息流、全屏控制层作为覆盖层画在其上。
    // BoxWithConstraints 提供整屏尺寸，供横屏小窗→全屏放大动画插值。
    // 缩放过程中露出的背景直接使用主题背景色（不做黑↔主题色渐变，
    // 避免动画中途出现与主题不一致的灰色板块）
    val rootBackground = if (landZooming || portraitZooming) {
        // 小窗↔全屏缩放动画中：根背景必须与信息列/下方区块同为主题色。
        // 点全屏时 landscapeFullscreen 在动画开始就置 true，若让它走下面的纯黑分支，
        // 横版布局未显式刷底色的空档（播放器上方/左侧、信息列底部与下方区块之间）
        // 会透出黑色，与刷白的区块拼成黑白块
        MiuixTheme.colorScheme.surface
    } else if (inPip || pipExitHold || renderFullscreen || exitRotating || pendingFullscreen != null || landscapeFullscreen) {
        Color.Black
    } else {
        MiuixTheme.colorScheme.surface
    }
    // 播放期间保持屏幕常亮（fongmi 同款：播放中 FLAG_KEEP_SCREEN_ON，暂停/退出恢复）
    val activity = context as? Activity
    DisposableEffect(playerState.playing) {
        val window = activity?.window
        if (playerState.playing) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBackground)
            // 横屏缩放时信息列/下方区块滑出屏幕的部分需要裁剪（等价 ViewGroup 默认 clipChildren）
            .clipToBounds(),
    ) {
        val density = LocalDensity.current
        val screenW = maxWidth
        val screenH = maxHeight
        // 状态栏高度：横屏小窗的顶部起点，对齐 fongmi 的静态占位做法
        // （activity_video.xml 里 statusBar 占位 View + video 的 layout_below，由 inset 回调写入高度，
        // 不参与任何缩放动画）。关键点是「首帧就必须拿到真实值」：
        // Compose 的 WindowInsets 在页面首次组合时可能仍为 0（inset 回调晚一帧），
        // 那会让小窗先贴顶、随后再下落到正确位置。这里直接读窗口度量里的状态栏 inset：
        // 组合期即同步可用，且与系统栏可见性无关（全屏隐藏状态栏也不影响），值恒定。
        val statusBarTop = rememberStatusBarTopDp()
        // 视频宽高比：播放器 onVideoSizeChanged 报出（宽/高），未就绪时按 16:9 兜底
        val videoRatio = playerState.videoAspectRatio.takeIf { it > 0f }
            ?: Players.DEFAULT_VIDEO_ASPECT_RATIO
        // 竖屏预览小窗高度照抄 fongmi VideoActivity.changeHeight（app/src/mobile/.../VideoActivity.java）：
        //   高 = 屏宽 ×（视频高 / 视频宽），夹在 [150dp, (屏高 - 状态栏) / 2]；宽度恒满屏，只改高度。
        // 效果：16:9 = 屏宽×0.5625；2.35:1 银幕变矮不再留上下黑边；
        // 竖屏片源（9:16）算出来超上限就压到半屏高，画面在满宽黑框里居中、左右留黑边。
        // 触发时机等价 fongmi 的 onSizeChanged → changeHeight()：比例一变就重算。
        // 用「竖屏归一化」的屏幕尺寸算：横屏时 screenW 是长边（872.7dp），直接套进去
        // 目标高度会被夹到 (392.7-44)/2 ≈ 174.4dp = 479px，等转回竖屏目标变 460px，
        // animateDpAsState 又用 300ms 走这段差值 → 小窗落地后还要往上蹭 10px（日志 131→121）。
        // 取 min/max 后两种方向算出的目标恒等，转屏不再触发这段高度动画。
        val portraitW = minOf(screenW, screenH)
        val portraitH = maxOf(screenW, screenH)
        // 同 previewH：超小窗时 150dp 下限会大于「可用高度一半」的上限，coerceIn 直接崩，先压住上限
        val portraitPreviewMaxH = ((portraitH - statusBarTop) / 2f).coerceAtLeast(0.dp)
        val portraitPreviewTargetH = with(density) {
            (portraitW.toPx() * (1f / videoRatio)).toDp()
        }.coerceIn(minOf(150.dp, portraitPreviewMaxH), portraitPreviewMaxH)

        // 横屏小窗↔全屏放大/缩回过渡：宽/高/顶部偏移连续插值，
        // PlayerView 全程不重建，只有画面在放大，不挂任何控制层
        // 五个动画值保留为 State<Dp>（不委托）：使用方全部在布局/绘制阶段 lambda 内读取，
        // 动画进行期间不触发逐帧重组
        val expandTransition = updateTransition(
            targetState = landscapeFullscreen,
            label = "landPlayerExpand",
        )
        // 横屏小窗固定 16:9（硬性要求：不跟随视频比例）。但宽/高像素必须「同源取整」：
        // 若宽度与高度各自独立 roundToPx()，盒子的真实像素比例会偏离 16:9 约 1px，
        // 填充/裁剪模式下 ExoPlayer 的 SurfaceView（按容器宽度 f2i 截断高度）底部会露出一条细黑线。
        // 因此高度按「宽度像素 × 9/16」取整后再还原为 Dp，保证 heightPx = round(widthPx × 9/16)。
        val smallLandW = screenW * LAND_PLAYER_WIDTH_FRACTION
        val smallLandH = with(density) { (smallLandW.toPx() * (9f / 16f)).roundToInt().toDp() }
        val animWidth = expandTransition.animateDp(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animWidth",
        ) { expanded ->
            if (expanded) screenW else smallLandW
        }
        val animHeight = expandTransition.animateDp(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animHeight",
        ) { expanded ->
            if (expanded) screenH else smallLandH
        }
        val animTop = expandTransition.animateDp(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animTop",
        ) { expanded -> if (expanded) 0.dp else statusBarTop }
        // 横屏小窗左缘：对齐页面左基线（手机 16dp / 平板 24dp），放大到全屏时收回到 0
        val pageHorizontal = pageHorizontalPadding()
        val animLeft = expandTransition.animateDp(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animLeft",
        ) { expanded -> if (expanded) 0.dp else pageHorizontal }
        // 设备屏幕物理圆角（全屏时视频四角与屏幕边角贴合）；取不到（非圆角屏/低版本）时退回 16dp
        val deviceCorner = remember {
            val radiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context as? Activity)?.display
                    ?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)
                    ?.radius ?: 0
            } else {
                0
            }
            if (radiusPx > 0) with(density) { radiusPx.toDp() } else Spacing.corner
        }
        // 圆角随放大/缩回同步插值：小窗 16dp → 全屏=设备屏幕圆角，
        // 这样放大最后一帧与全屏布局的圆角完全一致，切换时不跳变
        val animCorner = expandTransition.animateDp(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animCorner",
        ) { expanded -> if (expanded) deviceCorner else Spacing.corner }
        // 横屏小窗描边淡出进度：开始放大即从 1→0 渐隐，缩回小窗时 0→1 渐显回来
        val animBorderAlpha = expandTransition.animateFloat(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "animBorderAlpha",
        ) { expanded -> if (expanded) 0f else 1f }

        // 动画收敛后处理：放大结束挂全屏布局（纯净画面起手）；
        // 缩回期间横版布局全程渲染，信息列/下方区块锚定视频边缘跟随滑入滑出（fongmi ChangeBounds）
        LaunchedEffect(landZoomToken) {
            if (landZooming) {
                snapshotFlow {
                    !expandTransition.isRunning &&
                        expandTransition.currentState == expandTransition.targetState
                }.first { it }
                if (landscapeFullscreen) {
                    // 放大完成：挂全屏布局，工具栏默认隐藏
                    landZooming = false
                    fullscreen = true
                    controlsVisible = false
                    refreshEndedFrame()
                } else {
                    // 缩回完成：恢复方向自由并显示状态栏（组件位置均由动画值驱动，无 inset 跳变）
                    controlsVisible = false
                    val activity = context as? Activity
                    activity.restoreDefaultOrientation()
                    if (activity != null) {
                        WindowCompat.getInsetsController(
                            activity.window, activity.window.decorView,
                        ).show(WindowInsetsCompat.Type.statusBars())
                    }
                    landZooming = false
                    refreshEndedFrame()
                }
            }
        }
        // 竖屏画面内容的尺寸由我们自己算，不看 media3 的 resizeMode：
        // media3 在「裁剪」下会把内层 AspectRatioFrameLayout 撑到 1880x3342（比小窗高 3 倍）
        // 这类「铺满不留边」的尺寸，溢出部分没有被裁剪，直接画到信息流上（实测画面到 2290px）。
        // 所以这里按三种档位直接给出画面矩形，PlayerView 恒 FIT，超出部分由外层 Box 裁掉：
        //   原始 = 等比装进框内（contain）；裁剪 = 等比铺满框（cover，超出裁掉）；填充 = 拉伸铺满
        // 预览框 = 状态栏之下满宽 16:9；全屏框 = 整屏。缩放期间在这两套矩形之间插值。
        fun contentSizeFor(boxW: Dp, boxH: Dp): Pair<Dp, Dp> = when (playerState.scaleMode) {
            Players.ScaleMode.FIT -> {
                val h = minOf(boxH, boxW / videoRatio)
                Pair(h * videoRatio, h)
            }
            Players.ScaleMode.ZOOM -> {
                val h = maxOf(boxH, boxW / videoRatio)
                Pair(h * videoRatio, h)
            }
            Players.ScaleMode.FILL -> Pair(boxW, boxH)
        }
        // 竖屏小窗↔竖屏全屏缩放：起点 = 预览小窗（满宽、按片源比例的高度、状态栏以下），
        // 终点 = 铺满整屏（顶部 0、高 = 屏高），收敛后由 fullscreen 分支接管。
        // 关键：几何全部只由一个进度值 pExpand 驱动，画面内容矩形每帧都从「当前框高」
        // 按片源比例重新推导（contentSizeFor 是纯函数），动画全程画面比例恒等于片源。
        // 此前宽/高各自独立插值，中间帧的矩形比例会跑偏，竖屏片源双击放大时
        // 表现为画面/黑框轻微跳动（竖屏片源宽高变化幅度最大，最明显）。
        val portraitTransition = updateTransition(
            targetState = portraitFullscreen,
            label = "portraitPlayerExpand",
        )
        val pExpand = portraitTransition.animateFloat(
            transitionSpec = { tween(LAND_ZOOM_DURATION_MS, easing = FastOutSlowInEasing) },
            label = "pExpand",
        ) { expanded -> if (expanded) 1f else 0f }
        // 以下几何值一律走 derivedStateOf：只在布局/绘制阶段读取时求值，
        // 动画逐帧不会触发重组（与原先 State<Dp> 的用法一致）
        val pAnimWidth = remember(screenW) { derivedStateOf { screenW } }
        // 目标高度平滑过渡：片源比例报出后（16:9 → 竖屏 9:16 等）小窗"长高/变矮"而不是跳一下，
        // 对齐 fongmi VideoActivity.changeHeight 的 300ms 动画
        val animatedPreviewTargetH = animateDpAsState(
            targetValue = portraitPreviewTargetH,
            animationSpec = tween(PREVIEW_HEIGHT_ANIM_MS, easing = LinearOutSlowInEasing),
            label = "previewTargetH",
        )
        val pAnimHeight = remember(animatedPreviewTargetH, screenH) {
            derivedStateOf { lerp(animatedPreviewTargetH.value, screenH, pExpand.value) }
        }
        val pAnimTop = remember(statusBarTop) {
            derivedStateOf { lerp(statusBarTop, 0.dp, pExpand.value) }
        }
        val pContentWidth = remember(pAnimHeight, playerState.scaleMode, videoRatio) {
            derivedStateOf { contentSizeFor(screenW, pAnimHeight.value).first }
        }
        val pContentHeight = remember(pAnimHeight, playerState.scaleMode, videoRatio) {
            derivedStateOf { contentSizeFor(screenW, pAnimHeight.value).second }
        }
        // 竖屏预览小窗无圆角（用户要求直角满宽铺），缩放期间也不插值圆角：
        // 收敛后由 fullscreen 分支按设备屏幕圆角裁剪，圆角落在黑边上本来就看不见

        LaunchedEffect(portraitZoomToken) {
            if (portraitZooming) {
                snapshotFlow {
                    !portraitTransition.isRunning &&
                        portraitTransition.currentState == portraitTransition.targetState
                }.first { it }
                if (portraitFullscreen) {
                    // 放大完成：挂全屏布局，工具栏默认隐藏（与横屏同一手感）
                    portraitZooming = false
                    fullscreen = true
                    controlsVisible = false
                    refreshEndedFrame()
                } else {
                    // 缩回完成：恢复系统栏并撤掉缩放态。
                    // 竖屏布局的首屏高度全部由动画值驱动（不再读 statusBars inset），
                    // 所以系统栏出现/消失都不会改变布局尺寸，无需再等帧对齐
                    val activity = context as? Activity
                    activity?.let {
                        WindowCompat.getInsetsController(it.window, it.window.decorView)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                    portraitZooming = false
                    controlsVisible = false
                    activity?.restoreDefaultOrientation()
                    refreshEndedFrame()
                }
            }
        }

        // 竖屏（稳态 + 缩放）：外框只当黑底，视频层按片源比例居中贴在框内。
        // 直接逐帧改 PlayerView 尺寸时，media3 的黑边重排跟不上每帧变化，动画中途画面被压扁
        // （录屏 4.20s 1080×1380、4.24s 1080×1560，正常应 1080×1920），最后一帧才回正 → 「抖/跳」。
        // 让视频层比例恒等于片源后，Surface 重采样滞后最多表现为一次整体轻微缩放，永不变形；
        // 且首尾像素与静止小窗、全屏稳态完全重合（黑边本来就该是黑的）。
        // 其余分支（全屏 / 横屏 / 画中画）保持原样：盒子本身就是稳态尺寸，交给 media3 自身 FIT
        // 竖屏（非全屏、非横屏）画面几何一律由我们自己算，PlayerView 恒 FIT，
        // 所以这个分支对三种档位都走同一套「内容矩形 + 居中 + 外层裁剪」
        // 旋转挂起、屏幕还没转过去时也要沿用自算矩形 + FIT：否则 letterboxed 一落 false，
        // resizeMode 立刻切到 scaleMode，media3 重量一次 contentFrame，画面会先缩一下再转
        // 退全屏等转屏（exitRotating）必须排除：那一刻外框还是铺满整屏，若仍按预览小窗
        // 内容尺寸居中，SurfaceView 会真的把画面缩成预览大小浮在屏幕正中（转屏完成后再跳回顶部）。
        // 汉一帧都不该出现，所以这段时间内层一律铺满外框，交给 media3 按当前档位出画
        val letterboxed = !inPip && !pipExitHold && !renderFullscreen && !exitRotating &&
            (pendingFullscreen == null || !isLandscape) && !landLayout

        // 播完态「静帧替身」：STATE_ENDED 之后解码器已经停了，这时再 resize TextureView，
        // Android 要么重新分配一块没写过的空缓冲（未写入的 YUV → 深蓝块），
        // 要么保留旧缓冲但变换矩阵还是旧尺寸（画面缩到左上角）。
        // 手机和平板都会中，和播放内核无关，只跟「播完后还去改 surface 尺寸」有关。
        // 所以播完那一刻抓一帧存成位图，播完期间视频区只显示这张图、真实 surface 隐藏；
        // 之后进/退全屏、侧滑缩放都只是缩放一张图片，surface 怎么 resize 都无所谓。
        // 恢复播放 / 切集 / seek（state 离开 ENDED）时丢弃这张图，把画面交回 surface。
        var endedFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        LaunchedEffect(playerState.ended) {
            if (!playerState.ended) {
                if (endedFrame != null) endedFrame = null
                return@LaunchedEffect
            }
            if (endedFrame != null) return@LaunchedEffect
            // 抓帧偶尔会赶在最后一帧上屏之前，最多重试 3 次
            var captured: android.graphics.Bitmap? = null
            var attempt = 0
            while (captured == null && attempt < 3) {
                if (attempt > 0) delay(120)
                captured = runCatching { findTextureView(sharedPlayerView)?.bitmap }.getOrNull()
                attempt++
            }
            val raw = captured
            if (raw != null) {
                val cropped = cropToContent(raw, videoRatio)
                endedFrame = cropped.asImageBitmap()
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.i(
                        "PipTrace",
                        "endedFrame ${cropped.width}x${cropped.height} " +
                            "raw=${raw.width}x${raw.height} ratio=$videoRatio",
                    )
                }
            } else {
                android.util.Log.w("PipTrace", "endedFrame capture failed")
            }
        }

        // 在组合期读一次状态：AndroidView 的 update lambda 不是组合上下文，
        // 直接在里面读 State 不会触发重组，所以先取到局部变量
        val endedFrameSnapshot = endedFrame

        Box(
            modifier = when {
                // 画中画（含退出过渡）：铺满整个（已被系统缩小的）Activity 窗口
                inPip || pipExitHold -> Modifier.fillMaxSize()
                // 全屏（手机旋转 / 平板横屏）：无条件铺满，fongmi MATCH_PARENT 同款。
                // 平板横屏全屏稳态若走下面 isLandscape 定尺寸分支（宽高取自 Configuration），
                // PiP 退出放大期间可能拿到中间态尺寸，Surface 与系统动画窗口错位跳变
                renderFullscreen -> Modifier.fillMaxSize().clip(SquircleShape(deviceCorner))
                // 旋转挂起、屏幕还没转过去：几何/位置/比例全部冻结在竖屏小窗，
                // 不提前铺满、也不切 resizeMode，点全屏到真正转起来之间画面一帧都不动
                pendingFullscreen != null && !isLandscape ->
                    Modifier
                        .offset { IntOffset(0, pAnimTop.value.roundToPx()) }
                        .animatedSize(pAnimWidth, pAnimHeight)
                // 旋转挂起、已横过来只等 fullscreen 落位：直接铺满，跳过横版 38% 小窗那一帧。
                // 这里不叠加 clip：旋转过渡只有 200~300ms，四角都是黑底看不出圆角差异，
                // 省掉一次离屏图层合成（interop TextureView 上这笔开销不小，双击后更跟手）
                pendingFullscreen != null -> Modifier.fillMaxSize()
                // 退全屏等旋转：继续铺满（此刻还没转回竖屏，切横版小窗会先闪一下平板样式）。
                // 必须带上 isLandscape：屏幕一翻到竖屏、exitRotating 还没被 LaunchedEffect 清掉时，
                // 若仍走这一支，外框还是铺满整屏、内层却已按预览高度出画，画面就缩在屏幕正中闪几帧。
                // 加上 isLandscape 后，配置一变就落到竖屏分支，框和画面同时落在最终小窗位置
                exitRotating && isLandscape -> Modifier.fillMaxSize()
                // 横版档位（平板，含平板竖屏）：小窗静止态、放大/缩回动画中、已放大全屏
                // 全程使用同一套 offset/宽高修饰符（静止值恰为 38% 小窗），
                // 不在动画修饰符与 statusBarsPadding 静态修饰符之间切换，避免收敛瞬间上跳
                // 圆角：graphicsLayer + Offscreen 离屏合成，TextureView 与 SurfaceView 都能裁到
                // （Surface 本来不吃父级裁剪，靠离屏合成兜住，代价是这一档每帧多一次整幅拷贝）；
                // 小窗 16dp，放大过程中与窗口同步插值到设备屏幕圆角
                landLayout ->
                    Modifier
                        // 动画值全部在布局/绘制阶段的 lambda 内读取：放大/缩回动画期间本分支不触发逐帧重组
                        .offset { IntOffset(animLeft.value.roundToPx(), animTop.value.roundToPx()) }
                        .animatedSize(animWidth, animHeight)
                        .graphicsLayer {
                            shape = SquircleShape(animCorner.value)
                            clip = true
                            // 离屏合成：圆角边缘只做一次抗锯齿，避免视频层与覆盖层边缘各自的
                            // 半透明像素叠出弧线黑边。
                            // HDR 片源（EXO 读到 PQ/HLG → forceSurface）必须放弃 Offscreen：
                            // 离屏会把整窗合成到一张 SDR 图层，10bit/PQ 直通失效，小窗就发灰。
                            // 代价是 SurfaceView 不吃 shape 裁剪，HDR 下圆角失效（优先保 HDR）。
                            if (!playerState.forceSurface) {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                        }
                else ->
                    // 竖屏：静止态与缩放动画共用同一套 offset/宽高修饰符
                    // （静止值即「状态栏以下 + 满宽 16:9 直角」），
                    // 不在动画修饰符与 statusBarsPadding 静态修饰符之间切换，收敛瞬间不会跳。
                    // 这里不再叠 graphicsLayer：小窗本来就没有圆角，离屏图层只会在 TextureView
                    // 尺寸逐帧变化时多一层拉伸风险，还多一次整幅拷贝
                    Modifier
                        .offset { IntOffset(0, pAnimTop.value.roundToPx()) }
                        .animatedSize(pAnimWidth, pAnimHeight)
            }
                // 裁剪档位下画面矩形会大于框（cover），超出部分在这里裁掉，
                // 绝不越界画到下面的信息流上
                .clipToBounds()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            // key 绑定到当前渲染方式对应的 PlayerView：设置里切换 TEXTURE/SURFACE 后
            // AndroidView 节点重建、factory 重新返回新视图（否则 factory 只在首帧执行，换不了视图）
            key(sharedPlayerView) {
                AndroidView(
                    factory = { sharedPlayerView },
                    update = { view ->
                        // 竖屏几何由我们自己算（原始/裁剪/填充都在 contentSizeFor 里定了尺寸），
                        // 这里恒 FIT，不让 media3 再按自己的方式撑大内层（撑大会溢出小窗压到信息流）
                        view.resizeMode = if (letterboxed) {
                            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            playerState.scaleMode.resizeMode
                        }
                        if (com.ican.tvplay.BuildConfig.DEBUG) {
                            android.util.Log.i(
                                "PipTrace",
                                "videoMode mode=${playerState.scaleMode} letterboxed=$letterboxed " +
                                    "ratio=${"%.3f".format(videoRatio)}",
                            )
                        }
                        // HDR headroom 不在这里干预：SurfaceView.setDesiredHdrHeadroom 的取值口径
                        // 是「内容期望的峰值亮度」（HDR10 片源上是 10000 nits 的 PQ 满量程），
                        // 拿去当面板能力用会把 SDR 白点压到 20nits 级别，整幅画面中间调下沉发灰。
                        // 交回系统按 HDR 层面积自行调度。
                        // PlayerView 背景直接用黑色：视频 FIT 模式黑边区显示黑色。
                        view.setBackgroundColor(android.graphics.Color.BLACK)
                        if (view.player !== Players.player) Players.bindPlayerView(view)
                        // 静帧替身顶上时把真实 surface 藏掉，避免空缓冲/旧矩阵缓冲从图外露出来
                        val hide = endedFrameSnapshot != null
                        view.visibility = if (hide) android.view.View.INVISIBLE else android.view.View.VISIBLE
                    },
                    modifier = if (letterboxed) {
                        // 居中 + 精确内容矩形：宽/高在布局阶段读取，逐帧不重组；
                        // 裁剪档位下内容会比框大，由外层 Box 的 clipToBounds 裁掉
                        Modifier
                            .align(Alignment.Center)
                            .animatedSize(pContentWidth, pContentHeight)
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
            }
            // 播完后的静态画面：几何与真实视频层完全一致（同一套插值），
            // 缩放动画期间它跟着黑框走，完全不碰 surface
            endedFrameSnapshot?.let { frame ->
                Image(
                    bitmap = frame,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = if (letterboxed) {
                        Modifier
                            .align(Alignment.Center)
                            .animatedSize(pContentWidth, pContentHeight)
                    } else {
                        Modifier.aspectRatio(videoRatio, matchHeightConstraintsFirst = false)
                    },
                )
            }
            // SurfaceView 渲染下 FIT 时 media3 会把内层 SurfaceView 缩到正好等于片源比例，
            // 它是独立系统图层，图层边缘与窗口挖洞边界在合成器里有 1px 级取整误差，
            // 黑边与画面交界处会漏出一条细缝（截屏走 GPU 合成拍不到；TextureView 无独立图层所以没有）。
            // 按 media3 AspectRatioFrameLayout 的 FIT 规则算出内容矩形，沿四边压一圈黑色细描边
            // （居中压线，只盖住约 2px 视频边缘）把缝盖住
            if (!letterboxed && playerState.scaleMode == Players.ScaleMode.FIT && videoRatio > 0f) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (size.width > 0f && size.height > 0f) {
                        val boxAspect = size.width / size.height
                        // 与 media3 一致：比例差 ≤1% 时它不缩框，也就没有这条交界
                        if (abs(videoRatio / boxAspect - 1f) > 0.01f) {
                            val contentW: Float
                            val contentH: Float
                            if (videoRatio > boxAspect) {
                                // f2i 截断，与 AspectRatioFrameLayout.onMeasure 同口径
                                contentW = size.width
                                contentH = (size.width / videoRatio).toInt().toFloat()
                            } else {
                                contentH = size.height
                                contentW = (size.height * videoRatio).toInt().toFloat()
                            }
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(
                                    (size.width - contentW) / 2f,
                                    (size.height - contentH) / 2f,
                                ),
                                size = Size(contentW, contentH),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
        // 投屏入口（小窗顶栏右侧 / 全屏顶栏 info 左侧共用）：
        // 与返回钮一样**常驻**——一进播放页就显示，不管有没有可投内容；
        // 起播前/磁力源/解析失败时点它拿不到地址，只是什么都不做。
        val castEntry: () -> Unit = {
            val info = Players.externalPlayInfo()
            if (info != null) {
                castTarget = CastVideo(
                    // 片名 + 当前集标题（蜂米投屏元数据用的就是 mediaTitle）
                    name = listOf(
                        info.title,
                        cleanEpisodeTitle(lineEpisodes.getOrNull(episodeIndex)?.title.orEmpty()),
                    ).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "投屏" },
                    url = info.url,
                    position = info.positionMs,
                    headers = info.headers,
                )
                showCast = true
            }
        }
        // 诊断日志：仅 debug 构建保留（release 自动剔除）
        val branchName = when {
            inPip -> "pip"
            pipExitHold -> "pipHold"
            renderFullscreen -> "full"
            pendingFullscreen != null -> "pending"
            isLandscape -> "land"
            else -> "portrait"
        }
        LaunchedEffect(branchName) {
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                val dv = (context as? Activity)?.window?.decorView
                android.util.Log.i(
                    "PipTrace",
                    "branch=$branchName inPip=$inPip hold=$pipExitHold full=$renderFullscreen fs=$fullscreen " +
                        "landFull=$landscapeFullscreen land=$isLandscape " +
                        "screen=${screenW.value}x${screenH.value} win=${dv?.width}x${dv?.height}",
                )
            }
        }
        when {
        // 画中画（含退出过渡）：只保留最底层视频，不挂任何覆盖层/信息流
        inPip || pipExitHold -> Unit
        // 音乐源待判定：中性转圈过渡，就绪后再一次性进音乐页或视频页
        pendingMusicEntry -> NeutralLoadingTransition()
        // 音乐/纯音频：独立音乐播放器界面（移植自 CatTV MusicPlayerScreen）
        musicMode -> {
            val v = current
            val episodeTitle = lineEpisodes.getOrNull(episodeIndex)?.title?.trim().orEmpty()
            // 副标题：当前曲目名（与详情标题不同才显示），否则用演员行里的歌手名（去掉「专辑：xxx」）
            val subtitle = episodeTitle.takeIf { it.isNotEmpty() && it != v?.title }
                ?: buildClickableText(v?.actor.orEmpty().trim()).substringBefore("专辑").trim()
            MusicPlayerHost(
                title = v?.title.orEmpty(),
                subtitle = subtitle,
                sourceName = v?.sourceName.orEmpty(),
                // 海报只等播放解析完成后下发的真实 artwork（无 artwork 时为详情页封面），
                // 不用入口缓存的卡片封面占位，避免先闪一下卡片封面再换成正式海报
                artwork = artworkUrl,
                lyrics = lyricLines,
                playMode = musicPlayMode,
                // 数据加载阶段（详情/播放地址未就绪）播放按钮转圈，ready 后停止
                loading = !playerState.ready && playerState.error == null,
                lyricScale = savedMusicLyricScale,
                collected = musicCollected,
                queue = lineEpisodes.mapIndexed { index, ep ->
                    ep.title.trim().ifEmpty { "第 ${index + 1} 首" }
                },
                queueIndex = episodeIndex,
                onBack = { handleBack() },
                onTogglePlay = { PlaybackAction.dispatch(PlaybackIntent.TogglePlayPause) },
                onPrevious = { if (episodeIndex > 0) requestEpisodeChange(episodeIndex - 1) },
                onNext = { if (episodeIndex < lineEpisodes.size - 1) requestEpisodeChange(episodeIndex + 1) },
                onSeek = { ms -> PlaybackAction.dispatch(PlaybackIntent.SeekTo(ms)) },
                onSelectQueue = requestEpisodeChange,
                onCyclePlayMode = { settings.setMusicPlayMode(musicPlayMode.toggled().name) },
                onLyricScaleChange = { settings.setMusicLyricScale(it) },
                onToggleCollect = {
                    val newFav = !musicCollected
                    musicCollected = newFav
                    if (v != null) {
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            if (newFav) {
                                val cached = Players.cachedVideo
                                val favSiteKey = cached?.siteKey ?: ""
                                val favSiteName = v.sourceName.ifBlank {
                                    com.ican.tvplay.ui.components.siteShortName(
                                        cached?.site?.name.orEmpty(),
                                        favSiteKey,
                                    )
                                }
                                val episodeCount = com.ican.tvplay.data.EpisodeNumber.latest(v)
                                val now = System.currentTimeMillis()
                                container.favoriteDao.upsert(
                                    FavoriteEntity(
                                        videoId = v.id,
                                        title = v.title,
                                        cover = v.cover,
                                        categoryName = v.categoryName,
                                        addedAt = now,
                                        sourceKey = favSiteKey,
                                        sourceName = favSiteName,
                                        episodeCount = episodeCount,
                                        ackEpisodeCount = episodeCount,
                                        lastUpdatedAt = 0L,
                                        lastCheckedAt = now,
                                        configUrl = container.settingsRepository.configUrl.value,
                                    ),
                                )
                            } else {
                                container.favoriteDao.delete(v.id)
                            }
                        }
                    }
                },
                onCast = castEntry,
            )
        }
        renderFullscreen -> {
        FullscreenPlayLayout(
            current = current,
            episodeIndex = episodeIndex,
            lineEpisodes = lineEpisodes,
            playerState = playerState,
            controlsVisible = controlsVisible,
            locked = locked,
            settings = settings,
            onToggleControls = { controlsVisible = !controlsVisible },
            // 侧栏打开即把控制栏显隐状态落为「隐藏」：侧栏收起后控制栏不会自己弹回来，需用户再点一下才唤出
            onHideControls = { controlsVisible = false },
            onControlInteract = { controlsTick++ },
            onTogglePlay = { PlaybackAction.dispatch(PlaybackIntent.TogglePlayPause) },
            onPrev = { if (episodeIndex > 0) requestEpisodeChange(episodeIndex - 1) },
            onNext = { if (episodeIndex < lineEpisodes.size - 1) requestEpisodeChange(episodeIndex + 1) },
            onExitFullscreen = { handleBack() },
            onLockToggle = { locked = true; controlsVisible = false },
            onUnlock = { locked = false; controlsVisible = true },
            onBack = { handleBack() },
            onSpeedChange = { settings.setPlayerSpeed(it) },
            playbackSpeed = settings.playerSpeed.collectAsStateWithLifecycle().value,
            onScaleChange = { settings.setPlayerScale(it.name) },
            autoNext = savedAutoNext,
            onAutoNextChange = { settings.setPlayerAutoNext(it) },
            onEpisodeSelect = requestEpisodeChange,
            onEngineChange = { kernel ->
                // 点了就切，不能只写设置：ISO 自动切 MPV 只改内存态、设置仍是 EXO，
                // 此时 setPlayerEngine("EXO") 写的是同值，StateFlow 不发射 → LaunchedEffect 不重启 → 点了没反应。
                Players.setKernel(kernel)
                settings.setPlayerEngine(kernel.name)
            },
            onDecodeChange = {
                PlaybackAction.dispatch(PlaybackIntent.SetDecode(it))
                settings.setPlayerDecode(it.name)
            },
            openingMs = openingMs,
            endingMs = endingMs,
            onMarkOpening = { markOpening() },
            onMarkEnding = { markEnding() },
            onClearOpening = {
                openingMs = 0
                // 清除标记不弹 toast（主人要求）
                saveProgress()
            },
            onClearEnding = {
                endingMs = 0
                // 清除标记不弹 toast（主人要求）
                saveProgress()
            },
            onSeekDragChange = { seekDragging = it },
            onOpenSubtitleSettings = { controlsVisible = false; showSubtitleSettings = true },
            onAddSubtitle = { launchSubtitlePicker() },
            subtitleSettingsOpen = showSubtitleSettings,
            onCast = castEntry,
        )
        }
        // 进全屏旋转过渡期：仅黑底，不渲染任何非全屏布局（白底信息流会露出来）
        pendingFullscreen == true -> Unit
        // 退全屏等旋转：只有视频，不挂横版/竖屏布局（避免先闪一下平板端样式）
        exitRotating -> Unit
        else -> if (landLayout) {
            // 自然横屏（平板）：fongmi activity_detail_land 横版布局，
            // 信息列/下方区块锚定动画中的播放器边界，随缩放一起滑出滑入（ChangeBounds 效果）
            LandscapePlayLayout(
                current = current,
                detailReady = detailReady,
                episodeIndex = episodeIndex,
                lineEpisodes = lineEpisodes,
                // 传入解析后的实际播放线路：进入播放页未手动点选时 lineFlag 可能为空，
                // 直接透传会导致线路栏没有任何选中高亮（fongmi setFlags 同款解析）
                lineFlag = playLine?.flag ?: lineFlag,
                playerState = playerState,
                controlsVisible = controlsVisible,
                locked = locked,
                playerTop = animTop,
                playerLeft = animLeft,
                playerWidth = animWidth,
                playerHeight = animHeight,
                playerCorner = animCorner,
                playerBorderAlpha = animBorderAlpha,
                smallPlayerWidth = screenW * LAND_PLAYER_WIDTH_FRACTION,
                screenWidth = screenW,
                screenHeight = screenH,
                pageHorizontal = pageHorizontal,
                onToggleControls = { controlsVisible = !controlsVisible },
                onTogglePlay = { PlaybackAction.dispatch(PlaybackIntent.TogglePlayPause) },
                onPrev = { if (episodeIndex > 0) requestEpisodeChange(episodeIndex - 1) },
                onNext = { if (episodeIndex < lineEpisodes.size - 1) requestEpisodeChange(episodeIndex + 1) },
                onEnterFullscreen = {
                    // 已在横屏：无旋转事件，启动小窗→全屏放大动画，
                    // 动画结束（LaunchedEffect）后再挂全屏布局且工具栏默认隐藏
                    controlsTick++
                    controlsVisible = false
                    (context as? Activity)?.requestedOrientation =
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    landscapeFullscreen = true
                    landZooming = true
                    zoomStartedAt = android.os.SystemClock.elapsedRealtime()
                    landZoomToken++
                },
                onBack = { handleBack() },
                onLineChange = requestLineChange,
                onEpisodeSelect = requestEpisodeChange,
                qualities = qualities,
                qualityPosition = qualityPosition,
                onQualityChange = requestQualityChange,
                onSeekDragChange = { seekDragging = it },
                blockedMessage = btBlockedMsg,
                onCast = castEntry,
            )
        } else {
        // 竖屏手机 / 退全屏旋转过渡期：统一竖屏布局
        PortraitPlayLayout(
            current = current,
            detailReady = detailReady,
            episodeIndex = episodeIndex,
            lineEpisodes = lineEpisodes,
            // 同 LandscapePlayLayout：解析后的实际播放线路，保证初始就有选中高亮
            lineFlag = playLine?.flag ?: lineFlag,
            playerState = playerState,
            refreshing = errorRefreshing,
            onRefreshError = onRefreshErrorPlayback,
            // 视频占位区（含状态栏黑条）的顶部/高度交给缩放动画驱动：
            // 放大时占位区撑满整屏、信息流被顶出屏幕；缩小时反过来滑回原位。
            // 布局全程挂载不卸载，避免「信息流整块瞬间消失/出现」造成的跳动
            playerTop = pAnimTop,
            playerHeight = pAnimHeight,
            zooming = portraitZooming,
            controlsVisible = controlsVisible,
            locked = locked,
            onToggleControls = { controlsVisible = !controlsVisible },
            onTogglePlay = { PlaybackAction.dispatch(PlaybackIntent.TogglePlayPause) },
            onPrev = { if (episodeIndex > 0) requestEpisodeChange(episodeIndex - 1) },
            onNext = { if (episodeIndex < lineEpisodes.size - 1) requestEpisodeChange(episodeIndex + 1) },
            onEnterFullscreen = {
                controlsTick++
                // 视频宽高比 <1 视为竖屏片源（OK猫 changedLandscape 同款判据：只有 width>height 才请求横屏）
                val ratio = playerState.videoAspectRatio.takeIf { it > 0f }
                    ?: Players.DEFAULT_VIDEO_ASPECT_RATIO
                if (isLandscape) {
                    // 平板已横屏：不会触发 Configuration 变化，直接切全屏布局
                    landscapeFullscreen = true
                    fullscreen = true
                } else if (ratio < 1f) {
                    // 竖屏全屏：不请求旋转，把常驻 PlayerView 从预览小窗放大到铺满（设备保持竖屏）。
                    // 放大期间只渲染纯视频，收敛后再挂全屏控制层
                    // 系统栏与缩放同一帧收起：只靠 immersive 的 LaunchedEffect 会晚一帧，
                    // 状态栏图标会压在放大中的画面上（录屏 4.24s 帧）
                    activityWindow?.let { w ->
                        WindowCompat.getInsetsController(w, w.decorView)
                            .hide(WindowInsetsCompat.Type.systemBars())
                    }
                    Players.setVideoPresent(true)
                    landscapeFullscreen = false
                    portraitFullscreen = true
                    portraitZooming = true
                    zoomStartedAt = android.os.SystemClock.elapsedRealtime()
                    portraitZoomToken++
                    controlsVisible = false
                } else {
                    // 先请求横屏，旋转完成（Configuration 变化）后再铺满全屏
                    landscapeFullscreen = false
                    portraitFullscreen = false
                    // 请求旋转前同步把根底色切黑（系统栏同步隐藏并切浅色图标）。
                    // 窗口背景不再重复设置：Players.setVideoPresent(true) 已触发上方 LaunchedEffect
                    // 把 window 背景切成黑色，这里再新建 ColorDrawable 重设会多一次全窗口重绘。
                    Players.setVideoPresent(true)
                    // 旋转请求尽早发出：它是唯一无法避免的系统调用，先发出去让系统并行处理旋转，
                    // 后面的系统栏隐藏与 UI 重组与它并行，缩短双击到旋转启动的等待
                    (context as? Activity)?.requestedOrientation =
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    activityWindow?.let { w ->
                        val controller = WindowCompat.getInsetsController(w, w.decorView)
                        controller.isAppearanceLightStatusBars = false
                        controller.isAppearanceLightNavigationBars = false
                        controller.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    }
                    pendingFullscreen = true
                }
            },
            onLockToggle = { locked = true; controlsVisible = false },
            onUnlock = { locked = false; controlsVisible = true },
            onBack = { handleBack() },
            onLineChange = requestLineChange,
            onEpisodeSelect = requestEpisodeChange,
            qualities = qualities,
            qualityPosition = qualityPosition,
            onQualityChange = requestQualityChange,
            onSpeedChange = { settings.setPlayerSpeed(it) },
            onScaleChange = { settings.setPlayerScale(it.name) },
            onSeekDragChange = { seekDragging = it },
            onOpenSubtitleSettings = { controlsVisible = false; showSubtitleSettings = true },
            onAddSubtitle = { launchSubtitlePicker() },
            blockedMessage = btBlockedMsg,
            onCast = castEntry,
        )
        }
        }

        // 字幕设置侧边栏：与选集侧边栏同款，从右侧滑入；竖屏时避让状态栏
        if (showSubtitleSettings) {
            SubtitleSettingSideSheet(
                statusBarInset = !(renderFullscreen || landscapeFullscreen || isLandscape),
                onDismiss = { showSubtitleSettings = false },
            )
        }

        // 投屏设备弹窗：底部呼出，全屏时强制深色档（与其它播放页弹窗一致）
        CastSheet(
            show = showCast,
            forceDark = renderFullscreen,
            video = castTarget,
            onDismiss = { showCast = false },
            onCasted = { device ->
                showCast = false
                // 蜂米 onCasted：投放成功就停掉本机播放，交给电视继续
                Players.pause()
                toastMsg("已投屏到 ${device.name}")
            },
        )
    }
}

// ========== 竖屏布局 ==========

@Composable
private fun PortraitPlayLayout(
    current: Video?,
    detailReady: Boolean,
    episodeIndex: Int,
    lineEpisodes: List<Episode>,
    lineFlag: String,
    playerState: Players.PlayerState,
    /** 错误态下拉刷新的转圈状态（只在 playerState.error != null 时才会变成 true） */
    refreshing: Boolean,
    /** 错误态下拉刷新：重解析当前集（等价 fongmi mVod.refresh() → RefreshEvent.Type.PLAYER） */
    onRefreshError: () -> Unit,
    /** 视频占位区顶部（静止=状态栏高度，全屏=0），由小窗↔全屏缩放动画驱动 */
    playerTop: State<Dp>,
    /** 视频占位区高度（静止=满宽 16:9，全屏=屏高），同上 */
    playerHeight: State<Dp>,
    /** 缩放动画进行中：隐藏覆盖层（控制条/转圈），只让占位区尺寸跟着变 */
    zooming: Boolean,
    controlsVisible: Boolean,
    locked: Boolean,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onLockToggle: () -> Unit,
    onUnlock: () -> Unit,
    onBack: () -> Unit,
    onLineChange: (String) -> Unit,
    onEpisodeSelect: (Int) -> Unit,
    /** 可选画质（fongmi Url.values）：>1 条才显示「画质」行 */
    qualities: List<com.ican.tvplay.data.remote.PlayQuality>,
    qualityPosition: Int,
    onQualityChange: (Int) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onScaleChange: (Players.ScaleMode) -> Unit,
    onSeekDragChange: (Boolean) -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onAddSubtitle: () -> Unit,
    /** 非空时代表当前源是磁力/BT 地址（播不了），预览区画提示文案 */
    blockedMessage: String? = null,
    /** 投屏入口（null = 没有可投内容，小窗顶栏不显示投屏钮） */
    onCast: (() -> Unit)? = null,
) {
    var showSpeed by remember { mutableStateOf(false) }
    var showScale by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }

    // 下拉刷新受控态：仅用户真正下拉触发（onRefresh）才置 true；refreshing 结束后清掉，交组件播完成收回动画。
    // 放在函数体顶部而非 if 块内，避免条件翻转时状态被丢弃；自动刷新路径不经 onRefresh，此值保持 false。
    var pullRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (!refreshing) pullRefreshing = false }

    // 单一 Column 根：NavHost 目的地容器会给多个顶层子元素传播 fill 约束，
    // 多顶层发射会让底部标签栏被拉伸成全屏、白色背景盖住视频区（"纯白底+只有按钮"的根因）
    Column(
        modifier = Modifier
            .fillMaxSize(),
        // 背景由根 Box 提供（Column 若带背景会盖住常驻 PlayerView）
    ) {

    // === 视频播放区占位（PlayerView 常驻于根 Box 最底层，此处仅放控制层/加载/错误覆盖层） ===
    // 竖屏预览小窗照抄 OK猫：满宽 + 固定 16:9，视频在盒内由 PlayerView 的 resizeMode 自适应，
    // 容器尺寸不随视频比例变化 —— 与底层 PlayerView 用同一个 16:9 比例，像素天然对齐。
    // 平板横屏走 LandscapePlayLayout（固定 38% 宽 16:9），不进入此布局。
    // 状态栏占位区：与视频区统一黑底（沉浸式），避免返回动画中浅色 surface 被转场压暗成灰色横条。
    // 用独立黑条承载状态栏高度，而不给视频占位容器加背景——否则不透明背景会盖住底层常驻的 PlayerView 画面。
    // 高度跟随缩放动画（全屏时收到 0），正好贴着视频上缘，不会在放大过程中露出一条黑缝
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animatedHeight(playerTop)
            .background(Color.Black),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animatedHeight(playerHeight),
    ) {
        PreviewPlayerArea(
            modifier = Modifier.fillMaxSize(),
            playerState = playerState,
            // 进详情页即转圈（首次画面就绪前，无网速）；ready 后只随缓冲转。
            // 刷新态只由 miuix 圆圈在内容区顶部表达，预览小窗不再叠加第二个缓冲转圈。
            // 缩放动画期间不画覆盖层（转圈跟着放大缩小会很怪）
            showLoading = !zooming && !playerState.ready && playerState.error == null,
            blockedMessage = blockedMessage,
            errorMessage = if (zooming) null else playerState.error,
            controlsVisible = controlsVisible && !zooming,
            locked = locked,
            onToggleControls = onToggleControls,
            onBack = onBack,
            onTogglePlay = onTogglePlay,
            onEnterFullscreen = onEnterFullscreen,
            onSeekDragChange = onSeekDragChange,
            onCast = onCast,
        )
    }

    // === 详情信息流（左右边距对齐全局规范；板块主间距统一 sectionSpacing） ===
    // 详情加载期间整屏遮罩转圈统一显示（见根 Box），此处不再分区域转圈
    //
    // 下拉刷新只在「播放错误」态启用 —— 对齐 fongmi mobile VideoActivity：
    // swipeLayout 在 initView / prepareSource 里都是 setEnabled(false)，
    // 只有 resetPlaybackForError / showEmpty 才 setEnabled(true)，即正常播放时详情区根本拉不动。
    // `|| refreshing`：刷新一开始 beginSwitch 会把错误态清掉，这时必须继续挂着这层包裹，
    // 否则圆点会连同容器一起消失（刷新过程中途"闪没"）
    if (playerState.error != null || refreshing) {
        PullToRefresh(
            isRefreshing = pullRefreshing && refreshing,
            onRefresh = { pullRefreshing = true; onRefreshError() },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            // 文案与样式回到 miuix 原生：四态中文提示 + 默认小号字，不再用 0.sp 隐藏文字
            refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新", "刷新完成"),
            refreshTextStyle = MaterialTheme.typography.bodySmall,
            // contentPadding 只 offset RefreshHeader（不影响 DetailInfoColumn）：
            // 12dp 实测仍偏上，16dp 再下移一档（黑块底→标题顶这段空白内居中）
            contentPadding = PaddingValues(top = 16.dp),
        ) {
            DetailInfoColumn(
                modifier = Modifier.fillMaxSize(),
                current = current,
                detailReady = detailReady,
                lineFlag = lineFlag,
                qualities = qualities,
                qualityPosition = qualityPosition,
                onQualityChange = onQualityChange,
                lineEpisodes = lineEpisodes,
                episodeIndex = episodeIndex,
                onEpisodeSelect = onEpisodeSelect,
                onLineChange = onLineChange,
                onEpisodeReselect = onEnterFullscreen,
            )
        }
    } else {
        DetailInfoColumn(
            modifier = Modifier.weight(1f),
            current = current,
            detailReady = detailReady,
            lineFlag = lineFlag,
            qualities = qualities,
            qualityPosition = qualityPosition,
            onQualityChange = onQualityChange,
            lineEpisodes = lineEpisodes,
            episodeIndex = episodeIndex,
            onEpisodeSelect = onEpisodeSelect,
            onLineChange = onLineChange,
            onEpisodeReselect = onEnterFullscreen,
        )
    }

    // === 对话框（常驻组合：内部按 show 做「底部滑入 / 原路滑回」动画） ===
    OptionDialog(showSpeed, "倍速", listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.25f, 2.5f, 3.0f), playerState.speed, { formatSpeed(it) }, { onSpeedChange(it); showSpeed = false }) { showSpeed = false }
    OptionDialog(showScale, "画面缩放", Players.ScaleMode.entries, playerState.scaleMode, { it.label }, { onScaleChange(it); showScale = false }) { showScale = false }
    OptionDialog(showAudio, "音轨", playerState.audioTracks, playerState.audioTracks.firstOrNull { it.selected }, { it.name }, { Players.selectTrack(it, androidx.media3.common.C.TRACK_TYPE_AUDIO); showAudio = false }) { showAudio = false }
    SubtitleDialog(
        show = showText,
        tracks = playerState.textTracks,
        textDisabled = playerState.textDisabled,
        onSelect = { Players.selectTrack(it, androidx.media3.common.C.TRACK_TYPE_TEXT); showText = false },
        onAddSubtitle = { showText = false; onAddSubtitle() },
        onSettings = { showText = false; onOpenSubtitleSettings() },
        onDismiss = { showText = false },
    )
    } // Column 根结束
}

/**
 * 竖屏详情信息流本体（标题/线路/画质/选集/简介）。
 * 抽成独立组件是为了让它可以被「错误态下拉刷新」的 PullToRefresh 包裹，
 * 又不必在两处分支里重复这段内容。
 *
 * 水平边距下放到各 Section 内部（首页顶部分类 Tab 同款结构性通栏）：
 * 线路/选集横向列表需天然占满全宽，靠自身 contentPadding 对齐基准线并支持贴边横滑。
 */
@Composable
private fun DetailInfoColumn(
    modifier: Modifier,
    current: Video?,
    detailReady: Boolean,
    lineFlag: String,
    qualities: List<com.ican.tvplay.data.remote.PlayQuality>,
    qualityPosition: Int,
    onQualityChange: (Int) -> Unit,
    lineEpisodes: List<Episode>,
    episodeIndex: Int,
    onEpisodeSelect: (Int) -> Unit,
    onLineChange: (String) -> Unit,
    /** 重复点当前已选中的集：对齐 fongmi shouldEnterFullscreen，直接转全屏、不重解析 */
    onEpisodeReselect: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            // 顶部 3dp：标题行被 48dp 收藏钮撑高，文字居中已含约 8dp 留白，视觉间距约 16dp
            .padding(top = Spacing.videoTitleRowTopGap, bottom = Spacing.titleContentGap),
    ) {
        val v = current ?: return@Column

        // 竖屏内容放进独立 LookaheadScope（在滚动容器内，避免滚动位移触发位置动画）：
        // 详情返回时上方板块直接完整占位，线路/选集用 animateBounds 从旧位置 400ms 平滑下移
        LookaheadScope {
        val detailLookaheadScope = this
        Column(modifier = Modifier.fillMaxWidth()) {

        // 详情信息板块（标题+信息+简介）等详情返回时直接按完整高度占位，不裁切展开；
        // 下方「线路」「选集」通过 animateBounds 400ms 平移让位，信息与简介在预留空间内 400ms 渐显
        Column(modifier = Modifier.fillMaxWidth()) {
            // 标题+收藏 / 站源·年份·地区·类型·更新至第X集 一行（标题↔信息行的次间距在组件内部）
            VideoMetaSection(
                v = v,
                lineFlag = lineFlag,
                infoReady = detailReady,
                modifier = Modifier.padding(horizontal = pageHorizontalPadding()),
                metaTopPadding = Spacing.videoTitleToMetaGap,
            )

            // 简介紧跟信息行下方（无「简介」标题，默认 2 行、点击展开/收起）；
            // 站源没给简介、或简介只是重复了标题/专辑名（音乐站源）时整块连同上下间距一起隐藏；
            // 详情未就绪时不留这段间距（避免加载期标题与线路之间出现空白间隙）
            if (detailReady && visibleDescription(v).isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.videoTitleToMetaGap))
            }
            // 常驻组合：无简介时自身不渲染；就绪后与高度展开/线路选集平移同步渐显，不延迟
            DescriptionSection(
                v = v,
                revealReady = detailReady,
                modifier = Modifier.padding(horizontal = pageHorizontalPadding()),
            )
        }

        // 简介（或加载中暂无简介）→ 线路：统一走板块主间距（选项→下一个标题 16dp），
        // 简介隐藏时也要保留，避免「线路」标题紧贴上方标题/信息行
        Spacer(modifier = Modifier.height(Spacing.sectionSpacing))

        // 线路（标题↔chips 的次间距在组件内部）
        LineSection(
            v = v,
            lineFlag = lineFlag,
            onLineChange = onLineChange,
            horizontalPadding = pageHorizontalPadding(),
            modifier = Modifier.animateBounds(
                lookaheadScope = detailLookaheadScope,
                boundsTransform = { _, _ -> tween(DETAIL_CONTENT_FADE_IN_MS) },
            ),
        )

        // 画质：与线路同属一组选项行（fongmi activity_video.xml 里 flag 与 quality 两行间距 16dp，
        // 即「选项→下一个标题」的同一档间距）；只有 url.values.size > 1 时才显示
        if (qualities.size > 1) {
            Spacer(modifier = Modifier.height(Spacing.sectionSpacing))
            QualityRow(
                qualities = qualities,
                qualityPosition = qualityPosition,
                onQualityChange = onQualityChange,
                horizontalPadding = pageHorizontalPadding(),
            )
        }

        Spacer(modifier = Modifier.height(Spacing.sectionSpacing))

        // 选集（倒序/展开，横滑↔网格；标题↔按钮的次间距在组件内部）
        EpisodeSection(
            lineEpisodes = lineEpisodes,
            episodeIndex = episodeIndex,
            onEpisodeSelect = onEpisodeSelect,
            onEpisodeReselect = onEpisodeReselect,
            horizontalPadding = pageHorizontalPadding(),
            modifier = Modifier.animateBounds(
                lookaheadScope = detailLookaheadScope,
                boundsTransform = { _, _ -> tween(DETAIL_CONTENT_FADE_IN_MS) },
            ),
        )

        Spacer(modifier = Modifier.height(60.dp))
        }
        }
    }
}

// ========== 横屏（平板）布局：对齐 fongmi activity_detail_land ==========

/** 横版播放器占屏宽比例（fongmi 38:62） */
private const val LAND_PLAYER_WIDTH_FRACTION = 0.38f

/** 小窗↔全屏放大/缩回动画时长（横屏/竖屏缩放共用，对齐项目内进出场 200ms） */
private const val LAND_ZOOM_DURATION_MS = 200

/** 竖屏预览小窗高度随片源比例变化时的过渡时长 */
private const val PREVIEW_HEIGHT_ANIM_MS = 400

/** 异步到位内容（详情信息/简介 / 线路 chips / 画质行 / 选集网格）的渐显时长 */
private const val DETAIL_CONTENT_FADE_IN_MS = 400

/**
 * 状态栏高度（Dp）。直接读窗口度量里的 statusBar inset：组合期同步可用，
 * 与系统栏可见性无关（全屏隐藏状态栏也不影响），值本该恒定。
 * 所以这里**不挂 density 作 key**：转屏那一瞬间窗口度量可能先报到 131px、再落到 121px，
 * 一旦按 density 变化重算，小窗顶部就会多滑 10px（约 4dp）再回弹，肉眼是「又蹭了一下」。
 * remember 不带 key = 整个播放页生命周期只取一次值，与 fongmi 的静态占位 View 做法一致。
 */
@Composable
private fun rememberStatusBarTopDp(): Dp {
    val density = LocalDensity.current
    val context = LocalContext.current
    return remember {
        val px = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.getSystemService(android.view.WindowManager::class.java)
                    .currentWindowMetrics.windowInsets
                    .getInsets(android.view.WindowInsets.Type.statusBars()).top
            }.getOrDefault(0)
        } else {
            // API 29 及以下没有 WindowMetrics.windowInsets，退回资源里的状态栏高度
            val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        }
        with(density) { px.toDp() }
    }
}

/** 站源备注里的「全 85 集」这类全片完结写法 */
private val FinishedRemarkRegex = Regex("""全\s*\d+\s*集""")

/** 外挂字幕文件选择器的 MIME 过滤：覆盖 srt/ass/ssa/vtt/ttml，以及文件管理器把字幕标成 octet-stream 的情况 */
private val SUBTITLE_MIME_TYPES = arrayOf(
    "text/*",
    "application/octet-stream",
    "application/x-subrip",
    "text/x-ssa",
    "text/x-ass",
    "application/x-ass",
    "text/vtt",
    "application/ttml+xml",
)

/**
 * 平板横屏上半板块（预览小窗 + 右侧信息列）底部向下延伸量：
 * 右侧信息列高度 = 视频高 + 本值；下方区块（线路/画质/选集）从同一条下缘起算、顶部 0dp。
 */
private val LandscapeTopBlockBottomExtra = 16.dp

/**
 * 横版布局（fongmi activity_detail_land + ChangeBounds 联动）：
 * 全部元素以动画中的播放器边界为锚绝对定位——信息列锚视频右缘（放大时被推出屏幕右侧），
 * 线路/选集/简介锚视频下缘（被推出屏幕下缘），缩放全程跟随，无渐隐渐显切换。
 * 组件始终渲染，超出屏幕的部分由根容器 clipToBounds 裁剪。
 */
@Composable
private fun LandscapePlayLayout(
    current: Video?,
    detailReady: Boolean,
    episodeIndex: Int,
    lineEpisodes: List<Episode>,
    lineFlag: String,
    playerState: Players.PlayerState,
    controlsVisible: Boolean,
    locked: Boolean,
    // 动画中的播放器边界（小窗静止值 = 38% 宽 16:9 + 状态栏顶部偏移 + 左缘对齐页面左基线）
    playerTop: State<Dp>,
    playerLeft: State<Dp>,
    playerWidth: State<Dp>,
    playerHeight: State<Dp>,
    playerCorner: State<Dp>,
    /** 小窗描边不透明度系数：1 = 正常显示，0 = 完全淡出（放大为全屏时渐隐） */
    playerBorderAlpha: State<Float>,
    smallPlayerWidth: Dp,
    screenWidth: Dp,
    screenHeight: Dp,
    pageHorizontal: Dp,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onBack: () -> Unit,
    onLineChange: (String) -> Unit,
    onEpisodeSelect: (Int) -> Unit,
    /** 可选画质（fongmi Url.values）：>1 条才显示「画质」行 */
    qualities: List<com.ican.tvplay.data.remote.PlayQuality>,
    qualityPosition: Int,
    onQualityChange: (Int) -> Unit,
    onSeekDragChange: (Boolean) -> Unit,
    /** 非空时代表当前源是磁力/BT 地址（播不了），预览区画提示文案 */
    blockedMessage: String? = null,
    /** 投屏入口（null = 没有可投内容，小窗顶栏不显示投屏钮） */
    onCast: (() -> Unit)? = null,
) {
    val darkBorder = LocalDarkTheme.current
    val borderColor = MiuixTheme.colorScheme.outline
    Box(modifier = Modifier.fillMaxSize()) {
        // 播放器覆盖层：与底层常驻 PlayerView 同位同尺寸（尺寸由根 AndroidView 动画值驱动）
        // 圆角与视频面同步（同一个 animCorner）：若只裁视频不裁控制层，
        // 底部渐变条的方角会露在圆角缺口里形成浅灰色直角块
        PreviewPlayerArea(
            modifier = Modifier
                .offset { IntOffset(playerLeft.value.roundToPx(), playerTop.value.roundToPx()) }
                .animatedSize(playerWidth, playerHeight)
                .graphicsLayer {
                    shape = SquircleShape(playerCorner.value)
                    clip = true
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                // 仅横屏小窗、深色模式加描边（竖屏小窗贴屏幕顶部，不加）：
                // 圆角与视频面共用 playerCorner 动画值（16dp squircle 连续曲率），
                // 0.5dp 宽 + outline 60% 不透明度，只叠加绘制，不改尺寸/位置/间距。
                // 放大为全屏时从动画起点开始渐隐（playerBorderAlpha 在绘制阶段读取，逐帧不触发重组）
                .drawWithContent {
                    drawContent()
                    val a = playerBorderAlpha.value
                    if (darkBorder && a > 0f) {
                        val outline = SquircleShape(playerCorner.value)
                            .createOutline(size, layoutDirection, this)
                        drawOutline(
                            outline = outline,
                            color = borderColor.copy(alpha = 0.6f * a),
                            style = Stroke(width = 0.5.dp.toPx()),
                        )
                    }
                },
            playerState = playerState,
            // 进详情页即转圈（首次画面就绪前，无网速）；ready 后只随缓冲转
            showLoading = !playerState.ready && playerState.error == null,
            blockedMessage = blockedMessage,
            // 横屏小窗同样要画失败原因：之前只传了 blockedMessage，解析失败时
            // 转圈一停就只剩一块纯黑，用户看不出是网盘满了还是站源不支持
            errorMessage = playerState.error,
            controlsVisible = controlsVisible,
            locked = locked,
            onToggleControls = onToggleControls,
            onBack = onBack,
            onTogglePlay = onTogglePlay,
            onEnterFullscreen = onEnterFullscreen,
            onSeekDragChange = onSeekDragChange,
            onCast = onCast,
        )

        // 右侧信息列：锚在视频右缘，宽度固定（小窗时的剩余宽度），随放大向右滑出屏幕
        Column(
            modifier = Modifier
                .offset { IntOffset((playerLeft.value + playerWidth.value).roundToPx(), playerTop.value.roundToPx()) }
                // 宽 = 视频右侧剩余宽度；高 = 视频高 + 上半板块底部延伸量（动画值在布局阶段读取）。
                // 关键：高度必须收在上半板块下缘以内（视频下缘再向下 16dp，见 LandscapeTopBlockBottomExtra）。
                // 下方通栏从同一条下缘起、fillMaxWidth 且有不透明底色，绘制顺序在本列之后——
                // 列若再往下延伸，下半截会被通栏白底整块盖住，既看不到文字也不触发省略号。
                // 定高 + 内部滚动：简介展开后靠这一列滚动看完整
                .layout { measurable, constraints ->
                    val w = (screenWidth - smallPlayerWidth - playerLeft.value).roundToPx()
                    val h = (playerHeight.value + LandscapeTopBlockBottomExtra).roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h),
                    )
                    layout(w, h) { placeable.place(0, 0) }
                }
                // 浅色模式下全屏缩回小窗时，根 Box 残留黑底会透出到信息列，
                // 此处显式覆盖主题背景，确保缩回后恢复浅色
                .background(MiuixTheme.colorScheme.surface)
                // 整列滚动：简介默认折叠 3 行（末尾「…」），展开后整段铺开、靠这一列滚动看完，
                // 不用「按可视高度截断」的做法——那样展开也会被切掉尾巴，读不全
                .verticalScroll(rememberScrollState())
                // 顶部不再额外留 12dp：标题文字顶部与小窗顶部对齐（横屏右侧信息列与小窗同锚 playerTop）
                .padding(
                    start = com.ican.tvplay.ui.theme.Spacing.sectionSpacing,
                    end = pageHorizontal,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (current != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(
                        com.ican.tvplay.ui.theme.Spacing.videoTitleToMetaGap,
                    ),
                ) {
                    // 横屏：标题顶部对齐小窗顶（信息列 top=0），仅补回标题→信息行的呼吸感
                    VideoMetaSection(
                        v = current,
                        lineFlag = lineFlag,
                        infoReady = detailReady,
                        metaTopPadding = com.ican.tvplay.ui.theme.Spacing.videoTitleToMetaGap,
                    )
                    // 简介：默认折叠 3 行、末尾「…」；点整段展开/收起（无按压特效）。
                    // 展开后整段显示、靠信息列的 verticalScroll 滚动，所以不传 expandedMaxLines
                    DescriptionSection(v = current, revealReady = detailReady, collapsedLines = 3)
                }
            }
        }

        // 下方区块：锚在上半板块下缘（视频下缘向下延伸 16dp 后的位置），
        // 高度为屏幕剩余的对应空间（放大时随视频增高收缩到 0）
        LookaheadScope {
        val lookaheadScope = this
        Column(
            modifier = Modifier
                .offset {
                    IntOffset(
                        0,
                        (playerTop.value + playerHeight.value + LandscapeTopBlockBottomExtra).roundToPx(),
                    )
                }
                .fillMaxWidth()
                // 高度 = 上半板块下缘到底部的剩余空间（动画值在布局阶段读取，等价 height()）
                .layout { measurable, constraints ->
                    val h = (screenHeight - playerTop.value - playerHeight.value - LandscapeTopBlockBottomExtra)
                        .roundToPx()
                        .coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(placeable.width, h) { placeable.place(0, 0) }
                }
                // 浅色模式下全屏缩回小窗时，根 Box 残留黑底会透出到下方区块，
                // 此处显式覆盖主题背景，确保缩回后恢复浅色
                .background(MiuixTheme.colorScheme.surface)
                .verticalScroll(rememberScrollState())
                // 水平边距下放到各 Section 内部（同竖屏信息流的结构性通栏）；
                // 顶部不留间距：第一行紧贴上半板块新底边（0dp）
                .padding(top = 0.dp),
            // 板块主间距与竖屏信息流统一为 sectionSpacing
            verticalArrangement = Arrangement.spacedBy(com.ican.tvplay.ui.theme.Spacing.sectionSpacing),
        ) {
            if (current != null) {
                // 线路 + 画质：两行同属一组选项，行间距同「选项→下一个标题」的 16dp
                // 线路内容直接按完整高度出现（只淡入，不做高度展开/裁切），选集位置变化由 animateBounds 平移
                Column(
                    verticalArrangement = Arrangement.spacedBy(com.ican.tvplay.ui.theme.Spacing.sectionSpacing),
                ) {
                    LineSection(v = current, lineFlag = lineFlag, onLineChange = onLineChange, horizontalPadding = pageHorizontal)
                    if (qualities.size > 1) {
                        QualityRow(
                            qualities = qualities,
                            qualityPosition = qualityPosition,
                            onQualityChange = onQualityChange,
                            horizontalPadding = pageHorizontal,
                        )
                    }
                }
                EpisodeSection(
                    lineEpisodes = lineEpisodes,
                    episodeIndex = episodeIndex,
                    onEpisodeSelect = onEpisodeSelect,
                    onEpisodeReselect = onEnterFullscreen,
                    horizontalPadding = pageHorizontal,
                    modifier = Modifier.animateBounds(
                        lookaheadScope = lookaheadScope,
                        boundsTransform = { _, _ -> tween(DETAIL_CONTENT_FADE_IN_MS) },
                    ),
                )

                Spacer(modifier = Modifier.height(60.dp))
            }
        }
        }
    }
}

/** 布局阶段读取动画 Dp 状态并设为精确宽高（视觉等价 width()/height()，动画期间不触发逐帧重组） */
private fun Modifier.animatedSize(width: State<Dp>, height: State<Dp>): Modifier =
    layout { measurable, _ ->
        val w = width.value.roundToPx()
        val h = height.value.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) { placeable.place(0, 0) }
    }

/**
 * 只驱动高度、宽度铺满父级的布局修饰符（布局阶段读 State，动画期间不触发重组）。
 * 用于竖屏预览区占位：高度随小窗↔全屏动画连续变化，宽度始终取父级可用宽。
 */
private fun Modifier.animatedHeight(height: State<Dp>): Modifier =
    layout { measurable, constraints ->
        val h = height.value.roundToPx()
        val w = constraints.maxWidth
        val placeable = measurable.measure(
            if (w == Constraints.Infinity) {
                Constraints(minHeight = h, maxHeight = h)
            } else {
                Constraints(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h)
            },
        )
        layout(placeable.width, h) { placeable.place(0, 0) }
    }

// ========== 非全屏播放器区与信息区块（竖屏 / 横屏共用） ==========

/**
 * 非全屏播放器区域（竖屏通栏 16:9 / 横屏左侧 38% 共用）：
 * PlayerView 常驻根 Box 最底层、从不销毁重建，这里只承载小窗控制层/加载/错误覆盖层，
 * 区域尺寸完全由 [modifier] 决定，保证覆盖层与底层 PlayerView 像素对齐。
 */
/**
 * 中段跳过按钮（站源下发 middle 片段时出现，仿 fongmi 的片头/广告跳过胶囊）。
 * 只提示、不自动跳：站源标注的区间不一定准，硬跳可能把正片吃掉。
 * 倒计时取自 500ms 一跳的进度流，跳到片段结尾后 Players 会清掉 middleSkip，按钮自动消失。
 */
@Composable
private fun MiddleSkipChip(modifier: Modifier = Modifier) {
    val seg = Players.state.collectAsStateWithLifecycle().value.middleSkip ?: return
    val progress = Players.progress.collectAsStateWithLifecycle().value
    val remainSec = ((seg.endMs - progress.positionMs).coerceAtLeast(0L) / 1000L)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { Players.skipMiddleSegment() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = if (remainSec > 0) "跳过广告 ${remainSec}s" else "跳过广告",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = Color.White,
        )
    }
}

@Composable
private fun PreviewPlayerArea(
    modifier: Modifier,
    playerState: Players.PlayerState,
    /** 详情未就绪时强制显示转圈（fongmi 进页面即 showProgress），就绪后跟播放器 buffering 状态 */
    showLoading: Boolean = false,
    /** 非空时代表当前源是磁力/BT 地址（播不了），在预览区画提示文案 */
    blockedMessage: String? = null,
    /** 解析或播放失败时的提示文案（对齐 fongmi showError，压在预览区中央） */
    errorMessage: String? = null,
    controlsVisible: Boolean,
    locked: Boolean,
    onToggleControls: () -> Unit,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onSeekDragChange: (Boolean) -> Unit,
    // 投屏入口：null = 当前没有可投内容（未起播/磁力源），按钮不显示
    onCast: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier.pointerInput(locked) {
            // 单击 = 显隐控制层，双击 = 进全屏（底栏右侧展开钮保留，两条路都通）。
            // 抬手后用 DOUBLE_TAP_TIMEOUT_MS（150ms，与全屏手势层统一）等第二下：
            // 等到了就进全屏（locked 时不响应），等不到才当单击显隐控制层。
            // 移动过或点在控制层按钮等已消费事件的手势全程让位
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downX = down.position.x
                val downY = down.position.y
                var moved = false
                var consumedByChild = false
                // 读一个事件包：更新 moved / consumedByChild，返回手势是否该结束（抬手或已移出）
                suspend fun AwaitPointerEventScope.drain(): Boolean {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.isConsumed }) consumedByChild = true
                    if (event.changes.all { !it.pressed }) return true
                    val c = event.changes.firstOrNull() ?: return moved
                    if (hypot(c.position.x - downX, c.position.y - downY) >
                        viewConfiguration.touchSlop
                    ) {
                        moved = true
                    }
                    return moved
                }

                var done = false
                while (!done) done = drain()
                if (moved || consumedByChild) return@awaitEachGesture
                val second = withTimeoutOrNull(DOUBLE_TAP_TIMEOUT_MS) {
                    awaitFirstDown(requireUnconsumed = false)
                }
                if (second != null) {
                    // 双击：等第二次抬起后进入全屏（锁定时不响应）
                    while (true) {
                        val e2 = awaitPointerEvent()
                        if (e2.changes.all { !it.pressed }) break
                    }
                    if (!locked) onEnterFullscreen()
                } else if (playerState.error == null) {
                    // 单击：判窗内没等来第二下，这时候才显隐控制层
                    onToggleControls()
                }
            }
        },
    ) {
        // 加载转圈（fongmi: view_progress；进页面即显示，STATE_READY 后随 buffering 显隐）
        // 放在控制层下面：缓冲时转圈在按钮后方，按钮仍然可点击（与 fongmi 同款 z-order）
        // 转圈固定在屏幕中心，不随网速文字出现而位移
        if (showLoading || playerState.buffering || playerState.switching) {
            ArcStretchSpinner(
                modifier = Modifier.align(Alignment.Center),
                size = 36.dp,
                strokeWidth = 3.dp,
                color = Color.White,
            )
            // 网速文字只属于「缓冲转圈」：首次进入的加载转圈（showLoading）不显示网速，
            // 缓冲/换集期间每秒采样刷新（TrafficStats），缓冲结束随转圈一起消失
            if (playerState.buffering || playerState.switching) {
                var speedText by remember { mutableStateOf("") }
                LaunchedEffect(Unit) {
                    com.ican.tvplay.player.core.Traffic.reset()
                    while (true) {
                        speedText = com.ican.tvplay.player.core.Traffic.setSpeed()
                        kotlinx.coroutines.delay(1000)
                    }
                }
                if (speedText.isNotEmpty()) {
                    Text(
                        text = speedText,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = 40.dp),
                    )
                }
            }
        }

        // 磁力/BT 源提示：地址只有 magnet:/ed2k:/thunder: 时本机播不了，
        // 用黑底提示盖住预览区（放在控制层下面，返回/选集按钮仍可点）
        blockedMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = msg.substringBefore('\n'),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    msg.substringAfter('\n', "").takeIf { it.isNotEmpty() }?.let { sub ->
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }

        // 解析/播放失败提示（对齐 fongmi VideoActivity.showError：错误文案直接压在播放区上，
        // 不再只剩一片黑；小窗也能看到为什么没画面）
        errorMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    // 错误归一化给出的建议动作（换线路/切软解/检查网络）：只提示，具体操作走各按钮
                    if (playerState.errorAction.isNotEmpty()) {
                        Text(
                            text = "建议：${playerState.errorAction}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.6f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        // 中段跳过（站源下发 middle 片段）：与控制层解耦，控件自动隐藏后仍然常驻，
        // 否则广告播完才看到按钮，等于没做
        MiddleSkipChip(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp),
        )

        // 预览小窗控制层：单击视频区显示/隐藏（fongmi 同款交互）
        // 返回键随控制层显隐（fongmi 同款：控制层隐藏时返回键一起消失），48dp 纯图标无背景
        // 显隐加淡入淡出（200ms，对齐 miuix），不改尺寸/位置/间距
        AnimatedVisibility(
            visible = controlsVisible && !locked,
            enter = fadeIn(tween(CONTROL_FADE_DURATION_MS)),
            exit = fadeOut(tween(CONTROL_FADE_DURATION_MS)),
        ) {
            // 控制层不再自带 clickable：空白处的单击/双击统一由外层手势层处理，
            // 只有按钮（已消费事件）才让位，保证控制层显示时双击同样能进全屏
            Box(modifier = Modifier.fillMaxSize()) {
                // 顶栏：返回（左） + 投屏（右），fongmi 同款 48dp 纯图标，无圆形底色
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 4.dp),
                ) {
                    PlayerOverlayIconButton(
                        icon = COUIIcons.ChevronBackward,
                        desc = "返回",
                        onClick = { onBack() },
                        boxSize = 48.dp,
                        iconSize = 30.dp,
                        pressCircleSize = 40.dp,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    // 投屏（fongmi view_control_vod 顶栏右侧 cast）：与返回/播放/全屏共用同一按压圆底组件，
                    // 图标 22dp 与其它图标的视觉体量平衡；常驻显示，没有可投内容时点了不动作
                    onCast?.let { cast ->
                        PlayerOverlayIconButton(
                            icon = AppIcons.Cast,
                            desc = "投屏",
                            onClick = cast,
                            boxSize = 48.dp,
                            iconSize = 22.dp,
                            pressCircleSize = 40.dp,
                        )
                    }
                }

                // 中部不再有上集/播放暂停/下集：播放暂停缩为 40dp 钮移到片头左侧，
                // 片尾右侧改为进全屏的展开钮（见底部进度条行）
                // 底部：进度条（左右 8dp 让图标中心与顶栏对齐，容器 paddingBottom 4dp）
                // 不挂底部渐变阴影：进度条行直接叠加在视频画面上
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        // 图标中心与顶栏返回/投屏对齐：40dp 按钮 + 8dp 边距 = 中心距边 28dp；
                        // 底部 4dp 抵消按钮从 32dp 增到 40dp 的高度差，图标与进度条垂直中心保持原位
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    // 片头左侧：播放/暂停（40dp 热区 + 24dp 图标，与顶栏图标中心对齐）
                    // 暂停用收窄竖条版本，视觉重量与播放三角一致
                    MiniSmallBtn(
                        icon = if (playerState.playing) AppIcons.PauseNarrow else AppIcons.Play,
                        desc = if (playerState.playing) "暂停" else "播放",
                        onClick = { onTogglePlay() },
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PlayerProgressRow(onDragFractionChange = { onSeekDragChange(it != null) })
                    Spacer(modifier = Modifier.width(8.dp))
                    // 片尾右侧：展开（进全屏），原双击进全屏的手势保持不变
                    MiniSmallBtn(
                        icon = AppIcons.Fullscreen,
                        desc = "全屏",
                        onClick = { onEnterFullscreen() },
                        iconSize = 26.dp,
                    )
                }
            }
        }
    }
}

/** fongmi Sniffer.CLICKER：`[a=cr:{...}/]显示名[/a]` → 显示名（去首尾空白），其它文本原样保留 */
private val ClickerRegex = Regex("""\[a=cr:(\{.*?\})\/](.*?)\[\/a]""")

private fun buildClickableText(text: String): String {
    if (!text.contains("[a=cr:")) return text
    return ClickerRegex.replace(text) { it.groupValues[2].trim() }
}

/**
 * 影片基础信息区块（竖屏信息流 / 横屏右侧信息列共用）：
 * 标题+收藏，下方两行——第一行只有站源；第二行 年份 · 地区 · 类型 · 更新至第X集。
 * 所有字段名（站源/年份/地区/类型）都不显示，只留值；类型多项之间用「/」。
 */
@Composable
private fun VideoMetaSection(
    v: Video,
    lineFlag: String,
    /** 完整详情是否已就绪：标题始终即时显示；站源/年份/地区/类型/更新至X集/演职员整块渐显 */
    infoReady: Boolean,
    modifier: Modifier = Modifier,
    // 标题行 → 下方信息行的间距：竖屏补 8dp（收藏钮缩 32dp 后需恢复呼吸感）；
    // 横屏 0（横屏标题顶部需与小窗顶对齐，仅标题下方要呼吸感，由 metaTopPadding 提供）
    metaTopPadding: Dp = 0.dp,
) {
    Column(modifier = modifier) {
        // 标题 + 收藏按钮（收藏入口在标题右侧，圆钮尺寸/样式不变）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = v.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            FavoriteButton(v = v)
        }

        // 标题 ↔ 自身信息内容：收藏钮缩为 32dp 后行内居中留白消失，按方向补回；
        // 详情未就绪时下方信息行不显示，这段间距也不保留
        if (infoReady && metaTopPadding > 0.dp) {
            Spacer(modifier = Modifier.height(metaTopPadding))
        }

        // 更新备注（fongmi: remark）：完结与否跟站源备注（vod_remarks = v.rating）走，
        // 站源说完结就显示「已完结」；否则显示「更新至第 X 集」，
        // X 用所有线路集标题解析出的最大集号，与追番页同口径
        val allEpisodeLines = if (v.playSources.isNotEmpty()) {
            v.playSources.map { it.episodes }
        } else {
            listOf(v.episodes)
        }
        val siteRemark = v.rating.trim()
        val finishedBySite = siteRemark.contains("完结") ||
            siteRemark.contains("全集") ||
            FinishedRemarkRegex.containsMatchIn(siteRemark)
        val latestEpisodeNo = com.ican.tvplay.data.EpisodeNumber.latest(v)
        val remark = when {
            finishedBySite -> "已完结"
            latestEpisodeNo <= 0 -> ""
            // 站源没给备注时，退回「最后一集标题含完结」
            allEpisodeLines.any { line -> line.lastOrNull()?.title?.contains("完结") == true } ->
                "已完结"
            else -> "更新至第${latestEpisodeNo}集"
        }

        // 站源（fongmi: site）
        // 兜底顺序：detail 自带的站源名 → 本次播放缓存的站点名 → 线路名。
        // 爱刷这类详情返回不带站点信息的源，只能靠后两级，否则会显示成线路名「刷刷刷」
        val sourceDisplay = v.sourceName
            .ifBlank {
                com.ican.tvplay.ui.components.siteShortName(
                    Players.cachedVideo?.site?.name.orEmpty(),
                )
            }
            .ifBlank { lineFlag.substringBefore("|") }

        // 第一行：站源单独一行（值未知/空白时整行不显示）
        val sourceText = sourceDisplay.trim().takeIf { it.isNotEmpty() && it != "未知" }

        // 第三行：年份 · 地区 · 类型，字段名一律不显示；放不下最多两行、再长省略。
        // 任何一项的值是「未知」（站源没给该字段时的兜底文案）就整项不显示，不留空档。
        // 类型：站源写法不统一——花卷类用「，」/「,」，玩偶哥哥用半角空格（「国产动漫 古装 动画 剧情 情」），
        // 所以顿号/逗号/斜杠/竖线/空白全当分隔符，拆完去重，项之间统一用「/」。
        val categoryText = run {
            val tokens = v.categoryName
                .split(Regex("[、，,/／|]+|\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "未知" }
                .distinct()
            // 碎片单字（如「剧情 情」里的「情」）是源里被截断的重复标签，
            // 只要它出现在别的标签里就不单独显示；独立的单字类型照常保留
            tokens
                .filter { token ->
                    token.length > 1 || tokens.none { other -> other != token && other.contains(token) }
                }
                .joinToString("/")
        }.takeIf { it.isNotEmpty() }
        val regionText = v.region.trim().takeIf { it.isNotEmpty() && it != "未知" }
        // 导演：对齐 fongmi Vod.getDirector() 原样 trim，不拆分/不重排（音乐站把「专辑」放在这个字段，
        // 专辑名常含 / 、空格等分隔符，按分隔符拆开会把专辑名切碎）；
        // Clicker 标记按 fm Sniffer.buildClickable 解析成显示名（[a=cr:{...}/]文夫[/a] → 文夫）
        val directorText = buildClickableText(v.director.trim()).trim().takeIf { it.isNotEmpty() && it != "未知" && it != "无" }.orEmpty()
        // 演员不做任何拆分/改标点：站源怎么写就怎么显示（源里常用空格或逗号混排，
        // 强行统一分隔符反而会把名字切碎）；Clicker 标记同样解析成显示名
        val actorText = buildClickableText(v.actor.trim()).trim().takeIf { it.isNotEmpty() && it != "未知" && it != "无" }.orEmpty()
        // 站源不再单独占行，收进「年份·地区·类型」这一行并排在第一位
        val detailItems = buildList {
            sourceText?.let { add(it) }
            if (v.year > 0) add(v.year.toString())
            regionText?.let { add(it) }
            categoryText?.let { add(it) }
        }

        // 标题下方整块（含站源、更新备注、年份/地区/类型、演职员）等详情返回后才渐显：
        // 详情未就绪时不参与组合、不占高度（加载期不留空白间隙），就绪后立刻 0→1 渐显一次；标题不参与。
        // 不延迟渐显：高度展开让线路/选集平移让位与信息渐显同起同落
        val infoAlpha = rememberAsyncRevealAlpha(infoReady)
        if (infoReady && (remark.isNotBlank() || detailItems.isNotEmpty() ||
            directorText.isNotBlank() || actorText.isNotBlank())
        ) {
            Column(
                modifier = Modifier.alpha(infoAlpha),
                verticalArrangement = Arrangement.spacedBy(Spacing.videoTitleToMetaGap),
            ) {
                // 第一行：更新备注单独一行（更新至第X集 / 已完结）
                if (remark.isNotBlank()) {
                    Text(
                        text = remark,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                // 第二行：站源 · 年份 · 地区 · 类型（站源排第一位，字段名都不显示）
                if (detailItems.isNotEmpty()) {
                    Text(
                        text = detailItems.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 导演：一行，站源没给就整行不显示
                if (directorText.isNotBlank()) {
                    Text(
                        text = "导演：$directorText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 演员：一行，名字再多也只显示一行，末尾省略
                if (actorText.isNotBlank()) {
                    Text(
                        text = "演员：$actorText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 标题行收藏按钮（竖屏/横屏共用）：裸图标无圆形底色，32dp 点击热区，
 * 已收藏心形粉色，点击切换收藏并携带站源信息。
 * 动画（移植自 React Like 组件）：收藏时心形先消失再弹簧回弹（过冲放大），
 * 同时迸射绽放粒子；取消收藏时心形轻微收缩再恢复。 */
/**
 * 收藏态缓存（videoId → 是否已收藏）。
 * 详情信息流会因「错误态/刷新态切换」而整块重建（PullToRefresh 分支变化），
 * FavoriteButton 的 remember 状态随之清零；用这份缓存兜住重建后的首帧，
 * 避免切集/切源时收藏钮先画空心、查库回来才变红的闪动。
 */
private val favoriteStateCache = mutableMapOf<String, Boolean>()

@Composable
private fun FavoriteButton(v: Video) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    var isFav by remember { mutableStateOf(favoriteStateCache[v.id] ?: false) }
    // 每次点击收藏自增，作为粒子动画重播的 key；初始 -1 表示页面加载时不播动画
    var beat by remember { mutableIntStateOf(-1) }

    LaunchedEffect(v.id) {
        val fav = container.favoriteDao.isFavorite(v.id)
        favoriteStateCache[v.id] = fav
        isFav = fav
    }

    // 心形弹出动画：收藏时 snap 到 0 再弹簧回弹（过冲），取消收藏时轻微收缩再恢复
    val heartScale = remember { Animatable(1f) }
    val scale = heartScale.value

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            // 32dp（原 48dp circleButton）：不再把标题行撑高，横屏下标题字顶与小窗顶对齐；
            // 图标仍 26dp 不变，仅点击热区变小
            .size(32.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    val newFav = !isFav
                    isFav = newFav
                    favoriteStateCache[v.id] = newFav
                    if (newFav) beat++
                    // 心形动画仅在点击时触发
                    scope.launch {
                        if (newFav) {
                            heartScale.snapTo(0f)
                            heartScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow,
                                ),
                            )
                        } else {
                            heartScale.animateTo(0.82f, tween(durationMillis = 70))
                            heartScale.animateTo(1f, tween(durationMillis = 120))
                        }
                    }
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        if (newFav) {
                            // 记录视频所在站源：点击收藏时按此站源拉详情并播放
                            val cached = Players.cachedVideo
                            val favSiteKey = cached?.siteKey ?: ""
                            val favSiteName = v.sourceName.ifBlank {
                                com.ican.tvplay.ui.components.siteShortName(
                                    cached?.site?.name.orEmpty(),
                                    favSiteKey,
                                )
                            }
                            // 追更基线：以收藏时站源最新集号为基线，避免「刚收藏就提示更新」
                            // 口径：解析所有线路的集标题取最大集号（不是条目数，也不是首条线路）
                            val episodeCount = com.ican.tvplay.data.EpisodeNumber.latest(v)
                            val now = System.currentTimeMillis()
                            container.favoriteDao.upsert(
                                FavoriteEntity(
                                    videoId = v.id,
                                    title = v.title,
                                    cover = v.cover,
                                    categoryName = v.categoryName,
                                    addedAt = now,
                                    sourceKey = favSiteKey,
                                    sourceName = favSiteName,
                                    episodeCount = episodeCount,
                                    ackEpisodeCount = episodeCount,
                                    lastUpdatedAt = 0L,
                                    lastCheckedAt = now,
                                    // 记下这条收藏属于哪份接口配置：以后点击时要先切回同一份配置再播
                                    configUrl = container.settingsRepository.configUrl.value,
                                ),
                            )
                        } else {
                            container.favoriteDao.delete(v.id)
                        }
                    }
                },
            ),
    ) {
        // 绽放粒子层（仅点击收藏后挂载，beat=-1 时页面加载不播）
        if (isFav && beat >= 0) {
            FavoriteBloom(beat = beat)
        }
        Icon(
            imageVector = if (isFav) AppIcons.Favorite else AppIcons.FavoriteBorder,
            contentDescription = if (isFav) "取消收藏" else "收藏",
            tint = if (isFav) BrandPink else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            // 26dp：心形图形约 20dp 视觉高，与标题（24sp）字面齐平；空心/实心共用同一尺寸
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

/** 绽放粒子：7 对彩色圆点沿辐条方向向外迸射，末段渐隐。
 * 每次 [beat] 变化重播一次。移植自 React Like 组件 Bloom 效果（已移除绽放环）。 */
@Composable
private fun FavoriteBloom(beat: Int) {
    val density = LocalDensity.current
    // 7 种固定颜色，与 React 版本一致
    val colors = remember {
        listOf(
            Color(0xFFf48ea7),
            Color(0xFFcc8ef5),
            Color(0xFF8ce8c3),
            Color(0xFF91d2fa),
            Color(0xFFf5a524),
            Color(0xFFe5484d),
            Color(0xFF9fc7fa),
        )
    }

    // 7 条辐条，每条 2 粒（颜色 k 与 k+3），沿辐条方向向外飞
    val spokes = remember {
        (0 until 7).flatMap { k ->
            val angle = k * (2.0 * Math.PI / 7.0) - Math.PI / 2.0
            listOf(
                BloomDotSpec(angle, colors[k % colors.size], 0L),
                BloomDotSpec(angle, colors[(k + 3) % colors.size], 35L),
            )
        }
    }

    Box(
        modifier = Modifier.requiredSize(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 彩点
        spokes.forEach { spec ->
            BloomDot(spec, beat, density)
        }
    }
}

private data class BloomDotSpec(
    val angle: Double, // 弧度，辐条方向
    val color: Color,
    val delay: Long,   // ms，发射延迟
)

@Composable
private fun BloomDot(spec: BloomDotSpec, beat: Int, density: Density) {
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(beat) {
        progress = 0f
        delay(spec.delay)
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(durationMillis = 800, easing = LinearEasing),
        ) { value, _ -> progress = value }
    }

    val t = progress
    // 分段飞行：前段快速抵达爱心边缘（对应爱心过冲峰值时刻），后段缓慢向外扩散
    // 爱心峰值约在 360ms（StiffnessLow + MediumBouncy），粒子总时长 800ms
    val peakRatio = 0.45f   // t=0.45 时粒子抵达爱心边缘
    val edgeDist = 15f      // dp，爱心峰值时的边缘半径（26dp 心形 × 过冲 ~1.15）
    val maxDist = 26f       // dp，最终扩散距离
    val dist = if (t < peakRatio) {
        (t / peakRatio) * edgeDist
    } else {
        edgeDist + ((t - peakRatio) / (1f - peakRatio)) * (maxDist - edgeDist)
    }
    val x = (Math.cos(spec.angle) * dist).toFloat()
    val y = (Math.sin(spec.angle) * dist).toFloat()
    // 末段渐隐
    val alpha = (1f - ((t - 0.5f) / 0.5f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    val dotScale = 1f - t * 0.3f

    with(density) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .graphicsLayer {
                    translationX = x.dp.toPx()
                    translationY = y.dp.toPx()
                    this.alpha = alpha
                    scaleX = dotScale
                    scaleY = dotScale
                }
                .background(spec.color, CircleShape),
        )
    }
}

/** 线路区块（fongmi: detail_flag）：横向滚动 chips */
/**
 * 异步到位内容的渐显透明度（200ms）：
 * - 首帧 [ready] 已为 true（进页即有的数据）：直接 1，不做动画；
 * - 仅在 false→true（数据等一会才到位）时 0→1 渐显一次，之后状态变化不重复播放。
 */
@Composable
private fun rememberAsyncRevealAlpha(ready: Boolean): Float {
    val alpha = remember { Animatable(if (ready) 1f else 0f) }
    val started = remember { mutableStateOf(ready) }
    LaunchedEffect(ready) {
        if (ready && !started.value) {
            started.value = true
            alpha.snapTo(0f)
            alpha.animateTo(1f, tween(DETAIL_CONTENT_FADE_IN_MS))
        }
    }
    return alpha.value
}

@Composable
private fun Modifier.asyncContentFadeIn(ready: Boolean): Modifier =
    this.alpha(rememberAsyncRevealAlpha(ready))

@Composable
private fun LineSection(
    v: Video,
    lineFlag: String,
    onLineChange: (String) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val darkMode = LocalDarkTheme.current
    // 当前选中线路在列表中的索引
    val selectedIdx = v.playSources.indexOfFirst { it.flag == lineFlag }.coerceAtLeast(0)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = selectedIdx,
    )
    // 用户点击平滑滚动时，让落定的 chip 与边缘留出半个列表间距（仅 animate 分支加，自动定位不加）
    val paddingHalfPx = with(LocalDensity.current) { (Spacing.dialogItemGap / 2).toPx() }
    // userScrolled：仅当本次选中项是用户在列表里点出来的（且点的不是当前项）才置 true；
    // 进页 / 异步到位 / 倒序切换等自动定位一律零动画；动画与否由这一次是否用户点击决定
    var userScrolled by remember { mutableStateOf(false) }
    // 切线路时：进页 / 自动定位无动画贴左；仅用户点击才按遮挡量平滑滚动并留半间距
    LaunchedEffect(lineFlag) {
        val animate = userScrolled
        userScrolled = false
        if (v.playSources.isEmpty() || selectedIdx !in v.playSources.indices) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .filter { it > selectedIdx }
            .first()
        if (!animate) {
            // 进页 / 自动定位：无动画贴左，选中项落在列表第一位
            listState.scrollToItem(selectedIdx)
        } else {
            val info = listState.layoutInfo
            val viewportStart = info.viewportStartOffset
            val viewportEnd = info.viewportEndOffset
            val item = info.visibleItemsInfo.firstOrNull { it.index == selectedIdx }
            when {
                item == null -> listState.animateScrollToItem(selectedIdx)
                item.offset < viewportStart ->
                    listState.animateScrollBy((item.offset - viewportStart).toFloat() - paddingHalfPx)
                item.offset + item.size > viewportEnd ->
                    listState.animateScrollBy((item.offset + item.size - viewportEnd).toFloat() + paddingHalfPx)
            }
        }
    }
    Column(modifier = modifier) {
        Text(
            text = "线路",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )
        Spacer(modifier = Modifier.height(Spacing.videoTitleContentGap))
    // 通栏横滑（首页顶部分类 Tab 同款）：列表天然占满全宽，contentPadding 保证
    // 静止时首尾 chips 对齐全局基准线，滑动时条目可完整滑到屏幕最边缘
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
        // 异步到位的线路 chips 渐显：首帧已有线路（缓存详情）直接显示不动画；
        // 等详情加载后才出现的才 200ms 渐显一次，「线路」标题不参与
        modifier = Modifier.asyncContentFadeIn(ready = v.playSources.isNotEmpty()),
    ) {
        items(v.playSources, key = { it.flag }, contentType = { "line" }) { source ->
            val selected = source.flag == lineFlag
            val shape = couiCardShape()
            val selectedFill = MiuixTheme.colorScheme.primary
            val selectedText = MiuixTheme.colorScheme.onPrimary
            val unselectedFill = if (darkMode) Color(0x1AFFFFFF) else Color(0x14000000)
            val unselectedText = if (darkMode) Color(0xE6FFFFFF) else Color(0xE6000000)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    // 几何与选集 EpisodeChip 一致：40dp 最小宽、四边 dialogItemPadding，高度随内容撑开
                    .defaultMinSize(minWidth = 40.dp)
                    .tvCardEffect(
                        onClick = { if (source.flag != lineFlag) userScrolled = true; onLineChange(source.flag) },
                        shape = shape, focusedScale = 1.05f, glow = false,
                        // 线路列表自带选中态：整列表统一去掉按压/点击蒙层，选中色即反馈
                        pressEffect = false,
                        clipContent = false,
                    )
                    .couiCardSurface(
                        // COUI Chip：选中 primary 实底；未选中 container8
                        if (selected) selectedFill else unselectedFill,
                    )
                    .padding(12.dp),
            ) {
                Text(
                    text = source.flag,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) selectedText else unselectedText,
                    fontWeight = if (selected) FontWeight.SemiBold else null,
                    maxLines = 1,
                )
            }
        }
    }
    }
}

/**
 * 画质行（fongmi QualityAdapter + activity_video.xml 的 quality 行）：
 * 结构与 LineSection 一致（标题 + chip 行），显示条件是 url.values.size > 1（由调用方判断）。
 * 样式与线路/选集完全一致，选中态用主题 primary。
 */
@Composable
private fun QualityRow(
    qualities: List<com.ican.tvplay.data.remote.PlayQuality>,
    qualityPosition: Int,
    onQualityChange: (Int) -> Unit,
    horizontalPadding: Dp,
) {
    val darkMode = LocalDarkTheme.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = qualityPosition.coerceAtLeast(0))
    // 用户点击平滑滚动时，让落定的 chip 与边缘留出半个列表间距（仅 animate 分支加，自动定位不加）
    val paddingHalfPx = with(LocalDensity.current) { (Spacing.dialogItemGap / 2).toPx() }
    // userScrolled：仅用户点击切换画质才置 true；进页 / 异步到位自动定位零动画（口径同 LineSection）
    var userScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(qualityPosition) {
        val animate = userScrolled
        userScrolled = false
        if (qualityPosition !in qualities.indices) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .filter { it > qualityPosition }
            .first()
        if (!animate) {
            // 进页 / 自动定位：无动画贴左，选中项落在列表第一位
            listState.scrollToItem(qualityPosition)
        } else {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == qualityPosition }
            when {
                item == null -> listState.animateScrollToItem(qualityPosition)
                item.offset < info.viewportStartOffset ->
                    listState.animateScrollBy((item.offset - info.viewportStartOffset).toFloat() - paddingHalfPx)
                item.offset + item.size > info.viewportEndOffset ->
                    listState.animateScrollBy((item.offset + item.size - info.viewportEndOffset).toFloat() + paddingHalfPx)
            }
        }
    }
    // 画质行只在播放解析返回多条画质后才出现（条件组合首次进入）：整行 200ms 渐显
    val appearAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appearAlpha.animateTo(1f, tween(DETAIL_CONTENT_FADE_IN_MS))
    }
    Column(modifier = Modifier.alpha(appearAlpha.value)) {
        Text(
            text = "画质",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )
        Spacer(modifier = Modifier.height(Spacing.videoTitleContentGap))
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
    ) {
        itemsIndexed(qualities, key = { idx, q -> "$idx|${q.name}|${q.url.take(40)}" }, contentType = { _, _ -> "quality" }) { idx, q ->
            val selected = idx == qualityPosition
            val shape = couiCardShape()
            val selectedFill = MiuixTheme.colorScheme.primary
            val selectedText = MiuixTheme.colorScheme.onPrimary
            val unselectedFill = if (darkMode) Color(0x1AFFFFFF) else Color(0x14000000)
            val unselectedText = if (darkMode) Color(0xE6FFFFFF) else Color(0xE6000000)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 40.dp)
                    .tvCardEffect(
                        onClick = { if (idx != qualityPosition) userScrolled = true; onQualityChange(idx) },
                        shape = shape, focusedScale = 1.05f, glow = false,
                        pressEffect = false,
                        clipContent = false,
                    )
                    .couiCardSurface(
                        if (selected) selectedFill else unselectedFill,
                    )
                    .padding(12.dp),
            ) {
                Text(
                    // 名称为空时兜底成位置（fongmi Url.n(position)，数组形态才有名称）
                    text = q.name.ifBlank { "画质${idx + 1}" },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) selectedText else unselectedText,
                    fontWeight = if (selected) FontWeight.SemiBold else null,
                    maxLines = 1,
                )
            }
        }
    }
    }
}

/** 选集区块（fongmi: detail_episode 的展开态）：标题 + 常驻分页网格。
 *  原「展开」弹窗的内容（顶部分页 Tab + 底部选集网格）整块内联到页面，不再折叠、不再弹窗。
 *  正序/倒序开关已移除：集始终按站源顺序正序排列。 */
@Composable
private fun EpisodeSection(
    lineEpisodes: List<Episode>,
    episodeIndex: Int,
    onEpisodeSelect: (Int) -> Unit,
    /** 重复点当前已选中的集：对齐 fongmi shouldEnterFullscreen，直接转全屏、不重解析 */
    onEpisodeReselect: () -> Unit = {},
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "选集",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.videoTitleContentGap))

        EpisodeGridInline(
            episodes = lineEpisodes,
            currentIndex = episodeIndex,
            horizontalPadding = horizontalPadding,
            onSelect = { idx ->
                // 同 chip：当前集再点一次 → 转全屏（fongmi shouldEnterFullscreen）
                if (idx == episodeIndex) onEpisodeReselect() else onEpisodeSelect(idx)
            },
        )
    }
}

/** 常驻选集网格（由原「展开」弹窗内联而来，排布规则沿用弹窗）：
 *  - 列数按「最长集名实测宽度」动态计算（1~5 列）：列宽放得下最长标题就多排一列
 *  - 行数固定 [INLINE_GRID_ROWS] 行/页，每页 itemCount = 列数 × 行数
 *  - 多页时顶部 Tab 显示每页集号范围（如 "1 - 10"），底部 HorizontalPager 翻页
 *  - 集始终按站源顺序正序排列，分页与页内顺序一致 */
private const val INLINE_GRID_ROWS = 4

@Composable
private fun EpisodeGridInline(
    episodes: List<Episode>,
    currentIndex: Int,
    horizontalPadding: Dp,
    onSelect: (Int) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val chipTextStyle = MaterialTheme.typography.labelMedium
    val density = LocalDensity.current
    // 最长集名的实际文字宽度：网盘源的长文件名（[1.70GB]S01E25.4K.mp4）也按实测走
    val maxTitleWidth = remember(episodes, chipTextStyle, density) {
        if (episodes.isEmpty()) 0.dp else with(density) {
            episodes.maxOf { textMeasurer.measure(it.title, chipTextStyle).size.width }.toDp()
        }
    }
    val oneLineTextHeight = remember(chipTextStyle, density) {
        with(density) { textMeasurer.measure("国", chipTextStyle).size.height.toDp() }
    }

    // 异步就绪的选集内容（分页 Tab + 网格）渐显：首帧已有选集直接显示不动画；
    // 加载完成后才出现的 200ms 渐显一次，「选集」标题不参与
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().asyncContentFadeIn(ready = episodes.isNotEmpty())) {
        // 网格可用宽度 = 页面宽 − 左右页面基准线（与线路 chip 同一基准）
        val gridWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(80.dp)
        // 单个 chip 最小宽 = 文字宽 + 左右各 12dp 内边距 + 8dp 余量（选中加粗、字体渲染差异）
        val minChipWidth = maxTitleWidth + 24.dp + 8.dp
        val spanCount = run {
            var span = 5
            while (span > 1) {
                val columnWidth = (gridWidth - Spacing.dialogItemGap * (span - 1)) / span
                if (columnWidth >= minChipWidth) break
                span--
            }
            span
        }
        // 一行放不下时：按「最长标题在列宽约束下的实际排版高度」反推需要几行（最多 3 行）
        val titleLines = if (minChipWidth <= gridWidth || oneLineTextHeight.value <= 0f) {
            1
        } else {
            val textWidth = (gridWidth - 24.dp).coerceAtLeast(40.dp)
            val wrappedHeight = with(density) {
                val constraints = Constraints(maxWidth = textWidth.roundToPx())
                episodes.maxOfOrNull {
                    textMeasurer.measure(it.title, chipTextStyle, constraints = constraints).size.height
                }?.toDp() ?: 0.dp
            }
            kotlin.math.ceil(wrappedHeight.value / oneLineTextHeight.value)
                .toInt()
                .coerceIn(1, 3)
        }
        val chipHeight = if (titleLines > 1) {
            (oneLineTextHeight * titleLines + 24.dp).coerceIn(Spacing.episodeChipHeight, 88.dp)
        } else {
            Spacing.episodeChipHeight
        }

        val itemCount = spanCount * INLINE_GRID_ROWS
        // 空集（详情加载中）时 pageCount 至少为 1，避免 coerceIn(0, -1) 崩溃
        val pageCount = ((episodes.size + itemCount - 1) / itemCount).coerceAtLeast(1)
        // 分页标题：始终正序 "1 - 10" / "11 - 20" ...
        val pageTitles = (0 until pageCount).map { p ->
            val start = p * itemCount + 1
            val end = minOf((p + 1) * itemCount, episodes.size)
            "$start - $end"
        }
        // 当前播放集所在页（始终按正序分页计算）
        val currentPage = if (episodes.isNotEmpty()) {
            (currentIndex / itemCount).coerceIn(0, pageCount - 1)
        } else 0

        // 选集从「空（详情加载中）」变为就绪时重建分页状态：否则加载期记住的 initialPage=0
        // 会先画一帧第一页，再靠下面的 LaunchedEffect 跳到历史集所在页（首帧闪第一页选集）。
        val pagerState = key(episodes) { rememberPagerState(initialPage = currentPage, pageCount = { pageCount }) }
        val tabListState = key(episodes) { rememberLazyListState(initialFirstVisibleItemIndex = currentPage) }
        val scope = rememberCoroutineScope()

        // 切集/换线路后当前页变化：pager 与 Tab 跟过去（无动画，避免抢用户正在做的翻页）
        LaunchedEffect(currentPage) {
            if (pagerState.currentPage != currentPage) pagerState.scrollToPage(currentPage)
            if (tabListState.firstVisibleItemIndex != currentPage) tabListState.scrollToItem(currentPage)
        }
        // 翻页后 Tab 行跟随：与单选集行同款「智能滚动」——目标 Tab 已完整可见就不动，
        // 仅被左右裁切时才滚到刚好完整露出
        LaunchedEffect(pagerState.currentPage) {
            val target = pagerState.currentPage
            snapshotFlow { tabListState.layoutInfo.totalItemsCount }
                .filter { it > target }
                .first()
            val info = tabListState.layoutInfo
            val viewportStart = info.viewportStartOffset
            val viewportEnd = info.viewportEndOffset
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            when {
                item == null -> tabListState.animateScrollToItem(target)
                item.offset < viewportStart ->
                    tabListState.animateScrollBy((item.offset - viewportStart).toFloat())
                item.offset + item.size > viewportEnd ->
                    tabListState.animateScrollBy((item.offset + item.size - viewportEnd).toFloat())
                else -> Unit // 已完全可见：不滚动
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (pageCount > 1) {
                // 自绘分页 Tab（LazyRow）：内容左右内缩 pageHorizontal，滚动时可贴到屏幕边缘
                LazyRow(
                    state = tabListState,
                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(pageTitles, key = { _, title -> title }, contentType = { _, _ -> "page_tab" }) { idx, title ->
                        val isSelected = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { scope.launch { pagerState.animateScrollToPage(idx) } }
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 选中态与首页顶部 Tab 同款：字号不变、仅绘制层放大 + 颜色过渡
                            val textScale by animateFloatAsState(
                                targetValue = if (isSelected) GRID_TAB_SELECTED_SCALE else 1f,
                                animationSpec = tween(GRID_TAB_TEXT_ANIM_MS),
                                label = "gridTabTextScale",
                            )
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                animationSpec = tween(GRID_TAB_TEXT_ANIM_MS),
                                label = "gridTabTextColor",
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = textScale
                                    scaleY = textScale
                                },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.titleContentGap))
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                // 页与页之间留出间隙，滑动时能看到页与页不粘连
                pageSpacing = Spacing.titleContentGap,
            ) { page ->
                val start = page * itemCount
                val pageEpisodes = episodes.subList(start, minOf(start + itemCount, episodes.size))
                // 页高固定为整页 4 行：末页不满也照常占高，翻页时下方内容不跳动；
                // 多出的 4dp 是网格逐项像素取整的防裁余量（背景透明，不可见）
                val pageHeight = chipHeight * INLINE_GRID_ROWS +
                    Spacing.dialogItemGap * (INLINE_GRID_ROWS - 1) + 4.dp
                LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(spanCount),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                    verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                    // 页高已定死、内容刚好吃满，网格自身不再滚动（滚动交给页面信息流）
                    userScrollEnabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                        .height(pageHeight),
                ) {
                    itemsIndexed(pageEpisodes, key = { _, ep -> ep.index }, contentType = { _, _ -> "episode" }) { dispIdx, ep ->
                        // 倒序时本页内部反转：dispIdx 0 对应页内最后一集
                        val realIdx = start + dispIdx
                        EpisodeChip(
                            title = ep.title,
                            selected = realIdx == currentIndex,
                            onClick = { onSelect(realIdx) },
                            maxLines = titleLines,
                            // 网格里标题折成多行时居中（默认 Start 会让折行后的文字贴左边）
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(chipHeight),
                            enforceMinHeight = false,
                        )
                    }
                }
            }
        }
    }
}

/** 站源接口返回的简介常带 HTML：既有 <p>/<br> 等标签残留，也有 &nbsp;/&amp; 等实体。
 *  显示前用 Html.fromHtml 一次性剥标签 + 反转义实体（&nbsp;→不可断空格、&amp;→&、&lt;/&gt; 等），
 *  避免简介里出现 &nbsp; 这类乱码。
 *  另外部分站源会在简介开头加「免费分享」及后续空白作为推广语，显示前一并剥离。 */
private fun cleanDescription(raw: String): String {
    if (raw.isBlank()) return ""
    val text = android.text.Html.fromHtml(raw, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim()
    return text.replace(Regex("^免费分享[\\s\\u3000]*"), "").trim()
}

/**
 * 简介是否值得单独展示（整块显隐与正文共用同一判定）。
 *
 * 音乐站源（酷狗等 jar）会把「专辑名」塞进 vod_content，而同一张专辑名已经作为
 * 「专辑：xxx」跟在演员行里展示（如演员：JMSN 专辑：Love Me，vod_content=Love Me）；
 * 有些源干脆把片名塞进 vod_content。这两类都是已有信息的重复，不再作为「简介」重复一行。
 * 只有简介为空或与标题/专辑名重复时才隐藏，正常影视简介不受影响。
 */
private fun visibleDescription(v: Video): String {
    val text = cleanDescription(v.description)
    if (text.isEmpty()) return ""
    if (text == v.title.trim()) return ""
    val actorText = buildClickableText(v.actor.trim())
    val directorText = buildClickableText(v.director.trim())
    val albumMarkers = listOf("专辑：$text", "专辑:$text")
    val duplicated = albumMarkers.any { actorText.contains(it) || directorText.contains(it) } ||
        actorText.trim() == text || directorText.trim() == text
    return if (duplicated) "" else text
}

/** 退出全屏/离开播放页后恢复屏幕方向：统一由播放页宿主 Activity 决定 */
private fun Activity?.restoreDefaultOrientation() {
    (this as? PlayerHost)?.restoreDefaultOrientation()
}

/**
 * 简介正文：不显示「简介」标题。默认折叠 [collapsedLines] 行、末尾带「…」，
 * 点一下整段展开、再点收起；文字本身没超出折叠行数时点击不做任何事（也就没有 ripple）。
 *
 * [expandedMaxLines]：展开后允许的行数上限。平板横屏右列高度有限，调用方按剩余高度换算
 * 行数传进来，仍然放不下时以「…」收尾，而不是被父容器从中间硬裁掉半行；
 * 竖屏/手机端传 null 表示不限（整列可滚动，能看完）。
 */
@Composable
private fun DescriptionSection(
    v: Video,
    /** 完整详情是否已就绪：就绪后简介与详情信息板块一起渐显 */
    revealReady: Boolean,
    modifier: Modifier = Modifier,
    collapsedLines: Int = 3,
    expandedMaxLines: Int? = null,
) {
    val descriptionText = visibleDescription(v)
    // 必须在空简介/未就绪提前 return 之前创建渐显状态：就绪前不占高度，就绪后立刻 0→1 渐显
    val descriptionAlpha = rememberAsyncRevealAlpha(revealReady)
    // 对齐 fongmi setText(mBinding.content)：vod_content 为空时整块「简介」隐藏，
    // 不展示「暂无简介」占位（音乐站源详情不返回简介，FM 上就只剩标题/演员/选集）；
    // 详情未就绪时同样不渲染，避免以 α=0 占着行高在标题下方留出空白
    if (descriptionText.isEmpty() || !revealReady) return
    var expanded by remember(v.id) { mutableStateOf(false) }
    // 收起态是否真的溢出：没溢出的短简介不接管点击
    var overflows by remember(v.id) { mutableStateOf(false) }
    Text(
        text = descriptionText,
        style = MaterialTheme.typography.bodyMedium,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        maxLines = if (expanded) (expandedMaxLines ?: Int.MAX_VALUE) else collapsedLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { overflows = it.hasVisualOverflow },
        // 点整段文字展开/收起，**不带任何按压特效**（indication = null）
        modifier = modifier.alpha(descriptionAlpha).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            enabled = expanded || overflows,
        ) { expanded = !expanded },
    )
}

// ========== 全屏布局 ==========

@Composable
private fun FullscreenPlayLayout(
    current: Video?,
    episodeIndex: Int,
    lineEpisodes: List<Episode>,
    playerState: Players.PlayerState,
    controlsVisible: Boolean,
    locked: Boolean,
    settings: SettingsRepository,
    onToggleControls: () -> Unit,
    onHideControls: () -> Unit,
    onControlInteract: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExitFullscreen: () -> Unit,
    onLockToggle: () -> Unit,
    onUnlock: () -> Unit,
    onBack: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    playbackSpeed: Float,
    onScaleChange: (Players.ScaleMode) -> Unit,
    autoNext: Boolean,
    onAutoNextChange: (Boolean) -> Unit,
    onEpisodeSelect: (Int) -> Unit,
    onEngineChange: (Players.Kernel) -> Unit,
    onDecodeChange: (Players.Decode) -> Unit,
    openingMs: Long,
    endingMs: Long,
    onMarkOpening: () -> Unit,
    onMarkEnding: () -> Unit,
    onClearOpening: () -> Unit,
    onClearEnding: () -> Unit,
    onSeekDragChange: (Boolean) -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onAddSubtitle: () -> Unit,
    subtitleSettingsOpen: Boolean,
    /** 投屏入口（null = 没有可投内容，顶栏不显示投屏钮） */
    onCast: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 视频信息面板里「HDR 是否真的在输出」取决于实际渲染方式：设置 SURFACE，或 HDR 片源强制 Surface
    val infoRenderSurface by settings.playerRender.collectAsStateWithLifecycle()
    val infoPlayerState by Players.state.collectAsStateWithLifecycle()
    // 全屏不再做独立亮度覆盖：窗口亮度全程跟随系统（screenBrightness = -1）。
    // 曾经的「进全屏套用上次保存的亮度、退出保存」会让全屏和竖屏预览处于两个亮度基准，
    // 而预览详情页在浅色模式下是纯白底，观感上视频更暗——两态对比失真，已移除。
    // 手势上下滑仍然只临时改窗口亮度，退出播放页随窗口销毁自然恢复。
    // 锁定状态下的解锁按钮显隐（单击唤出，2.5s 自动隐藏）
    var unlockHint by remember { mutableStateOf(false) }
    LaunchedEffect(unlockHint) {
        if (unlockHint) {
            delay(2500)
            unlockHint = false
        }
    }
    // 动作栏对话框状态
    var showEngine by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showDecode by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var showEpisodes by remember { mutableStateOf(false) }
    // 视频信息面板（全屏顶栏右上角 info 按钮）：只列编码参数，不显示标题/集名/网速/内核
    var showVideoInfo by remember { mutableStateOf(false) }
    // 选集或字幕设置侧栏打开期间抑制全部播放手势
    val sideSheetOpen = showEpisodes || subtitleSettingsOpen
    // fongmi 同款手势反馈浮层：拖动 seek 预览目标 / 长按倍速提示
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    var speedUpHint by remember { mutableStateOf(false) }
    // 拖动底部进度条时的实时目标比例：顶部居中显示「跳转至 MM:SS」，松手消失
    var sliderSeekFraction by remember { mutableStateOf<Float?>(null) }
    // 全屏左右侧上下滑调亮度/音量（fongmi PlayerGestureView 同款：左 1/4 亮度、右 1/4 音量），滑动中显示反馈浮层
    var adjustType by remember { mutableStateOf<AdjustType?>(null) }
    var adjustPercent by remember { mutableIntStateOf(0) }
    // 手势作用区域实际像素尺寸（onSizeChanged 捕获，全屏 fillMaxSize = 整屏），供亮度/音量分区与换算
    var gestureW by remember { mutableIntStateOf(0) }
    var gestureH by remember { mutableIntStateOf(0) }
    // 音量走系统媒体音量，亮度作用于本 Activity 窗口
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }
    LaunchedEffect(locked) {
        // 锁定状态切换时清理解锁按钮显隐：上锁/解锁后都从隐藏开始，避免残留上一状态的显隐
        unlockHint = false
        if (locked) {
            seekPreview = null
            speedUpHint = false
            sliderSeekFraction = null
            adjustType = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { gestureW = it.width; gestureH = it.height }
            // 背景由根 Box 提供（此处若带背景会盖住常驻 PlayerView）
            // 选集侧边弹窗打开期间（showEpisodes）抑制全部手势：弹窗改为组件内覆盖层后，
            // 事件不再被子窗口拦截，需防止遮罩上的长按/拖动误触发快进/seek
            // keys 必须含 playbackSpeed：长按快进松手时恢复「用户设定的倍速」，
            // 该值变化（如从 1.0 调为 3.0）若不重启本手势层，闭包会一直捕获进入全屏时的旧值，
            // 导致松手后错误地恢复成旧倍速
            .pointerInput(locked, sideSheetOpen, playbackSpeed) {
                // fongmi CustomKeyDown 同款手势：单击显隐控制层、双击播放暂停、长按 2 倍速快进、横向拖动快进快退
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = down.uptimeMillis
                    val downX = down.position.x
                    val downY = down.position.y
                    // 亮度/音量滑动的基准值（按下瞬间捕获一次）：亮度取当前窗口值（跟随系统时换算系统亮度），音量取当前媒体音量
                    val baseBrightness = currentWindowBrightness(context as? Activity)
                    val baseVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                    val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1
                    var axis = 0 // 0 未定 | 1 横向seek | 2 纵向/放弃
                    var isLong = false
                    var seekTarget: Long? = null
                    // 点在控制层按钮等可点击控件上（down 事件被消费）：手势全程让位，
                    // 不触发长按快进/拖动seek/单击双击（否则点动作栏按钮会被误判为视频区单击而收起控制层）
                    // 必须用 down 的消费状态立即置位：长按判定走「无后续事件超时」路径，
                    // 若只靠后续事件的 consumed 检查，手指静止长按时 gestureBlocked 永远不会置位，
                    // 底部功能栏按钮/空白区的长按就会穿透触发二倍速快进
                    var gestureBlocked = down.isConsumed
                    // 顶部/底部禁区：这两段里的滑动一律不响应（横滑 seek、纵滑亮度音量都属于「滑动」），
                    // 只有中间带才吃手势；控制层收起时同样生效（判定只看按下点位置，与控件显隐无关）
                    val topLimit = gestureH * GESTURE_TOP_EXCLUDE_FRACTION
                    val bottomLimit = gestureH * (1f - GESTURE_BOTTOM_EXCLUDE_FRACTION)
                    val inGestureBand = gestureH > 0 && downY in topLimit..bottomLimit
                    // 手指最后已知位置（长按位移判定用）：手指静止时不产生触摸事件，
                    // 裸 await 会让长按判定饿死——必须靠下方超时等待到点主动判定
                    var lastX = downX
                    var lastY = downY

                    while (true) {
                        // 在到达长按阈值的剩余时间内等事件；超时无事件 = 手指静止按住，
                        // 立即触发长按（对齐 fongmi GestureDetector.onLongPress 的系统阈值回调，约 400-500ms）
                        val canLongPress = !isLong && axis == 0 && !locked && !sideSheetOpen && !gestureBlocked
                        val event = if (canLongPress) {
                            val remaining = viewConfiguration.longPressTimeoutMillis -
                                (SystemClock.uptimeMillis() - downTime)
                            if (remaining > 0) {
                                withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            } else {
                                null // 已到阈值：立即走下方长按判定，不再等事件
                            }
                        } else {
                            awaitPointerEvent()
                        }

                        if (event == null) {
                            // 长按阈值到点（期间无新事件）：位移仍在 slop 内 → 2 倍速快进
                            if (hypot(lastX - downX, lastY - downY) <= viewConfiguration.touchSlop) {
                                if (Players.state.value.playing && Players.progress.value.durationMs > 0) {
                                    isLong = true
                                    Players.setSpeed(2f)
                                    speedUpHint = true
                                } else {
                                    axis = 2 // 未在播放：不再触发长按
                                }
                            } else {
                                axis = 2 // 已移出 slop：取消长按资格
                            }
                            continue
                        }

                        if (event.changes.any { it.isConsumed }) gestureBlocked = true
                        if (event.changes.all { !it.pressed }) break // 手指抬起
                        if (locked || gestureBlocked || sideSheetOpen) continue // 锁定/弹窗打开：拖动/长按失效，仅保留单击/双击
                        val change = event.changes.firstOrNull() ?: continue
                        lastX = change.position.x
                        lastY = change.position.y

                        if (isLong) continue // 长按快进期间忽略移动
                        // 方向判定（fongmi checkFunc：累计位移 ≥20dp，横向优先）
                        // 顶部/底部禁区（axis=3）：位移照样算「已移动」，但不做任何调节，
                        // 也不在抬起时落成单击/双击，避免禁区里滑一下就把控制层收起
                        if (axis == 0) {
                            val adx = abs(change.position.x - downX)
                            val ady = abs(change.position.y - downY)
                            if (hypot(adx, ady) >= 20.dp.toPx()) axis = when {
                                !inGestureBand -> 3
                                adx >= ady -> 1
                                else -> 2
                            }
                        }
                        // 横向拖动快进/快退（fongmi onScroll：time = deltaX * 50ms，实时预览不真 seek）
                        if (axis == 1) {
                            val prog = Players.progress.value
                            if (prog.durationMs > 0) {
                                val delta = ((change.position.x - downX) * 50).toLong()
                                seekTarget = (prog.positionMs + delta).coerceIn(0L, prog.durationMs)
                                seekPreview = seekTarget
                            }
                        }
                        // 纵向滑动：左侧调亮度、右侧调音量（fongmi 左 1/4 亮度、右 1/4 音量）；
                        // 锁定时上方 locked 已 continue 屏蔽此分支，天然满足「锁定不响应亮度/音量」
                        if (axis == 2) {
                            val dy = change.position.y - downY // 上滑为负
                            val delta = -dy / gestureH.coerceAtLeast(1) // 上滑增：0~1 变化量
                            // 顶部区域（约 15% 屏高）让位给系统下拉状态栏，避免下滑呼出状态栏时误触亮度/音量
                            if (downY >= gestureH * GESTURE_TOP_EXCLUDE_FRACTION) {
                                when {
                                    gestureW > 0 && downX < gestureW / 4f -> {
                                        val newB = (baseBrightness + delta).coerceIn(0.05f, 1f)
                                        (context as? Activity)?.window?.let { w ->
                                            val lp = w.attributes
                                            lp.screenBrightness = newB
                                            w.attributes = lp
                                        }
                                        adjustType = AdjustType.BRIGHTNESS
                                        adjustPercent = (newB * 100).roundToInt()
                                    }
                                    gestureW > 0 && downX > gestureW * 3f / 4f -> {
                                        val newV = (baseVolume + delta * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, newV, 0)
                                        adjustType = AdjustType.VOLUME
                                        adjustPercent = if (maxVolume > 0) (newV * 100 / maxVolume) else 0
                                    }
                                    // 中间区域纵向滑动：忽略（中间留给横向 seek）
                                }
                            }
                        }
                    }

                    // 抬起（fongmi onTouchEvent ACTION_UP）
                    if (isLong) {
                        // fongmi onSpeedEnd：恢复用户设定倍速
                        Players.setSpeed(playbackSpeed)
                        speedUpHint = false
                    } else if (axis == 1 && seekTarget != null) {
                        // fongmi onSeekEnd：真正 seek 到预览位置
                        Players.seekTo(seekTarget)
                        seekPreview = null
                    } else if (axis == 2) {
                        // 亮度/音量滑动结束：隐藏反馈浮层
                        adjustType = null
                    } else if (axis == 0 && !gestureBlocked && !sideSheetOpen) {
                        // 未移动未长按（且未点在控件上）：单击/双击判定（fongmi GestureDetector）
                        val second = withTimeoutOrNull(DOUBLE_TAP_TIMEOUT_MS) {
                            awaitFirstDown(requireUnconsumed = false)
                        }
                        if (second != null) {
                            // 双击：等待第二次抬起后切换播放/暂停
                            while (true) {
                                val e2 = awaitPointerEvent()
                                if (e2.changes.all { !it.pressed }) break
                            }
                            onTogglePlay()
                        } else if (locked) {
                            // fongmi onSingleTap 同款：单击切换控制层显隐。
                            // 锁定态下控制层只有解锁按钮，这里取反实现「再点一次收起」
                            unlockHint = !unlockHint
                        } else {
                            onToggleControls()
                        }
                    }
                    seekPreview = null
                }
            },
    ) {
        // 视频信息面板（顶栏 info 按钮展开）：放在控制层之外，控制层 3 秒自动隐藏后仍保留；
        // 打开期间每 500ms 重取一次快照（缓冲/码率等字段会变）
        if (showVideoInfo) {
            var videoInfo by remember { mutableStateOf(Players.videoInfo()) }
            LaunchedEffect(Unit) {
                while (true) {
                    videoInfo = Players.videoInfo()
                    delay(500)
                }
            }
            // start 侧有挖孔时 inset 本身已足够让位，不再叠 16dp；top 的 56dp 是给顶栏留位，始终保留
            val cutoutStart = WindowInsets.displayCutout
                .asPaddingValues(LocalDensity.current)
                .calculateStartPadding(LocalLayoutDirection.current)
            VideoInfoPanel(
                info = videoInfo,
                renderSurface = infoRenderSurface == SettingsRepository.RENDER_SURFACE ||
                    infoPlayerState.forceSurface,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Start + WindowInsetsSides.Top),
                    )
                    .padding(
                        start = if (cutoutStart > 0.dp) 0.dp else 16.dp,
                        top = 56.dp,
                    ),
            )
        }

        // 中段跳过（站源下发 middle 片段）：与控制层解耦，控件自动隐藏后仍常驻
        MiddleSkipChip(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 88.dp),
        )

        // fongmi 手势反馈浮层：顶部居中显示快进/快退目标时间（无胶囊底，纯文字+图标）
        // 拖动底部进度条：顶部居中实时显示「跳转至 MM:SS」，跟随手指位置更新（无胶囊底）
        // 内部订阅独立进度流：拖动期间的进度刷新只重组本浮层
        if (seekPreview != null || sliderSeekFraction != null) {
            SeekFeedbackOverlay(seekPreview = seekPreview, sliderFraction = sliderSeekFraction)
        }
        // 亮度/音量滑动反馈浮层：顶部居中（与 2 倍速提示同位置），图标 + 细进度条
        adjustType?.let { type ->
            GestureAdjustOverlay(
                type = type,
                percent = adjustPercent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp),
            )
        }
        if (speedUpHint) {
            // 与亮度/音量浮层同尺寸胶囊：36dp 高，文字垂直居中
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(Color(0x4D000000))
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = "2.0倍速快进中",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                    color = Color.White,
                )
            }
        }

        // 全屏控制层显隐加淡入淡出（200ms，对齐 miuix）
        // 侧栏（选集/字幕设置）打开期间整层控制栏一起隐去，画面上只留侧栏和背景渐变
        AnimatedVisibility(
            visible = controlsVisible && !locked && !sideSheetOpen,
            enter = fadeIn(tween(CONTROL_FADE_DURATION_MS)),
            exit = fadeOut(tween(CONTROL_FADE_DURATION_MS)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 顶栏（fongmi: 56dp 行高 + 左右 4dp padding，返回 48dp / 标题 16sp 占中间 / 右侧投屏 48dp）
                // 无黑色渐变遮罩：纯白图标直接叠在画面上
                // 全屏不加 statusBarsPadding：上滑回多任务时系统会短暂亮出状态栏，
                // 实时 inset 会让顶栏跟着下移（fongmi 控制层锚定屏幕顶缘，不响应 inset）
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
                ) {
                    PlainTopBtn(COUIIcons.ChevronBackward, "返回", iconSize = 32.dp) { onExitFullscreen() }
                    // 标题 = 仅当前集标题（剔除网盘类选集的 [2.8GB] 等体积前缀），不再拼片名；
                    // 集标题为空（部分站源无集名）时留空，不回退剧名
                    val epTitle = cleanEpisodeTitle(lineEpisodes.getOrNull(episodeIndex)?.title.orEmpty())
                    Text(
                        text = epTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    )
                    // 投屏按钮（fongmi view_control_vod 顶栏右侧：cast 在 info 左边），与返回键一样常驻
                    onCast?.let { cast ->
                        PlainTopBtn(AppIcons.Cast, "投屏") {
                            cast()
                            onControlInteract()
                        }
                    }
                    // 视频信息按钮（圆圈 i，仿当贝播放页右上角）：点击展开/收起下方编码参数面板
                    PlainTopBtn(AppIcons.Info, "视频信息") {
                        showVideoInfo = !showVideoInfo
                        onControlInteract()
                    }
                }

                // 中部（fongmi: 40/48dp shape_control 按钮，play 与两侧各 40dp 间距）
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(40.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    MiniLargeBtn(AppIcons.SkipPrev, "上集", onClick = { onPrev() })
                    MiniLargeBtn(
                        if (playerState.playing) AppIcons.Pause else AppIcons.Play,
                        if (playerState.playing) "暂停" else "播放",
                        onClick = { onTogglePlay() },
                        isPrimary = true,
                    )
                    MiniLargeBtn(AppIcons.SkipNext, "下集", onClick = { onNext() })
                }

                // 底部（fongmi: 容器 paddingBottom 8dp，seek 左右 16dp，动作栏左右 8dp）
                // 进度条行 + 功能动作栏背后不加阴影/底色（用户要求：全屏底栏完全透明）
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    // 进度条行（时间 + 进度条 + 时长）：行整体下移 —— 去掉行底部内边距，
                    // 使「进度条行 ↔ 功能栏」的间距 ≈「功能栏 ↔ 屏幕底部」的距离
                    // （功能栏到屏幕底 = 容器 8dp 底部内边距 + 按钮自身 8dp 内边距）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 0.dp)
                            // 屏蔽本行点击穿透：消费 down 即可让播放手势层 gestureBlocked 置位；
                            // 不能再消费后续 move，否则会和进度条拖动抢事件导致偶发拖不动
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false).consume()
                                }
                            },
                    ) {
                        PlayerProgressRow(onDragFractionChange = {
                            sliderSeekFraction = it
                            onSeekDragChange(it != null)
                        })
                    }
                    // 动作栏（fongmi: 左组功能 + 右侧字幕/音轨/片头/片尾，白色 14sp 文字）
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    // 窄屏（竖屏全屏，含平板竖置 668dp；手机横屏约 872dp、平板横屏 1069dp 不受影响）
                    // 一行放不下全部按钮，照抄 OK猫 player_vod_control_view.xml 的做法：
                    // 整条动作栏包进 HorizontalScrollView，可左右滑动；
                    // 宽屏保持原样「左组 + 弹性间距 + 右组贴右」
                    val barScrollable = maxWidth < 700.dp
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .then(
                                if (barScrollable) {
                                    // 可横滑分支不能挂「消费全部指针事件」的 pointerInput：
                                    // 那会把拖动全部吃掉，横滑失效（用户反馈的「底栏无法左右滑动」）
                                    Modifier.horizontalScroll(rememberScrollState())
                                } else {
                                    // 宽屏分支沿用原逻辑：消费栏内空白区手势，避免点击穿透误触显隐/暂停
                                    Modifier.pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            while (true) {
                                                val e = awaitPointerEvent()
                                                e.changes.forEach { it.consume() }
                                                if (e.changes.all { !it.pressed }) break
                                            }
                                        }
                                    }
                                },
                            ),
                    ) {
                        // 左组：内核（EXO/MPV/其他弹窗，fongmi PlayerEngineDialog）/ 重播 / 倍速 / 缩放（点击循环切换）
                        // 缓冲时间归到「设置 → 播放设置」的滑条（fongmi 播放页同样没有缓冲入口）
                        // 点击动作栏按钮重置 5 秒自动隐藏计时（fongmi setR1Callback 同款），不立即消失
                        ActionBtn(playerState.kernel.label) { showEngine = true; onControlInteract() }
                        // 解码方式：EXO 自动/硬解/软解；MPV 软解=纯软解，自动与硬解都走 hwdec
                        ActionBtn(playerState.decode.label) { showDecode = true; onControlInteract() }
                        ActionBtn("重播") { Players.seekTo(0); onControlInteract() }
                        // 倍速：按钮直接显示当前倍速值（与内核/缩放按钮同款「显示当前态」）；
                        // 当前倍速非 1 倍时，长按一键重置为 1 倍（已是 1 倍则长按无效，不干扰点击弹窗）
                        ActionBtn(
                            formatSpeed(playerState.speed),
                            onLongClick = if (playerState.speed != 1f) {
                                { onSpeedChange(1f); onControlInteract() }
                            } else {
                                null
                            },
                        ) { showSpeed = true; onControlInteract() }
                        // 画面缩放：竖屏的裁剪/填充几何由 contentSizeFor 自己算，
                        // 换档位只改画面矩形，media3 恒 FIT，不会再把内层撑大溢出小窗
                        ActionBtn(playerState.scaleMode.label) {
                            if (com.ican.tvplay.BuildConfig.DEBUG) {
                                android.util.Log.i(
                                    "PipTrace",
                                    "scaleTap mode=${playerState.scaleMode}",
                                )
                            }
                            val modes = Players.ScaleMode.entries
                            onScaleChange(modes[(playerState.scaleMode.ordinal + 1) % modes.size])
                            onControlInteract()
                        }
                        // 连播开关：开 = 一集播完自动进下一集；关 = 停在最后一帧
                        ActionBtn(if (autoNext) "连播·开" else "连播·关", active = autoNext) {
                            onAutoNextChange(!autoNext)
                            onControlInteract()
                        }
                        // 弹性占位只在宽屏分支有效：横滑分支里 weight 需要一个有界父宽，
                        // 而滚动容器宽度无限，占位会退化成 0 甚至崩溃，所以窄屏直接不留
                        if (!barScrollable) Spacer(modifier = Modifier.weight(1f))
                        // 右组：字幕 / 音轨 / 片头 / 片尾（点击标记当前位置，长按清除）
                        ActionBtn("字幕") { showText = true; onControlInteract() }
                        ActionBtn("音轨") { showAudio = true; onControlInteract() }
                        ActionBtn(
                            if (openingMs > 0) formatMs(openingMs) else "片头",
                            onLongClick = onClearOpening,
                            onClick = { onMarkOpening(); onControlInteract() },
                        )
                        ActionBtn(
                            if (endingMs > 0) formatMs(endingMs) else "片尾",
                            onLongClick = onClearEnding,
                            onClick = { onMarkEnding(); onControlInteract() },
                        )
                        // 最右侧：选集（fongmi control.action.episodes：剧集数 ≥2 才显示，
                        // 点击弹出右侧选集列表 EpisodeListDialog）
                        if (lineEpisodes.size >= 2) {
                            ActionBtn("选集") { onHideControls(); showEpisodes = true; onControlInteract() }
                        }
                    }
                    } // BoxWithConstraints（动作栏横滑容器）结束
                }
            }
        }

        // 右侧居中（fongmi: view_control_right 48dp 纯图标无背景 + marginEnd 4dp）
        // 未锁态属于控制层的一部分，跟随控制层淡入淡出；锁定态由 unlockHint 单独控制。
        // 两态合并在同一个容器里：解锁时 visible 由 unlockHint 切到 controlsVisible，前后都为 true，
        // 因此不触发进出场动画，只是把锁形图标直接换成开启锁形，不会跟控制栏一起 200ms 渐显。
        AnimatedVisibility(
            visible = if (locked) unlockHint else (controlsVisible && !sideSheetOpen),
            enter = fadeIn(tween(CONTROL_FADE_DURATION_MS)),
            exit = fadeOut(tween(CONTROL_FADE_DURATION_MS)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            // 挖孔落在右侧时 inset 本身就承担了视觉间距，此时不再叠原来的 4dp；
            // 没有挖孔时才用 fongmi 的 4dp 边距
            val cutoutEnd = WindowInsets.displayCutout
                .asPaddingValues(LocalDensity.current)
                .calculateEndPadding(LocalLayoutDirection.current)
            Box(
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.End),
                    )
                    .padding(end = if (cutoutEnd > 0.dp) 0.dp else 4.dp)
                    .size(48.dp)
                    .tvCardEffect(
                        onClick = { if (locked) onUnlock() else onLockToggle() },
                        shape = CircleShape,
                        focusedScale = 1.10f,
                        glow = false,
                        pressEffect = false,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (locked) AppIcons.Lock else AppIcons.LockOpen,
                    if (locked) "解锁" else "锁屏",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // 缓冲转圈（fongmi 全屏 view_progress 同款：中心固定位置，不随网速文字位移）
        if (playerState.buffering || playerState.switching) {
            ArcStretchSpinner(
                modifier = Modifier.align(Alignment.Center),
                size = 36.dp,
                strokeWidth = 3.dp,
                color = Color.White,
            )
            // fongmi view_progress 同款：网速文字居中偏下 40dp（12sp 白色），缓冲期间每秒刷新
            var fsSpeedText by remember { mutableStateOf("") }
            LaunchedEffect(Unit) {
                com.ican.tvplay.player.core.Traffic.reset()
                while (true) {
                    fsSpeedText = com.ican.tvplay.player.core.Traffic.setSpeed()
                    kotlinx.coroutines.delay(1000)
                }
            }
            if (fsSpeedText.isNotEmpty()) {
                Text(
                    text = fsSpeedText,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = 40.dp),
                )
            }
        }

        // 动作栏对话框（与竖屏同款）
        // 播放内核（fongmi PlayerEngineDialog：EXO / MPV / 其他=系统选择器外部播放器）
        // 全屏浮层固定深色：容器/未选中行取深色档现成色值（不跟随 App 浅/深主题），
        // 选中强调色仍接入当前主题色。根宿主弹窗不继承调用处局部色板，故色值在弹窗组件内按 forceDark 显式指定。
        val engineOptions = Players.Kernel.entries.map { it.label } + "其他"
        OptionDialog(showEngine, "播放内核", engineOptions, playerState.kernel.label, { it }, { label ->
            when (label) {
                "其他" -> {
                    // 仿 fongmi PlaybackIntent.choose：系统选择器外部播放器打开（url + headers + 进度）
                    val info = Players.externalPlayInfo()
                    if (info != null) {
                        runCatching {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                setDataAndType(android.net.Uri.parse(info.url), "video/*")
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                putExtra("title", info.title)
                                putExtra("position", info.positionMs.toInt())
                                putExtra("return_result", true)
                                if (info.headers.isNotEmpty()) {
                                    putExtra("headers", info.headers.flatMap { (k, v) -> listOf(k, v) }.toTypedArray())
                                }
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, null))
                        }
                    }
                }
                else -> Players.Kernel.entries.firstOrNull { it.label == label }?.let(onEngineChange)
            }
            showEngine = false
            },
            // ISO 光盘镜像只有 MPV 能解：EXO 置灰且不可点，避免切过去必然进错误页
            enabled = { label -> !(playerState.isoSource && label == Players.Kernel.EXO.label) },
            forceDark = true,
        ) { showEngine = false }
        OptionDialog(showSpeed, "倍速", listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.25f, 2.5f, 3.0f), playerState.speed, { formatSpeed(it) }, { onSpeedChange(it); showSpeed = false }, forceDark = true) { showSpeed = false }
        OptionDialog(showDecode, "解码方式", Players.Decode.entries, playerState.decode, { it.label }, { onDecodeChange(it); showDecode = false }, forceDark = true) { showDecode = false }
        if (showEpisodes) {
            EpisodeSideSheet(
                episodes = lineEpisodes,
                currentIndex = episodeIndex,
                onSelect = { idx ->
                    // 切集由 sheet 收回动画结束后通过 onDismiss 统一关闭
                    onEpisodeSelect(idx)
                },
                onDismiss = { showEpisodes = false },
            )
        }
        OptionDialog(showAudio, "音轨", playerState.audioTracks, playerState.audioTracks.firstOrNull { it.selected }, { it.name }, { Players.selectTrack(it, androidx.media3.common.C.TRACK_TYPE_AUDIO); showAudio = false }, forceDark = true) { showAudio = false }
        SubtitleDialog(
            show = showText,
            tracks = playerState.textTracks,
            textDisabled = playerState.textDisabled,
            onSelect = { Players.selectTrack(it, androidx.media3.common.C.TRACK_TYPE_TEXT); showText = false },
            onAddSubtitle = { showText = false; onAddSubtitle() },
            onSettings = { showText = false; onOpenSubtitleSettings() },
            onDismiss = { showText = false },
            forceDark = true,
        )

        // ===== 临时调试：上下禁区范围参考线（仅 debug 包，确认高度后把 SHOW_GESTURE_BAND_GUIDE 改 false）=====
        // 顶部红带 = 上禁区（含返回/投屏控制栏），底部红带 = 下禁区（含进度条/动作栏），
        // 中间无底色 = 手势可用区；两条红线就是禁区边界，控制层收起后照样显示
        if (com.ican.tvplay.BuildConfig.DEBUG && SHOW_GESTURE_BAND_GUIDE && gestureH > 0) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 上禁区底色
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(GESTURE_TOP_EXCLUDE_FRACTION)
                        .background(Color(0x33FF1744)),
                )
                // 下禁区底色
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(GESTURE_BOTTOM_EXCLUDE_FRACTION)
                        .background(Color(0x33FF1744)),
                )
                // 上分界线
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .offset {
                            IntOffset(0, (gestureH * GESTURE_TOP_EXCLUDE_FRACTION).roundToInt())
                        }
                        .background(Color(0xFFFF1744)),
                )
                // 下分界线
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .offset {
                            IntOffset(
                                0,
                                (gestureH * (1f - GESTURE_BOTTOM_EXCLUDE_FRACTION)).roundToInt(),
                            )
                        }
                        .background(Color(0xFFFF1744)),
                )
                // 文字标注（比例 + 当前实际像素高度，方便直接换算成 dp）
                val density = LocalDensity.current
                val topPx = (gestureH * GESTURE_TOP_EXCLUDE_FRACTION).roundToInt()
                val bottomPx = (gestureH * (1f - GESTURE_BOTTOM_EXCLUDE_FRACTION)).roundToInt()
                val topDp = with(density) { topPx.toDp() }
                val bottomDp = with(density) { (gestureH - bottomPx).toDp() }
                Text(
                    text = "上禁区 ${(GESTURE_TOP_EXCLUDE_FRACTION * 100).toInt()}%  ${topDp.value.toInt()}dp",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color(0xFFFF8A80),
                    modifier = Modifier.offset { IntOffset(8, topPx + 4) },
                )
                Text(
                    text = "下禁区 ${(GESTURE_BOTTOM_EXCLUDE_FRACTION * 100).toInt()}%  ${bottomDp.value.toInt()}dp",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color(0xFFFF8A80),
                    modifier = Modifier.offset { IntOffset(8, bottomPx - 18) },
                )
            }
        }
    }
}

/** 全屏手势调节类型：左 1/4 亮度、右 1/4 音量（fongmi PlayerGestureView 同款） */
private enum class AdjustType { BRIGHTNESS, VOLUME }

/** 全屏顶部预留高度（屏幕高比例）：顶部区域纵向滑动让位给系统下拉状态栏，避免下滑呼出状态栏时误触亮度/音量 */
private const val GESTURE_TOP_EXCLUDE_FRACTION = 0.15f

/** 全屏底部预留高度（屏幕高比例）：底部是进度条/动作栏所在，横滑 seek 在这里容易和控件抢手势，一并屏蔽 */
private const val GESTURE_BOTTOM_EXCLUDE_FRACTION = 0.15f

/** 临时调试开关：debug 包在全屏画出上下禁区分界线与底色，方便现场确认高度，确认完改回 false */
private const val SHOW_GESTURE_BAND_GUIDE = false

/** 读取 Activity 窗口当前亮度（0.0~1.0）：窗口 screenBrightness 为 -1（跟随系统）时换算系统亮度值 */
private fun currentWindowBrightness(activity: Activity?): Float {
    val window = activity?.window ?: return 0.5f
    val attrs = window.attributes
    if (attrs.screenBrightness >= 0f) return attrs.screenBrightness
    val sys = runCatching {
        Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    }.getOrDefault(128)
    return (sys / 255f).coerceIn(0f, 1f)
}

/**
 * 亮度/音量滑动反馈浮层：顶部居中（与 2 倍速提示同位置），只保留系统图标 + 细进度条
 * 尺寸对齐灵动岛比例：胶囊高 36dp（图标 20dp + 上下各 8dp），
 * 左 8dp 让图标圆心与左端帽圆心同心，条距图标 8dp（条左端与端帽圆相切），
 * 右 16dp 让条端小圆（r=2dp）与右端帽圆（r=18dp）圆心同心
 */
@Composable
private fun GestureAdjustOverlay(type: AdjustType, percent: Int, modifier: Modifier = Modifier) {
    val label = if (type == AdjustType.BRIGHTNESS) "亮度" else "音量"
    val icon = if (type == AdjustType.BRIGHTNESS) AppIcons.MiuBrightness else AppIcons.MiuVolume
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0x4D000000))
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        // 图标用澎湃OS 原始配色（橙色太阳 / 蓝色喇叭），不跟随 tint
        Icon(icon, label, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        // 细进度条（100dp × 4dp，全圆角）：白底半透明轨道 + 白色前景
        Box(
            modifier = Modifier
                .width(100.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color(0x40FFFFFF)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(percent.coerceIn(0, 100) / 100f)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White),
            )
        }
    }
}

// ========== 通用 UI 组件 ==========

/** 全屏动作栏纯文字按钮（fongmi style/Control：14sp 白色文字 + 8dp padding 无背景），按压用我们自己的变浅灰特效 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ActionBtn(
    text: String,
    onLongClick: (() -> Unit)? = null, active: Boolean = true, onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
        color = if (active) Color.White else Color.White.copy(alpha = 0.45f),
        maxLines = 1,
        modifier = Modifier
            .tvCardEffect(
                onClick = onClick,
                onLongClick = onLongClick,
                shape = RoundedCornerShape(percent = 50),
                focusedScale = 1.05f,
                glow = false,
                pressEffect = false,
            )
            .padding(8.dp),
    )
}

@Composable
private fun EpisodeChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enforceMinHeight: Boolean = true,
    fill: Color? = null,
    selectedTextColor: Color? = null,
    // 未选中文字色：侧栏深色场景下需要比 onSecondaryVariant 更收敛，允许调用方覆盖
    unselectedTextColor: Color? = null,
    // 字号覆盖：侧栏里 chip 与列表项统一 14sp（默认 labelMedium 只有 12sp，全屏里偏小）
    fontSize: TextUnit? = null,
    // 行数：选集网格单列时给 2 行，长文件名不裁后半段；其他场景保持单行
    maxLines: Int = 1,
    // 文本对齐：选集网格里长标题折行时居中（默认 Start 会让折行文字贴左边）；其他场景保持左对齐
    textAlign: TextAlign = TextAlign.Start,
) {
    val shape = couiCardShape()
    val darkMode = LocalDarkTheme.current
    val selectedFill = MiuixTheme.colorScheme.primary
    val selectedText = MiuixTheme.colorScheme.onPrimary
    val unselectedFill = if (darkMode) Color(0x1AFFFFFF) else Color(0x14000000)
    val unselectedText = if (darkMode) Color(0xE6FFFFFF) else Color(0xE6000000)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            // 展开网格弹窗兜底到 episodeChipHeight（与分页换算一致）；单行横滑选集栏不约束高度
            .defaultMinSize(
                minWidth = 40.dp,
                minHeight = if (enforceMinHeight) Spacing.episodeChipHeight else 0.dp,
            )
            // 选集列表自带选中态：整列表（含未选中项）统一不要按压/点击蒙层，选中色即反馈
            .tvCardEffect(onClick = onClick, shape = shape, focusedScale = 1.05f, glow = false, pressEffect = false, clipContent = false)
            // COUI Chip：选中 primary 实底；未选中 container8（浅 8% 黑 / 深 10% 白）
            .couiCardSurface(
                fill ?: if (selected) selectedFill else unselectedFill,
            )
            .padding(12.dp),
    ) {
        Text(
            text = title,
            style = if (fontSize != null) {
                MaterialTheme.typography.labelMedium.copy(fontSize = fontSize)
            } else {
                MaterialTheme.typography.labelMedium
            },
            color = if (selected) (selectedTextColor ?: selectedText)
            else (unselectedTextColor ?: unselectedText),
            fontWeight = if (selected) FontWeight.SemiBold else null,
            maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            // 居中时必须让文本区吃满 chip 宽度，否则折行后的文字块只有最宽一行的宽度
            textAlign = textAlign,
            modifier = if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier,
        )
    }
}

/**
 * 全屏侧边面板的渐变背景层：整屏「右实左淡」横向暗场。
 * 右侧与面板等宽的一段保持 94% 等浓度（内容始终压在稳定底色上），
 * 面板左缘外一直到屏幕最左缘都在平滑褪淡。
 * 与面板同起同收：跟面板共用同一个 offset 位移，同时 260ms 淡入淡出
 * （淡出带横跨到屏幕最左，单靠位移不可能整块移出屏幕，所以必须配合透明度收尾）。
 */
@Composable
private fun SideSheetGradientLayer(
    visible: Boolean,
    contentFraction: Float,
    featherFraction: Float,
    modifier: Modifier = Modifier,
) {
    val layerAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "sideSheetGradient",
    )
    // 完全隐藏且不处于显示态时直接不组合，避免透明层常驻占位
    if (layerAlpha == 0f && !visible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(layerAlpha)
            .background(sideSheetScrimBrush(contentFraction, featherFraction = featherFraction)),
    )
}

/** 全屏侧边面板的触摸屏蔽层：不绘制任何颜色，只负责点空白收起与挡住底层视频控件 */
@Composable
private fun SideSheetTouchShield(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
    )
}

/** 全屏选集侧边弹窗（fongmi EpisodeListDialog 同款：右侧滑出面板，宽度=max(200dp,最长集名14sp文本宽)且≤屏宽1/2，
 * 垂直列表、居中 14sp 文本、无面板底色与圆角（左缘为直边，靠整屏渐变暗场托底）、选中集高亮，打开自动滚动到当前集，点击切集并关闭）。
 * 收回动画与呼出对称：先从右往左滑入，收回时原路从左往右滑出，动画结束再通知父级移除。 */
@Composable
private fun EpisodeSideSheet(
    episodes: List<Episode>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val settings = appContainer().settingsRepository
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val configuration = LocalConfiguration.current
    // fongmi getWidth()：minWidth=200dp，逐项取最长文本宽；上限取「面板能占到的最大宽」
    // （屏宽减去左右内容边距），不再限死屏宽一半，长集名也不会被面板宽度卡断。
    // 文本宽需另加按钮水平内边距 24dp（左右各 12dp）+ 面板水平边距 32dp（dialogContentMargin 左右各 16dp）。
    // 关键：列表项改用 BasicText 并直接吃这里的 measureStyles，测量与渲染是同一个 TextStyle
    // 对象（tv-material3 的 Text 有自己的一套默认排版，和 material3.LocalTextStyle 不同源，
    // 各量各的会差出几个字符，表现就是标题末尾被省略号吃掉）。
    val baseStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 14.sp))
    val measureStyles = remember(baseStyle) {
        listOf(baseStyle, baseStyle.copy(fontWeight = FontWeight.SemiBold))
    }
    // 面板上限与渐变比例都按「窗口内容区宽」算，不用整屏 Configuration：
    // 横屏带挖孔 / 分屏 / 自由窗口下，内容区比 screenWidthDp 窄，按后者算面板会顶到 cutout
    val windowWidth = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width
    val panelWidth = remember(episodes, windowWidth, measureStyles) {
        val minPx = with(density) { 200.dp.toPx() }
        val maxPx = with(density) {
            (windowWidth - Spacing.dialogContentMargin * 2).toPx()
        }
        val paddingPx = with(density) { (24.dp + Spacing.dialogContentMargin * 2 + 8.dp).toPx() }
        var w = minPx
        episodes.forEach { ep ->
            val textWidth = measureStyles.maxOf { style ->
                textMeasurer.measure(ep.title, style).size.width
            }
            w = maxOf(w, textWidth + paddingPx)
        }
        with(density) { minOf(w, maxPx).toDp() }
    }
    // 背景渐变里「等浓度区」宽度 = 面板宽度占窗口内容区宽的比例：面板按最长集名动态算宽，等浓度区跟着变
    val contentFraction = remember(panelWidth, windowWidth) {
        (panelWidth.value / windowWidth.value).coerceIn(0f, 1f)
    }
    // 淡出带一直拉到屏幕最左缘：变淡起点仍在面板左缘（= 列表按钮左缘再往左 16dp）
    val featherFraction = remember(contentFraction) { (1f - contentFraction).coerceIn(0f, 1f) }
    // 用组件内全屏覆盖层而非 Popup/Dialog：
    // - Dialog 会新建窗口并自动唤出状态栏/导航栏，破坏全屏沉浸；
    // - Popup 子窗口的 layoutInDisplayCutoutMode 固定为 DEFAULT，横屏全屏时会避开左侧
    //   挖孔/刘海区，与 Activity 窗口错位；覆盖层跟随 Activity 窗口绘制，与视频区像素级对齐
    // 呼出：首帧就停在距终点 SIDE_SHEET_ENTER_OFFSET 的位置并同步淡入（200ms，与控制栏淡出同起同落），
    // 不再从屏外整段滑入——那样前 100ms 面板还没进画面，看起来是“控制栏先消失、弹窗后出现”
    // 收回：仍从左往右滑出到屏外，动画结束再调用 onDismiss 移除覆盖层
    var sheetShown by remember { mutableStateOf(false) }
    var sheetClosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { sheetShown = true }
    val sheetSlideX by animateDpAsState(
        targetValue = when {
            sheetClosing -> panelWidth + 20.dp
            sheetShown -> 0.dp
            else -> SIDE_SHEET_ENTER_OFFSET
        },
        animationSpec = tween(
            if (sheetClosing) SIDE_SHEET_EXIT_MS else SIDE_SHEET_ENTER_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "episodeSheetSlide",
    )
    val sheetAlpha by animateFloatAsState(
        targetValue = if (sheetShown) 1f else 0f,
        animationSpec = tween(
            if (sheetClosing) SIDE_SHEET_EXIT_MS else SIDE_SHEET_ENTER_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "episodeSheetAlpha",
    )
    // 面板外不再压暗：空白区只放透明触摸拦截层（DismissTouchLayer），点击即收起
    // 收回：播放滑出动画后再通知父级
    val dismissWithAnim: () -> Unit = {
        scope.launch {
            sheetShown = false
            sheetClosing = true
            kotlinx.coroutines.delay(SIDE_SHEET_EXIT_MS.toLong())
            onDismiss()
        }
    }
    // 返回键先收起弹窗（原为 Popup 的 dismissOnBackPress）
    BackHandler(onBack = dismissWithAnim)
    Box(modifier = Modifier.fillMaxSize().alpha(sheetAlpha)) {
            // 触摸屏蔽层（无颜色）：点面板外收起面板，挡住底层视频控件
            SideSheetTouchShield(enabled = sheetShown, onClick = dismissWithAnim)
            // 渐变背景与面板同进同退：同一个 offset，一起滑入/滑出
            SideSheetGradientLayer(
                visible = sheetShown,
                contentFraction = contentFraction,
                featherFraction = featherFraction,
                modifier = Modifier.offset { IntOffset(sheetSlideX.roundToPx(), 0) },
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset(sheetSlideX.roundToPx(), 0) }
                    .fillMaxHeight()
                    .width(panelWidth)
                    // 面板本体消费点击，避免点面板空白处误触发外层收起
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    // 左右边距 = 全局弹窗内容边距；顶部不再用固定内边距，
                    // 顶部留白改由列表 contentPadding 承担，内容可一路滑到面板最顶缘
                    .padding(horizontal = Spacing.dialogContentMargin),
            ) {
                // 面板不再单独铺色：文字直接压在整屏「右浓左淡」渐变暗场上（面板区域仍 ≥90% 黑），
                // 内部强制深色档色板以保证滑杆/文字对比；强调色跟随用户选的主题色，
                // 与同页「倍速/音轨/字幕」等弹窗（playerDarkMiuixColors(themeColor)）保持同色
                val sheetThemeColor by settings.themeColor.collectAsStateWithLifecycle()
                MiuixTheme(colors = playerDarkMiuixColors(sheetThemeColor)) {
                // 弹出前就定位到当前集（首帧就位，无滚动动画）：
                // initialFirstVisibleItemIndex 让当前集作为第一个可见 item 出现在顶部。
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = currentIndex.coerceIn(0, episodes.lastIndex),
                )
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
                    // 顶部留白随内容滚动：列表可滑到面板最顶缘，静止时首项距顶 = dialogContentMargin（与左右/底部一致）
                    // 底边距同样随内容滚动，末项距底 = 全局弹窗内容边距
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        top = Spacing.dialogContentMargin,
                        bottom = Spacing.dialogContentMargin,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(episodes, key = { _, ep -> ep.index }, contentType = { _, _ -> "episode" }) { idx, ep ->
                        val selected = idx == currentIndex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                // 行高对齐选集 chip（episodeChipHeight 48dp），与底部弹窗条目同一密度
                                .heightIn(min = Spacing.episodeChipHeight)
                                // 选中/未选中统一浅灰胶囊底（白 10%），仅文字区分选中态
                                .couiCardSurface(Color.White.copy(alpha = SideSheetFillAlpha))
                                // 选集列表自带选中态：去掉按压/点击涟漪，选中色即反馈
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSelect(idx); dismissWithAnim() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            // 用 BasicText + 显式 style：与 panelWidth 的测量共用同一个 TextStyle，
                            // 避免主题默认排版与测量样式不一致导致标题被省略号截断
                            BasicText(
                                text = ep.title,
                                style = measureStyles[if (selected) 1 else 0].copy(
                                    // 选中 primary 文字；未选中 onSurfaceVariantSummary
                                    color = if (selected) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                ),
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

/** 播放器底部动作栏文字按钮（fongmi: style/Control，白色小字横向滚动） */
@Composable
private fun ControlChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        maxLines = 1,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/** 顶栏纯图标按钮（fongmi 同款）：48dp 无圆形底色，仅白色图标，保留点击热区与焦点缩放 */
@Composable
private fun PlainTopBtn(
    icon: ImageVector,
    desc: String,
    // 图标绘制尺寸：默认 24dp；返回用 COUI 细线 ChevronBackward 时单独放大以匹配同行视觉大小
    iconSize: Dp = 24.dp,
    // 按压反馈：tvCardEffect 的 COUI 动态缩放；默认关闭，投屏等按钮保持现状无反馈
    pressEffect: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .tvCardEffect(
                onClick = onClick,
                shape = CircleShape,
                focusedScale = 1.10f,
                glow = false,
                pressEffect = pressEffect,
            ),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = Color.White, modifier = Modifier.size(iconSize)) }
}

/** 预览小窗中部控制按钮（fongmi: shape_control 40/48dp 圆形 + 30% 黑底 + 32dp 白图标），按压用 tvCardEffect 变浅灰 */
@Composable
private fun MiniLargeBtn(icon: ImageVector, desc: String, onClick: () -> Unit, isPrimary: Boolean = false) {
    val size = if (isPrimary) 48.dp else 40.dp
    // fongmi: exo_icon_play/pause 固有尺寸 32dp（scaleType=center 不做缩放），主按钮照搬该尺寸
    val iconSize = if (isPrimary) 32.dp else 24.dp
    Box(
        modifier = Modifier
            .size(size)
            .tvCardEffect(onClick = onClick, shape = CircleShape, focusedScale = 1.10f, glow = false, pressEffect = false)
            .background(Color(0x4D000000), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

/** 预览小窗底栏小按钮（播放暂停 / 展开全屏）：40dp 热区 + 24dp 白图标，
 *  图标中心与顶栏返回/投屏左右对齐；按压时显示 40dp 圆形半透明深色底 */
@Composable
private fun MiniSmallBtn(icon: ImageVector, desc: String, onClick: () -> Unit, iconSize: Dp = 24.dp) {
    PlayerOverlayIconButton(
        icon = icon,
        desc = desc,
        onClick = onClick,
        boxSize = 40.dp,
        iconSize = iconSize,
        pressCircleSize = 40.dp,
    )
}

/** 播放页叠在视频上的纯图标按钮：用 COUI IconButton 原生按压蒙层（COUIIndication），无普通态底色 */
@Composable
private fun PlayerOverlayIconButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boxSize: Dp,
    iconSize: Dp,
    pressCircleSize: Dp,
) {
    CouiSettingsTheme {
        Box(
            modifier = modifier.size(boxSize),
            contentAlignment = Alignment.Center,
        ) {
            CouiIconButton(
                onClick = onClick,
                modifier = Modifier.size(pressCircleSize),
                material = false,
                backgroundColor = Color.Unspecified,
                cornerRadius = pressCircleSize / 2,
                minWidth = pressCircleSize,
                minHeight = pressCircleSize,
            ) {
                Icon(icon, desc, tint = Color.White, modifier = Modifier.size(iconSize))
            }
        }
    }
}

// ========== 对话框 ==========
// 播放页底部功能弹窗（倍速/缓冲/音轨/播放内核/画面缩放/字幕/添加字幕）统一走
// miuix OverlayDialog，与设置页「站源设置」同款实现：底部呼出、滑入滑出与遮罩
// 均由库处理，不再自建 Dialog 窗口（避免平台窗口淡入淡出与遮罩动画不一致）。


@Composable
private fun <T> OptionDialog(
    show: Boolean, title: String, options: List<T>, current: T?, label: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: (T) -> Boolean = { true },
    // true = 全屏呼出的功能弹窗：固定 COUI 深色档（不跟随主题），选中强调色仍取主题色；
    // false = 竖屏详情页弹窗，跟随全局浅/深主题
    forceDark: Boolean = false,
    onDismiss: () -> Unit = {},
) {
    val maxDialogHeight = with(LocalConfiguration.current) { (screenHeightDp * 0.65f).dp }
    CouiBottomSheetDialog(
        show = show,
        title = title,
        onDismiss = onDismiss,
        forceDark = forceDark,
        extendContentToBottom = true,
    ) {
        val scheme = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme
        val dark = scheme.isDark
        val rowFill = if (dark) scheme.card else scheme.background
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.dialogContentMargin),
            verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
        ) {
            options.forEach { opt ->
                val selected = opt == current
                val itemEnabled = enabled(opt)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        // 不可用项整行淡化（播放内核里 ISO 源时的 EXO），且不响应点击
                        .alpha(if (itemEnabled) 1f else 0.35f)
                        .clickable(
                            enabled = itemEnabled,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(opt) }
                        // 选中：COUI accent 底 + onAccent 字；未选中：COUI 卡片/底色
                        .couiCardSurface(
                            if (selected) scheme.primary else rowFill,
                        )
                        .padding(Spacing.dialogItemPadding),
                ) {
                    Text(label(opt), style = MaterialTheme.typography.bodyMedium, color = if (selected) scheme.onPrimary else scheme.labelPrimary, modifier = Modifier.weight(1f))
                    if (selected) Icon(AppIcons.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SubtitleDialog(
    show: Boolean, tracks: List<Players.TrackOption>, textDisabled: Boolean,
    onSelect: (Players.TrackOption) -> Unit,
    onAddSubtitle: () -> Unit, onSettings: () -> Unit,
    // true = 全屏呼出的字幕弹窗：固定 COUI 深色档；false = 竖屏详情页弹窗，跟随主题
    forceDark: Boolean = false,
    onDismiss: () -> Unit = {},
) {
    val maxDialogHeight = with(LocalConfiguration.current) { (screenHeightDp * 0.65f).dp }
    CouiBottomSheetDialog(
        show = show,
        title = "字幕",
        onDismiss = onDismiss,
        forceDark = forceDark,
        extendContentToBottom = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.dialogContentMargin),
            verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
        ) {
            tracks.forEach { t -> SubRow(t.name, !textDisabled && t.selected, io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.isDark) { onSelect(t) } }
            SubRow("添加字幕", false, io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.isDark) { onAddSubtitle() }
            SubRow("字幕设置", false, io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.isDark) { onSettings() }
        }
    }
}

/** 字幕设置侧边栏：与 EpisodeSideSheet 同款右侧滑入面板 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SubtitleSettingSideSheet(
    statusBarInset: Boolean,
    onDismiss: () -> Unit,
) {
    val settings = appContainer().settingsRepository
    val playerState by Players.state.collectAsStateWithLifecycle()
    val subtitleScale by settings.subtitleScale.collectAsStateWithLifecycle()
    val subtitlePosition by settings.subtitlePosition.collectAsStateWithLifecycle()
    val subtitleStyle by settings.subtitleStyle.collectAsStateWithLifecycle()
    // 默认点震动：记录上一次是否处于吸附区，仅在“进入”时震动一次
    val haptic = LocalHapticFeedback.current
    var scaleAtKeyPoint by remember { mutableStateOf(abs(subtitleScale - 1f) < 0.02f) }
    var positionAtKeyPoint by remember { mutableStateOf(subtitlePosition == 0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    // 侧栏宽度：按窗口内容区宽的 42% 取，限制在 280-400dp（分屏/小窗下不再按整屏宽算）
    val windowWidth = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width
    val panelWidth = remember(windowWidth) {
        (windowWidth * 0.42f).coerceIn(280.dp, 400.dp)
    }
    // 呼出：首帧停在距终点 SIDE_SHEET_ENTER_OFFSET 的位置并同步淡入（200ms，与控制栏淡出同起同落）
    var sheetShown by remember { mutableStateOf(false) }
    var sheetClosing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { sheetShown = true }
    // 背景渐变里「等浓度区」宽度 = 面板宽度占窗口内容区宽的比例
    val contentFraction = remember(panelWidth, windowWidth) {
        (panelWidth.value / windowWidth.value).coerceIn(0f, 1f)
    }
    // 淡出带一直拉到屏幕最左缘：变淡起点仍在面板左缘（= 列表按钮左缘再往左 16dp）
    val featherFraction = remember(contentFraction) { (1f - contentFraction).coerceIn(0f, 1f) }
    val sheetSlideX by animateDpAsState(
        targetValue = when {
            sheetClosing -> panelWidth + 20.dp
            sheetShown -> 0.dp
            else -> SIDE_SHEET_ENTER_OFFSET
        },
        animationSpec = tween(
            if (sheetClosing) SIDE_SHEET_EXIT_MS else SIDE_SHEET_ENTER_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "subtitleSheetSlide",
    )
    val sheetAlpha by animateFloatAsState(
        targetValue = if (sheetShown) 1f else 0f,
        animationSpec = tween(
            if (sheetClosing) SIDE_SHEET_EXIT_MS else SIDE_SHEET_ENTER_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "subtitleSheetAlpha",
    )
    val dismissWithAnim: () -> Unit = {
        scope.launch {
            sheetShown = false
            sheetClosing = true
            delay(SIDE_SHEET_EXIT_MS.toLong())
            onDismiss()
        }
    }
    BackHandler(onBack = dismissWithAnim)
    Box(modifier = Modifier.fillMaxSize().alpha(sheetAlpha)) {
        // 触摸屏蔽层（无颜色）：点面板外收起面板，挡住底层视频控件
        SideSheetTouchShield(enabled = sheetShown, onClick = dismissWithAnim)
        // 渐变背景与面板同进同退：同一个 offset，一起滑入/滑出
        SideSheetGradientLayer(
            visible = sheetShown,
            contentFraction = contentFraction,
            featherFraction = featherFraction,
            modifier = Modifier.offset { IntOffset(sheetSlideX.roundToPx(), 0) },
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset { IntOffset(sheetSlideX.roundToPx(), 0) }
                .fillMaxHeight()
                .width(panelWidth)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                // 滚动视口占满整个面板宽度：不在左右 16dp 内容边距处裁剪，滑块拖动跟手位移可从面板边缘借位
                .verticalScroll(rememberScrollState())
                // 底部边距移到 verticalScroll 之后随内容滚动：列表可滑到面板最底缘，不再被固定内边距遮挡
                .padding(bottom = Spacing.dialogContentMargin),
        ) {
            // 普通内容保留全局弹窗左右边距；外层滚动视口仍为整面板宽，供滑块拖动位移溢出
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.dialogContentMargin),
            ) {
            // 面板不再单独铺色：文字直接压在整屏「右浓左淡」渐变暗场上（面板区域仍 ≥90% 黑），
            // 内部强制深色档色板；强调色跟随用户选的主题色，与同页其他弹窗同色
            val sheetThemeColor by settings.themeColor.collectAsStateWithLifecycle()
            MiuixTheme(colors = playerDarkMiuixColors(sheetThemeColor)) {
            // 竖屏非全屏时给状态栏让位：作为可滚动内容的顶部留白（而不是容器内边距）
            val statusBarTopPadding = if (statusBarInset) {
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            } else {
                0.dp
            }
            // 排版对齐 fongmi dialog_subtitle_setting：顶部标题 + 右侧「重置」，下面一排 Tab 按钮
            var subtitleTab by remember { mutableIntStateOf(0) }
            // 面板内所有单选 chip 统一配色：底一律 white 10%，选中=主题色文字+加粗，未选中=muted 白
            val chipFill = Color.White.copy(alpha = SideSheetFillAlpha)
            val chipSelectedText = MiuixTheme.colorScheme.primary
            val chipUnselectedText = Color.White.copy(alpha = SideSheetMutedTextAlpha)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = Spacing.titleContentGap + statusBarTopPadding,
                        bottom = Spacing.titleContentGap,
                    ),
            ) {
                Text(
                    text = "字幕设置",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                // 「重置」与标题视觉等大：固定 40dp 高（≈ 20sp 标题行高 + 一点余量），文字垂直居中；
                // 底用 white 10%（与面板内 chip 同源）、不描边，避免黑底上的 1dp 细边发灰
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .couiCardSurface(Color.White.copy(alpha = SideSheetFillAlpha))
                        .combinedClickable(
                            // 对齐 fongmi：短按重置当前 Tab
                            onClick = {
                                when (subtitleTab) {
                                    0 -> settings.resetSubtitleStyle()
                                    1 -> {
                                        settings.setSubtitleScale(1f)
                                        settings.setSubtitlePosition(0f)
                                    }
                                    else -> Players.setSubtitleOffset(0)
                                }
                            },
                            // 长按全重置（fongmi resetAll 同款）：不切 Tab、不加 toast/snackbar 提示
                            onLongClick = {
                                settings.resetSubtitleStyle()
                                settings.setSubtitleScale(1f)
                                settings.setSubtitlePosition(0f)
                                Players.setSubtitleOffset(0)
                            },
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "重置",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = SideSheetActionTextAlpha),
                    )
                }
            }
            // 顶部三个 Tab（外观/调节/偏移）用胶囊分段选择器（按压缩放 + 水滴拉伸），
            // 配色适配播放页深色面板：轨道沿用面板 chip 的 white 10%，指示器略亮；
            // 已有指示器标识选中，选中/未选中文字同色不变色
            CouiDialogTheme(forceDark = true) {
                PlainSegmentSelector(
                    items = listOf("外观", "调节", "偏移"),
                    selectedIndex = subtitleTab,
                    onSelectedIndexChange = { subtitleTab = it },
                    modifier = Modifier.padding(bottom = Spacing.sectionSpacing),
                    height = 48.dp,
                    colors = SegmentButtonColors(
                        backgroundColor = chipFill,
                        indicatorColor = Color.White.copy(alpha = 0.18f),
                        selectedTextColor = chipUnselectedText,
                        unselectedTextColor = chipUnselectedText,
                        indicatorShadowColor = Color.Black.copy(alpha = 0.10f),
                        indicatorShadowEndColor = Color.Transparent,
                    ),
                )
            }
            if (subtitleTab == 0) {
            SideSheetSectionTitle("字幕样式")
            // 两档样式（对齐 fongmi SubtitleSetting：系统 / 自定义）
            SubtitleStyleChipRow(
                labels = listOf("系统", "自定义"),
                selectedIndex = if (subtitleStyle.mode == SubtitleStyle.MODE_CUSTOM) 1 else 0,
                onSelect = { index ->
                    settings.setSubtitleStyle(subtitleStyle.copy(mode = if (index == 1) SubtitleStyle.MODE_CUSTOM else SubtitleStyle.MODE_SYSTEM))
                },
                modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
                fill = chipFill,
                selectedTextColor = chipSelectedText,
                unselectedTextColor = chipUnselectedText,
            )
            if (subtitleStyle.mode == SubtitleStyle.MODE_CUSTOM) {
                SideSheetSectionTitle(
                    text = "文字颜色",
                    modifier = Modifier.padding(top = Spacing.sectionSpacing),
                )
                SubtitleColorSwatches(
                    colors = listOf(
                        SubtitleStyle.COLOR_WHITE,
                        SubtitleStyle.COLOR_YELLOW,
                        SubtitleStyle.COLOR_CYAN,
                        SubtitleStyle.COLOR_GREEN,
                        SubtitleStyle.COLOR_ORANGE,
                        SubtitleStyle.COLOR_PINK,
                        SubtitleStyle.COLOR_RED,
                        SubtitleStyle.COLOR_BLUE,
                        SubtitleStyle.COLOR_GRAY,
                        SubtitleStyle.COLOR_BLACK,
                    ),
                    selected = subtitleStyle.textColor,
                    onSelect = { color ->
                        settings.setSubtitleStyle(subtitleStyle.copy(textColor = color))
                    },
                    modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
                )
                SubtitleStyleSliderRow(
                    title = "文字透明度",
                    value = subtitleStyle.textOpacity,
                    display = "${(subtitleStyle.textOpacity * 100).roundToInt()}%",
                    steps = 0,
                    onChange = { opacity ->
                        settings.setSubtitleStyle(subtitleStyle.copy(textOpacity = opacity))
                    },
                )
                SideSheetSectionTitle(
                    text = "描边样式",
                    modifier = Modifier.padding(top = Spacing.sectionSpacing),
                )
                SubtitleStyleChipRow(
                    labels = listOf("无", "描边", "投影"),
                    selectedIndex = subtitleStyle.edgeType,
                    onSelect = { type ->
                        settings.setSubtitleStyle(subtitleStyle.copy(edgeType = type))
                    },
                    modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
                    fill = chipFill,
                    selectedTextColor = chipSelectedText,
                    unselectedTextColor = chipUnselectedText,
                )
                if (subtitleStyle.edgeType != SubtitleStyle.EDGE_NONE) {
                    SideSheetSectionTitle(
                        text = "描边颜色",
                        modifier = Modifier.padding(top = Spacing.sectionSpacing),
                    )
                    SubtitleColorSwatches(
                        colors = listOf(
                            SubtitleStyle.COLOR_BLACK,
                            SubtitleStyle.COLOR_WHITE,
                            SubtitleStyle.COLOR_GRAY,
                            SubtitleStyle.COLOR_YELLOW,
                        ),
                        selected = subtitleStyle.edgeColor,
                        onSelect = { color ->
                            settings.setSubtitleStyle(subtitleStyle.copy(edgeColor = color))
                        },
                        modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
                    )
                    SubtitleStyleSliderRow(
                        title = "描边透明度",
                        value = subtitleStyle.edgeOpacity,
                        display = "${(subtitleStyle.edgeOpacity * 100).roundToInt()}%",
                        steps = 0,
                        onChange = { opacity ->
                            settings.setSubtitleStyle(subtitleStyle.copy(edgeOpacity = opacity))
                        },
                    )
                }
                SideSheetSectionTitle(
                    text = "背景颜色",
                    modifier = Modifier.padding(top = Spacing.sectionSpacing),
                )
                SubtitleStyleChips(
                    labels = listOf("透明", "半透明", "黑色", "深灰"),
                    selectedIndex = when (subtitleStyle.backgroundColor) {
                        SubtitleStyle.BACKGROUND_DIM -> 1
                        SubtitleStyle.BACKGROUND_BLACK -> 2
                        SubtitleStyle.BACKGROUND_GRAY -> 3
                        else -> 0
                    },
                    onSelect = { index ->
                        val color = when (index) {
                            1 -> SubtitleStyle.BACKGROUND_DIM
                            2 -> SubtitleStyle.BACKGROUND_BLACK
                            3 -> SubtitleStyle.BACKGROUND_GRAY
                            else -> SubtitleStyle.COLOR_TRANSPARENT
                        }
                        settings.setSubtitleStyle(subtitleStyle.copy(backgroundColor = color))
                    },
                    modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
                    fill = chipFill,
                    selectedTextColor = chipSelectedText,
                    unselectedTextColor = chipUnselectedText,
                )
                if (android.graphics.Color.alpha(subtitleStyle.backgroundColor) > 0) {
                    SubtitleStyleSliderRow(
                        title = "背景透明度",
                        value = subtitleStyle.backgroundOpacity,
                        display = "${(subtitleStyle.backgroundOpacity * 100).roundToInt()}%",
                        onChange = { opacity ->
                            settings.setSubtitleStyle(subtitleStyle.copy(backgroundOpacity = opacity))
                        },
                    )
                }
            }
            }
            if (subtitleTab == 1) {
            SideSheetSectionTitle("字幕大小")
            Text(
                text = "${(subtitleScale * 100).roundToInt()}%",
                fontSize = 20.sp,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.titleToValueGap),
            )
            CouiDialogTheme(forceDark = true) {
            Slider(
                value = subtitleScale,
                onValueChange = { raw ->
                    val atKeyPoint = abs(raw - 1f) < 0.02f
                    if (atKeyPoint && !scaleAtKeyPoint) {
                        // 抵达默认 100% 刻度点时使用系统触感反馈
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    scaleAtKeyPoint = atKeyPoint
                    settings.setSubtitleScale(raw)
                },
                valueRange = SUBTITLE_MIN_SCALE..SUBTITLE_MAX_SCALE,
                // 连续拖动，仅在默认 100% 关键点附近磁吸
                steps = 0,
                showKeyPoints = true,
                keyPoints = listOf(1.0f),
                magnetThreshold = 0.02f,
                hapticEffect = SliderDefaults.SliderHapticEffect.None,
                material = LocalCOUIMaterialEffectEnabled.current,
                modifier = Modifier.fillMaxWidth(),
            )
            }
            SideSheetSectionTitle(
                text = "字幕位置（正值上移）",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sectionSpacing),
            )
            Text(
                text = String.format(
                    java.util.Locale.getDefault(),
                    "%+.0f%%",
                    subtitlePosition,
                ),
                fontSize = 20.sp,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.titleToValueGap),
            )
            CouiDialogTheme(forceDark = true) {
            Slider(
                value = subtitlePosition,
                onValueChange = { raw ->
                    val atKeyPoint = raw == 0f
                    if (atKeyPoint && !positionAtKeyPoint) {
                        // 使用系统触感反馈，不自行定制震动时长/振幅
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    positionAtKeyPoint = atKeyPoint
                    settings.setSubtitlePosition(raw)
                },
                valueRange = SUBTITLE_MIN_POSITION..SUBTITLE_MAX_POSITION,
                // 连续拖动，仅在默认 0 关键点附近磁吸
                steps = 0,
                showKeyPoints = true,
                keyPoints = listOf(0f),
                magnetThreshold = 0.02f,
                hapticEffect = SliderDefaults.SliderHapticEffect.None,
                material = LocalCOUIMaterialEffectEnabled.current,
                modifier = Modifier.fillMaxWidth(),
            )
            }
            }
            if (subtitleTab == 2) {
            SideSheetSectionTitle("字幕偏移")
            OffsetAdjustRow(
                offsetMs = playerState.subtitleOffsetMs,
                modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
            )
            Text(
                text = "正数延后显示，负数提前显示，单位秒；仅对外挂字幕生效",
                fontSize = 12.sp,
                color = DarkOnSurfaceMuted,
                modifier = Modifier.padding(top = Spacing.videoTitleContentGap),
            )
            }
        }
            }
    }
    }
}

/**
 * 字幕设置侧栏段落标题：15sp / Medium / 通栏；段内标题通过 modifier 传 sectionSpacing 顶部间距。
 * 字号比面板大标题（20sp）低两档但字重提一档，避免层级落差过大像辅助说明。
 */
@Composable
private fun SideSheetSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = Color.White.copy(alpha = SideSheetSectionTextAlpha),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * 字幕样式 Tab 行（外观/调节/偏移）与「背景颜色」行：统一走独立胶囊 chip 行。
 */
@Composable
private fun SubtitleStyleChips(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fill: Color? = null,
    selectedTextColor: Color? = null,
    unselectedTextColor: Color? = null,
) {
    // 面板内所有单选行统一走独立胶囊 chip 行，不再用连通外框的 SegmentedTabs
    SubtitleStyleChipRow(
        labels = labels,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        modifier = modifier,
        fill = fill,
        selectedTextColor = selectedTextColor,
        unselectedTextColor = unselectedTextColor,
    )
}

/**
 * 字幕样式独立胶囊 chip 行：与线路/选集 [EpisodeChip] 同款外观（独立胶囊 + 圆角）；
 * 面板内 Tab（外观/调节/偏移）、系统/自定义、描边样式、背景颜色全部复用本行。
 */
@Composable
private fun SubtitleStyleChipRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fill: Color? = null,
    selectedTextColor: Color? = null,
    unselectedTextColor: Color? = null,
) {
    // 等宽均分：同一面板里 3 个 Tab 行与 4 个「背景颜色」行左右端能对齐（按内容宽度排会参差不齐）
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
    ) {
        labels.forEachIndexed { index, label ->
            EpisodeChip(
                title = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
                // 高度对齐选集 chip（episodeChipHeight 48dp），字号统一 14sp
                enforceMinHeight = true,
                fill = fill,
                selectedTextColor = selectedTextColor,
                unselectedTextColor = unselectedTextColor,
                fontSize = 14.sp,
            )
        }
    }
}

/**
 * 字幕颜色色板（仿 fongmi 的颜色 chip，改用圆点色块，选中加白圈）。
 */
@Composable
private fun SubtitleColorSwatches(
    colors: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 色点用 FlowRow 自动换行：侧栏最窄 280dp、除去边距只剩 248dp，
    // 10 个 24dp 色点 + 间距一行放不下，之前会溢出到面板外面
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        colors.forEach { color ->
            val isSelected = color == selected
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(color) },
            )
        }
    }
}

/**
 * 字幕样式里的百分比滑杆行（标题 + 当前值 + 滑杆），默认 5% 步进，可传 0 切换为无级调节。
 */
@Composable
private fun SubtitleStyleSliderRow(
    title: String,
    value: Float,
    display: String,
    steps: Int = 19,
    onChange: (Float) -> Unit,
) {
    SideSheetSectionTitle(
        text = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sectionSpacing),
    )
    Text(
        text = display,
        fontSize = 20.sp,
        color = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.titleToValueGap),
    )
    CouiDialogTheme(forceDark = true) {
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = 0f..1f,
        steps = steps,
        // 隐藏步进/关键点刻度
        showKeyPoints = false,
        material = LocalCOUIMaterialEffectEnabled.current,
        modifier = Modifier.fillMaxWidth(),
    )
    }
}

/**
 * 字幕偏移调节行：−/+ 按钮按 100ms 步进，中间输入框可直接输入秒数。
 * 输入框失焦或点键盘完成时提交，非法输入恢复为当前值。
 */
@Composable
private fun OffsetAdjustRow(offsetMs: Long, modifier: Modifier = Modifier) {
    var text by remember(offsetMs) { mutableStateOf(formatSubtitleOffsetInput(offsetMs)) }
    val focusManager = LocalFocusManager.current
    var hadFocus by remember { mutableStateOf(false) }

    fun commit() {
        val seconds = text.trim().removeSuffix("s").toFloatOrNull()
        if (seconds == null) {
            text = formatSubtitleOffsetInput(offsetMs)
            return
        }
        val ms = (seconds * 1000).roundToLong()
            .coerceIn(-SUBTITLE_OFFSET_MAX_MS, SUBTITLE_OFFSET_MAX_MS)
        Players.setSubtitleOffset(ms)
        text = formatSubtitleOffsetInput(ms)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OffsetStepButton("−") {
            // 读取最新状态而非组合时快照：输入框先提交时也能基于新值步进
            Players.setSubtitleOffset(Players.state.value.subtitleOffsetMs - SUBTITLE_OFFSET_STEP_MS)
        }
        val inputShape = couiCardShape(Spacing.corner)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .couiCardClip(Spacing.corner)
                .border(1.dp, Color.White.copy(alpha = 0.15f), inputShape)
                .padding(horizontal = 12.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { raw ->
                    text = raw.filter { it.isDigit() || it == '-' || it == '+' || it == '.' }.take(8)
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 16.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        commit()
                        focusManager.clearFocus()
                    },
                ),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { state ->
                        if (!state.isFocused && hadFocus) commit()
                        hadFocus = state.isFocused
                    }
                    .padding(vertical = 10.dp),
            )
            Text("s", fontSize = 12.sp, color = DarkOnSurfaceMuted)
        }
        OffsetStepButton("+") {
            Players.setSubtitleOffset(Players.state.value.subtitleOffsetMs + SUBTITLE_OFFSET_STEP_MS)
        }
    }
}

/** 字幕偏移输入框格式：+1.5 / -0.5（不带单位，单位固定显示在右侧） */
private fun formatSubtitleOffsetInput(offsetMs: Long): String {
    val seconds = if (abs(offsetMs) < 50) 0f else offsetMs / 1000f
    return String.format(java.util.Locale.getDefault(), "%+.1f", seconds)
}

@Composable
private fun OffsetStepButton(text: String, onClick: () -> Unit) {
    val shape = couiCardShape()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 44.dp, height = 42.dp)
            .couiCardClip()
            .border(1.dp, Color.White.copy(alpha = 0.15f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
    ) {
        Text(text, fontSize = 18.sp, color = Color.White)
    }
}

@Composable
private fun SubInfoRow(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .couiCardSurface(MiuixTheme.colorScheme.surfaceContainer)
            .padding(Spacing.dialogItemPadding),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubRow(label: String, selected: Boolean, forceDark: Boolean = false, onClick: () -> Unit) {
    val scheme = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme
    val rowFill = if (scheme.isDark) scheme.card else scheme.background
    val rowText = scheme.labelPrimary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) { onClick() }
            // 选中：COUI accent 底 + onAccent 字；未选中：COUI 卡片/底色
            .couiCardSurface(
                if (selected) scheme.primary else rowFill,
            )
            .padding(Spacing.dialogItemPadding),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) scheme.onPrimary else rowText, modifier = Modifier.weight(1f))
        if (selected) Icon(AppIcons.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
    }
}

// ========== 工具方法 ==========

/** 进度条行（时间 + 进度条 + 时长）：内部订阅独立进度流，
 *  播放中 500ms 一跳的进度刷新只重组本行，不再牵动整个控制层 */
@Composable
private fun RowScope.PlayerProgressRow(onDragFractionChange: (Float?) -> Unit) {
    val progress by Players.progress.collectAsStateWithLifecycle()
    val playerState by Players.state.collectAsStateWithLifecycle()
    // 加载/缓冲中不触发 IntentSlider 自带的扫描加载动画（页面已有转圈加载态）
    val sliderPlaybackState = when {
        !playerState.ready || playerState.buffering || playerState.switching -> IntentSliderPlaybackState.Idle
        playerState.playing -> IntentSliderPlaybackState.Playing
        else -> IntentSliderPlaybackState.Paused
    }
    // 缓冲条与 fongmi / media3 一致：只用播放器自己的 bufferedMs，
    // 语义是「从当前位置往前已经缓冲了多久」，单段、跟播放头走，往回拖即归零。
    // 时间文字用固定宽度的占位撑开：数字位数变化时不再把进度条推来推去
    CellTimeText(
        ms = progress.positionMs,
        durationMs = progress.durationMs,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
        color = Color.White,
    )
    CouiProgressSlider(
        progress = if (progress.durationMs > 0) progress.positionMs.toFloat() / progress.durationMs else 0f,
        buffered = if (progress.durationMs > 0) progress.bufferedMs.toFloat() / progress.durationMs else 0f,
        playbackState = sliderPlaybackState,
        onSeek = { Players.seekTo((it * Players.durationMs()).toLong()) },
        modifier = Modifier.weight(1f).height(26.dp),
        onDragFractionChange = onDragFractionChange,
    )
    CellTimeText(
        ms = progress.durationMs,
        durationMs = progress.durationMs,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
        color = Color.White,
    )
}

/** 手势 seek 反馈浮层：快进/快退目标时间 + 拖动进度条「跳转至」提示（fongmi 同款，无胶囊底） */
@Composable
private fun BoxScope.SeekFeedbackOverlay(seekPreview: Long?, sliderFraction: Float?) {
    val progress by Players.progress.collectAsStateWithLifecycle()
    if (seekPreview != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
        ) {
            Icon(
                imageVector = if (seekPreview >= progress.positionMs) AppIcons.Forward else AppIcons.Rewind,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            // 宽度由透明占位文字锁定，数字逐帧变化时位置不跳动
            StableTimeText(
                text = formatMs(seekPreview),
                durationMs = progress.durationMs,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                color = Color.White,
            )
        }
    }
    if (sliderFraction != null && progress.durationMs > 0) {
        val horizontalPadding = 14.dp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
                // 与「2.0倍速快进中」提示同一套胶囊；宽度由逐字符格子总和 + 内边距决定，恒定
                .height(36.dp)
                .clip(CircleShape)
                .background(Color(0x4D000000))
                .padding(horizontal = horizontalPadding),
        ) {
            CellTimeText(
                ms = (sliderFraction * progress.durationMs).toLong(),
                durationMs = progress.durationMs,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                color = Color.White,
            )
        }
    }
}

/**
 * 逐字符固定格子的时间文字：系统字体不是等宽（`1` 比 `8` 窄），
 * 整串排版时后一位的 x 会被前面的字宽推着走、冒号来回滑。
 * 这里按「每字符一格」排：数字格宽 = 最宽数字 `8` 的宽度，冒号格宽 = `:` 的宽度，
 * 格子写死 → 每个字符坐标恒定，整体宽度也恒定，不会推动周边布局。
 * 时长 ≥ 1 小时统一补零成 `HH:MM:SS`，保证格子数不变（不补零时 1:00:00 会少一格）。
 */
@Composable
private fun CellTimeText(
    ms: Long,
    durationMs: Long,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val isLong = durationMs >= 3_600_000L
    val totalSec = ms.coerceAtLeast(0L) / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    val text = if (isLong) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val digitW = remember(style, density) { with(density) { measurer.measure("8", style).size.width.toDp() } }
    val colonW = remember(style, density) { with(density) { measurer.measure(":", style).size.width.toDp() } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        text.forEach { ch ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(if (ch == ':') colonW else digitW),
            ) {
                Text(
                    text = ch.toString(),
                    style = style,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }
}

/**
 * 宽度稳定的时间文字：部分 OEM 定制字体会忽略 tnum，数字宽度随时间逐帧变化会让布局跳动。
 * 用「当前时长可能出现的最长时间串」透明占位撑开宽度，真实文字叠放其上居中。
 * 一次拖动会话内视频时长不变 → 占位宽度恒定，时间文字位置不随手指移动而变化。
 * 字体跟随系统默认（不指定 fontFamily），用户设置的系统字体会自动生效。
 */
@Composable
private fun StableTimeText(
    text: String,
    durationMs: Long,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    prefix: String = "",
    alignStart: Boolean = false,
) {
    val maxTime = if (durationMs >= 3_600_000L) "00:00:00" else "00:00"
    Box(
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center,
        modifier = modifier,
    ) {
        Text(text = "$prefix$maxTime", style = style, color = Color.Transparent)
        Text(text = text, style = style, color = color)
    }
}

private fun formatMs(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** seek 后"保持目标进度"的释放阈值：播放器进度与目标差值 ≤ 该比例即视为已跟上 */
private const val SEEK_HOLD_TOLERANCE = 0.002f

/**
 * 播放进度条：绘制层复刻 COUI `IntentSlider`（见 [CouiIntentSliderTrack]，小窗/全屏统一），
 * 轨道静止高 4dp、触摸目标 26dp；这里统一处理外层触摸，
 * 避免整条橡皮筋位移与全屏父行抢事件，拖动按相对位移走（非跟手），点击才跳到点击处。
 * 绘制 Canvas 加高到能容纳 450px 光锥，锥形光效不再被 COUI 原版 24dp 组件高度截断。
 */
@Composable
private fun CouiProgressSlider(
    progress: Float,
    buffered: Float,
    playbackState: IntentSliderPlaybackState,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onDragFractionChange: ((Float?) -> Unit)? = null,
) {
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    var pendingSeek by remember { mutableStateOf<Float?>(null) }
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnDrag by rememberUpdatedState(onDragFractionChange)
    val latestValue by rememberUpdatedState((dragProgress ?: pendingSeek ?: progress).coerceIn(0f, 1f))
    LaunchedEffect(pendingSeek, progress) {
        val ps = pendingSeek ?: return@LaunchedEffect
        if (abs(progress - ps) <= SEEK_HOLD_TOLERANCE) pendingSeek = null
    }
    LaunchedEffect(pendingSeek) {
        if (pendingSeek == null) return@LaunchedEffect
        delay(1200)
        pendingSeek = null
    }
    val themeColor = MiuixTheme.colorScheme.primary
    val materialEnabled = LocalCOUIMaterialEffectEnabled.current
    // 材质效果开启：已播放段用主题色；关闭：恢复 COUI 媒体固定进度色 #8AFFFFFF
    val progressColor = if (materialEnabled) themeColor else Color(0x8AFFFFFF)
    val trackPaddingPx = with(LocalDensity.current) { 14.dp.toPx() }
    // 加高绘制 Canvas：至少 180dp，且保证 450px 光锥完整放得下
    val lightCanvasHeight = with(LocalDensity.current) {
        maxOf(180.dp, (ConicLightShader.LIGHT_HEIGHT / this.density + 4f).dp)
    }
    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val startX = down.position.x
                val trackWidth = (size.width - 2f * trackPaddingPx).coerceAtLeast(1f)
                val startFraction = latestValue
                var dragging = false
                var latest = startFraction
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (change.changedToUpIgnoreConsumed()) {
                            if (!dragging) {
                                latest = ((change.position.x - trackPaddingPx) / trackWidth).coerceIn(0f, 1f)
                            }
                            pendingSeek = latest
                            latestOnSeek(latest)
                            break
                        }
                        if (!change.pressed) break
                        val dx = change.position.x - startX
                        if (!dragging && abs(dx) >= viewConfiguration.touchSlop) dragging = true
                        if (dragging) {
                            latest = (startFraction + dx / trackWidth).coerceIn(0f, 1f)
                            dragProgress = latest
                            latestOnDrag?.invoke(latest)
                        }
                    }
                } finally {
                    dragProgress = null
                    latestOnDrag?.invoke(null)
                }
            }
        },
    ) {
        CouiIntentSliderTrack(
            value = (dragProgress ?: pendingSeek ?: progress).coerceIn(0f, 1f),
            secondaryValue = buffered.coerceIn(0f, 1f),
            playbackState = playbackState,
            // COUI 媒体固定底色 #4DFFFFFF；缓冲原生 #29FFFFFF 叠上去对比太弱（叠加后约 41% 白），
            // 微调到 40% 白 #66FFFFFF（叠加后约 58% 白），比原生略明显但不抢已播放段
            backgroundColor = Color(0x4DFFFFFF),
            secondaryProgressColor = Color(0x66FFFFFF),
            progressColor = progressColor,
            conicLightColor = themeColor,
            conicLight = materialEnabled,
            isDragging = dragProgress != null,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .requiredHeight(lightCanvasHeight),
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}.0X" else "${speed}X"

private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L

/** 连播：一集播完后停顿多久再进下一集（留出最后一帧的观感） */
private const val AUTO_NEXT_DELAY_MS = 1_200L

/** 片尾跳过：暂停旧集后停留多久再切集（让暂停帧真正显示出来，150ms 为人眼可感知下限） */
private const val ENDING_PAUSE_BEFORE_SWITCH_MS = 150L

/**
 * 下一集预加载：等本集 STATE_READY 就动手（对齐 fongmi startPreloadIfReady）。
 * 原来按「累计播放满 N 秒」计时，网盘站 playerContent 要 5~6 秒，等计时结束再解析就赶不上；
 * 改成首帧一出立刻发，既比计时早，也不会和本集首缓抢带宽。
 */
private const val PRELOAD_READY_TIMEOUT_MS = 30_000L
/** 下集预载前的累计播放时长（对齐 fongmi VodPreloader.PRELOAD_DELAY_MS） */
private const val PRELOAD_START_DELAY_MS = 15_000L
/** 累计播放时长时 PLAYING 状态的轮询间隔 */
private const val PRELOAD_POLL_MS = 250L

/** 播放页内补拉完整详情的超时：避免慢/坏站源让骨架无限转圈 */
private const val DETAIL_TIMEOUT_MS = 15_000L

/**
 * 入口带进来的详情可用多久：只覆盖「同一次点击链路」（追番弹窗现拉 → 跳播放页），
 * 超过就得在播放页重新拉一次，否则网盘源的分享 token 可能已经失效。
 */
private const val CACHED_DETAIL_FRESH_MS = 60_000L

/** 首等超时后，复用同一在途详情请求的额外等待上限（慢站源多跳网盘冷启动可 >15s） */
private const val DETAIL_SLOW_TIMEOUT_MS = 45_000L

/** 控制层显隐淡入淡出时长（200ms，对齐 miuix 动画时长） */
private const val CONTROL_FADE_DURATION_MS = 200

/**
 * 侧边面板展开：挂载首帧就停在终点右侧 [SIDE_SHEET_ENTER_OFFSET] 处并同步淡入，
 * 时长与控制栏淡出同为 200ms —— 点按钮时面板和控制栏同时开始变化，不再“控制栏先没、弹窗后到”。
 */
private val SIDE_SHEET_ENTER_OFFSET = 56.dp
private const val SIDE_SHEET_ENTER_MS = 200

/** 侧边面板收起：滑出到屏外 + 淡出的时长 */
private const val SIDE_SHEET_EXIT_MS = 260

/**
 * 双击判定窗口：系统默认 300ms（ViewConfiguration.doubleTapTimeoutMillis），
 * 这里统一取 150ms（预览小窗与全屏手势层共用同一个值，用户指定），减小单击唤出控制层的延迟；
 * 代价是双击两次点击必须落在 150ms 内，稍慢会被判成两次单击。
 */
private const val DOUBLE_TAP_TIMEOUT_MS = 150L

// ========== 视频加载失败全屏错误态 ==========

/**
 * 判断解析出来的播放地址是否只有 BT/磁力一种形态（magnet: / ed2k: / thunder://）。
 *
 * 这些地址不是可直接拉流的 HTTP 资源，fongmi 靠外挂的 Thunder 插件（闭源动态模块）
 * 先下载再做本地 http 服务；本项目没有 BT 引擎，送入 MPV 只会卡在黑屏，
 * 因此由播放页直接给提示。
 */
private fun isTorrentOnlyLink(url: String): Boolean {
    val u = url.trim().lowercase()
    return u.startsWith("magnet:") || u.startsWith("ed2k:") || u.startsWith("thunder:")
}

/**
 * 当 VideoRepository.getVideo + Players.consumeCachedVideo 都查不到时，
 * 渲染这个全屏错误界面替代残缺的 PortraitPlayLayout（纯白底+只有控制按钮）。
 *
 * [searchKeyword] 非空 = 这是豆瓣内置线路的条目（九条线路都没这部剧）：
 * 除了「返回」再给一个「跨站源搜索」，让用户还有别处可找，不至于卡死在错误页。
 */
@Composable
private fun PlayerErrorScreen(
    playerError: String?,
    searchKeyword: String? = null,
    onSearch: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.error,
                modifier = Modifier.size(64.dp),
            )
            Text(
                text = "视频加载失败",
                style = MaterialTheme.typography.titleLarge,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Text(
                text = playerError ?: if (searchKeyword != null) {
                    "内置线路里没有找到这部片，可以试试跨站源搜索"
                } else {
                    "请求超时，返回重试一下吧"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                if (searchKeyword != null) {
                    ErrorActionButton(
                        text = "跨站源搜索",
                        container = MiuixTheme.colorScheme.primary,
                        content = MiuixTheme.colorScheme.onPrimary,
                        onClick = { onSearch(searchKeyword) },
                    )
                    ErrorActionButton(
                        text = "返回",
                        container = MiuixTheme.colorScheme.surfaceContainer,
                        content = MiuixTheme.colorScheme.onBackground,
                        onClick = onBack,
                    )
                } else {
                    ErrorActionButton(
                        text = "返回",
                        container = MiuixTheme.colorScheme.primary,
                        content = MiuixTheme.colorScheme.onPrimary,
                        onClick = onBack,
                    )
                }
            }
        }
    }
}

/** 错误页胶囊按钮（与错误页原有那颗一致的形状与尺寸） */
@Composable
private fun ErrorActionButton(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() }
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
    }
}

private const val HIDE_DELAY_MS = 5_000L

/**
 * 选集弹窗顶部分页 Tab 的选中态：字号不变、绘制层放大 1.19 倍（视觉上大一号），
 * 与首页顶部 Tab（HomeScreen.TAB_SELECTED_SCALE / TAB_TEXT_ANIM_MS）同一套手法与时长
 */
private const val GRID_TAB_SELECTED_SCALE = 19f / 16f
private const val GRID_TAB_TEXT_ANIM_MS = 100

/** 网盘类站源选集标题的体积前缀：[2.8GB] / 【512MB】等，规则与列表页共用 EpisodeNumber.cleanTitle */
private fun cleanEpisodeTitle(title: String): String = EpisodeNumber.cleanTitle(title)

/** 单次播放会话内自动兜底（换线路/换站源）的总次数上限，防止沿站源链无限解析 */
private const val MAX_AUTO_FALLBACK = 2

/** 同一集内 HTTP 403/404 自动重取地址的次数上限（fongmi 是每轮只 REFRESH 一次；
 *  这里放宽到 3 次，覆盖长片中直链多次过期的情况，仍不足以形成解析风暴） */
private const val MAX_HTTP_AUTO_REFRESH = 3

/** 在 PlayerView 的视图树里找 TextureView（surface_type=texture_view 时由 media3 创建） */
private fun findTextureView(root: android.view.View?): android.view.TextureView? {
    if (root == null) return null
    if (root is android.view.TextureView) return root
    if (root is android.view.ViewGroup) {
        for (i in 0 until root.childCount) {
            val found = findTextureView(root.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

/** 在 PlayerView 的视图树里找 SurfaceView（默认 surface_view 渲染） */
private fun findSurfaceView(root: android.view.View?): android.view.SurfaceView? {
    if (root == null) return null
    if (root is android.view.SurfaceView) return root
    if (root is android.view.ViewGroup) {
        for (i in 0 until root.childCount) {
            val found = findSurfaceView(root.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

/**
 * 退出播放页时抓当前画面：TextureView 直接取 bitmap；默认的 SurfaceView 用 PixelCopy 读当前 surface。
 * 抓到的整帧先裁成片源内容矩形，过滤纯黑/空缓冲，失败回调 null（上层回退豆瓣/原封面，不挡退出）。
 */
private fun captureExitFrame(
    playerView: PlayerView?,
    ratio: Float,
    onCaptured: (android.graphics.Bitmap?) -> Unit,
) {
    val texture = findTextureView(playerView)
    if (texture != null) {
        val raw = runCatching { texture.bitmap }.getOrNull()
        val frame = raw?.let { runCatching { cropToContent(it, ratio) }.getOrNull() }
        val usable = frame?.takeIf { isUsableFrame(it) }
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d(
                "ContinueFrame",
                "texture raw=${raw?.width}x${raw?.height} frame=${frame?.width}x${frame?.height} usable=${usable != null}",
            )
        }
        onCaptured(usable)
        return
    }
    val surface = findSurfaceView(playerView)
    if (surface == null || surface.width <= 0 || surface.height <= 0) {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d(
                "ContinueFrame",
                "surface missing/null size=${surface?.width}x${surface?.height}",
            )
        }
        onCaptured(null)
        return
    }
    val bitmap = runCatching {
        android.graphics.Bitmap.createBitmap(
            surface.width,
            surface.height,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
    }.getOrNull()
    if (bitmap == null) {
        onCaptured(null)
        return
    }
    val handler = android.os.Handler(android.os.Looper.getMainLooper())
    runCatching {
        android.view.PixelCopy.request(
            surface,
            bitmap,
            { result ->
                val frame = if (result == android.view.PixelCopy.SUCCESS) {
                    runCatching { cropToContent(bitmap, ratio) }.getOrNull()
                } else {
                    null
                }
                val usable = frame?.takeIf { isUsableFrame(it) }
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    android.util.Log.d(
                        "ContinueFrame",
                        "pixelcopy result=$result size=${surface.width}x${surface.height} " +
                            "frame=${frame?.width}x${frame?.height} usable=${usable != null}",
                    )
                }
                onCaptured(usable)
            },
            handler,
        )
    }.onFailure {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.d("ContinueFrame", "pixelcopy request throw", it)
        }
        onCaptured(null)
    }
}

/** 过滤解码器空缓冲（纯黑 / MTK 空帧常见的深蓝块）和近乎纯色的坏帧 */
private fun isUsableFrame(bitmap: android.graphics.Bitmap): Boolean {
    if (bitmap.width < 16 || bitmap.height < 16) return false
    val cols = 8
    val rows = 8
    var minLum = 255
    var maxLum = 0
    var sumLum = 0
    var blueEmpty = 0
    var count = 0
    for (row in 0 until rows) {
        val y = ((row + 0.5f) * bitmap.height / rows).toInt().coerceIn(0, bitmap.height - 1)
        for (col in 0 until cols) {
            val x = ((col + 0.5f) * bitmap.width / cols).toInt().coerceIn(0, bitmap.width - 1)
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            val lum = (r * 30 + g * 59 + b * 11) / 100
            if (lum < minLum) minLum = lum
            if (lum > maxLum) maxLum = lum
            sumLum += lum
            if (abs(r - 0) <= 8 && abs(g - 13) <= 8 && abs(b - 127) <= 12) blueEmpty++
            count++
        }
    }
    if (count == 0) return false
    if (blueEmpty >= count * 0.9f) return false
    if (maxLum < 8) return false
    val avg = sumLum / count
    if (maxLum - minLum <= 3 && avg < 20) return false
    return true
}

/**
 * 把 TextureView 的整帧裁成「片源内容矩形」（media3 FIT 之后真正有画面的那部分），
 * 静帧替身才能直接按 aspectRatio(片源比例) 摆放，和真实视频层几何完全重合。
 */
private fun cropToContent(
    src: android.graphics.Bitmap,
    ratio: Float,
): android.graphics.Bitmap {
    if (ratio <= 0f || src.width <= 0 || src.height <= 0) return src
    val w = src.width.toFloat()
    val h = src.height.toFloat()
    val contentW = if (w / h > ratio) h * ratio else w
    val contentH = contentW / ratio
    val left = ((w - contentW) / 2f).toInt().coerceIn(0, src.width - 1)
    val top = ((h - contentH) / 2f).toInt().coerceIn(0, src.height - 1)
    val cw = contentW.toInt().coerceIn(1, src.width - left)
    val ch = contentH.toInt().coerceIn(1, src.height - top)
    if (cw >= src.width && ch >= src.height) return src
    return runCatching { android.graphics.Bitmap.createBitmap(src, left, top, cw, ch) }
        .getOrDefault(src)
}
