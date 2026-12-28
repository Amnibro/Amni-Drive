<div align="center">

# Amni-Drive

Connect your Android phone to a car display over USB or wirelessly. Maps and playback controls work on their own. [Full app windows](docs/usb-app-windows.md) use an optional helper started from a trusted computer.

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

<details>
<summary>Dashboard, navigation and media screenshots</summary>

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
</table>

</details>

---

## Connection options and controls

### Pure Gold + Helium Native Core (`libamni_drive_he.so`)
The renderer, 13 cockpit layouts, 39 themes, typography scaling, 3D dash roller physics, AAP & Wireless AA wire framing, session FSM, turn phrasing, polyline math, DRM package routing, log scrubber, and settings search all compile from **Gold** (`helium/*.gold`) to native **Helium** C-ABI libraries.

### Three Connection Modes
| Mode | Transport | Best For |
| --- | --- | --- |
| **USB Car Projection** | USB AOA + TLS + AAP + hardware H.264 + optional USB PCM audio | Stock factory Android Auto head units |
| **Wireless Car Projection** | BT RFCOMM Wi-Fi AP bootstrap + TCP `:5277` | Wireless OEM head units & AAWireless / MA1 dongles |
| **Native Launcher** | Fullscreen Android `HOME` launcher | Dedicated Android dashboards, tablets, & phone mounts |

### Driver-First Cockpit Features
- Streaming services in the Stream & Web catalog open in the built-in web player on the car screen. Sign in once and the player remembers you. Each service decides whether its protected video plays there.
- **Set → Apps → Hide video while moving** hides the picture above 5 mph (8 km/h) and keeps the sound. It starts off. The same page shows the video screen rules where you are and the car screen shows them the first time video opens in a new place. Laws change, so check the local rule.
- **Auto Light / Dark Mode:** Follow your **car head unit's headlight/night signal**, your **phone's ambient light sensor** (with anti-flicker hysteresis), or pick manually from **39 live themes**.
- **Unified Settings Studio:** One integrated screen with a **39-Theme Preview Dropdown** (live miniature cockpit swatches), **live cross-tab Search**, 7 bundled fonts (Atkinson Hyperlegible, Archivo, JetBrains Mono, Source Serif, System), and 4 live text scales.
- **Customizable Controls Dock & Focus Mode:** Show or hide individual dock buttons, place **1-tap Swap Map ↔ Media** right on the dock, switch Left Rail / Bottom Dock / Right Rail, or enter **Focus Mode** to hide the dock completely.
- **USB Car Audio + Auto Phone Mute:** Stream app audio over USB without Bluetooth and automatically silence phone media volume on connect (restoring your prior volume on disconnect).
- **Native music windows.** Browse Spotify or YouTube Music beside the map with the window helper running. Without it, Drive offers the playback controls, library and queue that each app shares with Android. Protected video opens on the phone or a compatible external display.
- **Live Companion Amni-Map v3.0.0:** Installs in one tap from **Settings → APPS**, rendering live inside the map pod with **Helium Precision Day & Night** styles, a **Helium metallic 3D-shaded Nav Puck**, compact frosted controls, and offline maps.

---

## Quick setup

1. Install **Amni-Drive** (and **Amni-Map** via the Car Suite ZIP or **Settings → APPS**).
2. In **Settings → CAR**, tap **Android Auto App Info** and disable or clear defaults on stock Android Auto so Amni-Drive connects over USB directly.
3. For optional notification counts, tap the dashboard bell on your phone while parked. Tap **Open phone settings**, choose **Amni-Drive** and allow notification access. You can revoke access there at any time.
4. Connect to the car’s Android Auto USB port or start Wireless AA and tap **Always open Amni-Drive**. For full music apps, [check the window helper](docs/usb-app-windows.md) after projection starts. Switching USB modes can stop it.
5. While parked, choose **Media → Spotify → Home** to put Spotify beside the map. Tap **Search** or **Your Library** inside Spotify. Hold **NAV** to type a destination.

## Dashboard status and projection

The command shortcut sits beside the clock and alerts. It opens typed commands and quick actions for playback, home and the phone. The clock follows Android's 12-hour or 24-hour setting. **Set → Car** shows the connection type, projection size and target frame rate.

