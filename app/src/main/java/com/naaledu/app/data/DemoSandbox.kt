package com.naaledu.app.data

import com.naaledu.app.BuildConfig
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.WeekPeriodCalculator
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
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
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug-only in-memory interactive demo dataset with TWO complete, isolated multi-week farms:
 * - **Therku Thotam** (Amma = OWNER): 2 groups + ungrouped worker + inactive worker, multi-week
 *   history (this week, last week, prior month), Kannan's mid-week wage raise, live conflict on Velu,
 *   PAID + VOIDED settlements, and carried-out advance.
 * - **Vadakku Thotam** (Amma = MEMBER, Senthil = OWNER): completely distinct workers, groups,
 *   attendance, money entries, and settlements so two-farm switching & mixed-role UX can be verified
 *   end-to-end offline without touching live Firestore.
 *
 * Never active in release builds (`BuildConfig.DEBUG == false`).
 */
@Singleton
class DemoSandbox @Inject constructor() {

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _demoState = MutableStateFlow<FarmSessionState?>(null)
    val demoState: StateFlow<FarmSessionState?> = _demoState.asStateFlow()

    // Per-farm isolated state so switching Therku Thotam <-> Vadakku Thotam keeps edits completely separate.
    private val farmsById: MutableMap<String, FarmSessionState> = mutableMapOf()
    private var allMemberships: List<FarmMembership> = emptyList()

    fun enter() {
        if (!BuildConfig.DEBUG) return
        val initial = buildInitialDemoFarms()
        farmsById.clear()
        farmsById.putAll(initial.farms)
        allMemberships = initial.memberships
        _demoState.value = initial.farms[initial.defaultFarmId]
        _isActive.value = true
    }

    fun exit() {
        _isActive.value = false
        _demoState.value = null
        farmsById.clear()
        allMemberships = emptyList()
    }

    fun updateState(transform: (FarmSessionState) -> FarmSessionState) {
        if (!_isActive.value) return
        _demoState.update { current ->
            val updated = current?.let(transform) ?: return@update null
            val id = updated.activeFarmId
            if (id != null) {
                farmsById[id] = updated.copy(memberships = allMemberships)
            }
            updated.copy(memberships = allMemberships)
        }
    }

    fun switchFarm(farmId: String) {
        if (!_isActive.value) return
        val target = farmsById[farmId] ?: return
        _demoState.value = target.copy(memberships = allMemberships)
    }

    fun addDemoFarm(farmName: String, ownerDisplayName: String): Farm {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val farmId = "demo-farm-${now}"
        val uid = _demoState.value?.authUser?.uid ?: DEMO_AMMA_UID
        val farm = Farm(
            id = farmId,
            name = farmName.trim(),
            ownerUid = uid,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = now,
        )
        val membership = FarmMembership(
            farmId = farmId,
            farmName = farm.name,
            role = MemberRole.OWNER,
            joinedAtEpochMs = now,
        )
        allMemberships = allMemberships + membership
        val ownerMember = Member(
            uid = uid,
            farmId = farmId,
            displayName = ownerDisplayName.trim(),
            role = MemberRole.OWNER,
            joinedAtEpochMs = now,
            lastSyncAtEpochMs = now,
        )
        val newFarmState = FarmSessionState(
            authUser = _demoState.value?.authUser ?: AuthUser(uid, ownerDisplayName.trim(), "demo@naaledu.local"),
            membershipsLoaded = true,
            memberships = allMemberships,
            activeFarmId = farmId,
            farm = farm,
            members = listOf(ownerMember),
            groups = emptyList(),
            workers = emptyList(),
            workerWageHistory = emptyList(),
            workerGroupHistory = emptyList(),
            attendanceWindow = emptyList(),
            moneyWindow = emptyList(),
            settlementsWindow = emptyList(),
            photoFiles = emptyMap(),
            syncStatus = SyncStatus.Synced(emptyList(), now),
            today = today,
            accessRevokedNotice = false,
        )
        farmsById[farmId] = newFarmState
        // Keep existing farms' membership list updated
        farmsById.keys.forEach { key ->
            farmsById[key]?.let { farmsById[key] = it.copy(memberships = allMemberships) }
        }
        _demoState.value = newFarmState
        return farm
    }

    fun updatePhotoFile(workerId: String, file: File) {
        updateState { current ->
            current.copy(photoFiles = current.photoFiles + (workerId to file))
        }
    }

    fun allAttendanceFor(farmId: String): List<Attendance> =
        farmsById[farmId]?.attendanceWindow.orEmpty()

