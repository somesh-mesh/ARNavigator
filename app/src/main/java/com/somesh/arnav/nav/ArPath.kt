package com.somesh.arnav.nav

import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on the ground in metres from the user: East, North (true north). */
data class Enu(val e: Double, val n: Double)

/** A point on the ground, along-route distance [alongM] from the user. */
data class PathDot(val pos: Enu, val alongM: Double)

/** A projected screen point; [depthM] is the distance in front of the camera. */
data class ScreenPoint(val x: Float, val y: Float, val depthM: Float)

/**
 * Pure math for drawing the route on the camera image from GPS + phone orientation
 * ("sensor AR"). Unit-tested; no Android types.
 */
object ArPath {
    /** Typical eye-to-ground height of a phone held in front of the chest. */
    const val CAMERA_HEIGHT_M = 1.4

    fun toEnu(origin: LatLng, p: LatLng): Enu {
        val mPerDegLat = Math.toRadians(1.0) * Geo.EARTH_RADIUS_M
        val mPerDegLng = mPerDegLat * cos(Math.toRadians(origin.lat))
        return Enu((p.lng - origin.lng) * mPerDegLng, (p.lat - origin.lat) * mPerDegLat)
    }

    /**
     * Dots every [spacingM] along the polyline user -> points[targetIndex] -> … -> end, up to
     * [maxM] ahead. [phase] (0..1) shifts every dot forward by a fraction of the spacing, so
     * animating it makes the trail flow toward the destination.
     */
    fun dots(
        user: LatLng,
        points: List<LatLng>,
        targetIndex: Int,
        spacingM: Double = 2.0,
        maxM: Double = 45.0,
        phase: Double = 0.0,
    ): List<PathDot> {
        if (points.isEmpty()) return emptyList()
        val poly = buildList {
            add(Enu(0.0, 0.0))
            for (i in targetIndex.coerceIn(0, points.lastIndex)..points.lastIndex) add(toEnu(user, points[i]))
        }
        val out = mutableListOf<PathDot>()
        var next = spacingM * (phase.coerceIn(0.0, 1.0)).let { if (it == 0.0) 1.0 else it }
        var walked = 0.0
        for (i in 0 until poly.lastIndex) {
            val a = poly[i]
            val b = poly[i + 1]
            val len = sqrt((b.e - a.e) * (b.e - a.e) + (b.n - a.n) * (b.n - a.n))
            if (len == 0.0) continue
            while (next <= walked + len && next <= maxM) {
                val t = (next - walked) / len
                out += PathDot(Enu(a.e + t * (b.e - a.e), a.n + t * (b.n - a.n)), next)
                next += spacingM
            }
            walked += len
            if (next > maxM) break
        }
        return out
    }

    /**
     * Projects a ground point ([up] metres relative to the camera, default the ground) into
     * the camera image.
     *
     * [rotation] is Android's row-major device->world matrix (East, North, Up, magnetic north),
     * [declinationDeg] corrects our true-north coordinates into that frame. The back camera
     * looks along device -Z with +X right and +Y up in portrait. [focalPx] is the focal length
     * in view pixels; ([cx], [cy]) the view centre. Returns null for points behind the camera
     * or closer than [minDepthM].
     */
    fun project(
        p: Enu,
        rotation: FloatArray,
        declinationDeg: Float,
        focalPx: Float,
        cx: Float,
        cy: Float,
        up: Double = -CAMERA_HEIGHT_M,
        minDepthM: Double = 0.5,
    ): ScreenPoint? {
        // True -> magnetic frame: a bearing b becomes b - D, i.e. rotate CCW by D.
        val d = Math.toRadians(declinationDeg.toDouble())
        val we = p.e * cos(d) - p.n * sin(d)
        val wn = p.e * sin(d) + p.n * cos(d)
        val wu = up
        val r = rotation
        // device = R^T * world
        val dx = r[0] * we + r[3] * wn + r[6] * wu
        val dy = r[1] * we + r[4] * wn + r[7] * wu
        val dz = r[2] * we + r[5] * wn + r[8] * wu
        val depth = -dz
        if (depth < minDepthM) return null
        return ScreenPoint(
            x = (cx + focalPx * dx / depth).toFloat(),
            y = (cy - focalPx * dy / depth).toFloat(),
            depthM = depth.toFloat(),
        )
    }

    /** Point [distM] from [from] toward compass [bearingDeg]. */
    fun offset(from: Enu, bearingDeg: Double, distM: Double): Enu {
        val b = Math.toRadians(bearingDeg)
        return Enu(from.e + distM * sin(b), from.n + distM * cos(b))
    }

    fun bearing(a: Enu, b: Enu): Double =
        (Math.toDegrees(kotlin.math.atan2(b.e - a.e, b.n - a.n)) + 360.0) % 360.0

    /** A flat chevron lying on the ground at [center], pointing toward [bearingDeg]. */
    fun chevron(center: Enu, bearingDeg: Double, lengthM: Double = 2.4, widthM: Double = 2.0): List<Enu> {
        val tip = offset(center, bearingDeg, lengthM / 2)
        val back = offset(center, bearingDeg + 180, lengthM / 2)
        val notch = offset(center, bearingDeg + 180, lengthM * 0.1)
        val left = offset(back, bearingDeg - 90, widthM / 2)
        val right = offset(back, bearingDeg + 90, widthM / 2)
        return listOf(tip, right, notch, left)
    }
}
