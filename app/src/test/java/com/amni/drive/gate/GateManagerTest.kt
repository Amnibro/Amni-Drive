package com.amni.drive.gate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class GateManagerTest {
    @Test fun everythingAllowedEverywhere() {
        for (cat in AppCategory.entries) for (state in DriveState.entries) for (g in listOf(true, false)) for (m in listOf(true, false)) for (pc in listOf(true, false)) {
            val d = GateManager.decide(GateInput(cat, GatePolicy(g), state, m, pc))
            assertTrue(d.allow)
            assertFalse(d.requiresConfirm)
        }
    }
}
