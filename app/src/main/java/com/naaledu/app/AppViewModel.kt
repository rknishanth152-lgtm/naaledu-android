package com.naaledu.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.core.datastore.DevicePreferences
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.applyApplicationLocale
import com.naaledu.app.data.DemoSandbox
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.ui.common.UndoEvent
import com.naaledu.app.ui.common.UndoManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val devicePreferences: DevicePreferences,
    private val farmSessionSource: FarmSessionSource,
    private val authRepository: AuthRepository,
    private val undoManager: UndoManager,
    private val demoSandbox: DemoSandbox,
) : ViewModel() {

    val language: StateFlow<AppLanguage> = devicePreferences.language.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLanguage.DEFAULT,
    )

    val session: StateFlow<FarmSessionState> = farmSessionSource.state

    val activeUndo: StateFlow<UndoEvent?> = undoManager.activeEvent

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            devicePreferences.setLanguage(language)
            applyApplicationLocale(language)
        }
    }

    fun triggerUndo(event: UndoEvent) {
        undoManager.dismiss(event.id)
        viewModelScope.launch {
            runCatching { event.onUndo() }
        }
    }

    fun dismissUndo(eventId: Long) {
        undoManager.dismiss(eventId)
    }

    /** Re-reads the calendar date on every resume (midnight rollover while backgrounded / in Doze). */
    fun onAppResumed() {
        farmSessionSource.refreshToday(LocalDate.now())
    }

    fun clearAccessRevokedNotice() {
        farmSessionSource.clearAccessRevokedNotice()
    }

    fun enterDemoMode() {
        demoSandbox.enter()
    }

    fun signOut() {
        viewModelScope.launch {
            undoManager.clear()
            demoSandbox.exit()
            authRepository.signOut()
        }
    }
}
