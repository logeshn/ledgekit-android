# LedgeKit — Personal & Business Expense Tracker for Android

A local-first Android expense tracker built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room SQLite (v10)**, and **SQLCipher at-rest encryption** (`minSdk = 26`, `compileSdk/targetSdk = 36`).

## Key Features
- **Local-First & Encrypted:** Runs completely on-device without requiring Google login. Uses hardware-backed Android Keystore + SQLCipher database encryption at rest (with automatic plaintext-to-encrypted migration), Keystore-encrypted secondary preferences (`SecurePrefsHelper`), `BiometricPrompt.CryptoObject` unlock with device-credential fallback, and configurable `FLAG_SECURE` screenshot blocking.
- **Backup & Migration:** Optional Google Drive AppData JSON backup/restore (format v4 with SHA-256 checksum verification, pre-restore local rollback, and AES-256-GCM envelope support), plus one-tap Cashew `.sql` import/export.
- **OrderVault:** Capture and analyze Swiggy, Swiggy Instamart, Zomato, Zepto, and Blinkit orders with automatic filtering of payment-failed/cancelled orders, optional Swiggy Accessibility capture, and ledger reconciliation.
- **Multi-Wallet, Budgets & Analytics:** Separate Personal, Business, and Savings wallets with exact minor-unit (`*_paise`) balance math, wallet transfers, Paging 3 activity feeds, SQL aggregate P&L analytics, recurring bills, split bills, mileage calculator with unbundled ML Kit odometer OCR, and weight tracker.

## Build Without Android Studio (GitHub Actions)
1. Push your repository to GitHub (including `.github/workflows/build-apk.yml`).
2. Open the **Actions** tab → **Build Android APK** → wait ~2–3 minutes for unit tests, lint, release APK/AAB builds, and API 34 emulator tests.
3. Download **`LedgeKit-Release-APK`** (or **`LedgeKit-Release-AAB`** for Play Store) from the workflow artifacts.

## Documentation
- **Release History:** See [CHANGELOG.md](CHANGELOG.md) (latest: **v4.0.13**, `versionCode = 147`).
- **Architecture & Roadmap:** See [ROADMAP.md](ROADMAP.md).
- **License:** Licensed under the [MIT License](LICENSE).
