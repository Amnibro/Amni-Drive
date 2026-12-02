package com.amni.drive.map
import com.amni.drive.helium.HeliumCore
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
object NarrationPolicy {
    enum class Route { CAR, EXTERNAL, SPEAKER }
    enum class Verdict { SPEAK, VOICE_OFF, NO_SESSION, RINGER_SILENCED }
    private val phoneOutputs = setOf(2, 1, 24)
    fun focusGranted(result: Int): Boolean = HeliumCore.narrationFocusGranted(result) ?: (result == 1)
    fun stopOnFocusChange(change: Int): Boolean = HeliumCore.narrationStopOnFocus(change) ?: (change == -1 || change == -2)
    fun routeFor(carAudio: Boolean, outputTypes: Collection<Int>): Route {
        HeliumCore.narrationRoute(carAudio, outputTypes.toIntArray())?.let { ord ->
            return Route.entries.getOrElse(ord) { Route.SPEAKER }
        }
        if (carAudio) return Route.CAR
        return if (outputTypes.any { it !in phoneOutputs }) Route.EXTERNAL else Route.SPEAKER
    }
    fun verdict(enabled: Boolean, phoneUiVisible: Boolean, carSession: Boolean, route: Route, ringerMode: Int): Verdict {
        HeliumCore.narrationVerdict(enabled, phoneUiVisible, carSession, route.ordinal, ringerMode)?.let { ord ->
            return Verdict.entries.getOrElse(ord) { Verdict.NO_SESSION }
        }
        if (!enabled) return Verdict.VOICE_OFF
        if (!phoneUiVisible && !carSession) return Verdict.NO_SESSION
        return if (route != Route.SPEAKER || ringerMode == 2) Verdict.SPEAK else Verdict.RINGER_SILENCED
    }
}
object NarrationSession {
    private val startedActivities = AtomicInteger(0)
    private val aaSurfaces = AtomicInteger(0)
    @Volatile var ownStackLive: () -> Boolean = { false }
    @Volatile var carAudioRouted: () -> Boolean = { false }
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    fun phoneUiVisible(): Boolean = startedActivities.get() > 0
    fun carActive(): Boolean = aaSurfaces.get() > 0 || runCatching { ownStackLive() }.getOrDefault(false)
    fun carAudio(): Boolean = aaSurfaces.get() > 0 || runCatching { ownStackLive() && carAudioRouted() }.getOrDefault(false)
    fun active(): Boolean = phoneUiVisible() || carActive()
    fun activityStarted() { startedActivities.incrementAndGet(); changed() }
    fun activityStopped() { if (startedActivities.decrementAndGet() < 0) startedActivities.set(0); changed() }
    fun aaSurfaceUp() { aaSurfaces.incrementAndGet(); changed() }
    fun aaSurfaceDown() { if (aaSurfaces.decrementAndGet() < 0) aaSurfaces.set(0); changed() }
    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    fun changed() { listeners.forEach { runCatching { it() } } }
    internal fun resetForTest() {
        startedActivities.set(0)
        aaSurfaces.set(0)
        ownStackLive = { false }
        carAudioRouted = { false }
        listeners.clear()
    }
}
