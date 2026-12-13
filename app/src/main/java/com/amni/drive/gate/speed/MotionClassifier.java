package com.amni.drive.gate.speed;
import com.amni.drive.gate.DriveState;
import com.amni.drive.helium.HeliumCore;
public final class MotionClassifier {
    private final MotionConfig cfg;
    private DriveState state = DriveState.UNKNOWN;
    private int movingCount = 0;
    private int stoppedCount = 0;
    public MotionClassifier() { this(new MotionConfig()); }
    public MotionClassifier(MotionConfig cfg) { this.cfg = cfg; }
    public DriveState current() { return state; }
    public DriveState update(MotionSample s) {
        Integer packed = HeliumCore.motionStep(state.ordinal(), movingCount, stoppedCount, Boolean.TRUE.equals(s.gearParked), s.speedMps, s.accuracyMps, cfg.movingSamples, cfg.stoppedSamples, cfg.movingThresholdMps, cfg.maxAccuracyMps);
        if (packed != null) {
            int p = packed;
            int ord = (p >>> 16) & 0xFF;
            DriveState[] vals = DriveState.values();
            state = ord < vals.length ? vals[ord] : DriveState.UNKNOWN;
            movingCount = (p >>> 8) & 0xFF;
            stoppedCount = p & 0xFF;
            return state;
        }
        if (Boolean.TRUE.equals(s.gearParked)) {
            movingCount = 0;
            stoppedCount = cfg.stoppedSamples;
            state = DriveState.PARKED;
            return state;
        }
        if (s.speedMps == null || (s.accuracyMps != null && s.accuracyMps > cfg.maxAccuracyMps)) {
            state = state == DriveState.PARKED ? DriveState.PARKED : DriveState.UNKNOWN;
            return state;
        }
        if (s.speedMps > cfg.movingThresholdMps) {
            movingCount = Math.min(255, movingCount + 1);
            stoppedCount = 0;
            if (movingCount >= cfg.movingSamples) state = DriveState.MOVING;
        } else {
            stoppedCount = Math.min(255, stoppedCount + 1);
            movingCount = 0;
            if (stoppedCount >= cfg.stoppedSamples) state = DriveState.IDLING;
        }
        return state;
    }
}
