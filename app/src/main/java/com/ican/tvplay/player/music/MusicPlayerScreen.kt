package com.ican.tvplay.player.music

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ican.tvplay.R
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.ui.components.AppIcons
import com.ican.tvplay.ui.components.MiuixBackButton
import com.ican.tvplay.ui.components.MiuixBottomSheetDialog
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.theme.BrandPink
import com.ican.tvplay.ui.theme.LocalDarkTheme
import com.ican.tvplay.ui.theme.PopupScrim
import com.ican.tvplay.ui.theme.Spacing
import com.ican.tvplay.ui.theme.appMiuixColors
import com.ican.tvplay.util.posterModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 音乐播放模式（单曲循环 / 列表循环 / 顺序播放），切换顺序对齐 CatTV MusicPlayMode */
enum class MusicPlayMode(val label: String, @DrawableRes val iconRes: Int) {
    SINGLE("单曲循环", R.drawable.ic_repeat_one),
    LIST("列表循环", R.drawable.ic_repeat),
    ORDER("顺序播放", R.drawable.ic_order_play);

    fun toggled(): MusicPlayMode = when (this) {
        SINGLE -> LIST
        LIST -> ORDER
        ORDER -> SINGLE
    }

    companion object {
        fun of(name: String?): MusicPlayMode = entries.firstOrNull { it.name == name } ?: ORDER
    }
}

/** 音乐播放定时关闭截止时间（elapsedRealtime），对齐 CatTV PlaybackStopTimerState */
object MusicTimerState {
    private val current = MutableStateFlow(0L)
    val deadline: StateFlow<Long> = current.asStateFlow()

    fun apply(minutes: Long?) {
        current.value = if (minutes == null || minutes <= 0L) {
            0L
        } else {
            SystemClock.elapsedRealtime() + minutes * 60_000L
        }
    }

    internal fun clear() {
        current.value = 0L
    }
}

/**
 * 独立音乐播放器界面（对齐 CatTV v1.4.6 `ui/music/MusicPlayerScreen.kt`）：
 * 顶栏（返回 / 居中站源名 / 定时关闭）+ 圆角封面 + 左对齐歌名与副标题 + 滚动歌词 +
 * 波形进度条（保留现有进度条样式）+ 纯图标播放控制 + 底部四段胶囊动作条。
 */
/** 宿主包装：在独立子组合里收集播放器状态与进度，避免整页 PlayerScreen 随进度每帧重组。 */
@Composable
fun MusicPlayerHost(
    title: String,
    subtitle: String,
    sourceName: String,
    artwork: String,
    lyrics: List<LyricLine>,
    playMode: MusicPlayMode,
    /** 音乐数据/播放地址仍在加载（尚未 ready）：播放按钮显示加载转圈，数据就绪后停止 */
    loading: Boolean = false,
    /** 音乐页歌词字号倍率（独立设置，只影响音乐页歌词） */
    lyricScale: Float = 1f,
    collected: Boolean,
    queue: List<String>,
    queueIndex: Int,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectQueue: (Int) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleCollect: () -> Unit,
    onCast: () -> Unit,
    onLyricScaleChange: (Float) -> Unit = {},
) {
    val playerState by Players.state.collectAsStateWithLifecycle()
    val progress by Players.progress.collectAsStateWithLifecycle()
    val timerDeadline by MusicTimerState.deadline.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // 用户拖动进度条 seek 引起的缓冲不显示播放按钮转圈，等 seek 完成恢复就绪后再清除
    var suppressSeekBuffering by remember { mutableStateOf(false) }
    // seek 前是否正在播放：缓冲瞬间 isPlaying 会短暂变 false，UI 保持播放态不动，不显示暂停
    var wasPlayingOnSeek by remember { mutableStateOf(false) }
    var seekFeedbackJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(queueIndex) {
        seekFeedbackJob?.cancel()
        seekFeedbackJob = null
        suppressSeekBuffering = false
        wasPlayingOnSeek = false
    }
    LaunchedEffect(timerDeadline) {
        if (timerDeadline <= 0L) return@LaunchedEffect
        while (true) {
            val remain = timerDeadline - SystemClock.elapsedRealtime()
            if (remain <= 0L) {
                Players.pause()
                MusicTimerState.clear()
                break
            }
            delay(remain.coerceAtMost(1000L))
        }
    }
    MusicPlayerScreen(
        title = title,
        subtitle = subtitle,
        sourceName = sourceName,
        artwork = artwork,
        lyrics = lyrics,
        playing = playerState.playing || (suppressSeekBuffering && wasPlayingOnSeek),
        // 拖动 seek 期间 ready 会被缓冲态冲掉而误判为 loading，这里统一抑制整段转圈
        buffering = !suppressSeekBuffering &&
            (loading || playerState.buffering) && !playerState.playing,
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        playMode = playMode,
        collected = collected,
        lyricScale = lyricScale,
        queue = queue,
        queueIndex = queueIndex,
        error = playerState.error,
        timerDeadline = timerDeadline,
        onBack = onBack,
        onTogglePlay = onTogglePlay,
        onPrevious = onPrevious,
        onNext = onNext,
        onSeek = { ms ->
            wasPlayingOnSeek = playerState.playing
            suppressSeekBuffering = true
            onSeek(ms)
            seekFeedbackJob?.cancel()
            seekFeedbackJob = scope.launch {
                // 给播放器留出进入 seek 缓冲的时间，再等其恢复就绪后去掉抑制
                delay(150L)
                kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                    Players.state.first { !it.buffering && it.ready }
                }
                suppressSeekBuffering = false
            }
        },
        onSelectQueue = onSelectQueue,
        onCyclePlayMode = onCyclePlayMode,
        onToggleCollect = onToggleCollect,
        onCast = onCast,
        onTimer = { minutes -> MusicTimerState.apply(minutes) },
        onLyricScaleChange = onLyricScaleChange,
    )
}

