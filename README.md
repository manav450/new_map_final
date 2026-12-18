# RoboExpo Navigator

Offline native Android indoor navigation for the ROBO EXPO ICRM 2026 venue.

## Requirements and setup

- **Android Studio** (or Android SDK with `compileSdk 36`, `targetSdk 35`, `minSdk 26`).
- **JDK 17** for Gradle builds (Gradle 8.13 / AGP 8.13.2).
- The venue graph (`nodes.csv`, `edges.csv`) and calibrated floorplan (`floorplan.png`) are bundled in `app/src/main/assets`; no backend connection is required.

## Build, test, and static analysis commands

Set `ANDROID_HOME` (and `JAVA_HOME` to a JDK 17 installation if your default `java` is a newer major version):

- **Build debug APK:**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew assembleDebug`
  Output APK: `app/build/outputs/apk/debug/app-debug.apk`
- **Install on connected device/emulator:**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew installDebug`
- **Run local JVM unit tests:**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew testDebugUnitTest`
- **Run instrumented Compose UI tests (requires a connected device or booted emulator; no camera hardware required):**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew connectedDebugAndroidTest`
- **Run Android Lint:**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew lintDebug`
- **Run KtLint formatting/style checks:**
  `ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew ktlintCheck`

## Positioning modes and Settings

Open **Settings** from the Home screen to configure:

- **Voice guidance:** Optional on-device `TextToSpeech` for active route instructions and arrival. Fails gracefully without blocking visual navigation if TTS or language data is unavailable.
- **Distance units:** Switch between metric (`m`) and imperial (`ft`) across Home route preview, the map route sheet, step list, and voice prompts.
- **Show debug nodes on map:** Persists the walkable graph node overlay toggle (also toggleable directly from the map top bar).
- **Positioning mode:**
  - **QR only (default):** Uses QR and manual anchors only. Wi-Fi corrections and PDR motion sensors are disabled.
  - **Wi-Fi assisted:** Uses QR hard anchors plus explicit on-demand **Check Wi-Fi** corrections bounded along walkable graph edges (`<= 1.5 m` per check, minimum confidence threshold `0.20`). PDR motion is disabled.
  - **Wi-Fi + motion:** Uses QR hard anchors, explicit on-demand **Check Wi-Fi** corrections, and graph-constrained PDR step/heading fusion while the route map is visible.
  - **Live Wi-Fi:** Requests a fresh Wi-Fi scan about every 20 seconds while the route map is visible. A matching surveyed junction ahead on the route updates the position cursor. Android can throttle scans; after a throttle response, the app waits two minutes before the next attempt. Actual updates may therefore take longer and are not a guaranteed continuous stream. PDR motion is disabled.
- **Step length:** Calibratable from `0.35 m` to `1.40 m` (default `0.70 m`). Invalid or out-of-range stored preferences are clamped/reset safely on startup.

## Wi-Fi survey and fingerprint testing

The survey screen is a hidden developer tool: open **View map data status** from Home, then long-press the **Venue data** heading. Grant Location and (on Android 13+) Nearby devices permissions, enable Wi-Fi and Location services, choose a node, and capture three **fresh** scans while standing still at that node. Each node's averaged BSSID/SSID/RSSI fingerprint is stored locally in Room. Use **Export JSON** and **Import JSON** to share surveys; imports merge by node ID and replace matching node fingerprints.

The screen also offers a one-shot weighted k-NN position estimate against saved fingerprints. The estimate is coarse, reports a confidence value, and is projected onto the nearest walkable graph edge. It is an experimental correction signal, not a substitute for QR anchors.

### Android Wi-Fi scan throttling notes

Android limits foreground Wi-Fi scan requests (typically four scans per app in two minutes on Android 9+). When Android throttles a scan request, the app does **not** count cached results as fresh survey samples or apply cached results as navigation corrections. **Wi-Fi assisted** and **Wi-Fi + motion** use the explicit **Check Wi-Fi** action; **Live Wi-Fi** requests scans automatically at a conservative interval while the route map is visible and tolerates throttled results. For repeatable developer surveys in the field, toggle **Developer options → Networking → Wi-Fi scan throttling** (wording varies by Android version); do not rely on disabling throttling for end-user devices.

## QR labels

Install the Python dependencies and generate printable `NAV:<id>` QR labels from `app/src/main/assets/nodes.csv`:

```bash
python3 -m pip install "qrcode[pil]"
python3 tools/generate_qr_codes.py
```

This writes one PNG per node into `qr-codes/` encoding `NAV:<id>` with the node name captioned below the code. Print labels large enough for reliable camera focus and test each label onsite before placement.

## Known limitations and onsite validation needed

- Indoor Wi-Fi RSSI is noisy and environment-specific; positioning accuracy cannot be guaranteed or quoted without onsite venue measurements and adequate multi-sample node coverage.
- Wi-Fi estimates require previously surveyed nodes and shared BSSIDs, and crowd density or AP changes can degrade accuracy.
- PDR uses approximate step-length calibration and device heading sensors, which are sensitive to magnetic interference indoors; sensor motion is collected only while the route map is visible.
- Camera QR scanning, physical Wi-Fi scan behavior, hardware step/rotation sensors, TTS voices across devices, and floorplan landmark alignment require validation on physical Android hardware in the venue.
