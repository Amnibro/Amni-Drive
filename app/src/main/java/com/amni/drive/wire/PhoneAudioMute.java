package com.amni.drive.wire;
import android.content.Context;
import android.media.AudioManager;
import android.util.Log;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.helium.HeliumCore;
public final class PhoneAudioMute {
    private static final String TAG = "Amni.AudioMute";
    private static final String PREF = "amni_audio_mute";
    private static volatile int savedVol = -1;
    private static volatile Context appCtx;
    public static void init(Context ctx) {
        Context c = ctx.getApplicationContext();
        appCtx = c;
        savedVol = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("saved_vol", -1);
        if (savedVol >= 0) sync(c);
    }
    public static int decide(boolean connected, boolean speakers, boolean btA2dp, boolean enabled, int curVol, int saved) {
        Integer h = HeliumCore.autoMuteAction(connected, speakers, btA2dp, enabled, curVol, saved);
        if (h != null) return h;
        return connected && speakers && !btA2dp && enabled && saved < 0 && curVol > 0 ? 1 : (saved >= 0 && (!connected || !speakers || btA2dp || !enabled)) ? 2 : 0;
    }
    public static void sync() { sync(appCtx); }
    public static void sync(Context ctx) {
        Context c = ctx != null ? ctx.getApplicationContext() : appCtx;
        if (c == null) return;
        appCtx = c;
        if (!(c instanceof AmniDriveApp)) return;
        AmniDriveApp app = (AmniDriveApp) c;
        Bg.ui(() -> {
            boolean enabled = true;
            try { enabled = app.configStore.current().autoMutePhoneOnCarAudio; } catch (Throwable ignored) {}
            applyState(c, CarSession.live.get(), AaAudioStreamer.streaming.get(), enabled);
        });
    }
    public static synchronized void applyState(Context ctx, boolean connected, boolean speakers, boolean enabled) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        boolean bt = CarBluetooth.isA2dpActive(am, ctx);
        int cur = 0;
        try { cur = am.getStreamVolume(AudioManager.STREAM_MUSIC); } catch (Throwable ignored) {}
        int act = decide(connected, speakers, bt, enabled, cur, savedVol);
        if (act == 1) {
            savedVol = cur;
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("saved_vol", savedVol).apply();
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0); } catch (Throwable ignored) {}
            Log.i(TAG, "auto-muted phone STREAM_MUSIC (saved=" + savedVol + ")");
        } else if (act == 2) {
            int restore = savedVol;
            savedVol = -1;
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("saved_vol", -1).apply();
            if (cur == 0 && restore > 0) {
                try { am.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0); } catch (Throwable ignored) {}
                Log.i(TAG, "restored phone STREAM_MUSIC=" + restore);
            }
        }
    }
}
