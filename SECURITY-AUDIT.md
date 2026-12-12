# Naaledu Security Audit (release readiness)

Date: 2026-12-12 · Branch: `master` · Scope: `app/` (manifest, build, App Check, logging, persistence) and `firebase/firestore.rules`.

The optional `security-audit-skills` and `android-development` skills are not installed in `.claude/skills/`. This audit used the installed `firestore-rules-creation`, `firebase-auth-basics`, `firebase-firestore` and `edge-to-edge` skills, plus a manual OWASP MASVS-style review.

## Summary

| # | Area | Finding | Severity | Status |
|---|------|---------|----------|--------|
| S1 | Build | Release had `isMinifyEnabled = false` and no resource shrinking. Debug-only code and full symbol names shipped, and the APK was larger | Medium | **Fixed** |
| S2 | Backup | `allowBackup="false"` does not cover Android 12+ device-to-device transfer. The Firestore cache, DataStore (`active_farm_id`) and worker photos could be copied to a new phone outside sign-in | Medium | **Fixed** |
| S3 | Rules | Settlement paise fields only had `>= 0` (no upper bound), and `adjustmentPaise` was any int. A hostile member could write absurd totals into the shared ledger | Medium | **Fixed + 2 tests** |
| S4 | Data integrity | Session "today" went stale overnight, so attendance/money defaulted to yesterday (logic, not access control; see `COMPOSE-AUDIT-REPORT.md`) | Medium | **Fixed** |
| S5 | Network | Cleartext was already off by default (targetSdk 36), but implicitly | Low | **Fixed** (explicit `usesCleartextTraffic="false"`) |
| S6 | Firebase | The Android API key in `app/google-services.json` is committed. This is normal for Firebase, but the key should be restricted | Low | Owner action (see below) |
| S7 | Release | The release APK is unsigned. No upload keystore is configured | Info | Owner action |
| S8 | Background reads | Firestore listeners stay attached while backgrounded | Low | Documented tradeoff |

No High or Critical issues were found.

## 1. Manifest

`app/src/main/AndroidManifest.xml`:

| Check | Result |
|-------|--------|
| `android:allowBackup` | `false` (API 30–31 cloud and adb backup off) |
| `android:dataExtractionRules` | **Added** `@xml/data_extraction_rules`. It excludes `root`, `file`, `database`, `sharedpref` and `external` from both cloud backup and device transfer (Android 12+) |
| `android:fullBackupContent` | **Added** `false` |
| Cleartext | **Added** `android:usesCleartextTraffic="false"`. All traffic is Firebase HTTPS/gRPC. The only `http://` strings in `res/` are XML namespace URIs |
| Exported components | `MainActivity` only (LAUNCHER, required). `AppLocalesMetadataHolderService` is `exported=false` and disabled. `FileProvider` is `exported=false` with `grantUriPermissions` |
| FileProvider paths | `cache-path camera_photos/` only. No root, external or files-dir exposure |
| Permissions | `INTERNET` and `ACCESS_NETWORK_STATE`. Camera is `required=false`, and the system camera intent and Photo Picker need no runtime permission. No storage, contacts, location or SMS permissions |
| WebView / JS bridges | None |

## 2. Logging

- There are no `android.util.Log`, `println` or `printStackTrace` calls in `app/src/main`, so nothing sensitive is logged in release.
- The debug App Check provider prints its debug token to logcat in **debug builds only**. It is `debugImplementation(libs.firebase.appcheck.debug)` and lives in `src/debug`.

## 3. App Check (per variant)

- `src/debug/.../AppCheckProviderFactoryHolder.kt` uses `DebugAppCheckProviderFactory`.
- `src/release/.../AppCheckProviderFactoryHolder.kt` uses `PlayIntegrityAppCheckProviderFactory`.
- `FirestoreConfig.initializeFirebase()` installs the factory before the first `FirebaseFirestore.getInstance()`.
- Owner action: in the Firebase console → App Check, register the release SHA-256 for Play Integrity, then turn on **enforcement** for Cloud Firestore once the release build is verified. Until enforcement is on, App Check only reports.

## 4. R8 / shrinking (S1)

`app/build.gradle.kts` now has:

```kotlin
release {
    isMinifyEnabled = true
    isShrinkResources = true
    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
}
```

`app/proguard-rules.pro`:

- Firestore documents are mapped by hand (there is no `toObject` or `@PropertyName` anywhere in `app/src/main`), so no model keep rules are needed.
- Hilt, Compose, Firebase, Coil, ZXing and Play Services ship their own consumer rules.
- Added: the Credential Manager → Play Services provider keep rule (loaded reflectively).
- Added: `-keepattributes SourceFile,LineNumberTable` plus `-renamesourcefileattribute SourceFile` for readable crash traces.

