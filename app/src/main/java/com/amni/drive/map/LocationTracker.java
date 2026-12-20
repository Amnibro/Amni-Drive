package com.amni.drive.map;
import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarEmbed;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
public final class LocationTracker implements SensorEventListener {
    private static final String TAG = "Amni.Loc";
    private final Context app;
    private final LocationManager lm;
    private final SensorManager sm;
    private final Handler main = new Handler(Looper.getMainLooper());
    public final StateBox<Location> location = new StateBox<>(null);
    private volatile long lastPrimaryAtMs = 0L;
    private volatile long lastAcceptedAtMs = 0L;
    private volatile boolean started = false;
    private volatile boolean hasLinAccel = false;
    private volatile float imuEma = 0f;
    private volatile float imuPeak = 0f;
    private volatile int pollTierMs = 1000;
    private volatile int pendingPollTier = 1000;
    private volatile int pendingPollHits = 0;
    private volatile int spikeStreak = 0;
    private final Set<Object> owners = Collections.newSetFromMap(new IdentityHashMap<>());
    public LocationTracker(Context context) {
        this.app = context.getApplicationContext();
        this.lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        this.sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
    }
    public static boolean hasLocationPermission(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length < 3) return;
        float ax = event.values[0], ay = event.values[1], az = event.values[2];
        float mag = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        imuEma = imuEma * 0.72f + mag * 0.28f;
        if (mag > imuPeak) imuPeak = mag;
        if (mag >= 0.70f && pollTierMs > 1000) applyPollTier(1000);
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    @SuppressLint("MissingPermission")
    private void requestTier(int tierMs) {
        if (lm == null || !hasLocationPermission(app)) return;
        float minDist = tierMs >= 5000 ? 7f : tierMs >= 3500 ? 5f : tierMs >= 2500 ? 15f : 1f;
        long netMs = Math.max(4000L, tierMs * 2L);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { if (lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, tierMs, minDist, primaryListener, Looper.getMainLooper()); } catch (Throwable ignored) {}
        }
        try { if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, tierMs, minDist, primaryListener, Looper.getMainLooper()); } catch (Throwable ignored) {}
        try { if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, netMs, Math.max(10f, minDist * 2f), fallbackListener, Looper.getMainLooper()); } catch (Throwable ignored) {}
    }
    private void applyPollTier(int targetMs) {
        if (!started || lm == null || !hasLocationPermission(app)) return;
        int tier = targetMs >= 5000 ? 5000 : targetMs >= 3500 ? 3500 : targetMs >= 2500 ? 2500 : 1000;
        if (tier == pollTierMs) { pendingPollTier = tier; pendingPollHits = 0; return; }
        if (tier > pollTierMs) {
            pendingPollHits = pendingPollTier == tier ? pendingPollHits + 1 : 1;
            pendingPollTier = tier;
            if (pendingPollHits < 2) return;
        }
        pollTierMs = tier;
        pendingPollTier = tier;
        pendingPollHits = 0;
        main.post(() -> {
            if (!started || lm == null) return;
            try { lm.removeUpdates(primaryListener); } catch (Throwable ignored) {}
            try { lm.removeUpdates(fallbackListener); } catch (Throwable ignored) {}
            requestTier(tier);
        });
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
            lastAcceptedAtMs = now;
            spikeStreak = 0;
            location.set(first);
            CarEmbed.sendLocation(first);
            Log.i(TAG, "first fix provider=" + first.getProvider() + " acc=" + first.getAccuracy() + "m");
            return;
        }
        float acc = raw.hasAccuracy() && raw.getAccuracy() > 0f ? raw.getAccuracy() : 15f;
        float prevAcc = prev.hasAccuracy() && prev.getAccuracy() > 0f ? prev.getAccuracy() : 15f;
        if (acc > 55f && prevAcc <= 25f && now - lastPrimaryAtMs < 15_000L) return;
        double dtS = lastAcceptedAtMs > 0L ? Math.max(0.25, Math.min(30.0, (now - lastAcceptedAtMs) / 1000.0)) : Math.max(0.25, Math.min(30.0, (raw.getTime() - prev.getTime()) / 1000.0));
        double imuVal = Math.max(imuPeak, imuEma);
        imuPeak = imuEma;
        double[] outD = new double[3];
        int[] outI = new int[2];
        HeliumCore.momentumFixGate(prev.getLatitude(), prev.getLongitude(), prev.hasSpeed() ? prev.getSpeed() : 0.0, prev.hasBearing() ? prev.getBearing() : 0.0, raw.getLatitude(), raw.getLongitude(), raw.hasSpeed() ? raw.getSpeed() : -1.0, acc, dtS, imuVal, hasLinAccel, spikeStreak, outD, outI);
        if (outI[0] < 0) {
            spikeStreak++;
            applyPollTier(1000);
            return;
        }
        spikeStreak = 0;
        lastAcceptedAtMs = now;
        applyPollTier(outI[1]);
        if (outI[0] == 0) {
            Location held = new Location(prev);
            held.setTime(raw.getTime());
            held.setElapsedRealtimeNanos(raw.getElapsedRealtimeNanos());
            held.setSpeed(0f);
            if (acc < prevAcc) held.setAccuracy(acc);
            location.set(held);
            CarEmbed.sendLocation(held);
            return;
        }
        Location clean = new Location(raw);
        clean.setLatitude(outD[0]);
        clean.setLongitude(outD[1]);
        clean.setSpeed((float) outD[2]);
        float dist = prev.distanceTo(clean);
        float spd = (float) outD[2];
        if ((!clean.hasBearing() || clean.getBearing() == 0f || spd <= 1.1f) && dist >= 2.5f) {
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
                pollTierMs = 1000;
                pendingPollTier = 1000;
                pendingPollHits = 0;
                spikeStreak = 0;
                if (sm != null) {
                    try {
                        Sensor lin = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
                        hasLinAccel = lin != null && sm.registerListener(this, lin, SensorManager.SENSOR_DELAY_NORMAL, 500_000);
                    } catch (Throwable ignored) { hasLinAccel = false; }
                }
                requestTier(1000);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        if (lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                            lm.getCurrentLocation(LocationManager.FUSED_PROVIDER, null, app.getMainExecutor(), l -> { if (l != null) accept(l, true); });
                        }
                    } catch (Throwable ignored) {}
                }
                started = true;
            }
        } catch (Throwable t) { Log.w(TAG, "start err: " + t.getMessage()); }
    }
    public void acquire(Object owner) { synchronized (owners) { owners.add(owner); } start(); }
    public void release(Object owner) { boolean empty; synchronized (owners) { owners.remove(owner); empty = owners.isEmpty(); } if (empty) stop(); }
    public void stop() {
        started = false;
        hasLinAccel = false;
        if (sm != null) { try { sm.unregisterListener(this); } catch (Throwable ignored) {} }
        if (lm != null) {
            try { lm.removeUpdates(primaryListener); } catch (Throwable ignored) {}
            try { lm.removeUpdates(fallbackListener); } catch (Throwable ignored) {}
        }
    }
}
