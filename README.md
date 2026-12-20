<p align="center">
  <img src="docs/brand/banner.png" alt="Naaledu: the daily work ledger for Tamil Nadu farming families" width="100%">
</p>

<p align="center">
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-166534?style=flat-square&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-K2-1849A9?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-166534?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="Firebase Spark" src="https://img.shields.io/badge/Firebase-Spark%20plan%20(%240)-B45309?style=flat-square&logo=firebase&logoColor=white">
  <img alt="Offline first" src="https://img.shields.io/badge/Works-offline-57534E?style=flat-square">
  <img alt="Bilingual" src="https://img.shields.io/badge/EN%20%7C%20%E0%AE%A4%E0%AE%AE%E0%AE%BF%E0%AE%B4%E0%AF%8D-bilingual-0E7490?style=flat-square">
  <a href="https://github.com/rknishanth152-lgtm/naaledu-android/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/rknishanth152-lgtm/naaledu-android?style=flat-square&color=181715&label=release"></a>
  <a href="https://github.com/rknishanth152-lgtm/naaledu-android/actions/workflows/android.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/rknishanth152-lgtm/naaledu-android/android.yml?branch=master&style=flat-square&label=CI"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-166534?style=flat-square"></a>
</p>

<p align="center">
  <b>Naaledu</b> (நாளேடு, "daily ledger") replaces the farm notebook.<br>
  Mark who came to work, note cash given during the week, and settle wages every Saturday, on every phone in the family.
</p>

<p align="center">
  <a href="https://github.com/rknishanth152-lgtm/naaledu-android/releases/latest"><img src="docs/brand/download-apk.svg" width="300" alt="Download the latest Naaledu APK"></a>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#the-weekly-rhythm">How it works</a> ·
  <a href="#features">Features</a> ·
  <a href="#design-system-sunlit-field-ledger">Design system</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#build--run">Build</a> ·
  <a href="#contributing">Contribute</a>
</p>

---

## <img src="docs/brand/icons/why.svg" width="32" align="absmiddle"> Why Naaledu

<table><tr>
<td width="38%" align="center" valign="top"><img src="docs/brand/demo.gif" width="300" alt="A tour of Naaledu: home, attendance, money, weekly pay, register, workers and summary"></td>
<td valign="top">
On small farms in Tamil Nadu, day labour is still tracked in a paper notebook. Someone writes down who came, who left at noon, who took ₹500 for a hospital visit, and on Saturday the family adds it all up and pays in cash. The notebook gets wet, pages go missing, and two family members often remember the same day differently.

Naaledu keeps that same notebook habit and makes it **shared, exact and calm**:

- **Every family phone sees the same ledger**, live, even when the signal drops in the field.
- **Money is exact to the paisa.** Half days stay exact and only the final amount is rounded.
- **Disagreements are shown, never overwritten.** If Amma marked a half day and you marked present, the app asks you to pick one.
- **Built for real hands.** Big tiles, at most four choices per screen, no hidden gestures, and English or Tamil on each phone.

> **Who it's for:** the farm owner and family members who run the daily roll call and pay wages.
> **Not for:** workers themselves (there is no worker login), crop or plot tracking, or bank/UPI payments.

</td>
</tr></table>

---

## <img src="docs/brand/icons/screenshots.svg" width="32" align="absmiddle"> Screenshots

