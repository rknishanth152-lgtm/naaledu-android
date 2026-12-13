package com.naaledu.app

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.core.datastore.DevicePreferences
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.applyApplicationLocale
import com.naaledu.app.core.pdf.WeeklyLedgerPdfExporter
import com.naaledu.app.data.DemoSandbox
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.ui.common.UndoEvent
import com.naaledu.app.ui.common.UndoManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val devicePreferences: DevicePreferences,
    private val farmSessionSource: FarmSessionSource,
    private val authRepository: AuthRepository,
    private val undoManager: UndoManager,
    private val demoSandbox: DemoSandbox,
    private val pdfExporter: WeeklyLedgerPdfExporter,
) : ViewModel() {

    private val _localeLoaded = MutableStateFlow(false)
    private val _splashTimedOut = MutableStateFlow(false)
    private val _isExportingPdf = MutableStateFlow(false)
    private val _pdfExportErrorRes = MutableStateFlow<Int?>(null)
    private val pdfExportInFlight = AtomicBoolean(false)

    val language: StateFlow<AppLanguage> = devicePreferences.language.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLanguage.DEFAULT,
    )

    val session: StateFlow<FarmSessionState> = farmSessionSource.state

    val activeUndo: StateFlow<UndoEvent?> = undoManager.activeEvent

    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    val pdfExportErrorRes: StateFlow<Int?> = _pdfExportErrorRes.asStateFlow()

    /**
     * Becomes true once persisted device language and initial auth/farm state have settled,
     * capped at 600ms so offline cold starts never stall on the splash screen.
     */
    val isInitialStateReady: StateFlow<Boolean> = combine(
        _localeLoaded,
        session,
        _splashTimedOut,
    ) { localeLoaded, farmSession, timedOut ->
        timedOut || (localeLoaded && (farmSession.authUser == null || farmSession.membershipsLoaded))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false,
    )

    init {
        viewModelScope.launch {
            runCatching { devicePreferences.language.first() }
            _localeLoaded.value = true
        }
        viewModelScope.launch {
            delay(600L)
            _splashTimedOut.value = true
        }
    }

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

    fun signOut() {
        viewModelScope.launch {
            undoManager.clear()
            demoSandbox.exit()
            authRepository.signOut()
        }
    }

    fun exportWeeklyPdf(
        week: WeekPeriod,
        language: AppLanguage,
        onFileReady: (File) -> Unit,
    ) {
        if (!pdfExportInFlight.compareAndSet(false, true)) return
        _isExportingPdf.value = true
        _pdfExportErrorRes.value = null
        viewModelScope.launch {
            try {
                pdfExporter.exportWeek(week = week, language = language).fold(
                    onSuccess = { info -> onFileReady(info.file) },
                    onFailure = { _pdfExportErrorRes.value = R.string.pdf_export_error },
                )
            } finally {
                _isExportingPdf.value = false
                pdfExportInFlight.set(false)
            }
        }
    }

    fun createPdfShareChooserIntent(context: Context, pdfFile: File, shareTitle: String): Intent =
        pdfExporter.createShareChooserIntent(context, pdfFile, shareTitle)

    fun showPdfExportError(@StringRes messageRes: Int = R.string.pdf_export_error) {
        _pdfExportErrorRes.value = messageRes
    }

    fun dismissPdfExportError() {
        _pdfExportErrorRes.value = null
    }
}
