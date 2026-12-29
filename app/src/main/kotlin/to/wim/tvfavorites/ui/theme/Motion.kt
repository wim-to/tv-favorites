package to.wim.tvfavorites.ui.theme

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import kotlinx.coroutines.launch

// Design kit for this app.

/** Material 3 motion tokens (easing and duration), shared by the app's transitions. */
object Motion {
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val SHORT_4 = 200
    const val MEDIUM_2 = 300
    const val MEDIUM_4 = 400
    const val LONG_2 = 500

    /** Fade-through for state switches such as loading, content and error. */
    fun <T> fadeSpec(
        durationMillis: Int = MEDIUM_2,
        delayMillis: Int = 0,
    ): FiniteAnimationSpec<T> = tween(durationMillis, delayMillis, Standard)

    /** Progress bars and other values that move to a new state. */
    fun <T> progressSpec(): FiniteAnimationSpec<T> = tween(LONG_2, easing = Emphasized)

    /**
     * Material 3 shared-axis X between screens: both slide [offsetPx] (30dp) along the axis; the
     * old screen fades out quickly, then the new one fades in, so they never overlap at full opacity.
     */
    fun sharedAxisX(
        forward: Boolean,
        offsetPx: Int,
    ): ContentTransform {
        val slide = tween<IntOffset>(MEDIUM_2, easing = Emphasized)
        val enter =
            slideInHorizontally(slide) { if (forward) offsetPx else -offsetPx } +
                fadeIn(tween(210, delayMillis = 90, easing = EmphasizedDecelerate))
        val exit =
            slideOutHorizontally(slide) { if (forward) -offsetPx else offsetPx } +
                fadeOut(tween(90, easing = EmphasizedAccelerate))
        return enter togetherWith exit
    }
}

/** True when the user switched off animations ("Remove animations" / animator scale 0). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Lets an element glide to its new place when a list reorders, instead of jumping. While [enabled]
 * is false it follows its place at once (a row under the finger).
 */
fun Modifier.animatePlacement(enabled: Boolean = true): Modifier =
    composed {
        val scope = rememberCoroutineScope()
        val spec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        var target by remember { mutableStateOf(IntOffset.Zero) }
        var moving by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
        onPlaced { target = it.positionInParent().round() }
            .offset {
                val place = moving ?: Animatable(target, IntOffset.VectorConverter).also { moving = it }
                if (place.targetValue != target) {
                    scope.launch { if (enabled) place.animateTo(target, spec) else place.snapTo(target) }
                }
                if (enabled) place.value - target else IntOffset.Zero
            }
    }
