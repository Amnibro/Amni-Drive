package com.amni.drive.gate;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.diag.PerfCounters;
import com.amni.drive.display.DisplayRole;
public final class GateManager {
    public static GateDecision decide(GateInput input) {
        PerfCounters.geoGate.incrementAndGet();
        PerfCounters.maybeFlush();
        return new GateDecision(true, false, false, "no locks");
    }
    public static GatePolicy policyFor(DisplayRole role, DriveConfig cfg) {
        boolean g = role == DisplayRole.PRIMARY_DRIVER ? cfg.driverGateEnabled : role == DisplayRole.REAR_PASSENGER ? cfg.rearGateEnabled : cfg.driverGateEnabled;
        return new GatePolicy(g);
    }
    public static GateInput input(AppCategory cat, DisplayRole role, DriveState state, DriveConfig cfg, boolean passengerConfirmed) {
        return new GateInput(cat, policyFor(role, cfg), state, cfg.masterGateEnabled, passengerConfirmed);
    }
}
