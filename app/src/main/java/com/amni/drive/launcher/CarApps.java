package com.amni.drive.launcher;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.shell.ShellAngel;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
public final class CarApps {
    private static final String TAG = "Amni.Apps";
    public static final String MAP = "map", NAV = "nav", MEDIA = "media", TILE = "phone-tile";
    public static final class SurfaceOffer {
        public final Surface surface;
        public final int w, h, dpi;
        public final boolean carOwned, secure;
        public SurfaceOffer(Surface surface, int w, int h, int dpi, boolean carOwned) { this(surface, w, h, dpi, carOwned, false); }
        public SurfaceOffer(Surface surface, int w, int h, int dpi, boolean carOwned, boolean secure) {
            this.surface = surface; this.w = w; this.h = h; this.dpi = dpi; this.carOwned = carOwned; this.secure = secure;
        }
    }
    public static SurfaceOffer pickOwnerOffer(Iterable<SurfaceOffer> list, Predicate<Surface> validCheck) {
        SurfaceOffer car = null, any = null;
        if (list == null) return null;
        for (SurfaceOffer o : list) {
            if (o != null && o.w > 0 && o.h > 0 && (validCheck == null ? (o.surface != null && o.surface.isValid()) : validCheck.test(o.surface))) {
                any = o;
                if (o.carOwned) car = o;
            }
        }
        return car != null ? car : any;
    }
    public static final class Slot {
        public final String name;
        public final LinkedHashMap<Surface, SurfaceOffer> owners = new LinkedHashMap<>();
        public volatile VirtualDisplay vd;
        public volatile String pkg, started, launching, pendingUri;
        public volatile int[] area;
        public volatile int w, h, dpi, remote = -1, startedDisplay = -1, launchingDisplay = -1;
        public volatile boolean attached, keep, carOwned, recovered, wantSecure, secure;
        public volatile Surface surf;
        public Slot(String name) { this.name = name; }
    }
    public static final class EditorEvt {
        public final String slot;
        public final long at;
        public EditorEvt(String slot, long at) { this.slot = slot; this.at = at; }
    }
    private static final class Conn {
        final Closeable closeable;
        final DataOutputStream out;
        final DataInputStream inp;
        Conn(Closeable c, DataOutputStream o, DataInputStream i) { closeable = c; out = o; inp = i; }
    }
    private interface RpcCall<T> { T run(DataOutputStream o, DataInputStream i) throws Exception; }
    private interface TxCall { void run(DataOutputStream o) throws Exception; }
    private static final HashMap<String, Integer> gens = new HashMap<>();
    private static final HashMap<String, Surface> offers = new HashMap<>();
    private static final HashMap<String, Slot> slots = new HashMap<>();
    private static final ExecutorService io = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "car-apps-io"); t.setDaemon(true); return t; });
    private static final ScheduledExecutorService launchIo = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "car-apps-launch"); t.setDaemon(true); return t; });
    private static volatile String tokenVal;
    private static Closeable sock;
    private static DataOutputStream out;
    private static DataInputStream inp;
    private static volatile Slot touched;
    public static final StateBox<Boolean> ready = new StateBox<>(false);
    public static final StateBox<Map<String, String>> shown = new StateBox<>(Collections.emptyMap());
    public static final StateBox<Set<String>> attachedSlots = new StateBox<>(Collections.emptySet());
    public static final StateBox<String> lastDiag = new StateBox<>("");
    public static final StateBox<EditorEvt> editor = new StateBox<>(null);
    public static volatile String lastEditorSlot = TILE;
    public static synchronized String authToken() {
        if (tokenVal == null) {
            byte[] b = new byte[32];
            new SecureRandom().nextBytes(b);
            StringBuilder sb = new StringBuilder(64);
            for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xFF));
            tokenVal = sb.toString();
        }
        return tokenVal;
    }
    public static int phoneDpi(int w, int h) {
        Integer d = HeliumCore.phoneTileDpi(w, h);
        return d != null ? d : Math.max(72, Math.min(420, (int) (Math.min(w, h) * 160f / 380f)));
    }
    public static Surface offered(String name) {
        synchronized (offers) { Surface s = offers.get(name); return s != null && s.isValid() ? s : null; }
    }
    public interface Launchables { String componentOf(Context ctx, String pkg); }
    static volatile Launchables launchables = (ctx, pkg) -> {
        Intent li = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        return li != null && li.getComponent() != null ? li.getComponent().flattenToShortString() : null;
    };
    private static String componentOf(Context ctx, String pkg) { return pkg == null ? null : launchables.componentOf(ctx, pkg); }
    private static Integer idOf(Slot s) {
        VirtualDisplay local = s.vd;
        Display shown = local != null ? local.getDisplay() : null;
        int id = HeliumCore.slotDisplayId(s.remote, shown != null ? shown.getDisplayId() : -1);
        return id >= 0 ? Integer.valueOf(id) : null;
    }
    private static boolean live(Slot s) { return s.attached && (s.remote >= 0 || s.vd != null); }
    private static void syncAttached() {
        Set<String> next = new HashSet<>();
        synchronized (slots) { for (Slot s : slots.values()) if (live(s)) next.add(s.name); }
        attachedSlots.set(next);
    }
    private static Slot slot(String name) {
        synchronized (slots) { return slots.computeIfAbsent(name, Slot::new); }
    }
    private static Socket tcp(int timeout) throws IOException {
        for (String host : ShellAngel.LOOPBACKS) {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(host, ShellAngel.PORT), timeout);
                s.setTcpNoDelay(true);
                return s;
            } catch (Throwable ignored) {}
        }
        throw new IOException("angel not listening");
    }
    private static Conn openAuthTcp(int connectMs, int readMs) {
        try {
            Socket s = tcp(connectMs);
            s.setSoTimeout(2500);
            DataOutputStream o = new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 8192));
            DataInputStream i = new DataInputStream(s.getInputStream());
            o.writeInt(ShellAngel.AUTH);
            o.writeUTF(authToken());
            o.flush();
            if (i.readInt() != 1) { try { s.close(); } catch (Throwable ignored) {} return null; }
            s.setSoTimeout(readMs);
            return new Conn(s, o, i);
        } catch (Throwable ignored) { return null; }
    }
    private static Conn openConn(int connectMs, int readMs) throws IOException {
        Conn c = openAuthTcp(connectMs, readMs);
        if (c == null) throw new IOException("angel unreachable");
        return c;
    }
    private static <T> T rpc(int readMs, RpcCall<T> block) throws Exception {
        Conn c = openConn(500, readMs);
        try (Closeable cl = c.closeable) { return block.run(c.out, c.inp); }
    }
    private static int remoteDisplay(String name, int w, int h, int dpi, boolean wantSecure, boolean[] gotSecure) {
        if (gotSecure != null && gotSecure.length > 0) gotSecure[0] = false;
        try {
            if (wantSecure && w > 0 && h > 0 && angelVersionCached() >= 20) {
                return rpc(4000, (o, i) -> {
                    o.writeInt(ShellAngel.DISPLAY_SECURE); o.writeUTF(name); o.writeInt(w); o.writeInt(h); o.writeInt(dpi); o.writeBoolean(true); o.flush();
                    int id = i.readInt();
                    boolean sec = i.readBoolean();
                    if (gotSecure != null && gotSecure.length > 0) gotSecure[0] = sec;
                    return id;
                });
            }
            return rpc(4000, (o, i) -> { o.writeInt(ShellAngel.DISPLAY); o.writeUTF(name); o.writeInt(w); o.writeInt(h); o.writeInt(dpi); o.flush(); return i.readInt(); });
        } catch (Throwable t) {
            Log.w(TAG, "remote display " + name + ": " + t.getMessage());
            if (w > 0 && h > 0 && t instanceof IOException) resetRemoteSlots();
            return -1;
        }
    }
    public static String fetchDiag() {
        try {
            String d = rpc(1200, (o, i) -> { o.writeInt(ShellAngel.DIAG); o.flush(); return i.readUTF(); });
            cachedVer = 0;
            lastDiag.set(d);
            return d;
        } catch (Throwable ignored) { return lastDiag.get(); }
    }
    public static void editorFocused(int displayId) {
        Slot hit = null;
        synchronized (slots) {
            for (Slot s : slots.values()) { Integer id = idOf(s); if (live(s) && id != null && id == displayId) { hit = s; break; } }
        }
        if (hit == null) return;
        lastEditorSlot = hit.name;
        editor.set(new EditorEvt(hit.name, SystemClock.uptimeMillis()));
    }
    public static void probe() { io.execute(() -> { if (link()) fetchDiag(); }); }
    public static boolean pingNow() { return HeliumCore.angelVersionUsable(angelVersion(), ShellAngel.MIN_COMPAT); }
    public static int angelVersion() {
        int v = -1;
        try { v = rpc(1500, (o, i) -> { o.writeInt(ShellAngel.HELLO); o.flush(); try { return i.readInt(); } catch (Throwable ignored) { return 0; } }); } catch (Throwable ignored) {}
        if (!HeliumCore.angelVersionUsable(v, ShellAngel.MIN_COMPAT) && Boolean.TRUE.equals(ready.get())) {
            io.execute(CarApps::resetRemoteSlots);
        }
        return v;
    }
    private static void resetRemoteSlots() {
        if (sock != null) { try { sock.close(); } catch (Throwable ignored) {} }
        sock = null; out = null; inp = null;
        ready.set(false);
        lastDiag.set("");
        cachedVer = 0;
        synchronized (slots) {
            for (Slot s : slots.values()) if (s.remote >= 0) { s.remote = -1; s.attached = false; s.started = null; s.startedDisplay = -1; }
        }
        syncAttached();
    }
    public static int tasksOn(String name) {
        Slot s;
        synchronized (slots) { s = slots.get(name); }
        Integer id = s != null ? idOf(s) : null;
        if (id == null) return -1;
        try { return rpc(900, (o, i) -> { o.writeInt(ShellAngel.TASKS); o.writeInt(id); o.flush(); return i.readInt(); }); } catch (Throwable ignored) { return -1; }
    }
    public static boolean attached(String name) { synchronized (slots) { Slot s = slots.get(name); return s != null && live(s); } }
    public static Integer displayOf(String name) { synchronized (slots) { Slot s = slots.get(name); return s != null && live(s) ? idOf(s) : null; } }
    public static boolean isCarOwned(String name) {
        synchronized (slots) {
            Slot s = slots.get(name);
            if (s == null) return false;
            if (s.carOwned) return true;
            for (SurfaceOffer o : s.owners.values()) if (o.carOwned) return true;
            return false;
        }
    }
    public static boolean isOwnerSurface(String name, Surface owner) {
        if (owner == null) return false;
        synchronized (slots) {
            Slot s = slots.get(name);
            if (s == null) return false;
            SurfaceOffer best = pickOwnerOffer(s.owners.values(), null);
            return best != null ? best.surface == owner : s.surf == owner;
        }
    }
    public static void checkMediaWindow(Context ctx, boolean carOwned) {
        String name = MEDIA;
        io.execute(() -> {
            if (!pingNow()) return;
            Slot s = slot(name);
            String pkg = s.pkg;
            if (pkg == null) return;
            SurfaceOffer offer;
            synchronized (slots) { offer = pickOwnerOffer(s.owners.values(), null); }
            if (offer == null || offer.carOwned != carOwned) return;
            int id = s.remote;
            boolean attached = live(s) && s.surf == offer.surface;
            int tasks = attached && s.launching == null ? tasksOn(name) : -1;
            if (id != s.remote || !pkg.equals(s.pkg) || !isOwnerSurface(name, offer.surface)) return;
            switch (HeliumCore.windowRecovery(attached, s.launching != null, tasks, s.recovered)) {
                case 1: applyRemoteOffer(ctx, s, offer); break;
                case 2: s.recovered = false; break;
                case 3:
                    s.recovered = true;
                    s.started = null; s.startedDisplay = -1;
                    s.attached = false;
                    applyRemoteOffer(ctx, s, offer);
                    break;
            }
        });
    }
    public static boolean isSecureDisplay(String name) { synchronized (slots) { Slot s = slots.get(name); return s != null && live(s) && s.secure; } }
    public static void touchIn(String name, MotionEvent ev) {
        Slot s;
        synchronized (slots) { s = slots.get(name); }
        Integer id = s != null ? idOf(s) : null;
        if (s == null || id == null || !s.attached) return;
        int act = ev.getActionMasked();
        if (angelVersionCached() >= 20) {
            int cnt = Math.max(1, Math.min(10, ev.getPointerCount()));
            int rawAct = ev.getAction();
            int[] pids = new int[cnt];
            float[] xs = new float[cnt], ys = new float[cnt];
            for (int i = 0; i < cnt; i++) {
                pids[i] = ev.getPointerId(i);
                xs[i] = HeliumCore.clampTouchCoord(ev.getX(i), 0f, s.w, s.w);
                ys[i] = HeliumCore.clampTouchCoord(ev.getY(i), 0f, s.h, s.h);
            }
            tx(o -> {
                o.writeInt(ShellAngel.MULTI_TOUCH); o.writeInt(id); o.writeInt(rawAct); o.writeInt(cnt);
                for (int i = 0; i < cnt; i++) { o.writeInt(pids[i]); o.writeFloat(xs[i]); o.writeFloat(ys[i]); }
            });
            return;
        }
        if ((ev.getPointerId(ev.getActionIndex()) != 0 && act != MotionEvent.ACTION_MOVE) || act == MotionEvent.ACTION_POINTER_DOWN || act == MotionEvent.ACTION_POINTER_UP) return;
        int idx = Math.max(0, ev.findPointerIndex(0));
        float x = HeliumCore.clampTouchCoord(ev.getX(idx), 0f, s.w, s.w), y = HeliumCore.clampTouchCoord(ev.getY(idx), 0f, s.h, s.h);
        tx(o -> { o.writeInt(ShellAngel.TOUCH); o.writeInt(id); o.writeInt(act); o.writeFloat(x); o.writeFloat(y); });
    }
    private static boolean link() {
        if (sock != null && out != null) { ready.set(true); return true; }
        boolean ok = false;
        try { Conn c = openConn(700, 0); sock = c.closeable; out = c.out; inp = c.inp; ok = true; } catch (Throwable ignored) { sock = null; out = null; inp = null; }
        ready.set(ok);
        return ok;
    }
    private static void tx(TxCall block) {
        io.execute(() -> {
            if (!link()) return;
            try { if (out != null) { block.run(out); out.flush(); } }
            catch (Throwable e) {
                Log.w(TAG, "angel link lost: " + e.getMessage());
                resetRemoteSlots();
                probe();
            }
        });
    }
    private static void putShown(String name, String pkg) {
        Map<String, String> cur = shown.get();
        if (pkg.equals(cur.get(name))) return;
        HashMap<String, String> next = new HashMap<>(cur);
        next.put(name, pkg);
        shown.set(next);
    }
    public static void open(Context ctx, String name, String pkg) { open(ctx, name, pkg, true); }
    public static void open(Context ctx, String name, String pkg, boolean carOwned) {
        if (!carOwned && isCarOwned(name)) return;
        Slot s = slot(name);
        s.keep = true;
        String comp = componentOf(ctx, pkg);
        if (comp == null) return;
        Integer curId = idOf(s);
        boolean sameStarted = pkg.equals(s.pkg) && live(s) && curId != null && curId == s.startedDisplay && pkg.equals(s.started);
        boolean inFlight = pkg.equals(s.pkg) && live(s) && curId != null && curId == s.launchingDisplay && pkg.equals(s.launching);
        if ((sameStarted || inFlight) && pkg.equals(shown.get().get(name))) return;
        if (!pkg.equals(s.pkg)) s.recovered = false;
        s.pkg = pkg;
        putShown(name, pkg);
        pin(s);
        if (live(s) && !sameStarted && !inFlight) start(s, comp, false);
    }
    private static void pin(Slot s) {
        int id = s.remote;
        if (id < 0) return;
        String pkg = s.pkg != null ? s.pkg : "";
        tx(o -> { o.writeInt(ShellAngel.KEEP); o.writeInt(id); o.writeUTF(pkg); });
    }
    private static void start(Slot s, String comp, boolean fresh) {
        Integer id = idOf(s);
        String pkg = s.pkg;
        if (id == null || pkg == null) return;
        startOnDisplay(s, id, pkg, comp, fresh, false);
    }
    private static void startOnDisplay(Slot s, int id, String pkg, String comp, boolean fresh, boolean retried) {
        if (!retried && pkg.equals(s.launching) && s.launchingDisplay == id) return;
        s.launching = pkg; s.launchingDisplay = id;
        launchIo.execute(() -> {
            try {
                if (!pkg.equals(s.pkg)) return;
                Integer liveId = idOf(s);
                if (!live(s) || liveId == null || liveId != id) return;
                String res = rpc(7000, (o, i) -> { o.writeInt(ShellAngel.START); o.writeInt(id); o.writeUTF(comp); o.writeBoolean(fresh); o.flush(); return i.readUTF().trim(); });
                Log.i(TAG, "start " + comp + " on " + s.name + "#" + id + ": " + (res.length() > 150 ? res.substring(res.length() - 150) : res));
                String low = res.toLowerCase(Locale.US);
                boolean ok = !res.startsWith("NO_TASK ") && !low.contains("error:") && !low.contains("exception");
                if (ok) { s.started = pkg; s.startedDisplay = id; }
                else {
                    s.started = null; s.startedDisplay = -1;
                    if (!retried) launchIo.schedule(() -> startOnDisplay(s, id, pkg, comp, fresh, true), 550L, TimeUnit.MILLISECONDS);
                }
            } catch (Throwable t) {
                Log.w(TAG, "start " + comp + " on " + s.name + "#" + id + " failed: " + t.getMessage());
                s.started = null; s.startedDisplay = -1;
                if (!retried) launchIo.schedule(() -> startOnDisplay(s, id, pkg, comp, fresh, true), 550L, TimeUnit.MILLISECONDS);
            } finally {
                if (pkg.equals(s.launching) && s.launchingDisplay == id) { s.launching = null; s.launchingDisplay = -1; }
            }
        });
    }
    private static void startIntent(Slot s, String uri, String pkg) {
        Integer id = idOf(s);
        if (id == null) return;
        s.pendingUri = null;
        launchIo.execute(() -> {
            try {
                String res = rpc(7000, (o, i) -> { o.writeInt(ShellAngel.INTENT); o.writeInt(id); o.writeUTF(Intent.ACTION_VIEW); o.writeUTF(uri); o.writeUTF(pkg); o.flush(); return i.readUTF().trim(); });
                s.started = pkg; s.startedDisplay = id;
                Log.i(TAG, "intent " + uri + " (" + pkg + ") on " + s.name + "#" + id + ": " + (res.length() > 150 ? res.substring(res.length() - 150) : res));
            } catch (Throwable t) {
                s.started = null; s.startedDisplay = -1;
                Log.w(TAG, "intent " + uri + " (" + pkg + ") failed: " + t.getMessage());
            }
        });
    }
    public static boolean openIntentOnDisplay(int displayId, String action, String uri, String pkg) {
        if (!Boolean.TRUE.equals(ready.get()) || action == null || action.trim().isEmpty()) return false;
        launchIo.execute(() -> {
            try { rpc(7000, (o, i) -> { o.writeInt(ShellAngel.INTENT); o.writeInt(displayId); o.writeUTF(action); o.writeUTF(uri != null ? uri : ""); o.writeUTF(pkg != null ? pkg : ""); o.flush(); return i.readUTF(); }); } catch (Throwable ignored) {}
        });
        return true;
    }
    public static boolean openComponentOnDisplay(int displayId, String component) {
        if (!Boolean.TRUE.equals(ready.get()) || component == null || component.trim().isEmpty()) return false;
        launchIo.execute(() -> {
            try { rpc(7000, (o, i) -> { o.writeInt(ShellAngel.START); o.writeInt(displayId); o.writeUTF(component); o.writeBoolean(false); o.flush(); return i.readUTF(); }); } catch (Throwable ignored) {}
        });
        return true;
    }
    public static void openGeoQuery(Context ctx, String name, String pkg, String query, boolean navigate) {
        String enc;
        try { enc = URLEncoder.encode(query.trim(), "UTF-8"); } catch (Exception ignored) { enc = query.trim(); }
        String uri = (navigate && "com.google.android.apps.maps".equals(pkg)) ? "google.navigation:q=" + enc : "com.waze".equals(pkg) ? "https://waze.com/ul?q=" + enc + (navigate ? "&navigate=yes" : "") : "geo:0,0?q=" + enc;
        Slot s = slot(name);
        s.keep = true; s.pkg = pkg;
        putShown(name, pkg);
        if (Boolean.TRUE.equals(ready.get()) && live(s)) { pin(s); startIntent(s, uri, pkg); }
        else if (Boolean.TRUE.equals(ready.get())) s.pendingUri = uri;
        else {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            try { ctx.getPackageManager().getPackageInfo(pkg, 0); i.setPackage(pkg); } catch (Throwable ignored) {}
            RealApps.openOnPhone(ctx, i);
        }
    }
    public static void close(String name) { close(name, true); }
    public static void close(String name, boolean carOwned) {
        if (!carOwned && isCarOwned(name)) return;
        Slot s = slot(name);
        if (s.pkg == null && s.started == null && s.launching == null && !shown.get().containsKey(name)) return;
        s.pkg = null; s.started = null; s.startedDisplay = -1; s.launching = null; s.launchingDisplay = -1; s.pendingUri = null;
        pin(s);
        HashMap<String, String> next = new HashMap<>(shown.get());
        next.remove(name);
        shown.set(next);
    }
    public static void surface(Context ctx, String name, Surface surface, int w, int h, int dpi) { surface(ctx, name, surface, w, h, dpi, false, false); }
    public static void surface(Context ctx, String name, Surface surface, int w, int h, int dpi, boolean carOwned) { surface(ctx, name, surface, w, h, dpi, carOwned, false); }
    public static void surface(Context ctx, String name, Surface surface, int w, int h, int dpi, boolean carOwned, boolean secure) {
        if (MAP.equals(name)) localSurface(ctx, name, surface, w, h, dpi);
        else remoteSurface(ctx, name, surface, w, h, dpi, carOwned, secure);
    }
    public static void detachSurface(Context ctx, String name, Surface surface) {
        if (MAP.equals(name)) { localSurface(ctx, name, null, 0, 0, 0); return; }
        Slot s = slot(name);
        SurfaceOffer next;
        boolean wasActive;
        synchronized (slots) {
            if (surface != null) s.owners.remove(surface);
            s.owners.values().removeIf(o -> o.surface == null || !o.surface.isValid());
            next = pickOwnerOffer(s.owners.values(), null);
            wasActive = surface == null || s.surf == surface;
        }
        if (next != null) {
            if (wasActive || s.surf != next.surface) applyRemoteOffer(ctx, s, next);
            return;
        }
        if (!wasActive && s.surf != null && s.surf.isValid()) return;
        clearRemoteSlot(ctx, s);
    }
    private static void localSurface(Context ctx, String name, Surface surface, int w, int h, int dpi) {
        Slot s = slot(name);
        if (surface == null || !surface.isValid() || w <= 0 || h <= 0) {
            if (s.vd != null) { try { s.vd.setSurface(null); } catch (Throwable ignored) {} }
            s.attached = false; s.area = null; syncAttached(); return;
        }
        int d = (s.keep || !MAP.equals(name)) ? Math.max(72, Math.min(640, dpi)) : Math.max(180, Math.min(320, (int) (dpi * 0.78f)));
        boolean fresh = s.vd == null || !s.attached;
        if (fresh) { s.started = null; s.startedDisplay = -1; }
        try {
            if (s.vd != null) {
                if (s.w != w || s.h != h) s.vd.resize(w, h, d);
                s.vd.setSurface(surface);
            } else {
                DisplayManager dm = (DisplayManager) ctx.getApplicationContext().getSystemService(Context.DISPLAY_SERVICE);
                s.vd = dm.createVirtualDisplay("AmniDrivePanel-" + name, w, h, d, surface, 10);
            }
        } catch (Throwable t) { Log.w(TAG, "panel " + name + " failed: " + t.getMessage()); }
        s.w = w; s.h = h; s.attached = s.vd != null; syncAttached();
        if (fresh && s.attached && s.pkg != null) {
            String comp = componentOf(ctx, s.pkg);
            if (comp != null) start(s, comp, false);
        }
    }
    private static void clearRemoteSlot(Context ctx, Slot s) {
        String name = s.name;
        synchronized (offers) { offers.remove(name); }
        if (s.remote < 0 && s.vd != null) { localSurface(ctx, name, null, 0, 0, 0); return; }
        s.attached = false; s.surf = null; s.carOwned = false; s.area = null; syncAttached();
        int gen;
        synchronized (gens) { gen = gens.getOrDefault(name, 0) + 1; gens.put(name, gen); }
        io.execute(() -> {
            synchronized (gens) { if (!Integer.valueOf(gen).equals(gens.get(name))) return; }
            remoteDisplay(name, 0, 0, 0, false, null);
        });
    }
    private static void remoteSurface(Context ctx, String name, Surface surface, int w, int h, int dpi, boolean carOwned, boolean secure) {
        Slot s = slot(name);
        s.keep = true;
        if (surface == null || !surface.isValid() || w <= 0 || h <= 0) {
            detachSurface(ctx, name, surface);
            return;
        }
        SurfaceOffer best;
        synchronized (slots) {
            s.owners.remove(surface);
            s.owners.put(surface, new SurfaceOffer(surface, w, h, Math.max(72, Math.min(640, dpi)), carOwned, secure));
            s.owners.values().removeIf(o -> o.surface == null || !o.surface.isValid());
            best = pickOwnerOffer(s.owners.values(), null);
        }
        if (best != null) applyRemoteOffer(ctx, s, best);
    }
    private static void applyRemoteOffer(Context ctx, Slot s, SurfaceOffer offer) {
        String name = s.name;
        Surface surface = offer.surface;
        int w = offer.w, h = offer.h, d = offer.dpi;
        boolean carOwned = offer.carOwned, wantSec = offer.secure;
        synchronized (offers) { offers.put(name, surface); }
        int gen;
        synchronized (gens) { gen = gens.getOrDefault(name, 0) + 1; gens.put(name, gen); }
        io.execute(() -> {
            synchronized (gens) { if (!Integer.valueOf(gen).equals(gens.get(name))) return; }
            boolean sameGeom = s.remote >= 0 && s.attached && s.w == w && s.h == h && s.dpi == d && s.surf == surface && s.carOwned == carOwned && s.wantSecure == wantSec;
            if (sameGeom) {
                String want = s.pkg;
                boolean okStarted = want != null && want.equals(s.started) && s.startedDisplay == s.remote;
                boolean okLaunch = want != null && want.equals(s.launching) && s.launchingDisplay == s.remote;
                if (want != null && !okStarted && !okLaunch) {
                    String comp = componentOf(ctx, want);
                    if (comp != null) { pin(s); start(s, comp, false); }
                }
                return;
            }
            boolean[] gotSec = new boolean[1];
            int id = remoteDisplay(name, w, h, d, wantSec, gotSec);
            if (id < 0) {
                fetchDiag();
                if (MAP.equals(name)) {
                    synchronized (offers) { offers.remove(name); }
                    new Handler(Looper.getMainLooper()).post(() -> localSurface(ctx, name, surface, w, h, d));
                } else { s.attached = false; s.remote = -1; s.secure = false; s.started = null; s.startedDisplay = -1; s.launching = null; s.launchingDisplay = -1; syncAttached(); }
                return;
            }
            if (s.vd != null) { try { s.vd.release(); } catch (Throwable ignored) {} s.vd = null; }
            boolean same = live(s) && s.remote == id;
            s.w = w; s.h = h; s.dpi = d; s.surf = surface; s.carOwned = carOwned; s.wantSecure = wantSec; s.secure = gotSec[0]; s.remote = id; s.attached = true;
            if (!same) { s.started = null; s.startedDisplay = -1; s.launching = null; s.launchingDisplay = -1; }
            syncAttached();
            fetchDiag();
            Log.i(TAG, name + " " + w + "x" + h + "@" + d + " display=" + id + " car=" + carOwned);
            pin(s);
            String pend = s.pendingUri;
            String want = s.pkg;
            boolean okStarted = want != null && same && want.equals(s.started) && s.startedDisplay == id;
            boolean okLaunch = want != null && same && want.equals(s.launching) && s.launchingDisplay == id;
            if (pend != null && want != null) startIntent(s, pend, want);
            else if (want != null && !okStarted && !okLaunch) {
                String comp = componentOf(ctx, want);
                if (comp != null) start(s, comp, false);
            }
        });
    }
    public static void area(String name, int[] a) { slot(name).area = a; }
    public static void area(String name, int[] a, Surface owner) {
        if (owner == null || isOwnerSurface(name, owner)) slot(name).area = a;
    }
    public static void clearArea(String name, Surface owner) {
        if (owner != null && isOwnerSurface(name, owner)) slot(name).area = null;
    }
    public static boolean pick(MotionEvent ev) {
        Slot hit = null;
        if (Boolean.TRUE.equals(ready.get())) {
            synchronized (slots) {
                for (Slot s : slots.values()) {
                    int[] a = s.area;
                    if (a != null && ev.getX() >= a[0] && ev.getX() < a[2] && ev.getY() >= a[1] && ev.getY() < a[3] && live(s)) { hit = s; break; }
                }
            }
        }
        touched = hit;
        return hit != null;
    }
    public static void touch(MotionEvent ev) {
        Slot s = touched;
        if (s == null || s.area == null) return;
        Integer id = idOf(s);
        if (id == null) return;
        if (angelVersionCached() >= 20) {
            int cnt = Math.max(1, Math.min(10, ev.getPointerCount()));
            int rawAct = ev.getAction();
            int[] pids = new int[cnt];
            float[] xs = new float[cnt], ys = new float[cnt];
            for (int i = 0; i < cnt; i++) {
                pids[i] = ev.getPointerId(i);
                xs[i] = HeliumCore.clampTouchCoord(ev.getX(i), s.area[0], s.area[2] - s.area[0], s.w);
                ys[i] = HeliumCore.clampTouchCoord(ev.getY(i), s.area[1], s.area[3] - s.area[1], s.h);
            }
            tx(o -> {
                o.writeInt(ShellAngel.MULTI_TOUCH); o.writeInt(id); o.writeInt(rawAct); o.writeInt(cnt);
                for (int i = 0; i < cnt; i++) { o.writeInt(pids[i]); o.writeFloat(xs[i]); o.writeFloat(ys[i]); }
            });
            return;
        }
        int act = ev.getActionMasked();
        float x = HeliumCore.clampTouchCoord(ev.getX(), s.area[0], s.area[2] - s.area[0], s.w);
        float y = HeliumCore.clampTouchCoord(ev.getY(), s.area[1], s.area[3] - s.area[1], s.h);
        tx(o -> { o.writeInt(ShellAngel.TOUCH); o.writeInt(id); o.writeInt(act); o.writeFloat(x); o.writeFloat(y); });
    }
    private static volatile int cachedVer = 0;
    private static int angelVersionCached() {
        int v = cachedVer;
        if (v > 0) return v;
        String d = lastDiag.get();
        if (d != null && d.startsWith("v")) {
            try {
                int sp = d.indexOf(' ');
                v = Integer.parseInt(sp > 1 ? d.substring(1, sp) : d.substring(1));
                cachedVer = v;
            } catch (Throwable ignored) {}
        }
        return v;
    }
    public static boolean key(String name, KeyEvent ev) {
        Integer id = idOf(slot(name));
        if (id == null || !Boolean.TRUE.equals(ready.get())) return false;
        int code = ev.getKeyCode(), act = ev.getAction(), meta = ev.getMetaState();
        if (meta != 0 && angelVersionCached() >= 11) tx(o -> { o.writeInt(ShellAngel.KEY_META); o.writeInt(id); o.writeInt(code); o.writeInt(act); o.writeInt(meta); });
        else tx(o -> { o.writeInt(ShellAngel.KEY); o.writeInt(id); o.writeInt(code); o.writeInt(act); });
        return true;
    }
    public static void sendKeyCode(String name, int keyCode) {
        key(name, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        key(name, new KeyEvent(KeyEvent.ACTION_UP, keyCode));
    }
    public static void sendText(String name, String text) {
        if (text == null || text.isEmpty() || !Boolean.TRUE.equals(ready.get())) return;
        Integer id = idOf(slot(name));
        if (id != null && angelVersionCached() >= 11) {
            tx(o -> { o.writeInt(ShellAngel.TEXT); o.writeInt(id); o.writeUTF(text); });
            return;
        }
        KeyEvent[] evs = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray());
        if (evs != null) for (KeyEvent ev : evs) key(name, ev);
    }
    public static void drop() {
        synchronized (slots) {
            for (Slot s : slots.values()) {
                s.owners.values().removeIf(o -> o.carOwned);
                if (s.vd != null) { try { s.vd.release(); } catch (Throwable ignored) {} s.vd = null; }
                if (s.carOwned || s.owners.isEmpty()) { s.area = null; s.attached = false; s.surf = null; s.carOwned = false; s.started = null; s.startedDisplay = -1; s.launching = null; s.launchingDisplay = -1; }
            }
        }
        syncAttached();
    }
}
