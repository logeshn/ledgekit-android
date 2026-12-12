# LedgeKit: Roadmap to Million-User / Enterprise-Grade

> **Current Build Baseline (Updated Dec 2026):** `v4.0.16` (`versionCode = 150`) • `compileSdk/targetSdk = 36` (Android 16) • Room DB `v11` (SQLCipher-encrypted)
>
> **Completed Hardening Milestones:**
> - **PLAY-01 / LK-001 (DONE):** Upgraded `compileSdk` & `targetSdk` to API 36 (Android 16).
> - **PLAY-02 / LK-003 (DONE):** Removed `isAccessibilityTool="true"` and added prominent in-app Accessibility disclosure & affirmative consent modal in OrderVault.
> - **CI-01 / LK-002 (DONE):** GitHub Actions builds & uploads APK, AAB, and R8 `mapping.txt`, fails closed on unsigned tagged releases, and labels unsigned CI artifacts explicitly.
> - **SEC-01 / LK-004–005 (DONE):** SQLCipher at-rest Room DB encryption (`net.zetetic:sqlcipher-android:4.6.1@aar`) wrapped by Android Keystore AES-256-GCM (`LedgeKitKeystoreManager`), crash-safe automatic plaintext→encrypted `sqlcipher_export` migration, AES-256-GCM backup envelope support, and `BiometricPrompt.CryptoObject` unlock with device-credential fallback.
> - **FIN-01 / LK-006–007 (DONE):** Room DB v9→v10 migration adding exact integer minor-unit (`*_paise`) columns across wallets, transactions, budgets, and goals, plus `MoneyPaise` (`@JvmInline value class`) with currency-scale support and lossless split allocation.
> - **DATA-01 / LK-008–009 (DONE):** `LedgerInvariants` pure domain rules + `FinanceRepository` atomic transfer & synced-write facade.
> - **ORD-01–02 / LK-012 (DONE):** O(1) hash-bucket OrderVault deduplication (`OrderVaultDedupePerformanceTest` @ 5,000+ orders) + non-blocking `suspend` Room APIs on `Dispatchers.IO`.
> - **BACKUP-01 / LK-017 (DONE):** Atomic single-transaction Room backup export (v4, schema v10), SHA-256 payload checksum verification, pre-restore local rollback snapshot, and rolling `AtomicShadowBackup`.
> - **ALERTS / PERF / TEST-01 (DONE):** Unified budget math across UI & notifications, crash-safe idempotent recurring-bill auto-logging, WorkManager periodic background worker, configurable `FLAG_SECURE` toggle, ISO multi-currency subtotals, `Paging 3` + SQL aggregates, and expanded JVM unit test suites (`MoneyPaiseTest`, `LedgerInvariantsTest`, `OrderVaultDedupePerformanceTest`).
>
> **Pre-Play-Store Real-Device Sign-Off Checklist:**
> - Verify plaintext→SQLCipher upgrade on a real Android device with an existing `v3.14.0` DB before tagging a public Play release.
> - Complete Google Play Console Accessibility API declaration & privacy policy listing before publishing OrderVault Accessibility capture.

---

What follows is a prioritized list of everything that must be fixed,
hardened, added, or re-architected before LedgeKit can leave
"personal / local-first side project" territory and be shipped as a
serious, production finance product at million-user scale.

Items marked **DONE (this patch)** were changed in the current
branch. Items marked **TODO** still need work.

---

## Legend

| Priority | Meaning |
|----------|---------|
| **P0** | Release blocker. Ship it and a finance app with real users will be embarrassed (or hacked, or crashed, or lose data). |
| **P1** | Should ship with first public Play Store release. |
| **P2** | Hardening & polish. Do before spending on user acquisition. |
| **P3** | Scale work. Needed before 100k+ users or enterprise sales. |

---

## P0 — Release Blockers (things that would bite you day one)

### P0-1. Money precision: Double → integer paise
- **Status:** MITIGATED (sanitizer in place); full migration TODO
- `TransactionEntity.amount`, `WalletEntity.initialBalance`,
  `BudgetEntity.limitAmount`, `GoalEntity.targetAmount/savedAmount`
  and `VaultOrder.amount` are all `Double`. IEEE-754 doubles have
  ~15 decimal digits of precision, but addition/subtraction of
  money values accumulates binary dust (`0.1 + 0.2 = 0.30000000000000004`).
  At scale this causes off-by-one-paise reports, mismatched splits,
  and audit pain.
