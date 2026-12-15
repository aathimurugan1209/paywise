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
- **Room** with KSP, exported schemas in `app/schemas` (v1, v2, v3), and an explicit
  migration registry (`DatabaseMigrations.ALL`: 1→2 and 2→3). Database is at version 3.
- **DataStore Preferences** stores theme mode, dynamic-colour toggle, rollover rule,
  app-lock flag, salary credit day, and (1.2+) optional account state (email, name,
  last synced time, settings sync timestamp, first-launch account gate flag).
- **kotlinx.serialization** is used for JSON backup/restore DTOs and for the versioned
  Google Drive sync document (`schemaVersion = 1`).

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
  `OpenDocument`) with a JSON file. No storage permission is needed. Restore validates
  every reference before replacing all local tables in a single Room transaction.
  Backup format v3 (UUID ids, `updatedAt`, `isDeleted`, tombstones included) still
  accepts v1/v2 files with numeric ids via legacy DTOs + `UuidMigrationMapper`; v3
  restore asks WorkManager for a sync.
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
- The app never moves money. Since 1.2 the manifest includes `INTERNET` and
  `ACCESS_NETWORK_STATE`, used only for optional Google Drive App Data sync and
  WorkManager's network constraint; the pay flow itself remains fully offline.

## Optional SMS auto-confirm

- **Skipped.** `READ_SMS` is a restricted, high-scrutiny permission on Google Play, and
  the feature cannot be tested reliably in this environment. The app instead resolves
  pending payments with an explicit confirmation sheet and a pending-payments banner.
  This is recorded here as the spec allows.

## Testing

- Pure Kotlin unit tests cover UPI parsing (valid, no amount, fixed amount, malformed,
  non-UPI), paise formatting (including Indian grouping and negatives), rollover rules,
  CSV escaping, and chart math, plus (1.2) merge/conflict/tombstone rules, UUID mapping,
  the sync engine against fake `DriveClient`/`SyncLocalStore`, and the real OkHttp Drive
  client against `MockWebServer`.
- Robolectric unit tests (`@Config(sdk = [34])`) run real SQLite through Room for the
  1→2→3 and 2→3 migrations, soft-delete DAO queries, legacy v1/v2 backup conversion,
  and applying a merged payload with conflicting cycle UUIDs to Room. Robolectric and
  `androidx.test:core` are test-only dependencies; `unitTests.isReturnDefaultValues`
  and `isIncludeAndroidResources` are enabled.
- Room DAO instrumented tests live in `app/src/androidTest` and run with
  `./gradlew connectedDebugAndroidTest` (device or emulator required). They check
  confirmed-only totals, pending resolution, soft-delete visibility, allocation
  uniqueness, active/archive filtering, and transfer scoping.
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
- Room schema version 2 adds `countsTowardDailySpend` (exported `2.json`). Backups were
  bumped to version 2; restoring a version 1 backup applies the same Savings/Rent/Bills
  defaults (still honored by the v3 backup importer in 1.2).
- Bottom navigation uses "History" instead of "Transactions" and adds horizontal padding
  so selection pills stay off the screen edges.
- In 1.1 the manifest removed `INTERNET` and `ACCESS_NETWORK_STATE` with
  `tools:node="remove"`. In 1.2 those removals were reversed because optional Google
  Drive sync requires them; see the 1.2 section above.

## 1.2 Google Drive backup & sync

- **Optional and build-safe:** sign-in configuration lives in the blank string
  resource `google_web_client_id` (`res/values/google_config.xml`). If blank,
  `GoogleAuthManager` reports `NotConfigured`, the first-launch screen explains it, and
  the app remains fully usable local-only. No Google Cloud project is needed to build,
  run, or test the project.
- **Sign-in approach:** Credential Manager `GetGoogleIdOption` + `GoogleIdTokenCredential`
  identifies the account (email/name). The Google Identity Authorization API
  (`AuthorizationClient.authorize`) then requests only
  `https://www.googleapis.com/auth/drive.appdata`; the resulting short-lived access
  token is used as a Bearer token for Drive REST v3. This avoids `GET_ACCOUNTS` and
  deprecated `GoogleSignIn`/`GoogleAuthUtil` APIs. A Web OAuth client ID is required as
  `serverClientId`; only that public ID is embedded (no client secret).
