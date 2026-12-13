package com.amni.drive.gate;
public enum DriveState {
    PARKED, IDLING, MOVING, UNKNOWN;
    public boolean isParked() { return this == PARKED; }
}
