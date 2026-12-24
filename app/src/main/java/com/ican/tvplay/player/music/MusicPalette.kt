package com.ican.tvplay.player.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ican.tvplay.ui.theme.BrandViolet
import com.ican.tvplay.ui.theme.LocalDarkTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 音乐播放页色板：与 CatTV v1.4.6 关闭双氛围时一致，直接跟随应用当前主题 */
data class MusicScheme(
    val surface: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceBright: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val error: Color,
    val onError: Color,
)

@Composable
fun rememberMusicScheme(): MusicScheme {
    val base = MiuixTheme.colorScheme
    val dark = LocalDarkTheme.current
    return remember(dark) {
        val violetOn = if (BrandViolet.luminance() > 0.30f) Color.Black else Color.White
        if (dark) {
            MusicScheme(
                surface = base.surface,
                surfaceContainer = base.surfaceContainer,
                surfaceContainerHigh = base.surfaceContainerHigh,
                surfaceBright = base.surfaceContainerHigh,
                onSurface = base.onSurface,
                onSurfaceVariant = base.onSurfaceVariantSummary,
                primary = base.primary,
                onPrimary = base.onPrimary,
                tertiary = BrandViolet,
                onTertiary = violetOn,
                error = base.error,
                onError = Color.White,
            )
        } else {
            // 对齐 CatTV 1.4.6 音乐页浅色观感：浅紫白底、纯黑文字/图标、外胶囊灰紫 + 分段浅底
            MusicScheme(
                surface = Color(0xFFFBF7FF),
                surfaceContainer = Color(0xFFF5F3FB),
                surfaceContainerHigh = Color(0xFFECE6F0),
                surfaceBright = Color(0xFFFBF7FF),
                onSurface = Color(0xFF000000),
                onSurfaceVariant = Color(0xFF1D1B20),
                primary = base.primary,
                onPrimary = base.onPrimary,
                tertiary = BrandViolet,
                onTertiary = violetOn,
                error = base.error,
                onError = Color.White,
            )
        }
    }
}