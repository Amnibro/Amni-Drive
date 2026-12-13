package com.amni.drive.config;
public final class DriveConfig {
    public static final String PATH_RIDE = "ride";
    public static final String PATH_OWN = "own";
    public static final String PATH_AUTO = "auto";
    public static final DriveConfig DEFAULT = new DriveConfig();
    public final boolean masterGateEnabled;
    public final boolean driverGateEnabled;
    public final boolean rearGateEnabled;
    public final float movingThresholdMps;
    public final long passengerConfirmTimeoutMs;
    public final boolean autoRouteRearDisplay;
    public final boolean autoStartOnPower;
    public final boolean autoStartOnBluetooth;
    public final String carBtMac;
    public final boolean autoEnterCarMode;
    public final boolean autoStartOnCar;
    public final String aaPathMode;
    public final boolean meshBridgeEnabled;
    public final boolean voiceNav;
    public final boolean msgBanner;
    public final boolean msgAutoRead;
    public final boolean huFullscreen;
    public final boolean onboardingCompleted;
    public final boolean autoMutePhoneOnCarAudio;
    public DriveConfig() {
        this(false, false, false, 1.8f, 1800000L, true, false, false, "", true, true, PATH_AUTO, false, true, true, false, true, false, true);
    }
    public DriveConfig(boolean masterGateEnabled, boolean driverGateEnabled, boolean rearGateEnabled, float movingThresholdMps, long passengerConfirmTimeoutMs, boolean autoRouteRearDisplay, boolean autoStartOnPower, boolean autoStartOnBluetooth, String carBtMac, boolean autoEnterCarMode, boolean autoStartOnCar, String aaPathMode, boolean meshBridgeEnabled, boolean voiceNav, boolean msgBanner, boolean msgAutoRead, boolean huFullscreen, boolean onboardingCompleted, boolean autoMutePhoneOnCarAudio) {
        this.masterGateEnabled = masterGateEnabled;
        this.driverGateEnabled = driverGateEnabled;
        this.rearGateEnabled = rearGateEnabled;
        this.movingThresholdMps = movingThresholdMps;
        this.passengerConfirmTimeoutMs = passengerConfirmTimeoutMs;
        this.autoRouteRearDisplay = autoRouteRearDisplay;
        this.autoStartOnPower = autoStartOnPower;
        this.autoStartOnBluetooth = autoStartOnBluetooth;
        this.carBtMac = carBtMac == null ? "" : carBtMac;
        this.autoEnterCarMode = autoEnterCarMode;
        this.autoStartOnCar = autoStartOnCar;
        this.aaPathMode = normalizePath(aaPathMode);
        this.meshBridgeEnabled = meshBridgeEnabled;
        this.voiceNav = voiceNav;
        this.msgBanner = msgBanner;
        this.msgAutoRead = msgAutoRead;
        this.huFullscreen = huFullscreen;
        this.onboardingCompleted = onboardingCompleted;
        this.autoMutePhoneOnCarAudio = autoMutePhoneOnCarAudio;
    }
    public static String normalizePath(String v) {
        if (v == null || v.isEmpty()) return PATH_AUTO;
        String l = v.toLowerCase();
        if (PATH_OWN.equals(l) || "b".equals(l) || "wire".equals(l) || "host".equals(l)) return PATH_OWN;
        if (PATH_RIDE.equals(l) || "a".equals(l) || "gearhead".equals(l)) return PATH_RIDE;
        return PATH_AUTO;
    }
}