- **Silent refresh:** foreground sign-in caches the token in memory for 50 minutes.
  `getAccessToken()` can silently re-authorize with the application context through
  `AuthorizationClient.authorize` for already-granted scopes; if consent is needed it
  returns null and the next foreground sign-in prompts. Tokens are never written to
  disk. Background sync cannot show UI; if silent auth fails the worker retries and the
  user can tap **Sync now** / sign in again. OAuth apps left in "Testing" with an
  External audience have weekly refresh-token expiry, documented in
  `docs/GOOGLE_SETUP.md`.
- **Drive file:** one JSON document, `envelopex-sync.json`, in `appDataFolder` with
  `schemaVersion = 1`. It contains envelopes, cycles, allocations, expenses, transfers,
  and `SyncedSettings` (theme, dynamic colour, rollover rule, credit day). Computed
  balances are never stored. `appLockEnabled` is device-local for security and never
  uploaded. Unknown keys are ignored; future schema versions are rejected.
- **Data model / migration:** Room version 3 converts every primary key to a UUID
  string and every foreign key to the matching UUID, and adds `updatedAt` + `isDeleted`
  to all five tables. `MIGRATION_2_3` reads old rows with cursors, maps ids via the
  pure `UuidMigrationMapper`, rebuilds tables/indexes with final names (old tables are
  renamed to `*_old` first), and stamps `updatedAt = now`, `isDeleted = 0`. Existing
  v1/v2 data is preserved. `MIGRATION_1_2` still runs first for v1 installs.
- **Soft deletes / tombstones:** user deletions set `isDeleted = true` with a fresh
  `updatedAt`; normal DAO reads/observers filter `isDeleted = 0`, while sync uses
  `*IncludingDeleted` queries. "Delete all data" soft-deletes every row so the wipe
  reaches other devices; local UI immediately shows onboarding. `createInitialMonth`
  resurrects a tombstoned cycle with the same `yearMonth` (and `startNewMonth` skips
  months that have any including-deleted cycle) because the unique `yearMonth` index
  covers tombstones too. Empty envelope deletion also soft-deletes; envelopes with
  history are archived via `isActive = false` so history survives.
- **Merge rules (`SyncMerger`, pure):** records are merged per UUID; records present on
  only one side are always kept. Higher `updatedAt` wins; equal timestamps prefer the
  deleted record, otherwise the lexicographically larger `toString()` wins. This is
  commutative, associative for these value sets, and idempotent so devices converge.
  Two natural keys are reconciled: salary cycles per `yearMonth` (pick winner, remap
  every allocation/expense/transfer referencing the losing cycle id) and allocations
  per `(monthCycleId, envelopeId)` (pick winner so totals never double-count). When
  applying to Room, any local cycle losing its `yearMonth` is hard-deleted first (its
  children cascade, then the merged child rows are re-inserted under the winner), which
  satisfies the unique index without losing records.
- **Sync algorithm (`SyncRepository`):** depends on `SyncLocalStore` + `DriveClient`
  interfaces; `RoomSyncLocalStore` and `GoogleDriveClient` are production bindings,
  in-memory fakes back unit tests. Steps: (1) list `appDataFolder` for the file; (2)
  download/decode if present; (3) read all local rows including tombstones; (4) merge;
  (5) re-list and compare a revision token (`id|version|modifiedTime|etag`) to detect a
  concurrent remote write and merge again if it changed; (6) apply merged payload to
  Room; (7) upload merged JSON with `If-Match: <etag>` on updates and multipart
  create/PATCH; (8) stamp `lastSyncedAt`. HTTP 412 is treated as a merge conflict and
  retried up to 3 attempts total; persistent churn fails without overwriting remote.
  A mutex serializes syncs; `status` exposes phase/error for Settings.
- **What happens on first sign-in / new device:** sign-in immediately runs through the
  same merge. Empty phone + remote data restores the backup into Room with a
  full-screen progress display (download → merge → upload → done). Both local and
  remote data present merges and keeps both sides; nothing is silently discarded. If
  the first sync fails (e.g. offline), sign-in stays valid, local data is untouched, and
  WorkManager retries.
