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
    @Test fun appsMenuAndSettingsTabsComplyAndRouteStreamingServices() {
        assertTrue(HeliumCore.available)
        ensureHostFont()
        val slot = 3
        val sampleApps = (1..24).joinToString("\n") { idx ->
            val media = if (idx <= 5) "1" else "0"
            val sub = if (idx == 1) "3D Navigation" else if (idx <= 5) "Music & Audio" else "Installed App"
            "App $idx\t$sub\t$media"
        }
        val sampleRows = buildString {
            append("D\tTheme Studio\t39 live themes\n")
            append("H\tFOCUS & LAYOUT\n")
            append("T\tFocus mode\tHides the controls dock and trims card clutter for maximum map and media room.\t0\n")
            append("C\tNight mode from\tMANUAL|FOLLOW CAR|LIGHT SENSOR|SUNSET\t1\n")
            append("C\tLayout\tTWIN CHRONO|SOLAR ORBIT|MAP HERO|THEATER|3D ROLLER|50/50 SPLIT|FULL MAP\t2\n")
            append("I\tHead unit certificate\tVerified against Google root.\t1\n")
            append("I\tGoogle Android Auto\tDisable if it steals USB.\t0\n")
            append("B\tInteractive tutorial\tWalk through layout, theme, audio, and car connection steps.\tTUTORIAL\n")
            append("N\tThe car follows your head unit night signal automatically.\n")
        }
        val screens = listOf(
            Triple("small_portrait", 400, 800),
            Triple("wvga_landscape", 800, 480),
            Triple("car_hd", 1280, 720),
            Triple("phone_portrait", 1080, 2340)
        )
        for ((name, w, h) in screens) {
            val buf = ByteBuffer.allocateDirect(w * h * 4)
            for (fs in listOf(1.0f, 1.35f)) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
                HeliumCore.uiSetFontScale(fs, slot)
                HeliumCore.uiSetText(0, "10:42 PM", slot)
                HeliumCore.uiSetText(1, "Midnight City", slot)
                HeliumCore.uiSetText(2, "M83", slot)
                HeliumCore.uiSetText(3, "Spotify", slot)
                HeliumCore.uiSetText(5, sampleApps, slot)
                HeliumCore.uiSetText(6, sampleRows, slot)
                HeliumCore.uiSetText(7, HeliumSettings.tabsText(), slot)
                HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), slot)
                val inTop = if (h > w && w >= 1000) 80 else 0
                val inBot = if (h > w && w >= 1000) 50 else 0
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                val appsBtn = hitsFor(slot).firstOrNull { it.kind == 10 && it.arg == 1 }
                assertNotNull("APPS dock button missing on $name fs=$fs", appsBtn)
                tapHit(appsBtn!!, w, h, slot)
                assertEquals(1, HeliumCore.uiGetPref(4, slot))
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                val appHits = hitsFor(slot)
                val catTabs = appHits.filter { it.kind == 49 }
                assertEquals("Expected 3 category tabs on $name fs=$fs", 3, catTabs.size)
                catTabs.forEach { t ->
                    assertTrue("Apps tab out of bounds on $name fs=$fs: $t", t.x >= 0 && t.y >= inTop && t.x + t.w <= w && t.y + t.h <= h - inBot)
                }
                val headerFloor = catTabs.maxOf { it.y + it.h }
                appHits.filter { it.kind == 30 || it.kind == 40 || it.kind == 48 }.forEach { card ->
                    assertTrue("App card/icon bled into sticky header on $name fs=$fs: $card vs $headerFloor", card.y >= headerFloor - 5 && card.y + card.h <= h - inBot + 5)
                }
                tapHit(catTabs[2], w, h, slot)
                assertEquals(2, HeliumCore.uiGetPref(27, slot))
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                val netflixHit = hitsFor(slot).firstOrNull { it.kind == 48 && it.arg == 1 }
                assertNotNull("Netflix streaming card missing on $name fs=$fs", netflixHit)
                tapHit(netflixHit!!, w, h, slot)
                assertEquals(5, HeliumCore.uiGetPref(4, slot))
                assertEquals(-101, HeliumCore.uiGetPref(10, slot))
                val act = HeliumCore.uiPollAction(slot)
                assertEquals(20, act ushr 16)
                assertEquals(1, act and 0xFFFF)
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                HeliumCore.uiOpenSettings(0, slot)
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                HeliumCore.uiOpenSettings(1, slot)
                assertTrue(HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot) == w * h * 4)
                val setTab1Hits = hitsFor(slot)
                val navFloor = setTab1Hits.filter { it.kind == 32 }.maxOf { it.y + it.h }
                setTab1Hits.filter { it.kind == 33 }.forEach { rowHit ->
                    assertTrue("Settings row bled above sticky tab bar on $name fs=$fs: $rowHit vs $navFloor", rowHit.y >= navFloor)
                }
            }
        }
    }
    @Test fun allNineCanonicalLayoutsHavePairwiseDistinctGeometry() {
        assertTrue(HeliumCore.available)
        ensureHostFont()
        val slot = 4
        val w = 1280
        val h = 720
        val buf = ByteBuffer.allocateDirect(w * h * 4)
        val choices = com.amni.drive.ui.TileLayout.CHOICES
        assertEquals(9, choices.size)
        assertEquals(9, choices.map { it.label }.toSet().size)
        val idFor = mapOf(
            com.amni.drive.ui.TileLayout.TWIN_CHRONO to 0,
            com.amni.drive.ui.TileLayout.SOLAR_ORBIT to 1,
            com.amni.drive.ui.TileLayout.HORIZON_DIALS to 3,
            com.amni.drive.ui.TileLayout.STACKED to 7,
            com.amni.drive.ui.TileLayout.SPLIT_50 to 8,
            com.amni.drive.ui.TileLayout.MAP_ONLY to 9,
            com.amni.drive.ui.TileLayout.DRUM_3D to 10,
            com.amni.drive.ui.TileLayout.MAP_FOCUS to 11,
            com.amni.drive.ui.TileLayout.MEDIA_FOCUS to 12
        )
        data class Sig(val name: String, val shape: String, val mapX: Int, val mapY: Int, val mapW: Int, val mapH: Int, val medX: Int, val medY: Int, val medW: Int, val medH: Int)
        val sigs = choices.map { tl ->
            HeliumCore.uiInitHeadless(0, idFor.getValue(tl), 1, true, slot)
            assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
            Sig(tl.name, tl.mapShape, HeliumCore.uiGetPref(12, slot), HeliumCore.uiGetPref(13, slot), HeliumCore.uiGetPref(14, slot), HeliumCore.uiGetPref(15, slot), HeliumCore.uiGetPref(16, slot), HeliumCore.uiGetPref(17, slot), HeliumCore.uiGetPref(18, slot), HeliumCore.uiGetPref(19, slot))
        }
        for (i in sigs.indices) {
            for (j in i + 1 until sigs.size) {
                val a = sigs[i]
                val b = sigs[j]
                val maxDelta = maxOf(kotlin.math.abs(a.mapX - b.mapX), kotlin.math.abs(a.mapY - b.mapY), kotlin.math.abs(a.mapW - b.mapW), kotlin.math.abs(a.mapH - b.mapH), kotlin.math.abs(a.medX - b.medX), kotlin.math.abs(a.medY - b.medY), kotlin.math.abs(a.medW - b.medW), kotlin.math.abs(a.medH - b.medH))
                assertTrue("Layouts ${a.name} and ${b.name} are near-duplicates: $a vs $b", a.shape != b.shape || maxDelta >= 80)
            }
        }
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
    @Test fun tileStatusTwoActionPillsComplyAtSmallestScreenAndMaxTextScale() {
        assertTrue(HeliumCore.available)
        ensureHostFont()
        val slot = 5
        val screens = listOf(
            Triple("small_portrait", 400, 800),
            Triple("wvga_landscape", 800, 480),
            Triple("car_hd", 1280, 720)
        )
        for ((name, w, h) in screens) {
            val buf = ByteBuffer.allocateDirect(w * h * 4)
            for (fs in listOf(1.0f, 1.35f)) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
                HeliumCore.uiSetFontScale(fs, slot)
                HeliumCore.uiSetText(5, "Spotify\tMusic & Audio\t1\n", slot)
                HeliumCore.uiSetText(10, "Spotify: Wireless debugging is ON - tap to connect car windows.\tCONNECT NOW\tPLAY AUDIO NOW", slot)
                HeliumCore.uiOpenTile(0, slot)
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
                val tileHits = hitsFor(slot)
                val b1 = tileHits.firstOrNull { it.kind == 34 }
                val b2 = tileHits.firstOrNull { it.kind == 37 }
                assertNotNull("Primary tile button missing on $name fs=$fs", b1)
                assertNotNull("Secondary tile PLAY AUDIO NOW button missing on $name fs=$fs", b2)
                assertTrue("Tile buttons overlap on $name fs=$fs: $b1 vs $b2", !b1!!.intersects(b2!!))
                listOf(b1, b2).forEach { b ->
                    assertTrue("Tile button out of bounds on $name fs=$fs: $b", b.x >= 0 && b.y >= 0 && b.x + b.w <= w && b.y + b.h <= h && b.h >= 38)
                }
            }
        }
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
}
