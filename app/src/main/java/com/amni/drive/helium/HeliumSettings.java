package com.amni.drive.helium;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.role.RoleManager;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.BuildConfig;
import com.amni.drive.LinkActivity;
import com.amni.drive.MainActivity;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.display.CarDrmProbe;
import com.amni.drive.display.PhysicalDisplayHost;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.launcher.MirrorTouch;
import com.amni.drive.link.LinkProto;
import com.amni.drive.map.LocationTracker;
import com.amni.drive.shell.SelfAdb;
import com.amni.drive.shell.ShellAngel;
import com.amni.drive.ui.AmniMapPrefs;
import com.amni.drive.ui.AmniMapStudio;
import com.amni.drive.ui.AmniPalette;
import com.amni.drive.ui.AmniPreset;
import com.amni.drive.ui.AppFont;
import com.amni.drive.ui.CrashReportActivity;
import com.amni.drive.ui.DashChoices;
import com.amni.drive.ui.DockButtons;
import com.amni.drive.ui.NightModeSource;
import com.amni.drive.ui.PermissionGuide;
import com.amni.drive.ui.ThemeStore;
import com.amni.drive.ui.TileLayout;
import com.amni.drive.ui.UiTheme;
import com.amni.drive.ui.WebAppEntry;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.voice.VoiceSearch;
import com.amni.drive.wire.AaAudioStreamer;
import com.amni.drive.wire.AaCertStore;
import com.amni.drive.wire.AaSessionWatchService;
import com.amni.drive.wire.AoaProbeService;
import com.amni.drive.wire.AudioCaptureGrantActivity;
import com.amni.drive.wire.CarBluetooth;
import com.amni.drive.wire.CarMic;
import com.amni.drive.wire.CarSession;
import com.amni.drive.wire.MeshDevBridgeService;
import com.amni.drive.wire.PhoneAudioMute;
import com.amni.drive.wire.ProjectionHostService;
import com.amni.drive.wire.WirelessAaService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.UnaryOperator;
public final class HeliumSettings {
    public static final List<String> TABS = Arrays.asList("LOOK", "SETUP", "APPS", "MAP", "WIRE", "ABOUT");
    public static final int LOOKS_TAB = 0;
    public static volatile Consumer<WebAppEntry> onOpenWebApp;
    public static volatile String msg;
    private static final long[] ACCENT_HEX = { 0xFF00FF9DL, 0xFF7C5CFCL, 0xFF5BA8FFL, 0xFF00E5FFL, 0xFFFF8A3DL, 0xFFFFD700L, 0xFFFF5A5AL, 0xFFFF2D6FL, 0xFF14FE17L, 0xFFFFFFFFL };
    private static final List<String> ACCENT_LBL = Arrays.asList("Mint", "Violet", "Sky", "Cyan", "Orange", "Gold", "Red", "Rose", "Lime", "White");
    private static final float[] UI_SCALE_VAL = { 0.85f, 1.0f, 1.15f, 1.30f };
    private static final List<String> UI_SCALE_LBL = Arrays.asList("COMPACT 85%", "STANDARD 100%", "LARGE 115%", "XL 130%");
    private static final float[] FONT_SCALE_VAL = { 0.88f, 1.0f, 1.15f, 1.30f };
    private static final List<String> FONT_SCALE_LBL = Arrays.asList("COMPACT 88%", "NORMAL 100%", "LARGE 115%", "XL 130%");
    private static final String[] MAP_THEME_KEY = { "follow", "light", "dark", "sunset" };
    private static final List<String> MAP_THEME_LBL = Arrays.asList("FOLLOW AMNI-DRIVE", "ALWAYS LIGHT", "ALWAYS DARK", "SUNSET AUTO");
    private static final String[] VOICE_KEY = { "all", "alerts", "mute" };
    private static final List<String> VOICE_LBL = Arrays.asList("ALL TURNS & ALERTS", "ALERTS ONLY", "MUTED");
    private static final String[] PATH_VAL = { DriveConfig.PATH_AUTO, DriveConfig.PATH_RIDE, DriveConfig.PATH_OWN };
    private static final List<String> PATH_LBL = Arrays.asList("AUTO", "RIDE (A)", "OWN (B)");
    private static final ConcurrentHashMap<Integer, List<IntConsumer>> tapsBySlot = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Consumer<WebAppEntry>> webOpeners = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Runnable> tutorialOpeners = new ConcurrentHashMap<>();
    private static volatile long lastProbe = 0L;
    private static volatile boolean trackerKicked = false;
    public static void registerSlot(int slot, Consumer<WebAppEntry> onWeb, Runnable onTutorial) { webOpeners.put(slot, onWeb); tutorialOpeners.put(slot, onTutorial); }
    public static void unregisterSlot(int slot) { tapsBySlot.remove(slot); webOpeners.remove(slot); tutorialOpeners.remove(slot); }
    public static String clean(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\u2192') sb.append("->");
            else if (ch == '\u2190') sb.append("<-");
            else if (ch == '\u2194') sb.append("<->");
            else if (ch == '\u2713') sb.append("OK");
            else if (ch == '\u00B7' || ch == '\u2014' || ch == '\u2013') sb.append('-');
            else if (ch == '\u201C' || ch == '\u201D') sb.append('"');
            else if (ch == '\u2019' || ch == '\u2018') sb.append('\'');
            else if (ch == '\u2026') sb.append("...");
            else if (ch == '\u00B0') sb.append(" deg");
            else if (ch == '\u00B1') sb.append("+/-");
            else if (ch >= 32 && ch <= 126) sb.append(ch);
            else if (ch == '\t' || ch == '\n') sb.append(' ');
        }
        return sb.toString().replaceAll(" {2,}", " ").trim();
    }
    public static boolean queryMatches(String query, String hay) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return true;
        Boolean h = HeliumCore.settingsQueryMatch(q, hay);
        if (h != null) return h;
        String low = hay == null ? "" : hay.toLowerCase();
        for (String tok : q.toLowerCase().split("\\s+")) if (!tok.isEmpty() && !low.contains(tok)) return false;
        return true;
    }
    private static final class Entry {
        final String kind;
        final List<String> fields;
        final IntConsumer tap;
        Entry(String kind, List<String> fields, IntConsumer tap) { this.kind = kind; this.fields = fields; this.tap = tap; }
    }
    private static final class Rows {
        final List<Entry> entries = new ArrayList<>();
        void add(String kind, List<String> fields, IntConsumer tap) {
            List<String> cl = new ArrayList<>(fields.size());
            for (String f : fields) cl.add(clean(f));
            entries.add(new Entry(kind, cl, tap != null ? tap : k -> {}));
        }
        void d(String t, String sub) { add("D", Arrays.asList(t, sub), null); }
        void h(String t) { add("H", Collections.singletonList(t.toUpperCase()), null); }
        void n(String t) { add("N", Collections.singletonList(t), null); }
        void i(String t, String d, Boolean ok) { add("I", Arrays.asList(t, d, ok == null ? "-" : ok ? "1" : "0"), null); }
        void b(String t, String d, String label, Runnable f) { add("B", Arrays.asList(t, d, label), k -> f.run()); }
        void t(String t, String d, boolean on, Consumer<Boolean> f) { add("T", Arrays.asList(t, d, on ? "1" : "0"), k -> f.accept(!on)); }
        void c(String t, List<String> opts, int sel, IntConsumer f) {
            StringBuilder sb = new StringBuilder();
            int lim = Math.min(63, opts.size());
            for (int k = 0; k < lim; k++) { if (k > 0) sb.append('|'); sb.append(clean(opts.get(k)).replace('|', '/')); }
            add("C", Arrays.asList(t, sb.toString(), String.valueOf(sel)), k -> { if (k >= 0 && k < opts.size()) f.accept(k); });
        }
    }
    public static String tabsText() { return String.join("\n", TABS); }
    public static String themeNamesText() {
        StringBuilder sb = new StringBuilder();
        AmniPreset[] vals = AmniPreset.values();
        for (int i = 0; i < vals.length; i++) { if (i > 0) sb.append('\n'); sb.append(vals[i].label); }
        return sb.toString();
    }
    public static int tabIndexFor(String name) {
        if (name == null) return 0;
        String u = name.toUpperCase();
        if ("LOOK".equals(u) || "LOOKS".equals(u) || "THEME".equals(u) || "THEMES".equals(u)) return 0;
        if ("SETUP".equals(u) || "GENERAL".equals(u) || "TUTORIAL".equals(u)) return 1;
        if ("APPS".equals(u) || "UPDATES".equals(u) || "MEDIA".equals(u) || "DRM".equals(u)) return 2;
        if ("MAP".equals(u) || "AMNI-MAP".equals(u) || "NAV".equals(u)) return 3;
        if ("WIRE".equals(u) || "AMNI WIRE".equals(u) || "CAR / USB".equals(u) || "LINK".equals(u)) return 4;
        if ("ABOUT".equals(u)) return 5;
        return 0;
    }
    public static void onShow(Context ctx, int tab) {
        msg = null;
        if (tab == 2 || tab == 5) Bg.io(() -> { OtaUpdater.refreshInstalled(ctx); if (OtaUpdater.state.get().lastCheckedMs == 0L) OtaUpdater.checkForUpdates(ctx, true); });
        if (tab == 3) AmniMapStudio.ensureLoaded(ctx);
    }
    private static String emitEntries(List<Entry> entries, int slot) {
        StringBuilder sb = new StringBuilder();
        List<IntConsumer> handlers = new ArrayList<>(entries.size());
        for (Entry e : entries) {
            sb.append(e.kind);
            for (String f : e.fields) sb.append('\t').append(f);
            sb.append('\n');
            handlers.add(e.tap);
        }
        tapsBySlot.put(slot, handlers);
        return sb.toString();
    }
    public static String build(Context ctx, int tab, String query, int slot) {
        AmniDriveApp a = (AmniDriveApp) ctx.getApplicationContext();
        String q = query == null ? "" : query.trim();
        if (!q.isEmpty()) return buildSearch(ctx, a, q, slot);
        Rows r = new Rows();
        if (msg != null) r.i("Status", msg, null);
        if (tab == 0) look(r, a);
        else if (tab == 1) setup(r, ctx, a, slot);
        else if (tab == 2) apps(r, ctx, slot);
        else if (tab == 3) map(r, a);
        else if (tab == 4) wire(r, ctx, a);
        else about(r, ctx, slot);
        return emitEntries(r.entries, slot);
    }
    private static String buildSearch(Context ctx, AmniDriveApp a, String query, int slot) {
        Rows all = new Rows();
        boolean themeMatch = queryMatches(query, "theme color dark light appearance preset");
        if (!themeMatch) for (AmniPreset p : AmniPreset.values()) if (queryMatches(query, p.label)) { themeMatch = true; break; }
        if (themeMatch) { all.h("Themes (39 live previews)"); all.d("Theme Studio", "Matching themes shown below"); }
        String[] secNames = { "LOOK", "SETUP", "APPS", "MAP", "WIRE", "ABOUT" };
        Rows[] secRows = { new Rows(), new Rows(), new Rows(), new Rows(), new Rows(), new Rows() };
        look(secRows[0], a); setup(secRows[1], ctx, a, slot); apps(secRows[2], ctx, slot); map(secRows[3], a); wire(secRows[4], ctx, a); about(secRows[5], ctx, slot);
        int matched = themeMatch ? 1 : 0;
        for (int s = 0; s < secNames.length; s++) {
            List<Entry> hits = new ArrayList<>();
            for (Entry e : secRows[s].entries) {
                if (!"H".equals(e.kind) && !"D".equals(e.kind) && queryMatches(query, secNames[s] + " " + String.join(" ", e.fields))) hits.add(e);
            }
            if (!hits.isEmpty()) { all.h(secNames[s] + " (" + hits.size() + ")"); all.entries.addAll(hits); matched += hits.size(); }
        }
        if (matched == 0) all.n("No settings matched \"" + query + "\". Try tutorial, theme, font, night, focus, dock, swap, map, drm, audio, or usb.");
        return emitEntries(all.entries, slot);
    }
    public static void tap(int packed, int slot) {
        List<IntConsumer> list = tapsBySlot.get(slot);
        if (list == null) return;
        int row = packed / 64;
        if (row >= 0 && row < list.size()) list.get(row).accept(packed % 64);
    }
    private static void open(Context ctx, Intent i) { CarBluetooth.startOnDefaultDisplay(ctx, i); }
    private static void triggerTutorial(Context ctx, int slot) {
        Runnable r = tutorialOpeners.get(slot);
        if (r != null) r.run();
        else open(ctx, new Intent(ctx, MainActivity.class).putExtra(MainActivity.EXTRA_TUTORIAL, true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
    private static void appInfo(Context ctx, String pkg) { open(ctx, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }
    private static void perm(Context ctx, String[] perms) {
        Activity act = VoiceSearch.findActivity(ctx);
        boolean onPhone = false;
        if (act != null) {
            onPhone = true;
            try { if (Build.VERSION.SDK_INT >= 30 && act.getDisplay() != null) onPhone = act.getDisplay().getDisplayId() == 0; } catch (Throwable ignored) {}
        }
        if (act != null && onPhone) act.requestPermissions(perms, 7);
        else appInfo(ctx, ctx.getPackageName());
    }
    @SuppressLint("MissingPermission")
    private static void setup(Rows r, Context ctx, AmniDriveApp a, int slot) {
        long now = System.currentTimeMillis();
        if (now - lastProbe > 2300L) { lastProbe = now; CarApps.probe(); CarEngine.refresh(ctx); }
        DriveConfig cfg = a.configStore.current();
        ConfigStore cs = a.configStore;
        r.h("Setup tutorial");
        r.b("Interactive tutorial & setup guide", "Walk through layout, theme, audio, and car connection steps.", "TUTORIAL", () -> triggerTutorial(ctx, slot));
        r.h("Car audio & focus");
        r.t("Auto-mute phone on USB car audio", "Sets phone media volume to 0 when USB car audio connects and restores your previous volume on disconnect.", cfg.autoMutePhoneOnCarAudio, v -> { cs.setAutoMutePhoneOnCarAudio(v); PhoneAudioMute.sync(ctx); });
        r.t("Voice guidance", "Spoken turn-by-turn directions. Music ducks while it speaks.", cfg.voiceNav, v -> { cs.setVoiceNav(v); AmniMapStudio.update(ctx, false, p -> p.withVoiceMode(v ? "all" : "mute")); });
        r.t("Message banner", "Shows incoming message sender and app on the dash.", cfg.msgBanner, cs::setMsgBanner);
        r.t("Read messages aloud", "Off by default. Turn on to speak incoming messages aloud.", cfg.msgAutoRead, cs::setMsgAutoRead);
        r.t("Full screen", "Hides Android status and navigation bars while driving.", cfg.huFullscreen, cs::setHuFullscreen);
        List<PermissionGuide.Item> items = PermissionGuide.items();
        int left = 0;
        for (PermissionGuide.Item it : items) if (!PermissionGuide.isGranted(ctx, it.id)) left++;
        r.h(left == 0 ? "Permissions - all set" : "Allow once (" + left + " left)");
        for (PermissionGuide.Item item : items) {
            if (PermissionGuide.isGranted(ctx, item.id)) r.i(item.title, item.why, true);
            else r.b(item.title, item.why, "ALLOW", () -> PermissionGuide.grant(ctx, item.id, p -> perm(ctx, p)));
        }
        r.h("Car status");
        if (Boolean.TRUE.equals(CarSession.live.get())) {
            boolean btAud = CarBluetooth.isAudioConnected(ctx);
            Map<String, String> labels = new HashMap<>();
            labels.put("display", "Car screen"); labels.put("apps-in-windows", "Apps in car windows"); labels.put("audio", "Car speakers"); labels.put("mic", "Microphone"); labels.put("keyboard", "Car keyboard");
            for (CarSession.Path p : CarSession.paths(true, CarSession.speakers, Boolean.TRUE.equals(CarMic.available.get()), Boolean.TRUE.equals(CarApps.ready.get()) ? ShellAngel.VERSION : -1, ShellAngel.VERSION, MirrorTouch.me != null, VoiceSearch.hasMicPermission(ctx), btAud)) {
                String d = p.detail.isEmpty() ? "" : Character.toUpperCase(p.detail.charAt(0)) + p.detail.substring(1);
                r.i(labels.getOrDefault(p.name, p.name), d, p.ok);
            }
            r.i("Car sound", btAud ? "Playing natively over car Bluetooth." : Boolean.TRUE.equals(AaAudioStreamer.armed.get()) ? "USB audio bridge active." : "Connect car Bluetooth for native audio.", btAud || Boolean.TRUE.equals(AaAudioStreamer.armed.get()));
        } else r.n("Plug into the car and these fill in automatically.");
        r.h("Auto-start");
        r.t("Start on power", "Open dash when plugged into car power.", cfg.autoStartOnPower, cs::setAutoPower);
        r.t("Start on Bluetooth", "Open dash when phone connects to your car stereo.", cfg.autoStartOnBluetooth, cs::setAutoBt);
        r.t("Car mode", "Switch Android into car mode on connect.", cfg.autoEnterCarMode, cs::setAutoCarMode);
        Set<BluetoothDevice> bonded = null;
        try { BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE); if (bm != null && bm.getAdapter() != null) bonded = bm.getAdapter().getBondedDevices(); } catch (Throwable ignored) {}
        if (bonded != null && !bonded.isEmpty()) {
            r.h("My car's Bluetooth" + (!cfg.carBtMac.trim().isEmpty() ? " - set" : ""));
            for (BluetoothDevice d : bonded) {
                String mac = ""; String name = null;
                try { mac = d.getAddress() != null ? d.getAddress() : ""; name = d.getName(); } catch (Throwable ignored) {}
                boolean sel = mac.equalsIgnoreCase(cfg.carBtMac);
                String fMac = mac;
                r.b(name != null ? name : fMac, fMac, sel ? "MY CAR" : "PICK", () -> { cs.setCarMac(sel ? "" : fMac); cs.setAutoBt(!sel); });
            }
        }
    }
    private static void look(Rows r, AmniDriveApp a) {
        UiTheme th = a.themeStore.current();
        ThemeStore ts = a.themeStore;
        r.h("Theme studio (39 themes)");
        r.d("Theme Studio", "Expand for live visual theme previews");
        r.c("Night mode from", NightModeSource.LABELS, th.nightModeSource, ts::setNightModeSource);
        r.n("The car follows your head unit's night signal. Phone light sensor uses ambient lux with hysteresis.");
        r.h("Focus & layout");
        r.t("Focus mode", "Hides the controls dock and trims card clutter for maximum map and media room. Tap DOCK anytime to restore.", th.focusMode, ts::setFocusMode);
        r.t("Swap Map <-> Media", "Flips map and media sides in Map Hero, Split, Solar Orbit, Hex, Capsule, and every dual-pane layout.", th.swapMapMedia, ts::setSwapMapMedia);
        List<String> layLabels = new ArrayList<>();
        for (TileLayout tl : TileLayout.CHOICES) layLabels.add(tl.label.toUpperCase());
        r.c("Layout", layLabels, TileLayout.CHOICES.indexOf(th.tileLayout.canonical()), i -> ts.setTileLayout(TileLayout.CHOICES.get(i)));
        r.c("Dock position", Arrays.asList("LEFT RAIL", "BOTTOM DOCK", "RIGHT RAIL"), th.dockPosition, ts::setDockPosition);
        r.h("Font & text");
        List<String> fontLabels = new ArrayList<>();
        for (AppFont f : AppFont.values()) fontLabels.add(f.label);
        r.c("Font style", fontLabels, th.appFont.ordinal(), i -> ts.setAppFont(AppFont.values()[i]));
        int fsIdx = -1; for (int i = 0; i < FONT_SCALE_VAL.length; i++) if (Math.abs(th.fontScale - FONT_SCALE_VAL[i]) < 0.04f) { fsIdx = i; break; }
        r.c("Text size", FONT_SCALE_LBL, fsIdx, i -> ts.setFontScale(FONT_SCALE_VAL[i]));
        r.h("Customize controls dock");
        for (DockButtons.Entry e : DockButtons.ALL) {
            if (e.bit != DockButtons.SETTINGS) {
                boolean on = (th.dockMask & e.bit) != 0;
                r.t(e.label, e.bit == DockButtons.SWAP ? "1-tap Swap Map <-> Media button right on the dock." : "Show " + e.label + " on the controls dock.", on, v -> ts.setDockMask(v ? (th.dockMask | e.bit) : (th.dockMask & ~e.bit)));
            }
        }
        r.h("Colors & display");
        int accIdx = -1; for (int i = 0; i < ACCENT_HEX.length; i++) if (th.accent != null && ACCENT_HEX[i] == th.accent) { accIdx = i; break; }
        r.c("Custom accent", ACCENT_LBL, accIdx, i -> { long c = ACCENT_HEX[i]; ts.setAccent(th.accent != null && th.accent == c ? null : c); });
        r.t("Edgeless panels", "Panels run to the screen edges with square corners.", th.cornerStyle == 0, v -> ts.setCornerStyle(v ? 0 : 1));
        r.t("High contrast", "Pure black/white surfaces and crisp borders for sun glare.", th.highContrast, ts::setHighContrast);
        r.t("Large touch targets", "Extra padding for bumpy roads or gloves.", th.largeTargets, ts::setLargeTargets);
        int usIdx = -1; for (int i = 0; i < UI_SCALE_VAL.length; i++) if (Math.abs(th.carUiScale - UI_SCALE_VAL[i]) < 0.04f) { usIdx = i; break; }
        r.c("Car screen size", UI_SCALE_LBL, usIdx, i -> ts.setCarUiScale(UI_SCALE_VAL[i]));
        r.c("Fallback map style", Arrays.asList("AUTO - MATCH THEME", "DARK", "LIGHT", "SATELLITE"), th.basemap + 1, i -> ts.setBasemap(i - 1));
    }
    private static void apps(Rows r, Context ctx, int slot) {
        r.h("DRM & Non-Screenshare Streaming");
        CarDrmProbe.DrmInfo drm = CarDrmProbe.snapshot();
        boolean extDisp = PhysicalDisplayHost.isPhysicalExternalConnected();
        r.i("Widevine Hardware DRM", "Security " + drm.securityLevel + " - HDCP " + drm.hdcpLevel + " (max " + drm.maxHdcpLevel + ")" + (BuildConfig.NON_SCREENSHARE_DRM ? " - Non-Screenshare Edition" : ""), drm.l1Ready);
        r.i("Physical External Display (HDMI / USB-C)", extDisp ? "Connected: " + PhysicalDisplayHost.externalDisplayName.get() + " (Native Widevine L1 ready)" : "None connected. Plug USB-C DP-Alt or HDMI for native L1, or stream via W3C EME Web Theater.", extDisp);
        List<String> catLbls = new ArrayList<>();
        for (WebAppEntry e : WebAppEntry.CATALOG) catLbls.add(e.label);
        r.c("Open streaming or web app", catLbls, -1, i -> { Consumer<WebAppEntry> fn = webOpeners.getOrDefault(slot, onOpenWebApp); if (fn != null) fn.accept(WebAppEntry.CATALOG.get(i)); });
        r.n("Netflix, Disney+, Max, Hulu, Prime, Apple TV+, Peacock, Paramount+, and Crunchyroll launch native Widevine L1 directly on phone and USB-C/HDMI displays, and use W3C EME Web Theater on car virtual screens.");
        CarEngine.Step st = CarEngine.refresh(ctx);
        boolean on = st == CarEngine.Step.RUNNING, wifiOn = SelfAdb.wirelessSettingOn(ctx);
        String diag = CarApps.lastDiag.get(); if (diag != null && diag.trim().isEmpty()) diag = null;
        String adbMsg = !on ? SelfAdb.detail.get() : null; if (adbMsg != null && adbMsg.trim().isEmpty()) adbMsg = null;
        String prefix = on ? "ON. " : wifiOn ? "WIRELESS DEBUGGING ON. " : "OFF. ";
        String desc = (on && diag != null) ? prefix + diag : adbMsg != null ? prefix + adbMsg : prefix + st.hint;
        r.h("Apps on the car screen");
        r.b("Open apps inside car windows", desc, st.button, () -> CarEngine.turnOn(ctx));
        if (!on) r.n("From a computer you can also run: " + ShellAngel.COMMAND);
        r.h("Default media app");
        String curMedia = DashChoices.mediaPkg(ctx);
        String[][] cands = { { "com.spotify.music", "Spotify" }, { "com.google.android.apps.youtube.music", "YT Music" }, { "com.apple.android.music", "Apple Music" }, { "com.audible.application", "Audible" }, { "au.com.shiftyjelly.pocketcasts", "Pocket Casts" }, { "org.videolan.vlc", "VLC" } };
        List<String[]> audioPkgs = new ArrayList<>();
        List<String> audioLbls = new ArrayList<>();
        int selAudio = -1;
        for (String[] pair : cands) {
            try { ctx.getPackageManager().getPackageInfo(pair[0], 0); if (pair[0].equals(curMedia)) selAudio = audioPkgs.size(); audioPkgs.add(pair); audioLbls.add(pair[1]); } catch (Throwable ignored) {}
        }
        if (!audioPkgs.isEmpty()) r.c("Preferred music app", audioLbls, selAudio, i -> DashChoices.setMediaPkg(ctx, audioPkgs.get(i)[0]));
        else r.n("Install Spotify, YouTube Music, or any music app and it will show here.");
        r.t("Auto-play on car connect", "Starts your preferred music app when the car connects, or resumes the last one you played.", DashChoices.autoPlay(ctx), v -> DashChoices.setAutoPlay(ctx, v));
        r.h("Amni companion apps");
        OtaUpdater.OtaState o = OtaUpdater.state.get();
        List<OtaUpdater.CompanionAppStatus> list = o.apps;
        if (list.isEmpty()) { list = new ArrayList<>(); for (OtaUpdater.CompanionApp ca : OtaUpdater.FALLBACK_CATALOG) list.add(new OtaUpdater.CompanionAppStatus(ca, false, 0L, null, false)); }
        for (OtaUpdater.CompanionAppStatus appSt : list) {
            OtaUpdater.CompanionApp ap = appSt.app;
            String inst = "v" + (appSt.installedVersionName != null ? appSt.installedVersionName : appSt.installedVersionCode);
            String ver = appSt.updateAvailable() ? "Installed " + inst + ", v" + ap.versionName + " available." : appSt.installed ? "Installed " + inst + "." : !ap.versionName.trim().isEmpty() ? "Available v" + ap.versionName + "." : "From amni-scient.com.";
            String label = ap.id.equals(o.downloadingId) ? ((int) (o.downloadProgress * 100f)) + "%" : appSt.updateAvailable() ? "UPDATE" : appSt.installed ? "OPEN" : "INSTALL";
            r.b(ap.name, ap.blurb + " " + ver, label, () -> {
                if (OtaUpdater.state.get().downloadingId == null) {
                    if (appSt.installed && !appSt.updateAvailable()) { Intent li = ctx.getPackageManager().getLaunchIntentForPackage(ap.packageName); if (li != null) open(ctx, li); }
                    else Bg.io(() -> OtaUpdater.downloadAndInstall(ctx, ap.id, ap.name + " " + ap.versionName, ap.downloadUrl, ap.sha256));
                }
            });
        }
    }
    private static void map(Rows r, AmniDriveApp a) {
        r.h("Navigation app & Google Maps fallback");
        List<DashChoices.NavCand> navApps = new ArrayList<>();
        List<String> navLbls = new ArrayList<>();
        String curMap = DashChoices.resolveMapPkg(a);
        int selNav = 0;
        for (DashChoices.NavCand c : DashChoices.NAV_CANDIDATES) {
            boolean ok = DashChoices.AMNI_MAP_PKG.equals(c.pkg);
            if (!ok) { try { ok = a.getPackageManager().getLaunchIntentForPackage(c.pkg) != null; } catch (Throwable ignored) {} }
            if (ok) { if (c.pkg.equals(curMap)) selNav = navApps.size(); navApps.add(c); navLbls.add(c.label); }
        }
        if (!navApps.isEmpty()) r.c("Car dash map app", navLbls, selNav, i -> DashChoices.setMapPkg(a, navApps.get(i).pkg));
        r.n("Amni-Map automatically falls back to your phone's Google/Android Geocoder for addresses and businesses missing from OpenStreetMap and adds a 1-tap 'Search in Google Maps' row. Or pick Google Maps / Waze above (or in Apps & Media) to run it live inside your car dash Map pane.");
        UiTheme th = a.themeStore.current();
        boolean light = AmniPalette.paletteFor(th.preset, th.accent).isLight;
        AmniMapPrefs m = AmniMapStudio.ensureLoaded(a);
        Consumer<UnaryOperator<AmniMapPrefs>> u = f -> AmniMapStudio.update(a, light, f);
        r.h("Amni-Map 3D Studio");
        int tmIdx = -1; for (int i = 0; i < MAP_THEME_KEY.length; i++) if (MAP_THEME_KEY[i].equals(m.themeMode)) { tmIdx = i; break; }
        r.c("Map theme", MAP_THEME_LBL, tmIdx, i -> u.accept(p -> p.withThemeMode(MAP_THEME_KEY[i])));
        r.h("3D world & camera");
        r.t("Heading up", "3D view looks ahead in your direction instead of north up.", m.headingUp, v -> u.accept(p -> p.withHeadingUp(v)));
        r.t("3D camera tilt", "Tilts the horizon forward while driving and routing.", m.perspective3d, v -> u.accept(p -> p.withPerspective3d(v)));
        r.t("3D buildings", "City skylines and landmarks.", m.buildings3d, v -> u.accept(p -> p.withBuildings3d(v)));
        r.t("3D trees", "Woodlands, parks and street trees.", m.trees3d, v -> u.accept(p -> p.withTrees3d(v)));
        r.t("3D bridges & overpasses", "Raised highway spans and piers.", m.bridges3d, v -> u.accept(p -> p.withBridges3d(v)));
        r.t("Terrain shading", "Hills and elevation shading.", m.terrain, v -> u.accept(p -> p.withTerrain(v)));
        r.t("Live traffic", "Congestion colors and live arrival delays.", m.traffic, v -> u.accept(p -> p.withTraffic(v)));
        List<String> lookLbls = new ArrayList<>(); int lkIdx = -1;
        for (int i = 0; i < AmniMapStudio.LOOKS.size(); i++) { AmniMapStudio.StrOpt o = AmniMapStudio.LOOKS.get(i); lookLbls.add(o.label); if (o.key.equals(m.look)) lkIdx = i; }
        r.c("Map style (" + AmniMapStudio.LOOKS.size() + ")", lookLbls, lkIdx, i -> u.accept(p -> p.withLook(AmniMapStudio.LOOKS.get(i).key)));
        List<String> vehLbls = new ArrayList<>(); int vhIdx = -1;
        for (int i = 0; i < AmniMapStudio.VEHICLES.size(); i++) { AmniMapStudio.StrOpt o = AmniMapStudio.VEHICLES.get(i); vehLbls.add(o.label); if (o.key.equals(m.vehicle)) vhIdx = i; }
        r.c("3D vehicle (" + AmniMapStudio.VEHICLES.size() + ")", vehLbls, vhIdx, i -> u.accept(p -> p.withVehicle(AmniMapStudio.VEHICLES.get(i).key)));
        List<String> pntLbls = new ArrayList<>(); int pnIdx = -1;
        for (int i = 0; i < AmniMapStudio.PAINTS.size(); i++) { AmniMapStudio.PaintOpt o = AmniMapStudio.PAINTS.get(i); pntLbls.add(o.label); if (o.hex == m.paintHex) pnIdx = i; }
        r.c("Vehicle paint", pntLbls, pnIdx, i -> u.accept(p -> p.withPaintHex(AmniMapStudio.PAINTS.get(i).hex)));
        r.h("Routing & voice");
        r.t("Avoid highways", "Prefer local and scenic roads.", m.avoidHighways, v -> u.accept(p -> p.withAvoidHighways(v)));
        r.t("Avoid tolls", "Route around toll roads and bridges.", m.avoidTolls, v -> u.accept(p -> p.withAvoidTolls(v)));
        int vmIdx = -1; for (int i = 0; i < VOICE_KEY.length; i++) if (VOICE_KEY[i].equals(m.voiceMode)) { vmIdx = i; break; }
        r.c("Voice", VOICE_LBL, vmIdx, i -> u.accept(p -> p.withVoiceMode(VOICE_KEY[i])));
    }
    private static void wire(Rows r, Context ctx, AmniDriveApp a) {
        DriveConfig cfg = a.configStore.current();
        if (LocationTracker.hasLocationPermission(ctx) && a.tracker.location.get() == null && !trackerKicked) {
            trackerKicked = true; try { a.tracker.start(); AoaProbeService.refreshForeground(ctx); } catch (Throwable ignored) {}
        }
        r.h("USB & wireless connection");
        Boolean gh = null;
        try { gh = ctx.getPackageManager().getApplicationInfo("com.google.android.projection.gearhead", 0).enabled; } catch (Throwable ignored) {}
        r.i("Google Android Auto", Boolean.TRUE.equals(gh) ? "Turned on. Disable or clear defaults if it steals USB." : "Off or not installed. Amni-Drive claims USB directly.", !Boolean.TRUE.equals(gh));
        if (gh != null) r.b("Android Auto app info", "Disable or clear defaults so Amni-Drive owns USB.", "APP INFO", () -> appInfo(ctx, "com.google.android.projection.gearhead"));
        AaCertStore.CertStatus cert = AaCertStore.status(ctx);
        int refusal = AaCertStore.lastAuthStatus != null ? AaCertStore.lastAuthStatus : 0;
        boolean good = cert.googleRootVerified && !cert.expired && refusal == 0;
        String certSub = ("DOWNLOADED".equals(cert.source) || "IMPORTED".equals(cert.source) ? cert.source + ", valid until " + cert.expiryLabel() : "Built-in fallback.") + (refusal != 0 ? " Last refusal: " + refusal + "." : "");
        r.i("Head unit certificate", certSub, good);
        r.b("Download certificate", "Downloads and verifies against Google root.", "DOWNLOAD", () -> {
            msg = "Downloading certificate...";
            Bg.io(() -> {
                try { msg = "Certificate installed, valid until " + AaCertStore.downloadFromIscle(ctx).expiryLabel(); }
                catch (Throwable t) { msg = "Download failed: " + t.getMessage(); }
            });
        });
        if (!"FALLBACK".equals(cert.source)) r.b("Clear certificate", "Revert to built-in fallback.", "CLEAR", () -> { AaCertStore.clearDownloaded(ctx); AaCertStore.clearImported(ctx); msg = "Certificate cleared"; });
        WirelessAaService.WirelessState waa = WirelessAaService.state.get();
        r.i("Wireless AA: " + waa.phase, (!waa.ssid.trim().isEmpty() ? "Wi-Fi: " + waa.ssid + ". " : "") + waa.lastLog, waa.running);
        r.b(waa.running ? "Stop wireless AA" : "Start wireless AA", "Bluetooth + Wi-Fi port 5277.", waa.running ? "STOP" : "START", () -> { if (WirelessAaService.state.get().running) WirelessAaService.stop(ctx); else WirelessAaService.start(ctx); });
        r.b("Connect Wi-Fi 192.168.43.1", "Direct TCP to car adapter.", "CONNECT", () -> WirelessAaService.connectTcp(ctx, "192.168.43.1", 5277));
        if (!BuildConfig.NON_SCREENSHARE_DRM) {
            boolean armed = Boolean.TRUE.equals(AaAudioStreamer.armed.get());
            r.h("Car speaker audio (USB / Wi-Fi)");
            r.i("USB audio bridge", Boolean.TRUE.equals(AaAudioStreamer.streaming.get()) ? "Playing through car speakers now." : armed ? "Armed. Streams audio over USB without Bluetooth." : "Optional. Stream phone audio over USB without Bluetooth.", armed);
            r.b(armed ? "Turn off audio bridge" : "Turn on audio bridge", "", armed ? "TURN OFF" : "TURN ON", () -> { if (Boolean.TRUE.equals(AaAudioStreamer.armed.get())) AaAudioStreamer.stopAll(ctx); else AudioCaptureGrantActivity.launch(ctx); });
        } else {
            r.h("Non-Screenshare DRM Audio");
            r.i("MediaProjection stripped", "Car audio routes over native Bluetooth / HDMI so Widevine DRM never blanks.", true);
        }
        r.h("Connection controls");
        int pIdx = -1; for (int i = 0; i < PATH_VAL.length; i++) if (PATH_VAL[i].equals(cfg.aaPathMode)) { pIdx = i; break; }
        r.c("Path mode", PATH_LBL, pIdx, i -> a.configStore.setAaPathMode(PATH_VAL[i]));
        r.b("Take USB link now", "Sets mode to OWN and claims USB.", "CLAIM", () -> { a.configStore.setAaPathMode(DriveConfig.PATH_OWN); AoaProbeService.claim(ctx); });
        r.b("Start full car screen", "Starts virtual display projection.", "START", () -> ProjectionHostService.start(ctx));
        r.b("Check connection", "Runs session watcher tick.", "CHECK", () -> AaSessionWatchService.tick(ctx));
        r.h("Amni Link & Dev Bridge");
        r.b("Amni Link (Wi-Fi head unit)", "Port " + LinkProto.PORT + " / video " + LinkProto.VIDEO_PORT + ".", "OPEN", () -> open(ctx, new Intent(ctx, LinkActivity.class)));
        r.i("Mesh dev token", MeshDevBridgeService.token(ctx), null);
        r.b("Start dev bridge", "HTTP port " + MeshDevBridgeService.PORT + ".", "START", () -> MeshDevBridgeService.start(ctx));
        r.b("Stop dev bridge", "", "STOP", () -> MeshDevBridgeService.stop(ctx));
    }
    private static void about(Rows r, Context ctx, int slot) {
        OtaUpdater.OtaState o = OtaUpdater.state.get();
        OtaUpdater.RemoteRelease rel = o.selfRelease;
        r.h("About & updates");
        String ed = BuildConfig.NON_SCREENSHARE_DRM ? " · Non-Screenshare DRM Edition" : "";
        r.i("Amni-Drive v" + BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")" + ed, o.selfUpdateAvailable && rel != null ? "Update v" + rel.versionName + " is ready." : "Pure Gold + Helium native car dash. Zero Kotlin, zero AndroidX.", !o.selfUpdateAvailable);
        if (o.downloadingId != null) r.i("Downloading", Math.max(0, Math.min(100, (int) (o.downloadProgress * 100f))) + "%", null);
        if (o.errorMsg != null) r.i("Update problem", o.errorMsg, false);
        if (o.selfUpdateAvailable && rel != null) r.b("Install update", "Amni-Drive v" + rel.versionName, "INSTALL", () -> { if (OtaUpdater.state.get().downloadingId == null) Bg.io(() -> OtaUpdater.downloadAndInstall(ctx, "amni-drive", "Amni-Drive v" + rel.versionName, rel.url, rel.sha256)); });
        r.b("Check for updates", "", o.checking ? "CHECKING..." : "CHECK NOW", () -> { if (!OtaUpdater.state.get().checking) Bg.io(() -> OtaUpdater.checkForUpdates(ctx, false)); });
        if (o.pendingInstallApkPath != null) r.b("Finish install", "Tap to finish APK install.", "FINISH", () -> OtaUpdater.resumePendingInstall(ctx));
        r.t("Auto-check updates", "Checks amni-scient.com every 7 hours with SHA-256 verification.", o.autoCheckEnabled, v -> OtaUpdater.setAutoCheckEnabled(ctx, v));
        r.b("Setup guide & tutorial", "Walk through the setup tutorial again.", "TUTORIAL", () -> triggerTutorial(ctx, slot));
        r.b("Report a bug", "Sends a scrubbed log with personal data removed.", "REPORT", () -> CrashReportActivity.openBugReporter(ctx));
        r.b("Set as default launcher", "For dedicated Android head units or tablets.", "SET", () -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager rm = (RoleManager) ctx.getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) { open(ctx, rm.createRequestRoleIntent(RoleManager.ROLE_HOME)); return; }
            }
            open(ctx, new Intent(Settings.ACTION_HOME_SETTINGS));
        });
        r.b("Website", OtaUpdater.SITE_URL, "OPEN", () -> open(ctx, new Intent(Intent.ACTION_VIEW, Uri.parse(OtaUpdater.SITE_URL))));
        r.n("Map data (c) OpenStreetMap contributors. Routing OSRM. Weather Open-Meteo. amni-scient.com");
    }
}
