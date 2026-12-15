package com.somesh.arnav.ui

import android.location.Location
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.somesh.arnav.data.Destination
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.data.Network
import com.somesh.arnav.data.NominatimPlace
import com.somesh.arnav.data.Route
import com.somesh.arnav.data.RouteException
import com.somesh.arnav.data.osrmCoordinates
import com.somesh.arnav.data.toRoute
import com.somesh.arnav.data.viewboxAround
import com.somesh.arnav.nav.NavUpdate
import com.somesh.arnav.nav.Navigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val places: List<NominatimPlace>) : SearchState
    data class Empty(val query: String) : SearchState
    data class Error(val message: String) : SearchState
}

sealed interface RouteState {
    data object Idle : RouteState
    data object Loading : RouteState
    data class Ready(val route: Route) : RouteState
    data class Error(val message: String) : RouteState
}

/** Shared across all three screens (scoped to the activity). */
@OptIn(FlowPreview::class)
class NavigationViewModel(private val saved: SavedStateHandle) : ViewModel() {
    // The destination survives process death; the route is refetched when needed.
    private val _destination = MutableStateFlow(restoreDestination())
    val destination: StateFlow<Destination?> = _destination.asStateFlow()

    private val _routeState = MutableStateFlow<RouteState>(RouteState.Idle)
    val routeState: StateFlow<RouteState> = _routeState.asStateFlow()

    private val _currentLocation = MutableStateFlow<Location?>(null)
    val currentLocation: StateFlow<Location?> = _currentLocation.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _searchState = MutableStateFlow<SearchState>(SearchState.Idle)
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _nav = MutableStateFlow<NavUpdate?>(null)
    val nav: StateFlow<NavUpdate?> = _nav.asStateFlow()

    /** Non-null while a reroute is in progress or its last attempt failed. */
    private val _rerouteMessage = MutableStateFlow<String?>(null)
    val rerouteMessage: StateFlow<String?> = _rerouteMessage.asStateFlow()

    private var navigator: Navigator? = null
    private var lastRerouteAtMs = 0L
    private var routeJob: Job? = null

    /** Nominatim policy: at most 1 request per second. */
    private var lastRequestAtMs = 0L

    init {
        viewModelScope.launch {
            _query
                .debounce(500)
                .distinctUntilChanged()
                .collectLatest { q -> search(q.trim()) }
        }
    }

    fun onQueryChange(q: String) {
        _query.value = q
    }

    fun onLocation(location: Location) {
        _currentLocation.value = location
    }

    fun selectDestination(destination: Destination) {
        _destination.value = destination
        saved[KEY_NAME] = destination.name
        saved[KEY_LAT] = destination.lat
        saved[KEY_LNG] = destination.lng
        routeJob?.cancel()
        setRoute(null)
        _routeState.value = RouteState.Idle
    }

    /** Fetches a walking route from [from] unless one is ready or loading. */
    fun ensureRoute(from: LatLng) {
        if (_routeState.value is RouteState.Ready || routeJob?.isActive == true) return
        fetchRoute(from, isReroute = false)
    }

    fun retryRoute() {
        val loc = _currentLocation.value ?: return
        routeJob?.cancel()
        fetchRoute(LatLng(loc.latitude, loc.longitude), isReroute = false)
    }

    /** Feed GPS fixes while navigating. */
    fun onNavLocation(location: Location) {
        _currentLocation.value = location
        val n = navigator ?: return
        val pos = LatLng(location.latitude, location.longitude)
        val update = n.update(pos)
        _nav.value = update
        val now = System.currentTimeMillis()
        // At most one reroute per MIN_REROUTE_INTERVAL_MS: if the user is far from any walkable
        // way, every new route still starts 40+ m away and would trigger another one.
        if (update.needsReroute && routeJob?.isActive != true &&
            now - lastRerouteAtMs >= MIN_REROUTE_INTERVAL_MS
        ) {
            lastRerouteAtMs = now
            fetchRoute(pos, isReroute = true)
        }
    }

    private fun fetchRoute(from: LatLng, isReroute: Boolean) {
        val dest = _destination.value ?: return
        routeJob = viewModelScope.launch {
            if (isReroute) _rerouteMessage.value = "Off route — finding a new route…"
            else _routeState.value = RouteState.Loading
            try {
                val route = Network.osrm.route(osrmCoordinates(from, dest.latLng)).toRoute()
                setRoute(route)
                _routeState.value = RouteState.Ready(route)
                _rerouteMessage.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = when (e) {
                    is IOException -> "No network connection."
                    is RouteException -> e.message ?: "No route found."
                    else -> "Routing failed: ${e.message ?: e::class.simpleName}"
                }
                // While navigating, keep following the old route; the Navigator asks again
                // after 3 more off-route fixes.
                if (isReroute) _rerouteMessage.value = "$msg Keeping the old route; will retry."
                else _routeState.value = RouteState.Error(msg)
            }
        }
    }

    private fun setRoute(route: Route?) {
        navigator = route?.let(::Navigator)
        _nav.value = null
    }

    private fun restoreDestination(): Destination? {
        val name = saved.get<String>(KEY_NAME) ?: return null
        val lat = saved.get<Double>(KEY_LAT) ?: return null
        val lng = saved.get<Double>(KEY_LNG) ?: return null
        return Destination(name, lat, lng)
    }

    private suspend fun search(q: String) {
        if (q.length < 3) {
            _searchState.value = SearchState.Idle
            return
        }
        _searchState.value = SearchState.Loading

        val loc = _currentLocation.value
        _searchState.value = try {
            // viewbox with bounded=0 barely biases generic terms ("hospital" returns other
            // continents), so search near the user first and go worldwide only if that's empty.
            val viewbox = loc?.let { viewboxAround(it.latitude, it.longitude) }
            var places = if (viewbox != null) {
                rateLimited { Network.nominatim.search(query = q, viewbox = viewbox, bounded = 1) }
            } else emptyList()
            if (places.isEmpty()) places = rateLimited { Network.nominatim.search(query = q) }
            // Nearest first.
            if (loc != null) {
                places = places.sortedBy {
                    val out = FloatArray(1)
                    Location.distanceBetween(loc.latitude, loc.longitude, it.lat.toDouble(), it.lon.toDouble(), out)
                    out[0]
                }
            }
            if (places.isEmpty()) SearchState.Empty(q) else SearchState.Results(places)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SearchState.Error("No network connection. Check your internet and try again.")
        } catch (e: Exception) {
            SearchState.Error("Search failed: ${e.message ?: e::class.simpleName}")
        }
    }

    /** Nominatim policy: at most 1 request per second. */
    private suspend fun <T> rateLimited(block: suspend () -> T): T {
        val wait = 1_000L - (System.currentTimeMillis() - lastRequestAtMs)
        if (wait > 0) delay(wait)
        lastRequestAtMs = System.currentTimeMillis()
        return block()
    }

    private companion object {
        const val KEY_NAME = "dest_name"
        const val KEY_LAT = "dest_lat"
        const val KEY_LNG = "dest_lng"
        const val MIN_REROUTE_INTERVAL_MS = 15_000L
    }
}
