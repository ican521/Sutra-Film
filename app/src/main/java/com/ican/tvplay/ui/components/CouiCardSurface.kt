package com.ican.tvplay.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner

/**
 * 卡片底色 + 圆角裁剪的共享入口：直接复用 COUI `Card` 内部同款的超椭圆 surface。
 * 首页 Hero / 榜单等自绘外壳卡片统一走这里，圆角半径和曲线与 COUI `Card` 保持一致。
 */
@Composable
fun Modifier.couiCardSurface(
    color: Color,
    cornerRadius: Dp = Spacing.corner,
): Modifier = squircleSurface(
    color = color,
    cornerRadius = cornerRadius,
    weight = COUIRoundCorner.Normal.Weight,
)
