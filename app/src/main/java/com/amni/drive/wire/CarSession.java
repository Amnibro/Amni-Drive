package com.amni.drive.wire;
import android.content.Context;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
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
    public static List<Path> paths(boolean projection, boolean speakerSink, boolean mic, boolean micPerm, boolean btAudio) {
        return Arrays.asList(
            new Path("display", projection, projection ? "car screen projecting" : "no projection"),
            new Path("audio", speakerSink || btAudio, btAudio ? "car Bluetooth audio connected" : speakerSink ? "USB car audio active" : "connect car Bluetooth for audio"),
            new Path("mic", micPerm || mic, micPerm ? "phone & Bluetooth microphone ready" : mic ? "car mic channel open" : "microphone permission missing")
        );
    }
    public static void selfCheck() {
        Context c = app;
        if (c == null) return;
        Bg.io(() -> {
            Bg.sleepQuiet(4000L);
            boolean btAud = CarBluetooth.isAudioConnected(c);
            if (!btAud && !AaAudioStreamer.armed.get()) CarBluetooth.ensureCarAudioConnected(c);
            for (Path it : paths(live.get(), speakers, CarMic.available.get(), VoiceSearch.hasMicPermission(c), btAud)) {
                Log.i(TAG, (it.ok ? "PASS " : "FAIL ") + it.name + ": " + it.detail);
            }
            Log.i(TAG, "audio: usbArmed=" + AaAudioStreamer.armed.get() + " btAudio=" + btAud);
        });
    }
}