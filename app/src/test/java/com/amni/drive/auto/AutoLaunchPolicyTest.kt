package com.amni.drive.auto
import com.amni.drive.auto.AutoLaunchPolicy.Trigger
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLaunchPolicyTest {
    private val defaults = AutoLaunchPolicy.Opts(onCar = true, onAnyCharger = false, onChosenBluetooth = false, carMac = "")
    @Test fun plainChargingNeverLaunchesByDefault() { assertFalse(AutoLaunchPolicy.allows(Trigger.POWER, defaults)) }
    @Test fun anyChargerOnlyWhenExplicitlyEnabled() { assertTrue(AutoLaunchPolicy.allows(Trigger.POWER, defaults.copy(onAnyCharger = true))) }
    @Test fun carSignalsLaunchByDefault() {
        assertTrue(AutoLaunchPolicy.allows(Trigger.ANDROID_AUTO, defaults))
        assertTrue(AutoLaunchPolicy.allows(Trigger.USB_CAR, defaults))
    }
    @Test fun carSignalsOffWhenUserTurnsThemOff() {
        val o = defaults.copy(onCar = false)
        assertFalse(AutoLaunchPolicy.allows(Trigger.ANDROID_AUTO, o)); assertFalse(AutoLaunchPolicy.allows(Trigger.USB_CAR, o))
    }
    @Test fun headphonesNeverTriggerWithoutAChosenCar() {
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, defaults, "AA:BB", 0x0418))   // headphones
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, defaults.copy(onChosenBluetooth = true), "AA:BB", 0x0418))
        assertTrue(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, defaults, "AA:BB", AutoLaunchPolicy.BT_CLASS_CAR_AUDIO))
    }
    @Test fun chosenCarMacMustMatch() {
        val o = defaults.copy(carMac = "11:22")
        assertTrue(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, o, "11:22", 0))
        assertFalse(AutoLaunchPolicy.allows(Trigger.BLUETOOTH, o, "33:44", AutoLaunchPolicy.BT_CLASS_CAR_AUDIO))
    }
    @Test fun accessoryMatchesAndroidAutoHeadUnitOnly() {
        assertTrue(AutoLaunchPolicy.isCarAccessory("Android", "Android Auto"))
        assertFalse(AutoLaunchPolicy.isCarAccessory("Acme", "Charger"))
        assertFalse(AutoLaunchPolicy.isCarAccessory(null, null))
    }
    @Test fun flappingChargerDoesNotRelaunch() {
        val g = AutoLaunchPolicy.Gate()
        assertTrue(g.connected(Trigger.POWER, 0))
        for (i in 1..20) { val t = i * 20_000L; g.disconnected(Trigger.POWER, t); assertFalse(g.connected(Trigger.POWER, t + 5_000)) }
    }
    @Test fun relaunchesOnlyAfterRealDisconnectAndCooldown() {
        val g = AutoLaunchPolicy.Gate()
        assertTrue(g.connected(Trigger.ANDROID_AUTO, 0))
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 1_000))
        g.disconnected(Trigger.ANDROID_AUTO, 60_000)
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 70_000))          // gone <90s: still not armed
        g.disconnected(Trigger.ANDROID_AUTO, 80_000)
        assertFalse(g.connected(Trigger.ANDROID_AUTO, 80_000 + AutoLaunchPolicy.REARM_MS))   // armed but inside 10 min cooldown
        g.disconnected(Trigger.ANDROID_AUTO, 700_000)
        assertTrue(g.connected(Trigger.ANDROID_AUTO, 700_000 + AutoLaunchPolicy.REARM_MS))
    }
    @Test fun differentTriggersShareTheCooldown() {
        val g = AutoLaunchPolicy.Gate()
        assertTrue(g.connected(Trigger.USB_CAR, 0))
        assertFalse(g.connected(Trigger.BLUETOOTH, 30_000))
    }
}
