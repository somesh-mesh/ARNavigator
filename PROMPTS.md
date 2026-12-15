# AR Navigator — step-by-step build prompts

Paste these into your coding agent in order, one at a time. Do not start the next step
until the current step's "Done when" check passes on a REAL phone (an emulator has no
usable compass or GPS, and it cannot run ARCore Geospatial).

Project: `~/Desktop/ARNavigator` · Kotlin · Jetpack Compose · package `com.somesh.arnav`
Already set up: Compose, CameraX, Fused Location, and the CAMERA and LOCATION permissions in the manifest.

---

## Step 0 — Make these decisions before writing code

1. **Search and routing provider**
   - A) Google Places Autocomplete + Routes API. Best quality, but it needs a Google Cloud
     project with billing enabled.
   - B) Nominatim (search) + OSRM public demo server (walking routes). Free, but it is rate-limited
     and the OSRM demo server is not meant for production use.
2. **How the arrow is drawn**
   - A) 2D arrow over the camera preview, rotated by (bearing to the next point minus the phone's
     heading). Simple and works on every phone, but the arrow does not "sit on the road".
     GPS error (5–15 m) and compass drift both show up as wobble.
   - B) ARCore Geospatial API: a 3D arrow anchored to real-world coordinates, localized with
     Google's VPS (Street View imagery). Much more accurate where coverage exists. It needs a
     Google Cloud project with the ARCore API enabled, and a phone that supports ARCore.

Recommended path: build 2A first (Steps 1–6). Then add 2B in Step 7, falling back to 2A
when VPS is not available.

---

## Step 1 — Sync and run the skeleton
```
Open ~/Desktop/ARNavigator in Android Studio and let Gradle sync. If Studio offers to upgrade
AGP/Kotlin, accept only if the sync currently fails. Fix any sync errors with the smallest
change possible. Run on a physical Android phone.
Done when: the app launches and shows "AR Navigator — project skeleton ready".
```

## Step 2 — App structure and navigation
```
In ARNavigator (Kotlin, Compose), add Navigation Compose with three screens:
SearchScreen (start), RoutePreviewScreen(destination), ArNavigationScreen(destination).
Use one NavigationViewModel that holds the selected destination (name, lat, lng) and the route.
Use no DI framework, no repository interfaces and no extra modules. Keep everything in the
app module under packages ui/, data/ and nav/.
Done when: I can move Search -> Preview -> AR screen with placeholder buttons, and back works.
```

## Step 3 — Permissions and current location
```
Add runtime permission handling for ACCESS_FINE_LOCATION and CAMERA using
rememberLauncherForActivityResult (no Accompanist). Create LocationTracker in data/ that wraps
FusedLocationProviderClient and exposes a Flow<Location> (PRIORITY_HIGH_ACCURACY, 1s interval),
started and stopped with the screen lifecycle. Show the current lat/lng and accuracy (m) on
SearchScreen. If a permission is denied, show a message with a button that opens app settings.
Done when: on a real phone, the location updates live, and denying permission shows the
fallback message without a crash.
```

## Step 4 — Destination search
```
Implement destination search on SearchScreen using <PROVIDER FROM STEP 0>.
- Option B: call Nominatim /search?format=json&q=...&limit=8. Send a custom User-Agent
  "ARNavigator/0.1 (<my email>)". Debounce input by 500 ms, and send no more than 1 request
  per second.
- Option A: use the Places SDK Autocomplete. Read the API key from local.properties through
  manifestPlaceholders. Never hardcode it or commit it.
Bias results toward the current location. Show results in a LazyColumn. Tapping a result
stores it in the ViewModel and opens RoutePreviewScreen.
Use Retrofit + kotlinx.serialization (or the Places SDK for option A). Handle no-network
and empty results with a visible message.
Done when: searching a nearby place shows results, and tapping one opens the preview with
its name and coordinates.
```

