package com.amni.drive.ui;
import android.os.Bundle;
public final class AmniMapPrefs {
    public final String themeMode, look, vehicle, voiceMode;
    public final long paintHex;
    public final boolean perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls;
    public AmniMapPrefs() {
        this("follow", "auto", "puck", 0xFFC89B4EL, true, true, true, true, true, true, true, false, false, "all");
    }
    public AmniMapPrefs(String themeMode, String look, String vehicle, long paintHex, boolean perspective3d, boolean headingUp, boolean buildings3d, boolean trees3d, boolean bridges3d, boolean terrain, boolean traffic, boolean avoidHighways, boolean avoidTolls, String voiceMode) {
        this.themeMode = themeMode; this.look = look; this.vehicle = vehicle; this.paintHex = paintHex;
        this.perspective3d = perspective3d; this.headingUp = headingUp; this.buildings3d = buildings3d;
        this.trees3d = trees3d; this.bridges3d = bridges3d; this.terrain = terrain; this.traffic = traffic;
        this.avoidHighways = avoidHighways; this.avoidTolls = avoidTolls; this.voiceMode = voiceMode;
    }
    public AmniMapPrefs withThemeMode(String v) { return new AmniMapPrefs(v, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withLook(String v) { return new AmniMapPrefs(themeMode, v, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withVehicle(String v) { return new AmniMapPrefs(themeMode, look, v, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withPaintHex(long v) { return new AmniMapPrefs(themeMode, look, vehicle, v, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withPerspective3d(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, v, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withHeadingUp(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, v, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withBuildings3d(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, v, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withTrees3d(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, v, bridges3d, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withBridges3d(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, v, terrain, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withTerrain(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, v, traffic, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withTraffic(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, v, avoidHighways, avoidTolls, voiceMode); }
    public AmniMapPrefs withAvoidHighways(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, v, avoidTolls, voiceMode); }
    public AmniMapPrefs withAvoidTolls(boolean v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, v, voiceMode); }
    public AmniMapPrefs withVoiceMode(String v) { return new AmniMapPrefs(themeMode, look, vehicle, paintHex, perspective3d, headingUp, buildings3d, trees3d, bridges3d, terrain, traffic, avoidHighways, avoidTolls, v); }
    public String effectiveTheme(boolean hostIsLight) {
        if ("light".equals(themeMode) || "dark".equals(themeMode) || "sunset".equals(themeMode)) return themeMode;
        return hostIsLight ? "light" : "dark";
    }
    public Bundle toBundle(boolean hostIsLight, String shape) {
        Bundle b = new Bundle();
        b.putString("shape", shape);
        b.putString("theme", effectiveTheme(hostIsLight));
        b.putString("look", look);
        b.putString("vehicle", vehicle);
        b.putLong("paint", paintHex);
        b.putBoolean("tilt", perspective3d);
        b.putBoolean("north", !headingUp);
        b.putBoolean("buildings3d", buildings3d);
        b.putBoolean("trees3d", trees3d);
        b.putBoolean("bridges3d", bridges3d);
        b.putBoolean("relief", terrain);
        b.putBoolean("traffic", traffic);
        b.putBoolean("noHw", avoidHighways);
        b.putBoolean("noToll", avoidTolls);
        b.putBoolean("mute", "mute".equals(voiceMode));
        if (!"mute".equals(voiceMode)) b.putString("voiceMode", voiceMode);
        return b;
    }
}
