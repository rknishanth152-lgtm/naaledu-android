package com.naaledu.app.ui.attendance

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.LastWorkingDay
import com.naaledu.app.domain.engine.LastWorkingDaySelector
import com.naaledu.app.domain.engine.SettlementLocks
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.repository.AttendanceRepository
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

enum class AttendanceStep { MARK, CHECK }

enum class TapWorkerOutcome { MARKED, CLEARED, LOCKED }

data class AttendanceWorkerTile(
    val worker: Worker,
    val groupName: String?,
    val groupColor: GroupColor?,
    val photoFile: File?,
    val mark: AttendanceMark,
    val isLocked: Boolean,
    val hasConflict: Boolean,
)

data class AttendanceGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val tiles: List<AttendanceWorkerTile>,
) {
    val markedCount: Int get() = tiles.count { it.mark != AttendanceMark.ABSENT }
    val totalCount: Int get() = tiles.size
}

data class AttendanceConflictItem(
    val attendance: Attendance,
    val workerName: String,
    val otherUid: String,
    val otherName: String,
    val otherMark: AttendanceMark,
    val otherAtEpochMs: Long,
    val myMark: AttendanceMark,
)

data class DailyAttendanceUiState(
    val step: AttendanceStep = AttendanceStep.MARK,
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val activeMode: AttendanceMark = AttendanceMark.PRESENT,
    val tiles: List<AttendanceWorkerTile> = emptyList(),
    val sections: List<AttendanceGroupSection> = emptyList(),
    val hasGroups: Boolean = false,
    val lastWorkingDay: LastWorkingDay? = null,
    val conflicts: List<AttendanceConflictItem> = emptyList(),
    val isSaving: Boolean = false,
    @StringRes val noticeRes: Int? = null,
    val lockedWorkerAlertName: String? = null,
    val isOwner: Boolean = false,
) {
    val canGoNextDay: Boolean get() = selectedDate.isBefore(today)
    val presentCount: Int get() = tiles.count { it.mark == AttendanceMark.PRESENT }
    val halfCount: Int get() = tiles.count { it.mark == AttendanceMark.HALF }
    val absentCount: Int get() = tiles.count { it.mark == AttendanceMark.ABSENT }
    val halfTiles: List<AttendanceWorkerTile> get() = tiles.filter { it.mark == AttendanceMark.HALF }
    val absentTiles: List<AttendanceWorkerTile> get() = tiles.filter { it.mark == AttendanceMark.ABSENT }
}

