package com.amni.drive.gate.speed;
public final class MotionSample {
    public final Float speedMps;
    public final Float accuracyMps;
    public final Boolean gearParked;
    public final long ts;
    public MotionSample(Float speedMps, Float accuracyMps, Boolean gearParked, long ts) {
        this.speedMps = speedMps;
        this.accuracyMps = accuracyMps;
        this.gearParked = gearParked;
        this.ts = ts;
    }
}
