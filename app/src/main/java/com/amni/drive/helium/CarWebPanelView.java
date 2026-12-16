package com.amni.drive.helium;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.amni.drive.BuildConfig;
import com.amni.drive.display.CarDrmProbe;
import com.amni.drive.display.PhysicalDisplayHost;
import com.amni.drive.ui.AmniPalette;
import com.amni.drive.ui.AmniPreset;
import com.amni.drive.ui.WebAppEntry;
import com.amni.drive.ui.WebLoginActivity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;
public final class CarWebPanelView extends FrameLayout {
    public interface KeyboardRequest { void onRequest(boolean searchMode, String initialText, String hintText); }
    public KeyboardRequest onRequestKeyboard;
    private final boolean carMode;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private AmniPalette pal = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
    private Typeface tf = Typeface.DEFAULT_BOLD;
    private WebAppEntry currentEntry = WebAppEntry.CATALOG.get(0);
    private boolean desktopMode = false;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private String fallbackPkg, rawDefaultUa = "";
    private final LinearLayout mainCol, topBar, serviceRow, drmBanner;
    private final HorizontalScrollView serviceScroll;
    private final TextView drmText, phoneFallbackBtn, drmDismissBtn, backBtn, fwdBtn, searchBtn, typeBtn, reloadBtn, modeBtn, signInBtn;
    private final FrameLayout fullscreenSlot;
    private final LinkedHashMap<String, TextView> serviceChips = new LinkedHashMap<>();
    private final WebView web;
    public CarWebPanelView(Context context, boolean carMode) {
        super(context);
        this.carMode = carMode;
        mainCol = new LinearLayout(context); mainCol.setOrientation(LinearLayout.VERTICAL);
        topBar = new LinearLayout(context); topBar.setOrientation(LinearLayout.HORIZONTAL); topBar.setGravity(Gravity.CENTER_VERTICAL);
        serviceRow = new LinearLayout(context); serviceRow.setOrientation(LinearLayout.HORIZONTAL); serviceRow.setGravity(Gravity.CENTER_VERTICAL);
        serviceScroll = new HorizontalScrollView(context); serviceScroll.setHorizontalScrollBarEnabled(false); serviceScroll.addView(serviceRow);
        drmBanner = new LinearLayout(context); drmBanner.setOrientation(LinearLayout.HORIZONTAL); drmBanner.setGravity(Gravity.CENTER_VERTICAL); drmBanner.setVisibility(View.GONE);
        drmText = new TextView(context); drmText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); drmText.setMaxLines(2);
        phoneFallbackBtn = new TextView(context); drmDismissBtn = new TextView(context);
        backBtn = new TextView(context); fwdBtn = new TextView(context); searchBtn = new TextView(context); typeBtn = new TextView(context);
        reloadBtn = new TextView(context); modeBtn = new TextView(context); signInBtn = new TextView(context);
        fullscreenSlot = new FrameLayout(context); fullscreenSlot.setVisibility(View.GONE); fullscreenSlot.setBackgroundColor(Color.BLACK);
        web = buildWebView();
        setFocusable(true); setFocusableInTouchMode(true); setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setBackgroundColor(pal.bg);
        topBar.setPadding(dp(7), dp(5), dp(7), dp(5));
        configurePill(backBtn, "<", () -> { if (web.canGoBack()) web.goBack(); });
        configurePill(fwdBtn, ">", () -> { if (web.canGoForward()) web.goForward(); });
        configurePill(searchBtn, "SEARCH", () -> { if (onRequestKeyboard != null) onRequestKeyboard.onRequest(true, "", "Search " + currentEntry.label + " or URL..."); });
        configurePill(typeBtn, "TYPE", this::triggerTypeAction);
        configurePill(reloadBtn, "RELOAD", web::reload);
        configurePill(modeBtn, "MOBILE", this::toggleDesktopMode);
        configurePill(signInBtn, "SIGN IN", () -> WebLoginActivity.open(context, web.getUrl() != null ? web.getUrl() : currentEntry.url, currentEntry.label));
        topBar.addView(backBtn, chipLp()); topBar.addView(fwdBtn, chipLp()); topBar.addView(searchBtn, chipLp()); topBar.addView(typeBtn, chipLp());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(5); slp.rightMargin = dp(5);
        topBar.addView(serviceScroll, slp);
        topBar.addView(reloadBtn, chipLp()); topBar.addView(modeBtn, chipLp()); topBar.addView(signInBtn, chipLp());
        for (WebAppEntry entry : WebAppEntry.CATALOG) {
            TextView chip = new TextView(context);
            configurePill(chip, entry.label, () -> openEntry(entry, null));
            serviceChips.put(entry.id, chip);
            serviceRow.addView(chip, chipLp());
        }
        drmBanner.setPadding(dp(10), dp(5), dp(10), dp(5));
        configurePill(phoneFallbackBtn, "NATIVE L1", this::openNativeL1App);
        configurePill(drmDismissBtn, "HIDE", () -> drmBanner.setVisibility(View.GONE));
        drmBanner.addView(drmText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        drmBanner.addView(phoneFallbackBtn, chipLp()); drmBanner.addView(drmDismissBtn, chipLp());
        mainCol.addView(topBar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        mainCol.addView(drmBanner, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        mainCol.addView(web, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        addView(mainCol, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(fullscreenSlot, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyStyle(pal, tf);
    }
    private final class WebInputBridge {
        @JavascriptInterface public void onEditableFocus(String curVal) {
            String v = curVal != null ? curVal : "";
            mainHandler.post(() -> {
                if (carMode) { if (onRequestKeyboard != null) onRequestKeyboard.onRequest(false, v, "Type in " + currentEntry.label + "..."); }
                else showPhoneIme();
            });
        }
    }
    private void showPhoneIme() {
        web.requestFocus();
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(web, InputMethodManager.SHOW_IMPLICIT);
    }
    private void triggerTypeAction() {
        web.requestFocus();
        String script = "(function(){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();if(t==='TEXTAREA')return !e.disabled&&!e.readOnly;if(t!=='INPUT'||e.disabled||e.readOnly)return false;var k=(e.type||'text').toLowerCase();return ['button','submit','reset','checkbox','radio','range','file','hidden','image','color'].indexOf(k)<0;}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a)){var all=document.querySelectorAll('input,textarea,[contenteditable=\"true\"],[contenteditable=\"\"]');for(var i=0;i<all.length;i++){var r=all[i].getBoundingClientRect();if(ed(all[i])&&r.width>8&&r.height>8){a=all[i];break;}}}if(ed(a)){window.__amniEl=a;a.focus();return JSON.stringify({ok:1,v:(a.isContentEditable?(a.textContent||''):(a.value||''))});}var sb=document.querySelector('button[aria-label*=\"search\" i],a[aria-label*=\"search\" i],[role=\"button\"][aria-label*=\"search\" i]');if(sb){sb.click();return JSON.stringify({ok:2,v:''});}return JSON.stringify({ok:0,v:''});})()";
        web.evaluateJavascript(script, raw -> {
            int ok = 0; String cur = "";
            try {
                String clean = (raw != null && raw.startsWith("\"")) ? new JSONObject("{\"r\":" + raw + "}").getString("r") : (raw != null ? raw : "");
                JSONObject obj = new JSONObject(clean);
                ok = obj.optInt("ok", 0); cur = obj.optString("v", "");
            } catch (Throwable ignored) {}
            if (ok == 1 && !carMode) showPhoneIme();
            else if (ok == 1) { if (onRequestKeyboard != null) onRequestKeyboard.onRequest(false, cur, "Type in " + currentEntry.label + "..."); }
            else if (ok == 2) mainHandler.postDelayed(() -> { if (carMode) { if (onRequestKeyboard != null) onRequestKeyboard.onRequest(false, "", "Type in " + currentEntry.label + "..."); } else showPhoneIme(); }, 250L);
            else { if (onRequestKeyboard != null) onRequestKeyboard.onRequest(true, "", "Search " + currentEntry.label + " or URL..."); }
        });
    }
    public String resolveSearchOrUrl(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        String l = q.toLowerCase();
        if (l.startsWith("http://") || l.startsWith("https://")) return q;
        if (!q.contains(" ") && q.contains(".") && q.length() >= 4 && !q.startsWith(".")) return "https://" + q;
        return currentEntry.buildSearchUrl(q);
    }
    public void setInputText(String text) {
        String q = JSONObject.quote(text);
        String js = "(function(v){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();return t==='TEXTAREA'||t==='INPUT';}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a)){var all=document.querySelectorAll('input,textarea,[contenteditable=\"true\"]');for(var i=0;i<all.length;i++){var r=all[i].getBoundingClientRect();if(r.width>8&&r.height>8){a=all[i];break;}}}if(!a)return 0;window.__amniEl=a;a.focus();if(a.isContentEditable){a.textContent=v;}else{var p=a.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;var d=Object.getOwnPropertyDescriptor(p,'value');if(d&&d.set)d.set.call(a,v);else a.value=v;}a.dispatchEvent(new InputEvent('input',{bubbles:true,data:v,inputType:'insertText'}));a.dispatchEvent(new Event('change',{bubbles:true}));return 1;})(" + q + ")";
        web.evaluateJavascript(js, null);
    }
    public void clearInput() { setInputText(""); }
    public void submitOrSearch(String text, boolean forceSearch) {
        String trimmed = text == null ? "" : text.trim();
        if (forceSearch) { if (!trimmed.isEmpty()) web.loadUrl(resolveSearchOrUrl(trimmed)); return; }
        String q = JSONObject.quote(text);
        String js = "(function(v){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();return t==='TEXTAREA'||t==='INPUT';}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a))return '0';a.focus();if(a.isContentEditable){a.textContent=v;}else{var p=a.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;var d=Object.getOwnPropertyDescriptor(p,'value');if(d&&d.set)d.set.call(a,v);else a.value=v;}a.dispatchEvent(new InputEvent('input',{bubbles:true,data:v}));a.dispatchEvent(new Event('change',{bubbles:true}));var ko={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true};a.dispatchEvent(new KeyboardEvent('keydown',ko));a.dispatchEvent(new KeyboardEvent('keypress',ko));a.dispatchEvent(new KeyboardEvent('keyup',ko));if(a.form){if(a.form.requestSubmit)a.form.requestSubmit();else a.form.submit();}return '1';})(" + q + ")";
        web.evaluateJavascript(js, res -> {
            if ("\"1\"".equals(res)) { web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); }
            else if (!trimmed.isEmpty()) web.loadUrl(resolveSearchOrUrl(trimmed));
        });
    }
    private void injectFocusHook() {
        web.evaluateJavascript("(function(){if(window.__amniHooked)return;window.__amniHooked=true;function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();if(t==='TEXTAREA')return !e.disabled&&!e.readOnly;if(t!=='INPUT'||e.disabled||e.readOnly)return false;var k=(e.type||'text').toLowerCase();return ['button','submit','reset','checkbox','radio','range','file','hidden','image','color'].indexOf(k)<0;}function notify(ev){var t=ev.target;if(ed(t)){window.__amniEl=t;if(window.AmniWebInput)window.AmniWebInput.onEditableFocus(t.isContentEditable?(t.textContent||''):(t.value||''));}}document.addEventListener('focusin',notify,true);document.addEventListener('click',notify,true);})()", null);
    }
    private int dp(int v) { return Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    private LinearLayout.LayoutParams chipLp() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); p.leftMargin = dp(3); p.rightMargin = dp(3); return p; }
    private GradientDrawable pillBg(int fill, int stroke) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(9)); g.setColor(fill); g.setStroke(dp(1), stroke); return g; }
    private void configurePill(TextView v, String label, Runnable onClick) {
        v.setText(label); v.setSingleLine(true); v.setGravity(Gravity.CENTER); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); v.setPadding(dp(9), dp(5), dp(9), dp(5)); v.setOnClickListener(x -> onClick.run());
    }
    @SuppressLint({ "SetJavaScriptEnabled", "ClickableViewAccessibility" })
    private WebView buildWebView() {
        WebView w = new WebView(getContext());
        w.setFocusable(true); w.setFocusableInTouchMode(true);
        WebSettings ws = w.getSettings();
        rawDefaultUa = ws.getUserAgentString();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setDatabaseEnabled(true); ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(true); ws.setSupportMultipleWindows(true); ws.setUseWideViewPort(true); ws.setLoadWithOverviewMode(true);
        ws.setSupportZoom(true); ws.setBuiltInZoomControls(false); ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        ws.setUserAgentString(WebLoginActivity.cleanChromeUserAgent(rawDefaultUa));
        w.addJavascriptInterface(new WebInputBridge(), "AmniWebInput");
        w.setOnTouchListener((v, ev) -> { if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && !v.hasFocus()) v.requestFocus(); return false; });
        try { CookieManager cm = CookieManager.getInstance(); cm.setAcceptCookie(true); cm.setAcceptThirdPartyCookies(w, true); } catch (Throwable ignored) {}
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request != null ? request.getUrl() : null;
                if (u == null) return false;
                String sch = u.getScheme() != null ? u.getScheme().toLowerCase() : "";
                return !("http".equals(sch) || "https".equals(sch));
            }
            @Override public void onPageCommitVisible(WebView view, String url) { injectFocusHook(); }
            @Override public void onPageFinished(WebView view, String url) { injectFocusHook(); try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {} }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) { drmText.setText(currentEntry.label + " could not load in-panel. Tap NATIVE L1 or SIGN IN."); drmBanner.setVisibility(View.VISIBLE); }
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView tmp = new WebView(getContext());
                tmp.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        Uri u = req != null ? req.getUrl() : null;
                        if (u != null && ("http".equals(u.getScheme()) || "https".equals(u.getScheme()))) view.loadUrl(u.toString());
                        tmp.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport tr = (WebView.WebViewTransport) resultMsg.obj;
                tr.setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest r) {
                if (r == null) return;
                mainHandler.post(() -> {
                    List<String> allowed = new ArrayList<>();
                    for (String res : r.getResources()) if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(res) || PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res) || PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) allowed.add(res);
                    try { if (!allowed.isEmpty()) r.grant(allowed.toArray(new String[0])); else r.deny(); } catch (Throwable ignored) {}
                });
            }
            @Override public boolean onConsoleMessage(ConsoleMessage cm) {
                if (cm != null && cm.message() != null) {
                    String msg = cm.message(), low = msg.toLowerCase();
                    if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR || low.contains("widevine") || low.contains("m7701") || low.contains("m7353") || low.contains("mediakeys")) {
                        Log.w("Amni.Web", "[" + currentEntry.id + "] " + msg);
                        if (currentEntry.drmStrict && (low.contains("m7701") || low.contains("m7353") || low.contains("e100") || low.contains("widevine") || low.contains("notsupportederror") || low.contains("mediakeys") || low.contains("resource_busy"))) {
                            mainHandler.post(() -> {
                                drmText.setText(currentEntry.label + (carMode ? " blocked WebView EME - plug USB-C/HDMI or tap NATIVE L1" : " blocked WebView EME - tap NATIVE L1 for hardware Widevine L1"));
                                drmBanner.setVisibility(View.VISIBLE);
                            });
                        }
                    }
                }
                return super.onConsoleMessage(cm);
            }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (view == null) return;
                hideCustomView(); customView = view; customCallback = callback;
                fullscreenSlot.removeAllViews(); fullscreenSlot.addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
                fullscreenSlot.setVisibility(View.VISIBLE); fullscreenSlot.bringToFront();
            }
            @Override public void onHideCustomView() { hideCustomView(); }
        });
        return w;
    }
    private void hideCustomView() {
        if (customView != null) { fullscreenSlot.removeView(customView); customView = null; }
        if (customCallback != null) { customCallback.onCustomViewHidden(); customCallback = null; }
        fullscreenSlot.setVisibility(View.GONE);
    }
    private void applyUserAgent() {
        web.getSettings().setUserAgentString(desktopMode ? WebLoginActivity.desktopUserAgent(rawDefaultUa) : WebLoginActivity.cleanChromeUserAgent(rawDefaultUa));
        modeBtn.setText(desktopMode ? "DESKTOP" : "MOBILE");
    }
    private void toggleDesktopMode() { desktopMode = !desktopMode; applyUserAgent(); stylePills(); web.reload(); }
    private void openNativeL1App() {
        String pkg = (fallbackPkg != null && !fallbackPkg.trim().isEmpty()) ? fallbackPkg : currentEntry.findInstalledPackage(getContext());
        if (pkg != null && PhysicalDisplayHost.launchNativeL1(getContext(), pkg)) return;
        try { getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(web.getUrl() != null ? web.getUrl() : currentEntry.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {}
    }
    public void openEntry(WebAppEntry entry, String sourcePkg) {
        try { web.stopLoading(); } catch (Throwable ignored) {}
        currentEntry = entry; fallbackPkg = sourcePkg; desktopMode = entry.desktop; applyUserAgent();
        boolean extHdcp = PhysicalDisplayHost.isPhysicalExternalConnected();
        String instPkg = (sourcePkg != null && !sourcePkg.trim().isEmpty()) ? sourcePkg : entry.findInstalledPackage(getContext());
        phoneFallbackBtn.setText(extHdcp ? "HDMI L1 APP" : instPkg != null ? "NATIVE L1" : "BROWSER");
        if (entry.drmStrict || BuildConfig.NON_SCREENSHARE_DRM) {
            String badge = CarDrmProbe.badgeText(false, BuildConfig.NON_SCREENSHARE_DRM);
            drmText.setText(entry.label + " - " + badge + (instPkg != null ? " - Tap NATIVE L1 for full HD" : ""));
            drmBanner.setVisibility(View.VISIBLE);
        } else drmBanner.setVisibility(View.GONE);
        stylePills(); web.requestFocus(); web.loadUrl(entry.url);
    }
    public void reloadCookies() { try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {} web.reload(); }
    public void applyStyle(AmniPalette palette, Typeface typeface) {
        pal = palette; tf = typeface;
        setBackgroundColor(pal.bg); topBar.setBackgroundColor(pal.panel); drmBanner.setBackgroundColor(pal.panel2);
        drmText.setTextColor(pal.ink); drmText.setTypeface(tf);
        stylePills();
    }
    private void stylePills() {
        for (TextView v : new TextView[] { backBtn, fwdBtn, typeBtn, reloadBtn, drmDismissBtn }) { v.setTypeface(tf); v.setTextColor(pal.ink); v.setBackground(pillBg(pal.panel2, pal.line)); }
        for (TextView v : new TextView[] { searchBtn, signInBtn, phoneFallbackBtn }) { v.setTypeface(tf); v.setTextColor(pal.onAcc); v.setBackground(pillBg(pal.acc, pal.acc)); }
        modeBtn.setTypeface(tf); modeBtn.setTextColor(desktopMode ? pal.onAcc : pal.ink); modeBtn.setBackground(pillBg(desktopMode ? pal.acc : pal.panel2, desktopMode ? pal.acc : pal.line));
        for (Map.Entry<String, TextView> e : serviceChips.entrySet()) {
            boolean sel = e.getKey().equals(currentEntry.id);
            TextView v = e.getValue();
            v.setTypeface(tf); v.setTextColor(sel ? pal.onAcc : pal.ink); v.setBackground(pillBg(sel ? pal.acc : pal.panel2, sel ? pal.acc : pal.line));
        }
    }
    public void pauseWeb() { try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {} try { web.onPause(); } catch (Throwable ignored) {} }
    public void releaseMedia() {
        hideCustomView();
        try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {}
        try { web.evaluateJavascript("(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].pause();m[i].removeAttribute('src');m[i].load();}catch(e){}}})()", null); } catch (Throwable ignored) {}
        try { web.stopLoading(); web.loadUrl("about:blank"); web.onPause(); } catch (Throwable ignored) {}
    }
    public void resumeWeb() { try { web.onResume(); } catch (Throwable ignored) {} }
    public void goBack() { if (web.canGoBack()) web.goBack(); }
    public void destroyWeb() {
        hideCustomView();
        try { CookieManager.getInstance().flush(); } catch (Throwable ignored) {}
        try { web.stopLoading(); web.loadUrl("about:blank"); web.onPause(); } catch (Throwable ignored) {}
        try { mainCol.removeView(web); } catch (Throwable ignored) {}
        try { web.destroy(); } catch (Throwable ignored) {}
    }
}
