package com.amni.drive.launcher
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import com.amni.drive.shell.SelfAdb
import com.amni.drive.shell.ShellAngel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
object CarEngine {
    private const val TAG = "Amni.Engine"
    const val HELPER = "moe.shizuku.privileged.api"
    enum class Step(val button: String, val hint: String) {
        RUNNING("READY", "Apps open inside the car windows."),
        PAIR("SET UP ONCE", "Optional one-time Wireless debugging setup to mirror full app windows. Native music apps and video already play without this."),
        NO_HELPER("SET UP ONCE", "Optional one-time Wireless debugging setup to mirror full app windows. Native music apps and video already play without this."),
        HELPER_OFF("OPEN SHIZUKU", "Shizuku is installed but stopped. Start it once, then come back."),
        NEEDS_OK("ALLOW IN SHIZUKU", "Tap Allow so apps can open inside the car windows."),
        WIRELESS_ON("PAIR ONCE", "Wireless debugging is ON — tap to pair Amni-Drive once with a 6-digit pairing code (works over VPN)."),
        READY("CONNECT NOW", "Wireless debugging is paired — tap to start car windows."),
        STARTING("STARTING", "Getting the car windows ready.")
    }
    val step = MutableStateFlow(Step.NO_HELPER)
    private val scope = CoroutineScope(Dispatchers.IO)
    private var app: Context? = null
    private var hooked = false
    private fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(HELPER, 0); true }.getOrDefault(false)
    private fun alive() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    private fun allowed() = runCatching { !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    fun refresh(ctx: Context): Step = (when {
        CarApps.ready.value -> Step.RUNNING
        step.value == Step.STARTING || SelfAdb.state.value == SelfAdb.State.CONNECTING -> Step.STARTING
        (alive() && allowed()) || SelfAdb.paired(ctx) -> Step.READY
        alive() -> Step.NEEDS_OK
        installed(ctx) -> Step.HELPER_OFF
        SelfAdb.wirelessSettingOn(ctx) -> Step.WIRELESS_ON
        else -> Step.PAIR
    }).also { step.value = it }
    fun ensure(ctx: Context, onDone: ((Boolean) -> Unit)? = null) {
        init(ctx)
        val c = ctx.applicationContext
        scope.launch {
            if (CarApps.pingNow()) {
                CarApps.probe()
                onDone?.invoke(true)
                return@launch
            }
            if (alive() && allowed()) {
                start(c)
                var i = 0
                while (i < 17 && !CarApps.ready.value) { delay(400L); i++ }
                onDone?.invoke(CarApps.ready.value)
                return@launch
            }
            if (SelfAdb.paired(c) || SelfAdb.wirelessSettingOn(c)) {
                SelfAdb.startAngel(c) { ok ->
                    CarApps.probe()
                    refresh(c)
                    onDone?.invoke(ok)
                }
            } else {
                refresh(c)
                onDone?.invoke(false)
            }
        }
    }
    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (hooked) return
        hooked = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky { autoStart() }
            Shizuku.addBinderDeadListener { app?.let { refresh(it) } }
            Shizuku.addRequestPermissionResultListener { _, r -> app?.let { refresh(it) }; if (r == PackageManager.PERMISSION_GRANTED) autoStart() }
        }.onFailure { Log.w(TAG, "helper hooks: ${it.message}") }
        scope.launch { CarApps.ready.collect { app?.let { c -> refresh(c) } } }
        scope.launch { SelfAdb.state.collect { app?.let { c -> refresh(c) } } }
        app?.let { c -> if (SelfAdb.paired(c)) SelfAdb.keepAlive(c) }
    }
    fun autoStart() {
        val c = app ?: return
        CarApps.probe()
        scope.launch {
            delay(700L)
            val s = refresh(c)
            if (s == Step.READY || s == Step.WIRELESS_ON) {
                if (alive() && allowed()) start(c) else SelfAdb.startAngel(c)
            }
        }
    }
    fun turnOn(ctx: Context) {
        init(ctx)
        when (refresh(ctx)) {
            Step.PAIR, Step.NO_HELPER -> SelfAdb.beginPairing(ctx)
            Step.WIRELESS_ON -> if (SelfAdb.paired(ctx)) ensure(ctx) else SelfAdb.beginPairing(ctx)
            Step.HELPER_OFF -> ctx.packageManager.getLaunchIntentForPackage(HELPER)?.let { open(ctx, it, null) }
            Step.NEEDS_OK -> runCatching { Shizuku.requestPermission(7) }
            Step.READY -> if (alive() && allowed()) start(ctx) else ensure(ctx) { ok -> if (!ok && !SelfAdb.wirelessSettingOn(ctx)) SelfAdb.beginPairing(ctx) }
            Step.RUNNING, Step.STARTING -> CarApps.probe()
        }
    }
    private fun open(ctx: Context, i: Intent, alt: Intent?) { if (!RealApps.openOnPhone(ctx, i) && alt != null) RealApps.openOnPhone(ctx, alt) }
    private fun start(ctx: Context) {
        step.value = Step.STARTING
        scope.launch {
            val r = runCatching {
                val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java).apply { isAccessible = true }
                (m.invoke(null, arrayOf("sh", "-c", ShellAngel.SH), null, null) as Process).let { p -> p.waitFor(); p.exitValue() }
            }
            Log.i(TAG, "engine start via helper: ${r.getOrElse { it.toString() }}")
            repeat(14) { if (!CarApps.ready.value) { CarApps.probe(); delay(500L) } }
            step.value = Step.READY
            refresh(ctx)
        }
    }
}
