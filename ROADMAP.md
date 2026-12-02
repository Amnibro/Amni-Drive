# Roadmap

Honest engineering track for **Amni-Drive** — open-source Android Auto replacement built on Gold + Helium.

## Completed

### v1.x — Wire Protocol & Multi-Mode Foundation
- USB AOA accessory host, TLS handshake, AAP protobuf framing, hardware H.264 encoder, touch/key/rotary input backchannel.
- Wireless Android Auto (Bluetooth RFCOMM bootstrap + Wi-Fi AP auto-join + TCP `:5277`).
- Multi-frame AAP RX reassembly (>16 KB discovery payloads on VW/Audi MIB, Ford SYNC 4, GM), Sensor & Bluetooth channel handshakes, optional USB/Wi-Fi AAP PCM audio bridge, and portrait head-unit layouts.
- Amni Link (Wi-Fi/LAN projection to Android head units/tablets) and native Android launcher mode.

### v2.0 — Pure Gold + Helium Native Cockpit
- Replaced Jetpack Compose, MapLibre, and Car App Library inside Amni-Drive with a pure native Gold + Helium UI renderer, layout engine, 3D dash roller physics, typography engine, and business logic core (`libamni_drive_he.so`, ~12 MB APK).
- 7 live cockpit fonts, 4 live Helium text sizes, Auto Light/Dark from Car headlights or Phone light sensor, Focus Mode, customizable controls dock with 1-tap Map/Media swap, auto phone media mute on USB car audio, and free OpenStreetMap fallback tiles.

### v2.1 — Expanded Gold Core, DRM-Safe Media Browser & Unified Settings Studio
- Moved AAP/Wireless AA/Amni Link wire framing, session state machine, turn phrasing/formatting, polyline distance, DRM package classification, UA cleanup, and multi-token settings search into Gold + Helium (`wire_codec.gold`, `nav_engine.gold`) with Linux host `.so` unit-test execution.
- Added W3C EME in-panel `CarWebPanelView` for DRM-safe streaming (shared login cookies, desktop UA toggle, honest Phone + Car Audio fallback — never breaks DRM or displays silent black screens).
- Unified Settings Studio with live cross-tab Search (quick chips + native Helium touch keyboard), expandable 39-Theme Preview Dropdown with live miniature cockpit swatches, and side-by-side Live Cockpit Preview.
- Companion **Amni-Map v3.0.0** precision cartography overhaul (Helium Precision Day/Night styles, metallic 3D-shaded Nav Puck, compact frosted controls).

## Next

- **OEM Head-Unit Verification Matrix:** Expand community-verified compatibility table across Mazda, Honda, Toyota, Subaru, VW/Audi MIB, Ford SYNC 4, GM, Kia/Hyundai, and wireless dongles (AAWireless, Motorola MA1).
- **Audio & Mic Polish:** Wider hardware validation for AAP PCM microphone capture and Bluetooth HFP handoff across factory stereos.
- **Offline Vector Tile Engine:** Direct native Helium vector map renderer for zero-dependency offline fallback when Amni-Map is not installed.
- **Additional Gold Migrations:** Move remaining OSRM JSON parsing and telemetry aggregation into Gold + Helium modules.

## Non-Goals

- Google commercial Android Auto certification.
- Bypassing DRM (`FLAG_SECURE` / Widevine) or shipping proprietary OEM/Google binaries.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). PRs and hardware compatibility reports are welcome.
