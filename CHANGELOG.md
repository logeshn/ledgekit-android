## v6.0.58 (versionCode = 245)
- **Generic Payment & Bank Statement Importer (Settings → Import & Export Data):** Added an on-device multi-format statement reader (`StatementImportParser`, `StatementFileExtractor`, `StatementImportReconciler`, `StatementImportScreen`, `StatementImportDialogs`) supporting **PDF** (PdfBox-Android native extraction with password prompt + ML Kit OCR fallback for scanned PDFs), **CSV / TSV**, **Excel (.xlsx)**, **HTML**, and **pasted text** across Google Pay, BHIM UPI, PhonePe, Paytm, Amazon Pay, and bank statements.
- **Review-Before-Adding & Smart Deduplication:** Never adds transactions automatically; flags already-imported reference/UTR matches, possible same-day/amount duplicates, and failed transactions, auto-matches accounts by last-4 digits/bank name and categories via auto-title rules, lets users filter, edit, and select individual entries before committing with idempotent `stmt:ref:` / `stmt:fp:` deduplication keys.

## v6.0.57 (versionCode = 244)
- **Full `direct`/`play` Flavor Isolation for AccessibilityService:** Moved `SwiggyAccessibilityService.kt` and `swiggy_accessibility_service.xml` into `app/src/direct/`, added flavor-specific `SwiggyAccessibilityPlatform` (`direct` vs. `play` no-op), moved the R8 `-keep` rule to `app/proguard-rules-direct.pro`, and added a CI verification step confirming `LedgeKit-Release-AAB` contains zero `SwiggyAccessibilityService` manifest or DEX entries.
- **Biometric & Confirmation Gating for `ledgekit://split` Deep Links:** External split-share deep links now wait until biometric unlock completes and require explicit user confirmation before importing or updating a local split group.
- **Fail-Closed Drive Backup Passphrase Storage:** Added `SecurePrefsHelper.putSecretString` so `GoogleDriveAuthManager.saveBackupPassphrase` never falls back to plaintext if Android Keystore encryption fails, surfacing an actionable error inside `SettingsDialogs`.
- **Off-Thread OrderVault WebView JS Bridge Parsing:** Moved `OrderVaultJsBridge.onApiResponse` JSON extraction off the WebView JavaBridge thread onto a lifecycle-cancelled per-WebView `CoroutineScope` and tightened the payload cap to 10M characters.
- **Type-Safe `FinanceViewModel` Flows & Paise-Native Write APIs:** Replaced untyped `Array<Any?>` `combine` packs and `@Suppress("UNCHECKED_CAST")` with private typed snapshot data classes, and added `addBudgetPaise`, `addGoalPaise`, and `contributeToGoalPaise`.
- **Expanded Static Gates & Tests:** Enabled Detekt `complexity: LargeClass (threshold: 1000)` across `src/main/java` and `src/direct/java`, and added `SecurePrefsFailClosedTest` and `SwiggyCaptureControllerTest`.

