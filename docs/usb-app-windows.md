# Full music apps beside the map without Wi-Fi

**Already in the car?** While parked, try **Recheck** in the music panel. In older versions, go to the Android home screen and reopen Drive. If the helper is running, use **Media → Spotify → Home**. The car USB port carries the dashboard. It cannot start the helper or issue a pairing code.

## Before starting the helper

Use a trusted computer and official Amni-Drive builds. Check both editions if both are installed. The existing ShellAngel v18 helper runs with Android shell privileges. At startup it attempts to grant both editions access to contacts, phone state, calls, call history, microphone, Bluetooth, notifications, overlays and secure settings. Standard also requests screen capture access. These permissions can persist after the helper stops. Proceed only if you want those permissions. Basic playback controls work without this setup.

## Start over USB

1. Park, unplug the phone from the car and connect it by data cable to your computer. Open the music app on the phone and sign in. Install [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) on the computer if needed.
2. Enable [USB debugging](https://developer.android.com/tools/adb#Enabling) in Developer options. Run `adb -d get-state` in a terminal. Unlock the phone and approve this computer if prompted. Continue when the output is `device`. Disconnect any other Android phones. No wireless pairing code is involved.
3. In a Linux or macOS terminal, run the existing Drive startup command below. The `-d` option selects a USB device. This is the command from [ShellAngel.launchSh](../app/src/main/java/com/amni/drive/shell/ShellAngel.java) with the standard edition first and DRM as the fallback.

```text
adb -d shell '(P=$(pm path com.amni.drive 2>/dev/null|head -1|cut -d: -f2);[ -n "$P" ]||P=$(pm path com.amni.drive.drm 2>/dev/null|head -1|cut -d: -f2);CLASSPATH="$P" nohup setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/data/local/tmp/amni_angel.log 2>&1 &); sleep 1'
```

4. Open Drive. Tap **Recheck** if needed. Choose **Media → Spotify → Home** and confirm the library opens beside the map. Move the cable to the car and check again while parked. Once the helper is running, Drive connects locally. Wi-Fi can stay off.

## If the controls return

Recheck can reconnect to a running helper. After a reboot or if Android stops the helper, repeat the USB start. If it works before moving the cable and fails afterward, record which step failed. Switching USB modes can interrupt the helper on some phones. Reinstalling Drive or rolling back the app does not restore a stopped process.

Hold **NAV** while parked to type in map search. Protected video requires a supported display. Opening a native window does not enable protected video over USB projection.
