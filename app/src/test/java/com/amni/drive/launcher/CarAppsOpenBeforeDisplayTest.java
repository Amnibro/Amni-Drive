package com.amni.drive.launcher;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.shell.ShellAngel;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import android.view.Surface;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
public final class CarAppsOpenBeforeDisplayTest {
    private static final class FakeSurface extends Surface {
        FakeSurface() { super((android.graphics.SurfaceTexture) null); }
        @Override public boolean isValid() { return true; }
    }
    private static final class FakeAngel implements AutoCloseable {
        final ServerSocket server;
        final Map<String, Integer> displays = new ConcurrentHashMap<>();
        final LinkedBlockingQueue<String> starts = new LinkedBlockingQueue<>();
        final AtomicInteger next = new AtomicInteger(20);
        volatile int taskCount = 1;
        volatile boolean open = true;
        FakeAngel() throws Exception {
            server = new ServerSocket(ShellAngel.PORT, 50, InetAddress.getByName("127.0.0.1"));
            Thread t = new Thread(() -> {
                while (open) {
                    try { Socket c = server.accept(); Thread w = new Thread(() -> serve(c), "fake-angel-conn"); w.setDaemon(true); w.start(); } catch (Throwable ignored) { return; }
                }
            }, "fake-angel");
            t.setDaemon(true);
            t.start();
        }
        void serve(Socket c) {
            try (Socket sock = c) {
                DataInputStream in = new DataInputStream(sock.getInputStream());
                DataOutputStream out = new DataOutputStream(sock.getOutputStream());
                while (true) {
                    int op = in.readInt();
                    if (op == ShellAngel.AUTH) { in.readUTF(); out.writeInt(1); out.flush(); }
                    else if (op == ShellAngel.HELLO) { out.writeInt(ShellAngel.VERSION); out.flush(); }
                    else if (op == ShellAngel.DIAG) { out.writeUTF("v" + ShellAngel.VERSION + " fake"); out.flush(); }
                    else if (op == ShellAngel.DISPLAY) {
                        String name = in.readUTF();
                        int w = in.readInt(), h = in.readInt(), dpi = in.readInt();
                        Thread.sleep(150);
                        int id = w > 0 && h > 0 ? displays.computeIfAbsent(name, k -> next.getAndIncrement()) : displays.getOrDefault(name, -1);
                        out.writeInt(id); out.flush();
                    }
                    else if (op == ShellAngel.START) {
                        int id = in.readInt(); String comp = in.readUTF(); in.readBoolean();
                        starts.add(id + ":" + comp);
                        out.writeUTF("Starting: Intent { cmp=" + comp + " }"); out.flush();
                    }
                    else if (op == ShellAngel.KEEP) { in.readInt(); in.readUTF(); }
                    else if (op == ShellAngel.TASKS) { in.readInt(); out.writeInt(taskCount); out.flush(); }
                    else if (op == ShellAngel.INTENT) { in.readInt(); in.readUTF(); in.readUTF(); in.readUTF(); out.writeUTF("ok"); out.flush(); }
                    else return;
                }
            } catch (Throwable ignored) {}
        }
        @Override public void close() throws Exception { open = false; server.close(); }
    }
    private FakeAngel angel;
    private static void clearStatics() throws Exception {
        for (String f : new String[] { "slots", "offers", "gens" }) {
            java.lang.reflect.Field fld = CarApps.class.getDeclaredField(f);
            fld.setAccessible(true);
            ((Map<?, ?>) fld.get(null)).clear();
        }
        for (String f : new String[] { "sock", "out", "inp" }) {
            java.lang.reflect.Field fld = CarApps.class.getDeclaredField(f);
            fld.setAccessible(true);
            fld.set(null, null);
        }
        CarApps.ready.set(false);
        CarApps.shown.set(new HashMap<>());
    }
    @Before public void setUp() throws Exception {
        clearStatics();
        CarApps.launchables = (ctx, pkg) -> pkg + "/.Main";
        angel = new FakeAngel();
        CarApps.probe();
        long end = System.currentTimeMillis() + 4000;
        while (!Boolean.TRUE.equals(CarApps.ready.get()) && System.currentTimeMillis() < end) Thread.sleep(20);
        assertTrue(Boolean.TRUE.equals(CarApps.ready.get()));
    }
    @After public void tearDown() throws Exception {
        if (angel != null) angel.close();
        clearStatics();
    }
    private String awaitStart(String comp) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            String s = angel.starts.poll(100, TimeUnit.MILLISECONDS);
            if (s != null && s.endsWith(":" + comp)) return s;
        }
        return null;
    }
    @Test public void slotDisplayIdPrefersRemoteThenLocalElseNone() {
        assertTrue(HeliumCore.available);
        assertEquals(-1, HeliumCore.slotDisplayId(-1, -1));
        assertEquals(7, HeliumCore.slotDisplayId(7, -1));
        assertEquals(3, HeliumCore.slotDisplayId(-1, 3));
        assertEquals(5, HeliumCore.slotDisplayId(5, 3));
        assertEquals(0, HeliumCore.slotDisplayId(0, -1));
        assertEquals(0, HeliumCore.slotDisplayId(-1, 0));
    }
    @Test public void openBeforeDisplayExistsDoesNotCrashAndLaunchesWhenReady() throws Exception {
        String[][] apps = { { CarApps.MEDIA, "pkg.media" }, { CarApps.NAV, "pkg.nav" }, { CarApps.TILE, "pkg.phone" } };
        for (String[] a : apps) CarApps.open(null, a[0], a[1]);
        for (String[] a : apps) {
            assertFalse(CarApps.attached(a[0]));
            assertNull(CarApps.displayOf(a[0]));
            assertEquals(a[1], CarApps.shown.get().get(a[0]));
        }
        assertTrue(angel.starts.isEmpty());
        for (String[] a : apps) CarApps.surface(null, a[0], new FakeSurface(), 800, 600, 160);
        for (String[] a : apps) {
            String hit = awaitStart(a[1] + "/.Main");
            assertNotNull("no launch for " + a[0], hit);
            Integer id = angel.displays.get(a[0]);
            assertNotNull(id);
            assertEquals(id + ":" + a[1] + "/.Main", hit);
            assertTrue(CarApps.attached(a[0]));
            assertEquals(id, CarApps.displayOf(a[0]));
        }
    }
    @Test public void openAfterDisplayExistsLaunchesOnce() throws Exception {
        CarApps.surface(null, CarApps.MEDIA, new FakeSurface(), 800, 600, 160);
        long end = System.currentTimeMillis() + 5000;
        while (!CarApps.attached(CarApps.MEDIA) && System.currentTimeMillis() < end) Thread.sleep(20);
        assertTrue(CarApps.attached(CarApps.MEDIA));
        CarApps.open(null, CarApps.MEDIA, "pkg.media");
        assertNotNull(awaitStart("pkg.media/.Main"));
    }
    @Test public void onlyCarRecoversAnEmptyCarWindowOnce() throws Exception {
        CarApps.surface(null, CarApps.MEDIA, new FakeSurface(), 570, 711, 240, true);
        CarApps.open(null, CarApps.MEDIA, "pkg.media", true);
        String first = awaitStart("pkg.media/.Main");
        assertNotNull(first);
        angel.taskCount = 0;
        CarApps.checkMediaWindow(null, false);
        assertNull(angel.starts.poll(350, TimeUnit.MILLISECONDS));
        CarApps.checkMediaWindow(null, true);
        assertEquals(first, awaitStart("pkg.media/.Main"));
        CarApps.checkMediaWindow(null, true);
        assertNull(angel.starts.poll(500, TimeUnit.MILLISECONDS));
    }
}
