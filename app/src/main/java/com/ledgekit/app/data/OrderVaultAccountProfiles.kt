package com.ledgekit.app.data

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import com.ledgekit.app.security.SecurePrefsHelper
import com.ledgekit.app.ui.screens.clearPlatformWebSession
import com.ledgekit.app.ui.screens.platformDomains
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VaultAccountProfile(
    val id: String,
    val platformName: String,
    val label: String,
    val cookiesByOrigin: Map<String, String>,
    val savedAtMillis: Long = System.currentTimeMillis(),
    val ordersUrl: String = ""
)

data class VendorSessionStatus(
    val platform: VaultPlatform,
    val hasLiveSessionCookie: Boolean,
    val savedProfiles: List<VaultAccountProfile>
) {
    val isEffectivelyLoggedIn: Boolean
        get() = hasLiveSessionCookie || savedProfiles.isNotEmpty()
}

object OrderVaultAccountProfileStore {
    private const val PREFS_NAME = "order_vault_account_profiles_prefs"
    private const val KEY_PROFILES_JSON = "saved_profiles_v1"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAllProfiles(context: Context): List<VaultAccountProfile> {
        val raw = SecurePrefsHelper.getString(prefs(context), KEY_PROFILES_JSON, null)
        return if (raw.isNullOrBlank()) emptyList() else deserializeProfiles(raw)
    }

    fun getProfiles(context: Context, platform: VaultPlatform): List<VaultAccountProfile> =
        getAllProfiles(context).filter { it.platformName.equals(platform.name, ignoreCase = true) }

    fun saveProfile(context: Context, profile: VaultAccountProfile): List<VaultAccountProfile> {
        val existing = getAllProfiles(context).toMutableList()
        val matchIdx = existing.indexOfFirst {
            it.id == profile.id || (
                it.platformName.equals(profile.platformName, ignoreCase = true) &&
                    it.label.equals(profile.label.trim(), ignoreCase = true)
                )
        }
        val normalized = profile.copy(label = profile.label.trim().ifBlank { "Account" })
        if (matchIdx >= 0) {
            existing[matchIdx] = normalized.copy(id = existing[matchIdx].id)
        } else {
            existing.add(normalized)
        }
        SecurePrefsHelper.putString(prefs(context), KEY_PROFILES_JSON, serializeProfiles(existing))
        return existing.filter { it.platformName.equals(profile.platformName, ignoreCase = true) }
    }

    fun deleteProfile(context: Context, profileId: String, platform: VaultPlatform): List<VaultAccountProfile> {
        val remaining = getAllProfiles(context).filterNot { it.id == profileId }
        SecurePrefsHelper.putString(prefs(context), KEY_PROFILES_JSON, serializeProfiles(remaining))
        return remaining.filter { it.platformName.equals(platform.name, ignoreCase = true) }
    }

    fun captureCurrentSessionCookies(
        platform: VaultPlatform,
        extraUrl: String = ""
    ): Map<String, String> {
        val cm = CookieManager.getInstance()
        val captured = LinkedHashMap<String, String>()
        val origins = LinkedHashSet<String>()
        for (domain in platformDomains(platform)) {
            origins.add("https://$domain")
            origins.add("https://www.$domain")
            if (domain == "zetaapps.in") {
                origins.add("https://web.zetaapps.in")
            }
        }
        val cleanExtra = extraUrl.trim()
        if (cleanExtra.startsWith("https://", ignoreCase = true)) {
            val host = cleanExtra.removePrefix("https://").substringBefore("/").substringBefore("?").lowercase()
            if (host.isNotEmpty() && platformDomains(platform).any { host == it || host.endsWith(".$it") }) {
                origins.add("https://$host")
            }
        }
        for (origin in origins) {
            val cookie = runCatching { cm.getCookie(origin).orEmpty().trim() }.getOrDefault("")
            if (cookie.isNotEmpty()) {
                captured[origin] = cookie
            }
        }
        return captured
    }

    fun createProfileFromCurrentSession(
        platform: VaultPlatform,
        label: String,
        ordersUrl: String = ""
    ): VaultAccountProfile? {
        val cookies = captureCurrentSessionCookies(platform, extraUrl = ordersUrl)
        if (cookies.isEmpty()) return null
        val trimmedUrl = ordersUrl.trim()
        val lowerUrl = trimmedUrl.lowercase()
        val isAuthPage = lowerUrl.contains("/login") || lowerUrl.contains("/signin") || lowerUrl.contains("/auth/")
        val cleanUrl = trimmedUrl.takeIf {
            it.startsWith("https://", ignoreCase = true) &&
                (
                    lowerUrl.contains("/ordering") ||
                        lowerUrl.contains("/orders") ||
                        (platform == VaultPlatform.PLUXEE && !isAuthPage)
                    )
        }.orEmpty()
        return VaultAccountProfile(
            id = UUID.randomUUID().toString(),
            platformName = platform.name,
            label = label.trim().ifBlank { "Account" },
            cookiesByOrigin = cookies,
            savedAtMillis = System.currentTimeMillis(),
            ordersUrl = cleanUrl
        )
    }

