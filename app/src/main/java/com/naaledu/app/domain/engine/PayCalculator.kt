package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.PAYMENT_MODE_CASH
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import java.time.LocalDate

/** One breakdown line: "5 full × ₹600 + 1 half × ₹300". Mid-week wage/group changes give several lines. */
data class WageLine(
    val dayWagePaise: Long,
    val fullDays: Int,
    val halfDays: Int,
) {
    /** Half of an odd rupee amount is kept exactly (₹451 / 2 = 22550 paise). */
    val halfDayWagePaise: Long get() = dayWagePaise / 2
    val totalPaise: Long get() = (2L * fullDays + halfDays) * dayWagePaise / 2
}

data class PayInput(
    val worker: Worker,
    val week: WeekPeriod,
    /** Effective mark per date (after ConflictResolver). Missing date = absent. */
    val dayMarks: Map<LocalDate, AttendanceMark>,
    val moneyEntries: List<MoneyEntry>,
    /** Advance still owed from last week (previous settlement's carriedOut). */
    val carriedInPaise: Long = 0L,
    /** Rounding / write-off adjustment; positive adds to pay. */
    val adjustmentPaise: Long = 0L,
)

data class PayBreakdown(
    val workerId: String,
    val week: WeekPeriod,
    val wageLines: List<WageLine>,
    val wagesPaise: Long,
    val extrasPaise: Long,
    val cutsPaise: Long,
    val advancesPaise: Long,
    val carriedInPaise: Long,
    val adjustmentPaise: Long,
    /** Exact net in paise before rounding (may be negative or carry half-rupees). */
    val netPaise: Long,
    /** Final amount to hand over: net rounded half-up to the rupee, never below zero. */
    val toPayPaise: Long,
    /** Advance still to recover next week when net < 0. */
    val carriedOutPaise: Long,
    val fullDays: Int,
    val halfDays: Int,
    /** Worked dates with no wage defined yet (excluded from wages; UI should warn). */
    val missingWageDates: List<LocalDate>,
) {
    /** Days in half-day units: 5½ days = 11. Feed to DayCountFormatter. */
    val halfDayUnits: Int get() = 2 * fullDays + halfDays

    /** Net with the adjustment removed — the base the "Change final amount" dialog works from. */
    val netBeforeAdjustmentPaise: Long get() = netPaise - adjustmentPaise
}

/** Preview shown before re-paying after an Owner un-marks Paid. */
data class SettlementDiff(
    val previousPaidPaise: Long,
    val newToPayPaise: Long,
    val previousCarriedOutPaise: Long,
    val newCarriedOutPaise: Long,
) {
    val differencePaise: Long get() = newToPayPaise - previousPaidPaise
    val hasChanged: Boolean get() = differencePaise != 0L || previousCarriedOutPaise != newCarriedOutPaise
}

/**
 * ToPay = SUM(dayWage) + Extras − Cuts − Advances − CarriedIn + Adjustment.
 * Exact Long paise throughout; only the final To pay is rounded half-up to the rupee.
 * If net < 0: toPay = 0 and carriedOut = −net.
 */
class PayCalculator(private val wageResolver: WageResolver) {

    fun calculate(input: PayInput): PayBreakdown {
        val lines = LinkedHashMap<Long, IntArray>() // dayWage -> [full, half], insertion = date order
        val missing = mutableListOf<LocalDate>()
        var full = 0
        var half = 0

        for (date in input.week.days) {
            val mark = input.dayMarks[date] ?: AttendanceMark.ABSENT
            if (mark == AttendanceMark.ABSENT) continue
            val wage = wageResolver.dayWagePaise(input.worker, date)
            if (wage == null) {
                missing += date
                continue
            }
            val counts = lines.getOrPut(wage) { IntArray(2) }
            if (mark == AttendanceMark.PRESENT) {
                counts[0]++
                full++
            } else {
                counts[1]++
                half++
            }
        }

        val wageLines = lines.map { (wage, c) -> WageLine(wage, c[0], c[1]) }
        val wages = wageLines.sumOf { it.totalPaise }

        val entries = activeEntries(input.moneyEntries, input.worker.id, input.week)
        val extras = entries.filter { it.type == MoneyType.EXTRA }.sumOf { it.amountPaise }
        val cuts = entries.filter { it.type == MoneyType.CUT }.sumOf { it.amountPaise }
        val advances = entries.filter { it.type == MoneyType.ADVANCE }.sumOf { it.amountPaise }

        val net = wages + extras - cuts - advances - input.carriedInPaise + input.adjustmentPaise
        val toPay = if (net < 0) 0L else roundHalfUpToRupee(net)
        val carriedOut = if (net < 0) -net else 0L

        return PayBreakdown(
            workerId = input.worker.id,
            week = input.week,
            wageLines = wageLines,
            wagesPaise = wages,
            extrasPaise = extras,
            cutsPaise = cuts,
            advancesPaise = advances,
            carriedInPaise = input.carriedInPaise,
            adjustmentPaise = input.adjustmentPaise,
            netPaise = net,
            toPayPaise = toPay,
            carriedOutPaise = carriedOut,
            fullDays = full,
            halfDays = half,
            missingWageDates = missing,
        )
    }

