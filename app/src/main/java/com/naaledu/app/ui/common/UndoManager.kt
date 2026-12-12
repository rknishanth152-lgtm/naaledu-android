package com.naaledu.app.ui.common

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class UndoEvent(
    val id: Long,
    @StringRes val messageRes: Int,
    @StringRes val undoneMessageRes: Int,
    val onUndo: suspend () -> Unit,
)

/**
 * Shared 5-second Undo controller so saving Attendance or Money keeps the Undo countdown bar
 * alive even when navigating straight back to Home.
 */
@Singleton
class UndoManager @Inject constructor() {
    private val seq = AtomicLong(1L)
    private val _activeEvent = MutableStateFlow<UndoEvent?>(null)
    val activeEvent: StateFlow<UndoEvent?> = _activeEvent.asStateFlow()

    fun show(
        @StringRes messageRes: Int,
        @StringRes undoneMessageRes: Int,
        onUndo: suspend () -> Unit,
    ) {
        _activeEvent.value = UndoEvent(
            id = seq.getAndIncrement(),
            messageRes = messageRes,
            undoneMessageRes = undoneMessageRes,
            onUndo = onUndo,
        )
    }

    fun dismiss(eventId: Long) {
        if (_activeEvent.value?.id == eventId) {
            _activeEvent.value = null
        }
    }

    fun clear() {
        _activeEvent.value = null
    }
}
