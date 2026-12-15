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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.somesh.arnav.nav.Navigator
import com.somesh.arnav.ui.theme.ArColors
import kotlinx.coroutines.delay

@Composable
fun ArNavigationScreen(vm: NavigationViewModel, onExit: () -> Unit, modifier: Modifier = Modifier) {
    PermissionGate(
        required = listOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION),
        deniedMessage = "AR navigation needs the camera and precise location. Allow both in app settings.",
        modifier = modifier.statusBarsPadding(),
    ) {
        ArNavigationContent(vm, onExit, modifier)
    }
}

@Composable
private fun ArNavigationContent(vm: NavigationViewModel, onExit: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val destination by vm.destination.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()
    val nav by vm.nav.collectAsStateWithLifecycle()
    val location by vm.currentLocation.collectAsStateWithLifecycle()
    val rerouteMessage by vm.rerouteMessage.collectAsStateWithLifecycle()

    val headingProvider = remember { HeadingProvider(context) }
    // RESUMED: sensors and GPS stop as soon as the screen pauses.
    val orientation by headingProvider.orientation.collectAsStateWithLifecycle(
        initialValue = null, minActiveState = Lifecycle.State.RESUMED,
    )
    val magAccuracy by headingProvider.magneticAccuracy.collectAsStateWithLifecycle(
        initialValue = SensorManager.SENSOR_STATUS_ACCURACY_HIGH, minActiveState = Lifecycle.State.RESUMED,
    )
    val fovDeg = remember { backCameraLongSideFovDeg(context) }

    // Lightly smoothed position for drawing, so GPS jitter doesn't make the trail jump.
    var smoothed by remember { mutableStateOf<LatLng?>(null) }
    LocationFeed(onLocation = { loc ->
        headingProvider.updateLocation(loc)
        vm.onNavLocation(loc)
        val p = LatLng(loc.latitude, loc.longitude)
        smoothed = smoothed?.let { s ->
            LatLng(s.lat + POS_ALPHA * (p.lat - s.lat), s.lng + POS_ALPHA * (p.lng - s.lng))
        } ?: p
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
    // (no Geospatial support, bad key, session error) drops back to CameraX + sensor AR.
    val arInstalled by rememberArCoreInstalled(context)
    var geoFailure by rememberSaveable { mutableStateOf<String?>(null) }
    var force2d by rememberSaveable { mutableStateOf(false) }
    var showDebug by rememberSaveable { mutableStateOf(false) }
    var geoState by remember { mutableStateOf(GeoState()) }
    val geoPossible = BuildConfig.HAS_ARCORE_KEY && arInstalled == true && geoFailure == null
    val useGeo = geoPossible && !force2d
    val readyRoute = (routeState as? RouteState.Ready)?.route
    val turnIndices = remember(readyRoute) { readyRoute?.let { Navigator.stepPointIndices(it) } }
    val show3d = useGeo && geoState.show3d

    Box(modifier.fillMaxSize().background(Color.Black)) {
        when {
            useGeo -> GeoArView(
                points = readyRoute?.points,
                turnPointIndices = turnIndices?.toSet() ?: emptySet(),
                targetIndex = nav?.targetIndex ?: 1,
                onState = { geoState = it },
                onFailed = { geoFailure = it },
                modifier = Modifier.fillMaxSize(),
            )
            // Wait for the ARCore check before opening the camera, so the two never fight over it.
            BuildConfig.HAS_ARCORE_KEY && arInstalled == null -> Unit
            else -> CameraPreview(Modifier.fillMaxSize())
        }

        // Sensor-AR ground trail whenever ARCore isn't drawing the route itself.
        val n = nav
        val o = orientation
        val user = smoothed
        if (!show3d && readyRoute != null && n != null && !n.arrived && o != null && user != null) {
            val turnIdx = turnIndices?.firstOrNull { it >= n.targetIndex && it > 0 }
            GroundOverlay(
                user = user,
                points = readyRoute.points,
                targetIndex = n.targetIndex,
                turnPointIndex = turnIdx,
                destination = readyRoute.points.last(),
                orientation = o,
                fovDeg = fovDeg,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Soft gradients so the panels read well over any camera image.
        Box(
            Modifier.fillMaxWidth().height(220.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
        Box(
            Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
        )

        NavOverlay(
            destinationName = destination?.name,
            routeState = routeState,
            secondsPerM = readyRoute?.let { if (it.distanceM > 0) it.durationS / it.distanceM else null },
            nav = nav,
            heading = o?.headingDeg,
            location = location,
            magAccuracy = magAccuracy,
            rerouteMessage = rerouteMessage,
            showArrow = !show3d,
            extraStatus = when {
                useGeo -> geoState.statusText
                geoFailure != null && !force2d -> "$geoFailure — using sensor AR"
                else -> null
            },
            modeLabel = when {
                !geoPossible -> null
                force2d -> "Sensor AR"
                show3d -> "3D AR"
                else -> "Locating…"
            },
            onToggleMode = { force2d = !force2d },
            onExit = onExit,
            showDebug = showDebug,
            onToggleDebug = { showDebug = !showDebug },
            debugExtra = if (useGeo) {
                "geo trk=${geoState.tracking} 3d=${geoState.show3d} anchors=${geoState.anchors}\n" +
                    "geo ±%s m yaw ±%s° vps=${geoState.vps}".format(
                        geoState.horizontalAccuracyM?.let { "%.1f".format(it) } ?: "—",
                        geoState.yawAccuracyDeg?.let { "%.1f".format(it) } ?: "—",
                    )
            } else "mode 2D · fov %.0f°".format(fovDeg),
        )
    }
}

/** CameraX back-camera preview bound to the composable's lifecycle. */
@Composable
fun CameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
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
private fun NavOverlay(
    destinationName: String?,
    routeState: RouteState,
    secondsPerM: Double?,
    nav: NavUpdate?,
    heading: Float?,
    location: Location?,
    magAccuracy: Int,
    rerouteMessage: String?,
    showArrow: Boolean,
    extraStatus: String?,
    modeLabel: String?,
    onToggleMode: () -> Unit,
    onExit: () -> Unit,
    showDebug: Boolean,
    onToggleDebug: () -> Unit,
    debugExtra: String?,
) {
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InstructionCard(nav, routeState, location)
            val chips = buildList {
                if (location != null && location.accuracy > WEAK_GPS_M) {
                    add("Weak GPS · ±%.0f m".format(location.accuracy) to ArColors.Amber)
                }
                if (magAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
                ) add("Calibrate compass (move phone in a figure-8)" to ArColors.Amber)
                rerouteMessage?.let { add(it to ArColors.Amber) }
                extraStatus?.let { add(it to ArColors.Mint) }
            }
            chips.forEach { (text, color) -> StatusChip(text, color) }
        }

        // Ground chevron pointing toward the next route point.
        if (showArrow && nav != null && !nav.arrived && heading != null) {
            val relative = Geo.normalize180(nav.bearingToTargetDeg.toFloat() - heading)
            DirectionArrow(
                relative,
                Modifier.align(Alignment.BottomCenter).padding(bottom = 118.dp).size(140.dp),
            )
        }

        if (nav?.arrived == true) {
            ArrivedCard(destinationName, onExit, Modifier.align(Alignment.Center))
        } else {
            BottomBar(destinationName, nav, secondsPerM, modeLabel, onToggleMode, onExit, Modifier.align(Alignment.BottomCenter))
        }

        if (BuildConfig.DEBUG) {
            Column(
                Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (showDebug) "Hide debug" else "Debug",
                    color = ArColors.TextMid,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(ArColors.Glass)
                        .clickable(onClick = onToggleDebug).padding(horizontal = 8.dp, vertical = 4.dp),
                )
                if (showDebug) DebugOverlay(nav, heading, location, magAccuracy, debugExtra)
            }
        }
    }
}

@Composable
private fun InstructionCard(nav: NavUpdate?, routeState: RouteState, location: Location?) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(ArColors.Glass)
            .border(1.dp, ArColors.Outline, shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val step = nav?.nextStep
        Box(
            Modifier.size(60.dp).clip(RoundedCornerShape(18.dp))
                .background(if (step != null) ArColors.Amber else ArColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            TurnIcon(step?.turn() ?: Turn.STRAIGHT, if (step != null) ArColors.Night else ArColors.Mint, size = 40.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            when {
                nav != null -> {
                    Text(formatDistance(nav.distanceToNextStepM), style = MaterialTheme.typography.headlineMedium, color = ArColors.TextHigh)
                    Text(
                        step?.instruction ?: "Continue to destination",
                        style = MaterialTheme.typography.titleMedium, color = ArColors.TextMid,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                routeState is RouteState.Error -> Text(routeState.message, color = ArColors.Coral)
                location == null -> Text("Waiting for GPS…", color = ArColors.TextHigh, style = MaterialTheme.typography.titleMedium)
                else -> Text("Finding your route…", color = ArColors.TextHigh, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(ArColors.Glass).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, color = ArColors.TextHigh, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun BottomBar(
    destinationName: String?,
    nav: NavUpdate?,
    secondsPerM: Double?,
    modeLabel: String?,
    onToggleMode: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier.fillMaxWidth().padding(14.dp).clip(shape).background(ArColors.Glass)
            .border(1.dp, ArColors.Outline, shape).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            nav?.distanceToDestinationM?.let { remaining ->
                val eta = secondsPerM?.let { remaining * it } ?: (remaining / 1.3)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatDuration(eta), style = MaterialTheme.typography.titleLarge, color = ArColors.Mint)
                    Spacer(Modifier.width(8.dp))
                    Text(formatDistance(remaining), style = MaterialTheme.typography.titleMedium, color = ArColors.TextMid)
                }
            }
            Text(
                destinationName ?: "",
                style = MaterialTheme.typography.bodyMedium, color = ArColors.TextMid,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (modeLabel != null) {
            Text(
                modeLabel,
                style = MaterialTheme.typography.labelLarge, color = ArColors.Mint,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .border(1.dp, ArColors.Mint.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .clickable(onClick = onToggleMode)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(ArColors.Coral).clickable(onClick = onExit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, contentDescription = "End navigation", tint = Color.White)
        }
    }
}

@Composable
private fun ArrivedCard(destinationName: String?, onDone: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.padding(28.dp).clip(shape).background(ArColors.Glass)
            .border(1.dp, ArColors.Outline, shape).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(ArColors.Mint), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = ArColors.Night, modifier = Modifier.size(40.dp))
        }
        Text("You have arrived", style = MaterialTheme.typography.headlineSmall, color = ArColors.TextHigh)
        destinationName?.let { Text(it, color = ArColors.TextMid, style = MaterialTheme.typography.bodyLarge) }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = ArColors.Mint, contentColor = ArColors.Night),
        ) { Text("Done") }
    }
}

/**
 * Flat chevron lying on the ground in front of the user (tilted back in 3D), rotated by
 * [relativeDeg] (-180..180) and animated along the shortest path.
 */
@Composable
fun DirectionArrow(relativeDeg: Float, modifier: Modifier = Modifier) {
    // Accumulate unwrapped angles so 179° -> -179° turns 2°, not 358°.
    var unwrapped by remember { mutableFloatStateOf(relativeDeg) }
    LaunchedEffect(relativeDeg) {
        unwrapped += Geo.normalize180(relativeDeg - unwrapped)
    }
    val angle by animateFloatAsState(unwrapped, tween(250), label = "arrow")
    Canvas(
        modifier
            .graphicsLayer { rotationX = 52f; cameraDistance = 12f * density }
            .graphicsLayer { rotationZ = angle }
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w / 2, h * 0.06f)
            lineTo(w * 0.92f, h * 0.90f)
            lineTo(w / 2, h * 0.68f)
            lineTo(w * 0.08f, h * 0.90f)
            close()
        }
        drawPath(path, Color.Black.copy(alpha = 0.25f), style = Stroke(width = 14.dp.toPx()))
        drawPath(path, Brush.verticalGradient(listOf(ArColors.Mint, ArColors.MintDeep)))
        drawPath(path, Color.White.copy(alpha = 0.9f), style = Stroke(width = 3.dp.toPx()))
        drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(w / 2, h * 0.55f))
    }
}

/** Debug builds only: raw values for field testing. */
@Composable
private fun DebugOverlay(nav: NavUpdate?, heading: Float?, location: Location?, magAccuracy: Int, extra: String?) {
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
        color = ArColors.Mint,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(8.dp),
    )
}

private const val WEAK_GPS_M = 25f
private const val POS_ALPHA = 0.35
