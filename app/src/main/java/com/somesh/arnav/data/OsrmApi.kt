package com.somesh.arnav.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * OSRM route service. Base URL is the FOSSGIS foot instance
 * (https://routing.openstreetmap.de/routed-foot/): the router.project-osrm.org demo server
 * ignores the profile and always returns car routes.
 */
interface OsrmApi {
    /** [coordinates] is "lng,lat;lng,lat". */
    @GET("route/v1/foot/{coordinates}")
    suspend fun route(
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
        @Query("steps") steps: Boolean = true,
    ): OsrmResponse
}

fun osrmCoordinates(from: LatLng, to: LatLng): String =
    "${from.lng},${from.lat};${to.lng},${to.lat}"

@Serializable
data class OsrmResponse(
    val code: String,
    val message: String? = null,
    val routes: List<OsrmRoute> = emptyList(),
)

@Serializable
data class OsrmRoute(
    val distance: Double,
    val duration: Double,
    val geometry: OsrmGeometry,
    val legs: List<OsrmLeg> = emptyList(),
)

@Serializable
data class OsrmGeometry(val coordinates: List<List<Double>>)

@Serializable
data class OsrmLeg(val steps: List<OsrmStep> = emptyList())

@Serializable
data class OsrmStep(
    val distance: Double = 0.0,
    val name: String = "",
    val maneuver: OsrmManeuver,
)

@Serializable
data class OsrmManeuver(
    val location: List<Double>,
    val type: String,
    val modifier: String? = null,
)

class RouteException(message: String) : Exception(message)

/** Converts an OSRM response to our [Route]. Throws [RouteException] if there is no route. */
fun OsrmResponse.toRoute(): Route {
    if (code != "Ok") throw RouteException(message ?: "Routing failed ($code)")
    val r = routes.firstOrNull() ?: throw RouteException("No walking route found")
    val points = r.geometry.coordinates.map { LatLng(lat = it[1], lng = it[0]) }
    if (points.size < 2) throw RouteException("Route has no geometry")
    val steps = r.legs.flatMap { it.steps }.map { s ->
        Step(
            location = LatLng(lat = s.maneuver.location[1], lng = s.maneuver.location[0]),
            instruction = instructionFor(s.maneuver.type, s.maneuver.modifier, s.name),
            distanceM = s.distance,
            type = s.maneuver.type,
            modifier = s.maneuver.modifier,
        )
    }
    return Route(points = points, steps = steps, distanceM = r.distance, durationS = r.duration)
}

private val osrmJson = Json { ignoreUnknownKeys = true }

fun parseOsrmRoute(json: String, parser: Json = osrmJson): Route =
    parser.decodeFromString(OsrmResponse.serializer(), json).toRoute()

/** OSRM gives maneuver types, not text; build a short English instruction. */
internal fun instructionFor(type: String, modifier: String?, name: String): String {
    val onto = if (name.isNotBlank()) " onto $name" else ""
    val along = if (name.isNotBlank()) " on $name" else ""
    val dir = when (modifier) {
        "uturn" -> "Make a U-turn"
        "sharp right" -> "Turn sharp right"
        "right" -> "Turn right"
        "slight right" -> "Bear right"
        "straight" -> "Go straight"
        "slight left" -> "Bear left"
        "left" -> "Turn left"
        "sharp left" -> "Turn sharp left"
        else -> "Continue"
    }
    return when (type) {
        "depart" -> "Head out$along"
        "arrive" -> "Arrive at your destination"
        "roundabout", "rotary" -> "Enter the roundabout$along"
        "exit roundabout", "exit rotary" -> "Exit the roundabout$onto"
        "continue", "new name" -> if (modifier == null || modifier == "straight") "Continue$along" else "$dir$onto"
        else -> "$dir$onto"
    }
}
