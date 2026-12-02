<div align="center">

# Amni-Drive

**Open-source USB & Wireless Android Auto replacement — powered by Gold + Helium.**

Phone as the brain, factory car screen as the display. No root, no ADB required, no account, SHA-256 verified OTA updates, and a slim ~12 MB pure native cockpit.

[![Version](https://img.shields.io/github/v/release/Amnibro/Amni-Drive?label=Release&color=00D48A&style=for-the-badge)](https://github.com/Amnibro/Amni-Drive/releases/latest)
[![Engine](https://img.shields.io/badge/Core-Gold%20%2B%20Helium-111827?style=for-the-badge&logoColor=00D48A)](helium/)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-1F2937?style=for-the-badge)](https://amni-scient.com/amni-drive)
[![License](https://img.shields.io/badge/License-Apache%202.0-00D48A?style=for-the-badge)](LICENSE)

[Website](https://amni-scient.com/amni-drive) · [Download APK](https://amni-scient.com/downloads/amni-drive.apk) · [Car Suite ZIP](https://amni-scient.com/downloads/amni-drive-suite.zip) · [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Famni-scient.com%2Fdownloads%2Famni-drive.apk) · [Architecture](architecture_map.md) · [Roadmap](ROADMAP.md)

<br/>

<img src="docs/screenshots/cockpit_dark.png" alt="Amni-Drive v2.1.2 Cockpit with Live Embedded Amni-Map v3.0.1" width="100%" />

</div>

---

## Get It

| Channel | Package | Notes |
| --- | --- | --- |
| **Direct Signed APK** | [`amni-drive.apk`](https://amni-scient.com/downloads/amni-drive.apk) | ~13 MB standalone pure Gold + Helium APK (Android 8.0+, `arm64-v8a` & `x86_64`) |
| **Car Suite Pack (ZIP)** | [`amni-drive-suite.zip`](https://amni-scient.com/downloads/amni-drive-suite.zip) | Amni-Drive v2.1.2 + **Amni-Map v3.0.1** + Amni-Browse in one signed bundle |
| **Obtainium** | [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Famni-scient.com%2Fdownloads%2Famni-drive.apk) | Automatic update tracking directly from GitHub Releases / `amni-scient.com` |
| **GitHub Releases** | [Latest Release](https://github.com/Amnibro/Amni-Drive/releases/latest) | Signed APKs, Car Suite ZIP, and release notes |
| **SHA-256 OTA Feed** | [`android-latest.json`](https://amni-scient.com/drive/android-latest.json) | Built-in SHA-256 verified auto-updater & companion app hub |

> **Safety & Independence:** Independent open-source project by Amni-Scient. Not affiliated with or certified by Google LLC or any vehicle OEM. Obey local driving laws — driver-facing safety gating stays enabled by default.

---

## Visual Tour

<table>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/cockpit_light.png" alt="Amni-Drive v2.1.2 Light Cockpit with Amni-Map v3.0.1 Precision Day" />
      <br/><sub><b>Auto Day / Night Precision Cartography</b> — luminous porcelain day and carbon night palettes with sculpted 3D skyline architecture and the machined Helium Nav Puck.</sub>
    </td>
    <td width="50%">
      <img src="docs/screenshots/focus_mode.png" alt="Focus Mode with Floating SHOW DOCK Pill" />
      <br/><sub><b>Focus Mode & One-Tap Restore</b> — hides the controls dock for maximum live 3D road view with an always-on-top <code>SHOW DOCK</code> pill.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/portrait_dial_dark.png" alt="Solar Orbit Full-Circle Dial in Carbon Night" width="60%" />
      <br/><sub><b>Full-Circle Oval-Clipped Solar Orbit (Night)</b> — live edge-to-edge 3D map inside the circular bezel with zero square corners and minimal circular HUD.</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/portrait_dial_light.png" alt="Solar Orbit Full-Circle Dial in Porcelain Day" width="60%" />
      <br/><sub><b>Full-Circle Oval-Clipped Solar Orbit (Day)</b> — crisp porcelain 3D skyline filling 100% of the dial with auto-synced light status bar contrast.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/settings_theme_dropdown.png" alt="Unified Settings Studio with 39-Theme Preview Dropdown" />
      <br/><sub><b>Unified Settings Studio & 39-Theme Preview Dropdown</b> — miniature live cockpit swatches, category filters, and real-time side-by-side preview.</sub>
    </td>
    <td width="50%">
      <img src="docs/screenshots/settings_search.png" alt="Live Cross-Tab Settings Search with Helium Touch Keyboard" />
      <br/><sub><b>Instant Cross-Tab Search</b> — native Helium touch keyboard and one-tap topic chips filtering every setting across all tabs.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/screenshots/drm_web_media.png" alt="DRM-Safe In-Panel W3C EME Media Browser running Netflix" />
      <br/><sub><b>DRM-Safe W3C EME Media Browser</b> — standard hardware-accelerated browser with shared cookies, desktop toggle, and honest <code>PHONE + CAR AUDIO</code> fallback instead of black-screen capture.</sub>
    </td>
    <td width="50%">
      <img src="docs/screenshots/drm_youtube.png" alt="In-Panel Web Media Browser running YouTube" />
      <br/><sub><b>16+ One-Tap Streaming Services</b> — switch cleanly between YouTube, YT Music, Spotify Web, Netflix, Disney+, Prime Video, Max, Hulu, Twitch, Plex, Tubi, and Pluto TV.</sub>
    </td>
  </tr>
</table>

---

## What Makes Amni-Drive Different

### Pure Gold + Helium Native Core (`libamni_drive_he.so`)
Amni-Drive removes Jetpack Compose, MapLibre, and AndroidX Car App Library overhead from the launcher APK. Its renderer, 13 cockpit layouts, 39 themes, typography scaling, 3D dash roller physics, AAP/Wireless AA/Amni Link wire framing, session FSM, turn phrasing, polyline math, DRM package routing, log scrubber, and settings search all compile from **Gold** (`helium/*.gold`) to native **Helium** C-ABI libraries.

### Four Connection Modes
| Mode | Transport | Best For |
| --- | --- | --- |
| **Amni Wire (USB)** | USB AOA + TLS + AAP + hardware H.264 + optional USB PCM audio | Stock factory Android Auto head units |
| **Amni Wire (Wireless)** | BT RFCOMM Wi-Fi AP bootstrap + TCP `:5277` | Wireless OEM head units & AAWireless / MA1 dongles |
| **Amni Link** | LAN TCP `:17321` / video `:17322` (`_amni-link._tcp`) | Aftermarket Android head units & mounted tablets |
| **Native Launcher** | Fullscreen Android `HOME` launcher | Dedicated Android dashboards & phone mounts |

### Driver-First Cockpit Features
- **Auto Light / Dark Mode:** Follow your **car head unit's headlight/night signal**, your **phone's ambient light sensor** (with anti-flicker hysteresis), or pick manually from **39 live themes**.
- **Unified Settings Studio:** One integrated screen with a **39-Theme Preview Dropdown** (live miniature cockpit swatches), **live cross-tab Search**, 7 bundled fonts (Atkinson Hyperlegible, Archivo, JetBrains Mono, Source Serif, System), and 4 live text scales.
- **Customizable Controls Dock & Focus Mode:** Show or hide individual dock buttons, place **1-tap Swap Map ↔ Media** right on the dock, switch Left Rail / Bottom Dock / Right Rail, or enter **Focus Mode** to hide the dock completely.
- **USB Car Audio + Auto Phone Mute:** Stream app audio over USB without Bluetooth and automatically silence phone media volume on connect (restoring your prior volume on disconnect).
- **DRM-Safe In-Panel Media Browser:** Runs YouTube, YT Music, Spotify Web, Netflix, Disney+, Prime Video, Max, Hulu, Twitch, Plex, Tubi, and Pluto TV inside an in-panel hardware-accelerated **W3C EME** browser (`RESOURCE_PROTECTED_MEDIA_ID`) with shared `WebLoginActivity` cookies instead of black-screen VirtualDisplay capture — never bypasses DRM or strips `FLAG_SECURE`, and offers one-tap **Phone + Car Audio** fallback when an L1/HDCP-only stream blocks non-HDCP displays.
- **Live Companion Amni-Map v3.0.0:** Installs in one tap from **Settings → APPS**, rendering live inside the map pod with **Helium Precision Day & Night** styles, a **Helium metallic 3D-shaded Nav Puck**, compact frosted controls, and offline maps.

---

## Quick Setup (Zero ADB)

1. Install **Amni-Drive** (and **Amni-Map v3.0.0** via the Car Suite ZIP or **Settings → APPS**).
2. In **Settings → WIRE**, tap **Android Auto App Info** and disable or clear defaults on stock Android Auto so Amni-Drive can claim USB directly.
3. *(Optional)* In **Settings → APPS**, tap **Sign in on phone (DRM shared cookies)** once for your streaming services — cookies stay strictly on-device.
4. Plug your phone into your car's Android Auto USB port (or start Wireless AA) and tap **Always open Amni-Drive**.

---

## Build From Source

Requirements: **JDK 17+**, **Android SDK 36**, **Android NDK**, and **Gradle 8+**.

```bash
# Optional: rebuild native Gold + Helium shared libraries (arm64-v8a, x86_64, Linux host)
bash scripts/build_helium_android.sh

# Run full unit-test suite (executes native host libamni_drive_he.so) and assemble debug APK
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk
```

Signed release APK (uses `keystore.properties` or `~/.config/amni/signing/android/amni-drive.properties`):

```bash
gradle :app:testDebugUnitTest :app:assembleRelease --no-daemon
# Output: app/build/outputs/apk/release/app-release.apk
```

---

## Documentation & Open Source

- **Architecture:** [architecture_map.md](architecture_map.md)
- **Protocol Research:** [docs/research/](docs/research/)
- **Roadmap:** [ROADMAP.md](ROADMAP.md) · **Changelog:** [changelog.md](changelog.md)
- **License:** [Apache License 2.0](LICENSE) · [NOTICE](NOTICE) · [CONTRIBUTING.md](CONTRIBUTING.md) · [SECURITY.md](SECURITY.md)
- **Privacy Policy:** https://amni-scient.com/privacy-drive
