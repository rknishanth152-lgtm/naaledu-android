package com.naaledu.app.ui.summary

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.FarmSummary
import com.naaledu.app.domain.engine.SummaryCalculator
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class FarmSummaryUiState(
    val activeFarmId: String? = null,
    val farmName: String = "",
    val period: SummaryPeriod = SummaryPeriod.THIS_WEEK,
    val today: LocalDate = LocalDate.now(),
    val settleDay: DayOfWeek = DayOfWeek.SATURDAY,
    val currentWeek: WeekPeriod = WeekPeriodCalculator.defaultPeriodContaining(today, settleDay),
    val isLoadingHistory: Boolean = false,
    val summary: FarmSummary = FarmSummary(
        period = SummaryPeriod.THIS_WEEK,
        activeWorkerCount = 0,
        inactiveWorkerCount = 0,
        groupCount = 0,
        totalFullDays = 0,
        totalHalfDays = 0,
        totalEquivalentHalfUnits = 0,
        totalConflictDays = 0,
        totalWagesEarnedPaise = 0L,
        totalExtraPaise = 0L,
        totalCutPaise = 0L,
        totalAdvancePaise = 0L,
        totalSettledPaidPaise = 0L,
        totalPendingUnpaidPaise = 0L,
        groupSummaries = emptyList(),
        workerSummaries = emptyList(),
    ),
    val photoFiles: Map<String, File> = emptyMap(),
)

@HiltViewModel
class FarmSummaryViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val attendanceRepository: AttendanceRepository,
    private val moneyRepository: MoneyAndSettlementRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FarmSummaryUiState())
    val uiState: StateFlow<FarmSummaryUiState> = _uiState.asStateFlow()

    private var observedFarmId: String? = null
    private var loadedHistoryFarmId: String? = null
    private var historyLoadJob: Job? = null
    private var allAttendance: List<Attendance> = emptyList()
    private var allMoney: List<MoneyEntry> = emptyList()
    private var allSettlements: List<Settlement> = emptyList()

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    // Clean farm-switch reset: clear prior farm's fetched history & period state
                    historyLoadJob?.cancel()
                    loadedHistoryFarmId = null
                    allAttendance = emptyList()
                    allMoney = emptyList()
                    allSettlements = emptyList()
                    _uiState.update {
                        it.copy(
                            activeFarmId = session.activeFarmId,
                            period = SummaryPeriod.THIS_WEEK,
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

    fun selectPeriod(period: SummaryPeriod) {
        if (_uiState.value.period == period) return
        _uiState.update { it.copy(period = period) }
        rebuildState(sessionSource.state.value)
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
        val period = _uiState.value.period
        val mergedAttendance = mergeById(allAttendance, session.attendanceWindow) { it.id }
        val mergedMoney = mergeById(allMoney, session.moneyWindow) { it.id }
        val mergedSettlements = mergeById(allSettlements, session.settlementsWindow) { it.id }

        val calculator = SummaryCalculator(session.workerWageHistory)
        val summary = calculator.calculateFarmSummary(
            workers = session.workers,
            groups = session.groups,
            attendance = mergedAttendance,
            moneyEntries = mergedMoney,
            settlements = mergedSettlements,
            period = period,
            today = session.today,
            settleDay = session.settleDay,
            currentWeek = session.currentWeek,
        )
        val farmName = session.farm?.name
            ?: session.memberships.firstOrNull { it.farmId == session.activeFarmId }?.farmName
            ?: ""

        _uiState.update {
            it.copy(
                activeFarmId = session.activeFarmId,
                farmName = farmName,
                today = session.today,
                settleDay = session.settleDay,
                currentWeek = session.currentWeek,
                summary = summary,
                photoFiles = session.photoFiles,
            )
        }
    }
}

internal fun <T> mergeById(base: List<T>, live: List<T>, idOf: (T) -> String): List<T> {
    if (base.isEmpty()) return live
    if (live.isEmpty()) return base
    val map = LinkedHashMap<String, T>(base.size + live.size)
    base.forEach { map[idOf(it)] = it }
    live.forEach { map[idOf(it)] = it }
    return map.values.toList()
}
