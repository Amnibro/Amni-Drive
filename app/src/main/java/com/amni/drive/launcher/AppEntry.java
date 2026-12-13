package com.amni.drive.launcher;
import com.amni.drive.gate.AppCategory;
public final class AppEntry {
    public final String packageName, activityName, label;
    public final AppCategory category;
    public AppEntry(String packageName, String activityName, String label, AppCategory category) {
        this.packageName = packageName; this.activityName = activityName; this.label = label; this.category = category;
    }
}
