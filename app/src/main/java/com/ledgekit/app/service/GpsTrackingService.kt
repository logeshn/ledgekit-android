package com.ledgekit.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import com.ledgekit.app.data.GpsOdometerStore
import com.ledgekit.app.data.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.roundToInt

enum class GpsServiceStatus {
    IDLE,
    RUNNING,
    PAUSED
}

data class GpsTrackingSnapshot(
    val status: GpsServiceStatus = GpsServiceStatus.IDLE,
    val vehicleName: String = "My Bike",
    val currentSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val tripKm: Double = 0.0,
    val elapsedSec: Long = 0L,
    val accuracyMeters: Float? = null,
    val startOdoKm: Double? = null,
    val startTimeMillis: Long? = null,
    val startLat: Double? = null,
    val startLng: Double? = null,
    val endLat: Double? = null,
    val endLng: Double? = null,
    val speedHistory: List<Double> = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
    val mileageHistory: List<Double> = listOf(45.0, 45.0, 45.0, 45.0, 45.0)
)

/**
 * Foreground service that tracks real driven distance strictly via GPS_PROVIDER
 * so screen-off / pocket rides remain accurate without GPS+Network ping-pong drift.
 */
class GpsTrackingService : Service() {

    private var locationManager: LocationManager? = null
    private var lastAcceptedLocation: Location? = null
    private var baselineKmPerL: Double = 45.0
    private var fuelUsedLiters: Double? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var timerRunning = false

    private val ticker = object : Runnable {
        override fun run() {
            val cur = _snapshot.value
            if (cur.status == GpsServiceStatus.RUNNING) {
                val next = cur.copy(elapsedSec = cur.elapsedSec + 1L)
                _snapshot.value = next
                if (next.elapsedSec % 3L == 0L) {
                    updateNotification(next)
                }
                mainHandler.postDelayed(this, 1000L)
            } else {
                timerRunning = false
            }
        }
    }

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val cur = _snapshot.value
            if (cur.status != GpsServiceStatus.RUNNING) return

            val prev = lastAcceptedLocation
            var addedKm = 0.0
            if (prev != null) {
                val deltaNanos = location.elapsedRealtimeNanos - prev.elapsedRealtimeNanos
                if (deltaNanos <= 0L) return
                val elapsedSec = deltaNanos / 1_000_000_000.0
                val stepKm = GpsOdometerStore.haversineKm(
                    prev.latitude,
                    prev.longitude,
                    location.latitude,
                    location.longitude
                )
                val chipSpeedMps = if (location.hasSpeed()) location.speed else null
                if (GpsOdometerStore.shouldAcceptGpsStep(
                        stepKm = stepKm,
                        accuracyMeters = location.accuracy,
                        elapsedDeltaSec = elapsedSec,
                        reportedSpeedMps = chipSpeedMps
                    )
                ) {
                    addedKm = stepKm
                    lastAcceptedLocation = location
                }
            } else if (location.accuracy <= GpsOdometerStore.MAX_ACCEPTABLE_ACCURACY_M) {
                lastAcceptedLocation = location
            }

            val speedKmh = if (location.hasSpeed() && location.speed >= 0.6f) {
                (location.speed * 3.6).coerceIn(0.0, 220.0)
            } else {
                0.0
            }
            val nextTripKm = cur.tripKm + addedKm
            val isCar = cur.vehicleName.contains("car", ignoreCase = true)
            val ecoMin = if (isCar) 55.0 else 38.0
            val ecoMax = if (isCar) 85.0 else 62.0
            val reading = GpsOdometerStore.computeLiveMileage(
                tripKm = nextTripKm,
                fuelLiters = fuelUsedLiters,
                currentSpeedKmh = speedKmh,
                baselineKmPerL = baselineKmPerL,
                ecoMinKmh = ecoMin,
                ecoMaxKmh = ecoMax,
                isTrackingActive = true
            )
            val next = cur.copy(
                currentSpeedKmh = speedKmh,
                maxSpeedKmh = max(cur.maxSpeedKmh, speedKmh),
                tripKm = nextTripKm,
                accuracyMeters = location.accuracy,
                startLat = cur.startLat ?: if (location.accuracy <= GpsOdometerStore.MAX_ACCEPTABLE_ACCURACY_M) location.latitude else null,
                startLng = cur.startLng ?: if (location.accuracy <= GpsOdometerStore.MAX_ACCEPTABLE_ACCURACY_M) location.longitude else null,
                endLat = if (location.accuracy <= GpsOdometerStore.MAX_ACCEPTABLE_ACCURACY_M) location.latitude else cur.endLat,
                endLng = if (location.accuracy <= GpsOdometerStore.MAX_ACCEPTABLE_ACCURACY_M) location.longitude else cur.endLng,
                speedHistory = (cur.speedHistory + speedKmh).takeLast(24),
                mileageHistory = (cur.mileageHistory + (reading.kmPerL ?: baselineKmPerL)).takeLast(24)
            )
            _snapshot.value = next
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val vehicle = intent.getStringExtra(EXTRA_VEHICLE) ?: "My Bike"
                val baseOdo = intent.getDoubleExtra(EXTRA_BASE_ODO, 0.0)
                baselineKmPerL = intent.getDoubleExtra(EXTRA_BASELINE_KMPL, 45.0).coerceAtLeast(5.0)
                val fuelExtra = intent.getDoubleExtra(EXTRA_FUEL_LITERS, -1.0)
                fuelUsedLiters = fuelExtra.takeIf { it > 0.0 }
                val forceNew = intent.getBooleanExtra(EXTRA_FORCE_NEW, false)

