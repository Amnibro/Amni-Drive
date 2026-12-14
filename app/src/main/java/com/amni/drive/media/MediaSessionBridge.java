package com.amni.drive.media;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.ui.DashChoices;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
public final class MediaSessionBridge {
    private static final String TAG = "Amni.MediaBridge", PREFS_RECENT = "amni_recent_media", ART_FILE = "recent_media_art.png";
    public static final StateBox<NowPlaying> nowPlaying = new StateBox<>(null);
    private static volatile MediaController controller, browserController;
    private static volatile String browserPkg;
    private static volatile List<MediaController> activeControllers = Collections.emptyList();
    private static volatile boolean listenerBound = false;
    private static volatile Context appRef;
    private static volatile String lastSavedKey = "";
    public static final class QueueRow {
        public final long queueId;
        public final BrowseNode node;
        public QueueRow(long queueId, BrowseNode node) { this.queueId = queueId; this.node = node; }
    }
    public static final class CustomAct {
        public final String action, name;
        public CustomAct(String action, String name) { this.action = action; this.name = name; }
    }
    private static final MediaController.Callback controllerCb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { publish(appRef); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { publish(appRef); }
        @Override public void onSessionDestroyed() {
            controller = null;
            NowPlaying cur = nowPlaying.get();
            if (cur != null) nowPlaying.set(cur.withPlaying(false));
            if (appRef != null) refreshSessions(appRef);
        }
    };
    private static final MediaController.Callback browserCb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { publishBrowser(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { publishBrowser(); }
    };
    public static boolean hasAccess(Context ctx) {
        try {
            String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (flat == null || flat.isEmpty()) return false;
            String pkg = ctx.getPackageName();
            for (String entry : flat.split(":")) {
                ComponentName cn = ComponentName.unflattenFromString(entry);
                if (cn != null && pkg.equals(cn.getPackageName())) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
    public static void requestAccess(Context ctx) { try { ctx.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {} }
    public static boolean hasLiveSessionTrack() {
        MediaController c = controller;
        MediaMetadata md = c != null ? c.getMetadata() : null;
        String t = md != null ? md.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
        return t != null && !t.trim().isEmpty() && CarMediaControl.isPlaying(c);
    }
    public static void ensureStarted(Context ctx) { start(ctx); }
    public static void start(Context ctx) {
        Context app = ctx.getApplicationContext();
        appRef = app;
        if (nowPlaying.get() == null) hydratePersisted(app);
        if (hasAccess(app)) {
            MediaSessionManager msm = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName comp = new ComponentName(app, AmniNotifListener.class);
            if (!listenerBound && msm != null) {
                try {
                    msm.addOnActiveSessionsChangedListener(list -> attach(app, list), comp);
                    listenerBound = true;
                    Log.i(TAG, "bridge started");
                } catch (Throwable t) { Log.w(TAG, "start failed " + t.getMessage()); }
            }
            if (msm != null) { try { attach(app, msm.getActiveSessions(comp)); } catch (Throwable ignored) {} }
        }
        if (!hasLiveSessionTrack()) MediaBrowserHub.probeRecentMedia(app, false);
    }
    private static void refreshSessions(Context app) {
        if (hasAccess(app)) {
            MediaSessionManager msm = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName comp = new ComponentName(app, AmniNotifListener.class);
            if (msm != null) { try { attach(app, msm.getActiveSessions(comp)); } catch (Throwable ignored) {} }
        }
        if (!hasLiveSessionTrack()) MediaBrowserHub.probeRecentMedia(app, false);
    }
    private static int controllerScore(MediaController c) {
        PlaybackState ps = c.getPlaybackState();
        MediaMetadata md = c.getMetadata();
        int st = ps != null ? ps.getState() : 0;
        String title = md != null ? md.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
        boolean hasTitle = title != null && !title.trim().isEmpty();
        return st == PlaybackState.STATE_PLAYING && hasTitle ? 5 : st == PlaybackState.STATE_PLAYING ? 4 : st == PlaybackState.STATE_PAUSED && hasTitle ? 3 : hasTitle ? 2 : st == PlaybackState.STATE_PAUSED ? 1 : 0;
    }
    private static void attach(Context ctx, List<MediaController> list) {
        List<MediaController> filtered = new ArrayList<>();
        if (list != null) {
            for (MediaController c : list) if (c != null && !ctx.getPackageName().equals(c.getPackageName()) && !MediaBrowserHub.isExcludedPkg(c.getPackageName())) filtered.add(c);
        }
        String pref = DashChoices.mediaPkg(ctx);
        int n = filtered.size();
        int[] scores = new int[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            MediaController c = filtered.get(i);
            scores[i] = controllerScore(c) * 2 + (pref != null && pref.equals(c.getPackageName()) ? 1 : 0);
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Integer.compare(scores[b], scores[a]));
        List<MediaController> sorted = new ArrayList<>(n);
        for (int i = 0; i < n; i++) sorted.add(filtered.get(order[i]));
        activeControllers = sorted;
        MediaController best = sorted.isEmpty() ? null : sorted.get(0);
        if (controller != null) { try { controller.unregisterCallback(controllerCb); } catch (Throwable ignored) {} }
        controller = best;
        if (best != null) { try { best.registerCallback(controllerCb); } catch (Throwable ignored) {} }
        publish(ctx);
    }
    public static boolean bindBrowserController(Context app, String pkg, String label, MediaController mc) {
        if (MediaBrowserHub.isExcludedPkg(pkg) || mc == null) return false;
        MediaMetadata md = mc.getMetadata();
        String title = null;
        if (md != null) {
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
            if ((title == null || title.trim().isEmpty()) && md.getDescription() != null && md.getDescription().getTitle() != null) title = md.getDescription().getTitle().toString();
        }
        boolean playing = CarMediaControl.isPlaying(mc);
        if (browserController != null) { try { browserController.unregisterCallback(browserCb); } catch (Throwable ignored) {} }
        browserController = mc;
        browserPkg = pkg;
        try { mc.registerCallback(browserCb, new Handler(Looper.getMainLooper())); } catch (Throwable ignored) {}
        if (title == null || title.trim().isEmpty()) return false;
        String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null) artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        if (artist == null && md.getDescription() != null && md.getDescription().getSubtitle() != null) artist = md.getDescription().getSubtitle().toString();
        String album = md.getString(MediaMetadata.METADATA_KEY_ALBUM);
        Bitmap art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (art == null && md.getDescription() != null) art = md.getDescription().getIconBitmap();
        NowPlaying cur = nowPlaying.get();
        if (art == null && cur != null && pkg.equals(cur.pkg)) art = cur.art;
        ingestRecent(app, new NowPlaying(pkg, label, title, artist, art, playing, album), true);
        return true;
    }
    private static void publishBrowser() {
        Context app = appRef;
        String pkg = browserPkg;
        MediaController mc = browserController;
        if (app == null || pkg == null || mc == null || hasLiveSessionTrack()) return;
        bindBrowserController(app, pkg, MediaBrowserHub.appLabelFor(app, pkg), mc);
    }
    public static void fromMediaNotification(Context app, StatusBarNotification sbn, MediaSession.Token token) {
        if (MediaBrowserHub.isExcludedPkg(sbn.getPackageName())) return;
        if (token != null) {
            try {
                MediaController c = new MediaController(app, token);
                MediaMetadata md = c.getMetadata();
                String t = md != null ? md.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
                if (t != null && !t.trim().isEmpty()) {
                    String label = MediaBrowserHub.appLabelFor(app, sbn.getPackageName());
                    Bitmap art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                    if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                    if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                    String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
                    if (artist == null) artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                    ingestRecent(app, new NowPlaying(sbn.getPackageName(), label, t, artist, art, CarMediaControl.isPlaying(c), md.getString(MediaMetadata.METADATA_KEY_ALBUM)), true);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        Bundle ex = sbn.getNotification() != null ? sbn.getNotification().extras : null;
        if (ex == null) return;
        CharSequence tcs = ex.getCharSequence(Notification.EXTRA_TITLE);
        String title = tcs != null ? tcs.toString() : "";
        if (title.trim().isEmpty()) return;
        CharSequence acs = ex.getCharSequence(Notification.EXTRA_TEXT), scs = ex.getCharSequence(Notification.EXTRA_SUB_TEXT);
        NowPlaying cur = nowPlaying.get();
        Bitmap prevArt = cur != null && sbn.getPackageName().equals(cur.pkg) ? cur.art : null;
        ingestRecent(app, new NowPlaying(sbn.getPackageName(), MediaBrowserHub.appLabelFor(app, sbn.getPackageName()), title, acs != null ? acs.toString() : "", prevArt, false, scs != null ? scs.toString() : ""), !hasLiveSessionTrack());
    }
    public static void ingestRecent(Context app, NowPlaying np, boolean overwriteExisting) {
        if (np.title.trim().isEmpty() || MediaBrowserHub.isExcludedPkg(np.pkg)) return;
        NowPlaying cur = nowPlaying.get();
        if (!overwriteExisting && cur != null && !cur.title.trim().isEmpty()) return;
        Bitmap mergedArt = np.art != null ? np.art : (cur != null && np.pkg.equals(cur.pkg) && np.title.equals(cur.title) ? cur.art : null);
        NowPlaying next = np.withArt(mergedArt);
        nowPlaying.set(next);
        persistRecent(app, next);
    }
    private static void hydratePersisted(Context app) {
        SharedPreferences prefs = app.getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE);
        String rawPkg = prefs.getString("pkg", null);
        if (rawPkg != null && MediaBrowserHub.isExcludedPkg(rawPkg)) { prefs.edit().clear().apply(); return; }
        if (rawPkg == null || rawPkg.trim().isEmpty()) return;
        try { app.getPackageManager().getPackageInfo(rawPkg, 0); } catch (Throwable ignored) { return; }
        String title = prefs.getString("title", null);
        if (title == null || title.trim().isEmpty()) return;
        String artist = prefs.getString("artist", ""), album = prefs.getString("album", ""), label = prefs.getString("label", null);
        if (label == null || label.trim().isEmpty()) label = MediaBrowserHub.appLabelFor(app, rawPkg);
        File artFile = new File(app.getCacheDir(), ART_FILE);
        Bitmap art = artFile.isFile() ? BitmapFactory.decodeFile(artFile.getAbsolutePath()) : null;
        nowPlaying.set(new NowPlaying(rawPkg, label, title, artist, art, false, album));
    }
    private static void persistRecent(Context app, NowPlaying np) {
        if (np.title.trim().isEmpty() || np.pkg.trim().isEmpty() || MediaBrowserHub.isExcludedPkg(np.pkg)) return;
        String key = np.pkg + "|" + np.title + "|" + np.artist + "|" + np.album + "|" + (np.art != null);
        if (key.equals(lastSavedKey)) return;
        lastSavedKey = key;
        app.getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE).edit().putString("pkg", np.pkg).putString("label", np.appLabel).putString("title", np.title).putString("artist", np.artist).putString("album", np.album).apply();
        String curPref = DashChoices.mediaPkg(app);
        if (curPref == null || curPref.trim().isEmpty()) DashChoices.setMediaPkg(app, np.pkg);
        if (np.art != null && !np.art.isRecycled()) {
            try {
                Bitmap bmp = Bitmap.createScaledBitmap(np.art, 128, 128, true);
                Bg.io(() -> { try (FileOutputStream out = new FileOutputStream(new File(app.getCacheDir(), ART_FILE))) { bmp.compress(Bitmap.CompressFormat.PNG, 90, out); } catch (Throwable ignored) {} });
            } catch (Throwable ignored) {}
        }
    }
    private static MediaController findController(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return controller != null ? controller : browserController;
        for (MediaController c : activeControllers) if (pkg.equalsIgnoreCase(c.getPackageName())) return c;
        if (controller != null && pkg.equalsIgnoreCase(controller.getPackageName())) return controller;
        return browserController != null && pkg.equalsIgnoreCase(browserPkg) ? browserController : null;
    }
    private static void publish(Context ctx) {
        Context app = ctx != null ? ctx.getApplicationContext() : appRef;
        MediaController c = controller;
        if (c == null) {
            NowPlaying cur = nowPlaying.get();
            if (cur != null) nowPlaying.set(cur.withPlaying(false));
            if (app != null && nowPlaying.get() == null) { hydratePersisted(app); MediaBrowserHub.probeRecentMedia(app, false); }
            return;
        }
        MediaMetadata md = c.getMetadata();
        String title = md != null && md.getString(MediaMetadata.METADATA_KEY_TITLE) != null ? md.getString(MediaMetadata.METADATA_KEY_TITLE) : "";
        boolean playing = CarMediaControl.isPlaying(c);
        NowPlaying prev = nowPlaying.get();
        if (title.trim().isEmpty() && prev != null && !prev.title.trim().isEmpty()) {
            nowPlaying.set(prev.withPlaying(c.getPackageName().equals(prev.pkg) && playing));
            if (!playing && app != null) MediaBrowserHub.probeRecentMedia(app, false);
            return;
        }
        String label = app != null ? MediaBrowserHub.appLabelFor(app, c.getPackageName()) : prev != null ? prev.appLabel : c.getPackageName();
        Bitmap art = md != null ? md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) : null;
        if (art == null && md != null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null && md != null) art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (art == null && prev != null && c.getPackageName().equals(prev.pkg) && title.equals(prev.title)) art = prev.art;
        String artist = md != null ? md.getString(MediaMetadata.METADATA_KEY_ARTIST) : null;
        if (artist == null && md != null) artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        NowPlaying np = new NowPlaying(c.getPackageName(), label, title, artist, art, playing, md != null ? md.getString(MediaMetadata.METADATA_KEY_ALBUM) : "");
        nowPlaying.set(!title.trim().isEmpty() || prev == null ? np : prev.withPlaying(false));
        if (app != null && !title.trim().isEmpty()) persistRecent(app, np);
        else if (app != null && !playing) MediaBrowserHub.probeRecentMedia(app, false);
    }
    public static int progressPermille() {
        MediaController c = controller != null ? controller : browserController;
        MediaMetadata md = c != null ? c.getMetadata() : null;
        PlaybackState ps = c != null ? c.getPlaybackState() : null;
        if (md == null || ps == null) return -1;
        long dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (dur <= 0L || ps.getPosition() < 0L) return -1;
        boolean playing = ps.getState() == PlaybackState.STATE_PLAYING;
        long elapsed = playing && ps.getLastPositionUpdateTime() > 0L ? Math.max(0L, SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime()) : 0L;
        Integer h = HeliumCore.mediaProgressPermille(ps.getPosition(), dur, elapsed, ps.getPlaybackSpeed(), playing);
        if (h != null) return h;
        long pos = Math.max(0L, Math.min(dur, ps.getPosition() + (playing ? (long) (elapsed * ps.getPlaybackSpeed()) : 0L)));
        return (int) ((pos * 1000L) / dur);
    }
    public static boolean playPause() {
        MediaController c = appRef != null ? CarMediaControl.target(appRef) : null;
        if (c == null) c = controller != null ? controller : browserController;
        if (c == null) return false;
        if (CarMediaControl.isPlaying(c)) c.getTransportControls().pause();
        else c.getTransportControls().play();
        return true;
    }
    public static boolean playPausePackage(String pkg) {
        MediaController c = findController(pkg);
        if (c == null) return false;
        if (CarMediaControl.isPlaying(c)) c.getTransportControls().pause();
        else c.getTransportControls().play();
        return true;
    }
    public static boolean playPackage(String pkg) { MediaController c = findController(pkg); if (c == null) return false; c.getTransportControls().play(); return true; }
    public static boolean playSearch(String pkg, String query) { MediaController c = findController(pkg); if (c == null) return false; c.getTransportControls().playFromSearch(query, new Bundle()); return true; }
    public static boolean playMediaId(String pkg, String mediaId) { MediaController c = findController(pkg); if (c == null) return false; c.getTransportControls().playFromMediaId(mediaId, new Bundle()); return true; }
    public static boolean openSessionActivity(String pkg) {
        MediaController c = findController(pkg);
        PendingIntent pi = c != null ? c.getSessionActivity() : null;
        if (pi == null) return false;
        try { pi.send(); return true; } catch (Throwable ignored) { return false; }
    }
    public static List<QueueRow> queueItems(String pkg) {
        MediaController c = findController(pkg);
        List<MediaSession.QueueItem> q = c != null ? c.getQueue() : null;
        if (q == null || q.isEmpty()) return Collections.emptyList();
        List<QueueRow> out = new ArrayList<>();
        for (MediaSession.QueueItem item : q) {
            CharSequence tcs = item.getDescription() != null ? item.getDescription().getTitle() : null;
            String t = tcs != null ? tcs.toString().trim() : "";
            if (t.isEmpty()) continue;
            CharSequence scs = item.getDescription().getSubtitle();
            String id = item.getDescription().getMediaId() != null ? item.getDescription().getMediaId() : "";
            out.add(new QueueRow(item.getQueueId(), new BrowseNode(id, t, scs != null ? scs.toString().trim() : "", false, true)));
        }
        return out;
    }
    public static boolean skipToQueueItem(String pkg, long queueId) { MediaController c = findController(pkg); if (c == null) return false; c.getTransportControls().skipToQueueItem(queueId); return true; }
    public static boolean next() { return next(null); }
    public static boolean next(String pkg) {
        MediaController c = (pkg != null && !pkg.trim().isEmpty()) ? findController(pkg) : (appRef != null && CarMediaControl.target(appRef) != null ? CarMediaControl.target(appRef) : findController(null));
        if (c == null) return false;
        c.getTransportControls().skipToNext();
        return true;
    }
    public static boolean prev() { return prev(null); }
    public static boolean prev(String pkg) {
        MediaController c = (pkg != null && !pkg.trim().isEmpty()) ? findController(pkg) : (appRef != null && CarMediaControl.target(appRef) != null ? CarMediaControl.target(appRef) : findController(null));
        if (c == null) return false;
        c.getTransportControls().skipToPrevious();
        return true;
    }
    public static boolean play() { MediaController c = findController(null); if (c == null) return false; c.getTransportControls().play(); return true; }
    public static boolean canSeek(String pkg) {
        MediaController c = findController(pkg);
        PlaybackState ps = c != null ? c.getPlaybackState() : null;
        return ps != null && (ps.getActions() & PlaybackState.ACTION_SEEK_TO) != 0L;
    }
    public static boolean seekBy(String pkg, long deltaMs) {
        MediaController c = findController(pkg);
        PlaybackState ps = c != null ? c.getPlaybackState() : null;
        if (ps == null) return false;
        MediaMetadata md = c.getMetadata();
        long dur = md != null ? md.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0L;
        boolean playing = ps.getState() == PlaybackState.STATE_PLAYING;
        long elapsed = playing && ps.getLastPositionUpdateTime() > 0L ? Math.max(0L, SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime()) : 0L;
        long base = ps.getPosition() + (playing ? (long) (elapsed * ps.getPlaybackSpeed()) : 0L);
        long next = dur > 0L ? Math.max(0L, Math.min(dur, base + deltaMs)) : Math.max(0L, base + deltaMs);
        c.getTransportControls().seekTo(next);
        return true;
    }
    public static List<CustomAct> customActions(String pkg) {
        MediaController c = findController(pkg);
        PlaybackState ps = c != null ? c.getPlaybackState() : null;
        List<PlaybackState.CustomAction> acts = ps != null ? ps.getCustomActions() : null;
        if (acts == null) return Collections.emptyList();
        List<CustomAct> out = new ArrayList<>();
        for (PlaybackState.CustomAction a : acts) {
            String act = a.getAction() != null ? a.getAction().trim() : "";
            String name = a.getName() != null ? a.getName().toString().trim() : "";
            if (name.isEmpty() && !act.isEmpty()) { int d = act.lastIndexOf('.'); name = (d >= 0 ? act.substring(d + 1) : act).replace('_', ' '); }
            if (!act.isEmpty() && !name.isEmpty()) out.add(new CustomAct(act, name));
        }
        return out;
    }
    public static boolean sendCustomAction(String pkg, String action) { MediaController c = findController(pkg); if (c == null) return false; c.getTransportControls().sendCustomAction(action, new Bundle()); return true; }
    public static List<MediaController> controllers() { return activeControllers; }
    public static boolean mediaKey(Context ctx, int keyCode, boolean down) { return CarMediaControl.onKey(ctx, keyCode, down); }
}
