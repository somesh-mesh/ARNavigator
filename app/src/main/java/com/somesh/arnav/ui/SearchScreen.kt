package com.somesh.arnav.ui

import android.Manifest
import android.location.Location
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.data.Destination
import com.somesh.arnav.data.NominatimPlace

@Composable
fun SearchScreen(
    vm: NavigationViewModel,
    onDestinationSelected: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.searchState.collectAsStateWithLifecycle()
    val location by vm.currentLocation.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Where to?", style = MaterialTheme.typography.headlineMedium)

        PermissionGate(
            required = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA),
            requestAlso = listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
            deniedMessage = "AR Navigator needs precise location to find routes and the camera " +
                "to show directions. Allow both in app settings.",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LocationFeed(onLocation = vm::onLocation)
                LocationLine(location)

                OutlinedTextField(
                    value = query,
                    onValueChange = vm::onQueryChange,
                    label = { Text("Search a place") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                when (val s = state) {
                    SearchState.Idle -> Text(
                        "Type at least 3 characters.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    SearchState.Loading -> CircularProgressIndicator()
                    is SearchState.Empty -> Text("No places found for \"${s.query}\".")
                    is SearchState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                    is SearchState.Results -> LazyColumn {
                        items(s.places, key = { it.placeId }) { place ->
                            PlaceRow(place, location) {
                                onDestinationSelected(place.toDestination())
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LocationLine(loc: Location?) {
    Text(
        if (loc == null) "Waiting for GPS…"
        else "You: %.6f, %.6f  (±%.0f m)".format(loc.latitude, loc.longitude, loc.accuracy),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun PlaceRow(place: NominatimPlace, here: Location?, onClick: () -> Unit) {
    val d = place.toDestination()
    val distance = here?.let {
        val out = FloatArray(1)
        Location.distanceBetween(it.latitude, it.longitude, d.lat, d.lng, out)
        out[0]
    }
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)
    ) {
        Text(d.name, style = MaterialTheme.typography.titleMedium)
        Text(
            place.displayName,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        distance?.let {
            Text(
                if (it < 1000) "%.0f m away".format(it) else "%.1f km away".format(it / 1000),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
