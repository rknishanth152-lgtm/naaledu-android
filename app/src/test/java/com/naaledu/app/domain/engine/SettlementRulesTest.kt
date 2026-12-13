package com.naaledu.app.domain.engine

import com.naaledu.app.domain.engine.Fixtures.APPA
import com.naaledu.app.domain.engine.Fixtures.FARM
import com.naaledu.app.domain.engine.Fixtures.MON
import com.naaledu.app.domain.engine.Fixtures.NEXT_WEEK
import com.naaledu.app.domain.engine.Fixtures.SAT
import com.naaledu.app.domain.engine.Fixtures.SON
import com.naaledu.app.domain.engine.Fixtures.SUN
import com.naaledu.app.domain.engine.Fixtures.WED
import com.naaledu.app.domain.engine.Fixtures.calculator
import com.naaledu.app.domain.engine.Fixtures.muruganInput
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.SettlementStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class SettlementRulesTest {

    private fun paidMurugan() =
        PayCalculator.toSettlement(calculator().calculate(muruganInput()), FARM, APPA, 1_000L)

    // ---------------------------------------------------------------- TC-08
    @Test
    fun `TC-08 default week is Sunday to Saturday`() {
        val p = WeekPeriodCalculator.defaultPeriodContaining(WED)
        assertEquals(SUN, p.start)
        assertEquals(SAT, p.end)
        assertEquals(7, p.lengthInDays)
        assertEquals(p, WeekPeriodCalculator.defaultPeriodContaining(SAT))
        assertEquals(p, WeekPeriodCalculator.defaultPeriodContaining(SUN))
    }

    @Test
    fun `TC-08 settle today closes the week today and the next runs tomorrow to Saturday`() {
        val current = WeekPeriodCalculator.defaultPeriodContaining(WED)
        val r = WeekPeriodCalculator.settleToday(current, today = WED)
        assertEquals(SUN, r.closedWeek.start)
        assertEquals(WED, r.closedWeek.end)
        assertEquals(WED.plusDays(1), r.nextWeek.start)
        assertEquals(SAT, r.nextWeek.end)

        // Dates after the early close resolve to the shortened week, then back to normal weeks.
        assertEquals(r.nextWeek, WeekPeriodCalculator.periodContaining(SAT, lastClosedEnd = WED))
        assertEquals(NEXT_WEEK, WeekPeriodCalculator.periodContaining(NEXT_WEEK.start.plusDays(2), lastClosedEnd = WED))
        assertEquals(r.closedWeek.start, WeekPeriodCalculator.periodContaining(MON).start)
    }

    @Test
    fun `TC-08 settle today on the settle day itself starts a full next week`() {
        val current = WeekPeriodCalculator.defaultPeriodContaining(SAT)
        val r = WeekPeriodCalculator.settleToday(current, today = SAT)
        assertEquals(current, r.closedWeek)
        assertEquals(NEXT_WEEK, r.nextWeek)
    }

    @Test
    fun `TC-08 custom settle day Friday gives Saturday to Friday weeks`() {
        val p = WeekPeriodCalculator.defaultPeriodContaining(WED, DayOfWeek.FRIDAY)
        assertEquals(LocalDate.of(2026, 11, 7), p.start)
        assertEquals(LocalDate.of(2026, 11, 13), p.end)
    }

    // ---------------------------------------------------------------- TC-09
    @Test
    fun `TC-09 paying one worker locks only that worker's week`() {
        val settlements = listOf(paidMurugan())
        assertTrue(SettlementLocks.isLocked("murugan", WED, settlements))
        assertTrue(SettlementLocks.isLocked("murugan", SUN, settlements))
        assertTrue(SettlementLocks.isLocked("murugan", SAT, settlements))
        assertFalse(SettlementLocks.canEdit("murugan", MON, settlements))

        assertFalse(SettlementLocks.isLocked("lakshmi", WED, settlements))
        assertFalse(SettlementLocks.isLocked("murugan", NEXT_WEEK.start, settlements))
        assertFalse(SettlementLocks.isLocked("murugan", SUN.minusDays(1), settlements))
    }

    @Test
    fun `TC-09 voided settlement unlocks and second payment is refused`() {
        val paid = paidMurugan()
        val voided = paid.copy(status = SettlementStatus.VOIDED)
        assertNull(SettlementLocks.lockingSettlement("murugan", WED, listOf(voided)))

        val e = assertThrows(AlreadyPaidException::class.java) {
            SettlementStateMachine.markPaid(existing = paid, snapshot = paid, hasOpenConflict = false)
        }
        assertEquals(APPA, e.paidByUid)
    }

    // ---------------------------------------------------------------- TC-10
    @Test
    fun `TC-10 owner un-marks paid, sees the diff, and re-pays`() {
        val paid = paidMurugan()
        val voided = SettlementStateMachine.unmarkPaid(paid, MemberRole.OWNER)
        assertEquals(SettlementStatus.VOIDED, voided.status)
        assertEquals(paid.id, voided.id)

        // Saturday half day corrected to a full day, plus the payer had rounded nothing.
        val corrected = muruganInput().let { it.copy(dayMarks = it.dayMarks + (SAT to AttendanceMark.PRESENT)) }
        val recalculated = calculator().calculate(corrected)
        val diff = PayCalculator.diffAgainstSettlement(paid, recalculated)
        assertEquals(245_000L, diff.previousPaidPaise)
        assertEquals(275_000L, diff.newToPayPaise)
        assertEquals(30_000L, diff.differencePaise)
        assertTrue(diff.hasChanged)

        val repaid = SettlementStateMachine.markPaid(
            existing = voided,
            snapshot = PayCalculator.toSettlement(recalculated, FARM, SON, 2_000L),
            hasOpenConflict = false,
        )
        assertEquals(SettlementStatus.PAID, repaid.status)
        assertEquals(275_000L, repaid.paidAmountPaise)
    }

    @Test
    fun `TC-10 members can un-mark paid while owner-only admin actions stay restricted`() {
        val paid = paidMurugan()
        val voidedByMember = SettlementStateMachine.unmarkPaid(paid, MemberRole.MEMBER)
        assertEquals(SettlementStatus.VOIDED, voidedByMember.status)
        OwnerOnlyAction.entries.forEach { action ->
            assertTrue(RolePolicy.isAllowed(MemberRole.OWNER, action))
            assertFalse(RolePolicy.isAllowed(MemberRole.MEMBER, action))
        }
    }

    @Test
    fun `TC-10 un-marking a settlement that is not paid is rejected`() {
        val voided = paidMurugan().copy(status = SettlementStatus.VOIDED)
        assertThrows(IllegalStateException::class.java) { SettlementStateMachine.unmarkPaid(voided, MemberRole.OWNER) }
    }
}
