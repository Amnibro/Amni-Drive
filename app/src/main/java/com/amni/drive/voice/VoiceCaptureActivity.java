package com.amni.drive.voice;
import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.Display;
import android.view.WindowManager;
import com.amni.drive.MainActivity;
import com.amni.drive.launcher.CarApps;
import java.util.ArrayList;
import java.util.Locale;
public final class VoiceCaptureActivity extends Activity {
    public static final String EXTRA_MODE = "voice_mode";
    public static final int MODE_PERM = 1, MODE_LISTEN = 2, MODE_PROMPT = 3;
    private static final int REQ_PROMPT = 4111;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable autoClose = () -> { if (!isFinishing()) closeQuietly(); };
    public static boolean launch(Context ctx, int mode) {
        Context appCtx = ctx.getApplicationContext();
        Intent i = new Intent(appCtx, VoiceCaptureActivity.class).putExtra(EXTRA_MODE, mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        boolean ok = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            else appCtx.startActivity(i);
            ok = true;
        } catch (Throwable ignored) {}
        if (ok && Settings.canDrawOverlays(appCtx)) return true;
        if (Boolean.TRUE.equals(CarApps.ready.get())) return CarApps.openComponentOnDisplay(Display.DEFAULT_DISPLAY, appCtx.getPackageName() + "/" + VoiceCaptureActivity.class.getName());
        return ok;
    }
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else if (getWindow() != null) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (getWindow() != null) getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        VoiceSearch.attachTrampoline(this);
        ui.postDelayed(autoClose, 17_000L);
        dispatchMode(getIntent());
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        VoiceSearch.attachTrampoline(this);
        ui.removeCallbacks(autoClose);
        ui.postDelayed(autoClose, 17_000L);
        dispatchMode(intent);
    }
    private void dispatchMode(Intent i) {
        int mode = i != null ? i.getIntExtra(EXTRA_MODE, MODE_LISTEN) : MODE_LISTEN;
        if (mode == MODE_PERM) {
            if (!VoiceSearch.hasMicPermission(this)) requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, VoiceSearch.REQ_VOICE_MIC);
            else VoiceSearch.onMicPermissionResult(this, true);
        } else if (mode == MODE_PROMPT) {
            if (!launchSystemSpeechPrompt()) VoiceSearch.onTrampolineReady(this);
        } else VoiceSearch.onTrampolineReady(this);
    }
    @SuppressWarnings("deprecation")
    public boolean launchSystemSpeechPrompt() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag()).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a place or 'play song'...");
            startActivityForResult(i, REQ_PROMPT);
            return true;
        } catch (Throwable ignored) { return false; }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == VoiceSearch.REQ_VOICE_MIC) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            VoiceSearch.onMicPermissionResult(this, ok);
            if (!ok) closeQuietly();
        }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PROMPT) {
            ArrayList<String> res = resultCode == RESULT_OK && data != null ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            VoiceSearch.onSystemDialogResult(res != null && !res.isEmpty() ? res.get(0) : null);
            closeQuietly();
        }
    }
    @SuppressWarnings("deprecation")
    public void closeQuietly() {
        ui.removeCallbacks(autoClose);
        if (!isFinishing()) { finish(); overridePendingTransition(0, 0); }
    }
    @Override protected void onDestroy() {
        ui.removeCallbacks(autoClose);
        VoiceSearch.detachTrampoline(this);
        super.onDestroy();
    }
}
