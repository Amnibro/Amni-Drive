package com.amni.drive.gate
import com.amni.drive.config.DriveConfig
import com.amni.drive.diag.PerfCounters
import com.amni.drive.display.DisplayRole
enum class AppCategory {
    VIDEO, GAME, INTERACTIVE, NAV, MEDIA, COMMS, SAFE;
    val distracting: Boolean get() = this == VIDEO || this == GAME || this == INTERACTIVE
}
enum class DriveState {
    PARKED, IDLING, MOVING, UNKNOWN;
    val parked: Boolean get() = this == PARKED
}
data class GateDecision(val allow: Boolean, val requiresConfirm: Boolean, val warn: Boolean, val reason: String)
data class GatePolicy(val gateDistracting: Boolean) {
    companion object {
        val GATED = GatePolicy(true)
        val UNGATED = GatePolicy(false)
    }
}
object GateResolver {
    fun policyFor(role: DisplayRole, cfg: DriveConfig): GatePolicy = when (role) {
        DisplayRole.REAR_PASSENGER -> GatePolicy(cfg.rearGateEnabled)
        else -> GatePolicy(cfg.driverGateEnabled)
    }
    fun input(category: AppCategory, role: DisplayRole, state: DriveState, cfg: DriveConfig, passengerConfirmed: Boolean): GateInput =
        GateInput(category, policyFor(role, cfg), state, cfg.masterGateEnabled, passengerConfirmed)
}
data class GateInput(
    val category: AppCategory,
    val policy: GatePolicy,
    val driveState: DriveState,
    val masterEnabled: Boolean,
    val passengerConfirmed: Boolean
)
object GateManager {
    fun decide(i: GateInput): GateDecision {
        PerfCounters.geoGate.incrementAndGet()
        return GateDecision(true, false, false, "no locks")
    }
}
