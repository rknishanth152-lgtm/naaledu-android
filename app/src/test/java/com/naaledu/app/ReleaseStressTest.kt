package com.naaledu.app

import android.net.Uri
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.data.DemoSandbox
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.data.FarmSessionStore
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.DuplicateMoneyDetector
import com.naaledu.app.domain.engine.Fixtures
import com.naaledu.app.domain.engine.LastWorkingDaySelector
import com.naaledu.app.domain.engine.MoneyEntryDraft
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.engine.SettlementStateMachine
import com.naaledu.app.domain.engine.SummaryCalculator
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.domain.engine.WageResolver
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.AttendanceResolution
import com.naaledu.app.domain.model.Farm
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.model.MemberMark
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.SettlementStatus
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.SyncStatus
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import com.naaledu.app.ui.FakeAttendanceRepository
import com.naaledu.app.ui.FakeFarmRepository
import com.naaledu.app.ui.FakeMoneyAndSettlementRepository
import com.naaledu.app.ui.FakeSessionSource
import com.naaledu.app.ui.FakeWorkerPhotoRepository
import com.naaledu.app.ui.attendance.DailyAttendanceViewModel
import com.naaledu.app.ui.common.UndoManager
import com.naaledu.app.ui.home.HomeViewModel
import com.naaledu.app.ui.money.MoneyViewModel
import com.naaledu.app.ui.pay.WeeklyPayViewModel
import com.naaledu.app.ui.register.WeekRegisterViewModel
import com.naaledu.app.ui.summary.FarmSummaryViewModel
import com.naaledu.app.ui.summary.WorkerProfileTab
import com.naaledu.app.ui.summary.WorkerProfileViewModel
import com.naaledu.app.ui.workers.WorkersGroupsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseStressTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // =========================================================================
    // 1. HIGH-VOLUME SCALE STRESS
    //    120 workers (12 groups + 20 ungrouped + 15 inactive), 180 days,
    //    600 money entries, mid-week wage changes, mixed Paid + Voided settlements
    // =========================================================================

    @Test
    fun highVolumeScaleStress_120Workers_180Days_600Money_exactPaiseMathAndSub500ms() {
        val farmId = "stress-farm-1"
        val today = LocalDate.of(2026, 12, 12) // Saturday
        val currentWeek = WeekPeriodCalculator.defaultPeriodContaining(today, DayOfWeek.SATURDAY)
        val startDate = today.minusDays(179) // 180 days inclusive

        // 12 groups across all 6 swatch colors
        val groups = (0 until 12).map { idx ->
            Group(
                id = "g-$idx",
                farmId = farmId,
                name = "Group ${idx + 1}",
                color = GroupColor.entries[idx % GroupColor.entries.size],
                active = true,
            )
        }

        // 120 workers: 85 active grouped, 20 active ungrouped, 15 inactive (NOT_COMING)
        val workers = (0 until 120).map { i ->
            val isInactive = i >= 105
            val isUngrouped = i in 85 until 105 || i >= 115
            val groupId = if (isUngrouped) null else groups[i % groups.size].id
            // Odd rupee wages so half-day paise (e.g., 45100/2 = 22550L) test exact half-rupee summation
            val baseWageRupees = 451L + (i % 9) * 52L // ₹451..₹867
            Worker(
                id = "w-$i",
                farmId = farmId,
                name = "Worker ${i.toString().padStart(3, '0')}",
                gender = if (i % 2 == 0) Gender.MAN else Gender.WOMAN,
                groupId = groupId,
                dailyWagePaise = baseWageRupees * 100L,
                status = if (isInactive) WorkerStatus.NOT_COMING else WorkerStatus.ACTIVE,
            )
        }
        assertEquals(120, workers.size)
        assertEquals(105, workers.count { it.status == WorkerStatus.ACTIVE })
        assertEquals(15, workers.count { it.status == WorkerStatus.NOT_COMING })
        assertEquals(20, workers.count { it.status == WorkerStatus.ACTIVE && it.groupId == null })

        // Append-only wage history: initial wage + mid-period raise + mid-current-week raise (incl. same-day double edit)
        val midWeekRaiseDate = currentWeek.start.plusDays(3) // Wednesday of current week
        val wageHistory = buildList {
            workers.forEachIndexed { i, w ->
                val initialPaise = w.dailyWagePaise
                val midPeriodPaise = initialPaise + 2_500L // +₹25 after 90 days
                val midWeekPaise = midPeriodPaise + 5_100L // +₹51 mid-current-week (odd rupee!)
                add(WorkerWageHistory(WorkerWageHistory.newId(w.id, startDate, 1_700_000_000_000L + i), farmId, w.id, initialPaise, startDate))
                add(WorkerWageHistory(WorkerWageHistory.newId(w.id, startDate.plusDays(90), 1_710_000_000_000L + i), farmId, w.id, midPeriodPaise, startDate.plusDays(90)))
                if (i % 3 == 0) {
                    // Two edits on the same day -> later epoch wins
                    add(WorkerWageHistory(WorkerWageHistory.newId(w.id, midWeekRaiseDate, 1_720_000_000_000L + i), farmId, w.id, midPeriodPaise + 1_000L, midWeekRaiseDate))
                    add(WorkerWageHistory(WorkerWageHistory.newId(w.id, midWeekRaiseDate, 1_720_000_500_000L + i), farmId, w.id, midWeekPaise, midWeekRaiseDate))
                }
            }
        }

        // 180 days of daily attendance across 120 workers (~21,600 records) with half-days and conflicts
        val attendance = ArrayList<Attendance>(120 * 180)
        for (dayOffset in 0 until 180) {
            val date = startDate.plusDays(dayOffset.toLong())
            val isSunday = date.dayOfWeek == DayOfWeek.SUNDAY
            for (i in 0 until 120) {
                if (isSunday && i % 4 != 0) continue // Quiet Sundays for most workers
                val w = workers[i]
                if (w.status == WorkerStatus.NOT_COMING && dayOffset > 150) continue // Inactive stopped recently
                val seed = (dayOffset * 31 + i * 17) % 10
                val mark = when {
                    seed == 0 -> AttendanceMark.ABSENT
                    seed in 1..2 -> AttendanceMark.HALF
                    else -> AttendanceMark.PRESENT
                }
                val marks = mutableMapOf("owner" to MemberMark(mark, 1_700_000_000_000L + dayOffset * 1000L + i))
                var resolution: AttendanceResolution? = null
                // Inject periodic conflicts: older resolved, current-week some unresolved
                if (seed == 2 && i % 10 == 0) {
                    val otherMark = if (mark == AttendanceMark.HALF) AttendanceMark.PRESENT else AttendanceMark.HALF
                    marks["member"] = MemberMark(otherMark, 1_700_000_000_500L + dayOffset * 1000L + i)
                    if (date.isBefore(currentWeek.start)) {
                        resolution = AttendanceResolution(mark, "owner", 1_700_000_001_000L + dayOffset * 1000L + i)
                    }
                }
                attendance += Attendance(farmId, w.id, date, marks, resolution)
            }
        }
        assertTrue("Expected >15,000 attendance docs, got ${attendance.size}", attendance.size > 15_000)

        // 600 money entries (Extra / Cut / Advance) including soft-deleted rows
        val moneyEntries = (0 until 600).map { m ->
            val w = workers[m % 120]
            val date = startDate.plusDays(((m * 7) % 180).toLong())
            val type = MoneyType.entries[m % 3]
            val amountRupees = when (type) {
                MoneyType.EXTRA -> 50L + (m % 5) * 50L
                MoneyType.CUT -> 25L + (m % 4) * 25L
                MoneyType.ADVANCE -> 100L + (m % 6) * 100L
            }
            MoneyEntry(
                id = "m-$m",
                farmId = farmId,
                workerId = w.id,
                date = date,
                type = type,
                amountPaise = amountRupees * 100L,
                reason = MoneyReason.choicesFor(type).first(),
                note = if (m % 5 == 0) "Note #$m" else null,
                addedByUid = if (m % 2 == 0) "owner" else "member",
                addedAtEpochMs = 1_700_000_000_000L + m * 60_000L,
                deleted = (m % 25 == 0), // 24 soft-deleted entries must be ignored
            )
        }
        assertEquals(600, moneyEntries.size)

        // Mixed PAID + VOIDED settlements for prior weeks and partial current week
        val settlements = mutableListOf<Settlement>()
        val wageResolverWarm = WageResolver(wageHistory)
        val payCalcWarm = PayCalculator(wageResolverWarm)
        val attByWorker = attendance.groupBy { it.workerId }
        val moneyByWorker = moneyEntries.groupBy { it.workerId }

        var weekCursor = WeekPeriodCalculator.defaultPeriodContaining(startDate, DayOfWeek.SATURDAY)
        val carriedByWorker = HashMap<String, Long>()
        while (weekCursor.end.isBefore(currentWeek.start)) {
            for (i in 0 until 120) {
                val w = workers[i]
                val wAtt = attByWorker[w.id].orEmpty().filter { it.date in weekCursor }
                val dayMarks = wAtt.associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
                val carriedIn = carriedByWorker[w.id] ?: 0L
                val input = PayInput(w, weekCursor, dayMarks, moneyByWorker[w.id].orEmpty(), carriedInPaise = carriedIn)
                if (!PayCalculator.isListedInWeeklyPay(input)) continue
                val breakdown = payCalcWarm.calculate(input)
                // Make every 11th settlement VOIDED in the week right before currentWeek
                val isVoided = weekCursor.end.plusDays(7) == currentWeek.end && i % 11 == 0
                val status = if (isVoided) SettlementStatus.VOIDED else SettlementStatus.PAID
                settlements += PayCalculator.toSettlement(breakdown, farmId, "owner", 1_750_000_000_000L + i)
                    .copy(status = status)
                carriedByWorker[w.id] = if (status == SettlementStatus.PAID) breakdown.carriedOutPaise else carriedIn
            }
            weekCursor = WeekPeriodCalculator.shift(weekCursor, 1L, DayOfWeek.SATURDAY)
        }

        // Mark first 30 workers PAID in current week (skipping conflicted workers)
        for (i in 0 until 30) {
            val w = workers[i]
            val wAtt = attByWorker[w.id].orEmpty().filter { it.date in currentWeek }
            if (ConflictResolver.blocksSettlement(wAtt)) continue
            val dayMarks = wAtt.associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
            val input = PayInput(w, currentWeek, dayMarks, moneyByWorker[w.id].orEmpty(), carriedInPaise = carriedByWorker[w.id] ?: 0L)
            if (PayCalculator.isListedInWeeklyPay(input)) {
                val breakdown = payCalcWarm.calculate(input)
                settlements += PayCalculator.toSettlement(breakdown, farmId, "owner", 1_760_000_000_000L + i)
            }
        }
        assertTrue(settlements.any { it.status == SettlementStatus.PAID })
        assertTrue(settlements.any { it.status == SettlementStatus.VOIDED })

        // Warmup JIT slightly, then time the FULL scale calculation across PayCalculator + SummaryCalculator (all 3 periods)
        SummaryCalculator(wageHistory).calculateFarmSummary(
            workers, groups, attendance, moneyEntries, settlements,
            SummaryPeriod.THIS_WEEK, today, DayOfWeek.SATURDAY, currentWeek,
        )

        val startNanos = System.nanoTime()
        val wageResolver = WageResolver(wageHistory)
        val payCalculator = PayCalculator(wageResolver)
        val summaryCalculator = SummaryCalculator(wageHistory)

        val weekBreakdowns = HashMap<String, com.naaledu.app.domain.engine.PayBreakdown>(120)
        for (w in workers) {
            val dayMarks = attByWorker[w.id].orEmpty()
                .filter { it.date in currentWeek }
                .associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
            val priorCarried = settlements
                .filter { it.workerId == w.id && it.status == SettlementStatus.PAID && it.weekEnd.isBefore(currentWeek.start) }
                .maxByOrNull { it.weekEnd }
                ?.carriedOutPaise ?: 0L
            val input = PayInput(w, currentWeek, dayMarks, moneyByWorker[w.id].orEmpty(), carriedInPaise = priorCarried)
            weekBreakdowns[w.id] = payCalculator.calculate(input)
        }

        val weekSummary = summaryCalculator.calculateFarmSummary(
            workers, groups, attendance, moneyEntries, settlements,
            SummaryPeriod.THIS_WEEK, today, DayOfWeek.SATURDAY, currentWeek,
        )
        val monthSummary = summaryCalculator.calculateFarmSummary(
            workers, groups, attendance, moneyEntries, settlements,
            SummaryPeriod.THIS_MONTH, today, DayOfWeek.SATURDAY, currentWeek,
        )
        val allTimeSummary = summaryCalculator.calculateFarmSummary(
            workers, groups, attendance, moneyEntries, settlements,
            SummaryPeriod.ALL_TIME, today, DayOfWeek.SATURDAY, currentWeek,
        )
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L

        // Responsiveness assertion (< 500ms on JVM for 120 workers x 180 days x 3 periods + 120 pay breakdowns)
        assertTrue("Full heavy scale calculation took ${elapsedMs}ms (limit 500ms)", elapsedMs < 500L)

        // Exact aggregate invariants
        assertEquals(105, allTimeSummary.activeWorkerCount)
        assertEquals(15, allTimeSummary.inactiveWorkerCount)
        assertEquals(12, allTimeSummary.groupCount)
        // 12 named groups + 1 ungrouped trailing bucket
        assertEquals(13, allTimeSummary.groupSummaries.size)
        assertEquals(allTimeSummary.totalWagesEarnedPaise, allTimeSummary.groupSummaries.sumOf { it.totalWagesEarnedPaise })
        assertEquals(allTimeSummary.totalSettledPaidPaise, allTimeSummary.groupSummaries.sumOf { it.totalSettledPaidPaise })
        assertEquals(allTimeSummary.totalPendingUnpaidPaise, allTimeSummary.groupSummaries.sumOf { it.totalPendingUnpaidPaise })
        assertEquals(allTimeSummary.totalEquivalentHalfUnits, allTimeSummary.totalFullDays * 2 + allTimeSummary.totalHalfDays)
        assertTrue(allTimeSummary.totalWagesEarnedPaise > monthSummary.totalWagesEarnedPaise)
        assertTrue(monthSummary.totalWagesEarnedPaise >= weekSummary.totalWagesEarnedPaise)

        // Mid-week wage split verification on worker 0 (has raise on Wednesday)
        val w0Breakdown = weekBreakdowns.getValue("w-0")
        assertTrue("Worker 0 with mid-week raise should produce 2 wage lines when working both halves", w0Breakdown.wageLines.size == 2)
        // Same-day double edit: later epoch (+5100L) won over earlier (+1000L)
        val w0Base = workers[0].dailyWagePaise
        assertEquals(w0Base + 2_500L + 5_100L, wageResolver.dayWagePaise(workers[0], midWeekRaiseDate))

        // Exact PayCalculator <-> SummaryCalculator consistency for EVERY worker in THIS_WEEK
        val paidCurrentWeekIds = settlements
            .filter { it.weekStart == currentWeek.start && it.weekEnd == currentWeek.end && it.status == SettlementStatus.PAID }
            .mapTo(mutableSetOf()) { it.workerId }
        for (ws in weekSummary.workerSummaries) {
            val breakdown = weekBreakdowns.getValue(ws.worker.id)
            assertEquals("Wages rounding match for ${ws.worker.id}", PayCalculator.roundHalfUpToRupee(breakdown.wagesPaise), ws.totalWagesEarnedPaise)
            assertEquals("Extra match for ${ws.worker.id}", breakdown.extrasPaise, ws.totalExtraPaise)
            assertEquals("Cut match for ${ws.worker.id}", breakdown.cutsPaise, ws.totalCutPaise)
            assertEquals("Advance match for ${ws.worker.id}", breakdown.advancesPaise, ws.totalAdvancePaise)
            if (ws.worker.id in paidCurrentWeekIds) {
                assertEquals("Paid worker pending must be 0 (${ws.worker.id})", 0L, ws.pendingUnpaidPaise)
            } else {
                // Only workers with actual week activity compare directly against PayCalculator.toPayPaise
                val hasActivity = breakdown.wagesPaise > 0L || breakdown.extrasPaise > 0L || breakdown.cutsPaise > 0L || breakdown.advancesPaise > 0L
                if (hasActivity) {
                    assertEquals("Pending unpaid must match PayCalculator.toPayPaise for ${ws.worker.id}", breakdown.toPayPaise, ws.pendingUnpaidPaise)
                }
            }
        }

        // Long overflow safety stress: 120 workers x ₹99,999/day x 180 days (~₹215.99 crore = 215_997_840_000L paise)
        val extremeWorkers = (0 until 120).map { i ->
            Worker("ew-$i", farmId, "Extreme $i", Gender.MAN, null, 9_999_900L)
        }
        val extremeAttendance = buildList {
            for (d in 0 until 180) {
                val date = startDate.plusDays(d.toLong())
                for (i in 0 until 120) {
                    add(Attendance(farmId, "ew-$i", date, mapOf("owner" to MemberMark(AttendanceMark.PRESENT, 1_000L))))
                }
            }
        }
        val extremeSummary = SummaryCalculator(emptyList()).calculateFarmSummary(
            extremeWorkers, emptyList(), extremeAttendance, emptyList(), emptyList(),
            SummaryPeriod.ALL_TIME, today, DayOfWeek.SATURDAY, currentWeek,
        )
        val expectedExtremePaise = 120L * 180L * 9_999_900L
        assertEquals(expectedExtremePaise, extremeSummary.totalWagesEarnedPaise)
        assertEquals(expectedExtremePaise, extremeSummary.totalPendingUnpaidPaise)
        assertTrue(RupeeFormatter.format(extremeSummary.totalWagesEarnedPaise).startsWith("₹"))
    }

    // =========================================================================
    // 2. CONCURRENCY & DOUBLE-TAP RACE STRESS
    // =========================================================================

    @Test
    fun concurrencyAndDoubleTapStress_allMutationsExecuteExactlyOnce() = runTest {
        val farm = Farm(Fixtures.FARM, "Race Farm", Fixtures.AMMA, DayOfWeek.SATURDAY, 1_000L)
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET)
        val w1 = Fixtures.murugan
        val w2 = Fixtures.lakshmi.copy(groupId = null)
        val conflictAtt = Attendance(
            Fixtures.FARM,
            w1.id,
            Fixtures.SAT,
            mapOf(
                Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L),
                Fixtures.APPA to MemberMark(AttendanceMark.HALF, 200L),
            ),
        )
        val cleanAtt = Attendance(
            Fixtures.FARM,
            w2.id,
            Fixtures.MON,
            mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L)),
        )
        val paidSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = w1.id,
            weekStart = Fixtures.SUN,
            weekEnd = Fixtures.SAT,
            wagesPaise = 60_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 60_000L,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
            paidByUid = Fixtures.AMMA,
            paidAtEpochMs = 1_000L,
        )

        val session = FakeSessionSource(
            FarmSessionState(
                authUser = AuthUser(Fixtures.AMMA, "Amma", "amma@example.com"),
                membershipsLoaded = true,
                memberships = listOf(FarmMembership(Fixtures.FARM, farm.name, MemberRole.OWNER, 1_000L)),
                activeFarmId = Fixtures.FARM,
                farm = farm,
                members = listOf(
                    Member(Fixtures.AMMA, Fixtures.FARM, "Amma", MemberRole.OWNER, 1_000L),
                    Member(Fixtures.APPA, Fixtures.FARM, "Appa", MemberRole.MEMBER, 2_000L),
                ),
                groups = listOf(group),
                workers = listOf(w1, w2),
                workerWageHistory = Fixtures.startingWages,
                attendanceWindow = listOf(conflictAtt, cleanAtt),
                settlementsWindow = listOf(paidSettlement),
                today = Fixtures.SAT,
            ),
        )

        // Gated repositories that pause until explicitly released so concurrent taps overlap in flight
        val attGate = CompletableDeferred<Unit>()
        val conflictGate = CompletableDeferred<Unit>()
        val moneyGate = CompletableDeferred<Unit>()
        val markPaidGate = CompletableDeferred<Unit>()
        val unmarkPaidGate = CompletableDeferred<Unit>()
        val addWorkerGate = CompletableDeferred<Unit>()
        val assignGroupGate = CompletableDeferred<Unit>()
        val removeGroupGate = CompletableDeferred<Unit>()

        val attSaveCalls = AtomicInteger(0)
        val conflictCalls = AtomicInteger(0)
        val moneyAddCalls = AtomicInteger(0)
        val markPaidCalls = AtomicInteger(0)
        val unmarkPaidCalls = AtomicInteger(0)
        val addWorkerCalls = AtomicInteger(0)
        val assignGroupCalls = AtomicInteger(0)
        val removeGroupCalls = AtomicInteger(0)

        val gatedAttRepo = object : AttendanceRepository by FakeAttendanceRepository() {
            override suspend fun saveDailyMarks(
                farmId: String,
                date: LocalDate,
                uid: String,
                marksByWorker: Map<String, AttendanceMark>,
                nowEpochMs: Long,
            ): Result<Unit> {
                attSaveCalls.incrementAndGet()
                attGate.await()
                return Result.success(Unit)
            }

            override suspend fun resolveConflict(
                farmId: String,
                attendance: Attendance,
                keepMark: AttendanceMark,
                resolverUid: String,
                otherUid: String,
                nowEpochMs: Long,
            ): Result<AttendanceResolution> {
                conflictCalls.incrementAndGet()
                conflictGate.await()
                return Result.success(AttendanceResolution(keepMark, resolverUid, nowEpochMs))
            }
        }

        val gatedMoneyRepo = object : MoneyAndSettlementRepository by FakeMoneyAndSettlementRepository() {
            override suspend fun addMoneyEntry(entry: MoneyEntry): Result<MoneyEntry> {
                moneyAddCalls.incrementAndGet()
                moneyGate.await()
                return Result.success(entry.copy(id = "m-saved"))
            }

            override suspend fun markAsPaid(
                farmId: String,
                settlement: Settlement,
                hasOpenConflict: Boolean,
                existingCached: Settlement?,
            ): Result<Settlement> {
                markPaidCalls.incrementAndGet()
                markPaidGate.await()
                return Result.success(SettlementStateMachine.markPaid(existingCached, settlement, hasOpenConflict))
            }

            override suspend fun unmarkPaid(
                farmId: String,
                settlement: Settlement,
                actorRole: MemberRole,
            ): Result<Settlement> {
                unmarkPaidCalls.incrementAndGet()
                unmarkPaidGate.await()
                return Result.success(SettlementStateMachine.unmarkPaid(settlement, actorRole))
            }
        }

        val gatedFarmRepo = object : FarmRepository by FakeFarmRepository() {
            override suspend fun addWorker(
                farmId: String,
                name: String,
                gender: Gender,
                groupId: String?,
                dailyWagePaise: Long,
                validFrom: LocalDate,
            ): Result<Worker> {
                addWorkerCalls.incrementAndGet()
                addWorkerGate.await()
                return Result.success(Worker("w-new", farmId, name, gender, groupId, dailyWagePaise))
            }

            override suspend fun assignWorkersToGroup(
                farmId: String,
                groupId: String,
                workerIds: List<String>,
            ): Result<Unit> {
                assignGroupCalls.incrementAndGet()
                assignGroupGate.await()
                return Result.success(Unit)
            }

            override suspend fun removeWorkerFromGroup(farmId: String, workerId: String): Result<Unit> {
                removeGroupCalls.incrementAndGet()
                removeGroupGate.await()
                return Result.success(Unit)
            }
        }

        val undo = UndoManager()
        val attVm = DailyAttendanceViewModel(session, gatedAttRepo, undo)
        val moneyVm = MoneyViewModel(session, gatedMoneyRepo, undo)
        val payVm = WeeklyPayViewModel(session, gatedFarmRepo, gatedAttRepo, gatedMoneyRepo)
        val wgVm = WorkersGroupsViewModel(session, gatedFarmRepo, gatedMoneyRepo, FakeWorkerPhotoRepository(), undo)
        attVm.initialize(null, false)
        moneyVm.initialize(w2.id, Fixtures.SAT.toString())
        payVm.initialize(null)
        advanceUntilIdle()

        // 2a. Hammer saveAttendance concurrently (20x)
        attVm.tapWorker(w2.id)
        val attCallbacks = AtomicInteger(0)
        (1..20).map { async(Dispatchers.Default) { attVm.saveAttendance { attCallbacks.incrementAndGet() } } }.awaitAll()
        testScheduler.runCurrent()
        assertTrue(attVm.uiState.value.isSaving)
        attGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("saveDailyMarks must run exactly once under 20 concurrent taps", 1, attSaveCalls.get())
        assertEquals(1, attCallbacks.get())
        assertFalse(attVm.uiState.value.isSaving)

        // 2b. Hammer resolveConflict concurrently (20x)
        val conflictItem = attVm.uiState.value.conflicts.single()
        (1..20).map { async(Dispatchers.Default) { attVm.resolveConflict(conflictItem, AttendanceMark.PRESENT) } }.awaitAll()
        testScheduler.runCurrent()
        conflictGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("resolveConflict must run exactly once under 20 concurrent taps", 1, conflictCalls.get())

        // 2c. Hammer addMoneyEntry (MoneyViewModel.attemptSave) concurrently (20x)
        moneyVm.onQuickAmount(250)
        val moneyCallbacks = AtomicInteger(0)
        (1..20).map { async(Dispatchers.Default) { moneyVm.attemptSave { moneyCallbacks.incrementAndGet() } } }.awaitAll()
        testScheduler.runCurrent()
        assertTrue(moneyVm.uiState.value.isSaving)
        moneyGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("addMoneyEntry must run exactly once under 20 concurrent taps", 1, moneyAddCalls.get())
        assertEquals(1, moneyCallbacks.get())
        assertFalse(moneyVm.uiState.value.isSaving)

        // 2d. Hammer markAsPaid concurrently (20x)
        (1..20).map { async(Dispatchers.Default) { payVm.markAsPaid(w2.id) } }.awaitAll()
        testScheduler.runCurrent()
        assertEquals(w2.id, payVm.uiState.value.busyWorkerId)
        markPaidGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("markAsPaid must run exactly once under 20 concurrent taps", 1, markPaidCalls.get())
        assertNull(payVm.uiState.value.busyWorkerId)

        // 2e. Hammer confirmUnmarkPaid concurrently (20x)
        payVm.requestUnmarkPaidPreview(w1.id)
        assertNotNull(payVm.uiState.value.unmarkPreview)
        (1..20).map { async(Dispatchers.Default) { payVm.confirmUnmarkPaid() } }.awaitAll()
        testScheduler.runCurrent()
        assertEquals(w1.id, payVm.uiState.value.busyWorkerId)
        unmarkPaidGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("unmarkPaid must run exactly once under 20 concurrent taps", 1, unmarkPaidCalls.get())
        assertNull(payVm.uiState.value.busyWorkerId)
        assertNull(payVm.uiState.value.unmarkPreview)

        // 2f. Hammer wizardSaveWorker concurrently (20x)
        wgVm.startAddWorkerWizard()
        wgVm.wizardNext()
        wgVm.wizardUpdateName("Ramesh")
        repeat(3) { wgVm.wizardNext() }
        wgVm.wizardUpdateWage("550")
        (1..20).map { async(Dispatchers.Default) { wgVm.wizardSaveWorker() } }.awaitAll()
        testScheduler.runCurrent()
        assertTrue(wgVm.uiState.value.wizard?.isBusy == true)
        addWorkerGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("addWorker must run exactly once under 20 concurrent taps", 1, addWorkerCalls.get())
        assertNull(wgVm.uiState.value.wizard)

        // 2g. Hammer assignWorkersToGroup concurrently (20x)
        (1..20).map { async(Dispatchers.Default) { wgVm.assignWorkersToGroup(Fixtures.PUDUR, listOf(w2.id)) } }.awaitAll()
        testScheduler.runCurrent()
        assertTrue(wgVm.uiState.value.isBusy)
        assignGroupGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("assignWorkersToGroup must run exactly once under 20 concurrent taps", 1, assignGroupCalls.get())
        assertFalse(wgVm.uiState.value.isBusy)

        // 2h. Hammer removeWorkerFromGroup concurrently (20x)
        (1..20).map { async(Dispatchers.Default) { wgVm.removeWorkerFromGroup(w1.id) } }.awaitAll()
        testScheduler.runCurrent()
        assertTrue(wgVm.uiState.value.isBusy)
        removeGroupGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("removeWorkerFromGroup must run exactly once under 20 concurrent taps", 1, removeGroupCalls.get())
        assertFalse(wgVm.uiState.value.isBusy)
    }

    // =========================================================================
    // 3. RAPID MULTI-FARM SWITCHING & LISTENER LEAK STRESS (25+ CYCLES)
    // =========================================================================

    @Test
    fun rapidMultiFarmSwitching_26Cycles_zeroListenerLeaksAndZeroCrossFarmBleed() = runTest {
        val farmAId = "farm-alpha"
        val farmBId = "farm-beta"
        val user = AuthUser("uid-owner", "Son", "son@example.com")
        val today = LocalDate.now()

        val farmA = Farm(farmAId, "Alpha Farm", user.uid, DayOfWeek.SATURDAY, 1_000L)
        val farmB = Farm(farmBId, "Beta Farm", "uid-other", DayOfWeek.SATURDAY, 2_000L)
        val gA = Group("g-a", farmAId, "Alpha Group", GroupColor.VIOLET)
        val gB = Group("g-b", farmBId, "Beta Group", GroupColor.TEAL)
        val wA = Worker("w-a", farmAId, "Murugan-A", Gender.MAN, gA.id, 60_000L, photoVersion = 1)
        val wB = Worker("w-b", farmBId, "Karthik-B", Gender.MAN, gB.id, 70_000L, photoVersion = 1)
        val attA = Attendance(farmAId, wA.id, today, mapOf(user.uid to MemberMark(AttendanceMark.PRESENT, 1_000L)))
        val attB = Attendance(farmBId, wB.id, today, mapOf("uid-other" to MemberMark(AttendanceMark.HALF, 2_000L)))
        val moneyA = MoneyEntry("m-a", farmAId, wA.id, today, MoneyType.EXTRA, 10_000L, MoneyReason.BONUS, null, user.uid, 1_000L)
        val moneyB = MoneyEntry("m-b", farmBId, wB.id, today, MoneyType.ADVANCE, 20_000L, MoneyReason.MEDICAL, null, "uid-other", 2_000L)

        val activeListeners = ConcurrentHashMap<String, AtomicInteger>()
        fun <T> trackedFlow(key: String, value: T): Flow<T> = callbackFlow {
            activeListeners.computeIfAbsent(key) { AtomicInteger(0) }.incrementAndGet()
            trySend(value)
            awaitClose {
                activeListeners[key]?.decrementAndGet()
            }
        }

        val authRepo = object : AuthRepository {
            override val currentUser: StateFlow<AuthUser?> = MutableStateFlow(user)
            override suspend fun signInWithGoogle(activityContext: android.content.Context) = Result.success(user)
            override suspend fun signOut() {}
        }
        val memberships = listOf(
            FarmMembership(farmAId, farmA.name, MemberRole.OWNER, 1_000L),
            FarmMembership(farmBId, farmB.name, MemberRole.MEMBER, 2_000L),
        )
        val farmRepo = object : FarmRepository by FakeFarmRepository() {
            override fun observeMemberships(uid: String) = trackedFlow("memberships:$uid", memberships)
            override fun observeFarm(farmId: String) = trackedFlow("farm:$farmId", if (farmId == farmAId) farmA else farmB)
            override fun observeMembers(farmId: String) = trackedFlow(
                "members:$farmId",
                if (farmId == farmAId) {
                    listOf(Member(user.uid, farmAId, "Son", MemberRole.OWNER, 1_000L))
                } else {
                    listOf(
                        Member("uid-other", farmBId, "Uncle", MemberRole.OWNER, 1_000L),
                        Member(user.uid, farmBId, "Son", MemberRole.MEMBER, 2_000L),
                    )
                },
            )
            override fun observeGroups(farmId: String) = trackedFlow("groups:$farmId", if (farmId == farmAId) listOf(gA) else listOf(gB))
            override fun observeWorkers(farmId: String) = trackedFlow("workers:$farmId", if (farmId == farmAId) listOf(wA) else listOf(wB))
            override fun observeWorkerWageHistory(farmId: String) = trackedFlow("wages:$farmId", emptyList<WorkerWageHistory>())
            override fun observeWorkerGroupHistory(farmId: String) = trackedFlow("ghist:$farmId", emptyList<WorkerGroupHistory>())
        }
        val attRepo = object : AttendanceRepository by FakeAttendanceRepository() {
            override fun observeAttendanceWindow(farmId: String, windowStart: LocalDate) =
                trackedFlow("att:$farmId", if (farmId == farmAId) listOf(attA) else listOf(attB))
            override suspend fun fetchAllAttendance(farmId: String) =
                Result.success(if (farmId == farmAId) listOf(attA) else listOf(attB))
        }
        val moneyRepo = object : MoneyAndSettlementRepository by FakeMoneyAndSettlementRepository() {
            override fun observeMoneyWindow(farmId: String, windowStart: LocalDate) =
                trackedFlow("money:$farmId", if (farmId == farmAId) listOf(moneyA) else listOf(moneyB))
            override fun observeSettlementsWindow(farmId: String, windowStart: LocalDate) =
                trackedFlow("set:$farmId", emptyList<Settlement>())
            override suspend fun fetchAllMoneyEntries(farmId: String) =
                Result.success(if (farmId == farmAId) listOf(moneyA) else listOf(moneyB))
            override suspend fun fetchAllSettlements(farmId: String) = Result.success(emptyList<Settlement>())
        }

        val cachedPhotosFlow = MutableStateFlow(
            mapOf(
                wA.id to File("w-a_v1.webp"),
                wB.id to File("w-b_v1.webp"),
            ),
        )
        val photoRepo = object : WorkerPhotoRepository by FakeWorkerPhotoRepository() {
            override val cachedPhotos: StateFlow<Map<String, File>> = cachedPhotosFlow.asStateFlow()
            override suspend fun syncWorkerPhotos(farmId: String, workers: List<Worker>) {
                // Re-emit combined cache map to simulate concurrent cached photo updates during rapid switches
                cachedPhotosFlow.value = mapOf(
                    wA.id to File("w-a_v1.webp"),
                    wB.id to File("w-b_v1.webp"),
                )
            }
        }

        val preferredFarmFlow = MutableStateFlow<String?>(farmAId)
        val storeScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val undoManager = UndoManager()
        val store = FarmSessionStore(
            authRepository = authRepo,
            farmRepository = farmRepo,
            attendanceRepository = attRepo,
            moneyAndSettlementRepository = moneyRepo,
            workerPhotoRepository = photoRepo,
            activeFarmIdFlow = preferredFarmFlow,
            setPreferredFarmId = { preferredFarmFlow.value = it },
            syncStatusFlow = MutableStateFlow(SyncStatus.Synced(emptyList(), null)),
            clearAllSourcesAction = {},
            clearFarmSourcesAction = {},
            demoSandbox = DemoSandbox(),
            undoManager = undoManager,
            scope = storeScope,
            enableMidnightTicker = false,
        )

        val homeVm = HomeViewModel(store)
        backgroundScope.launch { homeVm.uiState.collect {} }
        val attVm = DailyAttendanceViewModel(store, attRepo, undoManager)
        val moneyVm = MoneyViewModel(store, moneyRepo, undoManager)
        val payVm = WeeklyPayViewModel(store, farmRepo, attRepo, moneyRepo)
        val regVm = WeekRegisterViewModel(store, attRepo)
        val wgVm = WorkersGroupsViewModel(store, farmRepo, moneyRepo, photoRepo, undoManager)
        val summaryVm = FarmSummaryViewModel(store, attRepo, moneyRepo)
        val profileVm = WorkerProfileViewModel(store, farmRepo, attRepo, moneyRepo, photoRepo)
        profileVm.initialize(wA.id, SummaryPeriod.ALL_TIME.name)
        advanceUntilIdle()

        assertEquals(farmAId, store.state.value.activeFarmId)
        assertEquals(listOf(wA.id), store.state.value.workers.map { it.id })
        assertEquals(setOf(wA.id), store.state.value.photoFiles.keys)

        // Rapidly switch A <-> B for 26 cycles (ending on Farm B), dirtying transient drafts on every cycle
        for (cycle in 1..26) {
            val targetFarm = if (cycle % 2 == 1) farmBId else farmAId
            if (cycle % 2 == 1) {
                attVm.tapWorker(wA.id)
                moneyVm.selectWorker(wA.id)
                moneyVm.onQuickAmount(150)
                wgVm.updateSearch("Mur")
                summaryVm.selectPeriod(SummaryPeriod.ALL_TIME)
            }
            store.switchFarm(targetFarm)
            // Only advance halfway on some cycles to simulate ultra-rapid mid-flight switching
            if (cycle % 3 == 0) {
                testScheduler.runCurrent()
            } else {
                advanceUntilIdle()
            }
        }
        // End explicitly on Farm B and let all coroutines settle
        store.switchFarm(farmBId)
        advanceUntilIdle()

        val finalState = store.state.value
        assertEquals(farmBId, finalState.activeFarmId)
        assertEquals("Beta Farm", finalState.farm?.name)
        assertFalse("Must be MEMBER on Beta Farm (no Owner privilege bleed)", finalState.isOwner)

        // Zero records or photos from Farm A may appear under Farm B
        assertEquals(listOf(wB.id), finalState.workers.map { it.id })
        assertEquals(listOf(gB.id), finalState.groups.map { it.id })
        assertEquals(listOf(attB.id), finalState.attendanceWindow.map { it.id })
        assertEquals(listOf(moneyB.id), finalState.moneyWindow.map { it.id })
        assertEquals(setOf(wB.id), finalState.photoFiles.keys)
        assertFalse("Farm A photo must NOT bleed into Farm B", wA.id in finalState.photoFiles)

        // Verify ALL Farm A listeners were cleanly cancelled (0 active listeners for Farm A)
        val farmAListeners = activeListeners.filterKeys { it.endsWith(":$farmAId") }.values.sumOf { it.get() }
        val farmBListeners = activeListeners.filterKeys { it.endsWith(":$farmBId") }.values.sumOf { it.get() }
        assertEquals("Farm A must have 0 leaked listeners after 26 switches", 0, farmAListeners)
        assertEquals("Farm B must have exactly 9 active subcollection/farm listeners", 9, farmBListeners)
        assertEquals("Memberships listener must remain 1 (no duplicate registrations)", 1, activeListeners["memberships:${user.uid}"]?.get())

        // Verify all ViewModels reset transient drafts/filters and show ONLY Farm B data
        assertEquals(farmBId, homeVm.uiState.value.activeFarmId)
        assertEquals(listOf(wB.id), attVm.uiState.value.tiles.map { it.worker.id })
        assertNull(moneyVm.uiState.value.selectedWorker)
        assertEquals("", moneyVm.uiState.value.amountDigits)
        assertEquals(listOf(wB.id), payVm.uiState.value.sections.flatMap { it.workers }.map { it.worker.id })
        assertEquals(listOf(wB.id), regVm.uiState.value.sections.flatMap { it.rows }.map { it.workerId })
        assertEquals("", wgVm.uiState.value.searchQuery)
        assertFalse(wgVm.uiState.value.isOwner)
        assertEquals("Beta Farm", summaryVm.uiState.value.farmName)
        assertEquals(SummaryPeriod.THIS_WEEK, summaryVm.uiState.value.period)
        assertEquals(listOf(wB.id), summaryVm.uiState.value.summary.workerSummaries.map { it.worker.id })
        assertNull("Worker A profile must clear on Farm B", profileVm.uiState.value.summary)
        assertEquals(WorkerProfileTab.ATTENDANCE, profileVm.uiState.value.selectedTab)

        storeScope.cancel()
        advanceUntilIdle()
        // After scope teardown, ALL listeners including Farm B and memberships must be 0
        val totalRemaining = activeListeners.values.sumOf { it.get() }
        assertEquals("All listeners must release on scope cancel", 0, totalRemaining)
    }

    // =========================================================================
    // 4. BOUNDARY & RESILIENCE STRESS
    // =========================================================================

    @Test
    fun boundaryAndResilienceStress_emptyFarm_limits_inactiveWithMoney_midnightRollover_optionalGroup() = runTest {
        val today = Fixtures.SAT // 2026-06-13 (Saturday)
        val farm = Farm(Fixtures.FARM, "Empty Farm", Fixtures.AMMA, DayOfWeek.SATURDAY, 1_000L)

        // 4a. Empty farm (0 workers, 0 groups)
        val emptySession = FakeSessionSource(
            FarmSessionState(
                authUser = AuthUser(Fixtures.AMMA, "Amma", null),
                membershipsLoaded = true,
                memberships = listOf(FarmMembership(Fixtures.FARM, farm.name, MemberRole.OWNER, 1_000L)),
                activeFarmId = Fixtures.FARM,
                farm = farm,
                members = listOf(Member(Fixtures.AMMA, Fixtures.FARM, "Amma", MemberRole.OWNER, 1_000L)),
                groups = emptyList(),
                workers = emptyList(),
                today = today,
            ),
        )
        val emptyAttRepo = FakeAttendanceRepository()
        val emptyMoneyRepo = FakeMoneyAndSettlementRepository()
        val emptyFarmRepo = FakeFarmRepository()
        val emptyPhotoRepo = FakeWorkerPhotoRepository()
        val undo = UndoManager()

        val homeVm = HomeViewModel(emptySession)
        backgroundScope.launch { homeVm.uiState.collect {} }
        val attVm = DailyAttendanceViewModel(emptySession, emptyAttRepo, undo)
        val moneyVm = MoneyViewModel(emptySession, emptyMoneyRepo, undo)
        val payVm = WeeklyPayViewModel(emptySession, emptyFarmRepo, emptyAttRepo, emptyMoneyRepo)
        val regVm = WeekRegisterViewModel(emptySession, emptyAttRepo)
        val wgVm = WorkersGroupsViewModel(emptySession, emptyFarmRepo, emptyMoneyRepo, emptyPhotoRepo, undo)
        val sumVm = FarmSummaryViewModel(emptySession, emptyAttRepo, emptyMoneyRepo)
        advanceUntilIdle()

        assertEquals(0, homeVm.uiState.value.totalActiveWorkers)
        assertEquals(0L, homeVm.uiState.value.weekSoFarToPayPaise)
        assertTrue(attVm.uiState.value.tiles.isEmpty())
        assertTrue(moneyVm.uiState.value.workers.isEmpty())
        assertTrue(payVm.uiState.value.sections.isEmpty())
        assertTrue(regVm.uiState.value.sections.isEmpty())
        assertTrue(wgVm.uiState.value.activeWorkers.isEmpty())
        assertEquals(0, sumVm.uiState.value.summary.activeWorkerCount)
        assertEquals(0L, sumVm.uiState.value.summary.totalWagesEarnedPaise)

        // 4b. ₹0 / ₹99,999 limits & negative/extreme paise rejection
        assertNull(RupeeFormatter.rupeesDigitsToPaise(""))
        assertNull(RupeeFormatter.rupeesDigitsToPaise("-100"))
        assertNull(RupeeFormatter.rupeesDigitsToPaise("9999999999999999999999"))
        assertEquals(9_999_900L, RupeeFormatter.rupeesDigitsToPaise("99999"))
        assertTrue(RupeeFormatter.format(Long.MIN_VALUE).startsWith("-₹"))

        var threwOnNegRound = false
        try {
            PayCalculator.roundHalfUpToRupee(-1L)
        } catch (_: IllegalArgumentException) {
            threwOnNegRound = true
        }
        assertTrue("roundHalfUpToRupee must reject negative paise", threwOnNegRound)

        // Negative or zero dailyWagePaise rejected by WageResolver
        val badWageWorker = Worker("w-bad", Fixtures.FARM, "Bad", Gender.MAN, null, dailyWagePaise = -500L)
        assertNull(WageResolver(emptyList()).dayWagePaise(badWageWorker, today))

        // MoneyViewModel rejects ₹0, leading zero, >5 digits, accepts exact ₹99,999
        assertFalse(moneyVm.onDigit(0))
        assertEquals("", moneyVm.uiState.value.amountDigits)
        moneyVm.onQuickAmount(99_999)
        assertEquals(9_999_900L, moneyVm.uiState.value.amountPaise)
        assertFalse(moneyVm.onDigit(9))
        assertEquals(R.string.money_err_max, moneyVm.uiState.value.errorRes)

        // Extreme wage edits rejected (0, negative, >₹99,999)
        wgVm.setWorkerDailyWage("w1", 0L, today)
        wgVm.setWorkerDailyWage("w1", -100L, today)
        wgVm.setWorkerDailyWage("w1", 100_000L, today)
        advanceUntilIdle()
        assertTrue("Invalid wages must not reach repository", emptyFarmRepo.wageEdits.isEmpty())

        // 4c. Worker creation with groupId = null vs groupId != null
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.TEAL)
        emptySession.state.value = emptySession.state.value.copy(groups = listOf(group))
        advanceUntilIdle()

        // Create ungrouped worker (groupId = null)
        wgVm.startAddWorkerWizard()
        wgVm.wizardNext()
        wgVm.wizardUpdateName("Ungrouped Raju")
        repeat(3) { wgVm.wizardNext() }
        wgVm.wizardSelectGroup(null)
        wgVm.wizardUpdateWage("500")
        wgVm.wizardSaveWorker()
        advanceUntilIdle()

        // Create grouped worker (groupId != null)
        wgVm.startAddWorkerWizard()
        wgVm.wizardNext()
        wgVm.wizardUpdateName("Grouped Velu")
        repeat(3) { wgVm.wizardNext() }
        wgVm.wizardSelectGroup(group.id)
        wgVm.wizardUpdateWage("500")
        wgVm.wizardSaveWorker()
        advanceUntilIdle()

        assertEquals(2, emptyFarmRepo.addedWorkers.size)
        assertNull(emptyFarmRepo.addedWorkers[0].groupId)
        assertEquals(group.id, emptyFarmRepo.addedWorkers[1].groupId)
        assertEquals(50_000L, emptyFarmRepo.addedWorkers[0].dailyWagePaise)
        assertEquals(50_000L, emptyFarmRepo.addedWorkers[1].dailyWagePaise)

        // 4d. Inactive ("Not coming") worker with unsettled money entries
        val inactiveWorker = Worker(
            id = "w-inactive",
            farmId = Fixtures.FARM,
            name = "Old Mani",
            gender = Gender.MAN,
            groupId = null,
            dailyWagePaise = 50_000L,
            status = WorkerStatus.NOT_COMING,
        )
        val activeWorker = Worker(
            id = "w-active",
            farmId = Fixtures.FARM,
            name = "Active Kumar",
            gender = Gender.MAN,
            groupId = group.id,
            dailyWagePaise = 60_000L,
            status = WorkerStatus.ACTIVE,
        )
        val inactiveExtra = MoneyEntry(
            id = "m-inactive-1",
            farmId = Fixtures.FARM,
            workerId = inactiveWorker.id,
            date = Fixtures.FRI,
            type = MoneyType.EXTRA,
            amountPaise = 30_000L,
            reason = MoneyReason.BONUS,
            note = "Pending bonus",
            addedByUid = Fixtures.AMMA,
            addedAtEpochMs = 5_000L,
        )
        val activeAtt = Attendance(
            Fixtures.FARM,
            activeWorker.id,
            Fixtures.FRI,
            mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)),
        )
        val inactiveOldAtt = Attendance(
            Fixtures.FARM,
            inactiveWorker.id,
            Fixtures.FRI,
            mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)),
        )
        emptySession.state.value = emptySession.state.value.copy(
            workers = listOf(activeWorker, inactiveWorker),
            attendanceWindow = listOf(activeAtt, inactiveOldAtt),
            moneyWindow = listOf(inactiveExtra),
        )
        advanceUntilIdle()

        // Excluded from Daily Attendance tiles and LastWorkingDaySelector, INCLUDED in Weekly Pay & Farm Summary!
        assertEquals(listOf(activeWorker.id), attVm.uiState.value.tiles.map { it.worker.id })
        val lwd = LastWorkingDaySelector.select(
            today = Fixtures.SAT,
            effectiveMarks = mapOf(Fixtures.FRI to mapOf(activeWorker.id to AttendanceMark.PRESENT, inactiveWorker.id to AttendanceMark.PRESENT)),
            activeWorkerIds = setOf(activeWorker.id),
        )
        assertNotNull(lwd)
        assertFalse("Inactive worker must be excluded from Same as yesterday", inactiveWorker.id in lwd!!.marks)

        val payWorkers = payVm.uiState.value.sections.flatMap { it.workers }
        val inactivePayItem = payWorkers.firstOrNull { it.worker.id == inactiveWorker.id }
        assertNotNull("Inactive worker with unsettled money/attendance MUST appear in Weekly Pay", inactivePayItem)
        assertEquals(80_000L, inactivePayItem!!.breakdown.toPayPaise) // ₹500 wage + ₹300 extra

        // Extreme final amount adjustment rejected safely
        payVm.setFinalAmount(inactiveWorker.id, -100L)
        payVm.setFinalAmount(inactiveWorker.id, Long.MAX_VALUE)
        assertEquals(80_000L, payVm.uiState.value.sections.flatMap { it.workers }.first { it.worker.id == inactiveWorker.id }.breakdown.toPayPaise)

        // 4e. Midnight rollover:
        // First verify Saturday 23:59 -> Sunday 00:01 (crosses BOTH day and week boundary!)
        attVm.initialize(null, false)
        moneyVm.initialize(null, null)
        advanceUntilIdle()
        val tomorrow = Fixtures.SAT.plusDays(1) // Sunday -> new week starts!
        emptySession.refreshToday(tomorrow)
        advanceUntilIdle()

        assertEquals(tomorrow, homeVm.uiState.value.today)
        assertEquals(tomorrow, attVm.uiState.value.today)
        assertEquals(tomorrow, attVm.uiState.value.selectedDate)
        assertEquals(tomorrow, moneyVm.uiState.value.today)
        assertEquals(tomorrow, moneyVm.uiState.value.selectedDate)
        assertEquals(tomorrow, payVm.uiState.value.week.start)
        assertEquals(tomorrow, regVm.uiState.value.week.start)
        assertEquals(tomorrow, sumVm.uiState.value.today)

        // Also verify mid-week midnight rollover (Sunday 23:59 -> Monday 00:01) auto-advances selectedDate!
        val monday = tomorrow.plusDays(1)
        emptySession.refreshToday(monday)
        advanceUntilIdle()
        assertEquals(monday, homeVm.uiState.value.today)
        assertEquals(monday, attVm.uiState.value.selectedDate)
        assertEquals(monday, moneyVm.uiState.value.selectedDate)
    }

    // =========================================================================
    // 5. SIGN-OUT -> SIGN-IN FARM RESTORATION & BACKWARD COMPATIBILITY
    // =========================================================================

    @Test
    fun signOutAndSignBackIn_restoresAllFarmsAndSubcollectionsIdentically() = runTest {
        val user = AuthUser("uid-owner-live", "Appa", "appa@example.com")
        val authUserFlow = MutableStateFlow<AuthUser?>(user)
        val preferredFarmFlow = MutableStateFlow<String?>("farm-live-1")

        val farm1 = Farm("farm-live-1", "Pudur Farm", user.uid, DayOfWeek.SATURDAY, 1_000L)
        val farm2 = Farm("farm-live-2", "River Plot", "uid-brother", DayOfWeek.SATURDAY, 2_000L)
        val memberships = listOf(
            FarmMembership(farm1.id, farm1.name, MemberRole.OWNER, 1_000L),
            FarmMembership(farm2.id, farm2.name, MemberRole.MEMBER, 2_000L),
        )
        val g1 = Group("g-live-1", farm1.id, "Paddy", GroupColor.TEAL, active = true)
        val w1 = Worker("w-live-1", farm1.id, "Murugan", Gender.MAN, g1.id, 60_000L)
        val wage1 = WorkerWageHistory(WorkerWageHistory.newId(w1.id, Fixtures.SUN, 1_765_000_000_000L), farm1.id, w1.id, 60_000L, Fixtures.SUN)
        val att1 = Attendance(farm1.id, w1.id, Fixtures.FRI, mapOf(user.uid to MemberMark(AttendanceMark.PRESENT, 5_000L)))
        val money1 = MoneyEntry("m-live-1", farm1.id, w1.id, Fixtures.FRI, MoneyType.ADVANCE, 10_000L, null, null, user.uid, 6_000L)
        val settlement1 = Settlement(
            farmId = farm1.id,
            workerId = w1.id,
            weekStart = Fixtures.SUN.minusDays(7),
            weekEnd = Fixtures.SUN.minusDays(1),
            wagesPaise = 300_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 300_000L,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
            paidByUid = user.uid,
            paidAtEpochMs = 4_000L,
        )

        val authRepo = object : AuthRepository {
            override val currentUser: StateFlow<AuthUser?> = authUserFlow.asStateFlow()
            override suspend fun signInWithGoogle(activityContext: android.content.Context) = Result.success(user)
            override suspend fun signOut() {
                preferredFarmFlow.value = null
                authUserFlow.value = null
            }
        }
        val farmRepo = object : FarmRepository by FakeFarmRepository() {
            override fun observeMemberships(uid: String) = flowOf(if (uid == user.uid) memberships else emptyList())
            override fun observeFarm(farmId: String) = flowOf(if (farmId == farm1.id) farm1 else farm2)
            override fun observeMembers(farmId: String) = flowOf(listOf(Member(user.uid, farmId, user.displayName, MemberRole.OWNER, 1_000L)))
            override fun observeGroups(farmId: String) = flowOf(if (farmId == farm1.id) listOf(g1) else emptyList())
            override fun observeWorkers(farmId: String) = flowOf(if (farmId == farm1.id) listOf(w1) else emptyList())
            override fun observeWorkerWageHistory(farmId: String) = flowOf(if (farmId == farm1.id) listOf(wage1) else emptyList())
            override fun observeWorkerGroupHistory(farmId: String) = flowOf(emptyList<WorkerGroupHistory>())
        }
        val attRepo = object : AttendanceRepository by FakeAttendanceRepository() {
            override fun observeAttendanceWindow(farmId: String, windowStart: LocalDate) =
                flowOf(if (farmId == farm1.id) listOf(att1) else emptyList())
        }
        val moneyRepo = object : MoneyAndSettlementRepository by FakeMoneyAndSettlementRepository() {
            override fun observeMoneyWindow(farmId: String, windowStart: LocalDate) =
                flowOf(if (farmId == farm1.id) listOf(money1) else emptyList())
            override fun observeSettlementsWindow(farmId: String, windowStart: LocalDate) =
                flowOf(if (farmId == farm1.id) listOf(settlement1) else emptyList())
        }

        val storeScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val store = FarmSessionStore(
            authRepository = authRepo,
            farmRepository = farmRepo,
            attendanceRepository = attRepo,
            moneyAndSettlementRepository = moneyRepo,
            workerPhotoRepository = FakeWorkerPhotoRepository(),
            activeFarmIdFlow = preferredFarmFlow,
            setPreferredFarmId = { preferredFarmFlow.value = it },
            syncStatusFlow = MutableStateFlow(SyncStatus.Synced(emptyList(), null)),
            clearAllSourcesAction = {},
            clearFarmSourcesAction = {},
            demoSandbox = DemoSandbox(),
            undoManager = UndoManager(),
            scope = storeScope,
            enableMidnightTicker = false,
        )
        advanceUntilIdle()
        assertEquals(farm1.id, store.state.value.activeFarmId)
        assertEquals(2, store.state.value.memberships.size)
        assertEquals(listOf(w1), store.state.value.workers)

        // Sign out completely (clears activeFarmId & authUser)
        authRepo.signOut()
        advanceUntilIdle()
        assertNull(store.state.value.authUser)
        assertNull(store.state.value.activeFarmId)
        assertTrue(store.state.value.workers.isEmpty())

        // Sign back in with the exact same Google account -> 100% of farms & records restore cleanly!
        authUserFlow.value = user
        advanceUntilIdle()

        val restored = store.state.value
        assertTrue("membershipsLoaded must settle true", restored.membershipsLoaded)
        assertEquals("Both farms must be restored", 2, restored.memberships.size)
        assertEquals("First farm must auto-select instead of getting stuck on Onboarding", farm1.id, restored.activeFarmId)
        assertEquals(farm1, restored.farm)
        assertEquals(listOf(g1), restored.groups)
        assertEquals(listOf(w1), restored.workers)
        assertEquals(listOf(wage1), restored.workerWageHistory)
        assertEquals(listOf(att1), restored.attendanceWindow)
        assertEquals(listOf(money1), restored.moneyWindow)
        assertEquals(listOf(settlement1), restored.settlementsWindow)

        storeScope.cancel()
    }
}
