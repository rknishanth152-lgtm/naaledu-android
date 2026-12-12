package com.naaledu.app.ui.summary

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.naaledu.app.BuildConfig
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.OwnerOnlyException
import com.naaledu.app.domain.engine.SettlementLocks
import com.naaledu.app.domain.engine.SummaryCalculator
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.domain.engine.WorkerCompleteSummary
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.PAISE_PER_RUPEE
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.PhotoTooLargeException
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import com.naaledu.app.ui.workers.GroupListItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

enum class WorkerProfileTab {
    ATTENDANCE,
    MONEY_PAY,
    WAGE_HISTORY,
}

@Immutable
data class DeleteWorkerPrompt(
    val workerId: String,
    val workerName: String,
    val hasHistory: Boolean,
)

@Immutable
data class WorkerProfileUiState(
    val activeFarmId: String? = null,
    val period: SummaryPeriod = SummaryPeriod.ALL_TIME,
    val selectedTab: WorkerProfileTab = WorkerProfileTab.ATTENDANCE,
    val summary: WorkerCompleteSummary? = null,
    val photoFile: File? = null,
    val groups: List<GroupListItem> = emptyList(),
    val lockedDates: Set<LocalDate> = emptySet(),
    val isOwner: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val weekStart: LocalDate = LocalDate.now(),
    val isLoadingHistory: Boolean = false,
    val isBusy: Boolean = false,
    val deletePrompt: DeleteWorkerPrompt? = null,
    @StringRes val messageRes: Int? = null,
)

