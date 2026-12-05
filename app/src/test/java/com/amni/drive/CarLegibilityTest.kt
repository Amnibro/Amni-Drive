package com.amni.drive
import com.amni.drive.helium.HeliumCore
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class CarLegibilityTest {
    private val displays = listOf(800f to 480f, 1280f to 720f, 1920f to 720f, 1920f to 1080f)
    @Test fun mediaTextGrowsWithTextSizeOnEveryDisplay() {
        assertTrue(HeliumCore.available)
        displays.forEach { (w, h) ->
            listOf(1, 4).forEach { slot ->
                val base = HeliumCore.typeMetric(w, h, 1.0f, slot)!!
                val big = HeliumCore.typeMetric(w, h, 1.35f, slot)!!
                assertTrue("slot $slot ${w}x$h: $base -> $big", big > base * 1.2f)
            }
            assertTrue(HeliumCore.typeMetric(w, h, 1.0f, 4)!! >= 16f)
            assertTrue(HeliumCore.typeMetric(w, h, 1.0f, 1)!! >= 22f)
        }
    }
    @Test fun nowPlayingTextStaysInsideTheMediaPodForEveryLayout() {
        assertTrue(HeliumCore.available)
        val fontFile = listOf("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf", "app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf").map(::File).first { it.exists() }
        val fontMethod = HeliumCore::class.java.getDeclaredMethod("nativeLoadFont", ByteArray::class.java).apply { isAccessible = true }
        assertEquals(1, fontMethod.invoke(HeliumCore, fontFile.readBytes()))
        val out = File(System.getProperty("legibility.out") ?: "build/legibility").apply { mkdirs() }
        val w = 1920
        val h = 1080
        val buf = ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiSetTelemetry(34, 55, true, true, true, false, false)
        HeliumCore.uiSetLive(300, 90, true, true)
        listOf(1.0f, 1.35f).forEach { scale ->
            HeliumCore.uiSetFontScale(scale)
            (0..12).forEach { layout ->
                HeliumCore.uiSetPrefs(0, layout, 1)
                listOf("", "Midnight City").forEach { title ->
                    HeliumCore.uiSetText(1, title)
                    HeliumCore.uiSetText(2, if (title.isEmpty()) "" else "M83")
                    HeliumCore.uiSetText(3, if (title.isEmpty()) "" else "Fake Tunes")
                    HeliumCore.uiSetText(13, if (title.isEmpty()) "" else "Hurry Up, We're Dreaming")
                    assertEquals(w * h * 4, HeliumCore.uiRender(buf, w, h))
                }
                val withText = snapshot(buf, w, h)
                val mx = HeliumCore.uiGetPref(16)
                val my = HeliumCore.uiGetPref(17)
                val mw = HeliumCore.uiGetPref(18)
                val mh = HeliumCore.uiGetPref(19)
                HeliumCore.uiSetText(1, "")
                HeliumCore.uiSetText(2, "")
                HeliumCore.uiSetText(3, "")
                HeliumCore.uiSetText(13, "")
                HeliumCore.uiRender(buf, w, h)
                val bare = snapshot(buf, w, h)
                var minX = w
                var minY = h
                var maxX = -1
                var maxY = -1
                for (y in 0 until h) for (x in 0 until w) if ((0 until 4).any { withText[(y * w + x) * 4 + it] != bare[(y * w + x) * 4 + it] }) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
                File(out, "layout${layout}_x${(scale * 100).toInt()}.rgba").writeBytes(withText)
                println("layout=$layout scale=$scale media=[$mx,$my,${mx + mw},${my + mh}] diff=[$minX,$minY,$maxX,$maxY]")
                if (mw > 0 && maxX >= 0) {
                    assertTrue("layout $layout x$scale text left of pod: $minX < $mx", minX >= mx - 8)
                    assertTrue("layout $layout x$scale text above pod: $minY < $my", minY >= my - 8)
                    assertTrue("layout $layout x$scale text right of pod: $maxX > ${mx + mw}", maxX <= mx + mw + 8)
                    assertTrue("layout $layout x$scale text below pod: $maxY > ${my + mh}", maxY <= my + mh + 8)
                }
            }
        }
    }
    private fun snapshot(buf: ByteBuffer, w: Int, h: Int): ByteArray {
        val bytes = ByteArray(w * h * 4)
        buf.rewind()
        buf.get(bytes)
        buf.rewind()
        return bytes
    }
}
