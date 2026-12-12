# Naaledu (நாளேடு) — Master Engineering & UX Contract

## 1. Product Scope & Hard Prohibitions
- **App:** Native Android daily attendance, money entry (Extra / Cut / Advance), and Saturday cash-wage settlement ledger for Tamil Nadu farming families.
- **Strictly Out of Scope (DO NOT ADD):** crop/harvest tracking, field/plot tracking, per-hour overtime calculators, UPI/bank payment flows, worker-facing app/login, AI chatbots, PDF/WhatsApp pay-slip export (v2).
- **Terminology Rule:** NEVER use `"village"` or `"கிராமம்"` anywhere in UI strings, labels, hints, or comments. Always use **Group / குழு**.
- **6 Screens Max (<=2 taps from Home):** (1) Home, (2) Daily Attendance (2-step), (3) Give / Cut Money, (4) Weekly Pay & Settlement, (5) Week Register (strictly view-only), (6) Workers & Groups (+ Family Phones & Settings), plus first-launch Onboarding / Join flow.
- **Zero Hidden Gestures:** NEVER require swipe-to-delete, long-press, or double-tap for any action. Every action MUST be a visible button.

## 2. Locked Stack & Spark-Only Backend ([VERIFY AT BUILD TIME] on Maven / Google)
- **Firebase Plan (STRICT — SPARK ONLY, $0):** Stay permanently on the no-cost Spark plan. NO Blaze billing, NO Cloud Storage (`firebase-storage`), NO `storage.rules`, NO Cloud Functions, NO Phone SMS OTP.
- **Language / Build:** Kotlin `2.4.21` (K2 + Compose Compiler; verify Dagger Hilt / KSP alignment and log any patch adjustment in `BUILD_NOTES.md`), AGP `9.1.2+`, Gradle `9.3.1+`, JDK 17, **`minSdk = 30`** (Android 11+), `compileSdk = 37`, `targetSdk = 36`. No `<25 MB` APK size cap or R8 shrinking audit required.
- **UI & Navigation:** Jetpack Compose BOM `2026.12.00` (Compose `1.13.1`, Material 3 `1.5.0`), `enableEdgeToEdge()`, Jetpack Navigation 3 (`navigation3-runtime:1.2.2`, `navigation3-ui:1.2.2`, `lifecycle-viewmodel-navigation3`).
- **DI:** Dagger Hilt `2.60.1+` with KSP (`NEVER kapt`) + `androidx.hilt:hilt-lifecycle-viewmodel-compose:1.4.0`.
- **Firebase SDK:** Firebase Android BoM `35.3.0` — **MAIN MODULES ONLY**: `firebase-firestore`, `firebase-auth`, `firebase-appcheck-playintegrity`. **NEVER use `-ktx` artifacts** (removed in BoM `34.0.0`).
- **Auth:** One-Tap **Google Sign-In** via Android Credential Manager (`androidx.credentials`, `androidx.credentials:credentials-play-services-auth`, `com.google.android.libraries.identity.googleid:googleid` — `[VERIFY AT BUILD TIME]`) using `R.string.default_web_client_id` generated from `google-services.json`.
- **Local Persistence:** Cloud Firestore Native Offline Persistence (`100 MB` `PersistentCacheSettings`) + Jetpack Preferences DataStore (`1.1.1+`) for per-device `language_code` and `active_farm_id`. **DO NOT add Room (SQLite).**
- **Worker Photos (No Cloud Storage):** Pick via Android Photo Picker (`PickVisualMedia`) or camera; compress on-device to `256x256` `Bitmap.CompressFormat.WEBP_LOSSY` targeting `<=40 KB` (hard cap `64 KB` / `65,536` bytes). Store as Firestore `Blob` in `farms/{farmId}/workerPhotos/{workerId}` with `photoVersion: Int` on `workers/{workerId}`. Cache locally at `context.filesDir/worker_photos/{workerId}_v{version}.webp` and display via Coil 3 (`coil-compose:3.6.1`).
- **QR Invite:** ZXing Core (QR generation) + Google Play Services Code Scanner (QR scanning) — `[VERIFY AT BUILD TIME]`.

