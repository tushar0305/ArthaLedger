# Artha Ledger

**Artha Ledger** is a native Android personal finance and financial intelligence application built with Kotlin, Jetpack Compose, Firebase Firestore, and Firebase AI Logic. Designed around Indian Rupee (`₹`) accounting with exact paise (`BigDecimal`) precision, it helps users track where their money comes from, where it goes, who owes them money, what they owe on loans, what bills are coming due, and how borrowed capital is utilized.

---

## Core Features

### 1. Calm Everyday Overview & Activity Feed
- **Daily Briefing (`OverviewScreen`)**: Surfaces overdue borrower repayments, EMIs due within 7 days, upcoming bills, low liquidity notices, and spending observations without accounting jargon.
- **Unified Money Activity (`ActivityScreen`)**: Chronological timeline combining ledger transactions, repayments, EMIs, bill reminders, and automated alerts.
- **Adaptive Navigation (`AppShell`)**: Clean bottom navigation bar on compact screens, `NavigationRail` on medium/expanded screens, and an organized sidebar drawer grouped by Everyday, Money & Loans, Plan & Records, and Settings.

### 2. Income, Spending & Purchase–Refund Pairing
- **Income & Spending (`IncomeExpenseScreen`, `TransactionsScreen`)**: Tracks income, expenses, internal transfers, fees, and category trends with daily, weekly, and monthly comparisons (`FinancialIntelligenceEngine`).
- **Purchase–Refund Pairing**: Supports explicit refund linking (`TransactionDetailSheet`) as well as automatic matching of recent refunds to prior purchases so net spending and monthly savings rates stay accurate.
- **Custom Everyday Categories & Keyword Rules (`CategoryManagerScreen`, `IntelligenceScreen`)**: Built-in everyday categories plus user-defined categories and learned keyword rules for automatic categorization.

### 3. Money Lent & Borrower Management
- **Lending Ledger (`LendingScreen`, `BorrowerDetailScreen`)**: Tracks personal lending with principal, accrued/received interest, partial repayments, overdue monitoring, and full borrower statements (`LendingInterestEngine`).
- **Funding Source Lineage**: Supports funding lendings directly from either bank/cash accounts or an existing loan, automatically linking capital utilization and net gain vs. borrowing cost.

### 4. Loans, EMI Schedules & Prepayment Analysis
- **Amortization & EMI Tracking (`LoansScreen`, `LoanDetailScreen`)**: Calculates exact monthly EMIs, principal vs. interest split, remaining tenure, overdue EMIs, and lump-sum prepayment savings (`LoanEmiEngine`).
- **Where Loan Money Went (`CapitalFlowScreen`, `CapitalFlowEngine`)**: Traces disbursed loan capital across business investments, asset purchases, or onward lendings—comparing realized, accrued, and unrealized returns against attributed borrowing cost without double-counting multi-hop transfers or internal account moves.

### 5. Automated Financial SMS Intelligence
- **On-Device Parsing & Deduplication (`SmsInboxReader`, `FinancialSmsReceiver`, `SmsTransactionEngine`)**: Reads financial alerts (UPI, cards, bank debits/credits, salary, refunds, EMIs) while strictly filtering out OTPs, promotional messages, and spam.
- **Privacy-First AI Enrichment (`ArthaAiService`)**: Sensitive digits, OTPs, and account numbers are masked on-device before optional category/merchant enrichment; extracted candidates appear in the **Auto-Track (SMS)** review center (`SmsReviewCenterScreen`) with configurable auto-save or review modes.

### 6. AI Financial Assistant & Document Intelligence
- **Grounded Assistant (`IntelligenceScreen`, `ArthaAiService`)**: Streams plain-English answers powered by **Firebase AI Logic** (`gemini-4-hydrogen` with `ThinkingLevel.LOW` and automatic split-timeout failover to `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`). Grounded strictly in a privacy-minimized snapshot of deterministic app metrics (net spend, refunds offset, 7-day dues, recurring bills, loan usage trail, income allocation, and prepayment previews).
- **Document Extraction (`DocumentsScreen`)**: Uses multimodal Gemini structured JSON output to extract fields from receipts, bills, or loan agreements as user-reviewed drafts before saving.
- **Semantic Search**: Natural-language query parsing across accounts, borrowers, loans, transactions, bills, documents, and reports.

### 7. Future Planning, Bills, Calendar & Reports
- **Bills & Due Dates (`ObligationsScreen`, `CalendarRemindersScreen`)**: Tracks fixed commitments, automatic recurring payment detection, due-date reminders, and monthly calendar views.
- **Projections, Goals & What-If Simulator (`PlanningScreen`)**: Multi-horizon cash flow projections (Optimistic / Expected / Conservative), goal feasibility assessments, and interactive what-if simulations.
- **Reports & Exports (`ReportsScreen`, `ReportExportManager`)**: Generates shareable financial summaries via Android `FileProvider`.

---

