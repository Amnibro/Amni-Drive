package com.amni.drive.ui;
import java.util.Arrays;
import java.util.List;
public enum TileLayout {
    AUTO("Auto", "Map Hero smart fit for current screen", 2, "rect"),
    TWIN_CHRONO("Twin Chrono", "Dual circular gauges", 0, "circle"),
    SOLAR_ORBIT("Solar Orbit", "Giant circular map and crescent media wing", 0, "circle"),
    DRUM_3D("3D Roller", "Helium 3D cylindrical dash dial", 0, "rect"),
    ORB_CENTER("Orb & Wings", "Circular compass map and media wing", 0, "circle"),
    HORIZON_DIALS("PiP Orb", "Full-bleed map with floating media orb", 0, "rect"),
    HEX_COCKPIT("Aero Hex HUD", "Chamfered octagonal cockpit pods", 1, "hex"),
    CAPSULE_DECK("Capsule Deck", "Stadium pill pods", 1, "capsule"),
    ASYM_TRIPTYCH("Golden Triptych", "62 / 38 split", 1, "rect"),
    BALANCED("Tri-Cockpit", "58 / 42 split", 2, "rect"),
    SPLIT_50("50 / 50 Split", "Half Map and Half Media", 2, "rect"),
    MAP_FOCUS("Map Hero", "Wide 70% map and compact media", 2, "rect"),
    MEDIA_FOCUS("Theater", "Wide 70% media and companion map", 2, "rect"),
    STACKED("Top / Bottom", "Panoramic top map and bottom media", 2, "rect"),
    MAP_ONLY("Full Map", "Edge-to-edge map", 2, "rect");
    public static final List<TileLayout> CHOICES = Arrays.asList(MAP_FOCUS, SPLIT_50, MEDIA_FOCUS, STACKED, HORIZON_DIALS, MAP_ONLY, TWIN_CHRONO, SOLAR_ORBIT, DRUM_3D);
    public final String label;
    public final String blurb;
    public final int group;
    public final String mapShape;
    TileLayout(String label, String blurb, int group, String mapShape) {
        this.label = label; this.blurb = blurb; this.group = group; this.mapShape = mapShape;
    }
    public TileLayout canonical() {
        if (this == AUTO || this == ASYM_TRIPTYCH) return MAP_FOCUS;
        if (this == ORB_CENTER) return SOLAR_ORBIT;
        if (this == HEX_COCKPIT || this == CAPSULE_DECK || this == BALANCED) return SPLIT_50;
        return this;
    }
    public String mediaShape() {
        TileLayout c = canonical();
        return (c == TWIN_CHRONO || c == HORIZON_DIALS) ? "circle" : "rect";
    }
}
