package com.amni.drive.launcher
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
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
        RUNNING("CAR APP ENGINE IS ON", "Apps like Spotify open as the full app inside the car screen."),
        NO_HELPER("GET THE FREE SHIZUKU HELPER", "The car app engine needs Shizuku, a free helper app. Install it, then come back here."),
        HELPER_OFF("OPEN SHIZUKU AND TAP START", "In Shizuku, start it with Wireless debugging (one-time pairing). Then come back here."),
        NEEDS_OK("ALLOW AMNI-DRIVE IN SHIZUKU", "Tap and choose Allow so Amni-Drive can start the car app engine."),
        READY("TURN ON CAR APP ENGINE", "Everything is set. Tap to turn the car app engine on."),
        STARTING("STARTING…", "Turning the car app engine on.")
    }
    val step = MutableStateFlow(Step.NO_HELPER)
    private val scope = CoroutineScope(Dispatchers.IO)
    private var app: Context? = null
    private var hooked = false
    private fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(HELPER, 0); true }.getOrDefault(false)
    private fun alive() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    private fun allowed() = runCatching { !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    fun refresh(ctx: Context): Step = (if (CarApps.ready.value) Step.RUNNING else if (step.value == Step.STARTING) Step.STARTING else if (!installed(ctx)) Step.NO_HELPER else if (!alive()) Step.HELPER_OFF else if (!allowed()) Step.NEEDS_OK else Step.READY).also { step.value = it }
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
    }
    fun autoStart() { val c = app ?: return; CarApps.probe(); scope.launch { delay(700); if (refresh(c) == Step.READY) start(c) } }
    fun turnOn(ctx: Context) {
        init(ctx)
        when (refresh(ctx)) {
            Step.NO_HELPER -> open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HELPER")), Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            Step.HELPER_OFF -> ctx.packageManager.getLaunchIntentForPackage(HELPER)?.let { open(ctx, it, null) }
            Step.NEEDS_OK -> runCatching { Shizuku.requestPermission(7) }
            Step.READY -> start(ctx)
            Step.RUNNING, Step.STARTING -> CarApps.probe()
        }
    }
    private fun open(ctx: Context, i: Intent, alt: Intent?) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { alt?.let { a -> runCatching { ctx.startActivity(a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } } }
    private fun start(ctx: Context) {
        step.value = Step.STARTING
        scope.launch {
            val r = runCatching {
                val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java).apply { isAccessible = true }
                (m.invoke(null, arrayOf("sh", "-c", ShellAngel.SH), null, null) as Process).let { p -> p.waitFor(); p.exitValue() }
            }
            Log.i(TAG, "engine start via helper: ${r.getOrElse { it.toString() }}")
            repeat(14) { if (!CarApps.ready.value) { CarApps.probe(); delay(500) } }
            step.value = Step.READY
            refresh(ctx)
        }
    }
}
