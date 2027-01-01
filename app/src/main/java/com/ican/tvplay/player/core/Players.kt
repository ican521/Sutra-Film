package com.ican.tvplay.player.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.ParserException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.mpvplayer.MpvPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ican.tvplay.TvPlayApplication
import com.ican.tvplay.data.SUBTITLE_MAX_POSITION
import com.ican.tvplay.data.SUBTITLE_MAX_SCALE
import com.ican.tvplay.data.SUBTITLE_MIN_POSITION
import com.ican.tvplay.data.SUBTITLE_MIN_SCALE
import com.ican.tvplay.data.SUBTITLE_OFFSET_MAX_MS
import com.ican.tvplay.data.local.HistoryEntity
import com.ican.tvplay.data.local.upsertKeepingCover
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import com.ican.tvplay.data.remote.PlayQuality
import com.ican.tvplay.data.remote.SegmentCache

/**
 * 播放器门面（仿 fongmi Players 单例模式，基于官方 media3 1.11.1 重写，
 * 避开 fork 私有 API：C.DECODE_SOFTWARE / DecodeTrackSelector / libass / setAdblock 等）。
 *
 * - 双解码内核：HARD = 仅 MediaCodec 硬解；SOFT = ffmpeg 扩展渲染器优先（软解，so 在 jniLibs）
 * - 缓冲档位：DefaultLoadControl 缓冲时长 × 档位倍率（仿 ExoUtil.buildLoadControl）
 * - 解码/缓冲切换需重建 ExoPlayer，自动恢复位置与播放状态
 * - 横竖屏 Activity 重建不丢播放：单例持有 player，视图仅 attach/detach
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object Players {

    private const val TAG = "Players"

    /** 视频宽高比默认值（16:9）：解码到视频尺寸前，竖屏详情页顶部预览小窗用此比例（fongmi PlayerView 默认一致） */
    const val DEFAULT_VIDEO_ASPECT_RATIO = 16f / 9f

    /** 解码内核 */
    enum class Decode(val label: String) { AUTO("自动"), HARD("硬解"), SOFT("软解") }

    /** 播放内核（仿 fongmi PlayerEngine.Type：EXO=ExoPlayer，MPV=libmpv） */
    enum class Kernel(val label: String) { EXO("EXO"), MPV("MPV") }

    /** 画面缩放（resizeMode 用 AspectRatioFrameLayout 常量；ratio=0 表示跟随视频原始比例），命名对齐 fongmi select_scale */
    enum class ScaleMode(val label: String, val resizeMode: Int, val ratio: Float) {
        FIT("原始", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT, 0f),
        FILL("填充", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL, 0f),
        ZOOM("裁剪", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM, 0f),
    }

    /**
     * 缓冲时间档位（仿 fongmi PlayerSetting.getBuffer 的 1–10）：
     * 值就是「默认缓冲时长」的倍率，1 最省内存、10 最耐断网。
     * 只影响 ExoPlayer 的 LoadControl 时长，内存字节上限用 media3 按轨道推算的默认预算（约 137MB）。
     */
    data class BufferTier(val multiplier: Int) {
        val label: String get() = multiplier.toString()

        init {
            require(multiplier in MIN_MULTIPLIER..MAX_MULTIPLIER) { "buffer tier out of range: $multiplier" }
        }

        companion object {
            const val MIN_MULTIPLIER = 1
            const val MAX_MULTIPLIER = 10

            /** 默认档位（fongmi 默认也是 1） */
            val LOW = BufferTier(1)

            fun of(value: Int): BufferTier = BufferTier(value.coerceIn(MIN_MULTIPLIER, MAX_MULTIPLIER))
        }
    }

    /** 可选轨道（音轨/字幕轨） */
    data class TrackOption(
        val groupIndex: Int,
        val trackIndex: Int,
        val name: String,
        val selected: Boolean,
    )

    data class PlayerState(
        val ready: Boolean = false,
        val playing: Boolean = false,
        val buffering: Boolean = false,
        /** 播放到结尾（STATE_ENDED）：竖屏用「最后一帧静帧」顶替真实 surface */
        val ended: Boolean = false,
        val speed: Float = 1.0f,
        val decode: Decode = Decode.AUTO,
        val kernel: Kernel = Kernel.EXO,
        val scaleMode: ScaleMode = ScaleMode.FIT,
        val bufferTier: BufferTier = BufferTier.LOW,
        /** AAC 音轨优先（仿 fongmi preferAac，默认关） */
        val aacFirst: Boolean = false,
        /** 隧道模式（仿 fongmi tunnel，默认关；只在 Surface 输出下生效） */
        val tunnel: Boolean = false,
        val audioTracks: List<TrackOption> = emptyList(),
        val textTracks: List<TrackOption> = emptyList(),
        val textDisabled: Boolean = false,
        /** 正在切换线路/选集：解析新源期间保持加载态（真实播放器的 buffering 会在这期间被 state=IDLE 冲掉） */
        val switching: Boolean = false,
        /** 外挂字幕时间偏移（ms，仿 fongmi 播放内状态，新开播重置） */
        val subtitleOffsetMs: Long = 0L,
        val error: String? = null,
        /**
         * 最近一次播放错误的 PlaybackException code（0 = 无错误）：
         * 播放页据此区分「HTTP 403/404 可重取地址」与其他错误（fongmi ErrorAction.REFRESH 分支）
         */
        val errorCode: Int = 0,
        /** 视频宽高比（宽/高，fongmi onVideoSizeChanged 同款）：竖屏顶部预览小窗高度随视频比例调整，默认 16:9 */
        val videoAspectRatio: Float = DEFAULT_VIDEO_ASPECT_RATIO,
        /** 当前源是 ISO 光盘镜像：EXO 无容器能力（start 会自动切 MPV），播放内核弹窗据此把 EXO 置灰 */
        val isoSource: Boolean = false,
        /** HDR 片源粘滞标志：true 时 PlayerScreen 强制用 surface_view 直通（本次播放内保持，换源/切集重置） */
        val forceSurface: Boolean = false,
        /** 错误建议动作（[ErrorAction.label]，空 = 无建议）：错误页据此给一键按钮，不只是甩一句失败原因 */
        val errorAction: String = "",
        /** 站源给的「中段可跳过」提示（广告/前情）：非空时播放页显示跳过按钮 */
        val middleSkip: com.ican.tvplay.data.model.SkipSegment? = null,
    )

    /** 视频信息面板的数据快照：只取当前媒体轨的编码参数（标题/内核/网速这类界面可见项不重复展示） */
    data class VideoInfo(
        val width: Int = 0,
        val height: Int = 0,
        val frameRate: Float = 0f,
        val videoCodecs: String? = null,
        val videoMime: String? = null,
        val videoBitrate: Int = 0,
        /** 位深：由 codecs 串的 profile 推断（hvc1 Main10 / avc1 High10 / vp09 profile2） */
        val bitDepth: Int = 0,
        val colorSpace: String? = null,
        val colorTransfer: String? = null,
        val colorRange: String? = null,
        val audioCodecs: String? = null,
        val audioMime: String? = null,
        val audioSampleRate: Int = 0,
        val audioChannels: Int = 0,
        val audioBitrate: Int = 0,
        /** EXO 实际启用的解码器（AnalyticsListener.onDecoderInitialized），MPV 下为 null */
        val decoderName: String? = null,
        /** 由 decoderName 推断：c2.qti/omx 厂商前缀 = 硬解，c2.android/OMX.google = 软解 */
        val hardwareDecode: Boolean = false,
        /** 视频丢帧累计数（AnalyticsListener.onDroppedVideoFrames） */
        val droppedFrames: Int = 0,
        /** 片源是不是 HDR（PQ / HLG 两种传输特性）；null = 读不到（MPV 内核 / 无视频轨道） */
        val hdrSource: Boolean? = null,
        /** 这块屏是否支持该片源的 HDR 格式；片源非 HDR 时为 null。配合渲染方式才能判「是否真按 HDR 输出」 */
        val hdrScreen: Boolean? = null,
        /** true = 当前内核没有 media3 Tracks（MPV）：除 videoSize 外都读不到 */
        val unavailable: Boolean = false,
    ) {
        val hasSize: Boolean get() = width > 0 && height > 0
    }

    /**
     * 快照当前媒体信息：EXO 走 media3 Tracks/Format（含 colorInfo），MPV 的 SimpleBasePlayer
     * 不提供 Tracks，只能拿到 videoSize，其余字段留空由面板标注。
     */
    fun videoInfo(): VideoInfo {
        val p = player ?: return VideoInfo(unavailable = true)
        val tracks = runCatching { p.currentTracks }.getOrNull()
        val video = firstFormat(tracks, C.TRACK_TYPE_VIDEO)
        val audio = firstFormat(tracks, C.TRACK_TYPE_AUDIO)
        val size = runCatching { p.videoSize }.getOrDefault(VideoSize.UNKNOWN)
        val color = video?.colorInfo
        // HDR 判定：有轨道但没色彩信息（绝大多数普通片源）按非 HDR 处理；连视频轨道都读不到才算未知
        val hdrSource = when {
            video == null -> null
            color == null -> false
            else -> androidx.media3.common.ColorInfo.isTransferHdr(color)
        }
        return VideoInfo(
            width = video?.width?.takeIf { it > 0 } ?: size.width,
            height = video?.height?.takeIf { it > 0 } ?: size.height,
            frameRate = video?.frameRate ?: 0f,
            videoCodecs = video?.codecs,
            videoMime = video?.sampleMimeType,
            videoBitrate = (video?.bitrate ?: 0).coerceAtLeast(0),
            bitDepth = bitDepthOf(video?.codecs),
            colorSpace = when (color?.colorSpace) {
                C.COLOR_SPACE_BT2020 -> "BT.2020"
                C.COLOR_SPACE_BT709 -> "BT.709"
                else -> null
            },
            colorTransfer = when (color?.colorTransfer) {
                C.COLOR_TRANSFER_ST2084 -> "PQ (HDR10)"
                C.COLOR_TRANSFER_HLG -> "HLG"
                C.COLOR_TRANSFER_SDR -> "SDR"
                C.COLOR_TRANSFER_LINEAR -> "Linear"
                else -> null
            },
            colorRange = when (color?.colorRange) {
                C.COLOR_RANGE_LIMITED -> "Limited"
                C.COLOR_RANGE_FULL -> "Full"
                else -> null
            },
            audioCodecs = audio?.codecs,
            audioMime = audio?.sampleMimeType,
            audioSampleRate = (audio?.sampleRate ?: 0).coerceAtLeast(0),
            audioChannels = (audio?.channelCount ?: 0).coerceAtLeast(0),
            audioBitrate = (audio?.bitrate ?: 0).coerceAtLeast(0),
            decoderName = videoDecoderName,
            hardwareDecode = isHardwareDecoder(videoDecoderName),
            droppedFrames = droppedVideoFrames,
            hdrSource = hdrSource,
            // 屏幕能力只在片源确实 HDR 时才查：避免每 500ms 刷新的面板去碰 Display
            hdrScreen = if (hdrSource == true) displaySupportsHdr(color?.colorTransfer) else null,
            unavailable = video == null && size.width <= 0,
        )
    }

    /**
     * 这块屏是否支持该片源的 HDR 格式（判断「能不能真按 HDR 输出」用）：
     * HLG 片源要屏幕声明 HLG；PQ（HDR10）片源要 HDR10 / HDR10+ / 杜比视界任一。
     * 查询失败按「不支持」处理，宁可提示按普通画面显示，也不谎报 HDR。
     */
    private fun displaySupportsHdr(colorTransfer: Int?): Boolean {
        val ctx = appContext ?: return false
        val display = runCatching {
            @Suppress("DEPRECATION")
            (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
        }.getOrNull() ?: return false
        val types = runCatching { display.hdrCapabilities?.supportedHdrTypes }.getOrNull() ?: return false
        return types.any { type ->
            when (colorTransfer) {
                C.COLOR_TRANSFER_HLG -> type == android.view.Display.HdrCapabilities.HDR_TYPE_HLG
                else -> type == android.view.Display.HdrCapabilities.HDR_TYPE_HDR10 ||
                    type == android.view.Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS ||
                    type == android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION
            }
        }
    }

    private fun firstFormat(tracks: Tracks?, type: Int): Format? {
        val group = tracks?.groups?.firstOrNull { it.type == type } ?: return null
        for (i in 0 until group.length) {
            val format = runCatching { group.getTrackFormat(i) }.getOrNull()
            if (format != null) return format
        }
        return null
    }

    private fun bitDepthOf(codecs: String?): Int {
        val parts = codecs?.split('.') ?: return 0
        return when {
            codecs.startsWith("hvc1") || codecs.startsWith("hev1") ->
                // hvc1.<profile space>.<profile idc>.<level>: 2=Main10, 3=Main12 仍是 10/12bit 输出
                when (parts.getOrNull(1)?.toIntOrNull()) {
                    2 -> 10
                    3 -> 12
                    else -> 8
                }
            codecs.startsWith("avc1") -> {
                // avc1.PPCCLL：PP 为十六进制 profile_idc，110=High10、122/244=High422/444（10bit）
                val profile = parts.getOrNull(1)?.take(2)?.toIntOrNull(16) ?: 0
                if (profile == 110 || profile == 122 || profile == 244) 10 else 8
            }
            codecs.startsWith("vp09") -> if (parts.getOrNull(2)?.toIntOrNull() == 2) 10 else 8
            else -> 0
        }
    }


    /** 高频进度（播放中每 500ms 一跳）：与 PlayerState 拆开，
     *  进度刷新只重组订阅本流的进度条/时间文本，不再牵动整个播放页 */
    data class ProgressState(
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val bufferedMs: Long = 0L,
    )

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** 是否有存活播放会话（播放页未退出，release 时清空）：后台检测类任务据此避让网络 */
    val hasActivePlayback: Boolean get() = playbackContext != null

    private val _progress = MutableStateFlow(ProgressState())
    val progress: StateFlow<ProgressState> = _progress.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())

    /**
     * 播放专用 OkHttp 客户端。换成 OkHttp 数据源是因为 jar 本地代理会给「200 + 全量
     * Content-Length + Transfer-Encoding: chunked」这种自相矛盾的响应：HttpURLConnection
     * 按全量长度算 bytesToRead，读完即判连接异常，mkv 绝对偏移解析随之错位（Invalid integer
     * size）。OkHttp 对 chunked 报 contentLength=-1，读到 EOF 即止，与蜂米一致。
     * 超时对齐 fongmi（catvod OkHttp.TIMEOUT = 30s）：网盘转存任务未完成时本地代理
     * 可能十几二十秒才吐首字节，8~15 秒就判超时会把「慢」当成「坏」，直接触发容器解析失败。
     *
     * 播放与预加载共用这一个实例（对齐 fongmi：两条路径同走 ExoMediaSourceFactory 的那一套
     * OkHttp）：预加载是唯一往缓存写入的路径，若它用另一套 HTTP 栈，对畸形 chunked 响应的
     * 处理不同步，写进缓存的就是坏数据，播放读缓存时 mkv 按绝对偏移解析直接错位。
     */
    internal val okHttpClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            // 同一 host 同时只放 1 个请求：jar 的 /proxy/play/ 不幂等，收到并发请求会把
            // sharepage/save 挤在一起，返回残缺数据（实测 read=0/1/63 字节就 EOF）。
            // seek 时 media3 会 cancel 旧 connect，队列能立刻让位，不会互相等死。
            .dispatcher(okhttp3.Dispatcher().apply { maxRequestsPerHost = 1 })
            .build()
    }

    /**
     * 本地代理源（jar 的 NanoHTTPD `127.0.0.1:6677/proxy/play/`）专用重试策略。
     *
     * 那个代理在单条连接连续传 20~30MB 后会内部 NPE（`Attempt to read from null array`，
     * 栈顶在 `com.github.catvod.spider.merge.sU.i`）并掐断连接，服务端侧报
     * `Communication with the client broken, or an bug in the handler code`。这是 jar 的 bug，
     * 客户端改不了，但能决定断线之后怎么接：
     *
     * - 默认策略对媒体数据只重试 [DefaultLoadErrorHandlingPolicy.DEFAULT_MIN_LOADABLE_RETRY_COUNT]
     *   次（3 次），三次都撞在同一段就判 FATAL，播放页直接停住——这正是「网速可以但卡住」的真相；
     * - 这里提到 20 次、退避固定 500ms：每次断线都从已加载到的位置重新 open 续读，代价是
     *   崩一次卡半秒，但能一直播下去。
     *
     * 只挂在本地代理源上，普通 HTTP/HLS 源仍走 media3 默认策略。
     */
    private val localProxyRetryPolicy: LoadErrorHandlingPolicy =
        object : DefaultLoadErrorHandlingPolicy(20) {
            override fun getRetryDelayMsFor(
                loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
            ): Long {
                // ParserException：断线后 ExtractingLoadable 用「已消费字节数」续读，
                // 这个位置不对齐 mp4 的 stco chunk 起点（实测差 7KB~55KB），Mp4Extractor
                // 找不到 sample 边界必然再抛同一个异常。原地重试只会在同一错位点空转，
                // 直接放弃，交给 handleError 按 chunk 边界重新定位。
                if (loadErrorInfo.exception is ParserException) return C.TIME_UNSET
                return 500L
            }
        }

    /** 带宽计：仍保留给 media3 做码率估计，但不再驱动 UI 网速显示 */
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private val bandwidthListener = BandwidthMeter.EventListener { _, _, _ -> }

    var player: Player? = null
        private set

    /** 当前 EXO 播放器的可热切换缓冲 LoadControl（重建播放器时随之重建） */
    private var tieredLoadControl: TieredLoadControl? = null

    /** 当前 EXO 播放器的 TrackSelector（AAC 优先 / 隧道模式在播放中热改参数用） */
    private var trackSelectorRef: DefaultTrackSelector? = null

    /**
     * 输出选项（仿 fongmi ExoUtil.buildTrackSelector）：
     * AAC 优先 → preferredAudioMimeType(AAC)；隧道模式 → setTunnelingEnabled(true)。
     * 基于现有 Parameters 的 buildUpon 改，保留播放器已经算好的 viewport/设备约束。
     */
    private fun DefaultTrackSelector.Parameters.Builder.withOutputOptions(): DefaultTrackSelector.Parameters.Builder {
        val state = _state.value
        return setPreferredAudioMimeType(if (state.aacFirst) MimeTypes.AUDIO_AAC else null)
            .setTunnelingEnabled(state.tunnel)
    }

    /** 播放中改 AAC 优先 / 隧道模式：只重选轨道，不重建播放器（AAC 切换即时生效） */
    private fun applyTrackParameters() {
        val selector = trackSelectorRef ?: return
        selector.setParameters(selector.parameters.buildUpon().withOutputOptions().build())
    }

    private var appContext: Context? = null
    private var currentSpec: PlaySpec? = null
    private var retryCount = 0

    /** 本地代理源「续读错位」最多重定位几次；超了就走原有 m3u8/format=null 回退 */
    private const val MAX_PROXY_RESEK = 12

    /** 本地代理源 seek 合并窗口：窗口内的多次拖动只保留最后一次，避免连发请求打爆 jar */
    private const val PROXY_SEEK_GAP_MS = 1200L

    /**
     * 本地代理源「续读错位」重定位次数。
     * 独立于 [retryCount]，否则长片每断一次就吃掉 2 次额度，几次就走到错误页。
     */
    private var proxyReseekCount = 0

    /** 当前这一集的可跳过片段（站源下发，pipe：opening/middle/ending） */
    private var skipSegments: List<com.ican.tvplay.data.model.SkipSegment> = emptyList()

    /** 已自动跳过的中段片段（同一次播放内不重复提示/不重复 seek） */
    private val skippedMiddle = mutableSetOf<String>()

    /** 设置仓库（预加载/缓存开关都从这里读；拿不到就按「关闭」处理，绝不崩） */
    private fun settings(): com.ican.tvplay.data.SettingsRepository? =
        runCatching { (appContext as? TvPlayApplication)?.container?.settingsRepository }.getOrNull()

    /** 字幕字号倍率（持久化设置，绑定视图 / 修改时应用到 SubtitleView） */
    private var subtitleScale = 1.0f

    /** 字幕位置百分比（正数上移，0 为默认贴底） */
    private var subtitlePosition = 0f

    /** 字幕样式（跟随系统/自定义；对齐 fongmi SubtitleSetting） */
    private var subtitleStyle: SubtitleStyle = SubtitleStyle.DEFAULT

    /** 添加外挂字幕后，需要在 onTracksChanged 中强制选中该外挂字幕轨道 */
    private var pendingSelectExternalSubtitle = false

    /** MPV addSubtitle 的 native 结果不可靠：用来延迟校验文本轨是否真正出现 */
    private var mpvSubtitleVerifyToken = 0

    // ---- 对外状态 ----
    private var subtitleViewRef: SubtitleView? = null

    /** 播放前源类型探测任务：换源/切集时取消上一个，避免旧探测结果覆盖新播放 */
    private var probeJob: Job? = null
    private var startToken = 0

    /** 字幕偏移重载任务：+/- 连点时合并为一次重解析，避免反复 stop/prepare */
    private var offsetApplyJob: Job? = null

    /** fongmi 同款：只保存绑定的 PlayerView，Surface 全权交给 PlayerView 内部管理（绝不手动 setVideoSurface） */
    private var playerView: PlayerView? = null

    /** 跨站源场景下：提前 cache 的完整 Video 元数据（解决 VideoRepository 是单站点的 getVideo 查不到的问题） */
    data class CachedVideo(
        val video: Video,
        val siteKey: String,
        /** 跨站源来源站点与 jar 规格：播放页内延迟解析播放地址用（jar 扫码弹窗等交互需在播放页触发） */
        val site: com.ican.tvplay.data.remote.TvBoxSite? = null,
        val jarSpec: String = "",
        /** 这份详情是什么时候拉到的：只在「同一次点击链路」里当传参用，久了必须重拉（网盘 token 会过期） */
        val fetchedAt: Long = System.currentTimeMillis(),
    )
    var cachedVideo: CachedVideo? = null
        private set

    fun cacheVideo(video: Video, siteKey: String, site: com.ican.tvplay.data.remote.TvBoxSite? = null, jarSpec: String = "") {
        cachedVideo = CachedVideo(video, siteKey, site, jarSpec)
    }

    fun consumeCachedVideo(videoId: String): CachedVideo? {
        val c = cachedVideo
        return if (c != null && c.video.id == videoId) c else null
    }

    /** 详情在途请求去重：预取与播放页同时请求同一部剧时只发一次网络请求 */
    private val detailInflight = HashMap<String, kotlinx.coroutines.Deferred<Video?>>()
    private val detailScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO,
    )

    /**
     * 详情唯一入口：合并同 key 在途请求，请求结束即丢弃结果（不缓存）。
     * 对齐 fongmi：每次进详情都现拉，网盘源的分享 token 才会是新的。
     */
    suspend fun detailOnce(
        siteKey: String,
        videoId: String,
        fetch: suspend () -> Video?,
    ): Video? {
        val key = "$siteKey|$videoId"
        val deferred = synchronized(detailInflight) {
            detailInflight[key] ?: detailScope.async {
                runCatching { fetch() }.getOrNull()
            }.also { detailInflight[key] = it }
        }
        return try {
            deferred.await()
        } finally {
            synchronized(detailInflight) {
                if (detailInflight[key] === deferred) detailInflight.remove(key)
            }
        }
    }

    // ---- 后台续播 / 通知栏控制 / PiP ----

    /** 当前播放的剧集上下文：通知栏展示 + 上一集/下一集切换 + 后台片尾自动切集所需 */
    data class PlaybackContext(
        val video: Video,
        val lineFlag: String,
        val episodes: List<Episode>,
        val episodeIndex: Int,
        val openingMs: Long = 0L,
        val endingMs: Long = 0L,
        // 通知点击重建播放页时，解析 effect 会被存活守卫跳过；
        // 这些解析结果必须随上下文保留，否则音乐页/画质行会停在初始加载态。
        val artworkUrl: String = "",
        val lyricUrl: String = "",
        val audioOnlySource: Boolean = false,
        val explicitVideoSource: Boolean = false,
        val qualities: List<PlayQuality> = emptyList(),
        val qualityPosition: Int = 0,
    )

    private val _playbackContext = MutableStateFlow<PlaybackContext?>(null)
    val playbackContextFlow: StateFlow<PlaybackContext?> = _playbackContext.asStateFlow()
    var playbackContext: PlaybackContext?
        get() = _playbackContext.value
        set(value) { _playbackContext.value = value }

    /** 全屏播放中（MainActivity.onUserLeaveHint 判断是否自动进 PiP） */
    @Volatile
    var isFullscreen: Boolean = false

    private val _pipMode = MutableStateFlow(false)

    /** 画中画模式（MainActivity 回调更新，PlayerScreen 收集后切换为纯画面布局） */
    val pipMode: StateFlow<Boolean> = _pipMode.asStateFlow()
    fun setPipMode(inPip: Boolean) { _pipMode.value = inPip }

    private val _pipTransition = MutableStateFlow(false)

    /** 画中画进出过渡（含退出后的短暂保护期）：
     *  AppRoot 据此把根底色切成黑色并关闭导航圆角裁剪。
     *  退出小窗时系统先放大窗口、配置更新晚一帧，此时播放页仍按小窗尺寸布局，
     *  露出的根底色（浅色主题为白）会被看到，形成底部白色闪条。 */
    val pipTransition: StateFlow<Boolean> = _pipTransition.asStateFlow()
    fun setPipTransition(active: Boolean) { _pipTransition.value = active }

    private val _videoPresent = MutableStateFlow(false)

    /** 视频是否以铺满全屏/画中画的方式呈现（全屏播放 + PiP + 相关过渡期）。
     *  AppRoot 据此把根底色保持黑色：全屏/小窗下窗口底部最后约 1px 由根底色绘制，
     *  浅色主题为白，会露出一条白色细线。仅靠 pipTransition（进出过渡）覆盖不到
     *  稳态全屏，故单独上报。 */
    val videoPresent: StateFlow<Boolean> = _videoPresent.asStateFlow()
    fun setVideoPresent(active: Boolean) { _videoPresent.value = active }

    /** 通知栏点击 → 回到播放页（AppRoot 收集后导航） */
    data class OpenPlayerRequest(
        val token: Long,
        val videoId: String,
        val episodeIndex: Int,
        val flag: String,
    )

    private val _openPlayerRequest = MutableStateFlow<OpenPlayerRequest?>(null)
    val openPlayerRequest: StateFlow<OpenPlayerRequest?> = _openPlayerRequest.asStateFlow()

    /** 通知栏点击恢复播放页（从 playbackContext 取当前播放信息） */
    fun requestOpenPlayerFromContext() {
        val ctx = playbackContext
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.i(
                TAG,
                "MusicResume requestOpenPlayer ctx=${ctx?.video?.id}:${ctx?.episodeIndex}:${ctx?.lineFlag} " +
                    "alive=${isAlive()} pos=${currentPositionMs()}",
            )
        }
        if (ctx == null) return
        _openPlayerRequest.value = OpenPlayerRequest(
            token = System.currentTimeMillis(),
            videoId = ctx.video.id,
            episodeIndex = ctx.episodeIndex,
            flag = ctx.lineFlag,
        )
    }

    /**
     * 播放页 → 主页跨站源搜索：内置线路里没有这部片时，播放页只剩「返回」没有出路，
     * 由这里把片名交回主 Activity，AppRoot 收到后打开跨站源搜索页（站源选择不动）。
     */
    data class SearchRequest(val token: Long, val keyword: String)

    private val _searchRequest = MutableStateFlow<SearchRequest?>(null)
    val searchRequest: StateFlow<SearchRequest?> = _searchRequest.asStateFlow()

    fun requestSearch(keyword: String) {
        val key = keyword.trim()
        if (key.isEmpty()) return
        _searchRequest.value = SearchRequest(System.currentTimeMillis(), key)
    }

    /** player 实例变化钩子（PlaybackService 的 MediaSession 同步 setPlayer 用） */
    var onPlayerChanged: ((Player?) -> Unit)? = null

    /** 播放器是否存活（后台续播时 player 不为 null） */
    fun isAlive(): Boolean = player != null

    /** 页面存活时的切集导航（更新页面 episodeIndex 触发页面解析流）；null = 页面已退出，走后台直接解析 */
    var uiEpisodeNavigator: ((Int) -> Unit)? = null

    /** 页面返回导航：X 关闭画中画小窗后由 Activity 触发，退出播放页（App 保留在后台） */
    var uiExitNavigator: (() -> Unit)? = null
    fun requestExitPlayer() { uiExitNavigator?.invoke() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** 后台片尾自动切集防重（页面存活时由 PlayerScreen 的 autoNextArmed 负责） */
    private var autoNextFired = false

    /** 通知栏/后台切集：delta=+1 下一集，-1 上一集 */
    fun skipEpisode(delta: Int) {
        val ctx = playbackContext ?: return
        val target = ctx.episodeIndex + delta
        if (target !in ctx.episodes.indices) return
        val nav = uiEpisodeNavigator
        if (nav != null) {
            nav(target)
        } else {
            scope.launch { resolveAndStart(ctx, target) }
        }
    }

    /** 页面不在时的切集：直接解析并开播（无 UI 弹窗能力，扫码类站源后台切集不可用，可接受） */
    private suspend fun resolveAndStart(ctx: PlaybackContext, targetIndex: Int) {
        val app = appContext as? TvPlayApplication ?: return
        val container = app.container
        val episode = ctx.episodes.getOrNull(targetIndex) ?: return
        val source = try {
            val cached = cachedVideo?.takeIf { it.video.id == ctx.video.id }
            if (cached?.site != null) {
                container.spiderManager.resolvePlayUrl(
                    site = cached.site,
                    jarSpec = cached.jarSpec,
                    playUrl = episode.playUrl,
                    flag = ctx.lineFlag,
                )
            } else {
                container.videoRepository.resolvePlaySource(ctx.video, episode, ctx.lineFlag)
            }
        } catch (e: Exception) {
            Log.e(TAG, "background skipEpisode resolve failed", e)
            return
        }
        playbackContext = ctx.copy(episodeIndex = targetIndex)
        val act = appContext ?: return
        // 后台切集同样跳过片头
        start(
            act,
            PlaySpec(
                url = source.url,
                headers = source.headers,
                subs = source.subs,
                format = source.format.takeIf { it.isNotBlank() },
            ),
            startPositionMs = ctx.openingMs,
        )
        // 后台切集：把新集锚点写进历史（进度从 0 开始计）
        val dao = container.historyDao
        val index = targetIndex
        scope.launch {
            runCatching {
                dao.upsertKeepingCover(
                    HistoryEntity(
                        videoId = ctx.video.id,
                        title = ctx.video.title,
                        cover = ctx.video.cover,
                        categoryName = ctx.video.categoryName,
                        episodeIndex = index,
                        episodeTitle = episode.title,
                        positionMs = 0L,
                        durationMs = 0L,
                        updatedAt = System.currentTimeMillis(),
                        openingMs = ctx.openingMs,
                        endingMs = ctx.endingMs,
                        sourceKey = cachedVideo?.takeIf { it.video.id == ctx.video.id }?.siteKey ?: "",
                        sourceName = ctx.video.sourceName,
                        // 记下这次播放所在的接口配置：以后点这条历史要切回同一份配置
                        configUrl = container.settingsRepository.configUrl.value,
                    ),
                )
            }
        }
    }

    /** 后台进度持久化（PlaybackService 周期调用）：页面退出后进度不丢 */
    fun persistProgressIfNeeded() {
        val ctx = playbackContext ?: return
        val p = player ?: return
        val app = appContext as? TvPlayApplication ?: return
        val ep = ctx.episodes.getOrNull(ctx.episodeIndex) ?: return
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = if (p.duration != C.TIME_UNSET) p.duration.coerceAtLeast(0L) else 0L
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.i(
                TAG,
                "MusicResume persist ctx=${ctx.video.id}:${ctx.episodeIndex}:${ctx.lineFlag} pos=$pos dur=$dur",
            )
        }
        scope.launch {
            runCatching {
                app.container.historyDao.upsertKeepingCover(
                    HistoryEntity(
                        videoId = ctx.video.id,
                        title = ctx.video.title,
                        cover = ctx.video.cover,
                        categoryName = ctx.video.categoryName,
                        episodeIndex = ctx.episodeIndex,
                        episodeTitle = ep.title,
                        positionMs = pos,
                        durationMs = dur,
                        updatedAt = System.currentTimeMillis(),
                        openingMs = ctx.openingMs,
                        endingMs = ctx.endingMs,
                        sourceKey = cachedVideo?.takeIf { it.video.id == ctx.video.id }?.siteKey ?: "",
                        sourceName = ctx.video.sourceName,
                        // 记下这次播放所在的接口配置：以后点这条历史要切回同一份配置
                        configUrl = app.container.settingsRepository.configUrl.value,
                    ),
                )
            }
        }
    }


    /** 上一次已生效的预取预算依据（时长 / 预载秒数），只在变化时重算 */
    private var prefetchDurApplied: Long = -1L
    private var prefetchSecApplied: Int = -1

    /** 当前集磁盘预载的最近一次起点与参数：位置越过窗口一半/拖动/改设置时重建任务 */
    private var currentPreloadKey: String = ""
    private var currentPreloadPos: Long = 0L
    private var currentPreloadActive = false

    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (p.duration != C.TIME_UNSET) {
                _progress.value = ProgressState(
                    positionMs = p.currentPosition.coerceAtLeast(0L),
                    durationMs = p.duration.coerceAtLeast(0L),
                    bufferedMs = p.bufferedPosition.coerceAtLeast(0L),
                )
                // 网盘/代理源：把「预载时间」换算成段落盘的预取预算（仿 fongmi ExoDiskPreload 的 setDurationMs）；
                // 预载总开关关闭时传 0，立刻停掉预取。
                // 只在「时长或档位变化」时算一次，不必每 500ms 重算
                currentSpec?.takeIf { PlaybackCache.isLocalProxy(it.url) }?.let { spec ->
                    val master = settings()?.playerPreload?.value == true
                    val dur = p.duration.coerceAtLeast(0L)
                    val sec = if (master) {
                        settings()?.playerPreloadSeconds?.value ?: 0
                    } else {
                        0
                    }
                    if (dur > 0 && (dur != prefetchDurApplied || sec != prefetchSecApplied)) {
                        if (!master || sec <= 0) {
                            SegmentCache.stopPrefetch()
                            prefetchDurApplied = dur
                            prefetchSecApplied = sec
                            Log.d(TAG, "prefetch stopped (preload off)")
                        } else {
                            appContext?.let { ctx ->
                                val total = SegmentCache.totalBytes(ctx, spec.url)
                                if (total > 0) {
                                    SegmentCache.setPrefetchTarget(total, dur, sec)
                                    prefetchDurApplied = dur
                                    prefetchSecApplied = sec
                                    Log.d(TAG, "prefetch target ${sec}s total=$total dur=$dur")
                                }
                            }
                        }
                    }
                }
            }
            syncCurrentPreload(p)
            // 后台续播（页面已退出）时的片尾自动切下一集；页面存活时由 PlayerScreen 负责
            val ctx = playbackContext
            if (uiEpisodeNavigator == null && ctx != null && ctx.endingMs > 0 &&
                p.isPlaying && p.duration != C.TIME_UNSET &&
                ctx.endingMs + p.currentPosition >= p.duration && !autoNextFired
            ) {
                autoNextFired = true
                skipEpisode(+1)
            }
            // 中段（广告/前情提要）提示：进入片段区间就亮「跳过」按钮，离开区间/跳过一次后自动收起。
            // 只提示不自动跳：站源标注的区间不一定准，硬跳可能吃掉正片。
            if (skipSegments.isNotEmpty()) {
                val pos = p.currentPosition
                val active = skipSegments.firstOrNull {
                    it.isMiddle && it.contains(pos) && segmentKey(it) !in skippedMiddle
                }
                if (active != _state.value.middleSkip) {
                    _state.value = _state.value.copy(middleSkip = active)
                }
            }
            handler.postDelayed(this, 500L)
        }
    }

    /**
     * HDR 片源一律走 SurfaceView 直通：EXO 读到视频轨是 PQ/HLG 时把 forceSurface 置位，
     * PlayerScreen 据此换成 surface_view 布局，画面交给系统合成器直出，10bit/PQ 不再被应用内压成 SDR。
     * 粘滞：本次播放内保持，后续 tracks 抖动/清空不会来回切；换源/切集时重置。
     * MPV 内核没有 media3 Tracks（读不到色彩信息），走 mpv.conf 的 libplacebo 路径。
     */
    private fun markHdrSource(tracks: Tracks) {
        if (_state.value.forceSurface) return
        val color = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
            ?.let { group ->
                (0 until group.length).firstNotNullOfOrNull { i ->
                    group.getTrackFormat(i).colorInfo.takeIf { group.isTrackSelected(i) }
                }
            }
        val hdr = color != null && androidx.media3.common.ColorInfo.isTransferHdr(color)
        if (!hdr) return
        _state.value = _state.value.copy(forceSurface = true)
        Log.i(TAG, "hdr source detected, force SurfaceView passthrough")
    }

    /** 视频信息面板：EXO 实际启用的解码器名与丢帧数（MPV 内核没有这条回调，字段留空） */
    private var videoDecoderName: String? = null
    private var droppedVideoFrames = 0

    private val infoAnalytics = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
            decoderName: String,
            initializationDurationMs: Long,
        ) {
            videoDecoderName = decoderName
        }

        override fun onDroppedVideoFrames(
            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            droppedVideoFrames = droppedFrames
        }
    }

    /** c2.android./OMX.google. 是 AOSP 软解；c2.qti/c2.mtk/omx.qcom 等厂商前缀算硬解 */
    private fun isHardwareDecoder(name: String?): Boolean {
        val n = name?.lowercase() ?: return false
        if (n.startsWith("c2.android.") || n.startsWith("omx.google.")) return false
        if (n.contains(".sw.") || n.contains("software")) return false
        return n.startsWith("c2.") || n.startsWith("omx.")
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(playing = isPlaying)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            // 竖屏详情页顶部预览小窗跟随视频比例（fongmi onVideoSizeChanged → view.aspectRatio）
            val ratio = if (videoSize.width > 0 && videoSize.height > 0) {
                videoSize.width.toFloat() / videoSize.height
            } else 0f
            if (ratio > 0f) {
                _state.value = _state.value.copy(videoAspectRatio = ratio)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            Log.d(TAG, "onPlaybackStateChanged state=$playbackState")
            _state.value = _state.value.copy(
                buffering = playbackState == Player.STATE_BUFFERING,
                ready = playbackState >= Player.STATE_READY,
                // 播完态：竖屏要据此把画面换成「最后一帧静帧替身」，
                // 否则播完后 resize TextureView 会显示空缓冲（深蓝块）或旧矩阵旧缓冲（缩在左上角）
                ended = playbackState == Player.STATE_ENDED,
            )
        }

        override fun onTracksChanged(tracks: Tracks) {
            val codec = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                ?.let { g -> (0 until g.length).firstNotNullOfOrNull { i -> g.getTrackFormat(i).codecs } }
            Log.d(TAG, "onTracksChanged videoCodec=$codec")
            // 字幕轨道调试日志
            val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            textGroups.forEachIndexed { gi, g ->
                for (i in 0 until g.length) {
                    val fmt = g.getTrackFormat(i)
                    Log.d(TAG, "  textTrack[$gi][$i] label=${fmt.label} mime=${fmt.sampleMimeType} lang=${fmt.language} flags=${fmt.selectionFlags} selected=${g.isSelected}")
                }
            }
            // 添加外挂字幕后，强制选中 label 不为空的外挂字幕轨道（内嵌字幕 label 通常为 null）
            // 注意：onTracksChanged 可能在轨道清空时先触发一次，此时找不到外挂字幕，不能重置标志
            if (pendingSelectExternalSubtitle) {
                val p = player
                if (p != null) {
                    val extGroupIndex = textGroups.indexOfFirst { g ->
                        (0 until g.length).any { i -> g.getTrackFormat(i).label != null }
                    }
                    if (extGroupIndex >= 0) {
                        val g = textGroups[extGroupIndex]
                        val trackIndex = (0 until g.length).first { i -> g.getTrackFormat(i).label != null }
                        val builder = p.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            // 清掉内封 CEA/默认字幕轨 override，避免外挂轨已选中但渲染仍落到内封轨
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setOverrideForType(
                                TrackSelectionOverride(g.mediaTrackGroup, listOf(trackIndex))
                            )
                        p.trackSelectionParameters = builder.build()
                        pendingSelectExternalSubtitle = false
                        Log.d(TAG, "  force select external subtitle group=$extGroupIndex track=$trackIndex label=${g.getTrackFormat(trackIndex).label}")
                    } else {
                        Log.d(TAG, "  pendingSelectExternalSubtitle: no external subtitle track found yet, keep waiting")
                    }
                }
            }
            _state.value = _state.value.copy(
                audioTracks = collectOptions(tracks, C.TRACK_TYPE_AUDIO),
                textTracks = collectOptions(tracks, C.TRACK_TYPE_TEXT),
                textDisabled = player?.trackSelectionParameters?.disabledTrackTypes
                    ?.contains(C.TRACK_TYPE_TEXT) == true,
            )
            // 轨道出来才知道片源是不是 HDR：HDR 一律强制走 SurfaceView 直通
            markHdrSource(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "onPlayerError [retry=$retryCount]: ${error.errorCodeName}", error)
            PlaybackLog.record(TAG, "playerError code=${error.errorCodeName} retry=$retryCount url=${currentSpec?.url?.take(160)}")
            if (handleError(error)) {
                _state.value = _state.value.copy(error = null, errorAction = "", errorCode = 0)  // 重试成功后清掉错误提示
                return
            }
            // 错误归一化：文案 + 建议动作一起给 UI，错误页可以把动作做成按钮
            val guide = PlaybackErrorCatalog.guideOf(error)
            _state.value = _state.value.copy(
                error = guide.message,
                errorAction = if (guide.action == ErrorAction.NONE) "" else guide.action.label,
                errorCode = error.errorCode,
            )
        }
    }

    // ---- 生命周期 ----

    /** fongmi 同款视图绑定：PlayerView 内部自管 Surface 的创建/绑定/释放 */
    fun bindPlayerView(view: PlayerView) {
        playerView = view
        view.useController = false
        view.player = player
        hoistSubtitleView(view)
        attachSubtitleView(view.subtitleView)
        Log.d(TAG, "bindPlayerView view=$view player=$player")
    }

    /**
     * 字幕层上提：media3 1.11 的 exo_subtitles 挂在 AspectRatioFrameLayout（画面矩形）里，
     * FIT 模式下字幕被卡在画面内，上下黑边永远进不去（fongmi 的字幕是全屏可用的）。
     * 这里把 SubtitleView 从画面容器搬到 PlayerView 根 FrameLayout，字幕就铺满整个播放区，
     * 全屏时能落到底部黑边上。PlayerView 仍持有同一个 subtitleView 引用，字幕/样式/位置逻辑不变。
     */
    private fun hoistSubtitleView(view: PlayerView) {
        val sv = view.subtitleView ?: return
        val parent = sv.parent as? android.view.ViewGroup ?: return
        if (parent === view) return
        runCatching {
            parent.removeView(sv)
            view.addView(
                sv,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }.onFailure { Log.e(TAG, "hoistSubtitleView failed", it) }
    }

    /** 视图销毁时解绑（仅当是当前绑定的视图才清空，防止全屏/竖屏切换时误清新绑定） */
    fun unbindPlayerView(view: PlayerView) {
        if (playerView === view) {
            subtitleViewRef = null
            playerView = null
            view.player = null
            Log.d(TAG, "unbindPlayerView view=$view")
        }
    }

    /**
     * 切换线路/选集：立即停掉当前画面并进入加载态。
     *
     * 对齐 fongmi：详情页点线路 → seamless() → selectEpisode() → playEpisode() → host.stopPlaybackForRefresh()，
     * 即「先停当前播放，再解析新源」。本项目原来是解析完才换源，网盘类 jar 解析要秒级，
     * 期间旧画面继续播且无任何提示，看起来就像"点了没反应"。
     */
    fun beginSwitch() {
        probeJob?.cancel()
        offsetApplyJob?.cancel()
        startToken++          // 让在途的旧起播回调失效
        player?.stop()
        _state.value = _state.value.copy(
            switching = true,
            buffering = true,
            playing = false,
            error = null,
        )
    }

    /** 开始播放（或换源/换线路） */
    fun start(context: Context, spec: PlaySpec, startPositionMs: Long = 0L) {
        appContext = context.applicationContext
        probeJob?.cancel()
        offsetApplyJob?.cancel()
        val token = ++startToken
        currentSpec = spec
        retryCount = 0  // 新源重置错误计数
        proxyReseekCount = 0  // 新源重置「续读错位」重定位计数
        handler.removeCallbacks(seekPump)  // 丢弃上一集排队的 seek
        pendingSeekMs = -1L
        lastProxySeekMs = 0L
        // 新源重置视频信息面板的解码器/丢帧（上一集的解码器名不能留到新一集）
        videoDecoderName = null
        droppedVideoFrames = 0
        // 新源开播清除旧错误，并重置播放内的字幕偏移（偏移只对当前这一集有效，仿 fongmi）
        // isoSource 同步刷新：切到/切离 ISO 源时，播放内核弹窗里 EXO 的可用性要跟着变
        _state.value = _state.value.copy(
            error = null,
            errorCode = 0,
            subtitleOffsetMs = 0L,
            switching = false,
            // 新源重新判定：上个源的 HDR 粘滞标记不能带到这一集
            forceSurface = false,
            isoSource = isIsoUrl(spec.url),
        )
        // ISO 光盘镜像：EXO 无容器能力，自动切到自带 libmpv（libbluray/udf/iso9660 已编进 so）。
        // 仅改内存内核态，不写持久化设置；下次冷启动仍按用户设置的内核走。
        if (isIsoUrl(spec.url) && _state.value.kernel != Kernel.MPV &&
            runCatching { MpvPlayer.isAvailable() }.getOrDefault(false)
        ) {
            Log.i(TAG, "iso direct play, switch kernel to MPV: ${spec.url.substringBefore('?').take(120)}")
            setKernel(Kernel.MPV)
            startResolved(spec, startPositionMs)
            return
        }
        val inferred = spec.format ?: ContentTypeProbe.infer(spec.url)
        val needProbe = inferred == null && _state.value.kernel == Kernel.EXO &&
            (spec.url.startsWith("http://") || spec.url.startsWith("https://"))
        if (!needProbe) {
            startResolved(spec.copy(format = inferred), startPositionMs)
            return
        }
        // 未标注格式：先探测容器再起播，期间停掉旧画面并显示缓冲
        player?.stop()
        _state.value = _state.value.copy(buffering = true)
        probeJob = scope.launch {
            val format = withContext(Dispatchers.IO) {
                ContentTypeProbe.probe(spec.url, MediaItemFactory.checkUa(spec.headers))
            }
            if (token != startToken) return@launch
            startResolved(spec.copy(format = format), startPositionMs)
        }
    }

    /** 源类型已确定（或探测完成）后同步起播 */
    private fun startResolved(spec: PlaySpec, startPositionMs: Long) {
        currentSpec = spec
        try {
            val p = ensurePlayer()
            startInternal(p, spec, startPositionMs)
        } catch (t: Throwable) {
            // 流媒体模块缺失（ClassNotFound）、MediaSource 构造失败等同步异常一律转错误页，禁止闪退
            Log.e(TAG, "start fail url=${spec.url.take(120)}", t)
            notifyError(describeError(t))
        }
    }

    /** URL 后缀是否为光盘镜像 .iso（去掉 query/fragment 后小写判定，与 ContentTypeProbe 同口径） */
    private fun isIsoUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase(java.util.Locale.ROOT)
        return path.endsWith(".iso")
    }

    /** 字幕字号（0.5x - 4.0x）：实时应用到已绑定的 SubtitleView / MPV 字幕选项 */
    fun setSubtitleScale(scale: Float) {
        subtitleScale = scale.coerceIn(SUBTITLE_MIN_SCALE, SUBTITLE_MAX_SCALE)
        applySubtitleScale()
        applyMpvSubtitleOptions()
    }

    /** 字幕位置（-100% - +100%，正数上移）：EXO 用 SubtitleView，MPV 用 sub-pos */
    fun setSubtitlePosition(position: Float) {
        subtitlePosition = position.coerceIn(SUBTITLE_MIN_POSITION, SUBTITLE_MAX_POSITION)
        applySubtitlePosition()
        applyMpvSubtitleOptions()
    }

    private fun applySubtitleScale() {        val view = resolveSubtitleView()
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            val cues = player?.currentCues?.cues?.size ?: -1
            Log.d(TAG, "applySubtitleScale scale=$subtitleScale view=$view cues=$cues")
        }
        if (view == null) return
        // 之前只有 100% 时保留内嵌字号、非 100% 时禁用，导致「100% → 105%」反而变小
        // （ASS/SSA 内嵌字号往往比默认 fractional 字号大）。这里统一禁用内嵌字号，
        // 让所有比例都基于同一个基准字号缩放，保证调大就是变大、单调可预期。
        view.setApplyEmbeddedFontSizes(false)
        view.setFractionalTextSize(
            SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale,
        )
        view.invalidate()
    }

    private fun applySubtitlePosition() {
        val view = resolveSubtitleView()
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            Log.d(TAG, "applySubtitlePosition position=$subtitlePosition view=$view h=${view?.height}")
        }
        if (view == null) return
        // media3 的 bottomPaddingFraction 只对「没有自带 line/position」的字幕 cue 生效，
        // 站源下发的 ASS/SSA 字幕大多自带行位置，调了也纹丝不动。
        // 改为整体位移 SubtitleView：对文字/图形字幕都生效，且与字号缩放互相独立。
        val defaultFraction = SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
        view.setBottomPaddingFraction(defaultFraction)
        val height = view.height.toFloat()
        if (height <= 1f) return   // 布局还没完成，等 onLayoutChange 回调再应用
        // position: -100(贴底) ~ 0(默认) ~ +100(顶部)
        view.translationY = if (subtitlePosition >= 0f) {
            -(subtitlePosition / 100f) * height * (1f - defaultFraction)
        } else {
            -(subtitlePosition / 100f) * height * defaultFraction
        }
        view.invalidate()
    }

    /**
     * 字幕样式（对齐 fongmi SubtitleSetting.applyStyle）：
     * 跟随系统 = 读系统无障碍字幕样式；自定义 = 用我们的颜色/透明度。
     */
    fun setSubtitleStyle(style: SubtitleStyle) {
        subtitleStyle = style
        applySubtitleStyle()
    }

    private fun applySubtitleStyle() {
        val view = resolveSubtitleView() ?: return
        when (subtitleStyle.mode) {
            SubtitleStyle.MODE_SYSTEM -> {
                view.setApplyEmbeddedStyles(false)
                val manager = appContext?.getSystemService(Context.CAPTIONING_SERVICE)
                    as? android.view.accessibility.CaptioningManager
                val systemCaptionStyle = manager?.userStyle?.let {
                    androidx.media3.ui.CaptionStyleCompat.createFromCaptionStyle(it)
                }
                view.setStyle(
                    if (systemCaptionStyle != null) {
                        // 保留系统前景色/描边类型/描边色/字体；背景与窗口色强制透明，
                        // 不跟随系统无障碍字幕的底框
                        androidx.media3.ui.CaptionStyleCompat(
                            systemCaptionStyle.foregroundColor,
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                            systemCaptionStyle.edgeType,
                            systemCaptionStyle.edgeColor,
                            systemCaptionStyle.typeface,
                        )
                    } else {
                        androidx.media3.ui.CaptionStyleCompat.DEFAULT
                    },
                )
            }
            else -> {
                view.setApplyEmbeddedStyles(false)
                val s = subtitleStyle
                view.setStyle(
                    androidx.media3.ui.CaptionStyleCompat(
                        s.foreground,
                        s.background,
                        android.graphics.Color.TRANSPARENT,
                        s.edgeType,
                        s.edge,
                        null,
                    ),
                )
            }
        }
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            Log.d(TAG, "applySubtitleStyle mode=${subtitleStyle.mode} fg=${subtitleStyle.foreground} bg=${subtitleStyle.background} edgeType=${subtitleStyle.edgeType} edge=${subtitleStyle.edge}")
        }
        // 样式只影响颜色/描边/背景，字号与位置仍走既有逻辑
        applySubtitleScale()
        applySubtitlePosition()
        // media3 的 setStyle / setApplyEmbeddedStyles / setApplyEmbeddedFontSizes 只在下一次
        // setCues 时生效：不把当前 cue 重灌一遍，改颜色/透明度/背景要等下一句字幕才更新
        //（看起来就是「拖了不生效」），所以缩放后再灌一次当前 cue。
        player?.currentCues?.cues?.let { view.setCues(it) }
        view.invalidate()
    }

    /**
     * MPV 字幕样式：MPV 由 libmpv 直接渲染字幕，不走 media3 SubtitleView。
     * 当前 mpvplayer AAR 的 MpvSubtitleOptions 只暴露 sub-pos/sub-scale：
     * sub-pos 100=底部默认，0=顶部；我们的 position 正数上移，所以映射为 100-position。
     */
    private fun buildMpvSubtitleOptions(): androidx.media3.mpvplayer.MpvSubtitleOptions {
        val mpvPos = (100f - subtitlePosition).coerceIn(0f, 100f)
        // 固定使用字幕原始样式（ASS 内嵌字体/样式），只暴露 sub-pos/sub-scale 调整。
        return androidx.media3.mpvplayer.MpvSubtitleOptions.Builder()
            .setPosition(mpvPos.toDouble())
            .setScale(subtitleScale.toDouble())
            .build()
    }

    private fun applyMpvSubtitleOptions() {
        val p = player as? MpvPlayer ?: return
        runCatching { p.setSubtitleOptions(buildMpvSubtitleOptions()) }
            .onFailure { Log.e(TAG, "applyMpvSubtitleOptions failed", it) }
    }

    /** 获取当前绑定的 SubtitleView，若引用丢失则尝试从 PlayerView 重新取 */
    private fun resolveSubtitleView(): SubtitleView? {
        subtitleViewRef?.let { return it }
        val pv = playerView ?: return null
        val sv = pv.subtitleView
        if (sv != null) {
            subtitleViewRef = sv
            applySubtitleScale()
            applySubtitlePosition()
        }
        return sv
    }

    /** 绑定 PlayerView 内部的 SubtitleView，并立即应用字幕样式/字号/位置 */
    private fun attachSubtitleView(view: SubtitleView?) {
        if (subtitleViewRef !== view) {
            subtitleViewRef = view
        }
        if (view != null) {
            ensureSubtitleLayoutListener(view)
            applySubtitleStyle()
        }
    }

    /** SubtitleView 尺寸变化（首帧布局/旋转/进出全屏）后重算字幕位移，高度为 0 时无法换算 */
    private var layoutListenerView: SubtitleView? = null
    private val subtitleLayoutListener = android.view.View.OnLayoutChangeListener {
        _, _, _, _, _, _, _, _, _ -> applySubtitlePosition()
    }

    private fun ensureSubtitleLayoutListener(view: SubtitleView) {
        if (layoutListenerView === view) return
        layoutListenerView?.removeOnLayoutChangeListener(subtitleLayoutListener)
        view.addOnLayoutChangeListener(subtitleLayoutListener)
        layoutListenerView = view
    }

    /** 外挂字幕时间偏移（ms）：重新解析字幕并保持当前播放位置 */
    fun setSubtitleOffset(offsetMs: Long) {
        val value = offsetMs.coerceIn(-SUBTITLE_OFFSET_MAX_MS, SUBTITLE_OFFSET_MAX_MS)
        if (_state.value.subtitleOffsetMs == value) return
        _state.value = _state.value.copy(subtitleOffsetMs = value)
        // 连点 +/- 时只重解析一次：延迟合并，期间只更新状态供 UI 显示
        offsetApplyJob?.cancel()
        offsetApplyJob = scope.launch {
            delay(400)
            val spec = currentSpec ?: return@launch
            if (spec.subs.isEmpty()) return@launch   // 内置字幕轨道无法在解析阶段平移
            val p = player ?: return@launch
            val wasPlaying = p.playWhenReady
            startInternal(p, spec, p.currentPosition)
            if (!wasPlaying) p.pause()   // 调偏移前处于暂停时，重载后保持暂停
        }
    }

    /**
     * 播放页解析阶段（spider playerContent / jx 二次解析）致命错误上报：转错误页提示而不是崩溃。
     *
     * @param action 建议动作（[ErrorAction.label]）。传空串表示不给建议——站源自己回了原因
     *   （如「夸克盘容量不足」）时用这一档：原因已经说清该怎么处理，再叠一句「换线路」
     *   反而是错的（同站源的其它线路往往共用同一个网盘账号，换了也白换）。
     */
    fun notifyError(message: String, action: String = ErrorAction.SWITCH_LINE.label) {
        Log.e(TAG, "notifyError: $message action=$action")
        PlaybackLog.record(TAG, "notifyError $message action=$action")
        // 默认建议换线路（解析失败基本都是「这个地址/线路不通」）
        // buffering 必须一起清：解析在 ready 之前就失败了，转圈会一直挂着，
        // 表现就是「0 KB/s 转个不停」把错误文案压在下面（对齐 showUnsupported 的做法）
        _state.value = _state.value.copy(
            buffering = false,
            error = message,
            errorAction = action,
            switching = false,
        )
    }

    /**
     * 换片（进新的详情页 / 自动换站源）时把画面比例退回 16:9 默认值。
     *
     * 播放器实例是全局复用的，videoAspectRatio 会留着上一部片的尺寸；
     * 新片首帧解码出 VideoSize 之前，竖屏预览小窗会先按上一部片的高度显示，
     * 等 onVideoSizeChanged 再动画变过去（观感就是「先显示上一部片的高度」）。
     * 只有换片要重置：同一部片切集/切线路/切画质属于同一画面尺寸，不重置以免闪一下。
     */
    fun resetVideoAspectRatio() {
        if (_state.value.videoAspectRatio == DEFAULT_VIDEO_ASPECT_RATIO) return
        _state.value = _state.value.copy(videoAspectRatio = DEFAULT_VIDEO_ASPECT_RATIO)
    }

    /**
     * 只支持 BT/磁力协议的播放地址（magnet:/ed2k:/thunder:）：
     * 本机没有 BT 引擎，交给 MPV 只会黑屏，这里停掉当前播放并进入静态提示态。
     * 与 [notifyError] 的区别是不留 buffering/switching，避免提示上还叠着一个转圈；
     * error 里也写上原因，供「已有影片信息」的兜底错误页复用。
     */
    fun showUnsupported(message: String) {
        Log.w(TAG, "showUnsupported: $message")
        probeJob?.cancel()
        offsetApplyJob?.cancel()
        startToken++
        player?.stop()
        _state.value = _state.value.copy(
            playing = false,
            buffering = false,
            switching = false,
            ready = false,
            error = message,
            errorAction = "",
            middleSkip = null,
        )
    }

    /**
     * 清除错误状态（不清播放）：用于丢弃「已被替换的旧源」迟到的错误事件。
     * 旧源（如秒判失败的死代理地址）的错误到达时新源往往已在正常播放，
     * 若不丢弃会把正在播放的好源切走，并引发换线/换站循环。
     */
    fun clearError() {
        if (_state.value.error != null || _state.value.errorAction.isNotEmpty()) {
            _state.value = _state.value.copy(error = null, errorAction = "", errorCode = 0)
        }
    }

    /** 退出播放页但继续后台播放（保活开关开启）：解绑视图，播放器保持，转交前台服务 */
    fun detachForBackground() {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.i(
                TAG,
                "MusicResume detachForBackground ctx=${playbackContext?.video?.id}:${playbackContext?.episodeIndex}:${playbackContext?.lineFlag} " +
                    "pos=${currentPositionMs()} duration=${durationMs()}",
            )
        }
        playerView?.let { it.player = null }
        playerView = null
    }

    /** 退出播放页时释放 */
    fun release() {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            android.util.Log.i(
                TAG,
                "MusicResume release ctx=${playbackContext?.video?.id}:${playbackContext?.episodeIndex}:${playbackContext?.lineFlag} " +
                    "pos=${currentPositionMs()} duration=${durationMs()} " +
                    "stack=${android.util.Log.getStackTraceString(Throwable())}",
            )
        }
        probeJob?.cancel()
        probeJob = null
        offsetApplyJob?.cancel()
        offsetApplyJob = null
        startToken++
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(seekPump)
        pendingSeekMs = -1L
        // 退出播放：停预加载（缓存实例保留，下次进播放页直接命中已缓存片段）
        cancelPreload()
        stopCurrentPreload()
        // 预加载解析出来的下一集地址一并丢弃：退出后可能换片/换线路，留着只会占着一条过期直链
        PlaySourceCache.clear()
        skippedMiddle.clear()
        skipSegments = emptyList()
        bandwidthMeter?.removeEventListener(bandwidthListener)
        bandwidthMeter = null
        playerView?.player = null
        playerView = null
        player?.run {
            stop()          // 先 stop 释放媒体源，再 release
            removeListener(listener)
            release()
        }
        player = null
        tieredLoadControl = null
        currentSpec = null
        // 播放器已释放，此时才安全按「设置里的新缓存上限」重建实例：
        // 用户改完档位当场没生效的，会在这里落到下一次播放
        appContext?.let { ctx -> settings()?.let { s -> PlaybackCache.onLimitChanged(ctx, s.playerCacheMb.value) } }
        appContext = null
        playbackContext = null
        autoNextFired = false
        onPlayerChanged?.invoke(null)
        _state.value = _state.value.copy(
            ready = false, playing = false, buffering = false, switching = false,
            audioTracks = emptyList(), textTracks = emptyList(),
            subtitleOffsetMs = 0L, error = null, errorAction = "", errorCode = 0, middleSkip = null,
        )
        _progress.value = ProgressState()
    }

    /** 后台：暂停并释放音频焦点（不销毁 player，页面回来还能恢复） */
    fun onPause() {
        player?.pause()
        player?.playWhenReady = false
    }

    /** 前台：恢复播放 */
    fun onResume() {
        player?.playWhenReady = true
        player?.play()
    }

    // ---- 播放控制 ----

    /**
     * 暂停当前集（不改 playWhenReady 之外的东西，不释放音频焦点）：
     * 片尾自动跳集时用它把画面停在片尾点，紧接着 [start] 换源会显式 play() 恢复播放。
     */
    fun pause() {
        player?.pause()
    }

    fun playPause() {
        player?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    /** 直接从 player 读当前位置（不依赖 state，避免 release 重置后读到 0） */
    fun currentPositionMs(): Long = player?.currentPosition?.coerceAtLeast(0L) ?: 0L

    /** 直接从 player 读总时长 */
    fun durationMs(): Long = player?.let { if (it.duration != C.TIME_UNSET) it.duration.coerceAtLeast(0L) else 0L } ?: 0L

    /** 当前播放地址（进度条据此查段落盘已缓存区间） */
    fun currentUrl(): String? = currentSpec?.url

    /**
     * 当前播放源是否走本机代理（jar 的 `/proxy/play/…`）。
     *
     * 这类地址**有状态**：jar 的 proxy 按「最近一次 playerContent 给的分享」出数据，URL 本身不带文件身份。
     * 所以「提前解析下一集」会顺手把代理内部指向改成 N+1，之后当前这集任何一次 Range 重连
     * （拖动 seek、断线重试）都会拿回下一集的数据：播放器按 N 的时间轴去解，表现为长时间缓冲，
     * 出画后进度条还在原位、内容却变成了下一集。调用方据此跳过预解析。
     */
    fun isCurrentSourceLocalProxy(): Boolean =
        currentSpec?.let { PlaybackCache.isLocalProxy(it.url) } == true

    fun seekTo(positionMs: Long) {
        val dur = durationMs().takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, dur)
        val p = player ?: return
        val isProxy = currentSpec?.let { PlaybackCache.isLocalProxy(it.url) } == true
        if (!isProxy) {
            p.seekTo(target)
            return
        }
        // 本地代理源：jar 的 /proxy/play/ 每次 Range 请求都要重新 sharepage/save，
        // 连发会返回残缺数据（实测 read=0/1/63 字节就 EOF，随后 moov 解析出垃圾偏移）。
        // 这里把 1.2s 内的多次 seek 合并成最后一次，保证每个请求都能独占代理。
        val now = android.os.SystemClock.elapsedRealtime()
        val since = now - lastProxySeekMs
        if (since >= PROXY_SEEK_GAP_MS) {
            lastProxySeekMs = now
            pendingSeekMs = -1L
            p.seekTo(target)
        } else {
            pendingSeekMs = target
            handler.removeCallbacks(seekPump)
            handler.postDelayed(seekPump, PROXY_SEEK_GAP_MS - since)
            Log.d(TAG, "proxy seek queued target=$target wait=${PROXY_SEEK_GAP_MS - since}ms")
        }
    }

    /** 节流队列里待执行的那一次 seek；<0 表示没有 */
    private var pendingSeekMs = -1L
    private var lastProxySeekMs = 0L

    private val seekPump = Runnable {
        val target = pendingSeekMs
        if (target < 0L) return@Runnable
        pendingSeekMs = -1L
        lastProxySeekMs = android.os.SystemClock.elapsedRealtime()
        player?.seekTo(target)
    }

    fun setSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(speed = speed)
    }

    fun setScaleMode(mode: ScaleMode) {
        _state.value = _state.value.copy(scaleMode = mode)
    }

    /** 当前播放信息（「其他」外部播放器跳转用，仿 fongmi PlaybackIntent.choose 的入参） */
    data class ExternalPlayInfo(
        val url: String,
        val headers: Map<String, String>,
        val positionMs: Long,
        val title: String,
    )

    fun externalPlayInfo(): ExternalPlayInfo? {
        val spec = currentSpec ?: return null
        if (spec.url.isBlank()) return null
        return ExternalPlayInfo(
            url = spec.url,
            headers = spec.headers,
            positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L,
            title = playbackContext?.video?.title ?: "",
        )
    }

    // ---- 内核 / 解码 / 缓冲（需重建播放器） ----

    fun setKernel(kernel: Kernel) {
        if (_state.value.kernel == kernel) return
        _state.value = _state.value.copy(kernel = kernel)
        rebuild()
    }

    fun setDecode(decode: Decode) {
        if (_state.value.decode == decode) return
        _state.value = _state.value.copy(decode = decode)
        rebuild()
    }

    /**
     * AAC 音轨优先（仿 fongmi ExoUtil.buildTrackSelector 的 preferredAudioMimeType）：
     * 只改 TrackSelector 参数重选轨道，播放不中断；MPV 内核忽略（MPV 侧没有等价开关）。
     */
    fun setAacFirst(enabled: Boolean) {
        if (_state.value.aacFirst == enabled) return
        _state.value = _state.value.copy(aacFirst = enabled)
        applyTrackParameters()
    }

    /**
     * 隧道模式（仿 fongmi tunnel + tunnelingEnabled）：tunneled 播放要重建渲染管线，
     * 走 rebuild()（重建后从原位置继续）；MPV 内核忽略。
     */
    fun setTunnel(enabled: Boolean) {
        if (_state.value.tunnel == enabled) return
        _state.value = _state.value.copy(tunnel = enabled)
        if (_state.value.kernel == Kernel.EXO) {
            if (player == null) return   // 还没建播放器：下次 buildExoPlayer 自然带上
            rebuild()
        }
    }

    fun setBufferTier(tier: BufferTier) {
        if (_state.value.bufferTier == tier) return
        _state.value = _state.value.copy(bufferTier = tier)
        // 热切换缓冲档位：只替换 LoadControl 的缓冲时长策略，绝不重建播放器——
        // 播放不暂停、已缓冲数据不重置；播放头消耗到切换时的缓冲边缘后才按新档位继续缓冲。
        // MPV 内核没有 LoadControl 概念，档位在下次构建播放器时自然生效。
        val p = player
        val lc = tieredLoadControl
        if (p is ExoPlayer && lc != null) {
            val remainingUs = (p.bufferedPosition - p.currentPosition).coerceAtLeast(0L) * 1000L
            lc.setTier(tier, remainingUs)
        }
    }

    // ---- 轨道 ----

    fun selectTrack(option: TrackOption?, trackType: @C.TrackType Int) {
        val p = player ?: return
        val builder = p.trackSelectionParameters.buildUpon()
        if (trackType == C.TRACK_TYPE_TEXT) {
            // option=null 表示关闭字幕
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, option == null)
            _state.value = _state.value.copy(textDisabled = option == null)
        }
        if (option != null) {
            val tracks = p.currentTracks
            val group = tracks.groups.getOrNull(option.groupIndex) ?: return
            if (trackType == C.TRACK_TYPE_TEXT) {
                // 手动选择外挂/内封字幕前清掉旧文本轨 override，避免多文本轨同时被选中
                builder.clearOverridesOfType(trackType)
            }
            builder.setOverrideForType(
                TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)),
            )
        } else {
            builder.clearOverridesOfType(trackType)
        }
        p.trackSelectionParameters = builder.build()
        listener.onTracksChanged(p.currentTracks)
    }

    /** 动态添加外挂字幕：content:// 先落成缓存文件；MPV 直接 addSubtitle，EXO 重建 MediaItem 保持当前播放位置 */
    fun addSubtitle(sub: SubItem) {
        val spec = currentSpec ?: return
        val p = player ?: return
        val pos = p.currentPosition
        val resolved = resolveExternalSubtitle(sub)
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            Log.d(TAG, "addSubtitle url=${sub.url} resolved=${resolved.url} pos=$pos mime=${resolved.mimeType} kernel=${_state.value.kernel}")
        }
        val newSpec = spec.copy(subs = spec.subs.filterNot { it.url == sub.url || it.url == resolved.url } + resolved)
        currentSpec = newSpec
        // 选择/导入字幕后确保文本轨道未被禁用（否则 override 选中也不会出字幕）
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        _state.value = _state.value.copy(textDisabled = false)
        pendingSelectExternalSubtitle = true

        // fongmi MpvPlayerEngine.addSubtitle：MPV 播放中直接挂载外挂字幕，不重建视频源。
        // 只有 direct add 失败（idle/ended/native 拒绝）时才回退到重建 MediaItem。
        if (p is MpvPlayer && p.currentMediaItem != null &&
            p.playbackState != Player.STATE_IDLE && p.playbackState != Player.STATE_ENDED
        ) {
            val added = runCatching { p.addSubtitle(MediaItemFactory.buildMpvSubConfig(resolved)) }
                .onFailure { Log.e(TAG, "mpv direct addSubtitle failed ${resolved.url}", it) }
                .getOrDefault(false)
            if (added) {
                Log.d(TAG, "mpv direct addSubtitle ok ${resolved.url}")
                applyMpvSubtitleOptions()
                // mpvplayer 的 addSubtitle 在 active file 分支会吞掉 native false 仍返回 true；
                // 延迟校验文本轨真的出现，否则回退重建（已用 file:// 缓存，位置由 startInternal 恢复）。
                val verifyToken = ++mpvSubtitleVerifyToken
                handler.postDelayed({
                    if (verifyToken != mpvSubtitleVerifyToken) return@postDelayed
                    val cur = player as? MpvPlayer ?: return@postDelayed
                    val hasExternalTrack = cur.currentTracks.groups.any { g ->
                        g.type == C.TRACK_TYPE_TEXT &&
                            (0 until g.length).any { i -> g.getTrackFormat(i).label == resolved.name }
                    }
                    if (!hasExternalTrack) {
                        Log.w(TAG, "mpv direct addSubtitle no text track, fallback rebuild ${resolved.url}")
                        startInternal(cur, currentSpec ?: newSpec, cur.currentPosition)
                    }
                }, 800L)
                return
            }
            Log.w(TAG, "mpv direct addSubtitle rejected, fallback to rebuild ${resolved.url}")
        }
        startInternal(p, newSpec, pos)
    }

    /**
     * SAF content:// 字幕对 EXO/MPV 都不稳定：EXO 可能被默认 UA 的 HttpDataSource 当成 http 打开，
     * MPV native 也读不了 content 协议。导入时复制到 app cache，后续切内核/重载都用 file://，无需重新导入。
     */
    private fun resolveExternalSubtitle(sub: SubItem): SubItem {
        val uri = android.net.Uri.parse(sub.url)
        if (uri.scheme != "content") return sub
        val ctx = appContext ?: return sub
        return runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching sub
            val lowerName = sub.name.lowercase()
            val ext = when {
                sub.mimeType == MimeTypes.TEXT_SSA || lowerName.endsWith(".ass") || lowerName.endsWith(".ssa") -> ".ass"
                sub.mimeType == MimeTypes.TEXT_VTT || lowerName.endsWith(".vtt") -> ".vtt"
                sub.mimeType == MimeTypes.APPLICATION_TTML || lowerName.endsWith(".ttml") || lowerName.endsWith(".xml") -> ".ttml"
                else -> ".srt"
            }
            val dir = java.io.File(ctx.cacheDir, "subtitles").apply { mkdirs() }
            // 文件名别带前导 '-'（hashCode 可能为负），避免 mpv/libass 对路径参数解析边界情况
            val file = java.io.File(dir, "${Integer.toHexString(sub.url.hashCode())}$ext")
            file.writeBytes(bytes)
            sub.copy(
                url = android.net.Uri.fromFile(file).toString(),
                mimeType = sub.mimeType ?: MediaItemFactory.guessSubtitleMime(file.name),
            )
        }.onSuccess {
            Log.d(TAG, "resolveExternalSubtitle ${sub.url} -> ${it.url}")
        }.onFailure {
            Log.e(TAG, "resolveExternalSubtitle failed ${sub.url}", it)
        }.getOrDefault(sub)
    }

    // ---- 内部实现 ----

    private fun ensurePlayer(): Player {
        player?.let { return it }
        val ctx = appContext ?: error("Players.start() 未先调用")
        val p = buildPlayer(ctx, _state.value.kernel, _state.value.decode, _state.value.bufferTier)
        player = p
        handler.post(ticker)
        onPlayerChanged?.invoke(p)
        // 创建新 player 后重新绑定到已保存的 PlayerView（PlayerView 内部自管 surface）
        playerView?.let { pv ->
            Log.d(TAG, "ensurePlayer re-bind playerView=$pv")
            pv.player = p
        }
        return p
    }

    /** 仿 fongmi PlayerEngineFactory + ExoUtil.buildPlayer：按内核创建 ExoPlayer 或 MpvPlayer */
    private fun buildPlayer(ctx: Context, kernel: Kernel, decode: Decode, tier: BufferTier): Player {
        if (kernel == Kernel.MPV) {
            // libmpv so 仅 arm64-v8a / armeabi-v7a；不可用（x86 模拟器等）自动回退 EXO
            val available = runCatching { MpvPlayer.isAvailable() }.getOrDefault(false)
            if (!available) {
                Log.w(TAG, "MPV not available, fallback to EXO")
                _state.value = _state.value.copy(kernel = Kernel.EXO)
            } else {
                // fongmi PlayerEngine.HARD/SOFT → mpv hwdec（C.DECODE_HARDWARE=1 / DECODE_SOFTWARE=0，官方 C 无常量，直接传值）
                val mpvDecode = if (decode == Decode.SOFT) 0 else 1
                return try {
                    val config = buildMpvConfig(ctx, tier)
                    MpvPlayer.Builder(ctx).setDecode(mpvDecode).setConfig(config).build().apply {
                        addListener(listener)
                        setPlaybackSpeed(_state.value.speed)
                        setSubtitleOptions(buildMpvSubtitleOptions())
                        playWhenReady = true
                    }
                } catch (t: Throwable) {
                    // MPV native 初始化失败（如缺少配置目录/证书等），回退 EXO 避免闪退
                    Log.e(TAG, "MPV build failed, fallback to EXO", t)
                    _state.value = _state.value.copy(kernel = Kernel.EXO)
                    buildExoPlayer(ctx, decode, tier)
                }
            }
        }
        return buildExoPlayer(ctx, decode, tier)
    }

    /**
     * 构建 MpvPlayerConfig（fongmi MpvUtil.buildConfig 简化版）：
     * 配置目录（mpv.conf 读取）+ shader 缓存 + Android 默认选项，
     * 缺少这些配置时 MPV native 初始化可能崩溃。
     */
    private fun buildMpvConfig(ctx: Context, tier: BufferTier): androidx.media3.mpvplayer.MpvPlayerConfig {
        val mpvDir = java.io.File(ctx.filesDir, "mpv").apply { mkdirs() }
        val mpvCacheDir = java.io.File(ctx.cacheDir, "mpv").apply { mkdirs() }
        // fongmi MpvUtil.buildConfig 同款：指定 CA 证书包，mpv(curl) 拉流 TLS 校验必需，
        // 否则报 "TLS certificate verification failed" 所有 https 分片打不开
        val caFile = java.io.File(ctx.filesDir, "cacert.pem")
        // MPV 没有 LoadControl，用 demuxer 缓存字节数模拟档位（forward / back 随档位倍增）。
        // 字节值与 EXO 播放器按轨道推算的默认预算（约 137MB）同量级，高码率时 demuxer 缓存不会爆内存。
        val forwardBytes = (64L * 1024 * 1024 * tier.multiplier).toString()
        val backBytes = (32L * 1024 * 1024 * tier.multiplier).toString()
        // mpv.conf 只在 native 初始化时读取，必须在 builder.build() 之前写好，晚写等于不生效；
        // 每次覆盖写，仅 [hdr] 条件 profile；写失败只告警，不阻断后续 builder 构建
        // auto_profiles 条件里属性名含 "/" 不能直接写进 Lua 表达式，必须用脚本注入的全局 get("…") 取值；判 pq/hlg/smpte2084 三种 HDR 取值
        // 运行时读 Display.getHdrCapabilities()：HDR10 支持且 maxLuminance(API 34+) 可用 → HDR 分支
        // 写 target-peak=<nits> + target-colorspace-hint=yes 直通；不支持 HDR → 降级 SDR：交给
        // libmpv(gpu-next/libplacebo) 做 HDR→SDR tone mapping，target-peak 抬到 1000 避免高光过早压缩、整体压暗。
        val (supportsHdr10, hdrPeakNits, hdrReady) = runCatching {
            val dm = ctx.getSystemService(android.hardware.display.DisplayManager::class.java)
            val display = dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val caps = display?.hdrCapabilities
            val hdrTypes = caps?.supportedHdrTypes
            val h10 = hdrTypes?.contains(android.view.Display.HdrCapabilities.HDR_TYPE_HDR10) == true
            val maxLum = if (android.os.Build.VERSION.SDK_INT >= 34) caps?.desiredMaxLuminance ?: -1f else -1f
            // 峰值下限抬到 1000、上限不设：本机上报 420 偏低导致偏暗，保留动态读取但抬下限；读不到/异常仍兜底 1000
            val peak = if (maxLum > 0f) maxLum.roundToInt().coerceAtLeast(1000) else 1000
            Triple(h10, peak, h10)
        }.getOrDefault(Triple(false, 1000, false))
        val mpvConf = if (hdrReady) {
            "[hdr]\n" +
                "profile-cond=get(\"video-params/gamma\") == \"pq\" or get(\"video-params/gamma\") == \"hlg\" or get(\"video-params/gamma\") == \"smpte2084\"\n" +
                "profile-restore=copy\n" +
                "target-colorspace-hint=yes\n" +
                "target-peak=$hdrPeakNits\n"
        } else {
            // 屏幕不支持 HDR：HDR 片源在 libmpv 内部 tone map 成 SDR。对标 fongmi 的关键差异——
            // 不再硬写 target-prim/target-trc（交给 libplacebo 按 surface 自动选，原来写 srgb 等于再压一档），
            // target-peak 从 200 抬到 1000（tone map 的目标峰值越低，高光越早被压、整幅越暗）。
            // bt.2446a 是 gpu-next 默认参考曲线，显式写死避免 libmpv 版本差异带来的默认值漂移。
            "[hdr]\n" +
                "profile-cond=get(\"video-params/gamma\") == \"pq\" or get(\"video-params/gamma\") == \"hlg\" or get(\"video-params/gamma\") == \"smpte2084\"\n" +
                "profile-restore=copy\n" +
                "tone-mapping=bt.2446a\n" +
                "hdr-compute-peak=yes\n" +
                "target-peak=1000\n"
        }
        try {
            java.io.File(mpvDir, "mpv.conf").writeText(mpvConf, java.nio.charset.StandardCharsets.UTF_8)
        } catch (t: Throwable) {
            Log.w(TAG, "write mpv.conf failed", t)
        }
        Log.i(TAG, "hdr display: hdr10=$supportsHdr10 peak=$hdrPeakNits mode=${if (hdrReady) "hdr" else "sdr"}")
        val builder = androidx.media3.mpvplayer.MpvPlayerConfig.Builder()
            .addConfigDirectory(mpvDir)
            .addTlsCaFileFromAsset(ctx, "cacert.pem", caFile)
            .addPreInitStringOption("demuxer-max-bytes", forwardBytes)
            .addPreInitStringOption("demuxer-max-back-bytes", backBytes)
            // HDR：不用 pre-init 强行 tone map（那会把 HDR 一律压成 SDR，也会让 PQ 数据被当 SDR 渲染而偏暗），
            // 改为按内容条件启用 surface 色彩空间下发：只有 video-params/gamma 为 pq/hlg/smpte2084 时才套 [hdr] profile，
            // SDR（bt1886/bt709）不命中 profile 因此不会被系统当 PQ 解释（修 1.0.170 的过曝）；tone mapping 交给 libmpv 默认
            // mpv 日志落 filesDir/mpv/mpv.log（绝对路径，便于 adb pull 验证 HDR 路径）；
            // 本版 libmpv 无 log-level 选项，日志级别走原生 msg-level
            .addPreInitStringOption("log-file", java.io.File(mpvDir, "mpv.log").absolutePath)
            .addPreInitStringOption("msg-level", "all=info")
            .addAndroidSubtitleOptions(ctx, buildMpvSubtitleOptions())
            .addAndroidDefaults(
                androidx.media3.mpvplayer.MpvAndroidOptions.Builder()
                    .setShaderCacheDirectory(mpvCacheDir)
                    .setAudioPassthroughEnabled(false)
                    .setVulkanEnabled(true)
                    .setGpuNextEnabled(true)
                    .build(),
            )
        // 预载总开关开启时，按 fongmi MpvUtil.addDiskCacheOptions 给 MPV 挂磁盘缓存（时长 = 预载时间）
        if (settings()?.playerPreload?.value == true) {
            val sec = settings()?.playerPreloadSeconds?.value ?: 0
            if (sec > 0) builder.addDiskCacheOptions(mpvCacheDir, sec)
        }
        return builder.build()
    }

    /** 仿 fongmi ExoUtil.buildPlayer/buildLoadControl/buildRenderersFactory 的官方 media3 等价实现 */
    private fun buildExoPlayer(ctx: Context, decode: Decode, tier: BufferTier): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(ctx)
            .setEnableDecoderFallback(true)
            // 解码器预热（仿 fongmi ExoUtil.buildRenderersFactory 的同名开关）：
            // 起播前把 MediaCodec 实例先建好，省掉首帧前的解码器初始化等待；设置里可关。
            .experimentalSetEnableMediaCodecVideoRendererPrewarming(
                // 对齐 fongmi shouldPrewarmDecoder：预载总开关 + 预载下集 + 解码预热都开才预热（EXO 专属）
                (settings()?.playerPreload?.value ?: false) &&
                    (settings()?.playerPreloadNext?.value ?: false) &&
                    (settings()?.playerDecoderPrewarm?.value ?: true),
            )
            .setExtensionRendererMode(
                when (decode) {
                    Decode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                    Decode.HARD -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                    Decode.SOFT -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                },
            )
        // 轨道选择：仿 fongmi ExoUtil.buildTrackSelector ——
        // AAC 优先（多音轨片源优先选 AAC，避免优先选中设备解不了的 AC3/EAC3）、
        // 隧道模式（tunneled playback，只有 Surface 输出成立）。两项都能在播放中热改参数。
        val trackSelector = DefaultTrackSelector(ctx).apply {
            setParameters(parameters.buildUpon().withOutputOptions().build())
        }
        trackSelectorRef = trackSelector
        // MediaSourceFactory：统一处理 headers 和字幕偏移解析器
        val mediaSourceFactory = DefaultMediaSourceFactory(ctx)
            .setSubtitleParserFactory(SubtitleOffsetParserFactory { _state.value.subtitleOffsetMs })
        // 缓冲：默认时长 × 档位倍率（仿 fongmi buffer 设置）。
        // 用支持热切换的 TieredLoadControl 包装：切换档位不重建播放器，播放头追上旧缓冲边缘后换策略
        val loadControl = TieredLoadControl(tier)
        tieredLoadControl = loadControl
        // 带宽计：缓冲时实时网速显示
        val meter = DefaultBandwidthMeter.Builder(ctx)
            .build()
            .apply { addEventListener(handler, bandwidthListener) }
        bandwidthMeter = meter
        return ExoPlayer.Builder(ctx, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(meter)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                // CONTENT_TYPE_MOVIE 让系统把 AC3/EAC3/DTS 等音频路由到正确的硬件路径
                setAudioAttributes(
                    androidx.media3.common.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                    true,
                )
                setHandleAudioBecomingNoisy(true)
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    // 拖动崩排查：记录数据源每次 open 的字节位置与实际收到的字节数。
                    // mkv 的 Cluster 位置靠绝对偏移，只要 position 与实收字节错开，EBML 就会读到非法长度。
                    addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
                        override fun onLoadStarted(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                        ) {
                            val ds = loadEventInfo.dataSpec
                            Log.d("LoadTrace", "open pos=${ds.position} len=${ds.length}")
                        }

                        override fun onLoadCompleted(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                        ) {
                            Log.d(
                                "LoadTrace",
                                "done pos=${loadEventInfo.dataSpec.position} bytes=${loadEventInfo.bytesLoaded} ms=${loadEventInfo.loadDurationMs}",
                            )
                        }

                        override fun onLoadError(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                            error: java.io.IOException,
                            wasCanceled: Boolean,
                        ) {
                            Log.d(
                                "LoadTrace",
                                "err pos=${loadEventInfo.dataSpec.position} canceled=$wasCanceled ${error.javaClass.simpleName}",
                            )
                        }
                    })
                }
                if (com.ican.tvplay.BuildConfig.DEBUG) {
                    // 字幕链路诊断：确认外挂字幕是否真正发起加载/读取成功/产生 cues
                    addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
                        private fun isTextLike(mime: String?): Boolean {
                            return mime == "application/x-media3-cues" ||
                                mime?.startsWith("text/") == true ||
                                mime == MimeTypes.APPLICATION_SUBRIP ||
                                mime == MimeTypes.APPLICATION_TTML
                        }

                        override fun onLoadStarted(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                        ) {
                            val mime = mediaLoadData.trackFormat?.sampleMimeType
                            if (isTextLike(mime)) {
                                Log.d(TAG, "exoLoad start uri=${loadEventInfo.dataSpec.uri} mime=$mime")
                            }
                        }

                        override fun onLoadCompleted(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                        ) {
                            val mime = mediaLoadData.trackFormat?.sampleMimeType
                            if (isTextLike(mime)) {
                                Log.d(TAG, "exoLoad done uri=${loadEventInfo.dataSpec.uri} bytes=${loadEventInfo.bytesLoaded} mime=$mime")
                            }
                        }

                        override fun onLoadError(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                            error: java.io.IOException,
                            wasCanceled: Boolean,
                        ) {
                            val mime = mediaLoadData.trackFormat?.sampleMimeType
                            if (isTextLike(mime) || loadEventInfo.dataSpec.uri.scheme == "content") {
                                Log.e(TAG, "exoLoad error uri=${loadEventInfo.dataSpec.uri} mime=$mime canceled=$wasCanceled", error)
                            }
                        }

                        override fun onCues(
                            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                            cueGroup: androidx.media3.common.text.CueGroup,
                        ) {
                            Log.d(TAG, "exoCues size=${cueGroup.cues.size} first=${cueGroup.cues.firstOrNull()?.text}")
                        }
                    })
                }
                playWhenReady = true
                addListener(listener)
                // 视频信息面板的解码器/丢帧采集（release 也要，不受 DEBUG 开关影响）
                addAnalyticsListener(infoAnalytics)
                setPlaybackSpeed(_state.value.speed)
            }
    }

    /**
     * 播放/预加载共用的数据源链（仿 fongmi ExoMediaSourceFactory.createDataSourceFactory）：
     * DefaultDataSource 负责 http/content/file 三种协议分发（外挂字幕的 content:// 不能走 HttpDataSource），
     * 外层再包一层 CacheDataSource —— 命中磁盘直接出画，未命中回源并顺手缓存。
     * 缓存上限取设置值，设置为 0 时 [PlaybackCache.wrap] 原样返回上游，等于不启用。
     */
    private fun buildDataSource(
        ctx: Context,
        headers: Map<String, String>,
        url: String,
    ): DataSource.Factory {
        val httpDs = OkHttpDataSource.Factory(okHttpClient)
            .setDefaultRequestProperties(headers)
        val upstream = DefaultDataSource.Factory(ctx, httpDs)
        // 本机代理源（jar 的 /proxy/play/）不能进 CacheDataSource：
        // 那个地址不幂等——jar 收到第二个请求会重新 sharepage/save 转存一次再取一条新直链，
        // 同一 URL 在不同时刻返回的字节来自不同副本。CacheDataSource 会把一次长读切成多段、
        // 每段重开一次连接，拼接处跨了副本，mkv 按绝对偏移解析 EBML 就读到非法长度
        // （Invalid integer size），表现为拖动两三次后黑屏卡死。这类源退回「一次长连接读到底」。
        if (PlaybackCache.isLocalProxy(url)) {
            Log.i(TAG, "dataSource direct: local proxy, cache skipped url=${url.take(100)}")
            return upstream
        }
        val cacheMb = settings()?.playerCacheMb?.value ?: 0
        return PlaybackCache.wrap(upstream, ctx, cacheMb)
    }

    /**
     * 预加载下一集开头（仿 fongmi ExoPlayerSession 的 DefaultPreloadManager）：
     * 只对直链源生效。spider jar 的 playerContent 可能弹扫码窗、也可能一次拉几十 MB 清单，
     * 由调用方判断「这一集能不能便宜地拿到地址」后再调，播放器这边不再二次判断。
     */
    fun preloadNextEpisode(key: String, spec: PlaySpec, format: String? = null) {
        val ctx = appContext ?: return
        val s = settings() ?: return
        // 对齐 fongmi canPreloadNext：总开关 + 预载下集都开，且内核为 EXO 才预载
        if (!s.playerPreload.value || !s.playerPreloadNext.value) return
        if (_state.value.kernel != Kernel.EXO) return
        // 本机代理源每次请求都会重新转存网盘取新直链，写进缓存的分片和播放时读到的不是同一份数据，
        // 预加载不但没用还会污染缓存，直接跳过。
        if (PlaybackCache.isLocalProxy(spec.url)) {
            Log.i(TAG, "preload skip: local proxy url=${spec.url.take(100)}")
            return
        }
        EpisodePreloader.preload(
            context = ctx,
            key = key,
            url = spec.url,
            headers = MediaItemFactory.checkUa(spec.headers),
            format = format ?: ContentTypeProbe.infer(spec.url),
            cacheMb = s.playerCacheMb.value,
        )
    }

    /** 取消预加载：切集/退出时立刻把带宽让给正在播的这一集 */
    fun cancelPreload() {
        EpisodePreloader.cancel()
    }

    /**
     * 当前集磁盘预载（对齐 fongmi ExoDiskPreload）：
     * EXO + 预载总开关开启时，从播放头往后按「预载时间」写进磁盘缓存；
     * 播放位置越过预载窗口一半、拖动到窗口外、或改动参数时重建任务。
     * 暂停时保留现有任务，恢复播放后由 ticker 继续推进。
     */
    private fun syncCurrentPreload(p: Player) {
        val s = settings()
        val ctx = appContext
        val spec = currentSpec
        val available = s != null && ctx != null && spec != null &&
            _state.value.kernel == Kernel.EXO && s.playerPreload.value &&
            !PlaybackCache.isLocalProxy(spec.url) &&
            (spec.url.startsWith("http://") || spec.url.startsWith("https://"))
        if (s == null || ctx == null || spec == null || !available) {
            stopCurrentPreload()
            return
        }
        val sec = s.playerPreloadSeconds.value
        if (sec <= 0) {
            stopCurrentPreload()
            return
        }
        if (!p.playWhenReady) return
        val pos = p.currentPosition.coerceAtLeast(0L)
        val key = "${spec.url}|$sec"
        val windowMs = sec * 1000L
        val needRestart = !currentPreloadActive || key != currentPreloadKey ||
            pos < currentPreloadPos || pos > currentPreloadPos + windowMs / 2
        if (needRestart) {
            CurrentItemPreloader.start(
                context = ctx,
                key = key,
                url = spec.url,
                headers = spec.headers,
                cacheMb = s.playerCacheMb.value,
                startPositionMs = pos,
                seconds = sec,
            )
            currentPreloadKey = key
            currentPreloadPos = pos
            currentPreloadActive = true
        }
    }

    private fun stopCurrentPreload() {
        if (!currentPreloadActive && !CurrentItemPreloader.isRunning()) return
        CurrentItemPreloader.stop()
        currentPreloadKey = ""
        currentPreloadPos = 0L
        currentPreloadActive = false
    }

    /**
     * 载入这一集的可跳过片段（站源下发的 skips）。
     * 片头/片尾由播放页换算成既有的 openingMs/endingMs 走老逻辑，这里只负责中段提示。
     */
    fun setSkipSegments(segments: List<com.ican.tvplay.data.model.SkipSegment>) {
        skipSegments = segments.filter { it.isValid() }
        skippedMiddle.clear()
        if (_state.value.middleSkip != null) _state.value = _state.value.copy(middleSkip = null)
        PlaybackLog.record(TAG, "skipSegments=${skipSegments.size}")
    }

    /** 跳过当前中段（广告/前情提要）：跳到片段结尾，并记下本集不再提示 */
    fun skipMiddleSegment() {
        val seg = _state.value.middleSkip ?: return
        skippedMiddle += segmentKey(seg)
        PlaybackLog.record(TAG, "skip middle ${seg.startMs}-${seg.endMs}")
        seekTo(seg.endMs)
        _state.value = _state.value.copy(middleSkip = null)
    }

    private fun segmentKey(seg: com.ican.tvplay.data.model.SkipSegment): String =
        "${seg.type}:${seg.startMs}:${seg.endMs}"

    /** 仿 fongmi LangUtil.getPreferredTextLanguages：按系统语言生成首选字幕语言列表 */
    private fun preferredTextLanguages(): Array<String> {
        val locale = java.util.Locale.getDefault()
        val tag = locale.toLanguageTag()
        val language = locale.language
        return if (tag == language) arrayOf(language) else arrayOf(tag, language)
    }

    private fun startInternal(p: Player, spec: PlaySpec, positionMs: Long) {
        Log.d(TAG, "startInternal kernel=${_state.value.kernel} url=${spec.url.take(120)} headers=${spec.headers.keys}")
        appContext?.let { PlaybackLog.init(it) }
        PlaybackLog.record(TAG, "start kernel=${_state.value.kernel} decode=${_state.value.decode} pos=$positionMs url=${spec.url.take(160)}")
        cancelPreload()   // 新一集开播：先停掉上一轮「下一集预加载」，把带宽让出来
        stopCurrentPreload()   // 上一集的当前集磁盘预载也一并停掉
        // 新一集重置段落盘预取预算缓存，让 ticker 重新按当前设置算一次
        prefetchDurApplied = -1L
        prefetchSecApplied = -1
        skipSegments = emptyList()
        skippedMiddle.clear()
        if (_state.value.middleSkip != null) _state.value = _state.value.copy(middleSkip = null)
        autoNextFired = false   // 新一集重新武装后台片尾自动切集
        // 换源前先 stop 释放上一个 MediaSource，避免资源冲突导致无声/崩溃
        p.stop()
        p.clearMediaItems()
        // 挂上片名/集名元数据：通知栏（Android 13+ 系统媒体模板）与媒体控件展示用
        val metaTitle = playbackContext?.video?.title
        val metaArtist = playbackContext?.episodes
            ?.getOrNull(playbackContext?.episodeIndex ?: -1)?.title
        // headers 同时写入 RequestMetadata.extras：MPV 内核（native 拉流）由此读取 UA/Referer/http-header-fields
        val extras = android.os.Bundle().apply {
            spec.headers.forEach { (k, v) -> putString(k, v) }
        }
        val baseItem = if (p is MpvPlayer) MediaItemFactory.fromMpv(spec) else MediaItemFactory.from(spec)
        val item = baseItem.buildUpon()
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(metaTitle)
                    .setArtist(metaArtist?.takeIf { it.isNotBlank() } ?: "视频播放中")
                    .build(),
            )
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder().setExtras(extras).build(),
            )
            .build()
        val headers = MediaItemFactory.checkUa(spec.headers)
        var seekAfterSet = positionMs > 0L
        if (p is ExoPlayer) {
            val ctx = appContext
            if (ctx != null) {
                val ds = buildDataSource(ctx, headers, spec.url)
                val msFactory = DefaultMediaSourceFactory(ds)
                    .setSubtitleParserFactory(SubtitleOffsetParserFactory { _state.value.subtitleOffsetMs })
                // 本地代理源：jar 的 NanoHTTPD 单连接传 ~20-30MB 后会内部 NPE 掐连接，
                // 默认只重试 3 次就 FATAL。换成 20 次 + 500ms 退避，断线后从已读位置续上。
                if (PlaybackCache.isLocalProxy(spec.url)) {
                    msFactory.setLoadErrorHandlingPolicy(localProxyRetryPolicy)
                }
                p.setMediaSource(msFactory.createMediaSource(item))
            } else {
                p.setMediaItem(item)
            }
        } else {
            // MPV：seekTo(prepare 前) 不生效，必须用 setMediaItem(item, startPositionMs) 带起始进度，
            // 否则 EXO→MPV 切内核会从头播放。
            if (positionMs > 0L) {
                p.setMediaItem(item, positionMs)
                seekAfterSet = false
            } else {
                p.setMediaItem(item)
            }
        }
        if (seekAfterSet) p.seekTo(positionMs)
        p.prepare()
        p.play()
    }

    /** 解码/缓冲切换：保存位置 → 重建 → 恢复 */
    private fun rebuild() {
        val ctx = appContext ?: return
        val old = player ?: return
        val pos = old.currentPosition
        val wasPlaying = old.playWhenReady
        val spec = currentSpec
        mpvSubtitleVerifyToken++   // 取消上一次 MPV 动态挂字幕的延迟校验
        handler.removeCallbacks(ticker)
        bandwidthMeter?.removeEventListener(bandwidthListener)
        bandwidthMeter = null
        playerView?.player = null   // 先解绑旧 player
        old.stop()           // 先 stop 释放媒体资源
        old.removeListener(listener)
        old.release()
        player = null
        val p = buildPlayer(ctx, _state.value.kernel, _state.value.decode, _state.value.bufferTier)
        player = p
        handler.post(ticker)
        onPlayerChanged?.invoke(p)
        // 重新绑定到 PlayerView（PlayerView 内部自管 surface）
        playerView?.let { it.player = p }
        if (spec != null) {
            retryCount = 0    // 重建后重置错误计数
            // 已导入外挂字幕时切内核/解码：重建后自动选中同一条外挂字幕，无需重新导入
            if (spec.subs.isNotEmpty()) pendingSelectExternalSubtitle = true
            try {
                startInternal(p, spec, pos)
            } catch (t: Throwable) {
                Log.e(TAG, "rebuild startInternal fail", t)
                notifyError(describeError(t))
                return
            }
            if (!wasPlaying) p.pause()
        }
    }

    /** 错误回退（仿 fongmi ExoPlayerEngine.handleError）：解码失败→自动切软解；容器解析失败→改 mimeType 重试 */
    private fun handleError(e: PlaybackException): Boolean {
        // 本地代理源 + 容器解析失败：实测必然是 ExtractingLoadable 的续读位置落在
        // mp4 chunk 中间（stco 37139 个起点之外），Mp4Extractor 从 chunk 腰部开始
        // 找不到 sample 边界。原地重试无意义，改用 seekTo 让 ProgressiveMediaPeriod
        // 重新问 seekMap，按 stco 算出的真实 chunk 起点重开——比重建 MediaSource 轻，
        // 也不会退回 00:00（用户之前踩过 FLAG_DISABLE_SEEK 那个坑）。
        if (e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) {
            val spec = currentSpec
            val p = player
            if (spec != null && p != null &&
                PlaybackCache.isLocalProxy(spec.url) &&
                proxyReseekCount < MAX_PROXY_RESEK
            ) {
                proxyReseekCount++
                val pos = p.currentPosition.takeIf { it > 0L } ?: _progress.value.positionMs
                Log.w(
                    TAG,
                    "proxy chunk-misaligned parse error, reseek pos=$pos (${proxyReseekCount}/$MAX_PROXY_RESEK)",
                )
                PlaybackLog.record(TAG, "proxyReseek pos=$pos try=$proxyReseekCount")
                val ok = runCatching {
                    p.seekTo(pos)
                    p.prepare()
                }.onFailure { Log.e(TAG, "proxy reseek fail", it) }.isSuccess
                if (ok) return true
            }
        }
        if (retryCount >= 2) return false
        when (e.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            -> {
                if (_state.value.decode == Decode.SOFT) return false
                retryCount++
                Log.w(TAG, "decoder error, fallback to SOFT decode")
                setDecode(Decode.SOFT)
                return true
            }
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            -> {
                val spec = currentSpec ?: return false
                // 已是 HLS 就没得再换
                if (spec.format == MimeTypes.APPLICATION_M3U8) return false
                // 网盘源常把 mkv 挂 .mp4 后缀，format 标成 VIDEO_MP4。这种源改成 m3u8 必然
                // MANIFEST_MALFORMED，白烧一轮；直接抹掉 format 让 media3 重新嗅探重开。
                // 这条恢复路径正是 b4c4dd1 平板版「连续拖动不崩」的原因：容器报错后靠
                // format=null 在当前位置续上，而不是直接黑屏退出。
                if (spec.format == MimeTypes.VIDEO_MP4) {
                    retryCount++
                    val p = player ?: return false
                    val retrySpec = spec.copy(format = null)
                    currentSpec = retrySpec
                    Log.w(TAG, "container error, retry without mimeType (mp4) pos=${p.currentPosition}")
                    return runCatching { startInternal(p, retrySpec, p.currentPosition) }
                        .onFailure { Log.e(TAG, "retry without mimeType fail", it); notifyError(describeError(it)) }
                        .isSuccess
                }
                retryCount++
                Log.w(TAG, "container error, retry as m3u8")
                val retrySpec = spec.copy(format = MimeTypes.APPLICATION_M3U8)
                currentSpec = retrySpec
                val p = player ?: return false
                return runCatching { startInternal(p, retrySpec, p.currentPosition) }
                    .onFailure { Log.e(TAG, "retry as m3u8 fail", it); notifyError(describeError(it)) }
                    .isSuccess
            }
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            -> {
                val spec = currentSpec ?: return false
                if (spec.format == null) return false
                retryCount++
                Log.w(TAG, "manifest error, retry without mimeType")
                val retrySpec = spec.copy(format = null)
                currentSpec = retrySpec
                val p = player ?: return false
                return runCatching { startInternal(p, retrySpec, p.currentPosition) }
                    .onFailure { Log.e(TAG, "retry without mimeType fail", it); notifyError(describeError(it)) }
                    .isSuccess
            }
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                player?.seekToDefaultPosition()
                player?.prepare()
                return true
            }
            // 本地代理源的重试次数耗尽（jar 的 NanoHTTPD 反复 NPE 掐连接）：
            // 再做一次整源重开，从当前播放位置续上，而不是把播放页停在错误页。
            // 普通源不受影响，仍按默认策略报错。
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> {
                val spec = currentSpec ?: return false
                if (!PlaybackCache.isLocalProxy(spec.url)) return false
                retryCount++
                val p = player ?: return false
                Log.w(TAG, "proxy connection lost, restart at pos=${p.currentPosition}")
                return runCatching { startInternal(p, spec, p.currentPosition) }
                    .onFailure { Log.e(TAG, "proxy restart fail", it); notifyError(describeError(it)) }
                    .isSuccess
            }
        }
        return false
    }

    /**
     * 把任意播放/解析异常归类成用户可读的具体中文提示。
     * 归类规则统一放在 [PlaybackErrorCatalog]（同一份规则还给出「建议动作」），
     * 这里只取文案，避免两处逻辑各改一半。
     */
    private fun describeError(t: Throwable): String = PlaybackErrorCatalog.guideOf(t).message

    private fun collectOptions(tracks: Tracks, trackType: @C.TrackType Int): List<TrackOption> {
        val nameProvider = androidx.media3.ui.DefaultTrackNameProvider(
            appContext?.resources ?: return emptyList(),
        )
        val out = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != trackType) return@forEachIndexed
            for (ti in 0 until group.length) {
                if (!group.isTrackSupported(ti)) continue
                val format = group.getTrackFormat(ti)
                if (trackType == C.TRACK_TYPE_TEXT) {
                    // 隐藏 EXO 里常见的无标识字幕轨（如内嵌 CEA-608：label/language 都为空，UI 只显示 Unknown）
                    val noIdentity = format.label == null &&
                        (format.language == null || format.language == "und")
                    if (noIdentity) continue
                }
                out += TrackOption(
                    groupIndex = gi,
                    trackIndex = ti,
                    name = nameProvider.getTrackName(format),
                    selected = group.isTrackSelected(ti),
                )
            }
        }
        return out
    }
}

