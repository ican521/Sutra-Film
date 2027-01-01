package com.ican.tvplay.ui.coui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ican.tvplay.ui.components.barContainerColor
import com.ican.tvplay.ui.theme.LocalDarkTheme
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.IconButtonDefaults
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.BlurColors
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.TopAppBarGlowDefaults
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.progressiveTextureBlur
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.ChevronBackward
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 顶栏渐进模糊溢出带统一高度：设置首页与全部二级页共用 COUI 原生 24dp。 */
val CouiTopBarGlowExtraHeight = 24.dp

/** 设置类顶栏左右边距固定 16dp（对齐下方分组卡片），不走 COUI 响应式 16/24/40dp。 */
private val TopBarHorizontalPadding = 16.dp

/** 二级页 COUI 渐进模糊用的页面级 backdrop；模糊关闭或系统不支持时返回 null。 */
@Composable
fun rememberCouiPageBackdrop(enabled: Boolean, backgroundColor: Color): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = backgroundColor)
}

fun LazyListState.glowScrollOffsetPx(): () -> Float = {
    if (firstVisibleItemIndex > 0) Float.MAX_VALUE else firstVisibleItemScrollOffset.toFloat()
}

fun LazyGridState.glowScrollOffsetPx(): () -> Float = {
    if (firstVisibleItemIndex > 0) Float.MAX_VALUE else firstVisibleItemScrollOffset.toFloat()
}

/**
 * 项目定制顶栏渐进模糊：滚动偏移为 0 时整层不绘制，避免溢出带渐变压到未滚动时的第一行内容；
 * 开始滚动后整层（模糊 + 渐变底色）按 30dp 渐显节奏整体淡入。
 * 渐变底色采用 24 段平滑曲线（1 - smoothstep），避免 COUI 三色标出现明显分段。
 */
@Composable
fun CouiTopBarGlow(
    backdrop: LayerBackdrop,
    scrollOffsetPx: () -> Float,
    isDark: Boolean,
    baseColor: Color,
    modifier: Modifier = Modifier,
    /** 可选外部显隐进度（0..1）：用于下拉过界等需要延迟淡出的场景；null 时沿用滚动偏移比例 */
    alphaOverride: (() -> Float)? = null,
) {
    val thresholdPx = with(LocalDensity.current) { 30.dp.toPx() }
    val currentOffset = rememberUpdatedState(scrollOffsetPx)
    val currentAlphaOverride = rememberUpdatedState(alphaOverride)
    val active by remember {
        derivedStateOf {
            val override = currentAlphaOverride.value
            if (override != null) override() > 0.001f else currentOffset.value() > 0f
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val override = currentAlphaOverride.value
                alpha = (override?.invoke() ?: (scrollOffsetPx() / thresholdPx)).coerceIn(0f, 1f)
            },
    ) {
        if (active) {
            CouiSmoothTopBarGlowLayer(
                backdrop = backdrop,
                isDark = isDark,
                baseColor = baseColor,
            )
        }
    }
}

private const val SmoothGlowGradientSteps = 24

/** 用 progressiveTextureBlur 叠加多段平滑底色渐变，其余模糊参数保持 COUI 原生值。 */
@Composable
private fun BoxScope.CouiSmoothTopBarGlowLayer(
    backdrop: LayerBackdrop,
    isDark: Boolean,
    baseColor: Color,
) {
    val density = LocalDensity.current.density
    val gradient = remember(baseColor, isDark) {
        val gradientColor = if (isDark) TopAppBarGlowDefaults.DarkGradientColor else baseColor
        val maxAlpha = if (isDark) 0.4f else 1f
        val stops = Array(SmoothGlowGradientSteps + 1) { index ->
            val t = index / SmoothGlowGradientSteps.toFloat()
            val smooth = t * t * (3f - 2f * t)
            t to gradientColor.copy(alpha = maxAlpha * (1f - smooth))
        }
        Brush.verticalGradient(*stops)
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithContent {
                drawContent()
                drawRect(brush = gradient)
            }
            .progressiveTextureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                // COUI 的 30px 是原始像素，这里按密度换算后交给 dp 口径的模糊修饰符
                blurRadius = (TopAppBarGlowDefaults.BlurRadiusPx / density).coerceAtLeast(0f),
                gradient = TopAppBarGlowDefaults.Gradient,
                colors = BlurColors(),
            ),
    )
}

