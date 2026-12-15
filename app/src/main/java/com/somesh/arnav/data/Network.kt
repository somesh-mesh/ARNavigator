package com.somesh.arnav.data

import com.somesh.arnav.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object Network {
    /** Nominatim's usage policy asks for an identifying User-Agent with contact info. */
    val userAgent: String = BuildConfig.NOMINATIM_CONTACT
        .takeIf { it.isNotBlank() }
        ?.let { "ARNavigator/0.1 ($it)" }
        ?: "ARNavigator/0.1"

    val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
        }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun retrofit(baseUrl: String) = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val nominatim: NominatimApi by lazy {
        retrofit("https://nominatim.openstreetmap.org/").create(NominatimApi::class.java)
    }

    val osrm: OsrmApi by lazy {
        retrofit("https://routing.openstreetmap.de/routed-foot/").create(OsrmApi::class.java)
    }
}
