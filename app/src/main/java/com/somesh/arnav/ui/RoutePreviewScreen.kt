package com.somesh.arnav.ui

import android.Manifest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.data.Route
import com.somesh.arnav.data.Step
import com.somesh.arnav.nav.ArPath
import com.somesh.arnav.ui.theme.ArColors
import kotlin.math.max

@Composable
fun RoutePreviewScreen(
    vm: NavigationViewModel,
    onStartAr: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val destination by vm.destination.collectAsStateWithLifecycle()
    val location by vm.currentLocation.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()

    Column(
        modifier.fillMaxSize().background(ArColors.Night).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = ArColors.TextHigh)
            }
            Text("Route", style = MaterialTheme.typography.titleMedium, color = ArColors.TextMid)
        }
        val dest = destination
        if (dest == null) {
            Text("No destination selected.", color = ArColors.TextMid)
            return@Column
        }
        Text(
            dest.name, style = MaterialTheme.typography.headlineMedium, color = ArColors.TextHigh,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(
            "%.5f, %.5f".format(dest.lat, dest.lng),
            style = MaterialTheme.typography.bodySmall, color = ArColors.TextLow,
        )
        Spacer(Modifier.height(16.dp))

        PermissionGate(
            required = listOf(Manifest.permission.ACCESS_FINE_LOCATION),
            deniedMessage = "Location permission is needed to plan a route from where you are.",
        ) {
            LocationFeed(onLocation = vm::onLocation)
        }

        val hasFix = location != null
        LaunchedEffect(dest, hasFix) {
            location?.let { vm.ensureRoute(LatLng(it.latitude, it.longitude)) }
        }

        when (val s = routeState) {
            RouteState.Idle, RouteState.Loading -> Box(
                Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp)).background(ArColors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = ArColors.Mint)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (!hasFix) "Waiting for GPS…" else "Finding a walking route…",
                        color = ArColors.TextMid,
                    )
                }
            }
            is RouteState.Error -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.message, color = ArColors.Coral)
                OutlinedButton(onClick = vm::retryRoute, enabled = hasFix) { Text("Retry") }
            }
            is RouteState.Ready -> RouteDetails(s.route, onStartAr)
        }
    }
}

@Composable
private fun RouteDetails(route: Route, onStartAr: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            RouteShape(route, Modifier.fillMaxWidth().height(200.dp))
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(formatDuration(route.durationS), "walking", ArColors.Mint, Modifier.weight(1f))
                Stat(formatDistance(route.distanceM), "distance", ArColors.TextHigh, Modifier.weight(1f))
                Stat("${(route.steps.size - 2).coerceAtLeast(0)}", "turns", ArColors.Amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onStartAr,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ArColors.Mint, contentColor = ArColors.Night),
            ) {
                AppMarkGlyph()
                Spacer(Modifier.width(10.dp))
                Text("Start AR navigation", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(22.dp))
            Text("Steps", style = MaterialTheme.typography.titleMedium, color = ArColors.TextHigh)
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(route.steps) { i, step ->
            StepRow(step, isFirst = i == 0, isLast = i == route.steps.lastIndex)
        }
        item { OsmAttribution(Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun Stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(ArColors.Surface)
            .border(1.dp, ArColors.Outline, RoundedCornerShape(18.dp)).padding(14.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArColors.TextLow)
    }
}

/** The walking route drawn to scale as a dotted path, from you (mint) to the pin (coral). */
@Composable
private fun RouteShape(route: Route, modifier: Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Canvas(modifier.clip(shape).background(ArColors.Surface).padding(1.dp)) {
        // Faint grid.
        val grid = 28.dp.toPx()
        var gx = 0f
        while (gx < size.width) { drawLine(ArColors.Outline.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, size.height)); gx += grid }
        var gy = 0f
        while (gy < size.height) { drawLine(ArColors.Outline.copy(alpha = 0.35f), Offset(0f, gy), Offset(size.width, gy)); gy += grid }

        val origin = route.points.first()
        val enu = route.points.map { ArPath.toEnu(origin, it) }
        val minE = enu.minOf { it.e }; val maxE = enu.maxOf { it.e }
        val minN = enu.minOf { it.n }; val maxN = enu.maxOf { it.n }
        val pad = 28.dp.toPx()
        val scale = minOf(
            (size.width - 2 * pad) / max(maxE - minE, 1.0),
            (size.height - 2 * pad) / max(maxN - minN, 1.0),
        ).toFloat()
        val offX = (size.width - (maxE - minE).toFloat() * scale) / 2
        val offY = (size.height - (maxN - minN).toFloat() * scale) / 2
        fun pt(i: Int) = Offset(
            offX + (enu[i].e - minE).toFloat() * scale,
            size.height - (offY + (enu[i].n - minN).toFloat() * scale),
        )
        val path = Path().apply {
            moveTo(pt(0).x, pt(0).y)
            for (i in 1..enu.lastIndex) lineTo(pt(i).x, pt(i).y)
        }
        drawPath(path, ArColors.Mint.copy(alpha = 0.18f), style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(
            path, ArColors.Mint,
            style = Stroke(
                width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 9.dp.toPx())),
            ),
        )
        val start = pt(0)
        drawCircle(ArColors.Mint.copy(alpha = 0.3f), 13.dp.toPx(), start)
        drawCircle(ArColors.Mint, 7.dp.toPx(), start)
        drawCircle(Color.White, 3.dp.toPx(), start)
        val end = pt(enu.lastIndex)
        val r = 8.dp.toPx()
        val c = Offset(end.x, end.y - 2.4f * r)
        val pin = Path().apply {
            moveTo(end.x, end.y); lineTo(c.x - r * 0.88f, c.y + r * 0.48f); lineTo(c.x + r * 0.88f, c.y + r * 0.48f); close()
        }
        drawPath(pin, ArColors.Coral)
        drawCircle(ArColors.Coral, r, c)
        drawCircle(Color.White, r * 0.4f, c)
    }
}

@Composable
private fun StepRow(step: Step, isFirst: Boolean, isLast: Boolean) {
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        // Timeline rail with the turn icon.
        Box(Modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(2.dp).height(6.dp).background(if (isFirst) Color.Transparent else ArColors.Outline))
                val turn = step.turn()
                val accent = when (turn) {
                    Turn.ARRIVE -> ArColors.Coral
                    Turn.DEPART, Turn.STRAIGHT -> ArColors.Mint
                    else -> ArColors.Amber
                }
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { TurnIcon(turn, accent, size = 22.dp) }
                Box(Modifier.width(2.dp).weight(1f).background(if (isLast) Color.Transparent else ArColors.Outline))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(top = 12.dp, bottom = 16.dp)) {
            Text(step.instruction, style = MaterialTheme.typography.bodyLarge, color = ArColors.TextHigh)
            if (step.distanceM > 0) {
                Text("then ${formatDistance(step.distanceM)}", style = MaterialTheme.typography.bodySmall, color = ArColors.TextLow)
            }
        }
    }
}

/** Small chevron glyph for the start button. */
@Composable
private fun AppMarkGlyph() {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.5f, 0f); lineTo(w, w); lineTo(w * 0.5f, w * 0.72f); lineTo(0f, w); close()
        }
        drawPath(p, ArColors.Night)
    }
}

fun formatDistance(m: Double): String =
    if (m < 1000) "%.0f m".format(m) else "%.1f km".format(m / 1000)

fun formatDuration(s: Double): String {
    val min = (s / 60).toInt()
    return if (min < 60) "${maxOf(min, 1)} min" else "${min / 60} h ${min % 60} min"
}
