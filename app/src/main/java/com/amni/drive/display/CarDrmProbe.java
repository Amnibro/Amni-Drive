package com.amni.drive.display;
import android.media.MediaDrm;
import android.os.Build;
import java.util.UUID;
public final class CarDrmProbe {
    public static final UUID WIDEVINE_UUID = new UUID(0xEDEF8BA979D64ACEL, 0xA3C827DCD51D21EDL);
    public static final class DrmInfo {
        public final String securityLevel, hdcpLevel, maxHdcpLevel;
        public final boolean widevineAvailable, l1Ready;
        public DrmInfo(boolean widevineAvailable, String securityLevel, String hdcpLevel, String maxHdcpLevel) {
            this.widevineAvailable = widevineAvailable;
            this.securityLevel = securityLevel != null ? securityLevel : "L3";
            this.hdcpLevel = hdcpLevel != null ? hdcpLevel : "Disconnected";
            this.maxHdcpLevel = maxHdcpLevel != null ? maxHdcpLevel : "Unknown";
            this.l1Ready = widevineAvailable && "L1".equalsIgnoreCase(this.securityLevel);
        }
    }
    private static volatile DrmInfo cached;
    private CarDrmProbe() {}
    public static DrmInfo snapshot() {
        DrmInfo cur = cached;
        if (cur != null) return cur;
        MediaDrm drm = null;
        try {
            if (!MediaDrm.isCryptoSchemeSupported(WIDEVINE_UUID)) {
                cur = new DrmInfo(false, "NONE", "None", "None");
                cached = cur;
                return cur;
            }
            drm = new MediaDrm(WIDEVINE_UUID);
            String sec = safeProp(drm, "securityLevel", "L3");
            String hdcp = safeProp(drm, "hdcpLevel", "Disconnected");
            String maxHdcp = safeProp(drm, "maxHdcpLevel", "Unknown");
            cur = new DrmInfo(true, sec, hdcp, maxHdcp);
            cached = cur;
            return cur;
        } catch (Throwable ignored) {
            return new DrmInfo(false, "L3", "Unknown", "Unknown");
        } finally {
            if (drm != null) {
                try {
                    if (Build.VERSION.SDK_INT >= 28) drm.close();
                    else drm.release();
                } catch (Throwable ignored) {}
            }
        }
    }
    public static void refresh() { cached = null; snapshot(); }
    public static String badgeText(boolean physicalDisplay, boolean nonScreenshareFlavor) {
        DrmInfo d = snapshot();
        String wv = d.widevineAvailable ? "WIDEVINE " + d.securityLevel : "W3C EME";
        String path = physicalDisplay ? "HDCP PHYSICAL" : "EME WEBVIEW (L3)";
        return wv + " - " + path + (nonScreenshareFlavor ? " - NO SCREENSHARE" : "");
    }
    private static String safeProp(MediaDrm drm, String key, String fb) {
        try { String v = drm.getPropertyString(key); return (v != null && !v.trim().isEmpty()) ? v.trim() : fb; }
        catch (Throwable ignored) { return fb; }
    }
}