    fun applyProfileCookies(platform: VaultPlatform, cookiesByOrigin: Map<String, String>) {
        clearPlatformWebSession(platform)
        val cm = CookieManager.getInstance()
        for ((origin, cookieHeader) in cookiesByOrigin) {
            val host = origin.removePrefix("https://").removePrefix("http://").substringBefore("/")
            val rootDomain = platformDomains(platform).firstOrNull {
                host.equals(it, ignoreCase = true) || host.endsWith(".$it", ignoreCase = true)
            } ?: host.removePrefix("www.")
            for (setCookie in buildCookieRestoreHeaders(cookieHeader, rootDomain)) {
                runCatching { cm.setCookie(origin, setCookie) }
            }
        }
        runCatching { cm.flush() }
    }

    internal fun buildCookieRestoreHeaders(cookieHeader: String, domain: String): List<String> {
        val cleanDomain = domain.trim().lowercase().removePrefix(".")
        if (cookieHeader.isBlank() || cleanDomain.isEmpty()) return emptyList()
        val headers = mutableListOf<String>()
        for (part in cookieHeader.split(";")) {
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) continue
            val name = trimmed.substring(0, eqIdx).trim()
            val value = trimmed.substring(eqIdx + 1).trim()
            if (name.isEmpty()) continue
            headers.add("$name=$value; Domain=.$cleanDomain; Path=/; Secure")
            headers.add("$name=$value; Path=/; Secure")
        }
        return headers
    }

    internal fun serializeProfiles(profiles: List<VaultAccountProfile>): String {
        val arr = JSONArray()
        for (p in profiles) {
            val cookiesObj = JSONObject()
            for ((k, v) in p.cookiesByOrigin) {
                cookiesObj.put(k, v)
            }
            val obj = JSONObject()
                .put("id", p.id)
                .put("platformName", p.platformName)
                .put("label", p.label)
                .put("savedAtMillis", p.savedAtMillis)
                .put("ordersUrl", p.ordersUrl)
                .put("cookies", cookiesObj)
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun deserializeProfiles(raw: String): List<VaultAccountProfile> {
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<VaultAccountProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val platformName = obj.optString("platformName").trim()
                val label = obj.optString("label").trim()
                val savedAt = obj.optLong("savedAtMillis", 0L)
                val cookiesObj = obj.optJSONObject("cookies") ?: JSONObject()
                val map = LinkedHashMap<String, String>()
                val keys = cookiesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = cookiesObj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) map[k] = v
                }
                if (id.isNotEmpty() && platformName.isNotEmpty() && map.isNotEmpty()) {
                    list.add(
                        VaultAccountProfile(
                            id = id,
                            platformName = platformName,
                            label = label.ifBlank { "Account" },
                            cookiesByOrigin = map,
                            savedAtMillis = savedAt,
                            ordersUrl = obj.optString("ordersUrl", "").trim()
                        )
                    )
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun getAllVendorSessionStatuses(context: Context): List<VendorSessionStatus> {
        val allProfiles = getAllProfiles(context)
        return VaultPlatform.entries.map { platform ->
            val saved = allProfiles.filter { it.platformName.equals(platform.name, ignoreCase = true) }
            val liveCookies = captureCurrentSessionCookies(platform)
            VendorSessionStatus(
                platform = platform,
                hasLiveSessionCookie = hasLikelyLoggedInSessionCookie(platform, liveCookies),
                savedProfiles = saved
            )
        }
    }

    internal fun hasLikelyLoggedInSessionCookie(
        platform: VaultPlatform,
        cookiesByOrigin: Map<String, String>
    ): Boolean {
        if (cookiesByOrigin.isEmpty()) return false
        val cookieMap = LinkedHashMap<String, String>()
        for (header in cookiesByOrigin.values) {
            for (part in header.split(";")) {
                val idx = part.indexOf('=')
                if (idx <= 0) continue
                val key = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty() &&
                    !value.equals("0", ignoreCase = true) &&
                    !value.equals("false", ignoreCase = true) &&
                    !value.equals("null", ignoreCase = true)
                ) {
                    cookieMap[key.lowercase()] = value
                }
            }
        }
        if (cookieMap.isEmpty()) return false

        val keys = cookieMap.keys
        return when (platform) {
            VaultPlatform.ZOMATO ->
                keys.any { it in setOf("zat", "zomato_user_id", "uid", "user_id", "cid", "session_id", "auth_token") }
            VaultPlatform.SWIGGY, VaultPlatform.INSTAMART ->
                cookieMap["_is_logged_in"] == "1" ||
                    keys.any { it in setOf("user_id", "_sid", "_session_tid", "tid", "auth_token") }
            VaultPlatform.ZEPTO ->
                keys.any { it in setOf("access_token", "refresh_token", "userid", "user_id", "isloggedin", "auth_token") }
            VaultPlatform.BLINKIT ->
                keys.any { it in setOf("gr_1_accesstoken", "auth_key", "access_token", "user_id", "session_id") }
            VaultPlatform.AMAZON ->
                keys.any { it in setOf("x-main", "at-acbin", "sess-at-acbin", "x-acbin") }
            VaultPlatform.FLIPKART ->
                keys.any { it in setOf("at", "sn", "vd", "t", "s") } && cookieMap.size >= 2
            VaultPlatform.BIGBASKET ->
                keys.any { it in setOf("bbauthtoken", "sessionid", "auth_token", "user_id") }
            VaultPlatform.PLUXEE ->
                keys.any {
                    it in setOf("access_token", "auth_token", "token", "jsessionid", "session_id", "uid", "user_id") ||
                        it.contains("auth") || it.contains("session") || it.contains("zeta") || it.contains("pluxee")
                }
        }
    }
}