/** 音频后缀兜底判定（配合播放结果 format 判断纯音频源） */
fun looksLikeAudioUrl(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return AUDIO_EXTS.any { path.endsWith(it) }
}

/** 播放结果明确是视频（MV 等）：地址后缀为常见视频格式，用于音乐站源内的 MV 走视频播放 */
fun looksLikeVideoUrl(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return VIDEO_EXTS.any { path.endsWith(it) }
}

private val AUDIO_EXTS = listOf(
    ".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".opus", ".wma", ".ape", ".mka",
)

private val VIDEO_EXTS = listOf(
    ".mp4", ".mkv", ".webm", ".ts", ".flv", ".mov", ".m4v", ".avi", ".rmvb", ".rm", ".wmv", ".m3u8",
)

/** 字幕列表里名为歌词的条目（对齐 CatTV PlaybackFetch 的 subs 歌词兜底） */
fun lyricFromSubs(subs: List<com.ican.tvplay.player.core.SubItem>): String =
    subs.firstOrNull { sub ->
        val joined = listOf(sub.name, sub.url, sub.mimeType.orEmpty()).joinToString(" ").lowercase()
        listOf("歌词", "lyric", "lrc", "ktv").any { joined.contains(it) }
    }?.url.orEmpty()

@Composable
fun MusicPlayerScreen(
    title: String,
    subtitle: String,
    sourceName: String,
    artwork: String,
    lyrics: List<LyricLine>,
    playing: Boolean,
    buffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    playMode: MusicPlayMode,
    collected: Boolean,
    lyricScale: Float = 1f,
    queue: List<String>,
    queueIndex: Int,
    error: String? = null,
    timerDeadline: Long = 0L,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectQueue: (Int) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleCollect: () -> Unit,
    onCast: () -> Unit,
    onTimer: (Long?) -> Unit,
    onLyricScaleChange: (Float) -> Unit = {},
) {
    val dark = LocalDarkTheme.current
    val context = LocalContext.current
    var queueVisible by remember { mutableStateOf(false) }
    var timerVisible by remember { mutableStateOf(false) }
    var settingsVisible by remember { mutableStateOf(false) }
    val scheme = rememberMusicScheme()
    val artworkModel = remember(artwork) {
        artwork.takeIf { it.isNotBlank() }?.let { posterModel(context, it) }
    }
    val waveSeed = remember(title, sourceName) { (title + "|" + sourceName).hashCode() }
    val miuixColors = appMiuixColors(0, dark)

    // 切歌标识：标题/副标题/序号变化视为换一首
    val trackKey = remember(title, subtitle, queueIndex) { "$title|$subtitle|$queueIndex" }

    // 页面进入时控件层渐显，避免直接闪现；页面不随切歌卸载，enterAlpha 保持 1
    var enterTarget by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { enterTarget = 1f }
    val enterAlpha by animateFloatAsState(
        targetValue = enterTarget,
        animationSpec = tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing),
        label = "pageEnterFade",
    )

    // 海报：旧封面留在下层不动，新封面加载完成后从 0 渐显覆盖，盖满 200ms 后再撤旧层；封面未变（同专辑）不动。
    var shownArtworkModel by remember { mutableStateOf<Any?>(null) }
    var prevArtworkModel by remember { mutableStateOf<Any?>(null) }
    var loadedArtworkModel by remember { mutableStateOf<Any?>(null) }
    val artworkAnim = remember { Animatable(0f) }
    val artworkAlpha = artworkAnim.value
    LaunchedEffect(trackKey, artworkModel) {
        if (artworkModel == shownArtworkModel) return@LaunchedEffect
        prevArtworkModel = shownArtworkModel
        shownArtworkModel = artworkModel
        loadedArtworkModel = null
        artworkAnim.snapTo(0f)
    }
    LaunchedEffect(shownArtworkModel, loadedArtworkModel) {
        val shown = shownArtworkModel
        if (shown == null) {
            prevArtworkModel = null
            artworkAnim.snapTo(1f)
        } else if (loadedArtworkModel == shown) {
            artworkAnim.animateTo(1f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
            prevArtworkModel = null
        }
    }

    // 标题固定（切歌不变），只在首次就绪时渐显
    var titleTarget by remember { mutableStateOf(0f) }
    val titleAlpha by animateFloatAsState(
        targetValue = titleTarget,
        animationSpec = tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing),
        label = "titleFade",
    )
    LaunchedEffect(title) { if (title.isNotEmpty()) titleTarget = 1f }

    // 副标题：首次就绪时渐显；切歌（trackKey 变化）直接替换为新的，无动画
    var shownSubtitle by remember { mutableStateOf("") }
    val initialSubtitleTrackKey = remember { trackKey }
    val subtitleAnim = remember { Animatable(0f) }
    val subtitleAlpha = subtitleAnim.value
    LaunchedEffect(subtitle) {
        if (subtitle == shownSubtitle) return@LaunchedEffect
        shownSubtitle = subtitle
        if (trackKey != initialSubtitleTrackKey) {
            subtitleAnim.snapTo(1f)
        } else if (subtitle.isNotEmpty()) {
            subtitleAnim.snapTo(0f)
            subtitleAnim.animateTo(1f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
        }
    }

    // 歌词：首次进入/加载期用 200ms 渐显；切歌（trackKey 变化）时进入和退出都无动画，直接换内容。
    var shownLyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    val initialLyricsTrackKey = remember { trackKey }
    val lyricsAnim = remember { Animatable(0f) }
    val lyricsAlpha = lyricsAnim.value
    val emptyLyricsAnim = remember { Animatable(0f) }
    val emptyLyricsAlpha = emptyLyricsAnim.value
    LaunchedEffect(Unit) {
        if (shownLyrics.isEmpty()) {
            emptyLyricsAnim.animateTo(1f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(lyrics) {
        val next = lyrics
        if (next == shownLyrics) return@LaunchedEffect
        val instant = trackKey != initialLyricsTrackKey
        shownLyrics = next
        if (next.isNotEmpty()) {
            if (instant) {
                emptyLyricsAnim.snapTo(0f)
                lyricsAnim.snapTo(1f)
            } else {
                emptyLyricsAnim.animateTo(0f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
                lyricsAnim.snapTo(0f)
                lyricsAnim.animateTo(1f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
            }
        } else {
            lyricsAnim.snapTo(0f)
            if (instant) {
                emptyLyricsAnim.snapTo(1f)
            } else {
                emptyLyricsAnim.animateTo(1f, tween(MUSIC_CONTENT_FADE_MS, easing = FastOutSlowInEasing))
            }
        }
    }

    MiuixTheme(colors = miuixColors) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(scheme.surface)) {
            val isLandscape = maxWidth > maxHeight
            // 左右边距按屏宽比例（10%）自适应
            val sidePad = maxWidth * 0.10f
            val coverSide = minOf(
                (maxWidth - sidePad * 2 - 32.dp) * 0.39f,
                maxHeight - 180.dp,
            ).coerceAtLeast(120.dp)
            // 竖屏海报边长：由下方海报区按可用空间算出后回写，进度条按同宽居中
            var portraitCoverSide by remember(maxWidth) { mutableStateOf(maxWidth * 0.88f) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isLandscape) Modifier
                        else Modifier.statusBarsPadding().navigationBarsPadding()
                    ),
            ) {
                Box(Modifier.alpha(enterAlpha)) {
                    MusicTopBar(
                        title = title,
                        subtitle = shownSubtitle,
                        subtitleAlpha = subtitleAlpha,
                        collected = collected,
                        favoriteResetKey = trackKey,
                        scheme = scheme,
                        showTitle = !isLandscape,
                        showBack = !isLandscape,
                        showCollect = !isLandscape,
                        titleAlpha = titleAlpha,
                        onBack = onBack,
                        onToggleCollect = onToggleCollect,
                    )
                }

                if (isLandscape) {
                    MusicLandscapeBody(
                        title = title,
                        subtitle = shownSubtitle,
                        subtitleAlpha = subtitleAlpha,
                        favoriteResetKey = trackKey,
                        artworkModel = shownArtworkModel,
                        prevArtworkModel = prevArtworkModel,
                        lyrics = shownLyrics,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        lyricScale = lyricScale,
                        waveSeed = waveSeed,
                        playing = playing,
                        buffering = buffering,
                        collected = collected,
                        artworkAlpha = artworkAlpha,
                        enterAlpha = enterAlpha,
                        titleAlpha = titleAlpha,
                        lyricsAlpha = lyricsAlpha,
                        emptyLyricsAlpha = emptyLyricsAlpha,
                        scheme = scheme,
                        onArtworkLoaded = { loadedArtworkModel = shownArtworkModel },
                        onSeekLine = onSeek,
                        onTogglePlay = onTogglePlay,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                        onToggleCollect = onToggleCollect,
                        coverSide = coverSide,
                        playMode = playMode,
                        timerActive = timerDeadline > 0L,
                        onCyclePlayMode = onCyclePlayMode,
                        onOpenTimer = { timerVisible = true },
                        onOpenQueue = { queueVisible = true },
                        onOpenSettings = { settingsVisible = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        val boxMaxWidth = maxWidth
                        val boxMaxHeight = maxHeight
                        val portraitSide = minOf(boxMaxWidth * 0.88f, boxMaxHeight)
                        SideEffect { portraitCoverSide = portraitSide }
                        val pagerState = rememberPagerState(pageCount = { 2 })
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            if (page == 0) {
                                // 海报页：正方形海报整页居中
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MusicCover(
                                            artworkModel = shownArtworkModel,
                                            prevArtworkModel = prevArtworkModel,
                                            incomingAlpha = artworkAlpha,
                                            side = portraitSide,
                                            scheme = scheme,
                                            onArtworkLoaded = { loadedArtworkModel = shownArtworkModel },
                                        )
                                }
                            } else {
                                // 歌词页
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(),
                                ) {
                                    if (shownLyrics.isNotEmpty()) {
                                        MusicLyrics(
                                            lines = shownLyrics,
                                            positionMs = positionMs,
                                            lyricScale = lyricScale,
                                            onSeekLine = onSeek,
                                            scheme = scheme,
                                            centerActive = true,
                                            centerOffset = 0.5f,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .alpha(lyricsAlpha),
                                        )
                                    } else {
                                        MusicEmptyLyrics(
                                            scheme = scheme,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .alpha(emptyLyricsAlpha),
                                        )
                                    }
                                    // 上下渐隐遮罩：与横屏一致，顶部/底部用背景色淡出，中间透明
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to scheme.surface,
                                                        0.38f to Color.Transparent,
                                                        0.62f to Color.Transparent,
                                                        1.0f to scheme.surface,
                                                    ),
                                                ),
                                            ),
                                    )
                                }
                            }
                        }
                    }

                    MusicWaveProgress(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        waveSeed = waveSeed,
                        playing = playing,
                        scheme = scheme,
                        onSeek = onSeek,
                        modifier = Modifier
                            .width(portraitCoverSide)
                            .align(Alignment.CenterHorizontally)
                            .alpha(enterAlpha)
                            .padding(top = 8.dp),
                    )

                    MusicControls(
                        playing = playing,
                        buffering = buffering,
                        scheme = scheme,
                        onTogglePlay = onTogglePlay,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(enterAlpha)
                            .padding(top = 16.dp),
                    )

                    Spacer(Modifier.height(12.dp))

                    MusicBottomActions(
                        playMode = playMode,
                        timerActive = timerDeadline > 0L,
                        scheme = scheme,
                        onCyclePlayMode = onCyclePlayMode,
                        onOpenTimer = { timerVisible = true },
                        onOpenQueue = { queueVisible = true },
                        onOpenSettings = { settingsVisible = true },
                        modifier = Modifier.alpha(enterAlpha),
                    )

                    Spacer(Modifier.height(16.dp))
                }
            }

            MusicTipOverlay(msg = error.orEmpty(), loading = false, err = true, scheme = scheme)

            MusicQueueDialog(
                show = queueVisible,
                queue = queue,
                queueIndex = queueIndex,
                scheme = scheme,
                onDismiss = { queueVisible = false },
                onSelect = { index ->
                    queueVisible = false
                    onSelectQueue(index)
                },
            )

            MusicTimerSheet(
                show = timerVisible,
                deadline = timerDeadline,
                onDismiss = { timerVisible = false },
                onApply = { minutes ->
                    onTimer(minutes)
                    timerVisible = false
                },
            )

            MusicSettingsSheet(
                show = settingsVisible,
                scheme = scheme,
                lyricScale = lyricScale,
                onLyricScaleChange = onLyricScaleChange,
                onCast = {
                    settingsVisible = false
                    onCast()
                },
                onDismiss = { settingsVisible = false },
            )
        }
    }
}