- **Done now:** new `Money` object (`app/data/Money.kt`) is the
  single choke point for sanitizing (`setScale(2, HALF_UP)`),
  validating, and formatting amounts. Every write path in
  `FinanceViewModel` now runs through `Money.sanitize/isValidAmount`.
  `Charts.kt` delegates formatting to `Money.format`.
- **Still needed:** migrate all amounts from `Double` to `Long paise`
  (minor units). Requires:
  1. DB migration adding `*_paise` columns.
  2. One-time conversion of `Double` rows.
  3. Drop the old columns at the next breaking release.
  4. Replace `VaultOrder.amount: Double` with `paise: Long` and
     a JSON migration in `OrderVaultStore`.

### P0-2. No encryption at rest despite "encrypted local storage" claim
- **Status:** TODO
- `SignInScreen` advertises encrypted local storage. It isn't.
  The Room DB, `SharedPreferences`, and Drive refresh tokens are
  stored in plaintext on disk. A rooted device, forensic extraction,
  or unauthorised backup can read every transaction, amount and note.
- **Must do:**
  - Wrap the Room DB with `net.zetetic:sqlcipher-android` (or the
    newer AndroidX `sqlcipher` support). Derive the key from
    `MasterKeys.getOrCreate` (Jetpack Security) at open time.
  - Move preferences to `EncryptedSharedPreferences.create(...)`
    (again via Jetpack Security). This covers
    `ledgekit_prefs.xml` and `ledgekit_drive_prefs.xml`.
  - Tie DB unlock to the biometric prompt so a stolen phone with
    lockscreen bypass still can't decrypt.
- Note: the existing `USE_BIOMETRIC` flow is UI-only — it gates the
  Compose tree, not the database. Re-do it with crypto-backed auth.

### P0-3. OrderVaultStore in SharedPreferences (will TransactionTooLarge)
- **Status:** TODO
- `OrderVaultStore` serialises the entire order list as a single
  JSON string in `SharedPreferences` on every save. At ~1000 orders
  this is already megabytes; at 10k orders it blows past Android's
  Binder/Parcel limit, causes `TransactionTooLargeException`, and
  slows every UI render that touches orders.
- **Must do:** create a `vault_orders` Room table (`order_id TEXT
  PRIMARY KEY`, platform, dateMillis, amountPaise, merchant,
  status, rawJson TEXT) and port all read/write/search logic to
  DAO flows. Keep `SharedPreferences` for tiny primitives only.
- Bonus: put an index on `(platform, dateMillis)` and add a
  `PagingSource` for the order list.

### P0-4. WebView attack surface in OrderVault
- **Status:** HARDENED (this patch)
- **Fixed:**
  - Disabled geolocation (was previously auto-granted to every origin).
  - Disabled `allowFileAccess`, `allowContentAccess`,
    `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs`.
  - Enabled `safeBrowsingEnabled = true`.
  - Switched `mixedContentMode` from `MIXED_CONTENT_COMPATIBILITY_MODE`
    to `MIXED_CONTENT_NEVER_ALLOW` on both main + popup WebView.
  - Tightened `shouldOverrideUrlLoading` on both WebViews to
    **HTTPS only** (was previously allowing `http://`).
  - Added origin allow-list (`isTrustedVaultOrigin`) on the
    `OrderVaultBridge.onApiResponse` JS interface — bodies from
    non-trusted origins, or bodies > 20 MB (`20_000_000` chars), are dropped. This
    prevents ad-iframe XSS from feeding fake orders into the bridge.
  - Popup WebView: also disables multiple windows / auto-popup to
    block popup-chain attacks.
  - Added `onRelease` to `AndroidView` that removes the JS
    interface, stops loading and calls `destroy()` — fixes the
    WebView leak that was holding cookies/JS after Composable
    disposal.
- **Still needed (P0 for privacy):**
  - Cookie / session isolation per platform. Right now
    `CookieManager.getInstance()` is app-global, so a Swiggy
    script can read Zomato cookies via `document.cookie` if
    the user ever opens the wrong domain in the popup.
  - Host-intercept the `fetch`/`XHR` hook so orders can only be
    captured from the platform the user is actively on.

