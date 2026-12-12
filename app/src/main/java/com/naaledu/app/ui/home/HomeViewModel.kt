package com.naaledu.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val farmName: String = "",
    val activeFarmId: String? = null,
    val memberships: List<FarmMembership> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.Synced(emptyList(), null),
    val today: LocalDate = LocalDate.now(),
    val settleDay: DayOfWeek = DayOfWeek.SATURDAY,
    val presentToday: Int = 0,
    val halfToday: Int = 0,
    val notMarkedToday: Int = 0,
    val totalActiveWorkers: Int = 0,
    val unresolvedConflictCount: Int = 0,
    val firstConflictDate: LocalDate? = null,
    val weekSoFarToPayPaise: Long = 0L,
) {
    /** Always true on Home so users with 1 farm can also reach "Start or join another farm" in 1 tap. */
    val showFarmSwitcher: Boolean get() = true
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = sessionSource.state
        .map(::mapSessionToHome)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = mapSessionToHome(sessionSource.state.value),
        )

    fun switchFarm(farmId: String) {
        viewModelScope.launch {
            sessionSource.switchFarm(farmId)
        }
    }

    private fun mapSessionToHome(session: FarmSessionState): HomeUiState {
        val activeWorkers = session.activeWorkersOrdered
        val today = session.today
        val todayAttendance = session.attendanceWindow
            .filter { it.date == today }
            .associateBy { it.workerId }

        var present = 0
        var half = 0
        var notMarked = 0
        for (worker in activeWorkers) {
            val att = todayAttendance[worker.id]
            val effective = att?.let { ConflictResolver.evaluate(it).effectiveMark } ?: AttendanceMark.ABSENT
            when (effective) {
                AttendanceMark.PRESENT -> present++
                AttendanceMark.HALF -> half++
                AttendanceMark.ABSENT -> notMarked++
            }
        }

        val currentWeek = session.currentWeek
        val conflicts = session.unresolvedConflictsInWeek(currentWeek)
            .sortedByDescending { it.date }

        val calculator = session.payCalculator()
        val weekAttendanceByWorker = session.attendanceWindow
            .filter { it.date in currentWeek }
            .groupBy { it.workerId }
        val weekMoneyByWorker = session.moneyWindow
            .filter { !it.deleted && it.date in currentWeek }
            .groupBy { it.workerId }
        val settlementsByWorker = session.settlementsWindow
            .filter { it.weekStart == currentWeek.start && it.weekEnd == currentWeek.end }
            .associateBy { it.workerId }
        val priorCarriedOutByWorker = session.settlementsWindow
            .filter { it.status == SettlementStatus.PAID && it.weekEnd.isBefore(currentWeek.start) }
            .groupBy { it.workerId }
            .mapValues { (_, list) -> list.maxByOrNull { it.weekEnd }?.carriedOutPaise ?: 0L }

        var weekSoFarToPay = 0L
        for (worker in session.workers) {
            val paidSettlement = settlementsByWorker[worker.id]?.takeIf { it.status == SettlementStatus.PAID }
            if (paidSettlement != null) continue
            val dayMarks = weekAttendanceByWorker[worker.id].orEmpty().associate {
                it.date to ConflictResolver.evaluate(it).effectiveMark
            }
            val input = PayInput(
                worker = worker,
                week = currentWeek,
                dayMarks = dayMarks,
                moneyEntries = weekMoneyByWorker[worker.id].orEmpty(),
                carriedInPaise = priorCarriedOutByWorker[worker.id] ?: 0L,
            )
            if (PayCalculator.isListedInWeeklyPay(input)) {
                weekSoFarToPay += calculator.calculate(input).toPayPaise
            }
        }

        val farmName = session.farm?.name
            ?: session.memberships.firstOrNull { it.farmId == session.activeFarmId }?.farmName
            ?: ""

        return HomeUiState(
            farmName = farmName,
            activeFarmId = session.activeFarmId,
            memberships = session.memberships,
            syncStatus = session.syncStatus,
            today = today,
            settleDay = session.settleDay,
            presentToday = present,
            halfToday = half,
            notMarkedToday = notMarked,
            totalActiveWorkers = activeWorkers.size,
            unresolvedConflictCount = conflicts.size,
            firstConflictDate = conflicts.firstOrNull()?.date,
            weekSoFarToPayPaise = weekSoFarToPay,
        )
    }
}
