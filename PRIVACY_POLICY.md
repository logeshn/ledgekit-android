# LedgeKit Privacy Policy

**Effective Date:** December 2026

LedgeKit ("the App") is a local-first personal and business expense tracker. Your financial data belongs to you and stays on your device.

## 1. Data Storage & Encryption
- **On-Device Storage:** All wallets, transactions, budgets, goals, recurring bills, split bills, mileage logs, weight entries, and OrderVault records are stored locally on your device in an encrypted SQLite database (SQLCipher, wrapped by Android Keystore AES-256-GCM).
- **No LedgeKit Servers:** LedgeKit does not operate any backend servers and does not collect, sell, or transmit your financial records to the developer or third parties.

## 2. Optional Google Drive Backup
- If you explicitly sign in with Google to enable cloud backup, LedgeKit requests only the `email`, `profile`, and `drive.appdata` scopes.
- Backups are stored strictly inside your own Google Drive hidden `appDataFolder`, which is isolated to your Google account. You can revoke access or delete backups at any time from your Google Account settings.

## 3. Optional Accessibility Service (Swiggy Order Capture)
- LedgeKit offers an **optional** Android Accessibility Service (`SwiggyAccessibilityService`) that is disabled by default and requires explicit in-app disclosure consent and manual activation in Android Settings.
- When enabled, it is strictly scoped to `in.swiggy.android` solely to read order history rows (merchant name, order amount, date, and items) for local expense logging in OrderVault.
- It does **not** capture passwords, payment card details, OTPs, or content from any other app, and never transmits captured data off your device.

## 4. On-Device Camera & Odometer OCR
- When you scan an odometer photo in the Mileage Calculator, text recognition runs on-device using Google Play Services ML Kit. Temporary capture images are stored in app cache and are not uploaded to any server.

## 5. Split Bill Share Links
- Shared split-bill links encode the group summary directly inside the URL fragment (`#...`). The static viewer page (`docs/split.html`) decodes the link locally in your browser without sending data to a server.

## 6. Contact
For privacy questions or data inquiries, open an issue on the [LedgeKit GitHub repository](https://github.com/logeshn/ledgekit-android/issues).

### Contacts Permission (`READ_CONTACTS`)
- **Purpose**: Optional contact picker when adding a person in Debt Manager (name and phone number auto-fill).
- **Data Handling**: Accessed strictly on-device only when you explicitly tap "Pick from Contacts". Contact data is never uploaded to any third-party server; selected debt entries are stored locally in encrypted storage and synced only to your private Google Drive `appDataFolder` if you enable Drive backup.
