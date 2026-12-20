package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.LedgeKitKeystoreManager
import com.ledgekit.app.security.SecurePrefsHelper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class GoogleUserSession(
    val email: String,
    val displayName: String,
    val accessToken: String
)

class DriveUnauthorizedException(message: String) : IllegalStateException(message)

object GoogleDriveAuthManager {
    private const val PREFS_NAME = "ledgekit_auth_prefs"
    private const val KEY_EMAIL = "user_email"
    private const val KEY_NAME = "user_name"
    private const val KEY_LAST_SYNC = "last_drive_sync"
    private const val KEY_BACKUP_PASSPHRASE = "drive_backup_passphrase"
    private const val BACKUP_FILENAME = "ledgekit-backup.json"
    private const val MAX_RETRY_ATTEMPTS = 3
    private const val BASE_BACKOFF_MS = 600L

    // Scopes: verified email + profile + private Drive appDataFolder (strictly isolated to this Google account)
    val REQUIRED_SCOPES: List<Scope> = listOf(
        Scope("email"),
        Scope("profile"),
        Scope("https://www.googleapis.com/auth/drive.appdata")
    )

    val GMAIL_READONLY_SCOPE: Scope = Scope("https://www.googleapis.com/auth/gmail.readonly")

    fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(REQUIRED_SCOPES)
            .build()
    }

    /**
     * Incremental read-only Gmail authorization requested ONLY when the user taps "Scan Gmail".
     * Normal Drive backup sign-in never requests Gmail access.
     */
    fun buildGmailAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("email"), GMAIL_READONLY_SCOPE))
            .build()
    }

    fun getAuthorizationClient(context: Context) = Identity.getAuthorizationClient(context)

    fun saveSignedInUser(context: Context, email: String, name: String) {
        SecurePrefsHelper.putStrings(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
            mapOf(KEY_EMAIL to email, KEY_NAME to name)
        )
    }

    fun getSavedEmail(context: Context): String? =
        SecurePrefsHelper.getString(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), KEY_EMAIL, null)

    fun getSavedName(context: Context): String? =
        SecurePrefsHelper.getString(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), KEY_NAME, null)

    fun saveLastSyncTime(context: Context, millis: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_SYNC, millis)
            .apply()
    }

    fun getLastSyncTime(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getLong(KEY_LAST_SYNC, 0L)

    fun saveBackupPassphrase(context: Context, passphrase: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = passphrase.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_BACKUP_PASSPHRASE).apply()
        } else {
            require(trimmed.length >= 6) { "Backup passphrase must be at least 6 characters." }
            SecurePrefsHelper.putSecretString(prefs, KEY_BACKUP_PASSPHRASE, trimmed)
        }
    }

    fun getBackupPassphrase(context: Context): String? =
        SecurePrefsHelper.getString(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
            KEY_BACKUP_PASSPHRASE,
            null
        )?.takeIf { it.length >= 6 }

    fun hasBackupPassphrase(context: Context): Boolean = !getBackupPassphrase(context).isNullOrBlank()

    fun prepareUploadPayload(context: Context, plainJson: String): String {
        val passphrase = getBackupPassphrase(context)
        return if (!passphrase.isNullOrBlank()) {
            LedgeKitKeystoreManager.encryptBackupWithPassphrase(plainJson, passphrase)
        } else {
            plainJson
        }
    }

    fun unwrapDownloadedPayload(context: Context, rawPayload: String): String {
        if (!LedgeKitKeystoreManager.isPassphraseEncryptedBackup(rawPayload)) {
            return rawPayload
        }
        val passphrase = getBackupPassphrase(context)
            ?: throw IllegalStateException(
                "This Google Drive backup is passphrase-encrypted. Enter your Backup Passphrase in Settings → Cloud Backup first, then tap Restore Drive."
            )
        return runCatching {
            LedgeKitKeystoreManager.decryptBackupWithPassphrase(rawPayload, passphrase)
        }.getOrElse {
            throw IllegalStateException("Incorrect backup passphrase or corrupted Drive backup.")
        }
    }

    fun clearSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .remove(KEY_LAST_SYNC)
            .remove(KEY_BACKUP_PASSPHRASE)
            .apply()
    }

    private data class HttpResult(val code: Int, val body: String)

    /**
     * Executes an HTTP request with bounded exponential backoff on transient failures
     * (IOException, HTTP 429, HTTP 5xx), deterministic connection cleanup, and explicit
     * HTTP 401 detection via [DriveUnauthorizedException].
     */
    private suspend fun executeWithRetry(
        label: String,
        requestBlock: () -> HttpResult
    ): HttpResult {
        var lastError: Throwable? = null
        for (attempt in 1..MAX_RETRY_ATTEMPTS) {
            try {
                val res = requestBlock()
                if (res.code == 401) {
                    throw DriveUnauthorizedException("$label failed (HTTP 401): Google session expired. Please sign in again.")
                }
                val isRetryableStatus = res.code == 429 || res.code in 500..599
                if (!isRetryableStatus || attempt == MAX_RETRY_ATTEMPTS) {
                    return res
                }
            } catch (e: DriveUnauthorizedException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (attempt == MAX_RETRY_ATTEMPTS) {
                    throw IllegalStateException("$label failed after $MAX_RETRY_ATTEMPTS attempts: ${e.message}", e)
                }
            }
            delay(BASE_BACKOFF_MS * (1L shl (attempt - 1)))
        }
        throw IllegalStateException("$label failed: ${lastError?.message ?: "Unknown network error"}", lastError)
    }

    // Fetch verified email & display name from Google UserInfo endpoint
    suspend fun fetchUserProfile(accessToken: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val res = executeWithRetry("Google profile fetch") {
            val url = URL("https://www.googleapis.com/oauth2/v3/userinfo")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $accessToken")
                connectTimeout = 15000
                readTimeout = 15000
            }
            try {
                val code = conn.responseCode
                HttpResult(code, readResponse(conn, code in 200..299))
            } finally {
                conn.disconnect()
            }
        }
        if (res.code !in 200..299) {
            throw IllegalStateException("Google profile fetch failed (HTTP ${res.code})")
        }
        val json = JSONObject(res.body)
        val email = json.optString("email", "").trim()
        if (email.isBlank()) {
            throw IllegalStateException("Email is mandatory. Please sign in with a valid Google account.")
        }
        val name = json.optString("name", email.substringBefore("@"))
        Pair(email, name)
    }

    data class DriveBackupFile(
        val id: String,
        val modifiedTime: String?,
        val headRevisionId: String?
    )

    data class DriveBackupDownload(
        val file: DriveBackupFile,
        val content: String
    )

    class DriveRevisionConflictException(message: String) : IllegalStateException(message)

    private suspend fun listBackupFiles(accessToken: String): List<DriveBackupFile> = withContext(Dispatchers.IO) {
        val res = executeWithRetry("Drive list") {
            val queryUrl = URL(
                "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder" +
                    "&q=name%3D%27$BACKUP_FILENAME%27" +
                    "&orderBy=modifiedTime%20desc&pageSize=100" +
                    "&fields=files(id,name,modifiedTime,headRevisionId)"
            )
            val conn = (queryUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $accessToken")
                connectTimeout = 15000
                readTimeout = 15000
            }
            try {
                val code = conn.responseCode
                HttpResult(code, readResponse(conn, code in 200..299))
            } finally {
                conn.disconnect()
            }
        }
        if (res.code !in 200..299) {
            throw IllegalStateException("Drive list failed (HTTP ${res.code}): ${res.body}")
        }
        val files = JSONObject(res.body).optJSONArray("files") ?: return@withContext emptyList()
        val out = mutableListOf<DriveBackupFile>()
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            out.add(
                DriveBackupFile(
                    id = f.getString("id"),
                    modifiedTime = f.optString("modifiedTime").takeIf { it.isNotBlank() },
                    headRevisionId = f.optString("headRevisionId").takeIf { it.isNotBlank() }
                )
            )
        }
        out
    }

    private suspend fun findBackupFile(accessToken: String): DriveBackupFile? = listBackupFiles(accessToken).firstOrNull()

    private suspend fun findBackupFileId(accessToken: String): String? = findBackupFile(accessToken)?.id

    // Uploads or updates ledgekit-backup.json strictly inside the signed-in user's Google Drive appDataFolder
    suspend fun uploadBackupToDrive(
        accessToken: String,
        jsonContent: String,
        expectedRevisionId: String? = null,
        expectedModifiedTime: String? = null
    ): Unit = withContext(Dispatchers.IO) {
        val existing = findBackupFile(accessToken)
        val existingId = existing?.id
        if (existing != null && existingId != null) {
            val revMismatch = !expectedRevisionId.isNullOrBlank() &&
                !existing.headRevisionId.isNullOrBlank() &&
                existing.headRevisionId != expectedRevisionId
            val modMismatch = expectedRevisionId.isNullOrBlank() &&
                !expectedModifiedTime.isNullOrBlank() &&
                !existing.modifiedTime.isNullOrBlank() &&
                existing.modifiedTime != expectedModifiedTime
            if (revMismatch || modMismatch) {
                throw DriveRevisionConflictException("Remote Drive backup changed mid-sync")
            }
            val res = executeWithRetry("Drive update") {
                val patchUrl = URL("https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=media")
                val conn = (patchUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("X-HTTP-Method-Override", "PATCH")
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    connectTimeout = 20000
                    readTimeout = 20000
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonContent) }
                    val code = conn.responseCode
                    HttpResult(code, if (code in 200..299) "" else readResponse(conn, false))
                } finally {
                    conn.disconnect()
                }
            }
            if (res.code !in 200..299) {
                throw IllegalStateException("Drive update failed (HTTP ${res.code}): ${res.body}")
            }
        } else {
            val boundary = "ledgekit_boundary_${System.currentTimeMillis()}"
            val metadata = JSONObject().apply {
                put("name", BACKUP_FILENAME)
                put("parents", org.json.JSONArray().put("appDataFolder"))
            }.toString()

            val multipartBody = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata)
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(jsonContent)
                append("\r\n--$boundary--")
            }

            val res = executeWithRetry("Drive upload") {
                val postUrl = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                val conn = (postUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                    connectTimeout = 20000
                    readTimeout = 20000
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(multipartBody) }
                    val code = conn.responseCode
                    HttpResult(code, if (code in 200..299) "" else readResponse(conn, false))
                } finally {
                    conn.disconnect()
                }
            }
            if (res.code !in 200..299) {
                throw IllegalStateException("Drive upload failed (HTTP ${res.code}): ${res.body}")
            }
            // Verify no simultaneous first upload created a duplicate backup file (NEW-01)
            val allFiles = listBackupFiles(accessToken)
            if (allFiles.size > 1) {
                throw DriveRevisionConflictException("Concurrent first upload detected (${allFiles.size} files)")
            }
        }
    }

    // Downloads ledgekit-backup.json along with its Drive revision metadata (null if not created yet)
    suspend fun downloadBackupWithMetadata(accessToken: String): DriveBackupDownload? = withContext(Dispatchers.IO) {
        val file = findBackupFile(accessToken) ?: return@withContext null
        val res = executeWithRetry("Drive download") {
            val dlUrl = URL("https://www.googleapis.com/drive/v3/files/${file.id}?alt=media")
            val conn = (dlUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $accessToken")
                connectTimeout = 20000
                readTimeout = 20000
            }
            try {
                val code = conn.responseCode
                HttpResult(code, readResponse(conn, code in 200..299))
            } finally {
                conn.disconnect()
            }
        }
        if (res.code !in 200..299) {
            throw IllegalStateException("Drive download failed (HTTP ${res.code}): ${res.body}")
        }
        DriveBackupDownload(file = file, content = res.body)
    }

    // Downloads ledgekit-backup.json strictly from the signed-in user's Google Drive appDataFolder
    suspend fun downloadBackupFromDrive(accessToken: String): String =
        downloadBackupWithMetadata(accessToken)?.content
            ?: throw IllegalStateException("No LedgeKit backup found in this Google Drive account yet.")

    private const val MAX_RESPONSE_BYTES = 20 * 1024 * 1024 // 20 MB cap

    suspend fun revokeToken(accessToken: String) = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://oauth2.googleapis.com/revoke?token=${java.net.URLEncoder.encode(accessToken, "UTF-8")}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connectTimeout = 10000
                readTimeout = 10000
            }
            try {
                conn.responseCode
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun readResponse(conn: HttpURLConnection, ok: Boolean): String {
        val stream = if (ok) conn.inputStream else (conn.errorStream ?: return "")
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            val sb = StringBuilder()
            val buf = CharArray(8192)
            var total = 0
            while (true) {
                val n = reader.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) {
                    throw IllegalStateException("Drive response exceeded 20 MB safety limit.")
                }
                sb.append(buf, 0, n)
            }
            sb.toString()
        }
    }
}
