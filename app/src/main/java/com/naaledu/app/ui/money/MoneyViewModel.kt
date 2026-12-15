package com.naaledu.app.ui.money

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.naaledu.app.BuildConfig
import com.naaledu.app.R
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.MoneyEntryDraft
import com.naaledu.app.domain.engine.SettlementLocks
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.ui.common.UndoManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.math.max

data class MoneyWorkerChoice(
    val worker: Worker,
    val groupColor: GroupColor?,
    val groupName: String?,
    val photoFile: File?,
)

data class MoneyWorkerGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val workers: List<MoneyWorkerChoice>,
)

data class DuplicateMoneyPrompt(
    val existing: MoneyEntry,
    val addedByName: String,
    val minutesAgo: Long,
)

data class MoneyUiState(
    val workers: List<MoneyWorkerChoice> = emptyList(),
    val workerSections: List<MoneyWorkerGroupSection> = emptyList(),
    val hasGroups: Boolean = false,
    val selectedWorker: MoneyWorkerChoice? = null,
    val weekDates: List<LocalDate> = emptyList(),
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val selectedType: MoneyType = MoneyType.EXTRA,
    val amountDigits: String = "",
    val selectedReason: MoneyReason? = null,
    val note: String = "",
    val isWorkerAbsentOnDate: Boolean = false,
    val isWorkerLockedOnDate: Boolean = false,
    val recentWeekEntries: List<MoneyEntry> = emptyList(),
    val lockedDates: Set<LocalDate> = emptySet(),
    val pendingDeleteEntry: MoneyEntry? = null,
    val duplicatePrompt: DuplicateMoneyPrompt? = null,
    @StringRes val errorRes: Int? = null,
    val isSaving: Boolean = false,
) {
    val amountPaise: Long get() = RupeeFormatter.rupeesDigitsToPaise(amountDigits) ?: 0L
    val showAbsentNotice: Boolean
        get() = selectedWorker != null &&
            isWorkerAbsentOnDate &&
            (selectedType == MoneyType.EXTRA || selectedType == MoneyType.CUT)
    val availableReasons: List<MoneyReason> get() = MoneyReason.choicesFor(selectedType)
}

