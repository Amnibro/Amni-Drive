package com.amni.drive.media;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Display;
import android.view.KeyEvent;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumSettings;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.shell.SelfAdb;
import com.amni.drive.ui.DashChoices;
import com.amni.drive.ui.WebAppEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
public final class MediaBrowserHub {
    public interface BrowseActionHook { void onAction(int slot, int kind, String pkg); }
    public static volatile BrowseActionHook browseActionHook;
    private static final String[] KNOWN_AUDIO_PKGS = { "com.spotify.music", "com.spotify.lite", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.amazon.mp3", "com.audible.application", "com.pandora.android", "au.com.shiftyjelly.pocketcasts", "com.soundcloud.android", "com.aspiro.tidal", "deezer.android.app", "org.videolan.vlc", "com.maxmpz.audioplayer" };
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile long lastProbeAt = 0L, lastAutoPlay = 0L;
    private static final class BrowseSlotState {
        String pkg = "";
        MediaBrowser browser;
        MediaController controller;
        final List<String[]> folderStack = new ArrayList<>();
        List<BrowseNode> items = Collections.emptyList();
        boolean loading = false, triedRecentHint = false;
        BiConsumer<String, String> onRows;
        List<IntConsumer> rowActions = Collections.emptyList();
    }
    private static final ConcurrentHashMap<Integer, BrowseSlotState> browseSlots = new ConcurrentHashMap<>();
    public static boolean isExcludedPkg(String pkg) { return HeliumCore.isSystemNonMediaPkg(pkg); }
    public static boolean isAudioApp(Context ctx, String pkg) {
        if (isExcludedPkg(pkg)) return false;
        String low = pkg.toLowerCase();
        for (String k : KNOWN_AUDIO_PKGS) if (k.equalsIgnoreCase(low)) return true;
        if (low.contains("spotify") || low.contains("pandora") || low.contains("audible") || low.contains("pocketcasts") || low.contains("soundcloud") || low.contains("music")) return true;
        return findBrowserComponent(ctx, pkg) != null;
    }
    public static Set<String> discoverInstalledAudioPackages(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String pkg : KNOWN_AUDIO_PKGS) { try { pm.getPackageInfo(pkg, 0); out.add(pkg); } catch (Throwable ignored) {} }
        try {
            for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) {
                String p = ri.serviceInfo != null ? ri.serviceInfo.packageName : null;
                if (p != null && !p.equals(ctx.getPackageName()) && !isExcludedPkg(p)) out.add(p);
            }
        } catch (Throwable ignored) {}
        try {
            for (ResolveInfo ri : pm.queryBroadcastReceivers(new Intent(Intent.ACTION_MEDIA_BUTTON), 0)) {
                String p = ri.activityInfo != null ? ri.activityInfo.packageName : null;
                if (p != null && !p.equals(ctx.getPackageName()) && !isExcludedPkg(p)) out.add(p);
            }
        } catch (Throwable ignored) {}
        return out;
    }
    public static ComponentName findBrowserComponent(Context ctx, String pkg) {
        if (isExcludedPkg(pkg)) return null;
        try {
            List<ResolveInfo> list = ctx.getPackageManager().queryIntentServices(new Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0);
            if (list != null && !list.isEmpty() && list.get(0).serviceInfo != null) {
                ServiceInfo si = list.get(0).serviceInfo;
                return new ComponentName(si.packageName, si.name);
            }
        } catch (Throwable ignored) {}
        if (pkg.startsWith("com.spotify.music")) {
            String[] clsList = { "com.spotify.music.libs.mediabrowserservice.SpotifyMediaBrowserService", "com.spotify.mobile.android.service.media.MediaService" };
            for (String cls : clsList) {
                ComponentName cn = new ComponentName(pkg, cls);
                try { ctx.getPackageManager().getServiceInfo(cn, 0); return cn; } catch (Throwable ignored) {}
            }
        }
        return null;
    }
    public static String appLabelFor(Context ctx, String pkg) {
        try {
            CharSequence l = ctx.getPackageManager().getApplicationLabel(ctx.getPackageManager().getApplicationInfo(pkg, 0));
            if (l != null && !l.toString().trim().isEmpty()) return l.toString();
        } catch (Throwable ignored) {}
        int dot = pkg.lastIndexOf('.');
        String tail = dot >= 0 && dot + 1 < pkg.length() ? pkg.substring(dot + 1) : pkg;
        return tail.isEmpty() ? pkg : Character.toUpperCase(tail.charAt(0)) + tail.substring(1);
    }
    public static void probeRecentMedia(Context ctx) { probeRecentMedia(ctx, false); }
    public static void probeRecentMedia(Context ctx, boolean force) {
        Context app = ctx.getApplicationContext();
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastProbeAt < 8000L) return;
        lastProbeAt = now;
        main.post(() -> {
            LinkedHashSet<String> pkgs = new LinkedHashSet<>();
            String pref = DashChoices.mediaPkg(app);
            if (pref != null) pkgs.add(pref);
            NowPlaying cur = MediaSessionBridge.nowPlaying.get();
            if (cur != null && !cur.pkg.isEmpty()) pkgs.add(cur.pkg);
            pkgs.addAll(discoverInstalledAudioPackages(app));
            List<Object[]> candidates = new ArrayList<>();
            for (String p : pkgs) {
                if (candidates.size() >= 4 || isExcludedPkg(p)) continue;
                try { app.getPackageManager().getPackageInfo(p, 0); } catch (Throwable ignored) { continue; }
                ComponentName cn = findBrowserComponent(app, p);
                if (cn != null) candidates.add(new Object[] { p, cn });
            }
            probeNextCandidate(app, candidates, 0);
        });
    }
    private static void probeNextCandidate(Context app, List<Object[]> list, int idx) {
        if (idx >= list.size() || MediaSessionBridge.hasLiveSessionTrack()) return;
        String pkg = (String) list.get(idx)[0];
        ComponentName cn = (ComponentName) list.get(idx)[1];
        MediaBrowser[] browserRef = { null };
        boolean[] finished = { false };
        Runnable[] finish = { null, null };
        finish[0] = () -> {
            if (finished[0]) return;
            finished[0] = true;
            MediaBrowser b = browserRef[0];
            main.postDelayed(() -> { if (b != null) { try { b.disconnect(); } catch (Throwable ignored) {} } }, 100L);
            probeNextCandidate(app, list, idx + 1);
        };
        finish[1] = () -> {
            if (finished[0]) return;
            finished[0] = true;
            MediaBrowser b = browserRef[0];
            main.postDelayed(() -> { if (b != null) { try { b.disconnect(); } catch (Throwable ignored) {} } }, 2500L);
        };
        MediaBrowser.ConnectionCallback cb = new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() {
                MediaBrowser b = browserRef[0];
                if (b == null) { finish[0].run(); return; }
                String label = appLabelFor(app, pkg);
                boolean matched = false;
                try { matched = MediaSessionBridge.bindBrowserController(app, pkg, label, new MediaController(app, b.getSessionToken())); } catch (Throwable ignored) {}
                if (matched) { finish[1].run(); return; }
                String root = null;
                try { root = b.getRoot(); } catch (Throwable ignored) {}
                if (root == null || root.trim().isEmpty()) { finish[0].run(); return; }
                try {
                    b.subscribe(root, new MediaBrowser.SubscriptionCallback() {
                        @Override public void onChildrenLoaded(String parentId, List<MediaBrowser.MediaItem> children) {
                            try { b.unsubscribe(parentId); } catch (Throwable ignored) {}
                            try {
                                MediaBrowser.MediaItem picked = null;
                                if (children != null) {
                                    MediaBrowser.MediaItem titled = null;
                                    for (MediaBrowser.MediaItem it : children) {
                                        MediaDescription d = descriptionOf(it);
                                        if (d == null || textOf(d.getTitle()).isEmpty()) continue;
                                        boolean playable = false;
                                        try { playable = it.isPlayable(); } catch (Throwable ignored) {}
                                        if (playable) { picked = it; break; }
                                        if (titled == null) titled = it;
                                    }
                                    if (picked == null) picked = titled;
                                }
                                MediaDescription d = descriptionOf(picked);
                                if (d != null && !textOf(d.getTitle()).isEmpty()) {
                                    CharSequence sub = d.getSubtitle();
                                    CharSequence extra = d.getDescription();
                                    MediaSessionBridge.ingestRecent(app, new NowPlaying(pkg, label, d.getTitle().toString(), sub != null ? sub.toString() : "", d.getIconBitmap(), false, extra != null ? extra.toString() : ""), true);
                                    finish[1].run();
                                } else finish[0].run();
                            } catch (Throwable ignored) { finish[0].run(); }
                        }
                        @Override public void onError(String parentId) { finish[0].run(); }
                    });
                } catch (Throwable ignored) { finish[0].run(); }
            }
            @Override public void onConnectionSuspended() { finish[0].run(); }
            @Override public void onConnectionFailed() { finish[0].run(); }
        };
        Bundle hints = new Bundle();
        hints.putBoolean("android.service.media.extra.RECENT", true);
        browserRef[0] = new MediaBrowser(app, cn, cb, hints);
        main.postDelayed(() -> { if (!finished[0]) finish[0].run(); }, 3200L);
        try { browserRef[0].connect(); } catch (Throwable ignored) { finish[0].run(); }
    }
    private static Activity unwrapActivity(Context ctx) {
        Context cur = ctx;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) return (Activity) cur;
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return null;
    }
    public static boolean openNativeApp(Context ctx, String pkg) {
        DashChoices.setMediaPkg(ctx.getApplicationContext(), pkg);
        if (MediaSessionBridge.openSessionActivity(pkg)) return true;
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) return false;
        Activity act = unwrapActivity(ctx);
        try {
            if (act != null) act.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            else ctx.getApplicationContext().startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            return true;
        } catch (Throwable ignored) { return false; }
    }
    private static boolean launchNativeSearchIntent(Context ctx, String pkg, String query) {
        Intent i = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, query);
        Activity act = unwrapActivity(ctx);
        try {
            if (act != null) act.startActivity(i);
            else ctx.getApplicationContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            return true;
        } catch (Throwable ignored) { return false; }
    }
    public static void closeBrowseSession(int slot) {
        BrowseSlotState st = browseSlots.remove(slot);
        if (st != null) {
            if (st.browser != null) { try { st.browser.disconnect(); } catch (Throwable ignored) {} st.browser = null; }
            st.onRows = null;
        }
    }
    public static void openBrowseSession(Context ctx, String pkg, int slot, BiConsumer<String, String> onRows) {
        Context app = ctx.getApplicationContext();
        DashChoices.setMediaPkg(app, pkg);
        MediaSessionBridge.ensureStarted(app);
        BrowseSlotState prev = browseSlots.get(slot);
        if (prev != null && pkg.equals(prev.pkg) && prev.browser != null && prev.browser.isConnected()) {
            prev.onRows = onRows;
            emitBrowseRows(app, slot, prev);
            return;
        }
        closeBrowseSession(slot);
        BrowseSlotState st = new BrowseSlotState();
        st.pkg = pkg; st.loading = true; st.onRows = onRows;
        browseSlots.put(slot, st);
        connectBrowseSlot(app, slot, st, false);
        emitBrowseRows(app, slot, st);
    }
    private static void connectBrowseSlot(Context app, int slot, BrowseSlotState st, boolean recentHint) {
        ComponentName cn = findBrowserComponent(app, st.pkg);
        if (cn == null) { st.loading = false; emitBrowseRows(app, slot, st); return; }
        MediaBrowser[] bRef = { null };
        MediaBrowser.ConnectionCallback cb = new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() {
                MediaBrowser b = bRef[0];
                if (b == null) return;
                if (browseSlots.get(slot) != st) { try { b.disconnect(); } catch (Throwable ignored) {} return; }
                try {
                    MediaController mc = new MediaController(app, b.getSessionToken());
                    st.controller = mc;
                    MediaSessionBridge.bindBrowserController(app, st.pkg, appLabelFor(app, st.pkg), mc);
                } catch (Throwable ignored) {}
                String root = null;
                try { root = b.getRoot(); } catch (Throwable ignored) {}
                if (root == null || root.trim().isEmpty()) {
                    try { b.disconnect(); } catch (Throwable ignored) {}
                    if (!recentHint && !st.triedRecentHint) { st.triedRecentHint = true; connectBrowseSlot(app, slot, st, true); }
                    else { st.loading = false; emitBrowseRows(app, slot, st); }
                    return;
                }
                st.folderStack.clear();
                st.folderStack.add(new String[] { root, "Library" });
                subscribeBrowseFolder(app, slot, st, root);
            }
            @Override public void onConnectionFailed() {
                if (browseSlots.get(slot) != st) return;
                if (!recentHint && !st.triedRecentHint) { st.triedRecentHint = true; connectBrowseSlot(app, slot, st, true); }
                else { st.loading = false; emitBrowseRows(app, slot, st); }
            }
            @Override public void onConnectionSuspended() {
                if (browseSlots.get(slot) == st) { st.loading = false; emitBrowseRows(app, slot, st); }
            }
        };
        Bundle hints = new Bundle();
        if (recentHint) hints.putBoolean("android.service.media.extra.RECENT", true);
        bRef[0] = new MediaBrowser(app, cn, cb, hints);
        st.browser = bRef[0];
        main.postDelayed(() -> { if (browseSlots.get(slot) == st && st.loading) { st.loading = false; emitBrowseRows(app, slot, st); } }, 3400L);
        try { bRef[0].connect(); } catch (Throwable ignored) { st.loading = false; emitBrowseRows(app, slot, st); }
    }
    private static void subscribeBrowseFolder(Context app, int slot, BrowseSlotState st, String parentId) {
        MediaBrowser b = st.browser;
        if (b == null) { st.loading = false; emitBrowseRows(app, slot, st); return; }
        st.loading = true;
        emitBrowseRows(app, slot, st);
        try {
            b.unsubscribe(parentId);
            b.subscribe(parentId, new MediaBrowser.SubscriptionCallback() {
                @Override public void onChildrenLoaded(String pId, List<MediaBrowser.MediaItem> children) {
                    try {
                        if (browseSlots.get(slot) != st) return;
                        st.loading = false;
                        List<BrowseNode> nodes = new ArrayList<>();
                        if (children != null) {
                            for (MediaBrowser.MediaItem item : children) {
                                if (nodes.size() >= 45 || item == null) continue;
                                String id = null;
                                try { id = item.getMediaId(); } catch (Throwable ignored) {}
                                if (id == null) continue;
                                MediaDescription d = descriptionOf(item);
                                if (d == null) continue;
                                String title = textOf(d.getTitle());
                                if (title.isEmpty()) continue;
                                boolean browsable = false, playable = false;
                                try { browsable = item.isBrowsable(); playable = item.isPlayable(); } catch (Throwable ignored) {}
                                Bitmap icon = null;
                                try { icon = d.getIconBitmap(); } catch (Throwable ignored) {}
                                nodes.add(new BrowseNode(id, title, textOf(d.getSubtitle()), browsable, playable, icon));
                            }
                        }
                        st.items = nodes;
                        emitBrowseRows(app, slot, st);
                    } catch (Throwable ignored) {
                        if (browseSlots.get(slot) == st) { st.loading = false; emitBrowseRows(app, slot, st); }
                    }
                }
                @Override public void onError(String pId) {
                    if (browseSlots.get(slot) != st) return;
                    st.loading = false;
                    emitBrowseRows(app, slot, st);
                }
            });
        } catch (Throwable ignored) { st.loading = false; emitBrowseRows(app, slot, st); }
    }
    public static void refreshBrowseSlot(Context ctx, int slot) {
        BrowseSlotState st = browseSlots.get(slot);
        if (st != null) emitBrowseRows(ctx.getApplicationContext(), slot, st);
    }
    private static String trunc(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }
    private static String textOf(CharSequence cs) { return cs != null ? cs.toString().trim() : ""; }
    private static MediaDescription descriptionOf(MediaBrowser.MediaItem item) {
        if (item == null) return null;
        try { return item.getDescription(); } catch (Throwable ignored) { return null; }
    }
    private static void emitBrowseRows(Context app, int slot, BrowseSlotState st) {
        String label = HeliumSettings.clean(appLabelFor(app, st.pkg));
        boolean isDrmStream = Boolean.TRUE.equals(HeliumCore.isDrmStreamingPkg(st.pkg));
        StringBuilder sb = new StringBuilder();
        List<IntConsumer> acts = new ArrayList<>();
        List<String> installed = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        if (isDrmStream) {
            for (WebAppEntry e : WebAppEntry.CATALOG) { String p = e.findInstalledPackage(app); if (p != null && seen.add(p) && installed.size() < 8) installed.add(p); }
            if (seen.add(st.pkg) && installed.size() < 8) installed.add(st.pkg);
        } else {
            for (String p : discoverInstalledAudioPackages(app)) { if (seen.add(p) && installed.size() < 8) installed.add(p); }
        }
        if (!isDrmStream && !Boolean.TRUE.equals(CarApps.ready.get())) {
            CarEngine.Step stEng = CarEngine.refresh(app);
            String adbMsg = SelfAdb.detail.get();
            String sub = adbMsg != null && !adbMsg.trim().isEmpty() ? adbMsg : stEng.hint;
            sb.append("B\tShow full ").append(label).append(" UI on car dash\t").append(HeliumSettings.clean(sub)).append('\t').append(stEng.button).append('\n');
            acts.add(k -> { BrowseActionHook h = browseActionHook; if (h != null) h.onAction(slot, 2, st.pkg); });
        }
        if (installed.size() >= 2) {
            StringBuilder lbls = new StringBuilder();
            for (int i = 0; i < installed.size(); i++) {
                if (i > 0) lbls.append('|');
                lbls.append(trunc(HeliumSettings.clean(appLabelFor(app, installed.get(i))).replace('|', '/'), 18));
            }
            int sel = Math.max(0, installed.indexOf(st.pkg));
            sb.append("C\t").append(isDrmStream ? "Native streaming app" : "Native music app").append('\t').append(lbls).append('\t').append(sel).append('\n');
            acts.add(k -> {
                if (k >= 0 && k < installed.size()) {
                    String nextPkg = installed.get(k);
                    if (!nextPkg.equals(st.pkg)) {
                        if (isDrmStream) openNativeApp(app, nextPkg);
                        BiConsumer<String, String> cb = st.onRows;
                        if (cb != null) openBrowseSession(app, nextPkg, slot, cb);
                    }
                }
            });
        }
        if (!isDrmStream) {
            List<MediaSessionBridge.CustomAct> customActs = MediaSessionBridge.customActions(st.pkg);
            if (!customActs.isEmpty() || MediaSessionBridge.canSeek(st.pkg)) {
                sb.append("H\tLIVE ").append(label.toUpperCase()).append(" CONTROLS\n");
                acts.add(k -> {});
                if (MediaSessionBridge.canSeek(st.pkg)) {
                    sb.append("C\tSeek playback\t-15s|+15s\t-1\n");
                    acts.add(k -> { MediaSessionBridge.seekBy(st.pkg, k == 0 ? -15_000L : 15_000L); main.postDelayed(() -> emitBrowseRows(app, slot, st), 250L); });
                }
                for (int i = 0; i < Math.min(7, customActs.size()); i++) {
                    MediaSessionBridge.CustomAct ca = customActs.get(i);
                    sb.append("B\t").append(trunc(HeliumSettings.clean(ca.name), 44)).append("\tLive ").append(label).append(" session control\tTAP\n");
                    acts.add(k -> { MediaSessionBridge.sendCustomAction(st.pkg, ca.action); main.postDelayed(() -> emitBrowseRows(app, slot, st), 350L); });
                }
            }
        }
        if (isDrmStream) {
            sb.append("N\t").append(label).append(" is running natively with car speaker audio. Android DRM blocks screen-sharing on streaming video, so playback runs directly in the native app with live dash controls.\n");
            acts.add(k -> {});
        }
        if (st.folderStack.size() > 1) {
            String curFolder = HeliumSettings.clean(st.folderStack.get(st.folderStack.size() - 1)[1]);
            sb.append("B\t<- Back\tIn ").append(curFolder).append("\tBACK\n");
            acts.add(k -> {
                if (st.folderStack.size() > 1) {
                    st.folderStack.remove(st.folderStack.size() - 1);
                    subscribeBrowseFolder(app, slot, st, st.folderStack.get(st.folderStack.size() - 1)[0]);
                }
            });
        }
        if (!st.items.isEmpty()) {
            String hdr = HeliumSettings.clean(st.folderStack.isEmpty() ? label + " LIBRARY" : st.folderStack.get(st.folderStack.size() - 1)[1]).toUpperCase();
            sb.append("H\t").append(hdr).append('\n');
            acts.add(k -> {});
            for (BrowseNode node : st.items) {
                String t = trunc(HeliumSettings.clean(node.title), 48);
                String sub = trunc(HeliumSettings.clean(node.subtitle.trim().isEmpty() ? (node.browsable ? "Folder" : label) : node.subtitle), 58);
                sb.append("B\t").append(t).append('\t').append(sub).append('\t').append(node.browsable && !node.playable ? "OPEN" : "PLAY").append('\n');
                acts.add(k -> {
                    if (node.browsable && !node.playable) {
                        st.folderStack.add(new String[] { node.id, node.title });
                        subscribeBrowseFolder(app, slot, st, node.id);
                    } else {
                        playMediaNode(app, st, node);
                        main.postDelayed(() -> emitBrowseRows(app, slot, st), 450L);
                    }
                });
            }
        } else if (st.loading) {
            sb.append("N\tLoading ").append(label).append(" library...\n");
            acts.add(k -> {});
        }
        List<MediaSessionBridge.QueueRow> queue = MediaSessionBridge.queueItems(st.pkg);
        if (!queue.isEmpty()) {
            sb.append("H\tUP NEXT IN ").append(label.toUpperCase()).append('\n');
            acts.add(k -> {});
            for (int i = 0; i < Math.min(25, queue.size()); i++) {
                MediaSessionBridge.QueueRow qr = queue.get(i);
                sb.append("B\t").append(trunc(HeliumSettings.clean(qr.node.title), 48)).append('\t').append(trunc(HeliumSettings.clean(qr.node.subtitle.trim().isEmpty() ? "Queue track" : qr.node.subtitle), 58)).append("\tPLAY\n");
                acts.add(k -> { MediaSessionBridge.skipToQueueItem(st.pkg, qr.queueId); main.postDelayed(() -> emitBrowseRows(app, slot, st), 350L); });
            }
        }
        sb.append("H\tNATIVE ").append(label.toUpperCase()).append(" ACTIONS\n");
        acts.add(k -> {});
        sb.append("B\tOpen ").append(label).append(" native app\tLaunches the installed ").append(label).append(" Android app directly.\tOPEN APP\n");
        acts.add(k -> openNativeApp(app, st.pkg));
        if (!isDrmStream) {
            sb.append("B\tPlay any song, artist, or playlist by voice\tSay \"Play <name>\" to search and play natively in ").append(label).append(".\tVOICE\n");
            acts.add(k -> { BrowseActionHook h = browseActionHook; if (h != null) h.onAction(slot, 1, st.pkg); });
        }
        st.rowActions = acts;
        if (st.onRows != null) st.onRows.accept(label, sb.toString());
    }
    public static void tapBrowseRow(int packed, int slot) {
        BrowseSlotState st = browseSlots.get(slot);
        if (st == null) return;
        int row = packed / 64;
        if (row >= 0 && row < st.rowActions.size()) st.rowActions.get(row).accept(packed % 64);
    }
    private static void playMediaNode(Context app, BrowseSlotState st, BrowseNode node) {
        DashChoices.setMediaPkg(app, st.pkg);
        if (MediaSessionBridge.playMediaId(st.pkg, node.id)) return;
        if (st.controller != null) {
            try {
                MediaController.TransportControls t = st.controller.getTransportControls();
                if (t != null) { t.playFromMediaId(node.id, new Bundle()); return; }
            } catch (Throwable ignored) {}
        }
        wakeAndPlay(app, st.pkg, null);
    }
    public static void wakeAndPlay(Context ctx, String pkg) { wakeAndPlay(ctx, pkg, null); }
    public static void wakeAndPlay(Context ctx, String pkg, String searchQuery) {
        Context app = ctx.getApplicationContext();
        if (isExcludedPkg(pkg)) { dispatchGlobalPlay(app); return; }
        DashChoices.setMediaPkg(app, pkg);
        MediaSessionBridge.ensureStarted(app);
        boolean hasQ = searchQuery != null && !searchQuery.trim().isEmpty();
        if (hasQ) { if (MediaSessionBridge.playSearch(pkg, searchQuery)) return; }
        else if (MediaSessionBridge.playPackage(pkg)) return;
        if (!hasQ) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY);
        ComponentName cn = findBrowserComponent(app, pkg);
        if (cn != null) {
            MediaBrowser[] bRef = { null };
            MediaBrowser.ConnectionCallback cb = new MediaBrowser.ConnectionCallback() {
                @Override public void onConnected() {
                    MediaBrowser b = bRef[0];
                    if (b == null) return;
                    boolean played = false;
                    try {
                        MediaController mc = new MediaController(app, b.getSessionToken());
                        MediaSessionBridge.bindBrowserController(app, pkg, appLabelFor(app, pkg), mc);
                        MediaController.TransportControls t = mc.getTransportControls();
                        if (t != null) {
                            if (hasQ) t.playFromSearch(searchQuery, new Bundle());
                            else t.play();
                            played = true;
                        }
                    } catch (Throwable ignored) {}
                    if (!played) {
                        if (hasQ) launchNativeSearchIntent(ctx, pkg, searchQuery);
                        else dispatchGlobalPlay(app);
                    }
                    main.postDelayed(() -> { try { b.disconnect(); } catch (Throwable ignored) {} }, 9500L);
                }
                @Override public void onConnectionFailed() {
                    if (hasQ && launchNativeSearchIntent(ctx, pkg, searchQuery)) return;
                    sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY);
                    dispatchGlobalPlay(app);
                }
            };
            Bundle hints = new Bundle();
            hints.putBoolean("android.service.media.extra.RECENT", true);
            bRef[0] = new MediaBrowser(app, cn, cb, hints);
            try { bRef[0].connect(); } catch (Throwable ignored) { if (hasQ) launchNativeSearchIntent(ctx, pkg, searchQuery); else dispatchGlobalPlay(app); }
        } else if (hasQ) launchNativeSearchIntent(ctx, pkg, searchQuery);
        else main.postDelayed(() -> { if (!MediaSessionBridge.playPackage(pkg)) dispatchGlobalPlay(app); }, 450L);
    }
    public static void sendTargetedMediaButton(Context ctx, String pkg, int keyCode) {
        if (isExcludedPkg(pkg)) return;
        long now = SystemClock.uptimeMillis();
        List<ResolveInfo> receivers = Collections.emptyList();
        try { receivers = ctx.getPackageManager().queryBroadcastReceivers(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0); } catch (Throwable ignored) {}
        for (int act : new int[] { KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP }) {
            KeyEvent ev = new KeyEvent(now, now, act, keyCode, 0);
            if (!receivers.isEmpty()) {
                for (ResolveInfo ri : receivers) {
                    Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name)).putExtra(Intent.EXTRA_KEY_EVENT, ev).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND);
                    try { ctx.sendBroadcast(i); } catch (Throwable ignored) {}
                }
            } else {
                try { ctx.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg).putExtra(Intent.EXTRA_KEY_EVENT, ev).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND)); } catch (Throwable ignored) {}
            }
        }
        if (pkg.toLowerCase().contains("spotify") && keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
            try { ctx.sendBroadcast(new Intent("com.spotify.mobile.android.ui.widget.PLAY").setPackage(pkg).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)); } catch (Throwable ignored) {}
        }
    }
    public static void autoPlayOnConnect(Context ctx) {
        Context app = ctx.getApplicationContext();
        MediaSessionBridge.ensureStarted(app);
        main.postDelayed(() -> {
            String[] pair = resolveTargetAudioPkg(app);
            String pkg = pair[0] != null ? pair[0] : pair[1];
            int since = lastAutoPlay == 0L ? -1 : (int) ((SystemClock.elapsedRealtime() - lastAutoPlay) / 1000L);
            NowPlaying cur = MediaSessionBridge.nowPlaying.get();
            int act = HeliumCore.autoPlayDecide(DashChoices.autoPlay(app), pkg != null, cur != null && cur.playing, since);
            if (act != 0) lastAutoPlay = SystemClock.elapsedRealtime();
            if (act == 1 && pkg != null) wakeAndPlay(app, pkg, null);
            else if (act == 2) dispatchGlobalPlay(app);
        }, 2700L);
    }
    private static void dispatchGlobalPlay(Context ctx) { dispatchGlobalKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY); }
    public static void dispatchGlobalKey(Context ctx, int keyCode) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        long t = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0));
    }
    private static boolean isPkgInstalled(Context app, String p) {
        if (p == null || isExcludedPkg(p)) return false;
        try { app.getPackageManager().getPackageInfo(p, 0); return true; } catch (Throwable ignored) { return false; }
    }
    public static String[] resolveTargetAudioPkg(Context ctx) {
        Context app = ctx.getApplicationContext();
        NowPlaying cur = MediaSessionBridge.nowPlaying.get();
        String recent = cur != null && isPkgInstalled(app, cur.pkg) ? cur.pkg : null;
        String dash = DashChoices.mediaPkg(app);
        String pref = isPkgInstalled(app, dash) ? dash : recent;
        String inst = recent;
        if (inst == null) {
            Set<String> found = discoverInstalledAudioPackages(app);
            if (!found.isEmpty()) inst = found.iterator().next();
        }
        return new String[] { pref, inst };
    }
    public static boolean triggerPlayPause(Context ctx) {
        Context app = ctx.getApplicationContext();
        MediaSessionBridge.ensureStarted(app);
        boolean bridged = MediaSessionBridge.playPause();
        String[] pair = resolveTargetAudioPkg(app);
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        int d = HeliumCore.mediaPlayFallback(bridged, pair[0] != null, pair[1] != null);
        if (d == 0) return true;
        if (d == 1) { if (am != null && am.isMusicActive()) dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); else wakeAndPlay(app, pair[0], null); return true; }
        if (d == 2) { if (am != null && am.isMusicActive()) dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); else wakeAndPlay(app, pair[1], null); return true; }
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        return true;
    }
    public static void triggerNext(Context ctx) {
        Context app = ctx.getApplicationContext();
        MediaSessionBridge.ensureStarted(app);
        if (MediaSessionBridge.next()) return;
        String[] pair = resolveTargetAudioPkg(app);
        String pkg = pair[0] != null ? pair[0] : pair[1];
        if (pkg != null) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_NEXT);
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_NEXT);
        main.postDelayed(() -> probeRecentMedia(app, true), 750L);
    }
    public static void triggerPrev(Context ctx) {
        Context app = ctx.getApplicationContext();
        MediaSessionBridge.ensureStarted(app);
        if (MediaSessionBridge.prev()) return;
        String[] pair = resolveTargetAudioPkg(app);
        String pkg = pair[0] != null ? pair[0] : pair[1];
        if (pkg != null) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        main.postDelayed(() -> probeRecentMedia(app, true), 750L);
    }
}
