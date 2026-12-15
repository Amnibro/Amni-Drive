package com.amni.drive.launcher;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
public final class CarApps {
    private static final String TAG = "Amni.Apps";
    public static final String MAP = "map", NAV = "nav", MEDIA = "media", TILE = "phone-tile";
    public static final class Slot {
        public final String name;
        public VirtualDisplay vd;
        public String pkg, started, pendingUri;
        public int[] area;
        public int w, h, dpi, remote = -1;
        public boolean attached, keep;
        public Surface surf;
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
        return d != null ? d : Math.max(120, Math.min(420, (int) (Math.min(w, h) * 160f / 380f)));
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
    private static Conn openLocal(int readMs) {
        try {
            LocalSocket ls = new LocalSocket();
            ls.connect(new LocalSocketAddress(ShellAngel.NAME, LocalSocketAddress.Namespace.ABSTRACT));
            if (readMs > 0) ls.setSoTimeout(readMs);
            return new Conn(ls, new DataOutputStream(new BufferedOutputStream(ls.getOutputStream(), 8192)), new DataInputStream(ls.getInputStream()));
        } catch (Throwable ignored) { return null; }
    }
    private static Conn openLegacyTcp(int connectMs, int readMs) {
        try {
            Socket s = tcp(connectMs);
            s.setSoTimeout(readMs);
            return new Conn(s, new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 8192)), new DataInputStream(s.getInputStream()));
        } catch (Throwable ignored) { return null; }
    }
    private static Conn openConn(int connectMs, int readMs) throws IOException {
        Conn c = openAuthTcp(connectMs, readMs);
        if (c == null) c = openLocal(readMs);
        if (c == null) c = openLegacyTcp(connectMs, readMs);
        if (c == null) throw new IOException("angel unreachable");
        return c;
    }
    private static <T> T rpc(int readMs, RpcCall<T> block) throws Exception {
        Conn c = openConn(500, readMs);
        try (Closeable cl = c.closeable) { return block.run(c.out, c.inp); }
    }
    private static int remoteDisplay(String name, int w, int h, int dpi) {
        try {
            return rpc(4000, (o, i) -> { o.writeInt(ShellAngel.DISPLAY); o.writeUTF(name); o.writeInt(w); o.writeInt(h); o.writeInt(dpi); o.flush(); return i.readInt(); });
        } catch (Throwable t) { Log.w(TAG, "remote display " + name + ": " + t.getMessage()); return -1; }
    }
    public static String fetchDiag() {
        try {
            String d = rpc(1200, (o, i) -> { o.writeInt(ShellAngel.DIAG); o.flush(); return i.readUTF(); });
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
    public static boolean relinkUsb() {
        try { return rpc(6000, (o, i) -> { o.writeInt(ShellAngel.RELINK); o.flush(); return i.readInt() == 1; }); }
        catch (Throwable t) { Log.w(TAG, "relink: " + t.getMessage()); return false; }
    }
    public static boolean pingNow() { return HeliumCore.angelVersionUsable(angelVersion(), ShellAngel.MIN_COMPAT); }
    public static int angelVersion() {
        int v = -1;
        try { v = rpc(1500, (o, i) -> { o.writeInt(ShellAngel.HELLO); o.flush(); try { return i.readInt(); } catch (Throwable ignored) { return 0; } }); } catch (Throwable ignored) {}
        if (!HeliumCore.angelVersionUsable(v, ShellAngel.MIN_COMPAT) && Boolean.TRUE.equals(ready.get())) {
            io.execute(() -> {
                if (sock != null) { try { sock.close(); } catch (Throwable ignored) {} }
                sock = null; out = null; inp = null;
                resetRemoteSlots();
                ready.set(false);
            });
        }
        return v;
    }
    private static void resetRemoteSlots() {
        synchronized (slots) {
            for (Slot s : slots.values()) if (s.remote >= 0) { s.remote = -1; s.attached = false; s.started = null; }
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
    public static void keep(String name, String pkg) {
        Slot s;
        synchronized (slots) { s = slots.get(name); }
        Integer id = s != null ? idOf(s) : null;
        if (id == null) return;
        tx(o -> { o.writeInt(ShellAngel.KEEP); o.writeInt(id); o.writeUTF(pkg != null ? pkg : ""); });
    }
    public static boolean attached(String name) { synchronized (slots) { Slot s = slots.get(name); return s != null && live(s); } }
    public static Integer displayOf(String name) { synchronized (slots) { Slot s = slots.get(name); return s != null && live(s) ? idOf(s) : null; } }
    public static void kick(Context ctx) {
        List<Slot> copy = new ArrayList<>();
        synchronized (slots) { for (Slot s : slots.values()) if (live(s) && s.pkg != null) copy.add(s); }
        for (Slot s : copy) {
            String comp = componentOf(ctx, s.pkg);
            if (comp != null) start(s, comp, false);
        }
    }
    public static void touchIn(String name, MotionEvent ev) {
        Slot s;
        synchronized (slots) { s = slots.get(name); }
        Integer id = s != null ? idOf(s) : null;
        if (s == null || id == null || !s.attached) return;
        int act = ev.getActionMasked();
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
                if (sock != null) { try { sock.close(); } catch (Throwable ignored) {} }
                sock = null; out = null; inp = null;
                resetRemoteSlots();
                ready.set(false);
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
    public static void open(Context ctx, String name, String pkg) {
        Slot s = slot(name);
        s.keep = true;
        String comp = componentOf(ctx, pkg);
        if (comp == null) return;
        boolean same = pkg.equals(s.pkg) && live(s);
        if (same && pkg.equals(s.started) && pkg.equals(shown.get().get(name))) return;
        s.pkg = pkg;
        putShown(name, pkg);
        if (live(s) && (!same || !pkg.equals(s.started))) start(s, comp, false);
        pin(s);
    }
    private static void pin(Slot s) {
        if (s.remote < 0) return;
        int id = s.remote;
        String pkg = s.pkg != null ? s.pkg : "";
        tx(o -> { o.writeInt(ShellAngel.KEEP); o.writeInt(id); o.writeUTF(pkg); });
    }
    private static void start(Slot s, String comp, boolean fresh) {
        Integer id = idOf(s);
        if (id == null) return;
        s.started = s.pkg;
        tx(o -> {
            o.writeInt(ShellAngel.START); o.writeInt(id); o.writeUTF(comp); o.writeBoolean(fresh); o.flush();
            String res = inp != null ? inp.readUTF().trim() : "";
            Log.i(TAG, "start " + comp + " on " + s.name + "#" + id + ": " + (res.length() > 150 ? res.substring(res.length() - 150) : res));
        });
    }
    private static void startIntent(Slot s, String uri, String pkg) {
        Integer id = idOf(s);
        if (id == null) return;
        s.started = pkg;
        s.pendingUri = null;
        tx(o -> {
            o.writeInt(ShellAngel.INTENT); o.writeInt(id); o.writeUTF(Intent.ACTION_VIEW); o.writeUTF(uri); o.writeUTF(pkg); o.flush();
            String res = inp != null ? inp.readUTF().trim() : "";
            Log.i(TAG, "intent " + uri + " (" + pkg + ") on " + s.name + "#" + id + ": " + (res.length() > 150 ? res.substring(res.length() - 150) : res));
        });
    }
    public static boolean openIntentOnDisplay(int displayId, String action, String uri, String pkg) {
        if (!Boolean.TRUE.equals(ready.get()) || action == null || action.trim().isEmpty()) return false;
        tx(o -> { o.writeInt(ShellAngel.INTENT); o.writeInt(displayId); o.writeUTF(action); o.writeUTF(uri != null ? uri : ""); o.writeUTF(pkg != null ? pkg : ""); o.flush(); if (inp != null) inp.readUTF(); });
        return true;
    }
    public static boolean openComponentOnDisplay(int displayId, String component) {
        if (!Boolean.TRUE.equals(ready.get()) || component == null || component.trim().isEmpty()) return false;
        tx(o -> { o.writeInt(ShellAngel.START); o.writeInt(displayId); o.writeUTF(component); o.writeBoolean(false); o.flush(); if (inp != null) inp.readUTF(); });
        return true;
    }
    public static void openGeoQuery(Context ctx, String name, String pkg, String query, boolean navigate) {
        String enc;
        try { enc = URLEncoder.encode(query.trim(), "UTF-8"); } catch (Exception ignored) { enc = query.trim(); }
        String uri = (navigate && "com.google.android.apps.maps".equals(pkg)) ? "google.navigation:q=" + enc : "com.waze".equals(pkg) ? "https://waze.com/ul?q=" + enc + (navigate ? "&navigate=yes" : "") : "geo:0,0?q=" + enc;
        Slot s = slot(name);
        s.keep = true; s.pkg = pkg;
        putShown(name, pkg);
        if (Boolean.TRUE.equals(ready.get()) && live(s)) { startIntent(s, uri, pkg); pin(s); }
        else if (Boolean.TRUE.equals(ready.get())) s.pendingUri = uri;
        else {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            try { ctx.getPackageManager().getPackageInfo(pkg, 0); i.setPackage(pkg); } catch (Throwable ignored) {}
            RealApps.openOnPhone(ctx, i);
        }
    }
    public static void close(String name) {
        Slot s = slot(name);
        if (s.pkg == null && s.started == null && !shown.get().containsKey(name)) return;
        s.pkg = null; s.started = null; s.pendingUri = null;
        pin(s);
        HashMap<String, String> next = new HashMap<>(shown.get());
        next.remove(name);
        shown.set(next);
    }
    public static void surface(Context ctx, String name, Surface surface, int w, int h, int dpi) {
        if (MAP.equals(name)) localSurface(ctx, name, surface, w, h, dpi);
        else remoteSurface(ctx, name, surface, w, h, dpi);
    }
    private static void localSurface(Context ctx, String name, Surface surface, int w, int h, int dpi) {
        Slot s = slot(name);
        if (surface == null || !surface.isValid() || w <= 0 || h <= 0) {
            if (s.vd != null) { try { s.vd.setSurface(null); } catch (Throwable ignored) {} }
            s.attached = false; s.area = null; syncAttached(); return;
        }
        int d = (s.keep || !MAP.equals(name)) ? Math.max(120, Math.min(640, dpi)) : Math.max(180, Math.min(320, (int) (dpi * 0.78f)));
        boolean fresh = s.vd == null || !s.attached;
        if (fresh) s.started = null;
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
    private static void remoteSurface(Context ctx, String name, Surface surface, int w, int h, int dpi) {
        Slot s = slot(name);
        s.keep = true;
        if (surface == null || !surface.isValid() || w <= 0 || h <= 0) {
            synchronized (offers) { offers.remove(name); }
            if (s.remote < 0 && s.vd != null) { localSurface(ctx, name, null, 0, 0, dpi); return; }
            s.attached = false; s.area = null; syncAttached();
            io.execute(() -> remoteDisplay(name, 0, 0, 0));
            return;
        }
        synchronized (offers) { offers.put(name, surface); }
        int d = Math.max(120, Math.min(640, dpi));
        int gen;
        synchronized (gens) { gen = gens.getOrDefault(name, 0) + 1; gens.put(name, gen); }
        io.execute(() -> {
            synchronized (gens) { if (!Integer.valueOf(gen).equals(gens.get(name))) return; }
            if (s.remote >= 0 && s.attached && s.w == w && s.h == h && s.dpi == d && s.surf == surface) return;
            int id = remoteDisplay(name, w, h, d);
            if (id < 0) {
                fetchDiag();
                if (MAP.equals(name)) {
                    synchronized (offers) { offers.remove(name); }
                    new Handler(Looper.getMainLooper()).post(() -> localSurface(ctx, name, surface, w, h, dpi));
                } else { s.attached = false; s.remote = -1; syncAttached(); }
                return;
            }
            if (s.vd != null) { try { s.vd.release(); } catch (Throwable ignored) {} s.vd = null; }
            boolean same = live(s) && s.remote == id;
            s.w = w; s.h = h; s.dpi = d; s.surf = surface; s.remote = id; s.attached = true;
            if (!same) s.started = null;
            syncAttached();
            fetchDiag();
            Log.i(TAG, name + " " + w + "x" + h + "@" + d + " display=" + id);
            String pend = s.pendingUri;
            if (pend != null && s.pkg != null) startIntent(s, pend, s.pkg);
            else if ((!same || !String.valueOf(s.pkg).equals(s.started)) && s.pkg != null) {
                String comp = componentOf(ctx, s.pkg);
                if (comp != null) start(s, comp, false);
            }
            pin(s);
        });
    }
    public static void area(String name, int[] a) { slot(name).area = a; }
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
                if (s.vd != null) { try { s.vd.release(); } catch (Throwable ignored) {} s.vd = null; }
                s.area = null; s.attached = false;
            }
        }
        syncAttached();
    }
}
