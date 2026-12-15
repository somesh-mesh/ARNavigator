package com.somesh.arnav.ui

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Earth
import com.google.ar.core.TrackingState
import com.google.ar.core.VpsAvailability
import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.LatLng
import io.github.sceneview.ar.ARScene
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.rememberNodes
import io.github.sceneview.utils.readBuffer
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

/** What the Geospatial layer reports to the overlay. */
data class GeoState(
    /** True while 3D arrows are shown; false means the overlay should show the 2D arrow. */
    val show3d: Boolean = false,
    val tracking: Boolean = false,
    val horizontalAccuracyM: Double? = null,
    val yawAccuracyDeg: Double? = null,
    val vps: VpsAvailability? = null,
    val anchors: Int = 0,
) {
    val statusText: String?
        get() = when {
            show3d -> null
            vps != null && vps != VpsAvailability.AVAILABLE ->
                "No AR coverage here — using compass arrow"
            else -> "Scan buildings around you" + (horizontalAccuracyM?.let { h ->
                " (±%.0f m, %.0f°)".format(h, yawAccuracyDeg ?: 0.0)
            } ?: "")
        }
}

/**
 * Polls ArCoreApk until it gives a definite answer. True only when ARCore is supported AND
 * installed: we never push the user to install it; without it they keep the 2D arrow.
 */
@Composable
fun rememberArCoreInstalled(context: Context): State<Boolean?> = produceState<Boolean?>(null) {
    repeat(20) {
        val a = ArCoreApk.getInstance().checkAvailability(context)
        if (!a.isTransient) {
            value = a == ArCoreApk.Availability.SUPPORTED_INSTALLED
            return@produceState
        }
        delay(200)
    }
    value = false
}

/**
 * ARCore Geospatial view: camera background plus a 3D dot trail on terrain anchors along the
 * route ahead of [targetIndex], with turn arrows at [turnPointIndices]. Reports state through
 * [onState]; calls [onFailed] if the session or Geospatial mode cannot run, so the caller can
 * fall back to CameraX + sensor AR.
 */
@Composable
fun GeoArView(
    points: List<LatLng>?,
    turnPointIndices: Set<Int>,
    targetIndex: Int,
    onState: (GeoState) -> Unit,
    onFailed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val childNodes = rememberNodes()
    val currentPoints by rememberUpdatedState(points)
    val currentTarget by rememberUpdatedState(targetIndex)
    val currentTurns by rememberUpdatedState(turnPointIndices)
    val context = LocalContext.current
    val dotBuffer = remember { context.assets.readBuffer(DOT_MODEL) }
    val reportState by rememberUpdatedState(onState)
    val reportFailed by rememberUpdatedState(onFailed)

    // Mutable per-session bookkeeping; touched only on the main thread (session updates and
    // anchor callbacks both run there).
    val s = remember { GeoBookkeeping() }

    LaunchedEffect(Unit) { reportState(GeoState()) }

    ARScene(
        modifier = modifier,
        engine = engine,
        modelLoader = modelLoader,
        childNodes = childNodes,
        planeRenderer = false,
        sessionConfiguration = { session, config ->
            if (session.isGeospatialModeSupported(Config.GeospatialMode.ENABLED)) {
                config.geospatialMode = Config.GeospatialMode.ENABLED
            } else {
                s.failed = true
                reportFailed("This phone does not support ARCore Geospatial")
            }
            config.planeFindingMode = Config.PlaneFindingMode.DISABLED
            config.lightEstimationMode = Config.LightEstimationMode.DISABLED
        },
        onSessionFailed = { e ->
            Log.w(TAG, "ARCore session failed", e)
            s.failed = true
            reportFailed("AR unavailable: ${e.message ?: e::class.simpleName}")
        },
        onSessionUpdated = onUpdate@{ session, _ ->
            if (s.failed) return@onUpdate
            val earth = session.earth ?: return@onUpdate
            if (earth.earthState != Earth.EarthState.ENABLED) {
                s.failed = true
                reportFailed("Geospatial error: ${earth.earthState} (check ARCORE_API_KEY)")
                return@onUpdate
            }
            val now = SystemClock.elapsedRealtime()
            var hAcc: Double? = null
            var yawAcc: Double? = null
            val tracking = earth.trackingState == TrackingState.TRACKING
            if (tracking) {
                val pose = earth.cameraGeospatialPose
                hAcc = pose.horizontalAccuracy
                yawAcc = pose.orientationYawAccuracy
                if (!s.vpsRequested) {
                    s.vpsRequested = true
                    session.checkVpsAvailabilityAsync(pose.latitude, pose.longitude) { s.vps = it }
                }
                if (hAcc < MAX_H_ACCURACY_M && yawAcc < MAX_YAW_ACCURACY_DEG) s.lastGoodMs = now
            }
            // Keep 3D for up to 3 s of lost/poor tracking, then fall back to 2D.
            val show3d = s.lastGoodMs > 0 && now - s.lastGoodMs <= LOST_GRACE_MS

            val pts = currentPoints
            if (pts !== s.points) {
                // New route (e.g. after rerouting): drop every anchor.
                s.clear(childNodes)
                s.points = pts
            }
            s.target = currentTarget
            if (show3d && pts != null) {
                syncAnchors(earth, pts, currentTurns, s, childNodes, modelLoader, engine, dotBuffer)
            }
            s.nodes.values.forEach { it.isVisible = show3d }

            if (now - s.lastReportMs > 250) {
                s.lastReportMs = now
                reportState(GeoState(show3d, tracking, hAcc, yawAcc, s.vps, s.nodes.size))
            }
        },
    )
}