The map shows speed in MPH when a GPS fix is available. The globe switches camera views, the crosshair returns to your vehicle and the palette changes the map theme. Choose a named style or vehicle under **Set → Map**.

Choose **Nearby** before navigation or **Stops** during a route. Pick gas, EV charging, food, coffee or restrooms, or type a place. Drive looks for places ahead near the route. The distances show progress along the route and the approximate distance off it. Selecting a stop recalculates the route through that stop to the original destination. **Google Maps** carries your search into the map pane when the app and live app connection are available. On the phone, the Maps link can also open externally.

### Bug reports and feature requests

While parked, open **Set → Feedback**. Choose **Report a bug** or **Request a feature**. Enter a description and optionally add steps to reproduce the bug or an example of how you would use the feature. Each field holds up to 256 characters. Tap **Done** to review your draft, then **Send**.

Drive sends your words, the feedback category and the app version to the Amni-Map feedback inbox. It leaves out location, device IDs, logs and screenshots. Leave personal details out of your message. Feedback is separate from road reports and works with Community alerts turned off.

Drive keeps each draft in memory until you send it, clear it or close the app. A receipt appears when the gateway confirms delivery. If delivery is unconfirmed, check your connection before tapping **Retry**. A second submission can create a duplicate if the first receipt was lost.

For maintainers, open the **amni-map** D1 database and filter the **feedback** table by versions beginning with `Drive `. Each message starts with `[Amni-Drive] [Bug report]` or `[Amni-Drive] [Feature request]`. The gateway records the UTC day. Run `../../amni-lang/helium/build/hcn run check_feedback.amni` in `helium/` for offline checks. With an isolated copy of the gateway and its schema running locally on port 8795, append `-- --local` to check delivery of both sample messages.

### Road reports

Tap **Report** and choose **Hazard**, **Crash**, **Roadwork** or **Closure**. With **Set → Map → Community alerts** on (the default), Drive sends the category, a random report ID and a pin rounded to a 0.0005° grid to the Amni-Map gateway. This request omits your name, device ID and route. Drive requires a recent location fix and disables reporting during a preview drive.

The active map checks for reports using the center of a 0.05° grid cell. While driving it checks about every 15 seconds. Network delays can slow delivery. The amber flag shows the nearest relevant report. With an Amni-Map route, Drive checks the road ahead along the route. Otherwise it uses heading while moving and distance while stopped. Tap the flag to vote **Still there** or **Gone**. A confirmation renews the report. When more drivers vote Gone than confirm it, the gateway clears it. Crashes expire after two hours, hazards and roadwork after four hours, and closures after twelve hours.

**Report → My reports** shows your submissions for up to two hours or until the app restarts. **Shared** means the gateway acknowledged the report. **Unconfirmed** lets you retry for five minutes. **Hide here** removes your local copy. Switch off **Community alerts** to stop checking for alerts and keep new road reports on this device. Turning it on again leaves those private reports on the device.

For permanent corrections, choose **Report → Map note**, select a missing feature or write a short description and check the pin. **Publish note** sends the coordinates and text to [OpenStreetMap Notes](https://wiki.openstreetmap.org/wiki/Notes) as a public anonymous report for mappers to review. Leave personal information out.

Choose **Set → Dash → Clock position → Side rail** to put the time above Nav. If the dock is at the bottom, this selects the left rail. Choose **Dock position → Right rail** to move it across. Portrait, bottom dock, focus mode and full-screen apps use the top bar.

Tap the time or choose **Set → Dash → Show clock now** for the full-screen clock. Tap anywhere to return to the same screen. **Clock screensaver** defaults to **Manual**. The 1, 3 and 5 minute timers start on the idle Amni-Map dashboard while stopped. Projection also requires a current GPS fix for automatic start. Motion or route guidance closes an automatic clock. Calls close either clock.

Tap the bell to see active, dismissible notifications grouped into messages, calls, reminders and other alerts. Drive skips group summaries, ongoing services and playback controls. It uses categories and counts without displaying sender names or reading message bodies. Do Not Disturb suppresses new alert banners. **Done** returns to the previous view without clearing any phone notifications.

Amni-Drive projects its own dashboard directly to a compatible Android Auto receiver and accepts input from the car. The stock Android Auto launcher uses a [separate app integration](https://developer.android.com/training/cars/apps/auto). This build does not add a launcher icon there.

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
