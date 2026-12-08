package com.khetantechnologies.urjaadmin.location

import kotlinx.coroutines.CancellationException

/** What one request for the device's location gave. */
sealed interface LocationResult {
    data class Found(val lat: Double, val lng: Double, val accuracyMeters: Double) : LocationResult
    data object PermissionDenied : LocationResult
    /** Location is off, or no fix arrived in time. */
    data object Unavailable : LocationResult
}

/**
 * The device's current location, for "Use my current location" on a venue (ticket #12, spec §5.8).
 * Android and iOS shells supply one; Desktop has none, so the button isn't shown there. It asks for
 * permission when needed and takes one fix; nothing is tracked.
 */
fun interface CurrentLocationSource {
    @Throws(CancellationException::class)
    suspend fun currentLocation(): LocationResult
}
