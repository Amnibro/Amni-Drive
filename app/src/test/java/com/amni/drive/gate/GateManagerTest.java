package com.amni.drive.gate;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public final class GateManagerTest {
    @Test public void everythingAllowedEverywhere() {
        boolean[] bs = { true, false };
        for (AppCategory cat : AppCategory.values()) {
            for (DriveState state : DriveState.values()) {
                for (boolean g : bs) for (boolean m : bs) for (boolean pc : bs) {
                    GateDecision d = GateManager.decide(new GateInput(cat, new GatePolicy(g), state, m, pc));
                    assertTrue(d.allow);
                    assertFalse(d.requiresConfirm);
                }
            }
        }
    }
}
