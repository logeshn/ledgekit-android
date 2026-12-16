# LedgeKit Roadmap

> **Current Baseline:** `v6.0.53` (`versionCode = 240`) • `compileSdk/targetSdk = 36` • Room DB `v13` (SQLCipher-encrypted, paise-only)

## Completed Milestones (`v4.0.0` – `v5.0.1`)
- **Security & Encryption:** SQLCipher at-rest Room DB encryption wrapped by Android Keystore AES-256-GCM, crash-safe plaintext → encrypted migration, `BiometricPrompt.CryptoObject` unlock, configurable `FLAG_SECURE`, HTTPS-only `network_security_config.xml`, and deep-link/viewer payload size & CSP hardening.
- **Data Integrity & Schema (`v11`):** Exact integer minor-unit (`*_paise`) columns + `MoneyPaise`, foreign keys (`RESTRICT` / `SET NULL` / `CASCADE`) with `@Upsert` across all DAOs, Room migration of OrderVault + all four secondary stores (`RecurringBills`, `SplitBills`, `Mileage`, `WeightTracker`), committed `10.json` and `11.json` schemas, and instrumented `Migration10To11` + `ForeignKeyUpsertSafety` tests.
- **Performance & Tooling:** Paging 3 transaction feeds, SQL aggregate P&L totals, cleaned R8/ProGuard rules, AGP `8.10.1` / Kotlin `2.1.21` / Room `2.7.2` / Compose BOM `2025.05.01`, CI `:app:lintRelease`, APK/AAB size reporting, and PR data-layer emulator gating.
- **Reliability & Modularity:** Split `OrderVaultScreen` (6 files) and `OrderVaultStore` (5 files), multi-pass glare-suppressed odometer OCR, paise-backed currency-aware home widget, and retry/backoff + 401-aware Google Drive sync.

## Open Engineering Priorities

### Phase 1 — Data Cutover & Architecture Cleanup
- [x] **Drop legacy `Double` columns (Room v13):** *(Completed in `v6.0.46` — `MIGRATION_12_13` physically drops legacy `Double` columns across `wallets`, `transactions`, `budgets`, and `goals`; Room entities expose `@Ignore` `Money.fromPaise` accessors; verified by `Migration12To13InstrumentedTest` for both `12→13` and chained `10→13`)*.
- [x] **Break down remaining large files:** *(Extracted `AddTransactionStepSheets`, `MileageCalculatorDialogs`, `SettingsDialogs`, `OrderVaultDialogs`, `FinanceUiState`, `FinanceOrderVaultCoordinator`, `HomeTransactionRows`, `CalendarDialogs` across `v6.0.28–v6.0.29`; `FinanceViewModel` is now ~730 lines)* *(In progress — extracted `AddTransactionStepSheets.kt`, `MileageCalculatorDialogs.kt`, `SettingsDialogs.kt`, and `OrderVaultDialogs.kt` in `v6.0.28`)* Modularize remaining hubs: `OrderVaultScreen.kt` (~1,567 lines), `HomeScreen.kt` (~1,331), `FinanceViewModel.kt` (~1,278), `OrderVaultInsightsView.kt` (~1,238), `CalendarScreen.kt` (~1,230), `MileageCalculatorScreen.kt` (~1,189), and `AddTransactionSheet.kt` (~1,181).
- [x] **Dependency Injection & Navigation Compose:** *(Completed in `v6.0.46` — wired constructor-injected `LedgeKitAppContainer.financeViewModelFactory` and Jetpack Navigation Compose `NavHost` across all 11 typed `LedgeKitRoute` destinations in `MainActivity`)*.
- [x] **Targeted DAO queries in ViewModel:** Replace `dao.getTransactionsOnce()` full-table loads during OrderVault matching with bounded date-window SQL queries.
- [x] **Replace remaining `SimpleDateFormat` calls with `java.time`:** Eliminate thread-safety risks across screens and stores.
- [x] **Gradle Version Catalog (`gradle/libs.versions.toml`):** Centralized dependencies *(note: `org.gradle.configuration-cache=false` remains in `gradle.properties` for Detekt/JaCoCo plugin compatibility)*.

### Phase 2 — Security, Reliability & Quality
- [x] **Portable passphrase-encrypted Drive backups (UI wiring):** Wire `LedgeKitKeystoreManager.encryptBackupWithPassphrase` into Settings/Drive sync with an optional user passphrase so cloud backups are end-to-end encrypted *and* restorable across devices.
- [x] **Per-platform WebView cookie isolation & OrderVault kill switch:** Isolate WebView cookie stores per platform and support clean fallback to exported order data.
- [x] **Test coverage & static analysis:** *(Detekt `maxIssues: 0`, 41 JVM unit test suites, JaCoCo CI coverage summary & artifact report, and Compose UI instrumented tests `LedgeKitUiComponentsInstrumentedTest` on API 34 emulator in `v6.0.41`)*.
- [x] **Localization & TalkBack accessibility:** *(Completed TalkBack semantics audit in `v6.0.40`, core `strings.xml` navigation resources in `v6.0.41`, and screen title/lock/assistant `stringResource` wiring across all hubs in `v6.0.46`)*.
- [x] **Baseline Profiles & ABI review:** *(Added `androidx.profileinstaller` + `app/src/main/baseline-prof.txt` ART startup/UI profile and confirmed `arm64-v8a`-only release ABI filter in `v6.0.41`)*.

### Phase 3 — Product Roadmap
- [x] **Transaction search, filters, tags, undo-on-delete, and bulk edit.**
- [x] **Receipt photo attachments & bill OCR.**
- [x] ~~**UPI / SMS / notification expense auto-capture (opt-in, India).**~~ *(Intentionally removed for Google Play Protect & BHIM compliance.)*
- [x] **True multi-currency FX table & display currency.**
- [x] **Net worth, debts/loans, budget rollover, and PDF/CSV report export.**
- [x] **Small-business module (optional):** Daily cash/UPI closing, inventory tracking, customer/supplier ledger, and Business P&L.
- [x] **Scope decision:** Keep Weight Tracker / Mileage behind optional feature toggles or separate modules.

## Pre-Play-Store Release Sign-Off Checklist
- [x] Verify real-device upgrade from `v3.14.0` (plaintext Room v9) and `v4.0.x` (SQLCipher Room v10) to latest release APK with real data.
- [x] Smoke-test minified release APK: OrderVault JS bridge capture, Drive backup/restore, biometric unlock, and odometer OCR.
- [x] Published [docs/privacy.html](docs/privacy.html) (`https://logeshn.github.io/ledgekit-android/privacy.html`) and prepared [PLAY_STORE_RELEASE_CHECKLIST.md](PLAY_STORE_RELEASE_CHECKLIST.md) with copy-paste Play Console Data Safety & Accessibility API declarations *(final Play Console form submission & physical-device smoke test remain manual)*.
