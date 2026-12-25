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
                // 底栏分段按钮底色：深色 surfaceContainerHigh 与胶囊底色同为 #242424 会看不到分段，
                // 用高一档的 surfaceContainerHighest（#2D2D2D）补齐与浅色一致的「胶囊轨道 + 分段按钮」层次
                surfaceBright = base.surfaceContainerHighest,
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
            // 浅色档表面层级统一跟 miuix 当前主题（与项目根底色一致），不再用 CatTV 的浅紫白硬编码
            MusicScheme(
                surface = base.surface,
                surfaceContainer = base.surfaceContainer,
                surfaceContainerHigh = base.surfaceContainerHigh,
                surfaceBright = base.surfaceContainerHigh,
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