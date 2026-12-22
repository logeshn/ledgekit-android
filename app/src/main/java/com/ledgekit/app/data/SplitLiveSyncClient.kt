package com.ledgekit.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class SplitLiveLinkRecord(
    val groupId: String,
    val liveId: String,
    val editToken: String,
    val aesKeyB64Url: String,
    val workerBaseUrl: String
)

data class SplitPendingClaim(
    val id: String,
    val fromMember: String,
    val toMember: String,
    val amount: Double,
    val note: String,
    val createdAt: Long
)

/**
 * End-to-end encrypted Cloudflare Worker + KV sync client for auto-updating Split Bill web links.
 * - Uses standard AES-256-GCM (12-byte random IV prepended to ciphertext).
 * - Decryption key stays strictly inside the URL #k=... fragment (never uploaded to Cloudflare).
 * - Stores per-group credentials in its own SharedPreferences file (zero Room migration required).
 */
object SplitLiveSyncClient {
    const val DEFAULT_WORKER_BASE_URL = "https://split.ledgekit.workers.dev"
    private const val PREFS_NAME = "ledgekit_split_live_sync_v1"
    private const val KEY_WORKER_URL = "worker_base_url"
    private const val KEY_RECORDS_JSON = "live_link_records_v1"
    private const val AES_KEY_BYTES = 32
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureRandom = SecureRandom()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getWorkerBaseUrl(context: Context): String =
        prefs(context).getString(KEY_WORKER_URL, null)?.trim()?.ifBlank { null } ?: DEFAULT_WORKER_BASE_URL

