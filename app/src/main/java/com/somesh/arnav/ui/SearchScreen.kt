package com.somesh.arnav.ui

import android.Manifest
import android.location.Location
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.data.Destination
import com.somesh.arnav.data.NominatimPlace
import com.somesh.arnav.ui.theme.ArColors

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
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ArColors.SurfaceHigh, ArColors.Night, ArColors.Night)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppMark(Modifier.size(36.dp))
            Spacer(Modifier.width(10.dp))
            Text("AR Navigator", style = MaterialTheme.typography.titleMedium, color = ArColors.TextMid)
        }
        Spacer(Modifier.height(18.dp))
        Text("Where to?", style = MaterialTheme.typography.displaySmall, color = ArColors.TextHigh)
        Spacer(Modifier.height(4.dp))
        Text(
            "Walk there with a guiding trail on the street.",
            style = MaterialTheme.typography.bodyLarge, color = ArColors.TextMid,
        )
        Spacer(Modifier.height(18.dp))

        PermissionGate(
            required = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA),
            requestAlso = listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
            deniedMessage = "AR Navigator needs precise location to find routes and the camera " +
                "to show directions. Allow both in app settings.",
        ) {
            Column {
                LocationFeed(onLocation = vm::onLocation)
                LocationChip(location)
                Spacer(Modifier.height(14.dp))
                SearchField(query, vm::onQueryChange)
                if (state == SearchState.Loading) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(2.dp),
                        color = ArColors.Mint, trackColor = Color.Transparent,
                    )
                } else Spacer(Modifier.height(2.dp))
                Spacer(Modifier.height(14.dp))

                when (val s = state) {
                    SearchState.Idle, SearchState.Loading -> if (s == SearchState.Idle) {
                        Suggestions(vm::onQueryChange)
                        Spacer(Modifier.height(18.dp))
                        OsmAttribution()
                    }
                    is SearchState.Empty -> Message("No places found for \"${s.query}\".", ArColors.TextMid)
                    is SearchState.Error -> Message(s.message, ArColors.Coral, warning = true)
                    is SearchState.Results -> LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(s.places, key = { it.placeId }) { place ->
                            PlaceCard(place, location) { onDestinationSelected(place.toDestination()) }
                        }
                    }
                }
            }
        }
    }
}

/** Required credit for Nominatim/OSRM data (ODbL). */
@Composable
fun OsmAttribution(modifier: Modifier = Modifier) {
    Text(
        "Search & routes: © OpenStreetMap contributors",
        style = MaterialTheme.typography.labelSmall, color = ArColors.TextLow, modifier = modifier,
    )
}

/** Small app logo: a mint chevron on a dark tile. */
@Composable
fun AppMark(modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).background(ArColors.Surface)) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.5f, w * 0.18f)
            lineTo(w * 0.80f, w * 0.78f)
            lineTo(w * 0.5f, w * 0.62f)
            lineTo(w * 0.20f, w * 0.78f)
            close()
        }
        drawPath(p, ArColors.Mint)
        drawCircle(ArColors.Amber, w * 0.06f, Offset(w * 0.5f, w * 0.90f))
    }
}

@Composable
private fun LocationChip(loc: Location?) {
    val (dot, text) = if (loc == null) ArColors.Amber to "Finding your location…"
    else ArColors.Mint to "Located · ±%.0f m".format(loc.accuracy)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(ArColors.Surface)
            .border(1.dp, ArColors.Outline, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = ArColors.TextMid)
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search a place or address") },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = ArColors.Mint) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) {
                Icon(Icons.Filled.Clear, "Clear", tint = ArColors.TextMid)
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = ArColors.Surface,
            unfocusedContainerColor = ArColors.Surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = ArColors.Mint,
            focusedPlaceholderColor = ArColors.TextLow,
            unfocusedPlaceholderColor = ArColors.TextLow,
        ),
        modifier = Modifier.fillMaxWidth().border(1.dp, ArColors.Outline, RoundedCornerShape(20.dp)),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Try nearby", style = MaterialTheme.typography.labelLarge, color = ArColors.TextLow)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Cafe", "Restaurant", "Hospital", "Pharmacy", "Park", "Bus stop", "ATM", "Railway station")
                .forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = ArColors.TextHigh,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(ArColors.Surface)
                            .border(1.dp, ArColors.Outline, RoundedCornerShape(50))
                            .clickable { onPick(label) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
        }
    }
}

@Composable
private fun Message(text: String, color: Color, warning: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ArColors.Surface).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (warning) {
            Icon(Icons.Filled.Warning, null, tint = color)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PlaceCard(place: NominatimPlace, here: Location?, onClick: () -> Unit) {
    val d = place.toDestination()
    val distance = here?.let {
        val out = FloatArray(1)
        Location.distanceBetween(it.latitude, it.longitude, d.lat, d.lng, out)
        out[0].toDouble()
    }
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(ArColors.Surface)
            .border(1.dp, ArColors.Outline, shape).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(ArColors.Mint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Place, null, tint = ArColors.Mint) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name, style = MaterialTheme.typography.titleMedium, color = ArColors.TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                place.displayName.substringAfter(", ", place.displayName),
                style = MaterialTheme.typography.bodySmall, color = ArColors.TextMid,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        distance?.let {
            Spacer(Modifier.width(10.dp))
            Text(
                formatDistance(it),
                style = MaterialTheme.typography.labelLarge, color = ArColors.Mint,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(ArColors.Mint.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
