package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class SummaryPeriod {
    THIS_WEEK,
    THIS_MONTH,
    ALL_TIME,
}

data class WorkerAttendanceLogItem(
    val date: LocalDate,
    val mark: AttendanceMark,
    val dailyWageAppliedPaise: Long,
    val dayEarnedPaise: Long,
    val hasConflict: Boolean,
)

data class WorkerAttendanceMonthGroup(
    val month: YearMonth,
    val items: List<WorkerAttendanceLogItem>,
    val fullDays: Int,
    val halfDays: Int,
) {
    val totalHalfUnits: Int get() = fullDays * 2 + halfDays
}

data class WorkerCompleteSummary(
    val worker: Worker,
    val groupName: String?,
    val groupColor: GroupColor?,
    val currentDailyWagePaise: Long,
    val period: SummaryPeriod,
    val fullDaysCount: Int,
    val halfDaysCount: Int,
    val totalEquivalentHalfUnits: Int,
    val conflictDaysCount: Int,
    val firstWorkedDate: LocalDate?,
    val lastWorkedDate: LocalDate?,
    val allTimeFirstWorkedDate: LocalDate?,
    val allTimeLastWorkedDate: LocalDate?,
    val weeksWorkedCount: Int,
    val totalWagesEarnedPaise: Long,
    val totalExtraPaise: Long,
    val totalCutPaise: Long,
    val totalAdvancePaise: Long,
    val totalSettledPaidPaise: Long,
    val pendingUnpaidPaise: Long,
    val attendanceByMonth: List<WorkerAttendanceMonthGroup>,
    val settlementsLog: List<Settlement>,
    val moneyLog: List<MoneyEntry>,
    val wageHistory: List<WorkerWageHistory>,
)

data class GroupSummary(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val workerCount: Int,
    val fullDays: Int,
    val halfDays: Int,
    val totalEquivalentHalfUnits: Int,
    val totalWagesEarnedPaise: Long,
    val totalSettledPaidPaise: Long,
    val totalPendingUnpaidPaise: Long,
)

data class FarmSummary(
    val period: SummaryPeriod,
    val activeWorkerCount: Int,
    val inactiveWorkerCount: Int,
    val groupCount: Int,
    val totalFullDays: Int,
    val totalHalfDays: Int,
    val totalEquivalentHalfUnits: Int,
    val totalConflictDays: Int,
    val totalWagesEarnedPaise: Long,
    val totalExtraPaise: Long,
    val totalCutPaise: Long,
    val totalAdvancePaise: Long,
    val totalSettledPaidPaise: Long,
    val totalPendingUnpaidPaise: Long,
    val groupSummaries: List<GroupSummary>,
    val workerSummaries: List<WorkerCompleteSummary>,
)

/**
 * Pure Kotlin, offline-first summary calculator (zero Android/Firestore dependencies).
 * Uses `Long` paise throughout, historical `WageResolver` per date, `ConflictResolver` for
 * effective marks & conflicts, and final-only half-up rupee rounding (`PayCalculator`).
 */
