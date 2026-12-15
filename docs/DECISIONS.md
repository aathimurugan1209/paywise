# EnvelopeX — Engineering Decisions

This file records every meaningful choice made while building the app, including
deviations from the spec and why.

## Environment

- **JDK:** Temurin 17.0.20 (already installed). Gradle runs with
  `JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot`.
- **Android SDK:** platform 35 / build-tools 35.0.0 were already installed. The
  installed stable platform is 35, so `compileSdk = 35` and `targetSdk = 35` are used.
  (As of the build date a newer platform may exist; 35 is the latest stable installed
  and is fully supported by AGP 8.9.1.)
- **Gradle:** wrapper 8.11.1, matching AGP 8.9.1's supported Gradle version.
- **Git:** installed at `C:\Program Files\Git` but not on PATH; the build session uses
  the absolute path. No repo-level change is needed.

## Architecture

- **Manual dependency injection** instead of Hilt. The app is a single-module,
  single-activity app; a small `AppContainer` created by the `Application` gives the
  same testability with fewer build plugins and no KSP/AGP version coupling. This is
  the fallback explicitly allowed by the spec.
- **MVVM + repository:** ViewModels expose immutable `StateFlow<UiState>`; repositories
  combine Room flows. Screens collect state with lifecycle awareness and send events
  back to the ViewModel; reusable visuals live in `ui/components`.
- **Single activity + Navigation Compose**, with the lock screen and onboarding
  rendered above the main nav graph based on app state.
- **Room** with KSP, exported schemas in `app/schemas`, and a migration registry
  (`DatabaseMigrations.ALL`) ready for future versions. Database starts at version 1.
- **DataStore Preferences** stores theme mode, dynamic-colour toggle, rollover rule,
  app-lock flag, and the salary credit day.
- **kotlinx.serialization** is used for JSON backup/restore DTOs. It is also handy for
  future sync work; the app has no network permission.

## Data model choices

- All money is `Long` paise. Parsing/formatting is pure Kotlin in `util/Money.kt`.
- `MonthCycleEntity` additionally stores `creditDate` (day of month) so the dashboard
  can compute days left accurately even when the salary lands on the 1st/31st.
- `TransferEntity` additionally stores `monthCycleId`. The spec's model omits it, but
  transfers must belong to a month for balances and reports to be correct.
- `ExpenseEntity` additionally stores `upiTxnId`, `responseCode`, and `createdAt`.
  These are nullable and reserved for recording a UPI app's response if a reliable one is
  ever available; the current confirmation flow does not trust vendor extras.
- Deleting an envelope **deactivates** it (`isActive = false`) when it has history.
  Hard deletion is only used when there are no expenses/transfers. This preserves
  financial history. Inactive envelopes are hidden from new payments but remain in
  old reports.
- Envelope balance = allocation + transfers in − transfers out − CONFIRMED expenses.
  PENDING expenses are shown but not deducted; CANCELLED expenses are ignored.
- Rollover rules:
  - `CARRY`: every previous balance (positive or negative) is added to the new
    allocation of the same envelope.
  - `MOVE_TO_SAVINGS`: positive leftovers move to the Savings envelope; negative
    balances stay with their envelope so debt is not silently erased.
  - `RESET`: previous balances are ignored.
  The pure function `RolloverCalculator` is unit-tested.

## UI and libraries

- **Charts:** implemented with Compose `Canvas` instead of Vico. Vico's 2.x API adds a
  large dependency surface for two simple charts, and custom drawing lets the donut,
  centre label, today highlight, and empty states match the design system exactly.
  Chart geometry is computed by pure functions (`ChartMath`) and unit-tested. This is
  a documented deviation from the suggested chart library.
- **Fonts:** Poppins is loaded through the Compose Google Fonts downloadable-fonts
  provider (with the official certificate arrays) and falls back to a bundled
  Poppins Regular for every weight. Downloads are used when Play services is available;
  the app is fully usable offline.
- **Motion and haptics:** number changes, chart progress, and the onboarding step
  transition animate. Confirming a payment fires a long-press haptic.
- **Icons:** Material Icons Extended. Envelope icons are stored as string keys and
  mapped to `ImageVector`s in one place.
- **QR scanning:** CameraX 1.4.1 + ML Kit bundled barcode scanning 17.3.0. The bundled
  artifact works offline and does not need the Play-services scanner module.
- **App lock:** AndroidX Biometric with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`.
  MainActivity extends `FragmentActivity` (required by BiometricPrompt) while still
  hosting Compose.
- **CSV export:** written to the app cache and shared with a `FileProvider`. No storage
  permission is needed.
- **Backup/restore:** uses the Storage Access Framework (`CreateDocument` /
  `OpenDocument`) with a JSON file. No storage permission is needed. Restore replaces
  all local tables in a single Room transaction after validation.
- **Dynamic colour:** enabled by default on Android 12+ with a settings toggle. The
  custom evergreen/coral palette is the fallback and the default below API 31.
- **Theme:** Material 3 light/dark, custom scheme. Status bar icon appearance follows
  the resolved theme.

## Pay flow

- The scanner accepts only `upi://pay?...`. Non-UPI QRs show a friendly error and do
  not navigate. Gallery images are decoded with `InputImage.fromFilePath` and fed to the
  same ML Kit scanner.