@Composable
private fun MusicQueueDialog(
    show: Boolean,
    queue: List<String>,
    queueIndex: Int,
    scheme: MusicScheme,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val internalVisible = remember { mutableStateOf(false) }
    val offsetY = remember { Animatable(2000f) }
    val scrimAlpha = remember { Animatable(0f) }
    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val peekPx = with(density) {
        val gestureNavigation = WindowInsets.tappableElement.getBottom(density) == 0
        (if (gestureNavigation) 82.dp else 110.dp).toPx()
    }
    var panelHeightPx by remember { mutableIntStateOf(0) }
    var parentHeightPx by remember { mutableIntStateOf(0) }
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) internalVisible.value = true
    }

    LaunchedEffect(show, panelHeightPx, parentHeightPx, peekPx) {
        if (panelHeightPx <= 0 || parentHeightPx <= 0) return@LaunchedEffect
        val hiddenOffset = panelHeightPx.toFloat() + navBarBottomPx + 1f
        val ratio = ((hiddenOffset - peekPx) / (parentHeightPx - peekPx).coerceAtLeast(1f))
            .coerceAtLeast(0f)
        val enterResponse = 0.25f + 0.20f * ratio
        val exitResponse = 0.18f + 0.19f * ratio
        val enterSpring = spring<Float>(dampingRatio = 1f, stiffness = couiSheetStiffness(enterResponse))
        val exitSpring = spring<Float>(dampingRatio = 1f, stiffness = couiSheetStiffness(exitResponse))
        if (show) {
            if (!entered) {
                offsetY.snapTo(hiddenOffset)
                scrimAlpha.snapTo(0f)
            }
            entered = true
            launch { offsetY.animateTo(0f, enterSpring) }
            launch { scrimAlpha.animateTo(1f, enterSpring) }
        } else if (entered) {
            entered = false
            launch {
                offsetY.animateTo(hiddenOffset, exitSpring)
                scrimAlpha.animateTo(0f, exitSpring)
                internalVisible.value = false
            }
        }
    }

    if (!internalVisible.value) return

    MiuixPopupUtils.DialogLayout(
        visible = internalVisible,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableWindowDim = false,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        BackHandler(enabled = show, onBack = onDismiss)
        Box(modifier = Modifier.fillMaxSize().onSizeChanged { parentHeightPx = it.height }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(scrimAlpha.value)
                    .background(PopupScrim)
                    .pointerInput(show) { detectTapGestures(onTap = { if (show) onDismiss() }) },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .onSizeChanged { panelHeightPx = it.height }
                    .graphicsLayer { translationY = offsetY.value },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Spacing.dialogDeviceCorner))
                        .background(scheme.surfaceContainer)
                        .pointerInput(Unit) { detectTapGestures { } },
                ) {
                Text(
                    text = "播放列表",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                )
                val listState = rememberLazyListState()
                LaunchedEffect(Unit) {
                    if (queueIndex in queue.indices) {
                        listState.scrollToItem(queueIndex)
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(queue) { index, name ->
                        val current = index == queueIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvCardEffect(
                                    onClick = { onSelect(index) },
                                    shape = RoundedCornerShape(12.dp),
                                    focusedScale = 1.02f,
                                    glow = false,
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = name.ifEmpty { "第 ${index + 1} 首" },
                                fontSize = 16.sp,
                                color = if (current) scheme.primary else scheme.onSurface,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (current) {
                                Icon(
                                    painter = painterResource(R.drawable.player_ic_play),
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun MusicSettingsSheet(
    show: Boolean,
    scheme: MusicScheme,
    lyricScale: Float,
    onLyricScaleChange: (Float) -> Unit,
    onCast: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    MiuixBottomSheetDialog(
        show = show,
        title = "设置",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Spacing.corner))
                    .background(colors.surfaceContainerHigh)
                    .padding(Spacing.dialogItemPadding),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "歌词大小",
                        fontSize = 15.sp,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(lyricScale * 100).roundToInt()}%",
                        fontSize = 14.sp,
                        color = colors.primary,
                    )
                }
                Slider(
                    value = lyricScale,
                    onValueChange = { raw ->
                        onLyricScaleChange((raw * 10f).roundToInt() / 10f)
                    },
                    valueRange = 0.7f..1.8f,
                    steps = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Spacing.corner))
                    .tvCardEffect(
                        onClick = onCast,
                        shape = RoundedCornerShape(Spacing.corner),
                        focusedScale = 1.02f,
                        glow = false,
                    )
                    .background(colors.surfaceContainerHigh)
                    .padding(Spacing.dialogItemPadding),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_detail_cast),
                        contentDescription = "投屏",
                        tint = colors.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = "投屏",
                        fontSize = 15.sp,
                        color = colors.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicTimerSheet(
    show: Boolean,
    deadline: Long,
    onDismiss: () -> Unit,
    onApply: (Long?) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    var remaining by remember(deadline) {
        mutableLongStateOf((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
    }
    LaunchedEffect(deadline) {
        while (true) {
            remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            delay(1000)
        }
    }
    var input by remember { mutableStateOf("30") }
    val minutes = input.toLongOrNull()
    val valid = minutes != null && minutes in 1L..1440L
    MiuixBottomSheetDialog(
        show = show,
        title = "定时关闭",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Spacing.corner))
                    .background(colors.surfaceContainerHigh)
                    .padding(Spacing.dialogItemPadding),
            ) {
                Text(
                    text = if (deadline <= 0L) {
                        "当前未开启定时关闭"
                    } else {
                        "剩余 ${remaining / 60_000} 分 ${(remaining / 1000) % 60} 秒，到点自动暂停播放"
                    },
                    fontSize = 15.sp,
                    color = colors.onBackground,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.dialogItemGap),
            ) {
                listOf(15L, 30L, 60L, 90L).forEach { preset ->
                    val selected = minutes == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .tvCardEffect(
                                onClick = { input = preset.toString() },
                                shape = RoundedCornerShape(12.dp),
                                focusedScale = 1.05f,
                                glow = false,
                            )
                            .background(if (selected) colors.primary else colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$preset 分钟",
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) colors.onPrimary else colors.onBackground,
                        )
                    }
                }
            }
            MiuixTextField(
                value = input,
                onValueChange = { text ->
                    if (text.length <= 4 && text.all(Char::isDigit)) input = text
                },
                label = "分钟（1-1440）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(top = Spacing.titleToValueGap),
            ) {
                MiuixTextButton(
                    text = "取消定时",
                    onClick = { onApply(null) },
                    enabled = deadline > 0L,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Spacing.dialogButtonGap))
                MiuixTextButton(
                    text = "开启",
                    onClick = { onApply(minutes) },
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun MusicTopBar(
    title: String,
    subtitle: String,
    collected: Boolean,
    scheme: MusicScheme,
    favoriteResetKey: Any? = null,
    showTitle: Boolean = true,
    showBack: Boolean = true,
    showCollect: Boolean = true,
    titleAlpha: Float = 1f,
    subtitleAlpha: Float = 1f,
    onBack: () -> Unit,
    onToggleCollect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            MiuixBackButton(onClick = onBack, showBackground = false)
        }
        if (showTitle) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(titleAlpha)
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 1.dp)
                            .alpha(subtitleAlpha),
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (showCollect) {
            MusicFavoriteButton(
                collected = collected,
                resetKey = favoriteResetKey,
                scheme = scheme,
                onToggleCollect = onToggleCollect,
            )
        }
    }
}

