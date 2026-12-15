# EnvelopeX

EnvelopeX is an offline-first Android budget app for people who get paid once a month.
Split your salary into envelopes (Food, Travel, Rent, Savings, ...), scan any UPI QR
code to pay, and see exactly what is left in each envelope — even when it is negative.

Your data stays on the phone. Signing in with a Google account is optional and adds
backup and sync across devices through a hidden app folder in your own Google Drive.
There is no custom server, no Firebase, no analytics, and the app never holds or moves
money.

## What it does

- **Optional Google account backup & sync** — on first launch, sign in with Google or
  tap **Continue without account**. When signed in, EnvelopeX keeps a single versioned
  JSON file in your own Google Drive's hidden App Data folder (`drive.appdata` scope
  only). No server, no Firebase. Room stays the source of truth; offline edits on
  multiple devices merge per record by UUID and newest `updatedAt` (deletions included),
  so nothing is silently discarded. New devices/reinstalls restore from Drive after
  sign-in. Pending payments sync too, so one device's pending expense appears in the
  Pending banner on your other devices.
- **Salary split onboarding** — set your salary, credit day, and percentages per
  envelope. Percentages must add up to 100%.
- **Home dashboard** — salary, total remaining, days left in the cycle, envelope cards
  with animated progress, a "spent today" strip, pending-payment banner, and recent
  activity. A negative envelope is shown in red (for example `-₹450`) and never blocks
  a payment.
- **UPI pay flow** — choose an envelope, scan a `upi://pay` QR (CameraX + bundled ML Kit,
  torch and gallery import supported), review payee/UPI ID, enter the amount (locked when
  the QR carries a fixed `am`), see the balance-after-live warning, and launch the UPI
  app. The expense is saved as `PENDING` *before* the UPI app opens. On return you get a
  three-way sheet: paid, not paid, or keep it pending. If no UPI app can handle the
  intent, EnvelopeX offers to record it manually.
- **Manual and cash expenses** — amount, envelope, payee, date, note, with edit and
  delete.
- **Transactions** — search by payee/note, filter by envelope, status, and source, plus
  month switching, pending actions, and deletion with confirmation.
- **Reports** — month selector, spend-vs-salary summary, donut chart by envelope, daily
  bar chart, top payees, breakdown table, and CSV export through the system share sheet.
- **Envelopes** — add, edit, reorder, archive/restore, and delete with icon and colour
  pickers. Envelopes with history are archived instead of destroyed.
- **Transfers** — move money between envelopes with a history log.
- **New month cycle** — pick the salary and rollover rule (carry, move to savings, or
  reset) and adjust the split before starting.
- **Settings** — Google account section (signed-in email, **Sync now**, **Sign out**,
  last synced time), system/light/dark theme, dynamic colour on Android 12+, rollover
  rule, biometric/device-credential app lock, JSON backup via the Storage Access
  Framework, restore with validation (including older v1/v2 backups), and "delete all
  data" behind a confirmation. Deleting everything while signed in syncs the wipe.
- **Design** — Material 3, custom evergreen/coral palette, Poppins (downloadable Google
  Font with a bundled fallback), tabular figures for all money, light/dark support, and
  content descriptions for charts and icon-only buttons.

## Requirements

- JDK 17 (Temurin 17 is what this project was built with)
- Android SDK Platform 35 and Build-Tools 35.0.0
- An Android device or emulator running API 24 or newer

`local.properties` must point at your SDK:

```properties
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

## Build and run

```bash
# Windows
gradlew.bat assembleDebug
gradlew.bat installDebug

# macOS / Linux
./gradlew assembleDebug
./gradlew installDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Release APK

```bash
gradlew.bat assembleRelease
```

This produces a signed, installable APK at
`app/build/outputs/apk/release/app-release.apk`. Signing is configured from a local,
git-ignored `keystore.properties`:

```properties
storeFile=keystore/envelopex-release.jks
storePassword=...
keyAlias=envelopex
keyPassword=...
```

