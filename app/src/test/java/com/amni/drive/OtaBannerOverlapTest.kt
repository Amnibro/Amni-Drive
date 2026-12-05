package com.amni.drive
import com.amni.drive.helium.HeliumCore
import java.nio.ByteBuffer
import org.junit.Assert.assertTrue
import org.junit.Test
data class Hit(val x: Int, val y: Int, val w: Int, val h: Int, val kind: Int, val arg: Int) {
    fun intersects(o: Hit): Boolean {
        if (w <= 0 || h <= 0 || o.w <= 0 || o.h <= 0) return false
        return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
    }
    fun contains(o: Hit): Boolean = o.x >= x && o.y >= y && o.x + o.w <= x + w && o.y + o.h <= y + h
}
class OtaBannerOverlapTest {
    private fun hits(): List<Hit> {
        val n = HeliumCore.uiGetPref(11)
        return (0 until n).map { i ->
            val b = 100 + i * 6
            Hit(HeliumCore.uiGetPref(b), HeliumCore.uiGetPref(b + 1), HeliumCore.uiGetPref(b + 2), HeliumCore.uiGetPref(b + 3), HeliumCore.uiGetPref(b + 4), HeliumCore.uiGetPref(b + 5))
        }
    }
    private fun card(x: Int, y: Int, w: Int, h: Int): Hit? = if (w > 0 && h > 0) Hit(x, y, w, h, -1, 0) else null
    @Test fun updateReadyDoesNotIntersectCardsOnEveryLayoutAndDisplay() {
        assertTrue(HeliumCore.available)
        val init = HeliumCore::class.java.getDeclaredMethod("nativeUiInit", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).apply { isAccessible = true }
        val displays = listOf(Triple("car", 1920, 1080), Triple("phone", 1080, 2340), Triple("square", 1080, 1080), Triple("wide", 1920, 720))
        val docks = listOf(0, 1, 2)
        val bufCache = mutableMapOf<Pair<Int, Int>, ByteBuffer>()
        val overlaps = mutableListOf<String>()
        val missing = mutableListOf<String>()
        displays.forEach { (name, w, h) ->
            val buf = bufCache.getOrPut(w to h) { ByteBuffer.allocateDirect(w * h * 4) }
            docks.forEach { dock ->
                (0..12).forEach { layout ->
                    init.invoke(HeliumCore, 0, layout, dock, 1)
                    HeliumCore.uiSetPrefs(0, layout, dock)
                    HeliumCore.uiSetTelemetry(34, 55, true, true, true, false, true)
                    HeliumCore.uiSetLive(300, 90, true, true)
                    HeliumCore.uiSetFlags(false, false, 191, false, 0, 3)
                    HeliumCore.uiSetText(1, "Midnight City")
                    assertTrue(HeliumCore.uiRender(buf, w, h) == w * h * 4)
                    val dir = java.io.File("/home/anmire/ai/tidus-fix1613/check215").also { it.mkdirs() }
                    if (dock == 1 && name in setOf("car", "phone", "square")) {
                        val shot = ByteArray(w * h * 4)
                        buf.rewind()
                        buf.get(shot)
                        buf.rewind()
                        java.io.File(dir, "${name}_l${layout}_d${dock}.rgba").writeBytes(shot)
                    }
                    val all = hits()
                    val ota = all.filter { it.kind == 28 }
                    val tag = "$name ${w}x${h} layout=$layout dock=$dock"
                    if (ota.isEmpty()) {
                        missing.add(tag)
                    } else {
                        val pill = ota.last()
                        if (pill.x < 0 || pill.y < 0 || pill.x + pill.w > w || pill.y + pill.h > h) overlaps.add("$tag pill clipped $pill")
                        val cards = mutableListOf<Hit>()
                        card(HeliumCore.uiGetPref(12), HeliumCore.uiGetPref(13), HeliumCore.uiGetPref(14), HeliumCore.uiGetPref(15))?.let { cards.add(it) }
                        card(HeliumCore.uiGetPref(16), HeliumCore.uiGetPref(17), HeliumCore.uiGetPref(18), HeliumCore.uiGetPref(19))?.let { cards.add(it) }
                        all.filter { it.kind != 28 }.forEach { cards.add(it) }
                        println("OK $tag pill=${pill.x},${pill.y},${pill.w},${pill.h} map=${HeliumCore.uiGetPref(12)},${HeliumCore.uiGetPref(13)},${HeliumCore.uiGetPref(14)},${HeliumCore.uiGetPref(15)} media=${HeliumCore.uiGetPref(16)},${HeliumCore.uiGetPref(17)},${HeliumCore.uiGetPref(18)},${HeliumCore.uiGetPref(19)}")
                        cards.forEach { c ->
                            if (pill.intersects(c)) overlaps.add("$tag pill=$pill hits ${c.kind} ${c.x},${c.y},${c.w},${c.h}")
                        }
                    }
                }
            }
        }
        overlaps.forEach { println("OVERLAP $it") }
        missing.forEach { println("MISSING $it") }
        println("overlap_count=${overlaps.size} missing_count=${missing.size}")
        assertTrue("missing OTA pill: $missing", missing.isEmpty())
        assertTrue("OTA pill overlapped cards: ${overlaps.take(40)}", overlaps.isEmpty())
    }
}
