package com.naaledu.app.core.pdf

import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.engine.WageResolver
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import java.time.DayOfWeek
import java.time.LocalDate

enum class PdfDayMark {
    PRESENT,
    HALF,
    ABSENT,
    CONFLICT,
    FUTURE,
}

enum class PdfWorkerPayStatus {
    PAID,
    PENDING,
    CONFLICT,
    NONE,
}

data class PdfWorkerRow(
    val serialNumber: Int,
    val workerId: String,
    val workerName: String,
    val isInactiveOrRemoved: Boolean,
    val dayMarks: List<PdfDayMark>,
    val halfDayUnits: Int,
    val dailyRateDisplay: String,
    val hasMidWeekWageChange: Boolean,
    val wagesPaise: Long,
    val extrasPaise: Long,
    val cutsPaise: Long,
    val advancesPaise: Long,
    val carriedInPaise: Long,
    val adjustmentPaise: Long,
    val netPayPaise: Long,
    val carriedOutPaise: Long,
    val status: PdfWorkerPayStatus,
    val paidByName: String?,
    val paidAtEpochMs: Long?,
)

data class PdfGroupSection(
    val groupId: String?,
    val groupName: String?,
    val groupColor: GroupColor?,
    val rows: List<PdfWorkerRow>,
    val totalHalfDayUnits: Int,
    val totalWagesPaise: Long,
    val totalExtrasPaise: Long,
    val totalCutsPaise: Long,
    val totalAdvancesPaise: Long,
    val totalNetPayPaise: Long,
)

data class PdfMoneyLogItem(
    val date: LocalDate,
    val workerName: String,
    val type: MoneyType,
    val amountPaise: Long,
    val reason: MoneyReason?,
    val note: String?,
)

data class PdfConflictSummary(
    val workerName: String,
    val date: LocalDate,
)

data class WeeklyLedgerPdfData(
    val farmName: String,
    val week: WeekPeriod,
    val gridDays: List<LocalDate>,
    val settleDay: DayOfWeek,
    val today: LocalDate,
    val generatedAtEpochMs: Long,
    val hasGroups: Boolean,
    val sections: List<PdfGroupSection>,
    val totalWorkers: Int,
    val totalHalfDayUnits: Int,
    val totalWagesPaise: Long,
    val totalExtrasPaise: Long,
    val totalCutsPaise: Long,
    val totalAdvancesPaise: Long,
    val totalNetPayPaise: Long,
    val totalPaidPaise: Long,
    val totalPendingPaise: Long,
    val paidWorkerCount: Int,
    val payableWorkerCount: Int,
    val dailyTotalHalfUnits: List<Int>,
    val moneyLog: List<PdfMoneyLogItem>,
    val paidAuditEntries: List<Pair<String, String>>,
    val conflicts: List<PdfConflictSummary>,
    val hasAnyMidWeekWageChange: Boolean,
)

/**
 * Assembles [WeeklyLedgerPdfData] strictly from existing domain calculators
 * ([PayCalculator], [WageResolver], [ConflictResolver]) — zero duplicate math formulas.
 */
object WeeklyLedgerPdfDataBuilder {