                val cur = _snapshot.value
                if (forceNew || cur.status == GpsServiceStatus.IDLE) {
                    lastAcceptedLocation = null
                    _snapshot.value = GpsTrackingSnapshot(
                        status = GpsServiceStatus.RUNNING,
                        vehicleName = vehicle,
                        startOdoKm = baseOdo,
                        startTimeMillis = System.currentTimeMillis(),
                        speedHistory = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
                        mileageHistory = List(5) { baselineKmPerL }
                    )
                } else {
                    _snapshot.value = cur.copy(status = GpsServiceStatus.RUNNING, vehicleName = vehicle)
                }
                startForegroundSafe(_snapshot.value)
                startGpsUpdates()
                startTimer()
            }
            ACTION_PAUSE -> {
                stopGpsUpdates()
                stopTimer()
                val cur = _snapshot.value
                if (cur.status == GpsServiceStatus.RUNNING) {
                    val paused = cur.copy(status = GpsServiceStatus.PAUSED, currentSpeedKmh = 0.0)
                    _snapshot.value = paused
                    updateNotification(paused)
                }
            }
            ACTION_STOP -> {
                stopGpsUpdates()
                stopTimer()
                lastAcceptedLocation = null
                _snapshot.value = GpsTrackingSnapshot()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopGpsUpdates()
        stopTimer()
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun startGpsUpdates() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine) return
        val lm = (locationManager ?: getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
            .also { locationManager = it } ?: return
        runCatching {
            lm.removeUpdates(gpsListener)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    3f,
                    gpsListener,
                    Looper.getMainLooper()
                )
            }
        }
    }

    private fun stopGpsUpdates() {
        runCatching { locationManager?.removeUpdates(gpsListener) }
    }

    private fun startTimer() {
        if (!timerRunning) {
            timerRunning = true
            mainHandler.postDelayed(ticker, 1000L)
        }
    }

    private fun stopTimer() {
        timerRunning = false
        mainHandler.removeCallbacks(ticker)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "GPS Trip Tracking",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows live trip distance while LedgeKit tracks your ride"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(snap: GpsTrackingSnapshot): Notification {
        ensureNotificationChannel()
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentPi = PendingIntent.getActivity(this, 0, openIntent, piFlags)
        val stopIntent = Intent(this, GpsTrackingService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(this, 1, stopIntent, piFlags)

        val statusLabel = if (snap.status == GpsServiceStatus.PAUSED) "Paused" else "Tracking"
        val distText = "${Money.formatNumber(snap.tripKm, maxDecimals = 2, grouped = false)} km"
        val speedText = "${snap.currentSpeedKmh.roundToInt()} km/h"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LedgeKit GPS • ${snap.vehicleName}")
            .setContentText("$statusLabel • $distText • $speedText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPi)
            .addAction(0, "Stop (don't save)", stopPi)
            .build()
    }

    private fun startForegroundSafe(snap: GpsTrackingSnapshot) {
        val notification = buildNotification(snap)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(snap: GpsTrackingSnapshot) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(snap))
    }

    companion object {
        private const val CHANNEL_ID = "ledgekit_gps_trip"
        private const val NOTIFICATION_ID = 4208
        private const val ACTION_START = "com.ledgekit.app.GPS_START"
        private const val ACTION_PAUSE = "com.ledgekit.app.GPS_PAUSE"
        private const val ACTION_STOP = "com.ledgekit.app.GPS_STOP"
        private const val EXTRA_VEHICLE = "vehicle"
        private const val EXTRA_BASE_ODO = "base_odo"
        private const val EXTRA_BASELINE_KMPL = "baseline_kmpl"
        private const val EXTRA_FUEL_LITERS = "fuel_liters"
        private const val EXTRA_FORCE_NEW = "force_new"

        private val _snapshot = MutableStateFlow(GpsTrackingSnapshot())
        val snapshot: StateFlow<GpsTrackingSnapshot> = _snapshot.asStateFlow()

        fun startOrResume(
            context: Context,
            vehicleName: String,
            baseOdoKm: Double,
            baselineKmPerL: Double,
            fuelUsedLiters: Double? = null,
            forceNew: Boolean = false
        ) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_VEHICLE, vehicleName)
                putExtra(EXTRA_BASE_ODO, baseOdoKm)
                putExtra(EXTRA_BASELINE_KMPL, baselineKmPerL)
                putExtra(EXTRA_FUEL_LITERS, fuelUsedLiters ?: -1.0)
                putExtra(EXTRA_FORCE_NEW, forceNew)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply { action = ACTION_PAUSE }
            context.startService(intent)
        }

        fun stopAndReset(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun updateStartOdoIfActive(newOdoKm: Double) {
            val cur = _snapshot.value
            if (cur.status != GpsServiceStatus.IDLE) {
                _snapshot.value = cur.copy(startOdoKm = newOdoKm)
            }
        }
    }
}
