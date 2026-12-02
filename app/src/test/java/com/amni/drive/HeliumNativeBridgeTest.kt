package com.amni.drive
import com.amni.drive.helium.HeliumCore
import com.amni.drive.helium.HeliumSettings
import com.amni.drive.link.LinkProto
import com.amni.drive.map.RoutePoint
import com.amni.drive.map.TurnGuidance
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.WebLoginActivity
import com.amni.drive.wire.AaAapVersion
import com.amni.drive.wire.AaFrame
import com.amni.drive.wire.AaFrameCodec
import com.amni.drive.wire.AaPb
import com.amni.drive.wire.AaSession
import com.amni.drive.wire.AaSessionState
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
        val payload = "hello-car".toByteArray()
        val encoded = AaFrameCodec.encode(AaFrame(3, 5, payload))
        val decoded = AaFrameCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(3, decoded!!.channel)
        assertEquals(5, decoded.flags)
        assertTrue(payload.contentEquals(decoded.payload))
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
        val sess = AaSession()
        sess.onTransportUp()
        assertEquals(AaSessionState.TRANSPORT_UP, sess.state)
        sess.markHelloSent()
        assertEquals(AaSessionState.HELLO_SENT, sess.state)
        sess.close()
        assertEquals(AaSessionState.CLOSED, sess.state)
    }
    @Test fun nativeNavEngineDrmRoutingAndSearchWork() {
        assertTrue(HeliumCore.available)
        assertEquals("You have arrived", TurnGuidance.phrase("arrive", "", ""))
        assertEquals("Turn left onto Main St", TurnGuidance.phrase("turn", "left", "Main St"))
        assertEquals("350 ft", TurnGuidance.distText(100.0))
        assertEquals("1.0 mi", TurnGuidance.distText(1609.34))
        assertEquals("In a quarter mile", TurnGuidance.distSpoken(1800.0))
        val routeDist = TurnGuidance.distToRouteM(listOf(RoutePoint(42.65, -73.75), RoutePoint(42.66, -73.75)), 42.655, -73.75)
        assertTrue("midpoint on route must be near 0m", routeDist < 2.0)
        assertEquals(true, HeliumCore.isDrmStreamingPkg("com.netflix.mediaclient"))
        assertEquals(true, HeliumCore.isDrmStreamingPkg("com.disney.disneyplus"))
        assertEquals(false, HeliumCore.isDrmStreamingPkg("com.spotify.music"))
        assertEquals("netflix", WebAppEntry.matchPackage("com.netflix.mediaclient")?.id)
        assertEquals("ytmusic", WebAppEntry.matchPackage("com.google.android.apps.youtube.music")?.id)
        assertEquals("disney", WebAppEntry.matchPackage("com.disney.disneyplus")?.id)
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
}
