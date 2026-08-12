# Sony Alpha Remote - PROJECT KNOWLEDGE BASE

**Generated:** 2026-08-12
**VCS:** not a git repo (no commit/branch)

## OVERVIEW
Android (Kotlin + Jetpack Compose, Material3) USB-tethered remote control for Sony Alpha/PXW cameras via PTP. Live view monitor, focus/shutter/exposure controls, presets, gallery. Camera-less SIMULATOR mode is the default runtime path; real USB PTP is claimed but not yet implemented. UI text is Chinese (zh-CN).

## STRUCTURE
```
sony-alpha-remote/
├── app/                     # single Gradle module (settings.gradle.kts includes only :app)
│   └── src/
│       ├── main/java/com/example/   # all Kotlin (18 files, ~3.8k lines)
│       │   ├── MainActivity.kt      # entry, 4-tab NavigationBar, snackbar events
│       │   ├── MainViewModel.kt     # thin VM: wires USB manager + repository
│       │   ├── data/                # models + Room + repository
│       │   ├── usb/                 # SonyUsbManager (PTP bulk endpoints)
│       │   └── ui/                  # screens, components, theme
│       ├── test/                    # Robolectric + Roborazzi (JVM)
│       └── androidTest/             # instrumented (Example only)
├── CRSDK/                   # vendored Sony Camera Remote SDK C headers - REFERENCE ONLY, never edited
├── gradle/                  # wrapper + libs.versions.toml
├── build.gradle.kts         # root: plugin aliases only (apply false)
├── settings.gradle.kts      # pluginManagement + rootProject.name = "Sony Alpha Remote"
├── gradle.properties        # caching, config-cache, kotlin in-process compiler
├── metadata.json            # AI Studio app manifest (Gemini server-side capability)
└── .env.example             # GEMINI_API_KEY (Secrets plugin reads .env)
```

## WHERE TO LOOK
| Task | Location | Notes |
|------|----------|-------|
| App startup / navigation / snackbars | `app/src/main/java/com/example/MainActivity.kt` | NavTab sealed class, 4 tabs |
| Camera state + business logic | `data/repository/CameraRepository.kt` | CameraEvent sealed class, StateFlow/SharedFlow |
| Camera model enums + default state | `data/models/CameraModels.kt` | CameraState, SonyCameraModel (20 models) |
| USB attach/detach + device matching | `usb/SonyUsbManager.kt` | vendor 0x054C, bulk endpoints, model-name matching |
| Room schema / DAOs | `data/db/` | AppDatabase v2 + EntitiesAndDaos |
| Screens | `ui/screens/` | Connect, Gallery, Presets, RemoteControl |
| Reusable UI | `ui/components/` | Histogram, LiveView, ParamPanel, ShutterBar |
| Dark camera theme | `ui/theme/` | Color.kt palette (SonyOrange, FocusGreen, RecRed) |
| USB device filter | `app/src/main/res/xml/device_filter.xml` | Sony VID + PTP class 6/1/1 |
| Dependency versions | `gradle/libs.versions.toml` | single source of truth |
| Test config | `app/build.gradle.kts` | Robolectric SDK 36, Roborazzi screenshots |

## CODE MAP
Central symbols (module: file):

| Symbol | Type | File | Role |
|--------|------|------|------|
| `MainActivity` | class | MainActivity.kt | entry; collects cameraState/presets/galleryMedia |
| `NavTab` | sealed class | MainActivity.kt | Remote/Connect/Presets/Gallery tabs |
| `MainViewModel` | class | MainViewModel.kt | pass-through to CameraRepository + SonyUsbManager |
| `CameraRepository` | class | data/repository/CameraRepository.kt | all camera logic; simulated shutter/video; presets; gallery seeding |
| `CameraEvent` | sealed class | data/repository/CameraRepository.kt | ShutterTriggered/FocusLocked/VideoRecordingToggled/MessageToast |
| `CameraState` | data class | data/models/CameraModels.kt | single source of UI state (exposure, focus, overlays) |
| `SonyCameraModel` | enum | data/models/CameraModels.kt | 20 bodies, modelName/sensor/MP/mount |
| `SonyUsbManager` | class | usb/SonyUsbManager.kt | USB receivers, permission, PTP connect, model detect |
| `AppDatabase` | class | data/db/AppDatabase.kt | Room, fallbackToDestructiveMigration |
| `PresetEntity`/`GalleryEntity` | data class | data/db/EntitiesAndDaos.kt | Room tables shooting_presets / gallery_media |

