package com.amni.drive.gate
import com.amni.drive.diag.PerfCounters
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
