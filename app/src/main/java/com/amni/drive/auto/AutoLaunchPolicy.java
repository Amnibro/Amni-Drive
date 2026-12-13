package com.amni.drive.auto;
import com.amni.drive.helium.HeliumCore;
import java.util.HashMap;
public final class AutoLaunchPolicy {
    public enum Trigger { POWER, BLUETOOTH, USB_CAR, ANDROID_AUTO }
    public static final int BT_CLASS_CAR_AUDIO = 0x0420;
    public static final long COOLDOWN_MS = 10 * 60_000L;
    public static final long REARM_MS = 90_000L;
    public static final class Opts {
        public final boolean onCar, onAnyCharger, onChosenBluetooth;
        public final String carMac;
        public Opts(boolean onCar, boolean onAnyCharger, boolean onChosenBluetooth, String carMac) {
            this.onCar = onCar; this.onAnyCharger = onAnyCharger; this.onChosenBluetooth = onChosenBluetooth; this.carMac = carMac == null ? "" : carMac;
        }
    }
    public static boolean isCarAccessory(String manufacturer, String model) {
        Boolean h = HeliumCore.isCarAccessory(manufacturer, model);
        if (h != null) return h;
        return manufacturer != null && manufacturer.equalsIgnoreCase("Android") && model != null && model.toLowerCase().contains("android auto");
    }
    public static boolean allows(Trigger trigger, Opts o) { return allows(trigger, o, "", -1); }
    public static boolean allows(Trigger trigger, Opts o, String btMac, int btDeviceClass) {
        String mac = btMac == null ? "" : btMac;
        Boolean h = HeliumCore.autoLaunchAllows(trigger.ordinal(), o.onCar, o.onAnyCharger, o.onChosenBluetooth, !o.carMac.trim().isEmpty(), mac.equalsIgnoreCase(o.carMac), btDeviceClass);
        if (h != null) return h;
        return trigger == Trigger.POWER ? o.onAnyCharger : (trigger == Trigger.USB_CAR || trigger == Trigger.ANDROID_AUTO) ? o.onCar : !o.carMac.trim().isEmpty() ? ((o.onCar || o.onChosenBluetooth) && mac.equalsIgnoreCase(o.carMac)) : (o.onCar && btDeviceClass == BT_CLASS_CAR_AUDIO);
    }
    public static final class Gate {
        private final long cooldownMs, rearmMs;
        private long lastLaunch = Long.MIN_VALUE / 2;
        private final HashMap<Trigger, Boolean> armed = new HashMap<>();
        private final HashMap<Trigger, Long> goneAt = new HashMap<>();
        public Gate() { this(COOLDOWN_MS, REARM_MS); }
        public Gate(long cooldownMs, long rearmMs) { this.cooldownMs = cooldownMs; this.rearmMs = rearmMs; }
        public void disconnected(Trigger t, long now) { goneAt.put(t, now); }
        public boolean connected(Trigger t, long now) {
            Long gone = goneAt.remove(t);
            if (gone != null && now - gone >= rearmMs) armed.put(t, true);
            if (Boolean.FALSE.equals(armed.get(t))) return false;
            if (now - lastLaunch < cooldownMs) return false;
            lastLaunch = now;
            armed.put(t, false);
            return true;
        }
    }
}
