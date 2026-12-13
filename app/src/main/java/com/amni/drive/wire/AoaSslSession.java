package com.amni.drive.wire;
import android.content.Context;
import android.util.Log;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
public final class AoaSslSession {
    private static final String TAG = "Amni.AoaSsl", P12_ASSET = "amni_aa_host.p12", P12_PASS = "amni_aa_research";
    private final InputStream rawIn;
    private final OutputStream rawOut;
    private final Consumer<String> log;
    private final SSLEngine engine;
    private final ByteBuffer appIn = ByteBuffer.allocate(64 * 1024), netIn = ByteBuffer.allocate(64 * 1024), netOut = ByteBuffer.allocate(64 * 1024);
    private final Object wrapLock = new Object(), unwrapLock = new Object();
    private ByteBuffer wrapDst = ByteBuffer.allocate(32_768), unwrapDst = ByteBuffer.allocate(65_536);
    private byte[] decryptCarry = new byte[0];
    public AoaSslSession(InputStream rawIn, OutputStream rawOut, Consumer<String> log, Context ctx) throws Exception {
        this.rawIn = rawIn; this.rawOut = rawOut; this.log = log;
        SSLContext built = buildContext(ctx, log);
        this.engine = built.createSSLEngine();
        engine.setUseClientMode(false);
        engine.setNeedClientAuth(false);
        engine.setWantClientAuth(true);
        try { engine.setEnabledProtocols(new String[] { "TLSv1.2" }); } catch (Throwable ignored) { try { engine.setEnabledProtocols(new String[] { "TLSv1.2", "TLSv1.3" }); } catch (Throwable ignored2) {} }
        try {
            List<String> pref = new ArrayList<>();
            for (String s : engine.getEnabledCipherSuites()) {
                String u = s.toUpperCase();
                if (u.contains("RSA") || u.contains("AES") || u.contains("ECDHE") || u.contains("GCM")) pref.add(s);
            }
            if (!pref.isEmpty()) engine.setEnabledCipherSuites(pref.toArray(new String[0]));
        } catch (Throwable ignored) {}
    }
    private byte[] normalizeTlsBody(byte[] raw) {
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0x16) return raw;
        if (raw.length >= 5 && (raw[0] & 0xFF) == 0x00 && (raw[1] & 0xFF) == 0x03 && (raw[2] & 0xFF) == 0x16) return Arrays.copyOfRange(raw, 2, raw.length);
        return raw;
    }
    public boolean handshakeFramedBulk(AaByteIo io, long timeoutMs, List<byte[]> seedBodies) throws Exception {
        engine.beginHandshake();
        SSLEngineResult.HandshakeStatus status = engine.getHandshakeStatus();
        ArrayDeque<byte[]> pending = new ArrayDeque<>();
        for (byte[] b : seedBodies) if (b != null && b.length > 0) pending.add(normalizeTlsBody(b));
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            switch (status) {
                case NEED_UNWRAP: {
                    if (!pending.isEmpty() || netIn.position() == 0) {
                        if (pending.isEmpty()) for (byte[] b : AaAapVersion.drainSslHandshakeBodies(io, log, 900L)) pending.add(normalizeTlsBody(b));
                        while (!pending.isEmpty()) {
                            byte[] b = pending.removeFirst();
                            if (netIn.remaining() < b.length) { pending.addFirst(b); break; }
                            netIn.put(b);
                        }
                    }
                    if (netIn.position() == 0) { Thread.sleep(25); status = engine.getHandshakeStatus(); continue; }
                    netIn.flip();
                    SSLEngineResult res;
                    try { res = engine.unwrap(netIn, appIn); } catch (Throwable e) { log.accept("TLS framed-bulk unwrap ex: " + e.getMessage()); return false; }
                    if (res.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW) { netIn.compact(); status = engine.getHandshakeStatus(); continue; }
                    if (res.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW || res.getStatus() == SSLEngineResult.Status.CLOSED) return false;
                    netIn.compact();
                    status = res.getHandshakeStatus();
                    if (status == SSLEngineResult.HandshakeStatus.NEED_TASK) status = runTasks();
                    break;
                }
                case NEED_WRAP: {
                    if (!doWrap(bytes -> { try { AaAapVersion.writeSslHandshake(io, bytes, log); } catch (Throwable ignored) {} })) return false;
                    status = engine.getHandshakeStatus();
                    if (status == SSLEngineResult.HandshakeStatus.NEED_TASK) status = runTasks();
                    break;
                }
                case NEED_TASK: status = runTasks(); break;
                case FINISHED:
                case NOT_HANDSHAKING: log.accept("TLS framed-bulk done status=" + status); return true;
                default: Thread.sleep(25); status = engine.getHandshakeStatus(); break;
            }
        }
        log.accept("TLS framed-bulk timeout last=" + status);
        return false;
    }
    private boolean doWrap(Consumer<byte[]> send) {
        netOut.clear();
        SSLEngineResult res;
        try { res = engine.wrap(ByteBuffer.allocate(0), netOut); } catch (Throwable e) { log.accept("TLS wrap ex: " + e.getMessage()); return false; }
        netOut.flip();
        if (netOut.hasRemaining()) {
            byte[] bytes = new byte[netOut.remaining()];
            netOut.get(bytes);
            send.accept(bytes);
        }
        if (res.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_TASK) runTasks();
        return res.getStatus() != SSLEngineResult.Status.CLOSED;
    }
    public byte[] encryptApp(byte[] plain) throws Exception {
        synchronized (wrapLock) {
            if (plain.length == 0) return new byte[0];
            ByteBuffer src = ByteBuffer.wrap(plain);
            int need = Math.max(plain.length + 1024, Math.max(engine.getSession().getPacketBufferSize(), 18_432));
            if (wrapDst.capacity() < need) wrapDst = ByteBuffer.allocate(need);
            wrapDst.clear();
            ByteArrayOutputStream out = null;
            while (src.hasRemaining()) {
                SSLEngineResult res = engine.wrap(src, wrapDst);
                if (res.getStatus() == SSLEngineResult.Status.CLOSED) throw new IllegalStateException("SSL closed on encrypt");
                if (res.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW) {
                    wrapDst.flip();
                    if (wrapDst.hasRemaining()) { if (out == null) out = new ByteArrayOutputStream(plain.length + 1024); out.write(wrapDst.array(), wrapDst.arrayOffset() + wrapDst.position(), wrapDst.remaining()); }
                    wrapDst = ByteBuffer.allocate(wrapDst.capacity() * 2);
                    continue;
                }
                if (res.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_TASK) runTasks();
                if (!src.hasRemaining() && out == null) { wrapDst.flip(); byte[] s = new byte[wrapDst.remaining()]; wrapDst.get(s); return s; }
                wrapDst.flip();
                if (wrapDst.hasRemaining()) { if (out == null) out = new ByteArrayOutputStream(plain.length + 1024); out.write(wrapDst.array(), wrapDst.arrayOffset() + wrapDst.position(), wrapDst.remaining()); }
                wrapDst.clear();
                if (res.bytesProduced() == 0 && res.bytesConsumed() == 0) break;
            }
            return out != null ? out.toByteArray() : new byte[0];
        }
    }
    public byte[] decryptApp(byte[] cipher) throws Exception {
        synchronized (unwrapLock) {
            if (cipher.length == 0 && decryptCarry.length == 0) return new byte[0];
            byte[] input;
            if (decryptCarry.length == 0) input = cipher;
            else {
                input = new byte[decryptCarry.length + cipher.length];
                System.arraycopy(decryptCarry, 0, input, 0, decryptCarry.length);
                System.arraycopy(cipher, 0, input, decryptCarry.length, cipher.length);
                decryptCarry = new byte[0];
            }
            ByteBuffer src = ByteBuffer.wrap(input);
            int need = Math.max(input.length + 512, Math.max(engine.getSession().getApplicationBufferSize(), 32_768));
            if (unwrapDst.capacity() < need) unwrapDst = ByteBuffer.allocate(need);
            unwrapDst.clear();
            ByteArrayOutputStream out = null;
            while (src.hasRemaining()) {
                SSLEngineResult res = engine.unwrap(src, unwrapDst);
                if (res.getStatus() == SSLEngineResult.Status.CLOSED) throw new IllegalStateException("SSL closed on decrypt");
                if (res.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW) { byte[] rem = new byte[src.remaining()]; src.get(rem); decryptCarry = rem; break; }
                if (res.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW) {
                    unwrapDst.flip();
                    if (unwrapDst.hasRemaining()) { if (out == null) out = new ByteArrayOutputStream(input.length); out.write(unwrapDst.array(), unwrapDst.arrayOffset() + unwrapDst.position(), unwrapDst.remaining()); }
                    int nextCap = unwrapDst.capacity() * 2;
                    if (nextCap > 1_048_576) throw new IllegalStateException("SSL decrypt overflow");
                    unwrapDst = ByteBuffer.allocate(nextCap);
                    continue;
                }
                if (res.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_TASK) runTasks();
                if (!src.hasRemaining() && out == null) { unwrapDst.flip(); byte[] s = new byte[unwrapDst.remaining()]; unwrapDst.get(s); return s; }
                unwrapDst.flip();
                if (unwrapDst.hasRemaining()) { if (out == null) out = new ByteArrayOutputStream(input.length); out.write(unwrapDst.array(), unwrapDst.arrayOffset() + unwrapDst.position(), unwrapDst.remaining()); }
                unwrapDst.clear();
                if (res.bytesProduced() == 0 && res.bytesConsumed() == 0) break;
            }
            return out != null ? out.toByteArray() : new byte[0];
        }
    }
    private SSLEngineResult.HandshakeStatus runTasks() {
        Runnable t;
        while ((t = engine.getDelegatedTask()) != null) t.run();
        return engine.getHandshakeStatus();
    }
    public static SSLContext buildContext(Context ctx, Consumer<String> log) throws Exception {
        KeyManager[] km = AaCertStore.loadKeyManagers(ctx, log);
        if (km == null) km = softwareKeyManagers(ctx, log);
        TrustManager[] tm = { new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        } };
        SSLContext sslCtx;
        try { sslCtx = SSLContext.getInstance("TLSv1.2"); } catch (Throwable ignored) { sslCtx = SSLContext.getInstance("TLS"); }
        sslCtx.init(km, tm, new SecureRandom());
        log.accept("TLS context ready km=" + km.length + " provider=" + sslCtx.getProvider().getName());
        return sslCtx;
    }
    private static KeyManager[] softwareKeyManagers(Context ctx, Consumer<String> log) {
        try {
            byte[] bytes = loadP12Bytes(ctx, log);
            if (bytes == null) return new KeyManager[0];
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(bytes), P12_PASS.toCharArray());
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, P12_PASS.toCharArray());
            return kmf.getKeyManagers();
        } catch (Throwable e) { Log.w(TAG, "software KM", e); return new KeyManager[0]; }
    }
    private static byte[] loadP12Bytes(Context ctx, Consumer<String> log) {
        if (ctx == null) return null;
        try (InputStream in = ctx.getAssets().open(P12_ASSET)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
            byte[] all = out.toByteArray();
            if (all.length > 0) {
                log.accept("TLS PKCS12 from assets " + all.length + "B");
                try { File f = new File(ctx.getFilesDir(), P12_ASSET); if (!f.exists() || f.length() != all.length) { try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(all); } } } catch (Throwable ignored) {}
                return all;
            }
        } catch (Throwable ignored) {}
        try {
            File f = new File(ctx.getFilesDir(), P12_ASSET);
            if (f.exists() && f.length() > 0) {
                byte[] all = new byte[(int) f.length()];
                try (FileInputStream in = new FileInputStream(f)) { in.read(all); }
                return all;
            }
        } catch (Throwable ignored) {}
        return null;
    }
    public static AoaSslSession fromBulk(Context ctx, AaByteIo bulk, Consumer<String> log) throws Exception {
        InputStream dIn = new InputStream() { @Override public int read() { return -1; } };
        OutputStream dOut = new OutputStream() { @Override public void write(int b) {} };
        return new AoaSslSession(dIn, dOut, log, ctx.getApplicationContext());
    }
}
