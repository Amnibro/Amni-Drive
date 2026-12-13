package com.amni.drive.display;
public final class DisplayInfo {
    public final int displayId;
    public final DisplayRole role;
    public final String name;
    public DisplayInfo(int displayId, DisplayRole role, String name) {
        this.displayId = displayId;
        this.role = role;
        this.name = name;
    }
}
