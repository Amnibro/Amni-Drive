package com.amni.drive
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.view.MotionEvent
import com.amni.drive.helium.HeliumLive
import com.amni.drive.launcher.MapEmbedDensity
import com.amni.drive.map.NarrationPolicy
import com.amni.drive.ui.DockButtons
import com.amni.drive.ui.NightModeSource
import com.amni.drive.ui.TileLayout
import com.amni.drive.ui.UiTheme
import com.amni.drive.wire.AaPostTls
import com.amni.drive.wire.CarMic
import com.amni.drive.wire.CarSession
import com.amni.drive.wire.PhoneAudioMute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
class HeliumDriveFeaturesTest {
    @Test
    fun touchActionCancelDoesNotFreezeMapDrag() {
        assertEquals(MotionEvent.ACTION_DOWN, AaPostTls.mapTouchAction(0))
        assertEquals(MotionEvent.ACTION_UP, AaPostTls.mapTouchAction(1))
        assertEquals(MotionEvent.ACTION_MOVE, AaPostTls.mapTouchAction(2))
        assertEquals(MotionEvent.ACTION_CANCEL, AaPostTls.mapTouchAction(3))
        assertNull(AaPostTls.mapTouchAction(5))
        assertNull(AaPostTls.mapTouchAction(6))
    }
    @Test
    fun autoMutePhoneOnUsbCarAudioLifecycle() {
        assertEquals(1, PhoneAudioMute.decide(connected = true, speakers = true, btA2dp = false, enabled = true, curVol = 10, saved = -1))
        assertEquals(0, PhoneAudioMute.decide(connected = true, speakers = true, btA2dp = false, enabled = true, curVol = 0, saved = 10))
        assertEquals(0, PhoneAudioMute.decide(connected = true, speakers = true, btA2dp = true, enabled = true, curVol = 10, saved = -1))
        assertEquals(2, PhoneAudioMute.decide(connected = false, speakers = false, btA2dp = false, enabled = true, curVol = 0, saved = 10))
        assertEquals(2, PhoneAudioMute.decide(connected = true, speakers = true, btA2dp = false, enabled = false, curVol = 0, saved = 10))
    }
    @Test
    fun narrationPolicyGuardsRingerAndRoutes() {
        assertEquals(NarrationPolicy.Route.CAR, NarrationPolicy.routeFor(true, listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)))
        assertEquals(NarrationPolicy.Route.EXTERNAL, NarrationPolicy.routeFor(false, listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
        assertEquals(NarrationPolicy.Route.SPEAKER, NarrationPolicy.routeFor(false, listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)))
        assertEquals(NarrationPolicy.Verdict.SPEAK, NarrationPolicy.verdict(true, true, false, NarrationPolicy.Route.CAR, AudioManager.RINGER_MODE_SILENT))
        assertEquals(NarrationPolicy.Verdict.RINGER_SILENCED, NarrationPolicy.verdict(true, true, false, NarrationPolicy.Route.SPEAKER, AudioManager.RINGER_MODE_SILENT))
        assertEquals(NarrationPolicy.Verdict.NO_SESSION, NarrationPolicy.verdict(true, false, false, NarrationPolicy.Route.CAR, AudioManager.RINGER_MODE_NORMAL))
        assertEquals(NarrationPolicy.Verdict.VOICE_OFF, NarrationPolicy.verdict(false, true, true, NarrationPolicy.Route.CAR, AudioManager.RINGER_MODE_NORMAL))
    }
    @Test
    fun mapEmbedDensityAndHeliumLiveStrings() {
        assertTrue(MapEmbedDensity.overlaps(800, 480, 240))
        assertTrue(MapEmbedDensity.dpi(800, 480, 240) <= 240)
        assertEquals("HEADING E · 64 MPH", HeliumLive.navLine(true, 90f, 64))
        assertEquals("No GPS fix yet", HeliumLive.navLine(false, null, null))
    }
    @Test
    fun carMicPayloadStripsTimestampAndCarSessionPaths() {
        val frame = ByteArray(12) { it.toByte() }
        val pcm = CarMic.payload(0, frame)
        assertEquals(4, pcm?.size)
        assertEquals(12, CarMic.payload(1, frame)?.size)
        assertNull(CarMic.payload(2, frame))
        assertNull(CarMic.payload(0, ByteArray(8)))
        val paths = CarSession.paths(true, true, true, 7, 7, true, true)
        assertTrue(paths.all { it.ok })
        assertFalse(CarSession.paths(true, true, true, 7, 7, false, true).first { it.name == "keyboard" }.ok)
    }
    @Test
    fun defaultThemeEnablesSwapFocusDockAndCarNightMode() {
        val th = UiTheme()
        assertEquals(NightModeSource.CAR, th.nightModeSource)
        assertEquals(TileLayout.MAP_FOCUS, th.tileLayout)
        assertEquals(com.amni.drive.ui.AppFont.ATKINSON_BOLD, th.appFont)
        assertEquals(7, com.amni.drive.ui.AppFont.entries.size)
        assertTrue((th.dockMask and DockButtons.SWAP) != 0)
        assertTrue((th.dockMask and DockButtons.FOCUS) != 0)
        assertFalse(th.focusMode)
        assertFalse(th.swapMapMedia)
    }
    @Test
    fun catalogsWeatherAndWidgetsUsePlainTextWithoutEmojis() {
        fun isPlainAscii(s: String) = s.isNotEmpty() && s.all { it.code in 32..126 }
        com.amni.drive.update.OtaUpdater.FALLBACK_CATALOG.forEach { assertTrue(it.id, isPlainAscii(it.emoji)) }
        com.amni.drive.ui.WebAppEntry.CATALOG.forEach { assertTrue(it.id, isPlainAscii(it.emoji)) }
        com.amni.drive.ui.DashWidget.entries.forEach { assertTrue(it.name, isPlainAscii(it.emoji)) }
        com.amni.drive.ui.PermissionGuide.items(34).forEach { assertTrue(it.id.name, isPlainAscii(it.emoji)) }
        listOf(0, 2, 45, 61, 71, 95, 96, 999).forEach { code ->
            val w = com.amni.drive.weather.WeatherNow(72, code, 5, 50)
            assertTrue("wx $code", isPlainAscii(w.emoji))
        }
        val parsed = com.amni.drive.update.OtaUpdater.parseCatalogJson("""{"apps":[{"id":"t","name":"Test","packageName":"com.test","emoji":"🚀","downloadUrl":"https://example.com/a.apk"}]}""")
        assertEquals("APP", parsed.first().emoji)
    }
}
