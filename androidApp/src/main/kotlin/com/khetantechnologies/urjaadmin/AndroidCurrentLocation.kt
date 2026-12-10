package com.khetantechnologies.urjaadmin

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.LocationPrecision
import com.khetantechnologies.urjaadmin.location.LocationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Use my current location" on Android (tickets #12, #13): asks for precise location at the point
 * of use, then takes the most accurate fresh fix from `LocationManager` (no Play services needed). Approximate
 * location alone is reported as [LocationResult.ApproximateOnly], since it can be kilometres off.
 * Create it before `onStart`, as it registers an activity-result launcher.
 */
class AndroidCurrentLocation(private val activity: ComponentActivity) : CurrentLocationSource {
    private var pending: CompletableDeferred<Boolean>? = null
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        pending?.complete(results.values.any { it })
        pending = null
    }

    private fun has(permission: String): Boolean =
        activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    override suspend fun currentLocation(): LocationResult {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            // Asking for both shows the Precise/Approximate choice; with approximate already
            // granted, Android offers the upgrade to precise.
            val answer = CompletableDeferred<Boolean>()
            pending = answer
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            answer.await()
            if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) {
                return if (has(Manifest.permission.ACCESS_COARSE_LOCATION)) LocationResult.ApproximateOnly else LocationResult.PermissionDenied
            }
        }
        val location = try {
            fix()
        } catch (refused: SecurityException) {
            // Permission was revoked between the check and the request.
            null
        } ?: return LocationResult.Unavailable
        return LocationResult.Found(location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy.toDouble() else 0.0)
    }

    /**
     * Listens to GPS, network and fused together and keeps the most accurate fix. It stops as
     * soon as one is within [LocationPrecision.TARGET_ACCURACY_METERS], otherwise after
     * [TIMEOUT_MS] with the best so far; the shared rule then decides whether it may be used.
     * (On some phones the platform fused provider is low-power and reports about 100 m, while
     * network or GPS already have 5 to 15 m, so no single provider is trusted first.)
     */
    @SuppressLint("MissingPermission")
    private suspend fun fix(): Location? {
        val manager = activity.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null

        var best: Location? = null
        val preciseEnough = CompletableDeferred<Unit>()
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val current = best
                if (current == null || accuracyOf(location) < accuracyOf(current)) best = location
                if (accuracyOf(location) <= LocationPrecision.TARGET_ACCURACY_METERS) preciseEnough.complete(Unit)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        try {
            val listening = providers.count { provider ->
                runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }.isSuccess
            }
            if (listening == 0) return null
            withTimeoutOrNull(TIMEOUT_MS) { preciseEnough.await() }
        } finally {
            manager.removeUpdates(listener)
        }
        return best
    }

    private fun accuracyOf(location: Location): Double =
        if (location.hasAccuracy()) location.accuracy.toDouble() else Double.MAX_VALUE

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