/** 统一的 COUI 返回按钮：IconButton + 纯左向 ChevronBackward；二级页默认关闭材质效果。 */
@Composable
fun CouiBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = COUITheme.colorScheme.labelPrimary,
    material: Boolean = false,
    backgroundColor: Color = Color.Unspecified,
    cornerRadius: Dp = IconButtonDefaults.CornerRadius,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        material = material,
        backgroundColor = backgroundColor,
        cornerRadius = cornerRadius,
    ) {
        CouiIcon(
            imageVector = COUIIcons.ChevronBackward,
            contentDescription = "返回",
            tint = tint,
        )
    }
}

/**
 * COUI 二级页顶栏：固定收起态小标题（左对齐）+ COUI 返回按钮 + 与设置首页同源的渐进模糊。
 *
 * 标题固定为 COUI SmallTopAppBar 的小标题，不经过大标题阶段、不随滚动缩放；
 * 返回按钮用 COUI IconButton 配纯左向折角 ChevronBackward（不用带横杠的 Back 图标）。
 * 模糊带高度按 52dp 栏体加 COUI 原生 24dp 溢出渐隐带计算，透明端落在栏底下方 24dp。
 */
@Composable
fun CouiSecondaryTopBar(
    title: String,
    onBack: (() -> Unit)?,
    backdrop: LayerBackdrop?,
    scrollOffsetPx: () -> Float,
    modifier: Modifier = Modifier,
    barColor: Color = barContainerColor(),
) {
    CouiSettingsTheme {
        val isDark = LocalDarkTheme.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val glowHeight = statusBarTop + TopAppBarDefaults.CollapsedHeight + CouiTopBarGlowExtraHeight
        val navigationIcon: @Composable () -> Unit = {
            if (onBack != null) {
                CouiBackButton(onClick = onBack)
            }
        }
        if (backdrop != null) {
            Layout(
                content = {
                    CouiTopBarGlow(
                        backdrop = backdrop,
                        scrollOffsetPx = scrollOffsetPx,
                        isDark = isDark,
                        baseColor = barColor,
                    )
                    SmallTopAppBar(
                        title = title,
                        modifier = modifier,
                        color = Color.Transparent,
                        titleColor = MiuixTheme.colorScheme.onBackground,
                        titlePadding = TopBarHorizontalPadding,
                        navigationIconPadding = TopBarHorizontalPadding,
                        actionIconPadding = TopBarHorizontalPadding,
                        showDivider = false,
                        navigationIcon = navigationIcon,
                    )
                },
            ) { measurables, constraints ->
                val glowPlaceable = measurables.first().measure(
                    Constraints.fixed(constraints.maxWidth, glowHeight.roundToPx()),
                )
                val barPlaceable = measurables.last().measure(constraints)
                layout(barPlaceable.width, barPlaceable.height) {
                    glowPlaceable.placeRelative(0, 0)
                    barPlaceable.placeRelative(0, 0)
                }
            }
        } else {
            SmallTopAppBar(
                title = title,
                modifier = modifier,
                color = barColor,
                titleColor = MiuixTheme.colorScheme.onBackground,
                titlePadding = TopBarHorizontalPadding,
                navigationIconPadding = TopBarHorizontalPadding,
                actionIconPadding = TopBarHorizontalPadding,
                showDivider = false,
                navigationIcon = navigationIcon,
            )
        }
    }
}