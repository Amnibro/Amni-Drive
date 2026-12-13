package com.amni.drive.map;
import com.amni.drive.diag.PerfCounters;
import com.amni.drive.helium.HeliumCore;
public final class GeoMath {
    public static double lonToTileX(double lon, int z) {
        Double h = HeliumCore.lonToTileX(lon, z);
        return h != null ? h : (lon + 180.0) / 360.0 * (1 << z);
    }
    public static double latToTileY(double lat, int z) {
        Double h = HeliumCore.latToTileY(lat, z);
        if (h != null) return h;
        double rad = Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat)));
        return (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * (1 << z);
    }
    public static double tileXToLon(double x, int z) {
        Double h = HeliumCore.tileXToLon(x, z);
        return h != null ? h : x / (1 << z) * 360.0 - 180.0;
    }
    public static double tileYToLat(double y, int z) {
        Double h = HeliumCore.tileYToLat(y, z);
        if (h != null) return h;
        double n = Math.PI - 2.0 * Math.PI * y / (1 << z);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
    public static double haversineM(double lat1, double lon1, double lat2, double lon2) {
        PerfCounters.geoGate.incrementAndGet();
        PerfCounters.maybeFlush();
        Double h = HeliumCore.haversineMeters(lat1, lon1, lat2, lon2);
        if (h != null) return h;
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        return 2.0 * r * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
    }
}
