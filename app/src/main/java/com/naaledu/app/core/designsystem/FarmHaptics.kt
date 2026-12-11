package com.naaledu.app.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Single route for all haptics (Android 11+ HapticFeedbackType constants).
 * Screens call intent-named methods so feedback stays consistent app-wide.
 */
@Stable
class FarmHaptics(private val haptic: HapticFeedback) {
    /** Worker tile marked Present/Half. */
    fun markOn() = haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)

    /** Worker tile cleared. */
    fun markOff() = haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)

    /** Mark-mode or money-type segment changed. */
    fun segmentTick() = haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** Number-pad key. */
    fun keyPress() = haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)

    /** Attendance / money / settlement saved. */
    fun confirm() = haptic.performHapticFeedback(HapticFeedbackType.Confirm)

    /** Refused action (locked week, ₹0 amount, owner-only). */
    fun reject() = haptic.performHapticFeedback(HapticFeedbackType.Reject)
}

@Composable
fun rememberFarmHaptics(): FarmHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { FarmHaptics(haptic) }
}
