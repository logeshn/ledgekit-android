package com.ledgekit.app.accessibility

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import com.ledgekit.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SwiggyCaptureState(
    val serviceConnected: Boolean = false,
    val isCapturing: Boolean = false,
    val autoScrollEnabled: Boolean = true,
    val capturedThisSession: Int = 0,
    val newlyAddedThisSession: Int = 0,
    val scrollSteps: Int = 0,
    val statusMessage: String = "Idle — tap Start Capture to read orders from the Swiggy app."
)

/**
 * Thread-safe bridge between `SwiggyAccessibilityService` (direct flavor only) and OrderVault UI.
 * Capture is strictly opt-in: the service performs zero node traversal unless [isCapturing] is true.
 */
object SwiggyCaptureController {
    const val SWIGGY_PACKAGE = "in.swiggy.android"

    private val _state = MutableStateFlow(SwiggyCaptureState())
    val state: StateFlow<SwiggyCaptureState> = _state.asStateFlow()

    private val sessionSeenIds = mutableSetOf<String>()

    fun setServiceConnected(connected: Boolean) {
        _state.update { cur ->
            if (!connected) {
                cur.copy(
                    serviceConnected = false,
                    isCapturing = false,
                    statusMessage = "Accessibility service disconnected."
                )
            } else {
                cur.copy(
                    serviceConnected = true,
                    statusMessage = if (cur.isCapturing) cur.statusMessage
                    else "Service ready — tap Start Capture & Open Swiggy."
                )
            }
        }
    }

    fun setAutoScrollEnabled(enabled: Boolean) {
        _state.update { it.copy(autoScrollEnabled = enabled) }
    }

    fun startCapture() {
        synchronized(sessionSeenIds) { sessionSeenIds.clear() }
        _state.update {
            it.copy(
                isCapturing = true,
                capturedThisSession = 0,
                newlyAddedThisSession = 0,
                scrollSteps = 0,
                statusMessage = "Open Swiggy → Account → Past Orders. Capturing automatically..."
            )
        }
    }

    fun stopCapture(reason: String = "Capture stopped.") {
        _state.update {
            it.copy(
                isCapturing = false,
                statusMessage = "$reason (${it.capturedThisSession} seen, +${it.newlyAddedThisSession} new)"
            )
        }
    }

    fun recordBatch(orderIds: List<String>, newlyAdded: Int) {
        val totalSeen = synchronized(sessionSeenIds) {
            sessionSeenIds.addAll(orderIds)
            sessionSeenIds.size
        }
        _state.update { cur ->
            val totalNew = cur.newlyAddedThisSession + newlyAdded.coerceAtLeast(0)
            cur.copy(
                capturedThisSession = totalSeen,
                newlyAddedThisSession = totalNew,
                statusMessage = "Capturing Swiggy orders: $totalSeen seen (+$totalNew new) • scroll ${cur.scrollSteps}"
            )
        }
    }

    fun recordScrollStep(step: Int, note: String? = null) {
        _state.update { cur ->
            cur.copy(
                scrollSteps = step,
                statusMessage = note
                    ?: "Capturing Swiggy orders: ${cur.capturedThisSession} seen (+${cur.newlyAddedThisSession} new) • scroll $step"
            )
        }
    }

    fun updateStatus(message: String) {
        _state.update { it.copy(statusMessage = message) }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (!BuildConfig.ENABLE_SWIGGY_ACCESSIBILITY) return false
        if (_state.value.serviceConnected) return true
        val expected = SwiggyAccessibilityPlatform.serviceComponentName(context) ?: return false
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            val comp = ComponentName.unflattenFromString(splitter.next())
            if (comp != null && comp == expected) return true
        }
        return false
    }

    fun isSwiggyInstalled(context: Context): Boolean {
        return context.packageManager.getLaunchIntentForPackage(SWIGGY_PACKAGE) != null
    }

    fun launchSwiggyApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SWIGGY_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppInfoSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
