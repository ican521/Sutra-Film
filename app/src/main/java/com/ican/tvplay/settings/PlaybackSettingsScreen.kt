package com.ican.tvplay.ui.settings

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ican.tvplay.data.BACKGROUND_OFF
import com.ican.tvplay.data.BACKGROUND_ON
import com.ican.tvplay.data.BACKGROUND_PIP
import com.ican.tvplay.data.SettingsRepository
import com.ican.tvplay.data.remote.SegmentCache
import com.ican.tvplay.player.core.PlaybackCache
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.MiuixBackButton
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.theme.Spacing
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 播放设置页（设置页「播放设置」入口进入）。
 * 视频渲染（TextureView / SurfaceView）+ 输出设置两项（照 fongmi 输出设置挑的）：
 * AAC 优先（默认关）、隧道模式（默认关，仅 Surface）+ 后台播放（关闭 / 后台续播 / 画中画）。
 * 后续内核/解码等播放参数也归到这里，不再散落在播放页弹窗。
 */
@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { SettingsViewModel(this) }
    val render by viewModel.playerRender.collectAsStateWithLifecycle()
    val aacFirst by viewModel.playerAacFirst.collectAsStateWithLifecycle()
    val tunnel by viewModel.playerTunnel.collectAsStateWithLifecycle()
    val backgroundPlay by viewModel.playerBackgroundPlay.collectAsStateWithLifecycle()
    // 预加载 / 缓存（仿 fongmi PreloadSetting）
    val preloadNext by viewModel.playerPreloadNext.collectAsStateWithLifecycle()
    val decoderPrewarm by viewModel.playerDecoderPrewarm.collectAsStateWithLifecycle()
    val cacheMb by viewModel.playerCacheMb.collectAsStateWithLifecycle()
    // 预载时长（仿 fongmi PreloadSetting.getTimeSeconds 的 20–120 秒档）
    val preloadSeconds by viewModel.playerPreloadSeconds.collectAsStateWithLifecycle()
    // 缓冲时间（仿 fongmi PlayerSetting.getBuffer 的 1–10 档）
    val bufferTier by viewModel.playerBuffer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var usedMb by remember { mutableIntStateOf(0) }
    // 进页面刷一次占用；调大/调小缓存后重新读（新容量要等真正的 SimpleCache 实例重建才生效）
    // 播放缓存与网盘/代理段落缓存是两套，这里合计展示
    LaunchedEffect(cacheMb) {
        usedMb = ((PlaybackCache.usedBytes() + SegmentCache.usedBytes(context)) / (1024L * 1024L)).toInt()
    }
    val surface = render == SettingsRepository.RENDER_SURFACE
    val barColor = MiuixTheme.colorScheme.surface

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barColor)
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .height(Spacing.centeredTopBarHeight),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = pageHorizontalPadding()),
                ) {
                    MiuixBackButton(onClick = onBack, showBackground = false)
                }
                Text(
                    text = "播放设置",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.titleLarge,
                    color = MiuixTheme.colorScheme.onBackground,
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surface),
        ) {
            val horizontal = pageHorizontalPadding()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontal,
                    end = horizontal,
                    top = innerPadding.calculateTopPadding(),
                    bottom = Spacing.contentBottomInset,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sectionSpacing),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        OverlayDropdownPreference(
                            title = "视频渲染",
                            summary = if (surface) {
                                "独立出层，HDR10/HLG 直通屏幕（小窗圆角仍能裁）"
                            } else {
                                "画面作为普通 View 参与合成，缩放跟手，HDR 会映射为 SDR"
                            },
                            items = listOf("TextureView", "SurfaceView"),
                            selectedIndex = if (surface) 1 else 0,
                            onSelectedIndexChange = { index ->
                                viewModel.setPlayerRender(
                                    if (index == 1) {
                                        SettingsRepository.RENDER_SURFACE
                                    } else {
                                        SettingsRepository.RENDER_TEXTURE
                                    },
                                )
                            },
                        )
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        OverlayDropdownPreference(
                            title = "后台播放",
                            summary = when (backgroundPlay) {
                                BACKGROUND_OFF -> "退出播放页即停止"
                                BACKGROUND_ON -> "切后台继续播放，通知栏提供控制"
                                else -> "全屏播放时切后台自动进入画中画"
                            },
                            items = listOf("关闭", "后台续播", "画中画"),
                            selectedIndex = when (backgroundPlay) {
                                BACKGROUND_OFF -> 0
                                BACKGROUND_ON -> 1
                                else -> 2
                            },
                            onSelectedIndexChange = { index ->
                                val mode = when (index) {
                                    0 -> BACKGROUND_OFF
                                    1 -> BACKGROUND_ON
                                    else -> BACKGROUND_PIP
                                }
                                viewModel.setPlayerBackgroundPlay(mode)
                                // Android 13+ 需要运行时通知权限，后台续播/画中画的通知栏控制才显示
                                if (mode != BACKGROUND_OFF && Build.VERSION.SDK_INT >= 33) {
                                    (context as? android.app.Activity)?.let { act ->
                                        androidx.core.app.ActivityCompat.requestPermissions(
                                            act,
                                            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                                            1001,
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = "AAC 优先",
                            summary = "多音轨片源优先选 AAC，避免优先选中设备解不了的 AC3/EAC3",
                            checked = aacFirst,
                            onCheckedChange = { viewModel.setPlayerAacFirst(it) },
                        )
                        SwitchPreference(
                            title = "隧道模式",
                            summary = if (surface) {
                                "视频/音频走同一条 tunneled 硬件通路（需 SurfaceView，仅 EXO）"
                            } else {
                                "打开会自动切到 SurfaceView（隧道只支持 Surface 输出）"
                            },
                            checked = tunnel,
                            onCheckedChange = { viewModel.setPlayerTunnel(it) },
                        )
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = "下一集预加载",
                            summary = "播放中提前把下一集开头按「预载时长」存到本机，切集首帧不用等网络（仅直链源；网盘/代理源跳过）",
                            checked = preloadNext,
                            onCheckedChange = { viewModel.setPlayerPreloadNext(it) },
                        )
                        // 解码器预热只在「下一集预加载」打开时才出现（对齐 fongmi SettingPreloadFragment.setVisible）
                        if (preloadNext) {
                            SwitchPreference(
                                title = "解码器预热",
                                summary = "起播前先建好 MediaCodec，减少首帧前的解码器初始化等待",
                                checked = decoderPrewarm,
                                onCheckedChange = { viewModel.setPlayerDecoderPrewarm(it) },
                            )
                        }
                        // 预载时长（仿 fongmi PreloadSetting.getTimeSeconds）：直链源=下一集开头预加载秒数，
                        // 网盘/代理源=从播放头往后预取到段落盘的秒数
                        SliderPreference(
                            title = "预载时长",
                            summary = "直链源预存下一集开头、网盘/代理源预存当前位置之后，都是这么多秒；越大越占带宽，网盘/代理源单次预取最多 128MB",
                            valueText = "${preloadSeconds} 秒",
                            value = preloadSeconds.toFloat(),
                            valueRange = SettingsRepository.MIN_PRELOAD_SECONDS.toFloat() ..
                                SettingsRepository.MAX_PRELOAD_SECONDS.toFloat(),
                            steps = (SettingsRepository.MAX_PRELOAD_SECONDS - SettingsRepository.MIN_PRELOAD_SECONDS) /
                                SettingsRepository.STEP_PRELOAD_SECONDS - 1,
                            onValueChange = { viewModel.setPlayerPreloadSeconds(it.toInt()) },
                        )
                        // 缓冲时间（仿 fongmi BufferDialog）：10 档单选，右侧显示当前档位，不写副标题
                        OverlayDropdownPreference(
                            title = "缓冲时间",
                            items = BUFFER_LABELS,
                            selectedIndex = bufferTier - SettingsRepository.MIN_BUFFER_TIER,
                            onSelectedIndexChange = { index ->
                                viewModel.setPlayerBuffer(index + SettingsRepository.MIN_BUFFER_TIER)
                            },
                        )
                        OverlayDropdownPreference(
                            title = "播放缓存",
                            summary = "已用 ${usedMb}MB（播放缓存 + 网盘缓存合计）/ 各盘上限 ${cacheMb}MB，看过的片段回看直接读盘",
                            items = CACHE_LABELS,
                            selectedIndex = cacheIndex(cacheMb),
                            onSelectedIndexChange = { index ->
                                val mb = CACHE_OPTIONS[index]
                                viewModel.setPlayerCacheMb(mb)
                                // 没有播放器在用时立刻按新上限重建；正在播则等退出播放页再生效
                                PlaybackCache.onLimitChanged(context, mb)
                            },
                        )
                        // 清缓存不弹二次确认：这里的东西随时能重新缓存，弹窗反而是多余一步
                        ArrowPreference(
                            title = "清除缓存",
                            summary = "立即删除已缓存的视频片段（当前占用 ${usedMb}MB，播放中不可清理）",
                            enabled = Players.player == null,
                            onClick = {
                                // 播放中释放 SimpleCache 会让正在读写的分片报错，等退出播放页再清
                                if (Players.player != null) {
                                    Toast.makeText(context, "正在播放中，退出播放页后再清理", Toast.LENGTH_SHORT).show()
                                } else {
                                    PlaybackCache.clear(context)
                                    usedMb = 0
                                    Toast.makeText(context, "播放缓存已清除", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(Spacing.cardInnerPadding)) {
                            Text(
                                text = "TextureView：画面作为普通 View 参与合成，横屏小窗↔全屏缩放跟手、支持圆角，" +
                                    "但 10bit/PQ 在应用内转成 SDR，HDR 片源看不到真 HDR。",
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "SurfaceView：画面交给系统合成器独立出层，HDR10/HLG 片源的 10bit/PQ 才有机会直通到屏幕；" +
                                    "代价是缩放动画可能滞后一帧、播完的静帧替身也不再抓取。" +
                                    "圆角照样能裁——预览小窗靠离屏合成实现，实测裁剪不影响出画。",
                                modifier = Modifier.padding(top = Spacing.settingSummaryTopGap),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "AAC 优先：只影响多音轨片源选哪条（EXO 内核），关掉后按片源默认顺序选，遇到的 AC3/EAC3 可能无声。",
                                modifier = Modifier.padding(top = Spacing.settingSummaryTopGap),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "隧道模式：画面与声音走同一条 tunneled 通路，亮度/HDR 更贴硬件能力；" +
                                    "代价是画质/音质的后处理（锐化、均衡器等）全部失效，且只有 SurfaceView + EXO 才生效。",
                                modifier = Modifier.padding(top = Spacing.settingSummaryTopGap),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "后台播放：关闭时退出播放页就停；选后台续播后切到后台仍继续播，通知栏提供控制；" +
                                    "选画中画则在全屏播放切到后台时自动缩成小窗（Android 13+ 需要通知权限）。",
                                modifier = Modifier.padding(top = Spacing.settingSummaryTopGap),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 缓存上限档位（MB）：照 fongmi 最小 128MB，不提供「关闭」；实际可用值还会被「剩余空间 80%」压一次，见 PlaybackCache */
private val CACHE_OPTIONS = listOf(128, 256, 512, 1024, 2048, 4096)

/** 下拉显示文案：MB 小值直白写，>=1024 换成 GB，免得 4096MB 这种不好读 */
private val CACHE_LABELS = CACHE_OPTIONS.map { mb ->
    if (mb >= 1024) "${mb / 1024}GB" else "${mb}MB"
}

/** 缓冲时间下拉文案：1~10 档，与 Players.BufferTier 的 1–10 一一对应 */
private val BUFFER_LABELS = (SettingsRepository.MIN_BUFFER_TIER..SettingsRepository.MAX_BUFFER_TIER).map { "×$it" }

/** 设置值 → 下拉下标：命中档位取下标，非标准值取不超过它的最大档位（避免显示错位） */
private fun cacheIndex(mb: Int): Int {
    val exact = CACHE_OPTIONS.indexOf(mb)
    if (exact >= 0) return exact
    return CACHE_OPTIONS.indexOfLast { it <= mb }.coerceAtLeast(0)
}
