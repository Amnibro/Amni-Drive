package com.amni.drive.shell;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarMirror;
import com.amni.drive.wire.CarBluetooth;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public final class SelfAdb {
    public static final String ACTION_CODE = "com.amni.drive.SELF_ADB_CODE";
    public static final String KEY_CODE = "code";
    private static final String CHANNEL = "amni_helper";
    private static final int NOTE_ID = 7717;
    private static final String TAG = "Amni.SelfAdb";
    private static final String TLS_PAIR = "_adb-tls-pairing._tcp";
    private static final String TLS_CONN = "_adb-tls-connect._tcp";
    private static final String TCP_CONN = "_adb._tcp";
    public enum State { UNPAIRED, PAIRING, PAIRED, CONNECTING, RUNNING, FAILED }
    public static final StateBox<State> state = new StateBox<>(State.UNPAIRED);
    public static final StateBox<String> detail = new StateBox<>("");
    private static final ExecutorService nsdExec = Executors.newCachedThreadPool();
    private static final Object opLock = new Object();
    private static Runnable pairStop;
    private static volatile String pairHost;
    private static volatile int pairPort = -1;
    private static final AtomicBoolean retryRunning = new AtomicBoolean(false);
    private static File dir(Context ctx) { File d = new File(ctx.getNoBackupFilesDir(), "selfadb"); d.mkdirs(); return d; }
    public static boolean paired(Context ctx) { return new File(dir(ctx), "paired").exists(); }
    public static boolean wssGranted(Context ctx) { return ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED; }
    public static boolean wirelessSettingOn(Context ctx) {
        try { return Settings.Global.getInt(ctx.getContentResolver(), "adb_wifi_enabled") != 0; } catch (Throwable ignored) { return false; }
    }
    @SuppressWarnings("deprecation")
    private static List<Network> wifiNetworks(Context ctx) {
        List<Network> out = new ArrayList<>();
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return out;
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) out.add(n);
            }
        } catch (Throwable ignored) {}
        return out;
    }
    @SuppressWarnings("deprecation")
    public static boolean wifiConnected(Context ctx) {
        try {
            Context app = ctx.getApplicationContext();
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            boolean anyWifi = !wifiNetworks(app).isEmpty();
            NetworkCapabilities actNc = cm != null ? cm.getNetworkCapabilities(cm.getActiveNetwork()) : null;
            boolean activeWifi = actNc != null && actNc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            boolean mgrOn = wm != null && wm.isWifiEnabled() && wm.getConnectionInfo() != null && wm.getConnectionInfo().getNetworkId() != -1;
            return HeliumCore.adbWifiAvailable(anyWifi, activeWifi, mgrOn);
        } catch (Throwable ignored) { return false; }
    }
    private static String localIpsCsv() {
        try {
            StringBuilder sb = new StringBuilder();
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                Enumeration<InetAddress> addrs = nis.nextElement().getInetAddresses();
                while (addrs.hasMoreElements()) {
                    String h = addrs.nextElement().getHostAddress();
                    if (h != null) { if (sb.length() > 0) sb.append(','); sb.append(h); }
                }
            }
            return sb.length() > 0 ? sb.toString() : "127.0.0.1,::1";
        } catch (Throwable ignored) { return "127.0.0.1,::1"; }
    }
    private static List<String> connectHosts(String host) {
        LinkedHashSet<String> s = new LinkedHashSet<>();
        s.add("127.0.0.1");
        s.add("::1");
        if (host != null) {
            int pct = host.indexOf('%');
            String clean = (pct >= 0 ? host.substring(0, pct) : host).trim();
            if (!clean.isEmpty()) s.add(clean);
        }
        return new ArrayList<>(s);
    }
    private static boolean portReachable(String host, int port) {
        if (port <= 0) return false;
        for (String h : connectHosts(host)) {
            try (Socket s = new Socket()) { s.connect(new InetSocketAddress(h, port), 550); return true; } catch (Throwable ignored) {}
        }
        return false;
    }
    private static int sysPropPort() {
        try {
            String v = (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class).invoke(null, "service.adb.tls.port", "");
            int p = v != null ? Integer.parseInt(v.trim()) : -1;
            return p >= 1024 && p <= 65535 && portReachable("127.0.0.1", p) ? p : -1;
        } catch (Throwable ignored) { return -1; }
    }
    @SuppressWarnings("deprecation")
    private static void tryResolved(NsdServiceInfo si, String csv, BiConsumer<String, Integer> onHit) {
        int p = si.getPort();
        if (p <= 0) return;
        List<String> addrs = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 34) {
            List<InetAddress> raw = new ArrayList<>(si.getHostAddresses());
            raw.sort((a, b) -> Boolean.compare(b instanceof Inet4Address, a instanceof Inet4Address));
            for (InetAddress ia : raw) {
                String ha = ia.getHostAddress();
                if (ha != null) { int pct = ha.indexOf('%'); addrs.add(pct >= 0 ? ha.substring(0, pct) : ha); }
            }
        } else if (si.getHost() != null && si.getHost().getHostAddress() != null) {
            String ha = si.getHost().getHostAddress();
            int pct = ha.indexOf('%');
            addrs.add(pct >= 0 ? ha.substring(0, pct) : ha);
        }
        boolean anyLocal = false;
        for (String a : addrs) if (!a.isEmpty() && HeliumCore.adbIsLocalIp(a, csv)) { anyLocal = true; break; }
        if ((anyLocal || addrs.isEmpty()) && portReachable("127.0.0.1", p)) { onHit.accept("127.0.0.1", p); return; }
        for (String h : addrs) {
            if (!h.isEmpty() && portReachable(h, p)) {
                onHit.accept(portReachable("127.0.0.1", p) ? "127.0.0.1" : h, p);
                return;
            }
        }
    }
    @SuppressWarnings("deprecation")
    private static Runnable watchNsd(Context ctx, String type, BiConsumer<String, Integer> onHit) {
        Context app = ctx.getApplicationContext();
        NsdManager nsd = (NsdManager) app.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return () -> {};
        WifiManager.MulticastLock mlock = null;
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) { mlock = wm.createMulticastLock("amni_selfadb_nsd"); mlock.setReferenceCounted(false); mlock.acquire(); }
        } catch (Throwable ignored) {}
        final WifiManager.MulticastLock finalLock = mlock;
        String csv = localIpsCsv();
        CopyOnWriteArrayList<Object> infoCbs = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<NsdManager.DiscoveryListener> discs = new CopyOnWriteArrayList<>();
        java.util.function.Supplier<NsdManager.DiscoveryListener> makeDisc = () -> new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String regType) {}
            @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) {}
            @Override public void onDiscoveryStopped(String serviceType) {}
            @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) {}
            @Override public void onServiceLost(NsdServiceInfo serviceInfo) {}
            @Override public void onServiceFound(NsdServiceInfo serviceInfo) {
                try {
                    if (Build.VERSION.SDK_INT >= 34) {
                        NsdManager.ServiceInfoCallback cb = new NsdManager.ServiceInfoCallback() {
                            @Override public void onServiceInfoCallbackRegistrationFailed(int errorCode) {}
                            @Override public void onServiceUpdated(NsdServiceInfo si) { tryResolved(si, csv, onHit); }
                            @Override public void onServiceLost() {}
                            @Override public void onServiceInfoCallbackUnregistered() {}
                        };
                        infoCbs.add(cb);
                        nsd.registerServiceInfoCallback(serviceInfo, nsdExec, cb);
                    } else {
                        nsd.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                            @Override public void onResolveFailed(NsdServiceInfo si, int code) {}
                            @Override public void onServiceResolved(NsdServiceInfo si) { tryResolved(si, csv, onHit); }
                        });
                    }
                } catch (Throwable ignored) {}
            }
        };
        try { NsdManager.DiscoveryListener d = makeDisc.get(); nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, d); discs.add(d); } catch (Throwable ignored) {}
        if (Build.VERSION.SDK_INT >= 33) {
            for (Network net : wifiNetworks(app)) {
                try { NsdManager.DiscoveryListener d = makeDisc.get(); nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, net, nsdExec, d); discs.add(d); } catch (Throwable ignored) {}
            }
        }
        return () -> {
            if (Build.VERSION.SDK_INT >= 34) {
                for (Object cb : infoCbs) { try { nsd.unregisterServiceInfoCallback((NsdManager.ServiceInfoCallback) cb); } catch (Throwable ignored) {} }
            }
            for (NsdManager.DiscoveryListener d : discs) { try { nsd.stopServiceDiscovery(d); } catch (Throwable ignored) {} }
            try { if (finalLock != null && finalLock.isHeld()) finalLock.release(); } catch (Throwable ignored) {}
        };
    }
    private static String[] discoverEndpoint(Context ctx, long waitMs) {
        int spProp = sysPropPort();
        if (spProp > 0) return new String[] { "127.0.0.1", String.valueOf(spProp) };
        AtomicReference<String[]> hit = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        Runnable s1 = watchNsd(ctx, TLS_CONN, (h, p) -> { if (hit.compareAndSet(null, new String[] { h, String.valueOf(p) })) latch.countDown(); });
        Runnable s2 = watchNsd(ctx, TCP_CONN, (h, p) -> { if (hit.get() == null && hit.compareAndSet(null, new String[] { h, String.valueOf(p) })) latch.countDown(); });
        try { latch.await(waitMs, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {} finally { s1.run(); s2.run(); }
        String[] ep = hit.get();
        if (ep != null) {
            int p = Integer.parseInt(ep[1]);
            return new String[] { portReachable("127.0.0.1", p) ? "127.0.0.1" : ep[0], ep[1] };
        }
        String saved = readText(new File(dir(ctx), "endpoint"));
        int col = saved.indexOf(':');
        String sh = col > 0 ? saved.substring(0, col) : "127.0.0.1";
        int sp = -1;
        if (col > 0) { try { sp = Integer.parseInt(saved.substring(col + 1).trim()); } catch (Throwable ignored) {} }
        int picked = HeliumCore.adbPickPort(-1, portReachable("127.0.0.1", 5555) ? 5555 : -1, portReachable(sh, sp) ? sp : -1);
        if (picked <= 0) return null;
        String chosenHost = portReachable("127.0.0.1", picked) ? "127.0.0.1" : (picked == sp ? sh : "127.0.0.1");
        return new String[] { chosenHost, String.valueOf(picked) };
    }
    public static void refresh(Context ctx) {
        State cur = state.get();
        if (cur == State.PAIRING || cur == State.CONNECTING) return;
        state.set(paired(ctx) ? State.PAIRED : State.UNPAIRED);
    }
    private static byte[] readBytes(File f) throws Exception {
        byte[] out = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0, n;
            while (off < out.length && (n = in.read(out, off, out.length - off)) > 0) off += n;
        }
        return out;
    }
    private static String readText(File f) {
        if (!f.exists()) return "";
        try { return new String(readBytes(f), StandardCharsets.UTF_8).trim(); } catch (Throwable ignored) { return ""; }
    }
    private static void writeBytes(File f, byte[] b) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
    }
    private static HeliumAdbClient client(Context ctx) throws Exception {
        File d = dir(ctx);
        File kf = new File(d, "key.pk8");
        File cf = new File(d, "cert.der");
        if (!kf.exists() || !cf.exists()) {
            byte[][] gen = HeliumAdbClient.generateSelfSignedKeyAndCert("Amni-Drive");
            writeBytes(kf, gen[0]);
            writeBytes(cf, gen[1]);
        }
        PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(readBytes(kf)));
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(readBytes(cf)));
        return new HeliumAdbClient(key, cert);
    }
    public static boolean developerOptions(Context app) {
        try { return Settings.Global.getInt(app.getContentResolver(), "development_settings_enabled") != 0; } catch (Throwable ignored) { return false; }
    }
    public static boolean canNotify(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel ch = nm != null ? nm.getNotificationChannel(CHANNEL) : null;
        return nm != null && nm.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }
    public static void beginPairing(Context ctx) {
        Context app = ctx.getApplicationContext();
        if (!canNotify(app)) {
            detail.set("Allow Amni-Drive helper notifications, then tap Pair App for the code prompt.");
            CarBluetooth.startOnDefaultDisplay(ctx, new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.getPackageName()));
            return;
        }
        state.set(State.PAIRING);
        boolean onWifi = wifiConnected(app);
        detail.set(onWifi ? "Open Wireless debugging, tap Pair device with pairing code, then type the 6-digit code in the Amni-Drive notification (or CODE:PORT if VPN blocks discovery)." : "Connect phone to Wi-Fi once, open Wireless debugging -> Pair device with pairing code, then enter the code in the Amni-Drive notification.");
        if (pairStop != null) pairStop.run();
        pairPort = -1;
        pairStop = watchNsd(app, TLS_PAIR, (host, port) -> {
            pairHost = host;
            pairPort = port;
            Log.i(TAG, "pairing service on " + host + ":" + port);
        });
        boolean devOn = developerOptions(app);
        if (!devOn) detail.set("Turn on Developer options first: Settings > About phone > tap Build number 7 times. Then open Wireless debugging.");
        Intent intent = devOn ? new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS").putExtra(":settings:fragment_args_key", "toggle_adb_wireless") : new Intent("android.settings.DEVICE_INFO_SETTINGS");
        postCodeNote(app, intent);
        CarBluetooth.startOnDefaultDisplay(ctx, intent);
    }
    private static void postCodeNote(Context ctx, Intent settingsIntent) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Amni-Drive helper", NotificationManager.IMPORTANCE_HIGH));
        int mutFlags = (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0) | PendingIntent.FLAG_UPDATE_CURRENT;
        int immFlags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 1, new Intent(ctx, CodeReceiver.class).setAction(ACTION_CODE), mutFlags);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 2, new Intent(settingsIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), immFlags);
        RemoteInput ri = new RemoteInput.Builder(KEY_CODE).setLabel("Pairing code (or code:port)").build();
        Notification.Action act = new Notification.Action.Builder(android.R.drawable.ic_menu_edit, "Enter code", pi).addRemoteInput(ri).build();
        Notification.Action openAct = new Notification.Action.Builder(android.R.drawable.ic_menu_preferences, "Open Wireless Debugging", openPi).build();
        Notification n = new Notification.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Pair Amni-Drive with Wireless debugging").setContentText("Tap to open Wireless debugging -> Pair device with pairing code, then enter the code here. One time only.").setContentIntent(openPi).setOngoing(true).setOnlyAlertOnce(true).addAction(openAct).addAction(act).build();
        try { nm.notify(NOTE_ID, n); } catch (Throwable ignored) {}
    }
    private static void note(Context ctx, String text) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Notification n = new Notification.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Amni-Drive helper").setContentText(text).setAutoCancel(true).setTimeoutAfter(15_000L).build();
        try { nm.notify(NOTE_ID, n); } catch (Throwable ignored) {}
    }
    public static void submitCode(Context ctx, String code) {
        Context app = ctx.getApplicationContext();
        Bg.io(() -> {
            synchronized (opLock) {
                int manualPort = HeliumCore.adbExtractPort(code);
                List<String> tokens = new ArrayList<>();
                Matcher m = Pattern.compile("\\d+").matcher(code);
                while (m.find()) tokens.add(m.group());
                String clean = null;
                for (String t : tokens) if (t.length() == 6) { clean = t; break; }
                if (clean == null) for (String t : tokens) if (!t.equals(String.valueOf(manualPort))) { clean = t; break; }
                if (clean == null) clean = code.replaceAll("\\D+", "");
                int port = manualPort > 0 ? manualPort : pairPort;
                int waited = 0;
                while (port <= 0 && waited < 24) { Bg.sleepQuiet(500L); waited++; port = pairPort; }
                String host = pairHost != null ? pairHost : "127.0.0.1";
                boolean ok = false;
                if (port > 0) {
                    for (String h : connectHosts(host)) {
                        try (HeliumAdbClient c = client(app)) {
                            if (c.pair(h, port, clean)) { ok = true; break; }
                        } catch (Throwable ignored) {}
                    }
                }
                if (pairStop != null) { pairStop.run(); pairStop = null; }
                if (ok) {
                    try { writeBytes(new File(dir(app), "paired"), String.valueOf(System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
                    state.set(State.PAIRED);
                    note(app, "Paired. Starting app windows...");
                } else {
                    state.set(State.FAILED);
                    detail.set(port <= 0 ? "Pairing service not found. Keep the Pair device dialog open or enter CODE:PORT if VPN blocks local discovery." : "That code didn't pair. Get a fresh code and try again.");
                    note(app, detail.get());
                }
            }
            if (state.get() == State.PAIRED) startAngel(app, null);
        });
    }
    public static void startAngel(Context ctx) { startAngel(ctx, null); }
    public static void startAngel(Context ctx, Consumer<Boolean> onDone) {
        Context app = ctx.getApplicationContext();
        if (!paired(app) && !portReachable("127.0.0.1", 5555)) {
            if (wirelessSettingOn(app)) detail.set("Wireless debugging is ON - pair Amni-Drive once in Settings > Apps using a 6-digit pairing code.");
            if (onDone != null) onDone.accept(false);
            return;
        }
        Bg.io(() -> {
            boolean ok;
            synchronized (opLock) { ok = runAngel(app); }
            if (onDone != null) onDone.accept(ok);
        });
    }
    private static boolean runAngel(Context app) {
        int curVer = CarApps.angelVersion();
        boolean hasWifi = wifiConnected(app);
        boolean wirelessOn = wirelessSettingOn(app);
        boolean tcp5555 = portReachable("127.0.0.1", 5555);
        if (!HeliumCore.adbShouldUpgradeAngel(curVer, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, hasWifi, wirelessOn, tcp5555)) {
            CarApps.probe();
            CarMirror.setup(app);
            state.set(State.RUNNING);
            return true;
        }
        state.set(State.CONNECTING);
        if (wssGranted(app) && !wirelessOn && hasWifi) {
            try { Settings.Global.putInt(app.getContentResolver(), "adb_wifi_enabled", 1); } catch (Throwable t) { Log.w(TAG, "adb_wifi on: " + t.getMessage()); }
            Bg.sleepQuiet(2500L);
        }
        String[] ep = discoverEndpoint(app, 7500L);
        boolean sent = false;
        HeliumAdbClient active = null;
        String usedHost = "127.0.0.1";
        try {
            if (ep != null) {
                int port = Integer.parseInt(ep[1]);
                for (String h : connectHosts(ep[0])) {
                    HeliumAdbClient cand = client(app);
                    if (cand.connect(h, port)) { active = cand; usedHost = h; break; }
                    cand.close();
                }
            }
            if (active == null) {
                String msg = !wifiConnected(app) ? "Connect phone to Wi-Fi once to start live car app windows (persists across drives)"
                    : wirelessSettingOn(app) ? "Wireless debugging is ON, waiting for local ADB port - toggle Wireless debugging off/on once if VPN blocked discovery"
                    : "Turn on Wireless debugging once to start car windows";
                throw new IllegalStateException(msg);
            }
            if (ep != null) { try { writeBytes(new File(dir(app), "endpoint"), (usedHost + ":" + ep[1]).getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {} }
            curVer = CarApps.angelVersion();
            if (HeliumCore.adbShouldUpgradeAngel(curVer, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, hasWifi, wirelessOn, tcp5555)) {
                if (curVer >= 0 && curVer < ShellAngel.VERSION) active.execShell(ShellAngel.KILL_SH);
                active.execShell(ShellAngel.launchSh(app.getPackageName()));
            }
            if (!wssGranted(app)) { try { active.execShell("pm grant " + app.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS"); } catch (Throwable ignored) {} }
            sent = true;
        } catch (Throwable t) {
            Log.w(TAG, "angel start failed: " + t.getMessage());
            detail.set(t.getMessage() != null ? t.getMessage() : "start failed");
        } finally {
            if (active != null) active.close();
        }
        boolean up = false;
        int limit = sent ? 17 : 4;
        for (int i = 0; i < limit && !up; i++) {
            up = CarApps.pingNow();
            if (!up) Bg.sleepQuiet(400L);
        }
        if (up) {
            CarApps.probe();
            CarMirror.setup(app);
            detail.set("");
        }
        state.set(up ? State.RUNNING : State.FAILED);
        Log.i(TAG, "angel via self-adb: " + up);
        return up;
    }
    public static void keepAlive(Context ctx) { keepAlive(ctx, 0L); }
    public static void keepAlive(Context ctx, long afterMs) {
        Context app = ctx.getApplicationContext();
        if ((!paired(app) && !portReachable("127.0.0.1", 5555)) || !retryRunning.compareAndSet(false, true)) return;
        Bg.io(() -> {
            try {
                if (afterMs > 0L) Bg.sleepQuiet(afterMs);
                for (int tries = 0; tries < 40; tries++) {
                    if (CarApps.pingNow()) { CarApps.probe(); state.set(State.RUNNING); return; }
                    synchronized (opLock) { runAngel(app); }
                    if (state.get() == State.RUNNING) return;
                    Bg.sleepQuiet(tries < 7 ? 5000L : 30_000L);
                }
            } finally {
                retryRunning.set(false);
            }
        });
    }
    public static final class CodeReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent intent) {
            Bundle b = RemoteInput.getResultsFromIntent(intent);
            CharSequence cs = b != null ? b.getCharSequence(KEY_CODE) : null;
            String code = cs != null ? cs.toString() : "";
            if (!code.trim().isEmpty()) {
                note(ctx.getApplicationContext(), "Pairing...");
                submitCode(ctx, code);
            }
        }
    }
}
