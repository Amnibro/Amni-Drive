package com.amni.drive.helium
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

class DrumFaceTest {
    private fun load(name: String): Triple<IntArray, Int, Int> {
        DataInputStream(GZIPInputStream(javaClass.getResourceAsStream("/drum/$name"))).use { d ->
            val w = d.readInt(); val h = d.readInt()
            val raw = ByteArray(w * h * 3); d.readFully(raw)
            return Triple(IntArray(w * h) { i -> (0xFF shl 24) or ((raw[i * 3].toInt() and 0xFF) shl 16) or ((raw[i * 3 + 1].toInt() and 0xFF) shl 8) or (raw[i * 3 + 2].toInt() and 0xFF) }, w, h)
        }
    }
    private val accent = 0xFF00FF9D.toInt()
    @Test fun landscapeFrameFace() {
        val (px, w, h) = load("landscape.rgb.gz")
        val f = DrumFace.find(px, w, h, accent)
        assertNotNull(f)
        assertEquals(177f / w, f!!.left, 0.01f); assertEquals(862f / w, f.right, 0.01f)
        assertEquals(99f / h, f.top, 0.01f); assertEquals(310f / h, f.bottom, 0.01f)
    }
    @Test fun portraitFrameFace() {
        val (px, w, h) = load("portrait.rgb.gz")
        val f = DrumFace.find(px, w, h, accent)
        assertNotNull(f)
        assertEquals(70f / w, f!!.left, 0.01f); assertEquals(462f / w, f.right, 0.01f)
        assertEquals(190f / h, f.top, 0.01f); assertEquals(649f / h, f.bottom, 0.01f)
    }
    @Test fun blankFrameHasNoFace() { assertNull(DrumFace.find(IntArray(200 * 200), 200, 200, accent)) }
}
