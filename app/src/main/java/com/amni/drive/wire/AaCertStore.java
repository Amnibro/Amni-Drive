package com.amni.drive.wire;
import android.content.Context;
import android.util.Log;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.Consumer;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
public final class AaCertStore {
    private static final String TAG = "Amni.AaCertStore", DIR_NAME = "aa_certs", DL_CERT = "carservice_cert.pem", DL_KEY = "carservice_key.pem", IMP_CERT = "imported_cert.pem", IMP_KEY = "imported_key.pem";
    public static final String GOOGLE_AUTO_ROOT_SHA256 = "49e52efc13ad2ed09f204c3b10698bd84bb7105f510558aa14b8119a5c4ad17f";
    private static final String ISCLE_BASE = "https://raw.githubusercontent.com/iscle/android-auto-certificates/main/android-auto/latest";
    public static final String ISCLE_CERT_URL = ISCLE_BASE + "/certificate.pem";
    public static final String ISCLE_KEY_URL = ISCLE_BASE + "/private-key.pem";
    public static volatile Integer lastAuthStatus = null;
    public static volatile boolean preferFallbackThisBoot = false;
    public static final class CertStatus {
        public final String source, subject;
        public final long notAfterMs;
        public final boolean expired, googleRootVerified;
        public CertStatus(String source, String subject, long notAfterMs, boolean expired, boolean googleRootVerified) {
            this.source = source; this.subject = subject; this.notAfterMs = notAfterMs; this.expired = expired; this.googleRootVerified = googleRootVerified;
        }
        public String expiryLabel() {
            if (notAfterMs <= 0L) return "unknown";
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            return fmt.format(new Date(notAfterMs));
        }
    }
    public static final class ParsedCred {
        public final CertStatus status;
        public final List<X509Certificate> chain;
        public final PrivateKey key;
        public ParsedCred(CertStatus status, List<X509Certificate> chain, PrivateKey key) { this.status = status; this.chain = chain; this.key = key; }
    }
    private static File certDir(Context ctx) { File d = new File(ctx.getFilesDir(), DIR_NAME); d.mkdirs(); return d; }
    private static byte[] readFile(File f) throws Exception {
        byte[] out = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) { int off = 0, n; while (off < out.length && (n = in.read(out, off, out.length - off)) > 0) off += n; }
        return out;
    }
    public static CertStatus status(Context ctx) {
        File dir = certDir(ctx);
        File impCert = new File(dir, IMP_CERT), impKey = new File(dir, IMP_KEY);
        if (impCert.exists() && impKey.exists()) { try { return statusFromChain("IMPORTED", parseCertChain(readFile(impCert))); } catch (Throwable ignored) {} }
        File dlCert = new File(dir, DL_CERT), dlKey = new File(dir, DL_KEY);
        if (dlCert.exists() && dlKey.exists()) { try { return statusFromChain("DOWNLOADED", parseCertChain(readFile(dlCert))); } catch (Throwable ignored) {} }
        return new CertStatus("FALLBACK", "Self-signed (amni_aa_host.p12)", 0L, false, false);
    }
    public static void clearDownloaded(Context ctx) { File d = certDir(ctx); new File(d, DL_CERT).delete(); new File(d, DL_KEY).delete(); }
    public static void clearImported(Context ctx) { File d = certDir(ctx); new File(d, IMP_CERT).delete(); new File(d, IMP_KEY).delete(); }
    public static CertStatus downloadFromIscle(Context ctx) throws Exception {
        byte[] certBytes = httpGet(ISCLE_CERT_URL);
        byte[] keyBytes = httpGet(ISCLE_KEY_URL);
        CertStatus st = validateAndParse(certBytes, keyBytes, true).status;
        File dir = certDir(ctx);
        atomicWrite(new File(dir, DL_CERT), certBytes);
        atomicWrite(new File(dir, DL_KEY), keyBytes);
        Log.i(TAG, "Downloaded AA cert: subject=" + st.subject + " until=" + st.expiryLabel());
        return st;
    }
    public static CertStatus importPem(Context ctx, byte[] certPem, byte[] keyPem, boolean requireGoogleRoot) throws Exception {
        CertStatus st = validateAndParse(certPem, keyPem, requireGoogleRoot).status;
        File dir = certDir(ctx);
        atomicWrite(new File(dir, IMP_CERT), certPem);
        atomicWrite(new File(dir, IMP_KEY), keyPem);
        return st;
    }
    public static CertStatus importPkcs12(Context ctx, byte[] p12Bytes, String password) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pass = password.toCharArray();
        ks.load(new ByteArrayInputStream(p12Bytes), pass);
        String alias = null;
        Enumeration<String> en = ks.aliases();
        while (en.hasMoreElements()) { String a = en.nextElement(); if (ks.isKeyEntry(a)) { alias = a; break; } }
        if (alias == null) throw new IllegalStateException("No private key entry in PKCS#12");
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        Certificate[] rawChain = ks.getCertificateChain(alias);
        List<X509Certificate> chain = new ArrayList<>();
        if (rawChain != null) for (Certificate c : rawChain) if (c instanceof X509Certificate) chain.add((X509Certificate) c);
        if (chain.isEmpty() && ks.getCertificate(alias) instanceof X509Certificate) chain.add((X509Certificate) ks.getCertificate(alias));
        if (chain.isEmpty()) throw new IllegalArgumentException("No certificate chain");
        Base64.Encoder mime = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8));
        StringBuilder certPem = new StringBuilder();
        for (X509Certificate c : chain) {
            if (certPem.length() > 0) certPem.append('\n');
            certPem.append("-----BEGIN CERTIFICATE-----\n").append(mime.encodeToString(c.getEncoded())).append("\n-----END CERTIFICATE-----");
        }
        String keyPem = "-----BEGIN PRIVATE KEY-----\n" + mime.encodeToString(key.getEncoded()) + "\n-----END PRIVATE KEY-----\n";
        return importPem(ctx, certPem.toString().getBytes(StandardCharsets.UTF_8), keyPem.getBytes(StandardCharsets.UTF_8), false);
    }
    public static void noteAuthRefusal(int status) {
        lastAuthStatus = status;
        if (status == 0) preferFallbackThisBoot = false;
        else { preferFallbackThisBoot = !preferFallbackThisBoot; try { Log.w(TAG, "AuthComplete refused status=" + status + "; preferFallbackNext=" + preferFallbackThisBoot); } catch (Throwable ignored) {} }
    }
    public static void ensureReady(Context ctx) {
        CertStatus st = status(ctx);
        if ("FALLBACK".equals(st.source) || ("DOWNLOADED".equals(st.source) && st.expired)) {
            try { downloadFromIscle(ctx); } catch (Throwable ignored) {}
        }
    }
    public static KeyManager[] loadKeyManagers(Context ctx, Consumer<String> log) {
        if (ctx == null) return null;
        if (preferFallbackThisBoot) { log.accept("TLS cert fallback active after prior auth refusal (self-signed)"); return null; }
        File dir = certDir(ctx);
        String[] labels = { "IMPORTED", "DOWNLOADED" };
        File[] cFiles = { new File(dir, IMP_CERT), new File(dir, DL_CERT) };
        File[] kFiles = { new File(dir, IMP_KEY), new File(dir, DL_KEY) };
        for (int i = 0; i < 2; i++) {
            if (!cFiles[i].exists() || !kFiles[i].exists()) continue;
            try {
                ParsedCred cred = validateAndParse(readFile(cFiles[i]), readFile(kFiles[i]), false);
                if ("DOWNLOADED".equals(labels[i]) && cred.status.expired) { log.accept("TLS cert DOWNLOADED expired, skipping"); continue; }
                KeyStore ks = KeyStore.getInstance("PKCS12");
                char[] pass = new char[0];
                ks.load(null, pass);
                ks.setKeyEntry("aa_phone", cred.key, pass, cred.chain.toArray(new Certificate[0]));
                KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(ks, pass);
                log.accept("TLS cert loaded source=" + labels[i] + " subject=" + cred.status.subject + " until=" + cred.status.expiryLabel());
                return kmf.getKeyManagers();
            } catch (Throwable t) { log.accept("TLS cert " + labels[i] + " failed: " + t.getMessage()); }
        }
        return null;
    }
    public static ParsedCred validateAndParse(byte[] certPem, byte[] keyPem, boolean requireGoogleRoot) throws Exception {
        List<X509Certificate> chain = parseCertChain(certPem);
        if (chain.isEmpty()) throw new IllegalArgumentException("No X.509 certificates found in PEM");
        X509Certificate leaf = chain.get(0);
        PrivateKey key = parsePrivateKey(keyPem);
        byte[] challenge = new byte[32];
        new SecureRandom().nextBytes(challenge);
        String sigAlg = "EC".equalsIgnoreCase(key.getAlgorithm()) ? "SHA256withECDSA" : "SHA256withRSA";
        Signature sign = Signature.getInstance(sigAlg);
        sign.initSign(key); sign.update(challenge);
        byte[] sigBytes = sign.sign();
        Signature ver = Signature.getInstance(sigAlg);
        ver.initVerify(leaf.getPublicKey()); ver.update(challenge);
        if (!ver.verify(sigBytes)) throw new IllegalArgumentException("Private key does not match leaf certificate");
        X509Certificate root = null;
        for (X509Certificate c : chain) if (GOOGLE_AUTO_ROOT_SHA256.equals(sha256Hex(c.getEncoded()))) { root = c; break; }
        if (requireGoogleRoot) {
            if (root == null) throw new IllegalArgumentException("Certificate chain does not contain pinned Google Automotive Link root CA");
            leaf.verify(root.getPublicKey());
        }
        return new ParsedCred(statusFromChain(requireGoogleRoot ? "DOWNLOADED" : "IMPORTED", chain), chain, key);
    }
    public static List<X509Certificate> parseCertChain(byte[] pemBytes) throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        List<X509Certificate> out = new ArrayList<>();
        String pemStr = new String(pemBytes, StandardCharsets.UTF_8);
        int cnt = HeliumCore.pemCount(pemStr);
        if (cnt > 0) {
            for (int i = 0; i < cnt; i++) {
                byte[] der = HeliumCore.pemDecodeAt(pemStr, i);
                if (der != null && der.length > 0) out.add((X509Certificate) cf.generateCertificate(new ByteArrayInputStream(der)));
            }
            if (!out.isEmpty()) return out;
        }
        Collection<? extends Certificate> certs = cf.generateCertificates(new ByteArrayInputStream(pemBytes));
        for (Certificate c : certs) out.add((X509Certificate) c);
        return out;
    }
    public static PrivateKey parsePrivateKey(byte[] pemBytes) throws Exception {
        String text = new String(pemBytes, StandardCharsets.UTF_8);
        boolean isPkcs1Rsa = text.contains("BEGIN RSA PRIVATE KEY");
        byte[] der = HeliumCore.pemDecodeAt(text, 0);
        if (der == null || der.length == 0) {
            String b64 = text.replaceAll("-----BEGIN [A-Z0-9 ]+-----", "").replaceAll("-----END [A-Z0-9 ]+-----", "").replaceAll("\\s+", "");
            der = Base64.getDecoder().decode(b64);
        }
        byte[] pkcs8 = isPkcs1Rsa ? wrapPkcs1RsaInPkcs8(der) : der;
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(pkcs8);
        try { return KeyFactory.getInstance("RSA").generatePrivate(spec); } catch (Throwable ignored) { return KeyFactory.getInstance("EC").generatePrivate(spec); }
    }
    private static byte[] wrapPkcs1RsaInPkcs8(byte[] pkcs1) {
        byte[] algId = { 0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00 };
        byte[] ver = { 0x02, 0x01, 0x00 };
        byte[] oct = derTlv(0x04, pkcs1);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(ver, 0, ver.length); b.write(algId, 0, algId.length); b.write(oct, 0, oct.length);
        return derTlv(0x30, b.toByteArray());
    }
    private static byte[] derTlv(int tag, byte[] content) {
        int len = content.length;
        ByteArrayOutputStream o = new ByteArrayOutputStream(len + 4);
        o.write(tag);
        if (len < 0x80) o.write(len);
        else if (len <= 0xFF) { o.write(0x81); o.write(len); }
        else { o.write(0x82); o.write(len >> 8); o.write(len & 0xFF); }
        o.write(content, 0, len);
        return o.toByteArray();
    }
    public static String sha256Hex(byte[] bytes) throws Exception {
        String he = HeliumCore.sha256Hex(bytes);
        if (he != null && he.length() == 64) return he;
        byte[] dig = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : dig) sb.append(String.format("%02x", b & 0xFF));
        return sb.toString();
    }
    private static CertStatus statusFromChain(String source, List<X509Certificate> chain) throws Exception {
        X509Certificate leaf = chain.get(0);
        boolean hasRoot = false;
        for (X509Certificate c : chain) if (GOOGLE_AUTO_ROOT_SHA256.equals(sha256Hex(c.getEncoded()))) { hasRoot = true; break; }
        long notAfter = leaf.getNotAfter().getTime();
        return new CertStatus(source, leaf.getSubjectX500Principal().getName(), notAfter, System.currentTimeMillis() > notAfter, hasRoot);
    }
    private static byte[] httpGet(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10_000); conn.setReadTimeout(15_000);
        conn.setRequestProperty("User-Agent", "Amni-Drive");
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); }
            return out.toByteArray();
        } finally { conn.disconnect(); }
    }
    private static void atomicWrite(File target, byte[] data) throws Exception {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); }
        if (!tmp.renameTo(target)) { try (FileOutputStream out = new FileOutputStream(target)) { out.write(data); } tmp.delete(); }
    }
}
