package com.somesh.arnav.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

interface NominatimApi {
    /**
     * viewbox + bounded=0 biases results toward the box without excluding places outside it.
     * viewbox format: left,top,right,bottom (lng,lat,lng,lat).
     */
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 8,
        @Query("viewbox") viewbox: String? = null,
        @Query("bounded") bounded: Int = 0,
    ): List<NominatimPlace>
}

@Serializable
data class NominatimPlace(
    @SerialName("place_id") val placeId: Long,
    val lat: String,
    val lon: String,
    @SerialName("display_name") val displayName: String,
    val name: String? = null,
) {
    fun toDestination() = Destination(
        name = name?.takeIf { it.isNotBlank() } ?: displayName.substringBefore(","),
        lat = lat.toDouble(),
        lng = lon.toDouble(),
    )
}

/** Builds a ~0.1° (≈11 km) viewbox around the user, for Nominatim's location bias. */
fun viewboxAround(lat: Double, lng: Double, deltaDeg: Double = 0.1): String =
    "${lng - deltaDeg},${lat + deltaDeg},${lng + deltaDeg},${lat - deltaDeg}"
