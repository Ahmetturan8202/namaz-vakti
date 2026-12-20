package com.example.ui.theme

import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath

/**
 * M3 Expressive organic shapes built on androidx.graphics.shapes.
 */
object ExpressivePolygons {
    val Circle: RoundedPolygon by lazy {
        RoundedPolygon.circle(numVertices = 10)
    }

    val Scallop: RoundedPolygon by lazy {
        RoundedPolygon.star(
            numVerticesPerRadius = 8,
            innerRadius = 0.78f,
            rounding = CornerRounding(0.32f)
        )
    }

    val Sunny: RoundedPolygon by lazy {
        RoundedPolygon.star(
            numVerticesPerRadius = 12,
            innerRadius = 0.85f,
            rounding = CornerRounding(0.24f)
        )
    }

    val Clover: RoundedPolygon by lazy {
        RoundedPolygon.star(
            numVerticesPerRadius = 4,
            innerRadius = 0.62f,
            rounding = CornerRounding(0.38f)
        )
    }

    val Squircle: RoundedPolygon by lazy {
        RoundedPolygon.rectangle(
            width = 2f,
            height = 2f,
            rounding = CornerRounding(0.42f)
        )
    }
}

class RoundedPolygonShape(
    private val polygon: RoundedPolygon
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val androidPath = android.graphics.Path()
        polygon.toPath(androidPath)
        val matrix = Matrix().apply {
            val scaleX = size.width / 2f
            val scaleY = size.height / 2f
            setScale(scaleX, scaleY)
            postTranslate(size.width / 2f, size.height / 2f)
        }
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val androidPath = android.graphics.Path()
        morph.toPath(progress.coerceIn(0f, 1f), androidPath)
        val matrix = Matrix().apply {
            setScale(size.width / 2f, size.height / 2f)
            postTranslate(size.width / 2f, size.height / 2f)
        }
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

@Composable
fun rememberMorph(start: RoundedPolygon, end: RoundedPolygon): Morph =
    remember(start, end) { Morph(start, end) }

/**
 * Measured Liquid Glass surface strictly restricted to floating bars and sheet headers.
 * Blur is applied ONLY to the background frosted layer — foreground text/icons are never blurred.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(AppDimens.GlassBarRadius),
    shadowElevation: Dp = 8.dp,
    tintColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val highContrast = LocalHighContrastMode.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val baseTint = tintColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val backdropAlpha = when {
        highContrast -> 0.96f
        isDark -> 0.80f
        else -> 0.86f
    }

    val topGlowColor = if (isDark) {
        Color.White.copy(alpha = if (highContrast) 0.16f else 0.14f)
    } else {
        Color.White.copy(alpha = if (highContrast) 0.80f else 0.65f)
    }
    val rimColor = if (highContrast) {
        MaterialTheme.colorScheme.outline
    } else if (isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.shadowElevation = shadowElevation.toPx()
                this.shape = shape
                clip = false
            }
            .clip(shape)
    ) {
        // Background frosted layer (only this layer receives Android 12+ RenderEffect blur)
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (!highContrast && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        renderEffect = RenderEffect
                            .createBlurEffect(22f, 22f, Shader.TileMode.CLAMP)
                            .asComposeRenderEffect()
                    }
                }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            baseTint.copy(alpha = backdropAlpha),
                            MaterialTheme.colorScheme.surfaceContainer.copy(
                                alpha = (backdropAlpha + 0.06f).coerceAtMost(0.98f)
                            )
                        )
                    )
                )
        )

        // Subtle inner specular highlight along top edge (unblurred)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to topGlowColor,
                        0.38f to Color.Transparent
                    )
                )
                .border(
                    border = BorderStroke(
                        width = if (highContrast) 1.5.dp else 1.dp,
                        color = rimColor
                    ),
                    shape = shape
                )
        )

        // Crisp unblurred foreground layer
        Box(content = content)
    }
}

/**
 * Floating pill drag-handle + glass header container for ModalBottomSheets.
 */
@Composable
fun LiquidGlassSheetHeader(
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showDragHandle) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        LiquidGlassSurface(
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpaceMD)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpaceMD, vertical = AppDimens.SpaceSM),
                content = content
            )
        }
    }
}
