package com.ican.tvplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏毛玻璃用的 backdrop。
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
    // 门禁与底栏一致：textureBlur 走 RuntimeShader，需要 API 33+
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
 * **参数严格照 MIUI X 示例的 `BlurredBar()` 普通态取**
 * （`miuix-0.9.4/example/shared/.../utils/PageUtils.kt`，`blurStyle = 0`）：
 * `textureBlur(blurRadius = 25dp)` + 叠色 `surface @ 0.8`，不做饱和度调整；
 * 抗色带的噪声（`noiseCoefficient = 0.0045`）由 `textureBlur` 自带。
 * 观感是「强糊 + 薄底」——能明显看见后面内容在流动，再盖一层 80% 底色。
 *
 * 旧实现是 KernelSU 那套底层 `drawBackdrop` 自调参数（4dp + vibrancy 1.5 + 0.85 叠色），
 * 观感是「弱糊 + 厚底」、几乎像纯色，和 MIUI X 明显不同，已弃用。
 *
 * 采样扩边不用手写：`blur()` 会按核半径自己算 padding。
 */
@Composable
fun Modifier.barBlurBackground(
    baseColor: Color,
    /**
     * 允许内容阴影画出顶栏外多少。textureBlur 会把顶栏内容录进离屏层，
     * 不扩边时 COUI 材质按钮/搜索栏的 16dp 阴影会在顶栏底部被硬切出一条分界线。
     */
    shadowOverflow: Dp = 0.dp,
): Modifier {
    val backdrop = LocalBarBlurBackdrop.current
    // 顶栏磨砂只跟「模糊」开关走：液态玻璃只控制底栏，
    // 采样层即使因为玻璃而存在，也不能让顶栏跟着变糊
    if (backdrop == null || !LocalBarBlurEnabled.current) return this.background(baseColor)
    val blend = remember(baseColor) { listOf(BlendColorEntry(baseColor.copy(alpha = 0.8f))) }
    val blurShape = remember(shadowOverflow) {
        if (shadowOverflow > 0.dp) InsetRectangleShape(shadowOverflow) else RectangleShape
    }
    val blur = Modifier.textureBlur(
        backdrop = backdrop,
        shape = blurShape,
        blurRadius = 25f,
        colors = BlurDefaults.blurColors(blendColors = blend),
    )
    return if (shadowOverflow > 0.dp) {
        this
            .layerOverflowOuter(shadowOverflow)
            .then(blur)
            .layerOverflowInner(shadowOverflow)
    } else {
        this.then(blur)
    }
}

/** 扩边层里只把毛玻璃底色画回原始顶栏范围，阴影仍可在扩出的缓冲区内绘制。 */
private class InsetRectangleShape(private val inset: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val extra = with(density) { inset.roundToPx().toFloat() }
        return Outline.Rectangle(Rect(extra, extra, size.width - extra, size.height - extra))
    }
}

private fun Modifier.layerOverflowOuter(overflow: Dp): Modifier = layout { measurable, constraints ->
    val extra = overflow.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra, vertical = 2 * extra))
    layout(placeable.width - 2 * extra, placeable.height - 2 * extra) {
        placeable.place(-extra, -extra)
    }
}

private fun Modifier.layerOverflowInner(overflow: Dp): Modifier = layout { measurable, constraints ->
    val extra = overflow.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = -2 * extra, vertical = -2 * extra))
    layout(placeable.width + 2 * extra, placeable.height + 2 * extra) {
        placeable.place(extra, extra)
    }
}
