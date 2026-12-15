package com.amni.drive.diag;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
public final class ProbeLogTest {
    private static final long DAY = 86_400_000L, T0 = 1_797_242_400_000L;
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private TimeZone saved;
    @Before public void utc() { saved = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("UTC")); }
    @After public void restore() { TimeZone.setDefault(saved); }
    private File dir() throws Exception { return tmp.newFolder("probe"); }
    @Test public void writeCreatesDayFileAndMirror() throws Exception {
        File a = dir(), b = tmp.newFolder("mirror");
        ProbeLog.write(a, b, "probe", T0, "hello link");
        String name = "probe-20261214.log";
        assertEquals("10:00:00.000 hello link\n", new String(Files.readAllBytes(new File(a, name).toPath()), StandardCharsets.UTF_8));
        assertEquals("10:00:00.000 hello link\n", new String(Files.readAllBytes(new File(b, name).toPath()), StandardCharsets.UTF_8));
    }
    @Test public void tailMergesProbeAndWatchByTime() throws Exception {
        File d = dir();
        ProbeLog.write(d, null, "probe", T0, "POST-TLS RX ch=0 msg=0x7");
        ProbeLog.write(d, null, "watch", T0 + 1000L, "WATCH DETACHED gearhead=false mode=own");
        ProbeLog.write(d, null, "probe", T0 + 2000L, "proc start v3.1.7");
        assertEquals("-- 20261214\n10:00:00.000 POST-TLS RX ch=0 msg=0x7\n10:00:01.000 [W] WATCH DETACHED gearhead=false mode=own\n10:00:02.000 proc start v3.1.7", ProbeLog.tail(d, 4000));
    }
    @Test public void tailKeepsNewestWithinBudget() throws Exception {
        File d = dir();
        for (int i = 0; i < 300; i++) ProbeLog.write(d, null, "probe", T0 + i * 10L, String.format("evt-%04d padding padding padding", i));
        String t = ProbeLog.tail(d, 600);
        assertTrue(t.contains("evt-0299"));
        assertFalse(t.contains("evt-0000"));
        assertTrue(t.length() <= 600 + 16);
    }
    @Test public void tailSeparatesDays() throws Exception {
        File d = dir();
        ProbeLog.write(d, null, "probe", T0 - DAY, "yesterday line");
        ProbeLog.write(d, null, "probe", T0, "today line");
        assertEquals("-- 20261213\n10:00:00.000 yesterday line\n-- 20261214\n10:00:00.000 today line", ProbeLog.tail(d, 4000));
    }
    @Test public void tailOfEmptyDirSaysSo() throws Exception { assertEquals("no probe log yet", ProbeLog.tail(dir(), 4000)); }
    @Test public void tailScrubsIdentifiers() throws Exception {
        File d = dir();
        ProbeLog.write(d, null, "probe", T0, "accessory mfr=Google sn=ABC123XYZ uri=https://example.com/x mac 00:11:22:33:44:55 ip 192.168.1.20");
        String t = ProbeLog.tail(d, 4000);
        assertTrue(t, t.contains("sn=<ID>") && t.contains("uri=<ID>") && t.contains("<MAC>") && t.contains("<IP>"));
        assertFalse(t, t.contains("ABC123XYZ") || t.contains("example.com") || t.contains("192.168"));
    }
    @Test public void tailCollapsesRepeatedTicks() throws Exception {
        File d = dir();
        String tick = "tick mode=own gearhead=false carConn=0 accessory=false";
        ProbeLog.write(d, null, "watch", T0, tick);
        ProbeLog.write(d, null, "probe", T0 + 1000L, "link event");
        ProbeLog.write(d, null, "watch", T0 + 8000L, tick);
        ProbeLog.write(d, null, "watch", T0 + 16000L, tick);
        ProbeLog.write(d, null, "watch", T0 + 17000L, "WATCH DETACHED gearhead=false mode=own");
        ProbeLog.write(d, null, "watch", T0 + 24000L, tick);
        assertEquals("-- 20261214\n10:00:00.000 [W] " + tick + " (x3 to 10:00:16.000)\n10:00:01.000 link event\n10:00:17.000 [W] WATCH DETACHED gearhead=false mode=own\n10:00:24.000 [W] " + tick, ProbeLog.tail(d, 4000));
    }
    @Test public void tailReadsOnlyNewestThreeDays() throws Exception {
        File d = dir();
        for (int k = 0; k < 5; k++) ProbeLog.write(d, null, k % 2 == 0 ? "probe" : "watch", T0 - k * DAY, "day-" + k);
        String t = ProbeLog.tail(d, 4000);
        assertTrue(t, t.contains("day-0") && t.contains("day-1") && t.contains("day-2"));
        assertFalse(t, t.contains("day-3") || t.contains("day-4"));
    }
    @Test public void abnormalExitsAreTheOnesWorthReporting() {
        assertTrue(ProbeLog.abnormal(5, 400) && ProbeLog.abnormal(6, 400) && ProbeLog.abnormal(12, 400));
        assertTrue(ProbeLog.abnormal(3, 125) && ProbeLog.abnormal(2, 100) && ProbeLog.abnormal(14, 230));
        assertFalse(ProbeLog.abnormal(3, 400) || ProbeLog.abnormal(2, 300));
        assertFalse(ProbeLog.abnormal(4, 100) || ProbeLog.abnormal(10, 100) || ProbeLog.abnormal(16, 100) || ProbeLog.abnormal(1, 100) || ProbeLog.abnormal(99, 100));
    }
    @Test public void exitLineNamesReasons() {
        assertEquals("exit reason=LOW_MEMORY status=0 proc=com.amni.drive importance=400 pss=1234K rss=5678K desc=", ProbeLog.exitLine(3, 0, "com.amni.drive", 400, 1234L, 5678L, null));
        assertEquals("exit reason=CRASH_NATIVE status=11 proc=com.amni.drive importance=125 pss=1K rss=2K desc=native crash", ProbeLog.exitLine(5, 11, "com.amni.drive", 125, 1L, 2L, "native crash"));
        assertTrue(ProbeLog.exitLine(99, 0, "p", 0, 0L, 0L, "").startsWith("exit reason=R99 "));
    }
}