@HiltViewModel
class DailyAttendanceViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val attendanceRepository: AttendanceRepository,
    private val undoManager: UndoManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DailyAttendanceUiState())
    val uiState: StateFlow<DailyAttendanceUiState> = _uiState.asStateFlow()

    // User's unsaved draft edits for the currently selected date (preserved across Step 1 <-> Step 2).
    private var draftMarks: MutableMap<String, AttendanceMark> = mutableMapOf()
    private var hasUnsavedDraft: Boolean = false
    private var initializedKey: String? = null
    private var observedFarmId: String? = null
    private var observedToday: LocalDate? = null
    private var extraFetchedAttendance: List<Attendance> = emptyList()
    private val saveInFlight = AtomicBoolean(false)
    private val conflictResolveInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    draftMarks.clear()
                    hasUnsavedDraft = false
                    extraFetchedAttendance = emptyList()
                    _uiState.update {
                        it.copy(
                            step = AttendanceStep.MARK,
                            selectedDate = session.today,
                            activeMode = AttendanceMark.PRESENT,
                            noticeRes = null,
                            lockedWorkerAlertName = null,
                        )
                    }
                } else if (observedToday != null && observedToday != session.today && !hasUnsavedDraft) {
                    // Midnight rollover: advance selectedDate when the screen was resting on the old "today".
                    if (_uiState.value.selectedDate == observedToday) {
                        _uiState.update { it.copy(selectedDate = session.today) }
                    }
                }
                observedFarmId = session.activeFarmId
                observedToday = session.today
                rebuildState(session)
            }
        }
    }

    fun initialize(initialDateIso: String?, startAtCheckStep: Boolean) {
        val key = "${initialDateIso.orEmpty()}_$startAtCheckStep"
        if (initializedKey == key) return
        initializedKey = key

        val session = sessionSource.state.value
        val requested = initialDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val safeDate = when {
            requested == null -> session.today
            requested.isAfter(session.today) -> session.today
            else -> requested
        }
        hasUnsavedDraft = false
        draftMarks.clear()
        _uiState.update {
            it.copy(
                selectedDate = safeDate,
                step = if (startAtCheckStep) AttendanceStep.CHECK else AttendanceStep.MARK,
                noticeRes = null,
            )
        }
        loadOlderDateIfNeeded(safeDate)
        rebuildState(session)
    }

    fun prevDay() {
        val nextDate = _uiState.value.selectedDate.minusDays(1)
        changeDate(nextDate)
    }

    fun nextDay(): Boolean {
        val current = _uiState.value
        if (!current.canGoNextDay) {
            _uiState.update { it.copy(noticeRes = R.string.att_no_future) }
            return false
        }
        changeDate(current.selectedDate.plusDays(1))
        return true
    }

    fun selectDate(date: LocalDate): Boolean {
        val today = sessionSource.state.value.today
        if (date.isAfter(today)) {
            _uiState.update { it.copy(noticeRes = R.string.att_no_future) }
            return false
        }
        if (date == _uiState.value.selectedDate) return true
        changeDate(date)
        return true
    }

    private fun changeDate(newDate: LocalDate) {
        hasUnsavedDraft = false
        draftMarks.clear()
        _uiState.update {
            it.copy(
                selectedDate = newDate,
                step = AttendanceStep.MARK,
                noticeRes = null,
                lockedWorkerAlertName = null,
            )
        }
        loadOlderDateIfNeeded(newDate)
        rebuildState(sessionSource.state.value)
    }

    private fun loadOlderDateIfNeeded(date: LocalDate) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val windowStart = session.currentWeek.start.minusDays(21)
        if (date.isBefore(windowStart)) {
            viewModelScope.launch {
                attendanceRepository.fetchAttendanceRange(farmId, date.minusDays(14), date).onSuccess { list ->
                    if (observedFarmId != farmId) return@onSuccess
                    extraFetchedAttendance = list
                    rebuildState(sessionSource.state.value)
                }
            }
        }
    }

    fun setMode(mode: AttendanceMark) {
        require(mode == AttendanceMark.PRESENT || mode == AttendanceMark.HALF)
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun tapWorker(workerId: String): TapWorkerOutcome =
        toggleWorkerMark(workerId, _uiState.value.activeMode)

    fun toggleWorkerMark(workerId: String, targetMark: AttendanceMark): TapWorkerOutcome {
        require(targetMark == AttendanceMark.PRESENT || targetMark == AttendanceMark.HALF)
        val tile = _uiState.value.tiles.firstOrNull { it.worker.id == workerId }
            ?: return TapWorkerOutcome.CLEARED
        if (tile.isLocked) {
            _uiState.update {
                it.copy(
                    lockedWorkerAlertName = tile.worker.name,
                    noticeRes = R.string.error_week_locked,
                )
            }
            return TapWorkerOutcome.LOCKED
        }
        ensureDraftInitialized()
        val currentMark = draftMarks[workerId] ?: AttendanceMark.ABSENT
        val newMark = if (currentMark == targetMark) AttendanceMark.ABSENT else targetMark
        draftMarks[workerId] = newMark
        hasUnsavedDraft = true
        rebuildState(sessionSource.state.value)
        return if (newMark == AttendanceMark.ABSENT) TapWorkerOutcome.CLEARED else TapWorkerOutcome.MARKED
    }

    fun applySameAsLastWorkingDay(): Boolean {
        val last = _uiState.value.lastWorkingDay
        if (last == null) {
            _uiState.update { it.copy(noticeRes = R.string.att_no_last_day) }
            return false
        }
        ensureDraftInitialized()
        for (tile in _uiState.value.tiles) {
            if (tile.isLocked) continue
            draftMarks[tile.worker.id] = last.marks[tile.worker.id] ?: AttendanceMark.ABSENT
        }
        hasUnsavedDraft = true
        rebuildState(sessionSource.state.value)
        return true
    }

    fun markEveryoneCame() {
        ensureDraftInitialized()
        for (tile in _uiState.value.tiles) {
            if (tile.isLocked) continue
            draftMarks[tile.worker.id] = AttendanceMark.PRESENT
        }
        hasUnsavedDraft = true
        rebuildState(sessionSource.state.value)
    }

    fun goToCheckStep() {
        _uiState.update { it.copy(step = AttendanceStep.CHECK, noticeRes = null) }
    }

    fun backToMarkStep() {
        // Explicitly preserves draftMarks so Back never loses unsaved marks.
        _uiState.update { it.copy(step = AttendanceStep.MARK, noticeRes = null) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(noticeRes = null, lockedWorkerAlertName = null) }
    }

    fun resolveConflict(item: AttendanceConflictItem, keepMark: AttendanceMark) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val myUid = session.authUser?.uid ?: return
        if (!conflictResolveInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                attendanceRepository.resolveConflict(
                    farmId = farmId,
                    attendance = item.attendance,
                    keepMark = keepMark,
                    resolverUid = myUid,
                    otherUid = item.otherUid,
                ).onSuccess {
                    if (observedFarmId == farmId) {
                        if (hasUnsavedDraft) {
                            draftMarks[item.attendance.workerId] = keepMark
                        }
                        _uiState.update { it.copy(noticeRes = R.string.conflict_resolved) }
                        rebuildState(sessionSource.state.value)
                    }
                }.onFailure { err ->
                    val res = if (err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        R.string.error_permission_denied
                    } else {
                        R.string.error_generic
                    }
                    _uiState.update { it.copy(noticeRes = res) }
                }
            } finally {
                conflictResolveInFlight.set(false)
            }
        }
    }

    fun saveAttendance(
        onError: () -> Unit = {},
        onSaved: () -> Unit,
    ) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val myUid = session.authUser?.uid ?: return
        if (!saveInFlight.compareAndSet(false, true)) return

        val date = _uiState.value.selectedDate
        val existingByWorker = combinedAttendance(session)
            .filter { it.date == date }
            .associateBy { it.workerId }

        val toWrite = mutableMapOf<String, AttendanceMark>()
        val previousMyMarks = mutableMapOf<String, AttendanceMark>()

        for (tile in _uiState.value.tiles) {
            if (tile.isLocked) continue
            val workerId = tile.worker.id
            val existing = existingByWorker[workerId]
            val oldEffective = existing?.let { ConflictResolver.evaluate(it).effectiveMark } ?: AttendanceMark.ABSENT
            val oldMyMark = existing?.marks?.get(myUid)?.mark ?: AttendanceMark.ABSENT
            val newMark = tile.mark

            // Write when mark changed OR worker is marked Present/Half (or explicitly clearing a prior mark)
            if (newMark != oldEffective || newMark != oldMyMark || (existing != null && newMark == AttendanceMark.ABSENT && oldMyMark != AttendanceMark.ABSENT)) {
                toWrite[workerId] = newMark
                previousMyMarks[workerId] = oldMyMark
            }
        }

        if (toWrite.isEmpty()) {
            saveInFlight.set(false)
            onSaved()
            return
        }

        _uiState.update { it.copy(isSaving = true, noticeRes = null) }
        viewModelScope.launch {
            try {
                attendanceRepository.saveDailyMarks(
                    farmId = farmId,
                    date = date,
                    uid = myUid,
                    marksByWorker = toWrite,
                ).fold(
                    onSuccess = {
                        hasUnsavedDraft = false
                        draftMarks.clear()
                        _uiState.update { it.copy(isSaving = false, noticeRes = null) }
                        undoManager.show(
                            messageRes = R.string.att_saved,
                            undoneMessageRes = R.string.att_undo_restored,
                        ) {
                            attendanceRepository.saveDailyMarks(
                                farmId = farmId,
                                date = date,
                                uid = myUid,
                                marksByWorker = previousMyMarks,
                            )
                        }
                        onSaved()
                    },
                    onFailure = { err ->
                        val errorRes = if (
                            err is FirebaseFirestoreException &&
                            err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                        ) {
                            R.string.att_save_permission_error
                        } else {
                            R.string.att_save_failed
                        }
                        _uiState.update { it.copy(isSaving = false, noticeRes = errorRes) }
                        onError()
                    },
                )
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    private fun ensureDraftInitialized() {
        if (!hasUnsavedDraft) {
            draftMarks = _uiState.value.tiles.associate { it.worker.id to it.mark }.toMutableMap()
        }
    }

    private fun combinedAttendance(session: FarmSessionState): List<Attendance> {
        if (extraFetchedAttendance.isEmpty()) return session.attendanceWindow
        val merged = LinkedHashMap<String, Attendance>()
        extraFetchedAttendance.forEach { merged[it.id] = it }
        session.attendanceWindow.forEach { merged[it.id] = it }
        return merged.values.toList()
    }

    private fun rebuildState(session: FarmSessionState) {
        val currentDate = _uiState.value.selectedDate.let { d ->
            if (d.isAfter(session.today)) session.today else d
        }
        val allAttendance = combinedAttendance(session)
        val attOnDate = allAttendance.filter { it.date == currentDate }.associateBy { it.workerId }
        val groupMap = session.groupById
        val activeWorkers = session.activeWorkersOrdered

        val tiles = activeWorkers.map { worker ->
            val att = attOnDate[worker.id]
            val eval = att?.let { ConflictResolver.evaluate(it) }
            val effective = eval?.effectiveMark ?: AttendanceMark.ABSENT
            val mark = if (hasUnsavedDraft) {
                draftMarks[worker.id] ?: effective
            } else {
                effective
            }
            val group = worker.groupId?.let { groupMap[it] }
            AttendanceWorkerTile(
                worker = worker,
                groupName = group?.name,
                groupColor = group?.color,
                photoFile = session.photoFiles[worker.id],
                mark = mark,
                isLocked = SettlementLocks.isLocked(worker.id, currentDate, session.settlementsWindow),
                hasConflict = eval?.hasConflict == true,
            )
        }

        val sections = tiles
            .groupBy { tile -> tile.worker.groupId?.takeIf { it in groupMap } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<AttendanceWorkerTile>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() },
            )
            .map { (groupId, groupTiles) ->
                val group = groupId?.let { groupMap[it] }
                AttendanceGroupSection(
                    groupId = groupId,
                    groupName = group?.name,
                    groupColor = group?.color,
                    tiles = groupTiles.sortedBy { it.worker.name.lowercase() },
                )
            }

        // Last working day selector (14-day lookback, active workers only)
        val effectiveByDate: Map<LocalDate, Map<String, AttendanceMark>> = allAttendance
            .groupBy { it.date }
            .mapValues { (_, list) ->
                list.associate { it.workerId to ConflictResolver.evaluate(it).effectiveMark }
            }
        val lastWorkingDay = LastWorkingDaySelector.select(
            today = currentDate,
            effectiveMarks = effectiveByDate,
            activeWorkerIds = activeWorkers.mapTo(mutableSetOf()) { it.id },
        )

        val myUid = session.authUser?.uid.orEmpty()
        val workerById = session.workers.associateBy { it.id }
        val conflicts = attOnDate.values.mapNotNull { att ->
            val eval = ConflictResolver.evaluate(att)
            if (!eval.hasConflict) return@mapNotNull null
            val otherEntry = eval.liveMarks.entries
                .filter { it.key != myUid }
                .maxByOrNull { it.value.atEpochMs }
                ?: eval.liveMarks.entries.firstOrNull()
                ?: return@mapNotNull null
            val myMark = eval.liveMarks[myUid]?.mark
                ?: eval.liveMarks.entries.firstOrNull { it.key != otherEntry.key }?.value?.mark
                ?: AttendanceMark.ABSENT
            AttendanceConflictItem(
                attendance = att,
                workerName = workerById[att.workerId]?.name ?: att.workerId,
                otherUid = otherEntry.key,
                otherName = session.memberName(otherEntry.key),
                otherMark = otherEntry.value.mark,
                otherAtEpochMs = otherEntry.value.atEpochMs,
                myMark = myMark,
            )
        }.sortedBy { it.workerName.lowercase() }

        _uiState.update {
            it.copy(
                selectedDate = currentDate,
                today = session.today,
                tiles = tiles,
                sections = sections,
                hasGroups = session.groups.isNotEmpty(),
                lastWorkingDay = lastWorkingDay,
                conflicts = conflicts,
                isOwner = session.isOwner,
            )
        }
    }
}
