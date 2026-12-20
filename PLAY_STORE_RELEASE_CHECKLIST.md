# LedgeKit Play Store Release Sign-Off Checklist

## 1. Privacy Policy URL (Published via GitHub Pages)
- **Live URL:** `https://logeshn.github.io/ledgekit-android/privacy.html`
- **Source:** `docs/privacy.html` (synced with `PRIVACY_POLICY.md`)

## 2. Google Play Console — Data Safety Declaration
| Question | Recommended Answer | Rationale |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** (or **Email address / Name** only if you declare optional Google Sign-In for Drive AppData backup; **Not shared** with third parties) | All financial data is stored 100% locally in SQLCipher-encrypted Room DB; optional backups write strictly to the user's own `drive.appdata` folder. |
| Is all of the user data collected by your app encrypted in transit? | **Yes** (HTTPS-only via `network_security_config.xml`) | Cleartext traffic is disabled globally. |
| Do you provide a way for users to request that their data is deleted? | **Yes** (in-app local reset + Google Account Drive AppData revocation) | No developer backend stores user data. |

## 3. Google Play Console — Accessibility API (`play` vs. `direct` Flavor)
- **Play Store AAB (`play` flavor — `bundlePlayRelease`):** Excludes `SwiggyAccessibilityService`, `BIND_ACCESSIBILITY_SERVICE`, and `<queries>` for `in.swiggy.android` at manifest merge time (`BuildConfig.ENABLE_SWIGGY_ACCESSIBILITY = false`). **No Play Console Accessibility API declaration is required** when uploading `LedgeKit-Release-AAB`.
- **Direct APK (`direct` flavor — `assembleDirectRelease`):** Includes the opt-in `SwiggyAccessibilityService` (declared exclusively in `app/src/direct/AndroidManifest.xml`) with prominent in-app disclosure inside `OrderVaultSwiggyCaptureDialog` before redirecting to Android Accessibility Settings.

## 4. Real-Device Release APK/AAB Smoke-Test (5 Minutes)
1. **Upgrade Test:** Install the latest signed release APK/AAB over an existing `v3.14.0` (Room v9 plaintext) or `v4.0.x` / `v6.0.x` (SQLCipher Room v10–v12) install and verify all wallets, transactions, budgets, goals, and OrderVault records migrate cleanly to Room v13 (`*_paise` exact integers). *(Automated coverage: `Migration9To10`, `Migration10To11`, `Migration11To12`, `Migration12To13`, and `SqlCipherMigration` instrumented tests.)*
2. **OrderVault JS Bridge:** Open OrderVault → Capture → Zomato/Swiggy/Zepto → verify WebView login, Fetch App, Fetch All Apps, and Ledger Sync.
3. **Google Drive Backup & Restore:** Sign in with Google → Backup (with optional passphrase) → Restore and verify transaction count matches.
4. **Biometric Lock & Screen Lock Fallback:** Enable Fingerprint Lock in Settings → background > 45s → reopen, verify `BiometricPrompt.CryptoObject` unlock, and verify **"Use Screen Lock"** opens PIN/pattern/password directly on Android 11+.
5. **Odometer OCR:** Open Mileage Calculator → Scan Odometer → confirm ML Kit text recognition reads mileage accurately.

- [x] `READ_CONTACTS` disclosure: Documented in `PRIVACY_POLICY.md` (optional Debt Manager contact picker; strictly on-device, never uploaded to third-party servers).