> All screenshots are rendered from the real app screens with sample data (no real people).

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01_welcome.png" width="260" alt="Welcome"><br><b>Welcome</b><br><sub>Pick a language, sign in with Google</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02_home.png" width="260" alt="Home"><br><b>Home</b><br><sub>Today's count, 4 big actions, this week's total to pay</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/03_attendance.png" width="260" alt="Daily attendance"><br><b>Who came today?</b><br><sub>Roll call grouped by team, one tap per person</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04_check_and_save.png" width="260" alt="Check and save"><br><b>Check and save</b><br><sub>Summary plus the orange card when records disagree</sub></td>
    <td align="center"><img src="docs/screenshots/05_money.png" width="260" alt="Give or cut money"><br><b>Give / Cut money</b><br><sub>Extra, Cut or Advance with quick amounts</sub></td>
    <td align="center"><img src="docs/screenshots/06_weekly_pay.png" width="260" alt="Weekly pay"><br><b>Weekly Pay</b><br><sub>Each worker's breakdown and one "Mark as paid"</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07_week_register.png" width="260" alt="Week register"><br><b>Week register</b><br><sub>The notebook view: X, ½ and – for every day, read-only</sub></td>
    <td align="center"><img src="docs/screenshots/08_workers.png" width="260" alt="Workers"><br><b>Workers</b><br><sub>Tiles with group colour rings and daily wage</sub></td>
    <td align="center"><img src="docs/screenshots/09_groups.png" width="260" alt="Groups"><br><b>Groups</b><br><sub>Optional teams like "Pudur" or "Kovil Street"</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/10_farm_summary.png" width="260" alt="Farm summary"><br><b>Farm Summary</b><br><sub>Cash paid, pending, worker-days, weekly PDF</sub></td>
    <td align="center"><img src="docs/screenshots/11_worker_profile.png" width="260" alt="Worker profile"><br><b>Worker profile</b><br><sub>Days worked, earned, paid, wage history</sub></td>
    <td align="center"><img src="docs/brand/logo.svg" width="140" alt="Naaledu logo"><br><b>Leaf-Ledger mark</b><br><sub>A notebook with a turmeric tick on paddy green</sub></td>
  </tr>
</table>

---

## <img src="docs/brand/icons/rhythm.svg" width="32" align="absmiddle"> The weekly rhythm

```mermaid
flowchart LR
    A["Every morning<br/>Who came today?"] --> B["Check and save<br/>fix any disagreement"]
    B --> C["During the week<br/>Extra · Cut · Advance"]
    C --> A
    C --> D["Saturday<br/>Weekly Pay"]
    D --> E["Mark as paid<br/>week is locked"]
    E --> F["Week register<br/>&amp; PDF for the record"]
```

| Step | What the user does | What Naaledu does |
|---|---|---|
| **1. Roll call** | Taps the tick or ½ next to each name, or **Same as 13 Nov** / **Everyone came** | Copies the last working day (skips empty Sundays/holidays), saves even offline |
| **2. Check and save** | Reviews present / half / absent counts | Shows an orange **Records disagree** card if two family members marked differently |
| **3. Money** | Picks a worker → Extra / Cut / Advance → amount → reason | Asks *"Is this the same?"* if another member added the same amount within the hour |
| **4. Saturday** | Opens Weekly Pay, expands a worker, taps **Mark as paid** | Calculates wages + extras − cuts − advances, rounds only the final total, locks the week |

---

## <img src="docs/brand/icons/features.svg" width="32" align="absmiddle"> Features

<table>
  <tr>
    <td width="50%" valign="top">

### <img src="docs/brand/icons/attendance.svg" width="26" align="absmiddle"> Daily attendance
- Two steps: **Who came today?** → **Check and save**
- Present, half day or absent, grouped by team
- **Same as last working day** button that shows the date it copies
- Mark past dates without leaving the screen
- 5-second **Undo** after every save

### <img src="docs/brand/icons/money.svg" width="26" align="absmiddle"> Give / Cut money
- **Extra** (overtime, bonus, tea/food), **Cut** (came late, left early, damage), **Advance** (family need, medical)
- Quick amounts ₹50 · ₹100 · ₹200 · ₹500 plus a large numpad
- Works on absent days: no friction for an advance, a soft notice for extra/cut
- Duplicate guard across family phones

### <img src="docs/brand/icons/weekly-pay.svg" width="26" align="absmiddle"> Weekly Pay
- One card per worker: days, wage lines, extras, cuts, advances, carry-over
- Mid-week wage changes split into separate lines
- Negative weeks carry forward instead of showing a negative payout
- **Mark as paid** locks the week, and only the owner can un-mark it

</td>
    <td width="50%" valign="top">

### <img src="docs/brand/icons/register.svg" width="26" align="absmiddle"> Week register
- The notebook grid: `X` present, `½` half, `–` absent
- **Strictly view-only.** Edits always go through the attendance screen
- Notebook-style weekly PDF export from Farm Summary

### <img src="docs/brand/icons/workers.svg" width="26" align="absmiddle"> Workers, groups & family
- Each worker has their own daily wage (append-only history, past weeks never change)
- 5-step **Add worker** wizard: photo → name → gender → group → wage
- On-device photo compression (256 px WebP, ≤ 40 KB) stored without Cloud Storage
- Optional groups with six colour rings
- Invite family phones by **QR code**, with owner vs member permissions

