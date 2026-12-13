package com.amni.drive.shell;
import android.os.Build;
import android.util.Log;
import com.amni.drive.helium.HeliumCore;
import io.github.muntashirakon.crypto.spake2.Spake2Context;
import io.github.muntashirakon.crypto.spake2.Spake2Role;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Cipher;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;
public final class HeliumAdbClient implements Closeable {
    private static final String TAG = "Amni.HeAdb";
    private static final int A_CNXN = 0x4E584E43;
    private static final int A_AUTH = 0x48545541;
    private static final int A_OPEN = 0x4E45504F;
    private static final int A_OKAY = 0x59414B4F;
    private static final int A_CLSE = 0x45534C43;
    private static final int A_WRTE = 0x45545257;
    private static final int A_STLS = 0x534C5453;
    private static final int A_VERSION = 0x01000001;
    private static final int A_STLS_VERSION = 0x01000000;
    private static final int MAX_PAYLOAD = 1024 * 1024;
    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;
    private static final byte[] CLIENT_NAME = "adb pair client\0".getBytes(StandardCharsets.UTF_8);
    private static final byte[] SERVER_NAME = "adb pair server\0".getBytes(StandardCharsets.UTF_8);
    private final PrivateKey privKey;
    private final X509Certificate cert;
    private Socket rawSock;
    private DataInputStream din;
    private DataOutputStream dout;
    private final AtomicInteger nextLocalId = new AtomicInteger(1);
    public HeliumAdbClient(PrivateKey privKey, X509Certificate cert) {
        this.privKey = privKey;
        this.cert = cert;
    }
    public static byte[][] generateSelfSignedKeyAndCert(String cn) throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        byte[] tbs = HeliumCore.adbBuildTbs(kp.getPublic().getEncoded(), cn, System.currentTimeMillis(), "240101000000Z", "491231235959Z");
        if (tbs == null || tbs.length == 0) throw new IOException("helium tbs build failed");
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(kp.getPrivate());
        sig.update(tbs);
        byte[] der = HeliumCore.adbWrapCert(tbs, sig.sign());
        if (der == null || der.length == 0) throw new IOException("helium cert wrap failed");
        CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        return new byte[][] { kp.getPrivate().getEncoded(), der };
    }
    private SSLContext buildTls13() throws Exception {
        SSLContext ctx = SSLContext.getInstance(Build.VERSION.SDK_INT >= 29 ? "TLSv1.3" : "TLS");
        KeyManager km = new X509ExtendedKeyManager() {
            @Override public String[] getClientAliases(String k, Principal[] iss) { return new String[] { "adb" }; }
            @Override public String chooseClientAlias(String[] k, Principal[] iss, Socket s) { return "adb"; }
            @Override public String[] getServerAliases(String k, Principal[] iss) { return null; }
            @Override public String chooseServerAlias(String k, Principal[] iss, Socket s) { return null; }
            @Override public X509Certificate[] getCertificateChain(String a) { return new X509Certificate[] { cert }; }
            @Override public PrivateKey getPrivateKey(String a) { return privKey; }
        };
        TrustManager tm = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
            @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        ctx.init(new KeyManager[] { km }, new TrustManager[] { tm }, new SecureRandom());
        return ctx;
    }
    private static byte[] exportKeyingMaterial(SSLSocket sock, int len) throws Exception {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Method m = Class.forName("android.net.ssl.SSLSockets").getMethod("exportKeyingMaterial", SSLSocket.class, String.class, byte[].class, int.class);
                byte[] res = (byte[]) m.invoke(null, sock, "adb-label\0", null, len);
                if (res != null && res.length == len) return res;
            } catch (Throwable ignored) {}
        }
        Class<?> c = Class.forName("com.android.org.conscrypt.Conscrypt");
        Method m = c.getMethod("exportKeyingMaterial", SSLSocket.class, String.class, byte[].class, int.class);
        byte[] res = (byte[]) m.invoke(null, sock, "adb-label\0", null, len);
        if (res == null || res.length != len) throw new IOException("exportKeyingMaterial failed");
        return res;
    }
    public boolean pair(String host, int port, String code) {
        Spake2Context spake = null;
        Socket plain = null;
        SSLSocket tls = null;
        try {
            plain = new Socket();
            plain.connect(new InetSocketAddress(host, port), 8000);
            plain.setSoTimeout(8000);
            plain.setTcpNoDelay(true);
            tls = (SSLSocket) buildTls13().getSocketFactory().createSocket(plain, host, port, true);
            tls.startHandshake();
            byte[] ekm = exportKeyingMaterial(tls, 64);
            byte[] codeBytes = code.getBytes(StandardCharsets.UTF_8);
            byte[] pw = new byte[codeBytes.length + ekm.length];
            System.arraycopy(codeBytes, 0, pw, 0, codeBytes.length);
            System.arraycopy(ekm, 0, pw, codeBytes.length, ekm.length);
            spake = new Spake2Context(Spake2Role.Alice, CLIENT_NAME, SERVER_NAME);
            byte[] myMsg = spake.generateMessage(pw);
            Arrays.fill(pw, (byte) 0);
            DataInputStream in = new DataInputStream(new BufferedInputStream(tls.getInputStream()));
            DataOutputStream out = new DataOutputStream(tls.getOutputStream());
            byte[] h0 = HeliumCore.adbPairEncodeHdr(0, myMsg.length);
            if (h0 == null) return false;
            out.write(h0);
            out.write(myMsg);
            out.flush();
            byte[] rxH0 = new byte[6];
            in.readFully(rxH0);
            long dec0 = HeliumCore.adbPairDecodeHdr(rxH0);
            if (dec0 < 0 || ((dec0 >>> 32) & 0xFFL) != 0L) return false;
            byte[] peerMsg = new byte[(int) (dec0 & 0xFFFFFFFFL)];
            in.readFully(peerMsg);
            byte[] sharedKey = spake.processMessage(peerMsg);
            if (sharedKey == null) return false;
            byte[] gcmKey = HeliumCore.adbPairDeriveKey(sharedKey);
            if (gcmKey == null || gcmKey.length != 16) return false;
            RSAPublicKey rpk = (RSAPublicKey) cert.getPublicKey();
            byte[] adbPub = HeliumCore.adbEncodePubkey(rpk.getModulus().toByteArray(), rpk.getPublicExponent().intValue(), "amni-drive@android");
            byte[] peerInfo = HeliumCore.adbPairPeerInfo(0, adbPub);
            byte[] enc = HeliumCore.adbPairGcm(true, gcmKey, 0L, peerInfo);
            if (enc == null) return false;
            byte[] h1 = HeliumCore.adbPairEncodeHdr(1, enc.length);
            out.write(h1);
            out.write(enc);
            out.flush();
            byte[] rxH1 = new byte[6];
            in.readFully(rxH1);
            long dec1 = HeliumCore.adbPairDecodeHdr(rxH1);
            if (dec1 < 0 || ((dec1 >>> 32) & 0xFFL) != 1L) return false;
            byte[] encPeer = new byte[(int) (dec1 & 0xFFFFFFFFL)];
            in.readFully(encPeer);
            byte[] decPeer = HeliumCore.adbPairGcm(false, gcmKey, 0L, encPeer);
            return decPeer != null && decPeer.length == 8192;
        } catch (Throwable t) {
            Log.w(TAG, "pair " + host + ":" + port + " failed: " + t.getMessage());
            return false;
        } finally {
            if (spake != null) { try { spake.destroy(); } catch (Throwable ignored) {} }
            try { if (tls != null) tls.close(); } catch (Throwable ignored) {}
            try { if (plain != null) plain.close(); } catch (Throwable ignored) {}
        }
    }
    private static final class AdbPkt {
        final int cmd, arg0, arg1;
        final byte[] data;
        AdbPkt(int cmd, int arg0, int arg1, byte[] data) { this.cmd = cmd; this.arg0 = arg0; this.arg1 = arg1; this.data = data; }
    }
    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }
    private void writePkt(int cmd, int arg0, int arg1, byte[] data) throws IOException {
        byte[] pkt = HeliumCore.adbEncodePacket(cmd, arg0, arg1, data);
        if (pkt == null) throw new IOException("encode packet failed");
        dout.write(pkt);
        dout.flush();
    }
    private AdbPkt readPkt() throws IOException {
        byte[] hdr = new byte[24];
        din.readFully(hdr);
        if (!HeliumCore.adbValidateHeader(hdr)) throw new IOException("bad adb header");
        int cmd = le32(hdr, 0);
        int arg0 = le32(hdr, 4);
        int arg1 = le32(hdr, 8);
        int len = le32(hdr, 12);
        if (len < 0 || len > 4 * 1024 * 1024) throw new IOException("bad adb len " + len);
        byte[] body = new byte[len];
        if (len > 0) din.readFully(body);
        return new AdbPkt(cmd, arg0, arg1, body);
    }
    public boolean connect(String host, int port) {
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), 8000);
            s.setSoTimeout(8000);
            s.setTcpNoDelay(true);
            rawSock = s;
            din = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            dout = new DataOutputStream(s.getOutputStream());
            writePkt(A_CNXN, A_VERSION, MAX_PAYLOAD, "host::\0".getBytes(StandardCharsets.UTF_8));
            boolean sentSig = false;
            boolean upgradedTls = false;
            for (int step = 0; step < 8; step++) {
                AdbPkt p = readPkt();
                if (p.cmd == A_CNXN) return true;
                if (p.cmd == A_STLS && !upgradedTls) {
                    writePkt(A_STLS, A_STLS_VERSION, 0, new byte[0]);
                    SSLSocket tls = (SSLSocket) buildTls13().getSocketFactory().createSocket(rawSock, host, port, true);
                    tls.startHandshake();
                    rawSock = tls;
                    din = new DataInputStream(new BufferedInputStream(tls.getInputStream()));
                    dout = new DataOutputStream(tls.getOutputStream());
                    upgradedTls = true;
                } else if (p.cmd == A_AUTH && p.arg0 == AUTH_TOKEN) {
                    if (!sentSig) {
                        byte[] padded = HeliumCore.adbPadToken(p.data);
                        Cipher c = Cipher.getInstance("RSA/ECB/NoPadding");
                        c.init(Cipher.ENCRYPT_MODE, privKey);
                        writePkt(A_AUTH, AUTH_SIGNATURE, 0, c.doFinal(padded));
                        sentSig = true;
                    } else {
                        RSAPublicKey rpk = (RSAPublicKey) cert.getPublicKey();
                        byte[] pub = HeliumCore.adbEncodePubkey(rpk.getModulus().toByteArray(), rpk.getPublicExponent().intValue(), "amni-drive@android");
                        writePkt(A_AUTH, AUTH_RSAPUBLICKEY, 0, pub);
                    }
                } else {
                    break;
                }
            }
            close();
            return false;
        } catch (Throwable t) {
            Log.w(TAG, "connect " + host + ":" + port + " failed: " + t.getMessage());
            close();
            return false;
        }
    }
    public String execShell(String cmd) throws IOException {
        int localId = nextLocalId.getAndIncrement();
        writePkt(A_OPEN, localId, 0, ("exec:" + cmd + "\0").getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int remoteId = -1;
        while (true) {
            AdbPkt p = readPkt();
            if (p.cmd == A_OKAY && p.arg1 == localId) {
                remoteId = p.arg0;
            } else if (p.cmd == A_WRTE && p.arg1 == localId) {
                if (remoteId < 0) remoteId = p.arg0;
                out.write(p.data);
                writePkt(A_OKAY, localId, remoteId, new byte[0]);
            } else if (p.cmd == A_CLSE && p.arg1 == localId) {
                if (remoteId >= 0) { try { writePkt(A_CLSE, localId, remoteId, new byte[0]); } catch (Throwable ignored) {} }
                break;
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
    @Override public void close() {
        try { if (din != null) din.close(); } catch (Throwable ignored) {}
        try { if (dout != null) dout.close(); } catch (Throwable ignored) {}
        try { if (rawSock != null) rawSock.close(); } catch (Throwable ignored) {}
        din = null; dout = null; rawSock = null;
    }
}
