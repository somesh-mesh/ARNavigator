package com.somesh.arnav.data

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Phone heading (true north, degrees 0..360) for a phone held upright in portrait.
 * Sensors are registered only while a flow is collected; collect with a lifecycle-aware
 * collector so listeners are removed when the screen pauses.
 */
class HeadingProvider(context: Context) {
    private val sensors = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    @Volatile private var declinationDeg = 0f

    /** Call with fresh fixes so magnetic north is corrected to true north. */
    fun updateLocation(loc: Location) {
        declinationDeg = GeomagneticField(
            loc.latitude.toFloat(), loc.longitude.toFloat(), loc.altitude.toFloat(), loc.time,
        ).declination
    }

    val headings: Flow<Float> = callbackFlow {
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) { close(); return@callbackFlow }
        val r = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        var sinS = 0.0
        var cosS = 0.0
        var initialised = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val az = orientation[0].toDouble() + Math.toRadians(declinationDeg.toDouble())
                // Low-pass on the unit vector, not on degrees (which jump at 0/360).
                if (!initialised) {
                    sinS = sin(az); cosS = cos(az); initialised = true
                } else {
                    sinS += ALPHA * (sin(az) - sinS)
                    cosS += ALPHA * (cos(az) - cosS)
                }
                val deg = ((Math.toDegrees(atan2(sinS, cosS)) + 360.0) % 360.0).toFloat()
                trySend(deg)
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { sensors.unregisterListener(listener) }
    }.conflate()

    /** SensorManager.SENSOR_STATUS_* of the magnetometer. */
    val magneticAccuracy: Flow<Int> = callbackFlow {
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (sensor == null) { close(); return@callbackFlow }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { trySend(e.accuracy) }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) { trySend(accuracy) }
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensors.unregisterListener(listener) }
    }.distinctUntilChanged()

    private companion object {
        const val ALPHA = 0.15
    }
}
