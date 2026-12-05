package com.amni.drive
import com.amni.drive.helium.HeliumCore
import com.amni.drive.helium.HeliumSettings
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
class MultiSurfaceAndTutorialTest {
    private fun ensureHostFont() {
        val f = listOf("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf", "app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf").map(::File).firstOrNull { it.isFile }
        if (f != null) {
            val m = HeliumCore::class.java.getDeclaredMethod("nativeLoadFont", ByteArray::class.java).apply { isAccessible = true }
            m.invoke(HeliumCore, f.readBytes())
        }
    }
    private fun hitsFor(slot: Int): List<Hit> {
        val n = HeliumCore.uiGetPref(11, slot)
        return (0 until n).map { i ->
            val b = 100 + i * 6
            Hit(HeliumCore.uiGetPref(b, slot), HeliumCore.uiGetPref(b + 1, slot), HeliumCore.uiGetPref(b + 2, slot), HeliumCore.uiGetPref(b + 3, slot), HeliumCore.uiGetPref(b + 4, slot), HeliumCore.uiGetPref(b + 5, slot))
        }
    }
    private fun tapHit(h: Hit, w: Int, hh: Int, slot: Int) {
        val cx = h.x + h.w * 0.5f
        val cy = h.y + h.h * 0.5f
        HeliumCore.uiTouch(0, cx, cy, w.toFloat(), hh.toFloat(), slot)
        HeliumCore.uiTouch(2, cx, cy, w.toFloat(), hh.toFloat(), slot)
    }
    @Test fun multiSurfaceSlotsKeepIndependentScreensHitsAndActions() {
        assertTrue(HeliumCore.available)
        ensureHostFont()
        val phoneSlot = 0
        val carSlot = 1
        val pw = 1080
        val ph = 2340
        val cw = 1920
        val ch = 720
        val pBuf = ByteBuffer.allocateDirect(pw * ph * 4)
        val cBuf = ByteBuffer.allocateDirect(cw * ch * 4)
        HeliumCore.uiInitHeadless(0, 11, 1, false, phoneSlot)
        assertEquals(2, HeliumCore.uiGetPref(4, phoneSlot))
        HeliumCore.uiInitHeadless(0, 11, 1, true, carSlot)
        assertEquals(0, HeliumCore.uiGetPref(4, carSlot))
        assertEquals(2, HeliumCore.uiGetPref(4, phoneSlot))
        HeliumCore.uiInitHeadless(0, 11, 1, true, phoneSlot)
        assertTrue(HeliumCore.uiRenderInset(pBuf, pw, ph, 80, 50, phoneSlot) == pw * ph * 4)
        assertTrue(HeliumCore.uiRenderInset(cBuf, cw, ch, 0, 0, carSlot) == cw * ch * 4)
        val phoneSetBtn = hitsFor(phoneSlot).firstOrNull { it.kind == 31 }
        assertNotNull("Phone SET dock button missing", phoneSetBtn)
        assertTrue("Phone SET button should be below Car height 720", phoneSetBtn!!.y > 720)
        tapHit(phoneSetBtn, pw, ph, phoneSlot)
        assertEquals(4, HeliumCore.uiGetPref(4, phoneSlot))
        assertEquals(0, HeliumCore.uiGetPref(4, carSlot))
        val phoneAct = HeliumCore.uiPollAction(phoneSlot)
        assertEquals(14, phoneAct ushr 16)
        assertEquals(0, HeliumCore.uiPollAction(carSlot))
        val carSwapBtn = hitsFor(carSlot).firstOrNull { it.kind == 35 }
        assertNotNull("Car SWAP dock button missing", carSwapBtn)
        tapHit(carSwapBtn!!, cw, ch, carSlot)
        val carAct = HeliumCore.uiPollAction(carSlot)
        assertEquals(17, carAct ushr 16)
        assertEquals(0, HeliumCore.uiPollAction(phoneSlot))
    }
    @Test fun settingsStudioAndTutorialComplyAcrossScreensAndFontScales() {
        assertTrue(HeliumCore.available)
        ensureHostFont()
        val slot = 2
        val screens = listOf(
            Triple("small_portrait", 400, 800),
            Triple("wvga_portrait", 480, 800),
            Triple("wvga_landscape", 800, 480),
            Triple("phone_portrait", 1080, 2340),
            Triple("car_wide", 1920, 720),
            Triple("car_hd", 1920, 1080)
        )
        val scales = listOf(1.0f, 1.35f)
        screens.forEach { (name, w, h) ->
            val buf = ByteBuffer.allocateDirect(w * h * 4)
            scales.forEach { fs ->
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
                HeliumCore.uiSetFontScale(fs, slot)
                HeliumCore.uiSetText(7, HeliumSettings.tabsText(), slot)
                HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), slot)
                HeliumCore.uiSetText(6, "D\tTheme Studio\t39 live themes\nH\tSETUP TUTORIAL\nB\tInteractive tutorial & setup guide\tWalk through steps.\tTUTORIAL\n", slot)
                HeliumCore.uiOpenSettings(0, slot)
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot) == w * h * 4)
                val setHits = hitsFor(slot)
                val tutBtn = setHits.firstOrNull { it.kind == 17 }
                assertNotNull("TUTORIAL button missing on $name fs=$fs", tutBtn)
                listOf(10, 17, 20, 35, 41).forEach { reqKind ->
                    val b = setHits.firstOrNull { it.kind == reqKind }
                    assertNotNull("Button kind=$reqKind missing on $name fs=$fs", b)
                    assertTrue("Button kind=$reqKind out of bounds on $name fs=$fs: $b", b!!.x >= 0 && b.y >= 0 && b.x + b.w <= w && b.y + b.h <= h && b.w >= 32 && b.h >= 32)
                }
                val actionStrip = setHits.filter { it.kind in setOf(17, 35, 36) }
                for (i in actionStrip.indices) {
                    for (j in i + 1 until actionStrip.size) {
                        assertTrue("Quick action overlap on $name fs=$fs: ${actionStrip[i]} vs ${actionStrip[j]}", !actionStrip[i].intersects(actionStrip[j]))
                    }
                }
                tapHit(tutBtn!!, w, h, slot)
                assertEquals("Tapping TUTORIAL must open screen 2 on $name fs=$fs", 2, HeliumCore.uiGetPref(4, slot))
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot) == w * h * 4)
                val tutHits = hitsFor(slot)
                val stepBtns = tutHits.filter { it.kind == 11 || it.kind == 16 }
                assertTrue("Tutorial step/footer buttons missing on $name fs=$fs", stepBtns.size >= 4)
                stepBtns.forEach { sb ->
                    assertTrue("Tutorial button out of bounds on $name fs=$fs: $sb", sb.x >= 0 && sb.y >= 0 && sb.x + sb.w <= w && sb.y + sb.h <= h)
                }
            }
        }
    }
    @Test fun settingsSearchMatchesTutorial() {
        assertTrue(HeliumSettings.queryMatches("tutorial", "SETUP Interactive tutorial & setup guide Walk through layout, theme, audio, and car connection steps. TUTORIAL"))
        assertTrue(HeliumSettings.queryMatches("setup guide", "ABOUT Setup guide & tutorial Walk through the setup tutorial again. TUTORIAL"))
        assertEquals(1, HeliumSettings.tabIndexFor("TUTORIAL"))
    }
}
