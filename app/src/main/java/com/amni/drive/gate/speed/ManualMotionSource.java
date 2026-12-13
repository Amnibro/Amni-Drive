package com.amni.drive.gate.speed;
import com.amni.drive.StateBox;
public final class ManualMotionSource {
    public final StateBox<MotionSample> sample = new StateBox<>(new MotionSample(0f, 0f, true, System.currentTimeMillis()));
    public void setParked(boolean parked) {
        sample.set(new MotionSample(parked ? 0f : 5f, 0f, parked ? Boolean.TRUE : null, System.currentTimeMillis()));
    }
}
