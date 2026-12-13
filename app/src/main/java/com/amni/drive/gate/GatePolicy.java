package com.amni.drive.gate;
public final class GatePolicy {
    public static final GatePolicy GATED = new GatePolicy(true);
    public static final GatePolicy UNGATED = new GatePolicy(false);
    public final boolean gateDistracting;
    public GatePolicy(boolean gateDistracting) { this.gateDistracting = gateDistracting; }
}