private class GeoBookkeeping {
    var failed = false
    var vpsRequested = false
    var vps: VpsAvailability? = null
    var lastGoodMs = 0L
    var lastReportMs = 0L
    var points: List<LatLng>? = null
    var target = 0
    val nodes = mutableMapOf<Int, AnchorNode>()
    val pending = mutableSetOf<Int>()
    val failedAt = mutableMapOf<Int, Long>()

    fun clear(childNodes: MutableList<io.github.sceneview.node.Node>) {
        nodes.values.forEach { childNodes.remove(it); it.destroy() }
        nodes.clear()
        pending.clear()
        failedAt.clear()
    }
}

/**
 * Route point indices to anchor: the start of the current segment, then consecutive points up
 * to [maxAheadM] ahead of the target. Each anchor carries the dots of the segment it starts.
 */
internal fun anchorIndices(
    points: List<LatLng>,
    targetIndex: Int,
    maxAheadM: Double = TRAIL_M,
    maxCount: Int = MAX_ANCHORS,
): List<Int> {
    if (points.isEmpty()) return emptyList()
    val target = targetIndex.coerceIn(0, points.lastIndex)
    // Start one point back: that anchor carries the dots of the segment the user is walking on.
    val out = mutableListOf((target - 1).coerceAtLeast(0))
    var along = 0.0
    var i = out.first() + 1
    while (i <= points.lastIndex && out.size < maxCount) {
        if (i > target) along += Geo.distanceM(points[i - 1], points[i])
        if (along > maxAheadM) break
        out += i
        i++
    }
    return out
}

private fun syncAnchors(
    earth: Earth,
    points: List<LatLng>,
    turnPointIndices: Set<Int>,
    s: GeoBookkeeping,
    childNodes: MutableList<io.github.sceneview.node.Node>,
    modelLoader: io.github.sceneview.loaders.ModelLoader,
    engine: com.google.android.filament.Engine,
    dotBuffer: ByteBuffer,
) {
    val wanted = anchorIndices(points, s.target).toSet()

    // Detach anchors that are behind the user (or no longer among the next ones).
    (s.nodes.keys - wanted).forEach { idx ->
        s.nodes.remove(idx)?.let { childNodes.remove(it); it.destroy() }
    }

    val now = SystemClock.elapsedRealtime()
    for (idx in wanted) {
        if (idx in s.nodes || idx in s.pending) continue
        if ((s.failedAt[idx] ?: 0L) + RETRY_MS > now) continue
        s.pending += idx
        val p = points[idx]
        // Face the next point (for the last point, keep the direction of the final segment).
        val bearing = if (idx < points.lastIndex) Geo.bearingDeg(p, points[idx + 1])
        else Geo.bearingDeg(points[idx - 1], p)
        val q = eusYawQuaternion(bearing)
        earth.resolveAnchorOnTerrainAsync(p.lat, p.lng, ALTITUDE_ABOVE_TERRAIN_M, q[0], q[1], q[2], q[3]) { anchor, state ->
            s.pending -= idx
            val stillWanted = s.points === points && idx in anchorIndices(points, s.target)
            if (state != Anchor.TerrainAnchorState.SUCCESS || !stillWanted) {
                if (state != Anchor.TerrainAnchorState.SUCCESS) {
                    Log.w(TAG, "Terrain anchor $idx failed: $state")
                    s.failedAt[idx] = SystemClock.elapsedRealtime()
                }
                anchor?.detach()
                return@resolveAnchorOnTerrainAsync
            }
            // The anchor faces the next point, so its local -Z runs along the segment.
            val segmentM = if (idx < points.lastIndex) Geo.distanceM(p, points[idx + 1]) else 0.0
            val dotCount = (segmentM / DOT_SPACING_M).toInt().coerceIn(1, 40)
            val node = AnchorNode(engine, anchor).apply {
                dotBuffer.rewind()
                modelLoader.createInstancedModel(dotBuffer, dotCount).forEachIndexed { k, instance ->
                    addChildNode(ModelNode(modelInstance = instance).apply {
                        position = Position(0f, 0f, -(k * DOT_SPACING_M).toFloat())
                    })
                }
                if (idx in turnPointIndices && idx < points.lastIndex) {
                    addChildNode(ModelNode(modelInstance = modelLoader.createModelInstance(ARROW_MODEL)).apply {
                        position = Position(0f, 0.03f, -0.9f)
                    })
                }
            }
            s.nodes[idx] = node
            childNodes += node
        }
    }
}

/**
 * Quaternion (x, y, z, w) in ARCore's East-Up-South frame that turns a model pointing along
 * -Z (north) to [bearingDeg] clockwise from north: a rotation of -bearing about +Y (up).
 */
internal fun eusYawQuaternion(bearingDeg: Double): FloatArray {
    val half = Math.toRadians(-bearingDeg) / 2
    return floatArrayOf(0f, sin(half).toFloat(), 0f, cos(half).toFloat())
}

private const val TAG = "GeoArView"
private const val ARROW_MODEL = "models/arrow.glb"
private const val DOT_MODEL = "models/dot.glb"
private const val DOT_SPACING_M = 1.5
private const val TRAIL_M = 40.0
private const val MAX_ANCHORS = 8
private const val ALTITUDE_ABOVE_TERRAIN_M = 0.1
private const val MAX_H_ACCURACY_M = 10.0
private const val MAX_YAW_ACCURACY_DEG = 15.0
private const val LOST_GRACE_MS = 3_000L
private const val RETRY_MS = 5_000L
