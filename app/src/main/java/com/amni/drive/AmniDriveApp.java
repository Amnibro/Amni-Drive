package com.amni.drive;
import android.app.Application;
import android.os.Build;
import com.amni.drive.auto.CarConnectionService;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.diag.CrashReporter;
import com.amni.drive.diag.PerfCounters;
import com.amni.drive.diag.ProbeLog;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.launcher.CarMirror;
import com.amni.drive.map.LocationTracker;
import com.amni.drive.map.TileStore;
import com.amni.drive.media.CarDisconnectPause;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.ui.AmniMapStudio;
import com.amni.drive.ui.ThemeStore;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.wire.AaCertStore;
import com.amni.drive.wire.AaPostTls;
import com.amni.drive.wire.AaSessionWatchService;
import com.amni.drive.wire.CarLink;
import com.amni.drive.wire.CarSession;
import com.amni.drive.wire.MeshDevBridgeService;
import com.amni.drive.wire.PhoneAudioMute;
import java.util.concurrent.atomic.AtomicLong;
public final class AmniDriveApp extends Application {
    public ConfigStore configStore;
    public ThemeStore themeStore;
    public TileStore tileStore;
    public LocationTracker tracker;
    private boolean isCrashProcess() {
        String pn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? getProcessName() : "";
        return pn != null && pn.endsWith(":crash");
    }
    @Override public void onCreate() {
        super.onCreate();
        if (isCrashProcess()) return;
        PerfCounters.init(this);
        CrashReporter.install(this);
        CrashReporter.breadcrumb("App", "onCreate v" + BuildConfig.VERSION_NAME);
        Bg.io(() -> { String why = ProbeLog.processStart(this); if (why != null) CrashReporter.restartNotice(this, why); });
        configStore = new ConfigStore(this);
        themeStore = new ThemeStore(this);
        tileStore = new TileStore(this);
        CarEngine.init(this);
        CarSession.app = this;
        CarDisconnectPause.install(this);
        PhoneAudioMute.init(this);
        CarMirror.setup(this);
        CarEngine.ensure(this);
        tracker = new LocationTracker(this);
        AmniMapStudio.ensureLoaded(this);
        AtomicLong lastLocTs = new AtomicLong(0L);
        AaPostTls.carSensors.listen(sens -> {
            if (sens == null || sens.location == null) return;
            AaPostTls.CarLocation cl = sens.location;
            if (lastLocTs.getAndSet(cl.receivedAtMs) != cl.receivedAtMs) {
                tracker.injectCarLocation(cl.lat, cl.lon, cl.accuracyM, cl.speedMps != null ? cl.speedMps : sens.speedMps, cl.bearingDeg, cl.altitudeM);
            }
        });
        CarApps.probe();
        Bg.io(() -> { try { AaCertStore.ensureReady(this); } catch (Throwable ignored) {} });
        Bg.io(() -> { try { OtaUpdater.checkIfDue(this); } catch (Throwable ignored) {} });
        Bg.io(() -> { try { configStore.applyGateOffDefaultOnce(); } catch (Throwable ignored) {} });
        try { CarLink.start(this); } catch (Throwable ignored) {}
        try { CarConnectionService.start(this); } catch (Throwable ignored) {}
        try { AaSessionWatchService.start(this); } catch (Throwable ignored) {}
        Bg.io(() -> { try { if (configStore.current().meshBridgeEnabled) MeshDevBridgeService.start(this); } catch (Throwable ignored) {} });
        try { MediaSessionBridge.start(this); } catch (Throwable ignored) {}
    }
}
