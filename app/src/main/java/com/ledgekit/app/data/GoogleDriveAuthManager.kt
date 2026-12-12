package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class GoogleUserSession(
    val email: String,
    val displayName: String,
    val accessToken: String
)

object GoogleDriveAuthManager {
    private const val PREFS_NAME = "ledgekit_auth_prefs"
    private const val KEY_EMAIL = "user_email"
    private const val KEY_NAME = "user_name"
    private const val KEY_LAST_SYNC = "last_drive_sync"
    private const val BACKUP_FILENAME = "ledgekit-backup.json"

    // Scopes: verified email + profile + private Drive appDataFolder (strictly isolated to this Google account)
    val REQUIRED_SCOPES: List<Scope> = listOf(
        Scope("email"),
        Scope("profile"),
        Scope("https://www.googleapis.com/auth/drive.appdata")
    )

    fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(REQUIRED_SCOPES)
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

    fun clearSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    // Fetch verified email & display name from Google UserInfo endpoint
    suspend fun fetchUserProfile(accessToken: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val url = URL("https://www.googleapis.com/oauth2/v3/userinfo")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 15000
            readTimeout = 15000
        }
        val code = conn.responseCode
        val body = readResponse(conn, code in 200..299)
        if (code !in 200..299) {
            throw IllegalStateException("Google profile fetch failed (HTTP $code)")
        }
        val json = JSONObject(body)
        val email = json.optString("email", "").trim()
        if (email.isBlank()) {
            throw IllegalStateException("Email is mandatory. Please sign in with a valid Google account.")
        }
        val name = json.optString("name", email.substringBefore("@"))
        Pair(email, name)
    }

    private suspend fun findBackupFileId(accessToken: String): String? = withContext(Dispatchers.IO) {
        val queryUrl = URL(
            "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name%3D%27$BACKUP_FILENAME%27&fields=files(id,name,modifiedTime)"
        )
        val conn = (queryUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 15000
            readTimeout = 15000
        }
        val code = conn.responseCode
        val body = readResponse(conn, code in 200..299)
        if (code !in 200..299) {
            throw IllegalStateException("Drive list failed (HTTP $code): $body")
        }
        val files = JSONObject(body).optJSONArray("files")
        if (files != null && files.length() > 0) {
            files.getJSONObject(0).getString("id")
        } else null
    }

    // Uploads or updates ledgekit-backup.json strictly inside the signed-in user's Google Drive appDataFolder
    suspend fun uploadBackupToDrive(accessToken: String, jsonContent: String): Unit = withContext(Dispatchers.IO) {
        val existingId = findBackupFileId(accessToken)
        if (existingId != null) {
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
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonContent) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = readResponse(conn, false)
                throw IllegalStateException("Drive update failed (HTTP $code): $err")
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

            val postUrl = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
            val conn = (postUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                connectTimeout = 20000
                readTimeout = 20000
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(multipartBody) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = readResponse(conn, false)
                throw IllegalStateException("Drive upload failed (HTTP $code): $err")
            }
        }
    }

    // Downloads ledgekit-backup.json strictly from the signed-in user's Google Drive appDataFolder
    suspend fun downloadBackupFromDrive(accessToken: String): String = withContext(Dispatchers.IO) {
        val fileId = findBackupFileId(accessToken)
            ?: throw IllegalStateException("No LedgeKit backup found in this Google Drive account yet.")
        val dlUrl = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (dlUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 20000
            readTimeout = 20000
        }
        val code = conn.responseCode
        val body = readResponse(conn, code in 200..299)
        if (code !in 200..299) {
            throw IllegalStateException("Drive download failed (HTTP $code): $body")
        }
        body
    }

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
            conn.responseCode
            conn.disconnect()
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
