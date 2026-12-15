package com.naaledu.app.ui.pay

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.naaledu.app.BuildConfig
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.AlreadyPaidException
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.OwnerOnlyException
import com.naaledu.app.domain.engine.PayBreakdown
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.engine.SettlementBlockedByConflictException
import com.naaledu.app.domain.engine.SettlementDiff
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class WeeklyPayWorkerItem(
    val worker: Worker,
    val groupName: String?,
    val groupColor: GroupColor?,
    val photoFile: File?,
    val breakdown: PayBreakdown,
    val settlement: Settlement?,
    val paidByName: String?,
    val hasOpenConflict: Boolean,
    val firstConflictDate: LocalDate?,
) {
    val isPaid: Boolean get() = settlement?.status == SettlementStatus.PAID
    val displayToPayPaise: Long get() = if (isPaid) settlement!!.paidAmountPaise else breakdown.toPayPaise
    val displayCarriedOutPaise: Long get() = if (isPaid) settlement!!.carriedOutPaise else breakdown.carriedOutPaise
    val hasChanges: Boolean
        get() = breakdown.extrasPaise != 0L ||
            breakdown.cutsPaise != 0L ||
            breakdown.advancesPaise != 0L ||
            breakdown.carriedInPaise != 0L ||
            breakdown.adjustmentPaise != 0L
}

data class WeeklyPayGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val workers: List<WeeklyPayWorkerItem>,
)

data class WeeklyPaySummary(
    val totalWagesPaise: Long = 0L,
    val totalExtrasPaise: Long = 0L,
    val totalCutsPaise: Long = 0L,
    val totalAdvancesPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val totalRemainingToPayPaise: Long = 0L,
    val paidCount: Int = 0,
    val totalCount: Int = 0,
)

data class UnmarkPaidPreview(
    val item: WeeklyPayWorkerItem,
    val diff: SettlementDiff,
)

data class WeeklyPayUiState(
    val activeFarmId: String? = null,
    val week: WeekPeriod = WeekPeriodCalculator.defaultPeriodContaining(LocalDate.now()),
    val isCurrentWeek: Boolean = true,
    val canGoNextWeek: Boolean = false,
    val canSettleToday: Boolean = false,
    val settleDay: DayOfWeek = DayOfWeek.SATURDAY,
    val isOwner: Boolean = false,
    val hasGroups: Boolean = false,
    val sections: List<WeeklyPayGroupSection> = emptyList(),
    val summary: WeeklyPaySummary = WeeklyPaySummary(),
    val busyWorkerId: String? = null,
    val unmarkPreview: UnmarkPaidPreview? = null,
    @StringRes val messageRes: Int? = null,
    val messageArg: String? = null,
)

