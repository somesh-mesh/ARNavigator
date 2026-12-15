package com.somesh.arnav.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import kotlin.math.max
import kotlin.math.tan

/**
 * The back camera's field of view along the sensor's long side (= the screen's vertical in
 * portrait), in degrees. Falls back to a typical 65° if the camera can't be queried.
 */
fun backCameraLongSideFovDeg(context: Context): Float = runCatching {
    val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = cm.cameraIdList.first {
        cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
            CameraCharacteristics.LENS_FACING_BACK
    }
    val ch = cm.getCameraCharacteristics(id)
    val focal = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    val sensor = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    val long = max(sensor.width, sensor.height)
    Math.toDegrees(2 * kotlin.math.atan(long / (2 * focal).toDouble())).toFloat()
}.getOrDefault(65f)

/**
 * Focal length in view pixels for a 4:3 camera image shown "fill centre" (cropped to cover
 * the view) in a portrait view of [viewW] x [viewH].
 */
fun focalPx(longSideFovDeg: Float, viewW: Float, viewH: Float): Float {
    // Displayed image size after scaling to cover the view (image is 3:4 in portrait).
    val scale = max(viewW / 3f, viewH / 4f)
    val imageLongPx = 4f * scale
    return (imageLongPx / 2f) / tan(Math.toRadians(longSideFovDeg / 2.0)).toFloat()
}
