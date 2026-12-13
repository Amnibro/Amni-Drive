package com.amni.drive.wire;
import android.content.Context;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.launcher.CarMirror;
import com.amni.drive.launcher.MirrorTouch;
import com.amni.drive.shell.ShellAngel;
import com.amni.drive.voice.VoiceSearch;
import java.util.Arrays;
import java.util.List;
public final class CarSession {
    private static final String TAG = "Amni.CarCheck";
    public static final StateBox<Boolean> live = new StateBox<>(false);
    public static volatile boolean speakers = false;
    public static volatile Context app;
    public static final class Path {
        public final String name, detail;
        public final boolean ok;
        public Path(String name, boolean ok, String detail) { this.name = name; this.ok = ok; this.detail = detail; }
    }
    public static List<Path> paths(boolean projection, boolean speakerSink, boolean mic, int angel, int angelWant, boolean keyboardSvc, boolean micPerm) {
        return paths(projection, speakerSink, mic, angel, angelWant, keyboardSvc, micPerm, false);
    }
    public static List<Path> paths(boolean projection, boolean speakerSink, boolean mic, int angel, int angelWant, boolean keyboardSvc, boolean micPerm, boolean btAudio) {
        return Arrays.asList(
            new Path("display", projection, projection ? "car screen projecting" : "no projection"),
            new Path("apps-in-windows", angel >= angelWant, angel >= angelWant ? "helper v" + angel + " up" : angel < 0 ? "helper not running" : "helper v" + angel + " is old"),
            new Path("audio", speakerSink || btAudio, btAudio ? "car Bluetooth audio connected" : speakerSink ? "USB audio bridge armed" : "connect car Bluetooth for native audio"),
            new Path("mic", micPerm || mic, micPerm ? "phone & Bluetooth microphone ready" : mic ? "car mic channel open" : "microphone permission missing"),
            new Path("keyboard", keyboardSvc, keyboardSvc ? "car keyboard watcher on" : "keyboard watcher (accessibility) off")
        );
    }
    public static void selfCheck() {
        Context c = app;
        if (c == null) return;
        Bg.io(() -> {
            Bg.sleepQuiet(4000L);
            CarApps.probe();
            boolean btAud = CarBluetooth.isAudioConnected(c);
            if (!btAud && !AaAudioStreamer.armed.get()) CarBluetooth.ensureCarAudioConnected(c);
            List<Path> ps = paths(live.get(), speakers, CarMic.available.get(), CarApps.angelVersion(), ShellAngel.VERSION, MirrorTouch.me != null, VoiceSearch.hasMicPermission(c), btAud);
            boolean needEngine = false, needKb = false;
            for (Path it : ps) {
                Log.i(TAG, (it.ok ? "PASS " : "FAIL ") + it.name + ": " + it.detail);
                if (!it.ok && "apps-in-windows".equals(it.name)) needEngine = true;
                if (!it.ok && "keyboard".equals(it.name)) needKb = true;
            }
            Log.i(TAG, "audio-bridge: armed=" + AaAudioStreamer.armed.get() + " btAudio=" + btAud);
            if (needEngine) CarEngine.ensure(c);
            if (needKb) CarMirror.setup(c);
        });
    }
    public static void relinkAfterUpdate(Context ctx) {
        Context c = ctx.getApplicationContext();
        Bg.io(() -> {
            Bg.sleepQuiet(15_000L);
            if (live.get()) return;
            UsbManager um = (UsbManager) c.getSystemService(Context.USB_SERVICE);
            UsbAccessory[] accs = um != null ? um.getAccessoryList() : null;
            if (accs == null || accs.length == 0) { Log.i(TAG, "relink: no car accessory, nothing to do"); return; }
            for (int i = 0; i < 10; i++) if (CarApps.angelVersion() < 0) Bg.sleepQuiet(1500L);
            Log.i(TAG, "relink after update: usb reset sent=" + CarApps.relinkUsb());
        });
    }
}