    fun build(
        farmName: String,
        week: WeekPeriod,
        settleDay: DayOfWeek,
        today: LocalDate,
        workers: List<Worker>,
        groups: List<Group>,
        attendance: List<Attendance>,
        moneyEntries: List<MoneyEntry>,
        settlements: List<Settlement>,
        wageHistory: List<WorkerWageHistory>,
        memberNameOf: (String) -> String,
        generatedAtEpochMs: Long = System.currentTimeMillis(),
    ): WeeklyLedgerPdfData {
        val wageResolver = WageResolver(wageHistory)
        val payCalculator = PayCalculator(wageResolver)
        val activeGroups = groups.filter { it.active }
        val groupById = activeGroups.associateBy { it.id }

        // Always 7 columns starting at week.start (shortened "Settle today" weeks pad remaining days as FUTURE).
        val gridDays = (0L..6L).map { week.start.plusDays(it) }

        val weekAttByWorker = attendance.filter { it.date in week }.groupBy { it.workerId }
        val weekMoneyEntries = moneyEntries.filter { !it.deleted && it.date in week }
        val weekMoneyByWorker = weekMoneyEntries.groupBy { it.workerId }
        val currentSettlementsByWorker = settlements
            .filter { it.weekStart == week.start && it.weekEnd == week.end }
            .associateBy { it.workerId }
        val priorCarriedByWorker = settlements
            .filter { it.status == SettlementStatus.PAID && it.weekEnd.isBefore(week.start) }
            .groupBy { it.workerId }
            .mapValues { (_, list) -> list.maxByOrNull { it.weekEnd }?.carriedOutPaise ?: 0L }

        val workerById = workers.associateBy { it.id }

        // Prepare candidate rows: ALL active workers + any inactive/deleted worker with week activity.
        data class PreparedRow(
            val worker: Worker,
            val dayMarks: List<PdfDayMark>,
            val halfDayUnits: Int,
            val dailyRateDisplay: String,
            val hasMidWeekWageChange: Boolean,
            val wagesPaise: Long,
            val extrasPaise: Long,
            val cutsPaise: Long,
            val advancesPaise: Long,
            val carriedInPaise: Long,
            val adjustmentPaise: Long,
            val netPayPaise: Long,
            val carriedOutPaise: Long,
            val status: PdfWorkerPayStatus,
            val paidByName: String?,
            val paidAtEpochMs: Long?,
            val openConflictDates: List<LocalDate>,
        )

        val prepared = mutableListOf<PreparedRow>()
        val dailyTotals = IntArray(7)

        for (worker in workers) {
            val workerAtt = weekAttByWorker[worker.id].orEmpty()
            val evalByDate = workerAtt.associate { it.date to ConflictResolver.evaluate(it) }
            val dayMarksMap = evalByDate.mapValues { it.value.effectiveMark }
            val settlement = currentSettlementsByWorker[worker.id]
            val carriedIn = priorCarriedByWorker[worker.id] ?: 0L
            val adjustment = if (settlement?.status == SettlementStatus.PAID) {
                settlement.adjustmentPaise
            } else {
                0L
            }

            val input = PayInput(
                worker = worker,
                week = week,
                dayMarks = dayMarksMap,
                moneyEntries = weekMoneyByWorker[worker.id].orEmpty(),
                carriedInPaise = carriedIn,
                adjustmentPaise = adjustment,
            )

            val isActive = worker.status == WorkerStatus.ACTIVE && !worker.deleted
            val hasActivity = PayCalculator.isListedInWeeklyPay(input) || settlement?.status == SettlementStatus.PAID
            if (!isActive && !hasActivity) continue

            val breakdown = payCalculator.calculate(input)
            val openConflictDates = evalByDate.entries
                .filter { it.value.hasConflict }
                .map { it.key }
                .sorted()

            val rowDayMarks = gridDays.mapIndexed { idx, day ->
                val eval = evalByDate[day]
                when {
                    day.isAfter(week.end) || day.isAfter(today) -> PdfDayMark.FUTURE
                    eval?.hasConflict == true -> {
                        // Still contribute effective mark to daily totals like WeekRegister
                        if (eval.effectiveMark == AttendanceMark.PRESENT) dailyTotals[idx] += 2
                        else if (eval.effectiveMark == AttendanceMark.HALF) dailyTotals[idx] += 1
                        PdfDayMark.CONFLICT
                    }
                    eval?.effectiveMark == AttendanceMark.PRESENT -> {
                        dailyTotals[idx] += 2
                        PdfDayMark.PRESENT
                    }
                    eval?.effectiveMark == AttendanceMark.HALF -> {
                        dailyTotals[idx] += 1
                        PdfDayMark.HALF
                    }
                    else -> PdfDayMark.ABSENT
                }
            }

            val isPaid = settlement?.status == SettlementStatus.PAID
            val netPayPaise = if (isPaid) settlement.paidAmountPaise else breakdown.toPayPaise
            val carriedOutPaise = if (isPaid) settlement.carriedOutPaise else breakdown.carriedOutPaise

            val status = when {
                isPaid -> PdfWorkerPayStatus.PAID
                openConflictDates.isNotEmpty() -> PdfWorkerPayStatus.CONFLICT
                hasActivity -> PdfWorkerPayStatus.PENDING
                else -> PdfWorkerPayStatus.NONE
            }

            val distinctWages = breakdown.wageLines.map { it.dayWagePaise }
            val hasMidWeekChange = distinctWages.size >= 2
            val dailyRateDisplay = when {
                hasMidWeekChange -> {
                    val first = distinctWages.first()
                    val last = distinctWages.last()
                    val lastCompact = if (last % 100L == 0L) {
                        RupeeFormatter.groupIndian(last / 100L)
                    } else {
                        RupeeFormatter.format(last).removePrefix(RupeeFormatter.SYMBOL)
                    }
                    "${RupeeFormatter.format(first)}→$lastCompact*"
                }
                distinctWages.size == 1 -> RupeeFormatter.format(distinctWages.first())
                else -> {
                    val fallbackRate = wageResolver.dayWagePaise(worker, week.end) ?: worker.dailyWagePaise
                    if (fallbackRate > 0L) RupeeFormatter.format(fallbackRate) else "—"
                }
            }

            prepared += PreparedRow(
                worker = worker,
                dayMarks = rowDayMarks,
                halfDayUnits = breakdown.halfDayUnits,
                dailyRateDisplay = dailyRateDisplay,
                hasMidWeekWageChange = hasMidWeekChange,
                wagesPaise = breakdown.wagesPaise,
                extrasPaise = breakdown.extrasPaise,
                cutsPaise = breakdown.cutsPaise,
                advancesPaise = breakdown.advancesPaise,
                carriedInPaise = breakdown.carriedInPaise,
                adjustmentPaise = breakdown.adjustmentPaise,
                netPayPaise = netPayPaise,
                carriedOutPaise = carriedOutPaise,
                status = status,
                paidByName = settlement?.takeIf { isPaid }?.paidByUid?.let(memberNameOf),
                paidAtEpochMs = settlement?.takeIf { isPaid }?.paidAtEpochMs,
                openConflictDates = openConflictDates,
            )
        }

        // Order identically to the app: named groups alphabetically, then Ungrouped.
        val groupedEntries = prepared
            .groupBy { row -> row.worker.groupId?.takeIf { it in groupById } }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String?, List<PreparedRow>>> { it.key == null }
                    .thenBy { it.key?.let { id -> groupById[id]?.name?.lowercase() }.orEmpty() },
            )