    companion object {
        /** Half-up to the nearest rupee: ((p + 50) / 100) * 100. Only for non-negative values. */
        fun roundHalfUpToRupee(paise: Long): Long {
            require(paise >= 0) { "Rounding is only applied to a non-negative To pay" }
            return ((paise + 50) / 100) * 100
        }

        /** Only workers with attendance, money entries or a carried balance appear in Weekly Pay. */
        fun isListedInWeeklyPay(input: PayInput): Boolean =
            input.dayMarks.any { (d, m) -> d in input.week && m != AttendanceMark.ABSENT } ||
                activeEntries(input.moneyEntries, input.worker.id, input.week).isNotEmpty() ||
                input.carriedInPaise != 0L

        /**
         * "Change final amount": the adjustment that makes To pay equal [desiredToPayPaise]
         * while every line still adds up.
         */
        fun adjustmentForFinalAmount(breakdown: PayBreakdown, desiredToPayPaise: Long): Long {
            require(desiredToPayPaise >= 0) { "Final amount cannot be negative" }
            return desiredToPayPaise - breakdown.netBeforeAdjustmentPaise
        }

        /** Owner-only "Write off" on the carried line: clears it, recorded as an adjustment. */
        fun adjustmentAfterWriteOff(breakdown: PayBreakdown, role: MemberRole): Long {
            RolePolicy.requireAllowed(role, OwnerOnlyAction.WRITE_OFF)
            return breakdown.adjustmentPaise + breakdown.carriedInPaise
        }

        /** Frozen settlement snapshot for "Mark as paid" (cash-only in v1). */
        fun toSettlement(
            breakdown: PayBreakdown,
            farmId: String,
            paidByUid: String,
            paidAtEpochMs: Long,
        ): Settlement = Settlement(
            farmId = farmId,
            workerId = breakdown.workerId,
            weekStart = breakdown.week.start,
            weekEnd = breakdown.week.end,
            wagesPaise = breakdown.wagesPaise,
            extrasPaise = breakdown.extrasPaise,
            cutsPaise = breakdown.cutsPaise,
            advancesPaise = breakdown.advancesPaise,
            carriedInPaise = breakdown.carriedInPaise,
            adjustmentPaise = breakdown.adjustmentPaise,
            paidAmountPaise = breakdown.toPayPaise,
            carriedOutPaise = breakdown.carriedOutPaise,
            status = SettlementStatus.PAID,
            paymentMode = PAYMENT_MODE_CASH,
            paidByUid = paidByUid,
            paidAtEpochMs = paidAtEpochMs,
        )

        /** Un-mark Paid preview: new total and the difference versus what was handed over. */
        fun diffAgainstSettlement(previous: Settlement, recalculated: PayBreakdown): SettlementDiff =
            SettlementDiff(
                previousPaidPaise = previous.paidAmountPaise,
                newToPayPaise = recalculated.toPayPaise,
                previousCarriedOutPaise = previous.carriedOutPaise,
                newCarriedOutPaise = recalculated.carriedOutPaise,
            )

        private fun activeEntries(entries: List<MoneyEntry>, workerId: String, week: WeekPeriod) =
            entries.filter { !it.deleted && it.workerId == workerId && it.date in week }
    }
}
