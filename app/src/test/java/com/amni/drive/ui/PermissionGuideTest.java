package com.amni.drive.ui;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
public final class PermissionGuideTest {
    private static final PermissionGuide.Id[] G = PermissionGuide.Id.values();
    @Test public void oldAndroidDropsNotificationAndBluetoothSteps() {
        List<PermissionGuide.Id> ids = new ArrayList<>();
        for (PermissionGuide.Item it : PermissionGuide.items(29)) ids.add(it.id);
        assertFalse(ids.contains(PermissionGuide.Id.NOTIFICATIONS));
        assertFalse(ids.contains(PermissionGuide.Id.NEARBY));
        assertTrue(ids.contains(PermissionGuide.Id.LOCATION));
    }
    @Test public void android13HasEveryStepOnce() {
        List<PermissionGuide.Id> ids = new ArrayList<>();
        for (PermissionGuide.Item it : PermissionGuide.items(34)) ids.add(it.id);
        assertEquals(G.length, ids.size());
        assertEquals(ids.size(), new HashSet<>(ids).size());
    }
    @Test public void runtimePromptsOnlyForRuntimePermissions() {
        assertTrue(Arrays.asList(PermissionGuide.runtimePerms(PermissionGuide.Id.LOCATION, 34)).contains("android.permission.ACCESS_FINE_LOCATION"));
        assertEquals(Collections.singletonList("android.permission.BLUETOOTH_CONNECT"), Arrays.asList(PermissionGuide.runtimePerms(PermissionGuide.Id.NEARBY, 34)));
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.NEARBY, 30));
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.OVERLAY, 34));
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.BATTERY, 34));
    }
    @Test public void summaryCountsGrantedSkippedAndPending() {
        PermissionGuide.Summary s = PermissionGuide.summarize(Arrays.asList(new boolean[] { true, false }, new boolean[] { false, true }, new boolean[] { false, false }, new boolean[] { true, true }));
        assertEquals(2, s.granted); assertEquals(1, s.skipped); assertEquals(4, s.total); assertEquals(1, s.pending());
        assertFalse(s.done());
        assertTrue(PermissionGuide.summarize(Arrays.asList(new boolean[] { true, false }, new boolean[] { false, true })).done());
    }
    @Test public void nextSkipsGrantedAndSkipped() {
        List<String> items = Arrays.asList("a", "b", "c");
        assertEquals("c", PermissionGuide.nextPending(items, x -> "a".equals(x), x -> "b".equals(x)));
        assertNull(PermissionGuide.nextPending(items, x -> true, x -> false));
    }
}
