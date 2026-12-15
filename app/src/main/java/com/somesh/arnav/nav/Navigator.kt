package com.somesh.arnav.nav

import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.data.Route
import com.somesh.arnav.data.Step

/** What the UI needs after each GPS fix. */
data class NavUpdate(
    val targetIndex: Int,
    val target: LatLng,
    val distanceToTargetM: Double,
    val bearingToTargetDeg: Double,
    /** Next maneuver ahead of the user, or null once past the last one. */
    val nextStep: Step?,
    /** Along-route distance from the user to [nextStep]. */
    val distanceToNextStepM: Double,
    val distanceToDestinationM: Double,
    val distanceFromRouteM: Double,
    val arrived: Boolean,
    /** True once the user has been off route for [Navigator.OFF_ROUTE_FIXES] fixes in a row. */
    val needsReroute: Boolean,
)

/**
 * Follows a [Route] fix by fix. Plain Kotlin so it can be unit-tested.
 *
 * - target = next route point at least [MIN_TARGET_AHEAD_M] ahead; it advances when the user
 *   is within [ADVANCE_RADIUS_M] of it, and never moves backwards.
 * - arrived when within [ARRIVE_RADIUS_M] of the last point.
 * - off route when more than [OFF_ROUTE_M] from the nearest segment for
 *   [OFF_ROUTE_FIXES] consecutive fixes.
 */
class Navigator(val route: Route) {
    private val points = route.points
    private val last = points.lastIndex

    var targetIndex = 1
        private set
    private var offRouteCount = 0
    private var arrived = false

    /** Route point index nearest each step's maneuver (monotonic). */
    private val stepPointIndex: IntArray = stepPointIndices(route)

    /** Cumulative along-route distance to each point. */
    private val cumulative: DoubleArray = DoubleArray(points.size).also {
        for (i in 1..last) it[i] = it[i - 1] + Geo.distanceM(points[i - 1], points[i])
    }

    fun update(pos: LatLng): NavUpdate {
        val toDestination = Geo.distanceM(pos, points[last])
        if (toDestination <= ARRIVE_RADIUS_M) arrived = true

        // Off-route check against every segment.
        var nearestAll = Double.MAX_VALUE
        for (i in 0 until last) {
            nearestAll = minOf(nearestAll, Geo.distanceToSegmentM(pos, points[i], points[i + 1]))
        }
        var needsReroute = false
        if (!arrived && nearestAll > OFF_ROUTE_M) {
            offRouteCount++
            if (offRouteCount >= OFF_ROUTE_FIXES) {
                needsReroute = true
                offRouteCount = 0
            }
        } else {
            offRouteCount = 0
        }

        // Progress: nearest segment at or after the current target's segment, so we never
        // snap back to an earlier part of a route that doubles back on itself.
        if (nearestAll <= OFF_ROUTE_M) {
            val searchFrom = (targetIndex - 1).coerceAtLeast(0)
            var bestSeg = searchFrom
            var bestD = Double.MAX_VALUE
            for (i in searchFrom until last) {
                val d = Geo.distanceToSegmentM(pos, points[i], points[i + 1])
                if (d < bestD) { bestD = d; bestSeg = i }
            }
            targetIndex = maxOf(targetIndex, bestSeg + 1)
        }
        while (targetIndex < last &&
            Geo.distanceM(pos, points[targetIndex]).let { it < ADVANCE_RADIUS_M || it < MIN_TARGET_AHEAD_M }
        ) {
            targetIndex++
        }

        val target = points[targetIndex]
        val toTarget = Geo.distanceM(pos, target)

        // Next maneuver strictly ahead of the user (skip "depart").
        var stepIdx = -1
        for (i in route.steps.indices) {
            if (i == 0 && route.steps.size > 1) continue
            if (stepPointIndex[i] >= targetIndex) { stepIdx = i; break }
        }
        val nextStep = route.steps.getOrNull(stepIdx)
        val toStep = if (stepIdx >= 0) {
            toTarget + (cumulative[stepPointIndex[stepIdx]] - cumulative[targetIndex])
        } else toDestination

        return NavUpdate(
            targetIndex = targetIndex,
            target = target,
            distanceToTargetM = toTarget,
            bearingToTargetDeg = Geo.bearingDeg(pos, target),
            nextStep = nextStep,
            distanceToNextStepM = toStep,
            distanceToDestinationM = toDestination,
            distanceFromRouteM = nearestAll,
            arrived = arrived,
            needsReroute = needsReroute,
        )
    }

    companion object {
        /** For each step, the index of the route point nearest its maneuver (monotonic). */
        fun stepPointIndices(route: Route): IntArray {
            val points = route.points
            var from = 0
            return IntArray(route.steps.size) { i ->
                val loc = route.steps[i].location
                var best = from
                var bestD = Double.MAX_VALUE
                for (j in from..points.lastIndex) {
                    val d = Geo.distanceM(loc, points[j])
                    if (d < bestD) { bestD = d; best = j }
                }
                from = best
                best
            }
        }

        const val MIN_TARGET_AHEAD_M = 10.0
        const val ADVANCE_RADIUS_M = 12.0
        const val ARRIVE_RADIUS_M = 15.0
        const val OFF_ROUTE_M = 40.0
        const val OFF_ROUTE_FIXES = 3
    }
}
