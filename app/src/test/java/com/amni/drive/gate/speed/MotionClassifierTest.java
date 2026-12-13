package com.amni.drive.gate.speed;
import com.amni.drive.gate.DriveState;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public final class MotionClassifierTest {
    private static MotionSample s(Float speed, Float acc, Boolean parked) { return new MotionSample(speed, acc, parked, 0L); }
    @Test public void gearParkedIsParked() { assertEquals(DriveState.PARKED, new MotionClassifier().update(s(null, 1f, true))); }
    @Test public void singleFastSampleLocksToMovingImmediately() { assertEquals(DriveState.MOVING, new MotionClassifier().update(s(10f, 1f, null))); }
    @Test public void threeStoppedSamplesRelaxToIdling() {
        MotionClassifier c = new MotionClassifier();
        c.update(s(0f, 1f, null)); c.update(s(0f, 1f, null));
        assertEquals(DriveState.IDLING, c.update(s(0f, 1f, null)));
    }
    @Test public void nullSpeedIsUnknownNotParked() { assertEquals(DriveState.UNKNOWN, new MotionClassifier().update(s(null, 1f, null))); }
    @Test public void badAccuracyFailsClosed() {
        MotionClassifier c = new MotionClassifier(new MotionConfig(1.8f, 1, 3, 3f));
        c.update(s(10f, 1f, null));
        assertEquals(DriveState.UNKNOWN, c.update(s(0.5f, 50f, null)));
    }
    @Test public void movingUnlocksOnlyAfterStopDebounce() {
        MotionClassifier c = new MotionClassifier();
        c.update(s(10f, 1f, null));
        assertEquals(DriveState.MOVING, c.update(s(0f, 1f, null)));
        c.update(s(0f, 1f, null));
        assertEquals(DriveState.IDLING, c.update(s(0f, 1f, null)));
    }
}
