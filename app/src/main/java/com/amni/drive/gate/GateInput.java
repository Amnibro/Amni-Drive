package com.amni.drive.gate;
public final class GateInput {
    public final AppCategory category;
    public final GatePolicy policy;
    public final DriveState driveState;
    public final boolean masterEnabled;
    public final boolean passengerConfirmed;
    public GateInput(AppCategory category, GatePolicy policy, DriveState driveState, boolean masterEnabled, boolean passengerConfirmed) {
        this.category = category;
        this.policy = policy;
        this.driveState = driveState;
        this.masterEnabled = masterEnabled;
        this.passengerConfirmed = passengerConfirmed;
    }
}
