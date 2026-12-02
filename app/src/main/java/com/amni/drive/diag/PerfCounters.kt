package com.amni.drive.diag
import android.content.Context
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
object PerfCounters {
    val scrub = AtomicLong()
    val geoGate = AtomicLong()
    val aapCodec = AtomicLong()
    val layoutRender = AtomicLong()
    @Volatile private var appCtx: Context? = null
    private val lastFlushMs = AtomicLong(0L)
    private val io = Executors.newSingleThreadExecutor()
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        lastFlushMs.compareAndSet(0L, SystemClock.elapsedRealtime())
    }
    fun maybeFlush() {
        val ctx = appCtx ?: return
        val now = SystemClock.elapsedRealtime()
        val prev = lastFlushMs.get()
        if (now - prev < 10_000L || !lastFlushMs.compareAndSet(prev, now)) return
        val dtS = ((now - prev).coerceAtLeast(1L)) / 1000.0
        val sc = scrub.getAndSet(0L)
        val gg = geoGate.getAndSet(0L)
        val ap = aapCodec.getAndSet(0L)
        val lr = layoutRender.getAndSet(0L)
        io.execute {
            val pssKb = runCatching { Debug.getPss() }.getOrDefault(0L)
            val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val line = "$ts dt=${"%.1f".format(dtS)}s scrub=$sc(${"%.1f".format(sc / dtS)}/s) geo=$gg(${"%.1f".format(gg / dtS)}/s) aap=$ap(${"%.1f".format(ap / dtS)}/s) layout=$lr(${"%.1f".format(lr / dtS)}/s) pssKB=$pssKb"
            Log.i("AmniPerf", line)
            runCatching {
                val dir = File(ctx.getExternalFilesDir(null), "aoa_probe").apply { mkdirs() }
                File(dir, "perf-counters.log").appendText(line + "\n")
            }
        }
    }
}