## Step 5 — Fetch the walking route
```
In RoutePreviewScreen, fetch a WALKING route from the current location to the destination
using <PROVIDER>. OSRM: /route/v1/foot/{lng},{lat};{lng},{lat}?overview=full&geometries=geojson&steps=true
Convert the result into a data class Route(points: List<LatLng>, steps: List<Step>,
distanceM, durationS), where Step has the maneuver location and instruction text.
Show the total distance, the time, and the step list. Add a "Start AR navigation" button.
Write unit tests for the parsing (use a saved sample JSON response in test resources) and for a
haversine distance + initial bearing util (test against known coordinate pairs, within 1 m and 1°).
Done when: the tests pass, and the preview shows a sensible route for a place 500 m away.
```

## Step 6 — Camera + 2D direction arrow (the core MVP)
```
Build ArNavigationScreen:
1. Full-screen CameraX Preview (PreviewView inside AndroidView), bound to the lifecycle.
2. HeadingProvider: use Sensor.TYPE_ROTATION_VECTOR -> getRotationMatrix ->
   remapCoordinateSystem(AXIS_X, AXIS_Z) (phone held upright in portrait) -> getOrientation
   to get the azimuth. Convert magnetic to true north with GeomagneticField declination.
   Smooth it with a low-pass filter on sin/cos (not on raw degrees, which break at 0/360).
   Expose a Flow<Float>.
3. Navigator logic (plain Kotlin class, unit-tested):
   - target = the next route point that is >= 10 m ahead of the user along the route
   - advance the target when the user is within 12 m of it
   - arrived when within 15 m of the destination
   - off-route when > 40 m from the nearest route segment for 3 consecutive fixes -> refetch
     the route
4. Overlay: a Compose arrow (Canvas or vector) rotated by
   normalize(bearingToTarget - heading) in the range -180..180, animated with
   animateFloatAsState using shortest-path rotation. Show the distance to the next turn,
   the instruction text, and the GPS accuracy. If accuracy > 25 m, show "Weak GPS".
   If the magnetometer accuracy is UNRELIABLE or LOW, show "Calibrate compass
   (move phone in a figure-8)".
Done when: walking a real route of about 300 m, the arrow points along the route within
about 20°, steps advance, and "You have arrived" appears at the destination. Write down where
it went wrong. That decides whether Step 7 is worth doing.
```

## Step 7 — (Optional upgrade) ARCore Geospatial 3D arrows
```
Add ARCore (com.google.ar:core, latest stable) and SceneView for Compose (or the ARCore
Kotlin samples' renderer if SceneView causes problems). Enable Geospatial mode with the API
key from local.properties (manifestPlaceholders, never committed). Add
<meta-data android:name="com.google.ar.core" android:value="optional"/> so phones without
ARCore still use the Step 6 2D mode.
Flow:
- Check ArCoreApk availability -> session -> GeospatialMode.ENABLED.
- Check VPS availability at the current location with checkVpsAvailabilityAsync.
- Wait until Earth.trackingState == TRACKING and horizontal accuracy < 10 m and
  heading accuracy < 15°. Until then, show the 2D arrow plus "Scan buildings around you".
- Place terrain anchors (resolveAnchorOnTerrainAsync) at the next 3 route points, with a 3D
  arrow model at each one, rotated to face the next point. Detach anchors that are behind
  the user.
- If tracking is lost for more than 3 s, fall back to the 2D arrow automatically.
Done when: in an area with Street View coverage, the 3D arrows sit on the ground along the
route and stay stable while walking. Where there is no VPS, the app falls back cleanly.
```

## Step 8 — Hardening
```
Review the whole app for: lifecycle leaks (sensor listeners, location callbacks, AR session
must all stop in onPause), battery (stop GPS when the AR screen is not visible), rotation and
process death (keep the destination in SavedStateHandle), network failure while rerouting, and
API keys not in git. Add a debug-only overlay that shows raw heading, bearing, accuracy and
target index. List the issues you find and fix them one at a time. Do not refactor anything
else.
Done when: a 1 km walk runs without crashes and the debug overlay values look sane.
```
