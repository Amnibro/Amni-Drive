# Spotify beside the map
With the window helper running, open Amni-Drive and tap **Media → Spotify → Home** while parked. Look for Spotify’s own **Search** and **Your Library** tabs inside the music pane. The phone runs Spotify and sends the dashboard to the car. If the car has the active window, use its display to check the result.
## Start the helper after a reboot
1. Install the signed Amni-Drive 3.3.1 update or later. Keep your existing edition. Check that Spotify is installed and signed in.
2. While parked, connect the phone to a trusted computer with a USB data cable. Enable [USB debugging](https://developer.android.com/tools/adb#Enabling) and approve that computer. Use Android Platform Tools on the computer. No Wi-Fi code is needed.
3. Run `adb -d get-state` and check that it prints `device`. With only your phone attached, run the following in a Linux or macOS terminal. It starts the window component from the installed APK. If both editions are present, it uses Standard first.
```text
adb -d shell '(P=$(pm path com.amni.drive 2>/dev/null|head -1|cut -d: -f2);[ -n "$P" ]||P=$(pm path com.amni.drive.drm 2>/dev/null|head -1|cut -d: -f2);CLASSPATH="$P" nohup setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/data/local/tmp/amni_angel.log 2>&1 &); sleep 1'
```
4. Open Drive. Confirm Spotify’s tabs appear, then switch the cable to the car. If needed, reopen Drive to reconnect. The car’s USB port carries the projection and cannot start the helper itself.
## Access and lifetime
The helper runs with Android shell privileges. It creates app displays and forwards input to them. Use only a trusted build and computer. Drive 3.3.1 does not automatically grant permissions, pair a computer or restart the helper after an update. A reboot, APK replacement or stopped helper can require repeating the start. If the card shows only playback controls, verify the helper is running before changing any settings.
Protected video still needs a supported secure display. Hold **NAV** while parked to type in map search.
