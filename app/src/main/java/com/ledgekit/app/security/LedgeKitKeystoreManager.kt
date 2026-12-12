package com.ledgekit.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore key lifecycle manager for LedgeKit.
 *
 * Responsibilities:
 * 1. Maintains a non-extractable AES-256-GCM master key in AndroidKeyStore.
 * 2. Generates a cryptographically random 256-bit SQLCipher database passphrase,
 *    wraps it with the Keystore master key, and persists only the ciphertext + IV
 *    in private SharedPreferences (never hardcoded, never stored plaintext).
 * 3. Provides authenticated AES-256-GCM encryption/decryption for sensitive
 *    backup envelopes while remaining backward-compatible with plaintext v1-v4 JSON.
 * 4. Supplies a Keystore-backed [Cipher] suitable for BiometricPrompt.CryptoObject.
 */
object LedgeKitKeystoreManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "ledgekit_db_master_key_v1"
    private const val VAULT_PREFS = "ledgekit_keystore_vault"
    private const val KEY_WRAPPED_DB_PASS_CT = "wrapped_db_pass_ct_v1"
    private const val KEY_WRAPPED_DB_PASS_IV = "wrapped_db_pass_iv_v1"
    private const val GCM_TAG_BITS = 128
    private const val ENVELOPE_FORMAT = "ledgekit-aes256-gcm-v1"
    private val LOCK = Any()

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    /**
     * Returns the 64-character hex (256-bit) passphrase used to unlock SQLCipher.
     * Generated once on first run and wrapped under Android Keystore AES-256-GCM.
     */
    fun getOrCreateDatabasePassphrase(context: Context): String {
        synchronized(LOCK) {
            val prefs = context.applicationContext.getSharedPreferences(VAULT_PREFS, Context.MODE_PRIVATE)
            val savedCt = prefs.getString(KEY_WRAPPED_DB_PASS_CT, null)
            val savedIv = prefs.getString(KEY_WRAPPED_DB_PASS_IV, null)
            if (!savedCt.isNullOrBlank() && !savedIv.isNullOrBlank()) {
                val unwrapped = unwrapBytes(
                    Base64.decode(savedIv, Base64.NO_WRAP),
                    Base64.decode(savedCt, Base64.NO_WRAP)
                )
                return String(unwrapped, Charsets.UTF_8)
            }

            val rawEntropy = ByteArray(32)
            SecureRandom().nextBytes(rawEntropy)
            val hexPassphrase = rawEntropy.joinToString("") { "%02x".format(it) }
            val (iv, ct) = wrapBytes(hexPassphrase.toByteArray(Charsets.UTF_8))

            prefs.edit()
                .putString(KEY_WRAPPED_DB_PASS_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_WRAPPED_DB_PASS_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                .commit()
            return hexPassphrase
        }
    }

    /**
     * Encrypts a JSON backup payload with the device's Keystore AES-256-GCM key.
     * Useful for local shadow backups and device-bound encrypted exports.
     */
    fun encryptBackupEnvelope(plainJson: String): String {
        val (iv, ct) = wrapBytes(plainJson.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("format", ENVELOPE_FORMAT)
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(ct, Base64.NO_WRAP))
        }.toString(2)
    }

    /**
     * Transparently decrypts an encrypted backup envelope, or returns [raw] unchanged
     * if it is a standard plaintext v1-v4 JSON backup.
     */
    fun decryptBackupEnvelopeIfEncrypted(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return raw
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return raw
        if (obj.optString("format") != ENVELOPE_FORMAT) return raw
        val ivB64 = obj.optString("iv", "")
        val ctB64 = obj.optString("ciphertext", "")
        if (ivB64.isBlank() || ctB64.isBlank()) {
            throw IllegalArgumentException("Encrypted backup envelope is incomplete or corrupted.")
        }
        val plainBytes = unwrapBytes(
            Base64.decode(ivB64, Base64.NO_WRAP),
            Base64.decode(ctB64, Base64.NO_WRAP)
        )
        return String(plainBytes, Charsets.UTF_8)
    }

    /**
     * Encrypts a short/medium string (such as a SharedPreferences JSON payload or email)
     * into a compact `lk_enc_v1:<iv_b64>:<ct_b64>` envelope backed by Android Keystore.
     */
    fun encryptStringCompact(plain: String): String {
        val (iv, ct) = wrapBytes(plain.toByteArray(Charsets.UTF_8))
        return SecurePrefsHelper.formatEnvelope(
            Base64.encodeToString(iv, Base64.NO_WRAP),
            Base64.encodeToString(ct, Base64.NO_WRAP)
        )
    }

    /**
     * Decrypts a compact `lk_enc_v1:<iv_b64>:<ct_b64>` envelope, or returns [raw]
     * unchanged if it is legacy plaintext.
     */
    fun decryptStringCompactIfEncrypted(raw: String): String {
        if (!SecurePrefsHelper.isEncryptedEnvelope(raw)) return raw
        val (ivB64, ctB64) = SecurePrefsHelper.parseEnvelopeParts(raw)
            ?: throw IllegalArgumentException("Malformed encrypted preference envelope.")
        val plainBytes = unwrapBytes(
            Base64.decode(ivB64, Base64.NO_WRAP),
            Base64.decode(ctB64, Base64.NO_WRAP)
        )
        return String(plainBytes, Charsets.UTF_8)
    }

    /**
     * Creates an initialized AES-256-GCM Cipher backed by Android Keystore for
     * BiometricPrompt.CryptoObject, or returns null if unavailable on this device.
     */
    fun createBiometricCryptoCipher(): Cipher? = runCatching {
        val key = getOrCreateMasterKey()
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
    }.getOrNull()

    private fun wrapBytes(plain: ByteArray): Pair<ByteArray, ByteArray> {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ct = cipher.doFinal(plain)
        return cipher.iv to ct
    }

    private fun unwrapBytes(iv: ByteArray, ct: ByteArray): ByteArray {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }
}
