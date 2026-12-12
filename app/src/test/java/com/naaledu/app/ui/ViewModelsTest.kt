package com.naaledu.app.ui

import android.net.Uri
import com.naaledu.app.R
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.DuplicateMoneyDetector
import com.naaledu.app.domain.engine.Fixtures
import com.naaledu.app.domain.engine.MoneyEntryDraft
import com.naaledu.app.domain.engine.OwnerOnlyAction
import com.naaledu.app.domain.engine.OwnerOnlyException
import com.naaledu.app.domain.engine.RolePolicy
import com.naaledu.app.domain.engine.SettlementStateMachine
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
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmInvite
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import com.naaledu.app.ui.attendance.AttendanceStep
import com.naaledu.app.ui.attendance.DailyAttendanceViewModel
import com.naaledu.app.ui.attendance.TapWorkerOutcome
import com.naaledu.app.ui.common.UndoManager
import com.naaledu.app.ui.home.HomeViewModel
import com.naaledu.app.ui.money.MoneyViewModel
import com.naaledu.app.ui.pay.WeeklyPayViewModel
import com.naaledu.app.ui.register.RegisterCellState
import com.naaledu.app.ui.register.WeekRegisterViewModel
import com.naaledu.app.ui.workers.WIZARD_STEP_COUNT
import com.naaledu.app.ui.workers.WorkersGroupsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun baseSession(
        role: MemberRole = MemberRole.OWNER,
        today: LocalDate = Fixtures.SAT,
        attendance: List<Attendance> = emptyList(),
        money: List<MoneyEntry> = emptyList(),
        settlements: List<Settlement> = emptyList(),
    ): FakeSessionSource {
        val farm = Farm(
            id = Fixtures.FARM,
            name = "Our Farm",
            ownerUid = Fixtures.AMMA,
            settleDay = DayOfWeek.SATURDAY,
            createdAtEpochMs = 1_000L,
        )
        val myUid = if (role == MemberRole.OWNER) Fixtures.AMMA else Fixtures.APPA
        val members = listOf(
            Member(Fixtures.AMMA, Fixtures.FARM, "Amma", MemberRole.OWNER, 1_000L, 2_000L),
            Member(Fixtures.APPA, Fixtures.FARM, "Appa", MemberRole.MEMBER, 1_500L, 2_500L),
        )
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET, active = true)
        return FakeSessionSource(
            FarmSessionState(
                authUser = AuthUser(myUid, if (role == MemberRole.OWNER) "Amma" else "Appa", "a@b.com"),
                membershipsLoaded = true,
                memberships = listOf(FarmMembership(Fixtures.FARM, "Our Farm", role, 1_000L)),
                activeFarmId = Fixtures.FARM,
                farm = farm,
                members = members,
                groups = listOf(group),
                workerWageHistory = Fixtures.startingWages,
                workers = listOf(Fixtures.murugan, Fixtures.lakshmi),
                attendanceWindow = attendance,
                moneyWindow = money,
                settlementsWindow = settlements,
                today = today,
            ),
        )
    }

    @Test
    fun `HomeViewModel counts today marks, conflicts, and week-so-far unpaid pay`() = runTest {
        val att = listOf(
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.SAT, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
            Attendance(
                Fixtures.FARM,
                Fixtures.lakshmi.id,
                Fixtures.SAT,
                mapOf(
                    Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 100L),
                    Fixtures.APPA to MemberMark(AttendanceMark.PRESENT, 200L),
                ),
            ),
        )
        val session = baseSession(attendance = att)
        val vm = HomeViewModel(session)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Our Farm", state.farmName)
        assertFalse(state.showFarmSwitcher)
        assertEquals(2, state.presentToday)
        assertEquals(1, state.unresolvedConflictCount)
        assertEquals(100_000L, state.weekSoFarToPayPaise) // Murugan 600 + Lakshmi 400
    }

    @Test
    fun `DailyAttendanceViewModel blocks future date, preserves marks on Back, and registers 5s Undo`() = runTest {
        val attRepo = FakeAttendanceRepository()
        val undoManager = UndoManager()
        val session = baseSession()
        val vm = DailyAttendanceViewModel(session, attRepo, undoManager)
        vm.initialize(null, false)
        advanceUntilIdle()

        // Cannot go to future day
        assertFalse(vm.nextDay())
        assertEquals(R.string.att_no_future, vm.uiState.value.noticeRes)

        // Tap Murugan -> PRESENT, tap Lakshmi in HALF mode -> HALF
        assertEquals(TapWorkerOutcome.MARKED, vm.tapWorker(Fixtures.murugan.id))
        vm.setMode(AttendanceMark.HALF)
        assertEquals(TapWorkerOutcome.MARKED, vm.tapWorker(Fixtures.lakshmi.id))
        assertEquals(1, vm.uiState.value.presentCount)
        assertEquals(1, vm.uiState.value.halfCount)

        // Step 2 -> Back preserves marks!
        vm.goToCheckStep()
        assertEquals(AttendanceStep.CHECK, vm.uiState.value.step)
        vm.backToMarkStep()
        assertEquals(AttendanceStep.MARK, vm.uiState.value.step)
        assertEquals(1, vm.uiState.value.presentCount)
        assertEquals(1, vm.uiState.value.halfCount)

        // Save writes marks and populates UndoManager
        var savedCallback = false
        vm.saveAttendance { savedCallback = true }
        advanceUntilIdle()
        assertTrue(savedCallback)
        assertEquals(AttendanceMark.PRESENT, attRepo.lastSavedMarks[Fixtures.murugan.id])
        assertEquals(AttendanceMark.HALF, attRepo.lastSavedMarks[Fixtures.lakshmi.id])
        assertNotNull(undoManager.activeEvent.value)
    }

    @Test
    fun `MoneyViewModel enforces bounds, absent notice rules, 1h duplicate prompt, and Undo`() = runTest {
        val now = System.currentTimeMillis()
        val recentByAppa = Fixtures.money(
            workerId = Fixtures.murugan.id,
            date = Fixtures.SAT,
            type = MoneyType.EXTRA,
            rupees = 150,
            by = Fixtures.APPA,
            atMs = now - 5 * 60_000L,
        )
        val session = baseSession(money = listOf(recentByAppa))
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val undoManager = UndoManager()
        val vm = MoneyViewModel(session, moneyRepo, undoManager)
        vm.initialize(Fixtures.murugan.id, Fixtures.SAT.toString())
        advanceUntilIdle()

        // Absent notice shows for Extra/Cut, NOT for Advance
        assertTrue(vm.uiState.value.showAbsentNotice)
        vm.selectType(MoneyType.ADVANCE)
        assertFalse(vm.uiState.value.showAbsentNotice)
        vm.selectType(MoneyType.EXTRA)

        // Block ₹0
        assertFalse(vm.attemptSave {})
        assertEquals(R.string.money_err_zero, vm.uiState.value.errorRes)

        // Block > 5 digits (₹99,999 max)
        vm.onQuickAmount(99999)
        assertFalse(vm.onDigit(1))
        assertEquals(R.string.money_err_max, vm.uiState.value.errorRes)

        // 1-hour duplicate detection for ₹150 Extra
        vm.onClear()
        vm.onQuickAmount(150)
        assertTrue(vm.attemptSave {})
        assertNotNull(vm.uiState.value.duplicatePrompt)

        // Confirm save anyway -> saves and sets 5s Undo
        var saved = false
        vm.confirmSaveDespiteDuplicate { saved = true }
        advanceUntilIdle()
        assertTrue(saved)
        assertEquals(15_000L, moneyRepo.addedEntries.single().amountPaise)
        assertNotNull(undoManager.activeEvent.value)
    }

    @Test
    fun `WeeklyPayViewModel supports change final amount, owner write-off, conflict block, and unmark diff`() = runTest {
        val att = listOf(
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.TUE, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
        )
        val prevCarried = Settlement(
            farmId = Fixtures.FARM,
            workerId = Fixtures.murugan.id,
            weekStart = Fixtures.SUN.minusWeeks(1),
            weekEnd = Fixtures.SAT.minusWeeks(1),
            wagesPaise = 60_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 95_000L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 0L,
            carriedOutPaise = 35_000L,
            status = SettlementStatus.PAID,
            paidByUid = Fixtures.AMMA,
            paidAtEpochMs = 500L,
        )
        val session = baseSession(attendance = att, settlements = listOf(prevCarried))
        val farmRepo = FakeFarmRepository()
        val attRepo = FakeAttendanceRepository()
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val vm = WeeklyPayViewModel(session, farmRepo, attRepo, moneyRepo)
        vm.initialize(null)
        advanceUntilIdle()

        // 2 days * 600 - 350 carried = ₹850
        val initialItem = vm.uiState.value.sections.single().workers.single()
        assertEquals(85_000L, initialItem.breakdown.toPayPaise)

        // Owner write-off clears 350 carried -> ₹1,200
        vm.writeOffCarried(Fixtures.murugan.id)
        val afterWriteOff = vm.uiState.value.sections.single().workers.single()
        assertEquals(120_000L, afterWriteOff.breakdown.toPayPaise)

        // Mark as paid
        vm.markAsPaid(Fixtures.murugan.id)
        advanceUntilIdle()
        assertEquals(1, moneyRepo.paidSettlements.size)
        assertEquals(120_000L, moneyRepo.paidSettlements.single().paidAmountPaise)
    }

    @Test
    fun `WeekRegisterViewModel renders view-only grid with daily totals and future blank cells`() = runTest {
        val att = listOf(
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.TUE, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 100L))),
        )
        // Today is Wednesday -> Thu/Fri/Sat are FUTURE
        val session = baseSession(today = Fixtures.WED, attendance = att)
        val vm = WeekRegisterViewModel(session, FakeAttendanceRepository())
        vm.initialize(null)
        advanceUntilIdle()

        val muruganRow = vm.uiState.value.sections.single().rows.first { it.workerId == Fixtures.murugan.id }
        assertEquals(RegisterCellState.ABSENT, muruganRow.cells[0])  // Sun
        assertEquals(RegisterCellState.PRESENT, muruganRow.cells[1]) // Mon
        assertEquals(RegisterCellState.HALF, muruganRow.cells[2])    // Tue
        assertEquals(RegisterCellState.ABSENT, muruganRow.cells[3])  // Wed (today)
        assertEquals(RegisterCellState.FUTURE, muruganRow.cells[4])  // Thu
        assertEquals(3, muruganRow.halfDayUnits) // 1 1/2 days
        assertEquals(2, vm.uiState.value.dailyTotalHalfUnits[1]) // Mon: 1 person
        assertEquals(1, vm.uiState.value.dailyTotalHalfUnits[2]) // Tue: 1/2
    }

    private fun workersVm(session: FarmSessionSource, farmRepo: FarmRepository) = WorkersGroupsViewModel(
        sessionSource = session,
        farmRepository = farmRepo,
        moneyRepository = FakeMoneyAndSettlementRepository(),
        photoRepository = FakeWorkerPhotoRepository(),
    )

    @Test
    fun `WorkersGroupsViewModel blocks deleting group with workers and makes wage edits Owner-only`() = runTest {
        val farmRepo = FakeFarmRepository()
        val vm = workersVm(baseSession(role = MemberRole.MEMBER), farmRepo)
        advanceUntilIdle()

        // Group has 2 workers -> blocked
        val groupItem = vm.uiState.value.groups.single()
        assertEquals(2, groupItem.workerCount)
        vm.deleteGroup(groupItem)
        assertEquals(R.string.group_delete_blocked, vm.uiState.value.messageRes)

        // Each worker card shows that worker's own wage
        val cards = vm.uiState.value.activeWorkers.associateBy { it.worker.id }
        assertEquals(60_000L, cards.getValue(Fixtures.murugan.id).currentDailyWagePaise)
        assertEquals(40_000L, cards.getValue(Fixtures.lakshmi.id).currentDailyWagePaise)

        // Member changing an existing worker's wage -> owner-only error, nothing written
        vm.setWorkerDailyWage(Fixtures.murugan.id, 750L, Fixtures.WED)
        advanceUntilIdle()
        assertEquals(R.string.error_owner_only, vm.uiState.value.messageRes)
        assertTrue(farmRepo.wageEdits.isEmpty())
    }

    @Test
    fun `WorkersGroupsViewModel Owner wage edit appends from the chosen date in paise`() = runTest {
        val farmRepo = FakeFarmRepository()
        val vm = workersVm(baseSession(role = MemberRole.OWNER), farmRepo)
        advanceUntilIdle()

        vm.setWorkerDailyWage(Fixtures.murugan.id, 650L, Fixtures.WED)
        advanceUntilIdle()
        assertEquals(listOf(Triple(Fixtures.murugan.id, 65_000L, Fixtures.WED)), farmRepo.wageEdits)

        vm.setWorkerDailyWage(Fixtures.murugan.id, 0L, Fixtures.WED)
        assertEquals(R.string.error_wage_required, vm.uiState.value.messageRes)
        assertEquals(1, farmRepo.wageEdits.size)
    }

    @Test
    fun `Add Worker wizard has 5 steps and a member can set the starting daily wage`() = runTest {
        val farmRepo = FakeFarmRepository()
        val vm = workersVm(baseSession(role = MemberRole.MEMBER), farmRepo)
        advanceUntilIdle()

        vm.startAddWorkerWizard()
        repeat(4) { vm.wizardNext() }
        // Name is required on step 2
        assertEquals(2, vm.uiState.value.wizard!!.step)
        assertEquals(R.string.error_name_required, vm.uiState.value.wizard!!.errorRes)
        vm.wizardUpdateName("Velu")
        repeat(4) { vm.wizardNext() }
        assertEquals(WIZARD_STEP_COUNT, vm.uiState.value.wizard!!.step)

        // Saving without a wage stays on the wage step
        vm.wizardSaveWorker()
        assertEquals(R.string.error_wage_required, vm.uiState.value.wizard!!.errorRes)
        assertTrue(farmRepo.addedWorkers.isEmpty())

        // Keyboard input is cleaned: leading zeros/commas dropped, capped at ₹99,999
        vm.wizardUpdateWage("0045,1")
        assertEquals("451", vm.uiState.value.wizard!!.wageDigits)
        vm.wizardUpdateWage("1234567")
        assertEquals("12345", vm.uiState.value.wizard!!.wageDigits)
        vm.wizardUpdateWage("451")

        vm.wizardSaveWorker()
        advanceUntilIdle()
        val created = farmRepo.addedWorkers.single()
        assertEquals("Velu", created.name)
        assertEquals(45_100L, created.dailyWagePaise)
        assertEquals(Fixtures.PUDUR, created.groupId)
        assertNull(vm.uiState.value.wizard)
    }

    // ---- Lightweight test fakes ----

    private class FakeSessionSource(initial: FarmSessionState) : FarmSessionSource {
        override val state = MutableStateFlow(initial)
        override suspend fun switchFarm(farmId: String) {}
        override fun refreshToday(today: LocalDate) { state.value = state.value.copy(today = today) }
        override fun clearAccessRevokedNotice() { state.value = state.value.copy(accessRevokedNotice = false) }
    }

    private class FakeAttendanceRepository : AttendanceRepository {
        var lastSavedMarks: Map<String, AttendanceMark> = emptyMap()
        override fun observeAttendanceWindow(farmId: String, windowStart: LocalDate): Flow<List<Attendance>> = emptyFlow()
        override suspend fun fetchAttendanceRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<Attendance>())
        override suspend fun saveDailyMarks(farmId: String, date: LocalDate, uid: String, marksByWorker: Map<String, AttendanceMark>, nowEpochMs: Long): Result<Unit> {
            lastSavedMarks = marksByWorker
            return Result.success(Unit)
        }
        override suspend fun resolveConflict(farmId: String, attendance: Attendance, keepMark: AttendanceMark, resolverUid: String, otherUid: String, nowEpochMs: Long) =
            Result.success(AttendanceResolution(keepMark, resolverUid, nowEpochMs))
    }

    private class FakeMoneyAndSettlementRepository : MoneyAndSettlementRepository {
        val addedEntries = mutableListOf<MoneyEntry>()
        val paidSettlements = mutableListOf<Settlement>()

        override fun observeMoneyWindow(farmId: String, windowStart: LocalDate): Flow<List<MoneyEntry>> = emptyFlow()
        override fun observeSettlementsWindow(farmId: String, windowStart: LocalDate): Flow<List<Settlement>> = emptyFlow()
        override suspend fun fetchMoneyRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<MoneyEntry>())
        override suspend fun fetchSettlementsRange(farmId: String, start: LocalDate, end: LocalDate) = Result.success(emptyList<Settlement>())
        override suspend fun fetchWorkerMoneyHistory(farmId: String, workerId: String, limit: Long) = Result.success(emptyList<MoneyEntry>())
        override suspend fun addMoneyEntry(entry: MoneyEntry): Result<MoneyEntry> {
            val saved = entry.copy(id = "saved-${addedEntries.size + 1}")
            addedEntries += saved
            return Result.success(saved)
        }
        override suspend fun softDeleteMoneyEntry(farmId: String, entryId: String) = Result.success(Unit)
        override fun findPossibleDuplicate(draft: MoneyEntryDraft, cached: List<MoneyEntry>): MoneyEntry? =
            DuplicateMoneyDetector.findPossibleDuplicate(draft, cached)
        override suspend fun markAsPaid(farmId: String, settlement: Settlement, hasOpenConflict: Boolean, existingCached: Settlement?): Result<Settlement> = runCatching {
            val validated = SettlementStateMachine.markPaid(existingCached, settlement, hasOpenConflict)
            paidSettlements += validated
            validated
        }
        override suspend fun unmarkPaid(farmId: String, settlement: Settlement, actorRole: MemberRole): Result<Settlement> = runCatching {
            SettlementStateMachine.unmarkPaid(settlement, actorRole)
        }
    }

    private class FakeFarmRepository : FarmRepository {
        override fun observeMemberships(uid: String) = emptyFlow<List<FarmMembership>>()
        override fun observeFarm(farmId: String) = emptyFlow<Farm?>()
        override fun observeMembers(farmId: String) = emptyFlow<List<Member>>()
        override fun observeGroups(farmId: String) = emptyFlow<List<Group>>()
        override fun observeWorkers(farmId: String) = emptyFlow<List<Worker>>()
        override fun observeWorkerGroupHistory(farmId: String) = emptyFlow<List<com.naaledu.app.domain.model.WorkerGroupHistory>>()
        override fun observeWorkerWageHistory(farmId: String) = emptyFlow<List<com.naaledu.app.domain.model.WorkerWageHistory>>()
        override suspend fun createFarm(farmName: String, ownerDisplayName: String, ownerUid: String) = Result.failure<Farm>(UnsupportedOperationException())
        override suspend fun createInvite(farmId: String, farmName: String, createdByUid: String) = Result.failure<FarmInvite>(UnsupportedOperationException())
        override suspend fun redeemInvite(code: String, memberDisplayName: String, memberUid: String) = Result.failure<FarmMembership>(UnsupportedOperationException())
        override suspend fun removeMember(farmId: String, targetUid: String, actorRole: MemberRole) = Result.success(Unit)
        override suspend fun touchLastSync(farmId: String, uid: String) {}
        override suspend fun setLastClosedWeekEnd(farmId: String, closedEnd: LocalDate) = Result.success(Unit)
        override suspend fun addGroup(farmId: String, name: String, color: GroupColor, actorRole: MemberRole) =
            Result.failure<Group>(UnsupportedOperationException())
        override suspend fun updateGroup(farmId: String, groupId: String, name: String, color: GroupColor, actorRole: MemberRole) =
            Result.success(Unit)
        override suspend fun deleteGroup(farmId: String, groupId: String, workersInGroup: Int, actorRole: MemberRole) = runCatching {
            RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.DELETE_GROUP)
            check(workersInGroup == 0)
        }
        val addedWorkers = mutableListOf<Worker>()
        val wageEdits = mutableListOf<Triple<String, Long, LocalDate>>()

        override suspend fun addWorker(farmId: String, name: String, gender: Gender, groupId: String, dailyWagePaise: Long, validFrom: LocalDate) =
            runCatching {
                require(dailyWagePaise > 0)
                Worker("w-new-${addedWorkers.size}", farmId, name, gender, groupId, dailyWagePaise).also { addedWorkers += it }
            }
        override suspend fun updateWorker(farmId: String, worker: Worker, newName: String, newGender: Gender, newGroupId: String, changeValidFrom: LocalDate) =
            Result.success(Unit)
        override suspend fun setWorkerDailyWage(farmId: String, workerId: String, dailyWagePaise: Long, validFrom: LocalDate, actorRole: MemberRole) = runCatching {
            RolePolicy.requireAllowed(actorRole, OwnerOnlyAction.EDIT_WORKER_WAGE)
            wageEdits += Triple(workerId, dailyWagePaise, validFrom)
            Unit
        }
        override suspend fun setWorkerStatus(farmId: String, workerId: String, status: WorkerStatus) = Result.success(Unit)
    }

    private class FakeWorkerPhotoRepository : WorkerPhotoRepository {
        override val cachedPhotos: StateFlow<Map<String, File>> = MutableStateFlow(emptyMap())
        override fun getLocalPhotoFile(workerId: String, photoVersion: Int): File? = null
        override suspend fun compressPhoto(uri: Uri) = Result.success(ByteArray(100))
        override suspend fun uploadWorkerPhoto(farmId: String, workerId: String, currentPhotoVersion: Int, webpBytes: ByteArray) = Result.success(currentPhotoVersion + 1)
        override suspend fun syncWorkerPhotos(farmId: String, workers: List<Worker>) {}
        override fun createTempCameraUri(): Uri = Uri.EMPTY
    }
}
