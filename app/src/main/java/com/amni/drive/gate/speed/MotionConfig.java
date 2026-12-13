package com.amni.drive.gate.speed;
public final class MotionConfig {
    public final float movingThresholdMps;
    public final int movingSamples;
    public final int stoppedSamples;
    public final float maxAccuracyMps;
    public MotionConfig() { this(1.8f, 1, 3, 5f); }
    public MotionConfig(float movingThresholdMps, int movingSamples, int stoppedSamples, float maxAccuracyMps) {
        this.movingThresholdMps = movingThresholdMps;
        this.movingSamples = movingSamples;
        this.stoppedSamples = stoppedSamples;
        this.maxAccuracyMps = maxAccuracyMps;
    }
}
