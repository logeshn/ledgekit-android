# LedgeKit — Personal & Business Expense Tracker for Android

A local-first Android expense tracker built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room SQLite**.

## Build Your `.apk` Without Android Studio (GitHub Actions)
1. Push your repository to GitHub (including `.github/workflows/build-apk.yml`).
2. Open the **Actions** tab → **Build Android APK** → wait ~2–3 minutes for unit tests, lint, and release builds to finish.
3. Download the **`LedgeKit-Release-APK`** artifact (or **`LedgeKit-Release-AAB`** for Play Store) and install the APK on your Android phone.

## Key Features
- **Local-First Mode:** Runs completely on-device without requiring Google login, with optional Google Drive App Data JSON backup/restore (format v3, including OrderVault orders).
- **OrderVault:** Capture and analyze Swiggy, Swiggy Instamart, Zomato, Zepto, and Blinkit orders with automatic filtering of payment-failed/cancelled orders and Cashew-style reconciliation.
- **One-Tap Migration:** Import and export Cashew `.sql` backups (wallets, nested categories, transactions, budgets, goals, and associated auto-titles).
- **Online Order Pipe Template:** Quick-entry builder for `Platform | Store | City | Items: ...`.
- **Multi-Wallet & Transfers:** Separate Personal, Business, and Savings wallets with wallet-to-wallet transfers.
- **Monthly Calendar View, Budgets & Analytics:** Daily `+income / -expense` calendar grid, parent-category charts, and optional in-app biometric screen lock, configurable `FLAG_SECURE` screenshot-blocking toggle in Settings, and WorkManager background scheduling for daily alerts, widget refresh, and Drive auto-backup (local SQLite storage is not yet SQLCipher-encrypted).

## Recent Changes
- **v3.5.43:** Fixed Zomato 404 (`/users/orders` & `/login`) by loading `https://www.zomato.com/` directly and auto-opening the Zomato Sign-In modal when logged out; fixed Swiggy's mobile-web `We'll be back shortly / temporary glitch` screen by defaulting Swiggy to Desktop Chrome UA, loading `https://www.swiggy.com/` when logged out with auto Sign-In, and adding automatic glitch recovery.
- **v3.5.41:** Redesigned the Activity screen (`CalendarScreen.kt`) with Cashew-style horizontally scrollable inline **Monthly**, **Weekly**, and **Yearly** strips (with active underline, year/week labels, and a one-tap **Today** button), a 3-column `▾ Expense | ▴ Income | = Net` summary pill bar, date-grouped transactions with daily net totals, and fixed title/amount spacing in `TransactionRow`.
- **v3.5.37:** Added an interactive **How OrderVault Works** guide popup (auto-shown on first visit and reopenable via the `i` icon in the top bar) and a post-fetch **Fetch Complete → Tap Analyze ↑** floating coachmark with a pulsing spotlight ring and bouncing upward pointer directly below the **Analyze** button.
- **v3.5.36:** Split **Fried Chicken & Buckets** (Mingles Bucket, Crave Box, Popcorn, Wings, Strips, Nuggets, Broasted) into its own Rich Insights category, unified all veg/non-veg/egg starters & grill into **Starters, Grill & Curries**, expanded Karur Swiggy/Zomato dish coverage (Mandhi, Kushka, Kola Urundai, Pichipotta, Satti Soru, Pazhayasoru, Jigarthanda, Elaneer, etc.), and fixed whole-word matching (`classic` vs `lassi`, `Tea Cake`, `Bun Parotta`, `Egg Dosa`).
- **v3.5.35:** Upgraded Rich Insights with smart dish & shop merging (strips `x1 (₹...)` price tags, portion/weight suffixes, spelling/case variants, and UI-junk lines; expands to 10 accurate dish groups, shrinking Other Items from ~28% to ~2%), added search bars and clean metric badges in Shops & Items Tree, and made yearly bars and `+ more orders` fully clickable to filter and expand all order records.
- **v3.5.27:** Added `SwiggyYearTracker` to roll inferred years back accurately across multiple years (2026 → 2025 → 2024...) when Swiggy omits the year on Past Orders, while caching overlapping scroll frames.
- **v3.5.26:** Matched Swiggy's 2026 Past Orders card format (`Ordered: December 10, 7:36 PM • Bill Total: ₹111` + `1 X` item rows), fixed container visibility traversal, added Food/Instamart tab detection, and blocked Reorder menu false positives.
- **v3.5.25:** Hardened Swiggy Accessibility Capture to scan visible nodes across all active Swiggy windows (skipping hidden background ViewPager tabs) and recover cleanly from mid-transition stale-node exceptions.
- **v3.5.24:** Prevented Swiggy Accessibility Capture from false-triggering on Swiggy Home restaurant cards (`will be delivered in ... / costs ₹... for two`); waits cleanly until Past Orders is open.
- **v3.5.23:** Upgraded Swiggy App Accessibility Capture with reactive session loop, `dispatchGesture` swipe-up fallback for Compose/Litho lists, broader Past Orders screen detection, and Developer Terminal diagnostics.
- **v3.5.22:** Optional **Swiggy App Capture (Accessibility)** in OrderVault to extract all Swiggy & Swiggy Instamart orders directly from the native Swiggy Android app with smart auto-scroll, 'View More Orders' pagination, Android 13+ setup guide, and unit tests.
- **v3.5.21:** Inline parent/subcategory chips on Add/Edit Transaction, strict calculator keypad & single-line tabular amount banner, `CategoryMatcher` & meal-first OrderVault categorization, whole-word category emoji matching, Upcoming section on Home, single-line nav labels, and scroll-aware FAB.
