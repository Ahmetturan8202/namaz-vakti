package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/**
 * Subtle, theme-aware architectural canvas background using semantic Material 3 colors.
 * Adapts automatically to dark and light system themes with understated geometric warmth.
 */
@Composable
fun IslamicPatternBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val topSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val accentGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val patternColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.03f)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topSurface, baseBg, baseBg)
                )
            )

            // Gentle top-end warm amber aura for quiet atmospheric depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentGlow, Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.85f, size.height * 0.08f)
            )

            // Restrained 8-point geometric lattice in low contrast
            val step = 132f
            val starRadius = 24f
            val innerRadius = 13f
            val cols = (size.width / step).toInt() + 2
            val rows = (size.height / step).toInt() + 2

            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val cx = c * step + if (r % 2 == 1) step / 2f else 0f
                    val cy = r * step
                    val path = Path()
                    for (i in 0 until 16) {
                        val angle = Math.toRadians((i * 22.5) - 90.0)
                        val radius = if (i % 2 == 0) starRadius else innerRadius
                        val x = cx + (radius * cos(angle)).toFloat()
                        val y = cy + (radius * sin(angle)).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(
                        path = path,
                        color = patternColor,
                        style = Stroke(width = 1f)
                    )
                }
            }
        }

        content()
    }
}
