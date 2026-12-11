package com.naaledu.app.domain.engine

import com.naaledu.app.domain.engine.Fixtures.AMMA
import com.naaledu.app.domain.engine.Fixtures.APPA
import com.naaledu.app.domain.engine.Fixtures.WED
import com.naaledu.app.domain.engine.Fixtures.money
import com.naaledu.app.domain.model.AttendanceMark.ABSENT
import com.naaledu.app.domain.model.AttendanceMark.HALF
import com.naaledu.app.domain.model.AttendanceMark.PRESENT
import com.naaledu.app.domain.model.MoneyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DuplicateAndLastDayTest {

    // ---------------------------------------------------------------- TC-12
    private val t0 = 1_700_000_000_000L
    private val ammaAdvance = money("murugan", WED, MoneyType.ADVANCE, 500, by = AMMA, atMs = t0)

    private fun draft(
        by: String = APPA,
        atMs: Long = t0 + 30 * 60_000,
        amountPaise: Long = 50_000,
        type: MoneyType = MoneyType.ADVANCE,
        date: LocalDate = WED,
        workerId: String = "murugan",
    ) = MoneyEntryDraft(workerId, date, type, amountPaise, by, atMs)

    @Test
    fun `TC-12 same entry by another member within 1 hour asks Is this the same`() {
        assertEquals(ammaAdvance, DuplicateMoneyDetector.findPossibleDuplicate(draft(), listOf(ammaAdvance)))
        assertNotNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(atMs = t0 + 3_600_000), listOf(ammaAdvance)))
    }

    @Test
    fun `TC-12 no prompt outside the window, same member, soft-deleted or different details`() {
        val cache = listOf(ammaAdvance)
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(atMs = t0 + 3_600_001), cache))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(by = AMMA), cache))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(), listOf(ammaAdvance.copy(deleted = true))))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(amountPaise = 50_100), cache))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(type = MoneyType.EXTRA), cache))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(date = WED.plusDays(1)), cache))
        assertNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(workerId = "lakshmi"), cache))
    }

    @Test
    fun `TC-12 entry synced from earlier offline phone still matches within 1 hour either side`() {
        assertNotNull(DuplicateMoneyDetector.findPossibleDuplicate(draft(atMs = t0 - 59 * 60_000), listOf(ammaAdvance)))
    }

    // ---------------------------------------------------------------- TC-13
    private val active = setOf("murugan", "lakshmi")

    @Test
    fun `TC-13 Same as yesterday skips an empty Sunday`() {
        val monday = LocalDate.of(2026, 11, 16)
        val saturday = LocalDate.of(2026, 11, 14)
        val marks = mapOf(saturday to mapOf("murugan" to PRESENT, "lakshmi" to HALF))
        val r = LastWorkingDaySelector.select(monday, marks, active)!!
        assertEquals(saturday, r.date)
        assertEquals(mapOf("murugan" to PRESENT, "lakshmi" to HALF), r.marks)
    }

    @Test
    fun `TC-13 skips a Pongal holiday and days marked only for Not coming workers`() {
        val today = LocalDate.of(2026, 1, 17)          // Saturday
        val pongal = LocalDate.of(2026, 1, 15)         // empty holiday
        val friday = LocalDate.of(2026, 1, 16)         // only a Not-coming worker + absents
        val workDay = LocalDate.of(2026, 1, 14)
        val marks = mapOf(
            friday to mapOf("velu-not-coming" to PRESENT, "murugan" to ABSENT),
            pongal to emptyMap(),
            workDay to mapOf("murugan" to PRESENT, "velu-not-coming" to PRESENT),
        )
        val r = LastWorkingDaySelector.select(today, marks, active)!!
        assertEquals(workDay, r.date)
        assertEquals(mapOf("murugan" to PRESENT), r.marks)
    }

    @Test
    fun `TC-13 looks back at most 14 days and never at today`() {
        val today = LocalDate.of(2026, 11, 30)
        val day14 = today.minusDays(14)
        val day15 = today.minusDays(15)
        assertEquals(day14, LastWorkingDaySelector.select(today, mapOf(day14 to mapOf("murugan" to PRESENT)), active)?.date)
        assertNull(LastWorkingDaySelector.select(today, mapOf(day15 to mapOf("murugan" to PRESENT)), active))
        assertNull(LastWorkingDaySelector.select(today, mapOf(today to mapOf("murugan" to PRESENT)), active))
    }
}