/**
 * 支持缓冲档位热切换的 LoadControl：
 * 切换档位时不重建 ExoPlayer（播放不暂停、已缓冲数据不清空），
 * 先记录切换瞬间「剩余已缓冲时长」，播放头消耗到该缓冲边缘后，才启用新档位的 DefaultLoadControl；
 * 等待期间也不允许把缓冲扩到快照边缘之外（旧档位不再多缓冲）。
 * 期间若换集/重新 prepare（旧缓冲已无意义），立即启用新档位。
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class TieredLoadControl(initialTier: Players.BufferTier) : LoadControl {

    private var active: DefaultLoadControl = buildDelegate(initialTier)
    private var preparedPlayerId: PlayerId? = null
    private var lastTracks: TracksSnapshot? = null

    /** 待生效的新档位委托；null 表示无挂起切换 */
    private var pending: DefaultLoadControl? = null
    /** 切换瞬间「缓冲边缘 − 播放位置」剩余时长（us） */
    private var pendingRemainingUs: Long = C.TIME_UNSET

    private data class TracksSnapshot(
        val params: LoadControl.Parameters,
        val trackGroups: TrackGroupArray,
        val trackSelections: Array<ExoTrackSelection>,
    )

    /**
     * @param remainingBufferedUs 切换瞬间 bufferedPosition − currentPosition（us）
     */
    fun setTier(tier: Players.BufferTier, remainingBufferedUs: Long) {
        // 连续切换：旧 pending 从未接收过回调，直接丢弃即可
        pending = buildDelegate(tier)
        pendingRemainingUs = remainingBufferedUs.coerceAtLeast(0L)
    }

    private fun activate(next: DefaultLoadControl) {
        // 新委托此前没接收过任何生命周期回调，按当前轨道状态补齐，保证 targetBufferBytes 已计算
        preparedPlayerId?.let { next.onPrepared(it) }
        lastTracks?.let { next.onTracksSelected(it.params, it.trackGroups, it.trackSelections) }
        active = next
        pending = null
        pendingRemainingUs = C.TIME_UNSET
    }

    override fun onPrepared(playerId: PlayerId) {
        preparedPlayerId = playerId
        // 新一轮 prepare（换集/重新加载）：旧缓冲随新媒体源失效，挂起的新档位立即生效
        pending?.let {
            active = it
            pending = null
            pendingRemainingUs = C.TIME_UNSET
        }
        active.onPrepared(playerId)
    }

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) {
        lastTracks = TracksSnapshot(parameters, trackGroups, trackSelections)
        active.onTracksSelected(parameters, trackGroups, trackSelections)
    }

    override fun onStopped(playerId: PlayerId) {
        active.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        active.onReleased(playerId)
        pending = null
        pendingRemainingUs = C.TIME_UNSET
    }

    override fun getAllocator(playerId: PlayerId): Allocator = active.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        active.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean =
        active.retainBackBufferFromKeyframe(playerId)

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        active.shouldStartPlayback(parameters)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val next = pending
        if (next != null) {
            // 播放头已消耗到切换时的缓冲边缘（或期间 seek 导致剩余缓冲被跳空）→ 启用新档位
            if (parameters.bufferedDurationUs <= ACTIVATE_THRESHOLD_US) {
                activate(next)
                return active.shouldContinueLoading(parameters)
            }
            // 等待期间：已缓冲到快照边缘就停止加载，旧档位不再向外扩缓冲
            if (parameters.bufferedDurationUs >= pendingRemainingUs - ACTIVATE_THRESHOLD_US) {
                return false
            }
        }
        return active.shouldContinueLoading(parameters)
    }

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        positionUs: Long,
    ): Boolean = active.shouldContinuePreloading(playerId, timeline, mediaPeriodId, positionUs)

    private companion object {
        /** 距缓冲边缘 ≤1s 即视为已追上（避免临界点抖动） */
        const val ACTIVATE_THRESHOLD_US = 1_000_000L

        /**
         * 缓冲档位算式与 Fongmi 的 ExoUtil.buildLoadControl 完全一致：
         * min/max 一起乘档位，开播门槛（1s）与卡顿复播门槛（2s）不乘。
         * 流媒体 1~10 档 = 50s~500s；本地播放 min 1s~10s、max 50s~500s。
         *
         * 不调用 setTargetBufferBytes：字节上限交给 media3 按轨道默认预算推算
         * （video 125MB + audio 12.5MB ≈ 137.5MB，夹在 12.5MB~200MB 之间），
         * 与 Fongmi 一致——它只在预加载播放器上显式设过字节数，主播放器同样是默认值。
         * 注意字节吃满即停止加载（prioritizeTimeOverSizeThresholds 保持 false），
         * 所以高码率下实际缓冲时长由 137.5MB 换算得出，4K 40Mbps 约 27s。
         */
        fun buildDelegate(tier: Players.BufferTier): DefaultLoadControl =
            DefaultLoadControl.Builder()
                .setBufferDurationsMsForStreaming(
                    DefaultLoadControl.DEFAULT_MIN_BUFFER_MS * tier.multiplier,
                    DefaultLoadControl.DEFAULT_MAX_BUFFER_MS * tier.multiplier,
                    DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                    DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                )
                .setBufferDurationsMsForLocalPlayback(
                    DefaultLoadControl.DEFAULT_MIN_BUFFER_FOR_LOCAL_PLAYBACK_MS * tier.multiplier,
                    DefaultLoadControl.DEFAULT_MAX_BUFFER_FOR_LOCAL_PLAYBACK_MS * tier.multiplier,
                    DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_FOR_LOCAL_PLAYBACK_MS,
                    DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_FOR_LOCAL_PLAYBACK_MS,
                )
                .build()
    }
}
