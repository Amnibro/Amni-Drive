package com.amni.drive.ui
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
class PermissionGuideTest {
    private val G = PermissionGuide.Id.values()
    @Test fun oldAndroidDropsNotificationAndBluetoothSteps() {
        val ids = PermissionGuide.items(29).map { it.id }
        assertFalse(PermissionGuide.Id.NOTIFICATIONS in ids)
        assertFalse(PermissionGuide.Id.NEARBY in ids)
        assertTrue(PermissionGuide.Id.LOCATION in ids)
    }
    @Test fun android13HasEveryStepOnce() {
        val ids = PermissionGuide.items(34).map { it.id }
        assertEquals(G.size, ids.size)
        assertEquals(ids.size, ids.toSet().size)
    }
    @Test fun runtimePromptsOnlyForRuntimePermissions() {
        assertTrue(PermissionGuide.runtimePerms(PermissionGuide.Id.LOCATION, 34)!!.contains("android.permission.ACCESS_FINE_LOCATION"))
        assertEquals(listOf("android.permission.BLUETOOTH_CONNECT"), PermissionGuide.runtimePerms(PermissionGuide.Id.NEARBY, 34)!!.toList())
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.NEARBY, 30))
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.OVERLAY, 34))
        assertNull(PermissionGuide.runtimePerms(PermissionGuide.Id.BATTERY, 34))
    }
    @Test fun summaryCountsGrantedSkippedAndPending() {
        val s = PermissionGuide.summarize(listOf(true to false, false to true, false to false, true to true))
        assertEquals(2, s.granted); assertEquals(1, s.skipped); assertEquals(4, s.total); assertEquals(1, s.pending)
        assertFalse(s.done)
        assertTrue(PermissionGuide.summarize(listOf(true to false, false to true)).done)
    }
    @Test fun nextSkipsGrantedAndSkipped() {
        val items = listOf("a", "b", "c")
        assertEquals("c", PermissionGuide.nextPending(items, { it == "a" }, { it == "b" }))
        assertNull(PermissionGuide.nextPending(items, { true }, { false }))
    }
}
