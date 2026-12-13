package com.amni.drive.voice;
import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.view.Display;
import com.amni.drive.Bg;
import com.amni.drive.MainActivity;
import com.amni.drive.StateBox;
import com.amni.drive.wire.CarMic;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
public final class VoiceSearch {
    public static final int REQ_VOICE_MIC = 4107;
    private static final String TAG = "Amni.Voice", NOTIF_CH = "amni_voice_perm";
    private static final int NOTIF_ID = 4108, STAGE_CLOUD = 0, STAGE_ON_DEVICE = 1, STAGE_CAR_MIC = 2;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static SpeechRecognizer sr;
    private static volatile OutputStream carMicOut;
    private static volatile MainActivity activeMain;
    private static volatile VoiceCaptureActivity trampoline;
    private static int listenGen = 0, awaitingTrampolineGen = -1;
    public static final StateBox<String> status = new StateBox<>(null);
    public static final StateBox<Boolean> listening = new StateBox<>(false);
    private static final class Pending {
        final Consumer<String> onState, onResult;
        Pending(Consumer<String> onState, Consumer<String> onResult) { this.onState = onState; this.onResult = onResult; }
    }
    private static Pending pendingCallbacks;
    private static final Runnable clearStatusRun = () -> status.set(null);
    private static void playChime(boolean start) {
        Bg.io(() -> {
            ToneGenerator tg = null;
            try {
                tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
                tg.startTone(start ? ToneGenerator.TONE_PROP_BEEP : ToneGenerator.TONE_PROP_ACK, start ? 90 : 75);
                Thread.sleep(110L);
            } catch (Throwable ignored) {}
            finally { if (tg != null) { try { tg.release(); } catch (Throwable ignored) {} } }
        });
    }
    public static void onMainResumed(MainActivity act) {
        activeMain = act;
        main.post(() -> {
            if (awaitingTrampolineGen >= 0) {
                awaitingTrampolineGen = -1;
                if (pendingCallbacks != null) beginPipelineOnMain(act, act.getApplicationContext(), pendingCallbacks.onState, pendingCallbacks.onResult);
            }
        });
    }
    public static void onMainPaused(MainActivity act) { if (activeMain == act) activeMain = null; }
    static void attachTrampoline(VoiceCaptureActivity act) { trampoline = act; }
    static void detachTrampoline(VoiceCaptureActivity act) { if (trampoline == act) trampoline = null; }
    private static void closeTrampoline() { if (trampoline != null) { trampoline.closeQuietly(); trampoline = null; } }
    public static Activity findActivity(Context ctx) {
        Context cur = ctx;
        while (cur != null) {
            if (cur instanceof Activity) return (Activity) cur;
            cur = cur instanceof ContextWrapper ? ((ContextWrapper) cur).getBaseContext() : null;
        }
        return null;
    }
    private static Activity topPhoneActivity(Context ctx) {
        Activity direct = findActivity(ctx);
        if (direct != null) {
            boolean onPhone = true;
            try { if (Build.VERSION.SDK_INT >= 30 && direct.getDisplay() != null) onPhone = direct.getDisplay().getDisplayId() == Display.DEFAULT_DISPLAY; } catch (Throwable ignored) {}
            if (onPhone) return direct;
        }
        if (trampoline != null && !trampoline.isFinishing()) return trampoline;
        return activeMain != null && !activeMain.isFinishing() ? activeMain : null;
    }
    public static void postStatus(String msg) { postStatus(msg, 3500L); }
    public static void postStatus(String msg, long holdMs) {
        main.removeCallbacks(clearStatusRun);
        status.set(msg != null && !msg.trim().isEmpty() ? msg : null);
        if (msg != null && holdMs > 0L) main.postDelayed(clearStatusRun, holdMs);
    }
    public static boolean hasMicPermission(Context ctx) { return ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }
    public static boolean available(Context ctx) {
        boolean rec = false, onDev = false;
        try { rec = SpeechRecognizer.isRecognitionAvailable(ctx); } catch (Throwable ignored) {}
        try { onDev = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx); } catch (Throwable ignored) {}
        return rec || onDev;
    }
    public static void onMicPermissionResult(Context ctx, boolean granted) {
        Pending cb = pendingCallbacks;
        pendingCallbacks = null;
        if (granted && cb != null) listen(ctx, cb.onState, cb.onResult);
        else if (!granted) {
            listening.set(false);
            String msg = "Microphone permission denied";
            postStatus(msg, 4000L);
            if (cb != null) { cb.onState.accept(msg); cb.onResult.accept(null); }
            closeTrampoline();
        }
    }
    public static void onSystemDialogResult(String spoken) {
        Pending cb = pendingCallbacks;
        pendingCallbacks = null;
        listening.set(false);
        String clean = spoken != null && !spoken.trim().isEmpty() ? spoken.trim() : null;
        if (clean != null) { playChime(false); postStatus("\"" + clean + "\"", 2500L); if (cb != null) cb.onResult.accept(clean); }
        else { postStatus("Didn't catch that", 3000L); if (cb != null) cb.onResult.accept(null); }
        closeTrampoline();
    }
    static void onTrampolineReady(VoiceCaptureActivity act) {
        main.post(() -> {
            Pending cb = pendingCallbacks;
            if (cb == null) { act.closeQuietly(); return; }
            if (awaitingTrampolineGen < 0) return;
            awaitingTrampolineGen = -1;
            beginPipelineOnMain(act, act.getApplicationContext(), cb.onState, cb.onResult);
        });
    }
    private static void promptMicPermission(Context ctx, Context appCtx, Consumer<String> onState, Consumer<String> onResult) {
        pendingCallbacks = new Pending(onState, onResult);
        listening.set(false);
        Activity act = topPhoneActivity(ctx);
        if (act != null) {
            String msg = "Allow microphone prompt to speak";
            postStatus(msg, 8000L);
            onState.accept(msg);
            act.requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, REQ_VOICE_MIC);
            return;
        }
        String msg = "Allow microphone on phone";
        postStatus(msg, 7000L);
        onState.accept(msg);
        if (!VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_PERM)) {
            Intent open = new Intent(appCtx, MainActivity.class).putExtra(MainActivity.EXTRA_REQUEST_MIC, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            try { appCtx.startActivity(open); } catch (Throwable ignored) {}
            try {
                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(new NotificationChannel(NOTIF_CH, "Amni-Drive Voice", NotificationManager.IMPORTANCE_HIGH));
                PendingIntent pi = PendingIntent.getActivity(appCtx, NOTIF_ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                Notification n = new Notification.Builder(appCtx, NOTIF_CH).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Enable Amni-Drive Voice Search").setContentText("Tap to grant microphone access for voice navigation & media").setAutoCancel(true).setContentIntent(pi).build();
                nm.notify(NOTIF_ID, n);
            } catch (Throwable ignored) {}
        }
    }
    private static boolean launchSystemSpeechDialog(Context ctx, Context appCtx, Consumer<String> onState, Consumer<String> onResult) {
        if (trampoline != null && !trampoline.isFinishing()) {
            pendingCallbacks = new Pending(onState, onResult);
            listening.set(true);
            postStatus("Listening...", 10_000L);
            onState.accept("Listening...");
            if (trampoline.launchSystemSpeechPrompt()) return true;
        }
        Activity top = topPhoneActivity(ctx);
        if (top instanceof MainActivity) {
            try {
                pendingCallbacks = new Pending(onState, onResult);
                listening.set(true);
                postStatus("Listening...", 10_000L);
                onState.accept("Listening...");
                ((MainActivity) top).launchSpeechPrompt();
                return true;
            } catch (Throwable ignored) { return false; }
        }
        boolean canResolve = false;
        try { canResolve = !appCtx.getPackageManager().queryIntentActivities(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isEmpty(); } catch (Throwable ignored) {}
        if (!canResolve) return false;
        pendingCallbacks = new Pending(onState, onResult);
        listening.set(true);
        postStatus("Listening...", 10_000L);
        onState.accept("Listening...");
        return VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_PROMPT);
    }
    public static void listen(Context ctx, Consumer<String> onState, Consumer<String> onResult) {
        Context appCtx = ctx.getApplicationContext();
        main.post(() -> {
            stopRecognizerOnly();
            Consumer<String> emitState = s -> {
                boolean sticky = s.startsWith("Listening") || s.startsWith("Hearing") || s.startsWith("Processing") || s.startsWith("\"");
                postStatus(s, sticky ? 12_000L : 3800L);
                onState.accept(s);
            };
            if (!hasMicPermission(appCtx)) { promptMicPermission(ctx, appCtx, emitState, onResult); return; }
            pendingCallbacks = new Pending(emitState, onResult);
            listening.set(true);
            playChime(true);
            Activity hostAct = topPhoneActivity(ctx);
            if (hostAct != null) {
                awaitingTrampolineGen = -1;
                beginPipelineOnMain(hostAct, appCtx, emitState, onResult);
            } else {
                int g = ++listenGen;
                awaitingTrampolineGen = g;
                emitState.accept("Listening...");
                boolean launched = VoiceCaptureActivity.launch(appCtx, VoiceCaptureActivity.MODE_LISTEN);
                main.postDelayed(() -> {
                    if (awaitingTrampolineGen == g) {
                        awaitingTrampolineGen = -1;
                        Pending cb = pendingCallbacks;
                        if (cb != null) {
                            Activity a = topPhoneActivity(ctx);
                            beginPipelineOnMain(a != null ? a : appCtx, appCtx, cb.onState, cb.onResult);
                        }
                    }
                }, launched ? 450L : 50L);
            }
        });
    }
    private static void beginPipelineOnMain(Context recCtx, Context appCtx, Consumer<String> onState, Consumer<String> onResult) {
        boolean recAvail = false, onDevAvail = false;
        try { recAvail = SpeechRecognizer.isRecognitionAvailable(appCtx); } catch (Throwable ignored) {}
        try { onDevAvail = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx); } catch (Throwable ignored) {}
        List<Integer> stages = new ArrayList<>(3);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Boolean.TRUE.equals(CarMic.available.get())) stages.add(STAGE_CAR_MIC);
        if (onDevAvail) stages.add(STAGE_ON_DEVICE);
        if (recAvail) stages.add(STAGE_CLOUD);
        if (stages.isEmpty()) {
            if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { listening.set(false); onState.accept("No speech service installed on phone"); onResult.accept(null); closeTrampoline(); }
            return;
        }
        runStageOnMain(recCtx, appCtx, stages, 0, onState, onResult);
    }
    private static void runStageOnMain(Context recCtx, Context appCtx, List<Integer> stages, int idx, Consumer<String> onState, Consumer<String> onResult) {
        stopRecognizerOnly();
        if (idx >= stages.size()) {
            if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { listening.set(false); onState.accept("Voice search unavailable"); onResult.accept(null); closeTrampoline(); }
            return;
        }
        int stage = stages.get(idx);
        int g = ++listenGen;
        boolean onDevice = stage == STAGE_ON_DEVICE, useCarMic = stage == STAGE_CAR_MIC;
        SpeechRecognizer r;
        try {
            r = (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ? SpeechRecognizer.createOnDeviceSpeechRecognizer(recCtx) : SpeechRecognizer.createSpeechRecognizer(recCtx);
        } catch (Exception e) {
            Log.w(TAG, "createSpeechRecognizer stage=" + stage + " failed: " + e.getMessage());
            if (idx + 1 < stages.size()) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult);
            else if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { listening.set(false); onState.accept("No speech service installed on phone"); onResult.accept(null); closeTrampoline(); }
            return;
        }
        sr = r;
        onState.accept(useCarMic ? "Listening (car mic)..." : onDevice ? "Listening (offline)..." : "Listening...");
        boolean[] flags = { false, false, false };
        String[] lastPartial = { null };
        r.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { if (g == listenGen) { flags[1] = true; onState.accept("Listening... speak now"); } }
            @Override public void onBeginningOfSpeech() { if (g == listenGen) { flags[2] = true; onState.accept("Hearing you..."); } }
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { if (g == listenGen) { carMicDone(); onState.accept("Processing..."); } }
            @Override public void onPartialResults(Bundle partialResults) {
                if (g != listenGen || partialResults == null) return;
                ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String p = list != null && !list.isEmpty() && list.get(0) != null ? list.get(0).trim() : "";
                if (!p.isEmpty()) { lastPartial[0] = p; flags[2] = true; onState.accept("\"" + p + "\""); }
            }
            @Override public void onResults(Bundle results) {
                if (flags[0] || g != listenGen) return;
                flags[0] = true; pendingCallbacks = null; listening.set(false);
                ArrayList<String> list = results != null ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                String text = list != null && !list.isEmpty() && list.get(0) != null && !list.get(0).trim().isEmpty() ? list.get(0).trim() : lastPartial[0];
                playChime(false);
                stopRecognizerOnly(); closeTrampoline(); onResult.accept(text);
            }
            @Override public void onError(int error) {
                if (flags[0] || g != listenGen) return;
                carMicDone();
                boolean quietErr = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                if (lastPartial[0] != null && quietErr) {
                    flags[0] = true; pendingCallbacks = null; listening.set(false);
                    String text = lastPartial[0];
                    playChime(false);
                    stopRecognizerOnly(); closeTrampoline(); onResult.accept(text);
                    return;
                }
                boolean retryable = error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && (!quietErr || !flags[2]);
                if (retryable && idx + 1 < stages.size()) { runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult); return; }
                if (!quietErr && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { flags[0] = true; stopRecognizerOnly(); return; }
                flags[0] = true; pendingCallbacks = null; listening.set(false);
                String msg = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "Mic permission denied" : error == SpeechRecognizer.ERROR_AUDIO ? "Mic busy" : quietErr ? "Didn't catch that" : (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) ? "Voice network timeout" : "Voice error (" + error + ")";
                onState.accept(msg); stopRecognizerOnly(); closeTrampoline(); onResult.accept(null);
            }
            @Override public void onEvent(int eventType, Bundle params) {}
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appCtx.getPackageName())
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L);
        if (onDevice) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        ParcelFileDescriptor readFd = null;
        if (useCarMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Boolean.TRUE.equals(CarMic.available.get())) {
            boolean attached = false;
            try {
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                ParcelFileDescriptor.AutoCloseOutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
                if (CarMic.start(pcm -> { try { out.write(pcm); } catch (Throwable ignored) {} })) {
                    carMicOut = out; readFd = pipe[0];
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, CarMic.channels);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarMic.sampleRate);
                    attached = true;
                } else { try { out.close(); } catch (Throwable ignored) {} try { pipe[0].close(); } catch (Throwable ignored) {} }
            } catch (Throwable ignored) {}
            if (!attached) { runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult); return; }
            main.postDelayed(() -> {
                if (!flags[0] && g == listenGen && CarMic.bytes == 0L) { carMicDone(); runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult); }
            }, 1200L);
        }
        main.postDelayed(() -> {
            if (!flags[0] && g == listenGen && !flags[1] && !flags[2]) {
                if (idx + 1 < stages.size()) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult);
                else if (launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { flags[0] = true; stopRecognizerOnly(); }
            }
        }, 3500L);
        try { r.startListening(intent); } catch (Throwable t) {
            if (readFd != null) { try { readFd.close(); } catch (Throwable ignored) {} }
            if (idx + 1 < stages.size()) runStageOnMain(recCtx, appCtx, stages, idx + 1, onState, onResult);
            else if (!launchSystemSpeechDialog(recCtx, appCtx, onState, onResult)) { pendingCallbacks = null; listening.set(false); onState.accept("Voice start failed: " + t.getMessage()); stopRecognizerOnly(); closeTrampoline(); onResult.accept(null); }
        }
    }
    public static void stop() {
        main.post(() -> { listenGen++; awaitingTrampolineGen = -1; pendingCallbacks = null; listening.set(false); stopRecognizerOnly(); closeTrampoline(); });
    }
    private static void carMicDone() {
        CarMic.stop();
        if (carMicOut != null) { try { carMicOut.close(); } catch (Throwable ignored) {} carMicOut = null; }
    }
    private static void stopRecognizerOnly() {
        if (carMicOut != null) carMicDone();
        if (sr != null) { try { sr.cancel(); } catch (Throwable ignored) {} try { sr.destroy(); } catch (Throwable ignored) {} sr = null; }
    }
}
