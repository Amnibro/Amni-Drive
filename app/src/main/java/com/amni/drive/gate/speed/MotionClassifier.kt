package com.amni.drive.gate.speed
import com.amni.drive.gate.DriveState
import com.amni.drive.helium.HeliumCore
class MotionClassifier(private val cfg: MotionConfig = MotionConfig()) {
    private var moving = 0
    private var stopped = 0
    private var state = DriveState.UNKNOWN
    fun current(): DriveState = state
    fun update(s: MotionSample): DriveState {
        HeliumCore.motionStep(state.ordinal, moving, stopped, s.gearParked == true, s.speedMps, s.accuracyMps, cfg.movingSamples, cfg.stoppedSamples, cfg.movingThresholdMps, cfg.maxAccuracyMps)?.let { packed ->
            state = DriveState.entries.getOrElse((packed ushr 16) and 0xFF) { DriveState.UNKNOWN }
            moving = (packed ushr 8) and 0xFF
            stopped = packed and 0xFF
            return state
        }
        if (s.gearParked == true) { moving = 0; stopped = cfg.stoppedSamples; state = DriveState.PARKED; return state }
        val v = s.speedMps
        val badAccuracy = s.accuracyMps != null && s.accuracyMps > cfg.maxAccuracyMps
        if (v == null || badAccuracy) { state = if (state == DriveState.PARKED) DriveState.PARKED else DriveState.UNKNOWN; return state }
        state = if (v > cfg.movingThresholdMps) {
            moving++; stopped = 0; if (moving >= cfg.movingSamples) DriveState.MOVING else state
        } else {
            stopped++; moving = 0; if (stopped >= cfg.stoppedSamples) DriveState.IDLING else state
        }
        return state
    }
}
