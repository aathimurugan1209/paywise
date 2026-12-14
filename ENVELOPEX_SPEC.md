# EnvelopeX: Full Build Specification

You are a senior Android engineer and UI designer. Build a complete, working Android app from scratch in this folder using this spec.

## 0. Autonomy rules (read first)

- Complete the ENTIRE project in one continuous run. Do not stop after a milestone and do not wait for my approval or feedback.
- Do not ask me questions. When something is ambiguous, make the most reasonable decision, write it down in `docs/DECISIONS.md`, and keep going.
- If a build or test fails, read the error, fix it, and rebuild. Repeat until it passes. Do not hand a broken build back to me.
- If a library or approach causes repeated trouble, switch to a simpler alternative (for example Hilt -> manual DI, Vico -> MPAndroidChart) and note it in `docs/DECISIONS.md`.
- Install or download anything you need (SDK packages, Gradle dependencies, fonts, icon sets). Only stop if something truly cannot be installed by you, and in that case finish everything else first and list exactly what I must do manually.
- Commit to git after every milestone with a clear message.
- Finish only when `./gradlew assembleDebug` succeeds and all unit tests pass.

## 1. App concept

App name: **EnvelopeX** (change it if you find a better name).

An envelope-budgeting app for people with a monthly salary, especially bachelors. The app NEVER holds or moves money. It only tracks it. Real payments are made in the user's own UPI app (GPay, PhonePe, Paytm, etc.) through UPI deep links.

Core flow:

1. When salary is credited, the user enters the amount and splits it into category "envelopes" (Food, Travel, Medical, Entertainment, Savings, Rent/Bills, Others, plus custom ones) by amount or percentage.
2. To spend: tap a category -> scan a UPI QR -> enter the amount in the app -> the app opens a UPI app with the payee and amount filled in -> the user pays with their PIN -> the user returns -> the app asks "Payment done?" -> on Yes, the amount is deducted from that envelope.
3. If an envelope goes below zero, payment is still allowed and the balance shows NEGATIVE in red (e.g. -₹450). Never block the user.
4. The user can track every expense of the month from A to Z with reports.

## 2. Tech stack (fixed)

- Language: Kotlin
- UI: Jetpack Compose + Material 3 (light and dark theme, dynamic color on Android 12+ with a custom fallback palette)
- Architecture: MVVM + Repository, Kotlin Coroutines + Flow, single activity with Navigation Compose
- Local database: Room (SQLite). No server, no login, no INTERNET permission. All data stays on the phone.
- DI: Hilt (or manual DI if Hilt causes build trouble)
- QR scanning: CameraX + Google ML Kit Barcode Scanning (bundled model, works offline)
- Charts: Vico (Compose charts), or MPAndroidChart as a fallback
- Preferences: DataStore
- Min SDK 24, compile/target SDK = latest stable
- Gradle Kotlin DSL with a version catalog (`libs.versions.toml`)

## 3. Environment setup (do this first)

- Check that JDK 17+, the Android SDK, and Gradle are available. Install anything missing (use `sdkmanager` for SDK packages and the Gradle wrapper for Gradle).
- Create the project with package name `com.mani.envelopex`, a Gradle wrapper, and a `.gitignore`. Run `git init`.
- You may download any UI library, icon set, or font that improves the design (Material Icons Extended, Google Fonts via the Compose downloadable fonts API, Vico, Lottie Compose for small animations). Add them through Gradle dependencies.

## 4. Data model (Room)

- **Envelope**: id, name, icon, colorHex, monthlyLimit (Long, paise), sortOrder, isActive
- **MonthCycle**: id, yearMonth (e.g. "2026-12"), salaryAmount, startedAt
- **EnvelopeAllocation**: id, monthCycleId, envelopeId, allocatedAmount
- **Expense**: id, envelopeId, monthCycleId, amount (paise), payeeName, payeeUpiId, note, timestamp, status (PENDING, CONFIRMED, CANCELLED), source (QR_UPI, MANUAL, CASH)
- **Transfer**: id, fromEnvelopeId, toEnvelopeId, amount, timestamp (for moving money between envelopes)

Rules:

- Store all money as Long in paise (no floating point). Format with the ₹ symbol and Indian digit grouping (₹1,25,000).
- Envelope balance = allocated amount - sum of CONFIRMED expenses in the current month +/- transfers. It can be negative.
- Export the Room schema and set up migrations.

## 5. Screens and features

### 5.1 Onboarding and salary setup

- Enter monthly salary and credit date.
- Suggested split template (e.g. Food 30%, Travel 10%, Medical 10%, Entertainment 10%, Rent/Bills 25%, Savings 15%). The user can edit amounts or percentages with sliders. Show "Unallocated: ₹X" live until it reaches zero.
- Each time salary is credited, start a new month cycle with a rollover choice: carry leftover (positive or negative), move leftover to Savings, or reset.

### 5.2 Home dashboard

- Top card: total salary, total spent, total remaining, and "Safe to spend per day" (remaining spendable / days left in the month).
- Envelope cards: icon, name, progress bar, balance. Colors: green under 70% used, amber 70-100%, red when negative. Negative shows as "-₹450".
- Floating "Pay" button (opens the category picker) and "Add manual expense".
- Recent transactions list and a "Pending payments" banner when any exist.

