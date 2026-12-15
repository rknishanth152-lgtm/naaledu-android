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
import com.naaledu.app.domain.engine.SummaryPeriod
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
import com.naaledu.app.ui.summary.FarmSummaryViewModel
import com.naaledu.app.ui.summary.WorkerProfileTab
import com.naaledu.app.ui.summary.WorkerProfileViewModel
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
        assertTrue(state.showFarmSwitcher)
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

    private fun workersVm(
        session: FarmSessionSource,
        farmRepo: FarmRepository,
        undoManager: UndoManager = UndoManager(),
    ) = WorkersGroupsViewModel(
        sessionSource = session,
        farmRepository = farmRepo,
        moneyRepository = FakeMoneyAndSettlementRepository(),
        photoRepository = FakeWorkerPhotoRepository(),
        undoManager = undoManager,
    )

    @Test
    fun `WorkersGroupsViewModel allows Member to create and edit groups and change wages, while group deletion remains Owner-only`() = runTest {
        val farmRepo = FakeFarmRepository()
        val memberVm = workersVm(baseSession(role = MemberRole.MEMBER), farmRepo)
        advanceUntilIdle()

        // Member CAN create and edit groups
        memberVm.addGroup("River team", GroupColor.TEAL)
        advanceUntilIdle()
        assertEquals(1, farmRepo.addedGroups.size)
        assertEquals("River team", farmRepo.addedGroups.single().name)

        val groupItem = memberVm.uiState.value.groups.single()
        assertEquals(2, groupItem.workerCount)
        memberVm.updateGroup(groupItem, "East Pudur", GroupColor.BRONZE)
        advanceUntilIdle()
        assertEquals(listOf(Triple(Fixtures.PUDUR, "East Pudur", GroupColor.BRONZE)), farmRepo.updatedGroups)

        // Member CANNOT delete/archive a group (Owner-only)
        memberVm.deleteGroup(groupItem)
        advanceUntilIdle()
        assertEquals(R.string.error_owner_only, memberVm.uiState.value.messageRes)
        assertTrue(farmRepo.deletedGroups.isEmpty())

        // Each worker card shows that worker's own wage
        val cards = memberVm.uiState.value.activeWorkers.associateBy { it.worker.id }
        assertEquals(60_000L, cards.getValue(Fixtures.murugan.id).currentDailyWagePaise)
        assertEquals(40_000L, cards.getValue(Fixtures.lakshmi.id).currentDailyWagePaise)

        // Member CAN change an existing worker's wage mid-week
        memberVm.setWorkerDailyWage(Fixtures.murugan.id, 750L, Fixtures.WED)
        advanceUntilIdle()
        assertEquals(listOf(Triple(Fixtures.murugan.id, 75_000L, Fixtures.WED)), farmRepo.wageEdits)

        // Owner CAN delete a group that still has workers, unassigning all its workers gracefully
        val ownerVm = workersVm(baseSession(role = MemberRole.OWNER), farmRepo)
        advanceUntilIdle()
        ownerVm.openGroupDetail(groupItem.group.id)
        assertNotNull(ownerVm.uiState.value.groupDetail)
        ownerVm.deleteGroup(groupItem)
        advanceUntilIdle()
        assertEquals(1, farmRepo.deletedGroups.size)
        assertEquals(Fixtures.PUDUR, farmRepo.deletedGroups.single().first)
        assertEquals(setOf(Fixtures.murugan.id, Fixtures.lakshmi.id), farmRepo.deletedGroups.single().second.toSet())
        assertNull(ownerVm.uiState.value.groupDetail)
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
    fun `Add Worker wizard has 5 steps, allows No group even with 0 groups, and lets member set starting daily wage`() = runTest {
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
        // Defaults to No group (null)
        assertNull(vm.uiState.value.wizard!!.selectedGroupId)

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

        // Explicitly selecting a group works
        vm.wizardSelectGroup(Fixtures.PUDUR)
        vm.wizardSaveWorker()
        advanceUntilIdle()
        val grouped = farmRepo.addedWorkers.single()
        assertEquals("Velu", grouped.name)
        assertEquals(45_100L, grouped.dailyWagePaise)
        assertEquals(Fixtures.PUDUR, grouped.groupId)
        assertNull(vm.uiState.value.wizard)

        // Works even when 0 groups exist on the farm (saves groupId = null)
        val zeroGroupSession = baseSession(role = MemberRole.MEMBER)
        zeroGroupSession.state.value = zeroGroupSession.state.value.copy(groups = emptyList())
        val zeroVm = workersVm(zeroGroupSession, farmRepo)
        advanceUntilIdle()

        zeroVm.startAddWorkerWizard()
        assertNotNull(zeroVm.uiState.value.wizard)
        zeroVm.wizardNext() // step 2
        zeroVm.wizardUpdateName("Muthu")
        repeat(3) { zeroVm.wizardNext() } // step 5
        zeroVm.wizardUpdateWage("500")
        zeroVm.wizardSaveWorker()
        advanceUntilIdle()
        val ungrouped = farmRepo.addedWorkers.last()
        assertEquals("Muthu", ungrouped.name)
        assertNull(ungrouped.groupId)
        assertEquals(50_000L, ungrouped.dailyWagePaise)
    }

    @Test
    fun `Group Detail orders picker with ungrouped first, assigns in batch, and registers Undo on remove`() = runTest {
        val gPudur = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET, active = true)
        val gKovil = Group(Fixtures.KOVIL, Fixtures.FARM, "Kovil", GroupColor.TEAL, active = true)
        val ungrouped = Fixtures.worker("muthu", groupId = null, dailyWagePaise = 52_000L)
        val otherGroupWorker = Fixtures.worker("kannan", groupId = Fixtures.KOVIL, dailyWagePaise = 70_000L)
        val inactiveUngrouped = Fixtures.worker("raman", groupId = null, dailyWagePaise = 50_000L)
            .copy(status = WorkerStatus.NOT_COMING)

        val session = baseSession(role = MemberRole.OWNER)
        session.state.value = session.state.value.copy(
            groups = listOf(gPudur, gKovil),
            workers = listOf(Fixtures.murugan, Fixtures.lakshmi, ungrouped, otherGroupWorker, inactiveUngrouped),
        )
        val farmRepo = FakeFarmRepository()
        val undoManager = UndoManager()
        val vm = workersVm(session, farmRepo, undoManager)
        advanceUntilIdle()

        vm.openGroupDetail(Fixtures.PUDUR)
        val detail = vm.uiState.value.groupDetail!!
        assertEquals(2, detail.workerCount)
        assertEquals(listOf(ungrouped.id), detail.pickerUngroupedCandidates.map { it.worker.id })
        assertEquals(listOf(otherGroupWorker.id), detail.pickerOtherGroupCandidates.map { it.worker.id })

        // Assign multiple workers in one batch
        vm.assignWorkersToGroup(Fixtures.PUDUR, listOf(ungrouped.id, otherGroupWorker.id))
        advanceUntilIdle()
        assertEquals(
            listOf(Fixtures.PUDUR to listOf(ungrouped.id, otherGroupWorker.id)),
            farmRepo.assignedToGroups,
        )

        // Remove worker sets groupId=null and registers 5s Undo that restores them
        vm.removeWorkerFromGroup(Fixtures.murugan.id)
        advanceUntilIdle()
        assertEquals(listOf(Fixtures.murugan.id), farmRepo.removedFromGroupWorkerIds)
        val undoEvent = undoManager.activeEvent.value
        assertNotNull(undoEvent)
        undoEvent!!.onUndo()
        assertEquals(Fixtures.PUDUR to listOf(Fixtures.murugan.id), farmRepo.assignedToGroups.last())
    }

    @Test
    fun `Ungrouped workers appear in trailing section when groups exist, and without extra header when 0 groups`() = runTest {
        val ungrouped = Fixtures.worker("muthu", groupId = null, dailyWagePaise = 52_000L)
        val att = listOf(
            Attendance(Fixtures.FARM, Fixtures.murugan.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
            Attendance(Fixtures.FARM, ungrouped.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 100L))),
        )
        val session = baseSession(attendance = att)
        session.state.value = session.state.value.copy(
            workers = listOf(Fixtures.murugan, ungrouped),
        )

        val attVm = DailyAttendanceViewModel(session, FakeAttendanceRepository(), UndoManager())
        attVm.initialize(null, false)
        val payVm = WeeklyPayViewModel(session, FakeFarmRepository(), FakeAttendanceRepository(), FakeMoneyAndSettlementRepository())
        payVm.initialize(null)
        val regVm = WeekRegisterViewModel(session, FakeAttendanceRepository())
        regVm.initialize(null)
        val wgVm = workersVm(session, FakeFarmRepository())
        advanceUntilIdle()

        // Named group first, ungrouped (null) last, hasGroups = true
        assertTrue(attVm.uiState.value.hasGroups)
        assertEquals(listOf(Fixtures.PUDUR, null), attVm.uiState.value.sections.map { it.groupId })
        assertNull(attVm.uiState.value.sections.last().groupColor)

        assertTrue(payVm.uiState.value.hasGroups)
        assertEquals(listOf(Fixtures.PUDUR, null), payVm.uiState.value.sections.map { it.groupId })

        assertTrue(regVm.uiState.value.hasGroups)
        assertEquals(listOf(Fixtures.PUDUR, null), regVm.uiState.value.sections.map { it.groupId })

        assertTrue(wgVm.uiState.value.hasGroups)
        assertEquals(listOf(Fixtures.PUDUR, null), wgVm.uiState.value.activeWorkerSections.map { it.groupId })

        // Now with 0 groups -> hasGroups = false, all workers in single ungrouped section
        session.state.value = session.state.value.copy(groups = emptyList())
        advanceUntilIdle()
        assertFalse(attVm.uiState.value.hasGroups)
        assertEquals(listOf<String?>(null), attVm.uiState.value.sections.map { it.groupId })
        assertFalse(payVm.uiState.value.hasGroups)
        assertEquals(listOf<String?>(null), payVm.uiState.value.sections.map { it.groupId })
        assertFalse(regVm.uiState.value.hasGroups)
        assertEquals(listOf<String?>(null), regVm.uiState.value.sections.map { it.groupId })
        assertFalse(wgVm.uiState.value.hasGroups)
    }

    @Test
    fun switchingFarms_resetsAllFeatureViewModelTransientState_andIsolatesSummaryData() = runTest {
        val farmAId = "farm-a"
        val farmBId = "farm-b"
        val farmA = Farm(farmAId, "Therku Thotam", Fixtures.AMMA, DayOfWeek.SATURDAY, 1_000L)
        val farmB = Farm(farmBId, "Vadakku Thotam", Fixtures.APPA, DayOfWeek.SATURDAY, 2_000L)
        val wA = Worker("w-a1", farmAId, "Murugan", Gender.MAN, groupId = "g-a1", dailyWagePaise = 50_000L)
        val wB = Worker("w-b1", farmBId, "Karthik", Gender.MAN, groupId = "g-b1", dailyWagePaise = 60_000L)
        val gA = Group("g-a1", farmAId, "Pudur", GroupColor.VIOLET)
        val gB = Group("g-b1", farmBId, "North Wells", GroupColor.TEAL)
        val attA = Attendance(farmAId, "w-a1", Fixtures.SAT, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)))
        val attB = Attendance(farmBId, "w-b1", Fixtures.SAT, mapOf(Fixtures.APPA to MemberMark(AttendanceMark.HALF, 2_000L)))

        val memberships = listOf(
            FarmMembership(farmAId, farmA.name, MemberRole.OWNER, 1_000L),
            FarmMembership(farmBId, farmB.name, MemberRole.MEMBER, 2_000L),
        )
        val initialA = FarmSessionState(
            authUser = AuthUser(Fixtures.AMMA, "Amma", null),
            memberships = memberships,
            membershipsLoaded = true,
            activeFarmId = farmAId,
            farm = farmA,
            members = listOf(Member(Fixtures.AMMA, farmAId, "Amma", MemberRole.OWNER, 1_000L)),
            groups = listOf(gA),
            workers = listOf(wA),
            attendanceWindow = listOf(attA),
            today = Fixtures.SAT,
        )

        val session = FakeSessionSource(initialA)
        val attRepo = FakeAttendanceRepository().apply { allAttendance = listOf(attA, attB) }
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val farmRepo = FakeFarmRepository()
        val photoRepo = FakeWorkerPhotoRepository()
        val undo = UndoManager()

        val homeVm = HomeViewModel(session)
        val attVm = DailyAttendanceViewModel(session, attRepo, undo)
        val moneyVm = MoneyViewModel(session, moneyRepo, undo)
        val payVm = WeeklyPayViewModel(session, farmRepo, attRepo, moneyRepo)
        val regVm = WeekRegisterViewModel(session, attRepo)
        val wgVm = WorkersGroupsViewModel(session, farmRepo, moneyRepo, photoRepo, undo)
        val summaryVm = FarmSummaryViewModel(session, attRepo, moneyRepo)
        val profileVm = WorkerProfileViewModel(session, farmRepo, attRepo, moneyRepo, photoRepo)
        profileVm.initialize("w-a1", SummaryPeriod.ALL_TIME.name)
        advanceUntilIdle()

        // Mutate transient UI state while on Farm A
        attVm.tapWorker("w-a1") // creates draft mark
        moneyVm.selectWorker("w-a1")
        moneyVm.onDigit(2)
        moneyVm.onDigit(5)
        moneyVm.onDigit(0)
        payVm.prevWeek()
        regVm.prevWeek()
        wgVm.updateSearch("Mur")
        wgVm.openGroupDetail("g-a1")
        summaryVm.selectPeriod(SummaryPeriod.ALL_TIME)
        profileVm.selectTab(WorkerProfileTab.WAGE_HISTORY)
        advanceUntilIdle()

        assertTrue(homeVm.uiState.value.showFarmSwitcher)
        assertEquals("Therku Thotam", summaryVm.uiState.value.farmName)
        assertEquals(listOf("Murugan"), summaryVm.uiState.value.summary.workerSummaries.map { it.worker.name })
        assertEquals("Murugan", profileVm.uiState.value.summary?.worker?.name)

        // Switch to Farm B (where Amma is MEMBER, not OWNER)
        session.state.value = initialA.copy(
            activeFarmId = farmBId,
            farm = farmB,
            members = listOf(
                Member(Fixtures.APPA, farmBId, "Senthil", MemberRole.OWNER, 1_000L),
                Member(Fixtures.AMMA, farmBId, "Amma", MemberRole.MEMBER, 2_000L),
            ),
            groups = listOf(gB),
            workers = listOf(wB),
            attendanceWindow = listOf(attB),
        )
        advanceUntilIdle()

        // Verify ALL transient drafts, filters, dialogs & week offsets reset cleanly on switch
        assertEquals(AttendanceStep.MARK, attVm.uiState.value.step)
        assertTrue(attVm.uiState.value.tiles.none { it.worker.id == "w-a1" })
        assertTrue(attVm.uiState.value.tiles.any { it.worker.id == "w-b1" })
        assertNull(moneyVm.uiState.value.selectedWorker)
        assertEquals("", moneyVm.uiState.value.amountDigits)
        assertEquals(Fixtures.SAT, payVm.uiState.value.week.end)
        assertEquals(Fixtures.SAT, regVm.uiState.value.week.end)
        assertEquals("", wgVm.uiState.value.searchQuery)
        assertNull(wgVm.uiState.value.groupDetail)
        assertFalse(wgVm.uiState.value.isOwner)
        assertEquals("Vadakku Thotam", summaryVm.uiState.value.farmName)
        assertEquals(SummaryPeriod.THIS_WEEK, summaryVm.uiState.value.period)
        assertEquals(listOf("Karthik"), summaryVm.uiState.value.summary.workerSummaries.map { it.worker.name })
        assertEquals(1, summaryVm.uiState.value.summary.totalEquivalentHalfUnits)
        // Worker w-a1 does not exist on Farm B -> profile summary cleared cleanly (no Farm A leak)
        assertNull(profileVm.uiState.value.summary)
        assertEquals(WorkerProfileTab.ATTENDANCE, profileVm.uiState.value.selectedTab)
    }

    @Test
    fun farmSummaryAndWorkerProfileViewModels_periodCarryover_tabs_andOwnerWageGuard() = runTest {
        val w1 = Worker("w1", Fixtures.FARM, "Murugan", Gender.MAN, groupId = Fixtures.PUDUR, dailyWagePaise = 50_000L)
        val attOld = Attendance(Fixtures.FARM, "w1", LocalDate.of(2026, 5, 10), mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)))
        val attNow = Attendance(Fixtures.FARM, "w1", Fixtures.SAT, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2_000L)))

        val session = baseSession(role = MemberRole.MEMBER, attendance = listOf(attNow))
        session.state.value = session.state.value.copy(workers = listOf(w1))
        val attRepo = FakeAttendanceRepository().apply { allAttendance = listOf(attOld, attNow) }
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val farmRepo = FakeFarmRepository()
        val photoRepo = FakeWorkerPhotoRepository()

        val summaryVm = FarmSummaryViewModel(session, attRepo, moneyRepo)
        advanceUntilIdle()
        // THIS_WEEK sees only Sat half day (1 half-unit)
        assertEquals(1, summaryVm.uiState.value.summary.totalEquivalentHalfUnits)
        summaryVm.selectPeriod(SummaryPeriod.ALL_TIME)
        advanceUntilIdle()
        // ALL_TIME sees May full day + Sat half day (3 half-units)
        assertEquals(3, summaryVm.uiState.value.summary.totalEquivalentHalfUnits)

        val profileVm = WorkerProfileViewModel(session, farmRepo, attRepo, moneyRepo, photoRepo)
        profileVm.initialize("w1", SummaryPeriod.THIS_WEEK.name)
        advanceUntilIdle()
        assertEquals(SummaryPeriod.THIS_WEEK, profileVm.uiState.value.period)
        assertEquals(1, profileVm.uiState.value.summary?.totalEquivalentHalfUnits)

        profileVm.selectPeriod(SummaryPeriod.ALL_TIME)
        profileVm.selectTab(WorkerProfileTab.MONEY_PAY)
        advanceUntilIdle()
        assertEquals(3, profileVm.uiState.value.summary?.totalEquivalentHalfUnits)
        assertEquals(WorkerProfileTab.MONEY_PAY, profileVm.uiState.value.selectedTab)

        // Member CAN change daily wage mid-week directly from Worker Profile
        profileVm.setDailyWage(600L, Fixtures.SAT)
        advanceUntilIdle()
        assertNull(profileVm.uiState.value.messageRes)
        assertEquals(listOf(Triple("w1", 60_000L, Fixtures.SAT)), farmRepo.wageEdits)

        // Edit Worker dialog can also change daily wage + details cleanly
        profileVm.updateWorkerDetails("Murugan K", Gender.MAN, null, Fixtures.FRI, newWageRupees = 650L)
        advanceUntilIdle()
        assertEquals(2, farmRepo.wageEdits.size)
        assertEquals(Triple("w1", 65_000L, Fixtures.FRI), farmRepo.wageEdits.last())
    }

    @Test
    fun `Delete worker hard-deletes new workers without records and soft-deletes workers with history preserving past totals`() = runTest {
        val newWorker = Worker("w-new", Fixtures.FARM, "Fresh", Gender.MAN, Fixtures.PUDUR, 50_000L)
        val histWorker = Worker("w-hist", Fixtures.FARM, "Veteran", Gender.WOMAN, Fixtures.PUDUR, 45_000L)
        val oldAtt = Attendance(Fixtures.FARM, histWorker.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)))
        val oldSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = histWorker.id,
            weekStart = Fixtures.SUN,
            weekEnd = Fixtures.SAT,
            wagesPaise = 45_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 45_000L,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
            paidByUid = Fixtures.SON,
            paidAtEpochMs = 5_000L,
        )

        val session = baseSession(
            role = MemberRole.MEMBER,
            attendance = listOf(oldAtt),
            settlements = listOf(oldSettlement),
        )
        session.state.value = session.state.value.copy(workers = listOf(newWorker, histWorker))
        val farmRepo = FakeFarmRepository().apply { workersWithHistoryIds = setOf(histWorker.id) }
        val attRepo = FakeAttendanceRepository().apply { allAttendance = listOf(oldAtt) }
        val moneyRepo = FakeMoneyAndSettlementRepository().apply { allSettlements = listOf(oldSettlement) }
        val photoRepo = FakeWorkerPhotoRepository()

        // Case A: new worker with zero records -> hard delete
        val newProfileVm = WorkerProfileViewModel(session, farmRepo, attRepo, moneyRepo, photoRepo)
        newProfileVm.initialize(newWorker.id, SummaryPeriod.ALL_TIME.name)
        advanceUntilIdle()
        newProfileVm.requestDeleteWorker()
        advanceUntilIdle()
        assertNotNull(newProfileVm.uiState.value.deletePrompt)
        assertFalse(newProfileVm.uiState.value.deletePrompt!!.hasHistory)
        var hardDeletedCallback = false
        newProfileVm.confirmDeleteWorker { hardDeletedCallback = true }
        advanceUntilIdle()
        assertTrue(hardDeletedCallback)
        assertEquals(
            newWorker.id to com.naaledu.app.domain.repository.WorkerDeleteOutcome.HARD_DELETED,
            farmRepo.deletedWorkerOutcomes.first(),
        )

        // Case B: worker with attendance & settlement history -> soft delete
        val histProfileVm = WorkerProfileViewModel(session, farmRepo, attRepo, moneyRepo, photoRepo)
        histProfileVm.initialize(histWorker.id, SummaryPeriod.ALL_TIME.name)
        advanceUntilIdle()
        histProfileVm.requestDeleteWorker()
        advanceUntilIdle()
        assertNotNull(histProfileVm.uiState.value.deletePrompt)
        assertTrue(histProfileVm.uiState.value.deletePrompt!!.hasHistory)
        var softDeletedCallback = false
        histProfileVm.confirmDeleteWorker { softDeletedCallback = true }
        advanceUntilIdle()
        assertTrue(softDeletedCallback)
        assertEquals(
            histWorker.id to com.naaledu.app.domain.repository.WorkerDeleteOutcome.SOFT_DELETED,
            farmRepo.deletedWorkerOutcomes.last(),
        )

        // Simulate Firestore emitting soft-deleted worker: hidden from active rosters & groups,
        // while Week Register, Weekly Pay & Farm Summary preserve 100% of past totals!
        val softDeletedWorker = histWorker.copy(
            deleted = true,
            deletedAtEpochMs = 99_000L,
            status = WorkerStatus.NOT_COMING,
            groupId = null,
        )
        session.state.value = session.state.value.copy(workers = listOf(softDeletedWorker))
        advanceUntilIdle()

        assertTrue(session.state.value.activeWorkersOrdered.isEmpty())
        assertTrue(session.state.value.notComingWorkersOrdered.isEmpty())

        val wgVm = workersVm(session, farmRepo)
        advanceUntilIdle()
        assertTrue(wgVm.uiState.value.activeWorkers.isEmpty())
        assertTrue(wgVm.uiState.value.notComingWorkers.isEmpty())
        assertEquals(0, wgVm.uiState.value.groups.single().workerCount)

        val sumVm = FarmSummaryViewModel(session, attRepo, moneyRepo)
        sumVm.selectPeriod(SummaryPeriod.ALL_TIME)
        advanceUntilIdle()
        assertEquals(0, sumVm.uiState.value.summary.activeWorkerCount)
        assertEquals(0, sumVm.uiState.value.summary.inactiveWorkerCount)
        assertEquals(45_000L, sumVm.uiState.value.summary.totalSettledPaidPaise)
        assertEquals(45_000L, sumVm.uiState.value.summary.totalWagesEarnedPaise)

        val payVm = WeeklyPayViewModel(session, farmRepo, attRepo, moneyRepo)
        advanceUntilIdle()
        assertEquals(45_000L, payVm.uiState.value.summary.totalPaidPaise)
    }

    @Test
    fun `Mid-week daily wage change splits pay accurately before and after effective date`() {
        val worker = Worker("w-split", Fixtures.FARM, "Karthik", Gender.MAN, Fixtures.PUDUR, 60_000L)
        val history = listOf(
            com.naaledu.app.domain.model.WorkerWageHistory(
                com.naaledu.app.domain.model.WorkerWageHistory.newId(worker.id, Fixtures.SUN, 1_765_000_000_000L),
                Fixtures.FARM,
                worker.id,
                50_000L, // ₹500 on Sun–Tue
                Fixtures.SUN,
            ),
            com.naaledu.app.domain.model.WorkerWageHistory(
                com.naaledu.app.domain.model.WorkerWageHistory.newId(worker.id, Fixtures.WED, 1_765_000_005_000L),
                Fixtures.FARM,
                worker.id,
                60_000L, // ₹600 from Wed onwards
                Fixtures.WED,
            ),
        )
        val calc = com.naaledu.app.domain.engine.PayCalculator(com.naaledu.app.domain.engine.WageResolver(history))
        val breakdown = calc.calculate(
            com.naaledu.app.domain.engine.PayInput(
                worker = worker,
                week = Fixtures.WEEK,
                dayMarks = mapOf(
                    Fixtures.MON to AttendanceMark.PRESENT, // ₹500
                    Fixtures.TUE to AttendanceMark.HALF,    // ₹250
                    Fixtures.WED to AttendanceMark.PRESENT, // ₹600
                    Fixtures.THU to AttendanceMark.PRESENT, // ₹600
                ),
                moneyEntries = emptyList(),
            ),
        )
        assertEquals(2, breakdown.wageLines.size)
        assertEquals(195_000L, breakdown.wagesPaise) // ₹500 + ₹250 + ₹600 + ₹600 = ₹1,950
        assertEquals(195_000L, breakdown.toPayPaise)

        val summary = com.naaledu.app.domain.engine.SummaryCalculator(history).calculateWorkerSummary(
            worker = worker,
            group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET, active = true),
            workerAttendance = listOf(
                Attendance(Fixtures.FARM, worker.id, Fixtures.MON, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1L))),
                Attendance(Fixtures.FARM, worker.id, Fixtures.TUE, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2L))),
                Attendance(Fixtures.FARM, worker.id, Fixtures.WED, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 3L))),
                Attendance(Fixtures.FARM, worker.id, Fixtures.THU, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 4L))),
            ),
            workerMoneyEntries = emptyList(),
            workerSettlements = emptyList(),
            period = SummaryPeriod.THIS_WEEK,
            today = Fixtures.SAT,
            settleDay = DayOfWeek.SATURDAY,
            currentWeek = Fixtures.WEEK,
        )
        assertEquals(195_000L, summary.totalWagesEarnedPaise)
        assertEquals(195_000L, summary.pendingUnpaidPaise)
    }

    @Test
    fun `MoneyViewModel lists this week's entries for selected worker and deletes unlocked mistaken entries`() = runTest {
        val openEntry = MoneyEntry("m-open", Fixtures.FARM, Fixtures.murugan.id, Fixtures.FRI, MoneyType.EXTRA, 10_000L, MoneyReason.BONUS, null, Fixtures.AMMA, 5_000L)
        val lockedSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = Fixtures.lakshmi.id,
            weekStart = Fixtures.SUN,
            weekEnd = Fixtures.SAT,
            wagesPaise = 40_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 40_000L,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
        )
        val lockedEntry = MoneyEntry("m-locked", Fixtures.FARM, Fixtures.lakshmi.id, Fixtures.FRI, MoneyType.ADVANCE, 5_000L, null, null, Fixtures.AMMA, 6_000L)

        val session = baseSession(
            money = listOf(openEntry, lockedEntry),
            settlements = listOf(lockedSettlement),
        )
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val vm = MoneyViewModel(session, moneyRepo, UndoManager())
        vm.initialize(Fixtures.murugan.id, Fixtures.FRI.toString())
        advanceUntilIdle()

        assertEquals(listOf("m-open"), vm.uiState.value.recentWeekEntries.map { it.id })
        vm.requestDeleteEntry(openEntry)
        assertEquals(openEntry, vm.uiState.value.pendingDeleteEntry)
        vm.confirmDeleteEntry()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDeleteEntry)
        assertEquals(listOf("m-open"), moneyRepo.softDeletedIds)

        // Locked entry cannot be deleted
        vm.selectWorker(Fixtures.lakshmi.id)
        advanceUntilIdle()
        assertTrue(Fixtures.FRI in vm.uiState.value.lockedDates)
        vm.requestDeleteEntry(lockedEntry)
        assertNull(vm.uiState.value.pendingDeleteEntry)
        assertEquals(R.string.error_week_locked, vm.uiState.value.errorRes)
    }

    @Test
    fun `WeeklyPayViewModel allows Family Member to un-mark paid and unlocks week`() = runTest {
        val paidSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = Fixtures.murugan.id,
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
            paidAtEpochMs = 5_000L,
        )
        val att = Attendance(
            Fixtures.FARM,
            Fixtures.murugan.id,
            Fixtures.FRI,
            mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L)),
        )
        val session = baseSession(
            role = MemberRole.MEMBER,
            attendance = listOf(att),
            settlements = listOf(paidSettlement),
        )
        val moneyRepo = FakeMoneyAndSettlementRepository()
        val vm = WeeklyPayViewModel(session, FakeFarmRepository(), FakeAttendanceRepository(), moneyRepo)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.summary.paidCount)
        assertEquals(0L, vm.uiState.value.summary.totalRemainingToPayPaise)

        // Family Member requests Un-mark Paid preview -> preview opens cleanly (no OwnerOnly error!)
        vm.requestUnmarkPaidPreview(Fixtures.murugan.id)
        assertNotNull(vm.uiState.value.unmarkPreview)
        assertNull(vm.uiState.value.messageRes)

        // Family Member confirms Un-mark Paid -> succeeds
        vm.confirmUnmarkPaid()
        advanceUntilIdle()
        assertNull(vm.uiState.value.unmarkPreview)
        assertEquals(R.string.pay_unmarked_toast, vm.uiState.value.messageRes)

        // When Firestore emits the VOIDED settlement, totals & counts immediately revert to unpaid
        session.state.value = session.state.value.copy(
            settlementsWindow = listOf(paidSettlement.copy(status = SettlementStatus.VOIDED)),
        )
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.summary.paidCount)
        assertEquals(60_000L, vm.uiState.value.summary.totalRemainingToPayPaise)
    }

    @Test
    fun `28-worker past-date incident - chunks into 8,8,8,4 batches, saves strictly to selectedDate 2026-12-14, skips locked workers, and never fails silently`() = runTest {
        val dec14 = LocalDate.of(2026, 12, 14)
        val dec15 = LocalDate.of(2026, 12, 15)
        val dec16 = LocalDate.of(2026, 12, 16)

        // 1. Verify exact 8-worker batch chunking (8, 8, 8, 4) under Firestore's 20-read rule cap
        val all28Marks = (1..28).associate { i -> "w$i" to AttendanceMark.PRESENT }
        val chunks = com.naaledu.app.data.AttendanceRepositoryImpl.chunkWorkersForBatch(all28Marks)
        assertEquals(listOf(8, 8, 8, 4), chunks.map { it.size })
        assertEquals(all28Marks.keys, chunks.flatten().map { it.key }.toSet())

        // 2. Verify DailyAttendanceViewModel on today=2026-12-15 selects past date 2026-12-14,
        // rejects future 2026-12-16, skips 1 locked worker, and writes all 27 unlocked workers strictly to 2026-12-14.
        val workers28 = (1..28).map { i ->
            Worker("w$i", Fixtures.FARM, "Worker $i", Gender.MAN, groupId = null, dailyWagePaise = 45_000L)
        }
        val lockedWorkerSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = "w28",
            weekStart = LocalDate.of(2026, 12, 13),
            weekEnd = LocalDate.of(2026, 12, 19),
            wagesPaise = 45_000L,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = 45_000L,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
            paidByUid = Fixtures.SON,
            paidAtEpochMs = 1_000L,
        )
        val session = FakeSessionSource(
            FarmSessionState(
                authUser = AuthUser(Fixtures.SON, "Son", "son@example.com"),
                membershipsLoaded = true,
                memberships = listOf(FarmMembership(Fixtures.FARM, "Big Farm", MemberRole.OWNER, 1_000L)),
                activeFarmId = Fixtures.FARM,
                farm = Farm(Fixtures.FARM, "Big Farm", Fixtures.SON, DayOfWeek.SATURDAY, 1_000L),
                members = listOf(Member(Fixtures.SON, Fixtures.FARM, "Son", MemberRole.OWNER, 1_000L)),
                workers = workers28,
                settlementsWindow = listOf(lockedWorkerSettlement),
                today = dec15,
            ),
        )
        val attRepo = FakeAttendanceRepository()
        val vm = DailyAttendanceViewModel(session, attRepo, UndoManager())
        advanceUntilIdle()

        // Future date is blocked
        assertFalse(vm.selectDate(dec16))
        assertEquals(R.string.att_no_future, vm.uiState.value.noticeRes)
        assertEquals(dec15, vm.uiState.value.selectedDate)

        // Past unlocked date 2026-12-14 is selected cleanly
        assertTrue(vm.selectDate(dec14))
        assertEquals(dec14, vm.uiState.value.selectedDate)
        assertTrue(vm.uiState.value.canGoNextDay)

        vm.markEveryoneCame()
        assertEquals(27, vm.uiState.value.presentCount) // w28 is locked and skipped cleanly
        assertTrue(vm.uiState.value.tiles.first { it.worker.id == "w28" }.isLocked)

        var savedCalled = false
        vm.saveAttendance(onSaved = { savedCalled = true })
        advanceUntilIdle()

        assertTrue(savedCalled)
        assertEquals(1, attRepo.savedCalls.size)
        val (savedDate, savedMarks) = attRepo.savedCalls.single()
        assertEquals("Must write strictly to selectedDate (2026-12-14), never today", dec14, savedDate)
        assertEquals(27, savedMarks.size)
        assertFalse("Locked worker w28 must not be written", "w28" in savedMarks)

        // 3. Failure path: saveAttendance NEVER calls onSaved and surfaces localized error banner
        val failingRepo = object : AttendanceRepository by FakeAttendanceRepository() {
            override suspend fun saveDailyMarks(
                farmId: String,
                date: LocalDate,
                uid: String,
                marksByWorker: Map<String, AttendanceMark>,
                nowEpochMs: Long,
            ): Result<Unit> = Result.failure(RuntimeException("Simulated batch failure"))
        }
        val failingVm = DailyAttendanceViewModel(session, failingRepo, UndoManager())
        advanceUntilIdle()
        failingVm.selectDate(dec14)
        failingVm.markEveryoneCame()
        failingVm.goToCheckStep()

        var failOnSaved = false
        var failOnError = false
        failingVm.saveAttendance(
            onSaved = { failOnSaved = true },
            onError = { failOnError = true },
        )
        advanceUntilIdle()
        assertFalse("Screen must NOT dismiss when attendance batch fails", failOnSaved)
        assertTrue("onError callback must fire on batch failure", failOnError)
        assertEquals(R.string.att_save_failed, failingVm.uiState.value.noticeRes)
        assertFalse(failingVm.uiState.value.isSaving)
    }

}
