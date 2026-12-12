package com.naaledu.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val NaaleduColorScheme = lightColorScheme(
    primary = NaaleduColors.PresentInk,
    onPrimary = NaaleduColors.CardSurface,
    primaryContainer = NaaleduColors.PresentSurface,
    onPrimaryContainer = NaaleduColors.PresentInk,
    secondary = NaaleduColors.AdvanceInk,
    onSecondary = NaaleduColors.CardSurface,
    secondaryContainer = NaaleduColors.AdvanceSurface,
    onSecondaryContainer = NaaleduColors.AdvanceInk,
    tertiary = NaaleduColors.HalfInk,
    onTertiary = NaaleduColors.CardSurface,
    tertiaryContainer = NaaleduColors.HalfSurface,
    onTertiaryContainer = NaaleduColors.HalfInk,
    error = NaaleduColors.CutInk,
    onError = NaaleduColors.CardSurface,
    errorContainer = NaaleduColors.CutSurface,
    onErrorContainer = NaaleduColors.CutInk,
    background = NaaleduColors.PaperCanvas,
    onBackground = NaaleduColors.InkPrimary,
    surface = NaaleduColors.CardSurface,
    onSurface = NaaleduColors.InkPrimary,
    surfaceVariant = NaaleduColors.PaperSubtle,
    onSurfaceVariant = NaaleduColors.InkSecondary,
    surfaceContainerLowest = NaaleduColors.CardSurface,
    surfaceContainerLow = NaaleduColors.PaperCanvas,
    surfaceContainer = NaaleduColors.PaperSubtle,
    outline = NaaleduColors.BorderStrong,
    outlineVariant = NaaleduColors.BorderHairline,
)

private val NaaleduShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val LocalNaaleduType = staticCompositionLocalOf { naaleduType(isTamil = false) }

/** Light-only "Sunlit Field Ledger" theme (outdoor legibility; no dynamic colour). */
@Composable
fun NaaleduTheme(
    isTamil: Boolean,
    reduceMotion: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val resolvedReduceMotion = reduceMotion ?: remember(context) { isReducedMotionEnabled(context) }
    val type = remember(isTamil) { naaleduType(isTamil) }
    CompositionLocalProvider(
        LocalNaaleduType provides type,
        LocalReducedMotion provides resolvedReduceMotion,
    ) {
        MaterialTheme(
            colorScheme = NaaleduColorScheme,
            typography = type.material,
            shapes = NaaleduShapes,
            content = content,
        )
    }
}

object NaaleduTheme {
    val type: NaaleduType
        @Composable get() = LocalNaaleduType.current
}
