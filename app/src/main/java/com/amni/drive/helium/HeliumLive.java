package com.amni.drive.helium;
public final class HeliumLive {
    private static final String[] DIRS = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };
    public static String compass(float bearing) {
        Integer idx = HeliumCore.cardinalIdx(bearing);
        int i = idx != null ? idx : ((int) ((((bearing % 360f) + 360f) % 360f) / 45f + 0.5f) % 8);
        return DIRS[Math.max(0, Math.min(7, i))];
    }
    public static String navLine(boolean hasFix, Float bearing, Integer mph) {
        return !hasFix ? "No GPS fix yet"
            : bearing != null && mph != null ? "HEADING " + compass(bearing) + " · " + mph + " MPH"
            : bearing != null ? "HEADING " + compass(bearing)
            : "GPS fix · not moving";
    }
}
