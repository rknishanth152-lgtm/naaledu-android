package com.naaledu.app.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.naaledu.app.domain.model.GroupColor

/**
 * Sunlit Field Ledger palette. The ONLY place hex colours exist in Kotlin;
 * composables must import from here.
 */
object NaaleduColors {
    // Surfaces & ink
    val PaperCanvas = Color(0xFFFAF6EE)
    val CardSurface = Color(0xFFFFFFFF)
    val PaperSubtle = Color(0xFFF1EAE0)
    val BorderHairline = Color(0xFFD6CEC0)
    val BorderStrong = Color(0xFF787166)
    val InkPrimary = Color(0xFF181715)
    val InkSecondary = Color(0xFF4E4A43)
    val InkMuted = Color(0xFF625D54)

    // Semantic states (ink on surface)
    val PresentInk = Color(0xFF166534)
    val PresentSurface = Color(0xFFE3F5E9)
    val HalfInk = Color(0xFF8F4700)
    val HalfFill = Color(0xFFB45309)
    val HalfSurface = Color(0xFFFEF0C7)
    val CutInk = Color(0xFFB42318)
    val CutSurface = Color(0xFFFEECEB)
    val AdvanceInk = Color(0xFF1849A9)
    val AdvanceSurface = Color(0xFFE8F0FE)
    val WarningInk = Color(0xFFB53B08)
    val WarningSurface = Color(0xFFFFF0E5)
    val AbsentInk = Color(0xFF57534E)
    val AbsentSurface = Color(0xFFEFECE6)

    // Group swatches + warm stone fallback for ungrouped workers
    val GroupViolet = Color(0xFF6D28D9)
    val GroupTeal = Color(0xFF0E7490)
    val GroupOrchid = Color(0xFFA21CAF)
    val GroupBronze = Color(0xFF7A5C00)
    val GroupUmber = Color(0xFF7C2D12)
    val GroupSlate = Color(0xFF1E293B)
    val UngroupedStone = InkMuted

    fun group(color: GroupColor): Color = when (color) {
        GroupColor.VIOLET -> GroupViolet
        GroupColor.TEAL -> GroupTeal
        GroupColor.ORCHID -> GroupOrchid
        GroupColor.BRONZE -> GroupBronze
        GroupColor.UMBER -> GroupUmber
        GroupColor.SLATE -> GroupSlate
    }

    fun groupOrNeutral(color: GroupColor?): Color = color?.let(::group) ?: UngroupedStone
}

/** The six fixed semantic states. Always shown as colour + icon + text together. */
@Immutable
enum class SemanticState(val ink: Color, val surface: Color, val fill: Color) {
    PRESENT(NaaleduColors.PresentInk, NaaleduColors.PresentSurface, NaaleduColors.PresentInk),
    HALF(NaaleduColors.HalfInk, NaaleduColors.HalfSurface, NaaleduColors.HalfFill),
    CUT(NaaleduColors.CutInk, NaaleduColors.CutSurface, NaaleduColors.CutInk),
    ADVANCE(NaaleduColors.AdvanceInk, NaaleduColors.AdvanceSurface, NaaleduColors.AdvanceInk),
    CONFLICT(NaaleduColors.WarningInk, NaaleduColors.WarningSurface, NaaleduColors.WarningInk),
    ABSENT(NaaleduColors.AbsentInk, NaaleduColors.AbsentSurface, NaaleduColors.AbsentInk),
}
