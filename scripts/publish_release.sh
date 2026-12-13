#!/usr/bin/env bash
set -euo pipefail
DRIVE_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SITE_DIR="${AMNI_SITE_DIR:-$HOME/ai/amni-scient-site}"
MAP_DIR="${AMNI_MAP_DIR:-$HOME/ai/amni-map}"
GRADLE="${GRADLE_BIN:-$(command -v gradle || ls "$HOME"/.gradle/wrapper/dists/gradle-*/**/gradle-*/bin/gradle 2>/dev/null | tail -n 1)}"
GH="${GH_BIN:-$(command -v gh || echo "$HOME/.local/bin/gh")}"
APKSIGNER="$(ls "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/apksigner 2>/dev/null | tail -n 1)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
VER_NAME="$(grep -oP 'versionName\s*=\s*"\K[^"]+' "$DRIVE_DIR/app/build.gradle.kts")"
VER_CODE="$(grep -oP 'versionCode\s*=\s*\K\d+' "$DRIVE_DIR/app/build.gradle.kts")"
echo "=== Building signed Amni-Drive Standard + DRM v${VER_NAME} (${VER_CODE}) ==="
(cd "$DRIVE_DIR" && "$GRADLE" -Dorg.gradle.java.home=/usr/lib/jvm/default :app:testStandardDebugUnitTest :app:testDrmDebugUnitTest :app:assembleStandardRelease :app:assembleDrmRelease --no-daemon)
DRIVE_APK="$DRIVE_DIR/app/build/outputs/apk/standard/release/app-standard-release.apk"
DRM_APK="$DRIVE_DIR/app/build/outputs/apk/drm/release/app-drm-release.apk"
[ -n "$APKSIGNER" ] && "$APKSIGNER" verify --print-certs "$DRIVE_APK" | head -n 7
[ -n "$APKSIGNER" ] && "$APKSIGNER" verify --print-certs "$DRM_APK" | head -n 7
MAP_APK="$MAP_DIR/joyride/build/outputs/apk/release/joyride-release.apk"
MAP_VER_NAME="$(grep -oP 'versionName\s*=\s*"\K[^"]+' "$MAP_DIR/joyride/build.gradle.kts")"
MAP_VER_CODE="$(grep -oP 'versionCode\s*=\s*\K\d+' "$MAP_DIR/joyride/build.gradle.kts")"
BROWSE_APK="$SITE_DIR/downloads/amni-browse.apk"
STAGE="$(mktemp -d /tmp/amni-drive-release.XXXXXX)"
trap 'rm -rf "$STAGE"' EXIT
DRIVE_ASSET="Amni-Drive-v${VER_NAME}-${VER_CODE}.apk"
DRM_ASSET="Amni-Drive-DRM-v${VER_NAME}-${VER_CODE}.apk"
MAP_ASSET="Amni-Map-v${MAP_VER_NAME}-${MAP_VER_CODE}.apk"
SUITE_ASSET="Amni-Drive-Suite-v${VER_NAME}.zip"
cp "$DRIVE_APK" "$STAGE/$DRIVE_ASSET"
cp "$DRM_APK" "$STAGE/$DRM_ASSET"
cp "$MAP_APK" "$STAGE/$MAP_ASSET"
mkdir -p "$STAGE/suite"
cp "$DRIVE_APK" "$STAGE/suite/01-${DRIVE_ASSET}"
cp "$DRM_APK" "$STAGE/suite/02-${DRM_ASSET}"
cp "$MAP_APK" "$STAGE/suite/03-${MAP_ASSET}"
[ -f "$BROWSE_APK" ] && cp "$BROWSE_APK" "$STAGE/suite/04-Amni-Browse.apk"
cat > "$STAGE/suite/README-INSTALL.txt" <<EOF
Amni-Drive Car Suite v${VER_NAME}
https://amni-scient.com/amni-drive
Included signed Android APKs (Android 8.0+, no Google Play or ADB required):
  1. 01-${DRIVE_ASSET} — Universal USB & Wireless Android Auto replacement (pure Gold+Helium)
  2. 02-${DRM_ASSET}   — Non-Screenshare DRM Edition (com.amni.drive.drm, zero MediaProjection, Widevine L1 HDMI/USB-C + W3C EME Web Theater)
  3. 03-${MAP_ASSET}   — Amni-Map with native car-tile live embed (DashInput) & offline maps
  4. 04-Amni-Browse.apk — 1 MB privacy-first browser
Install Steps:
  1. Install 01-${DRIVE_ASSET} (or 02-${DRM_ASSET} for zero-screenshare DRM) and 03-${MAP_ASSET} on your Android phone.
  2. Open Amni-Drive -> Settings -> APPS to install/update companion Amni apps anytime OTA.
  3. Open Amni-Drive -> Settings -> WIRE -> tap Android Auto App Info and Disable/Clear defaults so Amni-Drive claims your car USB port directly.
  4. Plug into your car's Android Auto USB port (or USB-C DP-Alt/HDMI for native Widevine L1) and tap "Always open Amni-Drive".
OTA Feeds:
  Amni-Drive: https://amni-scient.com/drive/android-latest.json
  Amni-Map:   https://amni-scient.com/map/android-latest.json
  Amni Suite: https://amni-scient.com/drive/apps-catalog.json
EOF
(cd "$STAGE/suite" && zip -q -r "$STAGE/$SUITE_ASSET" .)
DRIVE_SHA="$(sha256sum "$STAGE/$DRIVE_ASSET" | awk '{print $1}')"
DRIVE_SIZE="$(stat -c%s "$STAGE/$DRIVE_ASSET")"
DRM_SHA="$(sha256sum "$STAGE/$DRM_ASSET" | awk '{print $1}')"
DRM_SIZE="$(stat -c%s "$STAGE/$DRM_ASSET")"
MAP_SHA="$(sha256sum "$STAGE/$MAP_ASSET" | awk '{print $1}')"
MAP_SIZE="$(stat -c%s "$STAGE/$MAP_ASSET")"
SUITE_SHA="$(sha256sum "$STAGE/$SUITE_ASSET" | awk '{print $1}')"
SUITE_SIZE="$(stat -c%s "$STAGE/$SUITE_ASSET")"
echo "DRIVE: $DRIVE_ASSET size=$DRIVE_SIZE sha256=$DRIVE_SHA"
echo "DRM:   $DRM_ASSET size=$DRM_SIZE sha256=$DRM_SHA"
echo "MAP:   $MAP_ASSET size=$MAP_SIZE sha256=$MAP_SHA"
echo "SUITE: $SUITE_ASSET size=$SUITE_SIZE sha256=$SUITE_SHA"
if [ "${UPLOAD:-0}" = "1" ]; then
  echo "=== Uploading to Amnibro/Amni-Scient site-downloads ==="
  "$GH" release upload site-downloads "$STAGE/$DRIVE_ASSET" "$STAGE/$DRM_ASSET" "$STAGE/$MAP_ASSET" "$STAGE/$SUITE_ASSET" --repo Amnibro/Amni-Scient --clobber
  echo "=== Publishing GitHub Release v${VER_NAME} on Amnibro/Amni-Drive ==="
  NOTES="Amni-Drive v${VER_NAME} (build ${VER_CODE}) + Amni-Drive DRM Edition (com.amni.drive.drm) + Amni-Map v${MAP_VER_NAME} (build ${MAP_VER_CODE}). Pure Gold + Helium (libamni_drive_he.so, 2.06 MB signed APK, zero Kotlin, zero AndroidX). Fixes full embedded live apps (Spotify and third-party apps on phone and car via ShellAngel v11 with Android 17 VirtualDisplay flags and uppercase/symbol KEY_META+TEXT injection), adds 1-tap Quick Theme drawer across all 39 themes with live swatches and DAY/NIGHT flip, introduces the native Gold+Helium automotive keyboard (drive_kbd: Shift/Caps Lock, 123/#+= symbols, NUM dialpad, password mask, mode chips, hold-to-repeat backspace), delivers end-to-end Voice Assistant (CarMic-first + on-device recognizer, chime, listening overlay, steering-wheel VOICE_ASSIST/CALL/ENDCALL keys, 19 intents + TTS) and native Car Phone (Recents, searchable Contacts, DTMF Keypad, live Call Banner), and ships a dedicated Non-Screenshare DRM Edition (com.amni.drive.drm) stripping all MediaProjection permissions/services with Widevine/HDCP hardware probing, physical USB-C/HDMI Presentation hosting for native L1, and 17-service W3C EME Web Theater."
  if "$GH" release view "v${VER_NAME}" --repo Amnibro/Amni-Drive >/dev/null 2>&1; then
    "$GH" release upload "v${VER_NAME}" "$STAGE/$DRIVE_ASSET" "$STAGE/$DRM_ASSET" "$STAGE/$MAP_ASSET" "$STAGE/$SUITE_ASSET" --repo Amnibro/Amni-Drive --clobber
  else
    "$GH" release create "v${VER_NAME}" "$STAGE/$DRIVE_ASSET" "$STAGE/$DRM_ASSET" "$STAGE/$MAP_ASSET" "$STAGE/$SUITE_ASSET" --repo Amnibro/Amni-Drive --title "Amni-Drive v${VER_NAME} (build ${VER_CODE})" --latest --notes "$NOTES"
  fi
fi
if [ -n "${OUT_STAGE_DIR:-}" ]; then
  mkdir -p "$OUT_STAGE_DIR"
  cp "$STAGE/$DRIVE_ASSET" "$STAGE/$DRM_ASSET" "$STAGE/$SUITE_ASSET" "$OUT_STAGE_DIR/"
fi
