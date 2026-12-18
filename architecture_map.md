# Amni-Drive — Architecture Map

**Version:** `v3.3.3` (build 160) · **Companion:** Amni-Map `v3.0.1` (build 44)
**License:** Apache 2.0 · **Website:** https://amni-scient.com/amni-drive

## 1. High-Level Overview

Amni-Drive projects the dashboard to the car over USB or Wireless Android Auto. Gold and Helium provide the native core in `libamni_drive_he.so`. Java connects that core to Android.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                         Amni-Drive (Android APK)                        │
│                                                                         │
│  Native Gold + Helium Core (helium/*.gold -> *.amni -> libamni_drive_he)│
│   ├── drive_ui.gold       Interactive UI state machine, hit-tester,     │
│   │                       Settings Studio, 39-Theme Preview Dropdown,   │
│   │                       Helium touch search keyboard, Apps & Tile UI  │
│   ├── cockpit_render.gold 1-to-1 RGBA software renderer + TTF text      │
│   ├── layout.gold         13 cockpit layouts, Focus Mode, Swap, Docks   │
│   ├── look.gold           39 light/dark palettes, typography scale      │
│   ├── drum3d.gold         3D Dash Roller spring-damper physics          │
│   ├── wire_codec.gold     AAP and Wireless AA framing & FSM             │
│   ├── nav_engine.gold     Turn phrasing, imperial distances, polyline   │
│   │                       distance, DRM pkg routing, UA & search match  │
│   ├── drive_logic.gold    Heading filter, auto night, auto mute, DPI,   │
│   │                       narration policy, motion state, app category  │
│   ├── aap.gold            Protobuf varint/tag primitives                │
│   ├── gate.gold           Distraction gate & Haversine/bearing math     │
│   ├── scrub.gold          PII/token/IP log scrubber                     │
│   └── drive_abi.gold      C-ABI exports + amni_drive_jni.c JNI bridge   │
│                                                                         │
│  Android platform bindings (app/src/main/java/)                         │
│   ├── helium/             HeliumCore JNI, HeliumDriveView (SurfaceView),│
│   │                       HeliumDashFrame, HeliumSettings,              │
│   │                       CarWebPanelView for supported websites        │
│   ├── wire/               AoaProbeService, AoaSslSession, AaPostTls,    │
│   │                       WirelessAaService, AmniProjectionEngine,      │
│   │                       AaAudioStreamer, CarAudioControl, AoaIo,      │
│   │                       AaPb, AaAapVersion, AaCertStore               │
│   ├── link/               H264Encoder                                   │
│   ├── launcher/           AppCatalog, CarApps, CarEmbed,                │
│   │                       TileSurfaceProvider                           │
│   ├── shell/              ShellAngel                                    │
│   ├── map/                HeliumMapView (OSM fallback), LocationTracker,│
│   │                       GeoMath                                       │
│   ├── diag/               PerfCounters, LogScrubber, CrashReporter      │
│   ├── media/              MediaSessionBridge                            │
│   ├── gate/               GateManager, speed/MotionEngine               │
│   └── update/             OtaUpdater (SHA-256 verified OTA & Hub)       │
└─────────────────────────────────────────────────────────────────────────┘
```

## 2. Deployment Modes

| Mode | Transport | Target Hardware |
| --- | --- | --- |
| **Amni Wire (USB AOA)** | USB Accessory + TLS + AAP + H.264 + optional PCM audio | Stock factory Android Auto head units |
| **Amni Wire (Wireless AA)** | BT RFCOMM bootstrap + Wi-Fi AP auto-join + TCP `:5277` | Wireless factory head units & AAWireless/MA1 dongles |
| **Native Launcher** | Android `HOME` role / fullscreen cockpit | Dedicated Android head units & phone dash mounts |

## 3. App windows and media

- [Start the window helper from an authorized computer](docs/usb-app-windows.md). `CarApps` authenticates to `ShellAngel` over loopback. `TileSurfaceProvider` supplies the app surface. The car takes priority when both displays request the music window.
- The active dashboard checks the music task on its own display. Gold’s `window_recovery` requests a surface rebind or one launch for a confirmed empty window. Seeing the task again clears the retry limit.
- Switching USB modes can restart Android’s debugging service and stop the helper. Drive detects a returning helper. The app cannot start it on its own.
- Spotify and YouTube Music run their own activities beside the map. When the helper is stopped, playback controls and the available media library remain accessible.
- `nav_engine` identifies protected video packages. `PhysicalDisplayHost` opens the native player on a compatible external display or the phone. The catalog directs missing protected apps to their store listings.
- `CarWebPanelView` handles supported websites. The dash keyboard accepts map searches while parked.

## 4. Companion Map Architecture (`Amni-Map v3.0.0`)

Amni-Map renders live inside Amni-Drive's map pod over a shared surface (`CarEmbed` / `AmniMapSurfaceView`) using its own Gold + Helium native core (`libamni_map_he.so`):

- **Helium Precision Day & Night** default cartography with decluttered transit/POI weights.
- **Helium 3D-shaded Metallic Nav Puck** (`render_nav_puck_rgba`) as default vehicle cursor (plus optional 3D Filament vehicles).
- Compact frosted map controls and synced theme/night/route settings via `AmniMapStudio`.

## 5. Testing & Native Verification

- `scripts/build_helium_android.sh` compiles `drive_abi.amni` + `amni_drive_jni.c` into:
  - `app/src/main/jniLibs/arm64-v8a/libamni_drive_he.so`
  - `app/src/main/jniLibs/x86_64/libamni_drive_he.so`
  - `app/build/helium-host/libamni_drive_he.so` (Linux x86_64 host library loaded automatically by `./app:testDebugUnitTest`).
- Every `.gold` module includes a native `main()` self-test runnable via `gold run <module>.gold`.
