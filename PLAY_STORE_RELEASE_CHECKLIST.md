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

## 3. Google Play Console — Accessibility API Declaration (`SwiggyAccessibilityService`)
- **Is your app an accessibility tool?** No (opt-in companion utility for personal expense capture).
- **Prominent Disclosure & Consent:** Shown in-app inside `OrderVaultSwiggyCaptureDialog` before redirecting to Android Accessibility Settings.
- **Exact Scope:** Restricted exclusively to `in.swiggy.android` via `app/src/main/res/xml/swiggy_accessibility_service.xml`. Reads visible order history cards (merchant, amount, date, items) only during an active user-initiated capture session.
- **Demo Video Script (for Play Review, ~45 seconds):**
  1. Open LedgeKit → **OrderVault** → **Swiggy App Capture**.
  2. Show the prominent disclosure dialog explaining what data is read and that all data stays on-device.
  3. Tap **Enable in Settings**, toggle **LedgeKit Swiggy Order Capture**, return to LedgeKit, tap **Start Capture**, scroll Swiggy order history, and show captured orders appearing locally in OrderVault.

## 4. Real-Device Release APK Smoke-Test (5 Minutes)
1. **Upgrade Test:** Install the latest signed release APK over an existing `v3.14.0` (Room v9 plaintext) or `v4.0.x` / `v6.0.x` (SQLCipher Room v10–v12) install and verify all wallets, transactions, budgets, goals, and OrderVault records migrate cleanly to Room v13 (`*_paise` exact integers). *(Automated coverage: `Migration10To11InstrumentedTest`, `Migration11To12InstrumentedTest`, `Migration12To13InstrumentedTest`.)*
2. **OrderVault JS Bridge:** Open OrderVault → Capture → Zomato/Swiggy/Zepto → verify WebView login, Fetch All, and Ledger Sync.
3. **Google Drive Backup & Restore:** Sign in with Google → Backup (with optional passphrase) → Restore and verify transaction count matches.
4. **Biometric Lock:** Enable Fingerprint Lock in Settings → background > 45s → reopen and verify `BiometricPrompt.CryptoObject` unlock.
5. **Odometer OCR:** Open Mileage Calculator → Scan Odometer → confirm ML Kit text recognition reads mileage accurately.
