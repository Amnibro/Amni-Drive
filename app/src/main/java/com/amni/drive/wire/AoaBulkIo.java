package com.amni.drive.wire;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
public final class AoaBulkIo implements AaByteIo {
    private final FileInputStream fis;
    private final FileOutputStream fos;
    private final Object lock = new Object();
    private final ByteArrayOutputStream acc = new ByteArrayOutputStream();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Thread thread;
    public AoaBulkIo(ParcelFileDescriptor pfd, Consumer<String> log) {
        this.fis = new FileInputStream(pfd.getFileDescriptor());
        this.fos = new FileOutputStream(pfd.getFileDescriptor());
        this.thread = new Thread(() -> {
            byte[] tmp = new byte[16_384];
            int rxCount = 0;
            while (running.get()) {
                int n;
                try { n = fis.read(tmp); } catch (Throwable e) { log.accept("BULK RX err " + e.getMessage()); break; }
                if (n < 0) { log.accept("BULK RX EOF"); break; }
                if (n == 0) continue;
                synchronized (lock) { acc.write(tmp, 0, n); lock.notifyAll(); }
                if (rxCount < 4) { rxCount++; log.accept("BULK RX #" + rxCount + " " + n + " head=" + AaAapVersion.hexHead(tmp, Math.min(n, 24))); }
            }
            running.set(false);
            synchronized (lock) { lock.notifyAll(); }
        }, "aoa-bulk-rx");
        this.thread.setDaemon(true);
        this.thread.start();
    }
    @Override public void write(byte[] bytes) throws Exception { synchronized (fos) { fos.write(bytes); fos.flush(); } }
    @Override public byte[] waitDrain(long timeoutMs) {
        long t0 = System.currentTimeMillis();
        synchronized (lock) {
            while (acc.size() == 0 && running.get() && System.currentTimeMillis() - t0 < timeoutMs) {
                try { lock.wait(40); } catch (InterruptedException e) { break; }
            }
            if (acc.size() == 0) return new byte[0];
            byte[] out = acc.toByteArray();
            acc.reset();
            return out;
        }
    }
    @Override public boolean isAlive() { return running.get() && thread.isAlive(); }
    @Override public void close() {
        running.set(false);
        try { fis.close(); } catch (Throwable ignored) {}
        try { fos.close(); } catch (Throwable ignored) {}
        thread.interrupt();
    }
}
