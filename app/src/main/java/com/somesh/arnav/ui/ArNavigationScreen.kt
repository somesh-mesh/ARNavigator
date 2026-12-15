package com.somesh.arnav.ui

import android.Manifest
import android.hardware.SensorManager
import android.location.Location
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.BuildConfig
import com.somesh.arnav.data.Geo
import com.somesh.arnav.data.HeadingProvider
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.nav.NavUpdate
import kotlinx.coroutines.delay

@Composable
fun ArNavigationScreen(vm: NavigationViewModel, modifier: Modifier = Modifier) {
    PermissionGate(
        required = listOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION),
        deniedMessage = "AR navigation needs the camera and precise location. Allow both in app settings.",
        modifier = modifier,
    ) {
        ArNavigationContent(vm, modifier)
    }
}

@Composable
private fun ArNavigationContent(vm: NavigationViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val destination by vm.destination.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()
    val nav by vm.nav.collectAsStateWithLifecycle()
    val location by vm.currentLocation.collectAsStateWithLifecycle()
    val rerouteMessage by vm.rerouteMessage.collectAsStateWithLifecycle()

    val headingProvider = remember { HeadingProvider(context) }
    // RESUMED: sensors and GPS stop as soon as the screen pauses.
    val heading by headingProvider.headings.collectAsStateWithLifecycle(
        initialValue = null, minActiveState = Lifecycle.State.RESUMED,
    )
    val magAccuracy by headingProvider.magneticAccuracy.collectAsStateWithLifecycle(
        initialValue = SensorManager.SENSOR_STATUS_ACCURACY_HIGH, minActiveState = Lifecycle.State.RESUMED,
    )

    LocationFeed(onLocation = { loc ->
        headingProvider.updateLocation(loc)
        vm.onNavLocation(loc)
    })

    // After process death the route is gone; fetch it again from the first fix.
    val hasFix = location != null
    LaunchedEffect(destination, hasFix) {
        location?.let { vm.ensureRoute(LatLng(it.latitude, it.longitude)) }
    }
    // If that failed (e.g. offline), keep retrying while the screen is open.
    LaunchedEffect(routeState is RouteState.Error) {
        while (vm.routeState.value is RouteState.Error) {
            delay(10_000)
            vm.retryRoute()
        }
    }

    // Step 7: ARCore Geospatial when a key is configured and ARCore is installed; any failure
    // (no Geospatial support, bad key, session error) drops back to CameraX + 2D arrow.
    val arInstalled by rememberArCoreInstalled(context)
    var geoFailure by rememberSaveable { mutableStateOf<String?>(null) }
    var force2d by rememberSaveable { mutableStateOf(false) }
    var geoState by remember { mutableStateOf(GeoState()) }
    val geoPossible = BuildConfig.HAS_ARCORE_KEY && arInstalled == true && geoFailure == null
    val useGeo = geoPossible && !force2d
    val readyRoute = (routeState as? RouteState.Ready)?.route

    Box(modifier.fillMaxSize()) {
        when {
            useGeo -> GeoArView(
                points = readyRoute?.points,
                targetIndex = nav?.targetIndex ?: 1,
                onState = { geoState = it },
                onFailed = { geoFailure = it },
                modifier = Modifier.fillMaxSize(),
            )
            // Wait for the ARCore check before opening the camera, so the two never fight over it.
            BuildConfig.HAS_ARCORE_KEY && arInstalled == null -> Unit
            else -> CameraPreview(Modifier.fillMaxSize())
        }
        val show3d = useGeo && geoState.show3d
        NavOverlay(
            destinationName = destination?.name,
            routeState = routeState,
            nav = nav,
            heading = heading,
            location = location,
            magAccuracy = magAccuracy,
            rerouteMessage = rerouteMessage,
            showArrow = !show3d,
            extraStatus = when {
                useGeo -> geoState.statusText
                geoFailure != null && !force2d -> "$geoFailure — using compass arrow"
                else -> null
            },
            debugExtra = if (useGeo) {
                "geo trk=${geoState.tracking} 3d=${geoState.show3d} anchors=${geoState.anchors}\n" +
                    "geo ±%s m yaw ±%s° vps=${geoState.vps}".format(
                        geoState.horizontalAccuracyM?.let { "%.1f".format(it) } ?: "—",
                        geoState.yawAccuracyDeg?.let { "%.1f".format(it) } ?: "—",
                    )
            } else "mode 2D",
        )
        if (geoPossible) {
            TextButton(
                onClick = { force2d = !force2d },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
            ) { Text(if (force2d) "Use 3D" else "Use 2D", color = Color.White) }
        }
    }
}