/** 收藏心形按钮：自带缩放与绽放粒子动效，顶栏与横屏标题行复用。 */
@Composable
private fun MusicFavoriteButton(
    collected: Boolean,
    resetKey: Any?,
    scheme: MusicScheme,
    onToggleCollect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // 换歌（resetKey 变化）时重置爱心动画状态，避免上一首的绽放粒子重播；
    // 不能按 collected 作为 remember 键，否则点击后父层回写 collected 会把刚触发的回弹/粒子里程碑重置掉
    var beat by remember { mutableIntStateOf(-1) }
    val heartScale = remember { Animatable(1f) }
    LaunchedEffect(resetKey) {
        beat = -1
        heartScale.snapTo(1f)
    }
    val heartScaleValue = heartScale.value
    Box(
        modifier = modifier
            .size(Spacing.circleButton)
            .tvCardEffect(
                onClick = {
                    val newFav = !collected
                    if (newFav) beat++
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
                    onToggleCollect()
                },
                shape = CircleShape,
                focusedScale = 1.1f,
                glow = false,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (collected && beat >= 0) {
            FavoriteBloom(beat = beat)
        }
        Icon(
            imageVector = if (collected) AppIcons.Favorite else AppIcons.FavoriteBorder,
            contentDescription = if (collected) "取消收藏" else "收藏",
            tint = if (collected) {
                BrandPink
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = heartScaleValue
                    scaleY = heartScaleValue
                },
        )
    }
}

/** 绽放粒子：与视频播放页 [FavoriteBloom] 完全一致，7 对彩色圆点沿辐条方向向外迸射，末段渐隐。 */
@Composable
private fun FavoriteBloom(beat: Int) {
    val density = LocalDensity.current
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
        spokes.forEach { spec ->
            BloomDot(spec, beat, density)
        }
    }
}

