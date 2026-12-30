package com.gymtrack.ultra.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymtrack.ultra.ui.theme.GtColors

/** Skrzynka z nagrodą. [open] 0…1 = uchylenie wieka, [glow] = kolor światła ze środka. */
@Composable
fun ChestArt(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    open: Float = 0f,
    glow: Color = GtColors.Lime,
) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 100f
        scale(scale = k, pivot = Offset.Zero) {
            val wood = Brush.verticalGradient(listOf(Color(0xFF4A515A), Color(0xFF2C3138)), startY = 26f, endY = 88f)
            if (open > 0f) {
                drawCircle(
                    Brush.radialGradient(listOf(glow.copy(alpha = 0.7f * open), Color.Transparent), center = Offset(50f, 46f), radius = 48f),
                    radius = 48f,
                    center = Offset(50f, 46f),
                )
            }
            drawRoundRect(wood, Offset(14f, 50f), Size(72f, 36f), CornerRadius(7f, 7f))
            drawRect(GtColors.Lime, Offset(14f, 62f), Size(72f, 4f))
            rotate(degrees = -32f * open, pivot = Offset(16f, 50f)) {
                drawRoundRect(wood, Offset(12f, 28f), Size(76f, 24f), CornerRadius(11f, 11f))
                drawRect(GtColors.Lime, Offset(12f, 46f), Size(76f, 4f))
            }
            drawRoundRect(GtColors.Lime, Offset(43f, 46f), Size(14f, 17f), CornerRadius(4f, 4f))
            drawCircle(GtColors.OnLime, radius = 2.6f, center = Offset(50f, 54f))
        }
    }
}
