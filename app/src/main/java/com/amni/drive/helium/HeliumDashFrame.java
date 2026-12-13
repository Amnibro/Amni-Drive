package com.amni.drive.helium;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.DriveController;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEmbed;
import com.amni.drive.launcher.MapEmbedDensity;
import com.amni.drive.map.HeliumMapView;
import com.amni.drive.ui.AmniMapStudio;
import com.amni.drive.ui.AmniPalette;
import com.amni.drive.ui.AmniPreset;
import com.amni.drive.ui.AppFont;
import com.amni.drive.ui.DashChoices;
import com.amni.drive.ui.WebLoginActivity;
import com.amni.drive.voice.VoiceSearch;
import com.amni.drive.wire.CarSession;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
public final class HeliumDashFrame extends FrameLayout {
    private enum KbTarget { MAP, TILE, WEB_TYPE, WEB_SEARCH }
    static void applyPodOutline(View view, String shape) {
        float d = view.getResources().getDisplayMetrics().density;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline outline) {
                int w = v.getWidth(), h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                if ("circle".equals(shape)) outline.setOval(0, 0, w, h);
                else if ("capsule".equals(shape)) outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.28f);
                else outline.setRoundRect(0, 0, w, h, 20f * d);
            }
        });
        view.setClipToOutline(true);
        view.invalidateOutline();
    }
    public static final class AppTileView extends TextureView implements TextureView.SurfaceTextureListener {
        private final String slotName;
        private final boolean navDpi;
        private Surface curSurface;
        private int curW, curH, lastDpi;
        private String curShape = "rect";
        public BiPredicate<Float, Float> passThroughHit;
        public AppTileView(Context context, String slotName, boolean navDpi) {
            super(context);
            this.slotName = slotName; this.navDpi = navDpi;
            setOpaque(false); setSurfaceTextureListener(this); setVisibility(GONE);
            setTag("helium_app_" + slotName); setContentDescription("App window " + slotName);
            applyPodOutline(this, curShape);
        }
        private int computeDpi(int w, int h) { return navDpi ? Math.max(140, Math.min(320, MapEmbedDensity.dpi(w, h, 220))) : CarApps.phoneDpi(w, h); }
        public void setShape(String shape) { if (!shape.equals(curShape)) { curShape = shape; applyPodOutline(this, shape); } }
        public void updateArea() {
            if (getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0) { CarApps.area(slotName, null); return; }
            int[] loc = new int[2]; getLocationInWindow(loc);
            CarApps.area(slotName, new int[] { loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight() });
        }
        public void rebindSurface() {
            if (getVisibility() == VISIBLE && curSurface != null && curSurface.isValid() && curW > 0 && curH > 0) {
                if (lastDpi <= 0) lastDpi = computeDpi(curW, curH);
                CarApps.surface(getContext(), slotName, curSurface, curW, curH, lastDpi);
                updateArea();
            }
        }
        private void pushSurface(SurfaceTexture st, int w, int h) {
            st.setDefaultBufferSize(w, h);
            Surface old = curSurface, s = new Surface(st);
            curSurface = s; curW = w; curH = h; lastDpi = computeDpi(w, h);
            if (getVisibility() == VISIBLE) CarApps.surface(getContext(), slotName, s, w, h, lastDpi);
            if (old != null && old != s) { try { old.release(); } catch (Throwable ignored) {} }
            updateArea();
        }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (changedView != this) return;
            if (visibility != VISIBLE) CarApps.area(slotName, null); else rebindSurface();
        }
        @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { if (width > 0 && height > 0) pushSurface(surface, width, height); }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            if (width <= 0 || height <= 0) return;
            surface.setDefaultBufferSize(width, height);
            if (curSurface != null && curSurface.isValid()) {
                curW = width; curH = height; lastDpi = computeDpi(width, height);
                if (getVisibility() == VISIBLE) CarApps.surface(getContext(), slotName, curSurface, width, height, lastDpi);
                updateArea();
            } else pushSurface(surface, width, height);
        }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
            CarApps.surface(getContext(), slotName, null, 0, 0, 0); CarApps.area(slotName, null);
            if (curSurface != null) { try { curSurface.release(); } catch (Throwable ignored) {} curSurface = null; }
            return true;
        }
        @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) { super.onLayout(changed, left, top, right, bottom); if (changed) invalidateOutline(); updateArea(); }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!CarApps.attached(slotName)) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if ("circle".equals(curShape)) {
                    float rx = getWidth() * 0.5f, ry = getHeight() * 0.5f, dx = event.getX() - rx, dy = event.getY() - ry, r = Math.min(rx, ry);
                    if (dx * dx + dy * dy > r * r) return false;
                }
                if (passThroughHit != null && passThroughHit.test(getLeft() + event.getX(), getTop() + event.getY())) return false;
            }
            CarApps.touchIn(slotName, event);
            return true;
        }
    }
    public static final class AmniMapSurfaceView extends TextureView implements TextureView.SurfaceTextureListener {
        private final boolean localPhone;
        private Surface curSurface;
        private int curW, curH, lastDpi;
        private String curShape = "rect";
        private boolean lastLight = false;
        public BiPredicate<Float, Float> passThroughHit;
        public AmniMapSurfaceView(Context context, boolean localPhone) {
            super(context);
            this.localPhone = localPhone;
            setOpaque(false); setSurfaceTextureListener(this); applyPodOutline(this, curShape);
        }
        public void setShape(String shape, boolean isLight) { lastLight = isLight; if (!shape.equals(curShape)) { curShape = shape; applyPodOutline(this, shape); } }
        public void updateArea() {
            if (getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0) { if (!localPhone) CarEmbed.area(null); return; }
            if (!localPhone) { int[] loc = new int[2]; getLocationInWindow(loc); CarEmbed.area(new int[] { loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight() }); }
        }
        private void pushSurface(SurfaceTexture st, int w, int h) {
            st.setDefaultBufferSize(w, h);
            Surface old = curSurface, s = new Surface(st);
            curSurface = s; curW = w; curH = h; lastDpi = MapEmbedDensity.dpi(w, h, getResources().getDisplayMetrics().densityDpi);
            if (!localPhone || (getWindowVisibility() == VISIBLE && getVisibility() == VISIBLE)) {
                CarEmbed.attach(getContext(), CarEmbed.MAP_PKG); CarEmbed.surface(s, w, h, lastDpi, localPhone); AmniMapStudio.syncHostTheme(getContext(), lastLight, curShape, null);
            }
            if (old != null && old != s) { try { old.release(); } catch (Throwable ignored) {} }
            updateArea();
        }
        private void reattachIfVisible() {
            if (curSurface != null && curSurface.isValid() && curW > 0 && curH > 0) {
                CarEmbed.attach(getContext(), CarEmbed.MAP_PKG); CarEmbed.surface(curSurface, curW, curH, Math.max(160, lastDpi), true); AmniMapStudio.syncHostTheme(getContext(), lastLight, curShape, null);
            }
        }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (!localPhone || changedView != this) return;
            if (visibility != VISIBLE) CarEmbed.release(curSurface); else if (getWindowVisibility() == VISIBLE) reattachIfVisible();
        }
        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (!localPhone) return;
            if (visibility != VISIBLE) CarEmbed.release(curSurface); else if (getVisibility() == VISIBLE) reattachIfVisible();
        }
        public void reattach() { CarEmbed.reattach(getContext(), CarEmbed.MAP_PKG); if (curSurface != null && curSurface.isValid() && curW > 0 && curH > 0) CarEmbed.surface(curSurface, curW, curH, Math.max(160, lastDpi), localPhone); }
        @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { if (width > 0 && height > 0) pushSurface(surface, width, height); }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            if (width <= 0 || height <= 0) return;
            surface.setDefaultBufferSize(width, height);
            if (curSurface != null && curSurface.isValid()) {
                curW = width; curH = height; lastDpi = MapEmbedDensity.dpi(width, height, getResources().getDisplayMetrics().densityDpi);
                if (!localPhone || (getWindowVisibility() == VISIBLE && getVisibility() == VISIBLE)) { CarEmbed.surface(curSurface, width, height, lastDpi, localPhone); AmniMapStudio.syncHostTheme(getContext(), lastLight, curShape, null); }
                updateArea();
            } else pushSurface(surface, width, height);
        }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
            if (curSurface != null) { CarEmbed.release(curSurface); try { curSurface.release(); } catch (Throwable ignored) {} curSurface = null; }
            if (!localPhone) CarEmbed.area(null);
            return true;
        }
        @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) { super.onLayout(changed, left, top, right, bottom); if (changed) invalidateOutline(); updateArea(); }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if ("circle".equals(curShape)) {
                    float rx = getWidth() * 0.5f, ry = getHeight() * 0.5f, dx = event.getX() - rx, dy = event.getY() - ry, r = Math.min(rx, ry);
                    if (dx * dx + dy * dy > r * r) return false;
                }
                if (passThroughHit != null && passThroughHit.test(getLeft() + event.getX(), getTop() + event.getY())) return false;
            }
            if (localPhone) { CarEmbed.touch(event, 0f, 0f, getWidth(), getHeight()); return true; }
            return super.onTouchEvent(event);
        }
    }
    public static final class CarKeyboardView extends LinearLayout {
        private final TextView previewView;
        private final StringBuilder buf = new StringBuilder();
        private final List<TextView> keyViews = new ArrayList<>();
        public CarKeyboardView(Context context, Consumer<String> onChar, Runnable onBack, Runnable onClear, Runnable onGo, Runnable onVoice, Runnable onClose) {
            super(context);
            setOrientation(VERTICAL); setBackgroundColor(0xEE0B0E14);
            int pad = dp(8); setPadding(pad, pad, pad, pad);
            LinearLayout top = new LinearLayout(context); top.setOrientation(HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
            previewView = new TextView(context);
            previewView.setTextColor(Color.WHITE); previewView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); previewView.setTypeface(Typeface.MONOSPACE);
            previewView.setHint("Type or tap VOICE..."); previewView.setHintTextColor(0xFF8899AA); previewView.setPadding(dp(10), dp(6), dp(10), dp(6));
            previewView.setBackground(pillBg(0xFF1A202C, 0xFF3A4556));
            top.addView(previewView, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            top.addView(keyBtn("VOICE", 0xFF00C982, 0xFF05070A, onVoice), btnParams(dp(72)));
            top.addView(keyBtn("CLR", 0xFF283140, Color.WHITE, () -> { buf.setLength(0); previewView.setText(""); onClear.run(); }), btnParams(dp(56)));
            top.addView(keyBtn("X", 0xFF4A2028, Color.WHITE, onClose), btnParams(dp(48)));
            addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            for (String row : new String[] { "1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM" }) {
                LinearLayout rl = new LinearLayout(context); rl.setOrientation(HORIZONTAL); rl.setGravity(Gravity.CENTER);
                for (int i = 0; i < row.length(); i++) {
                    String s = String.valueOf(row.charAt(i));
                    LayoutParams lp = new LayoutParams(0, dp(42), 1f); lp.setMargins(dp(2), dp(3), dp(2), dp(2));
                    rl.addView(keyBtn(s, 0xFF1F2633, Color.WHITE, () -> { String l = s.toLowerCase(); buf.append(l); previewView.setText(buf.toString()); onChar.accept(l); }), lp);
                }
                addView(rl, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
            LinearLayout bot = new LinearLayout(context); bot.setOrientation(HORIZONTAL); bot.setGravity(Gravity.CENTER);
            LayoutParams lp1 = new LayoutParams(0, dp(44), 0.55f); lp1.setMargins(dp(2), dp(4), dp(2), 0);
            LayoutParams lp2 = new LayoutParams(0, dp(44), 0.55f); lp2.setMargins(dp(2), dp(4), dp(2), 0);
            LayoutParams lp3 = new LayoutParams(0, dp(44), 2.1f); lp3.setMargins(dp(3), dp(4), dp(3), 0);
            LayoutParams lp4 = new LayoutParams(0, dp(44), 1.1f); lp4.setMargins(dp(3), dp(4), dp(3), 0);
            LayoutParams lp5 = new LayoutParams(0, dp(44), 1.2f); lp5.setMargins(dp(3), dp(4), dp(3), 0);
            bot.addView(keyBtn("@", 0xFF1F2633, Color.WHITE, () -> { buf.append('@'); previewView.setText(buf.toString()); onChar.accept("@"); }), lp1);
            bot.addView(keyBtn(".", 0xFF1F2633, Color.WHITE, () -> { buf.append('.'); previewView.setText(buf.toString()); onChar.accept("."); }), lp2);
            bot.addView(keyBtn("SPACE", 0xFF1F2633, Color.WHITE, () -> { buf.append(' '); previewView.setText(buf.toString()); onChar.accept(" "); }), lp3);
            bot.addView(keyBtn("BKSP", 0xFF2C3646, Color.WHITE, () -> { if (buf.length() > 0) buf.setLength(buf.length() - 1); previewView.setText(buf.toString()); onBack.run(); }), lp4);
            bot.addView(keyBtn("GO", 0xFF00FF9D, 0xFF05070A, onGo), lp5);
            addView(bot, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        public void resetText(String t, String hintText) { buf.setLength(0); buf.append(t); previewView.setHint(hintText); previewView.setText(buf.toString()); }
        public String currentText() { return buf.toString(); }
        public void applyTypeface(Typeface tf) { previewView.setTypeface(tf); for (TextView k : keyViews) k.setTypeface(tf); }
        private TextView keyBtn(String lbl, int bg, int fg, Runnable act) {
            TextView tv = new TextView(getContext());
            tv.setText(lbl); tv.setTextColor(fg); tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setGravity(Gravity.CENTER); tv.setBackground(pillBg(bg, 0xFF3A4556)); tv.setOnClickListener(v -> act.run());
            keyViews.add(tv); return tv;
        }
        private LayoutParams btnParams(int w) { LayoutParams lp = new LayoutParams(w, dp(38)); lp.setMarginStart(dp(6)); return lp; }
        private GradientDrawable pillBg(int fill, int stroke) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(8)); g.setColor(fill); g.setStroke(dp(1), stroke); return g; }
        private int dp(int v) { return Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    }
    public final HeliumDriveView dash;
    private final boolean carMode;
    private final AmniDriveApp app;
    private final List<Runnable> unsubs = new ArrayList<>();
    private AmniMapSurfaceView amniMapView;
    private HeliumMapView fallbackMapView;
    private AppTileView navTileView, mediaTileView, tileView;
    private CarWebPanelView webPanelView;
    private CarKeyboardView keyboardView;
    private TextView focusDockPill;
    private KbTarget kbTarget = KbTarget.MAP;
    private boolean mapInstalled, webModeActive = false;
    private long lastKbPulse, lastVoicePulse, lastGmapsPulse, lastCookiePulse;
    private AppFont currentFont = AppFont.ATKINSON_BOLD;
    private AmniPalette currentPalette = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
    private Boolean lastLightBars;
    private HeliumDriveView.LayoutSnapshot lastOverlaySnap;
    public HeliumDashFrame(Context context, DriveController controller, boolean forceTutorial, boolean carMode, int surfaceDisplayId) { this(context, controller, forceTutorial, carMode, surfaceDisplayId, -1); }
    public HeliumDashFrame(Context context, DriveController controller, boolean forceTutorial, boolean carMode, int surfaceDisplayId, int startSettingsTab) {
        super(context);
        this.carMode = carMode;
        this.app = (AmniDriveApp) context.getApplicationContext();
        this.dash = new HeliumDriveView(context, controller, forceTutorial, carMode, surfaceDisplayId, startSettingsTab);
        try { context.getPackageManager().getPackageInfo(CarEmbed.MAP_PKG, 0); mapInstalled = true; } catch (Throwable ignored) { mapInstalled = false; }
        addView(dash, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        dash.onLayoutSnapshot = snap -> { lastOverlaySnap = snap; syncOverlays(snap); };
        dash.onTileOpen = entry -> {
            webModeActive = false; hideKeyboard();
            if (webPanelView != null) { webPanelView.pauseWeb(); webPanelView.setVisibility(View.GONE); }
            if (mediaTileView != null) { mediaTileView.setVisibility(View.GONE); CarApps.area(CarApps.MEDIA, null); }
            CarApps.close(CarApps.MEDIA);
            AppTileView tv = ensureTileView(); tv.setShape("rect"); tv.setVisibility(View.VISIBLE); tv.rebindSurface();
            CarApps.open(context, CarApps.TILE, entry.packageName);
        };
        dash.onWebOpen = (entry, sourcePkg) -> {
            webModeActive = true; hideKeyboard();
            if (tileView != null) { tileView.setVisibility(View.GONE); CarApps.area(CarApps.TILE, null); }
            CarWebPanelView wv = ensureWebPanelView(); wv.applyStyle(currentPalette, AppFont.typefaceFor(context, currentFont));
            wv.openEntry(entry, sourcePkg); wv.resumeWeb(); wv.setVisibility(View.VISIBLE);
        };
        dash.onNavFocus = () -> {
            webModeActive = false; hideKeyboard();
            if (webPanelView != null) { webPanelView.pauseWeb(); webPanelView.setVisibility(View.GONE); }
            if (tileView != null) { tileView.setVisibility(View.GONE); CarApps.area(CarApps.TILE, null); }
            CarApps.close(CarApps.TILE);
            if (CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(context)) && amniMapView != null) amniMapView.reattach();
            if (lastOverlaySnap != null) syncOverlays(lastOverlaySnap);
        };
        dash.onTileBack = () -> { if (webModeActive && webPanelView != null) webPanelView.goBack(); else CarApps.sendKeyCode(CarApps.TILE, KeyEvent.KEYCODE_BACK); };
        dash.onTileKeyboard = () -> {
            if (webModeActive) showKeyboard(KbTarget.WEB_TYPE, "", "Type into page...");
            else { CarApps.lastEditorSlot = CarApps.TILE; showKeyboard(KbTarget.TILE, "", "Type into app..."); }
        };
    }
    private View ensureMapView() {
        boolean useAmniMap = mapInstalled && (carMode || !Boolean.TRUE.equals(CarEmbed.carMap.get()));
        if (useAmniMap) {
            if (fallbackMapView != null) fallbackMapView.setVisibility(View.GONE);
            if (amniMapView == null) { amniMapView = new AmniMapSurfaceView(getContext(), !carMode); amniMapView.passThroughHit = dash::hasUiButtonAt; addView(amniMapView, new LayoutParams(0, 0)); }
            return amniMapView;
        }
        if (amniMapView != null) amniMapView.setVisibility(View.GONE);
        if (fallbackMapView == null) { fallbackMapView = new HeliumMapView(getContext(), app.tileStore); fallbackMapView.passThroughHit = dash::hasUiButtonAt; addView(fallbackMapView, new LayoutParams(0, 0)); }
        return fallbackMapView;
    }
    private AppTileView ensureNavTileView() { if (navTileView == null) { navTileView = new AppTileView(getContext(), CarApps.NAV, true); navTileView.passThroughHit = dash::hasUiButtonAt; addView(navTileView, new LayoutParams(0, 0)); } return navTileView; }
    private AppTileView ensureMediaTileView() { if (mediaTileView == null) { mediaTileView = new AppTileView(getContext(), CarApps.MEDIA, false); mediaTileView.passThroughHit = dash::hasUiButtonAt; addView(mediaTileView, new LayoutParams(0, 0)); } return mediaTileView; }
    private AppTileView ensureTileView() { if (tileView == null) { tileView = new AppTileView(getContext(), CarApps.TILE, false); tileView.passThroughHit = dash::hasUiButtonAt; addView(tileView, new LayoutParams(0, 0)); } return tileView; }
    private CarWebPanelView ensureWebPanelView() {
        if (webPanelView == null) {
            webPanelView = new CarWebPanelView(getContext(), carMode);
            webPanelView.onRequestKeyboard = (s, init, hint) -> showKeyboard(s ? KbTarget.WEB_SEARCH : KbTarget.WEB_TYPE, init, hint);
            addView(webPanelView, new LayoutParams(0, 0));
        }
        return webPanelView;
    }
    private void showKeyboard(KbTarget target, String initial, String hintText) {
        kbTarget = target;
        if (keyboardView == null) {
            keyboardView = new CarKeyboardView(getContext(), s -> {
                String cur = keyboardView != null ? keyboardView.currentText() : "";
                if (kbTarget == KbTarget.TILE) CarApps.sendText(CarApps.lastEditorSlot, s);
                else if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.setInputText(cur);
                else if (kbTarget == KbTarget.MAP && CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(getContext()))) CarEmbed.sendQuery(cur, false, false);
            }, () -> {
                String cur = keyboardView != null ? keyboardView.currentText() : "";
                if (kbTarget == KbTarget.TILE) CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_DEL);
                else if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.setInputText(cur);
                else if (kbTarget == KbTarget.MAP && CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(getContext()))) CarEmbed.sendQuery(cur, false, false);
            }, () -> {
                if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.clearInput();
                else if (kbTarget == KbTarget.MAP && CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(getContext()))) CarEmbed.sendQuery("", false, false);
            }, () -> {
                String cur = keyboardView != null ? keyboardView.currentText() : "";
                if (kbTarget == KbTarget.TILE) CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_ENTER);
                else if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.submitOrSearch(cur, false);
                else if (kbTarget == KbTarget.WEB_SEARCH && webPanelView != null) webPanelView.submitOrSearch(cur, true);
                else if (kbTarget == KbTarget.MAP) {
                    String cm = DashChoices.resolveMapPkg(getContext());
                    if (CarEmbed.MAP_PKG.equals(cm)) CarEmbed.sendQuery(cur, true, false);
                    else if (!cur.trim().isEmpty()) CarApps.openGeoQuery(getContext(), CarApps.NAV, cm, cur, false);
                }
                hideKeyboard();
            }, () -> {
                KbTarget mode = kbTarget; hideKeyboard();
                if (mode == KbTarget.WEB_SEARCH || mode == KbTarget.WEB_TYPE) VoiceSearch.listen(getContext(), s -> {}, spoken -> {
                    String q = spoken == null ? "" : spoken.trim();
                    if (!q.isEmpty() && webPanelView != null) webPanelView.submitOrSearch(q, mode == KbTarget.WEB_SEARCH);
                });
                else dash.triggerVoiceSearch();
            }, this::hideKeyboard);
            addView(keyboardView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        }
        keyboardView.applyTypeface(AppFont.typefaceFor(getContext(), currentFont));
        keyboardView.resetText(initial, hintText);
        keyboardView.setVisibility(View.VISIBLE);
        keyboardView.bringToFront();
        CarEmbed.tileKeyboardBlocking = true;
    }
    private void hideKeyboard() { if (keyboardView != null) keyboardView.setVisibility(View.GONE); CarEmbed.tileKeyboardBlocking = false; }
    private void place(View v, Rect r) {
        LayoutParams lp = v.getLayoutParams() instanceof LayoutParams ? (LayoutParams) v.getLayoutParams() : new LayoutParams(r.width(), r.height());
        if (lp.width != r.width() || lp.height != r.height() || lp.leftMargin != r.left || lp.topMargin != r.top) {
            lp.width = r.width(); lp.height = r.height(); lp.leftMargin = r.left; lp.topMargin = r.top; v.setLayoutParams(lp);
        }
        if (v.getVisibility() != View.VISIBLE) v.setVisibility(View.VISIBLE);
    }
    @SuppressWarnings("deprecation")
    private void setLightSystemBars(boolean light) {
        if (!(getContext() instanceof Activity)) return;
        Window win = ((Activity) getContext()).getWindow();
        if (win == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = win.getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            int f = win.getDecorView().getSystemUiVisibility();
            int bits = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            win.getDecorView().setSystemUiVisibility(light ? (f | bits) : (f & ~bits));
        }
    }
    private void syncOverlays(HeliumDriveView.LayoutSnapshot snap) {
        if (lastLightBars == null || lastLightBars != snap.isLight) { lastLightBars = snap.isLight; setLightSystemBars(snap.isLight); }
        if (snap.appFont != currentFont) { currentFont = snap.appFont; if (keyboardView != null) keyboardView.applyTypeface(AppFont.typefaceFor(getContext(), currentFont)); }
        currentPalette = snap.palette;
        if (webPanelView != null) webPanelView.applyStyle(currentPalette, AppFont.typefaceFor(getContext(), currentFont));
        String chosenMapPkg = DashChoices.resolveMapPkg(getContext());
        boolean useThirdPartyNav = !CarEmbed.MAP_PKG.equals(chosenMapPkg);
        boolean allowLive = Boolean.TRUE.equals(CarApps.ready.get()) && (carMode || !Boolean.TRUE.equals(CarSession.live.get()));
        boolean mapRectOk = snap.screen == 0 && snap.mapRect.width() > 40 && snap.mapRect.height() > 40;
        boolean showMap = useThirdPartyNav ? (mapRectOk && allowLive) : mapRectOk;
        if (!useThirdPartyNav && showMap) {
            if (navTileView != null && navTileView.getVisibility() == View.VISIBLE) { navTileView.setVisibility(View.GONE); CarApps.area(CarApps.NAV, null); }
            CarApps.close(CarApps.NAV);
            View mv = ensureMapView(); place(mv, snap.mapRect);
            if (mv instanceof HeliumMapView) {
                applyPodOutline(mv, snap.mapShape);
                HeliumMapView hmv = (HeliumMapView) mv;
                hmv.setBasemap(snap.basemap, snap.isLight); hmv.setAccent(snap.accentArgb); hmv.setLocation(app.tracker.location.get());
            } else if (mv instanceof AmniMapSurfaceView) {
                AmniMapSurfaceView amv = (AmniMapSurfaceView) mv; amv.setShape(snap.mapShape, snap.isLight); amv.updateArea();
            }
        } else if (useThirdPartyNav && showMap) {
            if (amniMapView != null) { amniMapView.setVisibility(View.GONE); if (carMode) CarEmbed.area(null); }
            if (fallbackMapView != null) fallbackMapView.setVisibility(View.GONE);
            AppTileView ntv = ensureNavTileView(); ntv.setShape(snap.mapShape); place(ntv, snap.mapRect); ntv.rebindSurface();
            CarApps.open(getContext(), CarApps.NAV, chosenMapPkg);
        } else {
            if (amniMapView != null) { amniMapView.setVisibility(View.GONE); if (carMode) CarEmbed.area(null); }
            if (fallbackMapView != null) fallbackMapView.setVisibility(View.GONE);
            if (navTileView != null && navTileView.getVisibility() == View.VISIBLE) { navTileView.setVisibility(View.GONE); CarApps.area(CarApps.NAV, null); }
        }
        String liveMediaPkg = dash.resolveDashMediaPkg();
        boolean showMedia = snap.screen == 0 && allowLive && liveMediaPkg != null && snap.mediaRect.width() > 110 && snap.mediaRect.height() > 110;
        if (showMedia) {
            CarApps.close(CarApps.TILE);
            AppTileView mtv = ensureMediaTileView(); mtv.setShape(snap.mediaShape); place(mtv, snap.mediaRect); mtv.rebindSurface();
            CarApps.open(getContext(), CarApps.MEDIA, liveMediaPkg);
        } else {
            if (mediaTileView != null && mediaTileView.getVisibility() == View.VISIBLE) { mediaTileView.setVisibility(View.GONE); CarApps.area(CarApps.MEDIA, null); }
            if (snap.screen == 5) CarApps.close(CarApps.MEDIA);
        }
        dash.setEmbedFlags(HeliumCore.embedMaskForSlots(useThirdPartyNav ? (showMap && CarApps.attached(CarApps.NAV)) : showMap, showMedia && CarApps.attached(CarApps.MEDIA)));
        boolean tileAreaOk = snap.screen == 5 && snap.tileRect.width() > 40 && snap.tileRect.height() > 40;
        if (tileAreaOk && webModeActive) {
            if (tileView != null) { tileView.setVisibility(View.GONE); CarApps.area(CarApps.TILE, null); }
            CarWebPanelView wv = ensureWebPanelView(); place(wv, snap.tileRect); wv.resumeWeb();
        } else {
            if (webPanelView != null && webPanelView.getVisibility() == View.VISIBLE) { webPanelView.pauseWeb(); webPanelView.setVisibility(View.GONE); }
            if (snap.screen != 5) {
                webModeActive = false;
                if (kbTarget != KbTarget.MAP && !(snap.screen == 0 && (showMedia || (useThirdPartyNav && showMap)) && kbTarget == KbTarget.TILE)) hideKeyboard();
            }
            if (tileAreaOk && Boolean.TRUE.equals(CarApps.ready.get())) { AppTileView tv = ensureTileView(); tv.setShape("rect"); place(tv, snap.tileRect); tv.rebindSurface(); }
            else if (tileView != null) { tileView.setVisibility(View.GONE); CarApps.area(CarApps.TILE, null); }
        }
        if (snap.screen == 0 && snap.focusMode) {
            TextView pill = ensureFocusDockPill();
            float d = getResources().getDisplayMetrics().density;
            pill.setTypeface(AppFont.typefaceFor(getContext(), currentFont)); pill.setTextColor(snap.palette.ink);
            GradientDrawable gd = new GradientDrawable(); gd.setShape(GradientDrawable.RECTANGLE); gd.setCornerRadius(20f * d);
            gd.setColor((snap.palette.panel & 0x00FFFFFF) | 0xEB000000); gd.setStroke(Math.max(1, (int) (1.5f * d)), snap.palette.acc);
            pill.setBackground(gd); pill.setVisibility(View.VISIBLE); pill.bringToFront();
        } else if (focusDockPill != null) focusDockPill.setVisibility(View.GONE);
        if (keyboardView != null && keyboardView.getVisibility() == View.VISIBLE) keyboardView.bringToFront();
    }
    private TextView ensureFocusDockPill() {
        if (focusDockPill == null) {
            float d = getResources().getDisplayMetrics().density;
            TextView tv = new TextView(getContext());
            tv.setText("SHOW DOCK"); tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tv.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
            tv.setGravity(Gravity.CENTER); tv.setElevation(16f * d); tv.setOnClickListener(v -> dash.exitFocusMode());
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            lp.topMargin = (int) (38 * d); lp.rightMargin = (int) (27 * d);
            addView(tv, lp); focusDockPill = tv;
        }
        return focusDockPill;
    }
    private void clearUnsubs() { for (Runnable u : unsubs) { try { u.run(); } catch (Throwable ignored) {} } unsubs.clear(); }
    private void resync() { post(() -> { if (lastOverlaySnap != null) syncOverlays(lastOverlaySnap); }); }
    public void startHost() {
        if (carMode) app.tracker.acquire(this);
        dash.startHost();
        clearUnsubs();
        unsubs.add(app.tracker.location.listen(loc -> post(() -> { if (loc != null) { if (mapInstalled) CarEmbed.sendLocation(loc); if (fallbackMapView != null) fallbackMapView.setLocation(loc); } })));
        unsubs.add(WebLoginActivity.syncPulse.listen(ts -> post(() -> { if (ts != null && ts > 0L && ts != lastCookiePulse) { lastCookiePulse = ts; if (webModeActive && webPanelView != null) webPanelView.reloadCookies(); } })));
        lastKbPulse = CarEmbed.kbPulse.get(); lastVoicePulse = CarEmbed.voicePulse.get();
        CarEmbed.GmapsReq g0 = CarEmbed.gmapsPulse.get(); lastGmapsPulse = g0 != null ? g0.at : 0L;
        unsubs.add(CarEmbed.kbPulse.listen(ts -> post(() -> { if (ts != null && ts > 0L && ts != lastKbPulse) { lastKbPulse = ts; if (carMode || !Boolean.TRUE.equals(CarEmbed.carMap.get())) showKeyboard(KbTarget.MAP, "", "Search Amni-Map or tap VOICE..."); } })));
        unsubs.add(CarEmbed.voicePulse.listen(ts -> post(() -> { if (ts != null && ts > 0L && ts != lastVoicePulse) { lastVoicePulse = ts; if (carMode || !Boolean.TRUE.equals(CarEmbed.carMap.get())) dash.triggerVoiceSearch(); } })));
        unsubs.add(CarEmbed.gmapsPulse.listen(req -> post(() -> {
            if (req != null && req.at > 0L && req.at != lastGmapsPulse) {
                lastGmapsPulse = req.at;
                if (carMode || !Boolean.TRUE.equals(CarEmbed.carMap.get())) {
                    boolean gmapsOk = false; try { gmapsOk = getContext().getPackageManager().getLaunchIntentForPackage(DashChoices.GMAPS_PKG) != null; } catch (Throwable ignored) {}
                    String targetPkg = gmapsOk ? DashChoices.GMAPS_PKG : DashChoices.resolveMapPkg(getContext());
                    if (!CarEmbed.MAP_PKG.equals(targetPkg)) DashChoices.setMapPkg(getContext(), targetPkg);
                    CarApps.openGeoQuery(getContext(), CarApps.NAV, !CarEmbed.MAP_PKG.equals(targetPkg) ? targetPkg : DashChoices.GMAPS_PKG, req.query, false);
                    VoiceSearch.postStatus("Searching " + req.query + " in Google Maps", 3800L);
                    resync();
                }
            }
        })));
        unsubs.add(DashChoices.changed.listen(v -> resync()));
        unsubs.add(CarApps.ready.listen(v -> resync()));
        unsubs.add(CarApps.attachedSlots.listen(v -> resync()));
        unsubs.add(dash.activeMediaPkg.listen(v -> resync()));
        unsubs.add(CarSession.live.listen(v -> resync()));
        unsubs.add(CarApps.editor.listen(ed -> post(() -> { if (ed != null && (carMode || !Boolean.TRUE.equals(CarSession.live.get()))) showKeyboard(KbTarget.TILE, "", "Type into app..."); })));
        if (!carMode) unsubs.add(CarEmbed.carMap.listen(v -> resync()));
    }
    public void stopHost() {
        if (carMode) app.tracker.release(this);
        if (webPanelView != null) webPanelView.pauseWeb();
        dash.stopHost();
    }
    public void destroyHost() {
        if (carMode) app.tracker.release(this);
        hideKeyboard(); clearUnsubs();
        if (webPanelView != null) { webPanelView.destroyWeb(); webPanelView = null; }
        if (fallbackMapView != null) fallbackMapView.destroy();
        dash.destroyHost();
    }
}