@HiltViewModel
class MoneyViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val moneyRepository: MoneyAndSettlementRepository,
    private val undoManager: UndoManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MoneyUiState())
    val uiState: StateFlow<MoneyUiState> = _uiState.asStateFlow()

    private var selectedWorkerId: String? = null
    private var initializedKey: String? = null
    private var observedFarmId: String? = null
    private var observedToday: LocalDate? = null
    private val saveInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    selectedWorkerId = null
                    _uiState.update {
                        it.copy(
                            selectedWorker = null,
                            selectedDate = session.today,
                            selectedType = MoneyType.EXTRA,
                            amountDigits = "",
                            selectedReason = null,
                            note = "",
                            recentWeekEntries = emptyList(),
                            lockedDates = emptySet(),
                            pendingDeleteEntry = null,
                            duplicatePrompt = null,
                            errorRes = null,
                        )
                    }
                } else if (observedToday != null && observedToday != session.today) {
                    // Midnight rollover: advance selectedDate when resting on the old "today" with no draft.
                    if (_uiState.value.selectedDate == observedToday && _uiState.value.amountDigits.isEmpty()) {
                        _uiState.update { it.copy(selectedDate = session.today) }
                    }
                }
                observedFarmId = session.activeFarmId
                observedToday = session.today
                rebuildState(session)
            }
        }
    }

    fun initialize(preselectedWorkerId: String?, initialDateIso: String?) {
        val key = "${preselectedWorkerId.orEmpty()}_${initialDateIso.orEmpty()}"
        if (initializedKey == key) return
        initializedKey = key

        val session = sessionSource.state.value
        selectedWorkerId = preselectedWorkerId
        val requestedDate = initialDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val safeDate = when {
            requestedDate == null -> session.today
            requestedDate.isAfter(session.today) -> session.today
            else -> requestedDate
        }
        _uiState.update {
            it.copy(
                selectedDate = safeDate,
                amountDigits = "",
                selectedReason = null,
                note = "",
                duplicatePrompt = null,
                errorRes = null,
            )
        }
        rebuildState(session)
    }

    fun selectWorker(workerId: String) {
        selectedWorkerId = workerId
        _uiState.update { it.copy(errorRes = null, duplicatePrompt = null) }
        rebuildState(sessionSource.state.value)
    }

    fun clearWorkerSelection() {
        selectedWorkerId = null
        _uiState.update {
            it.copy(
                selectedWorker = null,
                recentWeekEntries = emptyList(),
                lockedDates = emptySet(),
                pendingDeleteEntry = null,
                errorRes = null,
                duplicatePrompt = null,
            )
        }
    }

    fun selectDate(date: LocalDate) {
        val today = sessionSource.state.value.today
        if (date.isAfter(today)) return
        _uiState.update { it.copy(selectedDate = date, errorRes = null, duplicatePrompt = null) }
        rebuildState(sessionSource.state.value)
    }

    fun selectType(type: MoneyType) {
        val validReasons = MoneyReason.choicesFor(type)
        _uiState.update { current ->
            current.copy(
                selectedType = type,
                selectedReason = current.selectedReason?.takeIf { it in validReasons },
                errorRes = null,
                duplicatePrompt = null,
            )
        }
    }

    /** Appends a single digit (0..9) blocking > ₹99,999 (5 digits). Returns false if rejected. */
    fun onDigit(digit: Int): Boolean {
        if (digit !in 0..9) return false
        val current = _uiState.value.amountDigits
        if (current.isEmpty() && digit == 0) {
            return false
        }
        if (current.length >= MAX_DIGITS) {
            _uiState.update { it.copy(errorRes = R.string.money_err_max) }
            return false
        }
        _uiState.update { it.copy(amountDigits = current + digit, errorRes = null) }
        return true
    }

    fun onQuickAmount(rupees: Int) {
        val clamped = rupees.coerceIn(1, MAX_RUPEES)
        _uiState.update { it.copy(amountDigits = clamped.toString(), errorRes = null) }
    }

    fun onBackspace() {
        _uiState.update { current ->
            val next = if (current.amountDigits.isNotEmpty()) current.amountDigits.dropLast(1) else ""
            current.copy(amountDigits = next, errorRes = null)
        }
    }

    fun onClear() {
        _uiState.update { it.copy(amountDigits = "", errorRes = null) }
    }

    fun selectReason(reason: MoneyReason) {
        _uiState.update { current ->
            val toggled = if (current.selectedReason == reason) null else reason
            current.copy(selectedReason = toggled)
        }
    }

    fun updateNote(value: String) {
        _uiState.update { it.copy(note = value.take(200)) }
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(duplicatePrompt = null) }
    }

    fun requestDeleteEntry(entry: MoneyEntry) {
        val session = sessionSource.state.value
        if (SettlementLocks.isLocked(entry.workerId, entry.date, session.settlementsWindow)) {
            _uiState.update { it.copy(errorRes = R.string.error_week_locked) }
            return
        }
        _uiState.update { it.copy(pendingDeleteEntry = entry, errorRes = null) }
    }

    fun dismissDeleteEntry() {
        _uiState.update { it.copy(pendingDeleteEntry = null) }
    }

    fun confirmDeleteEntry() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val entry = _uiState.value.pendingDeleteEntry ?: return
        if (SettlementLocks.isLocked(entry.workerId, entry.date, session.settlementsWindow)) {
            _uiState.update { it.copy(pendingDeleteEntry = null, errorRes = R.string.error_week_locked) }
            return
        }
        if (!saveInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(pendingDeleteEntry = null, isSaving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                moneyRepository.softDeleteMoneyEntry(farmId, entry.id).fold(
                    onSuccess = {
                        _uiState.update { it.copy(isSaving = false) }
                    },
                    onFailure = { err ->
                        debugLog("confirmDeleteEntry", err)
                        _uiState.update { it.copy(isSaving = false, errorRes = errorResFor(err)) }
                    },
                )
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    /** Returns false if local validation rejected the save (caller can trigger reject haptic). */
    fun attemptSave(onSaved: () -> Unit): Boolean {
        val state = _uiState.value
        if (state.isSaving || saveInFlight.get()) return false
        val session = sessionSource.state.value
        val worker = state.selectedWorker?.worker
        if (worker == null) {
            _uiState.update { it.copy(errorRes = R.string.money_err_pick_worker) }
            return false
        }
        if (state.isWorkerLockedOnDate) {
            _uiState.update { it.copy(errorRes = R.string.error_week_locked) }
            return false
        }
        val paise = state.amountPaise
        if (paise <= 0L) {
            _uiState.update { it.copy(errorRes = R.string.money_err_zero) }
            return false
        }
        if (paise > MAX_RUPEES * 100L) {
            _uiState.update { it.copy(errorRes = R.string.money_err_max) }
            return false
        }

        val myUid = session.authUser?.uid ?: return false
        val now = System.currentTimeMillis()
        val draft = MoneyEntryDraft(
            workerId = worker.id,
            date = state.selectedDate,
            type = state.selectedType,
            amountPaise = paise,
            addedByUid = myUid,
            addedAtEpochMs = now,
        )
        val duplicate = moneyRepository.findPossibleDuplicate(draft, session.moneyWindow)
        if (duplicate != null) {
            val mins = max(1L, (now - duplicate.addedAtEpochMs) / 60_000L)
            _uiState.update {
                it.copy(
                    duplicatePrompt = DuplicateMoneyPrompt(
                        existing = duplicate,
                        addedByName = session.memberName(duplicate.addedByUid),
                        minutesAgo = mins,
                    ),
                )
            }
            return true
        }

        performSave(onSaved)
        return true
    }

    fun confirmSaveDespiteDuplicate(onSaved: () -> Unit) {
        if (_uiState.value.isSaving || saveInFlight.get()) return
        _uiState.update { it.copy(duplicatePrompt = null) }
        performSave(onSaved)
    }

    private fun performSave(onSaved: () -> Unit) {
        val state = _uiState.value
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val myUid = session.authUser?.uid ?: return
        val worker = state.selectedWorker?.worker ?: return
        if (state.isSaving || !saveInFlight.compareAndSet(false, true)) return

        val entry = MoneyEntry(
            id = "",
            farmId = farmId,
            workerId = worker.id,
            date = state.selectedDate,
            type = state.selectedType,
            amountPaise = state.amountPaise,
            reason = state.selectedReason,
            note = state.note.trim().takeIf { it.isNotEmpty() },
            addedByUid = myUid,
            addedAtEpochMs = System.currentTimeMillis(),
            deleted = false,
        )

        _uiState.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                moneyRepository.addMoneyEntry(entry).fold(
                    onSuccess = { saved ->
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                amountDigits = "",
                                selectedReason = null,
                                note = "",
                            )
                        }
                        undoManager.show(
                            messageRes = R.string.money_saved,
                            undoneMessageRes = R.string.money_undo_restored,
                        ) {
                            moneyRepository.softDeleteMoneyEntry(farmId, saved.id)
                        }
                        onSaved()
                    },
                    onFailure = { err ->
                        debugLog("performSave", err)
                        _uiState.update { it.copy(isSaving = false, errorRes = errorResFor(err)) }
                    },
                )
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    private fun rebuildState(session: FarmSessionState) {
        val groupMap = session.groupById
        val workerChoices = session.activeWorkersOrdered.map { worker ->
            val group = worker.groupId?.let { groupMap[it] }
            MoneyWorkerChoice(
                worker = worker,
                groupColor = group?.color,
                groupName = group?.name,
                photoFile = session.photoFiles[worker.id],
            )
        }
        val workerSections = workerChoices
            .groupBy { choice -> choice.worker.groupId?.takeIf { it in groupMap } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<MoneyWorkerChoice>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() },
            )
            .map { (groupId, groupWorkers) ->
                val group = groupId?.let { groupMap[it] }
                MoneyWorkerGroupSection(
                    groupId = groupId,
                    groupName = group?.name,
                    groupColor = group?.color,
                    workers = groupWorkers.sortedBy { it.worker.name.lowercase() },
                )
            }
        val selected = selectedWorkerId?.let { id ->
            workerChoices.firstOrNull { it.worker.id == id }
                ?: session.workers.firstOrNull { !it.deleted && it.id == id }?.let { w ->
                    val g = w.groupId?.let { groupMap[it] }
                    MoneyWorkerChoice(w, g?.color, g?.name, session.photoFiles[w.id])
                }
        }

        val week = session.currentWeek
        val allowedDates = week.days.filter { !it.isAfter(session.today) }
        val currentSelectedDate = _uiState.value.selectedDate.let { d ->
            when {
                d in allowedDates -> d
                allowedDates.isNotEmpty() -> allowedDates.last()
                else -> session.today
            }
        }

        val isAbsent = if (selected != null) {
            val att = session.attendanceWindow.firstOrNull {
                it.workerId == selected.worker.id && it.date == currentSelectedDate
            }
            val effective = att?.let { ConflictResolver.evaluate(it).effectiveMark } ?: AttendanceMark.ABSENT
            effective == AttendanceMark.ABSENT
        } else {
            false
        }

        val isLocked = if (selected != null) {
            SettlementLocks.isLocked(selected.worker.id, currentSelectedDate, session.settlementsWindow)
        } else {
            false
        }

        val recentWeekEntries = if (selected != null) {
            session.moneyWindow
                .filter { !it.deleted && it.workerId == selected.worker.id && it.date in week }
                .sortedByDescending { it.addedAtEpochMs }
        } else {
            emptyList()
        }
        val lockedDates = if (selected != null) {
            recentWeekEntries
                .map { it.date }
                .filterTo(mutableSetOf()) { d -> SettlementLocks.isLocked(selected.worker.id, d, session.settlementsWindow) }
        } else {
            emptySet()
        }

        _uiState.update {
            it.copy(
                workers = workerChoices,
                workerSections = workerSections,
                hasGroups = session.groups.isNotEmpty(),
                selectedWorker = selected,
                weekDates = allowedDates,
                selectedDate = currentSelectedDate,
                today = session.today,
                isWorkerAbsentOnDate = isAbsent,
                isWorkerLockedOnDate = isLocked,
                recentWeekEntries = recentWeekEntries,
                lockedDates = lockedDates,
            )
        }
    }

    @StringRes
    private fun errorResFor(err: Throwable): Int = when (err) {
        is IllegalArgumentException -> R.string.error_invalid_input
        is FirebaseFirestoreException -> when (err.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_permission_denied
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> R.string.error_network_retry
            FirebaseFirestoreException.Code.INVALID_ARGUMENT -> R.string.error_invalid_input
            else -> R.string.error_generic
        }
        else -> R.string.error_generic
    }

    private fun debugLog(action: String, err: Throwable) {
        if (BuildConfig.DEBUG) {
            Log.e("NaaleduMoney", "$action failed: ${err.javaClass.simpleName}: ${err.message}", err)
        }
    }

    companion object {
        const val MAX_DIGITS = 5
        const val MAX_RUPEES = 99_999
    }
}
