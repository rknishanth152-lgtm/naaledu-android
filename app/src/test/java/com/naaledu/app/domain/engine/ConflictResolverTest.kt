package com.naaledu.app.domain.engine

import com.naaledu.app.domain.engine.Fixtures.AMMA
import com.naaledu.app.domain.engine.Fixtures.APPA
import com.naaledu.app.domain.engine.Fixtures.FARM
import com.naaledu.app.domain.engine.Fixtures.FRI
import com.naaledu.app.domain.engine.Fixtures.calculator
import com.naaledu.app.domain.engine.Fixtures.muruganInput
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark.ABSENT
import com.naaledu.app.domain.model.AttendanceMark.HALF
import com.naaledu.app.domain.model.AttendanceMark.PRESENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictResolverTest {

    private val blank = Attendance(farmId = FARM, workerId = "velu", date = FRI)

    // ---------------------------------------------------------------- TC-11
    @Test
    fun `TC-11 offline conflict lifecycle - detect, block pay, resolve, re-open`() {
        // Amma marks Present offline at 9:00; Appa marks Half at 9:40. Both sync later.
        var doc = ConflictResolver.withMemberMark(blank, AMMA, PRESENT, atEpochMs = 900)
        assertFalse(ConflictResolver.evaluate(doc).hasConflict)
        doc = ConflictResolver.withMemberMark(doc, APPA, HALF, atEpochMs = 940)

        val conflicted = ConflictResolver.evaluate(doc)
        assertTrue(conflicted.hasConflict)
        assertEquals(HALF, conflicted.effectiveMark) // provisional = newest
        assertTrue(ConflictResolver.blocksSettlement(listOf(doc)))
        assertThrows(SettlementBlockedByConflictException::class.java) {
            val snap = PayCalculator.toSettlement(calculator().calculate(muruganInput()), FARM, AMMA, 1L)
            SettlementStateMachine.markPaid(null, snap, hasOpenConflict = ConflictResolver.blocksSettlement(listOf(doc)))
        }

        // Amma taps "Keep Appa's" at 10:00 -> resolution saved + audit log.
        val (resolution, log) = ConflictResolver.resolve(
            attendance = doc,
            keepMark = HALF,
            resolverUid = AMMA,
            otherUid = APPA,
            nowEpochMs = 1_000,
            conflictLogId = "c-1",
        )
        assertEquals(HALF, log.markA)
        assertEquals(APPA, log.byA)
        assertEquals(PRESENT, log.markB)
        assertEquals(AMMA, log.byB)
        assertEquals(HALF, log.resolvedMark)
        doc = ConflictResolver.applyResolution(doc, resolution)

        val resolved = ConflictResolver.evaluate(doc)
        assertFalse(resolved.hasConflict)
        assertEquals(HALF, resolved.effectiveMark)
        assertFalse(ConflictResolver.blocksSettlement(listOf(doc)))

        // Marks are never deleted: both members' original marks are still in the doc.
        assertEquals(setOf(AMMA, APPA), doc.marks.keys)

        // A later single edit wins without a conflict…
        doc = ConflictResolver.withMemberMark(doc, AMMA, PRESENT, atEpochMs = 1_100)
        assertEquals(PRESENT, ConflictResolver.evaluate(doc).effectiveMark)
        assertFalse(ConflictResolver.evaluate(doc).hasConflict)

        // …but a newer disagreement re-opens the warning.
        doc = ConflictResolver.withMemberMark(doc, APPA, ABSENT, atEpochMs = 1_200)
        assertTrue(ConflictResolver.evaluate(doc).hasConflict)
        assertTrue(ConflictResolver.blocksSettlement(listOf(blank, doc)))
    }

    @Test
    fun `TC-11 no marks means absent and agreeing members never conflict`() {
        assertEquals(ABSENT, ConflictResolver.evaluate(blank).effectiveMark)
        var doc = ConflictResolver.withMemberMark(blank, AMMA, PRESENT, 1)
        doc = ConflictResolver.withMemberMark(doc, APPA, PRESENT, 2)
        val s = ConflictResolver.evaluate(doc)
        assertFalse(s.hasConflict)
        assertEquals(PRESENT, s.effectiveMark)
    }

    @Test
    fun `TC-11 explicit ABSENT clear against another member's Present is a conflict`() {
        var doc = ConflictResolver.withMemberMark(blank, AMMA, ABSENT, 5)
        doc = ConflictResolver.withMemberMark(doc, APPA, PRESENT, 6)
        assertTrue(ConflictResolver.evaluate(doc).hasConflict)
    }

    @Test
    fun `TC-11 resolving without an open conflict is rejected`() {
        val doc = ConflictResolver.withMemberMark(blank, AMMA, PRESENT, 1)
        assertThrows(IllegalArgumentException::class.java) {
            ConflictResolver.resolve(doc, PRESENT, AMMA, APPA, 2, "c-x")
        }
    }

    @Test
    fun `TC-11 attendance doc id is date underscore worker`() {
        assertEquals("2026-11-13_velu", blank.id)
    }
}
