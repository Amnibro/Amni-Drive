package com.amni.drive.ui;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import com.amni.drive.StateBox;
import com.amni.drive.launcher.CarEmbed;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
public final class AmniMapStudio {
    private static final String PREF = "amni_map_studio";
    public static final class StrOpt {
        public final String key, label;
        public StrOpt(String key, String label) { this.key = key; this.label = label; }
    }
    public static final class PaintOpt {
        public final long hex;
        public final String label;
        public PaintOpt(long hex, String label) { this.hex = hex; this.label = label; }
    }
    public static final List<StrOpt> LOOKS = Arrays.asList(
        new StrOpt("auto", "Precision Auto"), new StrOpt("night", "Precision Night"), new StrOpt("obsidian", "Obsidian HUD"),
        new StrOpt("alpine", "Alpine"), new StrOpt("alpenglow", "Alpenglow"), new StrOpt("citrus", "Street"),
        new StrOpt("cotton", "Ink"), new StrOpt("forest", "Topo"), new StrOpt("sat", "Satellite"),
        new StrOpt("gold", "Amni Gold"), new StrOpt("neon", "Neon"), new StrOpt("blueprint", "Blueprint"),
        new StrOpt("paper", "Paper"), new StrOpt("contrast", "Contrast")
    );
    public static final List<StrOpt> VEHICLES = Arrays.asList(
        new StrOpt("puck", "Precision Puck"), new StrOpt("aero", "Amni Aero"), new StrOpt("sedan", "Sedan"),
        new StrOpt("race", "Racer"), new StrOpt("family", "SUV"), new StrOpt("pickup", "Pickup"),
        new StrOpt("ev", "EV Hatch"), new StrOpt("minivan", "Van"), new StrOpt("classic", "Classic"),
        new StrOpt("suv", "Luxury SUV"), new StrOpt("hatch", "Hot Hatch"), new StrOpt("formula", "Formula"),
        new StrOpt("future", "Future"), new StrOpt("moto", "Moto"), new StrOpt("taxi", "Taxi"),
        new StrOpt("police", "Police"), new StrOpt("monster", "Monster"), new StrOpt("speeder", "Speeder"),
        new StrOpt("rover", "Rover")
    );
    public static final List<PaintOpt> PAINTS = Arrays.asList(
        new PaintOpt(0xFFD7261EL, "Red"), new PaintOpt(0xFFC89B4EL, "Gold"), new PaintOpt(0xFF1B2A4AL, "Midnight"),
        new PaintOpt(0xFFEDEFF2L, "White"), new PaintOpt(0xFF3A3F47L, "Graphite"), new PaintOpt(0xFF1F4D3AL, "Green"),
        new PaintOpt(0xFF1AA3A8L, "Teal"), new PaintOpt(0xFFF28C28L, "Sunset"), new PaintOpt(0xFF2456C9L, "Blue"),
        new PaintOpt(0xFF6B2D6BL, "Plum"), new PaintOpt(0xFF9BD13AL, "Lime"), new PaintOpt(0xFFE75A9AL, "Pink")
    );
    public static final StateBox<AmniMapPrefs> prefs = new StateBox<>(new AmniMapPrefs());
    private static volatile boolean loaded = false;
    private static volatile String lastShape = "rect";
    public static AmniMapPrefs ensureLoaded(Context ctx) {
        if (!loaded) {
            SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREF, 0);
            String veh = sp.getString("vehicle", "puck");
            if (veh == null) veh = "puck";
            if (!sp.getBoolean("v3_puck_migrated", false)) {
                if ("sedan".equals(veh) || veh.trim().isEmpty()) veh = "puck";
                sp.edit().putString("vehicle", veh).putBoolean("v3_puck_migrated", true).apply();
            }
            String tm = sp.getString("themeMode", "follow");
            String lk = sp.getString("look", "auto");
            String vm = sp.getString("voiceMode", "all");
            prefs.set(new AmniMapPrefs(
                tm != null ? tm : "follow", lk != null ? lk : "auto", veh, sp.getLong("paintHex", 0xFFC89B4EL),
                sp.getBoolean("perspective3d", true), sp.getBoolean("headingUp", true), sp.getBoolean("buildings3d", true),
                sp.getBoolean("trees3d", true), sp.getBoolean("bridges3d", true), sp.getBoolean("terrain", true),
                sp.getBoolean("traffic", true), sp.getBoolean("avoidHighways", false), sp.getBoolean("avoidTolls", false),
                vm != null ? vm : "all"
            ));
            loaded = true;
        }
        return prefs.get();
    }
    public static void update(Context ctx, boolean hostIsLight, UnaryOperator<AmniMapPrefs> transform) {
        AmniMapPrefs next = transform.apply(ensureLoaded(ctx));
        prefs.set(next);
        ctx.getApplicationContext().getSharedPreferences(PREF, 0).edit()
            .putString("themeMode", next.themeMode).putString("look", next.look).putString("vehicle", next.vehicle)
            .putLong("paintHex", next.paintHex).putBoolean("perspective3d", next.perspective3d).putBoolean("headingUp", next.headingUp)
            .putBoolean("buildings3d", next.buildings3d).putBoolean("trees3d", next.trees3d).putBoolean("bridges3d", next.bridges3d)
            .putBoolean("terrain", next.terrain).putBoolean("traffic", next.traffic).putBoolean("avoidHighways", next.avoidHighways)
            .putBoolean("avoidTolls", next.avoidTolls).putString("voiceMode", next.voiceMode).apply();
        CarEmbed.sendConfig(next.toBundle(hostIsLight, lastShape));
    }
    public static void syncHostTheme(Context ctx, boolean hostIsLight) { syncHostTheme(ctx, hostIsLight, lastShape, null); }
    public static void syncHostTheme(Context ctx, boolean hostIsLight, String shape, String look) {
        lastShape = shape;
        Bundle b = ensureLoaded(ctx).toBundle(hostIsLight, shape);
        if (look != null) b.putString("look", look);
        CarEmbed.sendConfig(b);
    }
}