private data class BloomDotSpec(
    val angle: Double,
    val color: Color,
    val delay: Long,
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
    val peakRatio = 0.45f
    val edgeDist = 15f
    val maxDist = 26f
    val dist = if (t < peakRatio) {
        (t / peakRatio) * edgeDist
    } else {
        edgeDist + ((t - peakRatio) / (1f - peakRatio)) * (maxDist - edgeDist)
    }
    val x = (Math.cos(spec.angle) * dist).toFloat()
    val y = (Math.sin(spec.angle) * dist).toFloat()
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

@Composable
private fun MusicBottomActions(
    playMode: MusicPlayMode,
    timerActive: Boolean,
    scheme: MusicScheme,
    alignStart: Boolean = false,
    startPadding: Dp = 0.dp,
    coverWidth: Dp = 0.dp,
    onCyclePlayMode: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val segmentCount = 4
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding),
        contentAlignment = if (coverWidth > 0.dp) Alignment.CenterStart else (if (alignStart) Alignment.CenterStart else Alignment.Center),
    ) {
        Box(
            modifier = if (coverWidth > 0.dp) Modifier.width(coverWidth) else Modifier,
            contentAlignment = Alignment.Center,
        ) {
        Box(
            modifier = Modifier
                .width(296.dp)
                .height(60.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = CapsuleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.06f),
                    spotColor = Color.Black.copy(alpha = 0.06f),
                )
                .clip(CapsuleShape)
                .background(scheme.surfaceContainer)
                .padding(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomActionItem(
                    iconRes = playMode.iconRes,
                    label = playMode.label,
                    active = false,
                    activeColor = scheme.primary,
                    onActiveColor = scheme.onPrimary,
                    scheme = scheme,
                    shape = segmentShape(index = 0, count = segmentCount),
                    onClick = onCyclePlayMode,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    iconRes = R.drawable.ic_music_timer,
                    label = if (timerActive) "定时关闭（已开启）" else "定时关闭",
                    active = timerActive,
                    activeColor = scheme.primary,
                    onActiveColor = scheme.onPrimary,
                    scheme = scheme,
                    shape = segmentShape(index = 1, count = segmentCount),
                    onClick = onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    iconRes = R.drawable.ic_music_queue,
                    label = "播放列表",
                    active = false,
                    activeColor = scheme.primary,
                    onActiveColor = scheme.onPrimary,
                    scheme = scheme,
                    shape = segmentShape(index = 2, count = segmentCount),
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    iconRes = R.drawable.ic_music_more,
                    label = "更多设置",
                    active = false,
                    activeColor = scheme.primary,
                    onActiveColor = scheme.onPrimary,
                    scheme = scheme,
                    shape = segmentShape(index = 3, count = segmentCount),
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
            }
        }
    }
}

