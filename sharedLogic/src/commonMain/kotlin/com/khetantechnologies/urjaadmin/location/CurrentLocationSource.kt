package com.khetantechnologies.urjaadmin.location

import kotlinx.coroutines.CancellationException

/** What one request for the device's location gave. */
sealed interface LocationResult {
    data class Found(val lat: Double, val lng: Double, val accuracyMeters: Double) : LocationResult
    data object PermissionDenied : LocationResult
    /** Location is off, or no fix arrived in time. */
    data object Unavailable : LocationResult
    /** The user allowed approximate location only (Android 12+), which is kilometres off. */
    data object ApproximateOnly : LocationResult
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

/**
 * What "Use my current location" may put in a form (venues #12, check-in sites #13). Fans must be
 * within a site's radius (25 m and up), so only a precise fix fills the point; a rough or
 * approximate one is refused with the reason, and the organiser can type the coordinates.
 */
sealed interface PointFromLocation {
    /** [lat] and [lng] are rounded to [LocationPrecision.DECIMALS] places; [accuracyMeters] is `null` when unknown. */
    data class Use(val lat: String, val lng: String, val accuracyMeters: Int?) : PointFromLocation
    data class TooRough(val accuracyMeters: Int) : PointFromLocation
    data object ApproximateOnly : PointFromLocation
    data object Denied : PointFromLocation
    data object Unavailable : PointFromLocation
}

object LocationPrecision {
    /** A fix this accurate or better fills the point. Phone GPS outdoors is usually 5–15 m. */
    const val MAX_ACCURACY_METERS = 50.0

    /** A device stops listening once a fix is this accurate; until then it keeps the best one. */
    const val TARGET_ACCURACY_METERS = 20.0

    /** Seven decimal places is about 1 cm, so typed or measured points keep their precision. */
    const val DECIMALS = 7
}

/** [value] rounded to [LocationPrecision.DECIMALS] places, as the form shows it. */
fun formatCoordinate(value: Double): String {
    var factor = 1.0
    repeat(LocationPrecision.DECIMALS) { factor *= 10 }
    return (kotlin.math.round(value * factor) / factor).toString()
}

/** Decides what [result] may fill (see [PointFromLocation]). */
fun pointFromLocation(result: LocationResult): PointFromLocation = when (result) {
    is LocationResult.Found -> {
        val accuracy = result.accuracyMeters.takeIf { it > 0.0 && it.isFinite() }
        if (accuracy != null && accuracy > LocationPrecision.MAX_ACCURACY_METERS) {
            PointFromLocation.TooRough(kotlin.math.ceil(accuracy).toInt())
        } else {
            PointFromLocation.Use(formatCoordinate(result.lat), formatCoordinate(result.lng), accuracy?.let { kotlin.math.ceil(it).toInt() })
        }
    }
    LocationResult.ApproximateOnly -> PointFromLocation.ApproximateOnly
    LocationResult.PermissionDenied -> PointFromLocation.Denied
    LocationResult.Unavailable -> PointFromLocation.Unavailable
}

/** Asks [this] for one fix and decides what it may fill. A platform failure counts as unavailable. */
@Throws(CancellationException::class)
suspend fun CurrentLocationSource.pointForForm(): PointFromLocation = try {
    pointFromLocation(currentLocation())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (failure: Exception) {
    PointFromLocation.Unavailable
}
