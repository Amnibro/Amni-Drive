package com.amni.drive.wire;
import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import com.amni.drive.StateBox;
public final class CarLink {
    public static final int CONNECTION_TYPE_NOT_CONNECTED = 0, CONNECTION_TYPE_NATIVE = 1, CONNECTION_TYPE_PROJECTION = 2;
    public static final StateBox<Integer> type = new StateBox<>(CONNECTION_TYPE_NOT_CONNECTED);
    private static volatile boolean started;
    public static boolean isProjecting() { return type.get() == CONNECTION_TYPE_PROJECTION || CarSession.live.get(); }
    public static boolean isConnected() { return type.get() != CONNECTION_TYPE_NOT_CONNECTED || CarSession.live.get(); }
    public static synchronized void start(Context ctx) {
        if (started) return;
        started = true;
        Context app = ctx.getApplicationContext();
        UiModeManager um = (UiModeManager) app.getSystemService(Context.UI_MODE_SERVICE);
        if (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR) type.set(CONNECTION_TYPE_NATIVE);
        CarSession.live.listen(live -> {
            if (Boolean.TRUE.equals(live)) type.set(CONNECTION_TYPE_PROJECTION);
            else {
                UiModeManager u = (UiModeManager) app.getSystemService(Context.UI_MODE_SERVICE);
                type.set(u != null && u.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR ? CONNECTION_TYPE_NATIVE : CONNECTION_TYPE_NOT_CONNECTED);
            }
        });
    }
}