### P0-5. Release build: minify, shrink, sign, publish as AAB
- **Status:** DONE (this patch)
- **Fixed:**
  - `isMinifyEnabled = true`, `isShrinkResources = true`,
    `isDebuggable = false` in the `release` build type.
  - `proguard-rules.pro` now keeps Room, Compose, the JS
    bridge and kotlinx, and strips `Log.v/d/i` in release.
  - CI (`.github/workflows/build-apk.yml`) now runs
    `testDebugUnitTest` + `lintDebug` before building, then
    produces **both** `assembleRelease` APK and `bundleRelease`
    AAB (the AAB is what Play Console actually accepts).
  - Artifacts renamed to `LedgeKit-Release-APK` and
    `LedgeKit-Release-AAB`, plus a lint-report upload.
  - `versionCode` bumped to `59`, `versionName` to `3.3.0`,
    `gradle.properties` enables parallel + build cache.
- **Still needed (P0):**
  - Add the Gradle wrapper (`./gradlew`) to the repo so CI is
    reproducible and you don't depend on GitHub Actions'
    system Gradle 8.7 drifting out from under you.
    Run `gradle wrapper --gradle-version 8.7` locally and commit
    `gradlew`, `gradlew.bat`, `gradle/wrapper/`.
  - Publish the AAB to Play Internal Testing track, then Closed,
    then Production.
  - Set up `bundle` signing with Play App Signing (upload key vs
    app signing key) — read Play Console docs.

### P0-6. Crash reporting & analytics
- **Status:** MITIGATED (dependency-free crash logger in place)
- **Done:** `CrashReporter.install()` in `LedgeKitApplication`
  registers an `UncaughtExceptionHandler` that writes the
  redacted (class + stack only, no PII/amounts) crash to
  `filesDir/last_crash.txt` for next-launch diagnostics.
- **Still needed:** integrate Firebase Crashlytics + Firebase
  Analytics (or a privacy-respecting alternative like Bugsnag /
  Sentry) before you have any real user count. Right now silent
  crashes are invisible.

### P0-7. Backup rules were invalid
- **Status:** DONE (this patch)
- The manifest pointed `dataExtractionRules="@android:color/transparent"`,
  which is not a valid XML rules file — Android 12+ devices would
  ignore it and the OS would default-backup everything (including
  the unencrypted DB and WebView cookies), contradicting
  `allowBackup=false`.
- **Fixed:** proper `@xml/backup_rules.xml` and
  `@xml/data_extraction_rules.xml` that include only `ledgekit.db`
  and the two prefs files, and explicitly exclude the DB
  journal/WAL/SHM, WebView profile dirs, and caches.
  `allowBackup=true` so Drive backup + Google One backup work
  predictably; backup is now an explicit opt-in of exactly what
  you want, instead of the previous contradictory setting.

### P0-8. Network: HTTPS only, no cleartext
- **Status:** DONE (this patch)
- `android:usesCleartextTraffic="false"` + a new
  `res/xml/network_security_config.xml` that sets
  `cleartextTrafficPermitted="false"` base config with system
  trust anchors only (no user-installed CAs — stops Charles/Fiddler
  on rooted user devices from trivially snooping Drive / food-app
  traffic). Listed the OrderVault domains explicitly.

---

## P1 — First Public Release

### P1-1. Migrate FinanceViewModel + screens off the full `transactions` list
- **Status:** DAO DONE; UI TODO
- `AppDao` now exposes:
  - `pagingTransactionsInRange / ForWallet / All` (Paging 3 `PagingSource`).
  - SQL `SUM` aggregates: `sumAmountByTypeInRange`,
    `sumAmountByTypeForWalletInRange`, `expenseTotalsByCategoryInRange`.
  - `countTransactionsForWallet/InRange`.
  - Indexed range/wallet flows via the new indexes on
    `(walletId,dateMillis)`, `(categoryId,dateMillis)`,
    `(type,dateMillis)`.
- **Done in ViewModel:** `walletBalances` and `categoryById` are
  now cached once per state emission instead of being recomputed
  O(txs × wallets) and O(txs × categories) per recomposition.
- **Still needed:**
  - Wire the `HomeScreen` / `TransactionsScreen` /
    `AnalyticsScreen` `LazyColumn`s to
    `Pager(PagingConfig(...)) { dao.pagingTransactionsXxx() }`
    using `collectAsLazyPagingItems()`. This is what makes a
    100,000-row ledger scroll at 60 fps instead of OOMing.
  - Replace in-memory `monthIncome` / `monthExpense` /
    `budgetSpent` with SQL aggregates (`SUM(...) WHERE ...`) so
    opening the Home screen doesn't pull the entire transaction
    table just to show four numbers.
  - Consider Room 2.6 `@Transaction` + window functions for
    running-balance / month-over-month deltas.

