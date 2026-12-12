# Jetpack Compose Audit Report

Target: `C:\dev\naaledu-android` (module `:app`)
Date: 2026-12-12
Scope: `app/src/main/java/com/naaledu/app/**` (Compose UI, ViewModels, `data/FarmSessionStore.kt`, design system)
Excluded from scoring: `app/src/test/**` (Robolectric UI tests, fakes), `firebase/**`
Confidence: High (compiler reports generated, every finding read in source, on-device walk on a vivo V2404 in EN and Tamil)
Overall Score: **84/100** (after the fixes in this pass; 79/100 before them)

## Scorecard

| Category | Score | Weight | Status | Notes |
|----------|-------|--------|--------|-------|
| Performance | 9/10 | 35% | excellent | 71/71 named composables skippable; phase-deferred press animation; keyed + typed lazy lists. Two per-recomposition `listOf` churn sites fixed in this pass |
| State management | 8/10 | 25% | solid | UDF everywhere, `collectAsStateWithLifecycle`, one session source of truth. "Today" went stale across midnight (fixed) |
| Side effects | 8/10 | 20% | solid | Effects are keyed and suspend. Firestore listeners stay attached while backgrounded (deliberate tradeoff, documented) |
| Composable API quality | 8/10 | 20% | solid | Design-system components take `modifier` and have sensible defaults. A few leaf components still have long parameter lists |

Overall = (9×0.35 + 8×0.25 + 8×0.20 + 8×0.20) × 10 = **83.5 → 84**

## Critical Findings

1. **State: the session's `today` never rolled over at midnight (High, fixed)**
   - Why it matters: `FarmSessionState.today` was set only when a Firestore snapshot arrived, and `refreshToday()` had no callers. On a quiet farm, an app left open overnight defaulted Daily Attendance and Give/Cut Money to yesterday. Marks would then be written to the wrong `yyyy-MM-dd` document, and Home showed yesterday's counts.
   - Evidence: `data/FarmSessionStore.kt` (`refreshToday`, previously uncalled), `ui/attendance/DailyAttendanceViewModel.kt:106` and `ui/money/MoneyViewModel.kt:99` (both default to `session.today`), `ui/home/HomeViewModel.kt:63`.
   - Fix applied: a midnight ticker in `FarmSessionStore.init`, plus `LifecycleEventEffect(ON_RESUME) { appViewModel.onAppResumed() }` in `MainActivity` (the ticker can be delayed by Doze). `refreshToday` is now a no-op when the date is unchanged, so it causes no extra recompositions.
   - References: <https://developer.android.com/develop/ui/compose/state>, <https://developer.android.com/develop/ui/compose/side-effects>

2. **Performance: Weekly Pay card used `IntrinsicSize.Min` around a wrapping row (Medium, fixed)**
   - Why it matters: the card's colour spine needed `Row(Modifier.height(IntrinsicSize.Min))` plus `fillMaxHeight()`. Once the header became a `FlowRow` (Tamil names and tags wrap), the intrinsic pass under-reported the height and clipped the "to pay" amount on device. The intrinsic pass is also extra measurement on every card in a lazy list.
   - Evidence: `ui/pay/WeeklyPayScreen.kt` (`WeeklyPayWorkerCard`).
   - Fix applied: the spine is now drawn with `Modifier.drawBehind { drawRect(...) }`, so no intrinsic measurement is needed.
   - References: <https://developer.android.com/develop/ui/compose/performance/bestpractices>, <https://developer.android.com/develop/ui/compose/performance/phases>

3. **Performance: per-recomposition option lists on `SegmentedToggle` (Low, fixed)**
   - Why it matters: the `options = listOf(SegmentOption(...))` lists were rebuilt on every recomposition of the attendance mode bar and the Workers tabs. The `==` check still passed (data-class equality), but it was avoidable allocation plus an `equals` walk each time.
   - Evidence: `ui/attendance/DailyAttendanceScreen.kt` (`ModeSelectorBar`), `ui/workers/WorkersGroupsScreen.kt` (tab bar).
   - Fix applied: `remember(labels…) { listOf(...) }`.
   - References: <https://developer.android.com/develop/ui/compose/performance/stability>, <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>

## Adjacent Findings

