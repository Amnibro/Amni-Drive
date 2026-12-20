package com.amni.drive.ui;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.AppLauncher;
import com.amni.drive.launcher.CarEmbed;
import com.amni.drive.media.CarMediaControl;
import com.amni.drive.media.IncomingMsg;
import com.amni.drive.media.MediaBrowserHub;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.media.MessageFeed;
import com.amni.drive.media.NowPlaying;
import com.amni.drive.phone.CarPhoneBridge;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.voice.CarVoiceSpeaker;
import com.amni.drive.voice.VoiceSearch;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public final class WebLoginActivity extends Activity {
    private static final String EXTRA_URL = "url", EXTRA_LABEL = "label";
    private static final Pattern CHROME_RE = Pattern.compile("Chrome/[\\d.]+");
    public static final StateBox<Long> syncPulse = new StateBox<>(0L);
    public static String cleanChromeUserAgent(String raw) {
        String h = HeliumCore.cleanChromeUa(raw);
        if (h != null) return h;
        return raw == null ? "" : raw.replace("; wv", "").replaceAll("Version/\\d+\\.\\d+\\s*", "");
    }
    public static String desktopUserAgent(String raw) {
        Matcher m = CHROME_RE.matcher(raw == null ? "" : raw);
        String ver = m.find() ? m.group() : "Chrome/131.0.0.0";
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " + ver + " Safari/537.36";
    }
    public static boolean open(Context ctx, String url, String label) {
        Context appCtx = ctx.getApplicationContext();
        Intent intent = new Intent(appCtx, WebLoginActivity.class).putExtra(EXTRA_URL, url).putExtra(EXTRA_LABEL, label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            else appCtx.startActivity(intent);
            return true;
        } catch (Throwable t) { Log.w("Amni.WebLogin", "open failed: " + t.getMessage()); return false; }
    }
    public static void openOrInstallAmniMap(Context ctx) {
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(CarEmbed.MAP_PKG);
        if (launch != null) {
            Context cur = ctx;
            Activity act = null;
            while (cur instanceof ContextWrapper) {
                if (cur instanceof Activity) { act = (Activity) cur; break; }
                cur = ((ContextWrapper) cur).getBaseContext();
            }
            try {
                if (act != null) act.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                else ctx.getApplicationContext().startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            } catch (Throwable ignored) {}
            return;
        }
        OtaUpdater.CompanionApp found = null;
        for (OtaUpdater.CompanionAppStatus st : OtaUpdater.state.get().apps) if ("amni-map".equals(st.app.id)) { found = st.app; break; }
        OtaUpdater.CompanionApp entry = found != null ? found : OtaUpdater.FALLBACK_CATALOG.get(0);
        Bg.io(() -> OtaUpdater.downloadAndInstall(ctx, entry.id, entry.name + " " + entry.versionName, entry.downloadUrl, entry.sha256));
    }
    public static void voicePlay(Context ctx, Runnable onMapSearch, Consumer<String> onState) {
        voicePlay(ctx, onMapSearch, null, null, onState);
    }
    public static void voicePlay(Context ctx, Runnable onMapSearch, Runnable onOpenPhone, Consumer<String> onOpenApp, Consumer<String> onState) {
        Consumer<String> stCb = onState != null ? onState : s -> {};
        VoiceSearch.listen(ctx, stCb, spoken -> {
            String q = spoken == null ? "" : spoken.trim();
            if (q.isEmpty()) return;
            String qLow = q.toLowerCase(Locale.US).replaceAll("[.!?]+$", "").trim();
            if (qLow.equals("volume up") || qLow.equals("louder")) {
                android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI);
                announce(ctx, "Volume up", stCb);
                return;
            }
            if (qLow.equals("volume down") || qLow.equals("quieter") || qLow.equals("softer")) {
                android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI);
                announce(ctx, "Volume down", stCb);
                return;
            }
            if (qLow.equals("mute") || qLow.equals("unmute") || qLow.equals("mute voice") || qLow.equals("unmute voice")
                || qLow.equals("mute guidance") || qLow.equals("alerts only") || qLow.equals("all prompts")
                || qLow.equals("repeat") || qLow.equals("say again") || qLow.equals("eta") || qLow.equals("how long")
                || qLow.equals("when do we arrive") || qLow.equals("speed limit") || qLow.equals("next turn")
                || qLow.equals("what road") || qLow.equals("copilot") || qLow.equals("co-pilot") || qLow.equals("brief me")
                || qLow.equals("what's ahead") || qLow.equals("whats ahead") || qLow.equals("traffic ahead")
                || qLow.equals("reroute") || qLow.equals("recalculate") || qLow.equals("faster route") || qLow.equals("take faster")
                || qLow.equals("cancel route") || qLow.equals("stop navigation") || qLow.equals("end trip") || qLow.equals("end route")
                || qLow.equals("avoid tolls") || qLow.equals("allow tolls") || qLow.equals("avoid highways") || qLow.equals("allow highways")
                || qLow.equals("overview") || qLow.equals("recenter") || qLow.equals("take me home") || qLow.equals("go to work")
                || qLow.startsWith("report ") || qLow.startsWith("add stop ")) {
                if (onMapSearch != null) onMapSearch.run();
                CarEmbed.attach(ctx, CarEmbed.MAP_PKG);
                CarEmbed.sendQuery(q, true, true);
                VoiceSearch.postStatus(q, 2500L);
                stCb.accept(q);
                return;
            }
            int kind = HeliumCore.voiceIntentKind(q);
            String rawArg = HeliumCore.voiceIntentQuery(q);
            String arg = rawArg != null && !rawArg.trim().isEmpty() ? rawArg : q;
            if (kind == 3) {
                String[] pair = MediaBrowserHub.resolveTargetAudioPkg(ctx);
                NowPlaying cur = MediaSessionBridge.nowPlaying.get();
                String pkg = (cur != null && !cur.pkg.isEmpty()) ? cur.pkg : pair[0] != null ? pair[0] : pair[1] != null ? pair[1] : "com.spotify.music";
                if (!MediaSessionBridge.playSearch(pkg, arg)) MediaBrowserHub.wakeAndPlay(ctx, pkg, arg);
                announce(ctx, "Playing " + arg, stCb);
            } else if (kind == 4) { MediaBrowserHub.triggerPlayPause(ctx); announce(ctx, "Resuming music", stCb); }
            else if (kind == 5) { CarMediaControl.pauseActive(ctx); announce(ctx, "Music paused", stCb); }
            else if (kind == 7) { MediaBrowserHub.triggerNext(ctx); announce(ctx, "Next track", stCb); }
            else if (kind == 8) { MediaBrowserHub.triggerPrev(ctx); announce(ctx, "Previous track", stCb); }
            else if (kind == 9) {
                String who = CarPhoneBridge.callByVoice(ctx, arg);
                if (who != null) announce(ctx, "Calling " + who, stCb);
                else { if (onOpenPhone != null) onOpenPhone.run(); announce(ctx, "Could not find " + arg + " in contacts", stCb); }
            } else if (kind == 10) {
                boolean ok = CarPhoneBridge.redial(ctx);
                announce(ctx, ok ? "Redialing last number" : "No recent number to redial", stCb);
            } else if (kind == 13) {
                boolean ok = CarPhoneBridge.answerCall(ctx);
                announce(ctx, ok ? "Answering call" : "No ringing call", stCb);
            } else if (kind == 14) {
                boolean ok = CarPhoneBridge.endCall(ctx);
                announce(ctx, ok ? "Call ended" : "No active call", stCb);
            } else if (kind == 15) {
                if (onOpenApp != null) onOpenApp.accept(arg);
                announce(ctx, "Opening " + arg, stCb);
            } else if (kind == 16) {
                AmniPreset picked = matchVoiceTheme(ctx, arg);
                if (picked != null && ctx.getApplicationContext() instanceof AmniDriveApp) {
                    ((AmniDriveApp) ctx.getApplicationContext()).themeStore.setPreset(picked);
                    announce(ctx, "Theme " + picked.label, stCb);
                } else announce(ctx, "No matching theme", stCb);
            } else if (kind == 17) {
                IncomingMsg m = MessageFeed.latest.get();
                if (m != null) announce(ctx, "Message from " + m.sender + " on " + m.appLabel + ": " + m.text, stCb);
                else announce(ctx, "No recent messages", stCb);
            } else if (kind == 18) {
                if (onMapSearch != null) onMapSearch.run();
                announce(ctx, "Home screen", stCb);
            } else if (kind == 19) {
                if (onOpenPhone != null) onOpenPhone.run();
                announce(ctx, "Car phone", stCb);
            } else {
                if (onMapSearch != null) onMapSearch.run();
                boolean explicitGmaps = kind == 11 || kind == 12;
                boolean gmapsInstalled = false;
                try { gmapsInstalled = ctx.getPackageManager().getLaunchIntentForPackage(DashChoices.GMAPS_PKG) != null; } catch (Throwable ignored) {}
                String targetPkg = (explicitGmaps && gmapsInstalled) ? DashChoices.GMAPS_PKG : DashChoices.resolveMapPkg(ctx);
                boolean autoGo = kind == 2 || kind == 12;
                if (!CarEmbed.MAP_PKG.equals(targetPkg)) {
                    if (explicitGmaps) DashChoices.setMapPkg(ctx, targetPkg);
                    AppLauncher.openGeoQuery(ctx, targetPkg, arg, autoGo);
                    announce(ctx, (autoGo ? "Routing to " : "Searching ") + arg + " in " + DashChoices.mapLabel(ctx, targetPkg), stCb);
                } else {
                    CarEmbed.attach(ctx, CarEmbed.MAP_PKG);
                    CarEmbed.sendQuery(arg, true, autoGo);
                    announce(ctx, (autoGo ? "Routing to " : "Searching ") + arg, stCb);
                }
            }
        });
    }
    private static void announce(Context ctx, String msg, Consumer<String> stCb) {
        VoiceSearch.postStatus(msg, 3500L);
        stCb.accept(msg);
        CarVoiceSpeaker.speak(ctx, msg);
    }
    private static AmniPreset matchVoiceTheme(Context ctx, String q) {
        String low = q == null ? "" : q.trim().toLowerCase(Locale.US);
        if (low.contains("light") || low.contains("day")) {
            return (ctx.getApplicationContext() instanceof AmniDriveApp) ? ((AmniDriveApp) ctx.getApplicationContext()).themeStore.current().dayPreset : AmniPreset.AMNI_LIGHT;
        }
        if (low.contains("dark") || low.contains("night")) {
            return (ctx.getApplicationContext() instanceof AmniDriveApp) ? ((AmniDriveApp) ctx.getApplicationContext()).themeStore.current().nightPreset : AmniPreset.AMNI_DARK;
        }
        AmniPreset best = null;
        int bestScore = 0;
        for (AmniPreset p : AmniPreset.values()) {
            int sc = HeliumCore.contactScore(low, p.label);
            if (sc > bestScore) { bestScore = sc; best = p; }
        }
        return bestScore >= 50 ? best : null;
    }
    private int dp(int v) { return Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    private GradientDrawable pill(int fill, int stroke) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(10)); g.setColor(fill); g.setStroke(dp(1), stroke); return g; }
    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        String startUrl = getIntent().getStringExtra(EXTRA_URL);
        if (startUrl == null) startUrl = "https://m.youtube.com";
        String startLabel = getIntent().getStringExtra(EXTRA_LABEL);
        if (startLabel == null) startLabel = "Car Web Sign-In";
        AmniPalette p = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(p.panel);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(10), dp(12), dp(10));
        WebView[] webRef = { null };
        TextView back = new TextView(this);
        back.setText("<"); back.setTextColor(p.ink); back.setTypeface(Typeface.DEFAULT_BOLD); back.setBackground(pill(p.panel2, p.line)); back.setPadding(dp(12), dp(7), dp(12), dp(7));
        back.setOnClickListener(v -> { if (webRef[0] != null && webRef[0].canGoBack()) webRef[0].goBack(); else finish(); });
        TextView titleView = new TextView(this);
        titleView.setText(startLabel); titleView.setTextColor(p.ink); titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); titleView.setTypeface(Typeface.DEFAULT_BOLD); titleView.setSingleLine(true); titleView.setPadding(dp(10), 0, dp(10), 0);
        TextView save = new TextView(this);
        save.setText("SAVE & SYNC"); save.setTextColor(p.onAcc); save.setTypeface(Typeface.MONOSPACE); save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); save.setBackground(pill(p.acc, p.acc)); save.setPadding(dp(12), dp(8), dp(12), dp(8));
        save.setOnClickListener(v -> { try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {} syncPulse.set(SystemClock.uptimeMillis()); finish(); });
        bar.addView(back);
        bar.addView(titleView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(save);
        WebView wv = new WebView(this);
        WebSettings ws = wv.getSettings();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setDatabaseEnabled(true); ws.setMediaPlaybackRequiresUserGesture(false); ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setUserAgentString(cleanChromeUserAgent(ws.getUserAgentString()));
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        try { CookieManager cm = CookieManager.getInstance(); cm.setAcceptCookie(true); cm.setAcceptThirdPartyCookies(wv, true); } catch (Throwable ignored) {}
        wv.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {}
                if (view != null && view.getTitle() != null && !view.getTitle().trim().isEmpty()) titleView.setText(view.getTitle());
            }
        });
        wv.loadUrl(startUrl);
        webRef[0] = wv;
        root.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(wv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(s.left, s.top, s.right, s.bottom);
            } else v.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(), ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            return ins;
        });
        setContentView(root);
    }
    @Override protected void onPause() {
        try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {}
        syncPulse.set(SystemClock.uptimeMillis());
        super.onPause();
    }
}
