package com.somesh.arnav.ui

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.data.LatLng

@Composable
fun RoutePreviewScreen(
    vm: NavigationViewModel,
    onStartAr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val destination by vm.destination.collectAsStateWithLifecycle()
    val location by vm.currentLocation.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Route preview", style = MaterialTheme.typography.headlineMedium)
        val dest = destination
        if (dest == null) {
            Text("No destination selected.")
            return@Column
        }
        Text(dest.name, style = MaterialTheme.typography.titleMedium)
        Text("%.6f, %.6f".format(dest.lat, dest.lng), style = MaterialTheme.typography.bodySmall)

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
            RouteState.Idle -> if (!hasFix) Text("Waiting for GPS…") else CircularProgressIndicator()
            RouteState.Loading -> CircularProgressIndicator()
            is RouteState.Error -> {
                Text(s.message, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = vm::retryRoute, enabled = hasFix) { Text("Retry") }
            }
            is RouteState.Ready -> {
                val r = s.route
                Text(
                    "${formatDistance(r.distanceM)} · ${formatDuration(r.durationS)} walking",
                    style = MaterialTheme.typography.titleLarge,
                )
                Button(onClick = onStartAr, modifier = Modifier.fillMaxWidth()) {
                    Text("Start AR navigation")
                }
                LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(r.steps) { i, step ->
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text("${i + 1}. ${step.instruction}")
                            if (step.distanceM > 0) {
                                Text(
                                    "then ${formatDistance(step.distanceM)}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

fun formatDistance(m: Double): String =
    if (m < 1000) "%.0f m".format(m) else "%.1f km".format(m / 1000)

fun formatDuration(s: Double): String {
    val min = (s / 60).toInt()
    return if (min < 60) "${maxOf(min, 1)} min" else "${min / 60} h ${min % 60} min"
}