@HiltViewModel
class WeeklyPayViewModel @Inject constructor(
    private val sessionSource: FarmSessionSource,
    private val farmRepository: FarmRepository,
    private val attendanceRepository: AttendanceRepository,
    private val moneyAndSettlementRepository: MoneyAndSettlementRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeeklyPayUiState())
    val uiState: StateFlow<WeeklyPayUiState> = _uiState.asStateFlow()

    private var selectedWeekOverride: WeekPeriod? = null
    private val draftAdjustments = mutableMapOf<String, Long>()
    private var extraAttendance: List<Attendance> = emptyList()
    private var extraMoney: List<MoneyEntry> = emptyList()
    private var extraSettlements: List<Settlement> = emptyList()
    private var initializedWeekIso: String? = null
    private var observedFarmId: String? = null
    private val settlementOpInFlight = AtomicBoolean(false)
    private val settleTodayInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            sessionSource.state.collect { session ->
                if (observedFarmId != null && observedFarmId != session.activeFarmId) {
                    selectedWeekOverride = null
                    draftAdjustments.clear()
                    extraAttendance = emptyList()
                    extraMoney = emptyList()
                    extraSettlements = emptyList()
                    _uiState.update {
                        it.copy(
                            activeFarmId = session.activeFarmId,
                            unmarkPreview = null,
                            messageRes = null,
                            messageArg = null,
                            busyWorkerId = null,
                        )
                    }
                }
                observedFarmId = session.activeFarmId
                rebuildState(session)
            }
        }
    }

    fun initialize(initialWeekStartIso: String?) {
        if (initializedWeekIso == (initialWeekStartIso ?: "__default__")) return
        initializedWeekIso = initialWeekStartIso ?: "__default__"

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
        val current = activeWeek(session)
        val prev = WeekPeriodCalculator.shift(current, -1L, session.settleDay)
        selectedWeekOverride = prev
        fetchOlderWeekIfNeeded(prev)
        rebuildState(session)
    }

    fun nextWeek() {
        val session = sessionSource.state.value
        val current = activeWeek(session)
        val currentFarmWeek = session.currentWeek
        if (!current.end.isBefore(currentFarmWeek.end)) return
        val next = WeekPeriodCalculator.shift(current, 1L, session.settleDay)
        selectedWeekOverride = if (!next.end.isBefore(currentFarmWeek.end)) null else next
        selectedWeekOverride?.let { fetchOlderWeekIfNeeded(it) }
        rebuildState(session)
    }

    fun settleToday() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val currentWeek = session.currentWeek
        if (session.today !in currentWeek || session.today == currentWeek.end) return
        if (!settleTodayInFlight.compareAndSet(false, true)) return

        val result = WeekPeriodCalculator.settleToday(currentWeek, session.today, session.settleDay)
        viewModelScope.launch {
            try {
                farmRepository.setLastClosedWeekEnd(farmId, result.closedWeek.end).onSuccess {
                    if (observedFarmId == farmId) {
                        selectedWeekOverride = result.closedWeek
                        rebuildState(sessionSource.state.value)
                    }
                }.onFailure { err ->
                    debugLog("settleToday", err)
                    _uiState.update { it.copy(messageRes = errorResFor(err), messageArg = null) }
                }
            } finally {
                settleTodayInFlight.set(false)
            }
        }
    }

    fun setFinalAmount(workerId: String, desiredRupees: Long) {
        if (desiredRupees !in 0L..MAX_SETTLEMENT_RUPEES) return
        val item = findWorkerItem(workerId) ?: return
        if (item.isPaid) return
        val adj = PayCalculator.adjustmentForFinalAmount(item.breakdown, desiredRupees * 100L)
        draftAdjustments[adjustmentKey(item.breakdown.week, workerId)] = adj
        rebuildState(sessionSource.state.value)
    }

    fun writeOffCarried(workerId: String) {
        val session = sessionSource.state.value
        val item = findWorkerItem(workerId) ?: return
        if (item.isPaid || item.breakdown.carriedInPaise <= 0L) return
        try {
            val adj = PayCalculator.adjustmentAfterWriteOff(item.breakdown, session.currentRole)
            draftAdjustments[adjustmentKey(item.breakdown.week, workerId)] = adj
            rebuildState(session)
        } catch (_: OwnerOnlyException) {
            _uiState.update { it.copy(messageRes = R.string.error_owner_only, messageArg = null) }
        }
    }

    fun markAsPaid(workerId: String) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val myUid = session.authUser?.uid ?: return
        val item = findWorkerItem(workerId) ?: return
        if (_uiState.value.busyWorkerId != null || !settlementOpInFlight.compareAndSet(false, true)) return

        if (item.hasOpenConflict) {
            settlementOpInFlight.set(false)
            _uiState.update { it.copy(messageRes = R.string.pay_blocked_conflict, messageArg = null) }
            return
        }

        val snapshot = PayCalculator.toSettlement(
            breakdown = item.breakdown,
            farmId = farmId,
            paidByUid = myUid,
            paidAtEpochMs = System.currentTimeMillis(),
        )
        _uiState.update { it.copy(busyWorkerId = workerId, messageRes = null, messageArg = null) }
        viewModelScope.launch {
            try {
                moneyAndSettlementRepository.markAsPaid(
                    farmId = farmId,
                    settlement = snapshot,
                    hasOpenConflict = item.hasOpenConflict,
                    existingCached = item.settlement,
                ).fold(
                    onSuccess = {
                        draftAdjustments.remove(adjustmentKey(item.breakdown.week, workerId))
                        _uiState.update {
                            it.copy(
                                busyWorkerId = null,
                                messageRes = R.string.pay_marked_paid_toast,
                                messageArg = item.worker.name,
                            )
                        }
                    },
                    onFailure = { err ->
                        when (err) {
                            is AlreadyPaidException -> {
                                val byName = err.paidByUid?.let { session.memberName(it) }.orEmpty()
                                _uiState.update {
                                    it.copy(
                                        busyWorkerId = null,
                                        messageRes = R.string.pay_already_paid_by,
                                        messageArg = byName.ifBlank { "?" },
                                    )
                                }
                            }
                            is SettlementBlockedByConflictException -> {
                                _uiState.update {
                                    it.copy(
                                        busyWorkerId = null,
                                        messageRes = R.string.pay_blocked_conflict,
                                        messageArg = null,
                                    )
                                }
                            }
                            else -> {
                                debugLog("markAsPaid", err)
                                _uiState.update {
                                    it.copy(
                                        busyWorkerId = null,
                                        messageRes = errorResFor(err),
                                        messageArg = null,
                                    )
                                }
                            }
                        }
                    },
                )
            } finally {
                settlementOpInFlight.set(false)
            }
        }
    }

    fun requestUnmarkPaidPreview(workerId: String) {
        val item = findWorkerItem(workerId) ?: return
        val paidSettlement = item.settlement?.takeIf { it.status == SettlementStatus.PAID } ?: return
        val diff = PayCalculator.diffAgainstSettlement(paidSettlement, item.breakdown)
        _uiState.update { it.copy(unmarkPreview = UnmarkPaidPreview(item, diff)) }
    }

    fun dismissUnmarkPreview() {
        _uiState.update { it.copy(unmarkPreview = null) }
    }

    fun confirmUnmarkPaid() {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        if (_uiState.value.busyWorkerId != null || !settlementOpInFlight.compareAndSet(false, true)) return
        val preview = _uiState.value.unmarkPreview
        val settlement = preview?.item?.settlement
        if (preview == null || settlement == null) {
            settlementOpInFlight.set(false)
            return
        }
        _uiState.update { it.copy(unmarkPreview = null, busyWorkerId = preview.item.worker.id) }
        viewModelScope.launch {
            try {
                moneyAndSettlementRepository.unmarkPaid(
                    farmId = farmId,
                    settlement = settlement,
                    actorRole = session.currentRole,
                ).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                busyWorkerId = null,
                                messageRes = R.string.pay_unmarked_toast,
                                messageArg = preview.item.worker.name,
                            )
                        }
                    },
                    onFailure = { err ->
                        debugLog("confirmUnmarkPaid", err)
                        _uiState.update { it.copy(busyWorkerId = null, messageRes = errorResFor(err), messageArg = null) }
                    },
                )
            } finally {
                settlementOpInFlight.set(false)
            }
        }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(messageRes = null, messageArg = null) }
    }

    private fun fetchOlderWeekIfNeeded(week: WeekPeriod) {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: return
        val windowStart = session.currentWeek.start.minusDays(21)
        if (week.start.isBefore(windowStart)) {
            viewModelScope.launch {
                val attResult = attendanceRepository.fetchAttendanceRange(farmId, week.start, week.end)
                val moneyResult = moneyAndSettlementRepository.fetchMoneyRange(farmId, week.start, week.end)
                val setResult = moneyAndSettlementRepository.fetchSettlementsRange(
                    farmId = farmId,
                    start = week.start.minusDays(7),
                    end = week.end,
                )
                if (observedFarmId != farmId) return@launch
                attResult.onSuccess { extraAttendance = it }
                moneyResult.onSuccess { extraMoney = it }
                setResult.onSuccess { extraSettlements = it }
                rebuildState(sessionSource.state.value)
            }
        }
    }

    private fun activeWeek(session: FarmSessionState): WeekPeriod =
        selectedWeekOverride ?: session.currentWeek

    private fun adjustmentKey(week: WeekPeriod, workerId: String): String =
        "${week.start}_${week.end}_$workerId"

    private fun findWorkerItem(workerId: String): WeeklyPayWorkerItem? =
        _uiState.value.sections.asSequence().flatMap { it.workers.asSequence() }.firstOrNull { it.worker.id == workerId }

    private fun rebuildState(session: FarmSessionState) {
        val week = activeWeek(session)
        val currentWeek = session.currentWeek
        val isCurrent = week == currentWeek
        val canGoNext = week.end.isBefore(currentWeek.end)
        val canSettleToday = isCurrent && session.today in week && session.today.isBefore(week.end)

        val allAttendance = mergeById(extraAttendance, session.attendanceWindow) { it.id }
        val allMoney = mergeById(extraMoney, session.moneyWindow) { it.id }
        val allSettlements = mergeById(extraSettlements, session.settlementsWindow) { it.id }

        val weekAttendanceByWorker = allAttendance.filter { it.date in week }.groupBy { it.workerId }
        val weekMoneyByWorker = allMoney.filter { !it.deleted && it.date in week }.groupBy { it.workerId }
        val currentSettlementsByWorker = allSettlements
            .filter { it.weekStart == week.start && it.weekEnd == week.end }
            .associateBy { it.workerId }
        val priorCarriedByWorker = allSettlements
            .filter { it.status == SettlementStatus.PAID && it.weekEnd.isBefore(week.start) }
            .groupBy { it.workerId }
            .mapValues { (_, list) -> list.maxByOrNull { it.weekEnd }?.carriedOutPaise ?: 0L }

        val calculator = session.payCalculator()
        val groupMap = session.groupById

        val listedItems = mutableListOf<WeeklyPayWorkerItem>()
        for (worker in session.workers) {
            val workerWeekAtt = weekAttendanceByWorker[worker.id].orEmpty()
            val dayMarks = workerWeekAtt.associate {
                it.date to ConflictResolver.evaluate(it).effectiveMark
            }
            val settlement = currentSettlementsByWorker[worker.id]
            val carriedIn = priorCarriedByWorker[worker.id] ?: 0L
            val adjustment = if (settlement?.status == SettlementStatus.PAID) {
                settlement.adjustmentPaise
            } else {
                draftAdjustments[adjustmentKey(week, worker.id)] ?: 0L
            }

            val input = PayInput(
                worker = worker,
                week = week,
                dayMarks = dayMarks,
                moneyEntries = weekMoneyByWorker[worker.id].orEmpty(),
                carriedInPaise = carriedIn,
                adjustmentPaise = adjustment,
            )
            val listed = PayCalculator.isListedInWeeklyPay(input) || settlement?.status == SettlementStatus.PAID
            if (!listed) continue

            val breakdown = calculator.calculate(input)
            val openConflicts = workerWeekAtt.filter { ConflictResolver.evaluate(it).hasConflict }
            val group = worker.groupId?.let { groupMap[it] }
            listedItems += WeeklyPayWorkerItem(
                worker = worker,
                groupName = group?.name,
                groupColor = group?.color,
                photoFile = session.photoFiles[worker.id],
                breakdown = breakdown,
                settlement = settlement,
                paidByName = settlement?.paidByUid?.let { session.memberName(it) },
                hasOpenConflict = openConflicts.isNotEmpty(),
                firstConflictDate = openConflicts.minByOrNull { it.date }?.date,
            )
        }

        val sections = listedItems
            .groupBy { item -> item.worker.groupId?.takeIf { it in groupMap } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<WeeklyPayWorkerItem>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupMap[id]?.name?.lowercase() }.orEmpty() },
            )
            .map { (groupId, items) ->
                val group = groupId?.let { groupMap[it] }
                WeeklyPayGroupSection(
                    groupId = groupId,
                    groupName = group?.name,
                    groupColor = group?.color,
                    workers = items.sortedBy { it.worker.name.lowercase() },
                )
            }

        var totalWages = 0L
        var totalExtras = 0L
        var totalCuts = 0L
        var totalAdvances = 0L
        var totalPaid = 0L
        var totalRemaining = 0L
        var paidCount = 0

        for (item in listedItems) {
            totalWages += item.breakdown.wagesPaise
            totalExtras += item.breakdown.extrasPaise
            totalCuts += item.breakdown.cutsPaise
            totalAdvances += item.breakdown.advancesPaise
            if (item.isPaid) {
                paidCount++
                totalPaid += item.displayToPayPaise
            } else {
                totalRemaining += item.displayToPayPaise
            }
        }

        _uiState.update {
            it.copy(
                activeFarmId = session.activeFarmId,
                week = week,
                isCurrentWeek = isCurrent,
                canGoNextWeek = canGoNext,
                canSettleToday = canSettleToday,
                settleDay = session.settleDay,
                isOwner = session.isOwner,
                hasGroups = session.groups.isNotEmpty(),
                sections = sections,
                summary = WeeklyPaySummary(
                    totalWagesPaise = totalWages,
                    totalExtrasPaise = totalExtras,
                    totalCutsPaise = totalCuts,
                    totalAdvancesPaise = totalAdvances,
                    totalPaidPaise = totalPaid,
                    totalRemainingToPayPaise = totalRemaining,
                    paidCount = paidCount,
                    totalCount = listedItems.size,
                ),
            )
        }
    }

    private fun <T> mergeById(older: List<T>, live: List<T>, idOf: (T) -> String): List<T> {
        if (older.isEmpty()) return live
        val map = LinkedHashMap<String, T>()
        older.forEach { map[idOf(it)] = it }
        live.forEach { map[idOf(it)] = it }
        return map.values.toList()
    }

    @StringRes
    private fun errorResFor(err: Throwable): Int = when (err) {
        is OwnerOnlyException -> R.string.error_owner_only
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
            Log.e("NaaleduPay", "$action failed: ${err.javaClass.simpleName}: ${err.message}", err)
        }
    }

    private companion object {
        const val MAX_SETTLEMENT_RUPEES: Long = 10_000_000L // ₹1 crore (matches firestore.rules)
    }
}
