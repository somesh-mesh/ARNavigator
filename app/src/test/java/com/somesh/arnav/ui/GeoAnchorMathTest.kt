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
    fun anchorIndicesSkipClosePoints() {
        // Points every 3 m north.
        val pts = (0..20).map { LatLng(it * 3 * m, 0.0) }
        assertEquals(listOf(2, 5, 8), anchorIndices(pts, 2))
        // Near the end, fewer than 3.
        assertEquals(listOf(18), anchorIndices(pts, 18).take(1))
        assertEquals(listOf(20), anchorIndices(pts, 20))
    }
}
