package com.amni.drive.auto;
import com.amni.drive.auto.AutoLaunchPolicy.Trigger;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public final class AutoLaunchPolicyTest {
    private final AutoLaunchPolicy.Opts defaults = new AutoLaunchPolicy.Opts(true, false, false, "");
    @Test public void plainChargingNeverLaunchesByDefault() { assertFalse(AutoLaunchPolicy.allows(Trigger.POWER, defaults)); }
    @Test public void anyChargerOnlyWhenExplicitlyEnabled() { assertTrue(AutoLaunchPolicy.allows(Trigger.POWER, new AutoLaunchPolicy.Opts(true, true, false, ""))); }
    @Test public void carSignalsLaunchByDefault() {
        assertTrue(AutoLaunchPolicy.allows(Trigger.ANDROID_AUTO, defaults));
        assertTrue(AutoLaunchPolicy.allows(Trigger.USB_CAR, defaults));
    }
    @Test public void carSignalsOffWhenUserTurnsThemOff() {
        AutoLaunchPolicy.Opts o = new AutoLaunchPolicy.Opts(false, false, false, "");
        assertFalse(AutoLaunchPolicy.allows(Trigger.ANDROID_AUTO, o));
        assertFalse(AutoLaunchPolicy.allows(Trigger.USB_CAR, o));
    }
    @Test public void headphonesNeverTriggerWithoutAChosenCar() {
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, defaults, "AA:BB", 0x0418));
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, new AutoLaunchPolicy.Opts(true, false, true, ""), "AA:BB", 0x0418));
        assertTrue(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, defaults, "AA:BB", AutoLaunchPolicy.BT_CLASS_CAR_AUDIO));
    }
    @Test public void chosenCarMacMustMatch() {
        AutoLaunchPolicy.Opts o = new AutoLaunchPolicy.Opts(true, false, false, "11:22");
        assertTrue(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, o, "11:22", 0));
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, o, "33:44", AutoLaunchPolicy.BT_CLASS_CAR_AUDIO));
    }
    @Test public void accessoryMatchesAndroidAutoHeadUnitOnly() {
        assertTrue(AutoLaunchPolicy.isCarAccessory("Android", "Android Auto"));
        assertFalse(AutoLaunchPolicy.isCarAccessory("Acme", "Charger"));
        assertFalse(AutoLaunchPolicy.isCarAccessory(null, null));
    }
    @Test public void flappingChargerDoesNotRelaunch() {
        AutoLaunchPolicy.Gate g = new AutoLaunchPolicy.Gate();
        assertTrue(g.connected(Trigger.POWER, 0L));
        for (int i = 1; i <= 20; i++) {
            long t = i * 20_000L;
            g.disconnected(Trigger.POWER, t);
            assertFalse(g.connected(Trigger.POWER, t + 5_000L));
        }
    }
    @Test public void relaunchesOnlyAfterRealDisconnectAndCooldown() {
        AutoLaunchPolicy.Gate g = new AutoLaunchPolicy.Gate();
        assertTrue(g.connected(Trigger.ANDROID_AUTO, 0L));
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 1_000L));
        g.disconnected(Trigger.ANDROID_AUTO, 60_000L);
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 70_000L));
        g.disconnected(Trigger.ANDROID_AUTO, 80_000L);
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 80_000L + AutoLaunchPolicy.REARM_MS));
        g.disconnected(Trigger.ANDROID_AUTO, 700_000L);
        assertTrue(g.connected(Trigger.ANDROID_AUTO, 700_000L + AutoLaunchPolicy.REARM_MS));
    }
    @Test public void differentTriggersShareTheCooldown() {
        AutoLaunchPolicy.Gate g = new AutoLaunchPolicy.Gate();
        assertTrue(g.connected(Trigger.USB_CAR, 0L));
        assertFalse(g.connected(Trigger.BLUETOOTH, 30_000L));
    }
}
