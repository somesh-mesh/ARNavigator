package com.somesh.arnav.ui

import android.location.Location
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.somesh.arnav.data.LocationTracker
import kotlinx.coroutines.flow.catch

/**
 * Collects GPS while this composable is on screen and the lifecycle is RESUMED, so GPS stops
 * as soon as the screen is paused or left. Caller must hold ACCESS_FINE_LOCATION.
 */
@Composable
fun LocationFeed(onLocation: (Location) -> Unit) {
    val context = LocalContext.current
    val tracker = remember { LocationTracker(context) }
    // If the provider refuses to start (e.g. location services off), stay on "Waiting for GPS…"
    // instead of crashing; the flow restarts on the next resume.
    val locations = remember(tracker) {
        tracker.locations.catch { Log.w("LocationFeed", "Location updates failed", it) }
    }
    val location by locations.collectAsStateWithLifecycle(
        initialValue = null,
        minActiveState = Lifecycle.State.RESUMED,
    )
    LaunchedEffect(location) { location?.let(onLocation) }
}
