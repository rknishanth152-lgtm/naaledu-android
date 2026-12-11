package com.naaledu.app.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.naaledu.app.R

private const val TABULAR_NUMS = "tnum"

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int): FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(
            resId = resId,
            weight = w,
            variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)),
        )
    },
)

/** Bundled Plus Jakarta Sans (variable, OFL) — Latin UI text and all amounts/counts. */
val PlusJakartaSans: FontFamily = variableFamily(R.font.plus_jakarta_sans)

/** Bundled Noto Sans Tamil (variable, OFL) — Tamil UI text. */
val NotoSansTamil: FontFamily = variableFamily(R.font.noto_sans_tamil)

@Suppress("DEPRECATION")
private val FontPadding = PlatformTextStyle(includeFontPadding = true)

private fun style(
    family: FontFamily,
    size: TextUnit,
    weight: FontWeight,
    lineHeight: TextUnit,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = family,
    fontSize = size,
    fontWeight = weight,
    lineHeight = lineHeight,
    fontFeatureSettings = if (tabular) TABULAR_NUMS else null,
    platformStyle = FontPadding,
)

/**
 * Naaledu type scale. Body >= 15sp; amounts/counts >= 24sp with tabular figures.
 * Numeric styles always use Plus Jakarta Sans so digits line up in both languages.
 */
@Immutable
data class NaaleduType(
    val material: Typography,
    /** Big "To pay ₹2,450" and keypad amount. */
    val amountHero: TextStyle,
    /** Card amounts and breakdown totals. */
    val amount: TextStyle,
    /** Present / Half / Not-marked counts. */
    val count: TextStyle,
    /** Small numeric labels inside tiles/tables (still tnum, >= 15sp). */
    val numericLabel: TextStyle,
)

fun naaleduType(isTamil: Boolean): NaaleduType {
    val text = if (isTamil) NotoSansTamil else PlusJakartaSans
    // Tamil glyphs are taller; give lines a little more room so nothing clips at fontScale 1.3.
    val lh = if (isTamil) 1.45f else 1.3f
    fun s(size: Int, weight: FontWeight) = style(text, size.sp, weight, (size * lh).sp)

    val material = Typography(
        displayLarge = s(40, FontWeight.Bold),
        displayMedium = s(34, FontWeight.Bold),
        displaySmall = s(30, FontWeight.Bold),
        headlineLarge = s(28, FontWeight.Bold),
        headlineMedium = s(24, FontWeight.SemiBold),
        headlineSmall = s(22, FontWeight.SemiBold),
        titleLarge = s(21, FontWeight.SemiBold),
        titleMedium = s(18, FontWeight.SemiBold),
        titleSmall = s(16, FontWeight.SemiBold),
        bodyLarge = s(17, FontWeight.Normal),
        bodyMedium = s(16, FontWeight.Normal),
        bodySmall = s(15, FontWeight.Normal),
        labelLarge = s(17, FontWeight.SemiBold),
        labelMedium = s(16, FontWeight.Medium),
        labelSmall = s(15, FontWeight.Medium),
    )
    return NaaleduType(
        material = material,
        amountHero = style(PlusJakartaSans, 40.sp, FontWeight.Bold, 50.sp, tabular = true),
        amount = style(PlusJakartaSans, 28.sp, FontWeight.Bold, 36.sp, tabular = true),
        count = style(PlusJakartaSans, 24.sp, FontWeight.Bold, 32.sp, tabular = true),
        numericLabel = style(PlusJakartaSans, 15.sp, FontWeight.SemiBold, 20.sp, tabular = true),
    )
}
