package com.ican.tvplay.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * COUI `CouiShape` 等半径 Lp 零等值线圆角。
 * 曲线公式照搬 COUI `com.itos.coui.shape.CouiShape`，默认 `cornerWeight = 3f`。
 */
@Immutable
data class CouiShape(
    val radius: Dp,
    val cornerWeight: Float = 3f,
) : Shape {

    init {
        require(radius.value.isFinite() && radius.value >= 0f) { "圆角半径必须为有限非负值" }
        require(cornerWeight.isFinite() && cornerWeight >= 2f) { "圆角权重必须不小于 2" }
    }

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = (radius.value * density.density).coerceIn(0f, size.minDimension.coerceAtLeast(0f) / 2f)
        if (r == 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val sample = sampleHalfCorner(r, cornerWeight.toDouble())
        val path = Path()
        path.moveTo(r, 0f)
        repeat(4) { corner ->
            appendCorner(path, size, r, corner, sample)
        }
        path.close()
        return Outline.Generic(path)
    }

    private class HalfCornerSample(
        val segments: Int,
        val diagonal: Double,
        val halfCorner: DoubleArray,
    )

    private fun sampleHalfCorner(r: Float, weight: Double): HalfCornerSample {
        val diagonal = 0.5.pow(1.0 / weight)
        val segments = ceil(sqrt(r * (weight - 1.0) * diagonal / (4.0 * 0.05))).toInt()
            .coerceAtLeast(1)
        val halfCorner = DoubleArray(segments + 1) { index ->
            (1.0 - (diagonal * index / segments).pow(weight)).pow(1.0 / weight)
        }
        return HalfCornerSample(segments, diagonal, halfCorner)
    }

    private fun appendCorner(
        path: Path,
        size: Size,
        r: Float,
        corner: Int,
        sample: HalfCornerSample,
    ) {
        val segments = sample.segments
        val diagonal = sample.diagonal
        val halfCorner = sample.halfCorner
        for (index in 0..segments * 2) {
            val firstHalf = index <= segments
            val halfIndex = if (firstHalf) index else segments * 2 - index
            val a = diagonal * halfIndex / segments
            val b = halfCorner[halfIndex]
            val x = (r * if (firstHalf) a else b).toFloat()
            val y = (r * if (firstHalf) b else a).toFloat()
            when (corner) {
                0 -> path.lineTo(size.width - r + x, r - y)
                1 -> path.lineTo(size.width - r + y, size.height - r + x)
                2 -> path.lineTo(r - x, size.height - r + y)
                else -> path.lineTo(r - y, r - x)
            }
        }
    }
}