### P1-2. Foreign keys & cascade/protect
- **Status:** INDEXES DONE (this patch); FKs TODO
- Added 14 indexes across `transactions`, `categories`, `budgets`,
  `associated_titles` so the new Paging/SUM queries are fast, and
  a `MIGRATION_4_5` that applies them to existing installs.
- **Still needed:** add `@ForeignKey` annotations on
  `TransactionEntity.walletId`, `.toWalletId`, `.categoryId`,
  `CategoryEntity.parentCategoryId`, `BudgetEntity.categoryId/walletId`,
  `AssociatedTitleEntity.categoryId`, with `onDelete = RESTRICT`
  (or `SET NULL` where appropriate) so it's impossible to leave
  orphan rows. Currently `deleteWalletSafe/deleteCategorySafe`
  try to do this in Kotlin, but that's a race condition.

### P1-3. insertTransaction REPLACE → ABORT / IGNORE
- **Status:** TODO
- `@Insert(onConflict = REPLACE)` on `transactions` silently
  overwrites rows if the `sourceOrderId` unique index collides —
  which means an auto-imported order can clobber a manually
  entered transaction and lose its note/category. Switch to
  `IGNORE` (already used by OrderVault bulk insert) for auto paths
  and `ABORT` for manual paths, and handle conflicts in the UI.

### P1-4. Biometric: crypto-backed, not UI gating
- **Status:** TODO
- The current lock is a `rememberSaveable` flag in Compose with a
  45-second grace period. Anyone with ADB can dump the DB while
  the "lock screen" is showing. Move to
  `BiometricPrompt.authenticate(...)` bound to a
  `CryptoObject` (e.g., AES key unlocked by auth), and require it
  to unlock the `SupportFactory` for SQLCipher.

### P1-5. Token handling for Google Drive
- **Status:** TODO
- `GoogleDriveAuthManager` holds the access token in memory and
  calls Drive via raw `HttpURLConnection` with 20 s timeouts, no
  retry/backoff, no 401 refresh, no pagination.
- Switch to the official `com.google.api-client:google-api-client-android`
  + `com.google.apis:google-api-services-drive` client with
  `GoogleAccountCredential` using `newChooseAccountIntent()`. It
  handles refresh, exponential backoff, and respects the Google
  Play services auth lifecycle.

### P1-6. Input validation / Sanitisation
- **Status:** DONE at ViewModel boundary (this patch)
- `Money.sanitizeText` caps free text at 500 chars;
  `Money.isValidAmount` rejects NaN / Infinity / negative / zero /
  > 999 Cr. Applied to `addTransactions`, `addOrderVaultTransactions`,
  `updateTransaction`, `addWallet`, `updateWallet`, `addBudget`,
  `updateBudget`, `addGoal`, `updateGoal`, `addCategory`,
  `updateCategory`, `addAssociatedTitle`, `resolveTargetCategoryId`.
- **Still needed:** validate URL input in WebView redirects, CSV
  import row sizes, and the `.sql` file size in `CashewSqlImporter`
  (currently opens any `.sql` the user points at; limit to e.g.
  50 MB and run the import in a transaction with checkpoint).

### P1-7. Dependency updates & targetSdk
- **Status:** Partially DONE; track quarterly
- Currently: Compose BOM `2024.09.00`, AGP `8.5.2`, Kotlin
  `2.0.21`, Room `2.6.1`.
- **Already done:** `compileSdk/targetSdk 35` is current for
  Play (Aug 2025 requirement).
- **Still needed:** quarterly BOM updates, AGP update (8.7+),
  enable Compose strong-skipping mode, enable K2 compiler when
  stable for this project.

### P1-8. Thread-safe date formatting
- **Status:** TODO
- `SimpleDateFormat` instances are shared (not thread-safe) in
  `BackupAndCsvManager` and `FinanceViewModel`. Either wrap in
  `ThreadLocal<SimpleDateFormat>`, move to `java.time` (which is
  thread-safe), or instantiate per call.

---

## P2 — Hardening Before User Acquisition

### P2-1. Unit & instrumented tests
- **Status:** Seeded; needs expansion
- `MoneyTest.kt` added (sanitize, paise round-trip, format,
  validation). JUnit + coroutines-test + room-testing added as
  test dependencies in `build.gradle.kts`. CI now runs
  `testDebugUnitTest`.
