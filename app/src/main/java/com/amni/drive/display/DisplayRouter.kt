package com.amni.drive.display
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.View
enum class DisplayRole { PRIMARY_DRIVER, REAR_PASSENGER, CLUSTER, UNKNOWN }
data class DisplayInfo(val displayId: Int, val role: DisplayRole, val name: String)
class DisplayRouter(context: Context) {
    private val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    fun displays(): List<DisplayInfo> = dm.displays.map { DisplayInfo(it.displayId, roleFor(it), it.name ?: "display-${it.displayId}") }
    fun rearDisplayId(): Int? = displays().firstOrNull { it.role == DisplayRole.REAR_PASSENGER }?.displayId
    private fun roleFor(d: Display): DisplayRole = when {
        d.displayId == Display.DEFAULT_DISPLAY -> DisplayRole.PRIMARY_DRIVER
        (d.flags and Display.FLAG_PRESENTATION) != 0 -> DisplayRole.REAR_PASSENGER
        else -> DisplayRole.REAR_PASSENGER
    }
}
class RearPresentation(
    context: Context,
    display: Display,
    private val createContent: (Context) -> View,
    private val onRelease: (() -> Unit)? = null
) : Presentation(context, display) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createContent(context))
        setCancelable(false)
    }
    override fun dismiss() {
        runCatching { onRelease?.invoke() }
        super.dismiss()
    }
}
