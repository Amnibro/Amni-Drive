package com.amni.drive.launcher;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import com.amni.drive.gate.AppCategory;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.media.MediaBrowserHub;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
public final class RealApps {
    public enum Mode { EMBED, ENGINE, NEEDS_ENGINE, MISSING }
    private static final String[] HINTS = { "spotify", "youtube", "netflix", "disneyplus", "hulu", "plex", "twitch", "prime", "pandora", "soundcloud", "audible", "podcast", "tunein", "iheart", "deezer", "tidal", "amazon.mp3", "music" };
    private static final Set<String> NOT_MEDIA = new HashSet<>(Arrays.asList("com.google.android.bluetooth", "com.android.bluetooth", "com.google.android.googlequicksearchbox", "com.google.android.apps.googleassistant", "com.android.systemui", "com.android.musicfx", "com.android.providers.media", "com.android.server.telecom", "com.google.android.tts"));
    public static Mode decide(boolean installed, boolean embedCapable, boolean engineReady) {
        Integer ord = HeliumCore.realAppMode(installed, embedCapable, engineReady);
        Mode[] vals = Mode.values();
        if (ord != null && ord >= 0 && ord < vals.length) return vals[ord];
        return !installed ? Mode.MISSING : embedCapable ? Mode.EMBED : engineReady ? Mode.ENGINE : Mode.NEEDS_ENGINE;
    }
    public static boolean isInstalled(Context ctx, String pkg) { try { return ctx.getPackageManager().getLaunchIntentForPackage(pkg) != null; } catch (Throwable ignored) { return false; } }
    public static Mode mode(Context ctx, String pkg) { return decide(isInstalled(ctx, pkg), CarEmbed.supports(ctx, pkg), Boolean.TRUE.equals(CarApps.ready.get())); }
    public static boolean isMediaApp(AppEntry e, Set<String> discovered) {
        if (NOT_MEDIA.contains(e.packageName) || HeliumCore.isSystemNonMediaPkg(e.packageName)) return false;
        if (e.category == AppCategory.MEDIA || e.category == AppCategory.VIDEO || discovered.contains(e.packageName)) return true;
        String low = e.packageName.toLowerCase();
        for (String h : HINTS) if (low.contains(h)) return true;
        return false;
    }
    public static List<AppEntry> mediaApps(Context ctx, List<AppEntry> apps) {
        Set<String> found = Collections.emptySet();
        try { found = MediaBrowserHub.discoverInstalledAudioPackages(ctx); } catch (Throwable ignored) {}
        LinkedHashMap<String, AppEntry> out = new LinkedHashMap<>();
        for (AppEntry e : apps) if (isMediaApp(e, found) && !out.containsKey(e.packageName)) out.put(e.packageName, e);
        List<AppEntry> list = new ArrayList<>(out.values());
        list.sort(Comparator.comparing(a -> a.label.toLowerCase()));
        return list;
    }
    public static void startEngine(Context ctx) { CarApps.probe(); CarEngine.turnOn(ctx.getApplicationContext()); }
    public static boolean openOnPhone(Context ctx, Intent i) {
        try { ctx.getApplicationContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle()); return true; } catch (Throwable ignored) { return false; }
    }
}
