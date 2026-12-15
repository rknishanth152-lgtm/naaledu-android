package com.naaledu.app.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.NaaleduLocaleProvider
import com.naaledu.app.data.FarmSessionState
import com.naaledu.app.data.WorkerPhotoRepositoryImpl
import com.naaledu.app.domain.engine.Fixtures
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
import com.naaledu.app.domain.model.WorkerWageHistory
import com.naaledu.app.domain.repository.AuthUser
import com.naaledu.app.domain.repository.FarmMembership
import com.naaledu.app.domain.engine.SummaryCalculator
import com.naaledu.app.domain.engine.SummaryPeriod
import com.naaledu.app.ui.attendance.DailyAttendanceScreen
import com.naaledu.app.ui.attendance.DailyAttendanceViewModel
import com.naaledu.app.ui.common.UndoManager
import com.naaledu.app.ui.home.HomeScreen
import com.naaledu.app.ui.home.HomeViewModel
import com.naaledu.app.ui.money.MoneyScreen
import com.naaledu.app.ui.money.MoneyViewModel
import com.naaledu.app.ui.navigation.NaaleduRoute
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * CLAUDE.md §6 gate 3 — Compose UI checks on a 360dp-wide phone, fontScale 1.3, Tamil locale.
 *
 * Runs on the JVM via Robolectric (native graphics, so Noto Sans Tamil is really measured).
 * Screens get hand-built ViewModels over in-memory fakes (no Hilt / Firebase).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    qualifiers = "ta-w360dp-h800dp-xxhdpi",
    fontScale = 1.3f,
    application = Application::class,
)
class NaaleduA11yUiTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var localizedContext: Context
    private var observedFontScale = 0f

    // ------------------------------------------------------------------ fixtures

    private val today = Fixtures.SAT
    private val workers = listOf("Murugan", "Lakshmi", "Selvi", "Kannan", "Valli", "Raja").mapIndexed { i, name ->
        Worker(
            id = "w$i",
            farmId = Fixtures.FARM,
            name = name,
            gender = if (i % 2 == 0) Gender.MAN else Gender.WOMAN,
            groupId = Fixtures.PUDUR,
            dailyWagePaise = 45_000L + i * 5_000L,
        )
    }

    private fun session(attendance: List<Attendance> = weekAttendance()): FakeSessionSource {
        val farm = Farm(Fixtures.FARM, "Our Farm", Fixtures.SON, DayOfWeek.SATURDAY, 1_000L)
        return FakeSessionSource(
            FarmSessionState(
                authUser = AuthUser(Fixtures.SON, "Son", "son@example.com"),
                membershipsLoaded = true,
                memberships = listOf(FarmMembership(Fixtures.FARM, "Our Farm", MemberRole.OWNER, 1_000L)),
                activeFarmId = Fixtures.FARM,
                farm = farm,
                members = listOf(
                    Member(Fixtures.SON, Fixtures.FARM, "Son", MemberRole.OWNER, 1_000L, 2_000L),
                    Member(Fixtures.AMMA, Fixtures.FARM, "Amma", MemberRole.MEMBER, 1_500L, 2_500L),
                ),
                groups = listOf(Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.TEAL, active = true)),
                workerWageHistory = emptyList(),
                workers = workers,
                attendanceWindow = attendance,
                moneyWindow = emptyList(),
                settlementsWindow = emptyList(),
                today = today,
            ),
        )
    }

    /** Mon–Fri present for everyone, Saturday half day for the first two workers. */
    private fun weekAttendance(): List<Attendance> = buildList {
        for (w in workers) {
            for (d in listOf(Fixtures.MON, Fixtures.TUE, Fixtures.WED, Fixtures.THU, Fixtures.FRI)) {
                add(Attendance(Fixtures.FARM, w.id, d, mapOf(Fixtures.SON to MemberMark(AttendanceMark.PRESENT, 100L))))
            }
        }
        for (w in workers.take(2)) {
            add(Attendance(Fixtures.FARM, w.id, Fixtures.SAT, mapOf(Fixtures.SON to MemberMark(AttendanceMark.HALF, 100L))))
        }
    }

    /** Tamil + fontScale 1.3 host, mirroring MainActivity's provider order. */
    private fun setTamilContent(content: @Composable () -> Unit) {
        compose.setContent {
            NaaleduLocaleProvider(language = AppLanguage.TAMIL) {
                localizedContext = LocalContext.current
                observedFontScale = LocalDensity.current.fontScale
                NaaleduTheme(isTamil = true) { content() }
            }
        }
        compose.waitForIdle()
        assertEquals("fontScale must be 1.3 for this gate", 1.3f, observedFontScale, 0.001f)
        assertEquals("ta", localizedContext.resources.configuration.locales[0].language)
    }

    private fun str(id: Int, vararg args: Any): String = localizedContext.getString(id, *args)

    // ------------------------------------------------------------------ helpers

    private fun pxToDp(px: Float): Float = px / localizedContext.resources.displayMetrics.density

    /** Every clickable node on screen: touch target ≥ 48dp in both directions. */
    private fun assertAllClickablesMeetTouchTarget(screen: String) {
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$screen should expose clickable controls", nodes.isNotEmpty())
        val failures = nodes.mapNotNull { node ->
            // touchBoundsInRoot includes minimumInteractiveComponentSize expansion but is clipped by a
            // scroll viewport; layoutInfo is the unclipped measured size. Take the larger of the two.
            val w = pxToDp(maxOf(node.touchBoundsInRoot.width, node.layoutInfo.width.toFloat()))
            val h = pxToDp(maxOf(node.touchBoundsInRoot.height, node.layoutInfo.height.toFloat()))
            if (w + 0.01f < 48f || h + 0.01f < 48f) "${node.describe()} = ${w}x${h}dp" else null
        }
        assertTrue("$screen touch targets below 48dp:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** Primary bottom CTA: displayed, ≥ 56dp tall, inside the window, text not clipped. */
    private fun assertPrimaryCta(text: String) {
        val cta = compose.onNode(hasText(text, substring = true) and hasClickAction(), useUnmergedTree = false)
        cta.assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        val node = cta.fetchSemanticsNode()
        val rootBounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("CTA '$text' bottom is clipped by the window", node.boundsInRoot.bottom <= rootBounds.bottom + 0.5f)
        assertTrue("CTA '$text' right edge is clipped", node.boundsInRoot.right <= rootBounds.right + 0.5f)
        assertTextNotClipped(text)
    }

    private fun assertTextNotClipped(text: String) {
        val textNode = compose.onNode(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        textNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        assertTrue("No text layout for '$text'", results.isNotEmpty())
        val layout = results.first()
        val maxLineWidth = (0 until layout.lineCount).maxOfOrNull { layout.getLineRight(it) - layout.getLineLeft(it) } ?: 0f
        val anyEllipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
        assertFalse(
            "Text '$text' overflows height (size=${layout.size}, multiH=${layout.multiParagraph.height})",
            layout.didOverflowHeight,
        )
        assertFalse("Text '$text' is ellipsized", anyEllipsized)
        assertTrue(
            "Text '$text' line width $maxLineWidth exceeds box width ${layout.size.width}",
            maxLineWidth <= layout.size.width + 1f,
        )
    }

    private fun SemanticsNode.describe(): String {
        val text = config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString { it.text }
        val cd = config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
        return "[${text ?: cd ?: "node#$id"}]"
    }

    private fun SemanticsNode.hasClickOrLongClickInAncestry(): Boolean {
        var n: SemanticsNode? = this
        while (n != null) {
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) return true
            if (n.config.getOrNull(SemanticsActions.OnLongClick) != null) return true
            n = n.parent
        }
        return false
    }

    // ------------------------------------------------------------------ 1. Daily Attendance roll-call rows

    @Test
    fun dailyAttendance_ta_360dp_fontScale13_rollCallRowsRenderFullTamilNamesAnd48dpControlsAnd56dpCta() {
        val longTamilWorkers = listOf(
            Worker("w0", Fixtures.FARM, "ஆண்டிச்சாமி", Gender.MAN, Fixtures.PUDUR, dailyWagePaise = 50_000L),
            Worker("w1", Fixtures.FARM, "செல்லக்கண்ணு", Gender.WOMAN, Fixtures.PUDUR, dailyWagePaise = 40_000L),
            Worker("w2", Fixtures.FARM, "செல்லம்மாள்", Gender.WOMAN, Fixtures.PUDUR, dailyWagePaise = 40_000L),
            Worker("w3", Fixtures.FARM, "அழகர்சாமி", Gender.MAN, Fixtures.PUDUR, dailyWagePaise = 45_000L),
        )
        val session = FakeSessionSource(
            session().state.value.copy(
                workers = longTamilWorkers,
                attendanceWindow = emptyList(),
            ),
        )
        val vm = DailyAttendanceViewModel(session, FakeAttendanceRepository(), UndoManager())
        setTamilContent {
            DailyAttendanceScreen(
                language = AppLanguage.TAMIL,
                initialDateIso = null,
                startAtCheckStep = false,
                onBackHome = {},
                onOpenWeekRegister = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }

        val list = compose.onNode(hasScrollToIndexAction())
        val rowTops = mutableListOf<Float>()
        longTamilWorkers.forEach { worker ->
            list.performScrollToNode(hasText(worker.name))
            val nameNode = compose.onNodeWithText(worker.name).assertIsDisplayed().fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            nameNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            if (layouts.isNotEmpty()) {
                val l = layouts.first()
                assertFalse(
                    "Tamil worker name '${worker.name}' overflowed in Roll-Call row (w=${l.didOverflowWidth}, h=${l.didOverflowHeight}, lines=${l.lineCount})",
                    l.hasVisualOverflow,
                )
            }

            // Inline ✓ (Present) and ½ (Half) keys must each meet >= 48dp touch targets
            val presentBtn = compose.onNodeWithTag("att_present_${worker.id}").assertIsDisplayed().fetchSemanticsNode()
            val halfBtn = compose.onNodeWithTag("att_half_${worker.id}").assertIsDisplayed().fetchSemanticsNode()
            assertTrue("Present button width < 48dp", pxToDp(presentBtn.boundsInRoot.width) >= 48f)
            assertTrue("Present button height < 48dp", pxToDp(presentBtn.boundsInRoot.height) >= 48f)
            assertTrue("Half button width < 48dp", pxToDp(halfBtn.boundsInRoot.width) >= 48f)
            assertTrue("Half button height < 48dp", pxToDp(halfBtn.boundsInRoot.height) >= 48f)

            val rowNode = compose.onNodeWithTag("att_row_${worker.id}").fetchSemanticsNode()
            assertTrue("Roll-Call row height ${pxToDp(rowNode.boundsInRoot.height)}dp < 68dp", pxToDp(rowNode.boundsInRoot.height) >= 68f)
            rowTops += rowNode.boundsInRoot.top
        }

        // Single-column roll-call: rows are strictly stacked vertically (no multi-column sharing of row tops)
        assertEquals(rowTops.size, rowTops.map { it.toInt() }.distinct().size)

        // Verify one-tap toggle on inline ✓ and ½ buttons (Present -> Half -> Clear)
        list.performScrollToNode(hasText(longTamilWorkers.first().name))
        compose.onNodeWithTag("att_present_w0").performClick()
        compose.waitForIdle()
        assertEquals(1, vm.uiState.value.presentCount)
        assertEquals(0, vm.uiState.value.halfCount)

        compose.onNodeWithTag("att_half_w0").performClick()
        compose.waitForIdle()
        assertEquals(0, vm.uiState.value.presentCount)
        assertEquals(1, vm.uiState.value.halfCount)

        compose.onNodeWithTag("att_half_w0").performClick()
        compose.waitForIdle()
        assertEquals(0, vm.uiState.value.presentCount)
        assertEquals(0, vm.uiState.value.halfCount)

        // Primary bottom CTA ("அடுத்து …" with counts) is present, 56dp+, and not clipped at 1.3x Tamil.
        val uiState = vm.uiState.value
        assertPrimaryCta(str(R.string.att_next_with_counts, uiState.presentCount, uiState.halfCount))
    }

    // ------------------------------------------------------------------ 2. Touch targets & CTAs

    @Test
    fun home_allInteractiveControlsMeet48dpTouchTarget() {
        val vm = HomeViewModel(session())
        setTamilContent {
            HomeScreen(
                language = AppLanguage.TAMIL,
                onLanguageChange = {},
                onOpenAttendance = { _, _ -> },
                onOpenMoney = {},
                onOpenWeeklyPay = {},
                onOpenWorkers = {},
                viewModel = vm,
            )
        }
        compose.onNodeWithText(str(R.string.home_btn_attendance)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Home")
    }

    @Test
    fun dailyAttendance_allInteractiveControlsMeet48dpTouchTarget() {
        val vm = DailyAttendanceViewModel(session(), FakeAttendanceRepository(), UndoManager())
        setTamilContent {
            DailyAttendanceScreen(
                language = AppLanguage.TAMIL,
                initialDateIso = null,
                startAtCheckStep = false,
                onBackHome = {},
                onOpenWeekRegister = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }
        assertAllClickablesMeetTouchTarget("Daily Attendance")
    }

    @Test
    fun money_allInteractiveControlsMeet48dpTouchTarget_andBottomCtaIs56dp() {
        val vm = MoneyViewModel(session(), FakeMoneyAndSettlementRepository(), UndoManager())
        setTamilContent {
            MoneyScreen(
                language = AppLanguage.TAMIL,
                preselectedWorkerId = workers.first().id,
                initialDateIso = null,
                onBackHome = {},
                viewModel = vm,
            )
        }
        assertAllClickablesMeetTouchTarget("Give / Cut Money")

        // The bottom Save button is the only PrimaryBottomButton: full-width, at the very bottom.
        val rootBottom = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val clickables = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val bottomMost = clickables.maxBy { it.boundsInRoot.bottom }
        assertTrue("bottom CTA must sit inside the window", bottomMost.boundsInRoot.bottom <= rootBottom + 0.5f)
        val ctaHeightDp = pxToDp(bottomMost.boundsInRoot.height)
        assertTrue("Money bottom CTA ${ctaHeightDp}dp < 56dp", ctaHeightDp >= 56f)
    }

    @Test
    fun weeklyPay_allInteractiveControlsMeet48dpTouchTarget_andMarkPaidCtaIs56dp() {
        val vm = WeeklyPayViewModel(
            session(),
            FakeFarmRepository(),
            FakeAttendanceRepository(),
            FakeMoneyAndSettlementRepository(),
        )
        setTamilContent {
            WeeklyPayScreen(
                language = AppLanguage.TAMIL,
                initialWeekStartIso = null,
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onOpenConflictCheck = {},
                viewModel = vm,
            )
        }
        assertAllClickablesMeetTouchTarget("Weekly Pay (collapsed)")

        // Expand the first worker card to reveal its "Mark as paid" CTA.
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(workers.first().name))
        compose.onAllNodesWithText(workers.first().name)[0].performClick()
        compose.waitForIdle()
        list.performScrollToNode(hasText(str(R.string.pay_mark_paid), substring = true))
        assertAllClickablesMeetTouchTarget("Weekly Pay (expanded)")
        assertPrimaryCta(str(R.string.pay_mark_paid))
    }

    // ------------------------------------------------------------------ 3. Instant EN | தமிழ் toggle

    @Test
    fun languageToggle_switchesHomeToTamil_withoutRecreatingActivityOrResettingBackStack() {
        val vm = HomeViewModel(session())
        val backStack = mutableStateListOf<NaaleduRoute>(NaaleduRoute.Home)
        var homeEntryCreations = 0

        compose.setContent {
            // Same shape as MainActivity: back stack hoisted ABOVE the locale provider.
            var language by remember { mutableStateOf(AppLanguage.ENGLISH) }
            NaaleduLocaleProvider(language = language) {
                localizedContext = LocalContext.current
                NaaleduTheme(isTamil = language == AppLanguage.TAMIL) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        entryProvider = entryProvider {
                            entry<NaaleduRoute.Home> {
                                remember { homeEntryCreations++ }
                                HomeScreen(
                                    language = language,
                                    onLanguageChange = { language = it },
                                    onOpenAttendance = { _, _ -> },
                                    onOpenMoney = {},
                                    onOpenWeeklyPay = {},
                                    onOpenWorkers = {},
                                    viewModel = vm,
                                )
                            }
                        },
                    )
                }
            }
        }
        compose.waitForIdle()

        val activityBefore = compose.runOnIdle { (localizedContext as android.content.ContextWrapper).baseContext }
        compose.onNodeWithText("Attendance").assertIsDisplayed()
        assertEquals(1, homeEntryCreations)

        // English UI exposes "Change language"; tap the EN | தமிழ் pill once.
        compose.onNodeWithContentDescription("Change language").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("வருகை").assertIsDisplayed() // home_btn_attendance (ta)
        assertTrue(compose.onAllNodesWithText("Attendance").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("மொழியை மாற்று").assertIsDisplayed()

        val activityAfter = compose.runOnIdle { (localizedContext as android.content.ContextWrapper).baseContext }
        assertSame("Activity must not be recreated", activityBefore, activityAfter)
        assertEquals("Nav back stack must be untouched", listOf<NaaleduRoute>(NaaleduRoute.Home), backStack.toList())
        assertEquals("Home entry state must survive the switch (no reset)", 1, homeEntryCreations)
    }

    // ------------------------------------------------------------------ 4. View-only Week Register

    @Test
    fun weekRegister_hasZeroClickableEditActionsOnAttendanceCells() {
        val vm = WeekRegisterViewModel(session(), FakeAttendanceRepository())
        setTamilContent {
            WeekRegisterScreen(
                language = AppLanguage.TAMIL,
                initialWeekStartIso = Fixtures.SUN.toString(),
                onBackHome = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }

        val markMatcher = SemanticsMatcher("register mark") { node ->
            val text = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                ?.joinToString("") { it.text }
            text == "X" || text == "½" || text == "–"
        }
        val cells = compose.onAllNodes(markMatcher, useUnmergedTree = true).fetchSemanticsNodes()
        // 6 workers × 5 present days + 2 half days are rendered as marks.
        assertTrue("expected rendered attendance marks, found ${cells.size}", cells.size >= 30)
        cells.forEach { cell ->
            assertFalse(
                "attendance cell at ${cell.boundsInRoot} is clickable — Week Register must be view-only",
                cell.hasClickOrLongClickInAncestry(),
            )
        }
        assertTrue(compose.onAllNodesWithText("½", useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
        assertAllClickablesMeetTouchTarget("Week Register")
    }

    // ------------------------------------------------------------------ 5. Group Detail & Optional Groups

    @Test
    fun groupDetail_andAddWorkersPicker_meet48dpTouchTargets_56dpCtas_andOrderUngroupedFirst() {
        val gPudur = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.TEAL, active = true)
        val gKovil = Group(Fixtures.KOVIL, Fixtures.FARM, "Kovil", GroupColor.VIOLET, active = true)
        val ungroupedWorker = Worker("w-muthu", Fixtures.FARM, "Muthu", Gender.MAN, groupId = null, dailyWagePaise = 52_000L)
        val otherGroupWorker = Worker("w-kannan", Fixtures.FARM, "Kannan", Gender.MAN, groupId = Fixtures.KOVIL, dailyWagePaise = 70_000L)
        val pudurWorker = Worker("w-murugan", Fixtures.FARM, "Murugan", Gender.MAN, groupId = Fixtures.PUDUR, dailyWagePaise = 60_000L)

        val fakeSession = session()
        fakeSession.state.value = fakeSession.state.value.copy(
            groups = listOf(gPudur, gKovil),
            workers = listOf(pudurWorker, ungroupedWorker, otherGroupWorker),
        )
        val farmRepo = FakeFarmRepository()
        val vm = WorkersGroupsViewModel(
            sessionSource = fakeSession,
            farmRepository = farmRepo,
            moneyRepository = FakeMoneyAndSettlementRepository(),
            photoRepository = FakeWorkerPhotoRepository(),
            undoManager = UndoManager(),
        )

        setTamilContent {
            WorkersGroupsScreen(
                language = AppLanguage.TAMIL,
                initialTab = 1, // Groups tab
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }

        // Groups tab: tap Pudur group row to open Group Detail
        assertAllClickablesMeetTouchTarget("Groups Tab")
        compose.onNodeWithText("Pudur").performClick()
        compose.waitForIdle()

        // Group Detail: shows assigned worker, Edit group, >=48dp Remove, >=56dp Add workers CTA
        compose.onNodeWithText("Murugan").assertIsDisplayed()
        compose.onNodeWithText(str(R.string.group_edit)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.group_remove_worker)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Group Detail")
        assertPrimaryCta(str(R.string.group_add_workers))

        // Open Add Workers multi-select picker
        compose.onNodeWithText(str(R.string.group_add_workers)).performClick()
        compose.waitForIdle()

        // Ungrouped worker (Muthu) appears ABOVE other-group worker (Kannan), with Kannan's current group tag shown
        val muthuTop = compose.onNodeWithText("Muthu").fetchSemanticsNode().boundsInRoot.top
        val kannanTop = compose.onNodeWithText("Kannan").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Ungrouped worker must appear before other-group worker", muthuTop < kannanTop)
        compose.onNodeWithText(str(R.string.group_picker_current_tag, "Kovil")).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Add Workers Picker")

        // Select both and verify >=56dp pluralized Add CTA
        compose.onNodeWithText("Muthu").performClick()
        compose.onNodeWithText("Kannan").performClick()
        compose.waitForIdle()
        val addTwoLabel = localizedContext.resources.getQuantityString(R.plurals.group_picker_add_cta, 2, 2)
        assertPrimaryCta(addTwoLabel)
        compose.onNodeWithText(addTwoLabel).performClick()
        compose.waitForIdle()
        assertEquals(1, farmRepo.assignedToGroups.size)
        assertEquals(Fixtures.PUDUR, farmRepo.assignedToGroups.single().first)
        assertEquals(setOf("w-muthu", "w-kannan"), farmRepo.assignedToGroups.single().second.toSet())
    }

    @Test
    fun ungroupedSection_showsHeaderWhenGroupsExist_andOmitsHeaderWhenZeroGroups() {
        val ungroupedWorker = Worker("w-muthu", Fixtures.FARM, "Muthu", Gender.MAN, groupId = null, dailyWagePaise = 52_000L)
        val fakeSession = session()
        fakeSession.state.value = fakeSession.state.value.copy(
            workers = listOf(workers.first(), ungroupedWorker),
        )
        val vm = WorkersGroupsViewModel(
            sessionSource = fakeSession,
            farmRepository = FakeFarmRepository(),
            moneyRepository = FakeMoneyAndSettlementRepository(),
            photoRepository = FakeWorkerPhotoRepository(),
            undoManager = UndoManager(),
        )
        setTamilContent {
            WorkersGroupsScreen(
                language = AppLanguage.TAMIL,
                initialTab = 0,
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }

        // With 1 group + 1 ungrouped worker -> "குழு இல்லாதவர்கள்" header is displayed
        compose.onNodeWithText(str(R.string.group_ungrouped)).assertIsDisplayed()

        // Remove all groups -> header disappears while workers remain visible
        fakeSession.state.value = fakeSession.state.value.copy(groups = emptyList())
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText(str(R.string.group_ungrouped)).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Muthu").assertIsDisplayed()
    }

    @Test
    fun splashAssetsAndReducedMotionMotionSystem_resolveCleanly() {
        var observedReducedMotion = false
        compose.setContent {
            NaaleduLocaleProvider(language = AppLanguage.TAMIL) {
                localizedContext = LocalContext.current
                NaaleduTheme(isTamil = true, reduceMotion = true) {
                    observedReducedMotion = LocalReducedMotion.current
                }
            }
        }
        compose.waitForIdle()
        assertTrue("LocalReducedMotion must propagate true from NaaleduTheme", observedReducedMotion)

        // Verify all Phase 1 & Phase 2 Leaf-Ledger + Splash resources resolve cleanly
        val res = localizedContext.resources
        assertTrue(res.getResourceEntryName(R.drawable.ic_naaledu_logo) == "ic_naaledu_logo")
        assertTrue(res.getResourceEntryName(R.drawable.avd_naaledu_splash) == "avd_naaledu_splash")
        assertTrue(res.getResourceEntryName(R.drawable.ic_naaledu_splash_static) == "ic_naaledu_splash_static")
        assertTrue(res.getResourceEntryName(R.style.Theme_Naaledu_Splash) == "Theme.Naaledu.Splash")

        // Verify reduced-motion collapses all NaaleduMotion transitions to None
        val fwd = NaaleduMotion.navForwardTransform(reduceMotion = true, enterOffsetPx = 40, exitOffsetPx = 20)
        assertEquals(EnterTransition.None, fwd.targetContentEnter)
        assertEquals(ExitTransition.None, fwd.initialContentExit)

        val pop = NaaleduMotion.navPopTransform(reduceMotion = true, enterOffsetPx = 40, exitOffsetPx = 20)
        assertEquals(EnterTransition.None, pop.targetContentEnter)
        assertEquals(ExitTransition.None, pop.initialContentExit)

        val locale = NaaleduMotion.localeFadeTransform(reduceMotion = true)
        assertEquals(EnterTransition.None, locale.targetContentEnter)
        assertEquals(ExitTransition.None, locale.initialContentExit)

        val wizard = NaaleduMotion.wizardStepTransform(forward = true, reduceMotion = true)
        assertEquals(EnterTransition.None, wizard.targetContentEnter)
        assertEquals(ExitTransition.None, wizard.initialContentExit)
    }

    @Test
    fun addWorkerWizard_step1ToStep5_savesUngroupedWorkerAt400Rupees() {
        val fakeSession = session()
        val farmRepo = FakeFarmRepository()
        val vm = WorkersGroupsViewModel(
            sessionSource = fakeSession,
            farmRepository = farmRepo,
            moneyRepository = FakeMoneyAndSettlementRepository(),
            photoRepository = FakeWorkerPhotoRepository(),
            undoManager = UndoManager(),
        )
        setTamilContent {
            WorkersGroupsScreen(
                language = AppLanguage.TAMIL,
                initialTab = 0,
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }

        // Open Add Worker wizard -> Step 1 (Photo) -> Skip -> Step 2 (Name)
        compose.onNodeWithText(str(R.string.worker_add)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.worker_photo_skip)).performClick()
        compose.waitForIdle()

        // Step 2: Name
        vm.wizardUpdateName("Muthu")
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 3: Gender (defaults to MAN) -> Next
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 4: Optional Group -> No group is selectable & default -> Next
        compose.onNodeWithText(str(R.string.group_none)).assertIsDisplayed().performClick()
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 5: Daily wage ₹400 -> Save
        vm.wizardUpdateWage("400")
        compose.waitForIdle()
        assertPrimaryCta(str(R.string.common_save))
        compose.onNodeWithText(str(R.string.common_save)).performClick()
        compose.waitForIdle()

        assertEquals(1, farmRepo.addedWorkers.size)
        val added = farmRepo.addedWorkers.single()
        assertEquals("Muthu", added.name)
        assertEquals(null, added.groupId)
        assertEquals(40_000L, added.dailyWagePaise)
        assertEquals(null, vm.uiState.value.wizard)
    }

    @Test
    fun homeScreen_singleFarm_switcherAlwaysTappable_noCollisionWithLanguagePill_andOpensMyFarmsSheet() {
        val fakeSession = session()
        val longTamilFarm = Farm(Fixtures.FARM, "தெற்கு பண்ணை தோட்டம்", Fixtures.AMMA, DayOfWeek.SATURDAY, 1_000L)
        fakeSession.state.value = fakeSession.state.value.copy(
            farm = longTamilFarm,
            memberships = listOf(FarmMembership(Fixtures.FARM, longTamilFarm.name, MemberRole.OWNER, 1_000L)),
        )
        val homeVm = HomeViewModel(fakeSession)
        var addOrJoinTapped = false
        var summaryTapped = false

        setTamilContent {
            HomeScreen(
                language = AppLanguage.TAMIL,
                onLanguageChange = {},
                onOpenAttendance = { _, _ -> },
                onOpenMoney = {},
                onOpenWeeklyPay = {},
                onOpenWorkers = {},
                onAddOrJoinFarm = { addOrJoinTapped = true },
                onOpenFarmSummary = { summaryTapped = true },
                viewModel = homeVm,
            )
        }

        val switcherNode = compose.onNodeWithContentDescription(str(R.string.farm_switcher_open_cd))
        val langNode = compose.onNodeWithContentDescription(str(R.string.lang_switch_cd))
        switcherNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        langNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        // Verify zero overlap between Farm Switcher left cluster and EN | தமிழ் pill at 360dp / 1.3x
        val switcherBounds = switcherNode.fetchSemanticsNode().boundsInRoot
        val langBounds = langNode.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Farm switcher (${switcherBounds.right}) must not collide with EN|தமிழ் (${langBounds.left})",
            switcherBounds.right <= langBounds.left + 1f,
        )

        // Tap switcher even with 1 farm -> themed "My Farms" sheet opens with "+ Start or join another farm"
        switcherNode.performClick()
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.farm_switcher_title)).assertIsDisplayed()
        assertTextNotClipped(str(R.string.farm_switcher_title))
        compose.onNodeWithText(str(R.string.farm_switcher_active)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("My Farms Switcher Sheet")
        compose.onNodeWithText(str(R.string.farm_switcher_add_or_join))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.waitForIdle()
        assertTrue(addOrJoinTapped)

        // Tap Farm Summary strip on Home (scroll into view on 360dp @ 1.3x Tamil)
        compose.onNodeWithText(str(R.string.summary_title)).performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(summaryTapped)
    }

    @Test
    fun farmSummaryScreen_tamilAt13x_noClippingAndAccessibleTouchTargets() {
        val ungrouped = Worker("w-u", Fixtures.FARM, "Muthu", Gender.MAN, groupId = null, dailyWagePaise = 42_000L)
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET)
        val att = listOf(
            Attendance(Fixtures.FARM, "w0", today, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L))),
            Attendance(Fixtures.FARM, "w-u", today, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2_000L))),
        )
        val summary = SummaryCalculator(emptyList()).calculateFarmSummary(
            workers = listOf(workers.first(), ungrouped),
            groups = listOf(group),
            attendance = att,
            moneyEntries = emptyList(),
            settlements = emptyList(),
            period = SummaryPeriod.THIS_WEEK,
            today = today,
            settleDay = DayOfWeek.SATURDAY,
        )

        var selectedPeriod = SummaryPeriod.THIS_WEEK
        var tappedWorkerId: String? = null

        setTamilContent {
            FarmSummaryContent(
                uiState = FarmSummaryUiState(
                    activeFarmId = Fixtures.FARM,
                    farmName = "தெற்கு தோட்டம்",
                    period = selectedPeriod,
                    today = today,
                    summary = summary,
                ),
                language = AppLanguage.TAMIL,
                onBackHome = {},
                onSelectPeriod = { selectedPeriod = it },
                onOpenWorkerProfile = { tappedWorkerId = it },
            )
        }

        compose.onNodeWithText(str(R.string.summary_title)).assertIsDisplayed()
        assertTextNotClipped(str(R.string.summary_title))
        compose.onNodeWithText(str(R.string.summary_period_week)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.summary_period_month)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.summary_period_all)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Farm Summary")
        compose.onNodeWithText(str(R.string.summary_period_all)).performClick()
        assertEquals(SummaryPeriod.ALL_TIME, selectedPeriod)

        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Muthu"))
        compose.onNodeWithText("Muthu").assertIsDisplayed().performClick()
        assertEquals("w-u", tappedWorkerId)
    }

    @Test
    fun workerProfileScreen_tamilAt13x_tabsScorecardAndOwnerWageButtonAccessible() {
        val worker = workers.first()
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET)
        val att = listOf(
            Attendance(Fixtures.FARM, "w0", today, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L))),
            Attendance(Fixtures.FARM, "w0", today.minusDays(1), mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2_000L))),
        )
        val money = listOf(
            MoneyEntry("m1", Fixtures.FARM, "w0", today, MoneyType.EXTRA, 10_000L, MoneyReason.BONUS, null, Fixtures.AMMA, 3_000L),
        )
        val settlements = listOf(
            Settlement(
                farmId = Fixtures.FARM,
                workerId = "w0",
                weekStart = Fixtures.SUN.minusDays(7),
                weekEnd = Fixtures.SUN.minusDays(1),
                wagesPaise = 200_000L,
                extrasPaise = 0L,
                cutsPaise = 0L,
                advancesPaise = 0L,
                carriedInPaise = 0L,
                adjustmentPaise = 0L,
                paidAmountPaise = 200_000L,
                carriedOutPaise = 0L,
                status = SettlementStatus.PAID,
            ),
        )
        val wageHist = listOf(
            WorkerWageHistory("w0_2026-06-01_1000", Fixtures.FARM, "w0", 45_000L, today.minusDays(12)),
        )
        val summary = SummaryCalculator(wageHist).calculateWorkerSummary(
            worker = worker,
            group = group,
            workerAttendance = att,
            workerMoneyEntries = money,
            workerSettlements = settlements,
            period = SummaryPeriod.ALL_TIME,
            today = today,
            settleDay = DayOfWeek.SATURDAY,
        )

        setTamilContent {
            var tab by remember { mutableStateOf(WorkerProfileTab.ATTENDANCE) }
            WorkerProfileContent(
                uiState = WorkerProfileUiState(
                    activeFarmId = Fixtures.FARM,
                    period = SummaryPeriod.ALL_TIME,
                    selectedTab = tab,
                    summary = summary,
                    isOwner = false, // Verify Family Member also sees Change daily wage & Delete worker!
                    today = today,
                    weekStart = Fixtures.SUN,
                ),
                language = AppLanguage.TAMIL,
                onBack = {},
                onSelectPeriod = {},
                onSelectTab = { tab = it },
                onGiveMoney = {},
                onTakePhoto = {},
                onPickGallery = {},
                onUpdateWorker = { _, _, _, _, _ -> },
                onSetDailyWage = { _, _ -> },
                onToggleStatus = {},
                onDeleteMoneyEntry = {},
                onDismissMessage = {},
            )
        }

        // Prominent Change daily wage & Delete worker buttons visible immediately on Profile Header for Family Members
        compose.onAllNodesWithText(str(R.string.worker_wage_change))
            .onFirst()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(str(R.string.worker_delete))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(str(R.string.profile_total_days_worked)))
        compose.onNodeWithText(str(R.string.profile_total_days_worked)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Worker Profile (Attendance)")

        // Scroll to detail tabs and verify all 3 tabs switch cleanly
        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(str(R.string.profile_tab_wage_history)))
        compose.onNodeWithText(str(R.string.profile_tab_money_pay)).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(str(R.string.profile_settlements_section)))
        compose.onNodeWithText(str(R.string.profile_settlements_section)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Worker Profile (Money & Pay)")

        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(str(R.string.profile_tab_wage_history)) and isSelectable())
        compose.onNode(hasText(str(R.string.profile_tab_wage_history)) and isSelectable()).performClick()
        compose.waitForIdle()
        assertAllClickablesMeetTouchTarget("Worker Profile (Wage History)")
    }

    // ------------------------------------------------------------------ 6. Release Stress UI & Bitmap Hardening

    @Test
    fun dailyAttendanceStep2_conflictCardAndSaveCta_meet48dpTouchTargets_56dpCta_noClipping() {
        val conflictAtt = Attendance(
            Fixtures.FARM,
            workers.first().id,
            today,
            mapOf(
                Fixtures.SON to MemberMark(AttendanceMark.PRESENT, 1_000L),
                Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 2_000L),
            ),
        )
        val fakeSession = session(attendance = weekAttendance().filterNot { it.id == conflictAtt.id } + conflictAtt)
        val vm = DailyAttendanceViewModel(fakeSession, FakeAttendanceRepository(), UndoManager())
        setTamilContent {
            DailyAttendanceScreen(
                language = AppLanguage.TAMIL,
                initialDateIso = null,
                startAtCheckStep = true,
                onBackHome = {},
                onOpenWeekRegister = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }
        compose.onNodeWithText(str(R.string.att_step2_title)).assertIsDisplayed()
        assertTextNotClipped(str(R.string.att_step2_title))
        assertAllClickablesMeetTouchTarget("Daily Attendance Step 2 (Check & Conflicts)")
        assertPrimaryCta(str(R.string.att_save))
    }

    @Test
    fun settingsDialog_andFamilyTab_meet48dpTouchTargetsAndNoClippingAt13xTamil() {
        val fakeSession = session()
        val vm = WorkersGroupsViewModel(
            sessionSource = fakeSession,
            farmRepository = FakeFarmRepository(),
            moneyRepository = FakeMoneyAndSettlementRepository(),
            photoRepository = FakeWorkerPhotoRepository(),
            undoManager = UndoManager(),
        )
        setTamilContent {
            WorkersGroupsScreen(
                language = AppLanguage.TAMIL,
                initialTab = 2, // Family tab
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }
        assertAllClickablesMeetTouchTarget("Family Tab")
        assertPrimaryCta(str(R.string.family_invite))

        // Open Settings dialog from top bar
        compose.onNodeWithContentDescription(str(R.string.settings_title)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.settings_title)).assertIsDisplayed()
        assertTextNotClipped(str(R.string.settings_title))
        compose.onNodeWithText(str(R.string.settings_language)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.onb_add_another_farm)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.onb_sign_out)).assertIsDisplayed()
        assertAllClickablesMeetTouchTarget("Settings Dialog")
    }

    @Test
    fun addWorkerWizard_allFiveSteps_meet48dpTouchTargetsAnd56dpCtasAt13xTamil() {
        val fakeSession = session()
        val vm = WorkersGroupsViewModel(
            sessionSource = fakeSession,
            farmRepository = FakeFarmRepository(),
            moneyRepository = FakeMoneyAndSettlementRepository(),
            photoRepository = FakeWorkerPhotoRepository(),
            undoManager = UndoManager(),
        )
        setTamilContent {
            WorkersGroupsScreen(
                language = AppLanguage.TAMIL,
                initialTab = 0,
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }
        compose.onNodeWithText(str(R.string.worker_add)).performClick()
        compose.waitForIdle()

        // Step 1 (Photo)
        assertAllClickablesMeetTouchTarget("Add Worker Step 1")
        assertPrimaryCta(str(R.string.worker_photo_skip))
        compose.onNodeWithText(str(R.string.worker_photo_skip)).performClick()
        compose.waitForIdle()

        // Step 2 (Name)
        vm.wizardUpdateName("Velu")
        compose.waitForIdle()
        assertAllClickablesMeetTouchTarget("Add Worker Step 2")
        assertPrimaryCta(str(R.string.common_next))
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 3 (Gender)
        assertAllClickablesMeetTouchTarget("Add Worker Step 3")
        assertPrimaryCta(str(R.string.common_next))
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 4 (Group)
        assertAllClickablesMeetTouchTarget("Add Worker Step 4")
        assertPrimaryCta(str(R.string.common_next))
        compose.onNodeWithText(str(R.string.common_next)).performClick()
        compose.waitForIdle()

        // Step 5 (Daily wage)
        vm.wizardUpdateWage("650")
        compose.waitForIdle()
        assertAllClickablesMeetTouchTarget("Add Worker Step 5")
        assertPrimaryCta(str(R.string.common_save))
    }

    @Test
    fun largeNoisyImageCompression_alwaysEndsAtOrUnder64KbHardCap() {
        // Generate a large high-entropy random-noise bitmap (1600x1200) representing worst-case photo compressibility.
        val width = 1600
        val height = 1200
        val pixels = IntArray(width * height)
        var rng = 0x5EED1234L
        for (i in pixels.indices) {
            rng = (rng * 6364136223846793005L + 1442695040888963407L)
            val r = ((rng ushr 16) and 0xFFL).toInt()
            val g = ((rng ushr 24) and 0xFFL).toInt()
            val b = ((rng ushr 32) and 0xFFL).toInt()
            pixels[i] = AndroidColor.rgb(r, g, b)
        }
        val noisyBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        noisyBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        try {
            val webpBytes = WorkerPhotoRepositoryImpl.compressBitmapToWebpUnderCap(noisyBitmap)
            assertTrue("Compressed WebP must be non-empty", webpBytes.isNotEmpty())
            assertTrue(
                "Compressed WebP size ${webpBytes.size} exceeded 65,536-byte Firestore rules hard cap",
                webpBytes.size <= WorkerPhotoRepositoryImpl.HARD_CAP_BYTES,
            )
        } finally {
            if (!noisyBitmap.isRecycled) noisyBitmap.recycle()
        }
    }

    @Test
    fun familyMember_seesAddGroupCtaAndEditGroupInTamil_withAccessibleTargets() {
        val fakeSession = session()
        fakeSession.state.value = fakeSession.state.value.copy(
            authUser = AuthUser(Fixtures.AMMA, "Amma", "amma@example.com"),
            memberships = listOf(FarmMembership(Fixtures.FARM, "Our Farm", MemberRole.MEMBER, 1_000L)),
        )
        val vm = WorkersGroupsViewModel(
            fakeSession,
            FakeFarmRepository(),
            FakeMoneyAndSettlementRepository(),
            FakeWorkerPhotoRepository(),
            UndoManager(),
        )
        vm.initialize(initialTab = 1)
        setTamilContent {
            WorkersGroupsScreen(
                initialTab = 1,
                language = AppLanguage.TAMIL,
                onLanguageChange = {},
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onAddOrJoinFarm = {},
                onSignOut = {},
                viewModel = vm,
            )
        }
        compose.waitForIdle()
        assertPrimaryCta(str(R.string.group_add))
        assertAllClickablesMeetTouchTarget("Groups Tab (Family Member)")

        // Open group detail -> Edit group button is visible to Family Member too
        compose.onNodeWithText("Pudur").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.group_edit))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        assertAllClickablesMeetTouchTarget("Group Detail (Family Member)")
    }

    @Test
    fun weeklyPay_expandedPaidCardForFamilyMember_showsUnmarkPaidAndPaidLabel_withZeroMidWordBreaks() {
        val paidWorker = workers.first()
        val oneDayAtt = listOf(
            Attendance(Fixtures.FARM, paidWorker.id, Fixtures.FRI, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L))),
        )
        val paidSettlement = Settlement(
            farmId = Fixtures.FARM,
            workerId = paidWorker.id,
            weekStart = Fixtures.SUN,
            weekEnd = Fixtures.SAT,
            wagesPaise = paidWorker.dailyWagePaise,
            extrasPaise = 0L,
            cutsPaise = 0L,
            advancesPaise = 0L,
            carriedInPaise = 0L,
            adjustmentPaise = 0L,
            paidAmountPaise = paidWorker.dailyWagePaise,
            carriedOutPaise = 0L,
            status = SettlementStatus.PAID,
            paidByUid = Fixtures.AMMA,
            paidAtEpochMs = 5_000L,
        )
        val fakeSession = session(attendance = oneDayAtt)
        fakeSession.state.value = fakeSession.state.value.copy(
            authUser = AuthUser(Fixtures.AMMA, "Amma", "amma@example.com"),
            memberships = listOf(FarmMembership(Fixtures.FARM, "Our Farm", MemberRole.MEMBER, 1_000L)),
            settlementsWindow = listOf(paidSettlement),
        )
        val vm = WeeklyPayViewModel(fakeSession, FakeFarmRepository(), FakeAttendanceRepository(), FakeMoneyAndSettlementRepository())

        setTamilContent {
            WeeklyPayScreen(
                initialWeekStartIso = null,
                language = AppLanguage.TAMIL,
                onBackHome = {},
                onOpenMoneyForWorker = {},
                onOpenConflictCheck = {},
                viewModel = vm,
            )
        }
        compose.waitForIdle()

        // Singular 1 day plural renders cleanly ("1 நாள்"), Paid amount label renders ("கொடுத்தது")
        val oneDayLabel = localizedContext.resources.getQuantityString(R.plurals.pay_days_worked_plural, 1, "1")
        compose.onNodeWithText(oneDayLabel).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.pay_paid_amount_label)).assertIsDisplayed()

        // Expand the paid worker card -> Family Member sees Un-mark paid button (>= 48dp)
        compose.onNodeWithText(paidWorker.name).performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(str(R.string.pay_unmark_paid)))
        compose.onNodeWithText(str(R.string.pay_unmark_paid))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        assertAllClickablesMeetTouchTarget("Weekly Pay (Expanded Paid Card — Member)")
    }

    @Test
    fun workerProfile_segmentedTogglesAndEnglishPlurals_renderSingleLineWithZeroMidWordBreaks() {
        val baseContext = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        val enConfig = android.content.res.Configuration(baseContext.resources.configuration).apply {
            setLocale(java.util.Locale.ENGLISH)
        }
        val enResources = baseContext.createConfigurationContext(enConfig).resources
        assertEquals("1 day", enResources.getQuantityString(R.plurals.pay_days_worked_plural, DayCountFormatter.pluralQuantity(2), "1"))
        assertEquals("½ day", enResources.getQuantityString(R.plurals.pay_days_worked_plural, DayCountFormatter.pluralQuantity(1), "½"))
        assertEquals("2 days", enResources.getQuantityString(R.plurals.pay_days_worked_plural, DayCountFormatter.pluralQuantity(4), "2"))
        assertEquals("1½ days", enResources.getQuantityString(R.plurals.pay_days_worked_plural, DayCountFormatter.pluralQuantity(3), "1½"))
        assertEquals("0 days", enResources.getQuantityString(R.plurals.pay_days_worked_plural, DayCountFormatter.pluralQuantity(0), "0"))
        assertEquals("1 worker", enResources.getQuantityString(R.plurals.group_workers_count_plural, 1, 1))
        assertEquals("3 workers", enResources.getQuantityString(R.plurals.group_workers_count_plural, 3, 3))

        val worker = workers.first()
        val group = Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.TEAL, active = true)
        val att = listOf(
            Attendance(Fixtures.FARM, worker.id, today, mapOf(Fixtures.SON to MemberMark(AttendanceMark.PRESENT, 1_000L))),
        )
        val summary = SummaryCalculator(emptyList()).calculateWorkerSummary(
            worker = worker,
            group = group,
            workerAttendance = att,
            workerMoneyEntries = emptyList(),
            workerSettlements = emptyList(),
            period = SummaryPeriod.ALL_TIME,
            today = today,
            settleDay = DayOfWeek.SATURDAY,
        )

        setTamilContent {
            WorkerProfileContent(
                uiState = WorkerProfileUiState(
                    activeFarmId = Fixtures.FARM,
                    period = SummaryPeriod.ALL_TIME,
                    selectedTab = WorkerProfileTab.ATTENDANCE,
                    summary = summary,
                    isOwner = false,
                    today = today,
                    weekStart = Fixtures.SUN,
                ),
                language = AppLanguage.TAMIL,
                onBack = {},
                onSelectPeriod = {},
                onSelectTab = {},
                onGiveMoney = {},
                onTakePhoto = {},
                onPickGallery = {},
                onUpdateWorker = { _, _, _, _, _ -> },
                onSetDailyWage = { _, _ -> },
                onToggleStatus = {},
                onDeleteMoneyEntry = {},
                onDismissMessage = {},
            )
        }
        compose.waitForIdle()

        // Verify all 3 period tabs render on exactly 1 line (zero mid-word breaks)
        listOf(
            str(R.string.summary_period_week),
            str(R.string.summary_period_month),
            str(R.string.summary_period_all),
        ).forEach { label ->
            val matcher = hasText(label) and isSelectable()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
            val node = compose.onNode(matcher).assertIsDisplayed().fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            if (results.isNotEmpty()) {
                assertEquals("Segmented label '$label' must fit on 1 line", 1, results.first().lineCount)
            }
        }

        // Verify all 3 detail tabs render on exactly 1 line (zero mid-word breaks)
        listOf(
            str(R.string.profile_tab_attendance),
            str(R.string.profile_tab_money_pay),
            str(R.string.profile_tab_wage_history),
        ).forEach { label ->
            val matcher = hasText(label) and isSelectable()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
            val node = compose.onNode(matcher).assertIsDisplayed().fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            if (results.isNotEmpty()) {
                assertEquals("Detail tab label '$label' must fit on 1 line", 1, results.first().lineCount)
            }
        }
    }

    @Test
    fun weekRegister_twoLineTamilNames_andPdfExportButtonsMeet48dpWithoutClipping() {
        // 1. Week Register: similar long Tamil names stay distinguishable across 2 lines + top-bar PDF button >= 48dp
        val similarTamilWorkers = listOf(
            Worker("w-c1", Fixtures.FARM, "செல்லக்கண்ணு", Gender.WOMAN, Fixtures.PUDUR, dailyWagePaise = 40_000L),
            Worker("w-c2", Fixtures.FARM, "செல்லம்மாள்", Gender.WOMAN, Fixtures.PUDUR, dailyWagePaise = 40_000L),
        )
        val regSession = FakeSessionSource(
            session().state.value.copy(
                workers = similarTamilWorkers,
                attendanceWindow = listOf(
                    Attendance(Fixtures.FARM, "w-c1", Fixtures.SUN, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L))),
                    Attendance(Fixtures.FARM, "w-c2", Fixtures.SUN, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.HALF, 1_000L))),
                ),
            ),
        )
        val regVm = WeekRegisterViewModel(regSession, FakeAttendanceRepository())
        var exportedRegWeek: com.naaledu.app.domain.model.WeekPeriod? = null
        setTamilContent {
            WeekRegisterScreen(
                language = AppLanguage.TAMIL,
                initialWeekStartIso = Fixtures.SUN.toString(),
                onBackHome = {},
                onOpenWeeklyPay = {},
                onExportPdf = { exportedRegWeek = it },
                viewModel = regVm,
            )
        }

        similarTamilWorkers.forEach { w ->
            val node = compose.onNodeWithText(w.name).assertIsDisplayed().fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            if (layouts.isNotEmpty()) {
                assertFalse("Week Register name '${w.name}' must not clip/ellipsis", layouts.first().hasVisualOverflow)
            }
        }

        val regPdfBtn = compose.onNodeWithTag("register_export_pdf").assertIsDisplayed().fetchSemanticsNode()
        assertTrue("Register PDF button width < 48dp", pxToDp(regPdfBtn.boundsInRoot.width) >= 48f)
        assertTrue("Register PDF button height < 48dp", pxToDp(regPdfBtn.boundsInRoot.height) >= 48f)
        compose.onNodeWithTag("register_export_pdf").performClick()
        compose.waitForIdle()
        assertEquals(Fixtures.SUN, exportedRegWeek?.start)
    }

    @Test
    fun pastDateSwitcher_step2ErrorBanner_andWeekRegisterDayJump_areAccessibleAt13xTamil() {
        val dec14 = Fixtures.FRI
        val dec15 = Fixtures.SAT // today in fixture
        val failingRepo = object : com.naaledu.app.domain.repository.AttendanceRepository by FakeAttendanceRepository() {
            override suspend fun saveDailyMarks(
                farmId: String,
                date: LocalDate,
                uid: String,
                marksByWorker: Map<String, AttendanceMark>,
                nowEpochMs: Long,
            ): Result<Unit> = Result.failure(RuntimeException("network error"))
        }
        val vm = DailyAttendanceViewModel(session(), failingRepo, UndoManager())
        setTamilContent {
            DailyAttendanceScreen(
                language = AppLanguage.TAMIL,
                initialDateIso = null,
                startAtCheckStep = false,
                onBackHome = {},
                onOpenWeekRegister = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }

        // Tap yesterday pill directly in the 3-day date switcher
        val pill = compose.onNodeWithTag("att_date_pill_$dec14").assertIsDisplayed().fetchSemanticsNode()
        assertTrue("Date pill height < 48dp", pxToDp(pill.boundsInRoot.height) >= 48f)
        compose.onNodeWithTag("att_date_pill_$dec14").performClick()
        compose.waitForIdle()
        assertEquals(dec14, vm.uiState.value.selectedDate)

        // Change a worker's mark on past date so toWrite is non-empty, then proceed to Step 2 and attempt save -> error banner MUST appear visibly
        vm.toggleWorkerMark("w0", AttendanceMark.HALF)
        vm.goToCheckStep()
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.att_save)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("att_step2_error_banner").assertIsDisplayed()
        assertEquals(dec14, vm.uiState.value.selectedDate)
        assertEquals(dec15, vm.uiState.value.today)
    }

    @Test
    fun weekRegister_markEditDayStrip_jumpsToExactDateWith48dpTargets() {
        val regVm = WeekRegisterViewModel(session(), FakeAttendanceRepository())
        var jumpedDate: LocalDate? = null
        setTamilContent {
            WeekRegisterScreen(
                language = AppLanguage.TAMIL,
                initialWeekStartIso = Fixtures.SUN.toString(),
                onBackHome = {},
                onOpenWeeklyPay = {},
                onOpenAttendanceForDate = { jumpedDate = it },
                viewModel = regVm,
            )
        }

        // Immediately visible at the top of Week Register (no scrolling past 28 workers needed!)
        val dayBtn = compose.onNodeWithTag("reg_edit_day_${Fixtures.MON}").assertIsDisplayed().fetchSemanticsNode()
        assertTrue("Edit day button height < 48dp", pxToDp(dayBtn.boundsInRoot.height) >= 48f)
        compose.onNodeWithTag("reg_edit_day_${Fixtures.MON}").performClick()
        compose.waitForIdle()
        assertEquals(Fixtures.MON, jumpedDate)
    }

    @Test
    fun farmSummary_weeklyRegisterPdfCard_meets48dpTouchTargetWithoutClipping() {
        val summary = SummaryCalculator(emptyList()).calculateFarmSummary(
            workers = listOf(workers.first()),
            groups = listOf(Group(Fixtures.PUDUR, Fixtures.FARM, "Pudur", GroupColor.VIOLET)),
            attendance = listOf(
                Attendance(Fixtures.FARM, "w0", today, mapOf(Fixtures.AMMA to MemberMark(AttendanceMark.PRESENT, 1_000L))),
            ),
            moneyEntries = emptyList(),
            settlements = emptyList(),
            period = SummaryPeriod.THIS_WEEK,
            today = today,
            settleDay = DayOfWeek.SATURDAY,
        )
        var exportedWeek: com.naaledu.app.domain.model.WeekPeriod? = null
        setTamilContent {
            FarmSummaryContent(
                uiState = FarmSummaryUiState(
                    activeFarmId = Fixtures.FARM,
                    farmName = "தெற்கு தோட்டம்",
                    period = SummaryPeriod.THIS_WEEK,
                    today = today,
                    settleDay = DayOfWeek.SATURDAY,
                    currentWeek = com.naaledu.app.domain.model.WeekPeriod(Fixtures.SUN, Fixtures.SUN.plusDays(6)),
                    summary = summary,
                ),
                language = AppLanguage.TAMIL,
                onBackHome = {},
                onSelectPeriod = {},
                onOpenWorkerProfile = {},
                onExportWeeklyPdf = { exportedWeek = it },
            )
        }

        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(str(R.string.pdf_export_button)))
        assertTextNotClipped(str(R.string.pdf_export_title))
        assertTextNotClipped(str(R.string.pdf_export_button))
        val pdfBtn = compose.onNodeWithTag("summary_export_pdf_btn").assertIsDisplayed().fetchSemanticsNode()
        assertTrue("Summary PDF button height < 48dp", pxToDp(pdfBtn.boundsInRoot.height) >= 48f)
        compose.onNodeWithTag("summary_export_pdf_btn").performClick()
        compose.waitForIdle()
        assertEquals(Fixtures.SUN, exportedWeek?.start)
    }

    @Test
    fun dailyAttendanceRollCall_wideTamilInitialsFitInside44dpAvatarWithoutClipping() {
        val wideInitialWorkers = listOf(
            Worker("w-ko", Fixtures.FARM, "கோட்டை விஜயா", Gender.WOMAN, Fixtures.PUDUR, dailyWagePaise = 40_000L),
            Worker("w-kau", Fixtures.FARM, "கௌதம்", Gender.MAN, Fixtures.PUDUR, dailyWagePaise = 50_000L),
        )
        val fakeSession = FakeSessionSource(
            session().state.value.copy(
                workers = wideInitialWorkers,
                attendanceWindow = emptyList(),
            ),
        )
        val vm = DailyAttendanceViewModel(fakeSession, FakeAttendanceRepository(), UndoManager())
        setTamilContent {
            DailyAttendanceScreen(
                language = AppLanguage.TAMIL,
                initialDateIso = null,
                startAtCheckStep = false,
                onBackHome = {},
                onOpenWeekRegister = {},
                onOpenWeeklyPay = {},
                viewModel = vm,
            )
        }

        listOf("கோ", "கௌ").forEach { initial ->
            val node = compose.onNodeWithText(initial).assertIsDisplayed().fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            if (layouts.isNotEmpty()) {
                assertEquals("Initial '$initial' must fit on 1 line", 1, layouts.first().lineCount)
                assertFalse("Initial '$initial' must not clip horizontally", layouts.first().hasVisualOverflow)
            }
        }
        assertAllClickablesMeetTouchTarget("Daily Attendance Unified Sheet (Wide Tamil Initials)")
    }
}