- **Add:** tests for `BackupAndCsvManager` (CSV round-trip),
  `OrderVaultStore.extractOrdersFromJson` per platform,
  `MIGRATION_4_5` using `MigrationTestHelper`, DAO aggregate
  queries.

### P2-2. Logging policy
- **Status:** DONE (facade added)
- `AppLogger` (`app/data/AppLogger.kt`) is a small facade that
  gates debug/info logs behind `Log.isLoggable(TAG, DEBUG)` so
  release builds are silent and never leak transaction amounts
  or emails to logcat. Warn/error always log.
- **Swap for Timber** when a real dependency is acceptable; call
  sites are already stable.

### P2-3. Lint / Detekt / CI gates
- **Status:** Lint added to CI; Detekt TODO
- CI runs `lintDebug` and uploads the HTML report. `build.gradle.kts`
  sets `abortOnError = true` for release.
- Add Detekt (or AndroidX Ktlint) and fail CI on new warnings once
  the current baseline is accepted.

### P2-4. Room schema tracking
- **Status:** DONE (this patch)
- `exportSchema = true`, so Room generates
  `app/schemas/com.ledgekit.app.data.AppDatabase/<version>.json`.
  Commit the `schemas/` folder — that's what powers
  `MigrationTestHelper` in instrumented tests and ensures every
  migration is exercised before release.

### P2-5. WebView cookie/token leakage
- **Status:** Partially addressed
- On destroy, cookies are flushed and `WebStorage.deleteAllData()`
  runs. But cookies persist across app restarts (by design, for
  food-app session reuse). Offer an explicit **"Log out of all
  food apps"** button and a per-platform isolation layer (separate
  WebView data directories per platform).

### P2-6. Multi-currency
- **Status:** TODO
- `totalBalance` currently aggregates wallets with the same
  `currencySymbol` by string equality, and silently mixes amounts
  across FX rates. At million-user scale you'll hit INR / USD /
  AED / EUR users. You need an FX rate table, a per-wallet
  currency enum, and a "display currency" preference, with
  explicit "this total uses approximate FX" disclaimers.

### P2-7. Accessibility
- **Status:** Quick check needed
- Run TalkBack through Home / Add Transaction / Analytics and
  ensure content descriptions are set for charts, icons and the
  biometric prompt.

### P2-8. ProGuard baseline
- **Status:** DONE (initial rules added); needs a release smoke test
- The current `proguard-rules.pro` keeps Room, Compose, JS bridge
  methods, kotlinx, and strips log calls. Run `assembleRelease`
  end-to-end once Gradle/Java are available, then exercise the
  OrderVault JS bridge — that's the most likely place for a
  reflectively-called method to be obfuscated away.

---

## P3 — Scale & Enterprise

### P3-1. God-file decomposition
- The hot spots (LOC counts):
  - `OrderVaultScreen.kt` ~1850 lines
  - `OrderVaultStore.kt` ~1057 lines
  - `AnalyticsScreen.kt` ~890 lines
  - `HomeScreen.kt` ~884 lines
  - `FinanceViewModel.kt` ~820 lines
  - `AddTransactionSheet.kt` ~764 lines
  - `MainActivity.kt` ~763 lines
- Split per feature (domain): `data/order/`, `data/backup/`,
  `ui/home/`, `ui/analytics/`, `ui/vault/`, `ui/settings/`. Pull
  business logic out of Composables into `ViewModel`s and
  repositories.

### P3-2. Repository layer
- Right now the `ViewModel` calls `dao.*` directly. Add a
  repository layer (`FinanceRepository`) so:
  - IO dispatcher is consistent.
  - You can add a remote sync source later (Firebase, Supabase,
    your own backend) without touching ViewModels.
  - Unit tests become trivial (fake the repo).

### P3-3. Multi-device sync beyond Google Drive
- Drive AppData is a one-shot JSON-in/-out backup, not real-time
  sync. At scale users expect phone+tablet sync. Options:
  1. **Firebase Firestore + Auth** (fastest path, full Google
     ecosystem, handles offline nicely).
  2. **Supabase** (Postgres, open-source, good RLS).
  3. **Self-hosted sync server** over WebSockets (e.g., using
     Ktor + kotlinx.serialization).
- Whichever you pick, add an `etag`/`lastModified` conflict
  resolution policy now — you don't want to lose data when two
  devices edit the same transaction.

### P3-4. End-to-end encrypted sync
- Finance data is some of the most sensitive data a user owns.
  If you ever build cloud sync, encrypt payloads client-side
  with a key derived from a user-held secret (e.g., an SRP
  password) before uploading. Never see plaintext on the server.

