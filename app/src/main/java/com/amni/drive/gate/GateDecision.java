package com.amni.drive.gate;
public final class GateDecision {
    public final boolean allow;
    public final boolean requiresConfirm;
    public final boolean warn;
    public final String reason;
    public GateDecision(boolean allow, boolean requiresConfirm, boolean warn, String reason) {
        this.allow = allow;
        this.requiresConfirm = requiresConfirm;
        this.warn = warn;
        this.reason = reason;
    }
}