class SummaryCalculator(
    private val wageHistory: List<WorkerWageHistory>,
) {
    private val wageResolver = WageResolver(wageHistory)

    fun calculateFarmSummary(
        workers: List<Worker>,
        groups: List<Group>,
        attendance: List<Attendance>,
        moneyEntries: List<MoneyEntry>,
        settlements: List<Settlement>,
        period: SummaryPeriod,
        today: LocalDate,
        settleDay: DayOfWeek,
        currentWeek: WeekPeriod = WeekPeriodCalculator.defaultPeriodContaining(today, settleDay),
    ): FarmSummary {
        val groupMap = groups.filter { it.active }.associateBy { it.id }
        val attendanceByWorker = attendance.groupBy { it.workerId }
        val moneyByWorker = moneyEntries.groupBy { it.workerId }
        val settlementsByWorker = settlements.groupBy { it.workerId }

        val workerSummaries = workers.map { worker ->
            val group = worker.groupId?.let { groupMap[it] }
            calculateWorkerSummary(
                worker = worker,
                group = group,
                workerAttendance = attendanceByWorker[worker.id].orEmpty(),
                workerMoneyEntries = moneyByWorker[worker.id].orEmpty(),
                workerSettlements = settlementsByWorker[worker.id].orEmpty(),
                period = period,
                today = today,
                settleDay = settleDay,
                currentWeek = currentWeek,
            )
        }.filter { s ->
            !s.worker.deleted ||
                s.fullDaysCount > 0 ||
                s.halfDaysCount > 0 ||
                s.totalExtraPaise > 0L ||
                s.totalCutPaise > 0L ||
                s.totalAdvancePaise > 0L ||
                s.totalSettledPaidPaise > 0L ||
                s.pendingUnpaidPaise > 0L
        }.sortedWith(
            compareBy<WorkerCompleteSummary> { it.worker.deleted }
                .thenBy { it.worker.status != WorkerStatus.ACTIVE }
                .thenByDescending { it.totalEquivalentHalfUnits }
                .thenByDescending { it.pendingUnpaidPaise }
                .thenBy { it.worker.name.lowercase() },
        )

        val activeCount = workers.count { !it.deleted && it.status == WorkerStatus.ACTIVE }
        val inactiveCount = workers.count { !it.deleted && it.status == WorkerStatus.NOT_COMING }

        val byGroupKey = workerSummaries.groupBy { summary ->
            summary.worker.groupId?.takeIf { it in groupMap }
        }
        val groupSummaries = buildList {
            for (group in groupMap.values.sortedBy { it.name.lowercase() }) {
                val list = byGroupKey[group.id].orEmpty()
                add(buildGroupSummary(group.id, group.name, group.color, list))
            }
            val ungrouped = byGroupKey[null].orEmpty()
            if (ungrouped.isNotEmpty() && groupMap.isNotEmpty()) {
                add(buildGroupSummary(null, null, null, ungrouped))
            }
        }

        return FarmSummary(
            period = period,
            activeWorkerCount = activeCount,
            inactiveWorkerCount = inactiveCount,
            groupCount = groupMap.size,
            totalFullDays = workerSummaries.sumOf { it.fullDaysCount },
            totalHalfDays = workerSummaries.sumOf { it.halfDaysCount },
            totalEquivalentHalfUnits = workerSummaries.sumOf { it.totalEquivalentHalfUnits },
            totalConflictDays = workerSummaries.sumOf { it.conflictDaysCount },
            totalWagesEarnedPaise = workerSummaries.sumOf { it.totalWagesEarnedPaise },
            totalExtraPaise = workerSummaries.sumOf { it.totalExtraPaise },
            totalCutPaise = workerSummaries.sumOf { it.totalCutPaise },
            totalAdvancePaise = workerSummaries.sumOf { it.totalAdvancePaise },
            totalSettledPaidPaise = workerSummaries.sumOf { it.totalSettledPaidPaise },
            totalPendingUnpaidPaise = workerSummaries.sumOf { it.pendingUnpaidPaise },
            groupSummaries = groupSummaries,
            workerSummaries = workerSummaries,
        )
    }

    fun calculateWorkerSummary(
        worker: Worker,
        group: Group?,
        workerAttendance: List<Attendance>,
        workerMoneyEntries: List<MoneyEntry>,
        workerSettlements: List<Settlement>,
        period: SummaryPeriod,
        today: LocalDate,
        settleDay: DayOfWeek,
        currentWeek: WeekPeriod = WeekPeriodCalculator.defaultPeriodContaining(today, settleDay),
    ): WorkerCompleteSummary {
        val (rangeStart, rangeEnd) = dateRange(period, today, currentWeek)

        fun inRange(date: LocalDate): Boolean {
            if (date.isAfter(today)) return false
            if (rangeStart != null && date.isBefore(rangeStart)) return false
            if (rangeEnd != null && date.isAfter(rangeEnd)) return false
            return true
        }

        fun settlementInRange(s: Settlement): Boolean = when (period) {
            SummaryPeriod.THIS_WEEK -> s.weekStart == currentWeek.start && s.weekEnd == currentWeek.end
            SummaryPeriod.THIS_MONTH -> rangeStart != null && !s.weekEnd.isBefore(rangeStart) && !s.weekEnd.isAfter(today)
            SummaryPeriod.ALL_TIME -> true
        }

        // Deduplicate attendance by date (latest/single doc per date) and evaluate conflicts once.
        val attendanceByDate = workerAttendance
            .filter { !it.date.isAfter(today) }
            .associateBy { it.date }

        val allActivePaidSettlements = workerSettlements.filter { it.status == SettlementStatus.PAID }
        fun isDateSettled(date: LocalDate): Boolean =
            allActivePaidSettlements.any { !date.isBefore(it.weekStart) && !date.isAfter(it.weekEnd) }

        var allTimeFirst: LocalDate? = null
        var allTimeLast: LocalDate? = null
        var fullDays = 0
        var halfDays = 0
        var conflictDays = 0
        var rawWagesPaise = 0L
        var unsettledWagesRawPaise = 0L
        var periodFirst: LocalDate? = null
        var periodLast: LocalDate? = null
        val workedWeekStarts = mutableSetOf<LocalDate>()
        val attendanceItems = mutableListOf<WorkerAttendanceLogItem>()

        for ((date, att) in attendanceByDate) {
            val eval = ConflictResolver.evaluate(att)
            val mark = eval.effectiveMark
            if (mark == AttendanceMark.PRESENT || mark == AttendanceMark.HALF) {
                if (allTimeFirst == null || date.isBefore(allTimeFirst)) allTimeFirst = date
                if (allTimeLast == null || date.isAfter(allTimeLast)) allTimeLast = date
            }
            if (!inRange(date)) continue
            if (eval.hasConflict) conflictDays++
            if (mark == AttendanceMark.ABSENT) continue

            val rate = wageResolver.dayWagePaise(worker, date) ?: 0L
            val earned = if (mark == AttendanceMark.PRESENT) rate else rate / 2L
            if (mark == AttendanceMark.PRESENT) fullDays++ else halfDays++
            rawWagesPaise += earned
            if (!isDateSettled(date)) {
                unsettledWagesRawPaise += earned
            }
            if (periodFirst == null || date.isBefore(periodFirst)) periodFirst = date
            if (periodLast == null || date.isAfter(periodLast)) periodLast = date
            workedWeekStarts += WeekPeriodCalculator.defaultPeriodContaining(date, settleDay).start
            attendanceItems += WorkerAttendanceLogItem(
                date = date,
                mark = mark,
                dailyWageAppliedPaise = rate,
                dayEarnedPaise = earned,
                hasConflict = eval.hasConflict,
            )
        }

        val periodMoney = workerMoneyEntries
            .filter { !it.deleted && inRange(it.date) }
            .sortedWith(compareByDescending<MoneyEntry> { it.date }.thenByDescending { it.addedAtEpochMs })

        var totalExtra = 0L
        var totalCut = 0L
        var totalAdvance = 0L
        var unsettledMoneyNet = 0L

        for (entry in periodMoney) {
            val settled = isDateSettled(entry.date)
            when (entry.type) {
                MoneyType.EXTRA -> {
                    totalExtra += entry.amountPaise
                    if (!settled) unsettledMoneyNet += entry.amountPaise
                }
                MoneyType.CUT -> {
                    totalCut += entry.amountPaise
                    if (!settled) unsettledMoneyNet -= entry.amountPaise
                }
                MoneyType.ADVANCE -> {
                    totalAdvance += entry.amountPaise
                    if (!settled) unsettledMoneyNet -= entry.amountPaise
                }
            }
        }

        val periodSettlements = workerSettlements
            .filter(::settlementInRange)
            .sortedByDescending { it.weekEnd }

        val totalSettledPaid = periodSettlements
            .filter { it.status == SettlementStatus.PAID }
            .sumOf { it.paidAmountPaise }

        // If the worker has unsettled days/entries and an active carried-out advance from their latest
        // PAID settlement prior to the unsettled period, deduct it once so pending matches Weekly Pay.
        val hasUnsettledActivity = unsettledWagesRawPaise > 0L || unsettledMoneyNet != 0L
        val carriedInDeduction = if (hasUnsettledActivity) {
            val latestPriorPaid = allActivePaidSettlements
                .filter { it.weekEnd.isBefore(currentWeek.start) }
                .maxByOrNull { it.weekEnd }
            // Only apply carried-out if there is no later PAID settlement that already absorbed it.
            val absorbedByLaterPaid = latestPriorPaid != null && allActivePaidSettlements.any {
                it.weekStart.isAfter(latestPriorPaid.weekEnd)
            }
            if (latestPriorPaid != null && !absorbedByLaterPaid) latestPriorPaid.carriedOutPaise else 0L
        } else {
            0L
        }

        val unsettledRawNet = unsettledWagesRawPaise + unsettledMoneyNet - carriedInDeduction
        val pendingUnpaid = if (unsettledRawNet <= 0L) 0L else PayCalculator.roundHalfUpToRupee(unsettledRawNet)

        val attendanceByMonth = attendanceItems
            .sortedByDescending { it.date }
            .groupBy { YearMonth.from(it.date) }
            .entries
            .sortedByDescending { it.key }
            .map { (month, items) ->
                WorkerAttendanceMonthGroup(
                    month = month,
                    items = items,
                    fullDays = items.count { it.mark == AttendanceMark.PRESENT },
                    halfDays = items.count { it.mark == AttendanceMark.HALF },
                )
            }

        val workerWageTimeline = wageResolver.historyForWorker(worker.id)

        return WorkerCompleteSummary(
            worker = worker,
            groupName = group?.name,
            groupColor = group?.color,
            currentDailyWagePaise = wageResolver.dayWagePaise(worker, today) ?: worker.dailyWagePaise,
            period = period,
            fullDaysCount = fullDays,
            halfDaysCount = halfDays,
            totalEquivalentHalfUnits = fullDays * 2 + halfDays,
            conflictDaysCount = conflictDays,
            firstWorkedDate = periodFirst,
            lastWorkedDate = periodLast,
            allTimeFirstWorkedDate = allTimeFirst,
            allTimeLastWorkedDate = allTimeLast,
            weeksWorkedCount = workedWeekStarts.size,
            totalWagesEarnedPaise = PayCalculator.roundHalfUpToRupee(rawWagesPaise),
            totalExtraPaise = totalExtra,
            totalCutPaise = totalCut,
            totalAdvancePaise = totalAdvance,
            totalSettledPaidPaise = totalSettledPaid,
            pendingUnpaidPaise = pendingUnpaid,
            attendanceByMonth = attendanceByMonth,
            settlementsLog = periodSettlements,
            moneyLog = periodMoney,
            wageHistory = workerWageTimeline,
        )
    }

    private fun buildGroupSummary(
        groupId: String?,
        groupName: String?,
        groupColor: GroupColor?,
        workers: List<WorkerCompleteSummary>,
    ): GroupSummary = GroupSummary(
        groupId = groupId,
        groupName = groupName,
        groupColor = groupColor,
        workerCount = workers.count { !it.worker.deleted },
        fullDays = workers.sumOf { it.fullDaysCount },
        halfDays = workers.sumOf { it.halfDaysCount },
        totalEquivalentHalfUnits = workers.sumOf { it.totalEquivalentHalfUnits },
        totalWagesEarnedPaise = workers.sumOf { it.totalWagesEarnedPaise },
        totalSettledPaidPaise = workers.sumOf { it.totalSettledPaidPaise },
        totalPendingUnpaidPaise = workers.sumOf { it.pendingUnpaidPaise },
    )

    companion object {
        fun dateRange(
            period: SummaryPeriod,
            today: LocalDate,
            currentWeek: WeekPeriod,
        ): Pair<LocalDate?, LocalDate?> = when (period) {
            SummaryPeriod.THIS_WEEK -> currentWeek.start to currentWeek.end
            SummaryPeriod.THIS_MONTH -> today.withDayOfMonth(1) to today
            SummaryPeriod.ALL_TIME -> null to null
        }
    }
}