### 5.3 Pay flow (most important)

1. Tap an envelope (or tap Pay, then choose an envelope).
2. **Scanner screen**: CameraX preview with a QR frame overlay, torch toggle, and "pick QR from gallery". Parse the `upi://pay?...` string and extract `pa, pn, am, cu, tn, mc, tr`. Reject non-UPI QR codes with a friendly message.
3. **Amount screen**: show payee name and UPI ID. If the QR has a fixed amount (`am`), prefill and lock it; otherwise show a big numeric keypad. Show the envelope's balance and a live warning such as "This will put Food at -₹120", but still allow payment.
4. **Pay button**: save the Expense as PENDING, then launch an `ACTION_VIEW` intent with `upi://pay?pa=..&pn=..&am=..&cu=INR&tn=..` through a chooser so the user picks GPay, PhonePe, Paytm, etc. Use the Activity Result API and read the response (Status, txnId, responseCode) when the UPI app returns one.
5. **On return**, ALWAYS show a confirmation bottom sheet: "Did the payment go through? Yes / No / Not sure", pre-selected from the UPI response if available. Yes -> CONFIRMED and deduct. No -> CANCELLED. Not sure -> stays PENDING, resolvable later from the Pending payments banner.
6. Edge cases: no UPI app installed, user cancels, the app is killed while in the UPI app (on next launch, show pending payments), duplicate taps.
7. Some UPI apps block intent payments to merchant QR codes from unregistered apps. Detect failure responses, show a helpful message, and offer a fallback "I paid manually, record it" button.

### 5.4 Manual and cash expense

- Quick-add form: amount, envelope, note, date. Optimize for under 5 seconds.

### 5.5 Transactions and search

- Full month list grouped by day. Filter by envelope, status, and date range. Search by payee or note. Edit or delete an expense (balances update instantly).

### 5.6 Reports

- Monthly report: donut chart of spending by envelope, bar chart of daily spending, top payees, and a table of allocated vs spent vs balance per envelope.
- Month selector for previous months.
- Export the month as CSV and share it.

### 5.7 Envelope management

- Add, edit, delete, and reorder envelopes with icon and color pickers.
- Move money between envelopes ("borrow ₹200 from Entertainment to Food") with a history log.

### 5.8 Settings

- Theme (system, light, dark), rollover rule, app lock (AndroidX Biometric / device credential).
- Backup: export the whole database as a JSON file via the system file picker (Storage Access Framework) and restore from it.
- "Delete all data" with confirmation.

### 5.9 Optional (build last, behind a feature flag)

- Read bank debit SMS to auto-confirm pending UPI payments. Needs READ_SMS permission with a clear in-app explanation, processed on-device only. If it risks Play Store policy problems, skip it and record the decision in `docs/DECISIONS.md`.

## 6. UI and design requirements

- Clean, modern, friendly fintech look. Choose a distinctive primary and accent color, rounded cards (16-24dp), generous spacing, and large readable balance numbers.
- Use a good font through the Compose Google Fonts provider (Inter, Poppins, or DM Sans) with tabular numbers for amounts.
- Subtle animations: animated progress bars, animated number changes, screen transitions, haptic feedback on payment confirmation.
- Bottom navigation: Home, Transactions, Reports, Settings, with a prominent central Pay action.
- Empty states, loading states, and error states on every screen.
- Accessibility: content descriptions, 48dp minimum touch targets, font scaling support, good contrast in both themes.
- Before building screens, write `docs/DESIGN.md` (palette, typography, spacing, component list) and follow it.

## 7. Code quality

- Package structure: `data` (db, repository), `domain` (models, use cases), `ui` (screens, components, theme, navigation), `util` (UPI parser, money formatter).
- Put UPI parsing and money logic in pure Kotlin and unit test them: UPI URI parser (valid, missing amount, fixed amount, malformed), balance and negative balance calculation, rollover logic, paise formatting.
- Add Room DAO tests and, if time allows, a Compose UI test for the pay flow.
- No hardcoded strings: use `strings.xml`.
- Permissions: CAMERA only (plus READ_SMS only if the optional SMS feature is enabled). No INTERNET permission. Add `<queries>` for the UPI intent so package visibility works on Android 11+.

## 8. Milestones (run all of them back to back)

After each milestone: run `./gradlew assembleDebug`, fix all errors, and commit.

1. Project setup, theme, navigation shell, database schema
2. Salary setup and envelope split
3. Home dashboard with negative balance display
4. Manual expense and transaction list
5. QR scanner, UPI parser, amount screen, UPI launch, confirmation flow
6. Reports, charts, CSV export
7. Envelope management, transfers, settings, backup and restore, app lock
8. Polish, animations, empty states, unit tests, README

## 9. Final deliverables

- A debug APK built successfully at `app/build/outputs/apk/debug/`.
- `README.md`: what the app does, how to build and run, how to test the UPI flow safely (use a ₹1 payment to a personal QR first), known limitations (merchant QR blocking, unreliable UPI status), and next-step ideas.
- `docs/DESIGN.md` and `docs/DECISIONS.md`.
- A final summary message listing what was built, any decisions made, anything that could not be done, and anything I must do manually (for example, enabling USB debugging to install the APK).
