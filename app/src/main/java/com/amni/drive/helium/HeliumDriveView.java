package com.amni.drive.helium;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.Display;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.DriveController;
import com.amni.drive.StateBox;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.display.PhysicalDisplayHost;
import com.amni.drive.gate.AppCategory;
import com.amni.drive.launcher.AppEntry;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEmbed;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.launcher.CarMirror;
import com.amni.drive.launcher.RealApps;
import com.amni.drive.media.MediaBrowserHub;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.media.NowPlaying;
import com.amni.drive.phone.CarPhoneBridge;
import com.amni.drive.shell.SelfAdb;
import com.amni.drive.ui.AmniMapStudio;
import com.amni.drive.ui.AmniPalette;
import com.amni.drive.ui.AmniPreset;
import com.amni.drive.ui.AppFont;
import com.amni.drive.ui.DashChoices;
import com.amni.drive.ui.DockButtons;
import com.amni.drive.ui.HeadingFilter;
import com.amni.drive.ui.NightModeSource;
import com.amni.drive.ui.TileLayout;
import com.amni.drive.ui.UiTheme;
import com.amni.drive.ui.WebAppEntry;
import com.amni.drive.ui.WebLoginActivity;
import com.amni.drive.update.OtaBannerHook;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.voice.VoiceSearch;
import com.amni.drive.weather.WeatherNow;
import com.amni.drive.weather.WeatherService;
import com.amni.drive.wire.AaAudioStreamer;
import com.amni.drive.wire.AaPostTls;
import com.amni.drive.wire.AoaProbeService;
import com.amni.drive.wire.CarBluetooth;
import com.amni.drive.wire.CarSession;
import com.amni.drive.wire.WirelessAaService;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
public final class HeliumDriveView extends SurfaceView implements SurfaceHolder.Callback, Choreographer.FrameCallback, SensorEventListener {
    public static final class LayoutSnapshot {
        public final int screen, basemap, accentArgb, presetIdx, customAcc;
        public final Rect mapRect, mediaRect, tileRect;
        public final boolean isLight, focusMode, overlayBlocking, highContrast;
        public final float fontScale;
        public final String mapShape, mediaShape;
        public final AppFont appFont;
        public final AmniPalette palette;
        public LayoutSnapshot(int screen, Rect mapRect, Rect mediaRect, Rect tileRect, boolean isLight, int basemap, int accentArgb, String mapShape, String mediaShape, AppFont appFont, AmniPalette palette, boolean focusMode, boolean overlayBlocking, int presetIdx, int customAcc, boolean highContrast, float fontScale) {
            this.screen = screen; this.mapRect = mapRect; this.mediaRect = mediaRect; this.tileRect = tileRect;
            this.isLight = isLight; this.basemap = basemap; this.accentArgb = accentArgb;
            this.mapShape = mapShape; this.mediaShape = mediaShape; this.appFont = appFont; this.palette = palette;
            this.focusMode = focusMode; this.overlayBlocking = overlayBlocking; this.presetIdx = presetIdx;
            this.customAcc = customAcc; this.highContrast = highContrast; this.fontScale = fontScale;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof LayoutSnapshot)) return false;
            LayoutSnapshot s = (LayoutSnapshot) o;
            return screen == s.screen && basemap == s.basemap && accentArgb == s.accentArgb && isLight == s.isLight && focusMode == s.focusMode && overlayBlocking == s.overlayBlocking && presetIdx == s.presetIdx && customAcc == s.customAcc && highContrast == s.highContrast && Float.compare(fontScale, s.fontScale) == 0 && Objects.equals(mapRect, s.mapRect) && Objects.equals(mediaRect, s.mediaRect) && Objects.equals(tileRect, s.tileRect) && Objects.equals(mapShape, s.mapShape) && Objects.equals(mediaShape, s.mediaShape) && appFont == s.appFont && palette.bg == s.palette.bg && palette.acc == s.palette.acc;
        }
    }
    private static final class HitBox {
        final float x, y, w, h;
        final int kind, arg;
        HitBox(float x, float y, float w, float h, int kind, int arg) { this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; this.arg = arg; }
    }
    private static final Object SLOT_LOCK = new Object();
    private static final boolean[] USED_SLOTS = new boolean[8];
    private static final List<String> MEDIA_PKGS = Arrays.asList("com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.audible.application", "au.com.shiftyjelly.pocketcasts", "com.aspiro.tidal", "com.pandora.android", "com.amazon.mp3", "com.soundcloud.android", "deezer.android.app", "com.maxmpz.audioplayer", "org.videolan.vlc");
    private static int allocSlot(boolean car) {
        synchronized (SLOT_LOCK) {
            if (car && !USED_SLOTS[1]) { USED_SLOTS[1] = true; return 1; }
            if (!car && !USED_SLOTS[0]) { USED_SLOTS[0] = true; return 0; }
            for (int i = 2; i < 8; i++) if (!USED_SLOTS[i]) { USED_SLOTS[i] = true; return i; }
            for (int i = 0; i < 8; i++) if (!USED_SLOTS[i]) { USED_SLOTS[i] = true; return i; }
            return car ? 1 : 0;
        }
    }
    private static void freeSlot(int slot) { synchronized (SLOT_LOCK) { if (slot >= 0 && slot < 8) USED_SLOTS[slot] = false; } }
    public final int uiSlot;
    public final StateBox<String> activeMediaPkg = new StateBox<>(null);
    public Consumer<LayoutSnapshot> onLayoutSnapshot;
    public Consumer<AppEntry> onTileOpen;
    public BiConsumer<WebAppEntry, String> onWebOpen;
    public Runnable onNavFocus, onTileBack, onTileKeyboard, onPhoneSearch;
    public Consumer<Boolean> onAppSearch;
    private final DriveController controller;
    private final boolean forceTutorial, carMode;
    private final int surfaceDisplayId, startSettingsTab;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("h:mm a", Locale.US);
    private final Paint iconPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final HeadingFilter headingFilter = new HeadingFilter();
    private final List<Runnable> unsubs = new ArrayList<>();
    private final HashMap<String, Bitmap> iconCache = new HashMap<>();
    private volatile boolean surfaceReady = false, initialized = false, dirty = true, destroyed = false, tileNativeMedia = false, lightSensorRegistered = false;
    private volatile int dockSeed = 0, embedFlags = 0, renderW = 0, renderH = 0, insetTop = 0, insetBottom = 0;
    private volatile String phoneFilter = "", appFilter = "";
    private volatile UiTheme curTheme = new UiTheme();
    private volatile AmniPreset activePreset = AmniPreset.AMNI_DARK;
    private volatile Float lastLux;
    private volatile Boolean lastCarNight;
    private volatile Integer tempF;
    private volatile List<HitBox> hitBoxes = Collections.emptyList();
    private volatile List<AppEntry> allApps = Collections.emptyList(), sortedApps = Collections.emptyList();
    private volatile LayoutSnapshot lastSnap;
    private volatile AppEntry tileApp;
    private long lastFrameNs = 0L;
    private Bitmap lastArtSrc, frameBmp;
    private ByteBuffer pixelBuf;
    private ScheduledFuture<?> pollTask, weatherTask;
    @SuppressWarnings("deprecation")
    public HeliumDriveView(Context context, DriveController controller, boolean forceTutorial, boolean carMode, int surfaceDisplayId, int startSettingsTab) {
        super(context);
        this.controller = controller; this.forceTutorial = forceTutorial; this.carMode = carMode;
        this.surfaceDisplayId = surfaceDisplayId; this.startSettingsTab = startSettingsTab;
        this.uiSlot = allocSlot(carMode);
        getHolder().addCallback(this);
        setFocusable(true); setFocusableInTouchMode(true);
        if (!carMode) {
            setOnApplyWindowInsetsListener((v, ins) -> {
                int top, bot;
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    top = s.top; bot = s.bottom;
                } else { top = ins.getSystemWindowInsetTop(); bot = ins.getSystemWindowInsetBottom(); }
                if (top != insetTop || bot != insetBottom) {
                    insetTop = top; insetBottom = bot;
                    HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot);
                    dirty = true;
                }
                return ins;
            });
        }
    }
    public void setEmbedFlags(int flags) { if (embedFlags != flags) { embedFlags = flags; if (initialized) pushThemeFlags(); dirty = true; } }
    public boolean hasUiButtonAt(float px, float py) {
        if (getWidth() <= 0 || getHeight() <= 0 || renderW <= 0 || renderH <= 0) return false;
        float hx = px * renderW / getWidth(), hy = py * renderH / getHeight();
        for (HitBox b : hitBoxes) if (b.kind != 21 && b.kind != 40 && hx >= b.x && hx <= b.x + b.w && hy >= b.y && hy <= b.y + b.h) return true;
        return false;
    }
    private static int layoutToId(TileLayout t) {
        if (t == null) return 11;
        switch (t.canonical()) {
            case TWIN_CHRONO: return 0;
            case SOLAR_ORBIT: return 1;
            case HORIZON_DIALS: return 3;
            case STACKED: return 7;
            case SPLIT_50: return 8;
            case MAP_ONLY: return 9;
            case DRUM_3D: return 10;
            case MEDIA_FOCUS: return 12;
            default: return 11;
        }
    }
    private static TileLayout idToLayout(int id) {
        return id == 0 ? TileLayout.TWIN_CHRONO : (id == 1 || id == 2) ? TileLayout.SOLAR_ORBIT : id == 3 ? TileLayout.HORIZON_DIALS : id == 7 ? TileLayout.STACKED : (id == 4 || id == 5 || id == 8) ? TileLayout.SPLIT_50 : id == 9 ? TileLayout.MAP_ONLY : id == 10 ? TileLayout.DRUM_3D : id == 12 ? TileLayout.MEDIA_FOCUS : TileLayout.MAP_FOCUS;
    }
    private int nightDecisionOf(UiTheme th) {
        boolean curDark = !activePreset.light;
        Integer d = HeliumCore.autoNightMode(th.nightModeSource, lastCarNight, lastLux, curDark);
        if (d != null) return d;
        if (th.nightModeSource == NightModeSource.CAR && lastCarNight != null) return lastCarNight ? 1 : 0;
        if (th.nightModeSource == NightModeSource.PHONE_SENSOR && lastLux != null) return curDark ? (lastLux >= 80f ? 0 : 1) : (lastLux <= 25f ? 1 : 0);
        return -1;
    }
    private AmniPreset resolveActivePreset(UiTheme th) {
        int dec = nightDecisionOf(th);
        return dec == 0 ? th.dayPreset : dec == 1 ? th.nightPreset : th.preset;
    }
    private void syncLightSensor(boolean want) {
        SensorManager sm = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return;
        if (want && !lightSensorRegistered) {
            Sensor s = sm.getDefaultSensor(Sensor.TYPE_LIGHT);
            if (s != null) { sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL); lightSensorRegistered = true; }
        } else if (!want && lightSensorRegistered) {
            try { sm.unregisterListener(this); } catch (Throwable ignored) {}
            lightSensorRegistered = false;
        }
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if (event != null && event.sensor != null && event.sensor.getType() == Sensor.TYPE_LIGHT && event.values.length > 0) {
            lastLux = event.values[0];
            if (initialized && curTheme.nightModeSource == NightModeSource.PHONE_SENSOR) applyTheme(curTheme);
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    private void applyTheme(UiTheme th) {
        curTheme = th;
        syncLightSensor(th.nightModeSource == NightModeSource.PHONE_SENSOR);
        AmniPreset eff = resolveActivePreset(th);
        activePreset = eff;
        int dMode = Math.max(0, Math.min(2, th.dockPosition));
        dockSeed = dMode;
        HeliumCore.ensureFontLoaded(getContext(), th.appFont);
        HeliumCore.uiSetFontScale(th.fontScale, uiSlot);
        HeliumCore.uiSetPrefs(eff.ordinal(), layoutToId(th.tileLayout), dMode, uiSlot);
        pushThemeFlags();
        AmniPalette pal = AmniPalette.paletteFor(eff, th.accent, th.highContrast);
        AmniMapStudio.syncHostTheme(getContext(), pal.isLight, th.tileLayout.mapShape, th.basemap == 2 ? "sat" : null);
        dirty = true;
    }
    private String podShape(String shape) { return curTheme.cornerStyle == 0 && !"circle".equals(shape) ? "edge" : shape; }
    private void pushThemeFlags() {
        UiTheme th = curTheme;
        HeliumCore.uiSetFlags(th.swapMapMedia, th.focusMode, th.dockMask != 0 ? th.dockMask : DockButtons.DEFAULT_MASK, th.highContrast, th.accent != null ? th.accent.intValue() : 0, embedFlags | (th.cornerStyle == 0 ? 8 : 0), uiSlot);
    }
    private boolean isLaunchablePkg(String pkg) { if (pkg == null || pkg.trim().isEmpty()) return false; try { return getContext().getPackageManager().getLaunchIntentForPackage(pkg) != null; } catch (Throwable ignored) { return false; } }
    private boolean isLaunchableMediaPkg(String pkg) { return isLaunchablePkg(pkg) && !DashChoices.isNavApp(pkg) && !Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(pkg)); }
    public String resolveDashMediaPkg() {
        String a = activeMediaPkg.get(); if (isLaunchableMediaPkg(a)) return a;
        String d = DashChoices.mediaPkg(getContext()); if (isLaunchableMediaPkg(d)) return d;
        NowPlaying np = MediaSessionBridge.nowPlaying.get();
        if (np != null && isLaunchableMediaPkg(np.pkg)) return np.pkg;
        String[] pair = MediaBrowserHub.resolveTargetAudioPkg(getContext());
        String p = pair[0] != null ? pair[0] : pair[1];
        return isLaunchableMediaPkg(p) ? p : null;
    }
    public String currentTilePkg() { AppEntry a = tileApp; return (a != null && !tileNativeMedia) ? a.packageName : null; }
    private void triggerLiveAppConnect() {
        CarEngine.Step step = CarEngine.refresh(getContext());
        String msg = (step == CarEngine.Step.PAIR || step == CarEngine.Step.NO_HELPER || step == CarEngine.Step.WIRELESS_ON) ? "CHECK PHONE: Open Wireless debugging -> Pair device with pairing code"
            : (step == CarEngine.Step.NEEDS_OK || step == CarEngine.Step.HELPER_OFF) ? "CHECK PHONE: Tap Allow in Shizuku" : "Connecting live native app window...";
        VoiceSearch.postStatus(msg, 8500L);
        CarEngine.turnOn(getContext());
        refreshTileStatus();
        syncTelemetry();
        dirty = true;
    }
    private void clearUnsubs() { for (Runnable u : unsubs) { try { u.run(); } catch (Throwable ignored) {} } unsubs.clear(); }
    public void startHost() {
        AmniDriveApp app = (AmniDriveApp) getContext().getApplicationContext();
        MediaSessionBridge.start(getContext());
        CarPhoneBridge.start(getContext());
        PhysicalDisplayHost.start(getContext());
        activeMediaPkg.set(resolveDashMediaPkg());
        CarEngine.ensure(getContext());
        HeliumSettings.registerSlot(uiSlot, this::openCatalogEntry, this::openTutorial);
        MediaBrowserHub.browseActionHook = (slot, kind, pkg) -> { if (slot == uiSlot) { if (kind == 1) triggerVoiceSearch(); else if (kind == 2) triggerLiveAppConnect(); } };
        if (carMode) {
            CarEmbed.interceptHit = (x, y) -> { int[] winLoc = new int[2]; getLocationInWindow(winLoc); return hasUiButtonAt(x - winLoc[0], y - winLoc[1]); };
        }
        UiTheme theme = app.themeStore.current();
        DriveConfig cfg = app.configStore.current();
        curTheme = theme;
        activePreset = resolveActivePreset(theme);
        int dMode = Math.max(0, Math.min(2, theme.dockPosition));
        dockSeed = dMode;
        boolean onb = carMode || startSettingsTab >= 0 || (cfg.onboardingCompleted && !forceTutorial);
        HeliumCore.ensureFontLoaded(getContext(), theme.appFont);
        HeliumCore.uiInit(getContext(), activePreset.ordinal(), layoutToId(theme.tileLayout), dMode, onb, uiSlot);
        HeliumCore.uiSetFontScale(theme.fontScale, uiSlot);
        HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot);
        HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot);
        HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot);
        pushThemeFlags();
        initialized = true;
        syncLightSensor(theme.nightModeSource == NightModeSource.PHONE_SENSOR);
        if (startSettingsTab >= 0) openAllSettingsTab(startSettingsTab);
        refreshApps();
        syncTelemetry();
        syncCallBanner();
        dirty = true;
        clearUnsubs();
        unsubs.add(OtaUpdater.state.listen(v -> main.post(() -> { if (initialized) { syncTelemetry(); dirty = true; } })));
        unsubs.add(VoiceSearch.status.listen(v -> main.post(() -> { if (initialized) { HeliumCore.uiSetText(18, v != null ? v : "", uiSlot); syncTelemetry(); dirty = true; } })));
        unsubs.add(VoiceSearch.listening.listen(v -> main.post(() -> { if (initialized) { HeliumCore.uiSetVoice(Boolean.TRUE.equals(v), uiSlot); dirty = true; } })));
        Runnable callSync = () -> main.post(() -> { if (initialized) { syncCallBanner(); dirty = true; } });
        unsubs.add(CarPhoneBridge.callState.listen(v -> callSync.run()));
        unsubs.add(CarPhoneBridge.callTitle.listen(v -> callSync.run()));
        unsubs.add(CarPhoneBridge.callSub.listen(v -> callSync.run()));
        unsubs.add(CarPhoneBridge.callMuted.listen(v -> callSync.run()));
        unsubs.add(CarPhoneBridge.callSpeaker.listen(v -> callSync.run()));
        unsubs.add(CarPhoneBridge.callSecs.listen(v -> callSync.run()));
        unsubs.add(DashChoices.changed.listen(v -> main.post(() -> { if (initialized) { syncTelemetry(); dirty = true; } })));
        unsubs.add(CarApps.ready.listen(rdy -> main.post(() -> {
            if (!initialized) return;
            if (activeMediaPkg.get() == null) activeMediaPkg.set(resolveDashMediaPkg());
            AppEntry curTile = tileApp;
            if (Boolean.TRUE.equals(rdy) && curTile != null && HeliumCore.uiGetPref(4, uiSlot) == 5 && !Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(curTile.packageName)) && isLaunchablePkg(curTile.packageName)) {
                int idx = -1;
                for (int i = 0; i < sortedApps.size(); i++) if (curTile.packageName.equals(sortedApps.get(i).packageName)) { idx = i; break; }
                tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
                HeliumCore.uiSetText(10, "", uiSlot); HeliumCore.uiOpenTile(idx, uiSlot);
                if (onTileOpen != null) onTileOpen.accept(curTile);
            }
            refreshTileStatus(); dirty = true;
        })));
        unsubs.add(MediaSessionBridge.nowPlaying.listen(np -> main.post(() -> {
            if (!initialized) return;
            if (activeMediaPkg.get() == null && np != null && isLaunchableMediaPkg(np.pkg)) activeMediaPkg.set(np.pkg);
            syncTelemetry();
            if (tileNativeMedia && HeliumCore.uiGetPref(4, uiSlot) == 5) MediaBrowserHub.refreshBrowseSlot(getContext(), uiSlot);
            dirty = true;
        })));
        unsubs.add(app.themeStore.theme.listen(th -> main.post(() -> { if (initialized) applyTheme(th); else curTheme = th; })));
        unsubs.add(AaPostTls.carSensors.listen(s -> main.post(() -> {
            if (!Objects.equals(s.nightMode, lastCarNight)) { lastCarNight = s.nightMode; if (initialized && curTheme.nightModeSource == NightModeSource.CAR) applyTheme(curTheme); }
        })));
        if (pollTask != null) pollTask.cancel(false);
        pollTask = Bg.SCHED.scheduleAtFixedRate(() -> {
            AaPostTls.CarSensorState sensors = AaPostTls.carSensors.get();
            CarEngine.Step step = CarEngine.step.get();
            String setup = step == CarEngine.Step.RUNNING ? "\t\t\t\t" : SelfAdb.wifiConnected(app) + "\t" + SelfAdb.wirelessSettingOn(app) + "\t" + SelfAdb.paired(app) + "\t" + SelfAdb.canNotify(app) + "\t" + SelfAdb.developerOptions(app);
            String window = step.name() + "\t" + SelfAdb.state.get().name() + "\t" + carMode + "\t" + CarSession.live.get() + "\t" + CarApps.attached(CarApps.MEDIA) + "\t" + setup + "\t" + (sensors.speedMps != null && sensors.speedMps > 0 || Boolean.FALSE.equals(sensors.parkingBrake));
            main.post(() -> {
                if (!initialized || destroyed) return;
                HeliumCore.uiSetText(20, window, uiSlot);
                syncTelemetry();
                int scr = HeliumCore.uiGetPref(4, uiSlot);
                if (scr == 3 || scr == 4) refreshSettings();
                if (scr == 5) refreshTileStatus();
                if (HeliumCore.uiTick(0f, uiSlot) != 0) dirty = true;
            });
        }, 500L, 500L, TimeUnit.MILLISECONDS);
        if (weatherTask != null) weatherTask.cancel(false);
        weatherTask = Bg.SCHED.scheduleAtFixedRate(() -> {
            if (destroyed) return;
            Location loc = app.tracker.location.get();
            if (loc != null && (tempF == null || System.currentTimeMillis() % 900_000L < 10_000L)) {
                WeatherNow w = WeatherService.fetch(loc.getLatitude(), loc.getLongitude());
                if (w != null) { tempF = w.tempF; dirty = true; }
            }
        }, 1_000L, 10_000L, TimeUnit.MILLISECONDS);
    }
    private void syncCallBanner() {
        HeliumCore.uiSetText(16, CarPhoneBridge.callTitle.get(), uiSlot);
        HeliumCore.uiSetText(17, CarPhoneBridge.callSub.get(), uiSlot);
        HeliumCore.uiSetCall(CarPhoneBridge.callState.get(), Boolean.TRUE.equals(CarPhoneBridge.callMuted.get()), Boolean.TRUE.equals(CarPhoneBridge.callSpeaker.get()), CarPhoneBridge.callSecs.get(), uiSlot);
    }
    public void openPhone(int tab) {
        tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
        phoneFilter = "";
        HeliumCore.uiOpenPhone(tab, uiSlot);
        refreshPhoneRows(tab, "");
        dirty = true;
    }
    public void filterPhoneRows(String query) {
        phoneFilter = query == null ? "" : query.trim();
        int tab = HeliumCore.uiGetPref(29, uiSlot);
        refreshPhoneRows(tab == 2 ? 1 : tab, phoneFilter);
    }
    private void refreshPhoneRows(int tab, String query) {
        Bg.io(() -> {
            String rows = CarPhoneBridge.loadRows(getContext(), tab, query);
            main.post(() -> { if (initialized) { HeliumCore.uiSetText(14, rows, uiSlot); dirty = true; } });
        });
    }
    public String currentAppFilter() { return appFilter; }
    public void filterApps(String query) { applyAppFilter(query); }
    public void openVoiceApp(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return;
        WebAppEntry bestWeb = null; int bestWebScore = 0;
        for (WebAppEntry e : WebAppEntry.CATALOG) {
            int sc = HeliumCore.contactScore(q, e.label);
            if (sc > bestWebScore) { bestWebScore = sc; bestWeb = e; }
        }
        List<AppEntry> pool = !allApps.isEmpty() ? allApps : sortedApps;
        int bestAppIdx = -1, bestAppScore = 0;
        for (int i = 0; i < pool.size(); i++) {
            int sc = HeliumCore.contactScore(q, pool.get(i).label);
            if (sc > bestAppScore) { bestAppScore = sc; bestAppIdx = i; }
        }
        if (bestAppIdx >= 0 && bestAppScore >= bestWebScore && bestAppScore >= 50) launchEntryDecision(pool.get(bestAppIdx), bestAppIdx);
        else if (bestWeb != null && bestWebScore >= 50) openCatalogEntry(bestWeb);
    }
    public void openTutorial() { tileNativeMedia = false; HeliumCore.uiOpenTutorial(uiSlot); dirty = true; }
    public void openAllSettingsTab(int tab) {
        tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
        HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot);
        HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot);
        HeliumCore.uiOpenSettings(tab, uiSlot);
        HeliumSettings.onShow(getContext(), tab);
        refreshSettings();
        dirty = true;
    }
    private void stopScreenShareForStreaming() {
        if (Boolean.TRUE.equals(AaAudioStreamer.armed.get())) AaAudioStreamer.stopAll(getContext());
        if (Boolean.TRUE.equals(CarMirror.live.get())) CarMirror.stop(getContext());
    }
    private boolean openStoreForPkg(String pkg) {
        return RealApps.openOnPhone(getContext(), new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            || RealApps.openOnPhone(getContext(), new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    public void openCatalogEntry(WebAppEntry entry) {
        if (!entry.isStreamingApp()) { openWebEntry(entry, null); return; }
        stopScreenShareForStreaming();
        String instPkg = entry.findInstalledPackage(getContext());
        if (instPkg != null) {
            List<AppEntry> pool = sortedApps;
            for (int i = 0; i < pool.size(); i++) {
                if (instPkg.equals(pool.get(i).packageName)) { launchEntryDecision(pool.get(i), i); return; }
            }
            int sIdx = WebAppEntry.CATALOG.indexOf(entry);
            launchEntryDecision(new AppEntry(instPkg, "", entry.label, AppCategory.VIDEO), sIdx >= 0 ? -100 - sIdx : -2);
            return;
        }
        openWebEntry(entry, instPkg);
    }
    public void openWebEntry(WebAppEntry entry, String sourcePkg) {
        tileApp = null; tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
        HeliumCore.uiSetText(10, "", uiSlot);
        int sIdx = WebAppEntry.CATALOG.indexOf(entry);
        HeliumCore.uiOpenTile(sIdx >= 0 ? -100 - sIdx : -2, uiSlot);
        if (onWebOpen != null) onWebOpen.accept(entry, sourcePkg);
        dirty = true;
    }
    public void openNativeMediaTile(AppEntry entry, int appIdx) {
        tileApp = entry; tileNativeMedia = true;
        String cleanName = HeliumSettings.clean(entry.label); if (cleanName.isEmpty()) cleanName = "Media";
        HeliumCore.uiSetText(10, "NATIVE_MEDIA\t" + cleanName, uiSlot);
        HeliumCore.uiSetText(6, "N\tOpening native " + cleanName + "...\n", uiSlot);
        HeliumCore.uiOpenTile(appIdx, uiSlot);
        if (onNavFocus != null) onNavFocus.run();
        MediaBrowserHub.openBrowseSession(getContext(), entry.packageName, uiSlot, (appLbl, rows) -> {
            if (tileNativeMedia) { HeliumCore.uiSetText(10, "NATIVE_MEDIA\t" + appLbl, uiSlot); HeliumCore.uiSetText(6, rows, uiSlot); dirty = true; }
        });
        dirty = true;
    }
    public void stopHost() {
        Choreographer.getInstance().removeFrameCallback(this);
        syncLightSensor(false);
        if (carMode) CarEmbed.interceptHit = null;
        clearUnsubs();
        if (pollTask != null) { pollTask.cancel(false); pollTask = null; }
        if (weatherTask != null) { weatherTask.cancel(false); weatherTask = null; }
    }
    public void destroyHost() {
        destroyed = true;
        stopHost();
        MediaBrowserHub.closeBrowseSession(uiSlot);
        HeliumSettings.unregisterSlot(uiSlot);
        freeSlot(uiSlot);
        if (frameBmp != null) { frameBmp.recycle(); frameBmp = null; }
        synchronized (iconCache) { for (Bitmap b : iconCache.values()) { try { b.recycle(); } catch (Throwable ignored) {} } iconCache.clear(); }
    }
    private int appRank(AppEntry e) {
        int aud = MEDIA_PKGS.indexOf(e.packageName);
        if (aud >= 0) return aud;
        for (int i = 0; i < DashChoices.NAV_CANDIDATES.size(); i++) if (DashChoices.NAV_CANDIDATES.get(i).pkg.equals(e.packageName)) return 20 + i;
        return DashChoices.isNavApp(e.packageName) ? 35 : 1000;
    }
    public void refreshApps() {
        Bg.io(() -> {
            List<AppEntry> raw;
            try { raw = new ArrayList<>(controller.appsSync()); } catch (Throwable ignored) { raw = Collections.emptyList(); }
            raw.sort(Comparator.comparingInt(this::appRank).thenComparing(a -> a.label.toLowerCase(Locale.US)));
            allApps = raw;
            applyAppFilter(appFilter);
        });
    }
    private void applyAppFilter(String query) {
        String q = query == null ? "" : query.trim();
        appFilter = q;
        List<AppEntry> src = allApps;
        List<AppEntry> shown;
        if (q.isEmpty()) {
            shown = src.size() > 240 ? new ArrayList<>(src.subList(0, 240)) : new ArrayList<>(src);
        } else {
            List<int[]> scored = new ArrayList<>();
            for (int i = 0; i < src.size(); i++) {
                AppEntry ae = src.get(i);
                int sc = HeliumCore.contactScore(q, ae.label);
                if (sc <= 0 && HeliumCore.settingsQueryMatch(q, ae.label + " " + ae.packageName)) sc = 25;
                if (sc > 0) scored.add(new int[] { sc, i });
            }
            scored.sort((a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
            shown = new ArrayList<>(Math.min(scored.size(), 240));
            for (int i = 0; i < scored.size() && i < 240; i++) shown.add(src.get(scored.get(i)[1]));
        }
        sortedApps = shown;
        StringBuilder listText = new StringBuilder();
        for (int i = 0; i < shown.size(); i++) {
            AppEntry ae = shown.get(i);
            boolean isNav = DashChoices.isNavApp(ae.packageName);
            boolean isDrm = Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(ae.packageName));
            boolean isAud = !isNav && !isDrm && (ae.category == AppCategory.MEDIA || MEDIA_PKGS.contains(ae.packageName) || MediaBrowserHub.isAudioApp(getContext(), ae.packageName));
            String sub = isNav ? "Navigation" : isAud ? "Music & Audio" : isDrm ? "DRM Streaming" : "Installed App";
            String cl = HeliumSettings.clean(ae.label);
            if (cl.length() > 24) cl = cl.substring(0, 24);
            if (i > 0) listText.append('\n');
            listText.append(cl).append('\t').append(sub).append('\t').append((isNav || isAud) ? "1" : "0");
        }
        String csv = listText.toString();
        main.post(() -> {
            if (!destroyed) {
                HeliumCore.uiSetText(5, csv, uiSlot);
                HeliumCore.uiSetText(19, q, uiSlot);
                HeliumCore.uiTick(0f, uiSlot);
                dirty = true;
            }
        });
        List<AppEntry> toLoad = new ArrayList<>(shown);
        Bg.io(() -> {
            boolean added = false;
            for (AppEntry entry : toLoad) {
                if (destroyed) return;
                boolean has;
                synchronized (iconCache) { has = iconCache.containsKey(entry.packageName); }
                if (!has) {
                    try {
                        Drawable d = getContext().getPackageManager().getApplicationIcon(entry.packageName);
                        Bitmap b = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
                        d.setBounds(0, 0, 72, 72); d.draw(new Canvas(b));
                        synchronized (iconCache) { iconCache.put(entry.packageName, b); }
                        added = true;
                    } catch (Throwable ignored) {}
                }
            }
            if (added && !destroyed) dirty = true;
        });
    }
    private void refreshSettings() {
        String q = HeliumCore.uiGetPref(25, uiSlot) != 0 ? HeliumCore.uiGetSearch(uiSlot) : "";
        String rows;
        try { rows = HeliumSettings.build(getContext(), HeliumCore.uiGetPref(5, uiSlot), q, uiSlot); }
        catch (Throwable t) { rows = "N\tSettings could not load: " + HeliumSettings.clean(t.getMessage() != null ? t.getMessage() : "error") + "\n"; }
        HeliumCore.uiSetText(6, rows, uiSlot);
        HeliumCore.uiTick(0f, uiSlot);
        dirty = true;
    }
    private void refreshTileStatus() {
        if (tileNativeMedia) return;
        AppEntry app = tileApp;
        if (app == null || Boolean.TRUE.equals(CarApps.ready.get())) { HeliumCore.uiSetText(10, "", uiSlot); return; }
        if (!isLaunchablePkg(app.packageName)) { HeliumCore.uiSetText(10, app.label + " is not installed on this device.\t\tINSTALL NATIVE APP", uiSlot); return; }
        CarEngine.Step st = CarEngine.refresh(getContext());
        boolean isAud = MEDIA_PKGS.contains(app.packageName) || MediaBrowserHub.isAudioApp(getContext(), app.packageName);
        String adbDet = SelfAdb.state.get() == SelfAdb.State.FAILED ? SelfAdb.detail.get() : null;
        String hint = adbDet != null && !adbDet.trim().isEmpty() ? adbDet : st.hint;
        HeliumCore.uiSetText(10, app.label + ": " + hint + "\t" + st.button + (isAud ? "\tPLAY AUDIO NOW" : "\tOPEN NATIVE APP"), uiSlot);
    }
    private void pushArt(Bitmap src) {
        if (src == lastArtSrc) return;
        lastArtSrc = src;
        Bitmap b = null;
        if (src != null && !src.isRecycled()) {
            try {
                Bitmap sw = src.getConfig() == Bitmap.Config.ARGB_8888 ? src : src.copy(Bitmap.Config.ARGB_8888, false);
                b = Bitmap.createScaledBitmap(sw, 128, 128, true);
                if (sw != src && sw != b) sw.recycle();
            } catch (Throwable ignored) {}
        }
        if (b == null) { HeliumCore.uiSetArt(null, 0, 0, uiSlot); dirty = true; return; }
        ByteBuffer buf = ByteBuffer.allocateDirect(128 * 128 * 4);
        b.copyPixelsToBuffer(buf);
        if (b != src) b.recycle();
        buf.rewind();
        HeliumCore.uiSetArt(buf, 128, 128, uiSlot);
        dirty = true;
    }
    private void syncTelemetry() {
        AmniDriveApp app = (AmniDriveApp) getContext().getApplicationContext();
        Location loc = app.tracker.location.get();
        boolean speedKnown = loc != null && loc.hasSpeed();
        int mph = speedKnown ? Math.max(0, Math.round(loc.getSpeed() * 2.23694f)) : 0;
        Float heading = loc != null ? headingFilter.update(loc.hasBearing() ? loc.getBearing() : null, loc.hasSpeed() ? loc.getSpeed() : null, null) : null;
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        boolean btOn = CarBluetooth.isAudioConnected(getContext());
        NowPlaying np = MediaSessionBridge.nowPlaying.get();
        boolean musicActive = np != null ? np.playing : (am != null && am.isMusicActive());
        String[] pair = MediaBrowserHub.resolveTargetAudioPkg(getContext());
        String fbPkg = pair[0] != null ? pair[0] : pair[1];
        String fbLbl = fbPkg != null ? MediaBrowserHub.appLabelFor(getContext(), fbPkg) : null;
        String chosenMap = DashChoices.resolveMapPkg(getContext());
        boolean mapOk = false; try { getContext().getPackageManager().getPackageInfo(chosenMap, 0); mapOk = true; } catch (Throwable ignored) {}
        String chosenMapLbl = DashChoices.mapLabel(getContext(), chosenMap);
        boolean wirelessOn = WirelessAaService.state.get().running;
        OtaUpdater.OtaState ota = OtaUpdater.state.get();
        String voiceMsg = VoiceSearch.status.get();
        String otaNotice = ota.statusMsg != null && !ota.statusMsg.trim().isEmpty() && (ota.pendingInstallApkPath != null || ota.checking || ota.statusMsg.startsWith("UNLOCK") || ota.statusMsg.startsWith("ALLOW")) ? ota.statusMsg : (ota.errorMsg != null && !ota.errorMsg.trim().isEmpty() ? ota.errorMsg : null);
        Integer tf = tempF;
        int otaState = HeliumCore.otaBannerState(ota.downloadingId != null || ota.checking, ota.pendingInstallApkPath != null, voiceMsg != null || otaNotice != null, OtaBannerHook.actionable(ota.hasActionableBanner()));
        HeliumCore.uiSetTelemetryState(mph, tf != null ? tf : 0, btOn, musicActive, mapOk, wirelessOn, otaState, uiSlot);
        HeliumCore.uiSetLive(MediaSessionBridge.progressPermille(), heading != null ? Math.round(heading) : -1, tf != null, speedKnown, uiSlot);
        HeliumCore.uiSetText(0, timeFmt.format(new Date()), uiSlot);
        HeliumCore.uiSetText(1, np != null && !np.title.trim().isEmpty() ? np.title : musicActive ? ((fbLbl != null ? fbLbl : "Audio") + " playing") : fbLbl != null ? "Choose music" : "", uiSlot);
        HeliumCore.uiSetText(2, np != null && !np.artist.trim().isEmpty() ? np.artist : (np == null && fbLbl != null) ? "Tap to switch apps" : "", uiSlot);
        HeliumCore.uiSetText(3, np != null && !np.appLabel.trim().isEmpty() ? np.appLabel : fbLbl != null ? fbLbl : "", uiSlot);
        HeliumCore.uiSetText(13, np != null ? np.album : "", uiSlot);
        pushArt(np != null ? np.art : null);
        HeliumCore.uiSetText(8, HeliumLive.navLine(loc != null, heading, speedKnown ? mph : null), uiSlot);
        String mapSub = !CarEmbed.MAP_PKG.equals(chosenMap) && !Boolean.TRUE.equals(CarApps.ready.get()) ? chosenMapLbl + " · Tap here to show live on car dash" : !CarEmbed.MAP_PKG.equals(chosenMap) ? "Tap to open " + chosenMapLbl : !mapOk ? "Tap to install Amni-Map" : (!carMode && Boolean.TRUE.equals(CarEmbed.carMap.get())) ? "Map is on the car screen" : "Tap to open Amni-Map";
        HeliumCore.uiSetText(9, mapSub, uiSlot);
        boolean mapMissing = false;
        for (OtaUpdater.CompanionAppStatus a : ota.apps) if ("amni-map".equals(a.app.id) && !a.installed) { mapMissing = true; break; }
        String otaTxt = voiceMsg != null ? "VOICE: " + voiceMsg : ota.downloadingId != null ? "DOWNLOADING UPDATE " + Math.max(0, Math.min(100, (int) (ota.downloadProgress * 100f))) + "%" : ota.checking ? "CHECKING FOR UPDATES..." : ota.errorMsg != null ? "UPDATE ERROR - TAP FOR DETAILS" : otaNotice != null ? otaNotice : ota.pendingInstallApkPath != null ? "FINISH INSTALL - TAP HERE" : ota.selfUpdateAvailable ? "Drive v" + (ota.selfRelease != null ? ota.selfRelease.versionName : "") + " Ready" : mapMissing ? "Install Amni-Map" : "Up To Date";
        HeliumCore.uiSetText(4, otaTxt, uiSlot);
    }
    public void triggerVoiceSearch() {
        WebLoginActivity.voicePlay(getContext(), () -> { if (HeliumCore.uiGetPref(4, uiSlot) != 0) goHome(); }, () -> openPhone(0), this::openVoiceApp, s -> { syncTelemetry(); dirty = true; });
        syncTelemetry(); dirty = true;
    }
    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true; lastFrameNs = System.nanoTime(); dirty = true;
        if (!carMode) requestApplyInsets();
        Choreographer.getInstance().postFrameCallback(this);
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (width <= 0 || height <= 0) return;
        if (width != renderW || height != renderH) {
            renderW = width; renderH = height;
            pixelBuf = ByteBuffer.allocateDirect(width * height * 4);
            if (frameBmp != null) frameBmp.recycle();
            frameBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        }
        if (!carMode) requestApplyInsets();
        dirty = true;
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; Choreographer.getInstance().removeFrameCallback(this); }
    private int collectHitsAndRects() {
        int count = Math.max(0, Math.min(512, HeliumCore.uiGetPref(11, uiSlot)));
        List<HitBox> boxes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int base = 100 + i * 6;
            boxes.add(new HitBox(HeliumCore.uiGetPref(base, uiSlot), HeliumCore.uiGetPref(base + 1, uiSlot), HeliumCore.uiGetPref(base + 2, uiSlot), HeliumCore.uiGetPref(base + 3, uiSlot), HeliumCore.uiGetPref(base + 4, uiSlot), HeliumCore.uiGetPref(base + 5, uiSlot)));
        }
        hitBoxes = boxes;
        int scr = HeliumCore.uiGetPref(4, uiSlot);
        int mx = HeliumCore.uiGetPref(12, uiSlot), my = HeliumCore.uiGetPref(13, uiSlot), mw = HeliumCore.uiGetPref(14, uiSlot), mh = HeliumCore.uiGetPref(15, uiSlot);
        int ex = HeliumCore.uiGetPref(16, uiSlot), ey = HeliumCore.uiGetPref(17, uiSlot), ew = HeliumCore.uiGetPref(18, uiSlot), eh = HeliumCore.uiGetPref(19, uiSlot);
        int tx = HeliumCore.uiGetPref(6, uiSlot), ty = HeliumCore.uiGetPref(7, uiSlot), tw = HeliumCore.uiGetPref(8, uiSlot), th = HeliumCore.uiGetPref(9, uiSlot);
        boolean overlayBlk = HeliumCore.uiGetPref(28, uiSlot) != 0 || HeliumCore.uiGetPref(31, uiSlot) != 0;
        AmniPalette pal = AmniPalette.paletteFor(activePreset, curTheme.accent, curTheme.highContrast);
        LayoutSnapshot snap = new LayoutSnapshot(scr, new Rect(mx, my, mx + mw, my + mh), new Rect(ex, ey, ex + ew, ey + eh), new Rect(tx, ty, tx + tw, ty + th), pal.isLight, curTheme.basemap, pal.acc, podShape(curTheme.tileLayout.mapShape), podShape(curTheme.tileLayout.mediaShape()), curTheme.appFont, pal, curTheme.focusMode, overlayBlk, activePreset.ordinal(), curTheme.accent != null ? curTheme.accent.intValue() : 0, curTheme.highContrast, curTheme.fontScale);
        if (!snap.equals(lastSnap)) { lastSnap = snap; main.post(() -> { if (onLayoutSnapshot != null) onLayoutSnapshot.accept(snap); }); }
        return scr;
    }
    public void exitFocusMode() { ((AmniDriveApp) getContext().getApplicationContext()).themeStore.setFocusMode(false); }
    @Override public void doFrame(long frameTimeNanos) {
        if (!surfaceReady) return;
        float dt = Math.max(1_000_000L, Math.min(50_000_000L, frameTimeNanos - lastFrameNs)) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        if (initialized) {
            if (HeliumCore.uiTick(dt, uiSlot) != 0) dirty = true;
            drainActions();
            if (dirty && renderW > 0 && renderH > 0) {
                ByteBuffer buf = pixelBuf;
                Bitmap bmp = frameBmp;
                int[] renderedScreen = { -1 };
                boolean ok = buf != null && bmp != null && HeliumCore.withUiSlot(uiSlot, () -> {
                    boolean got = HeliumCore.uiRenderInset(buf, renderW, renderH, carMode ? 0 : insetTop, carMode ? 0 : insetBottom, uiSlot) >= renderW * renderH * 4;
                    if (got) renderedScreen[0] = collectHitsAndRects();
                    return got;
                });
                if (ok) {
                    buf.rewind();
                    bmp.copyPixelsFromBuffer(buf);
                    Canvas c = getHolder().lockCanvas();
                    if (c != null) {
                        try { c.drawBitmap(bmp, 0f, 0f, null); if (renderedScreen[0] == 1 && HeliumCore.uiGetPref(28, uiSlot) == 0 && HeliumCore.uiGetPref(31, uiSlot) == 0) drawAppIcons(c); }
                        finally { getHolder().unlockCanvasAndPost(c); }
                    }
                    dirty = false;
                }
            }
        }
        Choreographer.getInstance().postFrameCallback(this);
    }
    private void drawAppIcons(Canvas c) {
        List<AppEntry> apps = sortedApps;
        float s = Math.max(1f, Math.min(2.5f, Math.min(renderW, renderH) / 450f));
        int topClip = (int) ((carMode ? 0 : insetTop) + (renderW >= renderH ? 108f : 157f) * s), botClip = renderH - (carMode ? 0 : insetBottom);
        if (botClip <= topClip) return;
        c.save();
        try {
            c.clipRect(0, topClip, renderW, botClip);
            for (HitBox b : hitBoxes) {
                if (b.kind != 40 || b.arg < 0 || b.arg >= apps.size()) continue;
                Bitmap ic;
                synchronized (iconCache) { ic = iconCache.get(apps.get(b.arg).packageName); }
                if (ic != null && !ic.isRecycled()) c.drawBitmap(ic, null, new Rect((int) b.x, (int) b.y, (int) (b.x + b.w), (int) (b.y + b.h)), iconPaint);
            }
        } finally { c.restore(); }
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!initialized || getWidth() <= 0 || getHeight() <= 0 || renderW <= 0 || renderH <= 0) return true;
        int m = event.getActionMasked();
        int act = m == MotionEvent.ACTION_DOWN ? 0 : m == MotionEvent.ACTION_MOVE ? 1 : m == MotionEvent.ACTION_UP ? 2 : m == MotionEvent.ACTION_CANCEL ? 3 : -1;
        if (act < 0) return true;
        HeliumCore.uiTouch(act, event.getX() * renderW / getWidth(), event.getY() * renderH / getHeight(), renderW, renderH, uiSlot);
        drainActions();
        dirty = true;
        return true;
    }
    private void drainActions() {
        for (int guard = 0; guard < 8; guard++) {
            int packed = HeliumCore.uiPollAction(uiSlot);
            if (packed == 0) break;
            dispatchAction(packed >>> 16, packed & 0xFFFF);
        }
    }
    private void dispatchAction(int actId, int arg) {
        AmniDriveApp app = (AmniDriveApp) getContext().getApplicationContext();
        if (actId == 1) { MediaBrowserHub.triggerPlayPause(getContext()); syncTelemetry(); dirty = true; }
        else if (actId == 2) { MediaBrowserHub.triggerPrev(getContext()); syncTelemetry(); dirty = true; }
        else if (actId == 3) { MediaBrowserHub.triggerNext(getContext()); syncTelemetry(); dirty = true; }
        else if (actId == 4) openApp(arg);
        else if (actId == 5) {
            String chosenMap = DashChoices.resolveMapPkg(getContext());
            if (CarEmbed.MAP_PKG.equals(chosenMap)) WebLoginActivity.openOrInstallAmniMap(getContext());
            else { Intent li = getContext().getPackageManager().getLaunchIntentForPackage(chosenMap); if (li != null) RealApps.openOnPhone(getContext(), li); if (!Boolean.TRUE.equals(CarApps.ready.get())) triggerLiveAppConnect(); }
        } else if (actId == 6) {
            AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            if (am != null) { try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI); } catch (Throwable ignored) {} }
        } else if (actId == 7) { CarBluetooth.openSettings(getContext()); syncTelemetry(); dirty = true; }
        else if (actId == 8) { try { AoaProbeService.claim(getContext()); } catch (Throwable ignored) {} }
        else if (actId == 9) { if (WirelessAaService.state.get().running) WirelessAaService.stop(getContext()); else WirelessAaService.start(getContext()); }
        else if (actId == 10) triggerVoiceSearch();
        else if (actId == 11) {
            if (VoiceSearch.status.get() != null) { VoiceSearch.stop(); VoiceSearch.postStatus(null, 0L); syncTelemetry(); dirty = true; }
            else {
                boolean hadErr = OtaUpdater.state.get().errorMsg != null;
                if (hadErr) openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT"));
                Bg.io(() -> {
                    boolean ok = OtaUpdater.installPrimaryAction(getContext());
                    main.post(() -> { if (!ok && OtaUpdater.state.get().errorMsg != null && !hadErr) openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT")); syncTelemetry(); dirty = true; });
                });
            }
        } else if (actId == 14) {
            tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
            HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot); HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot);
            HeliumSettings.onShow(getContext(), arg); refreshSettings();
        } else if (actId == 15) {
            if (tileNativeMedia && HeliumCore.uiGetPref(4, uiSlot) == 5) { MediaBrowserHub.tapBrowseRow(arg, uiSlot); syncTelemetry(); dirty = true; }
            else { HeliumSettings.tap(arg, uiSlot); refreshSettings(); applyTheme(app.themeStore.current()); main.postDelayed(this::refreshSettings, 700L); }
        } else if (actId == 16) triggerLiveAppConnect();
        else if (actId == 37) CarEngine.ensure(getContext());
        else if (actId == 38) { CarEngine.ensure(getContext()); DashChoices.changed.set(DashChoices.changed.get() + 1); }
        else if (actId == 39) {
            if (CarApps.attached(CarApps.MEDIA)) CarApps.keep(CarApps.MEDIA, CarApps.shown.get().get(CarApps.MEDIA));
            Bg.io(CarApps::pingNow);
        }
        else if (actId == 40) CarBluetooth.startOnDefaultDisplay(getContext(), new Intent(Settings.ACTION_WIFI_SETTINGS));
        else if (actId == 41) SelfAdb.beginPairing(getContext());
        else if (actId == 42) CarEmbed.kbPulse.set(SystemClock.uptimeMillis());
        else if (actId == 43) CarBluetooth.startOnDefaultDisplay(getContext(), new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", "toggle_adb_wireless"));
        else if (actId == 17) app.themeStore.setSwapMapMedia(arg != 0);
        else if (actId == 18) app.themeStore.setFocusMode(arg != 0);
        else if (actId == 19) refreshSettings();
        else if (actId == 20) openCatalogEntry(arg >= 0 && arg < WebAppEntry.CATALOG.size() ? WebAppEntry.CATALOG.get(arg) : WebAppEntry.CATALOG.get(0));
        else if (actId == 21) {
            AppEntry entry = tileApp;
            if (entry == null) { goHome(); return; }
            if (!isLaunchablePkg(entry.packageName)) { openStoreForPkg(entry.packageName); goHome(); }
            else if (tileNativeMedia) {
                if (Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(entry.packageName)) || entry.category == AppCategory.VIDEO) stopScreenShareForStreaming();
                PhysicalDisplayHost.launchNativeL1(getContext(), entry.packageName); syncTelemetry(); dirty = true;
            } else {
                boolean isAud = MEDIA_PKGS.contains(entry.packageName) || MediaBrowserHub.isAudioApp(getContext(), entry.packageName);
                if (isAud) { DashChoices.setMediaPkg(getContext(), entry.packageName); activeMediaPkg.set(entry.packageName); try { MediaBrowserHub.wakeAndPlay(getContext(), entry.packageName); } catch (Throwable ignored) {} goHome(); }
                else { stopScreenShareForStreaming(); PhysicalDisplayHost.launchNativeL1(getContext(), entry.packageName); goHome(); }
            }
        } else if (actId == 22) {
            tileApp = null; tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot); HeliumCore.uiSetText(10, "", uiSlot);
            curTheme = curTheme.withTileLayout(idToLayout(arg));
            AmniPalette pal = AmniPalette.paletteFor(activePreset, curTheme.accent, curTheme.highContrast);
            AmniMapStudio.syncHostTheme(getContext(), pal.isLight, curTheme.tileLayout.mapShape, curTheme.basemap == 2 ? "sat" : null);
            if (onNavFocus != null) onNavFocus.run();
            if (!carMode && Boolean.TRUE.equals(CarEmbed.carMap.get())) WebLoginActivity.openOrInstallAmniMap(getContext());
            syncTelemetry(); dirty = true;
        } else if (actId == 23) { if (onTileBack != null) onTileBack.run(); }
        else if (actId == 24) { if (onTileKeyboard != null) onTileKeyboard.run(); }
        else if (actId == 25) {
            AmniPreset next = activePreset.light ? curTheme.nightPreset : curTheme.dayPreset;
            app.themeStore.setPreset(next);
        } else if (actId == 27) {
            phoneFilter = "";
            refreshPhoneRows(arg, "");
        } else if (actId == 28) {
            if (onPhoneSearch != null) onPhoneSearch.run();
        } else if (actId == 29) {
            CarPhoneBridge.tapRow(getContext(), arg);
        } else if (actId == 30) {
            CarPhoneBridge.sendDtmf(arg);
        } else if (actId == 31) {
            CarPhoneBridge.placeCall(getContext(), HeliumCore.uiGetDial(uiSlot));
        } else if (actId == 32) {
            if (arg == 1) CarPhoneBridge.answerCall(getContext());
            else if (arg == 2) CarPhoneBridge.endCall(getContext());
            else if (arg == 3) CarPhoneBridge.toggleMute(getContext());
            else if (arg == 4) CarPhoneBridge.toggleSpeaker(getContext());
            syncCallBanner(); dirty = true;
        } else if (actId == 33) {
            VoiceSearch.stop(); VoiceSearch.postStatus(null, 0L); syncTelemetry(); dirty = true;
        } else if (actId == 34) {
            app.themeStore.setCornerStyle(arg != 0 ? 0 : 1); dirty = true;
        } else if (actId == 35) {
            if (arg == 1) { filterApps(""); if (onAppSearch != null) onAppSearch.accept(false); }
            else if (onAppSearch != null) onAppSearch.accept(true);
        } else if (actId == 12) {
            int pIdx = HeliumCore.uiGetPref(0, uiSlot), lId = HeliumCore.uiGetPref(1, uiSlot), dMode = Math.max(0, Math.min(2, HeliumCore.uiGetPref(2, uiSlot)));
            boolean onb = HeliumCore.uiGetPref(3, uiSlot) != 0;
            AmniPreset[] ps = AmniPreset.values();
            AmniPreset picked = pIdx >= 0 && pIdx < ps.length ? ps[pIdx] : AmniPreset.AMNI_DARK;
            app.themeStore.setPreset(picked, nightDecisionOf(app.themeStore.current()));
            app.themeStore.setTileLayout(idToLayout(lId));
            if (dMode != dockSeed) app.themeStore.setDockPosition(dMode);
            if (onb) app.configStore.setOnboardingCompleted(true);
        }
    }
    private void goHome() {
        tileApp = null; tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot);
        if (!appFilter.isEmpty()) applyAppFilter("");
        HeliumCore.uiSetText(10, "", uiSlot);
        HeliumCore.uiInitHeadless(activePreset.ordinal(), layoutToId(curTheme.tileLayout), Math.max(0, Math.min(2, curTheme.dockPosition)), true, uiSlot);
        HeliumCore.uiSetFontScale(curTheme.fontScale, uiSlot);
        HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot);
        pushThemeFlags();
        if (onNavFocus != null) onNavFocus.run();
        syncTelemetry(); dirty = true;
    }
    private void openApp(int index) { if (index >= 0 && index < sortedApps.size()) launchEntryDecision(sortedApps.get(index), index); }
    private void launchEntryDecision(AppEntry entry, int tileIdx) {
        tileApp = entry;
        boolean isMap = CarEmbed.MAP_PKG.equals(entry.packageName), isThirdPartyNav = !isMap && DashChoices.isNavApp(entry.packageName);
        if (isMap) {
            DashChoices.setMapPkg(getContext(), CarEmbed.MAP_PKG);
            if (carMode) CarEmbed.open(getContext(), entry, surfaceDisplayId); else WebLoginActivity.openOrInstallAmniMap(getContext());
            goHome(); dirty = true; return;
        }
        if (isThirdPartyNav) {
            DashChoices.setMapPkg(getContext(), entry.packageName);
            if (!Boolean.TRUE.equals(CarApps.ready.get())) {
                if (carMode) triggerLiveAppConnect(); else CarEngine.ensure(getContext());
                Intent li = getContext().getPackageManager().getLaunchIntentForPackage(entry.packageName);
                if (li != null) RealApps.openOnPhone(getContext(), li);
            } else if (!carMode && Boolean.TRUE.equals(CarSession.live.get())) {
                Intent li = getContext().getPackageManager().getLaunchIntentForPackage(entry.packageName);
                if (li != null) RealApps.openOnPhone(getContext(), li);
            }
            goHome(); dirty = true; return;
        }
        boolean isDrm = Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(entry.packageName));
        boolean isAudio = !isDrm && (entry.category == AppCategory.MEDIA || MEDIA_PKGS.contains(entry.packageName) || MediaBrowserHub.isAudioApp(getContext(), entry.packageName));
        WebAppEntry webEntry = isAudio || isDrm ? null : WebAppEntry.matchPackage(entry.packageName);
        if (isDrm || entry.category == AppCategory.VIDEO) stopScreenShareForStreaming();
        if (!isDrm && (isAudio || entry.category == AppCategory.VIDEO)) activeMediaPkg.set(entry.packageName);
        if (isAudio) {
            DashChoices.setMediaPkg(getContext(), entry.packageName);
            MediaBrowserHub.probeRecentMedia(getContext(), true);
        }
        if (!Boolean.TRUE.equals(CarApps.ready.get()) && !isDrm) CarEngine.ensure(getContext());
        int dec = HeliumCore.tileOpenDecide(false, isDrm, webEntry != null, isAudio, Boolean.TRUE.equals(CarApps.ready.get()), carMode);
        if (dec == 0) { if (carMode) CarEmbed.open(getContext(), entry, surfaceDisplayId); else WebLoginActivity.openOrInstallAmniMap(getContext()); goHome(); }
        else if (dec == 1) { tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot); HeliumCore.uiSetText(10, "", uiSlot); HeliumCore.uiOpenTile(tileIdx, uiSlot); if (onTileOpen != null) onTileOpen.accept(entry); }
        else if (dec == 2) { if (webEntry != null) openWebEntry(webEntry, entry.packageName); else { PhysicalDisplayHost.launchNativeL1(getContext(), entry.packageName); goHome(); } }
        else if (dec == 3) { if (isDrm) PhysicalDisplayHost.launchNativeL1(getContext(), entry.packageName); openNativeMediaTile(entry, tileIdx); }
        else if (dec == 4) {
            if (PhysicalDisplayHost.launchNativeL1(getContext(), entry.packageName)) { goHome(); return; }
            openNativeMediaTile(entry, tileIdx);
        } else { tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot); HeliumCore.uiOpenTile(tileIdx, uiSlot); if (onNavFocus != null) onNavFocus.run(); refreshTileStatus(); }
        dirty = true;
    }
}
