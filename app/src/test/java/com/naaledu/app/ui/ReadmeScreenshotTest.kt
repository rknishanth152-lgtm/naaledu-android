package com.naaledu.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.NaaleduLocaleProvider
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.domain.engine.Fixtures
import com.naaledu.app.domain.engine.SummaryCalculator
import com.naaledu.app.domain.engine.SummaryPeriod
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
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.ui.attendance.DailyAttendanceScreen
import com.naaledu.app.ui.attendance.DailyAttendanceViewModel
import com.naaledu.app.ui.common.UndoManager
import com.naaledu.app.ui.home.HomeScreen
import com.naaledu.app.ui.home.HomeViewModel
import com.naaledu.app.ui.money.MoneyScreen
import com.naaledu.app.ui.money.MoneyViewModel
import com.naaledu.app.ui.pay.WeeklyPayScreen
import com.naaledu.app.ui.pay.WeeklyPayViewModel
import com.naaledu.app.ui.register.WeekRegisterScreen
import com.naaledu.app.ui.register.WeekRegisterViewModel
import com.naaledu.app.ui.summary.FarmSummaryContent
import com.naaledu.app.ui.summary.FarmSummaryUiState
import com.naaledu.app.ui.summary.WorkerProfileContent
import com.naaledu.app.ui.summary.WorkerProfileTab
import com.naaledu.app.ui.summary.WorkerProfileUiState
import com.naaledu.app.ui.workers.WorkersGroupsScreen
import com.naaledu.app.ui.workers.WorkersGroupsViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek

/**
 * Renders the English screenshots used in README.md (docs/screenshots/).
 * Skipped in normal test runs. Regenerate with:
 *   ./gradlew testDebugUnitTest -PreadmeShots --tests "*ReadmeScreenshotTest*"
 * All names and amounts are sample data.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-xxhdpi", application = Application::class)
class ReadmeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val outDir: File? = System.getProperty("naaledu.readmeShots")?.let(::File)

    private val today = Fixtures.SAT
    private val week = listOf(Fixtures.MON, Fixtures.TUE, Fixtures.WED, Fixtures.THU, Fixtures.FRI)

    private val groups = listOf(
        Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.TEAL),
        Group(Fixtures.KOVIL, Fixtures.FARM, "Kovil Street", GroupColor.VIOLET),
        Group("grp-melur", Fixtures.FARM, "Melur", GroupColor.BRONZE),
    )

    private val workers = listOf(
        Triple("Murugan", Gender.MAN, Fixtures.PUDUR) to 60_000L,
        Triple("Lakshmi", Gender.WOMAN, Fixtures.PUDUR) to 45_000L,
        Triple("Selvi", Gender.WOMAN, Fixtures.PUDUR) to 45_000L,
        Triple("Kannan", Gender.MAN, Fixtures.KOVIL) to 65_000L,
        Triple("Valli", Gender.WOMAN, Fixtures.KOVIL) to 45_000L,
        Triple("Raja", Gender.MAN, Fixtures.KOVIL) to 60_000L,
        Triple("Meena", Gender.WOMAN, "grp-melur") to 40_000L,
        Triple("Arumugam", Gender.MAN, "grp-melur") to 55_000L,
        Triple("Muthu", Gender.MAN, null) to 50_000L,
    ).mapIndexed { i, (t, wage) ->
        Worker("w$i", Fixtures.FARM, t.first, t.second, t.third, wage)
    }

    private fun mark(workerId: String, date: java.time.LocalDate, m: AttendanceMark, uid: String = Fixtures.SON) =
        Attendance(Fixtures.FARM, workerId, date, mapOf(uid to MemberMark(m, 1_000L)))

    private fun attendance(withConflict: Boolean = false): List<Attendance> = buildList<Attendance> {
        workers.forEachIndexed { i, w ->
            week.forEachIndexed { d, date ->
                val m = when {
                    i == 4 && d == 2 -> null
                    (i + d) % 7 == 3 -> AttendanceMark.HALF
                    else -> AttendanceMark.PRESENT
                }
                if (m != null) add(mark(w.id, date, m))
            }
        }
        // Last week (already paid): Mon-Sat present for everyone
        workers.forEach { w -> (1..6).forEach { add(mark(w.id, Fixtures.SUN.minusDays(7L - it), AttendanceMark.PRESENT)) } }
        // Saturday: roll call half done
        listOf(0, 1, 3, 5, 7).forEach { add(mark(workers[it].id, today, AttendanceMark.PRESENT)) }
        add(mark(workers[2].id, today, AttendanceMark.HALF))
        if (withConflict) {
            removeAll { it.workerId == workers[1].id && it.date == today }
            add(
                Attendance(
                    Fixtures.FARM, workers[1].id, today,
                    mapOf(
                        Fixtures.SON to MemberMark(AttendanceMark.PRESENT, 1_000L),
                        Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2_000L),
                    ),
                ),
            )
        }
    }

    private val money = listOf(
        MoneyEntry("m1", Fixtures.FARM, "w0", Fixtures.WED, MoneyType.EXTRA, 10_000L, MoneyReason.OVERTIME, null, Fixtures.SON, 1L),
        MoneyEntry("m2", Fixtures.FARM, "w3", Fixtures.TUE, MoneyType.ADVANCE, 100_000L, MoneyReason.FAMILY_NEED, null, Fixtures.AMMA, 2L),
        MoneyEntry("m3", Fixtures.FARM, "w5", Fixtures.THU, MoneyType.CUT, 5_000L, MoneyReason.CAME_LATE, null, Fixtures.SON, 3L),
        MoneyEntry("m4", Fixtures.FARM, "w1", Fixtures.FRI, MoneyType.EXTRA, 5_000L, MoneyReason.TEA_FOOD, null, Fixtures.AMMA, 4L),
        MoneyEntry("m5", Fixtures.FARM, "w7", Fixtures.MON, MoneyType.ADVANCE, 50_000L, MoneyReason.MEDICAL, null, Fixtures.SON, 5L),
    )

    private val lastWeekPaid = workers.map { w ->
        Settlement(
            farmId = Fixtures.FARM, workerId = w.id,
            weekStart = Fixtures.SUN.minusDays(7), weekEnd = Fixtures.SUN.minusDays(1),
            wagesPaise = w.dailyWagePaise * 6, extrasPaise = 0L, cutsPaise = 0L, advancesPaise = 0L,
            carriedInPaise = 0L, adjustmentPaise = 0L, paidAmountPaise = w.dailyWagePaise * 6,
            carriedOutPaise = 0L, status = SettlementStatus.PAID,
        )
    }

    private fun session(att: List<Attendance> = attendance()) = FakeSessionSource(
        FarmSessionState(
            authUser = AuthUser(Fixtures.SON, "Karthik", "owner@example.com"),
            membershipsLoaded = true,
            memberships = listOf(FarmMembership(Fixtures.FARM, "South Field Farm", MemberRole.OWNER, 1_000L)),
            activeFarmId = Fixtures.FARM,
            farm = Farm(Fixtures.FARM, "South Field Farm", Fixtures.SON, DayOfWeek.SATURDAY, 1_000L),
            members = listOf(
                Member(Fixtures.SON, Fixtures.FARM, "Karthik", MemberRole.OWNER, 1_000L, 2_000L),
                Member(Fixtures.AMMA, Fixtures.FARM, "Amma", MemberRole.MEMBER, 1_500L, 2_500L),
            ),
            groups = groups,
            workerWageHistory = emptyList(),
            workers = workers,
            attendanceWindow = att,
            moneyWindow = money,
            settlementsWindow = lastWeekPaid,
            today = today,
        ),
    )

    private fun shoot(name: String, content: @Composable () -> Unit, interact: () -> Unit = {}) {
        val dir = outDir
        assumeTrue("Run with -PreadmeShots to render README screenshots", dir != null)
        compose.setContent {
            NaaleduLocaleProvider(language = AppLanguage.ENGLISH) {
                NaaleduTheme(isTamil = false) { content() }
            }
        }
        compose.waitForIdle()
        interact()
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        dir!!.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun home() = shoot("02_home", {
        HomeScreen(AppLanguage.ENGLISH, {}, { _, _ -> }, {}, {}, {}, viewModel = HomeViewModel(session()))
    })

    @Test fun shotAttendance() = shoot("03_attendance", {
        DailyAttendanceScreen(
            language = AppLanguage.ENGLISH, initialDateIso = null, startAtCheckStep = false,
            onBackHome = {}, onOpenWeekRegister = {}, onOpenWeeklyPay = {},
            viewModel = DailyAttendanceViewModel(session(), FakeAttendanceRepository(), UndoManager()),
        )
    })

    @Test fun attendanceCheck() = shoot("04_check_and_save", {
        DailyAttendanceScreen(
            language = AppLanguage.ENGLISH, initialDateIso = null, startAtCheckStep = true,
            onBackHome = {}, onOpenWeekRegister = {}, onOpenWeeklyPay = {},
            viewModel = DailyAttendanceViewModel(session(attendance(withConflict = true)), FakeAttendanceRepository(), UndoManager()),
        )
    })

    @Test fun shotMoney() = shoot("05_money", {
        MoneyScreen(
            language = AppLanguage.ENGLISH, preselectedWorkerId = "w3", initialDateIso = null, onBackHome = {},
            viewModel = MoneyViewModel(session(), FakeMoneyAndSettlementRepository(), UndoManager()),
        )
    }, interact = {
        compose.onAllNodesWithText("₹200")[0].performClick()
        compose.waitForIdle()
    })

    @Test fun weeklyPay() = shoot("06_weekly_pay", {
        WeeklyPayScreen(
            language = AppLanguage.ENGLISH, initialWeekStartIso = null, onBackHome = {},
            onOpenMoneyForWorker = {}, onOpenConflictCheck = {},
            viewModel = WeeklyPayViewModel(session(), FakeFarmRepository(), FakeAttendanceRepository(), FakeMoneyAndSettlementRepository()),
        )
    }, interact = {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Kannan"))
        compose.onAllNodesWithText("Kannan")[0].performClick()
        compose.waitForIdle()
    })

    @Test fun weekRegister() = shoot("07_week_register", {
        WeekRegisterScreen(
            language = AppLanguage.ENGLISH, initialWeekStartIso = Fixtures.SUN.toString(),
            onBackHome = {}, onOpenWeeklyPay = {},
            viewModel = WeekRegisterViewModel(session(), FakeAttendanceRepository()),
        )
    })

    private fun workersVm() = WorkersGroupsViewModel(
        sessionSource = session(), farmRepository = FakeFarmRepository(),
        moneyRepository = FakeMoneyAndSettlementRepository(),
        photoRepository = FakeWorkerPhotoRepository(), undoManager = UndoManager(),
    )

    @Test fun workers() = shoot("08_workers", {
        WorkersGroupsScreen(AppLanguage.ENGLISH, 0, {}, {}, {}, {}, {}, viewModel = workersVm())
    })

    @Test fun groupsTab() = shoot("09_groups", {
        WorkersGroupsScreen(AppLanguage.ENGLISH, 1, {}, {}, {}, {}, {}, viewModel = workersVm())
    })

    @Test fun farmSummary() {
        val summary = SummaryCalculator(emptyList()).calculateFarmSummary(
            workers = workers, groups = groups, attendance = attendance(), moneyEntries = money,
            settlements = lastWeekPaid, period = SummaryPeriod.THIS_WEEK, today = today,
            settleDay = DayOfWeek.SATURDAY,
        )
        shoot("10_farm_summary", {
            FarmSummaryContent(
                uiState = FarmSummaryUiState(
                    activeFarmId = Fixtures.FARM, farmName = "South Field Farm",
                    period = SummaryPeriod.THIS_WEEK, today = today, summary = summary,
                ),
                language = AppLanguage.ENGLISH, onBackHome = {}, onSelectPeriod = {}, onOpenWorkerProfile = {},
            )
        })
    }

    @Test fun workerProfile() {
        val worker = workers.first()
        val summary = SummaryCalculator(emptyList()).calculateWorkerSummary(
            worker = worker, group = groups.first(),
            workerAttendance = attendance().filter { it.workerId == worker.id },
            workerMoneyEntries = money.filter { it.workerId == worker.id },
            workerSettlements = lastWeekPaid.filter { it.workerId == worker.id },
            period = SummaryPeriod.ALL_TIME, today = today, settleDay = DayOfWeek.SATURDAY,
        )
        shoot("11_worker_profile", {
            WorkerProfileContent(
                uiState = WorkerProfileUiState(
                    activeFarmId = Fixtures.FARM, period = SummaryPeriod.ALL_TIME,
                    selectedTab = WorkerProfileTab.ATTENDANCE, summary = summary, isOwner = true,
                    today = today, weekStart = Fixtures.SUN,
                ),
                language = AppLanguage.ENGLISH, onBack = {}, onSelectPeriod = {}, onSelectTab = {},
                onGiveMoney = {}, onTakePhoto = {}, onPickGallery = {},
                onUpdateWorker = { _, _, _, _, _ -> }, onSetDailyWage = { _, _ -> },
                onToggleStatus = {}, onDeleteMoneyEntry = {}, onDismissMessage = {},
            )
        })
    }
}
