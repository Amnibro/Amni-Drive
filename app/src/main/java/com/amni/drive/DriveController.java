package com.amni.drive;
import android.content.Context;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.display.DisplayRole;
import com.amni.drive.display.DisplayRouter;
import com.amni.drive.gate.DriveState;
import com.amni.drive.gate.GateDecision;
import com.amni.drive.gate.GateManager;
import com.amni.drive.gate.speed.ManualMotionSource;
import com.amni.drive.gate.speed.MotionClassifier;
import com.amni.drive.gate.speed.MotionConfig;
import com.amni.drive.launcher.AppEntry;
import com.amni.drive.launcher.AppInventory;
import com.amni.drive.launcher.AppLauncher;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.launcher.CarEmbed;
import java.util.List;
public final class DriveController {
    private final Context app;
    private final ConfigStore store;
    public final ManualMotionSource manual = new ManualMotionSource();
    private final MotionClassifier classifier = new MotionClassifier(new MotionConfig());
    private final DisplayRouter router;
    private final AppLauncher launcher;
    private final AppInventory inventory;
    public final StateBox<Boolean> passengerConfirmed = new StateBox<>(false);
    public final StateBox<DriveState> driveState = new StateBox<>(DriveState.UNKNOWN);
    public DriveController(Context context, ConfigStore store) {
        this.app = context.getApplicationContext();
        this.store = store;
        this.router = new DisplayRouter(app);
        this.launcher = new AppLauncher(app);
        this.inventory = new AppInventory(app);
        manual.sample.listen(s -> { if (s != null) driveState.set(classifier.update(s)); });
    }
    public StateBox<DriveConfig> config() { return store.config; }
    public List<AppEntry> appsSync() { return inventory.loadSync(); }
    public void confirmPassenger() { passengerConfirmed.set(true); }
    public void clearPassenger() { passengerConfirmed.set(false); }
    public Integer rearDisplayId() { return router.rearDisplayId(); }
    public void setDriverGate(boolean enabled) { store.setDriver(enabled); store.setMaster(enabled); }
    public boolean launchRear(AppEntry entry) {
        Integer rearId = rearDisplayId();
        if (rearId == null) return false;
        launcher.launch(entry, rearId);
        return true;
    }
    public GateDecision onLaunch(AppEntry entry, DriveConfig cfg, DriveState state, boolean passenger, Integer surfaceDisplayId) {
        Integer rearId = cfg.autoRouteRearDisplay ? rearDisplayId() : null;
        boolean useRear = entry.category.distracting && rearId != null && surfaceDisplayId == null;
        DisplayRole role = useRear ? DisplayRole.REAR_PASSENGER : DisplayRole.PRIMARY_DRIVER;
        GateDecision decision = GateManager.decide(GateManager.input(entry.category, role, state, cfg, passenger));
        if (decision.allow) {
            if (surfaceDisplayId != null) {
                String slot = CarEmbed.MAP_PKG.equals(entry.packageName) ? CarApps.MAP : CarApps.MEDIA;
                CarApps.probe();
                if (Boolean.TRUE.equals(CarApps.ready.get())) {
                    CarApps.open(app, slot, entry.packageName);
                    CarEmbed.slot(entry.packageName, entry.label, surfaceDisplayId, slot);
                } else if (CarEmbed.supports(app, entry.packageName)) CarEmbed.open(app, entry, surfaceDisplayId);
            } else launcher.launch(entry, useRear ? rearId : null);
        }
        return decision;
    }
}