### Android Launch UX

- Android 12+ splash icon status: **not configured.** There is no `windowSplashScreenAnimatedIcon` in `res/values*/themes.xml`, so the platform default (the adaptive launcher icon) is used. The blurry static-icon path does not apply.
- References: <https://developer.android.com/develop/ui/views/launch/splash-screen>

### On-device layout defects (Phase 1, all fixed and re-screenshotted)

These were found on the device at 393dp and Robolectric at 360dp / `fontScale 1.3` / `ta`, and are tracked outside the score:

- Workers/Groups/Family tabs: replaced the M3 `SegmentedButton` (whose checkmark truncated "குடும்ப போன்கள்") with the NaaleduCraft `SegmentedToggle`. The label is now "Family / குடும்பம்" and can take 2 lines.
- Home conflict banner: the action label sat in the same `Row` and squeezed the message to one Tamil syllable per line. It is now stacked.
- Weekly Pay card: names showed as "Ka…" and the tag was squeezed to 0dp. Now uses a 3-line layout with `FlowRow`.
- Week Register: a fixed 394dp table cut the day total ("5 1/2" read as "51"). Columns now stretch to fit when there is room. Removed the doubled chevrons ("‹" in the string plus an icon). The date range no longer breaks inside a date.
- Conflict card: the side-by-side pill buttons wrapped to 3 lines in Tamil. They are now stacked full-width `NaaleduShape.Key` buttons.
- Settings dialog: the buttons were pills with left-aligned text. They now use the Key shape with centred text.
- Bottom action bars: a boxed `Surface(border)` showed its side edges. Now only a top hairline (`Modifier.topHairline`).
- Give/Cut Money: the bottom CTA was hidden behind the number keyboard. It now pads for `navigationBars ∪ ime`.
- Top bar titles, sync line, Step-2 count labels, quick-fill buttons, "Week so far" label: these were ellipsised after one Tamil word. They now allow 2 lines.
- "1 attendance records need your check" is now a `<plurals>` resource.
- References: <https://developer.android.com/develop/ui/compose/layouts/adaptive>, <https://developer.android.com/develop/ui/compose/layouts/insets>

## Category Details

### Performance — 9/10

**Ceiling check**

- Strong Skipping: **on.** Kotlin 2.4.21; `app-module.json` reports `featureFlags.StrongSkipping = true`, along with `PausableComposition` and `OptimizeNonSkippingGroups`.
- Ceiling table applied: SSM-on.
- Module-wide `skippable%`: 352/527 = **66.8%.** This is anchored by zero-argument composable lambdas, which cannot skip by construction.
- Named-only `skippable%`: 71/71 = **100%** (the binding metric).
- Unstable shared types from the compiler: 19. Eleven are UI state/item classes (`WeeklyPayWorkerItem`, `AttendanceWorkerTile`, `MoneyUiState`…; they are unstable because of `java.io.File`, `LocalDate` and `List` fields). The rest are ViewModels, `MainActivity` and repositories, none of which are composable params. Under SSM they compare with `equals()`. They are flat data classes with small lists, which is cheap.
- SSM-on binding evidence: two `listOf(...)` churn sites (fixed). No expensive or broken `equals()`. No `@NonSkippableComposable` or `@DontMemoize`.
- Qualitative score: 9/10.
- Ceiling: none after the fixes (it would have been capped at 8 before them).
- Applied score: **9/10.**

**What is working**

- Every lazy list has a primitive `key` and a `contentType` (`DailyAttendanceScreen.kt:429`, `MoneyScreen.kt:200`, `WeeklyPayScreen.kt:227`, `WorkersGroupsScreen.kt:718`, `:735`, `:848`, `:944`, `:1597`, `WeekDateChipRow`).
- The press "sink" animation is read in `graphicsLayer { translationY = … }` (`core/designsystem/NaaleduCraft.kt` `TactileSurface`). The ledger lip is drawn in `drawBehind`, and reduced motion is respected.
- The Week Register is one lazy item with a horizontally scrolling `Column`; there is no nested lazy layout.

**What is hurting the score**

- `BoxWithConstraints` in the Week Register item (added in this pass to size columns). It is a single item, not a repeated hot path, so it is acceptable. A `Layout`/`Modifier.layout` version would avoid subcomposition.

