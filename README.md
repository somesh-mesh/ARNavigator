# AR Navigator

An Android walking-navigation app that shows the way **on the camera image**. It draws a flowing
trail of dots on the ground along your route, with arrows painted on the street at each turn and
a pin over the destination.

Built with Kotlin and Jetpack Compose. Search and routing use OpenStreetMap data, so no Google
billing is needed. ARCore Geospatial is optional and, when set up, anchors the trail to
real-world positions.

## Features

- **Destination search**: searches near you first (about 11 km around you), then worldwide.
  Results are sorted by distance.
- **Walking routes**: total time, distance, a to-scale route shape and a turn-by-turn step list.
- **AR guidance, two modes:**
  - **Sensor AR** (works on every phone). Route points are projected into the camera image from
    GPS and the phone's full 3D orientation (rotation-vector sensor, corrected to true north),
    using the camera's real field of view. You get a dot trail on the ground, turn chevrons, a
    destination pin and a direction chevron.
  - **3D AR** (ARCore Geospatial). Dots and turn arrows sit on terrain anchors and are placed by
    Google's visual positioning (VPS), which is much more accurate where Street View coverage
    exists. The app falls back to Sensor AR automatically when tracking is poor or lost for more
    than 3 s, when there's no coverage, or when no key is set.
- **Navigation logic**: follows the next route point, advances along the route, shows
  "You have arrived" within 15 m of the destination, and reroutes when you're more than 40 m off
  the route for 3 GPS fixes in a row (at most once per 15 s).
- **Warnings**: "Weak GPS" when accuracy is worse than 25 m, a compass calibration prompt,
  rerouting status, and a debug panel (debug builds only) with raw heading, bearing, accuracy
  and target index.
- **Robustness**: GPS and sensors stop when the screen isn't visible, the destination survives
  the app being killed in the background, and the app keeps the old route if rerouting fails
  while offline.

## Requirements

- Android Studio (Ladybug or newer) and JDK 17
- A **physical** Android phone, API 24+, with GPS and a compass. Emulators don't have a usable
  compass or GPS and can't run ARCore Geospatial.
- Optional, for 3D AR: a phone that [supports ARCore](https://developers.google.com/ar/devices)
  with Google Play Services for AR installed

## Setup

### 1. Clone and open

```bash
git clone https://github.com/somesh-mesh/ARNavigator.git
```

Open the folder in Android Studio and let Gradle sync.

### 2. Configure `local.properties`

`local.properties` is gitignored. Never commit it. Android Studio creates it with `sdk.dir`;
add these optional lines:

```properties
# Contact for the Nominatim User-Agent (their usage policy asks for one), e.g. an email.
# Without it the app sends "ARNavigator/0.1".
NOMINATIM_CONTACT=you@example.com

# ARCore Geospatial API key. Without it the app uses Sensor AR only.
ARCORE_API_KEY=AIza...
```

### 3. (Optional) Get an ARCore API key

1. In [Google Cloud Console](https://console.cloud.google.com/), create or select a project.
2. **APIs & Services → Library**: enable the **ARCore API**.
3. **APIs & Services → Credentials → Create credentials → API key**. Copy the `AIza…` key.
   This is an API key, not an OAuth client ID.
4. Restrict the key:
   - **Application restrictions → Android apps**: add package `com.somesh.arnav` and the
     SHA-1 of your signing certificate. For debug builds, get it with:
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore \
       -alias androiddebugkey -storepass android -keypass android | grep SHA1
     ```
   - **API restrictions**: restrict the key to **ARCore API**.
5. Put it in `local.properties` as `ARCORE_API_KEY=…` and rebuild.

The key is injected into the manifest at build time through `manifestPlaceholders`, so it ends
up inside the APK. The restrictions in step 4 are what protect it.

### 4. Build and run

```bash
./gradlew :app:installDebug      # build and install on the connected phone
./gradlew :app:testDebugUnitTest # unit tests
```

Grant location and camera permissions on first launch. To try it, pick a destination
300–500 m away and walk with the phone held upright.

## Project structure

```
app/src/main/java/com/somesh/arnav/
├── MainActivity.kt
├── data/                       # Android + network data sources
│   ├── LocationTracker.kt      # FusedLocationProvider as a Flow (1 s, high accuracy)
│   ├── HeadingProvider.kt      # rotation-vector orientation, true-north heading, smoothing
│   ├── NominatimApi.kt         # place search
│   ├── OsrmApi.kt              # walking routes and maneuver -> instruction text
│   ├── Geo.kt                  # haversine distance, bearing, point-to-segment distance
│   └── Network.kt, Models.kt
├── nav/                        # pure Kotlin, unit-tested
│   ├── Navigator.kt            # target / arrival / off-route logic
│   ├── ArPath.kt               # dot trail, ground chevrons, camera projection math
│   └── AppNavHost.kt           # Search -> Route preview -> AR
└── ui/
    ├── SearchScreen.kt, RoutePreviewScreen.kt, ArNavigationScreen.kt
    ├── GroundOverlay.kt        # Sensor AR: dots, turn chevrons, destination pin
    ├── GeoArView.kt            # ARCore Geospatial (SceneView) + 3D dots and arrows
    ├── TurnIcon.kt, CameraFov.kt, PermissionGate.kt, LocationFeed.kt
    ├── NavigationViewModel.kt  # shared state, search, routing, rerouting
    └── theme/Theme.kt
app/src/main/assets/models/     # arrow.glb, dot.glb (generated by tools/make_arrow_glb.py)
PROMPTS.md                      # the step-by-step build plan this app follows
```

## Data sources and usage policies

- **Search**: [Nominatim](https://nominatim.org/) (OpenStreetMap). The app keeps to the
  [usage policy](https://operations.osmfoundation.org/policies/nominatim/): at most 1 request
  per second, input debounced by 500 ms, and an identifying User-Agent.
- **Routing**: [OSRM](https://project-osrm.org/) foot profile on the FOSSGIS server
  `routing.openstreetmap.de/routed-foot`. The `router.project-osrm.org` demo server ignores the
  foot profile and returns car routes. Both public servers are for light use only; host your
  own OSRM for anything bigger.
- Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), ODbL. The
  credit is shown in the app.

## Known limitations

- **Sensor AR wobbles**: GPS error (5–15 m) and compass drift move the trail. It's a guide,
  not surveyed precision. 3D AR fixes this where VPS coverage exists.
- **16 KB page size**: SceneView 2.2.1 bundles Filament 1.52, whose native libraries aren't
  16 KB-aligned. Debug builds on Android 15+ show a warning dialog. Google Play requires 16 KB
  alignment for new app updates, so upgrade SceneView before publishing. That upgrade needs a
  newer Kotlin and Compose.
- Instructions are English only.