    fun allMoneyFor(farmId: String): List<MoneyEntry> =
        farmsById[farmId]?.moneyWindow.orEmpty()

    fun allSettlementsFor(farmId: String): List<Settlement> =
        farmsById[farmId]?.settlementsWindow.orEmpty()

    fun applyMarks(
        farmId: String,
        date: LocalDate,
        uid: String,
        marksByWorker: Map<String, AttendanceMark>,
        nowEpochMs: Long,
    ) {
        updateState { current ->
            if (current.activeFarmId != farmId) return@updateState current
            val byId = current.attendanceWindow.associateBy { it.id }.toMutableMap()
            for ((workerId, mark) in marksByWorker) {
                val id = Attendance.docId(date, workerId)
                val existing = byId[id] ?: Attendance(farmId, workerId, date)
                byId[id] = ConflictResolver.withMemberMark(existing, uid, mark, nowEpochMs)
            }
            current.copy(attendanceWindow = byId.values.toList())
        }
    }

    private data class InitialDemoBundle(
        val defaultFarmId: String,
        val memberships: List<FarmMembership>,
        val farms: Map<String, FarmSessionState>,
    )

    private fun buildInitialDemoFarms(): InitialDemoBundle {
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val authUser = AuthUser(DEMO_AMMA_UID, "Amma", "demo@naaledu.local")

        val memberships = listOf(
            FarmMembership(FARM_THERKU_ID, "Therku Thotam", MemberRole.OWNER, now - 45L * 86_400_000L),
            FarmMembership(FARM_VADAKKU_ID, "Vadakku Thotam", MemberRole.MEMBER, now - 20L * 86_400_000L),
        )

        val therku = buildTherkuThotam(today, now, authUser, memberships)
        val vadakku = buildVadakkuThotam(today, now, authUser, memberships)
        return InitialDemoBundle(
            defaultFarmId = FARM_THERKU_ID,
            memberships = memberships,
            farms = mapOf(
                FARM_THERKU_ID to therku,
                FARM_VADAKKU_ID to vadakku,
            ),
        )
    }

