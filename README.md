# LedgeKit — Personal & Business Expense Tracker for Android

A local-first Android expense tracker built with **Kotlin**, **Jetpack Compose (Material 3)**, **Navigation Compose**, **Room SQLite (v13, paise-only)**, and **SQLCipher (`4.21.0`) at-rest encryption** (`minSdk = 26`, `compileSdk/targetSdk = 36`).

## Key Features
- **Local-First & Encrypted:** Runs completely on-device with no mandatory login. Uses hardware-backed Android Keystore + SQLCipher database encryption at rest (with automatic plaintext-to-encrypted migration), Keystore-encrypted secondary preferences (`SecurePrefsHelper`), `BiometricPrompt.CryptoObject` unlock with direct `DEVICE_CREDENTIAL` screen-lock fallback on Android 11+, and configurable `FLAG_SECURE` screenshot blocking.
- **Backup & Migration:** Optional Google Drive AppData JSON backup/restore (with optional portable passphrase encryption, SHA-256 checksum verification, pre-restore local rollback, and retry/backoff sync), plus one-tap Cashew `.sql` import/export.
- **OrderVault:** Capture and reconcile Swiggy, Swiggy Instamart, Zomato, Zepto, and Blinkit orders with automatic filtering of payment-failed/cancelled orders, multi-app `Fetch All Apps`, and optional Swiggy Accessibility capture (bundled only in the `direct` distribution flavor).
- **Multi-Wallet, Categories, Budgets & Trackers:** Separate Personal, Business, and Savings wallets with exact integer minor-unit (`*_paise`) math, redesigned Categories Manager with nested subcategories, color swatches, and emoji picker, wallet transfers, Paging 3 activity feeds, SQL aggregate P&L analytics, Room-backed Recurring Bills, Split Bills (with zero-server share links), Mileage Calculator with multi-pass on-device ML Kit odometer OCR, and Weight Tracker.

## Distribution Flavors
- **`direct` (`assembleDirectRelease`):** Full sideload/GitHub APK including optional `SwiggyAccessibilityService` order capture.
- **`play` (`bundlePlayRelease`):** Google Play Store AAB with `SwiggyAccessibilityService` and `<queries>` excluded at manifest merge time (`BuildConfig.ENABLE_SWIGGY_ACCESSIBILITY = false`).

## Build Without Android Studio (GitHub Actions)
1. Push your repository to GitHub (`.github/workflows/build-apk.yml`).
2. Open the **Actions** tab → **Build Android APK** → runs Detekt (`maxIssues: 0`, including `UnusedImports`), 43 JVM unit test suites with JaCoCo coverage reporting, `:app:lintDirectDebug`, `:app:lintDirectRelease`, `:app:lintPlayRelease`, release APK (`direct`) & AAB (`play`) builds with ART Baseline Profiles and R8 size/DEX reporting, and API 34 `x86_64` emulator instrumented tests (`Migration9To10` through `Migration12To13`, `SqlCipherMigration`, `ForeignKeyUpsertSafety`, and `LedgeKitUiComponentsInstrumentedTest`).
3. Download **`LedgeKit-Release-APK`** (`direct` flavor) or **`LedgeKit-Release-AAB`** (`play` flavor for Play Store) from the workflow artifacts.

## Documentation
- **Release History:** [CHANGELOG.md](CHANGELOG.md) (latest: **v6.0.55**, `versionCode = 242`)
- **Engineering Roadmap:** [ROADMAP.md](ROADMAP.md)
- **Play Store Checklist:** [PLAY_STORE_RELEASE_CHECKLIST.md](PLAY_STORE_RELEASE_CHECKLIST.md)
- **Privacy Policy:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- **Security Policy:** [SECURITY.md](SECURITY.md)
- **Contributing:** [CONTRIBUTING.md](CONTRIBUTING.md)
- **License:** [MIT License](LICENSE)