        var serial = 1
        val sections = mutableListOf<PdfGroupSection>()
        val paidAuditEntries = mutableListOf<Pair<String, String>>()
        val conflicts = mutableListOf<PdfConflictSummary>()
        var hasAnyMidWeekChange = false

        var totalWorkers = 0
        var totalHalfDayUnits = 0
        var totalWagesPaise = 0L
        var totalExtrasPaise = 0L
        var totalCutsPaise = 0L
        var totalAdvancesPaise = 0L
        var totalNetPayPaise = 0L
        var totalPaidPaise = 0L
        var totalPendingPaise = 0L
        var paidWorkerCount = 0
        var payableWorkerCount = 0

        for ((groupId, groupRows) in groupedEntries) {
            val group = groupId?.let { groupById[it] }
            val sortedRows = groupRows
                .sortedBy { it.worker.name.lowercase() }
                .map { item ->
                    if (item.hasMidWeekWageChange) hasAnyMidWeekChange = true
                    if (item.status == PdfWorkerPayStatus.PAID) {
                        paidWorkerCount++
                        payableWorkerCount++
                        totalPaidPaise += item.netPayPaise
                        paidAuditEntries += item.worker.name to (item.paidByName ?: "—")
                    } else if (item.status == PdfWorkerPayStatus.PENDING || item.status == PdfWorkerPayStatus.CONFLICT) {
                        payableWorkerCount++
                        totalPendingPaise += item.netPayPaise
                    }
                    item.openConflictDates.forEach { d ->
                        conflicts += PdfConflictSummary(workerName = item.worker.name, date = d)
                    }

                    PdfWorkerRow(
                        serialNumber = serial++,
                        workerId = item.worker.id,
                        workerName = item.worker.name,
                        isInactiveOrRemoved = item.worker.deleted || item.worker.status != WorkerStatus.ACTIVE,
                        dayMarks = item.dayMarks,
                        halfDayUnits = item.halfDayUnits,
                        dailyRateDisplay = item.dailyRateDisplay,
                        hasMidWeekWageChange = item.hasMidWeekWageChange,
                        wagesPaise = item.wagesPaise,
                        extrasPaise = item.extrasPaise,
                        cutsPaise = item.cutsPaise,
                        advancesPaise = item.advancesPaise,
                        carriedInPaise = item.carriedInPaise,
                        adjustmentPaise = item.adjustmentPaise,
                        netPayPaise = item.netPayPaise,
                        carriedOutPaise = item.carriedOutPaise,
                        status = item.status,
                        paidByName = item.paidByName,
                        paidAtEpochMs = item.paidAtEpochMs,
                    )
                }

            val secHalfUnits = sortedRows.sumOf { it.halfDayUnits }
            val secWages = sortedRows.sumOf { it.wagesPaise }
            val secExtras = sortedRows.sumOf { it.extrasPaise }
            val secCuts = sortedRows.sumOf { it.cutsPaise }
            val secAdv = sortedRows.sumOf { it.advancesPaise }
            val secNet = sortedRows.sumOf { it.netPayPaise }

            totalWorkers += sortedRows.size
            totalHalfDayUnits += secHalfUnits
            totalWagesPaise += secWages
            totalExtrasPaise += secExtras
            totalCutsPaise += secCuts
            totalAdvancesPaise += secAdv
            totalNetPayPaise += secNet

            sections += PdfGroupSection(
                groupId = groupId,
                groupName = group?.name,
                groupColor = group?.color,
                rows = sortedRows,
                totalHalfDayUnits = secHalfUnits,
                totalWagesPaise = secWages,
                totalExtrasPaise = secExtras,
                totalCutsPaise = secCuts,
                totalAdvancesPaise = secAdv,
                totalNetPayPaise = secNet,
            )
        }