### P3-5. Certificate pinning
- With real users and real money on the line, pin the Google
  Drive certs (or your own backend) via
  `network_security_config.xml` `<pin-set>` to defeat
  DNS/CA-compromise MITM.

### P3-6. App startup time
- Profile with Macrobenchmark. Suspect: Room database build with
  no pre-population, `combine(coreFlow, assoc, prefs, auth)` on
  the main thread, Compose material-icons-extended pulling in
  every icon at dex load. Shrink icons, move the combine onto
  `viewModelScope.launch(Dispatchers.Default)`, use Baseline
  Profiles.

### P3-7. Deep links & App Links
- Register `https://ledgekit.app/open?tx=...` / wallet/... URLs
  so transaction links from notifications/emails open the right
  screen. Set up `assetlinks.json` for App Links.

### P3-8. Feature flags & remote config
- Before rolling out major UI changes or OrderVault scrapers (the
  food sites change HTML every week!), ship Firebase Remote
  Config or a lightweight JSON flag endpoint so you can disable a
  broken scraper without a Play release.

### P3-9. Play policy compliance
- Accessibility: don't use `REQUEST_INSTALL_PACKAGES` or `QUERY_ALL_PACKAGES`.
- Data safety form: document that financial data stays on device
  (and is only uploaded to Google Drive with the user's OAuth
  consent).
- Delete-data-on-account-deletion compliance if you add
  server-side accounts.
- Target a `dataSharing` disclosure in Play Console before May
  2027 deadline.

---

## Files added / changed in this patch

**New:**
- `app/src/main/java/com/ledgekit/app/LedgeKitApplication.kt`
- `app/src/main/java/com/ledgekit/app/data/Money.kt`
- `app/src/main/java/com/ledgekit/app/data/AppLogger.kt`
- `app/src/main/java/com/ledgekit/app/data/CrashReporter.kt`
- `app/src/main/res/xml/network_security_config.xml`
- `app/src/main/res/xml/backup_rules.xml`
- `app/src/main/res/xml/data_extraction_rules.xml`
- `app/src/test/java/com/ledgekit/app/data/MoneyTest.kt`

**Modified:**
- `app/src/main/java/com/ledgekit/app/data/Entities.kt` (14 indexes)
- `app/src/main/java/com/ledgekit/app/data/AppDao.kt` (Paging 3 + SQL aggregates + range flows)
- `app/src/main/java/com/ledgekit/app/data/AppDatabase.kt` (version 5, MIGRATION_4_5, exportSchema=true)
- `app/src/main/java/com/ledgekit/app/viewmodel/FinanceViewModel.kt` (Money sanitize on all writes, cached balance/category maps)
- `app/src/main/java/com/ledgekit/app/ui/components/Charts.kt` (delegates to Money.format)
- `app/src/main/java/com/ledgekit/app/ui/screens/OrderVaultScreen.kt` (WebView hardening, JS origin allow-list, WebView destroy)
- `app/src/main/AndroidManifest.xml` (Application class, network security config, proper backup rules)
- `app/build.gradle.kts` (version 59 / 3.3.0, R8 + shrink, lint, paging + test deps)
- `app/proguard-rules.pro` (keep rules + log stripping)
- `gradle.properties` (parallel + build cache)
- `.github/workflows/build-apk.yml` (tests + lint + release APK + AAB)

---

## Suggested next 5 moves (in order)

1. **Commit the Gradle wrapper** (`gradle wrapper --gradle-version 8.7`)
   and verify `./gradlew assembleRelease testDebugUnitTest lintDebug`
   builds green locally. Fix any R8 / obfuscation issues the smoke
   test uncovers.
2. **Move `OrderVaultStore` to a Room table** (`vault_orders` entity +
   DAO) and delete the SharedPreferences JSON blob path. That alone
   removes the biggest "this will crash at scale" landmine.
3. **Port FinanceViewModel + Home/Analytics/Transactions screens to
   SQL aggregates + Paging 3** so the app doesn't load every
   transaction into memory just to show the dashboard.
4. **Integrate Jetpack Security + SQLCipher** to make the "encrypted
   local storage" promise real. Tie unlock to the biometric prompt
   via `CryptoObject`.
5. **Add Firebase Crashlytics + Analytics**, ship v3.3.0 to Play
   Internal Testing, and iterate from real-device telemetry before
   opening to public beta.
