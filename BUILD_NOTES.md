# Build Notes — Naaledu

## Run 1 (2026-12-11): scaffold, design system, i18n, domain engine, TC-00..TC-14

### Resolved toolchain (verified against Google Maven / Maven Central / services.gradle.org)

| Item | Contract | Used | Note |
|---|---|---|---|
| Kotlin (KGP) | 2.4.21 | **2.4.21** | No patch change needed. AGP 9's built-in Kotlin asks for KGP 2.2.10; the Compose compiler plugin alias raises it to 2.4.21 (confirmed in `buildEnvironment`). |
| KSP | aligned with Kotlin | **2.3.15** | Since KSP 2.3.0, KSP versions no longer track Kotlin (`2.x.y-1.0.z` scheme dropped). 2.3.15 runs Hilt 2.60.1 on Kotlin 2.4.21. |
| AGP | 9.1.2+ | **9.5.3** | Latest stable. Needed for the `compileSdk { release(37) { minorApiLevel } }` DSL. |
| Gradle | 9.3.1+ | **9.9.4** | Latest stable; wrapper pins `distributionSha256Sum`. |
| Dagger Hilt | 2.60.1+ | **2.60.1** | KSP only (no kapt). |
| compileSdk | 37 | **37, minor 1 (android-37.1)** | **Adjustment:** Compose 1.13.1 (BOM 2026.12.00) requires compiling against 37.1+. AGP installed android-37.1 on first build. |
| minSdk / targetSdk | 30 / 36 | 30 / 36 | Same as the contract. |
| JDK | 17 | bytecode 17, build JVM 21 | Only JDK 21 is installed here (Android Studio JBR). `sourceCompatibility`/`jvmTarget` = 17. |
| Compose BOM | 2026.12.00 | 2026.12.00 | Compose UI 1.13.1, Material 3 1.5.0. |
| Navigation 3 | 1.2.2 | 1.2.2 | `lifecycle-viewmodel-navigation3` 2.11.1 (latest stable). |
| hilt-lifecycle-viewmodel-compose | 1.4.0 | 1.4.0 | |
| Firebase BoM | 35.3.0 | 35.3.0 | Only `firebase-firestore` 27.3.0, `firebase-auth` 25.0.0, `firebase-appcheck-playintegrity` 20.1.1. **No `firebase-storage`, no Firebase `-ktx`.** |
| google-services plugin | — | 4.4.4 | Generates `R.string.default_web_client_id` from the web OAuth client in `google-services.json`. |
| Credential Manager | — | credentials 1.6.0, googleid 1.2.1 | Latest stable. |
| DataStore Preferences | 1.1.1+ | 1.3.0 | |
| Coil | 3.6.1 | 3.6.1 | Pinned as in the contract (3.7.0 also exists). |
| ZXing core / Code Scanner | — | 3.5.4 / 16.1.0 | |

### Fonts
Plus Jakarta Sans and Noto Sans Tamil were downloaded from `github.com/google/fonts` (SIL OFL 1.1). They are bundled as variable fonts:
`res/font/plus_jakarta_sans.ttf` and `res/font/noto_sans_tamil.ttf`. The licence files are in `third_party/fonts/`. No system-font fallback was needed.

### Building in this sandboxed environment
The Gradle daemon failed with `Unable to establish loopback connection`: the JDK could not create its AF_UNIX pipe socket in the default temp dir. Workaround, needed only in this agent sandbox:

```
JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/dev/naaledu-android/.gradle/udtmp
```

Android Studio and a normal terminal do not need it.

### Evidence
`./gradlew testDebugUnitTest`: **BUILD SUCCESSFUL, 43 tests, 0 failures, 0 errors, 0 skipped**. Every case from TC-00 to TC-14 is covered by at least one test.

### Deferred to Run 2 / Run 3
- The five feature screens, plus the real Home and the Firestore repositories (100 MB persistent cache, 21-day listener window).
- `firestore.rules`, the rules tests and the emulator gate.
- `lintDebug`, the Compose UI checks (360dp, fontScale 1.3, `ta`), `assembleDebug` and `assembleRelease`.

## Run 2 (2026-12-11): data layer, Navigation 3, Onboarding + 6 screens, Firestore rules

### Additions & Spark-only verification
- Added `firebase-appcheck-debug` (`debugImplementation`, managed by Firebase BoM `35.3.0`) via variant-specific `AppCheckProviderFactoryHolder` (`src/debug` -> Debug provider, `src/release` -> Play Integrity provider). Still ZERO `firebase-storage`, ZERO `-ktx`, ZERO `storage.rules`, ZERO Room, ZERO Phone OTP.
- Added `kotlinx-coroutines-test:1.11.0` (`testImplementation`) for ViewModel unit tests.
- Enabled `buildFeatures.buildConfig = true` and configured `FileProvider` (`res/xml/file_paths.xml`) for camera photo capture prior to on-device `256x256` `WEBP_LOSSY` (`<= 40 KB` target, `64 KB` hard cap) Firestore `Blob` upload.
- Added `firebase/firestore.rules`, `firebase/firestore.indexes.json`, and `firebase.json` (Firestore only).

### Evidence
- `assembleDebug testDebugUnitTest`: **BUILD SUCCESSFUL — 51 tests, 0 failures, 0 errors, 0 skipped** (43 Run 1 tests + 8 Run 2 helper & ViewModel tests).
- Bilingual string parity: **311 EN keys == 311 தமிழ் keys**, 0 missing, 0 `"village"` / `"கிராமம்"` hits, 0 hardcoded `Color(0x...)` in `ui/`.
- Debug APK assembled at `app/build/outputs/apk/debug/app-debug.apk`.

### Deferred to Run 3
- Firebase emulator rules test suite (`firebase/rules-tests`) and `firebase emulators:exec` gate.
- `lintDebug`, Compose UI tests (`360dp`, `fontScale = 1.3f`, `locale = "ta"`), and `assembleRelease`.