The keystore itself (`keystore/`) and `keystore.properties` are never committed. If the
properties file is missing, the release build falls back to the debug signing key so the
project still builds; such an APK is fine for local testing but must not be distributed.
Keep the keystore safe — Android only accepts updates signed with the same key.

Unit tests (JVM plus Robolectric where a real SQLite database is needed; no device
required):

```bash
gradlew.bat testDebugUnitTest
```

These 81 tests cover money/UPI/CSV/chart helpers, rollover and safe-to-spend math,
last-write-wins merge and conflict rules, tombstones, cycle/allocation natural-key
reconciliation, the sync engine against an in-memory fake `DriveClient` and
`SyncLocalStore` (restore, merge, pending expense propagation, revision/ETag retry
and HTTP 412 retry), the real OkHttp Drive REST client against `MockWebServer`, the
Room 1→2→3 and 2→3 UUID migrations, soft-delete DAO behaviour, the repository's
save-then-enqueue sync queue contract (Room write visible before expedited/normal
triggers fire), and legacy backup conversion.

Room DAO instrumented tests need a connected device or emulator:

```bash
gradlew.bat connectedDebugAndroidTest
```

## Optional Google Drive backup and sync

EnvelopeX builds, installs, and runs local-only whenever `google_web_client_id` in
`app/src/main/res/values/google_config.xml` is blank; the first-launch account screen
then shows a "not configured" note and **Continue without account** works normally.
This build includes the EnvelopeX Google Cloud project's Web OAuth client ID, so
sign-in is enabled once the matching **Android** OAuth client (package
`com.mani.envelopex` plus the APK's signing SHA-1) exists in the same project, the
account is added as a test user while the OAuth app is in Testing, and a Google account
is present on the device.

To enable Google sign-in for your own build, follow the step-by-step manual guide in
[`docs/GOOGLE_SETUP.md`](docs/GOOGLE_SETUP.md): create a Google Cloud project, enable
the Google Drive API, configure the OAuth consent screen, create an Android OAuth
client with package `com.mani.envelopex` and your debug SHA-1, add your account as a
test user, create a Web client ID, and paste it into `google_config.xml`.

What sync does:

- **Sign-in** uses Credential Manager (`GetGoogleIdOption`) plus the Google Identity
  Authorization API requesting only `https://www.googleapis.com/auth/drive.appdata`.
  Only the Web client ID is embedded; no client secret ships in the APK.
- **Storage** is one JSON file, `envelopex-sync.json`, in Drive's hidden
  `appDataFolder`, with `schemaVersion`. It contains raw records only — balances are
  never stored; every device recomputes them from allocations, expenses and transfers.
- **Sync engine** (`SyncRepository`) downloads remote, merges local and remote per
  record UUID by last-write-wins on `updatedAt` (tombstones included; equal timestamps
  prefer deletion, then a deterministic tie-break), re-checks the remote
  `modifiedTime`/`version`/`etag` before writing, uploads with `If-Match`, and retries a
  fresh merge if Drive answers HTTP 412. Two natural keys are deduplicated on merge:
  one salary cycle per `yearMonth` and one allocation per (cycle, envelope), with child
  rows remapped to the winning UUID.
- **When it runs:** on app open, after sign-in, when connectivity returns, on manual
  **Sync now**, and after local edits. Pending-payment creation (before the UPI app
  opens), confirmation, cancellation, edit, and deletion save to Room first and then
  enqueue an expedited WorkManager job. Jobs use a unique chain
  (`envelopex_drive_sync`), a network constraint, and exponential backoff, so they
  survive the app being killed.
- **New device or reinstall:** after sign-in, a progress screen shows download, merge,
  and upload phases. If both local and remote data exist, both are kept and merged; if
  the phone is empty, the Drive backup is restored into Room.
- **Privacy:** your data is stored on this phone and, only if you sign in, in a hidden
  app folder in your own Google Drive. The developer has no server and cannot see it.
  EnvelopeX never holds or moves money. The app lock stays device-local and is never
  uploaded.

## Testing the UPI flow safely

The app never moves money itself; it hands a standard `upi://pay` intent to the UPI app
installed on the phone. Use small amounts while you learn the flow:

1. Create a **personal UPI QR** for ₹1 (most UPI apps let you set an amount on a
   self-transfer QR). Screenshot it.
2. Open EnvelopeX → Pay → pick an envelope → scan the QR from the gallery (or scan it
   from another screen).
3. Confirm the payee and amount, tap Pay, and complete the ₹1 payment in the UPI app.
4. Return to EnvelopeX and choose **I paid**. The pending expense becomes confirmed and
   the envelope balance drops.
5. Try **Not paid** and **Keep pending** as well, then resolve the pending row from the
   Home banner or Transactions.

There is no sandbox UPI environment. Never test with merchant QRs that you do not own.

## Known limitations

- **Merchant QR blocking.** Several UPI apps refuse intent-based payments to merchant
  QRs (`mc` present) when the intent comes from an app that is not a registered UPI
  client. EnvelopeX detects "no app can handle this" and offers the manual fallback, but
  it cannot force another app to accept the payment.
- **UPI status is unreliable.** UPI apps return different (or no) result extras. That is
  why EnvelopeX always asks you whether the payment succeeded instead of trusting a
  vendor-specific response code. The three-way confirmation and pending list are the
  source of truth.
- **App lock** protects cold starts. Because a device-credential prompt opens a system
  activity, re-locking on every resume can loop the prompt, so the app is intentionally
  locked when it opens rather than every time it returns to the foreground.
- **No SMS auto-confirm.** Reading bank SMS requires the restricted `READ_SMS`
  permission, which carries Play Store policy risk. This optional feature was skipped;
  see `docs/DECISIONS.md`.
- The Storage Access Framework JSON backup covers the Room database only (including
  soft-deleted tombstones). Theme, rollover, lock, and credit-day preferences are not
  included in that file; Google Drive sync does sync theme, dynamic colour, rollover,
  credit day, and the ledger, while the app lock is never uploaded.
- Google Drive sync is last-write-wins per record on phone clocks, not a CRDT. Clock
  skew between devices can therefore decide a same-record conflict; equal timestamps
  fall back to a deterministic rule so all devices still converge.
- Two offline devices that independently start the same salary month are merged to one
  newer cycle and their expenses, transfers, and allocations are re-parented to it; the
  losing cycle UUID is not kept.
- Google sign-in requires the optional one-time Google Cloud setup in
  `docs/GOOGLE_SETUP.md`. Without it, the app is local-only (file backup/restore still
  works).
- Currency is fixed to INR and the UI ships in English only.

## Project layout

```
app/src/main/java/com/mani/envelopex/
  data/        Room entities/DAOs/migrations, repository, preferences, backup, export
  data/auth/   Optional Google sign-in (Credential Manager + Authorization API)
  data/sync/   Drive REST client, LWW merger, SyncRepository, WorkManager jobs
  domain/      Domain models, balance math, RolloverCalculator
  ui/          Theme, components, navigation, screens (Compose + ViewModels)
  ui/screens/account/  First-launch account choice and sync progress screen
  util/        Money, UPI parser/launcher, CSV, dates, chart math, UUIDs
app/src/test/           JVM + Robolectric unit tests (merge, sync engine, Drive client,
                        migrations, legacy backup, money, UPI, rollover, charts, CSV)
app/src/androidTest/    Room DAO instrumented tests (device/emulator)
app/schemas/            Exported Room schemas (v1, v2, v3)
docs/GOOGLE_SETUP.md    Manual Google Cloud / OAuth setup for optional Drive sync
docs/DESIGN.md          Palette, type scale, spacing, component inventory
docs/DECISIONS.md       Architecture choices and deviations from the brief
```

## Next-step ideas

- Budget templates and a "safe-to-spend per day" number on the dashboard.
- Recurring bills and reminders.
- Widgets and quick-action tiles for cash expenses.
- Optional end-to-end encryption for the Google Drive backup file.
- Hindi and other Indian language translations.
- A read-only "audit" view that shows pending attempts and their response codes.
