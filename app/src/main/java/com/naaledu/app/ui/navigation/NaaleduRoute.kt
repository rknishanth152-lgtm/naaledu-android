package com.naaledu.app.ui.navigation

/** Navigation 3 route keys (Onboarding + 6 Screens max, <=2 taps from Home). */
sealed interface NaaleduRoute {
    data class Onboarding(val allowBackToHome: Boolean = false) : NaaleduRoute
    data object Home : NaaleduRoute
    data class DailyAttendance(
        val initialDateIso: String? = null,
        val startAtCheckStep: Boolean = false,
    ) : NaaleduRoute
    data class GiveCutMoney(
        val preselectedWorkerId: String? = null,
        val initialDateIso: String? = null,
    ) : NaaleduRoute
    data class WeeklyPay(val initialWeekStartIso: String? = null) : NaaleduRoute
    data class WeekRegister(val initialWeekStartIso: String? = null) : NaaleduRoute
    data class WorkersAndGroups(val initialTab: Int = 0) : NaaleduRoute
}
