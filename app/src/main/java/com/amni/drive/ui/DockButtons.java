package com.amni.drive.ui;
import java.util.Arrays;
import java.util.List;
public final class DockButtons {
    public static final int NAV = 1;
    public static final int MEDIA = 2;
    public static final int APPS = 4;
    public static final int VOICE = 8;
    public static final int SWAP = 16;
    public static final int FOCUS = 32;
    public static final int ROLLER_3D = 64;
    public static final int SETTINGS = 128;
    public static final int THEME = 256;
    public static final int PHONE = 512;
    public static final int LAYOUT = 1024;
    public static final int DEFAULT_MASK = NAV | MEDIA | APPS | VOICE | SWAP | FOCUS | SETTINGS | THEME | PHONE | LAYOUT;
    public static final class Entry {
        public final int bit;
        public final String label;
        public Entry(int bit, String label) { this.bit = bit; this.label = label; }
    }
    public static final List<Entry> ALL = Arrays.asList(
        new Entry(NAV, "Nav button"), new Entry(MEDIA, "Media play/pause"),
        new Entry(APPS, "Apps drawer"), new Entry(PHONE, "Car phone"),
        new Entry(VOICE, "Voice button"), new Entry(THEME, "Theme cycle"),
        new Entry(LAYOUT, "Layout cycle"), new Entry(SWAP, "Swap Map <-> Media"),
        new Entry(FOCUS, "Focus mode toggle"), new Entry(ROLLER_3D, "3D spin button"),
        new Entry(SETTINGS, "Settings button")
    );
}
