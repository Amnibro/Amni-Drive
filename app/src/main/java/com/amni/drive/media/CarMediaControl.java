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
public final class CarMediaControl {
    private static final String TAG = "Amni.CarMedia";
    private static final int PLAY = 2, PAUSE = 3, NEXT = 4, PREVIOUS = 5, STOP = 7, FAST_FORWARD = 8, REWIND = 9;
    public static boolean isPlaying(MediaController c) {
        PlaybackState ps = c != null ? c.getPlaybackState() : null;
        int s = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING || s == PlaybackState.STATE_CONNECTING;
    }
    private static List<MediaController> usable(Context app) {
        List<MediaController> out = new ArrayList<>();
        for (MediaController c : MediaSessionBridge.controllers()) {
            PlaybackState ps = c.getPlaybackState();
            if (!app.getPackageName().equals(c.getPackageName()) && (ps == null || ps.getState() != PlaybackState.STATE_ERROR)) out.add(c);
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
        if (p != null) for (int i = 0; i < list.size(); i++) if (p.equals(list.get(i).getPackageName())) { chosen = i; break; }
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
        MediaController.TransportControls t = c.getTransportControls();
        int act = HeliumCore.mediaResolve(action, isPlaying(c));
        Log.i(TAG, "key " + keyCode + " action " + act + " -> " + c.getPackageName());
        if (act == PLAY) t.play();
        else if (act == PAUSE) t.pause();
        else if (act == NEXT) t.skipToNext();
        else if (act == PREVIOUS) t.skipToPrevious();
        else if (act == STOP) t.stop();
        else if (act == FAST_FORWARD) t.fastForward();
        else if (act == REWIND) t.rewind();
        else if (isPlaying(c)) t.pause();
        else t.play();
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
        for (MediaController c : usable(app)) { if (isPlaying(c)) { c.getTransportControls().pause(); count++; } }
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (count == 0 && am != null && am.isMusicActive()) systemKey(app, KeyEvent.KEYCODE_MEDIA_PAUSE);
        return count;
    }
}
