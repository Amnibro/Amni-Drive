# Spotify beside the map
With the window helper running, open Amni-Drive and tap **Media → Spotify → Home** while parked. Look for Spotify’s own **Search** and **Your Library** tabs inside the music pane. The phone runs Spotify and sends the dashboard to the car. If the car has the active window, use its display to check the result.
## Check the connection first
The car’s USB port carries the projection. A change in USB mode can restart Android’s debugging service and stop the window helper. On a Galaxy Z Fold, the map and music controls returned after a USB disconnect while the Spotify window stayed closed. Starting the helper before switching cables does not guarantee that it will still be running in the car.
## Start the helper from a trusted computer
1. Keep the installed edition of Amni-Drive. If you are updating it, finish installing the signed update before starting the helper. Check that Spotify is installed and signed in.
2. While parked, check `adb devices -l` in Android Platform Tools. If the car is already projecting, leave its cable connected. The trusted computer needs an existing authorized connection to the phone for this step. With no connection, the car alone cannot restart the helper. For phone use, connect the phone directly to the computer with a USB data cable and approve [USB debugging](https://developer.android.com/tools/adb#Enabling).
3. Choose the phone listed as `device` and replace `SERIAL` below with its identifier. Run the command in a Linux or macOS terminal. If both editions are present, it uses Standard first.
```text
adb -s SERIAL shell '(P=$(pm path com.amni.drive 2>/dev/null|head -1|cut -d: -f2);[ -n "$P" ]||P=$(pm path com.amni.drive.drm 2>/dev/null|head -1|cut -d: -f2);CLASSPATH="$P" nohup setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/data/local/tmp/amni_angel.log 2>&1 &); sleep 1'
```
4. Leave the dashboard open. Check for Spotify’s own tabs on the active display. The playback card can show music details even when the helper is offline.
## Access and lifetime
The helper runs with Android shell privileges. It creates app displays and forwards input to them. Use only a trusted build and computer. Repeat startup after rebooting the phone, replacing the APK or losing the helper.
Protected video still needs a supported secure display. Hold **NAV** while parked to type in map search.
