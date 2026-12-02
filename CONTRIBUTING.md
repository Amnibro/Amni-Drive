# Contributing to Amni-Drive

Thank you for helping build an open, fast, Gold + Helium Android Auto replacement.

## How to Contribute

1. Fork the repository and branch from `master`.
2. Write native logic and UI in Gold (`.gold` under `helium/`), which compiles to Helium (`.amni` + `.gold.lock`) and links into `libamni_drive_he.so`. Keep Kotlin thin (Android OS services, USB/TLS/MediaCodec/SurfaceView bridges).
3. Add or update unit tests under `app/src/test/`. Host unit tests run directly against the compiled native Linux `libamni_drive_he.so`.
4. Update `changelog.md` and `architecture_map.md` for user-visible or architectural changes.
5. Open a pull request describing what changed, how it was tested, and vehicle/phone models when applicable.

## Building From Source

Requirements: **JDK 17+**, **Android SDK 36**, **Android NDK**, and **Gradle 8+**.

```bash
# 1. (Optional) Rebuild native Gold + Helium shared libraries (arm64-v8a, x86_64, Linux host)
bash scripts/build_helium_android.sh

# 2. Run unit tests (executes native host libamni_drive_he.so) and assemble debug APK
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk
```

For a signed release build (requires `keystore.properties` or `~/.config/amni/signing/android/amni-drive.properties`):

```bash
gradle :app:testDebugUnitTest :app:assembleRelease --no-daemon
# Output: app/build/outputs/apk/release/app-release.apk
```

## Live Car Debugging

When testing USB AOA or Wireless AA on a phone connected to a vehicle head unit:

```bash
adb devices
adb shell dumpsys usb | grep -i ACCESSORY
adb logcat -s Amni.Aoa:* Amni.PostTls:* Amni.WirelessAa:* Amni.Proj:*
```

See [docs/research/05_live_aa_session_capture.md](docs/research/05_live_aa_session_capture.md) for protocol capture notes.

## Scope & Safety Rules

- Prefer public open-source protocol documentation (`aasdk` / `openauto` lineage) over proprietary binary dumps.
- Never bypass DRM (`FLAG_SECURE` / Widevine) or strip content protection.
- Never commit keystores, credentials, private IPs, or personal logs.
- Keep distraction-gate safety defaults enabled for driver-facing full apps.
- Follow the [Apache 2.0 License](LICENSE) and [Security Policy](SECURITY.md).
