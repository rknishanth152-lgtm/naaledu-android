package com.naaledu.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduTheme
import com.naaledu.app.core.designsystem.UndoCountdownSnackbar
import com.naaledu.app.core.designsystem.rememberFarmHaptics
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.NaaleduLocaleProvider
import com.naaledu.app.ui.attendance.DailyAttendanceScreen
import com.naaledu.app.ui.home.HomeScreen
import com.naaledu.app.ui.money.MoneyScreen
import com.naaledu.app.ui.navigation.NaaleduRoute
import com.naaledu.app.ui.onboarding.OnboardingScreen
import com.naaledu.app.ui.pay.WeeklyPayScreen
import com.naaledu.app.ui.register.WeekRegisterScreen
import com.naaledu.app.ui.workers.WorkersGroupsScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val language by appViewModel.language.collectAsStateWithLifecycle()
            val session by appViewModel.session.collectAsStateWithLifecycle()
            val activeUndo by appViewModel.activeUndo.collectAsStateWithLifecycle()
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
                    val haptics = rememberFarmHaptics()
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                onBack = {
                                    if (backStack.size > 1) {
                                        backStack.removeAt(backStack.lastIndex)
                                    }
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
                                            onEnterDemoMode = {
                                                appViewModel.enterDemoMode()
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
                                            onAddOrJoinFarm = {
                                                pushRoute(NaaleduRoute.Onboarding(allowBackToHome = true))
                                            },
                                            onSignOut = appViewModel::signOut,
                                        )
                                    }
                                },
                            )
                        }

                        // Persistent 5-second Undo bar overlaid above bottom bars
                        activeUndo?.let { event ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 84.dp),
                            ) {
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
                    }
                }
            }
        }
    }
}
