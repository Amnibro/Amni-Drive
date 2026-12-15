package com.amni.drive.diag;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
public final class GatewayPartsTest {
    private static final Pattern EVT = Pattern.compile("evt-(\\d{4})");
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private File report(int lines, boolean exception, String extra) throws Exception {
        StringBuilder sb = new StringBuilder("=== AMNI-DRIVE DIAGNOSTIC REPORT (PRIVACY SCRUBBED) ===\nKind: CRASH\nTime: 2026-12-14T10:00:00Z\nRecipient: x\nApp: Amni-Drive v3.1.7 (build 151)\nDevice: Samsung SM-F966U\nPhoneDisplay: 1080x2400 @ 420dpi\nState: cert=cache(root=true) waa=idle audioArmed=true\nPerf: fps=30 drops=0 unacked=1 avgBytes=900 touches=2\nThread: main\n");
        if (exception) sb.append("\n=== UNCAUGHT EXCEPTION ===\njava.lang.IllegalStateException: link boom\n\tat com.amni.drive.wire.AaPostTls.runLiveSession(AaPostTls.java:733)\n\tat com.amni.drive.wire.AoaProbeService.run(AoaProbeService.java:12)\n");
        sb.append("\n=== LINK PROBE LOG (NEWEST LAST) ===\n-- 20261214\n");
        for (int i = 0; i < lines; i++) sb.append(String.format("10:00:00.%03d evt-%04d link event with some detail padding 0123456789\n", i % 1000, i));
        sb.append(extra).append("\n=== SESSION BREADCRUMBS ===\n2026-12-14T10:00:00Z [App] onCreate v3.1.7\n\n=== SESSION LOGCAT (SCRUBBED) ===\nold logcat line that must not be uploaded\n");
        File f = tmp.newFile();
        Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        return f;
    }
    private static List<Integer> ids(String part) {
        List<Integer> out = new ArrayList<>();
        Matcher m = EVT.matcher(part);
        while (m.find()) out.add(Integer.parseInt(m.group(1)));
        return out;
    }
    @Test public void firstPartCarriesStateAndNewestLinkEvents() throws Exception {
        String p = CrashReporter.buildGatewayParts("CRASH", new IllegalStateException("link boom"), report(400, true, ""), "", 1).get(0);
        assertTrue(p, p.length() <= 1950);
        assertTrue(p, p.startsWith("[AMNI-DRIVE CRASH v") && p.contains(" p1]"));
        assertTrue(p, p.contains("State: cert=cache") && p.contains("Perf: fps=30") && p.contains("Thread: main"));
        assertTrue(p, p.contains("IllegalStateException: link boom"));
        assertTrue(p, p.contains("evt-0399"));
        assertFalse(p, p.contains("evt-0000") || p.contains("old logcat"));
    }
    @Test public void partsWalkBackwardsWithoutGaps() throws Exception {
        List<String> parts = CrashReporter.buildGatewayParts("BUG", null, report(400, true, ""), "dropped near the bridge", 3);
        assertEquals(3, parts.size());
        for (String p : parts) assertTrue(p.length() <= 1950);
        assertTrue(parts.get(0).contains("Note: dropped near the bridge"));
        assertTrue(parts.get(1).contains(" p2]") && parts.get(2).contains(" p3]"));
        assertEquals((Integer) 399, ids(parts.get(0)).get(ids(parts.get(0)).size() - 1));
        assertEquals(ids(parts.get(0)).get(0) - 1, (int) ids(parts.get(1)).get(ids(parts.get(1)).size() - 1));
        assertEquals(ids(parts.get(1)).get(0) - 1, (int) ids(parts.get(2)).get(ids(parts.get(2)).size() - 1));
    }
    @Test public void exceptionComesFromTheFileWhenNoThrowable() throws Exception {
        String p = CrashReporter.buildGatewayParts("CRASH", null, report(5, true, ""), "", 1).get(0);
        assertTrue(p, p.contains("java.lang.IllegalStateException: link boom") && p.contains("at com.amni.drive.wire.AaPostTls.runLiveSession(AaPostTls.java:733)"));
    }
    @Test public void shortLogFitsOnePartInOrder() throws Exception {
        List<String> parts = CrashReporter.buildGatewayParts("BUG", null, report(5, false, ""), "", 3);
        assertEquals(1, parts.size());
        assertEquals(List.of(0, 1, 2, 3, 4), ids(parts.get(0)));
    }
    @Test public void missingProbeSectionStillReports() throws Exception {
        File f = tmp.newFile();
        Files.write(f.toPath(), "=== AMNI-DRIVE DIAGNOSTIC REPORT (PRIVACY SCRUBBED) ===\nKind: BUG\nTime: 2026-12-14T10:00:00Z\n".getBytes(StandardCharsets.UTF_8));
        List<String> parts = CrashReporter.buildGatewayParts("BUG", null, f, "", 3);
        assertEquals(1, parts.size());
        assertTrue(parts.get(0), parts.get(0).contains("Time: 2026-12-14T10:00:00Z"));
    }
    @Test public void hexIsStrippedAndIdentifiersScrubbed() throws Exception {
        String p = CrashReporter.buildGatewayParts("BUG", null, report(2, false, "10:00:01.000 POST-TLS RX aap ch=0 msg=0x7 body=4 hex=DEADBEEF00112233\n10:00:01.001 usb sn=SERIAL123 from 192.168.1.20 owner me@example.com\n"), "", 1).get(0);
        assertFalse(p, p.contains("DEADBEEF") || p.contains("SERIAL123") || p.contains("192.168") || p.contains("me@example.com"));
        assertTrue(p, p.contains("POST-TLS RX aap ch=0 msg=0x7 body=4") && p.contains("sn=<ID>") && p.contains("<IP>") && p.contains("<EMAIL>"));
    }
}
