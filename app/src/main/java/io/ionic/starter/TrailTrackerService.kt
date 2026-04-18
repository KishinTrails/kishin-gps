// android/app/src/main/java/io/ionic/starter/TrailTrackerService.kt
package io.ionic.starter

import android.app.*
import android.content.Intent
import android.os.*
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import okhttp3.*
import com.google.common.geometry.S2CellId
import com.google.common.geometry.S2LatLng
import java.io.IOException
import androidx.annotation.RequiresApi

class TrailTrackerService : Service() {

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var okHttp: OkHttpClient
    private lateinit var wakeLock: PowerManager.WakeLock

    private var token = ""
    private var apiBase = ""
    private var lastProcessedMs = 0L
    private val intervalMs = 30_000L

    @RequiresApi(26)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        token = intent?.getStringExtra("token") ?: ""
        apiBase = intent?.getStringExtra("apiBase") ?: ""

        startForeground(1, buildNotification())
        acquireWakeLock()
        startLocationUpdates()
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        okHttp = OkHttpClient()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val now = System.currentTimeMillis()
                if (now - lastProcessedMs < intervalMs) return
                lastProcessedMs = now

                val cell = latLngToS2Token(location.latitude, location.longitude, 17)
                logCell(cell)
            }
        }
    }

    /**
     * Convertit Lat/Lng en token S2 (équivalent du H3 Index)
     * Le "Token" est une chaîne hexadécimale (ex: "47c2c5")
     */
    private fun latLngToS2Token(lat: Double, lng: Double, level: Int): String {
        val latLng = S2LatLng.fromDegrees(lat, lng)
        val cellId = S2CellId.fromLatLng(latLng).parent(level)
        return cellId.toToken()
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
            .setMinUpdateIntervalMillis(5_000L)
            .build()

        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e("TrailTracker", "Location permission missing", e)
        }
    }

    private fun logCell(cell: String) {
        val url = "$apiBase/trails/explored?cell=${cell}"
        val request = Request.Builder()
            .url(url)
            .post(RequestBody.create(null, ByteArray(0)))
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }
            .build()

        okHttp.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("TrailTracker", "API call failed: ${e.message}")
            }
            override fun onResponse(call: Call, response: Response) {
                response.close()
                Log.d("TrailTracker", "Logged cell $cell → ${response.code}")
            }
        })
    }

    @RequiresApi(26)
    private fun buildNotification(): Notification {
        val channelId = "trail_tracker"
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Trail Tracking", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Trail Tracking Active")
            .setContentText("Kishin Trails is recording your trail.")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrailTracker::WakeLock")
        wakeLock.acquire()
    }

    override fun onDestroy() {
        fusedClient.removeLocationUpdates(locationCallback)
        if (::wakeLock.isInitialized && wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
