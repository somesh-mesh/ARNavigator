package com.somesh.arnav.data

data class LatLng(val lat: Double, val lng: Double)

data class Destination(val name: String, val lat: Double, val lng: Double) {
    val latLng get() = LatLng(lat, lng)
}

/**
 * [distanceM] is the length of the stretch that follows this maneuver. [type] and [modifier]
 * are OSRM maneuver fields ("turn"/"left", "arrive"/null…), used for turn icons.
 */
data class Step(
    val location: LatLng,
    val instruction: String,
    val distanceM: Double = 0.0,
    val type: String = "",
    val modifier: String? = null,
)

data class Route(
    val points: List<LatLng>,
    val steps: List<Step>,
    val distanceM: Double,
    val durationS: Double,
)
