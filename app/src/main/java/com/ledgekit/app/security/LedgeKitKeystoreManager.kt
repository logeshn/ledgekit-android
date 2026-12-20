package com.ledgekit.app.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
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
    private const val BIOMETRIC_KEY_ALIAS = "ledgekit_biometric_auth_key_v1"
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
    fun getOrCreateDatabasePassphrase(
        context: Context,
        canRegenerateIfCorrupt: Boolean = false
    ): String {
        synchronized(LOCK) {
            val prefs = context.applicationContext.getSharedPreferences(VAULT_PREFS, Context.MODE_PRIVATE)
            val savedCt = prefs.getString(KEY_WRAPPED_DB_PASS_CT, null)
            val savedIv = prefs.getString(KEY_WRAPPED_DB_PASS_IV, null)
            if (!savedCt.isNullOrBlank() && !savedIv.isNullOrBlank()) {
                val unwrapped = runCatching {
                    unwrapBytes(
                        Base64.decode(savedIv, Base64.NO_WRAP),
                        Base64.decode(savedCt, Base64.NO_WRAP)
                    )
                }
                if (unwrapped.isSuccess) {
                    return String(unwrapped.getOrThrow(), Charsets.UTF_8)
                }
                if (!canRegenerateIfCorrupt) {
                    throw unwrapped.exceptionOrNull()
                        ?: IllegalStateException("Unable to unwrap SQLCipher database passphrase.")
                }
                // DB is missing or still plaintext — safe to recreate Keystore master key & passphrase
                runCatching {
                    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                    if (ks.containsAlias(MASTER_KEY_ALIAS)) ks.deleteEntry(MASTER_KEY_ALIAS)
                }
                prefs.edit().remove(KEY_WRAPPED_DB_PASS_IV).remove(KEY_WRAPPED_DB_PASS_CT).commit()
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

    private fun getOrCreateBiometricAuthKey(forceRecreate: Boolean = false): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate && ks.containsAlias(BIOMETRIC_KEY_ALIAS)) {
            ks.deleteEntry(BIOMETRIC_KEY_ALIAS)
        }
        val existing = ks.getKey(BIOMETRIC_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            BIOMETRIC_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        keyGen.init(builder.build())
        return keyGen.generateKey()
    }

    /**
     * Creates an initialized AES-256-GCM Cipher backed by a dedicated user-auth-bound
     * Android Keystore key for BiometricPrompt.CryptoObject, regenerating the key
     * cleanly if biometric enrollment changed, or returning null if unavailable.
     */
    fun createBiometricCryptoCipher(): Cipher? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateBiometricAuthKey())
        } catch (_: KeyPermanentlyInvalidatedException) {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateBiometricAuthKey(forceRecreate = true))
        }
        cipher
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

    private val RECEIPT_MAGIC = "LKRCPT1".toByteArray(Charsets.US_ASCII)

    fun encryptReceiptBytes(plain: ByteArray): ByteArray {
        val (iv, ct) = wrapBytes(plain)
        val out = ByteArray(RECEIPT_MAGIC.size + 1 + iv.size + ct.size)
        var pos = 0
        System.arraycopy(RECEIPT_MAGIC, 0, out, pos, RECEIPT_MAGIC.size)
        pos += RECEIPT_MAGIC.size
        out[pos++] = iv.size.toByte()
        System.arraycopy(iv, 0, out, pos, iv.size)
        pos += iv.size
        System.arraycopy(ct, 0, out, pos, ct.size)
        return out
    }

    fun decryptReceiptBytesIfEncrypted(raw: ByteArray): ByteArray {
        if (raw.size <= RECEIPT_MAGIC.size + 2) return raw
        for (i in RECEIPT_MAGIC.indices) {
            if (raw[i] != RECEIPT_MAGIC[i]) return raw
        }
        val ivLen = raw[RECEIPT_MAGIC.size].toInt() and 0xFF
        val headerLen = RECEIPT_MAGIC.size + 1 + ivLen
        if (ivLen <= 0 || raw.size <= headerLen) return raw
        val iv = raw.copyOfRange(RECEIPT_MAGIC.size + 1, headerLen)
        val ct = raw.copyOfRange(headerLen, raw.size)
        return unwrapBytes(iv, ct)
    }

    private const val PASSPHRASE_ENVELOPE_FORMAT = "ledgekit_passphrase_gcm_v1"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val PBKDF2_SALT_BYTES = 16

    fun isPassphraseEncryptedBackup(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == PASSPHRASE_ENVELOPE_FORMAT
        }.getOrDefault(false)
    }

    /**
     * Encrypts a JSON backup payload with a user-supplied passphrase (PBKDF2-HMAC-SHA256 + AES-256-GCM)
     * so cloud backups can be restored across different devices without relying on device-bound Keystore keys.
     */
    fun encryptBackupWithPassphrase(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(PBKDF2_SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = derivePassphraseKey(passphrase, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("format", PASSPHRASE_ENVELOPE_FORMAT)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iterations", PBKDF2_ITERATIONS)
            val encoder = java.util.Base64.getEncoder()
            put("salt", encoder.encodeToString(salt))
            put("iv", encoder.encodeToString(iv))
            put("ciphertext", encoder.encodeToString(ct))
        }.toString(2)
    }

    fun decryptBackupWithPassphrase(envelopeJson: String, passphrase: String): String {
        val obj = JSONObject(envelopeJson.trim())
        require(obj.optString("format") == PASSPHRASE_ENVELOPE_FORMAT) {
            "Not a passphrase-encrypted LedgeKit backup."
        }
        val iterations = obj.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 1_000_000)
        val decoder = java.util.Base64.getDecoder()
        val salt = decoder.decode(obj.getString("salt"))
        val iv = decoder.decode(obj.getString("iv"))
        val ct = decoder.decode(obj.getString("ciphertext"))
        val key = derivePassphraseKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun derivePassphraseKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