@HiltViewModel
class WorkerProfileViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val farmRepository: FarmRepository,
    private val attendanceRepository: AttendanceRepository,
    private val moneyRepository: MoneyAndSettlementRepository,
    private val photoRepository: WorkerPhotoRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkerProfileUiState())
    val uiState: StateFlow<WorkerProfileUiState> = _uiState.asStateFlow()

    private var targetWorkerId: String? = null
    private var initializedKey: String? = null
    private var observedFarmId: String? = null
    private var loadedHistoryFarmId: String? = null
    private var historyLoadJob: Job? = null
    private var allAttendance: List<Attendance> = emptyList()
    private var allMoney: List<MoneyEntry> = emptyList()
    private var allSettlements: List<Settlement> = emptyList()
    private val mutationInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    historyLoadJob?.cancel()
                    loadedHistoryFarmId = null
                    allAttendance = emptyList()
                    allMoney = emptyList()
                    allSettlements = emptyList()
                    _uiState.update {
                        it.copy(
                            activeFarmId = session.activeFarmId,
                            summary = null,
                            selectedTab = WorkerProfileTab.ATTENDANCE,
                            deletePrompt = null,
                            messageRes = null,
                            isLoadingHistory = false,
                        )
                    }
                }
                observedFarmId = session.activeFarmId
                val farmId = session.activeFarmId
                if (farmId != null && farmId != loadedHistoryFarmId) {
                    loadAllHistoryForFarm(farmId)
                }
                rebuildState(session)
            }
        }
    }

    fun initialize(workerId: String, initialPeriodName: String?) {
        val key = "${workerId}_${initialPeriodName.orEmpty()}"
        if (initializedKey == key) return
        initializedKey = key
        targetWorkerId = workerId

        val parsedPeriod = initialPeriodName
            ?.let { runCatching { SummaryPeriod.valueOf(it) }.getOrNull() }
            ?: SummaryPeriod.ALL_TIME

        _uiState.update {
            it.copy(
                period = parsedPeriod,
                selectedTab = WorkerProfileTab.ATTENDANCE,
                messageRes = null,
            )
        }
        val session = sessionSource.state.value
        val farmId = session.activeFarmId
        if (farmId != null && farmId != loadedHistoryFarmId) {
            loadAllHistoryForFarm(farmId)
        }
        rebuildState(session)
    }

    fun selectPeriod(period: SummaryPeriod) {
        if (_uiState.value.period == period) return
        _uiState.update { it.copy(period = period) }
        rebuildState(sessionSource.state.value)
    }

    fun selectTab(tab: WorkerProfileTab) {
        if (_uiState.value.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    fun createTempCameraUri(): Uri = photoRepository.createTempCameraUri()

    fun updatePhoto(uri: Uri) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val worker = _uiState.value.summary?.worker ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                photoRepository.compressPhoto(uri).fold(
                    onSuccess = { bytes ->
                        photoRepository.uploadWorkerPhoto(farmId, worker.id, worker.photoVersion, bytes).fold(
                            onSuccess = { _uiState.update { it.copy(isBusy = false) } },
                            onFailure = { err ->
                                debugLog("updatePhoto.upload", err)
                                _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                            },
                        )
                    },
                    onFailure = { err ->
                        debugLog("updatePhoto.compress", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun updateWorkerDetails(
        newName: String,
        newGender: Gender,
        newGroupId: String?,
        effectiveDate: LocalDate,
        newWageRupees: Long? = null,
    ) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val summary = _uiState.value.summary ?: return
        val worker = summary.worker
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.error_name_required) }
            return
        }
        val wageChanged = newWageRupees != null &&
            newWageRupees * PAISE_PER_RUPEE != summary.currentDailyWagePaise
        if (newWageRupees != null && newWageRupees !in 1L..MAX_WAGE_RUPEES) {
            _uiState.update { it.copy(messageRes = if (newWageRupees <= 0L) R.string.money_err_zero else R.string.money_err_max) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                val detailsChanged = newName.trim() != worker.name ||
                    newGender != worker.gender ||
                    newGroupId != worker.groupId
                if (detailsChanged || !wageChanged) {
                    val detailsResult = farmRepository.updateWorker(
                        farmId = farmId,
                        worker = worker,
                        newName = newName.trim(),
                        newGender = newGender,
                        newGroupId = newGroupId,
                        changeValidFrom = effectiveDate,
                    )
                    if (detailsResult.isFailure) {
                        val err = detailsResult.exceptionOrNull()!!
                        debugLog("updateWorkerDetails", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                        return@launch
                    }
                }
                if (wageChanged) {
                    val preserveBaseline = if (session.workerWageHistory.none { it.workerId == worker.id }) {
                        worker.dailyWagePaise
                    } else {
                        null
                    }
                    farmRepository.setWorkerDailyWage(
                        farmId = farmId,
                        workerId = worker.id,
                        dailyWagePaise = newWageRupees * PAISE_PER_RUPEE,
                        validFrom = effectiveDate,
                        actorRole = session.currentRole,
                        preserveBaselinePaise = preserveBaseline,
                    ).fold(
                        onSuccess = { _uiState.update { it.copy(isBusy = false) } },
                        onFailure = { err ->
                            debugLog("updateWorkerDetails.wage", err)
                            _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                        },
                    )
                } else {
                    _uiState.update { it.copy(isBusy = false) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun setDailyWage(rupees: Long, validFrom: LocalDate) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val worker = _uiState.value.summary?.worker ?: return
        if (rupees !in 1L..MAX_WAGE_RUPEES) {
            _uiState.update { it.copy(messageRes = if (rupees <= 0L) R.string.money_err_zero else R.string.money_err_max) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        val preserveBaseline = if (session.workerWageHistory.none { it.workerId == worker.id }) {
            worker.dailyWagePaise
        } else {
            null
        }
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                farmRepository.setWorkerDailyWage(
                    farmId = farmId,
                    workerId = worker.id,
                    dailyWagePaise = rupees * PAISE_PER_RUPEE,
                    validFrom = validFrom,
                    actorRole = session.currentRole,
                    preserveBaselinePaise = preserveBaseline,
                ).fold(
                    onSuccess = { _uiState.update { it.copy(isBusy = false) } },
                    onFailure = { err ->
                        debugLog("setDailyWage", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun toggleStatus() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val worker = _uiState.value.summary?.worker ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        val next = if (worker.status == WorkerStatus.ACTIVE) WorkerStatus.NOT_COMING else WorkerStatus.ACTIVE
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                farmRepository.setWorkerStatus(farmId, worker.id, next).fold(
                    onSuccess = { _uiState.update { it.copy(isBusy = false) } },
                    onFailure = { err ->
                        debugLog("toggleStatus", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun requestDeleteWorker() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val worker = _uiState.value.summary?.worker ?: return
        if (worker.deleted) return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, messageRes = null) }
        viewModelScope.launch {
            try {
                val localHasHistory = allAttendance.any { it.workerId == worker.id } ||
                    allMoney.any { it.workerId == worker.id } ||
                    allSettlements.any { it.workerId == worker.id } ||
                    session.attendanceWindow.any { it.workerId == worker.id } ||
                    session.moneyWindow.any { it.workerId == worker.id } ||
                    session.settlementsWindow.any { it.workerId == worker.id }
                val hasHistory = if (localHasHistory) {
                    true
                } else {
                    farmRepository.hasWorkerHistory(farmId, worker.id).getOrDefault(true)
                }
                if (observedFarmId != farmId) return@launch
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deletePrompt = DeleteWorkerPrompt(
                            workerId = worker.id,
                            workerName = worker.name,
                            hasHistory = hasHistory,
                        ),
                    )
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun dismissDeletePrompt() {
        _uiState.update { it.copy(deletePrompt = null) }
    }

    fun confirmDeleteWorker(onDeleted: () -> Unit) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val prompt = _uiState.value.deletePrompt ?: return
        if (!mutationInFlight.compareAndSet(false, true)) return
        _uiState.update { it.copy(isBusy = true, deletePrompt = null, messageRes = null) }
        viewModelScope.launch {
            try {
                farmRepository.deleteWorker(farmId, prompt.workerId).fold(
                    onSuccess = {
                        _uiState.update { it.copy(isBusy = false) }
                        onDeleted()
                    },
                    onFailure = { err ->
                        debugLog("confirmDeleteWorker", err)
                        _uiState.update { it.copy(isBusy = false, messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    fun softDeleteMoneyEntry(entry: MoneyEntry) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val mergedSettlements = mergeById(allSettlements, session.settlementsWindow) { it.id }
        if (SettlementLocks.isLocked(entry.workerId, entry.date, mergedSettlements)) {
            _uiState.update { it.copy(messageRes = R.string.error_week_locked) }
            return
        }
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                moneyRepository.softDeleteMoneyEntry(farmId, entry.id).fold(
                    onSuccess = {
                        if (observedFarmId == farmId) {
                            allMoney = allMoney.map { if (it.id == entry.id) it.copy(deleted = true) else it }
                            rebuildState(sessionSource.state.value)
                        }
                    },
                    onFailure = { err ->
                        debugLog("softDeleteMoneyEntry", err)
                        _uiState.update { it.copy(messageRes = errorResFor(err)) }
                    },
                )
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    private fun loadAllHistoryForFarm(farmId: String) {
        historyLoadJob?.cancel()
        loadedHistoryFarmId = farmId
        _uiState.update { it.copy(isLoadingHistory = true) }
        historyLoadJob = viewModelScope.launch {
            val attDef = async { attendanceRepository.fetchAllAttendance(farmId).getOrDefault(emptyList()) }
            val moneyDef = async { moneyRepository.fetchAllMoneyEntries(farmId).getOrDefault(emptyList()) }
            val setDef = async { moneyRepository.fetchAllSettlements(farmId).getOrDefault(emptyList()) }
            val att = attDef.await()
            val money = moneyDef.await()
            val set = setDef.await()
            if (observedFarmId != farmId) return@launch
            allAttendance = att
            allMoney = money
            allSettlements = set
            _uiState.update { it.copy(isLoadingHistory = false) }
            rebuildState(sessionSource.state.value)
        }
    }

    private fun rebuildState(session: FarmSessionState) {
        val workerId = targetWorkerId
        val worker = workerId?.let { id -> session.workers.firstOrNull { it.id == id } }
        val groupMap = session.groupById
        val activeCounts = session.workers
            .filter { !it.deleted && it.status == WorkerStatus.ACTIVE }
            .groupingBy { it.groupId }
            .eachCount()
        val groupItems = session.groups.map { g -> GroupListItem(g, activeCounts[g.id] ?: 0) }

        if (worker == null) {
            _uiState.update {
                it.copy(
                    activeFarmId = session.activeFarmId,
                    summary = null,
                    photoFile = null,
                    groups = groupItems,
                    lockedDates = emptySet(),
                    isOwner = session.isOwner,
                    today = session.today,
                    weekStart = session.currentWeek.start,
                )
            }
            return
        }

        val mergedAttendance = mergeById(allAttendance, session.attendanceWindow) { it.id }
            .filter { it.workerId == worker.id }
        val mergedMoney = mergeById(allMoney, session.moneyWindow) { it.id }
            .filter { it.workerId == worker.id }
        val mergedSettlements = mergeById(allSettlements, session.settlementsWindow) { it.id }
            .filter { it.workerId == worker.id }

        val calculator = SummaryCalculator(session.workerWageHistory)
        val summary = calculator.calculateWorkerSummary(
            worker = worker,
            group = worker.groupId?.let { groupMap[it] },
            workerAttendance = mergedAttendance,
            workerMoneyEntries = mergedMoney,
            workerSettlements = mergedSettlements,
            period = _uiState.value.period,
            today = session.today,
            settleDay = session.settleDay,
            currentWeek = session.currentWeek,
        )
        val lockedDates = summary.moneyLog
            .map { it.date }
            .filterTo(mutableSetOf()) { d -> SettlementLocks.isLocked(worker.id, d, mergedSettlements) }

        _uiState.update {
            it.copy(
                activeFarmId = session.activeFarmId,
                summary = summary,
                photoFile = session.photoFiles[worker.id],
                groups = groupItems,
                lockedDates = lockedDates,
                isOwner = session.isOwner,
                today = session.today,
                weekStart = session.currentWeek.start,
            )
        }
    }

    @StringRes
    private fun errorResFor(err: Throwable): Int = when (err) {
        is OwnerOnlyException -> R.string.error_owner_only
        is PhotoTooLargeException -> R.string.error_photo_too_large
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
            Log.e("NaaleduProfile", "$action failed: ${err.javaClass.simpleName}: ${err.message}", err)
        }
    }

    private companion object {
        const val MAX_WAGE_RUPEES: Long = 99_999L
    }
}
