package com.amni.drive.ui;
public enum AppLauncherShape {
    AUTO("Match Layout", "*"),
    ORBITAL("Rotary Wheel", "O"),
    MEDALLION("Circular Orbs", "o"),
    HONEYCOMB("Hex Honeycomb", "H"),
    CAPSULE("Stadium Pills", "P"),
    CLASSIC("Rounded Grid", "#");
    public final String label;
    public final String glyph;
    AppLauncherShape(String label, String glyph) { this.label = label; this.glyph = glyph; }
    public AppLauncherShape resolve(TileLayout layout) {
        if (this != AUTO) return this;
        if (layout == TileLayout.TWIN_CHRONO || layout == TileLayout.SOLAR_ORBIT) return ORBITAL;
        if (layout == TileLayout.HEX_COCKPIT) return HONEYCOMB;
        if (layout == TileLayout.CAPSULE_DECK) return CAPSULE;
        return MEDALLION;
    }
}
