package com.amni.drive.wire;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.LinkActivity;
import com.amni.drive.MainActivity;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.map.LocationTracker;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
public final class MeshDevBridgeService extends Service {
    public static final String TAG = "Amni.MeshBridge", CHANNEL = "amni_mesh_bridge", PREFS = "amni_mesh_bridge", KEY_TOKEN = "token", ACTION_STOP = "com.amni.drive.wire.MESH_STOP";
    public static final int NOTIF_ID = 7740, PORT = 7931;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile ServerSocket server;
    public static void start(Context ctx) {
        Intent i = new Intent(ctx, MeshDevBridgeService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void stop(Context ctx) {
        ctx.startService(new Intent(ctx, MeshDevBridgeService.class).setAction(ACTION_STOP));
        ctx.stopService(new Intent(ctx, MeshDevBridgeService.class));
    }
    public static String token(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String t = prefs.getString(KEY_TOKEN, null);
        if (t == null || t.trim().isEmpty()) {
            byte[] bytes = new byte[16];
            new SecureRandom().nextBytes(bytes);
            StringBuilder sb = new StringBuilder(32);
            for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            t = sb.toString();
            prefs.edit().putString(KEY_TOKEN, t).apply();
        }
        return t;
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onCreate() {
        super.onCreate();
        ensureChannel();
        startForeground(NOTIF_ID, buildNotif("Mesh bridge :" + PORT));
        startServer();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (!running.get()) startServer();
        return START_STICKY;
    }
    @Override public void onDestroy() {
        running.set(false);
        if (server != null) { try { server.close(); } catch (Throwable ignored) {} }
        super.onDestroy();
    }
    private ConfigStore store() { return getApplication() instanceof AmniDriveApp ? ((AmniDriveApp) getApplication()).configStore : new ConfigStore(this); }
    private void startServer() {
        if (!running.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                ServerSocket ss = new ServerSocket(PORT, 50, InetAddress.getByName("127.0.0.1"));
                server = ss;
                Log.i(TAG, "MeshDevBridge listening 127.0.0.1:" + PORT);
                updateNotif("Mesh 127.0.0.1:" + PORT);
                while (running.get()) {
                    Socket sock;
                    try { sock = ss.accept(); } catch (Exception ignored) { break; }
                    Thread ct = new Thread(() -> handleClient(sock), "mesh-bridge-cli");
                    ct.setDaemon(true); ct.start();
                }
            } catch (Exception e) { Log.i(TAG, "server fail: " + e.getMessage()); running.set(false); }
            finally { if (server != null) { try { server.close(); } catch (Throwable ignored) {} } }
        }, "mesh-dev-bridge");
        t.setDaemon(true);
        t.start();
    }
    private void handleClient(Socket sock) {
        try {
            if (!sock.getInetAddress().isLoopbackAddress()) return;
            sock.setSoTimeout(15_000);
            BufferedReader input = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            String reqLine = input.readLine();
            if (reqLine == null) return;
            String[] parts = reqLine.split(" ");
            if (parts.length < 2) { writeResp(sock, 400, "text/plain", "bad request"); return; }
            String method = parts[0], rawPath = parts[1];
            String h;
            while ((h = input.readLine()) != null && !h.isEmpty()) {}
            Map<String, String> q = parseQuery(rawPath);
            int qi = rawPath.indexOf('?');
            String path = qi >= 0 ? rawPath.substring(0, qi) : rawPath;
            String tok = q.containsKey("token") ? q.get("token") : q.get("t");
            if (!("GET".equals(method) && "/health".equals(path)) && !token(this).equals(tok)) {
                writeResp(sock, 401, "text/plain", "unauthorized");
                return;
            }
            if ("GET".equals(method) && "/health".equals(path)) writeResp(sock, 200, "application/json", "{\"ok\":true,\"port\":" + PORT + ",\"ver\":\"" + appVersion() + "\"}");
            else if ("GET".equals(method) && "/status".equals(path)) writeResp(sock, 200, "application/json", statusJson());
            else if ("GET".equals(method) && "/own".equals(path)) writeResp(sock, 200, "application/json", ownJson());
            else if ("GET".equals(method) && "/logs/watch".equals(path)) writeResp(sock, 200, "text/plain", tailLog("watch"));
            else if ("GET".equals(method) && "/logs/probe".equals(path)) writeResp(sock, 200, "text/plain", tailLog("probe"));
            else if ("GET".equals(method) && "/logcat".equals(path)) writeResp(sock, 200, "text/plain", dumpLogcat(q.getOrDefault("tag", "Amni")));
            else if ("POST".equals(method) && "/action/open-nav".equals(path)) { try { startActivity(MainActivity.openNavIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {} writeResp(sock, 200, "application/json", "{\"ok\":true,\"action\":\"open-nav\"}"); }
            else if ("POST".equals(method) && "/action/open-link".equals(path)) { try { startActivity(new Intent(this, LinkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {} writeResp(sock, 200, "application/json", "{\"ok\":true,\"action\":\"open-link\"}"); }
            else if ("POST".equals(method) && "/action/mode".equals(path)) { String m = DriveConfig.normalizePath(q.containsKey("v") ? q.get("v") : q.get("mode")); store().setAaPathMode(m); writeResp(sock, 200, "application/json", "{\"ok\":true,\"mode\":\"" + m + "\"}"); }
            else if ("POST".equals(method) && "/action/claim-own".equals(path)) { store().setAaPathMode(DriveConfig.PATH_OWN); AoaProbeService.claim(this); writeResp(sock, 200, "application/json", "{\"ok\":true,\"action\":\"claim-own\"}"); }
            else if ("POST".equals(method) && "/action/watch-tick".equals(path)) { AaSessionWatchService.tick(this); writeResp(sock, 200, "application/json", "{\"ok\":true,\"action\":\"watch-tick\"}"); }
            else if ("GET".equals(method) && "/".equals(path)) writeResp(sock, 200, "text/html", "<html><body style=\"font-family:monospace;background:#0a0b0e;color:#0f9;padding:16px\"><h2>Amni Mesh Dev Bridge</h2><p>Auth: ?token=TOKEN</p></body></html>");
            else writeResp(sock, 404, "text/plain", "not found: " + path);
        } catch (Exception e) { Log.i(TAG, "client err: " + e.getMessage()); }
        finally { try { sock.close(); } catch (Throwable ignored) {} }
    }
    private String statusJson() {
        String mode = store().current().aaPathMode;
        boolean gh = gearheadAlive(), ghCar = gearheadCarSession(), acc = accessoryPresent();
        AaPostTls.PerfStats pf = AaPostTls.perfStats.get();
        boolean locPerm = LocationTracker.hasLocationPermission(this);
        Location curLoc = getApplication() instanceof AmniDriveApp ? ((AmniDriveApp) getApplication()).tracker.location.get() : null;
        StringBuilder apps = new StringBuilder();
        for (Map.Entry<String, String> e : CarApps.shown.get().entrySet()) { if (apps.length() > 0) apps.append(','); apps.append(e.getKey()).append('=').append(e.getValue()); }
        return "{\"ok\":true,\"mode\":\"" + mode + "\",\"gearhead\":" + gh + ",\"gearheadCar\":" + ghCar + ",\"accessory\":" + acc + ",\"ver\":\"" + appVersion() + "\",\"ips\":" + jsonArr(localIps()) + ",\"port\":" + PORT + ",\"adbSafe\":" + (!DriveConfig.PATH_OWN.equals(mode)) + ",\"locPerm\":" + locPerm + ",\"hasFix\":" + (curLoc != null) + ",\"locProvider\":\"" + (curLoc != null && curLoc.getProvider() != null ? curLoc.getProvider() : "none") + "\",\"videoFps\":" + pf.videoFps + ",\"videoDrops\":" + pf.videoDrops + ",\"unacked\":" + pf.videoUnacked + ",\"avgFrameBytes\":" + pf.avgFrameBytes + ",\"touches\":" + pf.touches + ",\"carAppEngine\":" + CarApps.ready.get() + ",\"carApps\":\"" + apps + "\"}";
    }
    private String ownJson() {
        String mode = store().current().aaPathMode;
        boolean gh = gearheadAlive(), acc = accessoryPresent();
        String next = gh ? "RIDE: gearhead alive" : acc ? "OWN: accessory free" : "LINK: no accessory";
        return "{\"ok\":true,\"mode\":\"" + mode + "\",\"gearhead\":" + gh + ",\"accessory\":" + acc + ",\"next\":\"" + next + "\",\"ver\":\"" + appVersion() + "\"}";
    }
    private String tailLog(String kind) {
        String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        File f1 = new File(getFilesDir(), "aoa_probe/" + kind + "-" + day + ".log");
        File ext = getExternalFilesDir(null);
        File f = f1.exists() ? f1 : (ext != null && new File(ext, "aoa_probe/" + kind + "-" + day + ".log").exists() ? new File(ext, "aoa_probe/" + kind + "-" + day + ".log") : null);
        if (f == null) return "(no " + kind + " log yet)";
        try {
            String txt = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return txt.length() > 48_000 ? txt.substring(txt.length() - 48_000) : txt;
        } catch (Exception e) { return "err " + e.getMessage(); }
    }
    private String dumpLogcat(String tag) {
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "logcat", "-d", "-t", "250", "*:S", tag + ":V", "Amni.AaWatch:V", "Amni.AoaProbe:V", "Amni.MeshBridge:V" });
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) { String line; while ((line = br.readLine()) != null) sb.append(line).append('\n'); }
            p.waitFor();
            return sb.length() == 0 ? "(empty logcat)" : sb.toString();
        } catch (Exception e) { return "logcat err: " + e.getMessage(); }
    }
    private List<String> gearheadProcs() {
        List<String> out = new ArrayList<>();
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "sh", "-c", "ps -A 2>/dev/null | grep projection.gearhead" });
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) { String l; while ((l = br.readLine()) != null) out.add(l); }
            p.waitFor();
        } catch (Throwable ignored) {}
        return out;
    }
    private boolean gearheadAlive() { if (CarLink.isConnected()) return true; for (String s : gearheadProcs()) if (s.contains("projection.gearhead")) return true; return false; }
    private boolean gearheadCarSession() { if (CarLink.isProjecting()) return true; for (String s : gearheadProcs()) if (s.contains("gearhead:car") || s.contains("gearhead:projection")) return true; return false; }
    private boolean accessoryPresent() { try { UsbAccessory[] l = ((UsbManager) getSystemService(USB_SERVICE)).getAccessoryList(); return l != null && l.length > 0; } catch (Throwable ignored) { return false; } }
    @SuppressWarnings("deprecation")
    private String appVersion() {
        try {
            PackageInfo pi = Build.VERSION.SDK_INT >= 33 ? getPackageManager().getPackageInfo(getPackageName(), PackageManager.PackageInfoFlags.of(0)) : getPackageManager().getPackageInfo(getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            return pi.versionName + " (" + code + ")";
        } catch (Throwable ignored) { return "?"; }
    }
    private List<String> localIps() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) if (a instanceof Inet4Address && !a.isLoopbackAddress() && a.getHostAddress() != null) out.add(a.getHostAddress());
            }
        } catch (Throwable ignored) {}
        return new ArrayList<>(out);
    }
    private Map<String, String> parseQuery(String raw) {
        int qi = raw.indexOf('?');
        if (qi < 0 || qi + 1 >= raw.length()) return Collections.emptyMap();
        Map<String, String> map = new HashMap<>();
        for (String pair : raw.substring(qi + 1).split("&")) {
            int i = pair.indexOf('=');
            if (i >= 0) { try { map.put(URLDecoder.decode(pair.substring(0, i), "UTF-8"), URLDecoder.decode(pair.substring(i + 1), "UTF-8")); } catch (Throwable ignored) {} }
        }
        return map;
    }
    private String jsonArr(List<String> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) { if (i > 0) sb.append(','); sb.append('"').append(list.get(i).replace("\"", "")).append('"'); }
        return sb.append(']').toString();
    }
    private void writeResp(Socket sock, int code, String type, String body) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        byte[] full = HeliumCore.httpBuildResp(code, type + "; charset=utf-8", bytes);
        OutputStream os = sock.getOutputStream();
        if (full != null) { os.write(full); os.flush(); return; }
        String reason = code == 200 ? "OK" : code == 401 ? "Unauthorized" : code == 404 ? "Not Found" : "Err";
        os.write(("HTTP/1.1 " + code + " " + reason + "\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        os.write(bytes);
        os.flush();
    }
    private void ensureChannel() { if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Amni Mesh Dev Bridge", NotificationManager.IMPORTANCE_LOW)); }
    @SuppressWarnings("deprecation")
    private Notification buildNotif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni Mesh Bridge").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setOngoing(true).build();
    }
    private void updateNotif(String text) { try { getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotif(text)); } catch (Throwable ignored) {} }
}