- **Durable queue:** `EnvelopeRepository` writes Room first and then calls
  `SyncTrigger` (`requestSync` / `requestExpeditedSync`). Pending-expense creation
  (before launching the UPI intent), status confirmation/cancellation, pending edits,
  and deletions use expedited sync; other writes use normal sync. `WorkManagerSyncScheduler`
  enqueues unique work `envelopex_drive_sync` with `ExistingWorkPolicy.APPEND_OR_REPLACE`,
  `NetworkType.CONNECTED`, exponential backoff starting at 10 s, and expedited
  `OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST` for payments, so the job
  survives process death. `SyncWorker` returns success when signed out or on success,
  `Result.retry()` otherwise. Expedited work on Android 11 and below runs through
  WorkManager's foreground service, so `SyncWorker.getForegroundInfo()` supplies a
  low-importance notification (`ic_sync_notification`, sync channel strings) and the
  manifest declares `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC` and merges
  `foregroundServiceType="dataSync"` onto WorkManager's `SystemForegroundService`.
  Sync is requested on app open (RootViewModel), after sign-in, on connectivity return
  (`ConnectivityManager.NetworkCallback` + network constraint), when a pending
  WorkManager job runs, and on **Sync now**.
- **Pending payments across devices:** pending expenses are ordinary synced rows with
  their UUID and `PENDING` status. After a sync, Room's `observePending()` flow on the
  other device emits them, so the Home Pending banner and Pending screen show them with
  working confirm/cancel actions (which themselves trigger expedited sync). Verified by
  `SyncRepositoryTest.pendingExpenseFromDeviceOneAppearsOnDeviceTwoAfterSync` and
  `RoomSyncLocalStoreTest`.
- **First-launch gate / Settings UI:** `RootScreen` shows `AccountGateScreen` until
  `accountGateCompleted` (either "Continue without account" or successful sign-in).
  `StartIntentSenderForResult` handles the `NeedsAuthorization` consent resolution;
  `completeAuthorization` exchanges the result for an access token. Sign-in from
  Settings reuses the same flow plus post-sign-in sync. Settings shows signed-in email,
  last synced time, **Sync now**, **Sign out** (clears credential state/token, keeps local
  data), and setup guidance when not configured. Privacy copy (onboarding, gate,
  settings, README, `GOOGLE_SETUP.md`) states data lives on the phone and, if signed
  in, in a hidden app folder of the user's own Google Drive; the developer cannot see
  it; the app never holds or moves money.
- **Permissions:** the manifest now declares `INTERNET` and `ACCESS_NETWORK_STATE`
  (the previous `tools:node="remove"` entries were reversed) alongside `CAMERA` and
  `USE_BIOMETRIC`, plus `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC` for
  WorkManager's expedited-sync foreground fallback on older Android versions. No
  `GET_ACCOUNTS` permission is requested.
- **Tests:** `SyncMergerTest` (12), `SyncRepositoryTest` (12, fake Drive/local store),
  `GoogleDriveClientTest` (8, MockWebServer), `RoomSyncLocalStoreTest` (2, Robolectric
  Room), `SyncQueueTest` (4, Robolectric Room: pending payment is saved before the
  expedited trigger fires; confirm/cancel/edit/delete expedite; ordinary edits use
  normal sync), `DatabaseMigrationTest` (3, real SQLite v1/v2 → v3),
  `UuidMigrationMapperTest` (4), `BackupManagerTest` (4, legacy v1/v2 + v3 round-trip),
  plus updated rollover and snapshot tests. 81 JVM/Robolectric tests pass with
  `testDebugUnitTest`.

## Other

- Package name is `com.mani.envelopex` as specified. App display name stays EnvelopeX.
- Permissions are `CAMERA` (QR scanning), `USE_BIOMETRIC` (app lock), and (1.2+)
  `INTERNET` + `ACCESS_NETWORK_STATE` for optional Drive sync. There is no storage
  permission and no `GET_ACCOUNTS` permission.
- No hardcoded UI strings; all user-visible text is in `res/values/strings.xml`.
- The app is portrait-friendly but not locked to portrait; layouts are responsive.
- Edge-to-edge is enabled with `enableEdgeToEdge()`; insets are consumed by scaffolds.
- The bottom bar has five tabs with a prominent circular Pay action in the centre.
  Pay, scanner, amount, manual entry, pending, envelopes, transfers, and new cycle are
  full-screen destinations outside the tab bar.
- App lock applies on cold start. Re-locking on every resume was rejected because the
  device-credential prompt is a separate activity, which can cause a lock prompt loop.