        val moneyLog = weekMoneyEntries
            .sortedWith(
                compareBy<MoneyEntry> { it.date }
                    .thenBy { workerById[it.workerId]?.name?.lowercase().orEmpty() }
                    .thenBy { it.addedAtEpochMs },
            )
            .map { entry ->
                PdfMoneyLogItem(
                    date = entry.date,
                    workerName = workerById[entry.workerId]?.name ?: entry.workerId,
                    type = entry.type,
                    amountPaise = entry.amountPaise,
                    reason = entry.reason,
                    note = entry.note?.trim()?.takeIf { it.isNotEmpty() },
                )
            }

        return WeeklyLedgerPdfData(
            farmName = farmName,
            week = week,
            gridDays = gridDays,
            settleDay = settleDay,
            today = today,
            generatedAtEpochMs = generatedAtEpochMs,
            hasGroups = activeGroups.isNotEmpty(),
            sections = sections,
            totalWorkers = totalWorkers,
            totalHalfDayUnits = totalHalfDayUnits,
            totalWagesPaise = totalWagesPaise,
            totalExtrasPaise = totalExtrasPaise,
            totalCutsPaise = totalCutsPaise,
            totalAdvancesPaise = totalAdvancesPaise,
            totalNetPayPaise = totalNetPayPaise,
            totalPaidPaise = totalPaidPaise,
            totalPendingPaise = totalPendingPaise,
            paidWorkerCount = paidWorkerCount,
            payableWorkerCount = payableWorkerCount,
            dailyTotalHalfUnits = dailyTotals.toList(),
            moneyLog = moneyLog,
            paidAuditEntries = paidAuditEntries,
            conflicts = conflicts.sortedWith(compareBy<PdfConflictSummary> { it.date }.thenBy { it.workerName.lowercase() }),
            hasAnyMidWeekWageChange = hasAnyMidWeekChange,
        )
    }
}
