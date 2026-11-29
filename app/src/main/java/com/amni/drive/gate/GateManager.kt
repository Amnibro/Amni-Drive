package com.amni.drive.gate
data class GateInput(
    val category: AppCategory,
    val policy: GatePolicy,
    val driveState: DriveState,
    val masterEnabled: Boolean,
    val passengerConfirmed: Boolean
)
object GateManager {
    fun decide(i: GateInput): GateDecision = GateDecision(true, false, false, "no locks")
}
