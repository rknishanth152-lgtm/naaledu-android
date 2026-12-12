package com.naaledu.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.naaledu.app.R

/**
 * Naaledu's bespoke glyph set. Every icon is an Android Vector Drawable in `res/drawable/`
 * (24dp grid, 2.2dp rounded strokes, warm tactile geometry), so there is one source of truth
 * shared with the launcher and any XML surface. Tint is always applied by the caller.
 */
object NaaleduIcons {
    // Brand / semantic glyphs
    val Check: ImageVector @Composable get() = res(R.drawable.ic_present_check)
    val Half: ImageVector @Composable get() = res(R.drawable.ic_half_day_pie)
    val EmptyCircle: ImageVector @Composable get() = res(R.drawable.ic_absent_circle)
    val Extra: ImageVector @Composable get() = res(R.drawable.ic_extra_plus)
    val Minus: ImageVector @Composable get() = res(R.drawable.ic_cut_minus)
    val Cash: ImageVector @Composable get() = res(R.drawable.ic_advance_cash)
    val Rupee: ImageVector @Composable get() = res(R.drawable.ic_money_rupee)
    val Stamp: ImageVector @Composable get() = res(R.drawable.ic_attendance_stamp)
    val WeeklyPay: ImageVector @Composable get() = res(R.drawable.ic_weekly_pay)
    val People: ImageVector @Composable get() = res(R.drawable.ic_workers_group)
    val Warning: ImageVector @Composable get() = res(R.drawable.ic_conflict_alert)
    val SyncOk: ImageVector @Composable get() = res(R.drawable.ic_sync_ok)
    val SyncPending: ImageVector @Composable get() = res(R.drawable.ic_sync_pending)
    val Book: ImageVector @Composable get() = res(R.drawable.ic_notebook_register)
    val Summary: ImageVector @Composable get() = res(R.drawable.ic_farm_summary)
    val Farm: ImageVector @Composable get() = res(R.drawable.ic_farm_badge)

    // Utility glyphs (same stroke language)
    val Plus: ImageVector @Composable get() = res(R.drawable.ic_plus)
    val Lock: ImageVector @Composable get() = res(R.drawable.ic_lock)
    val Undo: ImageVector @Composable get() = res(R.drawable.ic_undo)
    val ArrowBack: ImageVector @Composable get() = res(R.drawable.ic_arrow_back)
    val ChevronLeft: ImageVector @Composable get() = res(R.drawable.ic_chevron_left)
    val ChevronRight: ImageVector @Composable get() = res(R.drawable.ic_chevron_right)
    val ExpandMore: ImageVector @Composable get() = res(R.drawable.ic_expand_more)
    val ExpandLess: ImageVector @Composable get() = res(R.drawable.ic_expand_less)
    val Calendar: ImageVector @Composable get() = res(R.drawable.ic_calendar)
    val PersonAdd: ImageVector @Composable get() = res(R.drawable.ic_person_add)
    val Phone: ImageVector @Composable get() = res(R.drawable.ic_phone)
    val Settings: ImageVector @Composable get() = res(R.drawable.ic_settings)
    val Camera: ImageVector @Composable get() = res(R.drawable.ic_camera)
    val PhotoLibrary: ImageVector @Composable get() = res(R.drawable.ic_photo_library)
    val Search: ImageVector @Composable get() = res(R.drawable.ic_search)
    val QrCode: ImageVector @Composable get() = res(R.drawable.ic_qr_code)
    val Share: ImageVector @Composable get() = res(R.drawable.ic_share)
    val Backspace: ImageVector @Composable get() = res(R.drawable.ic_backspace)
    val Edit: ImageVector @Composable get() = res(R.drawable.ic_edit)
    val Delete: ImageVector @Composable get() = res(R.drawable.ic_delete)

    @Composable
    private fun res(id: Int): ImageVector = ImageVector.vectorResource(id)

    @Composable
    fun forState(state: SemanticState): ImageVector = when (state) {
        SemanticState.PRESENT -> Check
        SemanticState.HALF -> Half
        SemanticState.CUT -> Minus
        SemanticState.ADVANCE -> Cash
        SemanticState.CONFLICT -> Warning
        SemanticState.ABSENT -> EmptyCircle
    }
}
