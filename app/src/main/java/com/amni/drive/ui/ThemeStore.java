package com.amni.drive.ui;
import android.content.Context;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.List;
public final class ThemeStore {
    private static final int SLOT = 1;
    private static volatile boolean opened;
    private static final StateBox<UiTheme> shared = new StateBox<>(new UiTheme());
    public final StateBox<UiTheme> theme = shared;
    public ThemeStore(Context context) { ensureOpen(context.getApplicationContext()); }
    private static synchronized void ensureOpen(Context app) {
        if (opened) return;
        File dir = new File(app.getFilesDir(), "he_store");
        dir.mkdirs();
        File storeFile = new File(dir, "amni_theme.kv");
        File legacyPb = new File(new File(app.getFilesDir(), "datastore"), "amni_theme.preferences_pb");
        HeliumCore.storeOpen(SLOT, storeFile.getAbsolutePath(), legacyPb.getAbsolutePath());
        if (!gb("dock_layout_btn_v311", false)) {
            int cur = gi("dock_mask", DockButtons.DEFAULT_MASK);
            int next = (cur == 0 ? DockButtons.DEFAULT_MASK : cur) | DockButtons.THEME | DockButtons.LAYOUT;
            HeliumCore.storeSet(SLOT, "dock_mask", String.valueOf(next), false);
            HeliumCore.storeSet(SLOT, "dock_layout_btn_v311", "1", true);
        }
        opened = true;
        shared.set(readCurrent());
    }
    private static String gs(String k, String def) { String v = HeliumCore.storeGet(SLOT, k); return v == null ? def : v; }
    private static boolean gb(String k, boolean def) { String v = HeliumCore.storeGet(SLOT, k); return v == null ? def : ("1".equals(v) || "true".equalsIgnoreCase(v)); }
    private static int gi(String k, int def) { String v = HeliumCore.storeGet(SLOT, k); if (v == null) return def; try { return Integer.parseInt(v); } catch (Throwable ignored) { return def; } }
    private static float gf(String k, float def) { String v = HeliumCore.storeGet(SLOT, k); if (v == null) return def; try { return Float.parseFloat(v); } catch (Throwable ignored) { return def; } }
    private static Long gl(String k) { String v = HeliumCore.storeGet(SLOT, k); if (v == null || v.isEmpty()) return null; try { return Long.parseLong(v); } catch (Throwable ignored) { return null; } }
    private static AmniPreset gp(String k, AmniPreset def) { try { return AmniPreset.valueOf(gs(k, def.name())); } catch (Throwable ignored) { return def; } }
    private static TileLayout glay(String k) { try { return TileLayout.valueOf(gs(k, "MAP_FOCUS")).canonical(); } catch (Throwable ignored) { return TileLayout.MAP_FOCUS; } }
    private static AppLauncherShape gshp(String k) { try { return AppLauncherShape.valueOf(gs(k, "AUTO")); } catch (Throwable ignored) { return AppLauncherShape.AUTO; } }
    private static AppFont gfont(String k) { try { return AppFont.valueOf(gs(k, "ATKINSON_BOLD")); } catch (Throwable ignored) { return AppFont.ATKINSON_BOLD; } }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    private static int clampI(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static UiTheme readCurrent() {
        int mask = gi("dock_mask", DockButtons.DEFAULT_MASK);
        return new UiTheme(
            gp("preset", AmniPreset.AMNI_DARK), gl("accent"), gb("weather_bg", true), gi("tile_scale", 1),
            gi("basemap", -1), glay("tile_layout"), gshp("app_shape_mode"), gfont("app_font"),
            clamp(gf("font_scale", 1.0f), 0.85f, 1.35f), gb("high_contrast", false), gb("large_targets", false),
            gb("reduce_motion", false), clampI(gi("corner_style", 1), 0, 2), DashWidget.parse(gs("dash_widgets", null)),
            clampI(gi("widget_width_mode", 1), 0, 2), gb("widget_compact", true), clampI(gi("dock_position", 0), 0, 2),
            clamp(gf("map_split_ratio", 0.54f), 0.24f, 0.78f), clamp(gf("widget_ratio", 0.24f), 0.14f, 0.42f),
            gb("swap_map_media", false), clamp(gf("car_ui_scale", 1.0f), 0.80f, 1.40f),
            clampI(gi("night_mode_source", NightModeSource.CAR), 0, 2), gb("focus_mode", false),
            mask == 0 ? DockButtons.DEFAULT_MASK : mask, gp("day_preset", AmniPreset.AMNI_LIGHT), gp("night_preset", AmniPreset.AMNI_DARK)
        );
    }
    private static synchronized void put(String k, String v) { HeliumCore.storeSet(SLOT, k, v, true); shared.set(readCurrent()); }
    public UiTheme current() { return shared.get(); }
    /** 0 writes the day slot, 1 the night slot that is on screen, anything else follows the preset's own light flag. */
    public static String explicitPresetKey(int nightDecision, boolean light) {
        if (nightDecision == 1) return "night_preset";
        if (nightDecision == 0) return "day_preset";
        return light ? "day_preset" : "night_preset";
    }
    public synchronized void setPreset(AmniPreset p) { setPreset(p, -1); }
    public synchronized void setPreset(AmniPreset p, int nightDecision) {
        if (p == null) return;
        HeliumCore.storeSet(SLOT, "preset", p.name(), false);
        HeliumCore.storeRemove(SLOT, "accent", false);
        HeliumCore.storeSet(SLOT, explicitPresetKey(nightDecision, p.light), p.name(), true);
        shared.set(readCurrent());
    }
    public synchronized void setAccent(Long a) {
        if (a == null) HeliumCore.storeRemove(SLOT, "accent", true);
        else HeliumCore.storeSet(SLOT, "accent", a.toString(), true);
        shared.set(readCurrent());
    }
    public void setWeather(boolean v) { put("weather_bg", v ? "1" : "0"); }
    public void setScale(int v) { put("tile_scale", String.valueOf(v)); }
    public void setBasemap(int v) { put("basemap", String.valueOf(v)); }
    public void setTileLayout(TileLayout v) { put("tile_layout", v.name()); }
    public void setAppShape(AppLauncherShape v) { put("app_shape_mode", v.name()); }
    public void setAppFont(AppFont v) { put("app_font", v.name()); }
    public void setFontScale(float v) { put("font_scale", String.valueOf(clamp(v, 0.85f, 1.35f))); }
    public void setHighContrast(boolean v) { put("high_contrast", v ? "1" : "0"); }
    public void setLargeTargets(boolean v) { put("large_targets", v ? "1" : "0"); }
    public void setReduceMotion(boolean v) { put("reduce_motion", v ? "1" : "0"); }
    public void setCornerStyle(int v) { put("corner_style", String.valueOf(clampI(v, 0, 2))); }
    public void setWidgets(List<DashWidget> list) {
        LinkedHashSet<DashWidget> s = new LinkedHashSet<>(list);
        if (s.isEmpty()) s.addAll(DashWidget.DEFAULTS);
        StringBuilder sb = new StringBuilder();
        for (DashWidget w : s) { if (sb.length() > 0) sb.append(','); sb.append(w.name()); }
        put("dash_widgets", sb.toString());
    }
    public void setWidgetWidthMode(int mode) { put("widget_width_mode", String.valueOf(clampI(mode, 0, 2))); }
    public void setWidgetCompact(boolean compact) { put("widget_compact", compact ? "1" : "0"); }
    public void setDockPosition(int pos) { put("dock_position", String.valueOf(clampI(pos, 0, 2))); }
    public void setMapSplitRatio(float ratio) { put("map_split_ratio", String.valueOf(clamp(ratio, 0.24f, 0.78f))); }
    public void setWidgetRatio(float ratio) { put("widget_ratio", String.valueOf(clamp(ratio, 0.14f, 0.42f))); }
    public void setSwapMapMedia(boolean swap) { put("swap_map_media", swap ? "1" : "0"); }
    public void setCarUiScale(float scale) { put("car_ui_scale", String.valueOf(clamp(scale, 0.80f, 1.40f))); }
    public void setNightModeSource(int src) { put("night_mode_source", String.valueOf(clampI(src, 0, 2))); }
    public void setFocusMode(boolean v) { put("focus_mode", v ? "1" : "0"); }
    public void setDockMask(int mask) { put("dock_mask", String.valueOf(mask | DockButtons.SETTINGS)); }
}