- UPI query parameters parsed: `pa` (required), `pn`, `am`, `cu`, `tn`, `mc`, `tr`.
  `am` is parsed as decimal rupees into paise with a strict, locale-independent parser.
- A QR with a fixed amount locks the amount field. Zero/negative/malformed amounts are
  rejected with a message rather than silently coerced.
- The expense is saved as `PENDING` **before** the UPI app is launched, so a process
  death cannot lose the attempt. On return, a confirmation sheet always appears.
- UPI apps disagree on result extras and many return nothing at all, so EnvelopeX does
  not try to interpret them. The user makes the final call with "I paid", "I did not
  pay", or "Keep pending"; the pending list can be resolved later.
- No UPI app / `ActivityNotFoundException`: the pending expense is kept and the screen
  offers "I paid manually, record it" (confirms the pending row) or "Keep pending" for
  later review.
- Duplicate taps are prevented by disabling the Pay button while the intent launches
  and by a guard in the ViewModel.
- Merchant-QR blocking by some UPI apps is explained in the UI and README; the manual
  fallback is always available.
- The app never moves money and requests no INTERNET permission.

## Optional SMS auto-confirm

- **Skipped.** `READ_SMS` is a restricted, high-scrutiny permission on Google Play, and
  the feature cannot be tested reliably in this environment. The app instead resolves
  pending payments with an explicit confirmation sheet and a pending-payments banner.
  This is recorded here as the spec allows.

## Testing

- Pure Kotlin unit tests cover UPI parsing (valid, no amount, fixed amount, malformed,
  non-UPI), paise formatting (including Indian grouping and negatives), rollover rules,
  CSV escaping, and chart math.
- Room DAO instrumented tests live in `app/src/androidTest` and run with
  `./gradlew connectedDebugAndroidTest` (device or emulator required). They check
  confirmed-only totals, pending resolution, allocation uniqueness, active/archive
  filtering, and transfer scoping.
- Compose UI tests are not included because no emulator is guaranteed here; the pay flow
  is kept in small, testable pure functions and ViewModels.

## Release signing

- A local PKCS12 keystore (`keystore/envelopex-release.jks`) signs release builds.
  Credentials live in a git-ignored `keystore.properties`; neither the keystore nor the
  passwords are committed.
- Without `keystore.properties`, `assembleRelease` falls back to the debug signing key so
  contributors can still build. Such an APK is only for local testing.
- R8/minification is disabled for the first release so the test build matches the debug
  behaviour. Before publishing, enable `isMinifyEnabled` and verify the keep rules.

## 1.1 fixes

- The payment confirmation uses a full-width Dialog with a bottom sheet-style Surface
  (not AlertDialog slots): title, message, then three full-width buttons 12dp apart.
  `dismissOnClickOutside` and `dismissOnBackPress` are off; the content scrolls and
  applies `navigationBarsPadding()`. Leaving with Home/app-switch keeps the expense
  PENDING, so it surfaces in the Home pending banner.
- `ScreenHeader` applies `statusBarsPadding()`, supports a leading back arrow, and caps
  titles at two lines; the NavHost consumes its Scaffold insets so screens don't double-pad.
- Safe-to-spend per day now sums only active envelopes with `countsTowardDailySpend` and
  rounds half-up to whole rupees (`Money.roundToRupee`). Savings and Rent/Bills default
  to excluded in onboarding and in `MIGRATION_1_2`; the flag is editable per envelope.
- Room schema version 2 adds `countsTowardDailySpend` (exported `2.json`). Backups bump
  to version 2; restoring a version 1 backup applies the same Savings/Rent/Bills defaults.
- Bottom navigation uses "History" instead of "Transactions" and adds horizontal padding
  so selection pills stay off the screen edges.
- The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE` with `tools:node="remove"`;
  ML Kit's transitive datatransport library declares them, but EnvelopeX must ship with no
  network permission.

## Other

- Package name is `com.mani.envelopex` as specified. App display name stays EnvelopeX.
- Permissions are `CAMERA` (QR scanning) and `USE_BIOMETRIC` (app lock). There is no
  `INTERNET` permission and no storage permission.
- No hardcoded UI strings; all user-visible text is in `res/values/strings.xml`.
- The app is portrait-friendly but not locked to portrait; layouts are responsive.
- Edge-to-edge is enabled with `enableEdgeToEdge()`; insets are consumed by scaffolds.
- The bottom bar has five tabs with a prominent circular Pay action in the centre.
  Pay, scanner, amount, manual entry, pending, envelopes, transfers, and new cycle are
  full-screen destinations outside the tab bar.
- App lock applies on cold start. Re-locking on every resume was rejected because the
  device-credential prompt is a separate activity, which can cause a lock prompt loop.
