package com.amni.drive.ui;
import com.amni.drive.helium.HeliumCore;
public final class HeadingFilter {
    public Float held;
    private final float enter, exit, gain, jump;
    private boolean fromGps;
    private boolean trusted;
    public HeadingFilter() { this(null, 2.7f, 1.7f, 0.37f, 77f); }
    public HeadingFilter(Float held, float enter, float exit, float gain, float jump) {
        this.held = held; this.enter = enter; this.exit = exit; this.gain = gain; this.jump = jump;
        this.trusted = held != null;
    }
    public boolean isFromGps() { return fromGps; }
    public Float update(Float bearing, Float speed, Float compass) {
        HeliumCore.HeadingStepOut out = HeliumCore.headingStep(held, fromGps, trusted, bearing, speed, compass, enter, exit, gain, jump);
        if (out != null) { held = out.held; fromGps = out.fromGps; trusted = out.trusted; }
        return held;
    }
    public static float delta(float a, float b) { Float d = HeliumCore.angleDelta(a, b); return d != null ? d : 0f; }
    public static float norm(float a) { Float n = HeliumCore.normDeg(a); return n != null ? n : 0f; }
}