### <img src="docs/brand/icons/offline.svg" width="26" align="absmiddle"> Built for the field
- **Offline first:** 100 MB Firestore cache, syncs when the signal returns
- **EN | தமிழ்** switch per phone, instant, without restarting the screen
- Multiple farms per account with a farm switcher
- Farm Summary and per-worker profile (week · month · all time)

</td>
  </tr>
</table>

---

## <img src="docs/brand/icons/design.svg" width="32" align="absmiddle"> Design system: Sunlit Field Ledger

<p align="center"><img src="docs/brand/design-system.png" alt="Sunlit Field Ledger design tokens" width="100%"></p>

The visual language is **warm paper and dark ink**, like a well-kept account book in the afternoon sun. No purple SaaS gradients, no glass, no heavy shadows.

### Colour tokens
All colours live in [`NaaleduColors`](app/src/main/java/com/naaledu/app/core/designsystem). Composables never hard-code hex values.

| Role | Token | Hex |
|---|---|---|
| Background | `PaperCanvas` | `#FAF6EE` |
| Cards | `CardSurface` | `#FFFFFF` |
| Quiet fill | `PaperSubtle` | `#F1EAE0` |
| Dividers | `BorderHairline` / `BorderStrong` | `#D6CEC0` / `#787166` |
| Text | `InkPrimary` / `InkSecondary` / `InkMuted` | `#181715` / `#4E4A43` / `#625D54` |

### Six semantic states
Every state is shown with **colour + icon + text** together, so it never relies on colour alone.

| State | Ink | Surface | Used for |
|---|---|---|---|
| <img src="docs/brand/icons/state-present.svg" width="18" align="absmiddle"> Present / Add / Done | `#166534` | `#E3F5E9` | Present marks, primary CTAs, extras |
| <img src="docs/brand/icons/state-half.svg" width="18" align="absmiddle"> Half day | `#8F4700` (fill `#B45309`) | `#FEF0C7` | Half-day marks |
| <img src="docs/brand/icons/state-cut.svg" width="18" align="absmiddle"> Cut | `#B42318` | `#FEECEB` | Deductions, delete |
| <img src="docs/brand/icons/state-advance.svg" width="18" align="absmiddle"> Advance / Weekly Pay | `#1849A9` | `#E8F0FE` | Advances, pay, family invites |
| <img src="docs/brand/icons/state-conflict.svg" width="18" align="absmiddle"> Conflict / Unsynced | `#B53B08` | `#FFF0E5` | Records disagree, pending sync |
| <img src="docs/brand/icons/state-absent.svg" width="18" align="absmiddle"> Absent / Locked / Inactive | `#57534E` | `#EFECE6` | Absent, paid & locked weeks |

**Group rings:** Violet `#6D28D9` · Teal `#0E7490` · Orchid `#A21CAF` · Bronze `#7A5C00` · Umber `#7C2D12` · Slate `#1E293B`

### Typography
- **Plus Jakarta Sans** for Latin text and **Noto Sans Tamil** for Tamil, both bundled in [`res/font`](app/src/main/res/font)
- Tabular numerals (`tnum`) on every amount and count, with Indian grouping: `₹1,20,000`
- Body ≥ 15 sp, amounts and counts ≥ 24 sp, font padding kept for Tamil ascenders

### Ergonomics & motion
| Rule | Value |
|---|---|
| Choices per screen | max **4** |
| Touch targets | ≥ **48 dp** |
| Worker tiles | ≥ **88 dp** wide, 3 across under 480 dp, 4 across above |
| Bottom CTA | full width, min **56 dp** high |
| Hidden gestures | **none**: no swipe, long-press or double-tap actions |
| Attendance stamp | `spring(0.65, 700)` on `graphicsLayer`, honours reduced motion |
| Haptics | `ToggleOn`, `ToggleOff`, `SegmentTick`, `Confirm`, `Reject` via `FarmHaptics` |

### Icons
Custom duotone vector set in [`res/drawable`](app/src/main/res/drawable): 24 dp grid, 1.9 dp rounded strokes, 16 % tinted fill. Examples: `ic_attendance_stamp` (clipboard check-sheet), `ic_weekly_pay`, `ic_advance_cash`, `ic_half_day_pie`, `ic_conflict_alert`.

