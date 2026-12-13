package com.amni.drive.launcher;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;
public final class MirrorTouch extends AccessibilityService {
    public static volatile MirrorTouch me;
    @Override protected void onServiceConnected() { me = this; }
    @Override public boolean onUnbind(Intent i) { me = null; return super.onUnbind(i); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || (e.getEventType() != AccessibilityEvent.TYPE_VIEW_FOCUSED && e.getEventType() != AccessibilityEvent.TYPE_VIEW_CLICKED) || Build.VERSION.SDK_INT < 30) return;
        try {
            AccessibilityNodeInfo src = e.getSource();
            if (src == null || !src.isEditable() || src.getWindow() == null) return;
            int disp = src.getWindow().getDisplayId();
            if (disp != 0) CarApps.editorFocused(disp);
        } catch (Throwable ignored) {}
    }
    @Override public void onInterrupt() {}
    public void stroke(List<float[]> pts, long ms) {
        if (pts.isEmpty()) return;
        Path path = new Path();
        path.moveTo(pts.get(0)[0], pts.get(0)[1]);
        for (int i = 1; i < pts.size(); i++) path.lineTo(pts.get(i)[0], pts.get(i)[1]);
        dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null);
    }
}
