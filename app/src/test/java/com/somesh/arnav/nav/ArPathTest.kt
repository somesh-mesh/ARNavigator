package com.somesh.arnav.nav

import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArPathTest {
    private val m = 1.0 / (Math.toRadians(1.0) * Geo.EARTH_RADIUS_M)

    /** Phone upright, camera facing magnetic north: device x=E, y=Up, z=South. */
    private val facingNorth = floatArrayOf(
        1f, 0f, 0f,
        0f, 0f, -1f,
        0f, 1f, 0f,
    )

    @Test
    fun pointAheadProjectsBelowCentre() {
        val p = ArPath.project(Enu(0.0, 10.0), facingNorth, 0f, focalPx = 1000f, cx = 500f, cy = 1000f)
        assertNotNull(p)
        assertEquals(500f, p!!.x, 0.01f)
        assertEquals(1000f + 1000f * 1.4f / 10f, p.y, 0.01f)
        assertEquals(10f, p.depthM, 0.01f)
    }

    @Test
    fun pointToTheEastIsRightOfCentre() {
        val p = ArPath.project(Enu(2.0, 10.0), facingNorth, 0f, 1000f, 500f, 1000f)!!
        assertEquals(500f + 200f, p.x, 0.01f)
    }

    @Test
    fun pointBehindIsHidden() {
        assertNull(ArPath.project(Enu(0.0, -10.0), facingNorth, 0f, 1000f, 500f, 1000f))
    }

    @Test
    fun declinationShiftsPoints() {
        // Magnetic north is 90° east of true north: the camera faces true east, so a point
        // 10 m true-east is dead ahead.
        val p = ArPath.project(Enu(10.0, 0.0), facingNorth, 90f, 1000f, 500f, 1000f)!!
        assertEquals(500f, p.x, 0.01f)
        assertEquals(10f, p.depthM, 0.01f)
    }

    @Test
    fun dotsAreEvenlySpacedAlongRoute() {
        val user = LatLng(0.0, 0.0)
        // 10 m north then 10 m east.
        val pts = listOf(user, LatLng(10 * m, 0.0), LatLng(10 * m, 10 * m))
        val dots = ArPath.dots(user, pts, targetIndex = 1, spacingM = 2.0, maxM = 45.0)
        assertEquals(10, dots.size) // 2, 4, … 20
        assertEquals(0.0, dots[0].pos.e, 0.01); assertEquals(2.0, dots[0].pos.n, 0.01)
        assertEquals(10.0, dots.last().pos.e, 0.01) // last dot at 20 m: (10, 10)
        assertEquals(10.0, dots.last().pos.n, 0.01)
        assertTrue(dots.zipWithNext().all { (a, b) -> b.alongM - a.alongM == 2.0 })
    }

    @Test
    fun dotsStopAtMaxDistance() {
        val user = LatLng(0.0, 0.0)
        val pts = listOf(user, LatLng(500 * m, 0.0))
        val dots = ArPath.dots(user, pts, 1, spacingM = 2.0, maxM = 30.0, phase = 0.5)
        assertEquals(1.0, dots.first().alongM, 1e-9)
        assertTrue(dots.last().alongM <= 30.0)
    }

    @Test
    fun chevronPointsAlongBearing() {
        val c = ArPath.chevron(Enu(0.0, 0.0), 90.0, lengthM = 2.0, widthM = 2.0)
        assertEquals(1.0, c[0].e, 1e-9) // tip 1 m east
        assertEquals(0.0, c[0].n, 1e-9)
    }
}
