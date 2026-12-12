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
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.model.WorkerStatus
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
 * Debug-only in-memory interactive demo dataset so all 6 screens can be inspected visually
 * on a phone before configuring Google Sign-In / Firebase Console. Never active in release builds.
 */
@Singleton
class DemoSandbox @Inject constructor() {

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _demoState = MutableStateFlow<FarmSessionState?>(null)
    val demoState: StateFlow<FarmSessionState?> = _demoState.asStateFlow()

    fun enter() {
        if (!BuildConfig.DEBUG) return
        _demoState.value = buildInitialDemoState()
        _isActive.value = true
    }

    fun exit() {
        _isActive.value = false
        _demoState.value = null
    }

    fun updateState(transform: (FarmSessionState) -> FarmSessionState) {
        if (!_isActive.value) return
        _demoState.update { current -> current?.let(transform) }
    }

    fun switchFarm(farmId: String) {
        updateState { current ->
            val target = current.memberships.firstOrNull { it.farmId == farmId } ?: return@updateState current
            current.copy(
                activeFarmId = target.farmId,
                farm = current.farm?.copy(id = target.farmId, name = target.farmName),
            )
        }
    }

    fun updatePhotoFile(workerId: String, file: File) {
        updateState { current ->
            current.copy(photoFiles = current.photoFiles + (workerId to file))
        }
    }

    private fun buildInitialDemoState(): FarmSessionState {
        val today = LocalDate.now()
        val week = WeekPeriodCalculator.defaultPeriodContaining(today, DayOfWeek.SATURDAY)
        val prevWeek = WeekPeriodCalculator.shift(week, -1L, DayOfWeek.SATURDAY)
        val now = System.currentTimeMillis()

        val farmId = "demo-farm-1"
        val farm2Id = "demo-farm-2"
        val ammaUid = "demo-amma"
        val appaUid = "demo-appa"
        val selvamUid = "demo-selvam"

        val farm = Farm(
            id = farmId,
            name = "Our Farm",
            ownerUid = ammaUid,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = now - 30L * 86_400_000L,
        )
        val memberships = listOf(
            FarmMembership(farmId, "Our Farm", MemberRole.OWNER, now - 30L * 86_400_000L),
            FarmMembership(farm2Id, "East Garden", MemberRole.OWNER, now - 10L * 86_400_000L),
        )
        val members = listOf(
            Member(ammaUid, farmId, "Amma", MemberRole.OWNER, now - 30L * 86_400_000L, now - 60_000L),
            Member(appaUid, farmId, "Appa", MemberRole.MEMBER, now - 25L * 86_400_000L, now - 5 * 60_000L),
            Member(selvamUid, farmId, "Selvam", MemberRole.MEMBER, now - 20L * 86_400_000L, now - 18 * 60_000L),
        )

        val gPudur = Group("grp-pudur", farmId, "Pudur Group", GroupColor.VIOLET, active = true)
        val gKovil = Group("grp-kovil", farmId, "Kovil Group", GroupColor.TEAL, active = true)

        val validStart = week.start.minusDays(30)
        // Every worker has their own daily wage (Selvi's odd ₹451 keeps exact half-day paise).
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

        // Append-only wage history: one starting row each; Kannan got a raise mid-week (₹650 -> ₹700),
        // which Weekly Pay shows as two split wage lines.
        val kannanRaise = week.start.plusDays(3)
        val wageHistory = workers.map { w ->
            val start = if (w.id == kannan.id) 65_000L else w.dailyWagePaise
            WorkerWageHistory("wh-${w.id}-0", farmId, w.id, start, validStart)
        } + WorkerWageHistory("wh-${kannan.id}-1", farmId, kannan.id, 70_000L, kannanRaise)

        val pastDaysInWeek = week.days.filter { !it.isAfter(today) }
        val attendance = mutableListOf<Attendance>()
        val yesterday = today.minusDays(1)

        // Seed realistic marks for days up to today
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
                // Live conflict on Velu so user can inspect orange Conflict Banner + Conflict Card!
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

        // Also seed yesterday if today is Sunday so "Same as [last working day]" is active
        if (pastDaysInWeek.size <= 1) {
            val prevSat = today.minusDays(1)
            listOf(murugan, lakshmi, velu, ponnan, kannan, muthu).forEach { w ->
                attendance += Attendance(
                    farmId, w.id, prevSat,
                    mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, now - 86_400_000L)),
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
                addedAtEpochMs = now - 10 * 60_000L, // Triggers 1h duplicate prompt if user adds ₹150 Extra for Murugan!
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
        )

        // Prior week settlement carrying ₹350 advance on Kannan (so Owner "Write off" can be tested on Weekly Pay!)
        val settlements = listOf(
            Settlement(
                farmId = farmId,
                workerId = kannan.id,
                weekStart = prevWeek.start,
                weekEnd = prevWeek.end,
                wagesPaise = 70_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 105_000L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 0L,
                carriedOutPaise = 35_000L,
                status = SettlementStatus.PAID,
                paidByUid = ammaUid,
                paidAtEpochMs = now - 7L * 86_400_000L,
            ),
        )

        return FarmSessionState(
            authUser = AuthUser(ammaUid, "Amma", "demo@naaledu.local"),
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

    fun applyMarks(
        farmId: String,
        date: LocalDate,
        uid: String,
        marksByWorker: Map<String, AttendanceMark>,
        nowEpochMs: Long,
    ) {
        updateState { current ->
            val byId = current.attendanceWindow.associateBy { it.id }.toMutableMap()
            for ((workerId, mark) in marksByWorker) {
                val id = Attendance.docId(date, workerId)
                val existing = byId[id] ?: Attendance(farmId, workerId, date)
                byId[id] = ConflictResolver.withMemberMark(existing, uid, mark, nowEpochMs)
            }
            current.copy(attendanceWindow = byId.values.toList())
        }
    }
}
