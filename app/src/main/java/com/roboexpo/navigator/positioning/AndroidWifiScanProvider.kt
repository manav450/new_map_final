package com.roboexpo.navigator.positioning

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.roboexpo.navigator.domain.positioning.WifiScanBatch
import com.roboexpo.navigator.domain.positioning.WifiScanException
import com.roboexpo.navigator.domain.positioning.WifiScanProvider
import com.roboexpo.navigator.domain.positioning.WifiScanReading
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Performs foreground Wi-Fi scans and distinguishes fresh results from Android's throttled cache. */
class AndroidWifiScanProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : WifiScanProvider {
    @Suppress("DEPRECATION")
    override suspend fun scan(): WifiScanBatch {
        requirePermissions()
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val locationEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
        if (!locationEnabled) {
            throw WifiScanException(
                WifiScanException.Reason.LOCATION_DISABLED,
                "Turn on Location to allow Android to provide Wi-Fi scan results.",
            )
        }

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: throw WifiScanException(WifiScanException.Reason.SCAN_FAILED, "Wi-Fi scanning is unavailable.")
        if (!wifiManager.isWifiEnabled) {
            throw WifiScanException(WifiScanException.Reason.WIFI_DISABLED, "Turn on Wi-Fi to scan access points.")
        }

        val result = CompletableDeferred<WifiScanBatch>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receivedContext: Context?, intent: Intent?) {
                if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
                val fresh = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
                try {
                    result.complete(WifiScanBatch(readAccessPoints(wifiManager), fresh))
                } catch (error: SecurityException) {
                    result.completeExceptionally(permissionException(error))
                }
            }
        }
        registerReceiver(receiver)
        try {
            val scanStarted = try {
                wifiManager.startScan()
            } catch (error: SecurityException) {
                throw permissionException(error)
            }
            if (!scanStarted) {
                return WifiScanBatch(readAccessPoints(wifiManager), isFresh = false)
            }

            return withTimeoutOrNull(SCAN_TIMEOUT_MILLIS) { result.await() }
                ?: throw WifiScanException(
                    WifiScanException.Reason.SCAN_TIMEOUT,
                    "Android did not return Wi-Fi scan results in time.",
                )
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    private fun requirePermissions() {
        val hasFineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val hasNearbyWifi = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES,
            ) == PackageManager.PERMISSION_GRANTED
        if (!hasFineLocation || !hasNearbyWifi) {
            throw WifiScanException(
                WifiScanException.Reason.PERMISSION_REQUIRED,
                "Allow Location and Nearby devices permissions before scanning.",
            )
        }
    }

    private fun registerReceiver(receiver: BroadcastReceiver) {
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
    }

    private fun readAccessPoints(wifiManager: WifiManager): List<WifiScanReading> = try {
        wifiManager.scanResults
            .asSequence()
            .filter { !it.BSSID.isNullOrBlank() }
            .map { result ->
                WifiScanReading(
                    bssid = result.BSSID.orEmpty(),
                    ssid = result.readableSsid(),
                    rssiDbm = result.level,
                )
            }
            .toList()
    } catch (error: SecurityException) {
        throw permissionException(error)
    }

    private fun permissionException(cause: SecurityException) = WifiScanException(
        WifiScanException.Reason.PERMISSION_REQUIRED,
        "Android blocked Wi-Fi scan access. Check Location and Nearby devices permissions.",
    ).also { it.initCause(cause) }

    private fun android.net.wifi.ScanResult.readableSsid(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return wifiSsid?.toString().orEmpty()
        }
        @Suppress("DEPRECATION")
        return SSID.orEmpty()
    }

    private companion object {
        const val SCAN_TIMEOUT_MILLIS = 12_000L
    }
}
