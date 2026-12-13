package com.amni.drive.wire;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Base64;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public final class AaCertStoreTest {
    private static byte[][] loadBundledP12AsPem() throws Exception {
        File p12File = new File("src/main/assets/amni_aa_host.p12");
        if (!p12File.exists()) p12File = new File("app/src/main/assets/amni_aa_host.p12");
        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pass = "amni_aa_research".toCharArray();
        ks.load(new ByteArrayInputStream(Files.readAllBytes(p12File.toPath())), pass);
        String alias = ks.aliases().nextElement();
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        Certificate[] chain = ks.getCertificateChain(alias);
        Base64.Encoder enc = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8));
        StringBuilder certPem = new StringBuilder();
        for (Certificate c : chain) {
            certPem.append("-----BEGIN CERTIFICATE-----\n").append(enc.encodeToString(((X509Certificate) c).getEncoded())).append("\n-----END CERTIFICATE-----\n");
        }
        String keyPem = "-----BEGIN PRIVATE KEY-----\n" + enc.encodeToString(key.getEncoded()) + "\n-----END PRIVATE KEY-----\n";
        return new byte[][] { certPem.toString().getBytes(StandardCharsets.UTF_8), keyPem.getBytes(StandardCharsets.UTF_8) };
    }
    @Test public void validateAndParseAcceptsMatchingSelfSignedWhenGoogleRootNotRequired() throws Exception {
        byte[][] pem = loadBundledP12AsPem();
        AaCertStore.ParsedCred res = AaCertStore.validateAndParse(pem[0], pem[1], false);
        assertEquals("IMPORTED", res.status.source);
        assertFalse(res.status.googleRootVerified);
        assertFalse(res.chain.isEmpty());
    }
    @Test(expected = IllegalArgumentException.class)
    public void validateAndParseRejectsSelfSignedWhenGoogleRootRequired() throws Exception {
        byte[][] pem = loadBundledP12AsPem();
        AaCertStore.validateAndParse(pem[0], pem[1], true);
    }
}