/** CameraX back-camera preview bound to the composable's lifecycle. */
@Composable
fun CameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        future.addListener({
            provider = future.get().also {
                it.unbindAll()
                it.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbind(preview) }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

@Composable
fun NavOverlay(
    destinationName: String?,
    routeState: RouteState,
    nav: NavUpdate?,
    heading: Float?,
    location: Location?,
    magAccuracy: Int,
    rerouteMessage: String?,
    showArrow: Boolean,
    extraStatus: String?,
    debugExtra: String? = null,
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val white = Color.White
            when {
                nav?.arrived == true -> Text(
                    "You have arrived", color = white,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                )
                nav != null -> {
                    Text(
                        nav.nextStep?.instruction ?: "Continue to destination",
                        color = white, style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "in ${formatDistance(nav.distanceToNextStepM)} · " +
                            "${formatDistance(nav.distanceToDestinationM)} to ${destinationName ?: "destination"}",
                        color = white,
                    )
                }
                routeState is RouteState.Error -> Text(routeState.message, color = Color(0xFFFF8A80))
                location == null -> Text("Waiting for GPS…", color = white)
                else -> Text("Loading route…", color = white)
            }
            location?.let {
                Text("GPS ±%.0f m".format(it.accuracy), color = white, style = MaterialTheme.typography.bodySmall)
            }
            val warn = Color(0xFFFFD54F)
            if (location != null && location.accuracy > WEAK_GPS_M) Text("Weak GPS", color = warn)
            if (magAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
            ) Text("Calibrate compass (move phone in a figure-8)", color = warn)
            rerouteMessage?.let { Text(it, color = warn) }
            extraStatus?.let { Text(it, color = warn) }
        }

        if (showArrow && nav != null && !nav.arrived && heading != null) {
            val relative = Geo.normalize180(nav.bearingToTargetDeg.toFloat() - heading)
            DirectionArrow(relative, Modifier.align(Alignment.Center).size(180.dp))
        }

        if (BuildConfig.DEBUG) {
            DebugOverlay(nav, heading, location, magAccuracy, debugExtra, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** Arrow rotated by [relativeDeg] (-180..180), animated along the shortest path. */
@Composable
fun DirectionArrow(relativeDeg: Float, modifier: Modifier = Modifier) {
    // Accumulate unwrapped angles so 179° -> -179° turns 2°, not 358°.
    var unwrapped by remember { mutableFloatStateOf(relativeDeg) }
    LaunchedEffect(relativeDeg) {
        unwrapped += Geo.normalize180(relativeDeg - unwrapped)
    }
    val angle by animateFloatAsState(unwrapped, tween(250), label = "arrow")
    Canvas(modifier.graphicsLayer { rotationZ = angle }) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w / 2, 0f)
            lineTo(w, h * 0.55f)
            lineTo(w * 0.66f, h * 0.55f)
            lineTo(w * 0.66f, h)
            lineTo(w * 0.34f, h)
            lineTo(w * 0.34f, h * 0.55f)
            lineTo(0f, h * 0.55f)
            close()
        }
        drawPath(path, Color(0xE600E5FF))
        drawPath(path, Color.White, style = Stroke(width = 4.dp.toPx()))
        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(w / 2, h / 2))
    }
}

/** Debug builds only: raw values for field testing. */
@Composable
private fun DebugOverlay(
    nav: NavUpdate?,
    heading: Float?,
    location: Location?,
    magAccuracy: Int,
    extra: String?,
    modifier: Modifier,
) {
    val lines = buildList {
        add("heading %s°".format(heading?.let { "%.1f".format(it) } ?: "—"))
        add("bearing %s°".format(nav?.let { "%.1f".format(it.bearingToTargetDeg) } ?: "—"))
        if (nav != null && heading != null) {
            add("rel %.1f°".format(Geo.normalize180(nav.bearingToTargetDeg.toFloat() - heading)))
        }
        add("gps ±%s m".format(location?.let { "%.1f".format(it.accuracy) } ?: "—"))
        add("mag acc $magAccuracy")
        nav?.let {
            add("target #${it.targetIndex} (%.1f m)".format(it.distanceToTargetM))
            add("off-route %.1f m".format(it.distanceFromRouteM))
        }
        extra?.let { add(it) }
    }
    Text(
        lines.joinToString("\n"),
        color = Color.Green,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier.padding(8.dp).background(Color.Black.copy(alpha = 0.6f)).padding(6.dp),
    )
}

private const val WEAK_GPS_M = 25f
