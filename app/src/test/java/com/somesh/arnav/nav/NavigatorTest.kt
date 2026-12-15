package com.somesh.arnav.nav

import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.data.Route
import com.somesh.arnav.data.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorTest {
    // ~1 m in degrees at the equator.
    private val m = 1.0 / (Math.toRadians(1.0) * Geo.EARTH_RADIUS_M)

    /** L-shaped route: 100 m north (points every 20 m), then 100 m east. */
    private val points = (0..5).map { LatLng(it * 20 * m, 0.0) } +
        (1..5).map { LatLng(100 * m, it * 20 * m) }
    private val route = Route(
        points = points,
        steps = listOf(
            Step(points[0], "Head out"),
            Step(points[5], "Turn right"),
            Step(points.last(), "Arrive at your destination"),
        ),
        distanceM = 200.0,
        durationS = 150.0,
    )

    @Test
    fun targetIsAheadAndPointsAlongRoute() {
        val nav = Navigator(route)
        val u = nav.update(LatLng(0.0, 0.0))
        assertEquals(1, u.targetIndex)
        assertTrue(u.distanceToTargetM >= Navigator.MIN_TARGET_AHEAD_M)
        assertEquals(0.0, u.bearingToTargetDeg, 1.0)
        assertEquals("Turn right", u.nextStep?.instruction)
        assertEquals(100.0, u.distanceToNextStepM, 1.0)
    }

    @Test
    fun targetAdvancesWithin12m() {
        val nav = Navigator(route)
        val u = nav.update(LatLng(15 * m, 0.0)) // 5 m from point 1
        assertEquals(2, u.targetIndex)
        assertEquals(25.0, u.distanceToTargetM, 1.0)
    }

    @Test
    fun afterTurnArrowPointsEast() {
        val nav = Navigator(route)
        nav.update(LatLng(0.0, 0.0))
        val u = nav.update(LatLng(100 * m, 5 * m))
        assertEquals(90.0, u.bearingToTargetDeg, 2.0)
        assertEquals("Arrive at your destination", u.nextStep?.instruction)
    }

    @Test
    fun targetNeverMovesBackwards() {
        val nav = Navigator(route)
        nav.update(LatLng(100 * m, 30 * m))
        val back = nav.update(LatLng(40 * m, 0.0))
        assertTrue(back.targetIndex >= 7)
    }

    @Test
    fun arrivesWithin15m() {
        val nav = Navigator(route)
        assertFalse(nav.update(LatLng(100 * m, 80 * m)).arrived)
        assertTrue(nav.update(LatLng(100 * m, 90 * m)).arrived)
    }

    @Test
    fun reroutesAfterThreeOffRouteFixes() {
        val nav = Navigator(route)
        val off = LatLng(50 * m, 60 * m) // 60 m from the north leg, >40 m from the east leg
        assertFalse(nav.update(off).needsReroute)
        assertFalse(nav.update(off).needsReroute)
        val third = nav.update(off)
        assertTrue(third.needsReroute)
        assertTrue(third.distanceFromRouteM > Navigator.OFF_ROUTE_M)
    }

    @Test
    fun backOnRouteResetsOffRouteCount() {
        val nav = Navigator(route)
        val off = LatLng(50 * m, 60 * m)
        nav.update(off)
        nav.update(off)
        assertFalse(nav.update(LatLng(50 * m, 0.0)).needsReroute)
        assertFalse(nav.update(off).needsReroute)
        assertNotNull(nav.update(off))
    }
}
