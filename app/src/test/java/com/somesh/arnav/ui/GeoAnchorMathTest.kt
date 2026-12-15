package com.somesh.arnav.ui

import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class GeoAnchorMathTest {
    private val m = 1.0 / (Math.toRadians(1.0) * Geo.EARTH_RADIUS_M)

    /** Rotates the model's forward axis (0,0,-1) by q; returns (x, z) in East-Up-South. */
    private fun forward(q: FloatArray): Pair<Double, Double> {
        val y = q[1].toDouble(); val w = q[3].toDouble()
        val theta = 2 * Math.atan2(y, w)
        return Pair(-sin(theta), -cos(theta))
    }

    @Test
    fun yawQuaternionPointsAlongBearing() {
        // East = +X, South = +Z, so north = -Z.
        forward(eusYawQuaternion(0.0)).let { assertEquals(0.0, it.first, 1e-6); assertEquals(-1.0, it.second, 1e-6) }
        forward(eusYawQuaternion(90.0)).let { assertEquals(1.0, it.first, 1e-6); assertEquals(0.0, it.second, 1e-6) }
        forward(eusYawQuaternion(180.0)).let { assertEquals(0.0, it.first, 1e-6); assertEquals(1.0, it.second, 1e-6) }
        forward(eusYawQuaternion(270.0)).let { assertEquals(-1.0, it.first, 1e-6); assertEquals(0.0, it.second, 1e-6) }
    }

    @Test
    fun anchorIndicesCoverCurrentSegmentAndAhead() {
        // Points every 10 m north.
        val pts = (0..20).map { LatLng(it * 10 * m, 0.0) }
        // Segment start (1), target (2), then up to 40 m ahead: 3, 4, 5, 6.
        assertEquals(listOf(1, 2, 3, 4, 5, 6), anchorIndices(pts, 2, maxAheadM = 40.0))
        assertEquals(listOf(19, 20), anchorIndices(pts, 20))
        assertEquals(listOf(0, 1, 2), anchorIndices(pts, 0, maxAheadM = 20.0))
        assertEquals(3, anchorIndices(pts, 5, maxCount = 3).size)
    }
}
