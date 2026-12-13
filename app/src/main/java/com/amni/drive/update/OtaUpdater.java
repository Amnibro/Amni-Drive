package com.amni.drive.update;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import com.amni.drive.ApkFileProvider;
import com.amni.drive.Bg;
import com.amni.drive.BuildConfig;
import com.amni.drive.MainActivity;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;
public final class OtaUpdater {
    public static final String TAG = "Amni.OTA";
    public static final String FEED_URL = "https://amni-scient.com/drive/android-latest.json";
    public static final String CATALOG_URL = "https://amni-scient.com/drive/apps-catalog.json";
    public static final String SITE_URL = "https://amni-scient.com/amni-drive";
    private static final String PREFS = "amni_ota", KEY_LAST_CHECK = "last_check_ms", KEY_AUTO_CHECK = "auto_check", KEY_LAST_NOTIFIED = "last_notified_tag";
    private static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L, FG_INTERVAL_MS = 45_000L;
    private static final String BUNDLED_META_ASSET = "bundled/amni-map.json", BUNDLED_APK_ASSET = "bundled/amni-map.apk";
    private static final String NOTIF_CHANNEL = "amni_ota_updates";
    private static final int NOTIF_ID = 7409;
    private static volatile long lastFgCheckMs = 0L;
    private static volatile boolean awaitingInstallPerm = false;
    public static final class BundledApkInfo {
        public final String packageName, versionName, sha256;
        public final long versionCode, size;
        public BundledApkInfo(String packageName, long versionCode, String versionName, long size, String sha256) {
            this.packageName = packageName; this.versionCode = versionCode; this.versionName = versionName; this.size = size; this.sha256 = sha256;
        }
    }
    public static final class RemoteRelease {
        public final long versionCode, size;
        public final String versionName, url, notes, sha256;
        public RemoteRelease(long versionCode, String versionName, String url, String notes, String sha256, long size) {
            this.versionCode = versionCode; this.versionName = versionName; this.url = url; this.notes = notes; this.sha256 = sha256; this.size = size;
        }
    }
    public static final class CompanionApp {
        public final String id, name, packageName, emoji, blurb, versionName, downloadUrl, sha256;
        public final long versionCode, size;
        public final boolean carDashNative, requiredForCar;
        public CompanionApp(String id, String name, String packageName, String emoji, String blurb, long versionCode, String versionName, String downloadUrl, String sha256, long size, boolean carDashNative, boolean requiredForCar) {
            this.id = id; this.name = name; this.packageName = packageName; this.emoji = emoji; this.blurb = blurb;
            this.versionCode = versionCode; this.versionName = versionName; this.downloadUrl = downloadUrl;
            this.sha256 = sha256; this.size = size; this.carDashNative = carDashNative; this.requiredForCar = requiredForCar;
        }
    }
    public static final class CompanionAppStatus {
        public final CompanionApp app;
        public final boolean installed, prebundled;
        public final long installedVersionCode;
        public final String installedVersionName;
        public CompanionAppStatus(CompanionApp app, boolean installed, long installedVersionCode, String installedVersionName, boolean prebundled) {
            this.app = app; this.installed = installed; this.installedVersionCode = installedVersionCode; this.installedVersionName = installedVersionName; this.prebundled = prebundled;
        }
        public boolean updateAvailable() { return installed && app.versionCode > 0L && app.versionCode > installedVersionCode; }
    }
    public static final class OtaState {
        public final boolean checking, autoCheckEnabled, selfUpdateAvailable;
        public final long currentVersionCode, lastCheckedMs;
        public final String currentVersionName, downloadingId, statusMsg, errorMsg, pendingInstallApkPath;
        public final float downloadProgress;
        public final RemoteRelease selfRelease;
        public final BundledApkInfo bundledMap;
        public final List<CompanionAppStatus> apps;
        public OtaState() {
            this(false, true, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, null, false, null, Collections.emptyList(), null, 0f, null, null, null, 0L);
        }
        public OtaState(boolean checking, boolean autoCheckEnabled, long currentVersionCode, String currentVersionName, RemoteRelease selfRelease, boolean selfUpdateAvailable, BundledApkInfo bundledMap, List<CompanionAppStatus> apps, String downloadingId, float downloadProgress, String statusMsg, String errorMsg, String pendingInstallApkPath, long lastCheckedMs) {
            this.checking = checking; this.autoCheckEnabled = autoCheckEnabled; this.currentVersionCode = currentVersionCode; this.currentVersionName = currentVersionName;
            this.selfRelease = selfRelease; this.selfUpdateAvailable = selfUpdateAvailable; this.bundledMap = bundledMap; this.apps = apps;
            this.downloadingId = downloadingId; this.downloadProgress = downloadProgress; this.statusMsg = statusMsg; this.errorMsg = errorMsg;
            this.pendingInstallApkPath = pendingInstallApkPath; this.lastCheckedMs = lastCheckedMs;
        }
        public int totalUpdatesCount() {
            int c = selfUpdateAvailable ? 1 : 0;
            for (CompanionAppStatus a : apps) if (a.updateAvailable()) c++;
            return c;
        }
        public boolean bundledMapMissing() {
            if (bundledMap == null) return false;
            for (CompanionAppStatus a : apps) if ("amni-map".equals(a.app.id)) return !a.installed;
            return false;
        }
        public boolean bundledMapUpdateReady() {
            if (bundledMap == null) return false;
            for (CompanionAppStatus a : apps) if ("amni-map".equals(a.app.id)) return a.installed && a.installedVersionCode < bundledMap.versionCode;
            return false;
        }
        public boolean hasActionableBanner() {
            return totalUpdatesCount() > 0 || bundledMapMissing() || downloadingId != null || pendingInstallApkPath != null;
        }
    }
    public static final List<CompanionApp> FALLBACK_CATALOG = Arrays.asList(
        new CompanionApp("amni-map", "Amni-Map", "com.amniscient.map", "MAP", "Zero-Pairip Play-signed 3D car-tile navigation - 3D buildings, trees, bridges, vehicles & offline maps", 42L, "2.15.3", "https://amni-scient.com/downloads/amni-map.apk", "", 0L, true, true),
        new CompanionApp("amni-browse", "Amni-Browse", "com.amniscient.browse", "WEB", "1 MB privacy-first browser with pop-up & tracker shield", 13L, "0.17.2", "https://amni-scient.com/downloads/amni-browse.apk", "", 0L, false, false),
        new CompanionApp("amni-haven", "Amni-Haven", "com.havenapp.mobile", "MSG", "Self-hosted private chat, voice/video calls & encrypted DMs", 80901L, "8.9.1", "https://amni-scient.com/downloads/Haven-latest.apk", "", 0L, false, false),
        new CompanionApp("amni-chat", "Amni-Chat", "com.amniscient.chat", "ENC", "End-to-end encrypted messenger & calls with offline Bluetooth mesh", 288L, "1.1.1", "https://amni-scient.com/downloads/amni-chat-beta.apk", "", 0L, false, false),
        new CompanionApp("amni-type", "Amni-Type", "com.amniscient.type", "KBD", "Private on-device swipe keyboard - nothing leaves your phone", 46L, "0.16.3", "https://amni-scient.com/downloads/amni-type.apk", "", 0L, false, false),
        new CompanionApp("amni-price", "Amni-Price", "com.amniscient.price", "TAG", "Scan shelf tags & receipts to compare real store prices", 1L, "latest", "https://amni-scient.com/downloads/amni-price.apk", "", 0L, false, false),
        new CompanionApp("hedgedoc", "HedgeDoc", "org.hedgedoc.android", "DOC", "Native Android client for your HedgeDoc notes server", 121L, "1.2.1", "https://github.com/Amnibro/hedgedoc-android/releases/latest/download/hedgedoc-android-signed.apk", "", 0L, false, false)
    );
    public static final StateBox<OtaState> state = new StateBox<>(new OtaState());
    public static BundledApkInfo readBundledAmniMap(Context ctx) {
        try {
            String[] list = ctx.getApplicationContext().getAssets().list("bundled");
            boolean hasApk = false;
            if (list != null) for (String s : list) if ("amni-map.apk".equals(s)) { hasApk = true; break; }
            if (!hasApk) return null;
            byte[] raw;
            try (InputStream in = ctx.getApplicationContext().getAssets().open(BUNDLED_META_ASSET)) { raw = readAll(in); }
            JSONObject j = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            return new BundledApkInfo(j.optString("packageName", "com.amniscient.map"), j.optLong("versionCode", 37L), j.optString("versionName", "2.14.0"), j.optLong("size", 0L), j.optString("sha256", ""));
        } catch (Throwable ignored) { return null; }
    }
    private static List<CompanionApp> mergeBundled(List<CompanionApp> catalog, BundledApkInfo b) {
        if (b == null) return catalog;
        List<CompanionApp> out = new ArrayList<>(catalog.size());
        for (CompanionApp a : catalog) {
            if ("amni-map".equals(a.id) && b.versionCode >= a.versionCode) {
                out.add(new CompanionApp(a.id, a.name, a.packageName, a.emoji, a.blurb, b.versionCode, b.versionName, a.downloadUrl, b.sha256.trim().isEmpty() ? a.sha256 : b.sha256, b.size > 0L ? b.size : a.size, a.carDashNative, a.requiredForCar));
            } else out.add(a);
        }
        return out;
    }
    public static boolean isAutoCheckEnabled(Context ctx) { return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_CHECK, true); }
    public static void setAutoCheckEnabled(Context ctx, boolean enabled) {
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply();
        OtaState cur = state.get();
        state.set(new OtaState(cur.checking, enabled, cur.currentVersionCode, cur.currentVersionName, cur.selfRelease, cur.selfUpdateAvailable, cur.bundledMap, cur.apps, cur.downloadingId, cur.downloadProgress, cur.statusMsg, cur.errorMsg, cur.pendingInstallApkPath, cur.lastCheckedMs));
    }
    public static void refreshInstalled(Context ctx) {
        List<CompanionApp> cat = new ArrayList<>();
        for (CompanionAppStatus st : state.get().apps) cat.add(st.app);
        refreshInstalled(ctx, cat.isEmpty() ? FALLBACK_CATALOG : cat);
    }
    public static void refreshInstalled(Context ctx, List<CompanionApp> catalog) {
        Context appCtx = ctx.getApplicationContext();
        PackageManager pm = appCtx.getPackageManager();
        BundledApkInfo bundled = readBundledAmniMap(appCtx);
        List<CompanionApp> merged = mergeBundled(catalog, bundled);
        long[] selfCode = new long[] { BuildConfig.VERSION_CODE };
        String[] selfName = new String[] { BuildConfig.VERSION_NAME };
        readInstalled(pm, appCtx.getPackageName(), selfCode, selfName);
        List<CompanionAppStatus> statuses = buildStatuses(pm, merged, bundled);
        OtaState cur = state.get();
        boolean selfAvail = cur.selfRelease != null && cur.selfRelease.versionCode > selfCode[0];
        state.set(new OtaState(cur.checking, isAutoCheckEnabled(appCtx), selfCode[0], selfName[0], cur.selfRelease, selfAvail, bundled, statuses, cur.downloadingId, cur.downloadProgress, cur.statusMsg, cur.errorMsg, cur.pendingInstallApkPath, cur.lastCheckedMs));
    }
    public static void checkOnForeground(Context ctx) {
        refreshInstalled(ctx);
        if (!isAutoCheckEnabled(ctx)) return;
        long now = System.currentTimeMillis();
        if (now - lastFgCheckMs < FG_INTERVAL_MS) return;
        lastFgCheckMs = now;
        checkForUpdates(ctx, true);
    }
    public static void checkIfDue(Context ctx) {
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean enabled = prefs.getBoolean(KEY_AUTO_CHECK, true);
        refreshInstalled(ctx);
        if (!enabled) return;
        long last = prefs.getLong(KEY_LAST_CHECK, 0L);
        if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) { checkOnForeground(ctx); return; }
        checkForUpdates(ctx, true);
    }
    public static void checkForUpdates(Context ctx, boolean quiet) {
        Context appCtx = ctx.getApplicationContext();
        BundledApkInfo bundled = readBundledAmniMap(appCtx);
        OtaState s0 = state.get();
        state.set(new OtaState(true, s0.autoCheckEnabled, s0.currentVersionCode, s0.currentVersionName, s0.selfRelease, s0.selfUpdateAvailable, bundled, s0.apps, s0.downloadingId, s0.downloadProgress, quiet ? s0.statusMsg : "Checking amni-scient.com for OTA updates...", null, s0.pendingInstallApkPath, s0.lastCheckedMs));
        PackageManager pm = appCtx.getPackageManager();
        long[] selfCode = new long[] { BuildConfig.VERSION_CODE };
        String[] selfName = new String[] { BuildConfig.VERSION_NAME };
        readInstalled(pm, appCtx.getPackageName(), selfCode, selfName);
        RemoteRelease selfRel = s0.selfRelease;
        List<CompanionApp> catalog = FALLBACK_CATALOG;
        String err = null;
        long cb = System.currentTimeMillis() / 15_000L;
        try {
            selfRel = parseReleaseJson(fetchText(FEED_URL + "?cb=" + cb));
        } catch (Throwable t) {
            err = "Could not reach OTA feed: " + t.getMessage();
            Log.w(TAG, "feed check failed: " + t.getMessage());
        }
        try {
            List<CompanionApp> parsed = parseCatalogJson(fetchText(CATALOG_URL + "?cb=" + cb));
            if (!parsed.isEmpty()) catalog = parsed;
        } catch (Throwable t) { Log.w(TAG, "catalog fetch failed: " + t.getMessage()); }
        List<CompanionApp> merged = mergeBundled(catalog, bundled);
        long now = System.currentTimeMillis();
        lastFgCheckMs = now;
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST_CHECK, now).apply();
        List<CompanionAppStatus> statuses = buildStatuses(pm, merged, bundled);
        boolean selfAvail = selfRel != null && selfRel.versionCode > selfCode[0];
        int appUpdates = 0;
        for (CompanionAppStatus st : statuses) if (st.updateAvailable()) appUpdates++;
        String summary = err != null ? null : selfAvail ? "Amni-Drive v" + selfRel.versionName + " is ready to install OTA" : appUpdates > 0 ? appUpdates + " Amni companion app update" + (appUpdates > 1 ? "s" : "") + " ready" : !quiet ? "Everything is up to date (v" + selfName[0] + ")" : null;
        OtaState cur = state.get();
        state.set(new OtaState(false, isAutoCheckEnabled(appCtx), selfCode[0], selfName[0], selfRel, selfAvail, bundled, statuses, cur.downloadingId, cur.downloadProgress, summary, quiet ? null : err, cur.pendingInstallApkPath, now));
        if (selfAvail && selfRel != null) {
            maybePostSystemNotification(appCtx, "drive_" + selfRel.versionCode, "Amni-Drive v" + selfRel.versionName + " Update Ready", selfRel.notes.trim().isEmpty() ? "Tap to install the signed OTA update in one tap." : selfRel.notes);
        } else {
            for (CompanionAppStatus st : statuses) {
                if ("amni-map".equals(st.app.id) && st.updateAvailable()) {
                    maybePostSystemNotification(appCtx, "map_" + st.app.versionCode, "Amni-Map v" + st.app.versionName + " Update Ready", st.prebundled ? "Included inside Amni-Drive - tap for instant offline install." : "Tap to install the companion 3D map update.");
                    break;
                }
            }
        }
    }
    private static List<CompanionAppStatus> buildStatuses(PackageManager pm, List<CompanionApp> merged, BundledApkInfo bundled) {
        List<CompanionAppStatus> out = new ArrayList<>(merged.size());
        for (CompanionApp app : merged) {
            long[] vc = new long[] { 0L };
            String[] vn = new String[] { null };
            boolean inst = readInstalled(pm, app.packageName, vc, vn);
            boolean pre = "amni-map".equals(app.id) && bundled != null && bundled.versionCode >= app.versionCode;
            out.add(new CompanionAppStatus(app, inst, vc[0], vn[0], pre));
        }
        return out;
    }
    @SuppressWarnings("deprecation")
    private static boolean readInstalled(PackageManager pm, String pkg, long[] outCode, String[] outName) {
        try {
            PackageInfo info = Build.VERSION.SDK_INT >= 33 ? pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) : pm.getPackageInfo(pkg, 0);
            long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            outCode[0] = code;
            outName[0] = info.versionName != null ? info.versionName : String.valueOf(code);
            return true;
        } catch (Throwable ignored) { return false; }
    }
    private static void maybePostSystemNotification(Context appCtx, String tag, String title, String body) {
        try {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (tag.equals(prefs.getString(KEY_LAST_NOTIFIED, null))) return;
            NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
            if (nm == null) return;
            nm.createNotificationChannel(new NotificationChannel(NOTIF_CHANNEL, "Amni-Drive Updates", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent pi = PendingIntent.getActivity(appCtx, NOTIF_ID, new Intent(appCtx, MainActivity.class).putExtra(MainActivity.EXTRA_OPEN_OTA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(appCtx, NOTIF_CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi).build();
            nm.notify(NOTIF_ID, n);
            prefs.edit().putString(KEY_LAST_NOTIFIED, tag).apply();
        } catch (Throwable ignored) {}
    }
    private static Activity findActivity(Context ctx) {
        Context cur = ctx;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) return (Activity) cur;
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return cur instanceof Activity ? (Activity) cur : null;
    }
    public static void onHostResume(Context ctx) {
        refreshInstalled(ctx);
        OtaState cur = state.get();
        String path = cur.pendingInstallApkPath;
        if (path != null && path.endsWith("amni-map.apk")) {
            for (CompanionAppStatus st : cur.apps) {
                if ("amni-map".equals(st.app.id) && st.installed && !st.updateAvailable()) {
                    awaitingInstallPerm = false;
                    state.set(new OtaState(cur.checking, cur.autoCheckEnabled, cur.currentVersionCode, cur.currentVersionName, cur.selfRelease, cur.selfUpdateAvailable, cur.bundledMap, cur.apps, cur.downloadingId, cur.downloadProgress, null, null, null, cur.lastCheckedMs));
                    return;
                }
            }
        }
        if (awaitingInstallPerm && path != null && ctx.getPackageManager().canRequestPackageInstalls()) {
            awaitingInstallPerm = false;
            resumePendingInstall(ctx);
        }
    }
    private static void postActionInstallNotification(Context appCtx, String label, String body) {
        try {
            String ch = "amni_ota_action";
            NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
            if (nm == null) return;
            nm.createNotificationChannel(new NotificationChannel(ch, "Amni-Drive Ready Installs", NotificationManager.IMPORTANCE_HIGH));
            PendingIntent pi = PendingIntent.getActivity(appCtx, NOTIF_ID + 1, new Intent(appCtx, MainActivity.class).putExtra(MainActivity.EXTRA_INSTALL_PENDING, true).putExtra(MainActivity.EXTRA_OPEN_OTA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(appCtx, ch).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Install " + label).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi).build();
            nm.notify(NOTIF_ID + 1, n);
        } catch (Throwable ignored) {}
    }
    public static boolean installBundledAmniMap(Context ctx) {
        Context appCtx = ctx.getApplicationContext();
        BundledApkInfo b = readBundledAmniMap(appCtx);
        if (b == null || state.get().downloadingId != null) return false;
        String label = "Amni-Map v" + b.versionName + " (Built-In)";
        setDlState("amni-map", 0.25f, "Preparing built-in " + label + "...", null, null);
        try {
            File otaDir = new File(appCtx.getCacheDir(), "ota");
            otaDir.mkdirs();
            File apkFile = new File(otaDir, "amni-map.apk");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long copied = 0L, total = Math.max(1L, b.size);
            try (InputStream in = appCtx.getAssets().open(BUNDLED_APK_ASSET); FileOutputStream out = new FileOutputStream(apkFile)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    md.update(buf, 0, n);
                    copied += n;
                    setDlProgress(Math.max(0.1f, Math.min(0.99f, (float) copied / total)));
                }
                out.flush();
            }
            String gotSha = toHex(md.digest());
            if (!b.sha256.trim().isEmpty() && !gotSha.equalsIgnoreCase(b.sha256.trim())) {
                apkFile.delete();
                throw new IllegalStateException("Bundled Amni-Map SHA-256 mismatch");
            }
            setDlState(null, 1f, label + " ready - tap Install in Android prompt", null, apkFile.getAbsolutePath());
            return launchApkInstaller(ctx, apkFile, label);
        } catch (Throwable t) {
            Log.w(TAG, "installBundledAmniMap failed: " + t.getMessage());
            setDlState(null, 0f, null, "Built-in Amni-Map install failed: " + t.getMessage(), null);
            return false;
        }
    }
    public static boolean installPrimaryAction(Context ctx) {
        OtaState cur = state.get();
        if (cur.downloadingId != null) return true;
        if (cur.pendingInstallApkPath != null) return resumePendingInstall(ctx);
        if (!cur.hasActionableBanner() || cur.errorMsg != null) checkForUpdates(ctx, false);
        OtaState st = state.get();
        if (st.pendingInstallApkPath != null) return resumePendingInstall(ctx);
        if (!ctx.getApplicationContext().getPackageManager().canRequestPackageInstalls()) {
            Activity act = findActivity(ctx);
            if (act != null) {
                awaitingInstallPerm = true;
                Bg.ui(() -> { try { act.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.getPackageName()))); } catch (Throwable ignored) {} });
            }
        }
        if (st.selfUpdateAvailable && st.selfRelease != null) {
            return downloadAndInstall(ctx, "amni-drive", "Amni-Drive v" + st.selfRelease.versionName, st.selfRelease.url, st.selfRelease.sha256);
        }
        for (CompanionAppStatus a : st.apps) {
            if ("amni-map".equals(a.app.id) && (!a.installed || a.updateAvailable())) {
                return downloadAndInstall(ctx, a.app.id, a.app.name + " v" + a.app.versionName, a.app.downloadUrl, a.app.sha256);
            }
        }
        for (CompanionAppStatus a : st.apps) {
            if (a.updateAvailable()) return downloadAndInstall(ctx, a.app.id, a.app.name + " v" + a.app.versionName, a.app.downloadUrl, a.app.sha256);
        }
        return false;
    }
    public static boolean downloadAndInstall(Context ctx, String id, String label, String url, String expectedSha256) {
        Context appCtx = ctx.getApplicationContext();
        if ("amni-map".equals(id)) {
            BundledApkInfo b = readBundledAmniMap(appCtx);
            long remoteTarget = 0L;
            for (CompanionAppStatus a : state.get().apps) if ("amni-map".equals(a.app.id)) { remoteTarget = a.app.versionCode; break; }
            if (b != null && b.versionCode >= remoteTarget) return installBundledAmniMap(ctx);
        }
        if (state.get().downloadingId != null) return false;
        setDlState(id, 0.02f, "Downloading " + label + "...", null, state.get().pendingInstallApkPath);
        try {
            File otaDir = new File(appCtx.getCacheDir(), "ota");
            otaDir.mkdirs();
            String safeName = id.replaceAll("[^a-zA-Z0-9._-]", "_");
            File tmpFile = new File(otaDir, safeName + ".apk.part");
            File apkFile = new File(otaDir, safeName + ".apk");
            if (tmpFile.exists()) tmpFile.delete();
            String sha = downloadWithRedirects(url, tmpFile, frac -> setDlProgress(Math.max(0.02f, Math.min(0.99f, frac))));
            String exp = expectedSha256 == null ? "" : expectedSha256.trim().toLowerCase();
            if (!exp.isEmpty() && !sha.equalsIgnoreCase(exp)) {
                tmpFile.delete();
                throw new IllegalStateException("SHA-256 verification failed");
            }
            if (apkFile.exists()) apkFile.delete();
            if (!tmpFile.renameTo(apkFile)) {
                try (InputStream in = new java.io.FileInputStream(tmpFile); FileOutputStream out = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                tmpFile.delete();
            }
            setDlState(null, 1f, label + " verified - launching installer...", null, apkFile.getAbsolutePath());
            return launchApkInstaller(ctx, apkFile, label);
        } catch (Throwable t) {
            Log.w(TAG, "downloadAndInstall(" + id + ") failed: " + t.getMessage());
            if ("amni-map".equals(id) && readBundledAmniMap(appCtx) != null) {
                setDlState(null, 0f, null, null, null);
                return installBundledAmniMap(ctx);
            }
            setDlState(null, 0f, null, label + " download failed: " + t.getMessage(), null);
            return false;
        }
    }
    public static boolean resumePendingInstall(Context ctx) {
        String path = state.get().pendingInstallApkPath;
        if (path == null) return false;
        File f = new File(path);
        if (!f.exists()) { setDlState(null, 0f, state.get().statusMsg, state.get().errorMsg, null); return false; }
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return launchApkInstaller(ctx, f, dot > 0 ? n.substring(0, dot) : n);
    }
    private static boolean launchApkInstaller(Context ctx, File apkFile, String label) {
        Context appCtx = ctx.getApplicationContext();
        Activity act = findActivity(ctx);
        if (!appCtx.getPackageManager().canRequestPackageInstalls()) {
            awaitingInstallPerm = true;
            setDlState(null, 1f, act != null ? "ALLOW INSTALL SOURCE - THEN TAP HERE" : "UNLOCK PHONE TO ALLOW INSTALL", null, apkFile.getAbsolutePath());
            Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + appCtx.getPackageName()));
            if (act != null) Bg.ui(() -> { try { act.startActivity(permIntent); } catch (Throwable ignored) {} });
            else {
                postActionInstallNotification(appCtx, label, "Tap to allow Amni-Drive updates and install " + label + ".");
                startOnPhoneDisplay(appCtx, permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return false;
        }
        Uri uri = ApkFileProvider.uriForFile(appCtx, apkFile);
        Intent installIntent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (act != null) {
            Bg.ui(() -> { try { act.startActivity(installIntent); } catch (Throwable ignored) {} });
            awaitingInstallPerm = false;
            setDlState(null, 1f, "Installer opened for " + label, null, null);
            return true;
        }
        postActionInstallNotification(appCtx, label, "Tap on phone to confirm installing " + label + ".");
        startOnPhoneDisplay(appCtx, new Intent(appCtx, MainActivity.class).putExtra(MainActivity.EXTRA_INSTALL_PENDING, true).putExtra(MainActivity.EXTRA_OPEN_OTA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        setDlState(null, 1f, "UNLOCK PHONE TO FINISH INSTALL", null, apkFile.getAbsolutePath());
        return true;
    }
    private static boolean startOnPhoneDisplay(Context appCtx, Intent intent) {
        try {
            appCtx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            return true;
        } catch (Throwable t) { Log.w(TAG, "startActivity failed: " + t.getMessage()); return false; }
    }
    private static void setDlState(String dlId, float prog, String status, String err, String pending) {
        OtaState cur = state.get();
        state.set(new OtaState(cur.checking, cur.autoCheckEnabled, cur.currentVersionCode, cur.currentVersionName, cur.selfRelease, cur.selfUpdateAvailable, cur.bundledMap, cur.apps, dlId, prog, status, err, pending, cur.lastCheckedMs));
    }
    private static void setDlProgress(float prog) {
        OtaState cur = state.get();
        state.set(new OtaState(cur.checking, cur.autoCheckEnabled, cur.currentVersionCode, cur.currentVersionName, cur.selfRelease, cur.selfUpdateAvailable, cur.bundledMap, cur.apps, cur.downloadingId, prog, cur.statusMsg, cur.errorMsg, cur.pendingInstallApkPath, cur.lastCheckedMs));
    }
    public static RemoteRelease parseReleaseJson(String raw) {
        String he = HeliumCore.parseOtaRelease(raw);
        if (he != null && !he.isEmpty()) {
            String[] p = he.split("\t", -1);
            if (p.length >= 6) {
                try {
                    return new RemoteRelease(Long.parseLong(p[0]), p[1], p[2], p[5], p[3], Long.parseLong(p[4]));
                } catch (Throwable ignored) {}
            }
        }
        try {
            JSONObject j = new JSONObject(raw);
            long code = j.optLong("versionCode", 0L);
            String name = j.optString("versionName", "").trim();
            String url = j.optString("url", "").trim();
            if (code <= 0L || name.isEmpty() || url.isEmpty()) return null;
            return new RemoteRelease(code, name, url, j.optString("notes", ""), j.optString("sha256", ""), j.optLong("size", 0L));
        } catch (Throwable ignored) { return null; }
    }
    public static List<CompanionApp> parseCatalogJson(String raw) {
        String he = HeliumCore.parseOtaCatalog(raw);
        if (he != null && !he.isEmpty()) {
            List<CompanionApp> out = new ArrayList<>();
            for (String line : he.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split("\t", -1);
                if (p.length >= 12) {
                    try {
                        out.add(new CompanionApp(p[0], p[1], p[2], p[3], p[4], Long.parseLong(p[5]), p[6], p[7], p[8], Long.parseLong(p[9]), "1".equals(p[10]), "1".equals(p[11])));
                    } catch (Throwable ignored) {}
                }
            }
            if (!out.isEmpty()) return out;
        }
        List<CompanionApp> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONObject(raw).optJSONArray("apps");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim(), name = o.optString("name", "").trim(), pkg = o.optString("packageName", "").trim(), dl = o.optString("downloadUrl", "").trim();
                if (id.isEmpty() || name.isEmpty() || pkg.isEmpty() || dl.isEmpty()) continue;
                String rawBadge = o.optString("emoji", "").trim();
                StringBuilder badge = new StringBuilder();
                for (int k = 0; k < rawBadge.length() && badge.length() < 4; k++) { char c = rawBadge.charAt(k); if (c >= 33 && c <= 126) badge.append(c); }
                out.add(new CompanionApp(id, name, pkg, badge.length() > 0 ? badge.toString() : "APP", o.optString("blurb", ""), o.optLong("versionCode", 0L), o.optString("versionName", ""), dl, o.optString("sha256", ""), o.optLong("size", 0L), o.optBoolean("carDashNative", false), o.optBoolean("requiredForCar", false)));
            }
        } catch (Throwable ignored) {}
        return out;
    }
    public static String sha256Hex(byte[] bytes) {
        String he = HeliumCore.sha256Hex(bytes);
        if (he != null && he.length() == 64) return he;
        try { return toHex(MessageDigest.getInstance("SHA-256").digest(bytes)); } catch (Throwable ignored) { return ""; }
    }
    private static String toHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format("%02x", x & 0xFF));
        return sb.toString();
    }
    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }
    private static HttpURLConnection openFollowingRedirects(String startUrl) throws Exception {
        String cur = startUrl;
        for (int i = 0; i < 8; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(cur).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "Amni-Drive/" + BuildConfig.VERSION_NAME + " (Android)");
            conn.setRequestProperty("Cache-Control", "no-cache");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) throw new IllegalStateException("Redirect missing Location");
                cur = new URL(new URL(cur), loc).toString();
            } else {
                if (code < 200 || code >= 300) { conn.disconnect(); throw new IllegalStateException("HTTP " + code); }
                return conn;
            }
        }
        throw new IllegalStateException("Too many redirects");
    }
    private static String fetchText(String url) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(url);
        try (InputStream in = conn.getInputStream()) { return new String(readAll(in), StandardCharsets.UTF_8); } finally { conn.disconnect(); }
    }
    private static String downloadWithRedirects(String url, File dest, Consumer<Float> onProgress) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(url);
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
            long total = conn.getContentLengthLong(), readTotal = 0L;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                md.update(buf, 0, n);
                readTotal += n;
                if (total > 0L) onProgress.accept((float) readTotal / total);
            }
            out.flush();
            return toHex(md.digest());
        } finally { conn.disconnect(); }
    }
}
