package com.khetantechnologies.urjaadmin.location

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** "Use my current location" fills a point only from a precise fix (tickets #12, #13). */
class LocationPrecisionTest {
    @Test
    fun coordinatesKeepSevenDecimalPlaces() {
        assertEquals("30.3559445", formatCoordinate(30.3559445))
        assertEquals("76.3713872", formatCoordinate(76.3713872))
        // A raw GPS fix is rounded to about 1 cm.
        assertEquals("30.3559445", formatCoordinate(30.35594451234))
        assertEquals("-12.5", formatCoordinate(-12.5))
    }

    @Test
    fun onlyAPreciseFixFillsThePoint() {
        assertEquals(
            PointFromLocation.Use("30.3559445", "76.3713872", 9),
            pointFromLocation(LocationResult.Found(30.35594451234, 76.37138719876, 8.4)),
        )
        assertEquals(PointFromLocation.Use("30.3559445", "76.3713872", 50), pointFromLocation(LocationResult.Found(30.3559445, 76.3713872, 50.0)))
        assertEquals(PointFromLocation.TooRough(51), pointFromLocation(LocationResult.Found(30.3559445, 76.3713872, 50.2)))
        // Approximate location (Android) or reduced accuracy (iOS) is kilometres off.
        assertEquals(PointFromLocation.TooRough(1800), pointFromLocation(LocationResult.Found(30.36, 76.37, 1800.0)))
        assertEquals(PointFromLocation.Use("30.3559445", "76.3713872", null), pointFromLocation(LocationResult.Found(30.3559445, 76.3713872, 0.0)))
        assertEquals(PointFromLocation.ApproximateOnly, pointFromLocation(LocationResult.ApproximateOnly))
        assertEquals(PointFromLocation.Denied, pointFromLocation(LocationResult.PermissionDenied))
        assertEquals(PointFromLocation.Unavailable, pointFromLocation(LocationResult.Unavailable))
    }

    @Test
    fun aPlatformFailureIsUnavailable() = runTest {
        val broken = CurrentLocationSource { throw IllegalStateException("provider refused") }
        assertEquals(PointFromLocation.Unavailable, broken.pointForForm())
    }
}
