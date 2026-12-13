package com.amni.drive.config;
import android.content.Context;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.io.File;
public final class ConfigStore {
    private static final int SLOT = 0;
    private static volatile boolean opened;
    private static final StateBox<DriveConfig> shared = new StateBox<>(new DriveConfig());
    public final StateBox<DriveConfig> config = shared;
    public ConfigStore(Context context) {
        ensureOpen(context.getApplicationContext());
    }
    private static synchronized void ensureOpen(Context app) {
        if (opened) return;
        File dir = new File(app.getFilesDir(), "he_store");
        dir.mkdirs();
        File storeFile = new File(dir, "amni_drive.kv");
        File legacyPb = new File(new File(app.getFilesDir(), "datastore"), "amni_drive.preferences_pb");
        HeliumCore.storeOpen(SLOT, storeFile.getAbsolutePath(), legacyPb.getAbsolutePath());
        opened = true;
        shared.set(readCurrent());
    }
    private static boolean getBool(String k, boolean def) {
        String v = HeliumCore.storeGet(SLOT, k);
        return v == null ? def : ("1".equals(v) || "true".equalsIgnoreCase(v));
    }
    private static float getFloat(String k, float def) {
        String v = HeliumCore.storeGet(SLOT, k);
        if (v == null) return def;
        try { return Float.parseFloat(v); } catch (Throwable ignored) { return def; }
    }
    private static long getLong(String k, long def) {
        String v = HeliumCore.storeGet(SLOT, k);
        if (v == null) return def;
        try { return Long.parseLong(v); } catch (Throwable ignored) { return def; }
    }
    private static String getStr(String k, String def) {
        String v = HeliumCore.storeGet(SLOT, k);
        return v == null ? def : v;
    }
    private static DriveConfig readCurrent() {
        return new DriveConfig(
            getBool("master", false),
            getBool("driver", false),
            getBool("rear", false),
            getFloat("threshold", 1.8f),
            getLong("timeout", 1800000L),
            getBool("autoroute", true),
            getBool("autopower", false),
            getBool("autobt", false),
            getStr("carmac", ""),
            getBool("carmode", true),
            getBool("autocar", true),
            DriveConfig.normalizePath(getStr("aapath", DriveConfig.PATH_AUTO)),
            getBool("meshbridge", false),
            getBool("voicenav", true),
            getBool("msgbanner", true),
            getBool("msgread", false),
            getBool("hufullscreen", true),
            getBool("onboarding_completed_v13", false),
            getBool("auto_mute_phone_car_audio", true)
        );
    }
    private static synchronized void put(String k, String v) {
        HeliumCore.storeSet(SLOT, k, v, true);
        shared.set(readCurrent());
    }
    public DriveConfig current() { return shared.get(); }
    public void setMaster(boolean v) { put("master", v ? "1" : "0"); }
    public void setDriver(boolean v) { put("driver", v ? "1" : "0"); }
    public void setRear(boolean v) { put("rear", v ? "1" : "0"); }
    public void setThreshold(float v) { put("threshold", String.valueOf(v)); }
    public void setAutoRoute(boolean v) { put("autoroute", v ? "1" : "0"); }
    public void setAutoPower(boolean v) { put("autopower", v ? "1" : "0"); }
    public void setAutoBt(boolean v) { put("autobt", v ? "1" : "0"); }
    public void setCarMac(String v) { put("carmac", v == null ? "" : v); }
    public void setAutoCarMode(boolean v) { put("carmode", v ? "1" : "0"); }
    public void setAutoStartOnCar(boolean v) { put("autocar", v ? "1" : "0"); }
    public void setAaPathMode(String v) { put("aapath", DriveConfig.normalizePath(v)); }
    public void setMeshBridge(boolean v) { put("meshbridge", v ? "1" : "0"); }
    public void setVoiceNav(boolean v) { put("voicenav", v ? "1" : "0"); }
    public void setMsgBanner(boolean v) { put("msgbanner", v ? "1" : "0"); }
    public void setMsgAutoRead(boolean v) { put("msgread", v ? "1" : "0"); }
    public void setHuFullscreen(boolean v) { put("hufullscreen", v ? "1" : "0"); }
    public void setOnboardingCompleted(boolean v) { put("onboarding_completed_v13", v ? "1" : "0"); }
    public void setAutoMutePhoneOnCarAudio(boolean v) { put("auto_mute_phone_car_audio", v ? "1" : "0"); }
    public synchronized void applyGateOffDefaultOnce() {
        boolean dirty = false;
        if (!getBool("gate_off_default_v13", false)) {
            HeliumCore.storeSet(SLOT, "master", "0", false);
            HeliumCore.storeSet(SLOT, "driver", "0", false);
            HeliumCore.storeSet(SLOT, "gate_off_default_v13", "1", true);
            dirty = true;
        }
        if (!getBool("mesh_off_default_v217", false)) {
            HeliumCore.storeSet(SLOT, "meshbridge", "0", false);
            HeliumCore.storeSet(SLOT, "mesh_off_default_v217", "1", true);
            dirty = true;
        }
        if (!getBool("msgread_off_default_v311", false)) {
            HeliumCore.storeSet(SLOT, "msgread", "0", false);
            HeliumCore.storeSet(SLOT, "msgread_off_default_v311", "1", true);
            dirty = true;
        }
        if (dirty) shared.set(readCurrent());
    }
}
