package com.amni.drive
import com.amni.drive.diag.LogScrubber
import com.amni.drive.diag.PerfCounters
import com.amni.drive.gate.AppCategory
import com.amni.drive.gate.DriveState
import com.amni.drive.gate.GateInput
import com.amni.drive.gate.GateManager
import com.amni.drive.gate.GatePolicy
import com.amni.drive.helium.HeliumCore
import com.amni.drive.helium.HeliumSettings
import com.amni.drive.link.LinkProto
import com.amni.drive.map.GeoMath
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.WebLoginActivity
import com.amni.drive.wire.AaAapVersion
import com.amni.drive.wire.AaPb
import com.amni.drive.wire.WirelessAaProto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
class HeliumNativeBridgeTest {
    @Test fun nativeHostLibraryLoadsAndRunsWireCodecs() {
        assertTrue("libamni_drive_he.so host library must load", HeliumCore.available)
        val aapBefore = PerfCounters.aapCodec.get()
        val payload = "hello-car".toByteArray()
        val encoded = HeliumCore.aaFrameEncode(3, 5, payload)
        assertNotNull(encoded)
        val hdr = HeliumCore.aaFrameDecodeHdr(encoded!!)
        assertNotNull(hdr)
        assertEquals(3, (hdr!! ushr 40).toInt() and 0xFF)
        assertEquals(5, (hdr ushr 32).toInt() and 0xFF)
        assertEquals(payload.size, (hdr and 0xFFFFFFFFL).toInt())
        val aapMsg = AaAapVersion.encodeMessage(0, 0x0001, byteArrayOf(0, 1, 0, 7))
        val parsed = AaAapVersion.tryParse(aapMsg, 0)
        assertNotNull(parsed)
        assertEquals(0, parsed!!.channel)
        assertEquals(0x0001, parsed.msgId)
        assertEquals(1 to 7, AaAapVersion.cappedVersionReply(1, 9))
        assertEquals(1 to 4, AaAapVersion.cappedVersionReply(1, 4))
        val ackBody = AaPb.cat(AaPb.u32(1, 0), AaPb.u32(2, 4))
        assertEquals(4, HeliumCore.aapParseMediaAck(ackBody))
        val waaBytes = WirelessAaProto.encodeFrame(WirelessAaProto.MSG_WIFI_INFO_REQUEST, payload)
        val waaFrame = WirelessAaProto.readFrame(ByteArrayInputStream(waaBytes))
        assertNotNull(waaFrame)
        assertEquals(WirelessAaProto.MSG_WIFI_INFO_REQUEST, waaFrame!!.msgId)
        assertTrue(payload.contentEquals(waaFrame.payload))
        val linkOut = ByteArrayOutputStream()
        LinkProto.write(linkOut, LinkProto.PING, payload)
        val linkRead = LinkProto.read(ByteArrayInputStream(linkOut.toByteArray()))
        assertNotNull(linkRead)
        assertEquals(LinkProto.PING, linkRead!!.first)
        assertTrue(payload.contentEquals(linkRead.second))
        assertEquals(1, HeliumCore.aaSessionNextState(0, 0))
        assertEquals(2, HeliumCore.aaSessionNextState(1, 1))
        assertEquals(6, HeliumCore.aaSessionNextState(2, 4))
        assertTrue("PerfCounters.aapCodec must track native wire/AAP calls", PerfCounters.aapCodec.get() > aapBefore)
    }
    @Test fun nativeNavEngineDrmRoutingAndSearchWork() {
        assertTrue(HeliumCore.available)
        val scrubBefore = PerfCounters.scrub.get()
        val geoBefore = PerfCounters.geoGate.get()
        LogScrubber.scrub("token=abc123456789")
        GeoMath.haversineM(42.65, -73.75, 42.66, -73.75)
        GateManager.decide(GateInput(AppCategory.NAV, GatePolicy.GATED, DriveState.MOVING, true, false))
        assertTrue(PerfCounters.scrub.get() > scrubBefore)
        assertTrue(PerfCounters.geoGate.get() >= geoBefore + 2)
        assertEquals("You have arrived", HeliumCore.turnPhrase("arrive", "", ""))
        assertEquals("Turn left onto Main St", HeliumCore.turnPhrase("turn", "left", "Main St"))
        assertEquals("350 ft", HeliumCore.distText(100.0))
        assertEquals("1.0 mi", HeliumCore.distText(1609.34))
        assertEquals("In a quarter mile", HeliumCore.distSpoken(1800.0))
        val routeDist = HeliumCore.polylineDistM(doubleArrayOf(42.65, -73.75, 42.66, -73.75), 2, 42.655, -73.75)!!
        assertTrue("midpoint on route must be near 0m", routeDist < 2.0)
        assertEquals(true, HeliumCore.isDrmStreamingPkg("com.netflix.mediaclient"))
        assertEquals(true, HeliumCore.isDrmStreamingPkg("com.disney.disneyplus"))
        assertEquals(false, HeliumCore.isDrmStreamingPkg("com.google.android.youtube"))
        assertEquals(false, HeliumCore.isDrmStreamingPkg("com.spotify.music"))
        assertEquals(false, HeliumCore.isDrmStreamingPkg("com.google.android.apps.youtube.music"))
        assertEquals(null, WebAppEntry.matchPackage("com.netflix.mediaclient"))
        assertEquals(null, WebAppEntry.matchPackage("com.disney.disneyplus"))
        assertEquals(null, WebAppEntry.matchPackage("com.google.android.youtube"))
        assertEquals(null, WebAppEntry.matchPackage("com.google.android.apps.youtube.music"))
        assertEquals(null, WebAppEntry.matchPackage("com.spotify.music"))
        assertEquals(null, WebAppEntry.matchPackage("com.soundcloud.android"))
        assertEquals("amni-weather", WebAppEntry.matchPackage("com.amni.weather")?.id)
        assertEquals("Mozilla/5.0 (Linux; Android 15) Chrome/131.0", WebLoginActivity.cleanChromeUserAgent("Mozilla/5.0 (Linux; Android 15; wv) Version/4.0 Chrome/131.0"))
        assertTrue(HeliumSettings.queryMatches("night car", "LOOK Night mode from The car"))
        assertFalse(HeliumSettings.queryMatches("night wifi", "LOOK Night mode from The car"))
    }
    @Test fun nativeUnifiedSettingsStudioDropdownAndSearchRender() {
        assertTrue(HeliumCore.available)
        val fontFile = listOf("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf", "app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf").map(::File).first { it.exists() }
        val fontMethod = HeliumCore::class.java.getDeclaredMethod("nativeLoadFont", ByteArray::class.java).apply { isAccessible = true }
        assertEquals(1, fontMethod.invoke(HeliumCore, fontFile.readBytes()))
        HeliumCore.uiSetText(7, HeliumSettings.tabsText())
        HeliumCore.uiSetText(11, HeliumSettings.themeNamesText())
        HeliumCore.uiSetText(6, "D\tTheme Studio\t39 live themes\nH\tFOCUS\nT\tFocus mode\tHide dock\t0\n")
        HeliumCore.uiOpenSettings(0)
        val w = 1280
        val h = 720
        val buf = ByteBuffer.allocateDirect(w * h * 4)
        assertEquals(w * h * 4, HeliumCore.uiRender(buf, w, h))
        val hits = (0 until HeliumCore.uiGetPref(11)).map { i ->
            val b = 100 + i * 6
            IntArray(6) { k -> HeliumCore.uiGetPref(b + k) }
        }
        val ddHit = hits.firstOrNull { it[4] == 45 }
        val searchHit = hits.firstOrNull { it[4] == 41 }
        assertNotNull("39-Theme Preview Dropdown hit must exist", ddHit)
        assertNotNull("Settings SEARCH button hit must exist", searchHit)
        HeliumCore.uiTouch(0, ddHit!![0] + ddHit[2] / 2f, ddHit[1] + ddHit[3] / 2f, w.toFloat(), h.toFloat())
        HeliumCore.uiTouch(2, ddHit[0] + ddHit[2] / 2f, ddHit[1] + ddHit[3] / 2f, w.toFloat(), h.toFloat())
        assertEquals(1, HeliumCore.uiGetPref(23))
        assertEquals(w * h * 4, HeliumCore.uiRender(buf, w, h))
        val themeCards = (0 until HeliumCore.uiGetPref(11)).count { i -> HeliumCore.uiGetPref(100 + i * 6 + 4) == 12 }
        assertTrue("Expanded theme dropdown must show live preview cards", themeCards >= 4)
        HeliumCore.uiTouch(0, searchHit!![0] + searchHit[2] / 2f, searchHit[1] + searchHit[3] / 2f, w.toFloat(), h.toFloat())
        HeliumCore.uiTouch(2, searchHit[0] + searchHit[2] / 2f, searchHit[1] + searchHit[3] / 2f, w.toFloat(), h.toFloat())
        assertEquals(1, HeliumCore.uiGetPref(25))
        assertEquals(w * h * 4, HeliumCore.uiRender(buf, w, h))
        val keyHit = (0 until HeliumCore.uiGetPref(11)).map { i -> IntArray(6) { k -> HeliumCore.uiGetPref(100 + i * 6 + k) } }.firstOrNull { it[4] == 42 }
        assertNotNull("Search keyboard key must render when search is open", keyHit)
        HeliumCore.uiTouch(0, keyHit!![0] + keyHit[2] / 2f, keyHit[1] + keyHit[3] / 2f, w.toFloat(), h.toFloat())
        HeliumCore.uiTouch(2, keyHit[0] + keyHit[2] / 2f, keyHit[1] + keyHit[3] / 2f, w.toFloat(), h.toFloat())
        assertTrue("Tapping Helium search key must update search query", HeliumCore.uiGetSearch().isNotEmpty())
    }
    @Test fun nativeMediaPodEmbedFlagsAndPhoneTileDpi() {
        assertTrue(HeliumCore.available)
        assertEquals(10, com.amni.drive.shell.ShellAngel.VERSION)
        assertEquals(7, com.amni.drive.shell.ShellAngel.MIN_COMPAT)
        assertEquals(11, com.amni.drive.shell.ShellAngel.DIAG)
        assertEquals(12, com.amni.drive.shell.ShellAngel.AUTH)
        assertEquals(11, HeliumCore.voiceIntentKind("Costco in Google Maps"))
        assertEquals("Costco", HeliumCore.voiceIntentQuery("Costco in Google Maps"))
        assertEquals(12, HeliumCore.voiceIntentKind("Navigate to 123 Oak St on Google Maps"))
        assertEquals("123 Oak St", HeliumCore.voiceIntentQuery("Navigate to 123 Oak St on Google Maps"))
        assertTrue(com.amni.drive.ui.DashChoices.isNavApp("com.google.android.apps.maps"))
        assertTrue(com.amni.drive.ui.DashChoices.isNavApp("com.waze"))
        assertEquals(134, HeliumCore.phoneTileDpi(320, 700))
        assertEquals(120, HeliumCore.phoneTileDpi(200, 500))
        assertEquals(420, HeliumCore.phoneTileDpi(1080, 2000))
        val w = 1280
        val h = 720
        val buf = ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiInitHeadless(0, 8, 1, true, 7)
        HeliumCore.uiSetFlags(false, false, 0, false, 0, 1, 7)
        HeliumCore.uiRender(buf, w, h, 7)
        assertTrue(HeliumCore.uiGetPref(18, 7) > 200)
        assertTrue(HeliumCore.uiGetPref(19, 7) > 200)
        val hitsFallback = (0 until HeliumCore.uiGetPref(11, 7)).map { i -> HeliumCore.uiGetPref(100 + i * 6 + 4, 7) }
        assertTrue("Fallback Media pod must expose LIVE APP pill (hit 34)", 34 in hitsFallback)
        assertTrue("Fallback Media pod must expose music picker zone (hit 52)", 52 in hitsFallback)
        val playCountFallback = hitsFallback.count { it == 24 }
        assertTrue(playCountFallback >= 1)
        HeliumCore.uiSetFlags(false, false, 0, false, 0, 3, 7)
        HeliumCore.uiRender(buf, w, h, 7)
        val hitsLive = (0 until HeliumCore.uiGetPref(11, 7)).map { i -> HeliumCore.uiGetPref(100 + i * 6 + 4, 7) }
        assertFalse("Live embedded Media pod must hide LIVE APP pill so native app receives touches", 34 in hitsLive)
        assertFalse("Live embedded Media pod must hide fallback music picker zone", 52 in hitsLive)
        assertEquals(playCountFallback - 1, hitsLive.count { it == 24 })
        HeliumCore.uiSetFlags(false, false, 0, false, 0, 0, 7)
    }
}
