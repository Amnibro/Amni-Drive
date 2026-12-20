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
import android.view.SurfaceHolder;
import android.view.SurfaceView;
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
    private enum KbTarget { MAP, TILE, WEB_TYPE, WEB_SEARCH, PHONE_SEARCH, APP_SEARCH }
    static void applyPodOutline(View view, String shape) {
        float d = view.getResources().getDisplayMetrics().density;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline outline) {
                int w = v.getWidth(), h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                if ("circle".equals(shape)) outline.setOval(0, 0, w, h);
                else if ("capsule".equals(shape)) outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.28f);
                else if ("edge".equals(shape)) outline.setRect(0, 0, w, h);
                else outline.setRoundRect(0, 0, w, h, 20f * d);
            }
        });
        view.setClipToOutline(true);
        view.invalidateOutline();
    }
    public static final class AppTileView extends TextureView implements TextureView.SurfaceTextureListener {
        private final String slotName;
        private final boolean navDpi, carOwned;
        private Surface curSurface;
        private int curW, curH, lastDpi;
        private String curShape = "rect";
        public BiPredicate<Float, Float> passThroughHit;
        public AppTileView(Context context, String slotName, boolean navDpi) { this(context, slotName, navDpi, false); }
        public AppTileView(Context context, String slotName, boolean navDpi, boolean carOwned) {
            super(context);
            this.slotName = slotName; this.navDpi = navDpi; this.carOwned = carOwned;
            setOpaque(false); setSurfaceTextureListener(this); setVisibility(GONE);
            setTag("helium_app_" + slotName); setContentDescription("App window " + slotName);
            applyPodOutline(this, curShape);
        }
        public Surface currentSurface() { return curSurface; }
        private int computeDpi(int w, int h) { return navDpi ? Math.max(160, Math.min(360, MapEmbedDensity.dpi(w, h, getResources().getDisplayMetrics().densityDpi))) : CarApps.phoneDpi(w, h); }
        public void setShape(String shape) { if (!shape.equals(curShape)) { curShape = shape; applyPodOutline(this, shape); } }
        public void updateArea() {
            if (getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0) { CarApps.clearArea(slotName, curSurface); return; }
            int[] loc = new int[2]; getLocationInWindow(loc);
            CarApps.area(slotName, new int[] { loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight() }, curSurface);
        }
        public void rebindSurface() {
            if (getVisibility() == VISIBLE && curSurface != null && curSurface.isValid() && curW > 0 && curH > 0) {
                if (lastDpi <= 0) lastDpi = computeDpi(curW, curH);
                CarApps.surface(getContext(), slotName, curSurface, curW, curH, lastDpi, carOwned);
                updateArea();
            }
        }
        private void pushSurface(SurfaceTexture st, int w, int h) {
            st.setDefaultBufferSize(w, h);
            Surface old = curSurface, s = new Surface(st);
            curSurface = s; curW = w; curH = h; lastDpi = computeDpi(w, h);
            if (getVisibility() == VISIBLE) CarApps.surface(getContext(), slotName, s, w, h, lastDpi, carOwned);
            if (old != null && old != s) { CarApps.detachSurface(getContext(), slotName, old); try { old.release(); } catch (Throwable ignored) {} }
            updateArea();
        }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (changedView != this) return;
            if (visibility == VISIBLE) rebindSurface();
            else if (curSurface != null) { CarApps.clearArea(slotName, curSurface); CarApps.detachSurface(getContext(), slotName, curSurface); }
        }
        @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { if (width > 0 && height > 0) pushSurface(surface, width, height); }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            if (width <= 0 || height <= 0) return;
            surface.setDefaultBufferSize(width, height);
            if (curSurface != null && curSurface.isValid()) {
                curW = width; curH = height; lastDpi = computeDpi(width, height);
                if (getVisibility() == VISIBLE) CarApps.surface(getContext(), slotName, curSurface, width, height, lastDpi, carOwned);
                updateArea();
            } else pushSurface(surface, width, height);
        }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
            Surface dead = curSurface;
            curSurface = null;
            CarApps.clearArea(slotName, dead);
            CarApps.detachSurface(getContext(), slotName, dead);
            if (dead != null) { try { dead.release(); } catch (Throwable ignored) {} }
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
    public static final class SecureAppTileView extends SurfaceView implements SurfaceHolder.Callback {
        private final String slotName;
        private final boolean carOwned;
        private Surface curSurface;
        private int curW, curH, lastDpi;
        private String curShape = "rect";
        public BiPredicate<Float, Float> passThroughHit;
        public SecureAppTileView(Context context, String slotName, boolean carOwned) {
            super(context);
            this.slotName = slotName; this.carOwned = carOwned;
            setZOrderMediaOverlay(true);
            setSecure(true);
            getHolder().addCallback(this);
            setVisibility(GONE);
            setTag("helium_secure_app_" + slotName);
            setContentDescription("Secure app window " + slotName);
            if (Build.VERSION.SDK_INT >= 33) applyPodOutline(this, curShape);
        }
        public Surface currentSurface() { return curSurface; }
        public void setShape(String shape) { if (!shape.equals(curShape)) { curShape = shape; if (Build.VERSION.SDK_INT >= 33) applyPodOutline(this, shape); } }
        public void updateArea() {
            if (getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0) { CarApps.clearArea(slotName, curSurface); return; }
            int[] loc = new int[2]; getLocationInWindow(loc);
            CarApps.area(slotName, new int[] { loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight() }, curSurface);
        }
        public void rebindSurface() {
            if (getVisibility() == VISIBLE && curSurface != null && curSurface.isValid() && curW > 0 && curH > 0) {
                if (lastDpi <= 0) lastDpi = CarApps.phoneDpi(curW, curH);
                CarApps.surface(getContext(), slotName, curSurface, curW, curH, lastDpi, carOwned, true);
                updateArea();
            }
        }
        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (changedView != this) return;
            if (visibility == VISIBLE) rebindSurface();
            else if (curSurface != null) { CarApps.clearArea(slotName, curSurface); CarApps.detachSurface(getContext(), slotName, curSurface); }
        }
        @Override public void surfaceCreated(SurfaceHolder holder) {
            curSurface = holder.getSurface();
            if (curW > 0 && curH > 0 && getVisibility() == VISIBLE) rebindSurface();
        }
        @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            if (width <= 0 || height <= 0) return;
            curSurface = holder.getSurface();
            curW = width; curH = height; lastDpi = CarApps.phoneDpi(width, height);
            if (getVisibility() == VISIBLE) CarApps.surface(getContext(), slotName, curSurface, width, height, lastDpi, carOwned, true);
            updateArea();
        }
        @Override public void surfaceDestroyed(SurfaceHolder holder) {
            Surface dead = curSurface;
            curSurface = null;
            CarApps.clearArea(slotName, dead);
            CarApps.detachSurface(getContext(), slotName, dead);
        }
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) { super.onLayout(changed, left, top, right, bottom); if (changed && Build.VERSION.SDK_INT >= 33) invalidateOutline(); updateArea(); }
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
            if (localPhone || CarEmbed.tileKeyboardBlocking) { CarEmbed.touch(event, 0f, 0f, getWidth(), getHeight()); return true; }
            return super.onTouchEvent(event);
        }
    }
    public final HeliumDriveView dash;
    private final boolean carMode;
    private final AmniDriveApp app;
    private final List<Runnable> unsubs = new ArrayList<>();
    private AmniMapSurfaceView amniMapView;
    private HeliumMapView fallbackMapView;
    private AppTileView navTileView, mediaTileView, tileView;
    private SecureAppTileView secureMediaTileView, secureTileView;
    private CarWebPanelView webPanelView;
    private HeliumKeyboardView keyboardView;
    private TextView focusDockPill;
    private KbTarget kbTarget = KbTarget.MAP;
    private boolean mapInstalled, webModeActive = false;
    private long lastKbPulse, lastVoicePulse, lastGmapsPulse, lastCookiePulse;
    private AppFont currentFont = AppFont.ATKINSON_BOLD;
    private AmniPalette currentPalette = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
    private int currentPresetIdx = 0, currentCustomAcc = 0;
    private boolean currentHighContrast = false;
    private float currentFontScale = 1.0f;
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
            if (webPanelView != null) { webPanelView.releaseMedia(); webPanelView.setVisibility(View.GONE); }
            hideTile(mediaTileView, CarApps.MEDIA);
            hideSecureTile(secureMediaTileView, CarApps.MEDIA);
            CarApps.close(CarApps.MEDIA, carMode);
            boolean useSecure = !carMode && Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(entry.packageName));
            if (useSecure) {
                hideTile(tileView, CarApps.TILE);
                SecureAppTileView stv = ensureSecureTileView(); stv.setShape("rect");
                if (lastOverlaySnap != null && lastOverlaySnap.screen == 5 && lastOverlaySnap.tileRect.width() > 40 && lastOverlaySnap.tileRect.height() > 40) {
                    place(stv, adjustForKeyboard(lastOverlaySnap.tileRect));
                    stv.rebindSurface();
                }
            } else {
                hideSecureTile(secureTileView, CarApps.TILE);
                AppTileView tv = ensureTileView(); tv.setShape("rect");
                if (lastOverlaySnap != null && lastOverlaySnap.screen == 5 && lastOverlaySnap.tileRect.width() > 40 && lastOverlaySnap.tileRect.height() > 40) {
                    place(tv, adjustForKeyboard(lastOverlaySnap.tileRect));
                    tv.rebindSurface();
                }
            }
            CarApps.open(context, CarApps.TILE, entry.packageName, carMode);
        };
        dash.onWebOpen = entry -> {
            webModeActive = true; hideKeyboard();
            hideTile(tileView, CarApps.TILE);
            hideSecureTile(secureTileView, CarApps.TILE);
            hideTile(mediaTileView, CarApps.MEDIA);
            hideSecureTile(secureMediaTileView, CarApps.MEDIA);
            CarApps.close(CarApps.MEDIA, carMode);
            CarWebPanelView wv = ensureWebPanelView(); wv.applyStyle(currentPalette, AppFont.typefaceFor(context, currentFont));
            wv.openEntry(entry); wv.resumeWeb(); wv.setVisibility(View.VISIBLE);
        };
        dash.onNavFocus = () -> {
            webModeActive = false; hideKeyboard();
            if (webPanelView != null) { webPanelView.releaseMedia(); webPanelView.setVisibility(View.GONE); }
            hideTile(tileView, CarApps.TILE);
            hideSecureTile(secureTileView, CarApps.TILE);
            CarApps.close(CarApps.TILE, carMode);
            if (CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(context)) && amniMapView != null) amniMapView.reattach();
            if (lastOverlaySnap != null) syncOverlays(lastOverlaySnap);
        };
        dash.onTileBack = () -> { if (webModeActive && webPanelView != null) webPanelView.goBack(); else CarApps.sendKeyCode(CarApps.TILE, KeyEvent.KEYCODE_BACK); };
        dash.onTileKeyboard = () -> {
            if (webModeActive) showKeyboard(KbTarget.WEB_TYPE, "", "Type into page...");
            else { CarApps.lastEditorSlot = CarApps.TILE; showKeyboard(KbTarget.TILE, "", "Type into app..."); }
        };
        dash.onPhoneSearch = () -> showKeyboard(KbTarget.PHONE_SEARCH, "", "Search contacts or recents...");
        dash.onAppSearch = open -> { if (Boolean.TRUE.equals(open)) showKeyboard(KbTarget.APP_SEARCH, dash.currentAppFilter(), "Search all apps..."); else if (kbTarget == KbTarget.APP_SEARCH) hideKeyboard(); };
    }
    private static void hideTile(AppTileView tv, String slot) { if (tv != null) { tv.setVisibility(View.GONE); CarApps.clearArea(slot, tv.currentSurface()); } }
    private static void hideSecureTile(SecureAppTileView tv, String slot) { if (tv != null) { tv.setVisibility(View.GONE); CarApps.clearArea(slot, tv.currentSurface()); } }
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
    private AppTileView ensureNavTileView() { if (navTileView == null) { navTileView = new AppTileView(getContext(), CarApps.NAV, true, carMode); navTileView.passThroughHit = dash::hasUiButtonAt; addView(navTileView, new LayoutParams(0, 0)); } return navTileView; }
    private AppTileView ensureMediaTileView() { if (mediaTileView == null) { mediaTileView = new AppTileView(getContext(), CarApps.MEDIA, false, carMode); mediaTileView.passThroughHit = dash::hasUiButtonAt; addView(mediaTileView, new LayoutParams(0, 0)); } return mediaTileView; }
    private AppTileView ensureTileView() { if (tileView == null) { tileView = new AppTileView(getContext(), CarApps.TILE, false, carMode); tileView.passThroughHit = dash::hasUiButtonAt; addView(tileView, new LayoutParams(0, 0)); } return tileView; }
    private SecureAppTileView ensureSecureMediaTileView() { if (secureMediaTileView == null) { secureMediaTileView = new SecureAppTileView(getContext(), CarApps.MEDIA, carMode); secureMediaTileView.passThroughHit = dash::hasUiButtonAt; addView(secureMediaTileView, new LayoutParams(0, 0)); } return secureMediaTileView; }
    private SecureAppTileView ensureSecureTileView() { if (secureTileView == null) { secureTileView = new SecureAppTileView(getContext(), CarApps.TILE, carMode); secureTileView.passThroughHit = dash::hasUiButtonAt; addView(secureTileView, new LayoutParams(0, 0)); } return secureTileView; }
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
            keyboardView = new HeliumKeyboardView(getContext(), ch -> {
                if (kbTarget == KbTarget.TILE) CarApps.sendText(CarApps.lastEditorSlot, ch);
            }, cur -> {
                if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.setInputText(cur);
                else if (kbTarget == KbTarget.MAP && CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(getContext()))) CarEmbed.sendQuery(cur, false, false);
                else if (kbTarget == KbTarget.PHONE_SEARCH) dash.filterPhoneRows(cur);
                else if (kbTarget == KbTarget.APP_SEARCH) dash.filterApps(cur);
            }, () -> {
                if (kbTarget == KbTarget.TILE) CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_DEL);
            }, () -> {
                if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.clearInput();
                else if (kbTarget == KbTarget.MAP && CarEmbed.MAP_PKG.equals(DashChoices.resolveMapPkg(getContext()))) CarEmbed.sendQuery("", false, false);
                else if (kbTarget == KbTarget.PHONE_SEARCH) dash.filterPhoneRows("");
                else if (kbTarget == KbTarget.APP_SEARCH) dash.filterApps("");
            }, cur -> {
                if (kbTarget == KbTarget.TILE) CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_ENTER);
                else if (kbTarget == KbTarget.WEB_TYPE && webPanelView != null) webPanelView.submitOrSearch(cur, false);
                else if (kbTarget == KbTarget.WEB_SEARCH && webPanelView != null) webPanelView.submitOrSearch(cur, true);
                else if (kbTarget == KbTarget.PHONE_SEARCH) dash.filterPhoneRows(cur);
                else if (kbTarget == KbTarget.APP_SEARCH) dash.filterApps(cur);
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
                else if (mode == KbTarget.APP_SEARCH) VoiceSearch.listen(getContext(), s -> {}, spoken -> {
                    String q = spoken == null ? "" : spoken.trim();
                    if (!q.isEmpty()) dash.filterApps(q);
                });
                else dash.triggerVoiceSearch();
            }, this::hideKeyboard);
            addView(keyboardView, new LayoutParams(LayoutParams.MATCH_PARENT, keyboardView.targetHeightPx(getHeight()), Gravity.BOTTOM));
        }
        int kh = keyboardView.targetHeightPx(getHeight());
        LayoutParams klp = (LayoutParams) keyboardView.getLayoutParams();
        if (klp.height != kh) { klp.height = kh; keyboardView.setLayoutParams(klp); }
        int kMode = target == KbTarget.WEB_TYPE ? 1 : target == KbTarget.TILE ? 2 : 0;
        keyboardView.open(kMode, initial, hintText, currentPresetIdx, currentCustomAcc, currentHighContrast, currentFontScale);
        CarEmbed.tileKeyboardBlocking = true;
        resync();
    }
    private void hideKeyboard() {
        boolean wasOpen = keyboardView != null && keyboardView.isOpen();
        if (keyboardView != null) keyboardView.close();
        CarEmbed.tileKeyboardBlocking = false;
        if (wasOpen) resync();
    }
    private Rect adjustForKeyboard(Rect r) {
        if (keyboardView == null || !keyboardView.isOpen()) return r;
        int kbTop = getHeight() - keyboardView.targetHeightPx(getHeight());
        if (kbTop <= r.top + 80) return r;
        return r.bottom > kbTop ? new Rect(r.left, r.top, r.right, kbTop) : r;
    }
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
    private void hideAllSurfaceOverlays() {
        if (amniMapView != null) { amniMapView.setVisibility(View.GONE); if (carMode) CarEmbed.area(null); }
        if (fallbackMapView != null) fallbackMapView.setVisibility(View.GONE);
        hideTile(navTileView, CarApps.NAV);
        hideTile(mediaTileView, CarApps.MEDIA);
        hideSecureTile(secureMediaTileView, CarApps.MEDIA);
        hideTile(tileView, CarApps.TILE);
        hideSecureTile(secureTileView, CarApps.TILE);
        if (webPanelView != null) webPanelView.setVisibility(View.GONE);
        if (focusDockPill != null) focusDockPill.setVisibility(View.GONE);
    }
    private void syncOverlays(HeliumDriveView.LayoutSnapshot snap) {
        if (lastLightBars == null || lastLightBars != snap.isLight) { lastLightBars = snap.isLight; setLightSystemBars(snap.isLight); }
        currentFont = snap.appFont; currentPalette = snap.palette;
        currentPresetIdx = snap.presetIdx; currentCustomAcc = snap.customAcc; currentHighContrast = snap.highContrast; currentFontScale = snap.fontScale;
        if (keyboardView != null) keyboardView.syncStyle(currentPresetIdx, currentCustomAcc, currentHighContrast, currentFontScale);
        if (webPanelView != null) webPanelView.applyStyle(currentPalette, AppFont.typefaceFor(getContext(), currentFont));
        if (snap.overlayBlocking) {
            hideAllSurfaceOverlays();
            if (keyboardView != null && keyboardView.isOpen()) keyboardView.bringToFront();
            return;
        }
        String chosenMapPkg = DashChoices.resolveMapPkg(getContext());
        boolean useThirdPartyNav = !CarEmbed.MAP_PKG.equals(chosenMapPkg);
        boolean allowLive = Boolean.TRUE.equals(CarApps.ready.get()) && (carMode || !Boolean.TRUE.equals(CarSession.live.get()));
        boolean mapRectOk = snap.screen == 0 && snap.mapRect.width() > 40 && snap.mapRect.height() > 40;
        boolean showMap = useThirdPartyNav ? (mapRectOk && allowLive) : mapRectOk;
        if (!useThirdPartyNav && showMap) {
            if (navTileView != null && navTileView.getVisibility() == View.VISIBLE) hideTile(navTileView, CarApps.NAV);
            if (allowLive) CarApps.close(CarApps.NAV, carMode);
            View mv = ensureMapView(); place(mv, adjustForKeyboard(snap.mapRect));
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
            AppTileView ntv = ensureNavTileView(); ntv.setShape(snap.mapShape); place(ntv, adjustForKeyboard(snap.mapRect)); ntv.rebindSurface();
            CarApps.open(getContext(), CarApps.NAV, chosenMapPkg, carMode);
        } else {
            if (amniMapView != null) { amniMapView.setVisibility(View.GONE); if (carMode) CarEmbed.area(null); }
            if (fallbackMapView != null) fallbackMapView.setVisibility(View.GONE);
            if (navTileView != null && navTileView.getVisibility() == View.VISIBLE) hideTile(navTileView, CarApps.NAV);
        }
        String liveMediaPkg = dash.resolveDashMediaPkg();
        boolean showMedia = snap.screen == 0 && allowLive && liveMediaPkg != null && snap.mediaRect.width() > 110 && snap.mediaRect.height() > 110;
        if (showMedia) {
            CarApps.close(CarApps.TILE, carMode);
            boolean useSecureMedia = !carMode && Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(liveMediaPkg));
            if (useSecureMedia) {
                hideTile(mediaTileView, CarApps.MEDIA);
                SecureAppTileView smv = ensureSecureMediaTileView(); smv.setShape(snap.mediaShape); place(smv, adjustForKeyboard(snap.mediaRect)); smv.rebindSurface();
            } else {
                hideSecureTile(secureMediaTileView, CarApps.MEDIA);
                AppTileView mtv = ensureMediaTileView(); mtv.setShape(snap.mediaShape); place(mtv, adjustForKeyboard(snap.mediaRect)); mtv.rebindSurface();
            }
            CarApps.open(getContext(), CarApps.MEDIA, liveMediaPkg, carMode);
        } else {
            if (mediaTileView != null && mediaTileView.getVisibility() == View.VISIBLE) hideTile(mediaTileView, CarApps.MEDIA);
            if (secureMediaTileView != null && secureMediaTileView.getVisibility() == View.VISIBLE) hideSecureTile(secureMediaTileView, CarApps.MEDIA);
            if (snap.screen == 5 && allowLive) CarApps.close(CarApps.MEDIA, carMode);
        }
        dash.setEmbedFlags(HeliumCore.embedMaskForSlots(useThirdPartyNav ? (showMap && CarApps.attached(CarApps.NAV)) : showMap, showMedia && CarApps.attached(CarApps.MEDIA)));
        boolean tileAreaOk = snap.screen == 5 && snap.tileRect.width() > 40 && snap.tileRect.height() > 40;
        if (tileAreaOk && webModeActive) {
            hideTile(tileView, CarApps.TILE);
            hideSecureTile(secureTileView, CarApps.TILE);
            CarWebPanelView wv = ensureWebPanelView(); place(wv, adjustForKeyboard(snap.tileRect)); wv.resumeWeb();
        } else {
            if (webPanelView != null && webPanelView.getVisibility() == View.VISIBLE) { webPanelView.releaseMedia(); webPanelView.setVisibility(View.GONE); }
            if (snap.screen != 5) {
                webModeActive = false;
                if (kbTarget != KbTarget.MAP && kbTarget != KbTarget.PHONE_SEARCH && !(snap.screen == 1 && kbTarget == KbTarget.APP_SEARCH) && !(snap.screen == 0 && (showMedia || (useThirdPartyNav && showMap)) && kbTarget == KbTarget.TILE)) hideKeyboard();
            }
            if (tileAreaOk && allowLive && dash.currentTilePkg() != null) {
                CarApps.close(CarApps.MEDIA, carMode);
                String tp = dash.currentTilePkg();
                boolean useSecureTile = !carMode && tp != null && Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(tp));
                if (useSecureTile) {
                    hideTile(tileView, CarApps.TILE);
                    SecureAppTileView stv = ensureSecureTileView(); stv.setShape("rect"); place(stv, adjustForKeyboard(snap.tileRect)); stv.rebindSurface();
                } else {
                    hideSecureTile(secureTileView, CarApps.TILE);
                    AppTileView tv = ensureTileView(); tv.setShape("rect"); place(tv, adjustForKeyboard(snap.tileRect)); tv.rebindSurface();
                }
                if (tp != null) CarApps.open(getContext(), CarApps.TILE, tp, carMode);
            } else { hideTile(tileView, CarApps.TILE); hideSecureTile(secureTileView, CarApps.TILE); }
        }
        if (snap.screen == 0 && snap.focusMode) {
            TextView pill = ensureFocusDockPill();
            float d = getResources().getDisplayMetrics().density;
            pill.setTypeface(AppFont.typefaceFor(getContext(), currentFont)); pill.setTextColor(snap.palette.ink);
            GradientDrawable gd = new GradientDrawable(); gd.setShape(GradientDrawable.RECTANGLE); gd.setCornerRadius(20f * d);
            gd.setColor((snap.palette.panel & 0x00FFFFFF) | 0xEB000000); gd.setStroke(Math.max(1, (int) (1.5f * d)), snap.palette.acc);
            pill.setBackground(gd); pill.setVisibility(View.VISIBLE); pill.bringToFront();
        } else if (focusDockPill != null) focusDockPill.setVisibility(View.GONE);
        if (keyboardView != null && keyboardView.isOpen()) keyboardView.bringToFront();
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
        unsubs.add(CarEmbed.kbPulse.listen(ts -> post(() -> { if (ts != null && ts > 0L && ts != lastKbPulse) { lastKbPulse = ts; if (carMode || !Boolean.TRUE.equals(CarEmbed.carMap.get())) showKeyboard(KbTarget.MAP, kbTarget == KbTarget.MAP && keyboardView != null && keyboardView.isOpen() ? keyboardView.currentText() : "", "Search map or tap VOICE..."); } })));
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
        if (keyboardView != null) { keyboardView.destroy(); keyboardView = null; }
        if (webPanelView != null) { webPanelView.destroyWeb(); webPanelView = null; }
        if (fallbackMapView != null) fallbackMapView.destroy();
        dash.destroyHost();
    }
}
