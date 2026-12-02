# Amni-Drive — Architecture Map

**Version:** `v2.1.1` (build 126) · **Companion:** Amni-Map `v3.0.0` (build 43)
**License:** Apache 2.0 · **Website:** https://amni-scient.com/amni-drive

## 1. High-Level Overview

Amni-Drive is a fast, open-source Android Auto replacement built on a **native Gold + Helium core** (`libamni_drive_he.so`) with a lean 51-file Kotlin Android OS bridge (pruned from 112 files). It eliminates Jetpack Compose, MapLibre, and AndroidX Car App Library overhead inside the launcher (~12 MB APK) while projecting the full cockpit directly onto factory head units over USB AOA or Wireless Android Auto.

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
│   ├── wire_codec.gold     AAP/Wireless AA/Amni Link framing & FSM       │
│   ├── nav_engine.gold     Turn phrasing, imperial distances, polyline   │
│   │                       distance, DRM pkg routing, UA & search match  │
│   ├── drive_logic.gold    Heading filter, auto night, auto mute, DPI,   │
│   │                       narration policy, motion state, app category  │
│   ├── aap.gold            Protobuf varint/tag primitives                │
│   ├── gate.gold           Distraction gate & Haversine/bearing math     │
│   ├── scrub.gold          PII/token/IP log scrubber                     │
│   └── drive_abi.gold      C-ABI exports + amni_drive_jni.c JNI bridge   │
│                                                                         │
│  Lean Kotlin Android OS Layer (51 files in app/src/main/java/)          │
│   ├── helium/             HeliumCore JNI, HeliumDriveView (SurfaceView),│
│   │                       HeliumDashFrame, HeliumSettings,              │
│   │                       CarWebPanelView (W3C EME DRM-safe browser)    │
│   ├── wire/               AoaProbeService, AoaSslSession, AaPostTls,    │
│   │                       WirelessAaService, AmniProjectionEngine,      │
│   │                       AaAudioStreamer, CarAudioControl, AoaIo,      │
│   │                       AaPb, AaAapVersion, AaCertStore               │
│   ├── link/               LinkTransport, H264Encoder                    │
│   ├── launcher/           AppCatalog, CarApps, CarEmbed, CarEngine,     │
│   │                       CarMirror                                     │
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
| **Amni Link** | LAN TCP `:17321` / video `:17322` (`_amni-link._tcp`) | Aftermarket Android head units & mounted tablets |
| **Native Launcher** | Android `HOME` role / fullscreen cockpit | Dedicated Android head units & phone dash mounts |

## 3. DRM-Safe In-Panel Media Browser (`CarWebPanelView`)

Native DRM streaming apps set `FLAG_SECURE` + Widevine L1, which Android SurfaceFlinger intentionally blanks on non-HDCP `VirtualDisplay` captures. Amni-Drive **never bypasses DRM or strips `FLAG_SECURE`**. Instead:

- `nav_engine::is_drm_streaming_pkg` & `web_app_id_for_pkg` detect DRM streaming apps and route them cleanly into `CarWebPanelView` (in-panel `WebView` with `LAYER_TYPE_HARDWARE` and standard W3C EME `PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID`).
- `CookieManager` shares sign-in sessions seamlessly with `WebLoginActivity`.
- For strict L1/HDCP-only streams on non-HDCP car displays, a clear non-intrusive banner offers one-tap **PHONE + CAR AUDIO** fallback rather than a silent black box.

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
