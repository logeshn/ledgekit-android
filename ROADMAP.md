# LedgeKit Roadmap

> **Current Baseline:** `v6.0.56` (`versionCode = 243`) • `compileSdk/targetSdk = 36` • Room DB `v13` (SQLCipher `4.21.0`, paise-only) • `direct` APK & `play` AAB flavors

## Completed Milestones (`v4.0.0` – `v6.0.56`)
- **Security & Encryption:** SQLCipher `4.21.0` at-rest Room DB encryption wrapped by Android Keystore AES-256-GCM, crash-safe plaintext → encrypted migration, `BiometricPrompt.CryptoObject` unlock with direct Android 11+ `DEVICE_CREDENTIAL` fallback, configurable `FLAG_SECURE`, HTTPS-only `network_security_config.xml`, portable passphrase-encrypted Drive backups, and deep-link/viewer payload size & CSP hardening.
- **Data Integrity & Schema (`v13`):** Physical drop of legacy `Double` columns across `wallets`, `transactions`, `budgets`, and `goals` (`*_paise` exact integers), foreign keys with `@Upsert` across all DAOs, Room migration of OrderVault + all four secondary stores, committed schemas (`9.json`–`13.json`), and instrumented migration + `ForeignKeyUpsertSafety` + `SqlCipherMigration` tests.
- **Architecture & Tooling:** Constructor-injected `LedgeKitAppContainer.financeViewModelFactory`, Navigation Compose `NavHost` across 11 typed `LedgeKitRoute` destinations, Paging 3 feeds, SQL aggregate P&L totals, Gradle Version Catalog (`libs.versions.toml`), Detekt (`maxIssues: 0`, including `UnusedImports`), 43 JVM unit test suites + JaCoCo reporting, `:app:lintDirectDebug` / `:app:lintDirectRelease` / `:app:lintPlayRelease`, ART Baseline Profiles, `arm64-v8a` release ABI filter, and `direct`/`play` product flavors isolating `SwiggyAccessibilityService`.
- **Product Features:** Redesigned Categories Manager (nested subcategories, color swatches, emoji picker with ZWJ grapheme handling), 3D L-bracket & ledger receipt logo, OrderVault multi-app `Fetch All Apps`, receipt photo attachments & bill OCR, true multi-currency FX, net worth/debts/budget rollover/PDF & CSV export, small-business Khata/inventory module, and optional Mileage/Weight trackers.

## Next Engineering Priorities
- [x] **Split all >1,000-LOC screens:** *(Completed in `v6.0.56` — all 8 screens now <1,000 LOC.)* — Break down remaining large UI files (`OrderVaultScreen`, `CalendarScreen`, `MileageCalculatorScreen`, `AddTransactionSheet`, `MainActivity`, `HomeScreen`, `SettingsScreen`, `WeightTrackerScreen`) into smaller stateless composables and state holders.
- [x] **Upgrade `kotlinx-coroutines-test` to `1.11.0` (PR #8):** *(Completed in `v6.0.56`.)*
- [ ] **Coordinated Gradle 9 + AGP 9 + Kotlin 2.5 + KSP + Detekt upgrade (PR #10):** Kotlin `2.5.0` requires Gradle `9.6+` (`org.gradle.plugin.api-version: 9.6`); upgrade Gradle wrapper, AGP, Kotlin, KSP, and Detekt together.
- [ ] **Tag & publish signed GitHub Releases:** Cut signed `v6.0.55+` GitHub Releases so direct APK downloads are discoverable outside Actions artifacts.
- [ ] **Expand Compose UI & ViewModel coverage:** Add instrumented navigation/regression tests for Categories Manager, OrderVault filters, and `play` flavor UI gating.
