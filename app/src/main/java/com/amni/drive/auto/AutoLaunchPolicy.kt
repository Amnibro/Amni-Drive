package com.amni.drive.auto
import com.amni.drive.helium.HeliumCore
object AutoLaunchPolicy {
    enum class Trigger { POWER, BLUETOOTH, USB_CAR, ANDROID_AUTO }
    const val BT_CLASS_CAR_AUDIO = 0x0420
    const val COOLDOWN_MS = 10 * 60_000L
    const val REARM_MS = 90_000L
    data class Opts(val onCar: Boolean, val onAnyCharger: Boolean, val onChosenBluetooth: Boolean, val carMac: String)
    fun isCarAccessory(manufacturer: String?, model: String?): Boolean {
        HeliumCore.isCarAccessory(manufacturer, model)?.let { return it }
        return manufacturer.equals("Android", true) && (model?.contains("Android Auto", true) == true)
    }
    fun allows(trigger: Trigger, o: Opts, btMac: String = "", btDeviceClass: Int = -1): Boolean {
        HeliumCore.autoLaunchAllows(trigger.ordinal, o.onCar, o.onAnyCharger, o.onChosenBluetooth, o.carMac.isNotBlank(), btMac.equals(o.carMac, true), btDeviceClass)?.let { return it }
        return when (trigger) {
            Trigger.POWER -> o.onAnyCharger
            Trigger.USB_CAR, Trigger.ANDROID_AUTO -> o.onCar
            Trigger.BLUETOOTH -> if (o.carMac.isNotBlank()) (o.onCar || o.onChosenBluetooth) && btMac.equals(o.carMac, true) else o.onCar && btDeviceClass == BT_CLASS_CAR_AUDIO
        }
    }
    class Gate(private val cooldownMs: Long = COOLDOWN_MS, private val rearmMs: Long = REARM_MS) {
        private var lastLaunch = Long.MIN_VALUE / 2
        private val armed = HashMap<Trigger, Boolean>()
        private val goneAt = HashMap<Trigger, Long>()
        fun disconnected(t: Trigger, now: Long) { goneAt[t] = now }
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
