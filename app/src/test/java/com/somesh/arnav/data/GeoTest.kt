package com.somesh.arnav.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Distances within 1 m, bearings within 1°. */
class GeoTest {
    private val oneDegreeM = Math.toRadians(1.0) * Geo.EARTH_RADIUS_M // ≈ 111 195 m

    @Test
    fun oneDegreeAlongMeridianAndEquator() {
        assertEquals(oneDegreeM, Geo.distanceM(LatLng(0.0, 0.0), LatLng(1.0, 0.0)), 1.0)
        assertEquals(oneDegreeM, Geo.distanceM(LatLng(0.0, 0.0), LatLng(0.0, 1.0)), 1.0)
    }

    @Test
    fun knownPairs() {
        // London -> Paris: 343.56 km, 148.1°
        val london = LatLng(51.5074, -0.1278)
        val paris = LatLng(48.8566, 2.3522)
        assertEquals(343_556.5, Geo.distanceM(london, paris), 1.0)
        assertEquals(148.116, Geo.bearingDeg(london, paris), 1.0)

        // Land's End -> John o' Groats (classic reference): 968.9 km, 009°07′
        val landsEnd = LatLng(50.06639, -5.71472)
        val johnOGroats = LatLng(58.64389, -3.07)
        assertEquals(968_854.9, Geo.distanceM(landsEnd, johnOGroats), 1.0)
        assertEquals(9.12, Geo.bearingDeg(landsEnd, johnOGroats), 1.0)

        // Walking scale, Bengaluru: 608.5 m, 51.6°
        val a = LatLng(12.9716, 77.5946)
        val b = LatLng(12.9750, 77.5990)
        assertEquals(608.5, Geo.distanceM(a, b), 1.0)
        assertEquals(51.586, Geo.bearingDeg(a, b), 1.0)
    }

    @Test
    fun cardinalBearings() {
        val o = LatLng(0.0, 0.0)
        assertEquals(0.0, Geo.bearingDeg(o, LatLng(1.0, 0.0)), 1.0)
        assertEquals(90.0, Geo.bearingDeg(o, LatLng(0.0, 1.0)), 1.0)
        assertEquals(180.0, Geo.bearingDeg(o, LatLng(-1.0, 0.0)), 1.0)
        assertEquals(270.0, Geo.bearingDeg(o, LatLng(0.0, -1.0)), 1.0)
    }

    @Test
    fun normalize() {
        assertEquals(-170.0, Geo.normalize180(190.0), 1e-9)
        assertEquals(170.0, Geo.normalize180(-190.0), 1e-9)
        assertEquals(10.0, Geo.normalize180(370.0), 1e-9)
        assertEquals(-20.0, Geo.normalize180(10.0 - 30.0), 1e-9)
        assertEquals(20.0, Geo.normalize180(10.0 - 350.0), 1e-9)
    }

    @Test
    fun distanceToSegment() {
        val a = LatLng(0.0, 0.0)
        val b = LatLng(0.0, 0.001) // ≈111 m east
        val p = LatLng(0.0002, 0.0005) // ≈22 m north of the middle
        assertEquals(0.0002 * oneDegreeM, Geo.distanceToSegmentM(p, a, b), 0.5)
        // Beyond the end -> distance to the endpoint.
        val q = LatLng(0.0, 0.002)
        assertEquals(Geo.distanceM(q, b), Geo.distanceToSegmentM(q, a, b), 0.5)
    }
}
