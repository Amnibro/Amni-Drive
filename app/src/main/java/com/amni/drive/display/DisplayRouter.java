package com.amni.drive.display;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;
import java.util.ArrayList;
import java.util.List;
public final class DisplayRouter {
    private final DisplayManager dm;
    public DisplayRouter(Context context) {
        this.dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
    }
    public List<DisplayInfo> displays() {
        List<DisplayInfo> out = new ArrayList<>();
        if (dm == null) return out;
        for (Display d : dm.getDisplays()) {
            DisplayRole role = d.getDisplayId() == Display.DEFAULT_DISPLAY ? DisplayRole.PRIMARY_DRIVER : DisplayRole.REAR_PASSENGER;
            String n = d.getName();
            out.add(new DisplayInfo(d.getDisplayId(), role, n != null ? n : "display-" + d.getDisplayId()));
        }
        return out;
    }
    public Integer rearDisplayId() {
        for (DisplayInfo info : displays()) if (info.role == DisplayRole.REAR_PASSENGER) return info.displayId;
        return null;
    }
}
