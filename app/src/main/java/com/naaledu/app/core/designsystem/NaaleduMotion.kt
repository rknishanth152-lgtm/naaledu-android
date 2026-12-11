package com.naaledu.app.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object NaaleduMotion {
    /** Crisp attendance "stamp" spring (dampingRatio 0.65, stiffness 700). */
    val StampSpring: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.65f, stiffness = 700f)

    /** Smooth card expansion for animateContentSize. */
    val ExpandSpring: FiniteAnimationSpec<androidx.compose.ui.unit.IntSize> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    const val UNDO_WINDOW_MS: Int = 5_000

    fun <T> orSnap(reduceMotion: Boolean, spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spec
}

/** True when the user turned animations off (Developer options / Accessibility "Remove animations"). */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