## CONVENTIONS
- **Simulation-first**: `isSimulatedMode=true` and `isConnected=true` are defaults; USB attach flips to real mode. All parameter setters just mutate `CameraState` + vibrate.
- **State via StateFlow only**: `CameraRepository` owns `cameraState: StateFlow<CameraState>` + `events: SharedFlow<CameraEvent>`; UI collects, never mutates.
- **Chinese UI strings**: displayName/label fields embed zh-CN text directly in enums/constants (no strings.xml except app_name).
- **Compose Material3 + custom dark palette** in ui/theme/Color.kt (no dynamic color, darkTheme forced).
- **Enums for options**: every camera parameter is an enum in CameraModels.kt with displayName/label.
- **Room + KSP + Moshi codegen** for persistence; DB version 2.
- **Commented-out deps stay commented** in build.gradle.kts instead of being deleted (intentional per comment).
- **Secrets plugin**: reads `.env`/`.env.example` for GEMINI_API_KEY; google-services WARN (no json needed).

## ANTI-PATTERNS (THIS PROJECT)
- Do NOT add real PTP/Camera Remote SDK calls without flipping `isSimulatedMode` accordingly - the whole UI assumes simulation semantics.
- Do NOT reorder/rename `CameraEvent` subclasses - MainActivity's `when` must stay exhaustive.
- Do NOT edit `CRSDK/` - vendored SDK headers, reference only.
- Do NOT bump Room version without migration: `fallbackToDestructiveMigration()` wipes user data.
- Do NOT move `RemoteControlScreen.kt` without fixing its package: file lives in `ui/screens/` but declares `package com.example.ui.components` (MainActivity imports it from components).

## COMMANDS
```bash
# Build debug APK
.\gradlew.bat :app:assembleDebug
# Run JVM tests (Robolectric + Roborazzi)
.\gradlew.bat :app:testDebugUnitTest
# Instrumented tests (device/emulator)
.\gradlew.bat :app:connectedDebugAndroidTest
# Screenshot test regeneration (Roborazzi)
.\gradlew.bat :app:testDebugUnitTest -P roborazzi.test.record=true
# Release build (requires my-upload-key.jks + KEYSTORE_PATH/STORE_PASSWORD/KEY_PASSWORD env)
.\gradlew.bat :app:assembleRelease
```

## NOTES
- **Broken tests (pre-existing)**: `ExampleRobolectricTest` asserts app_name == "My Application" but strings.xml says "Sony Alpha Remote"; `GreetingScreenshotTest` calls `Greeting("Robolectric")` which does not exist in the codebase. Do not "fix" by deleting - they predate this KB and may need real equivalents.
- `androidx.navigation` is a dependency but navigation is manual (tab index + `when`), no NavHost.
- Retrofit/OkHttp/Moshi/Firebase-AI declared but no API client code exists yet.
- `SonyUsbManager._isConnected` defaults true even with no device - status UI shows "USB OTG" until simulated fallback.
- Shutter trigger fabricates a GalleryEntity with a mock drawable URI; no real capture bytes.
- compileSdk uses `release(36) { minorApiLevel = 1 }` (AGP 9.1.1 feature).
- Baseline profiles exist under `app/release/baselineProfiles/`.
- `.omo/` contains agent session artifacts - not app code.