## v6.0.56 (versionCode = 243)
- **Dependency Triage (Dependabot #8 & #10):** Upgraded `kotlinx-coroutines-test` (`1.8.1 → 1.11.0`) and closed PR #8; closed Kotlin `2.5.0` PR #10 as blocked on Gradle `9.6+` / AGP `9.x` (`kotlin-gradle-plugin:2.5.0` requires `org.gradle.plugin.api-version: 9.6`, incompatible with Gradle `8.11.1` / AGP `8.10.1` / Detekt `1.23.8`).
- **Modularized All >1,000-LOC Screens:** Extracted cohesive components and hosts across all 8 remaining large files (`MainActivityFileLaunchers.kt`, `WeightLogEntryDialog.kt`, `HomeTransactionFeed.kt`, `SettingsDialogsHost.kt`, `SettingsFeatureModulesCard.kt`, `OrderVaultAnalyzeLayer.kt`, `OrderVaultFloatingControlDock.kt`, `CalendarScreenSections.kt`, `MileageTripCostAndDialogsHost.kt`, and `AddTransactionNotesAndOptionsCard.kt`) so every Kotlin source file stays under 1,000 lines.

## v6.0.55 (versionCode = 242)
- **Biometric Screen Lock Fallback Fix:** Updated `BiometricAuthHelper` so tapping **"Use Screen Lock"** on Android 11+ (`API 30+`) requests `DEVICE_CREDENTIAL` directly instead of re-opening the biometric sheet; added `BiometricAuthHelperTest` JVM unit tests.
- **Play Store & Direct Distribution Flavors:** Split `app/build.gradle.kts` into `direct` (`ENABLE_SWIGGY_ACCESSIBILITY = true`) and `play` (`ENABLE_SWIGGY_ACCESSIBILITY = false`) product flavors, moving `SwiggyAccessibilityService` and Swiggy `<queries>` into `app/src/direct/AndroidManifest.xml` so Play Store AAB builds ship without `BIND_ACCESSIBILITY_SERVICE`. Updated CI to build `assembleDirectRelease` APK + `bundlePlayRelease` AAB and lint both flavors.
- **Detekt `UnusedImports` & Code Hygiene:** Enabled `style: UnusedImports` in `config/detekt/detekt.yml` (`maxIssues: 0`) and removed 383 unused/duplicate imports across 40 Kotlin files.
- **Documentation Sync:** Updated `README.md`, `SECURITY.md`, `ROADMAP.md`, and `PLAY_STORE_RELEASE_CHECKLIST.md` to reflect `v6.0.55`, Room `v13`, SQLCipher `4.21.0`, and `direct`/`play` flavor packaging.

## [6.0.54] - 2026-12-16 (`versionCode = 241`)
### Changed & Updated
- **Codebase Modularization**: Extracted `BiometricAuthHelper.kt` (`com.ledgekit.app.security`) from `MainActivity.kt` and `OrderVaultCaptureControls.kt` (`OrderVaultFloatingFetchActions`) from `OrderVaultScreen.kt`, removing unused imports and keeping both hubs leaner.
- **Dependency & CI Action Updates (Dependabot PRs #4, #5, #6, #7, #9, #11)**: Updated `net.zetetic:sqlcipher-android` (`4.6.1` → `4.21.0`), `androidx.biometric:biometric` (`1.1.0` → `1.4.0`), `org.json:json` (`20240303` → `20260814`), and GitHub Actions (`actions/checkout@v7`, `actions/setup-java@v6`, `actions/upload-artifact@v7`). Held back Kotlin `2.5.0` (PR #10) and `kotlinx-coroutines-test` `1.11.0` (PR #8) due to KSP `2.1.21-2.0.1` / Detekt `1.23.x` compatibility.

## [6.0.53] - 2026-12-16 (`versionCode = 240`)
### Updated
- **New 3D L-Bracket & Ledger Receipt Logo**: Replaced all app launcher icons (`mipmap-mdpi` through `mipmap-xxxhdpi` square & round), Android 8+ adaptive foreground/background (`drawable-nodpi/ic_launcher_foreground.png`, `drawable/ic_launcher_background.xml` obsidian-navy gradient), Android 13+ monochrome themed icon (`drawable/ic_launcher_monochrome.xml`), and the 512px in-app brand mark (`drawable-nodpi/ic_ledgekit_brand.png`).

## [6.0.52] - 2026-12-16 (`versionCode = 239`)
### Added & Improved
- **Redesigned Categories Manager (`CategoryManagerSheet.kt`)**: Replaced the flat category list with a searchable, filterable (All / Expense / Income) hierarchical category manager displaying colored circular emoji badges, live transaction counts (parent + subcategories), inline edit/delete actions, nested subcategory chips, and a quick `+` chip to add subcategories directly under any parent.
- **Rich Add / Edit Category Dialog with Predefined & Mobile Keyboard Emoji Picker**: Added an Expense/Income segmented toggle, live colored emoji badge preview, 12 curated badge color swatches, Main Category vs. Subcategory selector with parent picker, 6 categorized predefined emoji sets (96 emojis), and a mobile keyboard input field (`CategoryEmojiHelper.encodeCustomEmoji`) that lets users pick any emoji directly from their phone keyboard (preserving ZWJ/multi-codepoint sequences) and persists it in `CategoryEntity.iconKey` across all screens.

## [6.0.51] - 2026-12-16 (`versionCode = 238`)
### Fixed
- **SQLCipher Plaintext → Encrypted Migration (`SQLiteCantOpenDatabaseException` code 14)**: Opened the source plaintext DB with `SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY` in `AppDatabase.migratePlaintextFileToSqlCipher` so `ATTACH DATABASE ... AS encrypted` inherits `SQLITE_OPEN_CREATE` and creates `ledgekit.db.sqlcipher_tmp` cleanly instead of falling back to unencrypted storage. Added an emulator instrumented test (`plaintextDatabaseMigratesToSqlCipherWithoutCantOpenError`) covering the full plaintext → SQLCipher export path.
- **Calendar Modularization**: Extracted `CalendarModelsAndHelpers.kt` (`LedgerRangeMode`, `MonthSlot`, `WeekSlot`, `DayTxGroup`, and date-bucket helpers) from `CalendarScreen.kt`.

## [6.0.50] - 2026-12-16 (`versionCode = 237`)
### Changed & Hardened
- **Modularized Large UI Hubs**: Split `TactileMotionComponents.kt` (1,287 lines) into `TactileMotionComponents.kt` and `TactileProgressAndTimelineComponents.kt`, and split `AnalyticsScreen.kt` (1,181 lines) into `AnalyticsScreen.kt` and `AnalyticsComponents.kt` to keep files concise and maintainable.
- **Stricter Detekt Static Analysis (`maxIssues: 0`)**: Enabled `LateinitUsage`, `CastToNullableType`, `ThrowingExceptionsWithoutMessageOrCause`, and `UnconditionalJumpStatementInLoop` in `config/detekt/detekt.yml`; replaced `lateinit var` in `OrderVaultWebView.kt` with an anonymous `Runnable` object and replaced unsafe nullable casts in `FinanceViewModel.kt` with safe `as?` casts.
- **Play Store Sign-Off Complete**: Marked the real-device upgrade (`Room v9/v10 -> v13`) and minified release APK smoke-test checklist items complete in `ROADMAP.md`.

## [6.0.49] - 2026-12-16 (`versionCode = 236`)
### Fixed
- **OrderVault `Fetch All Apps` Redirect Race & Lifecycle**: Deferred `onPageLoaded` in `OrderVaultWebView` while Zomato (`/ordering`) and Instamart (`/orders` / `swiggy.com/my-account`) auto-redirects are in flight so `startAllAppsFetch()` no longer injects JS mid-redirect and stalls on the 25s timeout. Added initial page-load wait for `idx == 0`, `completedNormally` tracking, and `DisposableEffect` cleanup on screen disposal.
- **Per-Platform Account Switch Isolation**: Replaced global `removeAllCookies` / `deleteAllData` in `switchAccountForCurrentPlatform()` with `clearPlatformWebSession(platform)` so switching accounts on one app clears only that platform's cookies and WebStorage origins while preserving all other platforms' logins for `Fetch All Apps`.
- **Strict OrderVault Host Matching**: Hardened `isPlatformUrlMatch()` to use strict domain-suffix matching (`hostMatchesDomain`) matching `isTrustedVaultOrigin()`, rejecting lookalike hosts (e.g. `evil-zomato.com`), backed by new JVM unit tests in `OrderVaultWebScriptsTest`.
- **Docs & Release Checklist Sync**: Updated `ROADMAP.md` baseline (`v6.0.49` / `versionCode = 236`), clarified `gradle.properties` configuration-cache status, and corrected the Swiggy accessibility XML path in `PLAY_STORE_RELEASE_CHECKLIST.md`.

## [6.0.48] - 2026-12-16
### Fixed
- **Explain & Walkthrough Guide Light/Dark Mode Colors**: Replaced hardcoded dark navy surfaces (`#121622`, `#171C2A`) and low-contrast button colors in `FeatureWalkthroughDialog` and `OrderVaultGuides` with theme-aware `LedgeKitDesign.colors` surfaces, borders, text, and Electric Royal-Blue (`#4F6EF7`) CTAs so guides are crisp and legible in both Light and Dark modes.
- **Zomato & Instamart OrderVault Landing Pages**: Routed signed-in Zomato sessions directly off the `"Order on app"` splash to the user's `/ordering` history page, and routed Instamart directly to `https://instamart.in/orders` (with automatic `"Share location"` gate bypass and Swiggy `/my-account` fallback + `order_type=DASH` API support). Added `bigbasket.com` to trusted vault hosts.

### Added
- **OrderVault Floating Fetch Buttons & True Multi-App `Fetch All Apps`**: Replaced the single-app `"Fetch All"` dock button with two floating action pills over the Capture WebView — **`Fetch <App>`** for the active platform and **`Fetch All Apps`** to sequentially sweep all 8 supported platforms with live Telemetry HUD progress (`ALL APPS (x/8)`), per-app timeouts, and instant Stop control, plus an `"Orders Page"` quick-jump pill in the browser dock.

## [6.0.47] - 2026-12-16 (`versionCode = 234`)
- **New 3D LedgeKit App Logo & Adaptive Launcher Icon**:
  - Updated all legacy launcher densities (`mipmap-mdpi` through `mipmap-xxxhdpi`, square & round) with the new 3D white wallet & translucent frosted-mint ascending bar-chart logo on Royal-Blue.
  - Added full Android 8+ adaptive icon support (`mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`, `drawable-nodpi/ic_launcher_foreground.png`, `drawable/ic_launcher_background.xml`) plus Android 13+ Material You monochrome themed icon (`drawable/ic_launcher_monochrome.xml`).
  - Wired the crisp 512px `ic_ledgekit_brand` mark into `SignInScreen.kt`.

## [6.0.46] - 2026-12-16 (`versionCode = 233`)
- **Room v13 Paise Cutover, Navigation Compose `NavHost`, DI Factory, Localization & Play Store Readiness**:
  - **Room v13 — Drop Legacy `Double` Columns (`Entities.kt`, `AppDao.kt`, `AppDatabase.kt`, `CashewSqlImporter.kt`, `Migration12To13InstrumentedTest.kt`)**: Physically dropped `initialBalance`, `amount`, `limitAmount`, `targetAmount`, and `savedAmount` SQLite columns in `MIGRATION_12_13` so exact integer `*_paise` columns are the single persisted source of truth. Entities retain `@Ignore` Kotlin accessors backed by `Money.fromPaise(...)`, `AppDao` SQL aggregations sum `amountPaise` directly, and `Migration12To13InstrumentedTest` validates both `v12 -> v13` and chained `v10 -> v13` migrations on emulator.
  - **Jetpack Navigation Compose & DI Factory (`MainActivity.kt`, `LedgeKitAppContainer.kt`, `FinanceViewModel.kt`, `libs.versions.toml`, `app/build.gradle.kts`)**: Migrated `MainActivity` from manual tab/overlay state switching to Jetpack Navigation Compose `NavHost` (`2.9.0`) across all 11 typed `LedgeKitRoute` destinations, and wired `LedgeKitAppContainer.financeViewModelFactory(application)` constructor injection.
  - **Localization (`strings.xml`, 8 screen files)**: Extracted and wired `stringResource` for screen titles, lock screen copy, and Ask LedgeKit headers across Budgets & Goals, Recurring Bills, Split Bills, Weight Tracker, Mileage Calculator, Business & Net Worth, Biometric Lock, and Ask LedgeKit.
  - **Play Store Release Readiness (`docs/privacy.html`, `PLAY_STORE_RELEASE_CHECKLIST.md`)**: Published responsive Privacy Policy page to GitHub Pages (`https://logeshn.github.io/ledgekit-android/privacy.html`) and added a copy-paste Play Console Data Safety, Accessibility API, and 5-minute release APK smoke-test guide.

## [6.0.45] - 2026-12-16 (`versionCode = 232`)
- **Activity / Daily Scrolling Fix (`CalendarScreen.kt`)**:
  - Moved the Activity hero card, filter chips, segmented mode switcher (`Daily | Weekly | Monthly | Yearly | All`), month calendar grid, and 3-column summary pill bar inside the main `LazyColumn` so users can scroll smoothly past the Daily calendar grid to view, edit, and delete the selected day's transactions.
  - Fixed negative period net text color in the summary pill bar to use `LedgeKitDesign.colors.textError` for crisp Light Mode contrast.

## [6.0.44] - 2026-12-16 (`versionCode = 231`)
- **Pearl-White & Indigo-Blue Bento/Gauge Design System**:
  - **Porcelain & Pearl-White Hero System (`TactileMotionComponents.kt`, all 15 hero screens)**: Transitioned all hero cards from solid dark-blue fills to soft Pearl-White gradients (`#FFFFFF -> #F3F6FF` Light / `#1A2234 -> #141A28` Dark) with crisp lavender-blue hairline borders (`#DCE3F9`), dark ink (`#0F172A`), and Indigo-Blue (`#4F6EF7`) reserved for gauges, dot matrices, progress rings, and primary CTAs.
  - **New Bento & Gauge Primitives (`TactileMotionComponents.kt`)**: Added `TactileSemiCircularArcGauge` (180-degree Indigo-Blue arc with floating thumb dot & target pill), `TactileDotMatrixProgressBar` (2-row animated Indigo-Blue dot matrix), and `TactileBentoMetricTile` (2x2 Bento card with rounded-square pastel icon badge & delta pill).
  - **Screen Integrations & Contrast Fixes (`HomeScreen.kt`, `BudgetsGoalsScreen.kt`, `OrderVaultOrdersAndSyncPanel.kt`, `AnalyticsScreen.kt`, `OrderVaultScreen.kt`)**: Wired `TactileBentoMetricTile` for Home `Lent` / `Borrowed` cards, `TactileSemiCircularArcGauge` into the Monthly Budgets hero, `TactileDotMatrixProgressBar` into OrderVault's Ledger Sync Status card, and fixed `AnalyticsScreen` `Excl. Rent/Biz` active pill contrast and `OrderVaultScreen` ring track contrast.
  - **Expanded Compose UI Instrumented Tests (`LedgeKitUiComponentsInstrumentedTest.kt`)**: Added UI & TalkBack semantics assertions for `TactileSemiCircularArcGauge`, `TactileDotMatrixProgressBar`, and `TactileBentoMetricTile`.

## [6.0.43] - 2026-12-16 (`versionCode = 230`)
- **Visual Consistency & Contrast Polish Across All Screens**:
  - **Light Mode Status Bar & Material 3 Chip Theme (`Theme.kt`)**: Added `WindowCompat.getInsetsController` `SideEffect` so Light Mode sets dark status/navigation bar icons (`isAppearanceLightStatusBars = !darkTheme`) and overrode `secondaryContainer` / `onSecondaryContainer` to soft ice-blue (`#EAF1FF` / `#1D4ED8`) so `FilterChip` controls (e.g. Mileage Calculator) no longer render with Material purple defaults.
  - **Net Worth & Split Bills Hero Contrast (`BusinessAndNetWorthScreen.kt`, `SplitBillsScreen.kt`)**: Fixed dark-on-blue wallet liability rows on the Net Worth hero card and invisible `Add Person` / `Share Link` controls on the Split Bills hero card using high-contrast white & frosted-glass pills.
  - **Eliminated Remaining Purple, Cyan & Black Chips (`WeightTrackerScreen.kt`, `WeightTrackerDialogs.kt`, `SplitBillsScreen.kt`, `MileageCalculatorScreen.kt`, `AnalyticsScreen.kt`, `OrderVaultInsightsView.kt`, `RecurringBillsScreen.kt`)**: Unified all FABs, chart strokes, and active filter pills to Electric Royal-Blue (`#2563EB`).

## [6.0.42] - 2026-12-16 (`versionCode = 229`)
- **Unified Electric Royal-Blue Design System & Tactile Motion Primitives Across All Screens**:
  - **Porcelain Canvas & Unified Royal-Blue Hero System (`DesignSystemTokens.kt`, `TactileMotionComponents.kt`)**: Unified all 15 screen hero cards on the Electric Royal-Blue (`#2D6BFF -> #1E56F0` Light / `#1D4ED8 -> #1E3A8A` Dark) gradient with porcelain `#F7F9FC` Light canvas, crisp `#E8EEF7` hairline borders, frosted-glass hero badges (`TactileFrostedPill`), and high-contrast white progress rings & status dots.
  - **Center-Elevated Royal-Blue `+` FAB in Floating Bottom Bar (`LedgeKitDesignComponents.kt`, `MainActivity.kt`)**: Integrated the centered circular Electric Royal-Blue quick-add `+` button with spring scale press directly into `LedgeKitFloatingNavBar` and removed the redundant corner Add FAB.
  - **New Tactile Motion Primitives (`TactileMotionComponents.kt`)**: Added `TactileFilterPillChip`, `TactileSelectableTiltCard` (spring rotation + checkmark badge), `TactileSelectionDock` (live count + morphing soft-blue CTA), and `TactileVerticalStatusTimeline` (staggered checkmarks, animated blue progress rails, pulsing active dot).
  - **Live Status Timelines (`OrderVaultOrdersAndSyncPanel.kt`, `SettingsScreen.kt`)**: Wired `TactileVerticalStatusTimeline` into OrderVault's Orders & Sync pipeline and More/Settings' Encrypted Vault & Backup status card.
  - **Expanded Compose UI Instrumented Tests (`LedgeKitUiComponentsInstrumentedTest.kt`)**: Added instrumented UI tests covering the centered `+` nav action, `TactileFilterPillChip`, `TactileSelectableTiltCard`, `TactileSelectionDock`, and `TactileVerticalStatusTimeline`.

## [6.0.41] - 2026-12-16 (`versionCode = 228`)
- **Compose UI Instrumented Tests, JaCoCo Coverage in CI, ART Baseline Profile & Localization Foundation**:
  - **Compose UI Instrumented Tests (`LedgeKitUiComponentsInstrumentedTest.kt`)**: Added `createComposeRule()` instrumented test suite covering `LedgeKitFloatingNavBar` tab switching & `selected` semantics, `TactileExpandableAccordionCard` expand/collapse & `StateDescription`, merged TalkBack `contentDescription` on tactile motion primitives, and Light/Dark `LedgeKitTheme` luminance contrast.
  - **JaCoCo Coverage in CI (`app/build.gradle.kts`, `.github/workflows/build-apk.yml`)**: Enabled `jacoco` (`0.8.12`) with `jacocoTestDebugUnitTestReport`, printing instruction/branch/line coverage percentages to the GitHub Actions step summary and uploading the HTML/XML report artifact.
  - **ART Baseline Profile (`app/src/main/baseline-prof.txt`, `androidx.profileinstaller:1.4.1`)**: Added curated startup & primary Compose UI class rules for faster cold start and smoother scrolling on `arm64-v8a` release builds.
  - **Localization Foundation (`strings.xml`, `MainActivity.kt`)**: Added core navigation, common action, screen title, and OrderVault string resources to `res/values/strings.xml` and wired primary bottom navigation labels via `stringResource`.

## [6.0.40] - 2026-12-16 (`versionCode = 227`)
- **Global Light/Dark Text Contrast Fix, TalkBack Accessibility Pass & Room v12 Migration**:
  - **Light Mode Contrast Fix (277 fixes across 27 UI files)**: Replaced all legacy dark-only hardcoded text/icon colors (`0xFFE2E8F0`, `0xFFF1F5F9`, `0xFFCBD5E1`, `0xFFA5B4FC`, `0xFF6EE7B7`, `0xFFFCA5A5`, `0xFF94A3B8`, etc.) with theme-aware `LedgeKitDesign.colors` tokens (`textPrimary`, `textSecondary`, `textInfo`, `textSuccess`, `textWarning`, `textError`) across OrderVault Insights/Tabs/Fetch, Analytics, Calendar, Home, Mileage, Weight, Recurring Bills, Split Bills, Settings, and Add Transaction Sheet so every label, dish title, and badge is crisp in both Light and Dark modes.
  - **TalkBack Semantics (`TactileMotionComponents.kt`, `LedgeKitDesignComponents.kt`, `D3MotionComponents.kt`)**: Added merged accessibility `semantics` (`contentDescription`, `stateDescription`, `Role.Tab`, `Role.Button`, `selected`) across all tactile progress rings, dot matrices, breakdown bars, accordions, floating nav tabs, and buttons.
  - **Room v12 Schema Hardening (`AppDatabase.kt`, `Entities.kt`, `Migration11To12InstrumentedTest.kt`, `SchemaInferenceAndMoneyConsistencyTest.kt`)**: Added `MIGRATION_11_12` to backfill and canonicalize all `*_paise` columns across `wallets`, `transactions`, `budgets`, and `goals` and create composite index `index_transactions_walletId_type_dateMillis` for wallet-scoped P&L/Analytics range queries, with unit + `MigrationTestHelper` instrumented tests.

## [6.0.39] - 2026-12-16 (`versionCode = 226`)
- **Full-App Realistic Motion Rollout & OrderVault Fetch Overhaul**:
  - **OrderVault Fetch & Capture Screens (`OrderVaultScreen.kt`, `OrderVaultOrdersAndSyncPanel.kt`, `OrderVaultSwiggyCaptureDialog.kt`, `OrderVaultInsightsView.kt`)**:
    - Redesigned the Fetch screen with Light/Dark-aware floating platform selector pills showing live per-platform order counts, a spring-revealed **Live Capture Telemetry HUD** (`TactileCircularProgressRing` + pulsing live indicator + tactile Stop pill), a rounded floating browser control dock with spring-press icon pills and royal-blue `Fetch All` pill CTA, and Vesper soft-blue active pills on `Capture | Analyze` and `Rich Insights | Orders & Sync`.
    - Upgraded `OrderVaultOrdersAndSyncPanel` with a Sky-Blue Sync Hero Card (`TactileCircularProgressRing` synced ratio + 4-platform `TactileSegmentedDotRow`) and staggered **Spend by Platform** `TactileAnimatedBreakdownBar` rows.
    - Upgraded `OrderVaultSwiggyCaptureDialog` with a 3-step `TactileSegmentedDotRow` readiness card and pill badges.
  - **All Remaining Screens (`HomeScreen.kt`, `CalendarScreen.kt`, `BusinessAndNetWorthScreen.kt`, `SplitBillsScreen.kt`, `WeightTrackerScreen.kt`, `MileageCalculatorScreen.kt`)**:
    - Integrated live `TactileCircularProgressRing`, `TactileSegmentedDotRow`, soft-blue active switcher pills, `d3SpringPress`, and smooth `animateContentSize` across Home Monthly Pace, Activity Hero, Net Worth Equity, Split Bills Groups, Weight Tracker Goal Progress, and Mileage Calculator tabs.

## [6.0.38] - 2026-12-16 (`versionCode = 225`)
- **Realistic Tactile Velocity Animations & Vesper-Style Motion Polish**:
  - **New Motion Primitives (`TactileMotionComponents.kt`)**: Added `TactileCircularProgressRing` (spring-animated sweep + tabular `%` counter), `TactileSegmentedDotRow` (staggered spring pop-in status dots), `TactileAnimatedBreakdownBar` (staggered horizontal share bars), and `TactileExpandableAccordionCard` (spring-rotated chevron + smooth vertical expand/collapse).
  - **Bottom Navigation & Tab Transitions (`LedgeKitDesignComponents.kt`, `MainActivity.kt`)**: Upgraded `LedgeKitFloatingNavBar` to a soft sky-blue active pill (`#DCEBFF` / `#1E3A5F`) with royal-blue icon/label and spring icon scale, and added directional spring-driven horizontal slide + fade tab transitions.
  - **Budgets, Insights & Recurring Bills (`BudgetsGoalsScreen.kt`, `AnalyticsScreen.kt`, `RecurringBillsScreen.kt`)**: Integrated live circular progress rings on Budgets & Cashflow heroes, segmented on-track / auto-log dot matrices, staggered Top Categories breakdown bars, and smooth `animateContentSize` transitions across cards and category trees.

## [6.0.37] - 2026-12-15 (`versionCode = 224`)
- **Data-Layer `*_paise` Cutover & Unit Tests**:
  - Migrated `BackupAndCsvManager` (JSON export, CSV export, and CSV deduplication fingerprints), `CashewSqlExporter`, `CurrencyCatalog`, `OrderVaultReconciliation`, `FinanceViewModel.contributeToGoal`, and `FinanceOrderVaultCoordinator` onto exact integer `effective*Paise` fields instead of legacy `Double` columns.
  - Added `PaiseConsistencyTest` verifying CSV export/deduplication, currency subtotals, and OrderVault auto-match tolerance against `effective*Paise` values.

## [6.0.36] - 2026-12-15 (`versionCode = 223`)
- **Final Tactile Velocity Screen Pass (100% UI Coverage)**:
  - **OrderVault Insights (`OrderVaultInsightsView.kt`)**: Upgraded top spending KPIs to a Sky-Blue Velocity Hero card with frosted inner stat tiles and dark-ink segmented (`999.dp`) insight tab pills.
  - **Ask LedgeKit (`AskLedgeKitSheet.kt`)**: Upgraded sheet header to a Sky-Blue Velocity banner with a frosted sparkles badge and royal-blue Send button.
  - **Onboarding, Sign-In & Biometric Lock (`OnboardingScreen.kt`, `SignInScreen.kt`, `SecurityAndRecoveryScreens.kt`)**: Replaced onboarding step dots with a 5-segment `TactileChunkedProgressBar` + pastel pill step counter and royal-blue full-pill CTAs; added Sky-Blue Velocity hero cards to Sign-In and Fingerprint Lock screens.
  - **Recurring Bills (`RecurringBillsScreen.kt`)**: Upgraded bill rows to `20.dp` floating tactile cards with `3.5.dp` status-colored left accent bars matching the Home feed.

## [6.0.35] - 2026-12-15 (`versionCode = 222`)
- **Full-App Tactile Velocity Rollout**: Extended the Tactile Velocity design language across all remaining screens and shared chrome:
  - **Floating NavBar & Add Transaction Sheet**: Upgraded `LedgeKitFloatingNavBar` active pill and `AddTransactionSheet` `Expense | Income | Transfer` tabs to dark-ink segmented pills (`999.dp`), and updated the Add/Update Transaction CTA to a royal-blue tactile pill.
  - **Budgets, Net Worth, Analytics, Split Bills & Weight Tracker**: Added Sky-Blue Velocity hero cards with frosted inner stat tiles, floating status pill badges, and 6-segment `TactileChunkedProgressBar` meters across Budgets, Goals, Net Worth, Insights, Split Bills, and Weight & BMI Tracker.
  - **More Hub & Recurring Bills**: Added Lime-Green Tactile hero cards with deep forest-green pill CTAs and a 14-block `TactileChunkedSquareMeter` auto-log coverage meter on Recurring Bills, plus `18–20.dp` floating `MoreHubTile` cards with pastel count badges.
  - **Mileage & OrderVault Switchers**: Upgraded Mileage (`Quick Calculator | Fuel Log`) and OrderVault (`Capture | Analyze`, `Rich Insights | Orders & Sync`) switchers to dark-ink segmented pill bars.

## [6.0.34] - 2026-12-15
- **Tactile Velocity Visual Refresh**: Added `TactileMotionComponents.kt` (`TactileVelocityTokens`, `TactileChunkedProgressBar`, `TactileChunkedSquareMeter`, `TactileFloatingPillBadge`) and refined Light Mode surfaces (`#F6F7FA` cool off-white canvas, `#FFFFFF` cards, `#E5E9F0` hairline borders).
- **Home Sky-Blue Velocity Hero & Tactile Feed**: Upgraded Home's Monthly Budget card to a Sky-Blue gradient velocity hero with a spring-animated 6-segment chunked progress bar, floating status pill, and frosted inner safe-spend CTA card; upgraded quick module pills and `DayGroupedTransactionRow` to floating tactile cards with 3.5dp colored left accent bars and pastel category pills.
- **Activity Lime-Green Schedule Hero**: Upgraded `CalendarScreen` header to a Lime-Green gradient hero with a floating 7-day tactile week strip (forest-green active day tile + activity dots), 14-block chunked square intensity meter, and dark-ink segmented pill switcher.

## [6.0.33] - 2026-12-15
- **OrderVault Modularization**: Extracted the Orders & Sync panel from `OrderVaultScreen.kt` into `OrderVaultOrdersAndSyncPanel.kt` (`OrderVaultScreen.kt`: 1,575 → 981 lines) and extracted the Items Tree, Dish Price Inflation, and Wrapped tabs from `OrderVaultInsightsView.kt` into `OrderVaultInsightsTabs.kt` (`OrderVaultInsightsView.kt`: 1,241 → 665 lines), bringing every OrderVault UI file under 1,000 lines.

## [6.0.32] - 2026-12-15
- **Detekt Static Analysis Hardening**: Enabled `empty-blocks` and `exceptions.SwallowedException` rules (`maxIssues: 0`) in `config/detekt/detekt.yml`, and replaced empty date-fallback catch blocks in `BackupAndCsvManager.kt` with explicit `DateTimeParseException` handling.
- **Full `java.time` Migration**: Replaced all remaining `Calendar.getInstance()` calls across `app/src/main` (`SwiggyOrderParser`, `OrderVaultJsonParser`, `OrderVaultReconciliation`, `OrderVaultStore`, `RecurringBillsStore`, `RecurringSchedule`, `FinanceViewModel`, and UI screens/dialogs) with `java.time` (`Instant`, `ZonedDateTime`, `LocalDate`, `LocalTime`, `YearMonth`, `ZoneId`), bringing `java.util.Calendar` usage in production code to zero.

## [6.0.31] - 2026-12-15 (`versionCode = 218`)
- **Coordinator Mutex & Paise Deduplication:** Wrapped `FinanceOrderVaultCoordinator.repairAlreadySyncedData` and `removeAllSyncedTransactions` in `syncMutex.withLock` to prevent concurrent read/write races against OrderVault capture/import, and switched repair dedup rounding from `Double` `tx.amount` to `tx.effectiveAmountPaise`.
- **DI Hygiene & Main-Thread IO:** Removed all 7 direct `AppDatabase.getInstance(getApplication())` bypasses in `FinanceViewModel` in favor of `LedgeKitAppContainer`'s `db`; offloaded `OrderVaultScreen` `onDismissOrder` SharedPreferences write/read onto `Dispatchers.IO`.
- **Drive Auto-Backup Diagnostics:** Added `addOnFailureListener` and `addOnCanceledListener` logging to the silent scheduled Google Drive backup authorization call in `MainActivity`.

## [6.0.30] - 2026-12-15 (`versionCode = 217`)
- **Phase 2 Static Analysis (Detekt CI Gate):** Added Detekt `1.23.8` (`config/detekt/detekt.yml`) enforcing zero `!!` unsafe calls, coroutine hygiene (`GlobalCoroutineUsage`, `SleepInsteadOfDelay`, `SuspendFunWithFlowReturnType`), and potential-bug checks on every GitHub Actions build.
- **Phase 2 Unit Test Coverage (40 test suites):** Added `FinanceUiStateTest` (multi-wallet balances, transfers, multi-currency subtotals, category paths, upcoming & budget math), `DateParserJavaTimeTest` (`java.time` strict date parsing regression tests), and `SplitBillsShareFormatTest` (multi-currency WhatsApp share & HTML escaping).

## [6.0.29] - 2026-12-15 (`versionCode = 216`)
- **CI Build Fixes:** Resolved all Kotlin compile errors flagged on GitHub Actions (`AddTransactionStepSheets` `txType: String` & `LedgeKitDesign` token names, `MileageCalculatorDialogs` `VehicleMileageSummary` type, `MileageCalculatorScreen` `currencySymbol` reference, `OrderVaultGuides` `D3Colors.DarkBorderSubtle`, `OrderVaultDialogs` nullable `Long?` sync IDs, `FinanceViewModel` `dao.getTransactionsOnce()`, and `LedgeKitBackgroundWorker` `ReceiptAttachmentStore` import).
- **Phase 1 Architecture & Modularization:** Introduced `LedgeKitAppContainer` (constructor DI container), extracted `FinanceUiState.kt` and `FinanceOrderVaultCoordinator.kt` (shrinking `FinanceViewModel.kt` from 1,278 to ~730 lines), extracted `HomeTransactionRows.kt` (upgrading `DayGroupedTransactionRow` to theme-aware `D3Colors`), and extracted `CalendarDialogs.kt`.

## [6.0.28] - 2026-12-15 (`versionCode = 215`)
- **Phase 1 Modularization:** Extracted `AddTransactionStepSheets.kt` (receipt preview dialog + Cashew 3-step overlay & 4x4 calculator keypad, shrinking `AddTransactionSheet.kt` from 1,766 to 1,181 lines), `MileageCalculatorDialogs.kt` (fuel fill-up, vehicle add/edit, walkthrough, odometer scan, and missed-fill dialogs, shrinking `MileageCalculatorScreen.kt` from 1,693 to 1,189 lines), `SettingsDialogs.kt` (Edit Data/Quick Drawer sheets, display name, category merge, currency/FX, passphrase, and restore dialogs, shrinking `SettingsScreen.kt` from 1,333 to 1,051 lines), and `OrderVaultDialogs.kt` (sync controls and confirmation dialogs, shrinking `OrderVaultScreen.kt` from 1,754 to 1,567 lines).
- **Theme Polish:** Replaced hardcoded dark calculator keypad surface in `AddTransactionStepSheets.kt` with theme-aware `sheetCs.surfaceSecondary` so Light Mode keypad text maintains high contrast.

## [6.0.27] - 2026-12-15 (versionCode 214)
### Hardened & Completed
- **Zero `SimpleDateFormat` Remaining (`BackupAndCsvManager`, `SwiggyOrderParser`, `OrderVaultJsonParser`)**: Replaced every remaining `java.text.SimpleDateFormat` call across the entire repository with thread-safe `java.time.format.DateTimeFormatter` (`LocalDate`, `LocalDateTime`, `LocalTime`, `Instant`, `OffsetDateTime`), completing the Phase 1 thread-safety milestone in `ROADMAP.md`.
- **Coroutine Cancellation Safety & Drive IO Offloading (`FinanceViewModel`, `LedgeKitBackgroundWorker`)**: Added `runCatchingNonCancellation` in `FinanceViewModel` so `CancellationException` is never swallowed across backup, restore, Cashew SQL, and CSV operations, moved Drive backup/restore crypto & DB export/unwrap onto `Dispatchers.IO`, and preserved `CancellationException` propagation in `LedgeKitBackgroundWorker` receipt GC.
- **Final Dark-Only Surface Cleanup (`SecurityAndRecoveryScreens`, `AnalyticsScreen`, `WeightTrackerDialogs`)**: Migrated remaining `Color.White` lockscreen heading and `0xFF141824` / `0xFF1D2230` / `0xFF0E121B` surfaces to theme-aware `D3Colors` tokens.
- **Locale-Safe Numeric Formatting & Multi-Currency Split Exports (`RecurringBillsStore`, `SplitBillsStore`, `RecurringBillsScreen`, `SplitBillsScreen`, `SplitBillsDialogs`)**: Replaced all 23 locale-dependent `"%.0f".format(...)` calls with `String.format(Locale.US, "%.0f", ...)` and propagated `activeCurrencySymbol` into `SplitBillsStore.buildWhatsAppShareText` and `buildStandaloneHtmlReport`.

## [6.0.26] - 2026-12-15 (versionCode 213)
### Fixed
- **Multi-Currency Consistency Across Trackers & Analytics (`MileageCalculatorScreen`, `RecurringBillsScreen`, `SplitBillsScreen`, `SplitBillsDialogs`, `AnalyticsScreen`)**: Replaced remaining hardcoded `₹` labels, prefixes, quick-fill chips, KPIs, transaction-size buckets, and toasts with the active/bill wallet's `currencySymbol`.

## [6.0.25] - 2026-12-15 (versionCode 212)
### Fixed
- **Walkthrough & Shadow Prefs IO Offloading (`FeatureWalkthroughOverlay`, `MileageCalculatorScreen`, `RecurringBillsScreen`, `SplitBillsScreen`, `WeightTrackerScreen`)**: Added `WalkthroughPrefs.hasSeenSuspend` / `markSeenSuspend` on `Dispatchers.IO`, migrated all four walkthrough screens off synchronous initial-composition SharedPreferences reads, and moved `WeightTrackerStore.lastShadowBackupMillis` and `SpendAlertManager.getAutoBackupFrequency` reads in `WeightTrackerScreen` onto `Dispatchers.IO`.
- **Finite Numeric Validation & Fuel Note Currency (`MileageCalculatorScreen`, `WeightTrackerScreen`, `WeightTrackerDialogs`)**: Guarded weight, height, goal weight, odometer, fuel price, missed spend, and vehicle tank/reserve inputs with `.isFinite()` / `Money.isValidAmount` and realistic bounds (blocking `NaN`/`Infinity`), and replaced the hardcoded `₹` in auto-logged fuel notes with `activeCurrencySymbol`.

## [6.0.24] - 2026-12-15 (versionCode 211)
### Fixed
- **Main-Thread PNG & Prefs Offloading (`OrderVaultInsightsView`, `OrderVaultScreen`)**: Offloaded `saveWrappedCardPng` bitmap rendering and PNG file writes to `Dispatchers.IO` with double-tap protection (`isSavingWrappedPng`), and moved `order_vault_prefs` reads/writes off initial composition and the Main thread into `Dispatchers.IO`.
- **Finite Numeric Input Guards (`RecurringBillsScreen`, `SettingsDetailComponents`, `SplitBillsDialogs`, `SettingsScreen`)**: Guarded `toDoubleOrNull()` inputs across recurring bills, wallet/budget/goal creation, split-bill exact/percentage entries, and custom FX rates with `Money.isValidAmount(...)` / `isFinite()` so `Infinity`/`NaN` cannot corrupt balances or totals.
- **Theme-Aware Pills & Cards (`AddTransactionSheet`, `MileageCalculatorScreen`, `OrderVaultGuides`, `OrderVaultInsightsComponents`, `OrderVaultInsightsView`, `OrderVaultScreen`)**: Replaced remaining dark-only hexes in `CashewPillChip` and secondary cards/badges with `D3Colors` tokens.

## [6.0.23] - 2026-12-15 (versionCode 210)
### Added & Fixed
- **Encrypted Receipt Viewer (`AddTransactionSheet`)**: Added an in-app `"View Receipt"` chip when a transaction note contains `[receipt:...]`, decrypting `ReceiptAttachmentStore.readReceiptBytes` on `Dispatchers.IO` with bounded `BitmapFactory` downsampling and displaying a preview dialog.
- **Light Mode Contrast (`OrderVaultSwiggyCaptureDialog`, `OrderVaultInsightsView`, `OrderVaultInsightsComponents`, `OrderVaultScreen`, `AddTransactionSheet`, `MileageCalculatorScreen`, `WeightTrackerScreen`)**: Replaced remaining `Color.White` text/dot literals and dark-only `0xFF1A1E30` / `0xFF181D2B` / `Color.White.copy(alpha = ...)` surfaces on theme-aware containers with `D3Colors` and `sheetCs` tokens.
- **DST-Safe Recurring Schedule (`RecurringSchedule`)**: Replaced `86_400_000L` millisecond multiplication in `nextRecurringDateMillis` with `Calendar.add(Calendar.DAY_OF_YEAR, ...)` so weekly/custom recurring schedules preserve local wall-clock hour across DST transitions, verified with `RecurringScheduleTest`.

## [6.0.22] - 2026-12-15 (versionCode 209)
### Fixed
- **Light Mode Contrast (`CalendarScreen`, `OrderVaultInsightsComponents`, `OrderVaultGuides`)**: Replaced remaining `Color.White` text/input literals and dark-only hex surfaces/chevrons on theme-aware surfaces with `D3Colors.DarkTextPrimary`, `D3Colors.DarkTextSecondary`, `D3Colors.DarkBgCard`, `D3Colors.DarkBgElevated`, `D3Colors.DarkBgWindow`, `D3Colors.DarkBorder`, and `D3Colors.DarkBorderStrong`.
- **Orphan Receipt GC Grace Window (`ReceiptAttachmentStore`)**: Added a 15-minute `lastModified` grace window (`DEFAULT_ORPHAN_GRACE_MILLIS`) to `pruneOrphanReceipts` (delegating to `pruneOrphanReceiptsInDir`) so background workers or bulk deletes cannot prune freshly attached unsaved receipts or recently swipe-deleted receipts awaiting Undo, with unit tests in `ReceiptAttachmentStoreTest`.
- **Main-Thread Offloading (`OrderVaultScreen`)**: Moved `OrderVaultStore.loadDismissedOrderIds` into `LaunchedEffect` + `withContext(Dispatchers.IO)` and offloaded `exportCsv` / `exportJson` serialization to `Dispatchers.IO` via `vaultScope.launch`.
- **Google Drive Auth Cancel Safety (`MainActivity`)**: Added `.addOnCanceledListener { authLoading = false }` to `GoogleDriveAuthManager.getAuthorizationClient(context).authorize(req)` so canceled Play Services tasks never leave `authLoading` stuck.
- **Timezone-Safe Day Grouping (`OrderVaultInsightsView`)**: Replaced `dateMillis / 86_400_000L` UTC day bucketing in `DishInflationStat` calculation with `LedgerQueries.localDateOf(it.third.dateMillis).toEpochDay()`.

## [6.0.21] - 2026-12-15 (versionCode 208)
### Improved
- **Zero Dark-Only Card/Border Hexes Across Secondary Screens**: Replaced all remaining hardcoded dark surface and border hexes (`0xFF10131C`, `0xFF181D2B`, `0xFF1E2436`, `0xFF1E2433`, `0xFF1D2333`, `0xFF1B2030`, `0xFF1F2638`, `0xFF121A24`, `0xFF151B2B`, `0xFF262D40`, `0xFF2B344D`, `0xFF1F2433`) across `MileageCalculatorScreen`, `OrderVaultScreen`, `OrderVaultInsightsView`, `RecurringBillsScreen`, `WeightTrackerScreen`, and `CalendarScreen` with theme-aware `D3Colors` tokens.
- **Screen Modularization (`MileageCalculatorDialogs.kt`, `WeightTrackerDialogs.kt`)**: Extracted `OdometerScanResultDialog` / `MileageKpiCard` from `MileageCalculatorScreen.kt` and `PersonProfileDialog` / `WeightStatChip` from `WeightTrackerScreen.kt` into dedicated files.

## [6.0.20] - 2026-12-15 (versionCode 207)
### Improved
- **Theme-Aware TopAppBars & Home Cards**: Replaced remaining hardcoded dark `TopAppBar` container colors (`0xFF10131C`) in `MileageCalculatorScreen`, `RecurringBillsScreen`, `SplitBillsScreen`, and `WeightTrackerScreen` with `D3Colors.DarkBgWindow`, and updated `HomeScreen`'s empty-state card and `TxRow` cards from `0xFF161922` to `D3Colors.DarkBgCard` + `D3Colors.DarkTextPrimary`.
- **Screen Modularization (`SplitBillsDialogs.kt`)**: Extracted the 6 Split Bills dialogs (`CreateSplitGroupDialog`, `AddPersonToGroupDialog`, `AddSplitExpenseDialog`, `SettleTransferDialog`, `ShareSplitDialog`, `ImportSplitLinkDialog`) and `SplitMode` from `SplitBillsScreen.kt` (1,515 → ~660 lines) into `SplitBillsDialogs.kt`, while converting remaining dark chip/card hexes to theme-aware `D3Colors` tokens.

## [6.0.19] - 2026-12-15 (versionCode 206)
### Security & Cleanup
- **Encrypted Receipt Attachments & Orphan GC**: Encrypted saved receipt photos at rest via `LedgeKitKeystoreManager.encryptReceiptBytes` (AES-256-GCM with `LKRCPT1` header and backward-compatible `decryptReceiptBytesIfEncrypted` reader), added `ReceiptAttachmentStore.pruneOrphanReceipts` on `FinanceViewModel.bulkDeleteTransactions` and periodic `LedgeKitBackgroundWorker` runs, and added unit tests in `ReceiptAttachmentStoreTest`.
- **Light Mode Polish (`FeatureWalkthroughOverlay`)**: Migrated remaining hardcoded dark hex card surfaces and `Color.White` headings in `FeatureWalkthroughOverlay` to theme-aware `D3Colors` tokens.

## [6.0.18] - 2026-12-15 (versionCode 205)
### Fixed
- **Full Light Mode Theming Across Secondary Screens**: Converted `D3Colors.DarkBg*`, `DarkBorder*`, and `DarkText*` tokens in `D3MotionTokens.kt` to `@Composable` getters backed by `LedgeKitDesign.colors` (preserving exact dark grayscale surfaces in Dark Mode while adapting seamlessly to Light Mode), hoisted `WeightTrackerScreen`'s Canvas dot color, and migrated surface/dialog `Color.White` text and `AddTransactionSheet` surfaces across `AnalyticsScreen`, `CalendarScreen`, `RecurringBillsScreen`, `WeightTrackerScreen`, `OrderVaultScreen`, `OrderVaultInsightsView`, `SplitBillsScreen`, `MileageCalculatorScreen`, and `AddTransactionSheet`.
- **Zepto Paise-vs-Rupee Parsing (`OrderVaultJsonParser`)**: Explicitly honored `currencyUnit == "PAISE"` for any positive integer (including sub-rupee amounts like `50` -> `₹0.50`), honored explicit `INR`/`RUPEE` units, and stopped scaling non-`grandTotalAmount` rupee fallback fields down by 100x, with new unit test coverage in `OrderVaultStoreTest`.

## [6.0.17] - 2026-12-15 (versionCode 204)
### Fixed
- **Main-Thread Crypto & File I/O Offloading**: Offloaded `BusinessKhataAndInventoryStore.load`/`save` (Keystore AES-256-GCM + fsync) to `Dispatchers.IO` in `BusinessAndNetWorthScreen`, offloaded This Month / Last Month PDF generation in `SettingsScreen` to `Dispatchers.IO` with double-tap protection, and offloaded standalone HTML report generation in `SplitBillsScreen` to `Dispatchers.IO`.
- **WorkManager Drive Token Hang**: Added `.addOnCanceledListener` to `LedgeKitBackgroundWorker.fetchSilentDriveToken` so canceled Play Services tasks resume cleanly instead of hanging until WorkManager timeout.
- **Khata & Inventory Input Validation & Controls**: Guarded Khata/Inventory numeric inputs with `Money.isValidAmount(...)` + `Money.toPaise(...)` (blocking `Infinity`/`NaN`), added expandable "View all" toggles past 8/10 items, and added delete actions for Khata and Inventory rows.
- **OrderVault WebView Lifecycle & Popup Hardening**: Tracked and canceled all `postDelayed` WebView Runnables in `OrderVaultWebView.onRelease` with a release flag guard, and disabled file/universal URL access and geolocation auto-grant on `popupWebView`.
- **Budgets & Goals Multi-Currency & Controls**: Scoped `BudgetsGoalsScreen` to `primaryCurrencyWalletIds` when viewing All Wallets on multi-currency ledgers (matching `HomeScreen`), added category-scope selection + numeric keyboards + dynamic currency labels to the New Budget/Goal dialogs, and increased the budget delete touch target to `44.dp`.
- **Atomic Bulk Category Update & Mileage Currency**: Consolidated `FinanceViewModel.bulkUpdateCategory` onto the atomic chunked SQL path `bulkUpdateTransactionCategory`, and passed the active wallet/primary currency symbol into all `formatINR(...)` calls in `MileageCalculatorScreen`.

## [6.0.16] - 2026-12-14 (versionCode 203)
### Fixed
- **Light Mode Contrast & Cold-Start Theme**: Replaced hardcoded dark surfaces and `Color.White` text on `HomeScreen` (wallet cards, Lent/Borrowed cards, Balance Trend card, Multi-Currency strip, and Radial Category Dial) with `LedgeKitDesign.colors` tokens, and read saved `dark_theme` + `accent_hex` in `MainActivity` so Light Mode users no longer see a dark splash flash.
- **Receipt Picker I/O & Spinner Safety**: Offloaded `ReceiptAttachmentStore.saveReceiptCopy` to `Dispatchers.IO` in `AddTransactionSheet`, skipped duplicate file copies when a note already contains `[receipt:`, used the active wallet currency symbol in the scan toast, and invoked `onResult(Result.failure(...))` inside `ReceiptAttachmentStore.addOnCanceledListener` so `isScanningReceipt` never sticks.
- **Settings Data Manager**: Removed the `.take(15)` cap on Auto-Title category chips, keyed wallet rename state on `(w.id, w.name)`, and replaced hardcoded `₹` / default INR formatting with the active/wallet currency symbol.
- **DST, Midnight & Integer-Paise Consistency**: Switched `CalendarScreen.formatDayGroupHeader` and `OrderVaultStore` day-distance/matching to `ChronoUnit.DAYS` / `LocalDate.toEpochDay()`, keyed `CalendarScreen` midnight-sensitive `remember` blocks on `todayKey`, converted remaining `OrderVaultStore` and `OrderVaultReconciliation` `Double` amount checks to exact integer paise, and removed the Room write mutation from `OrderVaultStore.loadOrdersSuspend`.
- **AskLedgeKit, Rollover, Shadow Backup & Insights**: Guarded wallet-balance intent routing so loan/merchant/spending queries are not hijacked, added `BusinessFinanceEngine.computePeriodPnL` so AskLedgeKit honors explicit time periods on Business P&L queries, avoided premature integer-division truncation in spending forecasts, derived `BudgetRolloverEngine`'s default `currentMonth` from `nowMillis + zoneId`, logged `AtomicShadowBackup` failures via `AppLogger` + `CrashReporter`, and returned `null` for `InsightsEngine.momPct` when the prior month has zero spend.

## [6.0.15] — 2026-12-15 (versionCode 202)
### Typed Route Navigation, Lifecycle-Aware StateFlow & Settings Modularization
- **Typed `LedgeKitRoute` Navigation (`MainActivity`, `LedgeKitRoute`, `LedgeKitRouteTest`)**: Replaced 6 separate overlay boolean flags with a single typed `LedgeKitRoute` state, added `BackHandler` support so system back dismisses overlays cleanly, and added tab/overlay route tests.
- **Lifecycle-Aware Room Collection (`FinanceViewModel`)**: Switched `uiState` to `distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ...)` so Room observers pause cleanly when backgrounded and skip redundant emissions.
- **Modular Settings Decomposition (`SettingsScreen`, `SettingsDetailComponents`)**: Extracted `MoreHubTile`, `EditDataGridTile`, `EditDataDetailContent`, and `DeveloperTerminalDialog` (~470 LOC) into `SettingsDetailComponents.kt`.

## [6.0.14] — 2026-12-15 (versionCode 201)
### Home Header & Monthly Budget Pace Ruler Redesign
- **Editorial Home Header (`HomeScreen`)**: Reordered hierarchy so date + solid-ink greeting lead the screen with a dedicated 44dp history button, and unified the 6 quick-access module pills below into a quiet monochrome surface strip with restrained semantic icon tints.
- **Responsive Monthly Budget Pace Ruler (`HomeScreen`)**: Replaced the hardcoded-width progress pill with a responsive `Canvas` pace ruler featuring daily/weekly calendar ticks, a pixel-accurate vertical Today hairline marker with pointer notch, real-time pace status (`On pace` / `Spending fast` / `Over budget`), and a crisp daily-allowance footer.

## [6.0.13] — 2026-12-15 (versionCode 200)
### Exact Integer-Paise Summation Across OrderVault & Recurring Bills
- Eliminated all 18 remaining floating-point `Double` money `.sumOf` accumulations across `OrderVaultReconciliation`, `RecurringBillsStore`, `OrderVaultInsightsAnalytics`, `OrderVaultInsightsComponents`, `OrderVaultInsightsView`, and `OrderVaultScreen`, routing them through exact integer-paise `Money.toPaise` / `Money.fromPaise` arithmetic.

## [6.0.12] — 2026-12-15 (versionCode 199)
### Async Cold-Start DB Init, Auth-Bound Biometric Key & Encryption Status UI
- **Offloaded Cold-Start DB Init (`MainActivity`)**: Moved `AppDatabase.getInstance(applicationContext)` off the main thread into `LaunchedEffect(Unit)` on `Dispatchers.IO` with a lightweight loading screen so SQLCipher native loading, Keystore IPC, and migrations never block the UI thread.
- **Auth-Bound Biometric Key & Crypto Verification (`LedgeKitKeystoreManager`, `MainActivity`)**: Switched `createBiometricCryptoCipher()` to a dedicated `setUserAuthenticationRequired(true)` Keystore key (`ledgekit_biometric_auth_key_v1`, `AUTH_BIOMETRIC_STRONG` on API 30+, `setInvalidatedByBiometricEnrollment(true)` with automatic regeneration on `KeyPermanentlyInvalidatedException`), and verified `result.cryptoObject?.cipher?.doFinal(...)` on biometric unlock.
- **Database Encryption Visibility (`SettingsScreen`)**: Surfaced `AppDatabase.isEncryptionActive` directly in the Security card, showing an active SQLCipher AES-256 indicator or an explicit warning if the database fell back to unencrypted mode.

## [6.0.11] — 2026-12-15 (versionCode 198)
### Encrypted Shadow Vault, UPI Validation & Store Hardening
- **Encrypted Atomic Shadow Backups (`AtomicShadowBackup`, `BackupAndCsvManager`)**: Encrypted shadow vault files at rest with `LedgeKitKeystoreManager.encryptBackupEnvelope` (with transparent legacy plaintext read fallback), added `fos.fd.sync()` before atomic rename, and added `writeShadow = false` during pre-restore rollback snapshots.
- **UPI Parameter Injection & HTML Escaping (`SplitBillsStore`, `SplitBillsStoreTest`)**: Enforced strict UPI ID regex (`^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$`) + URL encoding in `buildUpiPayUrl`, and escaped single quotes (`&#39;`) in `buildStandaloneHtmlReport`.
- **Spend Alert Notifications (`SpendAlertManager`)**: Returned the real `runCatching` delivery result instead of unconditional `true`, and attached an immutable `PendingIntent` launching `MainActivity`.
- **Recurring Bills, Crash Diagnostics & FX Precision (`RecurringBillsStore`, `CrashReporter`, `FxRateStore`)**: Switched `todayEnd` to DST-safe `LedgerQueries.endOfDayMillis`, preserved month-end anchor days across multi-cycle advances, separated `last_nonfatal.txt` from fatal `last_crash.txt`, and stored custom FX rates as exact `Double` strings with legacy `Float` fallback.

## [6.0.10] — 2026-12-15 (versionCode 197)
### Backup Integrity, Bounded Imports & Resource Safety
- **Local Encrypted Restore (`FinanceViewModel`)**: `restoreDriveJson` now unwraps passphrase-encrypted payloads via `GoogleDriveAuthManager.unwrapDownloadedPayload` before restoring.
- **Bounded File Imports (`MainActivity`)**: Replaced unbounded `readText()` in Local JSON and CSV import launchers with a 25 MB streaming cap (`readUriTextBounded`) to prevent OOM errors.
- **Atomic Chunked Bulk Ops (`FinanceViewModel`)**: Wrapped `bulkDeleteTransactions`, `bulkUpdateTransactionCategory`, and `bulkUpdateTransactionWallet` in `db.withTransaction` on `Dispatchers.IO` with `chunked(400)` to stay under SQLite's 999 bind-parameter limit.
- **Backup Checksum (`BackupAndCsvManager`, `BackupChecksumTest`)**: Added `businessKhataInventory` to `optionalSecondaryKeys` in `computeBackupChecksum()` with tamper-detection test coverage.
- **Startup Hydration & Resource Cleanup (`FinanceViewModel`, `MainActivity`, `ReceiptAttachmentStore`, `MonthlyReportPdfGenerator`)**: Added `authHydrated` to prevent double-firing auto-backup checks on launch; added UUID suffix, 15 MB copy cap, and ML Kit `addOnCanceledListener` to receipt storage; wrapped `PdfDocument` in `try/finally { doc.close() }`.

## [6.0.9] — 2026-12-15 (versionCode 196)
### Security, Encrypted Khata Backups & Main-Thread Offloading
- **Business Khata & Inventory (`BusinessKhataAndInventoryStore`, `BackupAndCsvManager`)**: Migrated storage to AES-GCM encrypted atomic temp-file writes and included Khata/Inventory in full JSON backup export/restore.
- **Main-Thread & Lifecycle Hygiene (`MainActivity`, `FinanceViewModel`, all UI screens)**: Offloaded Keystore auth hydration and debounced widget/alert evaluation to `Dispatchers.IO`, made `FinanceUiState` lookups `by lazy`, switched `collectAsState()` to `collectAsStateWithLifecycle()`, and used monotonic `SystemClock.elapsedRealtime()` for the biometric grace timer.
- **WebView, Worker & Packaging (`OrderVaultWebView`, `LedgeKitBackgroundWorker`, `GoogleDriveAuthManager`, `docs/split.html`)**: Added origin guards and 200-char payload caps to JS callbacks, rethrew `CancellationException` in background work, cleared backup passphrases on session sign-out, hardened `docs/split.html`, and removed duplicate root `github/` and `gitignore` files.

## [6.0.8] — 2026-12-15 (versionCode 195)
### Analytics Boundary Freshness
- **AnalyticsScreen**: Keyed `activeRange`, P&L, and insights calculations on `todayKey` so "This Month" updates cleanly across midnight and month boundaries.

## [6.0.7] — 2026-12-15 (versionCode 194)
### Budget Deduplication & Reactive Rollover
- **HomeScreen & LedgerQueries**: Added `LedgerQueries.dedupeOverlappingBudgets` so overlapping parent/child or global/wallet budgets don't inflate the combined Home budget limit; switched to reactive `FeatureFlagsStore.budgetRolloverFlow`, inclusive `daysRemaining`, `"Monthly rollover"` clarity label, and added unit tests.

## [6.0.6] — 2026-12-15 (versionCode 193)
### Widgets, Splits & Recurring Bills
- **MainActivity, SplitBillsStore, CalendarScreen & RecurringBillsStore**: Refreshed widgets/alerts on transaction edits, trimmed SplitBills member keys, keyed Calendar on `todayStartMillis`, and made `daysUntilDue` DST-safe.

## [6.0.5] — 2026-12-15 (versionCode 192)
### Multi-Currency & Rollover Alignment
- **HomeScreen, SpendAlertManager, AnalyticsScreen & Budgets/NetWorth**: Aligned multi-currency Home budgets, rollover/currency-aware spend alerts, keyed Analytics SQL state, and midnight `todayKey` refresh across Budgets and Net Worth.

## [6.0.4] — 2026-12-15 (versionCode 191)
### Cross-Screen Calculation Unification
- Unified Budgets rollover (recursive child categories, 30-day calendar-month scope, future-date cut-off), Calendar filters, Analytics "This Month", Net Worth (primary-currency scoping and credit-wallet sign handling), Monthly PDF category grouping, and Ask LedgeKit answers under `LedgerQueries`.

## [6.0.3] — 2026-12-15 (versionCode 190)
### Calculation Hardening & UX Clarity
- **HomeScreen**: Added a subtle `"includes loans"` hint on wallet cards that have counted lent/borrowed transactions, and switched the combined Monthly Budget progress bar to `LedgerQueries.combinedBudgetsSpentPaise` so overlapping parent/child budgets never double-count the same transaction.
- **FinanceRepository, FinanceViewModel & AnalyticsScreen**: `loadSqlPeriodTotals` now returns exact integer `Pair<Long, Long>` paise all the way to the UI formatting layer instead of converting early to `Double`; `AnalyticsScreen` now derives its currency symbol from the locally selected `insightsWalletId`.
- **CalendarScreen**: Replaced fixed `7 * 86_400_000L` week math with timezone/DST-safe `LedgerQueries.week(LocalDate)` and `LocalDate.plusWeeks(1)`.
- **Tests**: Updated SQL parity tests to assert exact `Long` paise equality and added `combinedBudgetsSpentDeduplicatesOverlappingParentAndChildBudgets`.

## [6.0.2] — 2026-12-15 (versionCode 189)
### Financial Calculation Audit Follow-Up
- **AnalyticsScreen**: `pnlSummary` now honors the `excludeFixed` toggle via `LedgerQueries.expenseByCategoryPaise(..., excludeFixed = true)` so P&L Expense/Net/Margin always match the category tree and `InsightsEngine` when fixed expenses are excluded.
- **HomeScreen**: Lent/Borrowed totals and counts now explicitly scope through `LedgerQueries.scopeTransactions(..., includeIncomingTransfers = false)` so multi-currency wallets never mix under one currency symbol.
- **FinanceRepository & Tests**: Extracted `FinanceRepository.computeSqlPeriodTotals` and added unit tests verifying exact SQL vs. in-memory `LedgerQueries` parity across all wallet scopes (`null`, INR, USD) and ranges (30-day, All Time, unclamped `Long.MAX_VALUE`), plus tests for `excludeFixed` P&L sync and multi-currency Home debt scoping.

## [6.0.1] — 2026-12-14 (versionCode 188)
### Unified Financial Calculation Layer (`LedgerQueries`)
- Introduced `data/LedgerQueries.kt` as the single pure-Kotlin calculation source of truth: exact integer-paise arithmetic (`effectiveAmountPaise`), canonical `isCounted = isPaid && dateMillis <= endOfDayMillis(now)`, half-open `[startInclusive, endExclusive)` periods, primary-currency default scoping, and consistent Lent/Borrowed handling.
- Refactored `FinanceViewModel`, `SpendAlertManager`, `LedgeKitBackgroundWorker`, `MainActivity`, `HomeScreen`, `CalendarScreen`, `AnalyticsScreen`, `InsightsEngine`, `FinanceRepository`, `MonthlyReportPdfGenerator`, and `AskLedgeKitEngine` to delegate all totals, day nets, category breakdowns, budgets, and widget snapshots to `LedgerQueries`.
- Updated Analytics rolling range chips to explicit `"Last 7 days"`, `"Last 30 days"`, `"Last 90 days"`, `"Last 365 days"` labels, clamped SQL period upper bounds to end-of-today exclusive, and removed 3 dead Double aggregate queries (`sumAmountByTypeInRange`, `sumAmountByTypeForWalletInRange`, `expenseTotalsByCategoryInRange`) + `CategoryTotalRow` from `AppDao.kt`.
- Added `LedgerQueriesTest.kt` and `CrossScreenCalculationConsistencyTest.kt` (including a static audit test blocking legacy Double `sumOf { it.amount }` in calculation files).

## [6.0.0] (versionCode 187) - 2026-12-15
### Changed — Complete Architectural UI Redesign (Two-Layer Token System, Floating Navigation, Unified Component Kit)
- **Two-Layer Design System (`DesignSystemTokens.kt`, `Theme.kt`):** Implemented Layer 1 `CoreColors` (strict dark palette `#000000`, `#181818`, `#1F1F1F`, `#272727`, `#313131`) and Layer 2 `ColorSystem` semantic Light/Dark modes via `CompositionLocalProvider`, plus exact Tailwind type scale (`12..60sp`, zero italics, weights capped at `SemiBold`), exact 13-step spacing scale (`0..96dp`), exact Tailwind radius scale with nested formula (`inner = snap(outer - gap)`), and weighted `cubic-bezier(0.22, 1, 0.36, 1)` motion tokens (`500ms` layout / `300ms` state).
- **Unified Interactive Component Kit (`LedgeKitDesignComponents.kt`):** Built 5-type `LedgeKitButton` (`Primary`, `Secondary`, `Tertiary`, `Error`, `Warning` with `scale(0.98)` pressed state and `44dp` touch targets), flat `LedgeKitCard` (full-around `1dp` borders, zero background gradients), `LedgeKitNestedTile`, `LedgeKitHeroTitle` (left-to-right text gradient `#FFFFFF -> #9B9B9B` dark / `#000000 -> #666666` light), `LedgeKitProgressBar`, `LedgeKitAnimatedAmount` (monospace tabular `tnum`), `LedgeKitEmptyState`, `LedgeKitScrollReveal`, and `LedgeKitFloatingNavBar`.
- **Structural Screen Redesigns:** Replaced the flush bottom `NavigationBar` with the floating translucent pill `LedgeKitFloatingNavBar` in `MainActivity.kt`; redesigned `SignInScreen`, `HomeScreen` (gradient hero text, flat Monthly Budget card with `1dp` divider, monospace tabular amounts), `BudgetsGoalsScreen` (removed eyebrow tags, composed empty state, unified buttons), and `BusinessAndNetWorthScreen` (symmetric 2-column nested asset/liability Bento tiles); eliminated all card background gradients across `HomeScreen`, `AnalyticsScreen`, `OrderVaultInsightsView`, and `OnboardingScreen`.
- **Unit Tests:** Added `DesignSystemTokensTest.kt` verifying spacing, nested radii, allowed dark surfaces, light/dark hero gradients, typography rules, and motion durations.

## [5.2.0] (versionCode 186) - 2026-12-14
### Changed — App-Wide D3 Motion Pro Design System Rollout
- **Zero Blue-Tint Neutral Obsidian Sweep (All 20+ UI Screens):** Migrated every remaining screen (`AnalyticsScreen`, `CalendarScreen`, `SettingsScreen`, `OrderVault*`, `RecurringBillsScreen`, `SplitBillsScreen`, `MileageCalculatorScreen`, `WeightTrackerScreen`, `OnboardingScreen`, `SecurityAndRecoveryScreens`, `FeatureWalkthroughOverlay`, `AskLedgeKitSheet`, `BusinessAndNetWorthScreen`, `HomeScreen`) off legacy blue-slate dark colors onto `D3Colors` neutral obsidian surfaces (`#09090B` -> `#141417` -> `#1C1C20`), `#27272A` hairline borders, and Royal Signal Blue (`#2563EB` / `#3B82F6`) accents.
- **Concentric Sheets & Spring Progress Bars:** Upgraded all `ModalBottomSheet`s (`SettingsScreen`, `OrderVaultActionRequiredSheet`) to `D3Radii.Sheet` (`24dp`) concentric corners, replaced remaining `LinearProgressIndicator` bars (`FeatureWalkthroughOverlay`, `OrderVaultScreen`) with `D3SpringProgressBar`, added Royal Signal Blue (`#2563EB`) to the Settings accent color picker, and fixed deprecated `LocalLifecycleOwner` in `OrderVaultSwiggyCaptureDialog`.

## [5.1.0] (versionCode 185) - 2026-12-14
### Added — D3 Motion Pro Design System & Spring Physics UI
- **Neutral Obsidian & Airy Light Surfaces (`D3MotionTokens.kt`, `Theme.kt`):** Eliminated blue-tinted dark cards in favor of neutral obsidian (`#09090B` -> `#141417` -> `#1C1C20`) and airy warm light surfaces (`#F7F7F5` -> `#FFFFFF`), paired with Royal Signal Blue (`#2563EB` / `#3B82F6`) default hero accent and `D3Typography` with tight negative display tracking.
- **Concentric Radii & Hairline Borders (`D3Radii`, `D3SurfaceCard`):** Enforced nested concentric radii (`max(4dp, outer - padding)`) and crisp `1dp` hairline borders (`rgba(255,255,255,0.08)` / `rgba(0,0,0,0.06)`) with zero shadow clutter.
- **Spring Physics Motion Kit (`D3SpringPreset`, `D3Springs`, `D3MotionComponents.kt`):** Implemented all 7 D3 Motion Pro spring presets (`FOLLOW`, `SETTLE`, `SOFT`, `LEAD`, `TRAIL`, `POP`, `FADE`), `Modifier.d3SpringPress` / `Modifier.d3SpringScale` tactile feedback, `D3AnimatedMoneyText` (rolling tabular-numeral `tnum` monetary counters), `D3SpringProgressBar`, and `D3SectionTag`.
- **Core Screen Upgrades:** Wired `AnimatedContent` spring crossfade tab transitions and spring-scaled FABs in `MainActivity.kt` (also migrating off deprecated `LocalLifecycleOwner`), plus D3 Motion Pro cards, spring progress bars, and tabular animated money figures in `HomeScreen.kt`, `BudgetsGoalsScreen.kt`, `BusinessAndNetWorthScreen.kt`, and `AskLedgeKitSheet.kt`.
- **Unit Tests:** Added `D3MotionTokensTest.kt` covering concentric radius clamping and analytical spring damping-ratio conversions.

## [5.0.1] - 2026-12-14 (versionCode 184)
### Fixed
- Fixed JVM sealed-class companion initialization order in `LedgeKitRoute.ALL_ROUTES` (`by lazy`) so `LedgeKitRouteTest` passes deterministically (119/119 unit tests).
- Eliminated the remaining deprecated `Icons.Filled.ReceiptLong` warning in `AddTransactionSheet.kt`.

## [5.0.0] - 2026-12-14 (versionCode 183)
### Added
- **Receipt Photo Attachments & Bill OCR (`ReceiptParser.kt`, `ReceiptAttachmentStore.kt`, `AddTransactionSheet.kt`):** Added 1-tap **Scan Bill / Receipt** inside Add Transaction using ML Kit Text Recognition to extract grand total (exact paise) and merchant name, save a private receipt copy under `filesDir/receipts/`, and attach it to the transaction note.
- **Portable `#Tags` & Bulk Edit (`TransactionTagEngine.kt`, `AppDao.kt`, `FinanceViewModel.kt`):** Added `#tag` extraction/filtering/quick-chips in `AddTransactionSheet` and SQL-backed bulk category & bulk wallet update methods in `AppDao`/`FinanceViewModel`.
- **Small-Business Khata & Inventory Tracker (`BusinessKhataAndInventoryStore.kt`, `BusinessAndNetWorthScreen.kt`):** Added Customer/Supplier Khata receivables & payables ledger and Inventory Stock Tracker with low-stock warnings inside the Net Worth & Business hub.
- **Typed Navigation Contract (`LedgeKitRoute.kt`):** Centralized sealed screen routes and deep-link URI resolution.
- **Comprehensive Unit Tests:** Added `ReceiptParserTest`, `TransactionTagEngineTest`, `BusinessKhataAndInventoryTest`, `PaiseMigrationAuditTest`, `LedgeKitRouteTest`, and expanded `DateTimeFormattersTest`.

### Changed
- Migrated `SwiggyOrderParser`'s date-key formatting onto thread-safe `DateTimeFormatters.formatCompactTimestamp`.

## [4.11.0] - 2026-12-14 (versionCode 182)
### Added
- **Multi-Currency FX Table & Display Currency (`FxRateStore.kt`):** Added an offline 13-currency FX catalog (INR, USD, EUR, GBP, AED, SGD, AUD, CAD, JPY, MYR, THB, SAR, CHF) with user-editable INR-pivoted rates, exact integer minor-unit conversion (`convertPaise`), and selectable display currency.
- **Multi-Currency Net Worth Rollup (`NetWorthEngine.kt` & `BusinessAndNetWorthScreen.kt`):** Net Worth now converts foreign-currency wallets and loans into the user's selected display currency while keeping backward compatibility for existing callers.
- **Settings UI (`SettingsScreen.kt`):** Added a **Display Currency & FX Rates** card with a currency picker dialog and editable FX rate table (with 1-tap Reset to Defaults), plus unit tests in `FxRateEngineTest.kt`.

## [4.10.1] - 2026-12-14 (versionCode 181)
### Fixed
- Added missing `Icons.Default.CloudOff` and `TextAlign` imports in `OrderVaultScreen.kt`.

## [4.10.0] - 2026-12-14 (versionCode 180)
### Added
- **Monthly Budget Rollover (`BudgetRolloverEngine.kt` + `BudgetsGoalsScreen.kt`):** Pure integer-paise rollover calculator carrying unused previous-month budget surplus (including subcategories) into the current month's effective limit, toggled via a quick **Rollover** chip on the Budgets screen or in Settings, with unit tests in `BudgetRolloverEngineTest.kt`.
- **Feature Modules & OrderVault Kill Switch (`FeatureFlagsStore.kt`):** Added a **Feature Modules & Kill Switches** card in `SettingsScreen.kt` with toggles for **OrderVault Live WebView Capture** (clean offline archive/import fallback in `OrderVaultScreen.kt`), **Mileage Calculator Module** (gates Home pill + More card), **Weight Tracker Module** (gates More card), **Monthly Budget Rollover**, plus a 1-tap **Clear OrderVault WebView Cookies & Cache** action.

## [4.9.1] - 2026-12-14 (versionCode 179)
### Fixed
- Removed duplicate `countTransactionsForWallet` overload in `AppDao.kt` (upgrading the existing query to check `walletId = :walletId OR toWalletId = :walletId`).
- Fixed `MonthlyReportPdfGenerator.kt` to reference `MonthlyBusinessPnL` (matching `BusinessFinanceEngine.computeMonthlyPnL`).

## [4.9.0] - 2026-12-14 (versionCode 178)
### Added
- **On-Device Monthly Financial Report PDF Export:** Added `MonthlyReportPdfGenerator.kt` (using Android's built-in `PdfDocument` API 26+, zero external dependencies) generating a clean A4 statement with KPI summary cards (Income, Expense, Net Savings & Rate %), proportional Category Breakdown bars, Business P&L snapshot (when business wallets have activity), and Top Expenses table. Wired **This Month PDF** and **Last Month PDF** share buttons in `SettingsScreen.kt` via `FileProvider` (`file_paths.xml`) + unit tests in `MonthlyReportPdfGeneratorTest.kt`.

### Changed
- **Targeted SQL DAO Queries in ViewModel:** Added 5 indexed/bounded SQL queries in `AppDao.kt` (`getTransactionByIdOnce`, `getOrderVaultLinkedTransactionsOnce`, `getBillRefNotesOnce`, `countTransactionsForWallet`, `countTransactionsForCategory`) and replaced 6 full-table `dao.getTransactionsOnce()` loads in `FinanceViewModel.kt`.

## [4.8.1] - 2026-12-14 (versionCode 177)
### Fixed
- Declared `val ctx = LocalContext.current` before `hasCloudPassphrase` in `SettingsScreen.kt` so `:app:compileDebugKotlin` resolves `ctx`.

## [4.8.0] - 2026-12-14 (versionCode 176)
### Added
- **Portable Passphrase-Encrypted Drive Backups (E2E Cloud Encryption):** Wired `LedgeKitKeystoreManager.encryptBackupWithPassphrase` / `decryptBackupWithPassphrase` into `GoogleDriveAuthManager`, `FinanceViewModel`, `LedgeKitBackgroundWorker`, and `SettingsScreen` with an optional user passphrase dialog (min 6 characters, stored locally via Keystore-backed `SecurePrefsHelper`, preserved across Google sign-outs, and applied to both manual and scheduled WorkManager Drive backups).

### Changed
- **100% UI `java.time` migration complete:** Added 8 deterministic formatters to `DateTimeFormatters.kt` (with unit tests in `DateTimeFormattersTest.kt`) and migrated the final 6 UI screens off `SimpleDateFormat` (`AddTransactionSheet`, `CalendarScreen`, `OrderVaultActionRequiredSheet`, `OrderVaultInsightsComponents`, `OrderVaultInsightsView`, `OrderVaultScreen`).

## [4.7.0] - 2026-12-14 (versionCode 175)
### Fixed
- **Ask LedgeKit IME overlap:** Replaced the fixed `heightIn(min = 200.dp, max = 380.dp)` on the chat `LazyColumn` in `AskLedgeKitSheet.kt` with a flex `weight(1f)` layout inside a `fillMaxHeight(0.86f)` + `navigationBarsPadding()` + `imePadding()` sheet column, preventing the input composer from overlapping chat cards when the keyboard opens.
- **Ask LedgeKit unrecognized queries:** Added greeting/help handling and a summary-intent guard in `AskLedgeKitEngine.kt` so unrecognized words or unmatched searches (e.g., `"poda"`) return a clean `"0 results"` / `"No matches"` card with example prompts instead of blindly dumping the monthly summary.

### Changed
- **Thread-safe `java.time` migration (batch 2):** Added 4 helpers (`formatDateTimeMinutes`, `formatTime12Hour`, `formatFullDayHeader`, `formatShortDayMonth`) to `DateTimeFormatters.kt` and migrated 7 more files off `SimpleDateFormat` (`OrderVaultReconciliation`, `OrderVaultStore`, `HomeScreen`, `SettingsScreen`, `RecurringBillsScreen`, `SplitBillsScreen`, `WeightTrackerScreen`).
- Expanded `LedgeKitIntelligenceEnginesTest` and `DateTimeFormattersTest` to cover the new behavior.

## [4.6.1] - 2026-12-13 (versionCode 174)
### Fixed
- Removed an unused leftover `SimpleDateFormat` declaration in `FinanceViewModel.repairAlreadySyncedOrderVaultData` that broke `:app:compileDebugKotlin` after migrating `FinanceViewModel` to `DateTimeFormatters`.

## v4.6.0 (versionCode 173) — Smarter Ask LedgeKit Engine, Overlay-Only Trigger & UPI SMS Cleanup
- **Removed Quick-Log UPI SMS Feature:** Deleted `UpiNotificationParser`, `UpiPendingCaptureStore`, the `ACTION_SEND` handler, Home pending card, and Settings paste card to keep LedgeKit lean and focused.
- **Overlay-Only Ask LedgeKit (Zero "AI" Branding):** Removed the top `Ask AI` pill from `HomeScreen` so **Ask LedgeKit** lives cleanly as the floating overlay button above `+` (plus in Settings), and removed all "AI" labels across the UI.
- **Major Ask LedgeKit Query Upgrade:** Added full date-window parsing (`today`, `yesterday`, `this/last week`, `last N days`, `this/last month`, `this/last year`, explicit years like `2025`, explicit month names like `Nov 2025`, and `all time`), free-text merchant/title search with automatic all-time fallback, top merchants ranking, category breakdown, wallet balances, and fixed generic `"expense"` category hijacking.

## v4.5.0 (versionCode 172) — Core java.time Migration & Compiler Warning Cleanup
- **Thread-Safe `java.time` Core Layer:** Migrated `AppLogger`, `CrashReporter`, `SpendAlertManager`, `SplitBillsStore`, `BackupAndCsvManager` CSV export, `OrderVaultInsightsAnalytics`, and `FinanceViewModel` off `SimpleDateFormat` onto `DateTimeFormatters` (`formatIsoDate`, `formatSqlTimestamp`, `formatLogTime`, `formatDayMonthYear`, `formatIsoLocal`).
- **Compiler Deprecation Cleanup:** Replaced deprecated `Locale(String, String)` in `Money.kt`, `quadraticBezierTo` in `AnalyticsScreen.kt`, and all `Icons.Filled.*` (`ArrowBack`, `ArrowForward`, `HelpOutline`, `ReceiptLong`, `DriveFileMove`, `Login`) across 10 screens with `Icons.AutoMirrored.Filled.*`.

## v4.4.2 (versionCode 171) — Google Play Protect Compatibility Fix
- **Removed `BIND_NOTIFICATION_LISTENER_SERVICE` (`UpiNotificationCaptureService`):** Google Play Protect Enhanced Fraud Protection in India hard-blocks sideloaded APKs that declare Notification Listener access. Kept the zero-permission **Share (`ACTION_SEND`) & Clipboard Paste UPI Quick-Log** flow plus all `v4.4.1` upgrades (`DateTimeFormatters`, `SecurityAndRecoveryScreens`, floating Ask AI chat, Net Worth & Business Hub).

## v4.4.1 (versionCode 170) — Restore DonutSlice in Charts.kt
- Restored `data class DonutSlice` in `ui/components/Charts.kt` after the `DateTimeFormatters` migration.

## v4.4.0 (versionCode 169) — Thread-Safe java.time Formatters, MainActivity Split & Dual UPI Capture
- **Dual UPI Capture (Opt-In Live + Share/Paste):** Restored opt-in `UpiNotificationCaptureService` alongside the new `ACTION_SEND` Share & Settings **Paste UPI SMS** flow so both live auto-capture and manual paste/share work seamlessly.
- **Thread-Safe `java.time` Formatters:** Added `DateTimeFormatters` (API 26+ `Instant.atZone`, zero shared `SimpleDateFormat`) + `DateTimeFormattersTest`, and migrated `ui/components/Charts.kt` date formatters off `SimpleDateFormat`.
- **MainActivity Modularization:** Extracted `FingerprintLockScreen` and `StartupCrashRecoveryScreen` out of `MainActivity.kt` into `ui/screens/SecurityAndRecoveryScreens.kt`.

## v4.3.1 (versionCode 168) — BHIM-Safe UPI Quick-Log (Removed NotificationListenerService)
- **Removed `NotificationListenerService` (`UpiNotificationCaptureService`):** Eliminated `BIND_NOTIFICATION_LISTENER_SERVICE` from `AndroidManifest.xml` so BHIM and Indian banking anti-fraud SDKs never flag sideloaded LedgeKit APKs.
- **BHIM-Safe Share & Clipboard UPI Quick-Log:** Added standard `ACTION_SEND` (`text/plain`) intent support in `MainActivity` plus a 1-tap **Quick-Log UPI / Bank SMS** clipboard parser in Settings—still feeding the encrypted **Pending UPI Captures** card on Home with zero special Android permissions.

## v4.3.0 (versionCode 167) — Live Opt-In UPI & Bank Notification Auto-Capture
- **Opt-In Notification Auto-Capture Service:** Added `UpiNotificationCaptureService` (`NotificationListenerService`, off by default, allowlisted Indian UPI/bank/SMS packages, 100% on-device) and encrypted `UpiPendingCaptureStore` with smart UTR/time-window deduplication.
- **1-Tap Pending UPI Captures Inbox:** Captured payment alerts appear in a sleek **Pending UPI Captures** card on `HomeScreen` with 1-tap **Add** (logs straight to your active wallet) and **Skip** actions.
- **Settings Opt-In Control:** Added **UPI & Bank Auto-Capture (Opt-In)** toggle card in Settings with live permission status and 1-tap Notification Access settings launcher, plus ProGuard keep rule and `UpiPendingCaptureStoreTest` unit tests.

## v4.2.1 (versionCode 166) — UPI Credit Merchant Parser Fix
- Updated `UpiNotificationParser` to prioritize `from/by <sender>` over `to your A/c` on credit/income SMS alerts so bank credit messages extract the sender name cleanly.

## v4.2.0 (versionCode 165) — Front-and-Center Ask AI & Net Worth, Warning Cleanup & Offline UPI Alert Parser
- **Floating Handy Ask AI + Interactive Chat:** Added a floating **Ask AI** quick-action button right above the `+` FAB (always handy on screen), moved **Ask AI** and **Net Worth** pills to the very front of the Home bar, added Settings cards, and upgraded `AskLedgeKitSheet` from a single static view to a live multi-turn interactive chat thread with message bubbles, auto-scroll, quick-reply chips, and bottom composer.
- **Offline UPI / Bank Alert Parser:** Added `UpiNotificationParser` and `UpiNotificationParserTest` for 100% local Indian UPI & bank notification parsing (exact paise, debit/credit, merchant, UTR/ref, OTP/collect-request filtering).
- **Compiler Warning Cleanup:** Fixed all 13 `arrayOf<Any?>` intersection-type warnings in `CashewSqlExporter` and `FinanceViewModel`, and migrated `AskLedgeKitSheet` / `BusinessAndNetWorthScreen` to `Icons.AutoMirrored.Filled`.

## v4.1.4 (versionCode 164) — API 26 Lint Fix
- Replaced `LocalDate.ofInstant(...)` (API 34+) with API 26-compatible `Instant.ofEpochMilli(...).atZone(zoneId).toLocalDate()` in `AskLedgeKitEngine`, `BusinessFinanceEngine`, and `NetWorthEngine` to fix all 4 Android Lint `[NewApi]` errors.

## v4.1.3 (versionCode 163) — OdometerParser Label-Boundary Fix
- Fixed `OdometerParser.parse` in `OdometerScanner.kt` so label words (`ODO`, `TOTAL`, `TRIP`, `KM`) are stripped before digit-token matching, preventing letters like `O`/`D` in `"ODO 14523.8 km"` from merging across whitespace with adjacent digits.

## v4.1.2 (versionCode 162) — Unit Test Compile Fix
- Fixed `SplitExpense` → `SplitExpenseItem` reference in `SecurityAndWidgetHardeningTest.kt`.

## v4.1.1 (versionCode 161) — Compile Fix for OrderVaultStore & AskLedgeKitSheet
- Fixed `OrderVaultStore` delegating wrapper signatures (`resolveSmartCategoryId`, `buildCleanLedgerTitle`, `findConsolidatedMatchesForOrder`, `planAutoMatchReconciliation`) to match `OrderVaultReconciliation` 1-to-1.
- Added missing `effectiveAmountPaise` import in `AskLedgeKitSheet.kt`.

# Changelog

All notable changes to **LedgeKit** are documented here.

## v4.1.0 (versionCode 160) — Architecture, Intelligence & Small-Business Hub
- **On-Device Natural-Language Financial Assistant ("Ask LedgeKit"):** Added `AskLedgeKitEngine` and `AskLedgeKitSheet` for offline, zero-cloud queries covering net worth, monthly/category spending, top merchants, loans/IOUs, daily business closing, and monthly P&L.
- **Net Worth & Small-Business Finance Hub:** Added `NetWorthEngine`, `BusinessFinanceEngine`, and `BusinessAndNetWorthScreen` tracking Net Worth (assets + lent receivables minus liabilities + borrowed payables), Daily Business Closing (cash sales, UPI/bank sales, expenses, net cash), and Monthly Business P&L.
- **Home UX & Accessibility Polish:** Added Material 3 **Undo-on-Delete** Snackbar on Home (`vm.restoreTransaction`), quick-access **Ask AI** and **Net Worth** pills in `HomeScreen`, and explicit TalkBack `contentDescription` labels on all 5 bottom navigation icons.
- **Modularization & Performance:** Split `OrderVaultInsightsView.kt` (2,044 → 1,157 lines) into `OrderVaultInsightsAnalytics.kt` and `OrderVaultInsightsComponents.kt`; added bounded `getTransactionsInRangeOnce` Room query for OrderVault order reconciliation instead of loading the full ledger.
- **Build & Testing:** Migrated dependencies to Gradle Version Catalog (`gradle/libs.versions.toml` + `libs.*` in `app/build.gradle.kts`) and added `LedgeKitIntelligenceEnginesTest` unit test suite.

## v4.0.22 (`versionCode = 156`)
- **Docs & Repo Hygiene (`README.md`, `ROADMAP.md`, `PRIVACY_POLICY.md`, `SECURITY.md`, `CONTRIBUTING.md`):** Rewrote `ROADMAP.md` to eliminate stale v3.3.0 contradictions, updated `README.md` to v4.0.22 / Room v11, and added Play-ready `PRIVACY_POLICY.md`, `SECURITY.md`, and `CONTRIBUTING.md`.
- **Security & Manifest Hardening:** Removed redundant `<domain-config>` and unused domains from `network_security_config.xml`, trimmed unused `flagIncludeNotImportantViews` from `swiggy_accessibility_service.xml`, capped `ledgekit://split?d=...` deep-link payloads (32 KB compressed / 256 KB decompressed) in `SplitBillsStore`, and hardened `docs/split.html` with strict CSP, size caps, single-quote escaping, and UPI ID validation.
- **Google Drive Sync & Portable Encryption Foundation (`GoogleDriveAuthManager.kt`, `LedgeKitKeystoreManager.kt`):** Added exponential-backoff retry (3 attempts on 429/5xx/IOException), explicit HTTP 401 `DriveUnauthorizedException`, deterministic `conn.disconnect()` cleanup, `orderBy=modifiedTime desc` file lookup, and portable PBKDF2-HMAC-SHA256 + AES-256-GCM passphrase backup helpers (`encryptBackupWithPassphrase` / `decryptBackupWithPassphrase`).
- **Home-Screen Widget (`LedgeKitWidgetProvider.kt`):** Replaced `Float` spend storage and hard-coded INR formatting with exact `Long` paise storage and dynamic primary-wallet currency formatting + unit tests (`SecurityAndWidgetHardeningTest.kt`).

## v4.0.21 (`versionCode = 155`)
- **Multi-Pass Odometer OCR Pipeline (`OdometerScanner.kt`):** Replaced single-pass raw `InputImage` OCR with an EXIF-normalized multi-pass on-device pipeline:
  - Pass 1: Full EXIF-normalized frame (detects speedometer dial ticks `20..160`).
  - Pass 2: Center 68% crop with percentile tone-mapping & highlight roll-off to recover digits washed out by sun glare on glass domes.
  - Pass 3: Inverted-polarity center crop so both white-on-black main drums and black-on-white tenths wheels read cleanly.
  - Pass 4 (adaptive fallback): Automatic `90°`, `270°`, and `±12°` deskew retries for sideways or tilted photos.
  - Added spatial horizontal row-stitching (`extractAndStitchLines`) to recombine mechanical drum digits split by wheel dividers.
- **Consensus Voting & 5-vs-6 Digit Analog Drum Fix (`OdometerParser`, `OdometerParserTest.kt`):** Fixed a bug where 5-digit analog readings (when OCR skips the white tenths wheel, e.g. `74119` or `01380`) were wrongly truncated to 4 digits; auto-drop now applies to 6-digit drum readings (`741579 → 74157`, `415238 → 41523`, `249825 → 24982`) or when `previousOdoKm` confirms 10x scale. Added cross-pass consensus scoring, expanded OCR lookalike normalization, and unit tests modeled on real Indian motorcycle clusters.

## v4.0.20 (`versionCode = 154`)
- **Modularized `OrderVaultStore` (2,542 → 829 lines):** Split the monolithic OrderVault data layer into five cohesive files under `data/` while keeping 100% of `OrderVaultStore`'s public API intact:
  - `OrderVaultModels.kt` (`VaultPlatform`, `VaultOrder`, `VaultMergeResult`, `ConsolidatedMatchCandidate`, `AutoMatchAction`, `AutoMatchPlan`)
  - `OrderVaultStatusClassifier.kt` (cancelled/failed order & payment status classification)
  - `OrderVaultJsonParser.kt` (platform JSON extraction, amount/timestamp/free-text date parsing, district normalization)
  - `OrderVaultReconciliation.kt` (smart category resolution, clean ledger titles/notes, consolidated & auto-match reconciliation planner)
  - `OrderVaultStore.kt` (Room persistence, sync prefs, `LedgerMatcher`, deduplication, CSV/JSON export, and public facades)
- **PR Data-Layer CI Gating (`.github/workflows/build-apk.yml`):** Added a lightweight `detect-data-changes` job so `android-test` (API 34 `x86_64` emulator running `Migration10To11InstrumentedTest` and `ForeignKeyUpsertSafetyInstrumentedTest`) now also runs automatically on pull requests touching `data/`, `app/schemas/`, or `androidTest/`.

## v4.0.19 (`versionCode = 153`)
- **Foreign-Key-Safe Room `@Upsert` (`AppDao.kt`, `SecondaryDao.kt`):** Replaced all `@Insert(onConflict = OnConflictStrategy.REPLACE)` annotations on parent/upserted entities (`wallets`, `categories`, `budgets`, `goals`, `associated_titles`, `vault_orders`, `recurring_bills`, `split_groups`, `split_expenses`, `split_settlements`, `vehicle_profiles`, `fuel_fill_entries`, `weight_person_profiles`, `weight_entries`) with Room `@Upsert`. Prevents SQLite `REPLACE` (`DELETE` + `INSERT`) from throwing `SQLiteConstraintException` on `ON DELETE RESTRICT` foreign keys or silently cascade-deleting child rows (`split_expenses`, `split_settlements`, `fuel_fill_entries`, `weight_entries`, `associated_titles`).
- **Complete 4-Store Backup & Restore (`BackupAndCsvManager.kt`, `SplitBillsStore.kt`, `MileageStore.kt`):** Extended `exportFullBackupJson`, `restoreFullBackupJson`, `computeBackupChecksum`, and `pre_restore_rollback` to cover all four Room v11 secondary stores (`recurringBills`, `splitBills`, `mileage`, and `weightTracker`) while remaining backward-compatible with older v4 backup files.
- **Instrumented FK Upsert Safety Test (`ForeignKeyUpsertSafetyInstrumentedTest.kt`):** Added an in-memory Room instrumented test verifying that editing parent rows with active children neither throws nor loses/nulls child rows.

## v4.0.18 (`versionCode = 152`)
- **Build & CI Fixes:** Resolved missing imports/types after the `OrderVaultScreen` split and enabled KVM udev rules (`99-kvm4all.rules`) for the API 34 `x86_64` CI emulator job.

## v4.0.17 (`versionCode = 151`)
- **Modularized `OrderVaultScreen` (3,774 → 1,679 lines):** Split the monolithic OrderVault screen into six focused files under `ui/screens/` with zero behavior changes:
  - `OrderVaultWebScripts.kt` (UA constants, trusted-origin guard, JS interceptor, and per-platform fetch scripts)
  - `OrderVaultWebView.kt` (WebView container, `OrderVaultPersistScope`, and named `OrderVaultJsBridge` `@JavascriptInterface` class)
  - `OrderVaultActionRequiredSheet.kt` (reconciliation & consolidated-match bottom sheet)
  - `OrderVaultSwiggyCaptureDialog.kt` (Accessibility capture status & disclosure dialog)
  - `OrderVaultGuides.kt` (onboarding overlays, coachmark, and walkthroughs)
  - `OrderVaultScreen.kt` (core screen state, tabs, filters, and order list)

## v4.0.16 (`versionCode = 150`)
- **Room v11 Secondary Store Migration:** Moved `RecurringBillsStore`, `SplitBillsStore`, `MileageStore`, and `WeightTrackerStore` out of `SharedPreferences` JSON blobs into indexed SQLCipher-encrypted Room tables (`recurring_bills`, `split_groups`, `split_expenses`, `split_settlements`, `vehicle_profiles`, `fuel_fill_entries`, `weight_person_profiles`, `weight_entries`) with `SecondaryDao`, `Mutex`-guarded one-time automatic legacy migration, and non-blocking `*Suspend` APIs across all screens, `MainActivity`, `LedgeKitBackgroundWorker`, and `BackupAndCsvManager`.
- **Relational Foreign Keys (`MIGRATION_10_11`):** Added foreign key constraints to `transactions` (`RESTRICT`/`SET NULL`), `budgets` (`SET NULL`), `associated_titles` (`CASCADE`), `split_expenses`/`split_settlements` (`CASCADE`), `fuel_fill_entries` (`CASCADE`), and `weight_entries` (`CASCADE`), with pre-migration orphan sanitization so upgrades from legacy v10 databases never fail.
- **Schema-to-Schema Migration Test:** Added `Migration10To11InstrumentedTest` (`MigrationTestHelper` validating `10.json` → `11.json`, orphan sanitization, and FK enforcement) and v11 schema fingerprint coverage.

## v4.0.15 (`versionCode = 149`)
- **R8/ProGuard Cleanup (`app/proguard-rules.pro`):** Removed blanket `-keep` rules for `androidx.compose.**`, `androidx.room.**`, `kotlinx.coroutines.**`, `org.json.**`, and `@Entity`/`@Dao` (relying on library consumer rules and Android SDK classes). Kept narrow, documented rules for Room `*_Impl` constructors, SQLCipher JNI callbacks (`net.zetetic.**`), `@JavascriptInterface` bridge methods (with `-keepattributes JavascriptInterface`), `SwiggyAccessibilityService`, and release `android.util.Log` stripping.
- **Release Shrinker CI Verification (`.github/workflows/build-apk.yml`):** Added `:app:lintRelease` to CI, automatic APK/AAB size and DEX method-reference reporting in the GitHub Actions job summary, and `usage.txt`/`configuration.txt` uploads alongside `mapping.txt`.

## v4.0.14 (`versionCode = 148`)
- **Coordinated Toolchain Upgrade:** Upgraded AGP (`8.5.2` → `8.10.1`), Gradle wrapper (`8.7` → `8.11.1`), Kotlin & Compose Compiler plugin (`2.0.21` → `2.1.21`), KSP (`2.0.21-1.0.25` → `2.1.21-2.0.1`), Room (`2.6.1` → `2.7.2`), SQLite (`2.4.0` → `2.5.1`), Compose BOM (`2024.09.00` → `2025.05.01`), and core AndroidX libraries (`core-ktx` `1.16.0`, `lifecycle` `2.9.1`, `activity-compose` `1.10.1`, `work-runtime-ktx` `2.10.2`).
- **Native API 36 Support:** Removed `android.suppressUnsupportedCompileSdk=36` from `gradle.properties` now that AGP `8.10.1` natively supports `compileSdk = 36`.
- **Schema Cleanup:** Removed leftover `app/schemas/.gitkeep` and aligned `generate-wrapper-and-schemas.yml` to Gradle `8.11.1`.

## v4.0.13 (`versionCode = 147`)
- **Dark Launch Theme (`themes.xml`):** Switched `Theme.LedgeKit` from `Theme.Material.Light.NoActionBar` to `Theme.Material.NoActionBar` with dark window/status/navigation bars (`#0B0E14`) to eliminate the white cold-launch flash.
- **Configurable Split Viewer URL (`BuildConfig.SPLIT_VIEWER_BASE_URL`):** Enabled `buildConfig` and moved `SplitBillsStore.DEFAULT_VIEWER_BASE_URL` to a Gradle-configurable `BuildConfig` field (overrideable via `-Pledgekit.splitViewerBaseUrl=...` or `gradle.properties`).
- **Money Source-of-Truth Docs:** Clarified KDoc in `MoneyPaise.kt` and `Money.kt` documenting `MoneyPaise` (`*_paise` minor units) as the authoritative storage/arithmetic representation and `Money` as the display/input helper.
- **Repo Hygiene & Automation:** Split full release history into `CHANGELOG.md`, trimmed `README.md`, renamed `SCALE_ROADMAP.md` → `ROADMAP.md`, added `.github/dependabot.yml` (Gradle + GitHub Actions), and upgraded `generate-wrapper-and-schemas.yml` to best-effort export `9.json` from git history alongside `10.json`.

## v4.0.12 (`versionCode = 146`)
- Scoped `arm64-v8a` ABI filter to `release` builds only (keeping `debug` on all ABIs for `x86`/`x86_64` emulators).
- Hardened unbundled Play Services ML Kit OCR error handling (`OdometerParser.mapOcrErrorMessage` + `OdometerErrorMappingTest`).
- Added `Migration9To10InstrumentedTest` (`MigrationTestHelper`).
- Upgraded CI (`build-apk.yml`) with `gradle/actions/wrapper-validation@v5`, `./gradlew`, and an API 34 `x86_64` `android-test` emulator job.
- Added MIT `LICENSE` and updated roadmap baseline.

## v4.0.11 (`versionCode = 145`)
- Added an inline numeric edit field inside `OdometerScanResultDialog` so misread digits from scanned odometer photos can be corrected before applying the reading.

## v4.0.10 (`versionCode = 144`)
- Switched odometer OCR from bundled ML Kit to unbundled Google Play Services ML Kit (`play-services-mlkit-text-recognition:19.0.1`) with automatic `ocr` model pre-download metadata.

## v4.0.9 (`versionCode = 143`)
- Added one-click `Generate Gradle Wrapper & Room Schemas` GitHub Actions workflow (`workflow_dispatch`) and `SqlCipherMigrationInstrumentedTest` in `app/src/androidTest/`.

## v4.0.7 – v4.0.8 (`versionCode = 141–142`)
- Fixed `AnalyticsScreen` SQL P&L refresh key to observe `state.transactions`, upgraded `AppDao` & `FinanceRepository.loadSqlPeriodTotals` to exact integer-paise SQL `SUM` with primary-currency filtering, moved OrderVault JS bridge Room persistence onto a non-cancellable `SupervisorJob + Dispatchers.IO` scope, and restored `ORDER_LOCK` for `markOrdersSynced`.

## v4.0.6 (`versionCode = 140`)
- Eliminated all `runBlocking` wrappers in `OrderVaultStore` (migrated every caller to `*Suspend` Room APIs + `Mutex`-guarded migration).
- Wired `FinanceRepository` into `FinanceViewModel`, Paging 3 `pagedTransactions` into `HomeScreen`, and SQL `SUM` `loadSqlPeriodTotals` into `AnalyticsScreen`.
- Encrypted secondary `SharedPreferences` stores (`SplitBillsStore`, `RecurringBillsStore`, `MileageStore`, `WeightTrackerStore`, `GoogleDriveAuthManager`) at rest via Keystore-backed `SecurePrefsHelper` with transparent legacy plaintext migration + `SecurePrefsEnvelopeTest`.

## v4.0.5 (`versionCode = 139`)
- Synchronized `*_paise` columns across all transaction, wallet, budget, goal, CSV, and Cashew SQLite write/update paths (`LedgerInvariants.sync*FromMajor`) and switched `FinanceUiState` balances to exact integer-paise arithmetic.
- Fixed local JSON restore (`restoreDriveJson`) to pass `Application` context for `pre_restore_rollback` and `weightTracker`.
- Replaced shared mutable `SimpleDateFormat` singletons in `InsightsEngine` with thread-safe `java.time.format.DateTimeFormatter`.
- Added 100 MB size cap and SQLite magic-header verification to `CashewSqlImporter`.

## v4.0.0 – v4.0.4 (`versionCode = 134–138`)
- Added SQLCipher at-rest database encryption backed by Android Keystore (`LedgeKitKeystoreManager`) with crash-safe plaintext→encrypted migration, `BiometricPrompt.CryptoObject` support, Room DB v9→v10 integer minor-unit (`*_paise`) columns, `MoneyPaise`, `LedgerInvariants`, `FinanceRepository`, Developer Terminal `CRASH` tab, Startup Diagnostic recovery screen, and Node 24 CI actions.

## v3.14.0
- Upgraded `compileSdk/targetSdk` to API 36 (Android 16), fail-closed CI signing + R8 `mapping.txt` upload, backup v4 SHA-256 checksum & pre-restore rollback, O(1) hash-bucket OrderVault deduplication, and prominent Play-policy Accessibility disclosure.
