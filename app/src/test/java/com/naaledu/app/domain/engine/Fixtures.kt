package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerWageHistory
import java.time.LocalDate

/** Shared fixtures: week Sun 8 Nov 2026 – Sat 14 Nov 2026. Murugan earns ₹600/day, Lakshmi ₹400/day. */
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

    val JAN_1: LocalDate = LocalDate.of(2026, 1, 1)

    fun worker(
        id: String,
        gender: Gender = Gender.MAN,
        groupId: String? = PUDUR,
        dailyWagePaise: Long = if (gender == Gender.MAN) 60_000L else 40_000L,
    ) = Worker(id = id, farmId = FARM, name = id, gender = gender, groupId = groupId, dailyWagePaise = dailyWagePaise)

    val murugan = worker("murugan")
    val lakshmi = worker("lakshmi", gender = Gender.WOMAN)

    /** One append-only wage row; [createdMs] orders same-day edits. */
    fun wageRow(workerId: String, rupees: Long, from: LocalDate, createdMs: Long = 1_700_000_000_000L) =
        WorkerWageHistory(WorkerWageHistory.newId(workerId, from, createdMs), FARM, workerId, rupees * 100, from)

    /** Default: the starting wage rows written when Murugan and Lakshmi were added. */
    val startingWages = listOf(wageRow("murugan", 600, JAN_1), wageRow("lakshmi", 400, JAN_1))

    fun calculator(history: List<WorkerWageHistory> = startingWages) = PayCalculator(WageResolver(history))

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
