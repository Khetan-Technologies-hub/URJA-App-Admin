package com.khetantechnologies.urjaadmin

import com.khetantechnologies.urjaadmin.location.CurrentLocationSource
import com.khetantechnologies.urjaadmin.location.LocationResult
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * "Use my current location" on iOS (ticket #12): when-in-use permission at the point of use, then
 * one `requestLocation()` fix. Core Location runs on the main thread.
 */
@OptIn(ExperimentalForeignApi::class)
class IosCurrentLocation : CurrentLocationSource {
    private val delegate = Delegate()
    private val manager: CLLocationManager by lazy {
        CLLocationManager().also {
            it.delegate = delegate
            it.desiredAccuracy = kCLLocationAccuracyBest
        }
    }

    private fun granted(status: Int) =
        status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways

    override suspend fun currentLocation(): LocationResult = withContext(Dispatchers.Main) {
        var status = manager.authorizationStatus
        if (status == kCLAuthorizationStatusNotDetermined) {
            status = suspendCancellableCoroutine { continuation ->
                delegate.onAuthorization = { newStatus ->
                    if (newStatus != kCLAuthorizationStatusNotDetermined && continuation.isActive) {
                        delegate.onAuthorization = null
                        continuation.resume(newStatus)
                    }
                }
                continuation.invokeOnCancellation { delegate.onAuthorization = null }
                manager.requestWhenInUseAuthorization()
            }
        }
        if (!granted(status)) return@withContext LocationResult.PermissionDenied
        val location = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<CLLocation?> { continuation ->
                delegate.onLocation = { location ->
                    delegate.onLocation = null
                    if (continuation.isActive) continuation.resume(location)
                }
                continuation.invokeOnCancellation { delegate.onLocation = null }
                manager.requestLocation()
            }
        } ?: return@withContext LocationResult.Unavailable
        val (lat, lng) = location.coordinate.useContents { latitude to longitude }
        LocationResult.Found(lat, lng, location.horizontalAccuracy)
    }

    private class Delegate : NSObject(), CLLocationManagerDelegateProtocol {
        var onAuthorization: ((Int) -> Unit)? = null
        var onLocation: ((CLLocation?) -> Unit)? = null

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            onAuthorization?.invoke(manager.authorizationStatus)
        }

        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            onLocation?.invoke(didUpdateLocations.lastOrNull() as? CLLocation)
        }

        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
            onLocation?.invoke(null)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
