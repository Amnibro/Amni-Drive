package com.amni.drive.launcher;
import com.amni.drive.helium.HeliumCore;
public final class MapEmbedDensity {
    public static final float WIDE_DP = 600f, CLEAR_DP = 624f, MIN_SCALE = 0.7f;
    public static boolean overlaps(int wPx, int hPx, int dpi) { Boolean r = HeliumCore.mapEmbedOverlaps(wPx, hPx, dpi); return r != null && r; }
    public static int dpi(int wPx, int hPx, int deviceDpi) { Integer r = HeliumCore.mapEmbedDpi(wPx, hPx, deviceDpi); return r != null ? r : deviceDpi; }
}
