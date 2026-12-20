package com.amni.drive.voice;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;
public final class CarVoiceSpeaker {
    private static TextToSpeech tts;
    private static boolean ready = false;
    private static String pendingText;
    private static AudioFocusRequest focusReq;
    private static final AudioAttributes ATTRS = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    public static synchronized void speak(Context ctx, String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) return;
        Context app = ctx.getApplicationContext();
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq == null) {
            focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(ATTRS).build();
        }
        if (tts != null && ready) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) am.requestAudioFocus(focusReq);
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "amni-msg");
            return;
        }
        pendingText = clean;
        if (tts != null) return;
        tts = new TextToSpeech(app, st -> {
            if (st != TextToSpeech.SUCCESS || tts == null) return;
            ready = true;
            try { Locale def = Locale.getDefault(); tts.setLanguage("en".equals(def.getLanguage()) ? def : Locale.US); } catch (Throwable ignored) {}
            tts.setAudioAttributes(ATTRS);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) am.abandonAudioFocusRequest(focusReq); }
                @Override public void onStop(String id, boolean interrupted) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) am.abandonAudioFocusRequest(focusReq); }
                @SuppressWarnings("deprecation") @Override public void onError(String id) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) am.abandonAudioFocusRequest(focusReq); }
            });
            String q = pendingText;
            pendingText = null;
            if (q != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) am.requestAudioFocus(focusReq);
                tts.speak(q, TextToSpeech.QUEUE_FLUSH, null, "amni-msg");
            }
        });
    }
}
