# Security Policy

## Reporting a Vulnerability
Please do **not** open a public GitHub issue for security vulnerabilities (such as encryption flaws, backup/deep-link injection, or credential exposure).

Instead, report security issues privately using GitHub Security Advisories (**Security → Advisories → Report a vulnerability**) on `logeshn/ledgekit-android`, including:
- Affected app version (`versionName` / `versionCode`) and Android OS version
- Steps to reproduce or proof-of-concept
- Potential impact

## Security Architecture Highlights
- **At-Rest Database Encryption:** Room SQLite database (`v13`, paise-only) encrypted with SQLCipher (`4.21.0`) using a 256-bit key wrapped by Android Keystore AES-256-GCM (`LedgeKitKeystoreManager`).
- **Biometric & Screen Lock Protection:** `BiometricPrompt.CryptoObject` verification for strong biometrics with direct `DEVICE_CREDENTIAL` fallback on Android 11+ (`BiometricAuthHelper`) and configurable `FLAG_SECURE`.
- **Network Security:** Strict HTTPS-only `network_security_config.xml` (`cleartextTrafficPermitted="false"`, system CAs only, no user-CA overrides).
- **Deep Link & Backup Validation:** Bounded payload sizes on `ledgekit://split?d=...` deep links, SHA-256 integrity checks on JSON backups, optional portable passphrase encryption, and pre-restore local rollback snapshots.
- **Release Hardening:** R8 code shrinking + obfuscation (`isMinifyEnabled = true`, `isDebuggable = false`), release `android.util.Log` stripping, strict `direct`/`play` manifest isolation for `SwiggyAccessibilityService`, and fail-closed signing gate on tagged releases.
