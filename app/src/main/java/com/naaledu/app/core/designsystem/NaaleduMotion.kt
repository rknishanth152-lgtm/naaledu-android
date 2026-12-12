package com.naaledu.app.core.designsystem

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Provides reduced-motion preference throughout the Compose tree.
 * Defaults to false; provided by [NaaleduTheme] from system `ANIMATOR_DURATION_SCALE == 0f`.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Cohesive Material 3 motion physics for Naaledu.
 * Separates **Spatial** specs (movement/size/scale) from **Effect** specs (alpha/color, zero overshoot).
 */
object NaaleduMotion {
    const val PAGE_TRANSITION_MS: Int = 240
    const val PAGE_EXIT_FADE_MS: Int = 180
    const val LOCALE_FADE_MS: Int = 160
    const val WIZARD_STEP_MS: Int = 220
    const val SPLASH_EXIT_MS: Long = 220L
    const val UNDO_WINDOW_MS: Int = 5_000

    /** M3 Emphasized Decelerate curve (crisp settle, zero bounce). */
    val EmphasizedDecelerate: CubicBezierEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** M3 Emphasized Accelerate curve (clean exit). */
    val EmphasizedAccelerate: CubicBezierEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    // --- Spatial specs (movement, scale, size, sliding indicators) ---

    /** Crisp tactile spring for button/tile press sink and sliding pill thumbs. */
    val SpatialFast: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.85f, stiffness = 900f)

    /** Smooth no-bounce spatial spring for progress bars and structural shifts. */
    val SpatialDefault: FiniteAnimationSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

    /** Crisp attendance "stamp" spring (dampingRatio 0.65, stiffness 700). */
    val StampSpring: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.65f, stiffness = 700f)

    /** Smooth card/header/banner reflow for Modifier.animateContentSize. */
    val ExpandSpring: FiniteAnimationSpec<IntSize> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /** Smooth list item reorder/add/remove placement spec. */
    val ItemPlacementSpring: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    // --- Effect specs (color, alpha — strictly zero overshoot) ---

    val EffectFast: FiniteAnimationSpec<Float> =
        tween(durationMillis = 150, easing = LinearOutSlowInEasing)

    val EffectDefault: FiniteAnimationSpec<Float> =
        tween(durationMillis = 220, easing = EmphasizedDecelerate)

    val ColorEffectFast: FiniteAnimationSpec<Color> =
        tween(durationMillis = 140, easing = LinearOutSlowInEasing)

    val ColorEffect: FiniteAnimationSpec<Color> =
        tween(durationMillis = 190, easing = EmphasizedDecelerate)

    fun <T> orSnap(reduceMotion: Boolean, spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spec

    /** Subtle Shared-Axis X forward route transition for Navigation 3 NavDisplay. */
    fun navForwardTransform(
        reduceMotion: Boolean,
        enterOffsetPx: Int,
        exitOffsetPx: Int,
    ): ContentTransform {
        if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
        val enter = fadeIn(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) +
            slideInHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { enterOffsetPx }
        val exit = fadeOut(tween(PAGE_EXIT_FADE_MS, easing = EmphasizedDecelerate)) +
            slideOutHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { -exitOffsetPx }
        return enter togetherWith exit
    }

    /** Exact mirror reversal on Back navigation. */
    fun navPopTransform(
        reduceMotion: Boolean,
        enterOffsetPx: Int,
        exitOffsetPx: Int,
    ): ContentTransform {
        if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
        val enter = fadeIn(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) +
            slideInHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { -exitOffsetPx }
        val exit = fadeOut(tween(PAGE_EXIT_FADE_MS, easing = EmphasizedDecelerate)) +
            slideOutHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { enterOffsetPx }
        return enter togetherWith exit
    }

    /** Android 14+ predictive back gesture transition (mirrors swipe edge smoothly). */
    fun navPredictivePopTransform(
        reduceMotion: Boolean,
        enterOffsetPx: Int,
        exitOffsetPx: Int,
    ): ContentTransform {
        if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
        val enter = fadeIn(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) +
            scaleIn(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate), initialScale = 0.96f) +
            slideInHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { -exitOffsetPx }
        val exit = fadeOut(tween(PAGE_EXIT_FADE_MS, easing = EmphasizedDecelerate)) +
            scaleOut(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate), targetScale = 0.96f) +
            slideOutHorizontally(tween(PAGE_TRANSITION_MS, easing = EmphasizedDecelerate)) { enterOffsetPx }
        return enter togetherWith exit
    }

    /** Crisp ~160ms fade-through for EN | தமிழ் localized labels & headers. */
    fun localeFadeTransform(reduceMotion: Boolean): ContentTransform {
        if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
        return fadeIn(tween(LOCALE_FADE_MS, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(tween(LOCALE_FADE_MS / 2, easing = LinearOutSlowInEasing))
    }

    /** Directional horizontal slide for the 5-step Add Worker wizard. */
    fun wizardStepTransform(forward: Boolean, reduceMotion: Boolean): ContentTransform {
        if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
        val dir = if (forward) 1 else -1
        val enter = fadeIn(tween(WIZARD_STEP_MS, easing = EmphasizedDecelerate)) +
            slideInHorizontally(tween(WIZARD_STEP_MS, easing = EmphasizedDecelerate)) { fullWidth ->
                dir * (fullWidth / 6).coerceAtLeast(32)
            }
        val exit = fadeOut(tween(140, easing = LinearOutSlowInEasing)) +
            slideOutHorizontally(tween(WIZARD_STEP_MS, easing = EmphasizedDecelerate)) { fullWidth ->
                -dir * (fullWidth / 8).coerceAtLeast(24)
            }
        return enter togetherWith exit
    }
}

/** Reads system reduced-motion setting (`ANIMATOR_DURATION_SCALE == 0f`) safely. */
fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** True when the user turned animations off (Developer options / Accessibility "Remove animations"). */
@Composable
fun rememberReduceMotion(): Boolean = LocalReducedMotion.current