@Composable
private fun BottomActionItem(
    @DrawableRes iconRes: Int = 0,
    iconVector: ImageVector? = null,
    label: String,
    active: Boolean,
    activeColor: Color,
    onActiveColor: Color,
    scheme: MusicScheme,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue = if (active) activeColor else scheme.surfaceBright,
        animationSpec = tween(durationMillis = MUSIC_CONTENT_FADE_MS),
        label = "bottomActionColor",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .tvCardEffect(
                onClick = onClick,
                shape = shape,
                focusedScale = 1.04f,
                glow = false,
            )
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
                contentDescription = label,
                tint = if (active) onActiveColor else scheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = if (active) onActiveColor else scheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private val SegmentCornerLarge = CornerSize(percent = 50)

private val SegmentCornerSmall = CornerSize(8.dp)

private fun segmentShape(index: Int, count: Int): Shape = when (index) {
    0 -> RoundedCornerShape(
        topStart = SegmentCornerLarge,
        topEnd = SegmentCornerSmall,
        bottomEnd = SegmentCornerSmall,
        bottomStart = SegmentCornerLarge,
    )

    count - 1 -> RoundedCornerShape(
        topStart = SegmentCornerSmall,
        topEnd = SegmentCornerLarge,
        bottomEnd = SegmentCornerLarge,
        bottomStart = SegmentCornerSmall,
    )

    else -> RoundedCornerShape(SegmentCornerSmall)
}

@Composable
private fun MusicLandscapeBody(
    title: String,
    subtitle: String,
    subtitleAlpha: Float,
    favoriteResetKey: Any?,
    artworkModel: Any?,
    prevArtworkModel: Any?,
    lyrics: List<LyricLine>,
    positionMs: Long,
    durationMs: Long,
    lyricScale: Float,
    waveSeed: Int,
    playing: Boolean,
    buffering: Boolean,
    collected: Boolean,
    artworkAlpha: Float,
    enterAlpha: Float,
    titleAlpha: Float,
    lyricsAlpha: Float,
    emptyLyricsAlpha: Float,
    scheme: MusicScheme,
    onArtworkLoaded: () -> Unit,
    onSeekLine: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleCollect: () -> Unit,
    coverSide: Dp,
    playMode: MusicPlayMode,
    timerActive: Boolean,
    onCyclePlayMode: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        // 歌词栏上下边距：按屏宽比例（5%）自适应，从物理屏幕顶/底起算
        val lyricPadV = maxWidth * 0.05f
        // 左栏保持原样占屏幕左半（50%），内部内容水平居中；海报右边缘在左栏中心 + 半个海报宽
        val leftColumnWidth = maxWidth / 2
        val coverRightEdge = leftColumnWidth / 2 + coverSide / 2
        val lyricsColumnWidth = (maxWidth - coverRightEdge).coerceAtLeast(0.dp)
        Box(modifier = Modifier.fillMaxSize()) {
            // 左栏：标题副标题 + 收藏 → 海报 → 进度条 → 三键控制 → 胶囊（位置布局完全不变）
            Column(
                modifier = Modifier
                    .width(leftColumnWidth)
                    .fillMaxHeight()
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.width(coverSide),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).alpha(titleAlpha)) {
                        Text(
                            text = title,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                fontSize = 14.sp,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .alpha(subtitleAlpha),
                            )
                        }
                    }
                    Box(Modifier.alpha(enterAlpha)) {
                        MusicFavoriteButton(
                            collected = collected,
                            resetKey = favoriteResetKey,
                            scheme = scheme,
                            onToggleCollect = onToggleCollect,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(coverSide)
                        .aspectRatio(1f)
                        .padding(top = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicCover(
                        artworkModel = artworkModel,
                        prevArtworkModel = prevArtworkModel,
                        incomingAlpha = artworkAlpha,
                        side = coverSide,
                        scheme = scheme,
                        onArtworkLoaded = onArtworkLoaded,
                        fill = true,
                    )
                }

                MusicWaveProgress(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    waveSeed = waveSeed,
                    playing = playing,
                    scheme = scheme,
                    onSeek = onSeek,
                    modifier = Modifier
                        .width(coverSide)
                        .alpha(enterAlpha)
                        .padding(top = 16.dp),
                )

                MusicControls(
                    playing = playing,
                    buffering = buffering,
                    scheme = scheme,
                    onTogglePlay = onTogglePlay,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    modifier = Modifier
                        .width(coverSide)
                        .alpha(enterAlpha)
                        .padding(top = 8.dp),
                )

                MusicBottomActions(
                    playMode = playMode,
                    timerActive = timerActive,
                    scheme = scheme,
                    alignStart = true,
                    startPadding = 0.dp,
                    coverWidth = coverSide,
                    onCyclePlayMode = onCyclePlayMode,
                    onOpenTimer = onOpenTimer,
                    onOpenQueue = onOpenQueue,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .width(coverSide)
                        .alpha(enterAlpha)
                        .padding(top = 16.dp),
                )
            }

            // 右栏：从海报右边缘一直到屏幕最右侧（比原右半栏更宽），歌词整栏撑满，上下边缘渐隐
            // 遮罩与歌词视口同边界（统一放进上下留白内的容器），避免在裁剪处出现可见分界线
            Box(
                modifier = Modifier
                    .width(lyricsColumnWidth)
                    .fillMaxHeight()
                    .align(Alignment.TopEnd),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = lyricPadV, bottom = lyricPadV),
                ) {
                    if (lyrics.isNotEmpty()) {
                        MusicLyrics(
                            lines = lyrics,
                            positionMs = positionMs,
                            lyricScale = lyricScale,
                            onSeekLine = onSeekLine,
                            scheme = scheme,
                            centerActive = true,
                            centerOffset = 0.45f,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(lyricsAlpha),
                        )
                    } else {
                        MusicEmptyLyrics(
                            scheme = scheme,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(emptyLyricsAlpha),
                        )
                    }
                    // 上下渐隐遮罩：与歌词视口同高，顶部/底部用背景色淡出，中间透明，不拦截点击
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to scheme.surface,
                                        0.38f to Color.Transparent,
                                        0.62f to Color.Transparent,
                                        1.0f to scheme.surface,
                                    ),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicEmptyLyrics(
    scheme: MusicScheme,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = "暂无歌词",
                fontSize = 15.sp,
                color = scheme.onSurfaceVariant.copy(alpha = 0.68f),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun MusicCover(
    artworkModel: Any?,
    prevArtworkModel: Any? = null,
    incomingAlpha: Float = 1f,
    side: Dp,
    scheme: MusicScheme,
    onArtworkLoaded: () -> Unit,
    fill: Boolean = false,
) {
    // 旧封面铺在下层保持不动，新封面加载完成后按 incomingAlpha 从 0 渐显覆盖在上层；
    // 未加载/无海报时封面区域保持空白，不显示占位图
    Box(
        modifier = if (fill) Modifier.fillMaxSize() else Modifier.size(side),
        contentAlignment = Alignment.Center,
    ) {
        if (prevArtworkModel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = prevArtworkModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (artworkModel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(incomingAlpha)
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { onArtworkLoaded() },
                    onError = { onArtworkLoaded() },
                )
            }
        }
    }
}

@Composable
private fun MusicLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    lyricScale: Float,
    onSeekLine: (Long) -> Unit,
    scheme: MusicScheme,
    modifier: Modifier = Modifier,
    centerActive: Boolean = false,
    centerOffset: Float = 0.3f,
) {
    val listState = rememberLazyListState()
    val current = remember(lines, positionMs) { lyricIndex(lines, positionMs) }
    LaunchedEffect(current) {
        if (current < 0) return@LaunchedEffect
        if (centerActive) {
            // 上下半屏内边距兜底，配合滚动到当前句，使其落在歌词栏垂直中线附近
            listState.animateScrollToItem(current)
        } else {
            listState.animateScrollToItem((current - 1).coerceAtLeast(0))
        }
    }
    val density = LocalDensity.current
    val halfPadPx = if (centerActive) (listState.layoutInfo.viewportSize.height * centerOffset).toInt() else 0
    val halfPad = with(density) { halfPadPx.toDp() }
    LazyColumn(
        state = listState,
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (centerActive) Arrangement.Top else Arrangement.Center,
        contentPadding = PaddingValues(top = halfPad, bottom = halfPad),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == current
            Text(
                text = line.text,
                fontSize = ((if (active) 16f else 14f) * 1.8f * lyricScale).sp,
                color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .tvCardEffect(
                        onClick = { onSeekLine(line.timeMs) },
                        shape = RoundedCornerShape(12.dp),
                        focusedScale = 1.02f,
                        glow = false,
                    )
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun MusicWaveProgress(
    positionMs: Long,
    durationMs: Long,
    waveSeed: Int,
    playing: Boolean,
    scheme: MusicScheme,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    // 松手/点击后的目标位置：进度回调追上之前继续显示目标点，避免先闪回旧位置再跳过去
    var pendingSeekFraction by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val amplitudes = remember { WaveAmplitudeCache() }
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = when {
        dragging -> dragFraction
        pendingSeekFraction != null -> pendingSeekFraction ?: 0f
        else -> (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    }
    val displayPositionMs = when {
        dragging -> (dragFraction * durationMs).toLong()
        pendingSeekFraction != null -> ((pendingSeekFraction ?: 0f) * durationMs).toLong()
        else -> positionMs
    }
    LaunchedEffect(pendingSeekFraction, positionMs, durationMs) {
        val pending = pendingSeekFraction ?: return@LaunchedEffect
        if (durationMs <= 0) {
            pendingSeekFraction = null
            return@LaunchedEffect
        }
        val target = (pending * durationMs).toLong()
        // 播放进度追上 seek 目标（允许少量误差）后交还给真实进度
        if (kotlin.math.abs(positionMs - target) <= 600L) {
            pendingSeekFraction = null
        }
    }
    LaunchedEffect(pendingSeekFraction) {
        val pending = pendingSeekFraction ?: return@LaunchedEffect
        // 极端情况下 seek 未生效也不能一直钉在目标点
        delay(2_500L)
        if (pendingSeekFraction == pending) pendingSeekFraction = null
    }

    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var startNanos = 0L
        var lastEmitNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNanos == 0L) {
                    // 沿用暂停前的相位：按当前相位反推起点，恢复后不跳回默认形状
                    startNanos = (now - (phaseState.value / TWO_PI) * WAVE_PERIOD_NANOS).toLong()
                    lastEmitNanos = now
                }
                if (now - lastEmitNanos >= WAVE_FRAME_INTERVAL_NANOS) {
                    lastEmitNanos = now
                    val elapsed = (now - startNanos) % WAVE_PERIOD_NANOS
                    phaseState.value = elapsed.toFloat() / WAVE_PERIOD_NANOS.toFloat() * TWO_PI
                }
            }
        }
    }

    val playedColor = scheme.onSurface
    val idleColor = scheme.onSurface.copy(alpha = 0.22f)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0) {
                            val target = (offset.x / size.width).coerceIn(0f, 1f)
                            pendingSeekFraction = target
                            onSeek((target * durationMs).toLong())
                        }
                    }
                }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragFraction = (dragFraction + delta / widthPx).coerceIn(0f, 1f)
                    },
                    onDragStarted = { offset ->
                        pendingSeekFraction = null
                        dragging = true
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragStopped = {
                        val targetFraction = dragFraction
                        dragging = false
                        if (durationMs > 0) {
                            pendingSeekFraction = targetFraction
                            onSeek((targetFraction * durationMs).toLong())
                        }
                    },
                ),
        ) {
            val barWidth = 3.dp.toPx()
            val step = barWidth + 1.5.dp.toPx()
            val count = (size.width / step).toInt().coerceAtLeast(1)
            val centerY = size.height / 2f
            val minHeight = 4.dp.toPx()
            val maxHeight = (size.height - 2.dp.toPx()).coerceAtLeast(minHeight)
            val playedX = size.width * fraction
            val phase = phaseState.value
            val amplitudeValues = amplitudes.get(count, waveSeed)

            for (index in 0 until count) {
                val amplitude = amplitudeValues[index] *
                    (0.84f + 0.16f * sin(phase + index * 0.35f))
                val barHeight = (minHeight + (maxHeight - minHeight) * amplitude)
                    .coerceIn(minHeight, maxHeight)
                val x = index * step + barWidth / 2f
                drawRoundRect(
                    color = if (x <= playedX) playedColor else idleColor,
                    topLeft = Offset(x - barWidth / 2f, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration(displayPositionMs),
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = formatDuration(durationMs),
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MusicControls(
    playing: Boolean,
    buffering: Boolean,
    scheme: MusicScheme,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusicSkipButton(
            iconRes = R.drawable.player_ic_prev,
            label = "上一首",
            scheme = scheme,
            onClick = onPrevious,
        )
        Spacer(Modifier.width(26.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .tvCardEffect(
                    onClick = onTogglePlay,
                    shape = CircleShape,
                    focusedScale = 1.08f,
                    glow = false,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (buffering) {
                CircularProgressIndicator(
                    color = scheme.onSurface,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                Icon(
                    painter = painterResource(
                        if (playing) R.drawable.player_ic_pause else R.drawable.player_ic_play,
                    ),
                    contentDescription = if (playing) "暂停" else "播放",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(54.dp),
                )
            }
        }
        Spacer(Modifier.width(26.dp))
        MusicSkipButton(
            iconRes = R.drawable.player_ic_next,
            label = "下一首",
            scheme = scheme,
            onClick = onNext,
        )
    }
}

@Composable
private fun MusicSkipButton(
    @DrawableRes iconRes: Int,
    label: String,
    scheme: MusicScheme,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .tvCardEffect(
                onClick = onClick,
                shape = CircleShape,
                focusedScale = 1.1f,
                glow = false,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = scheme.onSurface,
            modifier = Modifier.size(28.dp),
        )
    }
}

private val CapsuleShape = RoundedCornerShape(percent = 50)

@Composable
private fun MusicTipOverlay(
    msg: String,
    loading: Boolean,
    err: Boolean,
    scheme: MusicScheme,
) {
    if (msg.isEmpty()) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainerHigh.copy(alpha = 0.94f))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = msg,
                fontSize = 14.sp,
                color = if (err) scheme.error else scheme.onSurface,
            )
        }
    }
}

/** 海报/歌词渐显时长：与项目卡片、弹窗等统一的 200ms 渐显时长保持一致 */
private const val MUSIC_CONTENT_FADE_MS = 200

/** COUI BottomSheet 弹簧 response（秒）换算 stiffness：stiffness=(2π/response)^2，临界阻尼无回弹 */
private fun couiSheetStiffness(response: Float): Float {
    val omega = TWO_PI / response.coerceAtLeast(0.01f)
    return omega * omega
}

private val TWO_PI = (2f * PI).toFloat()

private const val WAVE_PERIOD_NANOS = 2_000_000_000L

private const val WAVE_FRAME_INTERVAL_NANOS = 1_000_000_000L / 30

private class WaveAmplitudeCache {
    private var seed = Int.MIN_VALUE
    private var count = -1
    private var values = FloatArray(0)

    fun get(count: Int, seed: Int): FloatArray {
        if (count != this.count || seed != this.seed) {
            this.count = count
            this.seed = seed
            values = FloatArray(count) { waveAmplitude(it, seed) }
        }
        return values
    }
}

private fun waveAmplitude(index: Int, seed: Int): Float {
    val fine = waveNoise(index, seed)
    val coarse = waveNoise(index / 5, seed + 17)
    return (0.35f + 0.65f * (0.6f * fine + 0.4f * coarse)).coerceIn(0.15f, 1f)
}

private fun waveNoise(value: Int, seed: Int): Float {
    var x = value * 374761393 + seed * 668265263
    x = (x xor (x shr 13)) * 1274126177
    x = x xor (x shr 16)
    return (x and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
}

private fun lyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var low = 0
    var high = lines.size - 1
    var result = -1
    while (low <= high) {
        val mid = (low + high) / 2
        if (lines[mid].timeMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

private fun formatDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0L) / 1000
    val minute = safe / 60
    val second = safe % 60
    return "%d:%02d".format(minute, second)
}