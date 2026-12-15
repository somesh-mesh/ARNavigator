package com.somesh.arnav.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OsrmParsingTest {
    private fun sample(): String =
        requireNotNull(javaClass.classLoader?.getResource("osrm_foot_route.json")).readText()

    @Test
    fun parsesTotalsGeometryAndSteps() {
        val route = parseOsrmRoute(sample())

        assertEquals(844.8, route.distanceM, 0.01)
        assertEquals(675.8, route.durationS, 0.01)
        assertEquals(50, route.points.size)
        // GeoJSON is [lng, lat]; make sure we swapped them.
        assertEquals(12.971813, route.points.first().lat, 1e-6)
        assertEquals(77.594695, route.points.first().lng, 1e-6)

        assertEquals(5, route.steps.size)
        assertEquals(LatLng(12.971528, 77.595355), route.steps[1].location)
        assertEquals("Turn left", route.steps[1].instruction)
        assertEquals(13.4, route.steps[1].distanceM, 0.01)
        assertEquals("Arrive at your destination", route.steps.last().instruction)
    }

    @Test(expected = RouteException::class)
    fun noRouteThrows() {
        parseOsrmRoute("""{"code":"NoRoute","message":"Impossible route","routes":[]}""")
    }

    @Test
    fun instructionsIncludeStreetName() {
        assertEquals("Turn right onto MG Road", instructionFor("turn", "right", "MG Road"))
        assertEquals("Head out on MG Road", instructionFor("depart", "right", "MG Road"))
        assertEquals("Continue", instructionFor("new name", "straight", ""))
        assertTrue(instructionFor("fork", "slight left", "").startsWith("Bear left"))
    }
}