## 3. Sunlit Field Ledger Design System (Anti-AI-Slop Rules)
- **NEVER hardcode hex colors in composables**; import exclusively from `NaaleduColors`. No generic purple/indigo SaaS gradients, glassmorphism, or decorative heavy drop shadows.
- **Surfaces & Ink:** `PaperCanvas #FAF6EE`, `CardSurface #FFFFFF`, `PaperSubtle #F1EAE0`, `BorderHairline #D6CEC0`, `BorderStrong #787166`, `InkPrimary #181715`, `InkSecondary #4E4A43`, `InkMuted #625D54`.
- **6 Fixed Semantic States (ALWAYS pair Colour + Icon + Text):**
  - Present / Add / Done: `#166534` on `#E3F5E9`
  - Half day: `#8F4700` (button fill `#B45309`) on `#FEF0C7`
  - Cut: `#B42318` on `#FEECEB`
  - Advance / Weekly Pay: `#1849A9` on `#E8F0FE`
  - Conflict / Unsynced Warning: `#B53B08` on `#FFF0E5`
  - Absent / Locked / Inactive: `#57534E` on `#EFECE6`
- **6 Group Swatches:** `#6D28D9` (Violet), `#0E7490` (Teal), `#A21CAF` (Orchid), `#7A5C00` (Bronze), `#7C2D12` (Umber), `#1E293B` (Slate).
- **Typography:** Bundled `Plus Jakarta Sans` + `Noto Sans Tamil` in `res/font/`. Use `fontFeatureSettings = "tnum"` on ALL amounts/counts; Indian rupee grouping (`₹1,20,000`). Body `>= 15sp`; amounts/counts `>= 24sp`; `PlatformTextStyle(includeFontPadding = true)`.
- **Ergonomics & Motion:**
  - Max 4 main choices per screen; back arrow to Home; full-width primary bottom CTA (`Modifier.defaultMinSize(minHeight = 56.dp)`, never fixed `height()`).
  - Touch targets `>= 48dp`; worker tiles `>= 88dp` wide using **3-across** on `<480dp` phones and **4-across** on `>=480dp` displays; 5-second Undo countdown snackbar after saving attendance or money entries.
  - Defer fast scale/alpha/translation animations to `Modifier.graphicsLayer { ... }` with crisp springs (`spring(0.65f, 700f)` attendance stamp, smooth `animateContentSize` card expansion); honor reduced-motion. Route haptics through `FarmHaptics` using Android 11+ `HapticFeedbackType` (`ToggleOn`, `ToggleOff`, `SegmentTick`, `VirtualKey`, `Confirm`, `Reject`).
  - Use `collectAsStateWithLifecycle()` (never `collectAsState()`), `@Immutable` UI state, stable `key` in lazy grids/lists, and never pass ViewModels into leaf composables.

## 4. Bilingual i18n Rules (`EN | தமிழ்`)
- Per-device language stored in DataStore; switching NEVER changes other family phones.
- Switch instantly **without `activity.recreate()`** via root `CompositionLocalProvider` overriding `LocalConfiguration` + `LocalContext` (`createConfigurationContext`) + `LocalResources`, preserving `LocalOnBackPressedDispatcherOwner` and Nav3 backstack, plus `android:configChanges="locale|layoutDirection"` and `AppCompatDelegate.setApplicationLocales()`.
- Every key in `res/values/strings.xml` MUST have a concise, natural Tamil partner in `res/values-ta/strings.xml`. Zero hardcoded user-visible strings in Kotlin.

