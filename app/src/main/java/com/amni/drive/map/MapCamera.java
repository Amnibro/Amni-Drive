package com.amni.drive.map;
public final class MapCamera {
    public final double lat, lon, zoom;
    public final boolean northUp, tilt;
    public MapCamera(double lat, double lon) { this(lat, lon, 15.0, false, true); }
    public MapCamera(double lat, double lon, double zoom, boolean northUp, boolean tilt) {
        this.lat = lat; this.lon = lon; this.zoom = zoom; this.northUp = northUp; this.tilt = tilt;
    }
}
