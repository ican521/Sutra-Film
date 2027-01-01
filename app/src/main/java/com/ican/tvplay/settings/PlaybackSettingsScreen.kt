package com.ican.tvplay.ui.settings

import com.ican.tvplay.ui.components.barContainerColor

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import com.ican.tvplay.data.BACKGROUND_OFF
import com.ican.tvplay.data.BACKGROUND_ON
import com.ican.tvplay.data.BACKGROUND_PIP
import com.ican.tvplay.data.SettingsRepository
import com.ican.tvplay.data.remote.SegmentCache
import com.ican.tvplay.player.core.PlaybackCache
import com.ican.tvplay.player.core.Players
import com.ican.tvplay.ui.SettingsViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.coui.CouiArrowRow
import com.ican.tvplay.ui.coui.CouiDropdownRow
import com.ican.tvplay.ui.coui.CouiSecondaryTopBar
import com.ican.tvplay.ui.coui.CouiSettingsDivider
import com.ican.tvplay.ui.coui.CouiSettingsGroup
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.CouiSliderRow
import com.ican.tvplay.ui.coui.CouiSwitchRow
import com.ican.tvplay.ui.coui.glowScrollOffsetPx
import com.ican.tvplay.ui.coui.rememberCouiPageBackdrop
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.basic.Scaffold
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
    val preload by viewModel.playerPreload.collectAsStateWithLifecycle()
    val preloadNext by viewModel.playerPreloadNext.collectAsStateWithLifecycle()
    val decoderPrewarm by viewModel.playerDecoderPrewarm.collectAsStateWithLifecycle()
    val cacheMb by viewModel.playerCacheMb.collectAsStateWithLifecycle()
    // 预载时间（仿 fongmi PreloadSetting.getTimeSeconds 的 20–120 秒档）
    val preloadSeconds by viewModel.playerPreloadSeconds.collectAsStateWithLifecycle()
    val engine by viewModel.playerEngine.collectAsStateWithLifecycle()
    // fongmi 的预载下集 / 解码预热 / 线程 / 容量只在 EXO 内核显示
    val exo = engine.isEmpty() || engine == Players.Kernel.EXO.name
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
    val barColor = barContainerColor()
    val couiBackdrop = rememberCouiPageBackdrop(true, barColor)
    val listState = rememberLazyListState()

    CouiSettingsTheme {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            CouiSecondaryTopBar(
                title = "播放设置",
                onBack = onBack,
                backdrop = couiBackdrop,
                scrollOffsetPx = listState.glowScrollOffsetPx(),
                barColor = barColor,
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surface)
                .then(if (couiBackdrop != null) Modifier.layerBackdrop(couiBackdrop) else Modifier),
        ) {
            CouiSettingsTheme(popupBackdrop = couiBackdrop) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = Spacing.contentBottomInset,
                    ),
                    verticalArrangement = Arrangement.Top,
                ) {
                    item {
                        CouiSettingsGroup(topSpacing = 0.dp) {
                            CouiDropdownRow(
                                title = "视频渲染",
                                summary = if (surface) {
                                    "支持 HDR10/HLG 直通显示，画面交给系统独立合成更还原；切换动画可能稍滞后"
                                } else {
                                    "画面参与普通合成，缩放更跟手；HDR 片源会转为 SDR 显示"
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
                        CouiSettingsGroup {
                            CouiDropdownRow(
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
                        CouiSettingsGroup {
                            CouiSwitchRow(
                                title = "AAC 优先",
                                summary = "多音轨视频优先选择兼容性更好的 AAC 音轨，避免选到播不出声的 AC3/EAC3 音轨（仅 EXO 内核生效）",
                                checked = aacFirst,
                                onCheckedChange = { viewModel.setPlayerAacFirst(it) },
                            )
                            CouiSettingsDivider()
                            CouiSwitchRow(
                                title = "隧道模式",
                                summary = if (surface) {
                                    "由硬件直接处理音视频，画面和声音更同步、更省电；仅 EXO 内核生效"
                                } else {
                                    "由硬件直接处理音视频，画面和声音更同步、更省电；打开会自动切到 SurfaceView"
                                },
                                checked = tunnel,
                                onCheckedChange = { viewModel.setPlayerTunnel(it) },
                            )
                        }
                    }
                    item {
                        CouiSettingsGroup {
                            // 预载总开关（仿 fongmi PreloadSetting.isEnabled，默认关）
                            CouiSwitchRow(
                                title = "预载",
                                summary = "开启后提前缓存下一集和当前集后续内容，减少切集与拖动时的等待",
                                checked = preload,
                                onCheckedChange = { viewModel.setPlayerPreload(it) },
                            )
                            if (preload) {
                                // 以下两项是 EXO 专属（对齐 fongmi SettingPreloadFragment 的 visible 逻辑）
                                if (exo) {
                                    CouiSettingsDivider()
                                    CouiSwitchRow(
                                        title = "预载下集",
                                        summary = "播放时提前把下一集开头 10 秒缓存到本机，切到下一集能更快出画面（仅 EXO 内核；网盘/代理源不生效）",
                                        checked = preloadNext,
                                        onCheckedChange = { viewModel.setPlayerPreloadNext(it) },
                                    )
                                    // 解码预热只在「预载 + 预载下集」都开时才出现
                                    if (preloadNext) {
                                        CouiSettingsDivider()
                                        CouiSwitchRow(
                                            title = "解码预热",
                                            summary = "起播前提前准备好解码器，减少开头等待黑屏的时间",
                                            checked = decoderPrewarm,
                                            onCheckedChange = { viewModel.setPlayerDecoderPrewarm(it) },
                                        )
                                    }
                                }
                                // 预载时间（仿 fongmi PreloadSetting.getTimeSeconds）：当前集磁盘预载 / MPV 磁盘缓存
                                CouiSettingsDivider()
                                CouiSliderRow(
                                    title = "预载时间",
                                    summary = "往后预载多少秒的播放内容到本地；值越大切换进度或网络波动时越稳，但占用磁盘越多",
                                    valueText = "${preloadSeconds} 秒",
                                    value = preloadSeconds.toFloat(),
                                    valueRange = SettingsRepository.MIN_PRELOAD_SECONDS.toFloat() ..
                                        SettingsRepository.MAX_PRELOAD_SECONDS.toFloat(),
                                    steps = (SettingsRepository.MAX_PRELOAD_SECONDS - SettingsRepository.MIN_PRELOAD_SECONDS) /
                                        SettingsRepository.STEP_PRELOAD_SECONDS - 1,
                                    onValueChange = { viewModel.setPlayerPreloadSeconds(it.toInt()) },
                                )
                            }
                            CouiSettingsDivider()
                            // 缓存上限：5 档可选（128/512/1024/2048/4096MB），
                            // 它是网盘段落盘与 EXO 播放缓存共用的磁盘上限，不只是一个预载参数，
                            // 所以不放在「预载」总开关里，关掉后也要能调。
                            CouiSliderRow(
                                title = "缓存上限",
                                summary = "已占用 ${usedMb}MB，上限 ${cacheMb}MB；本地播放缓存与网盘缓存共用这份空间",
                                value = cacheLevelIndexFor(cacheMb).toFloat(),
                                valueRange = 0f..CACHE_MB_LEVELS.lastIndex.toFloat(),
                                steps = CACHE_MB_LEVELS.size - 2,
                                onValueChange = { raw ->
                                    val index = raw.roundToInt().coerceIn(CACHE_MB_LEVELS.indices)
                                    val mb = CACHE_MB_LEVELS[index]
                                    if (mb != cacheMb) {
                                        viewModel.setPlayerCacheMb(mb)
                                        // 没有播放器在用时立刻按新上限重建；正在播则等退出播放页再生效
                                        PlaybackCache.onLimitChanged(context, mb)
                                    }
                                },
                            )
                            CouiSettingsDivider()
                            // 缓冲倍率（仿 fongmi BufferDialog）：10 档单选，右侧显示当前档位
                            CouiDropdownRow(
                                title = "缓冲倍率",
                                summary = "缓冲时长倍率：档位越高缓冲越多、越耐网络波动，也更占内存（1 最低、10 最高）",
                                items = BUFFER_LABELS,
                                selectedIndex = bufferTier - SettingsRepository.MIN_BUFFER_TIER,
                                onSelectedIndexChange = { index ->
                                    viewModel.setPlayerBuffer(index + SettingsRepository.MIN_BUFFER_TIER)
                                },
                            )
                            CouiSettingsDivider()
                            // 清缓存不弹二次确认：这里的东西随时能重新缓存，弹窗反而是多余一步
                            CouiArrowRow(
                                title = "清除缓存",
                                summary = "清掉已缓存的视频片段，释放本地空间（当前占用 ${usedMb}MB，播放中不能清理）",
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
                }
            }
        }
    }
    }
}

/** 缓冲倍率下拉文案：1~10 倍，与 Players.BufferTier 的 1–10 一一对应 */
private val BUFFER_LABELS = (SettingsRepository.MIN_BUFFER_TIER..SettingsRepository.MAX_BUFFER_TIER).map { "${it}倍" }

/** 缓存上限的 5 个可选档位（MB） */
private val CACHE_MB_LEVELS = listOf(128, 512, 1024, 2048, 4096)

/** 旧值或当前值不在档位上时，映射到最接近的档位索引（仅影响滑块位置） */
private fun cacheLevelIndexFor(mb: Int): Int =
    CACHE_MB_LEVELS.indices.minByOrNull { kotlin.math.abs(CACHE_MB_LEVELS[it] - mb) } ?: 0
