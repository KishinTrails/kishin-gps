// android/app/src/main/java/io/ionic/starter/TrailTrackerPlugin.kt
package io.ionic.starter

import android.Manifest
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import android.content.Intent
import androidx.annotation.RequiresApi

@RequiresApi(26)
@CapacitorPlugin(
    name = "TrailTracker",
    permissions = [
        Permission(strings = [Manifest.permission.ACCESS_FINE_LOCATION]),
        Permission(strings = [Manifest.permission.ACCESS_BACKGROUND_LOCATION]),
        Permission(strings = [Manifest.permission.FOREGROUND_SERVICE]),
    ]
)
class TrailTrackerPlugin : Plugin() {

    @PluginMethod
    fun start(call: PluginCall) {
        val fineGranted = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!fineGranted) {
            call.reject("Location permission not granted")
            return
        }

        val token = call.getString("token") ?: ""
        val apiBase = call.getString("apiBase") ?: ""
        val intent = Intent(context, TrailTrackerService::class.java).apply {
            putExtra("token", token)
            putExtra("apiBase", apiBase)
        }
        context.startForegroundService(intent)
        call.resolve()
    }

    @PluginMethod
    fun stop(call: PluginCall) {
        val intent = Intent(context, TrailTrackerService::class.java)
        context.stopService(intent)
        call.resolve()
    }
}
