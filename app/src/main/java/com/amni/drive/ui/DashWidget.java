package com.amni.drive.ui;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
public enum DashWidget {
    WEATHER("Weather", "W", "Live temp and conditions"),
    TRIP("Trip & Speed", "S", "Speed MPH or route ETA"),
    CLOCK("Big Clock", "T", "Large time"),
    MEDIA_MINI("Quick Media", "M", "Compact play/pause/skip"),
    SHORTCUTS("Quick Apps", "A", "1-tap Spotify / YT / Map"),
    VEHICLE("Car & Link", "C", "GPS and car status"),
    COMPASS("Compass", "N", "Heading direction and bearing");
    public static final List<DashWidget> DEFAULTS = Arrays.asList(WEATHER, TRIP, CLOCK);
    public final String label;
    public final String emoji;
    public final String blurb;
    DashWidget(String label, String emoji, String blurb) { this.label = label; this.emoji = emoji; this.blurb = blurb; }
    public static List<DashWidget> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return DEFAULTS;
        LinkedHashSet<DashWidget> out = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            try { out.add(valueOf(part.trim())); } catch (Throwable ignored) {}
        }
        return out.isEmpty() ? DEFAULTS : new ArrayList<>(out);
    }
}
