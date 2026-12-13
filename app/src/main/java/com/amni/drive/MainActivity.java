package com.amni.drive;
import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import com.amni.drive.diag.CrashReporter;
import com.amni.drive.display.PhysicalDisplayHost;
import com.amni.drive.helium.HeliumDashFrame;
import com.amni.drive.helium.HeliumSettings;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.phone.CarPhoneBridge;
import com.amni.drive.ui.CrashReportActivity;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.voice.VoiceSearch;
import com.amni.drive.wire.AoaProbeService;
import com.amni.drive.wire.ProjectionHostService;
import java.io.File;
import java.util.ArrayList;
public final class MainActivity extends Activity {
    private static final int REQ_SPEECH_PROMPT = 4109;
    public static final String ACTION_OPEN_NAV = "com.amni.drive.action.OPEN_NAV";
    public static final String ACTION_OWN_STACK = "com.amni.drive.action.OWN_STACK";
    public static final String EXTRA_TUTORIAL = "open_tutorial";
    public static final String EXTRA_OPEN_SETTINGS = "open_settings";
    public static final String EXTRA_OPEN_OTA = "open_ota";
    public static final String EXTRA_INSTALL_PENDING = "install_pending_ota";
    public static final String EXTRA_REQUEST_MIC = "request_voice_mic";
    public static final String EXTRA_TAB = "tab";
    public static Intent openNavIntent(Context ctx) {
        return new Intent(ctx, MainActivity.class).setAction(ACTION_OPEN_NAV).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
    private HeliumDashFrame frame;
    private volatile boolean immersive = false;
    @SuppressWarnings("deprecation")
    public void launchSpeechPrompt() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a place, contact, or 'play song'...");
        startActivityForResult(intent, REQ_SPEECH_PROMPT);
    }
    @SuppressWarnings("deprecation")
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH_PROMPT) {
            ArrayList<String> res = resultCode == Activity.RESULT_OK && data != null ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            VoiceSearch.onSystemDialogResult(res != null && !res.isEmpty() ? res.get(0) : null);
        }
    }
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        AmniDriveApp app = (AmniDriveApp) getApplication();
        Intent in = getIntent();
        boolean tutorial = in != null && in.getBooleanExtra(EXTRA_TUTORIAL, false);
        int startTab = in != null && in.getBooleanExtra(EXTRA_OPEN_OTA, false) ? HeliumSettings.tabIndexFor("ABOUT")
            : in != null && in.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) ? HeliumSettings.tabIndexFor(in.getStringExtra(EXTRA_TAB)) : -1;
        HeliumDashFrame f = new HeliumDashFrame(this, new DriveController(this, app.configStore), tutorial, false, -1, startTab);
        frame = f;
        setContentView(f);
        f.startHost();
        if (in != null && ACTION_OWN_STACK.equals(in.getAction())) { AoaProbeService.claim(this); ProjectionHostService.start(this); }
        if (in != null) handleExtras(in);
        Bg.io(() -> {
            try { immersive = app.configStore.current().huFullscreen; } catch (Throwable ignored) { immersive = false; }
            try { OtaUpdater.checkOnForeground(getApplicationContext()); } catch (Throwable ignored) {}
        });
        File crash = CrashReporter.latestUnsent(this);
        if (crash != null) startActivity(new Intent(this, CrashReportActivity.class).putExtra(CrashReportActivity.EXTRA_PATH, crash.getAbsolutePath()).putExtra(CrashReportActivity.EXTRA_CRASH, true));
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null) return;
        if (intent.getBooleanExtra(EXTRA_TUTORIAL, false)) { if (frame != null) frame.dash.openTutorial(); }
        else if (intent.getBooleanExtra(EXTRA_OPEN_OTA, false)) { if (frame != null) frame.dash.openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT")); }
        else if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) { if (frame != null) frame.dash.openAllSettingsTab(HeliumSettings.tabIndexFor(intent.getStringExtra(EXTRA_TAB))); }
        if (ACTION_OWN_STACK.equals(intent.getAction())) { AoaProbeService.claim(this); ProjectionHostService.start(this); }
        handleExtras(intent);
    }
    private void handleExtras(Intent intent) {
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC, false)) {
            intent.removeExtra(EXTRA_REQUEST_MIC);
            if (!VoiceSearch.hasMicPermission(this)) requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, VoiceSearch.REQ_VOICE_MIC);
            else VoiceSearch.onMicPermissionResult(this, true);
        }
        if (intent.getBooleanExtra(EXTRA_INSTALL_PENDING, false)) {
            intent.removeExtra(EXTRA_INSTALL_PENDING);
            OtaUpdater.resumePendingInstall(this);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        VoiceSearch.onMainResumed(this);
        OtaUpdater.onHostResume(this);
        PhysicalDisplayHost.showOnExternalIfPresent(this);
    }
    @Override protected void onPause() {
        VoiceSearch.onMainPaused(this);
        super.onPause();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == VoiceSearch.REQ_VOICE_MIC) VoiceSearch.onMicPermissionResult(this, grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED);
        else CarPhoneBridge.start(this);
    }
    @Override protected void onStart() {
        super.onStart();
        ((AmniDriveApp) getApplication()).tracker.acquire(this);
        CarPhoneBridge.start(this);
        PhysicalDisplayHost.start(this);
        CarApps.probe();
        CarEngine.refresh(this);
    }
    @Override protected void onStop() {
        ((AmniDriveApp) getApplication()).tracker.release(this);
        super.onStop();
    }
    @Override protected void onDestroy() {
        PhysicalDisplayHost.dismissPresentation();
        if (frame != null) { frame.destroyHost(); frame = null; }
        super.onDestroy();
    }
    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && immersive) {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) { c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(WindowInsets.Type.navigationBars()); }
            } else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        }
    }
}
