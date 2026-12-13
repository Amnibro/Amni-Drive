package com.amni.drive.media;
import com.amni.drive.StateBox;
public final class MessageFeed {
    public static final StateBox<IncomingMsg> latest = new StateBox<>(null);
    private static volatile String lastKey = "";
    public static void post(IncomingMsg m, String key) {
        if (key != null && key.equals(lastKey)) return;
        lastKey = key != null ? key : "";
        latest.set(m);
    }
    public static void dismiss() { latest.set(null); }
}
