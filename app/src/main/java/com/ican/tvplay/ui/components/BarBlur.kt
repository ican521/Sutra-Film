package com.ican.tvplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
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
fun BarBlurHost(content: @Composable () -> Unit) {
    val backdrop = rememberBarBlurBackdrop(LocalBarBlurEnabled.current)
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
    if (backdrop == null) return this.background(baseColor)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { RectangleShape },
        effects = {
            padding = 40.dp.toPx()
            vibrancy()
            blur(8.dp.toPx(), 8.dp.toPx())
        },
        onDrawSurface = { drawRect(baseColor.copy(0.85f)) },
    )
}

// ───────────────────────────── 顶栏渐隐遮罩（纯遮罩，可选物） ─────────────────────────────
//
// 与上面的毛玻璃是**两种互不相干**的顶栏外观：毛玻璃要离屏层 + RenderEffect + 每帧一趟 shader；
// 这里全部是 `drawBehind` 里的一个垂直渐变矩形，没有离屏层、没有 shader、不吃 RuntimeShader 能力
// （Android 12 以下照样能用）。

/** 遮罩开关本身。只决定「收藏页顶栏画不画遮罩」，不改写任何其它开关。 */
val LocalBarScrimEnabled = staticCompositionLocalOf { false }

/**
 * 「化开段」的缓出曲线：偶数位是**段内**相对位置（0 = 状态栏底边，1 = 带子底部），
 * 奇数位是该处的 alpha 乘数。
 *
 * 不能照搬 KernelSU 的绝对停点（0.82 → 0.85）：那是相对它自己那条很矮的带子
 * （状态栏 + 很小的溢出）算的比例。我们的带子还多出 52dp 标题 + 24dp 溢出，
 * 同样百分比搬过来就变成「整片近乎不透明 + 最后 18% 突然掉到 0」，
 * 海报上会出现一条横棱。所以只搬它的**形状**，位置按段内比例重新分布。
 */
private val SCRIM_TAIL_CURVE = floatArrayOf(
    0.30f, 0.78f,
    0.55f, 0.50f,
    0.78f, 0.22f,
    1.00f, 0.00f,
)

/**
 * 顶栏遮罩进度：`0` = 停在顶部（完全透明），`1` = 已上滑过 [distance]（顶部全不透明）。
 *
 * 只存一个 scroll 偏移量，`progress` 是算出来的：读 `progress` 就等于读那个 State，
 * 所以在 `drawBehind` 里读只触发重绘，不会重组、不会重新测量。
 */
@Stable
class BarScrimState internal constructor(private val distancePx: Float) {

    private var scrolledPx by mutableFloatStateOf(0f)

    val progress: Float
        get() = (scrolledPx / distancePx).coerceIn(0f, 1f)

    /** 累加内容自己消费掉的纵向滚动量（往上看内容为负），夹在 [0, distancePx]。 */
    internal fun onScroll(consumedY: Float) {
        if (consumedY == 0f) return
        scrolledPx = (scrolledPx - consumedY).coerceIn(0f, distancePx)
    }
}

/** 建一份遮罩进度；[distance] 是「从贴顶到完全不透明」需要的上滑距离。 */
@Composable
fun rememberBarScrimState(distance: Dp = 80.dp): BarScrimState {
    val distancePx = with(LocalDensity.current) { distance.toPx() }.coerceAtLeast(1f)
    return remember(distancePx) { BarScrimState(distancePx) }
}

/**
 * 把内容层的纵向滚动量灌进 [state]。
 *
 * 只读 `consumed`、一律返回 [Offset.Zero]，不截流、不接管列表的 `LazyListState`，
 * 所以回顶时偏移量自然被减回 0，遮罩跟着淡回贴顶状态。
 */
@Composable
fun Modifier.barScrimScroll(state: BarScrimState): Modifier {
    val connection = remember(state) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                state.onScroll(consumed.y)
                return Offset.Zero
            }
        }
    }
    return this.nestedScroll(connection)
}

/**
 * 顶栏遮罩本体，形状参考 KernelSU manager 的无模糊回退分支
 * （`GlassScreenSearch.kt` 的 `Brush.verticalGradient`），但**停点按段内比例归一化**：
 *
 * ```
 * 0f      -> 完全不透明（屏幕顶端）
 * end     -> 完全不透明（状态栏最底部，占比 [solidEnd]）
 * 段内 30% -> 0.78      ┐
 * 段内 55% -> 0.50      │ 缓出曲线，越往下越透
 * 段内 78% -> 0.22      ┘
 * 1f      -> 全透
 * ```
 *
 * 直接照抄它的绝对停点会失效，原因见 [SCRIM_TAIL_CURVE] 的说明。
 *
 * 颜色语义是「内容溶解进页面底色」：调用方传页面底色（`surface`），白卡片滑进来时
 * 结果等价于「卡片和底一起淡出」，不会像盖了层灰雾。
 *
 * `progress` 传 lambda 而不是值：在 draw 阶段读取，进度变化只让这块重画。
 */
fun Modifier.barScrimBackground(
    baseColor: Color,
    solidEnd: Float,
    progress: () -> Float,
): Modifier = this.drawBehind {
    val p = progress().coerceIn(0f, 1f)
    // 贴顶完全透明（p = 0 一笔不画），上滑到底上段全不透明，下沿全透
    if (p <= 0.002f) return@drawBehind
    val end = solidEnd.coerceIn(0f, 0.90f)
    val span = 1f - end
    // 状态栏高到把带子吃满：退化成一块实心，没有段可化
    if (span <= 0.01f) {
        drawRect(baseColor.copy(alpha = p))
        return@drawBehind
    }
    val stops = buildList {
        add(0f to baseColor.copy(alpha = p))
        add(end to baseColor.copy(alpha = p))
        var i = 0
        while (i + 1 < SCRIM_TAIL_CURVE.size) {
            add(
                (end + span * SCRIM_TAIL_CURVE[i]) to
                    baseColor.copy(alpha = SCRIM_TAIL_CURVE[i + 1] * p),
            )
            i += 2
        }
    }.toTypedArray()
    drawRect(brush = Brush.verticalGradient(*stops))
}

/**
 * 顶栏背景总入口（收藏页用）：遮罩开关开 → **顶栏自己不画底**（`Modifier`，让内容从下面透上来，
 * 由内容层顶部那条渐变负责遮）；关 → 原 [barBlurBackground] 路径，一字不改。
 *
 * 两者同时开着时**遮罩优先**（同一块顶栏只能画一种底），这只是渲染取舍：
 * 两个开关的状态各自独立，谁也不会去改写谁。
 */
@Composable
fun Modifier.barTopBackground(baseColor: Color): Modifier =
    if (LocalBarScrimEnabled.current) this else barBlurBackground(baseColor)