**Animation performance signals:** clean. Values are deferred to the draw phase and the springs come from `NaaleduMotion`.
**Paging list signals:** not present (21-day bounded windows, no Paging).

**Evidence**

- `app/build/compose_audit/app-composables.csv`: all `isLambda == 0` rows have `skippable == 1` · References: <https://developer.android.com/develop/ui/compose/performance/stability/diagnose>
- `ui/register/WeekRegisterScreen.kt` (`BoxWithConstraints` in one item) · References: <https://developer.android.com/develop/ui/compose/performance/bestpractices>

### State Management — 8/10

**What is working**

- Each screen collects a single `StateFlow<UiState>` with `collectAsStateWithLifecycle()`. There are no `collectAsState()` calls in `ui/`.
- ViewModels are not passed below the screen composable; leaves take values and lambdas.
- There is one session source of truth (`FarmSessionStore.state`), with the demo overlay done in one place: `combine(real, demo) { demo ?: real }`.

**What is hurting the score**

- The midnight-rollover staleness (Critical Finding 1, fixed).
- `FarmSessionStore` uses a private `CoroutineScope(SupervisorJob() + Dispatchers.Default)` with `SharingStarted.Eagerly`. That is correct for an app-wide session, but it cannot be tested with an injected dispatcher. The tests rely on a fake `FarmSessionSource`.

**Paging load-state signals:** not present.

**Evidence**

- `data/FarmSessionStore.kt` (`stateIn(scope, Eagerly)`, the new midnight ticker) · References: <https://developer.android.com/develop/ui/compose/state>, <https://developer.android.com/kotlin/coroutines/coroutines-best-practices>

### Side Effects — 8/10

**What is working**

- Navigation arguments are passed to ViewModels via keyed `LaunchedEffect(arg) { viewModel.initialize(arg) }` (`DailyAttendanceScreen.kt:103`, `MoneyScreen.kt:112`, `WeeklyPayScreen.kt:93`, `WeekRegisterScreen.kt:95`, `WorkersGroupsScreen.kt:128`).
- The stamp animation is driven by `LaunchedEffect(tile.mark)`, keyed on its target.
- Listener teardown is correct on sign-out and farm switch. `onAuthChanged` cancels `membershipsJob` and `farmJob`, and every `callbackFlow` removes its `ListenerRegistration` in `awaitClose` (`AttendanceRepositoryImpl.kt:49`, `FarmRepositoryImpl.kt:61`, `:81`, `:103`).
- Double-tap races are guarded synchronously on the main thread before any `launch`:
  - Save attendance: `isSaving`, `DailyAttendanceViewModel.kt:260`.
  - Give/Cut: `isSaving`, `MoneyViewModel.kt:255`.
  - Mark as paid: `busyWorkerId`, `WeeklyPayViewModel.kt:204`.
  - Un-mark paid: the preview is consumed to `null` before launch, `WeeklyPayViewModel.kt:292`.

**What is hurting the score**

- Firestore snapshot listeners stay attached while the app is backgrounded, because they are owned by an app-scoped singleton. This is a deliberate tradeoff (one bounded 21-day listener set, instant screens on return, offline cache), but it can cost Spark reads if another phone writes while this one sits in the background. A possible follow-up is to pause the farm listeners on `ProcessLifecycleOwner` `ON_STOP` after a grace period.
- `RupeeInput.kt:88` uses `LaunchedEffect(Unit) { focusRequester.requestFocus() }`. That is idiomatic run-once and not deducted.

**Animation side-effect signals:** clean.
**Paging side-effect signals:** not present.

**Evidence**

- `data/FarmSessionStore.kt` (`SharingStarted.Eagerly`, listeners kept while backgrounded) · References: <https://developer.android.com/develop/ui/compose/side-effects>, <https://developer.android.com/topic/libraries/architecture/coroutines>

### Composable API Quality — 8/10

**What is working**

- Design-system components (`TactileSurface`, `SegmentedToggle<T>`, `LedgerStat`, `IconWell`, `NaaleduTopBar`, `PrimaryBottomButton`, `ConflictCard`) take `modifier: Modifier = Modifier` as the first optional parameter and have semantic defaults. `SegmentedToggle` exposes radio semantics via `selectableGroup()`.
- `Modifier.topHairline()` is a plain `drawWithContent` extension, not `Modifier.composed`.

