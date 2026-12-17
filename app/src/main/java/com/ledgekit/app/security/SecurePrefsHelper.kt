package com.ledgekit.app.security

import android.content.SharedPreferences

/**
 * Transparent AES-256-GCM encryption layer for secondary SharedPreferences stores
 * (SplitBillsStore, RecurringBillsStore, MileageStore, WeightTrackerStore, GoogleDriveAuthManager).
 *
 * Uses [LedgeKitKeystoreManager] (Android Keystore AES-256-GCM) with:
 * - Automatic backward compatibility: existing plaintext entries are read seamlessly
 *   and re-encrypted on the next write (zero data loss on upgrade).
 * - Safe fallback: if Android Keystore is unavailable in a restricted environment,
 *   writes fall back to plaintext rather than crashing the app.
 */
object SecurePrefsHelper {
    const val ENVELOPE_PREFIX = "lk_enc_v1:"

    fun isEncryptedEnvelope(raw: String?): Boolean =
        !raw.isNullOrEmpty() && raw.startsWith(ENVELOPE_PREFIX)

    /**
     * Parses a compact encrypted envelope (`lk_enc_v1:<iv_b64>:<ct_b64>`) into
     * `(ivBase64, ctBase64)`, or returns null if malformed.
     */
    fun parseEnvelopeParts(raw: String): Pair<String, String>? {
        if (!raw.startsWith(ENVELOPE_PREFIX)) return null
        val rest = raw.substring(ENVELOPE_PREFIX.length)
        val sep = rest.indexOf(':')
        if (sep <= 0 || sep >= rest.length - 1) return null
        val ivB64 = rest.substring(0, sep)
        val ctB64 = rest.substring(sep + 1)
        if (ivB64.isBlank() || ctB64.isBlank() || ctB64.contains(':')) return null
        return ivB64 to ctB64
    }

    fun formatEnvelope(ivBase64: String, ctBase64: String): String =
        "$ENVELOPE_PREFIX$ivBase64:$ctBase64"

    fun encryptForPrefs(plain: String): String =
        runCatching { LedgeKitKeystoreManager.encryptStringCompact(plain) }
            .getOrDefault(plain)

    fun decryptFromPrefs(raw: String?): String? {
        if (raw == null) return null
        if (!isEncryptedEnvelope(raw)) return raw
        return runCatching { LedgeKitKeystoreManager.decryptStringCompactIfEncrypted(raw) }
            .getOrNull()
    }

    fun getString(prefs: SharedPreferences, key: String, defaultValue: String? = null): String? {
        val raw = prefs.getString(key, null) ?: return defaultValue
        return decryptFromPrefs(raw) ?: defaultValue
    }

    /**
     * Fail-closed encryption for sensitive secrets (e.g. Drive backup passphrase).
     * Never falls back to plaintext if Android Keystore is unavailable.
     */
    fun encryptSecretForPrefs(plain: String): String =
        LedgeKitKeystoreManager.encryptStringCompact(plain)

    fun putSecretString(
        prefs: SharedPreferences,
        key: String,
        value: String,
        encryptor: (String) -> String = ::encryptSecretForPrefs
    ) {
        val encrypted = encryptor(value)
        check(isEncryptedEnvelope(encrypted)) {
            "Refusing to store sensitive secret without Keystore encryption."
        }
        check(prefs.edit().putString(key, encrypted).commit()) {
            "Failed to persist encrypted secret to preferences."
        }
    }

    fun putString(prefs: SharedPreferences, key: String, value: String) {
        prefs.edit().putString(key, encryptForPrefs(value)).apply()
    }

    fun putStrings(prefs: SharedPreferences, entries: Map<String, String>) {
        val editor = prefs.edit()
        for ((k, v) in entries) {
            editor.putString(k, encryptForPrefs(v))
        }
        editor.apply()
    }
}
