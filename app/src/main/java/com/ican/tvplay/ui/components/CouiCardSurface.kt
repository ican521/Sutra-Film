package com.ican.tvplay.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.squircleClip
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner

/**
 * 卡片底色 + 圆角裁剪的共享入口：直接复用 COUI `Card` 内部同款的超椭圆 surface。
 * 全项目 16dp 卡片、列表行与自绘面板统一走这里，圆角半径和曲线与 COUI `Card` 保持一致。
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

/** 只裁剪内容、不铺底色的 COUI 超椭圆裁剪入口，用于需要保留自身底色/水波纹的面板。 */
@Composable
fun Modifier.couiCardClip(
    cornerRadius: Dp = Spacing.corner,
): Modifier = squircleClip(
    cornerRadius = cornerRadius,
    weight = COUIRoundCorner.Normal.Weight,
)

/** 需要 Shape 参数的组件（border / tvCardEffect 等）使用的 COUI 超椭圆 Shape。 */
fun couiCardShape(cornerRadius: Dp = Spacing.corner): Shape =
    SquircleShape(cornerRadius, COUIRoundCorner.Normal.Weight)
