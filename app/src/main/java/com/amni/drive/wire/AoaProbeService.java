package com.amni.drive.wire;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.map.LocationTracker;
import com.amni.drive.voice.VoiceSearch;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
public final class AoaProbeService extends Service {
    public static final String TAG = "Amni.AoaProbe", CHANNEL = "amni_wire_aoa";
    public static final int NOTIF_ID = 7731;
    public static final String ACTION_ATTACH = "com.amni.drive.wire.ATTACH_AOA", ACTION_POLL = "com.amni.drive.wire.POLL_AOA", ACTION_CLAIM = "com.amni.drive.wire.CLAIM_AOA", ACTION_REFRESH_FGS = "com.amni.drive.wire.REFRESH_FGS", ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE", ACTION_USB_PERMISSION = "com.amni.drive.wire.USB_PERMISSION";
    private BroadcastReceiver receiver;
    private Runnable cfgUnsub;
    private final AtomicReference<ParcelFileDescriptor> accessoryFd = new AtomicReference<>(null);
    private volatile Thread sniffThread, freePollThread;
    private final AtomicReference<Boolean> freePollActive = new AtomicReference<>(false), sessionRunning = new AtomicReference<>(false);
    private final ExecutorService usbIo = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "aoa-usb-io"); t.setDaemon(true); return t; });
    private final ExecutorService logIo = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "aoa-log-io"); t.setDaemon(true); return t; });
    private volatile String cachedMode = DriveConfig.PATH_AUTO;
    private final AtomicBoolean permPromptedForAttach = new AtomicBoolean(false);
    private final AtomicInteger noAccessoryLogCount = new AtomicInteger(0);
    private final Object openLock = new Object();
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("yyyyMMdd", Locale.US), timeFmt = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    public static void start(Context ctx) {
        Intent i = new Intent(ctx, AoaProbeService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void refreshForeground(Context ctx) { try { ctx.startService(new Intent(ctx, AoaProbeService.class).setAction(ACTION_REFRESH_FGS)); } catch (Throwable ignored) {} }
    public static void onAttach(Context ctx, UsbAccessory acc) {
        Intent i = new Intent(ctx, AoaProbeService.class).setAction(ACTION_ATTACH);
        if (acc != null) i.putExtra(UsbManager.EXTRA_ACCESSORY, acc);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void poll(Context ctx) { ctx.startService(new Intent(ctx, AoaProbeService.class).setAction(ACTION_POLL)); }
    public static void claim(Context ctx) { start(ctx); ctx.startService(new Intent(ctx, AoaProbeService.class).setAction(ACTION_CLAIM)); }
    @Override public IBinder onBind(Intent intent) { return null; }
    private boolean shouldClaimUsb() { return DriveConfig.PATH_OWN.equals(cachedMode) || (DriveConfig.PATH_AUTO.equals(cachedMode) && !gearheadCarSessionAlive()); }
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override public void onCreate() {
        super.onCreate();
        ensureChannel();
        startCarForeground("AOA probe idle");
        ConfigStore store = getApplication() instanceof AmniDriveApp ? ((AmniDriveApp) getApplication()).configStore : new ConfigStore(this);
        cfgUnsub = store.config.listen(c -> cachedMode = c.aaPathMode);
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED);
        filter.addAction(ACTION_USB_STATE);
        filter.addAction(ACTION_USB_PERMISSION);
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                if (intent == null || intent.getAction() == null) return;
                String a = intent.getAction();
                if (UsbManager.ACTION_USB_ACCESSORY_ATTACHED.equals(a)) {
                    UsbAccessory acc = readAccessory(intent);
                    log("ATTACHED " + desc(acc));
                    usbIo.execute(() -> { if (shouldClaimUsb()) openOrWaitForAttachPerm(acc, true); else log("ATTACHED ignored mode=" + cachedMode); });
                } else if (UsbManager.ACTION_USB_ACCESSORY_DETACHED.equals(a)) {
                    permPromptedForAttach.set(false);
                    log("DETACHED " + desc(readAccessory(intent)));
                    usbIo.execute(() -> { closeAccessory(); updateNotif("AOA detached"); if (shouldClaimUsb()) scheduleFreePoll(); });
                } else if (ACTION_USB_STATE.equals(a)) {
                    boolean connected = intent.getBooleanExtra("connected", false), configured = intent.getBooleanExtra("configured", false), accessory = intent.getBooleanExtra("accessory", false);
                    log("USB_STATE connected=" + connected + " configured=" + configured + " accessory=" + accessory + " mode=" + cachedMode);
                    if (!connected || !accessory) permPromptedForAttach.set(false);
                    if (accessory) usbIo.execute(() -> { if (shouldClaimUsb()) { pollAccessories(true); if (accessoryFd.get() == null) scheduleFreePoll(); } });
                } else if (ACTION_USB_PERMISSION.equals(a)) {
                    UsbAccessory acc = readAccessory(intent);
                    boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                    log("PERMISSION granted=" + granted + " " + desc(acc));
                    usbIo.execute(() -> {
                        if (granted && shouldClaimUsb()) { updateNotif("AOA permission OK · opening"); tryOpen(acc); if (accessoryFd.get() == null) scheduleFreePoll(); }
                        else if (!granted) updateNotif("AOA permission denied");
                    });
                }
            }
        };
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        usbIo.execute(() -> { if (shouldClaimUsb()) { pollAccessories(true); if (accessoryFd.get() == null) scheduleFreePoll(); } });
        log("probe service started mode=" + cachedMode + " gearhead=" + gearheadProjectionAlive());
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_ATTACH.equals(a)) {
            UsbAccessory acc = readAccessory(intent);
            usbIo.execute(() -> {
                if (shouldClaimUsb()) {
                    if (acc != null) tryOpen(acc);
                    else pollAccessories(false);
                    if (accessoryFd.get() == null) scheduleFreePoll();
                } else log("ATTACH activity ignored mode=" + cachedMode);
            });
        } else if (ACTION_POLL.equals(a)) {
            usbIo.execute(() -> { if (shouldClaimUsb()) { pollAccessories(true); if (accessoryFd.get() == null) scheduleFreePoll(); } });
        } else if (ACTION_CLAIM.equals(a)) {
            log("CLAIM -> force OWN session open gearhead=" + gearheadProjectionAlive());
            cachedMode = DriveConfig.PATH_OWN;
            ConfigStore store = getApplication() instanceof AmniDriveApp ? ((AmniDriveApp) getApplication()).configStore : new ConfigStore(this);
            store.setAaPathMode(DriveConfig.PATH_OWN);
            usbIo.execute(() -> {
                if (accessoryFd.get() != null && sessionRunning.get()) { log("CLAIM skipped - active OWN session"); return; }
                freePollActive.set(false); sessionRunning.set(false); closeAccessory();
                pollAccessories(true);
                if (accessoryFd.get() == null) scheduleFreePoll();
            });
        } else if (ACTION_REFRESH_FGS.equals(a)) {
            startCarForeground("AOA connected");
            if (getApplication() instanceof AmniDriveApp) ((AmniDriveApp) getApplication()).tracker.acquire(this);
        }
        return START_STICKY;
    }
    @Override public void onDestroy() {
        if (getApplication() instanceof AmniDriveApp) ((AmniDriveApp) getApplication()).tracker.release(this);
        freePollActive.set(false);
        if (cfgUnsub != null) cfgUnsub.run();
        try { unregisterReceiver(receiver); } catch (Throwable ignored) {}
        usbIo.execute(this::closeAccessory);
        super.onDestroy();
    }
    private void pollAccessories(boolean requestPerm) {
        UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
        UsbAccessory[] list = usb != null ? usb.getAccessoryList() : null;
        if (list == null || list.length == 0) {
            permPromptedForAttach.set(false);
            int c = noAccessoryLogCount.getAndIncrement();
            if (c == 0 || c % 30 == 0) log("poll: no accessories (#" + c + ") gearhead=" + gearheadProjectionAlive());
            updateNotif("AOA probe · no accessory");
            return;
        }
        noAccessoryLogCount.set(0);
        for (UsbAccessory acc : list) {
            boolean has = false;
            try { has = usb.hasPermission(acc); } catch (Throwable ignored) {}
            log("poll: " + desc(acc) + " perm=" + has + " gearhead=" + gearheadProjectionAlive());
            if (has) { updateNotif("AOA perm OK · opening"); tryOpen(acc); }
            else if (requestPerm) openOrWaitForAttachPerm(acc, true);
        }
    }
    private void openOrWaitForAttachPerm(UsbAccessory acc, boolean allowPrompt) {
        if (acc == null) return;
        UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
        if (usb.hasPermission(acc)) { tryOpen(acc); return; }
        long deadline = System.currentTimeMillis() + 1_800L;
        while (System.currentTimeMillis() < deadline) {
            if (accessoryFd.get() != null || sessionRunning.get()) return;
            try { if (usb.hasPermission(acc)) { tryOpen(acc); return; } } catch (Throwable ignored) {}
            try { Thread.sleep(120L); } catch (InterruptedException ignored) { return; }
        }
        if (!allowPrompt || accessoryFd.get() != null || sessionRunning.get()) return;
        if (!permPromptedForAttach.compareAndSet(false, true)) return;
        requestOrOpen(acc);
    }
    private void requestOrOpen(UsbAccessory acc) {
        if (acc == null) return;
        UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
        if (usb.hasPermission(acc)) { tryOpen(acc); return; }
        log("requesting USB accessory permission...");
        updateNotif("AOA · requesting permission");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent pi = PendingIntent.getBroadcast(this, 0, new Intent(ACTION_USB_PERMISSION).setPackage(getPackageName()), flags);
        try { usb.requestPermission(acc, pi); } catch (Exception e) { log("requestPermission error: " + e.getMessage()); }
    }
    private void tryOpen(UsbAccessory acc) {
        if (acc == null) return;
        synchronized (openLock) {
            String mode = cachedMode;
            boolean ghCar = gearheadCarSessionAlive();
            if (DriveConfig.PATH_RIDE.equals(mode)) { updateNotif("RIDE · Gearhead owns session"); return; }
            if (DriveConfig.PATH_AUTO.equals(mode) && ghCar) { updateNotif("AUTO->RIDE · gearhead:car"); scheduleFreePoll(); return; }
            UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
            if (!usb.hasPermission(acc)) { updateNotif("AOA seen · no permission"); return; }
            if (accessoryFd.get() != null || sessionRunning.get()) return;
            try {
                ParcelFileDescriptor pfd = usb.openAccessory(acc);
                if (pfd == null) { updateNotif(ghCar ? "AOA busy · gearhead holds FD" : "AOA open null · retry later"); scheduleFreePoll(); return; }
                accessoryFd.set(pfd);
                freePollActive.set(false);
                log("OPENED fd=" + pfd.getFd() + " mode=" + mode + " " + desc(acc));
                updateNotif("OWN · AOA OPEN · TLS");
                Thread t = new Thread(() -> sessionAfterOpen(pfd), "aoa-session");
                t.setDaemon(true);
                sniffThread = t;
                t.start();
            } catch (Exception e) { log("open error: " + e.getMessage()); updateNotif("AOA error " + e.getMessage()); scheduleFreePoll(); }
        }
    }
    @SuppressWarnings("deprecation")
    private boolean gearheadProjectionAlive() {
        if (CarLink.isConnected()) return true;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> procs = am != null ? am.getRunningAppProcesses() : null;
            if (procs != null) for (ActivityManager.RunningAppProcessInfo p : procs) if (p.processName != null && p.processName.startsWith("com.google.android.projection.gearhead")) return true;
        } catch (Throwable ignored) {}
        return false;
    }
    @SuppressWarnings("deprecation")
    private boolean gearheadCarSessionAlive() {
        if (CarLink.isProjecting()) return true;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> procs = am != null ? am.getRunningAppProcesses() : null;
            if (procs != null) for (ActivityManager.RunningAppProcessInfo p : procs) if ("com.google.android.projection.gearhead:car".equals(p.processName) || "com.google.android.projection.gearhead:projection".equals(p.processName)) return true;
        } catch (Throwable ignored) {}
        return false;
    }
    private void scheduleFreePoll() {
        if (!freePollActive.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            int n = 0;
            while (freePollActive.get() && accessoryFd.get() == null) {
                try { Thread.sleep(n < 20 ? 2_000L : 5_000L); } catch (InterruptedException ignored) { break; }
                n++;
                if (!freePollActive.get() || accessoryFd.get() != null) break;
                boolean gh = gearheadProjectionAlive();
                if (n % 5 == 0 || n <= 3) log("free-poll #" + n + " gearhead=" + gh);
                pollAccessories(!gh);
                updateNotif(gh ? "AOA wait · gearhead busy (" + n + ")" : "AOA free-poll #" + n);
            }
            freePollActive.set(false);
        }, "aoa-free-poll");
        t.setDaemon(true);
        freePollThread = t;
        t.start();
    }
    private void sessionAfterOpen(ParcelFileDescriptor pfd) {
        if (!sessionRunning.compareAndSet(false, true)) { try { pfd.close(); } catch (Throwable ignored) {} return; }
        AoaBulkIo io = new AoaBulkIo(pfd, this::log);
        int total = 0;
        boolean aapOk = false, tlsOk = false, postOk = false;
        try {
            File dump = new File(getFilesDir(), "aoa_probe/first_chunk.bin");
            if (dump.getParentFile() != null) dump.getParentFile().mkdirs();
            ByteArrayOutputStream seed = new ByteArrayOutputStream();
            boolean repliedVersion = false;
            List<byte[]> sslSeed = Collections.emptyList();
            long t0 = System.currentTimeMillis();
            try (FileOutputStream out = new FileOutputStream(dump)) {
                while (accessoryFd.get() != null && System.currentTimeMillis() - t0 < 1_200L) {
                    byte[] chunk = io.waitDrain(80);
                    if (chunk.length == 0) continue;
                    total += chunk.length;
                    out.write(chunk);
                    seed.write(chunk);
                    List<AaAapVersion.Parsed> frames = AaAapVersion.scanFrames(seed.toByteArray(), this::log, "phaseA");
                    for (AaAapVersion.Parsed f : frames) {
                        if (f.msgId == AaAapVersion.MSG_VERSION_REQUEST && !repliedVersion) {
                            int maj = f.payload.length >= 2 ? (((f.payload[0] & 0xFF) << 8) | (f.payload[1] & 0xFF)) : 1;
                            int min = f.payload.length >= 4 ? (((f.payload[2] & 0xFF) << 8) | (f.payload[3] & 0xFF)) : 1;
                            int[] cap = AaAapVersion.cappedVersionReply(maj, min);
                            byte[] rsp = AaAapVersion.versionResponse(cap[0], cap[1], AaAapVersion.STATUS_OK);
                            io.write(rsp);
                            repliedVersion = true; aapOk = true;
                            log("phase A TX VersionResponse hu=" + maj + "." + min + " reply=" + cap[0] + "." + cap[1] + " " + rsp.length + "B");
                            seed.reset();
                            break;
                        }
                    }
                    List<byte[]> ssl = AaAapVersion.sslBodiesOf(frames);
                    if (!ssl.isEmpty()) { sslSeed = ssl; if (repliedVersion) break; }
                    if (repliedVersion && ((System.currentTimeMillis() - t0 > 600L && !sslSeed.isEmpty()) || System.currentTimeMillis() - t0 > 1_000L)) break;
                }
            }
            updateNotif("AOA · AAP bulk");
            try {
                if (repliedVersion) {
                    if (sslSeed.isEmpty()) {
                        ByteArrayOutputStream wait = new ByteArrayOutputStream();
                        long tw = System.currentTimeMillis();
                        while (System.currentTimeMillis() - tw < 2_500L) {
                            byte[] c = io.waitDrain(80);
                            if (c.length > 0) { total += c.length; wait.write(c); }
                            sslSeed = AaAapVersion.sslBodiesOf(AaAapVersion.scanFrames(wait.toByteArray(), this::log, "AAP"));
                            if (!sslSeed.isEmpty()) break;
                        }
                    }
                    aapOk = true;
                } else {
                    AaAapVersion.NegotiateResult neg = AaAapVersion.negotiateBulk(io, this::log, 12_000L, seed.toByteArray());
                    aapOk = neg.ok;
                    if (sslSeed.isEmpty()) sslSeed = neg.sslBodies;
                }
            } catch (Exception e) { log("AAP negotiate bulk error " + e.getMessage()); }
            updateNotif("AOA · TLS framed bulk");
            AoaSslSession ssl = null;
            try {
                ssl = AoaSslSession.fromBulk(this, io, this::log);
                tlsOk = ssl.handshakeFramedBulk(io, 12_000L, sslSeed);
                log("TLS framed bulk ok=" + tlsOk + " aap=" + aapOk);
                updateNotif(tlsOk ? "AOA TLS OK · post-TLS" : "AOA TLS fail · project anyway");
            } catch (Exception e) { log("TLS bulk error " + e.getMessage()); updateNotif("AOA TLS error · project anyway"); }
            if (tlsOk && ssl != null) {
                updateNotif("AOA · Amni-Drive Live");
                try {
                    AaPostTls.Result post = AaPostTls.runLiveSession(io, ssl, this::log, Long.MAX_VALUE, spec -> {
                        AmniProjectionEngine eng = new AmniProjectionEngine(getApplicationContext(), spec.width, spec.height, spec.dpi, spec.fps, spec.widthMargin, spec.heightMargin, null);
                        eng.onLog = s -> log("proj " + s);
                        ProjectionHostService.active = eng;
                        return eng;
                    });
                    postOk = post.discovery || post.rxFrames > 0;
                    ProjectionHostService.active = null;
                    log("POST-TLS session end discovery=" + post.discovery + " videoCh=" + post.videoChannel + " rx=" + post.rxFrames + " notes=" + post.notes);
                    updateNotif("AOA session end · rx=" + post.rxFrames);
                } catch (Exception e) { log("POST-TLS error " + e.getMessage()); }
            }
            log("session end totalRX=" + total + " tls=" + tlsOk + " aap=" + aapOk + " post=" + postOk);
        } catch (Exception e) { log("session error " + e.getMessage()); }
        finally {
            sessionRunning.set(false);
            io.close();
            if (accessoryFd.compareAndSet(pfd, null)) sniffThread = null;
            try { pfd.close(); } catch (Throwable ignored) {}
            scheduleFreePoll();
        }
    }
    private void closeAccessory() {
        if (getApplication() instanceof AmniDriveApp) ((AmniDriveApp) getApplication()).tracker.release(this);
        sniffThread = null;
        ParcelFileDescriptor fd = accessoryFd.getAndSet(null);
        if (fd != null) { try { fd.close(); } catch (Throwable ignored) {} }
    }
    @SuppressWarnings("deprecation")
    private UsbAccessory readAccessory(Intent intent) {
        return Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory.class) : intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY);
    }
    private String desc(UsbAccessory acc) {
        if (acc == null) return "null";
        String sn;
        try { sn = acc.getSerial(); } catch (SecurityException ignored) { sn = "(no-perm)"; }
        return "mfr=" + acc.getManufacturer() + " model=" + acc.getModel() + " ver=" + acc.getVersion() + " desc=" + acc.getDescription() + " uri=" + acc.getUri() + " sn=" + sn;
    }
    private void log(String msg) {
        Log.i(TAG, msg);
        long now = System.currentTimeMillis();
        logIo.execute(() -> {
            try {
                Date d = new Date(now);
                String day = dayFmt.format(d);
                byte[] bytes = (timeFmt.format(d) + " " + msg + "\n").getBytes(StandardCharsets.UTF_8);
                File dir = new File(getFilesDir(), "aoa_probe");
                if (!dir.exists()) dir.mkdirs();
                try (FileOutputStream os = new FileOutputStream(new File(dir, "probe-" + day + ".log"), true)) { os.write(bytes); }
                File ext = getExternalFilesDir(null);
                if (ext != null) {
                    File edir = new File(ext, "aoa_probe");
                    if (!edir.exists()) edir.mkdirs();
                    try (FileOutputStream os = new FileOutputStream(new File(edir, "probe-" + day + ".log"), true)) { os.write(bytes); }
                }
            } catch (Throwable ignored) {}
        });
    }
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Amni Wire AOA", NotificationManager.IMPORTANCE_LOW));
    }
    @SuppressWarnings("deprecation")
    private Notification buildNotif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni Wire").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setOngoing(true).build();
    }
    private void startCarForeground(String text) {
        Notification n = buildNotif(text);
        if (Build.VERSION.SDK_INT >= 34) {
            int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | (LocationTracker.hasLocationPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0) | (VoiceSearch.hasMicPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
            try { startForeground(NOTIF_ID, n, t); } catch (Throwable ignored) { startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE); }
        } else startForeground(NOTIF_ID, n);
    }
    private void updateNotif(String text) { try { getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotif(text)); } catch (Throwable ignored) {} }
}
