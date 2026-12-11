package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.GroupWage
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import java.time.LocalDate

/** Shared fixtures: week Sun 8 Nov 2026 – Sat 14 Nov 2026, Pudur group men ₹600 / women ₹400. */
object Fixtures {
    const val FARM = "farm-our"
    const val AMMA = "uid-amma"
    const val APPA = "uid-appa"
    const val SON = "uid-son"

    const val PUDUR = "grp-pudur"
    const val KOVIL = "grp-kovil"

    val SUN: LocalDate = LocalDate.of(2026, 11, 8)
    val MON: LocalDate = SUN.plusDays(1)
    val TUE: LocalDate = SUN.plusDays(2)
    val WED: LocalDate = SUN.plusDays(3)
    val THU: LocalDate = SUN.plusDays(4)
    val FRI: LocalDate = SUN.plusDays(5)
    val SAT: LocalDate = SUN.plusDays(6)
    val WEEK = WeekPeriod(SUN, SAT)
    val NEXT_WEEK = WeekPeriod(SAT.plusDays(1), SAT.plusDays(7))

    val pudurWage = GroupWage("gw-1", PUDUR, menWagePaise = 60_000, womenWagePaise = 40_000, validFrom = LocalDate.of(2026, 1, 1))
    val kovilWage = GroupWage("gw-2", KOVIL, menWagePaise = 70_000, womenWagePaise = 45_000, validFrom = LocalDate.of(2026, 1, 1))

    fun worker(
        id: String,
        gender: Gender = Gender.MAN,
        groupId: String = PUDUR,
        specialWagePaise: Long? = null,
    ) = Worker(id = id, farmId = FARM, name = id, gender = gender, groupId = groupId, specialWagePaise = specialWagePaise)

    val murugan = worker("murugan")
    val lakshmi = worker("lakshmi", gender = Gender.WOMAN)

    fun calculator(
        wages: List<GroupWage> = listOf(pudurWage, kovilWage),
        history: List<WorkerGroupHistory> = emptyList(),
    ) = PayCalculator(WageResolver(wages, history))

    private var seq = 0

    fun money(
        workerId: String,
        date: LocalDate,
        type: MoneyType,
        rupees: Long,
        by: String = AMMA,
        atMs: Long = 1_000_000L,
        reason: MoneyReason? = null,
        deleted: Boolean = false,
    ) = MoneyEntry(
        id = "m-${seq++}",
        farmId = FARM,
        workerId = workerId,
        date = date,
        type = type,
        amountPaise = rupees * 100,
        reason = reason,
        addedByUid = by,
        addedAtEpochMs = atMs,
        deleted = deleted,
    )

    fun marks(vararg pairs: Pair<LocalDate, AttendanceMark>): Map<LocalDate, AttendanceMark> = mapOf(*pairs)

    /** Murugan's worked example: 5 full + 1 half, extras 150 + 100, cut 100, advance 1000 → ₹2,450. */
    fun muruganInput(adjustmentPaise: Long = 0L) = PayInput(
        worker = murugan,
        week = WEEK,
        dayMarks = marks(
            MON to AttendanceMark.PRESENT,
            TUE to AttendanceMark.PRESENT,
            WED to AttendanceMark.PRESENT,
            THU to AttendanceMark.PRESENT,
            FRI to AttendanceMark.PRESENT,
            SAT to AttendanceMark.HALF,
        ),
        moneyEntries = listOf(
            money("murugan", WED, MoneyType.EXTRA, 150, reason = MoneyReason.OVERTIME),
            money("murugan", THU, MoneyType.EXTRA, 100, reason = MoneyReason.TEA_FOOD),
            money("murugan", FRI, MoneyType.CUT, 100, reason = MoneyReason.CAME_LATE),
            money("murugan", TUE, MoneyType.ADVANCE, 1_000, reason = MoneyReason.FAMILY_NEED),
        ),
        adjustmentPaise = adjustmentPaise,
    )
}
