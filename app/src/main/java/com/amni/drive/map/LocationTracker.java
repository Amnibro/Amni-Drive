package com.amni.drive.map;
import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import com.amni.drive.StateBox;
import com.amni.drive.launcher.CarEmbed;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
public final class LocationTracker {
    private static final String TAG = "Amni.Loc";
    private final Context app;
    private final LocationManager lm;
    public final StateBox<Location> location = new StateBox<>(null);
    private volatile long lastPrimaryAtMs = 0L;
    private volatile boolean started = false;
    private final Set<Object> owners = Collections.newSetFromMap(new IdentityHashMap<>());
    public LocationTracker(Context context) {
        this.app = context.getApplicationContext();
        this.lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
    }
    public static boolean hasLocationPermission(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private void accept(Location raw, boolean primary) {
        if (raw == null || Double.isNaN(raw.getLatitude()) || Double.isNaN(raw.getLongitude())) return;
        if (Math.abs(raw.getLatitude()) < 1e-5 && Math.abs(raw.getLongitude()) < 1e-5) return;
        long now = SystemClock.elapsedRealtime();
        if (primary) lastPrimaryAtMs = now;
        else if (now - lastPrimaryAtMs < 4_500L) {
            Location prev = location.get();
            if (prev != null && (!raw.hasAccuracy() || raw.getAccuracy() >= prev.getAccuracy() * 0.85f)) return;
        }
        Location prev = location.get();
        if (prev == null) {
            Location first = new Location(raw);
            location.set(first);
            CarEmbed.sendLocation(first);
            Log.i(TAG, "first fix provider=" + first.getProvider() + " acc=" + first.getAccuracy() + "m");
            return;
        }
        float acc = raw.hasAccuracy() && raw.getAccuracy() > 0f ? raw.getAccuracy() : 15f;
        float prevAcc = prev.hasAccuracy() && prev.getAccuracy() > 0f ? prev.getAccuracy() : 15f;
        if (acc > 60f && prevAcc <= 25f && now - lastPrimaryAtMs < 15_000L) return;
        float dist = prev.distanceTo(raw);
        float dtS = Math.max(0.25f, Math.min(15f, (raw.getTime() - prev.getTime()) / 1000f));
        float derivedSpd = dist / dtS;
        float spd = raw.hasSpeed() ? raw.getSpeed() : -1f;
        float deadbandM = Math.min(7.5f, Math.max(2.5f, acc * 0.35f));
        boolean stationary = (spd < 0f || spd < 0.75f) && derivedSpd < 1.1f && dist < deadbandM;
        if (stationary) {
            Location held = new Location(prev);
            held.setTime(raw.getTime());
            held.setSpeed(0f);
            if (acc < prevAcc) held.setAccuracy(acc);
            location.set(held);
            CarEmbed.sendLocation(held);
            return;
        }
        Location clean = new Location(raw);
        if (!clean.hasSpeed() && derivedSpd >= 0.8f) clean.setSpeed(derivedSpd);
        if ((!clean.hasBearing() || clean.getBearing() == 0f || (spd >= 0f && spd <= 1.1f)) && dist >= 2.5f) {
            clean.setBearing(((prev.bearingTo(clean) % 360f) + 360f) % 360f);
        } else if (!clean.hasBearing() && prev.hasBearing()) clean.setBearing(prev.getBearing());
        location.set(clean);
        CarEmbed.sendLocation(clean);
    }
    public void injectCarLocation(double lat, double lon, Float accuracyM, Float speedMps, Float bearingDeg, Double altitudeM) {
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return;
        if (Math.abs(lat) < 1e-5 && Math.abs(lon) < 1e-5) return;
        Location loc = new Location("car-aap");
        loc.setLatitude(lat); loc.setLongitude(lon);
        loc.setTime(System.currentTimeMillis());
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        loc.setAccuracy(accuracyM != null && accuracyM > 0f ? accuracyM : 7f);
        if (speedMps != null && speedMps >= 0f) loc.setSpeed(speedMps);
        if (bearingDeg != null && bearingDeg >= 0f && bearingDeg <= 360f) loc.setBearing(bearingDeg);
        if (altitudeM != null) loc.setAltitude(altitudeM);
        accept(loc, true);
    }
    private final LocationListener primaryListener = new LocationListener() {
        @Override public void onLocationChanged(Location l) { accept(l, true); }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
    };
    private final LocationListener fallbackListener = new LocationListener() {
        @Override public void onLocationChanged(Location l) { accept(l, false); }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
    };
    @SuppressLint("MissingPermission")
    public void start() {
        if (!hasLocationPermission(app) || lm == null) { Log.w(TAG, "start() skipped phone GPS - location permission not granted yet"); return; }
        try {
            List<String> providers = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) providers.add(LocationManager.FUSED_PROVIDER);
            providers.add(LocationManager.GPS_PROVIDER);
            providers.add(LocationManager.NETWORK_PROVIDER);
            providers.add(LocationManager.PASSIVE_PROVIDER);
            Location best = null;
            for (String p : providers) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                } catch (Throwable ignored) {}
            }
            if (best != null && location.get() == null) accept(best, false);
            if (!started) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        if (lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                            lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1000L, 0f, primaryListener, Looper.getMainLooper());
                            lm.getCurrentLocation(LocationManager.FUSED_PROVIDER, null, app.getMainExecutor(), l -> { if (l != null) accept(l, true); });
                        }
                    } catch (Throwable ignored) {}
                }
                try { if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, primaryListener, Looper.getMainLooper()); } catch (Throwable ignored) {}
                try { if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 0f, fallbackListener, Looper.getMainLooper()); } catch (Throwable ignored) {}
                started = true;
            }
        } catch (Throwable t) { Log.w(TAG, "start err: " + t.getMessage()); }
    }
    public void acquire(Object owner) { synchronized (owners) { owners.add(owner); } start(); }
    public void release(Object owner) { boolean empty; synchronized (owners) { owners.remove(owner); empty = owners.isEmpty(); } if (empty) stop(); }
    public void stop() {
        started = false;
        if (lm != null) {
            try { lm.removeUpdates(primaryListener); } catch (Throwable ignored) {}
            try { lm.removeUpdates(fallbackListener); } catch (Throwable ignored) {}
        }
    }
}
