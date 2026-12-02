package com.amni.drive.gate.speed
import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.amni.drive.gate.DriveState
import com.amni.drive.helium.HeliumCore
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.math.abs
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
data class MotionSample(val speedMps: Float?, val accuracyMps: Float?, val gearParked: Boolean?, val ts: Long)
interface MotionSource {
    val id: String
    fun samples(): Flow<MotionSample>
}
data class MotionConfig(
    val movingThresholdMps: Float = 1.8f,
    val movingSamples: Int = 1,
    val stoppedSamples: Int = 3,
    val maxAccuracyMps: Float = 5f
)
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
class MotionMonitor(private val sources: List<MotionSource>, cfg: MotionConfig = MotionConfig()) {
    private val classifier = MotionClassifier(cfg)
    fun state(): Flow<DriveState> = sources.map { it.samples() }.merge().map { classifier.update(it) }.distinctUntilChanged()
}
class ManualMotionSource : MotionSource {
    override val id = "manual"
    private val parked = MutableStateFlow(false)
    fun setParked(value: Boolean) { parked.value = value }
    override fun samples(): Flow<MotionSample> = parked.map { MotionSample(if (it) 0f else null, 0f, if (it) true else null, System.currentTimeMillis()) }
}
class GpsMotionSource(private val context: Context, private val intervalMs: Long = 1000L) : MotionSource {
    override val id = "gps"
    @SuppressLint("MissingPermission")
    override fun samples(): Flow<MotionSample> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs).setMinUpdateIntervalMillis(intervalMs).build()
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val speed = if (loc.hasSpeed()) loc.speed else null
                val acc = if (loc.hasSpeedAccuracy()) loc.speedAccuracyMetersPerSecond else null
                trySend(MotionSample(speed, acc, null, System.currentTimeMillis()))
            }
        }
        runCatching { client.requestLocationUpdates(request, cb, Looper.getMainLooper()) }
        awaitClose { client.removeLocationUpdates(cb) }
    }
}
class CarPropertyMotionSource(private val context: Context, private val intervalMs: Long = 1000L) : MotionSource {
    override val id = "car"
    override fun samples(): Flow<MotionSample> = flow {
        val mgr = runCatching { connect() }.getOrNull() ?: return@flow
        while (true) {
            val speed = readFloat(mgr, PERF_VEHICLE_SPEED)?.let { abs(it) }
            val brake = readBool(mgr, PARKING_BRAKE_ON)
            val gear = readInt(mgr, GEAR_SELECTION)
            val parked = brake == true || gear == GEAR_PARK
            emit(MotionSample(speed, 0f, if (parked) true else if (speed != null) false else null, System.currentTimeMillis()))
            delay(intervalMs)
        }
    }
    private fun connect(): Any {
        val carCls = Class.forName("android.car.Car")
        val car = carCls.getMethod("createCar", Context::class.java).invoke(null, context)
        return carCls.getMethod("getCarManager", String::class.java).invoke(car, "property")!!
    }
    private fun readFloat(mgr: Any, id: Int): Float? = runCatching {
        mgr.javaClass.getMethod("getFloatProperty", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(mgr, id, 0) as Float
    }.getOrNull()
    private fun readInt(mgr: Any, id: Int): Int? = runCatching {
        mgr.javaClass.getMethod("getIntProperty", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(mgr, id, 0) as Int
    }.getOrNull()
    private fun readBool(mgr: Any, id: Int): Boolean? = runCatching {
        mgr.javaClass.getMethod("getBooleanProperty", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(mgr, id, 0) as Boolean
    }.getOrNull()
    companion object {
        const val PERF_VEHICLE_SPEED = 0x11600207
        const val GEAR_SELECTION = 0x11400400
        const val PARKING_BRAKE_ON = 0x11200402
        const val GEAR_PARK = 0x0004
        fun isAvailable(): Boolean = runCatching { Class.forName("android.car.Car") }.isSuccess
    }
}