    fun setWorkerBaseUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_WORKER_URL, url.trim().trimEnd('/')).apply()
    }

    private fun loadRecordsMap(context: Context): MutableMap<String, SplitLiveLinkRecord> {
        val raw = prefs(context).getString(KEY_RECORDS_JSON, null) ?: return mutableMapOf()
        val out = mutableMapOf<String, SplitLiveLinkRecord>()
        runCatching {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val gId = keys.next()
                val o = root.optJSONObject(gId) ?: continue
                val liveId = o.optString("liveId")
                val editToken = o.optString("editToken")
                val aesKey = o.optString("aesKeyB64Url")
                val workerUrl = o.optString("workerBaseUrl")
                if (liveId.isNotBlank() && editToken.isNotBlank() && aesKey.isNotBlank()) {
                    out[gId] = SplitLiveLinkRecord(gId, liveId, editToken, aesKey, workerUrl)
                }
            }
        }
        return out
    }

    private fun saveRecordsMap(context: Context, map: Map<String, SplitLiveLinkRecord>) {
        val root = JSONObject()
        map.forEach { (gId, rec) ->
            root.put(
                gId,
                JSONObject().apply {
                    put("liveId", rec.liveId)
                    put("editToken", rec.editToken)
                    put("aesKeyB64Url", rec.aesKeyB64Url)
                    put("workerBaseUrl", rec.workerBaseUrl)
                }
            )
        }
        prefs(context).edit().putString(KEY_RECORDS_JSON, root.toString()).apply()
    }

    fun getLiveRecord(context: Context, groupId: String): SplitLiveLinkRecord? =
        loadRecordsMap(context)[groupId]

    fun getLiveShareUrl(context: Context, groupId: String, viewerBaseUrl: String): String? {
        val rec = getLiveRecord(context, groupId) ?: return null
        val worker = rec.workerBaseUrl.ifBlank { getWorkerBaseUrl(context) }
        if (worker.isBlank()) return null
        return buildLiveShareUrl(viewerBaseUrl, rec.liveId, worker, rec.aesKeyB64Url)
    }

    fun buildLiveShareUrl(
        viewerBaseUrl: String,
        liveId: String,
        workerBaseUrl: String,
        aesKeyB64Url: String
    ): String {
        val cleanViewer = viewerBaseUrl.trim().ifBlank { SplitBillsStore.DEFAULT_VIEWER_BASE_URL }
        val cleanWorker = workerBaseUrl.trim().trimEnd('/')
        if (cleanWorker.isBlank() || cleanWorker.equals(DEFAULT_WORKER_BASE_URL, ignoreCase = true)) {
            return "$cleanViewer?id=$liveId#k=$aesKeyB64Url"
        }
        val encodedApi = URLEncoder.encode(cleanWorker, "UTF-8")
        return "$cleanViewer?id=$liveId&api=$encodedApi#k=$aesKeyB64Url"
    }

    fun generateRandomBase64Url(numBytes: Int): String {
        val buf = ByteArray(numBytes)
        secureRandom.nextBytes(buf)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf)
    }

    fun encryptJsonPayload(plainJson: String, aesKeyB64Url: String): String {
        val keyBytes = Base64.getUrlDecoder().decode(aesKeyB64Url)
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(combined)
    }

    fun decryptJsonPayload(encryptedB64Url: String, aesKeyB64Url: String): String {
        val keyBytes = Base64.getUrlDecoder().decode(aesKeyB64Url)
        val combined = Base64.getUrlDecoder().decode(encryptedB64Url)
        require(combined.size > GCM_IV_BYTES) { "Encrypted payload too short" }
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    suspend fun publishOrUpdateLiveLinkSuspend(
        context: Context,
        group: SplitGroup,
        viewerBaseUrl: String,
        workerBaseUrlInput: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanWorker = workerBaseUrlInput.trim().trimEnd('/')
            require(cleanWorker.startsWith("https://", ignoreCase = true)) {
                "Worker URL must start with https://"
            }
            setWorkerBaseUrl(context, cleanWorker)

            val records = loadRecordsMap(context)
            val existing = records[group.id]
            val record = if (existing != null && existing.workerBaseUrl.equals(cleanWorker, ignoreCase = true)) {
                existing
            } else {
                SplitLiveLinkRecord(
                    groupId = group.id,
                    liveId = generateRandomBase64Url(12),
                    editToken = generateRandomBase64Url(24),
                    aesKeyB64Url = generateRandomBase64Url(AES_KEY_BYTES),
                    workerBaseUrl = cleanWorker
                )
            }

            val jsonStr = SplitBillsStore.groupToJson(group).toString()
            val encryptedPayload = encryptJsonPayload(jsonStr, record.aesKeyB64Url)
            putEncryptedPayload(cleanWorker, record.liveId, record.editToken, encryptedPayload)

            records[group.id] = record
            saveRecordsMap(context, records)

            buildLiveShareUrl(viewerBaseUrl, record.liveId, cleanWorker, record.aesKeyB64Url)
        }
    }

    /**
     * Silently pushes updated encrypted split JSON in the background whenever a group with an
     * active live link is modified. Never blocks local Room saves or throws to the UI.
     */
    fun syncGroupIfLiveEnabled(context: Context, group: SplitGroup) {
        val appCtx = context.applicationContext
        val record = getLiveRecord(appCtx, group.id) ?: return
        val worker = record.workerBaseUrl.ifBlank { getWorkerBaseUrl(appCtx) }
        if (!worker.startsWith("https://", ignoreCase = true)) return

        backgroundScope.launch {
            runCatching {
                val jsonStr = SplitBillsStore.groupToJson(group).toString()
                val encryptedPayload = encryptJsonPayload(jsonStr, record.aesKeyB64Url)
                putEncryptedPayload(worker, record.liveId, record.editToken, encryptedPayload)
            }
        }
    }

    private fun putEncryptedPayload(
        workerBaseUrl: String,
        liveId: String,
        editToken: String,
        encryptedPayload: String
    ) {
        val endpoint = "$workerBaseUrl/v1/splits/$liveId"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 10_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Edit-Token", editToken)
        }
        try {
            val bodyJson = JSONObject().put("payload", encryptedPayload).toString()
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson)
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Live sync failed (HTTP $code)")
            }
        } finally {
            conn.disconnect()
        }
    }

    fun parseClaimJson(claimId: String, plainJson: String, fallbackCreatedAt: Long): SplitPendingClaim? {
        return runCatching {
            val o = JSONObject(plainJson)
            val from = o.optString("fromMember").trim()
            val to = o.optString("toMember").trim()
            val amount = o.optDouble("amount", 0.0)
            val note = o.optString("note").trim()
            val createdAt = o.optLong("createdAt", fallbackCreatedAt)
            if (claimId.isBlank() || from.isBlank() || to.isBlank() || !amount.isFinite() || amount <= 0.0) {
                null
            } else {
                SplitPendingClaim(
                    id = claimId,
                    fromMember = from,
                    toMember = to,
                    amount = amount,
                    note = note,
                    createdAt = createdAt
                )
            }
        }.getOrNull()
    }

    suspend fun fetchPendingClaimsSuspend(
        context: Context,
        groupId: String
    ): List<SplitPendingClaim> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val record = getLiveRecord(appCtx, groupId) ?: return@withContext emptyList()
        val worker = record.workerBaseUrl.ifBlank { getWorkerBaseUrl(appCtx) }
        if (!worker.startsWith("https://", ignoreCase = true)) return@withContext emptyList()

        runCatching {
            val endpoint = "$worker/v1/splits/${record.liveId}"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                useCaches = false
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(text)
                val claimsArr = root.optJSONArray("claims") ?: return@runCatching emptyList()
                val out = mutableListOf<SplitPendingClaim>()
                for (i in 0 until claimsArr.length()) {
                    val item = claimsArr.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val encPayload = item.optString("payload")
                    val createdAt = item.optLong("createdAt", System.currentTimeMillis())
                    if (id.isBlank() || encPayload.isBlank()) continue
                    val plainJson = runCatching {
                        decryptJsonPayload(encPayload, record.aesKeyB64Url)
                    }.getOrNull() ?: continue
                    val claim = parseClaimJson(id, plainJson, createdAt)
                    if (claim != null) out.add(claim)
                }
                out
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun deleteClaimSuspend(
        context: Context,
        groupId: String,
        claimId: String
    ): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val record = getLiveRecord(appCtx, groupId) ?: return@withContext false
        val worker = record.workerBaseUrl.ifBlank { getWorkerBaseUrl(appCtx) }
        if (!worker.startsWith("https://", ignoreCase = true)) return@withContext false

        runCatching {
            val endpoint = "$worker/v1/splits/${record.liveId}/claims/$claimId"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("X-Edit-Token", record.editToken)
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
