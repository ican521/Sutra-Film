package com.ican.tvplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏毛玻璃用的 backdrop（照搬 KernelSU `BlurExt.rememberBlurBackdrop`）。
 *
 * 开关关掉、或系统不支持 RenderEffect（Android 12 以下）时返回 null，
 * 页面与顶栏保持原样，一点副作用都没有。
 */
val LocalBarBlurBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/** 模糊开关本身（页面级 backdrop 需要它决定是否创建图层）。 */
val LocalBarBlurEnabled = staticCompositionLocalOf { false }

/**
 * 页面级毛玻璃宿主：给每个页面**自己一份** backdrop，页面内容用 [barBackdropLayer] 登记、
 * 顶栏用 [barBlurBackground] 采样。
 *
 * 为什么不用全局一份：一个 `LayerBackdrop` 同一时刻只能被一个 `layerBackdrop` 修饰符登记。
 * 一级页面 4 个 Tab 常驻组合、二级页 push 时上一页仍在组合里，共用一份会互相顶掉，
 * 结果是采样不到内容、栏直接变透明（踩过）。每页一份互不干扰。
 */
@Composable
fun BarBlurHost(content: @Composable () -> Unit) {
    val backdrop = rememberBarBlurBackdrop(LocalBarBlurEnabled.current)
    CompositionLocalProvider(LocalBarBlurBackdrop provides backdrop) {
        content()
    }
}

@Composable
fun rememberBarBlurBackdrop(enabled: Boolean): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    val surfaceColor = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}

/**
 * 把页面滚动内容挂进 backdrop 层，供顶栏/底栏采样。
 * 只作用在「顶栏下面的那层内容」上，顶栏本身不参与，避免采样到自己。
 */
@Composable
fun Modifier.barBackdropLayer(): Modifier {
    val backdrop = LocalBarBlurBackdrop.current
    return if (backdrop != null) this.layerBackdrop(backdrop) else this
}

/**
 * 顶栏底色：始终返回主题 surface 纯色，模糊与否由 [barBlurBackground] 决定怎么画。
 */
@Composable
fun barContainerColor(): Color = MiuixTheme.colorScheme.surface

/**
 * 顶栏背景：模糊开 → 背景整块毛玻璃（surface 62% + blur 25），关 → 就是原来的 [baseColor] 纯色。
 * 用法和 `Modifier.background(baseColor)` 等价，只是多了一种毛玻璃可能。
 */
@Composable
fun Modifier.barBlurBackground(baseColor: Color): Modifier {
    val backdrop = LocalBarBlurBackdrop.current
    return if (backdrop == null) {
        this.background(baseColor)
    } else {
        this.textureBlur(
            backdrop = backdrop,
            shape = RectangleShape,
            blurRadius = 14f,
            colors = BlurColors(
                blendColors = listOf(
                    // 顶栏要比底栏更透：0.87（KernelSU 原值）像一块实心条。
                    // blurRadius 同降到 14f（25f 糊成一片雾），内容滚过时能隐约看出轮廓。
                    BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.45f)),
                ),
            ),
        )
    }
}
