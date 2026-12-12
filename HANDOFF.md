# Naaledu UI & Icon Overhaul Handoff

Branch: `run-1-foundation` (HEAD `dff7112`). Zero Kotlin files edited for this handoff.
All user-visible strings live in `app/src/main/res/values/strings.xml` + `app/src/main/res/values-ta/strings.xml` (311 matched keys; never use `"village"`/`"கிராமம்"`). Never hardcode `Color(0x...)` outside `NaaleduColors.kt`.

## 1. Exact UI, Design System & Resource Paths

- **Entry & Nav3 host:** `app/src/main/java/com/naaledu/app/MainActivity.kt`, `AppViewModel.kt`, `ui/navigation/NaaleduRoute.kt`
- **Design system (`app/src/main/java/com/naaledu/app/core/designsystem/`):**
  - `NaaleduColors.kt` (palette + `SemanticState`)
  - `NaaleduType.kt` (`PlusJakartaSans` + `NotoSansTamil`, tabular figures)
  - `NaaleduTheme.kt` (`NaaleduTheme`, `LocalNaaleduType`)
  - `NaaleduIcons.kt` (all 24dp `ImageVector` SVG paths — replace/expand custom icons here)
  - `NaaleduComponents.kt` (`PrimaryBottomButton`, `StateBadge`, `WorkerAvatar`, `ConflictWarningCard`, `UndoCountdownSnackbar`)
  - `NaaleduMotion.kt` (`StampSpring`, `ExpandSpring`, `rememberReduceMotion`)
  - `FarmHaptics.kt` (`rememberFarmHaptics`)
- **Shared UI & i18n:** `ui/common/SharedComponents.kt` (`NaaleduTopBar`, `LanguagePill`, `SyncStatusLine`, `GroupColorDot`, `EffectiveDateChoiceRow`, `rememberWorkerGridColumns`), `ui/common/UndoManager.kt`, `core/i18n/LocaleProvider.kt`, `RupeeFormatter.kt`, `DateFormatter.kt`
- **Resources (`app/src/main/res/`):**
  - `drawable/ic_launcher.xml` (no `res/mipmap*` folders yet — adaptive launcher icon uses `drawable/ic_launcher.xml`)
  - `font/plus_jakarta_sans.ttf`, `font/noto_sans_tamil.ttf`
  - `values/strings.xml`, `values-ta/strings.xml`, `values/themes.xml`
- **Screens (`app/src/main/java/com/naaledu/app/ui/`):**
  - Onboarding: `onboarding/OnboardingScreen.kt`, `onboarding/OnboardingViewModel.kt`
  - Screen 1 (Home): `home/HomeScreen.kt`, `home/HomeViewModel.kt`
  - Screen 2 (Daily Attendance): `attendance/DailyAttendanceScreen.kt`, `attendance/DailyAttendanceViewModel.kt`
  - Screen 3 (Give / Cut Money): `money/MoneyScreen.kt`, `money/MoneyViewModel.kt`
  - Screen 4 (Weekly Pay): `pay/WeeklyPayScreen.kt`, `pay/WeeklyPayViewModel.kt`
  - Screen 5 (Week Register, view-only): `register/WeekRegisterScreen.kt`, `register/WeekRegisterViewModel.kt`
  - Screen 6 (Workers & Groups + Family + Settings): `workers/WorkersGroupsScreen.kt`, `workers/WorkersGroupsViewModel.kt`
- **Debug Demo Mode:** `data/DemoSandbox.kt` (debug-only `"Preview all 6 screens (Demo)"` button on Onboarding; skips Google Sign-In with full interactive in-memory data).

## 2. Screen ViewModel States & Composable Signatures (Preserve These)

- `OnboardingScreen` → `OnboardingViewModel` (`OnboardingUiState`); params: `(language, authUser, allowBackToHome, accessRevokedNotice, onLanguageChange: (AppLanguage) -> Unit, onDismissAccessRevoked: () -> Unit, onFarmReady: () -> Unit, onEnterDemoMode: () -> Unit, onBack: (() -> Unit)?, onSignOut: () -> Unit)`
- `HomeScreen` → `HomeViewModel` (`HomeUiState`); params: `(language, onLanguageChange: (AppLanguage) -> Unit, onOpenAttendance: (LocalDate?, Boolean) -> Unit, onOpenMoney: () -> Unit, onOpenWeeklyPay: () -> Unit, onOpenWorkers: () -> Unit)`
- `DailyAttendanceScreen` → `DailyAttendanceViewModel` (`DailyAttendanceUiState`); params: `(language, initialDateIso: String?, startAtCheckStep: Boolean, onBackHome: () -> Unit, onOpenWeekRegister: (LocalDate) -> Unit, onOpenWeeklyPay: (LocalDate) -> Unit)`
- `MoneyScreen` → `MoneyViewModel` (`MoneyUiState`); params: `(language, preselectedWorkerId: String?, initialDateIso: String?, onBackHome: () -> Unit)`
- `WeeklyPayScreen` → `WeeklyPayViewModel` (`WeeklyPayUiState`); params: `(language, initialWeekStartIso: String?, onBackHome: () -> Unit, onOpenMoneyForWorker: (String) -> Unit, onOpenConflictCheck: (LocalDate) -> Unit)`
- `WeekRegisterScreen` → `WeekRegisterViewModel` (`WeekRegisterUiState`); params: `(language, initialWeekStartIso: String?, onBackHome: () -> Unit, onOpenWeeklyPay: (LocalDate) -> Unit)`
- `WorkersGroupsScreen` → `WorkersGroupsViewModel` (`WorkersGroupsUiState`); params: `(language, initialTab: Int, onLanguageChange: (AppLanguage) -> Unit, onBackHome: () -> Unit, onOpenMoneyForWorker: (String) -> Unit, onAddOrJoinFarm: () -> Unit, onSignOut: () -> Unit)`

## 3. Build, Test & Install Commands (Windows PowerShell)

```powershell
# Build debug APK + run all 51 unit tests (Android Studio JBR 21 + AF_UNIX tmpdir workaround)
$env:JAVA_TOOL_OPTIONS="-Djdk.net.unixdomain.tmpdir=C:/dev/naaledu-android/.gradle/udtmp"
.\gradlew.bat "-Dorg.gradle.java.home=C:\Program Files\Android\Android Studio\jbr" assembleDebug testDebugUnitTest

# Reconnect & install/launch on paired vivo T3 Pro 5G (10.194.50.57:41373)
$adb = "C:\Users\RK NISHANTH\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb connect 10.194.50.57:41373
& $adb -s 10.194.50.57:41373 install -r c:\dev\naaledu-android\app\build\outputs\apk\debug\app-debug.apk
& $adb -s 10.194.50.57:41373 shell am force-stop com.naaledu.app
& $adb -s 10.194.50.57:41373 shell am start -n com.naaledu.app/.MainActivity
```