## 5. Domain Math, Product Rules & Firebase Conflict Invariants
- **Money:** Store ALL currency as `Long` integer **paise** (`₹1 = 100L`). Retain exact half-day paise (e.g., `22550L`) during summation; round ONLY final `To pay` half-up to nearest rupee (`((p + 50) / 100) * 100`).
- **Formula:** `ToPay = SUM(dayWagePaise) + Extras - Cuts - Advances - CarriedIn + Adjustment`. If `< 0`, `toPay = 0` and `carriedOut = -net`.
- **Per-Worker Wage:** Every worker has their own `dailyWagePaise` (set in the Add Worker wizard, `> ₹0`). Wage on a date = latest append-only `WorkerWageHistory(id, farmId, workerId, dailyWagePaise, validFrom)` for that `workerId` with `validFrom <= date` (same-day edits: later id `{workerId}_{validFrom}_{createdEpochMs}` wins), falling back to `worker.dailyWagePaise`. Editing a wage appends a row and never changes past weeks; mid-week changes split into separate wage lines. Groups hold no wage — only `id, farmId, name, colour, active` (colour rings + section grouping).
- **Resolved Product Rules:**
  - `"Same as yesterday"` copies the **last working day** (within 14 days with `>=1` mark, skipping empty Sundays/holidays and excluding `"Not coming"` workers) and displays that date on the button.
  - Group edits, changing an existing worker's `dailyWagePaise` (new `WorkerWageHistory` row), deleting workers/groups, removing members, and `Un-mark Paid` are **strictly Owner-only**. Any member may set the starting wage when adding a worker (rules allow the first history row only in the same batch that creates the worker).
  - Extra / Cut / Advance are allowed on Absent days (zero friction for Advance; non-blocking soft yellow notice for Extra/Cut).
  - Cash-only v1: silently persist `paymentMode = "CASH"` on `Settlement` docs.
- **Non-Destructive Attendance Sync:** Doc `farms/{farmId}/attendance/{yyyy-MM-dd}_{workerId}`. Client writes ONLY `marks.{myUid}` via `SetOptions.merge()` (`PRESENT`, `HALF`, or explicit `ABSENT` when clearing). Disagreement among marks newer than `resolution.resolvedAtEpochMs` triggers the orange Conflict Card on Home and Check-and-Save and blocks `Mark as paid` until `resolution` is saved + logged in `attendanceConflicts`.
- **Offline Safety & Locks:** NEVER call `runTransaction()` for attendance or money entries (fails offline). Use deterministic settlement ID `{weekStart}_{weekEnd}_{workerId}` (`NEW -> PAID -> (Owner) VOIDED -> PAID`) with online `runTransaction` + offline `WriteBatch` fallback + `workerLocks/{workerId}` enforced in `firestore.rules`. Bound real-time listeners to a rolling 21-day window for attendance/money/settlements.
- **1-Hour Duplicate Money Guard:** Before saving a `MoneyEntry`, check local cache for identical `(workerId, type, amountPaise, date)` by a different member within 1 hour (`<=3,600,000 ms`) and show a gentle `"Is this the same?"` prompt.

## 6. Workspace Skills & Mandatory Verification Gates
- Read matching `SKILL.md` files in `.claude/skills/` (Claude Code) or `.agents/skills/` (Antigravity) before editing Compose UI, Firebase repos, or Security Rules: `jetpack-compose-performance`, `edge-to-edge`, `modern-jetpack-compose`, `material-design-3-ui`, `firebase-firestore`, `firestore-rules-creation`, `firebase-auth-basics`.
- **Required Evidence Before Reporting Done:**
  1. `./gradlew testDebugUnitTest` — all tests green (`TC-00`..`TC-14` + ViewModels).
  2. `./gradlew lintDebug` — zero errors, zero `MissingTranslation` warnings, zero `"village"`/`"கிராமம்"` hits in `res/`.
  3. Compose UI checks (`360dp`, `fontScale = 1.3f`, `locale = "ta"`): 3-across grid, tile width `>=88dp`, touch targets `>=48dp`, bottom CTA `>=56dp`, view-only Week Register.
  4. `firebase emulators:exec --only firestore "npm --prefix firebase/rules-tests test"` — all rules tests green.
  5. `./gradlew assembleDebug` (and `./gradlew assembleRelease` in Run 3) succeeds cleanly.
