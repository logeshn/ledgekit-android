# LedgeKit — Personal & Business Expense Tracker for Android

A local-first Android expense tracker built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room SQLite (v12)**, and **SQLCipher at-rest encryption** (`minSdk = 26`, `compileSdk/targetSdk = 36`).

## Key Features
- **Local-First & Encrypted:** Runs completely on-device with no mandatory login. Uses hardware-backed Android Keystore + SQLCipher database encryption at rest (with automatic plaintext-to-encrypted migration), Keystore-encrypted secondary preferences (`SecurePrefsHelper`), `BiometricPrompt.CryptoObject` unlock with device-credential fallback, and configurable `FLAG_SECURE` screenshot blocking.
- **Backup & Migration:** Optional Google Drive AppData JSON backup/restore (format v4, schema v12, SHA-256 checksum verification, pre-restore local rollback, and retry/backoff sync), plus one-tap Cashew `.sql` import/export.
- **OrderVault:** Capture and reconcile Swiggy, Swiggy Instamart, Zomato, Zepto, and Blinkit orders with automatic filtering of payment-failed/cancelled orders, optional Swiggy Accessibility capture, and modularized screen/store architecture.
- **Multi-Wallet, Budgets & Trackers:** Separate Personal, Business, and Savings wallets with exact minor-unit (`*_paise`) balance math, wallet transfers, Paging 3 activity feeds, SQL aggregate P&L analytics, Room-backed Recurring Bills, Split Bills (with zero-server share links), Mileage Calculator with multi-pass on-device ML Kit odometer OCR, and Weight Tracker.

## Build Without Android Studio (GitHub Actions)
1. Push your repository to GitHub (`.github/workflows/build-apk.yml`).
2. Open the **Actions** tab → **Build Android APK** → runs Detekt (`maxIssues: 0`), JVM unit tests with JaCoCo coverage reporting, `:app:lintRelease`, release APK/AAB builds with ART Baseline Profiles and R8 size/DEX reporting, and API 34 `x86_64` emulator instrumented tests (`Migration11To12InstrumentedTest`, `ForeignKeyUpsertSafetyInstrumentedTest`, `LedgeKitUiComponentsInstrumentedTest`).
3. Download **`LedgeKit-Release-APK`** (or **`LedgeKit-Release-AAB`** for Play Store) from the workflow artifacts.

## Documentation
- **Release History:** [CHANGELOG.md](CHANGELOG.md) (latest: **v6.0.40**, `versionCode = 227`)
- **Open Engineering Roadmap:** [ROADMAP.md](ROADMAP.md)
- **Privacy Policy:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- **Security Policy:** [SECURITY.md](SECURITY.md)
- **Contributing:** [CONTRIBUTING.md](CONTRIBUTING.md)
- **License:** [MIT License](LICENSE)
