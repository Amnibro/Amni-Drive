package com.amni.drive.shell;
import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.AttributionSource;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
@SuppressLint({"PrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi"})
public final class ShellAngel {
    public static final int PORT = 37717;
    public static final String[] LOOPBACKS = { "127.0.0.1", "::1" };
    public static final int VERSION = 20;
    public static final int MIN_COMPAT = 7;
    public static final int START = 1, TOUCH = 2, KEY = 3, KEEP = 5, HELLO = 6, TASKS = 7, DISPLAY = 8, INTENT = 10, DIAG = 11, AUTH = 12, TEXT = 13, KEY_META = 14, MULTI_TOUCH = 15, DISPLAY_SECURE = 17;
    private static final String AUTHORITY = "com.amni.drive.tile";
    private static final String DRM_AUTHORITY = "com.amni.drive.drm.tile";
    private static final String SHELL = "com.android.shell";
    private static final int FLAG_PUBLIC = 1, FLAG_PRESENTATION = 2, FLAG_SECURE = 4, FLAG_OWN_CONTENT_ONLY = 8, FLAG_SUPPORTS_TOUCH = 64, FLAG_ROTATES_WITH_CONTENT = 128, FLAG_DESTROY_CONTENT_ON_REMOVAL = 256, FLAG_TRUSTED = 1024, FLAG_OWN_DISPLAY_GROUP = 2048, FLAG_ALWAYS_UNLOCKED = 4096, FLAG_TOUCH_FEEDBACK_DISABLED = 8192, FLAG_OWN_FOCUS = 16384, FLAG_DEVICE_DISPLAY_GROUP = 32768, FLAG_ALLOWS_CONTENT_MODE_SWITCH = 131072;
    private static final File LOG_FILE = new File("/data/local/tmp/amni_angel.log");
    private static volatile String lastErr = "";
    private static volatile int lastTier = -1;
    private static final HashMap<String, VirtualDisplay> displays = new HashMap<>();
    private static final HashMap<String, Boolean> displaySecure = new HashMap<>();
    private static volatile Context cachedCtx;
    private static volatile Object injectTarget;
    private static volatile Method injectMethod;
    private static volatile Method setDisplayMethod;
    private static final HashMap<String, Integer> keep = new HashMap<>();
    private static final HashMap<Integer, Long> lastUnDeskMs = new HashMap<>();
    private static volatile boolean keeperUp;
    private static final HashMap<String, String> cachedTokens = new HashMap<>();
    private static volatile Object cachedAtm;
    private static volatile boolean atmResolved;
    private static void logReset() { try (FileOutputStream fos = new FileOutputStream(LOG_FILE, false)) { fos.write(new byte[0]); } catch (Throwable ignored) {} }
    private static void log(String m) {
        System.err.println(m);
        try { Log.i("Amni.Angel", m); } catch (Throwable ignored) {}
        try (FileOutputStream fos = new FileOutputStream(LOG_FILE, true)) { fos.write((System.currentTimeMillis() + " " + m + "\n").getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
    }
    private static void err(String m) { lastErr = m.length() > 180 ? m.substring(0, 180) : m; log("ERR: " + m); }
    private static String rootCause(Throwable t) {
        Throwable cur = t;
        while ((cur instanceof InvocationTargetException || cur instanceof ExceptionInInitializerError) && cur.getCause() != null) cur = cur.getCause();
        StackTraceElement[] st = cur.getStackTrace();
        return cur + (st.length > 0 ? " at " + st[0] : "");
    }
    private static synchronized Context fakeContext() throws Exception {
        if (cachedCtx != null) return cachedCtx;
        if (Looper.getMainLooper() == null) { try { Looper.prepareMainLooper(); } catch (Throwable ignored) {} }
        Class<?> cls = Class.forName("android.app.ActivityThread");
        Object at = null;
        try { at = cls.getMethod("systemMain").invoke(null); } catch (Throwable ignored) {}
        if (at == null) {
            Constructor<?> c = cls.getDeclaredConstructor();
            c.setAccessible(true);
            at = c.newInstance();
            Field cur = cls.getDeclaredField("sCurrentActivityThread");
            cur.setAccessible(true);
            cur.set(null, at);
            try { Field st = cls.getDeclaredField("mSystemThread"); st.setAccessible(true); st.setBoolean(at, true); } catch (Throwable ignored) {}
        }
        try {
            Field ccF = cls.getDeclaredField("mConfigurationController");
            ccF.setAccessible(true);
            if (ccF.get(at) == null) {
                Constructor<?> ccC = Class.forName("android.app.ConfigurationController").getDeclaredConstructor(Class.forName("android.app.ActivityThreadInternal"));
                ccC.setAccessible(true);
                ccF.set(at, ccC.newInstance(at));
            }
        } catch (Throwable ignored) {}
        try {
            Field baF = cls.getDeclaredField("mBoundApplication");
            baF.setAccessible(true);
            if (baF.get(at) == null) {
                Class<?> bindCls = Class.forName("android.app.ActivityThread$AppBindData");
                Constructor<?> bc = bindCls.getDeclaredConstructor();
                bc.setAccessible(true);
                Object bind = bc.newInstance();
                ApplicationInfo ai = new ApplicationInfo();
                ai.packageName = SHELL;
                Field aiF = bindCls.getDeclaredField("appInfo");
                aiF.setAccessible(true);
                aiF.set(bind, ai);
                baF.set(at, bind);
            }
        } catch (Throwable ignored) {}
        Context sys = (Context) cls.getDeclaredMethod("getSystemContext").invoke(at);
        cachedCtx = new ContextWrapper(sys) {
            @Override public String getPackageName() { return SHELL; }
            @Override public String getOpPackageName() { return SHELL; }
            @Override public AttributionSource getAttributionSource() { return new AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build(); }
            @Override public int getDeviceId() { return 0; }
            @Override public Context createPackageContext(String packageName, int flags) { return this; }
            @Override public Context getApplicationContext() { return this; }
        };
        return cachedCtx;
    }
    private static Object atm() {
        if (!atmResolved) {
            atmResolved = true;
            try { cachedAtm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null); } catch (Throwable ignored) {}
        }
        return cachedAtm;
    }
    private static void ensureInput() throws Exception {
        if (injectMethod != null && setDisplayMethod != null) return;
        setDisplayMethod = InputEvent.class.getMethod("setDisplayId", int.class);
        try {
            Class<?> c = Class.forName("android.hardware.input.InputManagerGlobal");
            injectTarget = c.getMethod("getInstance").invoke(null);
            injectMethod = c.getMethod("injectInputEvent", InputEvent.class, int.class);
            return;
        } catch (Throwable ignored) {}
        try {
            Class<?> c = Class.forName("android.hardware.input.InputManager");
            injectTarget = c.getMethod("getInstance").invoke(null);
            injectMethod = c.getMethod("injectInputEvent", InputEvent.class, int.class);
            return;
        } catch (Throwable ignored) {}
        Object im = fakeContext().getSystemService(Context.INPUT_SERVICE);
        injectTarget = im;
        injectMethod = im.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
    }
    private static void sendInput(InputEvent ev, int display) {
        try { ensureInput(); setDisplayMethod.invoke(ev, display); injectMethod.invoke(injectTarget, ev, 0); } catch (Throwable t) { err("inject disp=" + display + ": " + rootCause(t)); }
    }
    private static void lockDisplayOrientation(Object wm, int id) {
        boolean ignSet = false, fixSet = false, rotSet = false;
        if (wm != null) {
            try { wm.getClass().getMethod("setIgnoreOrientationRequest", int.class, boolean.class).invoke(wm, id, true); ignSet = true; } catch (Throwable ignored) {}
            try { wm.getClass().getMethod("setFixedToUserRotation", int.class, int.class).invoke(wm, id, 2); fixSet = true; } catch (Throwable ignored) {}
            try { wm.getClass().getMethod("freezeDisplayRotation", int.class, int.class).invoke(wm, id, 0); rotSet = true; } catch (Throwable ignored) {}
        }
        if (!ignSet) sh("cmd", "window", "set-ignore-orientation-request", "-d", String.valueOf(id), "true");
        if (!fixSet) sh("cmd", "window", "fixed-to-user-rotation", "-d", String.valueOf(id), "enabled");
        if (!rotSet) sh("cmd", "window", "user-rotation", "-d", String.valueOf(id), "lock", "0");
        log("display " + id + " rotLock ign=" + ignSet + " fix=" + fixSet + " rot=" + rotSet);
    }
    private static Object windowManager() {
        try {
            IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "window");
            return Class.forName("android.view.IWindowManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
        } catch (Throwable ignored) { return null; }
    }
    private static void configureDisplay(int id) {
        Object wm = windowManager();
        try {
            if (wm != null) {
                try { wm.getClass().getMethod("setShouldShowSystemDecors", int.class, boolean.class).invoke(wm, id, false); } catch (Throwable ignored) {}
                boolean fullSet = false;
                try { wm.getClass().getMethod("setWindowingMode", int.class, int.class).invoke(wm, id, 1); fullSet = true; } catch (Throwable ignored) {}
                if (!fullSet) sh("cmd", "window", "set-display-windowing-mode", "-d", String.valueOf(id), "1");
                try { wm.getClass().getMethod("setDisplayImePolicy", int.class, int.class).invoke(wm, id, 2); } catch (Throwable ignored) {}
            } else {
                sh("cmd", "window", "set-display-windowing-mode", "-d", String.valueOf(id), "1");
            }
            lockDisplayOrientation(wm, id);
            log("display " + id + " configured fullscreen+noDecors+noIme+rotLock");
        } catch (Throwable t) {
            sh("cmd", "window", "set-display-windowing-mode", "-d", String.valueOf(id), "1");
            lockDisplayOrientation(wm, id);
            log("display " + id + " cfg fallback: " + rootCause(t));
        }
    }
    private static Bundle callProviderAt(String auth, String method, String arg, String[] errOut) {
        try {
            Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
            Binder token = new Binder();
            Object holder = am.getClass().getMethod("getContentProviderExternal", String.class, int.class, IBinder.class, String.class).invoke(am, auth, 0, token, "amni-angel");
            if (holder == null) return null;
            try {
                Object prov = holder.getClass().getField("provider").get(holder);
                Bundle b = null;
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        AttributionSource attr = new AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build();
                        b = (Bundle) prov.getClass().getMethod("call", AttributionSource.class, String.class, String.class, String.class, Bundle.class).invoke(prov, attr, auth, method, arg, null);
                    } catch (Throwable t) { if (errOut != null) errOut[0] = rootCause(t); }
                }
                if (b == null) {
                    try { b = (Bundle) prov.getClass().getMethod("call", String.class, String.class, String.class, String.class, Bundle.class).invoke(prov, SHELL, auth, method, arg, null); } catch (Throwable t) { if (errOut != null) errOut[0] = rootCause(t); }
                }
                return b;
            } finally {
                try { am.getClass().getMethod("removeContentProviderExternalAsUser", String.class, IBinder.class, int.class).invoke(am, auth, token, 0); } catch (Throwable ignored) {}
            }
        } catch (Throwable t) { if (errOut != null) errOut[0] = rootCause(t); return null; }
    }
    private static String fetchAuthToken(String auth) {
        Bundle b = callProviderAt(auth, "auth", "", null);
        String tok = b != null ? b.getString("token") : null;
        return tok != null && tok.length() >= 32 ? tok : null;
    }
    @SuppressWarnings("deprecation")
    private static Surface fetchSurface(String name, String prefAuth) {
        String first = DRM_AUTHORITY.equals(prefAuth) ? DRM_AUTHORITY : AUTHORITY;
        String second = DRM_AUTHORITY.equals(first) ? AUTHORITY : DRM_AUTHORITY;
        String[] errRef = new String[1];
        for (String auth : new String[] { first, second }) {
            Bundle b = callProviderAt(auth, "surface", name, errRef);
            if (b != null) {
                b.setClassLoader(Surface.class.getClassLoader());
                Surface s = b.getParcelable("surface");
                if (s != null) return s;
            }
        }
        if (errRef[0] != null) err("surface " + name + ": " + errRef[0]);
        return null;
    }
    public static int flagTierForSdk(int sdk, int tier) {
        int pubBase = FLAG_PUBLIC | FLAG_PRESENTATION | FLAG_OWN_CONTENT_ONLY | FLAG_SUPPORTS_TOUCH | FLAG_ROTATES_WITH_CONTENT | FLAG_DESTROY_CONTENT_ON_REMOVAL;
        int api33Ext = FLAG_TRUSTED | FLAG_OWN_DISPLAY_GROUP | FLAG_ALWAYS_UNLOCKED | FLAG_TOUCH_FEEDBACK_DISABLED;
        int api34Ext = FLAG_OWN_FOCUS | FLAG_DEVICE_DISPLAY_GROUP;
        return tier == 0 ? (sdk >= 37 ? (pubBase | api33Ext | FLAG_OWN_FOCUS) : sdk >= 34 ? (pubBase | api33Ext | api34Ext) : sdk >= 33 ? (pubBase | api33Ext) : pubBase)
            : tier == 1 ? (sdk >= 34 ? (pubBase | api33Ext | api34Ext) : sdk >= 33 ? (pubBase | FLAG_TRUSTED | FLAG_OWN_DISPLAY_GROUP | FLAG_TOUCH_FEEDBACK_DISABLED) : pubBase)
            : tier == 2 ? (sdk >= 33 ? (pubBase | FLAG_TRUSTED | FLAG_OWN_DISPLAY_GROUP | FLAG_TOUCH_FEEDBACK_DISABLED) : (pubBase | FLAG_TOUCH_FEEDBACK_DISABLED))
            : tier == 3 ? (pubBase | FLAG_TOUCH_FEEDBACK_DISABLED)
            : tier == 4 ? (FLAG_PUBLIC | FLAG_PRESENTATION | FLAG_OWN_CONTENT_ONLY | FLAG_SUPPORTS_TOUCH | FLAG_DESTROY_CONTENT_ON_REMOVAL)
            : tier == 5 ? (FLAG_PUBLIC | FLAG_PRESENTATION | FLAG_OWN_CONTENT_ONLY) : -1;
    }
    private static VirtualDisplay createDisplayWithConfig(DisplayManager dm, String title, int w, int h, int dpi, Surface surf, int flags) {
        if (Build.VERSION.SDK_INT < 34) return null;
        try {
            Class<?> cfgCls = Class.forName("android.hardware.display.VirtualDisplayConfig");
            Class<?> bldCls = Class.forName("android.hardware.display.VirtualDisplayConfig$Builder");
            Object bld = bldCls.getConstructor(String.class, int.class, int.class, int.class).newInstance(title, w, h, dpi);
            bldCls.getMethod("setFlags", int.class).invoke(bld, flags);
            bldCls.getMethod("setSurface", Surface.class).invoke(bld, surf);
            Object cfg = bldCls.getMethod("build").invoke(bld);
            return (VirtualDisplay) DisplayManager.class.getMethod("createVirtualDisplay", cfgCls).invoke(dm, cfg);
        } catch (Throwable ignored) { return null; }
    }
    private static VirtualDisplay tryCreateDisplay(DisplayManager dm, String name, int w, int h, int dpi, Surface surf, int flags, int tier, Throwable[] lastEx) {
        String title = "AmniDriveTile-" + name;
        try {
            VirtualDisplay vd = dm.createVirtualDisplay(title, w, h, dpi, surf, flags);
            if (vd == null) vd = createDisplayWithConfig(dm, title, w, h, dpi, surf, flags);
            if (vd != null) return vd;
        } catch (Throwable t) {
            lastEx[0] = t;
            VirtualDisplay cfgVd = createDisplayWithConfig(dm, title, w, h, dpi, surf, flags);
            if (cfgVd != null) return cfgVd;
            log("display " + name + " tier " + tier + " flags=" + flags + " failed: " + rootCause(t));
        }
        return null;
    }
    private static synchronized String activeSummary() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, VirtualDisplay> e : displays.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue().getDisplay().getDisplayId());
        }
        return sb.toString();
    }
    private static synchronized int setDisplay(String name, int w, int h, int dpi, String prefAuth, boolean wantSecure, boolean[] gotSecure) {
        if (gotSecure != null && gotSecure.length > 0) gotSecure[0] = false;
        try {
            VirtualDisplay existing = displays.get(name);
            if (w <= 0 || h <= 0) {
                if (existing != null) { try { existing.setSurface(null); } catch (Throwable ignored) {} return existing.getDisplay().getDisplayId(); }
                return -1;
            }
            Surface surf = fetchSurface(name, prefAuth);
            if (surf == null) { err("no surface for " + name); return -1; }
            boolean exSec = Boolean.TRUE.equals(displaySecure.get(name));
            if (existing != null) {
                if (!wantSecure || exSec) {
                    try {
                        if (existing.getDisplay() != null && existing.getDisplay().isValid()) {
                            existing.resize(w, h, dpi);
                            existing.setSurface(surf);
                            int exId = existing.getDisplay().getDisplayId();
                            lockDisplayOrientation(windowManager(), exId);
                            if (gotSecure != null && gotSecure.length > 0) gotSecure[0] = exSec;
                            return exId;
                        }
                    } catch (Throwable ignored) {}
                }
                try { existing.release(); } catch (Throwable ignored) {}
                displays.remove(name);
                displaySecure.remove(name);
            }
            Constructor<DisplayManager> dmc = DisplayManager.class.getDeclaredConstructor(Context.class);
            dmc.setAccessible(true);
            DisplayManager dm = dmc.newInstance(fakeContext());
            Throwable[] lastEx = new Throwable[1];
            int sdk = Build.VERSION.SDK_INT;
            if (wantSecure) {
                int secFlags = flagTierForSdk(sdk, 0) | FLAG_SECURE;
                VirtualDisplay svd = tryCreateDisplay(dm, name, w, h, dpi, surf, secFlags, 0, lastEx);
                if (svd != null) {
                    displays.put(name, svd);
                    displaySecure.put(name, true);
                    lastTier = 0;
                    lastErr = "";
                    int sid = svd.getDisplay().getDisplayId();
                    log("display " + sid + " SECURE for " + name + " " + w + "x" + h + "@" + dpi + " flags=" + secFlags);
                    configureDisplay(sid);
                    if (gotSecure != null && gotSecure.length > 0) gotSecure[0] = true;
                    return sid;
                }
                log("display " + name + " FLAG_SECURE unavailable; falling back to standard tiers");
            }
            for (int tier = 0; tier <= 5; tier++) {
                int flags = flagTierForSdk(sdk, tier);
                if (flags < 0) break;
                VirtualDisplay vd = tryCreateDisplay(dm, name, w, h, dpi, surf, flags, tier, lastEx);
                if (vd != null) {
                    displays.put(name, vd);
                    displaySecure.put(name, false);
                    lastTier = tier;
                    lastErr = "";
                    log("display " + vd.getDisplay().getDisplayId() + " for " + name + " " + w + "x" + h + "@" + dpi + " tier=" + tier + " flags=" + flags);
                    configureDisplay(vd.getDisplay().getDisplayId());
                    return vd.getDisplay().getDisplayId();
                }
            }
            err("display " + name + " all tiers failed: " + (lastEx[0] != null ? rootCause(lastEx[0]) : "null"));
            return -1;
        } catch (Throwable t) { err("display " + name + ": " + rootCause(t)); return -1; }
    }
    private static String sh(String... cmd) {
        try {
            java.lang.Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            p.waitFor();
            return sb.toString();
        } catch (Throwable t) { return t.toString(); }
    }
    private static boolean tokenMatches(String got, String[] matchedAuth) {
        if (got == null || got.length() < 32) return false;
        byte[] gb = got.getBytes(StandardCharsets.UTF_8);
        synchronized (cachedTokens) {
            for (Map.Entry<String, String> e : cachedTokens.entrySet()) {
                if (e.getValue() != null && MessageDigest.isEqual(gb, e.getValue().getBytes(StandardCharsets.UTF_8))) {
                    if (matchedAuth != null) matchedAuth[0] = e.getKey();
                    return true;
                }
            }
        }
        for (String auth : new String[] { AUTHORITY, DRM_AUTHORITY }) {
            String fresh = fetchAuthToken(auth);
            if (fresh != null) {
                synchronized (cachedTokens) { cachedTokens.put(auth, fresh); }
                if (MessageDigest.isEqual(gb, fresh.getBytes(StandardCharsets.UTF_8))) {
                    if (matchedAuth != null) matchedAuth[0] = auth;
                    return true;
                }
            }
        }
        return false;
    }
    private static List<String> taskPkgs(Object task) {
        List<String> out = new ArrayList<>(4);
        String[] fields = { "topActivity", "baseActivity", "origActivity", "realActivity" };
        for (String fn : fields) {
            try {
                Object v = task.getClass().getField(fn).get(task);
                if (v instanceof ComponentName) {
                    String pn = ((ComponentName) v).getPackageName();
                    if (!out.contains(pn)) out.add(pn);
                }
            } catch (Throwable ignored) {}
        }
        try {
            Object cn = task.getClass().getField("childTaskNames").get(task);
            if (cn instanceof String[]) {
                for (String s : (String[]) cn) {
                    if (s == null || s.isEmpty()) continue;
                    int sl = s.indexOf('/');
                    String pn = sl >= 0 ? s.substring(0, sl) : s;
                    if (!pn.isEmpty() && !out.contains(pn)) out.add(pn);
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }
    private static boolean moveTaskIdToDisplay(Object svc, int tid, int want, String pkg) {
        String e1 = null;
        try { svc.getClass().getMethod("moveRootTaskToDisplay", int.class, int.class).invoke(svc, tid, want); return true; } catch (Throwable t) { e1 = rootCause(t); }
        try {
            Bundle opts = ActivityOptions.makeBasic().setLaunchDisplayId(want).toBundle();
            svc.getClass().getMethod("startActivityFromRecents", int.class, Bundle.class).invoke(svc, tid, opts);
            return true;
        } catch (Throwable t) {
            log("moveTask " + tid + " (" + pkg + ")->" + want + " failed: " + e1 + " | recents: " + rootCause(t));
            return false;
        }
    }
    private static boolean isPkgOnDisplay(Object svc, String pkg, int want) {
        try {
            @SuppressWarnings("unchecked") List<Object> tasks = (List<Object>) svc.getClass().getMethod("getAllRootTaskInfos").invoke(svc);
            for (Object t : tasks) {
                int disp = -1;
                try { disp = t.getClass().getField("displayId").getInt(t); } catch (Throwable ignored) {}
                if (disp == want && taskPkgs(t).contains(pkg)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
    private static int taskWindowingMode(Object task) {
        try {
            Object cfg = task.getClass().getField("configuration").get(task);
            if (cfg != null) {
                Object wc = cfg.getClass().getField("windowConfiguration").get(cfg);
                if (wc != null) return (Integer) wc.getClass().getMethod("getWindowingMode").invoke(wc);
            }
        } catch (Throwable ignored) {}
        return 0;
    }
    private static int childTaskIdForPkg(Object task, String pkg) {
        try {
            Object cids = task.getClass().getField("childTaskIds").get(task);
            Object cnames = task.getClass().getField("childTaskNames").get(task);
            if (cids instanceof int[] && cnames instanceof String[]) {
                int[] ids = (int[]) cids;
                String[] names = (String[]) cnames;
                for (int i = 0; i < Math.min(ids.length, names.length); i++) {
                    if (names[i] != null && (names[i].equals(pkg) || names[i].startsWith(pkg + "/"))) return ids[i];
                }
            }
        } catch (Throwable ignored) {}
        return -1;
    }
    private static void ensureFullscreenTask(Object svc, Object rootTask, int rootTid, String pkg, int want) {
        int childTid = childTaskIdForPkg(rootTask, pkg);
        int targetTid = childTid >= 0 ? childTid : rootTid;
        if (targetTid < 0) return;
        boolean nestedInDesk = childTid >= 0 && childTid != rootTid;
        boolean freeform = taskWindowingMode(rootTask) == 5;
        if (!nestedInDesk && !freeform) return;
        long now = SystemClock.uptimeMillis();
        synchronized (lastUnDeskMs) {
            Long prev = lastUnDeskMs.get(targetTid);
            if (prev != null && now - prev < 1200L) return;
            lastUnDeskMs.put(targetTid, now);
        }
        sh("wm", "shell", "desktopmode", "moveTaskOutOfDesk", String.valueOf(targetTid));
        try { svc.getClass().getMethod("setTaskWindowingMode", int.class, int.class).invoke(svc, targetTid, 1); } catch (Throwable ignored) {}
        log("fullscreened task " + targetTid + " (" + pkg + ") on display " + want + " desk=" + nestedInDesk + " ff=" + freeform);
    }
    private static boolean movePkgToDisplay(String pkg, int want) {
        if (pkg == null || pkg.trim().isEmpty() || want < 0) return false;
        Object svc = atm();
        if (svc == null) return false;
        try {
            @SuppressWarnings("unchecked") List<Object> tasks = (List<Object>) svc.getClass().getMethod("getAllRootTaskInfos").invoke(svc);
            boolean onWant = false, attempted = false;
            for (Object t : tasks) {
                int disp = -1, tid = -1;
                try { disp = t.getClass().getField("displayId").getInt(t); } catch (Throwable ignored) {}
                try { tid = t.getClass().getField("taskId").getInt(t); } catch (Throwable ignored) {}
                if (tid >= 0 && taskPkgs(t).contains(pkg)) {
                    if (disp == want) { onWant = true; ensureFullscreenTask(svc, t, tid, pkg, want); focus(want); }
                    else {
                        attempted = true;
                        int childTid = childTaskIdForPkg(t, pkg);
                        boolean ok = moveTaskIdToDisplay(svc, tid, want, pkg);
                        if (!ok && childTid >= 0 && childTid != tid) ok = moveTaskIdToDisplay(svc, childTid, want, pkg);
                        if (ok) { log("moved task " + tid + " (" + pkg + ") -> display " + want); ensureFullscreenTask(svc, t, tid, pkg, want); }
                        focus(want);
                    }
                }
            }
            return onWant || (attempted && isPkgOnDisplay(svc, pkg, want));
        } catch (Throwable t) { log("move " + pkg + "->" + want + ": " + rootCause(t)); return false; }
    }
    private static String amStartComp(int disp, String comp, String flagsHex) {
        String res = sh("am", "start", "--user", "0", "--display", String.valueOf(disp), "--windowingMode", "1", "-n", comp, "-f", flagsHex);
        String low = res.toLowerCase();
        return (low.contains("error") || low.contains("exception") || low.contains("unknown option"))
            ? sh("am", "start", "--user", "0", "--display", String.valueOf(disp), "-n", comp, "-f", flagsHex) : res;
    }
    private static String launchComp(int disp, String comp) {
        int sl = comp.indexOf('/');
        String pkg = sl >= 0 ? comp.substring(0, sl) : comp;
        movePkgToDisplay(pkg, disp);
        String res = amStartComp(disp, comp, "0x10200000");
        boolean onDisp = movePkgToDisplay(pkg, disp);
        if (!onDisp) {
            try { Thread.sleep(180L); } catch (InterruptedException ignored) {}
            onDisp = movePkgToDisplay(pkg, disp);
        }
        if (!onDisp) {
            String retry = amStartComp(disp, comp, "0x18000000");
            if (!retry.trim().isEmpty()) res = retry;
            try { Thread.sleep(180L); } catch (InterruptedException ignored) {}
            onDisp = movePkgToDisplay(pkg, disp);
        }
        focus(disp);
        return (onDisp ? "OK " : "NO_TASK ") + res;
    }
    private static String launchIntent(int disp, String act, String uri, String pkg) {
        if (!pkg.isEmpty()) movePkgToDisplay(pkg, disp);
        String res = sh(buildIntentCmd(disp, act, uri, pkg, true));
        String low = res.toLowerCase();
        if (low.contains("error") || low.contains("exception") || low.contains("unknown option")) res = sh(buildIntentCmd(disp, act, uri, pkg, false));
        if (!pkg.isEmpty() && !movePkgToDisplay(pkg, disp)) {
            try { Thread.sleep(180L); } catch (InterruptedException ignored) {}
            movePkgToDisplay(pkg, disp);
        }
        focus(disp);
        return res;
    }
    private static String[] buildIntentCmd(int disp, String act, String uri, String pkg, boolean winMode) {
        List<String> cmd = new ArrayList<>();
        cmd.add("am"); cmd.add("start"); cmd.add("--user"); cmd.add("0"); cmd.add("--display"); cmd.add(String.valueOf(disp));
        if (winMode) { cmd.add("--windowingMode"); cmd.add("1"); }
        cmd.add("-a"); cmd.add(act); cmd.add("-f"); cmd.add("0x14000000");
        if (!uri.isEmpty()) { cmd.add("-d"); cmd.add(uri); }
        if (!pkg.isEmpty()) { cmd.add("-p"); cmd.add(pkg); }
        return cmd.toArray(new String[0]);
    }
    private static String tailStr(String s, int n) { return s.length() <= n ? s : s.substring(s.length() - n); }
    private static void handleOp(int op, DataInputStream din, DataOutputStream dout, long[] downAtRef, String prefAuth) throws Exception {
        switch (op) {
            case START: {
                int disp = din.readInt();
                String comp = din.readUTF();
                din.readBoolean();
                String res = launchComp(disp, comp);
                log("start " + comp + " on " + disp + ": " + tailStr(res.trim(), 150));
                synchronized (dout) { dout.writeUTF(tailStr(res, 300)); dout.flush(); }
                break;
            }
            case TOUCH: {
                int disp = din.readInt(), act = din.readInt();
                float x = din.readFloat(), y = din.readFloat();
                long now = SystemClock.uptimeMillis();
                if (act == MotionEvent.ACTION_DOWN) { downAtRef[0] = now; focus(disp); }
                long t0 = downAtRef[0] > 0L ? downAtRef[0] : now;
                MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
                pp.id = 0; pp.toolType = MotionEvent.TOOL_TYPE_FINGER;
                MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
                pc.x = x; pc.y = y; pc.pressure = (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) ? 0f : 1f; pc.size = 0.07f;
                MotionEvent ev = MotionEvent.obtain(t0, now, act, 1, new MotionEvent.PointerProperties[] { pp }, new MotionEvent.PointerCoords[] { pc }, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
                sendInput(ev, disp);
                ev.recycle();
                break;
            }
            case KEY: {
                int disp = din.readInt(), code = din.readInt(), act = din.readInt();
                if (act == KeyEvent.ACTION_DOWN) focus(disp);
                long now = SystemClock.uptimeMillis();
                sendInput(new KeyEvent(now, now, act, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD), disp);
                break;
            }
            case KEY_META: {
                int disp = din.readInt(), code = din.readInt(), act = din.readInt(), meta = din.readInt();
                if (act == KeyEvent.ACTION_DOWN) focus(disp);
                long now = SystemClock.uptimeMillis();
                sendInput(new KeyEvent(now, now, act, code, 0, meta, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD), disp);
                break;
            }
            case TEXT: {
                int disp = din.readInt();
                String text = din.readUTF();
                focus(disp);
                if (text != null && !text.isEmpty()) {
                    KeyEvent[] evs = android.view.KeyCharacterMap.load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray());
                    if (evs != null) {
                        for (KeyEvent e : evs) {
                            long now = SystemClock.uptimeMillis();
                            sendInput(new KeyEvent(now, now, e.getAction(), e.getKeyCode(), 0, e.getMetaState(), -1, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD), disp);
                        }
                    }
                }
                break;
            }
            case KEEP: {
                int disp = din.readInt();
                String pkg = din.readUTF();
                synchronized (keep) {
                    keep.entrySet().removeIf(e -> e.getValue() == disp);
                    if (!pkg.isEmpty()) keep.put(pkg, disp);
                }
                log("keep '" + pkg + "' on " + disp);
                keeper();
                break;
            }
            case HELLO: synchronized (dout) { dout.writeInt(VERSION); dout.flush(); } break;
            case TASKS: { int n = tasksOn(din.readInt()); synchronized (dout) { dout.writeInt(n); dout.flush(); } break; }
            case MULTI_TOUCH: {
                int disp = din.readInt(), rawAct = din.readInt(), count = Math.max(1, Math.min(10, din.readInt()));
                int masked = rawAct & MotionEvent.ACTION_MASK;
                long now = SystemClock.uptimeMillis();
                if (masked == MotionEvent.ACTION_DOWN) { downAtRef[0] = now; focus(disp); }
                long t0 = downAtRef[0] > 0L ? downAtRef[0] : now;
                MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
                MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
                for (int i = 0; i < count; i++) {
                    int pid = din.readInt();
                    float px = din.readFloat(), py = din.readFloat();
                    props[i] = new MotionEvent.PointerProperties();
                    props[i].id = pid;
                    props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
                    coords[i] = new MotionEvent.PointerCoords();
                    coords[i].x = px;
                    coords[i].y = py;
                    coords[i].pressure = (masked == MotionEvent.ACTION_UP || masked == MotionEvent.ACTION_CANCEL) ? 0f : 1f;
                    coords[i].size = 0.07f;
                }
                MotionEvent ev = MotionEvent.obtain(t0, now, rawAct, count, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
                sendInput(ev, disp);
                ev.recycle();
                break;
            }
            case DISPLAY: { int id = setDisplay(din.readUTF(), din.readInt(), din.readInt(), din.readInt(), prefAuth, false, null); synchronized (dout) { dout.writeInt(id); dout.flush(); } break; }
            case DISPLAY_SECURE: {
                boolean[] gotSec = new boolean[1];
                int id = setDisplay(din.readUTF(), din.readInt(), din.readInt(), din.readInt(), prefAuth, din.readBoolean(), gotSec);
                synchronized (dout) { dout.writeInt(id); dout.writeBoolean(gotSec[0]); dout.flush(); }
                break;
            }
            case INTENT: {
                int disp = din.readInt();
                String act = din.readUTF(), uri = din.readUTF(), pkg = din.readUTF();
                String res = launchIntent(disp, act, uri, pkg);
                log("intent " + act + " " + uri + " (" + pkg + ") on " + disp + ": " + tailStr(res.trim(), 150));
                synchronized (dout) { dout.writeUTF(tailStr(res, 300)); dout.flush(); }
                break;
            }
            case DIAG: {
                String summary = "v" + VERSION + " tier=" + lastTier + " disp=[" + activeSummary() + "]" + (!lastErr.isEmpty() ? " err=" + lastErr : "");
                if (summary.length() > 300) summary = summary.substring(0, 300);
                synchronized (dout) { dout.writeUTF(summary); dout.flush(); }
                break;
            }
        }
    }
    private static void serve(Socket s, InputStream ins, OutputStream outs) {
        DataInputStream din = new DataInputStream(new BufferedInputStream(ins, 8192));
        DataOutputStream dout = new DataOutputStream(outs);
        long[] downAtRef = new long[1];
        String[] authRef = { AUTHORITY };
        try {
            boolean authed = false;
            while (true) {
                int op = din.readInt();
                if (op == AUTH) {
                    String tok = din.readUTF();
                    boolean ok = tokenMatches(tok, authRef);
                    synchronized (dout) { dout.writeInt(ok ? 1 : 0); dout.flush(); }
                    if (!ok) { log("refused invalid token"); break; }
                    authed = true;
                    continue;
                }
                if (!authed) { log("refused unauthenticated op=" + op); break; }
                handleOp(op, din, dout, downAtRef, authRef[0]);
            }
        } catch (Throwable ignored) {}
        try { s.close(); } catch (Throwable ignored) {}
    }
    private static void keeper() {
        if (keeperUp) return;
        keeperUp = true;
        Thread th = new Thread(() -> {
            while (true) {
                HashMap<String, Integer> snap;
                synchronized (keep) { snap = new HashMap<>(keep); }
                if (!snap.isEmpty()) {
                    try {
                        Object svc = atm();
                        if (svc != null) {
                            @SuppressWarnings("unchecked") List<Object> tasks = (List<Object>) svc.getClass().getMethod("getAllRootTaskInfos").invoke(svc);
                            for (Object t : tasks) {
                                int disp = -1, tid = -1;
                                try { disp = t.getClass().getField("displayId").getInt(t); } catch (Throwable ignored) {}
                                try { tid = t.getClass().getField("taskId").getInt(t); } catch (Throwable ignored) {}
                                Integer want = null;
                                String hitPkg = "";
                                for (String p : taskPkgs(t)) { want = snap.get(p); if (want != null) { hitPkg = p; break; } }
                                if (want != null && tid >= 0 && disp != want) {
                                    if (moveTaskIdToDisplay(svc, tid, want, hitPkg)) log("kept task " + tid + " (" + hitPkg + ") on display " + want);
                                    focus(want);
                                } else if (want != null && tid >= 0 && disp == want) ensureFullscreenTask(svc, t, tid, hitPkg, want);
                            }
                        }
                    } catch (Throwable t) { log("keeper: " + t); }
                }
                try { Thread.sleep(snap.isEmpty() ? 1000L : 150L); } catch (InterruptedException ignored) {}
            }
        }, "amni-angel-keeper");
        th.setDaemon(true);
        th.start();
    }
    private static void focus(int display) {
        Object svc = atm();
        if (svc == null) return;
        try { svc.getClass().getMethod("focusTopTask", int.class).invoke(svc, display); return; } catch (Throwable ignored) {}
        try {
            @SuppressWarnings("unchecked") List<Object> tasks = (List<Object>) svc.getClass().getMethod("getAllRootTaskInfos").invoke(svc);
            for (Object t : tasks) {
                if (t.getClass().getField("displayId").getInt(t) == display) {
                    svc.getClass().getMethod("setFocusedRootTask", int.class).invoke(svc, t.getClass().getField("taskId").getInt(t));
                    return;
                }
            }
        } catch (Throwable t) { log("focus " + display + ": " + t); }
    }
    private static int tasksOn(int display) {
        try {
            Object svc = atm();
            if (svc == null) return -1;
            Set<String> pinned = new HashSet<>();
            synchronized (keep) { for (Map.Entry<String, Integer> e : keep.entrySet()) if (e.getValue() == display) pinned.add(e.getKey()); }
            @SuppressWarnings("unchecked") List<Object> tasks = (List<Object>) svc.getClass().getMethod("getAllRootTaskInfos").invoke(svc);
            int cnt = 0;
            for (Object t : tasks) {
                int d = -1;
                try { d = t.getClass().getField("displayId").getInt(t); } catch (Throwable ignored) {}
                if (d < 0) return -1;
                if (d != display) continue;
                List<String> pkgs = taskPkgs(t);
                if (pinned.isEmpty() || pkgs.isEmpty() || !Collections.disjoint(pkgs, pinned)) cnt++;
            }
            return cnt;
        } catch (Throwable ignored) { return -1; }
    }
    private static ServerSocket bindTcp() {
        for (int attempt = 0; attempt < 12; attempt++) {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(InetAddress.getByName(LOOPBACKS[0]), PORT), 17);
                return ss;
            } catch (Throwable ignored) {}
            try { Thread.sleep(250L); } catch (InterruptedException ignored) {}
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(InetAddress.getByName(LOOPBACKS[1]), PORT), 17);
                return ss;
            } catch (Throwable ignored) {}
            try { Thread.sleep(250L); } catch (InterruptedException ignored) {}
        }
        return null;
    }
    public static void main(String[] args) throws Exception {
        logReset();
        final ServerSocket tcp = bindTcp();
        if (tcp == null) { log("angel already up"); return; }
        try (FileOutputStream fos = new FileOutputStream("/data/local/tmp/amni_angel.pid")) { fos.write(String.valueOf(Process.myPid()).getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
        log("shell angel v" + VERSION + " listening on " + tcp.getLocalSocketAddress());
        keeper();
        String cp = System.getenv("CLASSPATH");
        if (cp != null) {
            Thread watchTh = new Thread(() -> {
                while (new File(cp).exists()) { try { Thread.sleep(400L); } catch (InterruptedException ignored) {} }
                try { tcp.close(); } catch (Throwable ignored) {}
                log("apk replaced; exiting old angel");
                System.exit(0);
            }, "amni-angel-watch");
            watchTh.setDaemon(true);
            watchTh.start();
        }
        while (true) {
            try {
                Socket s = tcp.accept();
                if (s == null) continue;
                s.setTcpNoDelay(true);
                new Thread(() -> {
                    try { serve(s, s.getInputStream(), s.getOutputStream()); } catch (Throwable ignored) {}
                }).start();
            } catch (Throwable ignored) {}
        }
    }
}