**What is hurting the score**

- `WeeklyPayWorkerCard` takes 12 parameters, 7 of them callbacks. That is acceptable for a private leaf, but a `WeeklyPayCardActions` holder would read better.
- `TactileSurface.shape` is typed `RoundedCornerShape` rather than `Shape`, and `cornerRadius` duplicates it. It is a small API smell in a shared component.

**Evidence**

- `ui/pay/WeeklyPayScreen.kt` (`WeeklyPayWorkerCard` signature) · References: <https://developer.android.com/develop/ui/compose/api-guidelines>
- `core/designsystem/NaaleduCraft.kt` (`TactileSurface(shape: RoundedCornerShape, cornerRadius: Dp)`) · References: <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-component-api-guidelines.md>

## Other behaviours checked

- **Empty farm:**
  - Home shows the "Add a group and workers…" hint.
  - Workers shows "No workers yet".
  - Weekly Pay and Register show empty states.
  - The real farm with 0 workers was walked on device.
- **Inactive / removed worker with money:**
  - Workers are never hard-deleted by the client; "Not coming" is a status.
  - `WeeklyPayViewModel` iterates all `session.workers` and lists anyone with activity or a PAID settlement (`PayCalculator.isListedInWeeklyPay`), so money owed is never hidden.
- **Debug bypasses:**
  - `DemoSandbox.enter()` returns early unless `BuildConfig.DEBUG`.
  - Both onboarding demo buttons are composed only under `BuildConfig.DEBUG`, which is a compile-time `false` in release, so R8 removes them.
  - App Check uses `DebugAppCheckProviderFactory` from `src/debug` (with `debugImplementation`) and `PlayIntegrityAppCheckProviderFactory` from `src/release`.

## Prioritized Fixes

All three are applied in this pass.

1. **Midnight rollover:** ticker plus resume refresh in `data/FarmSessionStore.kt`, `AppViewModel.onAppResumed()` and `MainActivity` (`LifecycleEventEffect(ON_RESUME)`). References: <https://developer.android.com/develop/ui/compose/side-effects>
2. **Drop `IntrinsicSize.Min` from the Weekly Pay card:** draw the spine in `ui/pay/WeeklyPayScreen.kt`. References: <https://developer.android.com/develop/ui/compose/performance/phases>
3. **Remember the `SegmentedToggle` options:** in `ui/attendance/DailyAttendanceScreen.kt` and `ui/workers/WorkersGroupsScreen.kt`. References: <https://developer.android.com/develop/ui/compose/performance/stability/strongskipping>
4. **Optional follow-up:** pause farm listeners while backgrounded (`ProcessLifecycleOwner`) to save Spark reads.

## Notes And Limits

- The whole `:app` module was audited. It is the only module.
- Adjacent coverage: there are Robolectric Compose UI tests (`app/src/test/.../ui/NaaleduA11yUiTest.kt`) for 360dp / 1.3x / Tamil, touch targets, tile width and the view-only register. No screenshot tests and no focus/keyboard surfaces. Not KMP.
- Android Launch UX resources: the splash icon is not configured (platform default).
- Strong Skipping mode: on (compiler default), with no opt-outs.
- Weight choice: default 35/25/20/20.
- Renormalization: none.
- Compiler diagnostics used: **yes.** Generated with `--init-script .claude/skills/jetpack-compose-audit/scripts/compose-reports.init.gradle` on `:app:compileReleaseKotlin`; output in `app/build/compose_audit/`. Both module-wide and named-only `skippable%` were available, and the SSM-on table was applied.
- Not available in this environment: the `mobile-mcp` MCP server. On-device inspection used `adb screencap` and `uiautomator dump` instead.

## Suggested Follow-Up

- A `material-3` audit is not needed. The app intentionally uses its own "Sunlit Field Ledger" system, and the visual pass above covered it.
- `compose-agent focus on testing`: consider adding Roborazzi screenshot tests for the 360dp / 1.3x / Tamil matrix so these truncation regressions get caught automatically.