    private fun buildTherkuThotam(
        today: LocalDate,
        now: Long,
        authUser: AuthUser,
        memberships: List<FarmMembership>,
    ): FarmSessionState {
        val week = WeekPeriodCalculator.defaultPeriodContaining(today, DayOfWeek.SATURDAY)
        val prevWeek = WeekPeriodCalculator.shift(week, -1L, DayOfWeek.SATURDAY)
        val twoWeeksAgo = WeekPeriodCalculator.shift(week, -2L, DayOfWeek.SATURDAY)
        val priorMonthWeek = WeekPeriodCalculator.shift(week, -5L, DayOfWeek.SATURDAY)

        val farmId = FARM_THERKU_ID
        val ammaUid = DEMO_AMMA_UID
        val appaUid = "demo-appa"
        val selvamUid = "demo-selvam"

        val farm = Farm(
            id = farmId,
            name = "Therku Thotam",
            ownerUid = ammaUid,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = now - 45L * 86_400_000L,
        )
        val members = listOf(
            Member(ammaUid, farmId, "Amma", MemberRole.OWNER, now - 45L * 86_400_000L, now - 60_000L),
            Member(appaUid, farmId, "Appa", MemberRole.MEMBER, now - 40L * 86_400_000L, now - 5 * 60_000L),
            Member(selvamUid, farmId, "Selvam", MemberRole.MEMBER, now - 30L * 86_400_000L, now - 18 * 60_000L),
        )

        val gPudur = Group("grp-pudur", farmId, "Pudur Group", GroupColor.VIOLET, active = true)
        val gKovil = Group("grp-kovil", farmId, "Kovil Group", GroupColor.TEAL, active = true)

        val validStart = priorMonthWeek.start.minusDays(7)
        val murugan = Worker("w-murugan", farmId, "Murugan", Gender.MAN, gPudur.id, dailyWagePaise = 60_000L)
        val lakshmi = Worker("w-lakshmi", farmId, "Lakshmi", Gender.WOMAN, gPudur.id, dailyWagePaise = 40_000L)
        val velu = Worker("w-velu", farmId, "Velu", Gender.MAN, gPudur.id, dailyWagePaise = 55_000L)
        val selvi = Worker("w-selvi", farmId, "Selvi", Gender.WOMAN, gPudur.id, dailyWagePaise = 45_100L)
        val ponnan = Worker("w-ponnan", farmId, "Ponnan", Gender.MAN, gKovil.id, dailyWagePaise = 50_000L)
        val kannan = Worker("w-kannan", farmId, "Kannan", Gender.MAN, gKovil.id, dailyWagePaise = 70_000L)
        val kavitha = Worker("w-kavitha", farmId, "Kavitha", Gender.WOMAN, gKovil.id, dailyWagePaise = 45_000L)
        val muthu = Worker("w-muthu", farmId, "Muthu", Gender.MAN, groupId = null, dailyWagePaise = 52_000L)
        val raman = Worker(
            "w-raman", farmId, "Raman", Gender.MAN, gPudur.id,
            dailyWagePaise = 60_000L, status = WorkerStatus.NOT_COMING,
        )
        val workers = listOf(murugan, lakshmi, velu, selvi, ponnan, kannan, kavitha, muthu, raman)
        val history = workers.map { WorkerGroupHistory(it.id, it.groupId, it.gender, validStart) }

        // Append-only wage history: Kannan raised ₹650 -> ₹700 mid-week; Murugan raised ₹550 -> ₹600 last week.
        val kannanRaise = week.start.plusDays(3)
        val muruganRaise = prevWeek.start
        val wageHistory = workers.map { w ->
            val start = when (w.id) {
                kannan.id -> 65_000L
                murugan.id -> 55_000L
                else -> w.dailyWagePaise
            }
            WorkerWageHistory("wh-${w.id}-0", farmId, w.id, start, validStart)
        } + listOf(
            WorkerWageHistory("wh-${murugan.id}-1", farmId, murugan.id, 60_000L, muruganRaise),
            WorkerWageHistory("wh-${kannan.id}-1", farmId, kannan.id, 70_000L, kannanRaise),
        )

        val attendance = mutableListOf<Attendance>()
        val yesterday = today.minusDays(1)
        val pastDaysInWeek = week.days.filter { !it.isAfter(today) }

        // Current week marks (with live conflict on Velu today)
        for (d in pastDaysInWeek) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            val isToday = d == today
            attendance += Attendance(
                farmId, murugan.id, d,
                mapOf(ammaUid to MemberMark(if (isToday) AttendanceMark.HALF else AttendanceMark.PRESENT, now - 3_600_000L)),
            )
            attendance += Attendance(
                farmId, lakshmi.id, d,
                mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)),
            )
            if (isToday) {
                attendance += Attendance(
                    farmId, velu.id, d,
                    mapOf(
                        ammaUid to MemberMark(AttendanceMark.PRESENT, now - 1_800_000L),
                        appaUid to MemberMark(AttendanceMark.HALF, now - 600_000L),
                    ),
                )
            } else {
                attendance += Attendance(
                    farmId, velu.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 7_200_000L)),
                )
            }
            if (!isToday) {
                attendance += Attendance(
                    farmId, selvi.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 7_200_000L)),
                )
            }
            attendance += Attendance(
                farmId, ponnan.id, d,
                mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)),
            )
            attendance += Attendance(
                farmId, kannan.id, d,
                mapOf(ammaUid to MemberMark(if (d == yesterday) AttendanceMark.HALF else AttendanceMark.PRESENT, now - 3_600_000L)),
            )
            if (!isToday) {
                attendance += Attendance(
                    farmId, kavitha.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.HALF, now - 3_600_000L)),
                )
            }
            attendance += Attendance(
                farmId, muthu.id, d,
                mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)),
            )
        }

        // Prior week & older month marks so This Month & All Time summaries show meaningful multi-week history
        for (d in prevWeek.days) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            listOf(murugan, lakshmi, velu, ponnan, muthu).forEach { w ->
                attendance += Attendance(
                    farmId, w.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 8L * 86_400_000L)),
                )
            }
            if (d.dayOfWeek == DayOfWeek.MONDAY || d.dayOfWeek == DayOfWeek.TUESDAY) {
                attendance += Attendance(
                    farmId, kannan.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.HALF, now - 8L * 86_400_000L)),
                )
            }
            if (d.dayOfWeek != DayOfWeek.SATURDAY) {
                attendance += Attendance(
                    farmId, selvi.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 8L * 86_400_000L)),
                )
            }
        }
        // Two weeks ago + prior month (gives All Time distinct totals vs This Month, plus history for Raman)
        for (d in twoWeeksAgo.days) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            listOf(murugan, lakshmi, muthu, raman).forEach { w ->
                attendance += Attendance(
                    farmId, w.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 15L * 86_400_000L)),
                )
            }
        }
        for (d in priorMonthWeek.days.take(5)) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            listOf(murugan, lakshmi, ponnan, kannan, raman).forEach { w ->
                attendance += Attendance(
                    farmId, w.id, d,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 36L * 86_400_000L)),
                )
            }
        }

        val entryDate = pastDaysInWeek.lastOrNull() ?: today
        val money = listOf(
            MoneyEntry(
                id = "demo-m1",
                farmId = farmId,
                workerId = murugan.id,
                date = entryDate,
                type = MoneyType.EXTRA,
                amountPaise = 15_000L,
                reason = MoneyReason.OVERTIME,
                addedByUid = appaUid,
                addedAtEpochMs = now - 10 * 60_000L,
            ),
            MoneyEntry(
                id = "demo-m2",
                farmId = farmId,
                workerId = murugan.id,
                date = entryDate,
                type = MoneyType.CUT,
                amountPaise = 10_000L,
                reason = MoneyReason.CAME_LATE,
                addedByUid = ammaUid,
                addedAtEpochMs = now - 4 * 3_600_000L,
            ),
            MoneyEntry(
                id = "demo-m3",
                farmId = farmId,
                workerId = murugan.id,
                date = pastDaysInWeek.firstOrNull() ?: today,
                type = MoneyType.ADVANCE,
                amountPaise = 100_000L,
                reason = MoneyReason.FAMILY_NEED,
                addedByUid = ammaUid,
                addedAtEpochMs = now - 24 * 3_600_000L,
            ),
            MoneyEntry(
                id = "demo-m4",
                farmId = farmId,
                workerId = kannan.id,
                date = prevWeek.start.plusDays(2),
                type = MoneyType.ADVANCE,
                amountPaise = 100_000L,
                reason = MoneyReason.MEDICAL,
                note = "Clinic",
                addedByUid = ammaUid,
                addedAtEpochMs = now - 9L * 86_400_000L,
            ),
            MoneyEntry(
                id = "demo-m5",
                farmId = farmId,
                workerId = lakshmi.id,
                date = twoWeeksAgo.start.plusDays(3),
                type = MoneyType.EXTRA,
                amountPaise = 20_000L,
                reason = MoneyReason.BONUS,
                addedByUid = ammaUid,
                addedAtEpochMs = now - 16L * 86_400_000L,
            ),
        )

        val settlements = listOf(
            // Prior week settlement carrying ₹350 advance on Kannan (tests Write off on Weekly Pay)
            Settlement(
                farmId = farmId,
                workerId = kannan.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 65_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 100_000L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 0L,
                carriedOutPaise = 35_000L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = murugan.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 360_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 360_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = lakshmi.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 240_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 240_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = muthu.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 312_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 312_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = murugan.id,
                weekStart = twoWeeksAgo.start,
                weekEnd = twoWeeksAgo.end,
                wagesPaise = 330_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 330_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 14L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = raman.id,
                weekStart = priorMonthWeek.start,
                weekEnd = priorMonthWeek.end,
                wagesPaise = 240_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 240_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 35L * 86_400_000L,
            ),
        )

        return FarmSessionState(
            authUser = authUser,
            membershipsLoaded = true,
            memberships = memberships,
            activeFarmId = farmId,
            farm = farm,
            members = members,
            groups = listOf(gPudur, gKovil),
            workers = workers,
            workerWageHistory = wageHistory,
            workerGroupHistory = history,
            attendanceWindow = attendance,
            moneyWindow = money,
            settlementsWindow = settlements,
            photoFiles = emptyMap(),
            syncStatus = SyncStatus.Synced(listOf("Appa", "Selvam"), now - 60_000L),
            today = today,
            accessRevokedNotice = false,
        )
    }

    private fun buildVadakkuThotam(
        today: LocalDate,
        now: Long,
        authUser: AuthUser,
        memberships: List<FarmMembership>,
    ): FarmSessionState {
        val week = WeekPeriodCalculator.defaultPeriodContaining(today, DayOfWeek.SATURDAY)
        val prevWeek = WeekPeriodCalculator.shift(week, -1L, DayOfWeek.SATURDAY)
        val farmId = FARM_VADAKKU_ID
        val senthilUid = "demo-senthil"

        val farm = Farm(
            id = farmId,
            name = "Vadakku Thotam",
            ownerUid = senthilUid,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = now - 20L * 86_400_000L,
        )
        val members = listOf(
            Member(senthilUid, farmId, "Senthil", MemberRole.OWNER, now - 20L * 86_400_000L, now - 2 * 60_000L),
            Member(DEMO_AMMA_UID, farmId, "Amma", MemberRole.MEMBER, now - 20L * 86_400_000L, now - 60_000L),
        )

        val gMarudham = Group("grp-marudham", farmId, "Marudham Group", GroupColor.BRONZE, active = true)
        val gPump = Group("grp-pump", farmId, "East Pump", GroupColor.ORCHID, active = true)

        val validStart = prevWeek.start.minusDays(14)
        val karthik = Worker("v-karthik", farmId, "Karthik", Gender.MAN, gMarudham.id, dailyWagePaise = 58_000L)
        val meena = Worker("v-meena", farmId, "Meena", Gender.WOMAN, gMarudham.id, dailyWagePaise = 42_000L)
        val suresh = Worker("v-suresh", farmId, "Suresh", Gender.MAN, gPump.id, dailyWagePaise = 50_000L)
        val anitha = Worker("v-anitha", farmId, "Anitha", Gender.WOMAN, gPump.id, dailyWagePaise = 44_000L)
        val bala = Worker("v-bala", farmId, "Bala", Gender.MAN, groupId = null, dailyWagePaise = 48_000L)
        val workers = listOf(karthik, meena, suresh, anitha, bala)

        val history = workers.map { WorkerGroupHistory(it.id, it.groupId, it.gender, validStart) }
        val wageHistory = workers.map { w ->
            WorkerWageHistory("wh-${w.id}-0", farmId, w.id, w.dailyWagePaise, validStart)
        }

        val attendance = mutableListOf<Attendance>()
        val pastDaysInWeek = week.days.filter { !it.isAfter(today) }
        for (d in pastDaysInWeek) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            val isToday = d == today
            attendance += Attendance(farmId, karthik.id, d, mapOf(senthilUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)))
            attendance += Attendance(farmId, meena.id, d, mapOf(senthilUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)))
            attendance += Attendance(farmId, suresh.id, d, mapOf(senthilUid to MemberMark(if (isToday) AttendanceMark.HALF else AttendanceMark.PRESENT, now - 3_600_000L)))
            if (!isToday) {
                attendance += Attendance(farmId, anitha.id, d, mapOf(senthilUid to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)))
            }
            attendance += Attendance(farmId, bala.id, d, mapOf(DEMO_AMMA_UID to MemberMark(AttendanceMark.PRESENT, now - 3_600_000L)))
        }
        for (d in prevWeek.days) {
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            listOf(karthik, meena, bala).forEach { w ->
                attendance += Attendance(farmId, w.id, d, mapOf(senthilUid to MemberMark(AttendanceMark.PRESENT, now - 8L * 86_400_000L)))
            }
        }

        val money = listOf(
            MoneyEntry(
                id = "demo-v-m1",
                farmId = farmId,
                workerId = karthik.id,
                date = pastDaysInWeek.lastOrNull() ?: today,
                type = MoneyType.ADVANCE,
                amountPaise = 50_000L,
                reason = MoneyReason.FAMILY_NEED,
                addedByUid = senthilUid,
                addedAtEpochMs = now - 5 * 3_600_000L,
            ),
            MoneyEntry(
                id = "demo-v-m2",
                farmId = farmId,
                workerId = meena.id,
                date = pastDaysInWeek.lastOrNull() ?: today,
                type = MoneyType.EXTRA,
                amountPaise = 10_000L,
                reason = MoneyReason.TEA_FOOD,
                addedByUid = DEMO_AMMA_UID,
                addedAtEpochMs = now - 3 * 3_600_000L,
            ),
        )

        val settlements = listOf(
            Settlement(
                farmId = farmId,
                workerId = karthik.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 348_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 348_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = senthilUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
            Settlement(
                farmId = farmId,
                workerId = meena.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 252_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 252_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
                paidByUid = senthilUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
        )

        return FarmSessionState(
            authUser = authUser,
            membershipsLoaded = true,
            memberships = memberships,
            activeFarmId = farmId,
            farm = farm,
            members = members,
            groups = listOf(gMarudham, gPump),
            workers = workers,
            workerWageHistory = wageHistory,
            workerGroupHistory = history,
            attendanceWindow = attendance,
            moneyWindow = money,
            settlementsWindow = settlements,
            photoFiles = emptyMap(),
            syncStatus = SyncStatus.Synced(listOf("Senthil"), now - 120_000L),
            today = today,
            accessRevokedNotice = false,
        )
    }

    companion object {
        const val DEMO_AMMA_UID = "demo-amma"
        const val FARM_THERKU_ID = "demo-farm-therku"
        const val FARM_VADAKKU_ID = "demo-farm-vadakku"
    }
}
