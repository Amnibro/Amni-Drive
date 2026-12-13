package com.amni.drive.launcher;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import com.amni.drive.gate.AppCategory;
import com.amni.drive.media.MediaBrowserHub;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
public final class AppInventory {
    private final Context context;
    public AppInventory(Context context) { this.context = context; }
    public List<AppEntry> loadSync() {
        PackageManager pm = context.getPackageManager();
        Set<String> audioPkgs = MediaBrowserHub.discoverInstalledAudioPackages(context);
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        LinkedHashMap<String, AppEntry> byPkg = new LinkedHashMap<>();
        for (ResolveInfo ri : pm.queryIntentActivities(intent, 0)) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || context.getPackageName().equals(ai.packageName) || byPkg.containsKey(ai.packageName)) continue;
            int system = -1;
            try { system = pm.getApplicationInfo(ai.packageName, 0).category; } catch (Throwable ignored) {}
            AppCategory cat = audioPkgs.contains(ai.packageName) ? AppCategory.MEDIA : AppClassifier.classify(ai.packageName, system);
            CharSequence l = ri.loadLabel(pm);
            byPkg.put(ai.packageName, new AppEntry(ai.packageName, ai.name, l != null ? l.toString() : ai.packageName, cat));
        }
        for (String pkg : audioPkgs) {
            if (byPkg.containsKey(pkg) || context.getPackageName().equals(pkg)) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence l = pm.getApplicationLabel(ai);
                String label = l != null && l.length() > 0 ? l.toString() : pkg.substring(pkg.lastIndexOf('.') + 1);
                Intent li = pm.getLaunchIntentForPackage(pkg);
                String actName = li != null && li.getComponent() != null ? li.getComponent().getClassName() : "";
                byPkg.put(pkg, new AppEntry(pkg, actName, label, AppCategory.MEDIA));
            } catch (Throwable ignored) {}
        }
        List<AppEntry> out = new ArrayList<>(byPkg.values());
        out.sort(Comparator.comparing(a -> a.label.toLowerCase()));
        return out;
    }
}
