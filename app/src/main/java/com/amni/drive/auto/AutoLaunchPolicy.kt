package com.amni.drive.auto
/**
 * Decides whether Amni-Drive may open itself. Plain charging is never a car signal: a wall charger, power bank or
 * wireless pad fires the same ACTION_POWER_CONNECTED a car does (and some phones re-fire it as charging pauses/resumes),
 * so that trigger is opt-in only. Real car signals are an Android Auto projection, a USB head-unit accessory, and a
 * Bluetooth device that is the chosen car or advertises the "car audio" device class.
 */
object AutoLaunchPolicy {
    enum class Trigger { POWER, BLUETOOTH, USB_CAR, ANDROID_AUTO }
    /** Bluetooth Class of Device for AUDIO_VIDEO / CAR_AUDIO (android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO). */
    const val BT_CLASS_CAR_AUDIO = 0x0420
    /** After a launch, nothing re-launches for this long. */
    const val COOLDOWN_MS = 10 * 60_000L
    /** A trigger only re-arms after it has been disconnected for this long, so a charger/cable that flaps never relaunches. */
    const val REARM_MS = 90_000L
    data class Opts(val onCar: Boolean, val onAnyCharger: Boolean, val onChosenBluetooth: Boolean, val carMac: String)
    fun isCarAccessory(manufacturer: String?, model: String?): Boolean =
        manufacturer.equals("Android", true) && (model?.contains("Android Auto", true) == true)
    fun allows(trigger: Trigger, o: Opts, btMac: String = "", btDeviceClass: Int = -1): Boolean = when (trigger) {
        Trigger.POWER -> o.onAnyCharger
        Trigger.USB_CAR, Trigger.ANDROID_AUTO -> o.onCar
        Trigger.BLUETOOTH -> when {
            o.carMac.isNotBlank() -> (o.onCar || o.onChosenBluetooth) && btMac.equals(o.carMac, true)
            else -> o.onCar && btDeviceClass == BT_CLASS_CAR_AUDIO
        }
    }
    /** Debounce / re-arm state machine. Not thread-safe; callers synchronise. */
    class Gate(private val cooldownMs: Long = COOLDOWN_MS, private val rearmMs: Long = REARM_MS) {
        private var lastLaunch = Long.MIN_VALUE / 2
        private val armed = HashMap<Trigger, Boolean>()
        private val goneAt = HashMap<Trigger, Long>()
        fun disconnected(t: Trigger, now: Long) { goneAt[t] = now }
        /** True when this connect event should launch; records the launch. */
        fun connected(t: Trigger, now: Long): Boolean {
            val gone = goneAt.remove(t)
            if (gone != null && now - gone >= rearmMs) armed[t] = true
            if (armed[t] == false) return false
            if (now - lastLaunch < cooldownMs) return false
            lastLaunch = now
            armed[t] = false
            return true
        }
    }
}
