package com.amni.drive.wire
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
object CarLink {
    const val CONNECTION_TYPE_NOT_CONNECTED = 0
    const val CONNECTION_TYPE_NATIVE = 1
    const val CONNECTION_TYPE_PROJECTION = 2
    private val typeFlow = MutableStateFlow(CONNECTION_TYPE_NOT_CONNECTED)
    val type: StateFlow<Int> = typeFlow
    val projecting: Boolean get() = typeFlow.value == CONNECTION_TYPE_PROJECTION || CarSession.live.value
    val connected: Boolean get() = typeFlow.value != CONNECTION_TYPE_NOT_CONNECTED || CarSession.live.value
    private var started = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        val uiMode = runCatching { (app.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType }.getOrNull()
        if (uiMode == Configuration.UI_MODE_TYPE_CAR) typeFlow.value = CONNECTION_TYPE_NATIVE
        scope.launch {
            CarSession.live.collect { live ->
                typeFlow.value = if (live) CONNECTION_TYPE_PROJECTION else {
                    val m = runCatching { (app.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType }.getOrNull()
                    if (m == Configuration.UI_MODE_TYPE_CAR) CONNECTION_TYPE_NATIVE else CONNECTION_TYPE_NOT_CONNECTED
                }
            }
        }
    }
}
