# EnvelopeX

EnvelopeX is an offline-first Android budget app for people who get paid once a month.
Split your salary into envelopes (Food, Travel, Rent, Savings, ...), scan any UPI QR
code to pay, and see exactly what is left in each envelope — even when it is negative.

Everything stays on the device. The app has **no INTERNET permission**, no analytics,
and no account.

## What it does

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
- **Settings** — system/light/dark theme, dynamic colour on Android 12+, rollover rule,
  biometric/device-credential app lock, JSON backup via the Storage Access Framework,
  restore with validation, and "delete all data" behind a confirmation.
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

Unit tests (pure Kotlin, no device needed):

```bash
gradlew.bat testDebugUnitTest
```

Room DAO instrumented tests need a connected device or emulator:

```bash
gradlew.bat connectedDebugAndroidTest
```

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
- Backup covers the Room database only. Theme, rollover, lock, and credit-day
  preferences are not included in the JSON file.
- Currency is fixed to INR and the UI ships in English only.

## Project layout

```
app/src/main/java/com/mani/envelopex/
  data/        Room entities, DAOs, converters, repository, preferences, backup, export
  domain/      Domain models, balance math, RolloverCalculator
  ui/          Theme, components, navigation, screens (Compose + ViewModels)
  util/        Money, UPI parser/launcher, CSV, dates, chart math
app/src/test/           JVM unit tests (money, UPI, rollover, charts, CSV)
app/src/androidTest/    Room DAO tests (device/emulator)
docs/DESIGN.md          Palette, type scale, spacing, component inventory
docs/DECISIONS.md       Architecture choices and deviations from the brief
```

## Next-step ideas

- Budget templates and a "safe-to-spend per day" number on the dashboard.
- Recurring bills and reminders.
- Widgets and quick-action tiles for cash expenses.
- Optional encrypted cloud backup using the user's own storage provider.
- Hindi and other Indian language translations.
- A read-only "audit" view that shows pending attempts and their response codes.
