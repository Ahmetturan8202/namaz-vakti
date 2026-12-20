package com.example.ui.theme

import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * OS-level "Animasyonları kaldır" / Reduced Motion preference.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

val LocalHighContrastMode = staticCompositionLocalOf { false }

@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}

object ExpressiveMotion {
    fun <T> defaultSpring(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        )

    fun <T> bouncySpring(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMediumLow
        )

    fun <T> snappySpring(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
}

fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = ExpressiveMotion.snappySpring(reducedMotion),
        label = "expressive_press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.staggeredAppear(
    index: Int,
    delayStepMs: Int = 45
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    var visible by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(reducedMotion)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!reducedMotion && index > 0) {
            kotlinx.coroutines.delay((index * delayStepMs).toLong().coerceAtMost(320L))
        }
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "stagger_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = ExpressiveMotion.defaultSpring(reducedMotion),
        label = "stagger_offset"
    )
    graphicsLayer {
        this.alpha = alpha
        translationY = offsetY
    }
}

fun View.performExpressiveTick() {
    try {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    } catch (_: Exception) {
    }
}

fun View.performExpressiveConfirm() {
    try {
        val flag = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        performHapticFeedback(flag)
    } catch (_: Exception) {
    }
}
