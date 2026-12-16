package com.ledgekit.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgekit.app.security.LedgeKitKeystoreManager
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Real-device / emulator instrumented verification for:
 * 1. Android Keystore passphrase wrapping and compact AES-256-GCM SharedPreferences envelopes.
 * 2. SQLCipher encrypted Room v10 database creation, at-rest encryption header verification,
 *    and synchronized double + *_paise ledger persistence.
 */
@RunWith(AndroidJUnit4::class)
class SqlCipherMigrationInstrumentedTest {

    private lateinit var context: Context
    private val testDbName = "ledgekit_instrumented_sqlcipher_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        System.loadLibrary("sqlcipher")
        cleanupTestDb()
    }

    @After
    fun tearDown() {
        cleanupTestDb()
    }

    private fun cleanupTestDb() {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            val f = context.getDatabasePath(testDbName + suffix)
            if (f.exists()) f.delete()
        }
    }

    @Test
    fun keystorePassphraseIsStableAndCompactPrefsEnvelopeRoundTrips() {
        val pass1 = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(context)
        val pass2 = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(context)
        assertEquals(64, pass1.length)
        assertEquals(pass1, pass2)

        val secretPayload = """[{"name":"Kulfi Shop","balance":12500.50}]"""
        val encrypted = LedgeKitKeystoreManager.encryptStringCompact(secretPayload)
        assertTrue(SecurePrefsHelper.isEncryptedEnvelope(encrypted))
        assertNotEquals(secretPayload, encrypted)
        assertEquals(secretPayload, LedgeKitKeystoreManager.decryptStringCompactIfEncrypted(encrypted))
    }

    @Test
    fun sqlCipherDatabaseEncryptsOnDiskAndPreservesSyncedPaiseRows() = runBlocking {
        val passphrase = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(context)
        val factory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8))

        val db = Room.databaseBuilder(context, AppDatabase::class.java, testDbName)
            .openHelperFactory(factory)
            .build()

        try {
            val repo = FinanceRepository(db)
            val walletId = repo.insertWalletSynced(
                WalletEntity(name = "Test UPI", initialBalance = 1000.25)
            )
            val catId = db.dao().insertCategory(
                CategoryEntity(name = "Food", iconKey = "restaurant", colorHex = 0xFFEF4444L)
            )
            repo.insertTransactionSynced(
                TransactionEntity(
                    walletId = walletId,
                    categoryId = catId,
                    title = "Filter Coffee",
                    amount = 45.50,
                    type = TxType.EXPENSE,
                    dateMillis = System.currentTimeMillis(),
                    isPaid = true
                )
            )

            val wallets = db.dao().getWalletsOnce()
            val txs = db.dao().getTransactionsOnce()
            assertEquals(1, wallets.size)
            assertEquals(100_025L, wallets.first().initialBalancePaise)
            assertEquals(1, txs.size)
            assertEquals(4_550L, txs.first().amountPaise)
        } finally {
            db.close()
        }

        // Verify the on-disk database file is encrypted (must NOT have plaintext SQLite header)
        val dbFile: File = context.getDatabasePath(testDbName)
        assertTrue("Expected encrypted DB file to exist", dbFile.exists() && dbFile.length() > 16L)
        val header = ByteArray(16)
        dbFile.inputStream().use { it.read(header) }
        val plaintextMagic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        assertFalse("Encrypted SQLCipher DB must not start with plaintext SQLite header", header.contentEquals(plaintextMagic))
    }

    @Test
    fun plaintextDatabaseMigratesToSqlCipherWithoutCantOpenError() {
        val plainDbFile = context.getDatabasePath("ledgekit_plain_migration_test.db")
        listOf("", "-wal", "-shm", "-journal", ".sqlcipher_tmp", ".pre_encrypt_bak").forEach { suffix ->
            val f = File(plainDbFile.parentFile, plainDbFile.name + suffix)
            if (f.exists()) f.delete()
        }
        try {
            val plainDb = SQLiteDatabase.openOrCreateDatabase(plainDbFile.absolutePath, "", null, null)
            try {
                plainDb.execSQL("CREATE TABLE sample_ledger (id INTEGER PRIMARY KEY, note TEXT NOT NULL)")
                plainDb.execSQL("INSERT INTO sample_ledger (id, note) VALUES (1, 'Kulfi Sales')")
                plainDb.version = 13
            } finally {
                plainDb.close()
            }

            val passphrase = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(context)
            AppDatabase.migratePlaintextFileToSqlCipher(plainDbFile, passphrase)

            val header = ByteArray(16)
            plainDbFile.inputStream().use { it.read(header) }
            val plaintextMagic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            assertFalse("Migrated DB must be encrypted on disk", header.contentEquals(plaintextMagic))

            val encDb = SQLiteDatabase.openDatabase(
                plainDbFile.absolutePath,
                passphrase,
                null,
                SQLiteDatabase.OPEN_READONLY,
                null,
                null
            )
            try {
                assertEquals(13, encDb.version)
                val note = encDb.rawQuery("SELECT note FROM sample_ledger WHERE id = 1", null).use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
                assertEquals("Kulfi Sales", note)
            } finally {
                encDb.close()
            }
        } finally {
            listOf("", "-wal", "-shm", "-journal", ".sqlcipher_tmp", ".pre_encrypt_bak").forEach { suffix ->
                val f = File(plainDbFile.parentFile, plainDbFile.name + suffix)
                if (f.exists()) f.delete()
            }
        }
    }
}
