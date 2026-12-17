package com.ledgekit.app.security

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SecurePrefsFailClosedTest {

    private class InMemorySharedPreferences : SharedPreferences {
        val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = this
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = this
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = this
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = this
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { data.clear() }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                for ((k, v) in pending) {
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }

    @Test
    fun putSecretString_persistsEncryptedEnvelopeWhenEncryptorSucceeds() {
        val prefs = InMemorySharedPreferences()
        val envelope = SecurePrefsHelper.formatEnvelope("aXYxMjM=", "Y3QxMjM=")
        SecurePrefsHelper.putSecretString(prefs, "drive_backup_passphrase", "my-secret-pass") { envelope }
        assertEquals(envelope, prefs.getString("drive_backup_passphrase", null))
    }

    @Test
    fun putSecretString_failsClosedAndNeverWritesPlaintextOnEncryptorError() {
        val prefs = InMemorySharedPreferences()
        assertThrows(IllegalStateException::class.java) {
            SecurePrefsHelper.putSecretString(prefs, "drive_backup_passphrase", "my-secret-pass") {
                throw IllegalStateException("Keystore unavailable")
            }
        }
        assertNull(prefs.getString("drive_backup_passphrase", null))
    }

    @Test
    fun putSecretString_rejectsUnencryptedOutputFromEncryptor() {
        val prefs = InMemorySharedPreferences()
        assertThrows(IllegalStateException::class.java) {
            SecurePrefsHelper.putSecretString(prefs, "drive_backup_passphrase", "my-secret-pass") { plain ->
                plain
            }
        }
        assertNull(prefs.getString("drive_backup_passphrase", null))
    }
}
