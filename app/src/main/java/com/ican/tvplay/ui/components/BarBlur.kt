package com.ican.tvplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.components.liquid.vibrancy
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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
fun BarBlurHost(
    /** 是否创建采样层。模糊或液态玻璃任一开启都要有：底栏玻璃复用同一份内容层 */
    enabled: Boolean = LocalBarBlurEnabled.current,
    /** 把创建出的采样层上报给外层，供底栏复用，避免同一页内容每帧被录制两遍 */
    onBackdrop: (LayerBackdrop?) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val backdrop = rememberBarBlurBackdrop(enabled)
    SideEffect { onBackdrop(backdrop) }
    CompositionLocalProvider(LocalBarBlurBackdrop provides backdrop) {
        content()
    }
}

@Composable
fun rememberBarBlurBackdrop(enabled: Boolean): LayerBackdrop? {
    // 门禁与底栏一致：drawBackdrop 走 RuntimeShader，需要 API 33+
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
 * 顶栏背景：模糊开 → 整块毛玻璃，关 → 原来的 [baseColor] 纯色。
 *
 * **参数与底栏毛玻璃态逐项对齐**（`FloatingBottomBar.kt` 的 `drawBackdrop`）：
 * 采样扩边 40dp、`vibrancy()` 饱和度 1.5、`blur(8.dp)`、叠色 alpha 0.85——同一套 `drawBackdrop`
 * 管线，所以两栏的糊度/透度/色感是同一种材质。
 *
 * 唯一的刻意差异是**叠色色值**：这里必须用调用方原色 `baseColor`（= `surface`），
 * 底栏用 `surfaceContainer`。本项目色板里两者不同值
 * （`surface` = `#F7F7F7` 浅 / `#000000` 深；`surfaceContainer` = `#FFFFFF` / `#242424`），
 * 顶栏套 surfaceContainer 会在浅色下发白、深色下发灰，和页面底色脱节（踩过）。
 */
@Composable
fun Modifier.barBlurBackground(baseColor: Color): Modifier {
    val backdrop = LocalBarBlurBackdrop.current
    // 顶栏磨砂只跟「模糊」开关走：液态玻璃只控制底栏，
    // 采样层即使因为玻璃而存在，也不能让顶栏跟着变糊
    if (backdrop == null || !LocalBarBlurEnabled.current) return this.background(baseColor)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { RectangleShape },
        effects = {
            // 采样扩边 12dp：4dp 模糊只需 ≥4dp 外扩，留 3 倍余量足够，不会出现边缘拉丝
            padding = 12.dp.toPx()
            vibrancy()
            // 糊度 4dp：对齐 KernelSU 原值（原为 8dp，观感更糊但采样面积与像素量都更大）
            blur(4.dp.toPx(), 4.dp.toPx())
        },
        onDrawSurface = { drawRect(baseColor.copy(0.85f)) },
    )
}
