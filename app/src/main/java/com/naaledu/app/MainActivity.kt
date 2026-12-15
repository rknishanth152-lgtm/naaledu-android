package com.naaledu.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.naaledu.app.core.designsystem.LocalReducedMotion
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduMotion
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.UndoCountdownSnackbar
import com.naaledu.app.core.designsystem.isReducedMotionEnabled
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.NaaleduLocaleProvider
import com.naaledu.app.ui.attendance.DailyAttendanceScreen
import com.naaledu.app.ui.common.UndoEvent
import com.naaledu.app.ui.home.HomeScreen
import com.naaledu.app.ui.money.MoneyScreen
import com.naaledu.app.ui.navigation.NaaleduRoute
import com.naaledu.app.ui.onboarding.OnboardingScreen
import com.naaledu.app.ui.pay.WeeklyPayScreen
import com.naaledu.app.ui.register.WeekRegisterScreen
import com.naaledu.app.ui.summary.FarmSummaryScreen
import com.naaledu.app.ui.summary.WorkerProfileScreen
import com.naaledu.app.ui.workers.WorkersGroupsScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val reducedMotionAtLaunch = isReducedMotionEnabled(this)
        splashScreen.setKeepOnScreenCondition {
            !reducedMotionAtLaunch && !appViewModel.isInitialStateReady.value
        }
        splashScreen.setOnExitAnimationListener { provider ->
            playSplashExit(provider, reducedMotionAtLaunch)
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val language by appViewModel.language.collectAsStateWithLifecycle()
            val session by appViewModel.session.collectAsStateWithLifecycle()
            val activeUndo by appViewModel.activeUndo.collectAsStateWithLifecycle()
            val isExportingPdf by appViewModel.isExportingPdf.collectAsStateWithLifecycle()
            val pdfExportErrorRes by appViewModel.pdfExportErrorRes.collectAsStateWithLifecycle()
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { appViewModel.onAppResumed() }

            // Back stack is hoisted ABOVE NaaleduLocaleProvider so EN | தமிழ் switches keep it intact.
            val backStack = remember { mutableStateListOf<NaaleduRoute>(NaaleduRoute.Onboarding()) }

            val needsOnboarding = session.authUser == null ||
                (session.membershipsLoaded && session.activeFarmId == null)

            LaunchedEffect(needsOnboarding, session.membershipsLoaded, session.activeFarmId) {
                if (!session.membershipsLoaded && session.authUser != null) return@LaunchedEffect
                if (needsOnboarding) {
                    val top = backStack.lastOrNull()
                    if (top !is NaaleduRoute.Onboarding || top.allowBackToHome) {
                        backStack.clear()
                        backStack.add(NaaleduRoute.Onboarding(allowBackToHome = false))
                    }
                } else {
                    val top = backStack.lastOrNull()
                    if (top is NaaleduRoute.Onboarding && !top.allowBackToHome) {
                        backStack.clear()
                        backStack.add(NaaleduRoute.Home)
                    }
                }
            }

            fun navigateBackHome() {
                if (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                } else if (backStack.lastOrNull() != NaaleduRoute.Home && !needsOnboarding) {
                    backStack.clear()
                    backStack.add(NaaleduRoute.Home)
                }
            }

            fun pushRoute(route: NaaleduRoute) {
                backStack.add(route)
            }

            NaaleduLocaleProvider(language = language) {
                NaaleduTheme(isTamil = language == AppLanguage.TAMIL) {
                    val pdfShareTitle = stringResource(R.string.pdf_share_chooser)
                    val haptics = rememberFarmHaptics()
                    val reduceMotion = LocalReducedMotion.current
                    val density = LocalDensity.current
                    val enterOffsetPx = remember(density) { with(density) { 28.dp.roundToPx() } }
                    val exitOffsetPx = remember(density) { with(density) { 16.dp.roundToPx() } }

                    fun exportAndShareWeeklyPdf(week: com.naaledu.app.domain.model.WeekPeriod) {
                        appViewModel.exportWeeklyPdf(week = week, language = language) { pdfFile ->
                            runCatching {
                                val intent = appViewModel.createPdfShareChooserIntent(
                                    context = this@MainActivity,
                                    pdfFile = pdfFile,
                                    shareTitle = pdfShareTitle,
                                )
                                startActivity(intent)
                            }.onFailure {
                                appViewModel.showPdfExportError()
                            }
                        }
                    }

                    // Draw-phase 160ms fade-through on EN | தமிழ் switch without recreating Activity,
                    // NavDisplay, or route ViewModels (keeps attendance drafts & back stack intact).
                    val localeAlpha = remember { Animatable(1f) }
                    var settledLanguage by remember { mutableStateOf(language) }
                    LaunchedEffect(language, reduceMotion) {
                        if (language != settledLanguage) {
                            settledLanguage = language
                            if (!reduceMotion) {
                                localeAlpha.snapTo(0.84f)
                                localeAlpha.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = NaaleduMotion.LOCALE_FADE_MS,
                                        easing = NaaleduMotion.EmphasizedDecelerate,
                                    ),
                                )
                            } else {
                                localeAlpha.snapTo(1f)
                            }
                        }
                    }

                    // Retain last UndoEvent during exit animation so the snackbar slides out cleanly.
                    var displayedUndo by remember { mutableStateOf<UndoEvent?>(null) }
                    if (activeUndo != null) {
                        displayedUndo = activeUndo
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(NaaleduColors.PaperCanvas),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = localeAlpha.value },
                        ) {
                            if (session.authUser != null && !session.membershipsLoaded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(NaaleduColors.PaperCanvas),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = NaaleduColors.PresentInk)
                                }
                            } else {
                                NavDisplay(
                                    backStack = backStack,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(NaaleduColors.PaperCanvas),
                                    onBack = {
                                        if (backStack.size > 1) {
                                            backStack.removeAt(backStack.lastIndex)
                                        }
                                    },
                                    transitionSpec = {
                                        NaaleduMotion.navForwardTransform(
                                            reduceMotion = reduceMotion,
                                            enterOffsetPx = enterOffsetPx,
                                            exitOffsetPx = exitOffsetPx,
                                        )
                                    },
                                    popTransitionSpec = {
                                        NaaleduMotion.navPopTransform(
                                            reduceMotion = reduceMotion,
                                            enterOffsetPx = enterOffsetPx,
                                            exitOffsetPx = exitOffsetPx,
                                        )
                                    },
                                    predictivePopTransitionSpec = { _ ->
                                        NaaleduMotion.navPredictivePopTransform(
                                            reduceMotion = reduceMotion,
                                            enterOffsetPx = enterOffsetPx,
                                            exitOffsetPx = exitOffsetPx,
                                        )
                                    },
                                    entryDecorators = listOf(
                                        rememberSaveableStateHolderNavEntryDecorator(),
                                        rememberViewModelStoreNavEntryDecorator(),
                                    ),
                                    entryProvider = entryProvider {
                                        entry<NaaleduRoute.Onboarding> { route ->
                                            OnboardingScreen(
                                                language = language,
                                                authUser = session.authUser,
                                                allowBackToHome = route.allowBackToHome,
                                                accessRevokedNotice = session.accessRevokedNotice,
                                                onLanguageChange = appViewModel::setLanguage,
                                                onDismissAccessRevoked = appViewModel::clearAccessRevokedNotice,
                                                onFarmReady = {
                                                    backStack.clear()
                                                    backStack.add(NaaleduRoute.Home)
                                                },
                                                onBack = if (route.allowBackToHome) ::navigateBackHome else null,
                                                onSignOut = appViewModel::signOut,
                                            )
                                        }

                                        entry<NaaleduRoute.Home> {
                                            HomeScreen(
                                                language = language,
                                                onLanguageChange = appViewModel::setLanguage,
                                                onOpenAttendance = { date, startAtCheck ->
                                                    pushRoute(
                                                        NaaleduRoute.DailyAttendance(
                                                            initialDateIso = date?.toString(),
                                                            startAtCheckStep = startAtCheck,
                                                        ),
                                                    )
                                                },
                                                onOpenMoney = {
                                                    pushRoute(NaaleduRoute.GiveCutMoney())
                                                },
                                                onOpenWeeklyPay = {
                                                    pushRoute(NaaleduRoute.WeeklyPay())
                                                },
                                                onOpenWorkers = {
                                                    pushRoute(NaaleduRoute.WorkersAndGroups())
                                                },
                                                onAddOrJoinFarm = {
                                                    pushRoute(NaaleduRoute.Onboarding(allowBackToHome = true))
                                                },
                                                onOpenFarmSummary = {
                                                    pushRoute(NaaleduRoute.FarmSummary)
                                                },
                                            )
                                        }

                                        entry<NaaleduRoute.DailyAttendance> { route ->
                                            DailyAttendanceScreen(
                                                language = language,
                                                initialDateIso = route.initialDateIso,
                                                startAtCheckStep = route.startAtCheckStep,
                                                onBackHome = ::navigateBackHome,
                                                onOpenWeekRegister = { date ->
                                                    pushRoute(NaaleduRoute.WeekRegister(initialWeekStartIso = date.toString()))
                                                },
                                                onOpenWeeklyPay = { date ->
                                                    pushRoute(NaaleduRoute.WeeklyPay(initialWeekStartIso = date.toString()))
                                                },
                                            )
                                        }

                                        entry<NaaleduRoute.GiveCutMoney> { route ->
                                            MoneyScreen(
                                                language = language,
                                                preselectedWorkerId = route.preselectedWorkerId,
                                                initialDateIso = route.initialDateIso,
                                                onBackHome = ::navigateBackHome,
                                            )
                                        }

                                        entry<NaaleduRoute.WeeklyPay> { route ->
                                            WeeklyPayScreen(
                                                language = language,
                                                initialWeekStartIso = route.initialWeekStartIso,
                                                onBackHome = ::navigateBackHome,
                                                onOpenMoneyForWorker = { workerId ->
                                                    pushRoute(NaaleduRoute.GiveCutMoney(preselectedWorkerId = workerId))
                                                },
                                                onOpenConflictCheck = { date ->
                                                    pushRoute(
                                                        NaaleduRoute.DailyAttendance(
                                                            initialDateIso = date.toString(),
                                                            startAtCheckStep = true,
                                                        ),
                                                    )
                                                },
                                                isExportingPdf = isExportingPdf,
                                                onExportPdf = ::exportAndShareWeeklyPdf,
                                            )
                                        }

                                        entry<NaaleduRoute.WeekRegister> { route ->
                                            WeekRegisterScreen(
                                                language = language,
                                                initialWeekStartIso = route.initialWeekStartIso,
                                                onBackHome = ::navigateBackHome,
                                                onOpenWeeklyPay = { weekStart ->
                                                    pushRoute(NaaleduRoute.WeeklyPay(initialWeekStartIso = weekStart.toString()))
                                                },
                                                onOpenAttendanceForDate = { date ->
                                                    pushRoute(
                                                        NaaleduRoute.DailyAttendance(
                                                            initialDateIso = date.toString(),
                                                            startAtCheckStep = false,
                                                        ),
                                                    )
                                                },
                                                isExportingPdf = isExportingPdf,
                                                onExportPdf = ::exportAndShareWeeklyPdf,
                                            )
                                        }

                                        entry<NaaleduRoute.WorkersAndGroups> { route ->
                                            WorkersGroupsScreen(
                                                language = language,
                                                initialTab = route.initialTab,
                                                onLanguageChange = appViewModel::setLanguage,
                                                onBackHome = ::navigateBackHome,
                                                onOpenMoneyForWorker = { workerId ->
                                                    pushRoute(NaaleduRoute.GiveCutMoney(preselectedWorkerId = workerId))
                                                },
                                                onOpenWorkerProfile = { workerId ->
                                                    pushRoute(NaaleduRoute.WorkerProfile(workerId = workerId))
                                                },
                                                onAddOrJoinFarm = {
                                                    pushRoute(NaaleduRoute.Onboarding(allowBackToHome = true))
                                                },
                                                onSignOut = appViewModel::signOut,
                                            )
                                        }

                                        entry<NaaleduRoute.FarmSummary> {
                                            FarmSummaryScreen(
                                                language = language,
                                                onBackHome = ::navigateBackHome,
                                                onOpenWorkerProfile = { workerId, periodName ->
                                                    pushRoute(
                                                        NaaleduRoute.WorkerProfile(
                                                            workerId = workerId,
                                                            initialPeriodName = periodName,
                                                        ),
                                                    )
                                                },
                                                isExportingPdf = isExportingPdf,
                                                onExportWeeklyPdf = ::exportAndShareWeeklyPdf,
                                            )
                                        }

                                        entry<NaaleduRoute.WorkerProfile> { route ->
                                            WorkerProfileScreen(
                                                workerId = route.workerId,
                                                initialPeriodName = route.initialPeriodName,
                                                language = language,
                                                onBack = ::navigateBackHome,
                                                onOpenMoneyForWorker = { workerId ->
                                                    pushRoute(NaaleduRoute.GiveCutMoney(preselectedWorkerId = workerId))
                                                },
                                            )
                                        }
                                    },
                                )
                            }
                        }

                        // Persistent 5-second Undo bar overlaid above bottom bars with smooth reveal
                        AnimatedVisibility(
                            visible = activeUndo != null,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 84.dp),
                            enter = if (reduceMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(tween(180, easing = NaaleduMotion.EmphasizedDecelerate)) +
                                    slideInVertically(tween(220, easing = NaaleduMotion.EmphasizedDecelerate)) { it / 2 }
                            },
                            exit = if (reduceMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(150, easing = NaaleduMotion.EmphasizedAccelerate)) +
                                    slideOutVertically(tween(180, easing = NaaleduMotion.EmphasizedAccelerate)) { it / 2 }
                            },
                        ) {
                            displayedUndo?.let { event ->
                                UndoCountdownSnackbar(
                                    key = event.id,
                                    message = stringResource(event.messageRes),
                                    undoLabel = stringResource(R.string.common_undo),
                                    onUndo = {
                                        haptics.confirm()
                                        appViewModel.triggerUndo(event)
                                    },
                                    onTimeout = { appViewModel.dismissUndo(event.id) },
                                )
                            }
                        }

                        pdfExportErrorRes?.let { errorRes ->
                            AlertDialog(
                                onDismissRequest = appViewModel::dismissPdfExportError,
                                containerColor = NaaleduColors.CardSurface,
                                title = {
                                    Text(
                                        text = stringResource(R.string.pdf_export_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NaaleduColors.InkPrimary,
                                    )
                                },
                                text = {
                                    Text(
                                        text = stringResource(errorRes),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = NaaleduColors.InkSecondary,
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = appViewModel::dismissPdfExportError) {
                                        Text(stringResource(R.string.common_close))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun playSplashExit(
        provider: SplashScreenViewProvider,
        reducedMotion: Boolean,
    ) {
        if (reducedMotion) {
            provider.remove()
            return
        }
        val remainingIconMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val start = provider.iconAnimationStartMillis
            val duration = provider.iconAnimationDurationMillis.takeIf { it > 0L } ?: 680L
            if (start > 0L) {
                (start + duration - System.currentTimeMillis()).coerceIn(0L, 580L)
            } else {
                0L
            }
        } else {
            0L
        }

        val splashView = provider.view
        val iconView = runCatching { provider.iconView }.getOrNull()
        val interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)

        val animators = buildList<Animator> {
            add(ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f))
            if (iconView != null) {
                add(ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.06f))
                add(ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.06f))
            }
        }

        var removed = false
        fun finishOnce() {
            if (!removed) {
                removed = true
                provider.remove()
            }
        }

        AnimatorSet().apply {
            this.interpolator = interpolator
            duration = NaaleduMotion.SPLASH_EXIT_MS
            startDelay = remainingIconMs
            playTogether(animators)
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = finishOnce()
                    override fun onAnimationCancel(animation: Animator) = finishOnce()
                },
            )
            start()
        }
    }
}
