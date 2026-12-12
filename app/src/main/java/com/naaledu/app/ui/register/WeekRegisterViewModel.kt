package com.naaledu.app.ui.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.repository.AttendanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

enum class RegisterCellState { PRESENT, HALF, ABSENT, FUTURE }

data class RegisterWorkerRow(
    val workerId: String,
    val workerName: String,
    val cells: List<RegisterCellState>,
    val halfDayUnits: Int,
)

data class RegisterGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val rows: List<RegisterWorkerRow>,
)

data class WeekRegisterUiState(
    val week: WeekPeriod = WeekPeriodCalculator.defaultPeriodContaining(LocalDate.now()),
    val days: List<LocalDate> = WeekPeriodCalculator.defaultPeriodContaining(LocalDate.now()).days,
    val today: LocalDate = LocalDate.now(),
    val settleDay: DayOfWeek = DayOfWeek.SATURDAY,
    val canGoNext: Boolean = false,
    val hasGroups: Boolean = false,
    val sections: List<RegisterGroupSection> = emptyList(),
    /** Daily totals in half-day units so both full and half days are represented accurately. */
    val dailyTotalHalfUnits: List<Int> = List(7) { 0 },
)

/** Strictly view-only ViewModel for Screen 5 (Week Register). Exposes ZERO mutation methods. */
@HiltViewModel
class WeekRegisterViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val attendanceRepository: AttendanceRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeekRegisterUiState())
    val uiState: StateFlow<WeekRegisterUiState> = _uiState.asStateFlow()

    private var selectedWeekOverride: WeekPeriod? = null
    private var extraAttendance: List<Attendance> = emptyList()
    private var initializedKey: String? = null
    private var observedFarmId: String? = null

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    selectedWeekOverride = null
                    extraAttendance = emptyList()
                }
                observedFarmId = session.activeFarmId
                rebuildState(session)
            }
        }
    }

    fun initialize(initialWeekStartIso: String?) {
        val key = initialWeekStartIso ?: "__default__"
        if (initializedKey == key) return
        initializedKey = key

        val session = sessionSource.state.value
        val parsed = initialWeekStartIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        selectedWeekOverride = if (parsed != null && parsed != session.currentWeek.start) {
            WeekPeriodCalculator.defaultPeriodContaining(parsed, session.settleDay)
        } else {
            null
        }
        selectedWeekOverride?.let { fetchOlderWeekIfNeeded(it) }
        rebuildState(session)
    }

    fun prevWeek() {
        val session = sessionSource.state.value
        val current = selectedWeekOverride ?: session.currentWeek
        val prev = WeekPeriodCalculator.shift(current, -1L, session.settleDay)
        selectedWeekOverride = prev
        fetchOlderWeekIfNeeded(prev)
        rebuildState(session)
    }

    fun nextWeek() {
        val session = sessionSource.state.value
        val current = selectedWeekOverride ?: session.currentWeek
        val farmWeek = session.currentWeek
        if (!current.end.isBefore(farmWeek.end)) return
        val next = WeekPeriodCalculator.shift(current, 1L, session.settleDay)
        selectedWeekOverride = if (!next.end.isBefore(farmWeek.end)) null else next
        selectedWeekOverride?.let { fetchOlderWeekIfNeeded(it) }
        rebuildState(session)
    }

    private fun fetchOlderWeekIfNeeded(week: WeekPeriod) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val windowStart = session.currentWeek.start.minusDays(21)
        if (week.start.isBefore(windowStart)) {
            viewModelScope.launch {
                attendanceRepository.fetchAttendanceRange(farmId, week.start, week.end).onSuccess {
                    if (observedFarmId != farmId) return@onSuccess
                    extraAttendance = it
                    rebuildState(sessionSource.state.value)
                }
            }
        }
    }

    private fun rebuildState(session: FarmSessionState) {
        val week = selectedWeekOverride ?: session.currentWeek
        val days = week.days
        val today = session.today
        val canGoNext = week.end.isBefore(session.currentWeek.end)

        val attMap = LinkedHashMap<String, Attendance>()
        extraAttendance.forEach { attMap[it.id] = it }
        session.attendanceWindow.forEach { attMap[it.id] = it }

        val weekAttByWorkerDate = attMap.values
            .filter { it.date in week }
            .associate { (it.workerId to it.date) to ConflictResolver.evaluate(it).effectiveMark }

        val groupMap = session.groupById
        val activeIds = session.activeWorkersOrdered.mapTo(mutableSetOf()) { it.id }
        val workersToShow = session.workers
            .filter { w ->
                w.id in activeIds || days.any { d ->
                    val m = weekAttByWorkerDate[w.id to d]
                    m != null && m != AttendanceMark.ABSENT
                }
            }

        val dailyUnits = IntArray(days.size)

        val sections = workersToShow
            .groupBy { worker -> worker.groupId?.takeIf { it in groupMap } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<com.naaledu.app.domain.model.Worker>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() },
            )
            .map { (groupId, groupWorkers) ->
                val group = groupId?.let { groupMap[it] }
                val rows = groupWorkers
                    .sortedBy { it.name.lowercase() }
                    .map { worker ->
                        var totalHalfUnits = 0
                        val cells = days.mapIndexed { idx, day ->
                            if (day.isAfter(today)) {
                                RegisterCellState.FUTURE
                            } else {
                                when (weekAttByWorkerDate[worker.id to day] ?: AttendanceMark.ABSENT) {
                                    AttendanceMark.PRESENT -> {
                                        totalHalfUnits += 2
                                        dailyUnits[idx] += 2
                                        RegisterCellState.PRESENT
                                    }
                                    AttendanceMark.HALF -> {
                                        totalHalfUnits += 1
                                        dailyUnits[idx] += 1
                                        RegisterCellState.HALF
                                    }
                                    AttendanceMark.ABSENT -> RegisterCellState.ABSENT
                                }
                            }
                        }
                        RegisterWorkerRow(
                            workerId = worker.id,
                            workerName = worker.name,
                            cells = cells,
                            halfDayUnits = totalHalfUnits,
                        )
                    }
                RegisterGroupSection(
                    groupId = groupId,
                    groupName = group?.name,
                    groupColor = group?.color,
                    rows = rows,
                )
            }

        _uiState.update {
            it.copy(
                week = week,
                days = days,
                today = today,
                settleDay = session.settleDay,
                canGoNext = canGoNext,
                hasGroups = session.groups.isNotEmpty(),
                sections = sections,
                dailyTotalHalfUnits = dailyUnits.toList(),
            )
        }
    }
}
