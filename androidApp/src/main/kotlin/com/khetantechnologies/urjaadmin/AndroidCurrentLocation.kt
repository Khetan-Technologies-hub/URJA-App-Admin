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
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.LocationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * "Use my current location" on Android (ticket #12): asks for location at the point of use, then
 * takes one fix with `LocationManager` (no Play services needed). Create it before `onStart`, as it
 * registers an activity-result launcher.
 */
class AndroidCurrentLocation(private val activity: ComponentActivity) : CurrentLocationSource {
    private var pending: CompletableDeferred<Boolean>? = null
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        pending?.complete(results.values.any { it })
        pending = null
    }

    private fun has(permission: String): Boolean =
        activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun granted(): Boolean =
        has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)

    override suspend fun currentLocation(): LocationResult {
        if (!granted()) {
            val answer = CompletableDeferred<Boolean>()
            pending = answer
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            if (!answer.await()) return LocationResult.PermissionDenied
        }
        val location = try {
            fix()
        } catch (refused: SecurityException) {
            // Permission was revoked between the check and the request.
            null
        } ?: return LocationResult.Unavailable
        return LocationResult.Found(location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy.toDouble() else 0.0)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fix(): Location? {
        val manager = activity.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        // GPS needs precise (fine) permission. With only approximate (coarse) permission, which
        // Android 12+ lets the user choose, asking GPS throws SecurityException, so use the network.
        val candidates = if (has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        val provider = candidates
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    manager.getCurrentLocation(provider, signal, activity.mainExecutor) { location ->
                        if (continuation.isActive) continuation.resume(location)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (continuation.isActive) continuation.resume(location)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                    continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
