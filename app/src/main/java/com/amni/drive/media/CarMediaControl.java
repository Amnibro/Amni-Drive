package com.amni.drive.media;
import android.content.Context;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.ui.DashChoices;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
public final class CarMediaControl {
    private static final String TAG = "Amni.CarMedia";
    private static final int PLAY = 2, PAUSE = 3, NEXT = 4, PREVIOUS = 5, STOP = 7, FAST_FORWARD = 8, REWIND = 9;
    /** One read of a controller's playback state. A null or thrown read is unknown. */
    static final class PlaybackProbe {
        private final Supplier<PlaybackState> src;
        PlaybackProbe(Supplier<PlaybackState> src) { this.src = src; }
        PlaybackState read() {
            if (src == null) return null;
            try { return src.get(); } catch (Throwable ignored) { return null; }
        }
    }
    /** Null, or a state that disappears while it is read, is STATE_NONE (unknown, not playing). */
    static int stateOf(PlaybackState ps) {
        if (ps == null) return PlaybackState.STATE_NONE;
        try { return ps.getState(); } catch (Throwable ignored) { return PlaybackState.STATE_NONE; }
    }
    static boolean isActiveState(int state) {
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING;
    }
    static boolean isPlayingState(PlaybackState ps) { return isActiveState(stateOf(ps)); }
    static boolean isPlaying(PlaybackProbe probe) { return isPlayingState(probe != null ? probe.read() : null); }
    static PlaybackState playbackState(MediaController c) {
        if (c == null) return null;
        return new PlaybackProbe(c::getPlaybackState).read();
    }
    public static boolean isPlaying(MediaController c) { return isPlayingState(playbackState(c)); }
    static String pkgOf(MediaController c) {
        if (c == null) return "";
        try { String p = c.getPackageName(); return p != null ? p : ""; } catch (Throwable ignored) { return ""; }
    }
    private static MediaController.TransportControls controls(MediaController c) {
        if (c == null) return null;
        try { return c.getTransportControls(); } catch (Throwable ignored) { return null; }
    }
    private static List<MediaController> usable(Context app) {
        List<MediaController> out = new ArrayList<>();
        List<MediaController> all = MediaSessionBridge.controllers();
        if (all == null || app == null) return out;
        String self = app.getPackageName();
        for (MediaController c : all) {
            if (c == null) continue;
            String pkg = pkgOf(c);
            if (pkg.isEmpty() || self.equals(pkg)) continue;
            PlaybackState ps = playbackState(c);
            if (ps == null || stateOf(ps) != PlaybackState.STATE_ERROR) out.add(c);
        }
        return out;
    }
    private static int playingMask(List<MediaController> list) {
        int m = 0;
        for (int i = 0; i < list.size() && i < 31; i++) if (isPlaying(list.get(i))) m |= (1 << i);
        return m;
    }
    public static MediaController target(Context app) {
        List<MediaController> list = usable(app);
        String p = DashChoices.mediaPkg(app);
        int chosen = -1;
        if (p != null) for (int i = 0; i < list.size(); i++) if (p.equals(pkgOf(list.get(i)))) { chosen = i; break; }
        int idx = HeliumCore.mediaPick(chosen, Math.min(list.size(), 31), playingMask(list));
        return idx >= 0 && idx < list.size() ? list.get(idx) : null;
    }
    public static boolean onKey(Context ctx, int keyCode, boolean down) {
        int action = HeliumCore.mediaKeyAction(keyCode);
        if (action == 0) return false;
        if (down) send(ctx.getApplicationContext(), action, keyCode);
        return true;
    }
    private static void send(Context app, int action, int keyCode) {
        MediaSessionBridge.ensureStarted(app);
        MediaController c = target(app);
        if (c == null) { Log.i(TAG, "no session, key " + keyCode + " to system"); systemKey(app, keyCode); return; }
        MediaController.TransportControls t = controls(c);
        if (t == null) { Log.i(TAG, "no transport, key " + keyCode + " to system"); systemKey(app, keyCode); return; }
        int act = HeliumCore.mediaResolve(action, isPlaying(c));
        Log.i(TAG, "key " + keyCode + " action " + act + " -> " + pkgOf(c));
        try {
            if (act == PLAY) t.play();
            else if (act == PAUSE) t.pause();
            else if (act == NEXT) t.skipToNext();
            else if (act == PREVIOUS) t.skipToPrevious();
            else if (act == STOP) t.stop();
            else if (act == FAST_FORWARD) t.fastForward();
            else if (act == REWIND) t.rewind();
            else if (isPlaying(c)) t.pause();
            else t.play();
        } catch (Throwable ignored) {}
    }
    private static void systemKey(Context app, int keyCode) {
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        long t = SystemClock.uptimeMillis();
        try {
            am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Throwable ignored) {}
    }
    public static int pauseActive(Context ctx) {
        Context app = ctx.getApplicationContext();
        MediaSessionBridge.ensureStarted(app);
        int count = 0;
        for (MediaController c : usable(app)) {
            if (!isPlaying(c)) continue;
            MediaController.TransportControls t = controls(c);
            if (t == null) continue;
            try { t.pause(); count++; } catch (Throwable ignored) {}
        }
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (count == 0 && am != null && am.isMusicActive()) systemKey(app, KeyEvent.KEYCODE_MEDIA_PAUSE);
        return count;
    }
}
