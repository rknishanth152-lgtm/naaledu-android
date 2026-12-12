package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MemberMark
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class SummaryCalculatorTest {

    // Fixtures.SAT = 2026-11-14; current week Sun 2026-11-08 .. Sat 2026-11-14
    private val today: LocalDate = Fixtures.SAT
    private val weekStart: LocalDate = Fixtures.SUN
    private val settleDay: DayOfWeek = DayOfWeek.SATURDAY

    private val groupPudur = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET)
    private val groupEast = Group("g-east", Fixtures.FARM, "East", GroupColor.TEAL)

    private fun att(
        workerId: String,
        date: LocalDate,
        mark: AttendanceMark,
        otherMark: AttendanceMark? = null,
    ): Attendance {
        val marks = buildMap {
            put(Fixtures.AMMA, MemberMark(mark, 1_000L))
            if (otherMark != null) {
                put(Fixtures.APPA, MemberMark(otherMark, 2_000L))
            }
        }
        return Attendance(
            farmId = Fixtures.FARM,
            workerId = workerId,
            date = date,
            marks = marks,
        )
    }

    @Test
    fun midWeekAndMidMonthWageChanges_andHalfDayRounding_calculateExactTotals() {
        // Odd rupee wage (₹451 -> half day = 22,550 paise) raised mid-week on Wed 2026-11-11 to ₹501 (half = 25,050 paise).
        val worker = Worker("w1", Fixtures.FARM, "Kannan", Gender.MAN, groupId = groupPudur.id, dailyWagePaise = 50_100L)
        val octDate = LocalDate.of(2026, 10, 20)
        val earlyNovDate = LocalDate.of(2026, 11, 3)
        val history = listOf(
            WorkerWageHistory("w1_2026-10-01_1000", Fixtures.FARM, "w1", 45_100L, LocalDate.of(2026, 10, 1)),
            WorkerWageHistory("w1_${Fixtures.WED}_2000", Fixtures.FARM, "w1", 50_100L, Fixtures.WED),
        )
        val calc = SummaryCalculator(history)

        // Prior month: 2026-10-20 PRESENT (₹451)
        // This month, prior week: 2026-11-03 HALF (22,550p)
        // This week: MON PRESENT (45,100p), TUE HALF (22,550p), THU PRESENT (50,100p)
        // Exact sum this week = 45,100 + 22,550 + 50,100 = 117,750p -> half-up rounded to 117,800p (₹1,178)
        // Exact sum this month = 22,550 + 117,750 = 140,300p (₹1,403 exact — two half-days combine cleanly!)
        // Exact sum all time = 45,100 + 140,300 = 185,400p (₹1,854)
        val attendance = listOf(
            att("w1", octDate, AttendanceMark.PRESENT),
            att("w1", earlyNovDate, AttendanceMark.HALF),
            att("w1", Fixtures.MON, AttendanceMark.PRESENT),
            att("w1", Fixtures.TUE, AttendanceMark.HALF),
            att("w1", Fixtures.THU, AttendanceMark.PRESENT),
        )

        val weekSummary = calc.calculateWorkerSummary(
            worker = worker,
            group = groupPudur,
            workerAttendance = attendance,
            workerMoneyEntries = emptyList(),
            workerSettlements = emptyList(),
            period = SummaryPeriod.THIS_WEEK,
            today = today,
            settleDay = settleDay,
        )
        assertEquals(2, weekSummary.fullDaysCount)
        assertEquals(1, weekSummary.halfDaysCount)
        assertEquals(5, weekSummary.totalEquivalentHalfUnits)
        assertEquals(117_800L, weekSummary.totalWagesEarnedPaise)
        assertEquals(117_800L, weekSummary.pendingUnpaidPaise)
        // All-time first/last dates remain intact even when viewing THIS_WEEK
        assertEquals(octDate, weekSummary.allTimeFirstWorkedDate)
        assertEquals(Fixtures.THU, weekSummary.allTimeLastWorkedDate)
        assertEquals(Fixtures.MON, weekSummary.firstWorkedDate)

        val monthSummary = calc.calculateWorkerSummary(
            worker = worker,
            group = groupPudur,
            workerAttendance = attendance,
            workerMoneyEntries = emptyList(),
            workerSettlements = emptyList(),
            period = SummaryPeriod.THIS_MONTH,
            today = today,
            settleDay = settleDay,
        )
        assertEquals(2, monthSummary.fullDaysCount)
        assertEquals(2, monthSummary.halfDaysCount)
        assertEquals(6, monthSummary.totalEquivalentHalfUnits)
        assertEquals(140_300L, monthSummary.totalWagesEarnedPaise)

        val allSummary = calc.calculateWorkerSummary(
            worker = worker,
            group = groupPudur,
            workerAttendance = attendance,
            workerMoneyEntries = emptyList(),
            workerSettlements = emptyList(),
            period = SummaryPeriod.ALL_TIME,
            today = today,
            settleDay = settleDay,
        )
        assertEquals(3, allSummary.fullDaysCount)
        assertEquals(2, allSummary.halfDaysCount)
        assertEquals(8, allSummary.totalEquivalentHalfUnits)
        assertEquals(185_400L, allSummary.totalWagesEarnedPaise)
        assertEquals(listOf(YearMonth.of(2026, 11), YearMonth.of(2026, 10)), allSummary.attendanceByMonth.map { it.month })
        assertEquals(2, allSummary.wageHistory.size)
        assertEquals(Fixtures.WED, allSummary.wageHistory.first().validFrom)
    }

    @Test
    fun voidedSettlementsExcludedFromPaid_andCarriedOutAdvanceDeductedFromPending() {
        val worker = Worker("w1", Fixtures.FARM, "Murugan", Gender.MAN, groupId = groupPudur.id, dailyWagePaise = 50_000L)
        val calc = SummaryCalculator(emptyList())

        val prevStart = weekStart.minusDays(7) // 2026-05-31
        val prevEnd = weekStart.minusDays(1) // 2026-06-06

        val attendance = listOf(
            // Prior week (settled with ₹100 carried-out advance)
            att("w1", prevStart.plusDays(1), AttendanceMark.PRESENT), // 50_000
            // Current week (unsettled — voided settlement should NOT mark it settled!)
            att("w1", weekStart.plusDays(1), AttendanceMark.PRESENT), // 50_000
            att("w1", weekStart.plusDays(2), AttendanceMark.PRESENT), // 50_000
        )
        val money = listOf(
            MoneyEntry("m1", Fixtures.FARM, "w1", prevStart.plusDays(1), MoneyType.ADVANCE, 60_000L, MoneyReason.FAMILY_NEED, null, Fixtures.AMMA, 1_000L),
            MoneyEntry("m2", Fixtures.FARM, "w1", weekStart.plusDays(2), MoneyType.EXTRA, 10_000L, MoneyReason.BONUS, null, Fixtures.AMMA, 2_000L),
            MoneyEntry("m3", Fixtures.FARM, "w1", weekStart.plusDays(3), MoneyType.CUT, 5_000L, MoneyReason.CAME_LATE, null, Fixtures.AMMA, 3_000L),
            MoneyEntry("m-del", Fixtures.FARM, "w1", weekStart.plusDays(3), MoneyType.ADVANCE, 99_000L, null, null, Fixtures.AMMA, 4_000L, deleted = true),
        )
        val settlements = listOf(
            Settlement(
                farmId = Fixtures.FARM,
                workerId = "w1",
                weekStart = prevStart,
                weekEnd = prevEnd,
                wagesPaise = 50_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 60_000L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 0L,
                carriedOutPaise = 10_000L, // ₹100 carried into current week
                status = SettlementStatus.PAID,
            ),
            Settlement(
                farmId = Fixtures.FARM,
                workerId = "w1",
                weekStart = weekStart,
                weekEnd = today,
                wagesPaise = 100_000L,
                extrasPaise = 10_000L,
                cutsPaise = 5_000L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 95_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.VOIDED,
            ),
        )

        val summary = calc.calculateWorkerSummary(
            worker = worker,
            group = groupPudur,
            workerAttendance = attendance,
            workerMoneyEntries = money,
            workerSettlements = settlements,
            period = SummaryPeriod.ALL_TIME,
            today = today,
            settleDay = settleDay,
        )

        // Voided settlement is excluded from paid total (so paid = 0)
        assertEquals(0L, summary.totalSettledPaidPaise)
        // Soft-deleted ₹990 entry ignored
        assertEquals(10_000L, summary.totalExtraPaise)
        assertEquals(5_000L, summary.totalCutPaise)
        assertEquals(60_000L, summary.totalAdvancePaise)
        // Unsettled this week = 100,000 + 10,000 - 5,000 - 10,000 (carried-out) = 95,000p (₹950)
        assertEquals(95_000L, summary.pendingUnpaidPaise)
    }

    @Test
    fun farmSummary_countsConflicts_ungroupedWorkers_groupSubtotals_andHandlesEmptyFarm() {
        val w1 = Worker("w1", Fixtures.FARM, "Velu", Gender.MAN, groupId = groupPudur.id, dailyWagePaise = 50_000L)
        val w2 = Worker("w2", Fixtures.FARM, "Muthu", Gender.MAN, groupId = null, dailyWagePaise = 40_000L)
        val w3 = Worker("w3", Fixtures.FARM, "Raman", Gender.MAN, groupId = groupEast.id, dailyWagePaise = 45_000L, status = WorkerStatus.NOT_COMING)
        val calc = SummaryCalculator(emptyList())

        val attendance = listOf(
            // Conflict day for w1: Amma PRESENT vs Appa HALF
            att("w1", today, AttendanceMark.PRESENT, otherMark = AttendanceMark.HALF),
            // Ungrouped w2 worked full day
            att("w2", today, AttendanceMark.PRESENT),
        )

        val farmSummary = calc.calculateFarmSummary(
            workers = listOf(w1, w2, w3),
            groups = listOf(groupPudur, groupEast),
            attendance = attendance,
            moneyEntries = emptyList(),
            settlements = emptyList(),
            period = SummaryPeriod.THIS_WEEK,
            today = today,
            settleDay = settleDay,
        )

        assertEquals(2, farmSummary.activeWorkerCount)
        assertEquals(1, farmSummary.inactiveWorkerCount)
        assertEquals(2, farmSummary.groupCount)
        assertEquals(1, farmSummary.totalConflictDays)
        assertEquals(3, farmSummary.groupSummaries.size) // East, Pudur, Ungrouped
        assertEquals(listOf(groupEast.id, groupPudur.id, null), farmSummary.groupSummaries.map { it.groupId })
        val ungroupedSummary = farmSummary.groupSummaries.last()
        assertNull(ungroupedSummary.groupName)
        assertEquals(1, ungroupedSummary.workerCount)
        assertEquals(40_000L, ungroupedSummary.totalWagesEarnedPaise)

        // Empty farm returns clean zeros
        val emptySummary = calc.calculateFarmSummary(
            workers = emptyList(),
            groups = emptyList(),
            attendance = emptyList(),
            moneyEntries = emptyList(),
            settlements = emptyList(),
            period = SummaryPeriod.ALL_TIME,
            today = today,
            settleDay = settleDay,
        )
        assertEquals(0, emptySummary.activeWorkerCount)
        assertEquals(0, emptySummary.totalEquivalentHalfUnits)
        assertEquals(0L, emptySummary.totalSettledPaidPaise)
        assertEquals(0L, emptySummary.totalPendingUnpaidPaise)
        assertTrue(emptySummary.groupSummaries.isEmpty())
        assertTrue(emptySummary.workerSummaries.isEmpty())
    }
}
