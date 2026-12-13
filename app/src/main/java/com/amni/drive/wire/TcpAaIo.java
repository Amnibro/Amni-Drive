package com.amni.drive.wire;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
public final class TcpAaIo implements AaByteIo {
    private final Socket socket;
    private final InputStream inp;
    private final OutputStream out;
    private final Object lock = new Object();
    private final ByteArrayOutputStream acc = new ByteArrayOutputStream();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Thread thread;
    public TcpAaIo(Socket socket, Consumer<String> log) throws Exception {
        this.socket = socket;
        try { socket.setTcpNoDelay(true); socket.setKeepAlive(true); socket.setReceiveBufferSize(65_536); socket.setSendBufferSize(65_536); } catch (Throwable ignored) {}
        this.inp = socket.getInputStream();
        this.out = socket.getOutputStream();
        this.thread = new Thread(() -> {
            byte[] tmp = new byte[16_384];
            int rxCount = 0;
            while (running.get()) {
                int n;
                try { n = inp.read(tmp); } catch (Throwable e) { if (running.get()) log.accept("TCP RX err " + e.getMessage()); break; }
                if (n < 0) { log.accept("TCP RX EOF"); break; }
                if (n == 0) continue;
                synchronized (lock) { acc.write(tmp, 0, n); lock.notifyAll(); }
                if (rxCount < 4) { rxCount++; log.accept("TCP RX #" + rxCount + " " + n + " head=" + AaAapVersion.hexHead(tmp, Math.min(n, 24))); }
            }
            running.set(false);
            synchronized (lock) { lock.notifyAll(); }
        }, "waa-tcp-rx");
        this.thread.setDaemon(true);
        this.thread.start();
    }
    @Override public void write(byte[] bytes) throws Exception { synchronized (out) { out.write(bytes); out.flush(); } }
    @Override public byte[] waitDrain(long timeoutMs) {
        long t0 = System.currentTimeMillis();
        synchronized (lock) {
            while (acc.size() == 0 && running.get() && System.currentTimeMillis() - t0 < timeoutMs) {
                try { lock.wait(40); } catch (InterruptedException e) { break; }
            }
            if (acc.size() == 0) return new byte[0];
            byte[] data = acc.toByteArray();
            acc.reset();
            return data;
        }
    }
    @Override public boolean isAlive() { return running.get() && thread.isAlive() && !socket.isClosed(); }
    @Override public void close() {
        running.set(false);
        try { inp.close(); } catch (Throwable ignored) {}
        try { out.close(); } catch (Throwable ignored) {}
        try { socket.close(); } catch (Throwable ignored) {}
        thread.interrupt();
        synchronized (lock) { lock.notifyAll(); }
    }
}
