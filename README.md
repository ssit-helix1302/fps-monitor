# FPS Monitor

**FPS Monitor** is a real-time Android frame rate, thermal, power, and memory HUD utility powered by **SurfaceFlinger** and **Shizuku**. Designed around a calm **Daylight Mist** and **Soft Dark Slate** interface, it displays a draggable floating overlay over games and apps and tracks per-app session analytics afterward.

---

## Screenshots

| Console | HUD Builder | Live Overlay (Active) | Floating Overlay HUD |
| :---: | :---: | :---: | :---: |
| ![Console UI](docs/screenshots/app-console.png) | ![HUD Builder UI](docs/screenshots/app-hud.png) | ![Console with Active Overlay](docs/screenshots/app-console-active.png) | ![Floating Overlay HUD](docs/screenshots/overlay-hud.png) |

---

## Features

- **SurfaceFlinger FPS Engine (Shizuku)**
  - Reads foreground surface frame timestamps directly via **Shizuku** for accurate in-game FPS across **Vulkan** and **OpenGL ES**.
  - Supports two measurement methods:
    - **Layer Latency (Default):** Measures frame latency per layer, with automatic `TimeStats` fallback if unsupported.
    - **TimeStats:** Reads compositor statistics directly (recommended if Layer Latency reports incorrect FPS).
- **Hardware Telemetry Overlay Channels**
  - Real-time FPS *(requires Shizuku)*
  - CPU & GPU temperatures and utilization (`%`) *(requires Shizuku)*
  - Unified SoC package temperature *(requires Shizuku)*
  - Battery temperature, instantaneous wattage (`W`), and amperage (`mA`)
  - Available / Used RAM and SWAP readouts (`GB` or `MB`)
- **Console (`CONSOLE` Tab)**
  - Telemetry arc gauge, live overlay preview, and one-tap **`START OVERLAY`** / **`STOP OVERLAY`** button
  - **Permissions** panel with refresh, overlay status, and Shizuku status / permission grant
  - **Quick Channels** strip (`FPS`, `CPU°`, `GPU°`, `BAT°`, `WATT`, `RAM`)
  - Android **Quick Settings Tile** (`FpsTileService`) to toggle the overlay from anywhere
- **Live HUD Builder (`HUD` Tab)**
  - Sticky **`LIVE HUD OUTPUT`** preview strip with **`RESET`**
  - **Measurement Engine:** Configure SurfaceFlinger (`Layer Latency` / `TimeStats`)
  - **Screen Anchor:** 6-point corner/edge snap presets (`TL`, `TC`, `TR`, `BL`, `BC`, `BR`) plus free dragging in game
  - **Visual Styling:** Text size, text opacity, background opacity, color presets, custom color picker, and adaptive `AUTO` FPS coloring
  - **Telemetry Channels:** Toggle individual FPS, thermal, load, battery, and RAM/SWAP readouts
- **Per-App Telemetry & Session Logs (`APPS` & `LOGS` Tabs)**
  - Launcher app grid with per-app recording toggles and quick launch
  - Session history with average/peak FPS metrics, FPS and temperature (`BAT`, `CPU`, `GPU`) charts, and shareable PNG benchmark scorecards
- **Settings**
  - App theme selector (**System**, **Light**, **Dark**)
  - Custom **Hardware Names** (`CPU`, `GPU`, `SoC`) displayed in telemetry and scorecards
- **Reliability**
  - Isolated-process crash reporter (`CrashActivity`) that captures uncaught exceptions cleanly

---

## Option 1: Download `fpsmonitor.apk`

To install the app directly on your Android device without compiling from source:

1. Download **`fpsmonitor.apk`** (or the versioned release APK) from the [Releases page](https://github.com/ssit-helix1302/fps-monitor/releases).
2. On your Android device (**Android 8.0 / API 26 or higher**), open the APK and allow installation from your browser or file manager if prompted.
3. Open **FPS Monitor**, go to the **Console** tab, and grant **Overlay** permission (Shizuku can also grant it automatically).
4. Start **Shizuku** to enable SurfaceFlinger FPS, CPU/GPU thermals, SoC temperature, and CPU/GPU load telemetry.
5. Tap **`START OVERLAY`** to launch the floating HUD.

---

## Option 2: Build from Source

### Prerequisites

- **JDK 17** or newer (CI uses **JDK 21**)
- **Android SDK** (`compileSdk` / `targetSdk` **36**, `minSdk` **26**) with Build-Tools installed
- **Android Studio** (optional, or use the included Gradle wrapper)

### 1. Clone the Repository

```bash
git clone https://github.com/ssit-helix1302/fps-monitor.git
cd fps-monitor
```

### 2. Configure the Android SDK Path (CLI Builds)

Create a `local.properties` file in the project root (or open the project in Android Studio to generate it automatically):

```properties
# Windows example
sdk.dir=C\:\\Users\\<YourUsername>\\AppData\\Local\\Android\\Sdk

# macOS / Linux example
# sdk.dir=/home/<YourUsername>/Android/Sdk
```

### 3. Run Unit Tests and Build the APK

**Windows (PowerShell or Command Prompt):**

```bat
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK is written to:

```text
app\build\outputs\apk\debug\app-debug.apk
```

To copy it to the repository root as `fpsmonitor.apk`:

```powershell
Copy-Item app\build\outputs\apk\debug\app-debug.apk .\fpsmonitor.apk
```

**macOS / Linux:**

```bash
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk ./fpsmonitor.apk
```

### 4. Build a Signed Release APK (Optional)

Release signing reads credentials from either environment variables or a `.env` file in the repository root (both are git-ignored):

```env
KEYSTORE_FILE=C:/path/to/release.jks
KEYSTORE_PASSWORD=your_keystore_password
KEY_ALIAS=your_key_alias
KEY_PASSWORD=your_key_password
```

Then run:

```bash
./gradlew assembleRelease
```

Output path:

```text
app/build/outputs/apk/release/app-release.apk
```

### 5. Build in Android Studio

1. Select **File > Open** and choose the `fps-monitor` folder.
2. Wait for Gradle sync to finish.
3. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)** to produce `app-debug.apk`.

---

## Installing via ADB

```bash
adb install -r fpsmonitor.apk
```

---

## Shizuku Setup

**Shizuku** is required for:

- **SurfaceFlinger** game FPS tracking (`Layer Latency` and `TimeStats` methods)
- CPU, GPU, and unified SoC thermal sensor readouts
- CPU and GPU utilization readouts
- One-tap overlay (`SYSTEM_ALERT_WINDOW`) permission grant from the **Console** screen

Without Shizuku running, battery temperature, battery power/current (`W` / `mA`), and RAM/SWAP channels still operate in the overlay.

---

## Project Structure

```text
fps-monitor/
├── .github/workflows/
│   ├── build.yml                      # CI workflow to test and build the APK
│   └── release.yml                    # Tag-triggered (v*) APK release workflow
├── docs/screenshots/                  # App and floating overlay UI screenshots
├── app/
│   ├── build.gradle.kts               # App module config, dependencies, and signing
│   ├── proguard-rules.pro             # R8 / ProGuard keep rules
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/fpsmonitor/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── FpsApplication.kt
│       │   │   ├── crash/             # Uncaught exception handler
│       │   │   ├── model/             # FpsProvider, GraphicsApi, SurfaceFlingerMethod, RamUnit, session models
│       │   │   ├── overlay/           # FpsOverlayService, FpsTileService, SurfaceFlinger & sensor monitors
│       │   │   ├── recording/         # FpsRecordingManager (per-app session persistence)
│       │   │   ├── shizuku/           # Shizuku lifecycle & command helper
│       │   │   ├── ui/
│       │   │   │   ├── components/    # Color picker dialog
│       │   │   │   ├── crash/         # Crash details activity (:crash process)
│       │   │   │   ├── screen/        # Console/HUD Builder, Apps, Logs, Analytics, Settings
│       │   │   │   └── theme/         # Daylight Mist & Soft Dark Slate palette and typography
│       │   │   ├── util/              # ShellHelper & PNG BenchmarkCardGenerator
│       │   │   └── viewmodel/         # Shared UI & overlay preferences ViewModel
│       │   └── res/                   # Adaptive icons, strings, themes, XML configs
│       └── test/                      # JUnit unit tests (loads, RAM, thermals, analytics, root detection)
├── gradle/libs.versions.toml          # Version catalog (AGP 9.1, Kotlin 2.2, Compose, Shizuku 13)
├── LICENSE                            # MIT License
└── settings.gradle.kts
```

---

## Permissions Explained

- `SYSTEM_ALERT_WINDOW`: Draws the floating performance HUD over games and apps (can be auto-granted via Shizuku).
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE`: Keeps the overlay service running reliably while gaming.
- `POST_NOTIFICATIONS` *(Android 13+)*: Shows the persistent service notification with quick stop control.
- `moe.shizuku.api.permission.SHIZUKU`: Communicates with Shizuku for SurfaceFlinger FPS and privileged sensor readouts.
- `<queries>` (`moe.shizuku.privileged.api`, `MAIN`/`LAUNCHER`): Detects Shizuku installation and populates the **Apps** tab without requiring `QUERY_ALL_PACKAGES`.

---

## License

This project is licensed under the [MIT License](LICENSE) — © 2026 [ssit-helix1302](https://github.com/ssit-helix1302).
