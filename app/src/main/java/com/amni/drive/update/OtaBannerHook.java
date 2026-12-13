package com.amni.drive.update;
public final class OtaBannerHook {
    public static volatile boolean forceAvailable = false;
    public static boolean actionable(boolean real) { return real || forceAvailable; }
}