> **For designers:** the banner and design sheet are plain HTML in [`docs/brand/`](docs/brand) using the bundled fonts. Edit them and re-render with headless Chrome (command at the top of each file). Screenshots are regenerated from code, see [Regenerating screenshots](#regenerating-screenshots).

---

## <img src="docs/brand/icons/money-rules.svg" width="32" align="absmiddle"> Money rules

All money is stored as **`Long` paise** (`₹1 = 100`). No floating point anywhere.

```
To pay = Σ day wages + Extras − Cuts − Advances − Carried in + Adjustment
```

- A half day keeps its exact paise (e.g. ₹451 ÷ 2 = `22550` paise) through the sum.
- Only the **final** amount is rounded half-up to the rupee: `((p + 50) / 100) * 100`.
- If the result is below zero, the worker is paid ₹0 and the difference **carries out** to next week.
- Wage on a date = the latest wage-history row valid on or before that date, so editing a wage never changes a past week.
- Payments are cash only in v1 (`paymentMode = "CASH"`).

---

## <img src="docs/brand/icons/architecture.svg" width="32" align="absmiddle"> Architecture

```mermaid
flowchart TB
    subgraph UI["UI · Jetpack Compose + Navigation 3"]
        S1[Home] --- S2[Attendance] --- S3[Money] --- S4[Weekly Pay] --- S5[Week Register] --- S6[Workers & Groups]
    end
    subgraph VM["ViewModels · Hilt · @Immutable UI state"]
    end
    subgraph DOMAIN["Domain · pure Kotlin"]
        E1[PayCalculator] --- E2[ConflictResolver] --- E3[SummaryCalculator] --- E4[Duplicate & last-day rules]
    end
    subgraph DATA["Data"]
        R1[Repositories] --> FS[(Cloud Firestore<br/>100 MB offline cache)]
        R1 --> DS[(DataStore<br/>language · active farm)]
        AU[Google Sign-In<br/>Credential Manager] --> FA[Firebase Auth]
    end
    UI --> VM --> DOMAIN
    VM --> DATA
    FS <-->|security rules| RULES[[firestore.rules]]
```

### Project structure
```
app/src/main/java/com/naaledu/app/
├── core/
│   ├── designsystem/   NaaleduColors, theme, icons, haptics, motion
│   ├── i18n/           Locale provider (EN | தமிழ் without recreate), rupee formatter
│   ├── datastore/      Per-device preferences
│   └── pdf/            Weekly register PDF
├── domain/
│   ├── model/          Farm, Worker, Group, Attendance, MoneyEntry, Settlement…
│   ├── engine/         Pay, conflict, summary and duplicate-guard logic
│   └── repository/     Interfaces
├── data/               Firestore repositories, mappers, session store, Hilt modules
└── ui/                 home · attendance · money · pay · register · workers · summary · onboarding
firebase/
├── firestore.rules     Role checks, locks, append-only history
└── rules-tests/        Emulator test suite (Node)
```

### Sync & conflict model
- Attendance doc `farms/{farmId}/attendance/{date}_{workerId}`. Each phone writes **only its own** `marks.{uid}` with a merge, so two phones never overwrite each other.
- Marks that disagree raise the **Records disagree** card and block *Mark as paid* until someone resolves it. The resolution is logged in `attendanceConflicts`.
- No transactions for attendance or money (they fail offline). Settlements use a deterministic id `{weekStart}_{weekEnd}_{workerId}` with a transaction online and a batch fallback offline, enforced by `workerLocks` in the rules.
- Live listeners are bounded to a rolling 21-day window.

### Firestore collections
`users/{uid}/memberships` · `invites/{code}` · `farms/{farmId}` → `members`, `groups`, `workers`, `workerWageHistory`, `workerGroupHistory`, `workerPhotos`, `attendance`, `attendanceConflicts`, `moneyEntries`, `settlements`, `workerLocks`

---

## <img src="docs/brand/icons/stack.svg" width="32" align="absmiddle"> Tech stack

| Layer | Choice |
|---|---|
| Language | Kotlin 2.4 (K2), JDK 17 bytecode |
| UI | Jetpack Compose (BOM 2026.12), Material 3, `enableEdgeToEdge()` |
| Navigation | Navigation 3 (`navigation3-runtime` / `-ui`) |
| DI | Dagger Hilt with KSP |
| Backend | Firebase **Spark plan only**: Firestore, Auth, App Check (Play Integrity). No Cloud Storage, Functions or SMS |
| Sign-in | One-tap Google via Android Credential Manager |
| Local | Firestore offline persistence + Preferences DataStore (no Room) |
| Images | Photo Picker / camera → on-device WebP → Firestore `Blob`, shown with Coil 3 |
| QR | ZXing (generate) + Google Code Scanner (scan) |
| Build | AGP 9, Gradle 9, `minSdk 30`, `targetSdk 36`, `compileSdk 37`, R8 in release |
| Tests | JUnit, Robolectric + Compose UI tests, Firestore emulator rules tests |

---

## <img src="docs/brand/icons/build.svg" width="32" align="absmiddle"> Build & run

**Requirements:** Android Studio (with its bundled JBR 21), Android SDK 37, and a device or emulator on Android 11+.

```powershell
git clone https://github.com/rknishanth152-lgtm/naaledu-android.git
cd naaledu-android
.\gradlew.bat assembleDebug
```

Install on a connected phone:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### Firebase
The app expects `app/google-services.json` from a Firebase project with **Firestore**, **Google sign-in** and the SHA-1/SHA-256 of your signing key registered. To use your own project, replace that file and deploy the rules:

```powershell
firebase deploy --only firestore:rules,firestore:indexes
```

### Release build
```powershell
.\gradlew.bat assembleRelease
```
The release build is R8-shrunk and currently signed with the debug keystore (registered in Firebase) so it installs directly. Switch to a dedicated upload key before publishing to Play.

---

## <img src="docs/brand/icons/quality.svg" width="32" align="absmiddle"> Quality gates

| Gate | Command |
|---|---|
| Unit + ViewModel + Compose UI tests | `.\gradlew.bat testDebugUnitTest` |
| Lint (incl. no missing Tamil translations) | `.\gradlew.bat lintDebug` |
| Firestore security rules | `firebase emulators:exec --only firestore "npm --prefix firebase/rules-tests test"` |
| Debug / release APK | `.\gradlew.bat assembleDebug assembleRelease` |

The Compose UI suite checks every screen at **360 dp width, font scale 1.3, Tamil locale**: touch targets ≥ 48 dp, bottom CTAs ≥ 56 dp, no clipped Tamil text, 3-across worker grid, and a Week Register with zero editable cells.

### Regenerating screenshots
The images in [`docs/screenshots`](docs/screenshots) come from [`ReadmeScreenshotTest`](app/src/test/java/com/naaledu/app/ui/ReadmeScreenshotTest.kt), which renders each real screen in English with sample data:

```powershell
.\gradlew.bat testDebugUnitTest -PreadmeShots --tests "*ReadmeScreenshotTest*"
```

---

## <img src="docs/brand/icons/scope.svg" width="32" align="absmiddle"> Scope

**In v1:** attendance, Extra / Cut / Advance, Saturday cash settlement, view-only register, workers, groups, family phones, EN | தமிழ், weekly PDF.

**Deliberately out of scope:** crop or plot tracking, hourly overtime calculators, UPI or bank payments, a worker-facing app, AI chat, WhatsApp pay slips.

---

## <img src="docs/brand/icons/workers.svg" width="32" align="absmiddle"> Contributing

Contributions are welcome, from fixing a Tamil string to improving sync. Start with an issue labelled [**good first issue**](https://github.com/rknishanth152-lgtm/naaledu-android/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22), and read [CONTRIBUTING.md](CONTRIBUTING.md) for setup and house rules. Found a bug? [Open an issue](https://github.com/rknishanth152-lgtm/naaledu-android/issues/new/choose).

If Naaledu is useful or interesting to you, a star on GitHub helps other farm families and developers find it.

---

## <img src="docs/brand/icons/credits.svg" width="32" align="absmiddle"> Credits

- Fonts: [Plus Jakarta Sans](https://github.com/tokotype/PlusJakartaSans) and [Noto Sans Tamil](https://fonts.google.com/noto/specimen/Noto+Sans+Tamil), both SIL Open Font License 1.1 (see [`third_party/fonts`](third_party/fonts))
- Built with Jetpack Compose, Firebase, Hilt, Coil and ZXing

<p align="center"><sub>Made for the families who still keep the notebook. நன்றி.</sub></p>

<p align="center"><sub>Released under the <a href="LICENSE">MIT License</a>.</sub></p>