## Tech Stack & Architecture

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3 (`MaterialTheme`), adaptive layouts (`BoxWithConstraints`, bottom bar / navigation rail / modal drawer).
- **Architecture**: MVVM (`FinanceViewModel` + `StateFlow` / `collectAsStateWithLifecycle`) with pure deterministic domain engines in `com.example.domain.engine` and Firebase data layer in `com.example.data`.
- **Precision Math**: All monetary balances, interest calculations, and amortizations use integer paise (`Long`) and `BigDecimal` rounding (`HALF_UP`) to avoid floating-point drift.
- **Authentication**: Google Sign-In via Jetpack **Credential Manager** (`GetSignInWithGoogleOption`) backed by Firebase Authentication (`AuthHelper`).
- **Cloud Persistence**: **Firebase Firestore** (named database `ai-studio-android-arthaled-a2db3e8f-ed46-45b1-802f-2d7c6284b202` configured in `firebase.json` and `app/src/main/res/values/firebase_applet_config.xml`) with strict owner-only security rules (`firestore.rules`).
- **Cloud AI & Attestation**: **Firebase AI Logic** (`Firebase.ai`) protected by **Firebase App Check** (`AppCheckInit.kt` initialized before UI composition in `MainActivity.onCreate`, supporting debug tokens in debug builds and Play/reCAPTCHA attestation in release). No client-side Gemini API key is required.

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                  # App Gradle config, dependencies, signingConfigs, Secrets plugin
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml       # Permissions (INTERNET, ACCESS_NETWORK_STATE, READ_SMS, RECEIVE_SMS) & FileProvider
│       │   ├── res/                      # Compose resources, strings, launcher icons, firebase_applet_config.xml
│       │   └── java/com/example/
│       │       ├── MainActivity.kt       # Entry point, App Check initialization, Auth & AppShell host
│       │       ├── data/
│       │       │   ├── ai/               # ArthaAiService (Firebase AI Logic + failover + snapshot builder)
│       │       │   ├── export/           # ReportExportManager
│       │       │   ├── firebase/         # FinanceRepository, AuthHelper, AppCheckInit, PinSecurityHelper
│       │       │   ├── model/            # Domain, Firestore, and derived UI/analytics models
│       │       │   └── sms/              # SmsInboxReader & FinancialSmsReceiver
│       │       ├── domain/engine/        # Pure deterministic financial, EMI, lending, SMS & capital flow engines
│       │       └── ui/
│       │           ├── components/       # Reusable M3 financial cards, PIN lock overlay, pickers, rows
│       │           ├── navigation/       # NavigationBar, NavigationRail, Sidebar drawer chrome
│       │           ├── screens/          # Feature screens and quick-entry bottom sheets
│       │           ├── theme/            # ColorScheme, Typography, Shapes, FinanceColors
│       │           └── viewmodel/        # FinanceViewModel
│       └── test/java/com/example/        # JVM unit tests (Finance, CapitalFlow, Intelligence, SMS engines)
├── firebase.json                         # Named Firestore database & emulator port (8085) config
├── firestore.rules                       # Zero-trust owner-scoped Firestore security rules
├── firestore.test.js                     # Automated Firestore rules unit tests (@firebase/rules-unit-testing)
├── gradle/libs.versions.toml             # Gradle Version Catalog
└── metadata.json                         # AI Studio project metadata
```

---

## Build & Setup

### Prerequisites
- Android Gradle Plugin `9.1.1`, Kotlin `2.4.21`, Java `11+`, `compileSdk 36`, `minSdk 24`, `targetSdk 36`.
- A valid `app/google-services.json` and Firebase project with **Authentication (Google Sign-In)**, **Cloud Firestore**, **Firebase AI Logic**, and **App Check** enabled.

> **Environment note:** Do not hardcode API keys or create `local.properties` in this workspace. Firebase AI Logic authenticates through App Check (`GEMINI_API_KEY` is not used; see `.env.example`).

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```

### Run Unit Tests
Run the financial, SMS, intelligence, and capital flow engine unit tests on the JVM:
```bash
./gradlew :app:testDebugUnitTest \
  --tests "com.example.FinanceEngineUnitTest" \
  --tests "com.example.CapitalFlowEngineUnitTest" \
  --tests "com.example.FinancialIntelligenceUnitTest" \
  --tests "com.example.SmsTransactionEngineUnitTest"
```

### Test Firestore Security Rules
Start the Firestore emulator on `127.0.0.1:8085` (matching `firebase.json`) and execute the Node test suite:
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Security & Privacy Guarantees

- **Strict User Isolation**: All Firestore collections (`userProfiles`, `accounts`, `borrowers`, `lendings`, `repayments`, `loans`, `emiPayments`, `ledger`, `goals`, `reminders`, `auditLogs`, `obligations`, `categoryRules`, `documents`, `capitalAllocations`, `capitalReturns`, `categories`, `smsCandidates`) enforce `request.auth != null && request.auth.uid == resource.data.userId` with field allowlists and server timestamp validation.
- **No Unredacted AI Payloads**: AI snapshots omit email addresses, phone numbers, raw bank account numbers, UTR references, and PIN hashes; SMS enrichment only receives redacted snippets after OTP rejection.
- **Optional App PIN Lock**: Client-side 4-digit PIN lock overlay (`PinSecurityHelper`, `PinLockOverlay`) guards sensitive data on app resume.
- **No Autonomous Money Movement**: Neither the AI assistant nor SMS automation initiates transfers, edits records silently without user rules/confirmation, or bypasses Android runtime permissions.
