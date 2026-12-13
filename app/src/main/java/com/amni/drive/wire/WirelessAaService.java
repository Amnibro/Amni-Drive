package com.amni.drive.wire;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.MacAddress;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import com.amni.drive.StateBox;
import com.amni.drive.map.LocationTracker;
import com.amni.drive.voice.VoiceSearch;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
public final class WirelessAaService extends Service {
    public static final String TAG = "Amni.WirelessAA", CHANNEL = "amni_wire_wireless";
    public static final int NOTIF_ID = 7735;
    public static final String ACTION_START = "com.amni.drive.wire.WAA_START", ACTION_STOP = "com.amni.drive.wire.WAA_STOP", ACTION_CONNECT_TCP = "com.amni.drive.wire.WAA_CONNECT_TCP", EXTRA_HOST = "host", EXTRA_PORT = "port";
    public static final class WirelessState {
        public final boolean running;
        public final String phase, peer, ssid, lastLog;
        public WirelessState() { this(false, "Stopped", "", "", ""); }
        public WirelessState(boolean running, String phase, String peer, String ssid, String lastLog) {
            this.running = running; this.phase = phase; this.peer = peer; this.ssid = ssid; this.lastLog = lastLog;
        }
    }
    public static final StateBox<WirelessState> state = new StateBox<>(new WirelessState());
    public static void start(Context ctx) {
        Intent i = new Intent(ctx, WirelessAaService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void stop(Context ctx) { try { ctx.startService(new Intent(ctx, WirelessAaService.class).setAction(ACTION_STOP)); } catch (Throwable ignored) {} }
    public static void connectTcp(Context ctx, String host, int port) {
        Intent i = new Intent(ctx, WirelessAaService.class).setAction(ACTION_CONNECT_TCP).putExtra(EXTRA_HOST, host).putExtra(EXTRA_PORT, port);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    private final AtomicBoolean running = new AtomicBoolean(false), sessionActive = new AtomicBoolean(false);
    private final AtomicReference<TcpAaIo> activeIo = new AtomicReference<>(null);
    private final AtomicReference<BluetoothServerSocket> rfcommServer = new AtomicReference<>(null);
    private final AtomicReference<ServerSocket> tcpServer = new AtomicReference<>(null);
    private final AtomicReference<ConnectivityManager.NetworkCallback> wifiCallback = new AtomicReference<>(null);
    private final AtomicReference<Network> boundNetwork = new AtomicReference<>(null);
    private volatile Thread rfcommThread, tcpAcceptThread;
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onCreate() {
        super.onCreate();
        ensureChannel();
        if (Build.VERSION.SDK_INT >= 34) {
            int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | (LocationTracker.hasLocationPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0) | (VoiceSearch.hasMicPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
            try { startForeground(NOTIF_ID, buildNotif("Wireless AA ready (:5277 + BT)"), t); } catch (Throwable ignored) { startForeground(NOTIF_ID, buildNotif("Wireless AA ready (:5277 + BT)"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE); }
        } else startForeground(NOTIF_ID, buildNotif("Wireless AA ready (:5277 + BT)"));
        running.set(true);
        updateState("Listening (BT RFCOMM + TCP :5277)", "", "");
        startRfcommListener();
        startTcpServerListener();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_CONNECT_TCP.equals(a)) {
            String host = intent.getStringExtra(EXTRA_HOST);
            host = host != null ? host.trim() : "";
            int port = intent.getIntExtra(EXTRA_PORT, WirelessAaProto.DEFAULT_TCP_PORT);
            if (!host.isEmpty()) launchTcpClient(host, port, boundNetwork.get());
        } else {
            if (rfcommThread == null || !rfcommThread.isAlive()) startRfcommListener();
            if (tcpAcceptThread == null || !tcpAcceptThread.isAlive()) startTcpServerListener();
        }
        return START_STICKY;
    }
    @Override public void onDestroy() {
        running.set(false);
        TcpAaIo io = activeIo.getAndSet(null); if (io != null) io.close();
        BluetoothServerSocket rs = rfcommServer.getAndSet(null); if (rs != null) { try { rs.close(); } catch (Throwable ignored) {} }
        ServerSocket ts = tcpServer.getAndSet(null); if (ts != null) { try { ts.close(); } catch (Throwable ignored) {} }
        releaseWifiNetwork();
        if (rfcommThread != null) rfcommThread.interrupt();
        if (tcpAcceptThread != null) tcpAcceptThread.interrupt();
        state.set(new WirelessState(false, "Stopped", "", "", ""));
        super.onDestroy();
    }
    @SuppressLint("MissingPermission")
    private void startRfcommListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            log("BT RFCOMM skipped (BLUETOOTH_CONNECT not granted yet - TCP :5277 still active)");
            return;
        }
        Thread t = new Thread(() -> {
            BluetoothManager btMgr = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = btMgr != null ? btMgr.getAdapter() : null;
            if (adapter == null || !adapter.isEnabled()) { log("Bluetooth adapter off - waiting on TCP :5277"); return; }
            while (running.get()) {
                BluetoothServerSocket srv = null;
                try {
                    srv = adapter.listenUsingRfcommWithServiceRecord("Android Auto", WirelessAaProto.AA_WIRELESS_UUID);
                    rfcommServer.set(srv);
                    log("RFCOMM listening on AA Wireless UUID");
                    BluetoothSocket sock = srv.accept();
                    try { srv.close(); } catch (Throwable ignored) {}
                    rfcommServer.set(null);
                    if (sock != null && running.get()) handleRfcommClient(sock);
                } catch (Exception e) {
                    if (srv != null) { try { srv.close(); } catch (Throwable ignored) {} }
                    rfcommServer.set(null);
                    if (!running.get()) break;
                    log("RFCOMM listen err: " + e.getMessage());
                    try { Thread.sleep(3_000L); } catch (InterruptedException ignored) { break; }
                }
            }
        }, "waa-rfcomm");
        t.setDaemon(true);
        rfcommThread = t;
        t.start();
    }
    private void handleRfcommClient(BluetoothSocket sock) {
        String peerName = "car-bt";
        try { if (sock.getRemoteDevice() != null && sock.getRemoteDevice().getAddress() != null) peerName = sock.getRemoteDevice().getAddress(); } catch (Throwable ignored) {}
        updateState("BT connected (" + peerName + ")", peerName, state.get().ssid);
        try {
            InputStream inp = sock.getInputStream();
            OutputStream out = sock.getOutputStream();
            String targetIp = "";
            int targetPort = WirelessAaProto.DEFAULT_TCP_PORT;
            WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_INFO_REQUEST);
            long deadline = System.currentTimeMillis() + 25_000L;
            while (running.get() && System.currentTimeMillis() < deadline) {
                WirelessAaProto.Frame frame = WirelessAaProto.readFrame(inp);
                if (frame == null) break;
                if (frame.msgId == WirelessAaProto.MSG_WIFI_VERSION_REQUEST) {
                    WirelessAaProto.WifiVersion ver = WirelessAaProto.parseWifiVersion(frame.payload);
                    WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_VERSION_RESPONSE, WirelessAaProto.encodeWifiVersionResponse(ver.major, ver.minor, 0));
                } else if (frame.msgId == WirelessAaProto.MSG_WIFI_START_REQUEST) {
                    WirelessAaProto.WifiStartRequest req = WirelessAaProto.parseWifiStartRequest(frame.payload);
                    targetIp = req.ipAddress; targetPort = req.port;
                    String localIp = findLocalWifiIpv4();
                    WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_START_RESPONSE, WirelessAaProto.encodeWifiStartResponse(localIp.isEmpty() ? targetIp : localIp, targetPort, 0));
                    if (!targetIp.isEmpty() && boundNetwork.get() != null) launchTcpClient(targetIp, targetPort, boundNetwork.get());
                } else if (frame.msgId == WirelessAaProto.MSG_WIFI_INFO_RESPONSE) {
                    WirelessAaProto.WifiInfoResponse info = WirelessAaProto.parseWifiInfoResponse(frame.payload);
                    updateState("Joining car Wi-Fi: " + info.ssid, peerName, info.ssid);
                    Network net = joinCarWifi(info);
                    WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_CONNECT_STATUS, WirelessAaProto.encodeWifiConnectStatus(net != null ? 0 : -1));
                    if (net != null) {
                        String localIp = findLocalWifiIpv4();
                        if (!localIp.isEmpty()) WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_START_REQUEST, WirelessAaProto.encodeWifiStartRequest(localIp, WirelessAaProto.DEFAULT_TCP_PORT));
                        if (!targetIp.isEmpty()) launchTcpClient(targetIp, targetPort, net);
                        break;
                    }
                } else if (frame.msgId == WirelessAaProto.MSG_WIFI_START_RESPONSE) {
                    WirelessAaProto.WifiStartRequest req = WirelessAaProto.parseWifiStartRequest(frame.payload);
                    if (!req.ipAddress.isEmpty()) launchTcpClient(req.ipAddress, req.port, boundNetwork.get());
                }
            }
        } catch (Exception e) { log("RFCOMM session err: " + e.getMessage()); }
        finally { try { sock.close(); } catch (Throwable ignored) {} }
    }
    private Network joinCarWifi(WirelessAaProto.WifiInfoResponse info) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || info.ssid == null || info.ssid.trim().isEmpty()) return null;
        releaseWifiNetwork();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        WifiNetworkSpecifier.Builder builder = new WifiNetworkSpecifier.Builder().setSsid(info.ssid);
        if (info.key != null && !info.key.isEmpty()) {
            if (info.securityMode == WirelessAaProto.SEC_WPA3_PERSONAL) builder.setWpa3Passphrase(info.key);
            else builder.setWpa2Passphrase(info.key);
        }
        if (info.bssid != null && !info.bssid.trim().isEmpty()) { try { builder.setBssid(MacAddress.fromString(info.bssid)); } catch (Throwable ignored) {} }
        NetworkRequest req = new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(builder.build()).build();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Network> result = new AtomicReference<>(null);
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) { result.set(network); boundNetwork.set(network); latch.countDown(); }
            @Override public void onUnavailable() { latch.countDown(); }
            @Override public void onLost(Network network) { if (boundNetwork.compareAndSet(network, null)) log("Car Wi-Fi AP lost"); }
        };
        wifiCallback.set(cb);
        try { cm.requestNetwork(req, cb); latch.await(15, TimeUnit.SECONDS); return result.get(); } catch (Exception e) { log("WifiNetworkSpecifier join err: " + e.getMessage()); return null; }
    }
    private void releaseWifiNetwork() {
        ConnectivityManager.NetworkCallback cb = wifiCallback.getAndSet(null);
        if (cb == null) return;
        boundNetwork.set(null);
        try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(cb); } catch (Throwable ignored) {}
    }
    private void startTcpServerListener() {
        Thread t = new Thread(() -> {
            while (running.get()) {
                ServerSocket srv = null;
                try {
                    srv = new ServerSocket();
                    srv.setReuseAddress(true);
                    srv.bind(new InetSocketAddress(WirelessAaProto.DEFAULT_TCP_PORT));
                    tcpServer.set(srv);
                    log("Wireless AA TCP server listening on :" + WirelessAaProto.DEFAULT_TCP_PORT);
                    while (running.get() && !srv.isClosed()) {
                        Socket sock = srv.accept();
                        String remote = sock.getRemoteSocketAddress() != null ? sock.getRemoteSocketAddress().toString() : "";
                        if (!sessionActive.get()) {
                            Thread st = new Thread(() -> runTcpSession(sock, "WAA-IN(" + remote + ")"), "waa-session-in");
                            st.setDaemon(true); st.start();
                        } else { try { sock.close(); } catch (Throwable ignored) {} }
                    }
                } catch (Exception e) {
                    if (!running.get()) break;
                    log("TCP :5277 server err: " + e.getMessage());
                    try { Thread.sleep(2_000L); } catch (InterruptedException ignored) { break; }
                } finally {
                    if (srv != null) { try { srv.close(); } catch (Throwable ignored) {} }
                    tcpServer.set(null);
                }
            }
        }, "waa-tcp-accept");
        t.setDaemon(true);
        tcpAcceptThread = t;
        t.start();
    }
    private void launchTcpClient(String host, int port, Network net) {
        Thread t = new Thread(() -> connectTcpAndRun(host, port, net), "waa-tcp-client");
        t.setDaemon(true);
        t.start();
    }
    private void connectTcpAndRun(String host, int port, Network net) {
        if (sessionActive.get()) return;
        updateState("Connecting TCP " + host + ":" + port + "...", host + ":" + port, state.get().ssid);
        Socket sock = null;
        try {
            sock = net != null ? net.getSocketFactory().createSocket() : new Socket();
            sock.connect(new InetSocketAddress(host, port), 8_000);
            runTcpSession(sock, "WAA-OUT(" + host + ":" + port + ")");
        } catch (Exception e) {
            if (sock != null) { try { sock.close(); } catch (Throwable ignored) {} }
            log("TCP connect " + host + ":" + port + " failed: " + e.getMessage());
            updateState("Connect failed: " + e.getMessage(), state.get().peer, state.get().ssid);
        }
    }
    private void runTcpSession(Socket sock, String tag) {
        if (!sessionActive.compareAndSet(false, true)) { try { sock.close(); } catch (Throwable ignored) {} return; }
        TcpAaIo io = null;
        try {
            io = new TcpAaIo(sock, this::log);
            activeIo.set(io);
            AaWireRunner.SessionSummary summary = AaWireRunner.runSession(this, io, tag, st -> { updateState(st, tag, state.get().ssid); updateNotif(st); }, this::log);
            updateState("Session ended (rx=" + summary.rxFrames + ") · listening", "", state.get().ssid);
            updateNotif("Wireless AA listening (:5277 + BT)");
        } catch (Throwable t) {
            log("TCP session error: " + t.getMessage());
            updateState("Session error · listening", "", state.get().ssid);
        } finally {
            if (io != null) { activeIo.compareAndSet(io, null); io.close(); }
            else { try { sock.close(); } catch (Throwable ignored) {} }
            sessionActive.set(false);
        }
    }
    private String findLocalWifiIpv4() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName();
                if (!name.startsWith("wlan") && !name.startsWith("ap") && !name.startsWith("p2p")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress() && a.getHostAddress() != null) return a.getHostAddress();
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }
    private void log(String msg) {
        Log.i(TAG, msg);
        WirelessState s = state.get();
        state.set(new WirelessState(s.running, s.phase, s.peer, s.ssid, msg));
    }
    private void updateState(String phase, String peer, String ssid) {
        state.set(new WirelessState(running.get(), phase, peer, ssid, state.get().lastLog));
    }
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Amni Wire Wireless AA", NotificationManager.IMPORTANCE_LOW));
    }
    @SuppressWarnings("deprecation")
    private Notification buildNotif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni-Drive Wireless AA").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setOngoing(true).build();
    }
    private void updateNotif(String text) { try { getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotif(text)); } catch (Throwable ignored) {} }
}
