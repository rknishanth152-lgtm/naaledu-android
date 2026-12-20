# Contributing to Naaledu

Thanks for helping. Naaledu is used by farming families who keep wages in cash, so the bar is **correct money, calm UI, works offline**.

## Before you start
- Look for issues labelled [`good first issue`](../../issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22).
- For anything larger, open an issue first so we can agree on the approach.
- Please keep within the [scope](README.md#scope): no crop/plot tracking, UPI/bank payments, worker logins or AI chat.

## Set up
1. Android Studio (bundled JBR 21) and Android SDK 37.
2. `git clone` the repo and run `./gradlew assembleDebug`.
3. To use your own Firebase project, replace `app/google-services.json` and deploy `firebase/firestore.rules`.

## House rules
| Area | Rule |
|---|---|
| Money | Store every amount as `Long` paise. Round only the final "To pay" figure. |
| Strings | No hard-coded text. Every key in `values/strings.xml` needs a Tamil partner in `values-ta/strings.xml`. Use "Group / குழு" wording. |
| Colours | Use `NaaleduColors` tokens only, never hex values in composables. |
| UI | Touch targets ≥ 48 dp, bottom CTA ≥ 56 dp, max 4 choices per screen, no swipe or long-press actions. |
| State | `collectAsStateWithLifecycle()`, `@Immutable` UI state, stable keys in lazy lists. |
| Sync | Never use `runTransaction()` for attendance or money (it fails offline). Each phone writes only its own `marks.{uid}`. |
| Backend | Firebase Spark plan only: no Cloud Storage, Functions or SMS auth. |

## Before you open a pull request
```bash
./gradlew testDebugUnitTest      # unit, ViewModel and Compose UI tests
./gradlew lintDebug              # zero errors, no missing Tamil translations
./gradlew assembleDebug
```
If you touched `firebase/firestore.rules`, also run:
```bash
firebase emulators:exec --only firestore "npm --prefix firebase/rules-tests test"
```
If you changed a screen, regenerate the README screenshots:
```bash
./gradlew testDebugUnitTest -PreadmeShots --tests "*ReadmeScreenshotTest*"
```

Keep pull requests small and focused, and describe what you tested. By contributing you agree that your work is released under the [MIT License](LICENSE).
