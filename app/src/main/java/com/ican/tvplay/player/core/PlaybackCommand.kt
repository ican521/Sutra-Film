package com.ican.tvplay.player.core

import androidx.media3.common.C

/**
 * 播放命令（借鉴 fongmi playback/PlaybackAction 的「UI 只发命令、不问实现」收敛思路）：
 *
 * 播放页不再直接调 [Players.setSpeed] 这类门面方法，而是构造一个 [PlaybackIntent] 交给
 * [PlaybackAction.dispatch] 执行。好处是：
 * 1. 命令可打日志/可回放，排查「谁把倍速改了」这类问题时一眼能看出来；
 * 2. 后续接通知栏、遥控器、外部控制（DLNA/投屏）时复用同一套命令，不用再抄一遍门面调用；
 * 3. 内核/解码这类「会重建播放器」的重操作，统一在 dispatch 里串行化，避免连点触发多次重建。
 *
 * 迁移范围：倍速 / 缩放 / 内核 / 解码 / 缓冲档位 / AAC 优先 / 隧道 / 进度跳转 / 播放暂停 / 字幕偏移。
 * 轨道选择与字幕增删仍走 [Players] 直调（它们依赖 UI 侧的局部列表状态，暂不强行收敛）。
 */
sealed interface PlaybackIntent {

    data class SetSpeed(val speed: Float) : PlaybackIntent

    data class SetScale(val mode: Players.ScaleMode) : PlaybackIntent

    data class SetKernel(val kernel: Players.Kernel) : PlaybackIntent

    data class SetDecode(val decode: Players.Decode) : PlaybackIntent

    data class SetBufferTier(val tier: Players.BufferTier) : PlaybackIntent

    data class SetAacFirst(val enabled: Boolean) : PlaybackIntent

    data class SetTunnel(val enabled: Boolean) : PlaybackIntent

    data class SeekTo(val positionMs: Long) : PlaybackIntent

    data class SetSubtitleOffset(val offsetMs: Long) : PlaybackIntent

    data class SelectAudioTrack(val option: Players.TrackOption?) : PlaybackIntent

    data class SelectTextTrack(val option: Players.TrackOption?) : PlaybackIntent

    data object TogglePlayPause : PlaybackIntent
}

/** 命令执行入口：唯一的调度点，UI 侧只依赖它 */
object PlaybackAction {

    fun dispatch(intent: PlaybackIntent) {
        PlaybackLog.record("Action", describe(intent))
        when (intent) {
            is PlaybackIntent.SetSpeed -> Players.setSpeed(intent.speed)
            is PlaybackIntent.SetScale -> Players.setScaleMode(intent.mode)
            is PlaybackIntent.SetKernel -> Players.setKernel(intent.kernel)
            is PlaybackIntent.SetDecode -> Players.setDecode(intent.decode)
            is PlaybackIntent.SetBufferTier -> Players.setBufferTier(intent.tier)
            is PlaybackIntent.SetAacFirst -> Players.setAacFirst(intent.enabled)
            is PlaybackIntent.SetTunnel -> Players.setTunnel(intent.enabled)
            is PlaybackIntent.SeekTo -> Players.seekTo(intent.positionMs)
            is PlaybackIntent.SetSubtitleOffset -> Players.setSubtitleOffset(intent.offsetMs)
            is PlaybackIntent.SelectAudioTrack -> Players.selectTrack(intent.option, C.TRACK_TYPE_AUDIO)
            is PlaybackIntent.SelectTextTrack -> Players.selectTrack(intent.option, C.TRACK_TYPE_TEXT)
            PlaybackIntent.TogglePlayPause -> Players.playPause()
        }
    }

    private fun describe(intent: PlaybackIntent): String = when (intent) {
        is PlaybackIntent.SetSpeed -> "speed=${intent.speed}"
        is PlaybackIntent.SetScale -> "scale=${intent.mode.name}"
        is PlaybackIntent.SetKernel -> "kernel=${intent.kernel.name}"
        is PlaybackIntent.SetDecode -> "decode=${intent.decode.name}"
        is PlaybackIntent.SetBufferTier -> "buffer=${intent.tier.multiplier}"
        is PlaybackIntent.SetAacFirst -> "aacFirst=${intent.enabled}"
        is PlaybackIntent.SetTunnel -> "tunnel=${intent.enabled}"
        is PlaybackIntent.SeekTo -> "seek=${intent.positionMs}"
        is PlaybackIntent.SetSubtitleOffset -> "subOffset=${intent.offsetMs}"
        is PlaybackIntent.SelectAudioTrack -> "audioTrack=${intent.option?.name}"
        is PlaybackIntent.SelectTextTrack -> "textTrack=${intent.option?.name}"
        PlaybackIntent.TogglePlayPause -> "togglePlayPause"
    }
}