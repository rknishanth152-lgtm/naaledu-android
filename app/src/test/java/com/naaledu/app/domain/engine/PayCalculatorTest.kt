package com.naaledu.app.domain.engine

import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.engine.Fixtures.FRI
import com.naaledu.app.domain.engine.Fixtures.JAN_1
import com.naaledu.app.domain.engine.Fixtures.KOVIL
import com.naaledu.app.domain.engine.Fixtures.MON
import com.naaledu.app.domain.engine.Fixtures.NEXT_WEEK
import com.naaledu.app.domain.engine.Fixtures.SAT
import com.naaledu.app.domain.engine.Fixtures.SUN
import com.naaledu.app.domain.engine.Fixtures.startingWages
import com.naaledu.app.domain.engine.Fixtures.THU
import com.naaledu.app.domain.engine.Fixtures.TUE
import com.naaledu.app.domain.engine.Fixtures.WED
import com.naaledu.app.domain.engine.Fixtures.WEEK
import com.naaledu.app.domain.engine.Fixtures.calculator
import com.naaledu.app.domain.engine.Fixtures.marks
import com.naaledu.app.domain.engine.Fixtures.money
import com.naaledu.app.domain.engine.Fixtures.murugan
import com.naaledu.app.domain.engine.Fixtures.muruganInput
import com.naaledu.app.domain.engine.Fixtures.wageRow
import com.naaledu.app.domain.engine.Fixtures.worker
import com.naaledu.app.domain.model.AttendanceMark.HALF
import com.naaledu.app.domain.model.AttendanceMark.PRESENT
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PayCalculatorTest {

    // ---------------------------------------------------------------- TC-00
    @Test
    fun `TC-00 Murugan worked example pays 2450 rupees`() {
        val b = calculator().calculate(muruganInput())

        assertEquals(listOf(WageLine(dayWagePaise = 60_000, fullDays = 5, halfDays = 1)), b.wageLines)
        assertEquals(330_000L, b.wagesPaise)
        assertEquals(25_000L, b.extrasPaise)
        assertEquals(10_000L, b.cutsPaise)
        assertEquals(100_000L, b.advancesPaise)
        assertEquals(0L, b.carriedInPaise)
        assertEquals(245_000L, b.netPaise)
        assertEquals(245_000L, b.toPayPaise)
        assertEquals(0L, b.carriedOutPaise)
        assertEquals("₹2,450", RupeeFormatter.format(b.toPayPaise))
        assertEquals("5½", DayCountFormatter.fraction(b.halfDayUnits))
    }

    @Test
    fun `TC-00 soft-deleted and other-week entries are ignored`() {
        val base = muruganInput()
        val noisy = base.copy(
            moneyEntries = base.moneyEntries + listOf(
                money("murugan", WED, MoneyType.EXTRA, 999, deleted = true),
                money("murugan", NEXT_WEEK.start, MoneyType.ADVANCE, 500),
                money("lakshmi", WED, MoneyType.CUT, 50),
            ),
        )
        assertEquals(245_000L, calculator().calculate(noisy).toPayPaise)
    }

    // ---------------------------------------------------------------- TC-01
    @Test
    fun `TC-01 mid-week worker wage change splits into two wage lines`() {
        val calc = calculator(history = startingWages + wageRow("murugan", 650, WED))
        val b = calc.calculate(
            PayInput(
                worker = murugan.copy(dailyWagePaise = 65_000),
                week = WEEK,
                dayMarks = marks(SUN to PRESENT, MON to PRESENT, TUE to PRESENT, WED to PRESENT, THU to PRESENT),
                moneyEntries = emptyList(),
            ),
        )
        assertEquals(listOf(WageLine(60_000, 3, 0), WageLine(65_000, 2, 0)), b.wageLines)
        assertEquals(310_000L, b.wagesPaise)
        assertEquals(310_000L, b.toPayPaise)
    }

    @Test
    fun `TC-01 editing a wage from next week never changes this week`() {
        val raisedNextWeek = startingWages + wageRow("murugan", 700, NEXT_WEEK.start)
        val b = calculator(history = raisedNextWeek).calculate(
            PayInput(
                worker = murugan.copy(dailyWagePaise = 70_000), // current wage is already the new one
                week = WEEK,
                dayMarks = marks(MON to PRESENT, TUE to PRESENT, WED to HALF),
                moneyEntries = emptyList(),
            ),
        )
        assertEquals(listOf(WageLine(60_000, 2, 1)), b.wageLines)
        assertEquals(150_000L, b.wagesPaise)
    }

    @Test
    fun `TC-01 changing group does not change the worker's own wage`() {
        val b = calculator().calculate(
            PayInput(
                worker = murugan.copy(groupId = KOVIL),
                week = WEEK,
                dayMarks = marks(MON to PRESENT, TUE to PRESENT, WED to HALF, THU to PRESENT, FRI to PRESENT),
                moneyEntries = emptyList(),
            ),
        )
        assertEquals(listOf(WageLine(60_000, 4, 1)), b.wageLines)
        assertEquals(270_000L, b.wagesPaise)
    }

    @Test
    fun `TC-01 ungrouped worker (groupId null) calculates pay identically`() {
        val ungrouped = murugan.copy(groupId = null)
        val groupedResult = calculator().calculate(muruganInput())
        val ungroupedResult = calculator().calculate(muruganInput().copy(worker = ungrouped))
        assertEquals(groupedResult.wageLines, ungroupedResult.wageLines)
        assertEquals(groupedResult.wagesPaise, ungroupedResult.wagesPaise)
        assertEquals(groupedResult.toPayPaise, ungroupedResult.toPayPaise)
        assertEquals(groupedResult.carriedOutPaise, ungroupedResult.carriedOutPaise)
    }

    @Test
    fun `TC-01 wage valid_from in the future is not applied early and missing wage is reported`() {
        // A worker doc with no wage yet (0) whose first wage row starts on Wednesday.
        val newcomer = worker("selvi", groupId = "grp-new", dailyWagePaise = 0L)
        val b = calculator(history = listOf(wageRow("selvi", 500, WED))).calculate(
            PayInput(newcomer, WEEK, marks(TUE to PRESENT, WED to PRESENT), emptyList()),
        )
        assertEquals(listOf(TUE), b.missingWageDates)
        assertEquals(50_000L, b.wagesPaise)
    }

    @Test
    fun `TC-01 two wage edits on the same day - the later edit wins`() {
        val history = startingWages +
            wageRow("murugan", 650, WED, createdMs = 1_731_000_000_000L) +
            wageRow("murugan", 620, WED, createdMs = 1_731_000_500_000L)
        val b = calculator(history = history).calculate(
            PayInput(murugan.copy(dailyWagePaise = 62_000), WEEK, marks(WED to PRESENT, THU to PRESENT), emptyList()),
        )
        assertEquals(listOf(WageLine(62_000, 2, 0)), b.wageLines)
    }

    // ---------------------------------------------------------------- TC-02
    @Test
    fun `TC-02 each worker's own wage applies, even within one group`() {
        val ponnan = worker("ponnan", groupId = KOVIL, dailyWagePaise = 50_000)
        val kannan = worker("kannan", groupId = KOVIL, dailyWagePaise = 70_000)
        val week = marks(MON to PRESENT, TUE to PRESENT, WED to PRESENT, THU to HALF)
        val calc = calculator(history = listOf(wageRow("ponnan", 500, JAN_1), wageRow("kannan", 700, JAN_1)))
        val p = calc.calculate(PayInput(ponnan, WEEK, week, emptyList()))
        val k = calc.calculate(PayInput(kannan, WEEK, week, emptyList()))
        assertEquals(listOf(WageLine(50_000, 3, 1)), p.wageLines)
        assertEquals(175_000L, p.toPayPaise)
        assertEquals(245_000L, k.toPayPaise)
    }

    @Test
    fun `TC-02 with no wage history the worker's dailyWagePaise applies`() {
        val b = calculator(history = emptyList()).calculate(
            PayInput(Fixtures.lakshmi, WEEK, marks(MON to PRESENT, TUE to PRESENT), emptyList()),
        )
        assertEquals(80_000L, b.toPayPaise)
    }

    // ---------------------------------------------------------------- TC-03
    @Test
    fun `TC-03 two odd half days keep exact paise 2 x 225_50 = 451`() {
        val w = worker("velu", dailyWagePaise = 45_100)
        val b = calculator(history = listOf(wageRow("velu", 451, JAN_1))).calculate(PayInput(w, WEEK, marks(MON to HALF, TUE to HALF), emptyList()))
        assertEquals(22_550L, b.wageLines.single().halfDayWagePaise)
        assertEquals(45_100L, b.wagesPaise)
        assertEquals(45_100L, b.toPayPaise)
        assertEquals("₹451", RupeeFormatter.format(b.toPayPaise))
    }

    @Test
    fun `TC-03 three odd half days retain 676_50 and round only the final to 677`() {
        val w = worker("velu", dailyWagePaise = 45_100)
        val b = calculator(history = listOf(wageRow("velu", 451, JAN_1))).calculate(
            PayInput(w, WEEK, marks(MON to HALF, TUE to HALF, WED to HALF), emptyList()),
        )
        assertEquals(67_650L, b.wagesPaise)
        assertEquals(67_650L, b.netPaise)
        assertEquals(67_700L, b.toPayPaise)
        assertEquals("₹677", RupeeFormatter.format(b.toPayPaise))
        assertEquals("₹676.50", RupeeFormatter.format(b.netPaise))
    }

    @Test
    fun `TC-03 half-up rounding boundaries`() {
        assertEquals(67_600L, PayCalculator.roundHalfUpToRupee(67_649L))
        assertEquals(67_700L, PayCalculator.roundHalfUpToRupee(67_650L))
        assertEquals(0L, PayCalculator.roundHalfUpToRupee(49L))
        assertEquals(100L, PayCalculator.roundHalfUpToRupee(50L))
    }

    // ---------------------------------------------------------------- TC-04
    @Test
    fun `TC-04 excess advance pays zero and carries the balance into next week`() {
        val calc = calculator()
        val week1 = calc.calculate(
            PayInput(murugan, WEEK, marks(MON to PRESENT), listOf(money("murugan", TUE, MoneyType.ADVANCE, 950))),
        )
        assertEquals(-35_000L, week1.netPaise)
        assertEquals(0L, week1.toPayPaise)
        assertEquals(35_000L, week1.carriedOutPaise)
        assertEquals("₹350", RupeeFormatter.format(week1.carriedOutPaise))

        val nextDays = NEXT_WEEK.days.drop(1).take(5).associateWith { PRESENT }
        val week2 = calc.calculate(
            PayInput(murugan, NEXT_WEEK, nextDays, emptyList(), carriedInPaise = week1.carriedOutPaise),
        )
        assertEquals(35_000L, week2.carriedInPaise)
        assertEquals(265_000L, week2.toPayPaise)
        assertEquals(0L, week2.carriedOutPaise)
    }

    // ---------------------------------------------------------------- TC-05
    @Test
    fun `TC-05 owner write-off clears the carried advance as an adjustment`() {
        val calc = calculator()
        val input = PayInput(murugan, WEEK, marks(MON to PRESENT, TUE to PRESENT), emptyList(), carriedInPaise = 35_000)
        val before = calc.calculate(input)
        assertEquals(85_000L, before.toPayPaise)

        val adjustment = PayCalculator.adjustmentAfterWriteOff(before, MemberRole.OWNER)
        assertEquals(35_000L, adjustment)
        val after = calc.calculate(input.copy(adjustmentPaise = adjustment))
        assertEquals(120_000L, after.toPayPaise)
        assertEquals(35_000L, after.carriedInPaise)
        assertEquals(35_000L, after.adjustmentPaise)
        assertEquals(
            after.toPayPaise,
            after.wagesPaise + after.extrasPaise - after.cutsPaise - after.advancesPaise - after.carriedInPaise + after.adjustmentPaise,
        )
    }

    @Test
    fun `TC-05 member cannot write off`() {
        val b = calculator().calculate(PayInput(murugan, WEEK, emptyMap(), emptyList(), carriedInPaise = 35_000))
        val e = assertThrows(OwnerOnlyException::class.java) {
            PayCalculator.adjustmentAfterWriteOff(b, MemberRole.MEMBER)
        }
        assertEquals(OwnerOnlyAction.WRITE_OFF, e.action)
    }

    // ---------------------------------------------------------------- TC-06
    @Test
    fun `TC-06 advance-only worker with zero days is listed and carries the advance`() {
        val input = PayInput(Fixtures.lakshmi, WEEK, emptyMap(), listOf(money("lakshmi", WED, MoneyType.ADVANCE, 500)))
        assertTrue(PayCalculator.isListedInWeeklyPay(input))
        val b = calculator().calculate(input)
        assertEquals(0, b.fullDays + b.halfDays)
        assertEquals(0L, b.wagesPaise)
        assertEquals(0L, b.toPayPaise)
        assertEquals(50_000L, b.carriedOutPaise)
        assertTrue(b.wageLines.isEmpty())
    }

    @Test
    fun `TC-06 worker with nothing this week is not listed`() {
        val idle = PayInput(Fixtures.lakshmi, WEEK, emptyMap(), listOf(money("lakshmi", WED, MoneyType.EXTRA, 100, deleted = true)))
        assertFalse(PayCalculator.isListedInWeeklyPay(idle))
        assertTrue(PayCalculator.isListedInWeeklyPay(idle.copy(carriedInPaise = 10_000)))
    }

    // ---------------------------------------------------------------- TC-07
    @Test
    fun `TC-07 change final amount saves the difference as an adjustment`() {
        val calc = calculator()
        val base = calc.calculate(muruganInput())
        val adjustment = PayCalculator.adjustmentForFinalAmount(base, desiredToPayPaise = 250_000)
        assertEquals(5_000L, adjustment)

        val rounded = calc.calculate(muruganInput(adjustmentPaise = adjustment))
        assertEquals(250_000L, rounded.toPayPaise)
        assertEquals(250_000L, rounded.netPaise)
        assertEquals("₹2,500", RupeeFormatter.format(rounded.toPayPaise))

        // Re-adjusting is relative to the un-adjusted base, not cumulative.
        assertEquals(-5_000L, PayCalculator.adjustmentForFinalAmount(rounded, desiredToPayPaise = 240_000))
    }

    @Test
    fun `TC-07 rounding down an odd half-rupee total`() {
        val calc = calculator(history = listOf(wageRow("velu", 451, JAN_1)))
        val input = PayInput(worker("velu", dailyWagePaise = 45_100), WEEK, marks(MON to HALF, TUE to HALF, WED to HALF), emptyList())
        val base = calc.calculate(input)
        val adj = PayCalculator.adjustmentForFinalAmount(base, 67_000)
        assertEquals(-650L, adj)
        assertEquals(67_000L, calc.calculate(input.copy(adjustmentPaise = adj)).toPayPaise)
    }

    @Test
    fun `TC-07 settlement snapshot freezes every line and is cash`() {
        val b = calculator().calculate(muruganInput())
        val s = PayCalculator.toSettlement(b, Fixtures.FARM, paidByUid = Fixtures.APPA, paidAtEpochMs = 42L)
        assertEquals("2026-11-08_2026-11-14_murugan", s.id)
        assertEquals(245_000L, s.paidAmountPaise)
        assertEquals("CASH", s.paymentMode)
        assertEquals(SAT, s.weekEnd)
    }
}
