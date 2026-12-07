# LedgeKit — Personal & Business Expense Tracker for Android

A brand-new, local-first Android expense tracker built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room SQLite**.

## Build Your `.apk` Without Android Studio (GitHub Actions)
1. Create a new private repository on GitHub (e.g., `ledgekit-android`).
2. Unzip `ledgekit-android.zip` and upload/push all files (including `.github/workflows/build-apk.yml`).
3. Open the **Actions** tab → **Build Android APK** → wait ~2–3 minutes.
4. Download the **`LedgeKit-v1-APK`** artifact, unzip `app-debug.apk`, and install on your Android phone.

## Key Features
- **One-Tap Migration:** Import your existing Cashew `.sql` backup (wallets, nested categories, transactions, budgets, objectives, and associated auto-titles).
- **Online Order Pipe Template:** Quick-entry builder for `Platform | Store | City | Items: ...` with Zomato, Swiggy, Zepto, Blinkit, Instamart, Flipkart Min & Amazon Now chips.
- **Multi-Wallet & Transfers:** Separate Personal, Business, and Savings wallets with clean wallet-to-wallet transfers.
- **Monthly Calendar View & Analytics:** Daily `+income / -expense` calendar grid and parent-category donut chart.
- **Google Drive JSON Backup & OrderVault CSV Import.**