Result:

- `./gradlew assembleRelease` succeeds. `app-release-unsigned.apk` is **6.3 MB**, against 57.7 MB for debug.
- `mapping.txt` is produced under `app/build/outputs/mapping/release/`. Keep it with each release so crash traces can be de-obfuscated.

Debug bypass gating:

- `DemoSandbox.enter()` returns immediately when `!BuildConfig.DEBUG`.
- The onboarding demo buttons are composed only under `BuildConfig.DEBUG`.
- Even if a stub survives R8, the demo cannot be entered in release.

Still to verify on a real signed release build:

- Google Sign-In (Credential Manager) end to end.
- First Firestore read and write.
- Play Integrity token issuance.

R8 can only be fully trusted once these have been exercised on device.

## 5. Firestore rules re-verification (S3)

`firebase/firestore.rules` was re-read end to end. Emulator suite (`firebase emulators:exec --only firestore "npm --prefix firebase/rules-tests test"`): **117 passing** (115 previously plus 2 new).

| Attack | Result |
|--------|--------|
| Unauthenticated read/list of any farm path | Denied (default deny; `isAuthenticated()` on every path) |
| Cross-farm read/write (a member of farm B reading farm A) | Denied: every `farms/{farmId}/**` path requires `isFarmMember(farmId)` (members doc exists) |
| Privilege escalation: self-create as OWNER of someone else's farm | Denied: OWNER only when `farm.ownerUid == auth.uid` in the same batch; MEMBER only via an unused, unexpired, 6-digit invite consumed in the same batch |
| Changing own `role` in `members` / `userFarms` | Denied: `role` is immutable (`areImmutableFieldsUnchanged`) |
| Member edits wage, group, deletes worker/group, voids or un-marks a settlement | Denied: Owner-only (`isFarmOwner`) |
| Member re-points another worker's lock or deletes lock dates | Denied: `workerLocks` members are add-only (`removedKeys().size()==0 && changedKeys().size()==0`) |
| Writing another member's attendance mark | Denied: `marks.keys().hasOnly([auth.uid])` on create; the diff `affectedKeys().hasOnly([auth.uid])` on update |
| Negative or zero money (`amountPaise`) | Denied: `1..9,999,900` |
| Negative, fractional or absurd settlement totals | **Now denied:** each paise field is int `0..1,000,000,000` (₹1 crore); `adjustmentPaise` is `−1e9..1e9` |
| Oversized strings | Denied: names, reasons and notes are length-checked (e.g. `note <= 200`); photo Blob `<= 65,536` bytes; `marks` map `<= 30`; `lockedDates` `<= 400` |
| Schema pollution (extra fields) | Denied: `hasOnlyAllowedFields([...])` on every validator, for both create and update |
| Invite enumeration | Denied: `list: if false`; `get` needs an exact 6-digit code; expiry is 24h |

New tests in `firebase/rules-tests/test/firestore.rules.test.mjs`:

- `CANNOT write a Settlement with negative or absurd paise (bounds)`
- `CAN write a Settlement with a negative adjustment inside the bound`

> I've set up prototype Security Rules to keep the data in Firestore safe. They are designed to be secure for a farm-scoped family ledger: every read and write requires membership of that farm, roles cannot be self-assigned or changed, wage/group/void/un-mark operations are Owner-only, attendance marks are per-member and non-destructive, and every document has a strict field allowlist with type, size and amount bounds. However, you should review and verify them before broadly sharing your app. If you'd like, I can help you harden these rules.

The rules are **not deployed** by this pass. `.firebaserc` points at the live project, so deploy only after review:

```
firebase deploy --only firestore:rules
```

## 6. Secrets and configuration

- `app/google-services.json` and `.firebaserc` are committed (as in Run 3). The Firebase Android API key is an identifier, not a secret, but you should do the following:
  - In Google Cloud Console → APIs & Services → Credentials, restrict the Android key to package `com.naaledu.app` plus the debug and release SHA-1 fingerprints.
  - Restrict the key to the Firebase APIs actually used.
- No keystores, service-account JSON or tokens are in the repo.
- Spark-only check: no `firebase-storage`, no Functions, no Phone Auth, no `-ktx` artifacts.

## 7. Owner actions before Play upload

1. Create an upload keystore. Add a `signingConfigs.release` that reads from `keystore.properties` (git-ignored), then rebuild `assembleRelease` / `bundleRelease`.
2. Add the release SHA-1 and SHA-256 to Firebase (Google Sign-In and App Check), and restrict the API key (§6).
3. Review and deploy `firestore.rules`, then turn on App Check enforcement for Firestore.
4. Smoke-test the signed release on a device: sign-in, create a farm, mark attendance offline then online, and mark paid.
