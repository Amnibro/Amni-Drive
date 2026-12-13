package com.amni.drive.ui;
import android.content.Context;
import android.content.SharedPreferences;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.util.Arrays;
import java.util.List;
public final class DashChoices {
    public static final String AMNI_MAP_PKG = "com.amniscient.map";
    public static final String GMAPS_PKG = "com.google.android.apps.maps";
    public static final class NavCand {
        public final String pkg, label;
        public NavCand(String pkg, String label) { this.pkg = pkg; this.label = label; }
    }
    public static final List<NavCand> NAV_CANDIDATES = Arrays.asList(
        new NavCand(AMNI_MAP_PKG, "Amni-Map"), new NavCand(GMAPS_PKG, "Google Maps"),
        new NavCand("com.waze", "Waze"), new NavCand("app.organicmaps", "Organic Maps"),
        new NavCand("net.osmand.plus", "OsmAnd+"), new NavCand("net.osmand", "OsmAnd"),
        new NavCand("com.here.app.maps", "HERE WeGo")
    );
    public static final StateBox<Integer> changed = new StateBox<>(0);
    private static SharedPreferences sp(Context ctx) { return ctx.getApplicationContext().getSharedPreferences("amni_dash_choices", Context.MODE_PRIVATE); }
    private static boolean installed(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        try { return ctx.getPackageManager().getLaunchIntentForPackage(pkg) != null; } catch (Throwable ignored) { return false; }
    }
    public static boolean isNavApp(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        for (NavCand c : NAV_CANDIDATES) if (c.pkg.equals(pkg)) return true;
        return pkg.contains(".maps") || pkg.contains("waze");
    }
    public static String mapLabel(Context ctx, String pkg) {
        for (NavCand c : NAV_CANDIDATES) if (c.pkg.equals(pkg)) return c.label;
        try { return ctx.getPackageManager().getApplicationLabel(ctx.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Throwable ignored) { return "Navigation"; }
    }
    public static String mapPkg(Context ctx) { return sp(ctx).getString("map_pkg", null); }
    public static void setMapPkg(Context ctx, String pkg) { sp(ctx).edit().putString("map_pkg", pkg).apply(); changed.set(changed.get() + 1); }
    public static String resolveMapPkg(Context ctx) {
        String p = mapPkg(ctx);
        if (p != null && (AMNI_MAP_PKG.equals(p) || installed(ctx, p))) {
            if (!AMNI_MAP_PKG.equals(p) || installed(ctx, AMNI_MAP_PKG) || !installed(ctx, GMAPS_PKG)) return p;
        }
        if (installed(ctx, AMNI_MAP_PKG)) return AMNI_MAP_PKG;
        if (installed(ctx, GMAPS_PKG)) return GMAPS_PKG;
        if (installed(ctx, "com.waze")) return "com.waze";
        return AMNI_MAP_PKG;
    }
    public static String mediaPkg(Context ctx) {
        String raw = sp(ctx).getString("media_pkg", null);
        if (raw == null) return null;
        if (HeliumCore.isSystemNonMediaPkg(raw)) { sp(ctx).edit().remove("media_pkg").apply(); return null; }
        return raw;
    }
    public static void setMediaPkg(Context ctx, String pkg) {
        String clean = (pkg != null && !HeliumCore.isSystemNonMediaPkg(pkg)) ? pkg : null;
        sp(ctx).edit().putString("media_pkg", clean).apply();
        changed.set(changed.get() + 1);
    }
    public static boolean autoPlay(Context ctx) { return sp(ctx).getBoolean("auto_play", true); }
    public static void setAutoPlay(Context ctx, boolean v) { sp(ctx).edit().putBoolean("auto_play", v).apply(); changed.set(changed.get() + 1); }
    public static boolean mapBuiltIn(Context ctx) { return sp(ctx).getBoolean("map_builtin", false); }
    public static void setMapBuiltIn(Context ctx, boolean v) { sp(ctx).edit().putBoolean("map_builtin", v).apply(); changed.set(changed.get() + 1); }
}
