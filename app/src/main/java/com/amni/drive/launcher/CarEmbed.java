package com.amni.drive.launcher;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import com.amni.drive.StateBox;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
public final class CarEmbed {
    public static final String ACTION = "com.amniscient.DASH_INPUT", MAP_PKG = "com.amniscient.map";
    private static final String TAG = "Amni.Embed";
    private static final int HELLO = 1, TOUCH = 2, KEY = 3, SURFACE = 4, GONE = 5, LOCATION = 6, TEXT = 7, VOICE_REQ = 8, KB_REQ = 9, CONFIG = 10, GMAPS_REQ = 11;
    public static final class Shown {
        public final String pkg, label, slot;
        public final int displayId;
        public final long at;
        public final boolean front, mirror;
        public Shown(String pkg, String label, int displayId, long at, boolean front, boolean mirror, String slot) {
            this.pkg = pkg; this.label = label; this.displayId = displayId; this.at = at; this.front = front; this.mirror = mirror; this.slot = slot;
        }
        public Shown withFront(boolean f) { return new Shown(pkg, label, displayId, at, f, mirror, slot); }
    }
    public static final class GmapsReq {
        public final String query;
        public final Double lat, lon;
        public final long at;
        public GmapsReq(String query, Double lat, Double lon, long at) { this.query = query; this.lat = lat; this.lon = lon; this.at = at; }
    }
    private static final class OwnerEntry {
        final boolean local;
        final Bundle bundle;
        OwnerEntry(boolean local, Bundle bundle) { this.local = local; this.bundle = bundle; }
    }
    public static final StateBox<Shown> shown = new StateBox<>(null);
    public static final StateBox<Long> voicePulse = new StateBox<>(0L), kbPulse = new StateBox<>(0L);
    public static final StateBox<GmapsReq> gmapsPulse = new StateBox<>(null);
    public static final StateBox<Boolean> carMap = new StateBox<>(false);
    public static volatile boolean overlayBlocking = false, tileKeyboardBlocking = false;
    public static volatile BiPredicate<Float, Float> interceptHit;
    private static Messenger remote;
    private static ServiceConnection conn;
    private static Context bound;
    private static int target = 0;
    private static long downAt = 0L;
    private static float lastX = 0f, lastY = 0f;
    private static Bundle frame, pendingQuery, latestConfig;
    private static final LinkedHashMap<Surface, OwnerEntry> owners = new LinkedHashMap<>();
    private static int[] area;
    private static volatile long lastLocSentMs = 0L;
    private static volatile Location latestLoc;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Runnable idleUnbind = () -> {
        Shown s = shown.get();
        if (owners.isEmpty() && (s == null || !s.front) && conn != null) { Log.i(TAG, "no active map surfaces - unbinding DashInput"); unbind(); }
    };
    private static final Handler ipc = createIpc();
    private static final AtomicReference<MotionEvent> pendingMove = new AtomicReference<>(null);
    private static final Messenger inbox = new Messenger(new Handler(Looper.getMainLooper(), m -> {
        if (m.what == GONE) {
            Shown s = shown.get();
            if (s != null && SystemClock.uptimeMillis() - s.at > 777) { Log.i(TAG, "app asked to go back home"); home(); }
        } else if (m.what == VOICE_REQ) voicePulse.set(SystemClock.uptimeMillis());
        else if (m.what == KB_REQ) kbPulse.set(SystemClock.uptimeMillis());
        else if (m.what == GMAPS_REQ && m.getData() != null) {
            Bundle b = m.getData();
            String q = b.getString("q");
            q = q != null ? q.trim() : "";
            if (!q.isEmpty()) {
                boolean hasLoc = b.getBoolean("hasLoc", false);
                gmapsPulse.set(new GmapsReq(q, hasLoc ? b.getDouble("lat") : null, hasLoc ? b.getDouble("lon") : null, SystemClock.uptimeMillis()));
            }
        }
        return true;
    }));
    private static Handler createIpc() {
        HandlerThread t = new HandlerThread("amni-embed-ipc");
        t.setDaemon(true);
        t.start();
        return new Handler(t.getLooper());
    }
    public static boolean supports(Context ctx, String pkg) {
        try { if (ctx.getPackageManager().resolveService(new Intent(ACTION).setPackage(pkg), PackageManager.MATCH_DISABLED_COMPONENTS) != null) return true; } catch (Throwable ignored) {}
        return version(ctx, pkg) > 0;
    }
    public static boolean up(Shown s, Integer displayId) { return s != null && s.front && displayId != null && s.displayId == displayId; }
    public static Shown on(Integer displayId) { Shown s = shown.get(); return up(s, displayId) ? s : null; }
    public static boolean open(Context ctx, AppEntry entry, int displayId) {
        main.removeCallbacks(idleUnbind);
        Shown cur = shown.get();
        if (cur == null || !entry.packageName.equals(cur.pkg) || cur.displayId != displayId || conn == null) {
            if (!bind(ctx.getApplicationContext(), entry.packageName)) return false;
        }
        shown.set(new Shown(entry.packageName, entry.label, displayId, SystemClock.uptimeMillis(), true, false, null));
        cancelActiveDrag();
        return true;
    }
    public static boolean mirror(Context ctx, AppEntry entry, int displayId) {
        if (CarMirror.locked(ctx)) return false;
        shown.set(new Shown(entry.packageName, entry.label, displayId, SystemClock.uptimeMillis(), true, true, null));
        cancelActiveDrag();
        CarMirror.open(ctx, entry.packageName);
        return true;
    }
    public static void slot(String pkg, String label, int displayId, String slot) { shown.set(new Shown(pkg, label, displayId, SystemClock.uptimeMillis(), true, false, slot)); cancelActiveDrag(); }
    public static void attach(Context ctx, String pkg) { main.removeCallbacks(idleUnbind); if (conn == null) bind(ctx.getApplicationContext(), pkg); }
    public static void reattach(Context ctx, String pkg) { main.removeCallbacks(idleUnbind); bind(ctx.getApplicationContext(), pkg); }
    @SuppressWarnings("deprecation")
    public static long version(Context ctx, String pkg) {
        try {
            android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable ignored) { return 0L; }
    }
    public static void pinch(int w, int h, boolean grow) {
        long t0 = SystemClock.uptimeMillis();
        float near = Math.min(w, h) * 0.07f, far = Math.min(w, h) * 0.3f;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[2];
        for (int i = 0; i < 2; i++) { props[i] = new MotionEvent.PointerProperties(); props[i].id = i; props[i].toolType = MotionEvent.TOOL_TYPE_FINGER; }
        for (int k = 0; k <= 17; k++) {
            int act = k == 0 ? MotionEvent.ACTION_DOWN : k == 1 ? (MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT)) : k <= 15 ? MotionEvent.ACTION_MOVE : k == 16 ? (MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT)) : MotionEvent.ACTION_UP;
            int n = (k == 0 || k == 17) ? 1 : 2;
            float u = k <= 1 ? 0f : k >= 16 ? 1f : (k - 1) / 14f;
            MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
            MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
            for (int i = 0; i < n; i++) {
                pp[i] = props[i];
                pc[i] = new MotionEvent.PointerCoords();
                float d = (grow ? near + (far - near) * u : far - (far - near) * u) * (i == 0 ? -1 : 1);
                pc[i].x = w / 2f + d; pc[i].y = h / 2f; pc[i].pressure = 1f; pc[i].size = 1f;
            }
            MotionEvent ev = MotionEvent.obtain(t0, t0 + k * 17L, act, n, pp, pc, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            ipc.postDelayed(() -> sendTouchNow(ev), k * 17L);
        }
    }
    public static void full(String pkg, int displayId, boolean mirror) { shown.set(new Shown(pkg, pkg, displayId, SystemClock.uptimeMillis(), true, mirror, null)); }
    public static void home() { Shown s = shown.get(); if (s != null) shown.set(s.withFront(false)); cancelActiveDrag(); }
    public static void drop(int displayId) {
        cancelActiveDrag(); shown.set(null); area = null; overlayBlocking = false; tileKeyboardBlocking = false; CarMirror.area = null; CarApps.drop();
        Context a = bound;
        unbind();
        owners.values().removeIf(o -> !o.local);
        carMap.set(false);
        if (!owners.isEmpty() && a != null) bind(a, MAP_PKG);
    }
    public static void surface(Surface s, int w, int h, int dpi, boolean local) {
        if (s == null) return;
        main.removeCallbacks(idleUnbind);
        owners.remove(s);
        Bundle b = new Bundle(); b.putParcelable("s", s); b.putInt("w", w); b.putInt("h", h); b.putInt("dpi", dpi);
        owners.put(s, new OwnerEntry(local, b));
        pick();
    }
    public static void release(Surface s) { if (s != null && owners.remove(s) != null) pick(); }
    private static Bundle current() {
        Bundle car = null, any = null;
        for (OwnerEntry e : owners.values()) { any = e.bundle; if (!e.local) car = e.bundle; }
        return car != null ? car : any;
    }
    private static void pick() {
        boolean hasCar = false;
        for (OwnerEntry e : owners.values()) if (!e.local) { hasCar = true; break; }
        carMap.set(hasCar);
        Bundle f = current();
        if (f == null || f != frame) {
            if (f != null) frame = f;
            else { Bundle empty = new Bundle(); empty.putParcelable("s", null); empty.putInt("w", 0); empty.putInt("h", 0); frame = empty; }
            sendFrame();
        }
        main.removeCallbacks(idleUnbind);
        Shown s = shown.get();
        if (f == null && (s == null || !s.front) && conn != null) main.postDelayed(idleUnbind, 2_000L);
    }
    public static void area(int[] a) { if (a == null && target == 1) cancelActiveDrag(); area = a; }
    private static boolean hit(int[] a, MotionEvent ev) { return a != null && ev.getX() >= a[0] && ev.getX() < a[2] && ev.getY() >= a[1] && ev.getY() < a[3]; }
    private static void sendTouchNow(MotionEvent ev) {
        try { if (remote != null) { Message m = Message.obtain(null, TOUCH); m.obj = ev; remote.send(m); } }
        catch (Exception e) { Log.w(TAG, "send TOUCH failed: " + e.getMessage()); }
        finally { try { ev.recycle(); } catch (Throwable ignored) {} }
    }
    private static void cancelActiveDrag() {
        int was = target;
        target = 0;
        MotionEvent prev = pendingMove.getAndSet(null);
        if (prev != null) { try { prev.recycle(); } catch (Throwable ignored) {} }
        if (was == 1 && remote != null) {
            long now = SystemClock.uptimeMillis();
            MotionEvent c = MotionEvent.obtain(downAt > 0L ? downAt : now, now, MotionEvent.ACTION_CANCEL, lastX, lastY, 0);
            ipc.post(() -> sendTouchNow(c));
        }
        downAt = 0L;
    }
    public static boolean route(View root, MotionEvent ev, int displayId) {
        if (overlayBlocking || tileKeyboardBlocking) { cancelActiveDrag(); return root.dispatchTouchEvent(ev); }
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (target == 1) cancelActiveDrag();
            boolean blocked = interceptHit != null && interceptHit.test(ev.getX(), ev.getY());
            target = blocked ? 0 : CarApps.pick(ev) ? 3 : hit(CarMirror.area, ev) ? 2 : (hit(area, ev) && remote != null) ? 1 : 0;
            if (target == 1) downAt = ev.getDownTime();
        }
        int cur = target;
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) target = 0;
        if (cur == 3) { CarApps.touch(ev); return true; }
        int[] a = cur == 2 ? CarMirror.area : cur == 1 ? area : null;
        if (a == null) { if (cur == 1) cancelActiveDrag(); return root.dispatchTouchEvent(ev); }
        if (cur == 2) CarMirror.touch(ev, a[0], a[1]);
        else touch(ev, a[0], a[1], a[2] - a[0], a[3] - a[1]);
        return true;
    }
    public static void touch(MotionEvent ev, float dx, float dy, float maxW, float maxH) {
        int n = ev.getPointerCount();
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            pp[i] = new MotionEvent.PointerProperties(); ev.getPointerProperties(i, pp[i]); pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords(); ev.getPointerCoords(i, pc[i]);
            pc[i].x -= dx; pc[i].y -= dy;
            if (maxW > 1f) pc[i].x = Math.max(0f, Math.min(maxW, pc[i].x));
            if (maxH > 1f) pc[i].y = Math.max(0f, Math.min(maxH, pc[i].y));
            pc[i].pressure = 1f; pc[i].size = 0.07f;
        }
        MotionEvent copy = MotionEvent.obtain(ev.getDownTime(), ev.getEventTime(), ev.getAction(), n, pp, pc, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        lastX = copy.getX(); lastY = copy.getY();
        if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
            MotionEvent prev = pendingMove.getAndSet(copy);
            if (prev != null) { try { prev.recycle(); } catch (Throwable ignored) {} return; }
            ipc.post(() -> { MotionEvent m = pendingMove.getAndSet(null); if (m != null) sendTouchNow(m); });
            return;
        }
        MotionEvent flushed = pendingMove.getAndSet(null);
        int masked = ev.getActionMasked();
        ipc.post(() -> {
            if (flushed != null) { if (masked == MotionEvent.ACTION_UP) sendTouchNow(flushed); else { try { flushed.recycle(); } catch (Throwable ignored) {} } }
            sendTouchNow(copy);
        });
    }
    public static boolean key(KeyEvent ev, int displayId) {
        Shown s = on(displayId);
        if (s == null) return false;
        if (s.slot != null) return CarApps.key(s.slot, ev);
        if (s.mirror) return (ev.getKeyCode() == KeyEvent.KEYCODE_BACK || ev.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) && (ev.getAction() != KeyEvent.ACTION_UP || CarMirror.back() || true);
        Message m = Message.obtain(null, KEY); m.obj = new KeyEvent(ev); send(m);
        return true;
    }
    public static void sendKeyCode(int keyCode) {
        long now = SystemClock.uptimeMillis();
        Message d = Message.obtain(null, KEY); d.obj = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM); send(d);
        Message u = Message.obtain(null, KEY); u.obj = new KeyEvent(now, now + 12L, KeyEvent.ACTION_UP, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM); send(u);
    }
    public static void sendQuery(String text, boolean submit, boolean autoGo) {
        Bundle b = new Bundle(); b.putString("q", text); b.putBoolean("go", submit); b.putBoolean("autoGo", autoGo);
        pendingQuery = b;
        if (remote != null) { Message m = Message.obtain(null, TEXT); m.setData(new Bundle(b)); send(m); }
    }
    public static void sendConfig(Bundle b) {
        Bundle copy = new Bundle(b);
        Bundle merged = latestConfig != null ? new Bundle(latestConfig) : new Bundle();
        merged.putAll(copy);
        latestConfig = merged;
        if (remote != null) { Message m = Message.obtain(null, CONFIG); m.setData(new Bundle(copy)); send(m); }
    }
    public static void sendText(String text) {
        if (text == null || text.isEmpty()) return;
        ipc.post(() -> {
            KeyEvent[] evs = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray());
            if (evs != null) for (KeyEvent ev : evs) { try { if (remote != null) { Message m = Message.obtain(null, KEY); m.obj = new KeyEvent(ev); remote.send(m); } } catch (Throwable ignored) {} }
        });
    }
    public static void sendLocation(Location loc) {
        Location copy = new Location(loc);
        latestLoc = copy;
        long now = SystemClock.uptimeMillis();
        if (now - lastLocSentMs < 350L) return;
        lastLocSentMs = now;
        if (remote != null) { Message m = Message.obtain(null, LOCATION); m.obj = copy; send(m); }
    }
    private static void sendFrame() { if (frame != null) { Message m = Message.obtain(null, SURFACE); m.setData(new Bundle(frame)); send(m); } }
    private static void send(Message m) { ipc.post(() -> { try { if (remote != null) remote.send(m); } catch (Throwable t) { Log.w(TAG, "send " + m.what + " failed: " + t.getMessage()); } }); }
    private static boolean bind(Context app, String pkg) {
        unbind();
        ServiceConnection c = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder service) {
                remote = new Messenger(service);
                try { Message hello = Message.obtain(null, HELLO); hello.replyTo = inbox; remote.send(hello); } catch (Throwable ignored) {}
                Bundle cur = current();
                if (cur != null) frame = cur;
                sendFrame();
                if (latestConfig != null) { Message m = Message.obtain(null, CONFIG); m.setData(new Bundle(latestConfig)); send(m); }
                if (latestLoc != null) { Message m = Message.obtain(null, LOCATION); m.obj = new Location(latestLoc); send(m); }
                if (pendingQuery != null) { Message m = Message.obtain(null, TEXT); m.setData(new Bundle(pendingQuery)); send(m); pendingQuery = null; }
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                remote = null;
                main.post(() -> { Shown s = shown.get(); if (s == null || !s.mirror) shown.set(null); cancelActiveDrag(); });
            }
            @Override public void onBindingDied(ComponentName name) {
                Log.w(TAG, "binding died " + pkg);
                ServiceConnection self = this;
                main.post(() -> { if (conn == self) { Shown s = shown.get(); if (!owners.isEmpty() || (s != null && s.front)) reattach(app, pkg); else unbind(); } });
            }
            @Override public void onNullBinding(ComponentName name) { Log.w(TAG, "null binding " + pkg); }
        };
        boolean ok = false;
        try { ok = app.bindService(new Intent(ACTION).setPackage(pkg), c, Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT | Context.BIND_INCLUDE_CAPABILITIES); } catch (Throwable t) { Log.w(TAG, "bind " + pkg + " failed: " + t.getMessage()); }
        if (ok) { conn = c; bound = app; } else Log.w(TAG, "bind " + pkg + " refused");
        return ok;
    }
    private static void unbind() {
        main.removeCallbacks(idleUnbind);
        if (conn != null && bound != null) { try { bound.unbindService(conn); } catch (Throwable ignored) {} }
        conn = null; bound = null; remote = null; frame = null;
    }
}
