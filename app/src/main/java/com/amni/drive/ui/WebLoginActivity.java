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
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEmbed;
import com.amni.drive.media.CarMediaControl;
import com.amni.drive.media.MediaBrowserHub;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.media.NowPlaying;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.voice.VoiceSearch;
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
        Consumer<String> stCb = onState != null ? onState : s -> {};
        VoiceSearch.listen(ctx, stCb, spoken -> {
            String q = spoken == null ? "" : spoken.trim();
            if (q.isEmpty()) return;
            int kind = HeliumCore.voiceIntentKind(q);
            String rawArg = HeliumCore.voiceIntentQuery(q);
            String arg = rawArg != null && !rawArg.trim().isEmpty() ? rawArg : q;
            if (kind == 3) {
                String[] pair = MediaBrowserHub.resolveTargetAudioPkg(ctx);
                NowPlaying cur = MediaSessionBridge.nowPlaying.get();
                String pkg = (cur != null && !cur.pkg.isEmpty()) ? cur.pkg : pair[0] != null ? pair[0] : pair[1] != null ? pair[1] : "com.spotify.music";
                if (!MediaSessionBridge.playSearch(pkg, arg)) MediaBrowserHub.wakeAndPlay(ctx, pkg, arg);
                String msg = "Playing " + arg;
                VoiceSearch.postStatus(msg, 3500L); stCb.accept(msg);
            } else if (kind == 4) { MediaBrowserHub.triggerPlayPause(ctx); VoiceSearch.postStatus("Resuming music", 3000L); stCb.accept("Resuming music"); }
            else if (kind == 5) { CarMediaControl.pauseActive(ctx); VoiceSearch.postStatus("Music paused", 3000L); stCb.accept("Music paused"); }
            else if (kind == 7) { MediaBrowserHub.triggerNext(ctx); VoiceSearch.postStatus("Next track", 3000L); stCb.accept("Next track"); }
            else if (kind == 8) { MediaBrowserHub.triggerPrev(ctx); VoiceSearch.postStatus("Previous track", 3000L); stCb.accept("Previous track"); }
            else {
                if (onMapSearch != null) onMapSearch.run();
                boolean explicitGmaps = kind == 11 || kind == 12;
                boolean gmapsInstalled = false;
                try { gmapsInstalled = ctx.getPackageManager().getLaunchIntentForPackage(DashChoices.GMAPS_PKG) != null; } catch (Throwable ignored) {}
                String targetPkg = (explicitGmaps && gmapsInstalled) ? DashChoices.GMAPS_PKG : DashChoices.resolveMapPkg(ctx);
                boolean autoGo = kind == 2 || kind == 12;
                if (!CarEmbed.MAP_PKG.equals(targetPkg)) {
                    if (explicitGmaps) DashChoices.setMapPkg(ctx, targetPkg);
                    CarApps.openGeoQuery(ctx, CarApps.NAV, targetPkg, arg, autoGo);
                    String msg = (autoGo ? "Routing to " : "Searching ") + arg + " in " + DashChoices.mapLabel(ctx, targetPkg);
                    VoiceSearch.postStatus(msg, 3800L); stCb.accept(msg);
                } else {
                    CarEmbed.attach(ctx, CarEmbed.MAP_PKG);
                    CarEmbed.sendQuery(arg, true, autoGo);
                    String msg = (autoGo ? "Routing to " : "Searching ") + arg;
                    VoiceSearch.postStatus(msg, 3800L); stCb.accept(msg);
                }
            }
        });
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
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setDatabaseEnabled(true); ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setUserAgentString(cleanChromeUserAgent(ws.getUserAgentString()));
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        try { CookieManager cm = CookieManager.getInstance(); cm.setAcceptCookie(true); cm.setAcceptThirdPartyCookies(wv, true); } catch (Throwable ignored) {}
        wv.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {}
                if (view != null && view.getTitle() != null && !view.getTitle().trim().isEmpty()) titleView.setText(view.getTitle());
            }
        });
        wv.setWebChromeClient(new WebChromeClient());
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
