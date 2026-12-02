package com.amni.drive.shell
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Surface
import com.amni.drive.launcher.CarApps
import java.lang.reflect.InvocationTargetException
internal object AngelLog {
    fun log(m: String) {
        System.err.println(m)
        runCatching { Log.i("Amni.Angel", m) }
    }
    fun root(t: Throwable): String {
        var cur = t
        while ((cur is InvocationTargetException || cur is ExceptionInInitializerError) && cur.cause != null) cur = cur.cause!!
        val top = cur.stackTrace.firstOrNull()?.let { " at $it" } ?: ""
        return "$cur$top"
    }
}
internal object AngelDisplays {
    const val AUTHORITY = "com.amni.drive.tile"
    private const val SHELL = "com.android.shell"
    private const val FLAG_PUBLIC = 1
    private const val FLAG_OWN_CONTENT_ONLY = 8
    private const val FLAG_SUPPORTS_TOUCH = 64
    private const val FLAG_DESTROY_CONTENT_ON_REMOVAL = 256
    private const val FLAG_TRUSTED = 1024
    private const val FLAG_OWN_DISPLAY_GROUP = 2048
    private const val FLAG_ALWAYS_UNLOCKED = 4096
    private const val FLAG_TOUCH_FEEDBACK_DISABLED = 8192
    private const val FLAG_OWN_FOCUS = 16384
    private val displays = HashMap<String, VirtualDisplay>()
    private val context: Context by lazy {
        if (Looper.getMainLooper() == null) runCatching { Looper.prepareMainLooper() }
        val cls = Class.forName("android.app.ActivityThread")
        val at = cls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        cls.getDeclaredField("sCurrentActivityThread").apply { isAccessible = true }.set(null, at)
        runCatching { cls.getDeclaredField("mSystemThread").apply { isAccessible = true }.setBoolean(at, true) }
        runCatching {
            val cc = Class.forName("android.app.ConfigurationController").getDeclaredConstructor(Class.forName("android.app.ActivityThreadInternal")).apply { isAccessible = true }.newInstance(at)
            cls.getDeclaredField("mConfigurationController").apply { isAccessible = true }.set(at, cc)
        }
        val sys = cls.getDeclaredMethod("getSystemContext").invoke(at) as Context
        object : ContextWrapper(sys) {
            override fun getPackageName() = SHELL
            override fun getOpPackageName() = SHELL
            override fun getAttributionSource() = AttributionSource.Builder(2000).setPackageName(SHELL).build()
            override fun getApplicationContext(): Context = this
        }
    }
    private fun hideIme(id: Int) = runCatching {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window") as IBinder
        val wm = Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)
        wm.javaClass.getMethod("setDisplayImePolicy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(wm, id, 2)
        AngelLog.log("ime hidden on display $id")
    }.onFailure { AngelLog.log("ime policy $id: ${AngelLog.root(it)}") }
    private fun fetchSurface(name: String): Surface? = runCatching {
        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        val token = Binder()
        val holder = am.javaClass.getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java).invoke(am, AUTHORITY, 0, token, "amni-angel") ?: return@runCatching null
        try {
            val prov = holder.javaClass.getField("provider").get(holder)
            val attr = AttributionSource.Builder(2000).setPackageName(SHELL).build()
            val bundle = prov.javaClass.getMethod("call", AttributionSource::class.java, String::class.java, String::class.java, String::class.java, Bundle::class.java).invoke(prov, attr, AUTHORITY, "surface", name, null) as? Bundle ?: return@runCatching null
            bundle.classLoader = Surface::class.java.classLoader
            @Suppress("DEPRECATION")
            bundle.getParcelable("surface") as? Surface
        } finally {
            runCatching { am.javaClass.getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, Int::class.javaPrimitiveType).invoke(am, AUTHORITY, token, 0) }
        }
    }.onFailure { AngelLog.log("surface $name: $it") }.getOrNull()
    @Synchronized fun set(name: String, w: Int, h: Int, dpi: Int): Int = runCatching {
        val existing = displays[name]
        if (w <= 0 || h <= 0) {
            existing?.surface = null
            return@runCatching existing?.display?.displayId ?: -1
        }
        val surf = fetchSurface(name) ?: return@runCatching -1
        if (existing != null) {
            existing.resize(w, h, dpi)
            existing.surface = surf
            return@runCatching existing.display.displayId
        }
        val baseFlags = if (Build.VERSION.SDK_INT >= 33) FLAG_PUBLIC or FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH or FLAG_DESTROY_CONTENT_ON_REMOVAL or FLAG_TRUSTED or FLAG_OWN_DISPLAY_GROUP or FLAG_ALWAYS_UNLOCKED or FLAG_TOUCH_FEEDBACK_DISABLED else FLAG_PUBLIC or FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH or FLAG_DESTROY_CONTENT_ON_REMOVAL
        val flags = if (Build.VERSION.SDK_INT >= 34) baseFlags or FLAG_OWN_FOCUS else baseFlags
        val dm = DisplayManager::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }.newInstance(context)
        val vd = dm.createVirtualDisplay("AmniDriveTile-$name", w, h, dpi, surf, flags) ?: return@runCatching -1
        displays[name] = vd
        AngelLog.log("trusted display ${vd.display.displayId} for $name ${w}x$h@$dpi flags=$flags")
        if (name != CarApps.TILE) hideIme(vd.display.displayId)
        vd.display.displayId
    }.onFailure { AngelLog.log("display $name: ${AngelLog.root(it)}") }.getOrDefault(-1)
}
