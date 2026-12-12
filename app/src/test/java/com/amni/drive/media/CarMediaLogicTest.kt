package com.amni.drive.media
import com.amni.drive.helium.HeliumCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class CarMediaLogicTest {
    @Test fun pickPrefersChosenWhenPlayingOrIdle() {
        assertTrue(HeliumCore.available)
        assertEquals(1, HeliumCore.mediaPick(1, 3, 0b010))
        assertEquals(1, HeliumCore.mediaPick(1, 3, 0))
    }
    @Test fun pickFollowsWhateverIsPlayingWhenChosenIsSilent() {
        assertEquals(2, HeliumCore.mediaPick(0, 3, 0b100))
        assertEquals(0, HeliumCore.mediaPick(-1, 3, 0b101))
    }
    @Test fun pickFallsBackToFirstSessionAndHandlesEmpty() {
        assertEquals(0, HeliumCore.mediaPick(-1, 2, 0))
        assertEquals(-1, HeliumCore.mediaPick(0, 0, 0))
        assertEquals(0, HeliumCore.mediaPick(7, 2, 0))
    }
    @Test fun toggleBecomesPauseWhilePlayingAndPlayOtherwise() {
        assertEquals(3, HeliumCore.mediaResolve(1, true))
        assertEquals(2, HeliumCore.mediaResolve(1, false))
        assertEquals(4, HeliumCore.mediaResolve(4, true))
        assertEquals(5, HeliumCore.mediaResolve(5, false))
    }
    @Test fun mediaKeysMapToActionsAndOthersAreIgnored() {
        assertEquals(1, HeliumCore.mediaKeyAction(85))
        assertEquals(4, HeliumCore.mediaKeyAction(87))
        assertEquals(0, HeliumCore.mediaKeyAction(24))
    }
    @Test fun disconnectPausesForNoisyUsbSessionAndAudioBluetoothOnly() {
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.NOISY, -1))
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.USB, -1))
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.SESSION, -1))
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, 0x0400))
        assertFalse(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, 0x0700))
        assertFalse(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, -1))
        assertFalse(HeliumCore.disconnectPause(99, 0x0400))
    }
    @Test fun wirelessAdbDiscoveryAndPortPickingWorksWithoutFalseNegative() {
        assertTrue(HeliumCore.adbIsLocalIp("127.0.0.1", "192.168.1.44"))
        assertTrue(HeliumCore.adbIsLocalIp("::1", "192.168.1.44"))
        assertTrue(HeliumCore.adbIsLocalIp("192.168.1.44", "10.0.0.5,192.168.1.44"))
        assertTrue(HeliumCore.adbIsLocalIp("fe80::1%wlan0", "fe80::1%wlan0,192.168.1.44"))
        assertFalse(HeliumCore.adbIsLocalIp("192.168.1.99", "192.168.1.44,10.0.0.5"))
        assertEquals(41237, HeliumCore.adbPickPort(41237, 5555, 39111))
        assertEquals(5555, HeliumCore.adbPickPort(-1, 5555, 39111))
        assertEquals(39111, HeliumCore.adbPickPort(-1, -1, 39111))
        assertEquals(-1, HeliumCore.adbPickPort(-1, -1, -1))
    }
    @Test fun nativeMusicAppsNeverRouteToWebAndOpenNativePlayerOrApp() {
        assertEquals(0, HeliumCore.mediaPlayFallback(bridged = true, hasPreferred = true, hasInstalled = true))
        assertEquals(1, HeliumCore.mediaPlayFallback(bridged = false, hasPreferred = true, hasInstalled = true))
        assertEquals(2, HeliumCore.mediaPlayFallback(bridged = false, hasPreferred = false, hasInstalled = true))
        assertEquals(3, HeliumCore.mediaPlayFallback(bridged = false, hasPreferred = false, hasInstalled = false))
        assertEquals(3, HeliumCore.tileOpenDecide(isMap = false, isDrm = false, hasWeb = true, isAudio = true, engineReady = false, carMode = true))
        assertEquals(1, HeliumCore.tileOpenDecide(isMap = false, isDrm = true, hasWeb = true, isAudio = true, engineReady = true, carMode = true))
        assertEquals(4, HeliumCore.tileOpenDecide(isMap = false, isDrm = false, hasWeb = true, isAudio = true, engineReady = false, carMode = false))
        assertEquals(4, HeliumCore.tileOpenDecide(isMap = false, isDrm = false, hasWeb = false, isAudio = true, engineReady = true, carMode = false))
        assertEquals(3, HeliumCore.tileOpenDecide(isMap = false, isDrm = true, hasWeb = false, isAudio = false, engineReady = true, carMode = true))
        assertEquals(4, HeliumCore.tileOpenDecide(isMap = false, isDrm = true, hasWeb = false, isAudio = false, engineReady = true, carMode = false))
        assertEquals(1, HeliumCore.tileOpenDecide(isMap = false, isDrm = false, hasWeb = false, isAudio = false, engineReady = true, carMode = true))
        assertEquals(2, HeliumCore.tileOpenDecide(isMap = false, isDrm = false, hasWeb = true, isAudio = false, engineReady = false, carMode = true))
    }
    @Test fun tappingMediaPodArtworkOpensMusicPickerWhilePlayPillStillToggles() {
        val slot = 7
        val w = 1280
        val h = 720
        val buf = java.nio.ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        val hits = (0 until HeliumCore.uiGetPref(11, slot)).map { i ->
            val b = 100 + i * 6
            IntArray(6) { k -> HeliumCore.uiGetPref(b + k, slot) }
        }
        val playHit = hits.lastOrNull { it[4] == 24 }
        val pickerHit = hits.firstOrNull { it[4] == 52 }
        org.junit.Assert.assertNotNull("Media pod PLAY pill missing", playHit)
        org.junit.Assert.assertNotNull("Media pod music-picker zone missing", pickerHit)
        HeliumCore.uiTouch(0, playHit!![0] + playHit[2] * 0.5f, playHit[1] + playHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, playHit[0] + playHit[2] * 0.5f, playHit[1] + playHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        assertEquals(1, HeliumCore.uiPollAction(slot) ushr 16)
        assertEquals(0, HeliumCore.uiGetPref(4, slot))
        HeliumCore.uiTouch(0, pickerHit!![0] + pickerHit[2] * 0.5f, pickerHit[1] + 18f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, pickerHit[0] + pickerHit[2] * 0.5f, pickerHit[1] + 18f, w.toFloat(), h.toFloat(), slot)
        assertEquals(1, HeliumCore.uiGetPref(4, slot))
        assertEquals(1, HeliumCore.uiGetPref(27, slot))
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
    @Test fun navDockButtonTogglesFullMapAndNativeMediaDeckRendersWithoutWeb() {
        val slot = 7
        val w = 1280
        val h = 720
        val buf = java.nio.ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
        HeliumCore.uiSetTelemetryState(0, 72, true, true, true, false, 0, slot)
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        fun hitsNow() = (0 until HeliumCore.uiGetPref(11, slot)).map { i ->
            val b = 100 + i * 6
            IntArray(6) { k -> HeliumCore.uiGetPref(b + k, slot) }
        }
        val navBtn = hitsNow().firstOrNull { it[4] == 53 }
        org.junit.Assert.assertNotNull("NAV dock button (kind 53) must exist", navBtn)
        HeliumCore.uiTouch(0, navBtn!![0] + navBtn[2] * 0.5f, navBtn[1] + navBtn[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, navBtn[0] + navBtn[2] * 0.5f, navBtn[1] + navBtn[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        val act1 = HeliumCore.uiPollAction(slot)
        assertEquals(22, act1 ushr 16)
        assertEquals(9, act1 and 0xFFFF)
        assertEquals(9, HeliumCore.uiGetPref(1, slot))
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        val navBtn2 = hitsNow().firstOrNull { it[4] == 53 }!!
        HeliumCore.uiTouch(0, navBtn2[0] + navBtn2[2] * 0.5f, navBtn2[1] + navBtn2[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, navBtn2[0] + navBtn2[2] * 0.5f, navBtn2[1] + navBtn2[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        val act2 = HeliumCore.uiPollAction(slot)
        assertEquals(22, act2 ushr 16)
        assertEquals(11, act2 and 0xFFFF)
        assertEquals(11, HeliumCore.uiGetPref(1, slot))
        HeliumCore.uiSetText(10, "NATIVE_MEDIA\tSpotify", slot)
        HeliumCore.uiSetText(6, "H\tLIBRARY\nB\tLiked Songs\tSpotify\tPLAY\n", slot)
        HeliumCore.uiOpenTile(0, slot)
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        assertEquals(0, HeliumCore.uiGetPref(8, slot))
        val mediaHits = hitsNow().map { it[4] }.toSet()
        assertTrue(mediaHits.containsAll(setOf(22, 23, 24, 25, 33, 37)))
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
    @Test fun voiceIntentAndOtaBannerStateRoutePlacesToMapAndMusicToMedia() {
        assertEquals(1, HeliumCore.voiceIntentKind("Starbucks"))
        assertEquals("Starbucks", HeliumCore.voiceIntentQuery("Starbucks"))
        assertEquals(1, HeliumCore.voiceIntentKind("find nearest gas station"))
        assertEquals("nearest gas station", HeliumCore.voiceIntentQuery("find nearest gas station"))
        assertEquals(2, HeliumCore.voiceIntentKind("Navigate to Costco"))
        assertEquals("Costco", HeliumCore.voiceIntentQuery("Navigate to Costco"))
        assertEquals(3, HeliumCore.voiceIntentKind("Play Daft Punk"))
        assertEquals("Daft Punk", HeliumCore.voiceIntentQuery("Play Daft Punk"))
        assertEquals(4, HeliumCore.voiceIntentKind("play music"))
        assertEquals(5, HeliumCore.voiceIntentKind("pause music"))
        assertEquals(7, HeliumCore.voiceIntentKind("next song"))
        assertEquals(8, HeliumCore.voiceIntentKind("previous track"))
        assertEquals(2, HeliumCore.otaBannerState(downloading = false, hasPending = false, hasNotice = true, actionable = false))
        assertEquals(2, HeliumCore.otaBannerState(downloading = true, hasPending = false, hasNotice = false, actionable = true))
        assertEquals(1, HeliumCore.otaBannerState(downloading = false, hasPending = false, hasNotice = false, actionable = true))
        assertEquals(0, HeliumCore.otaBannerState(downloading = false, hasPending = false, hasNotice = false, actionable = false))
        val slot = 7
        val w = 1280
        val h = 720
        val buf = java.nio.ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
        HeliumCore.uiSetTelemetryState(0, 72, false, false, true, false, 2, slot)
        HeliumCore.uiSetText(4, "VOICE: Listening... speak now", slot)
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        val hits = (0 until HeliumCore.uiGetPref(11, slot)).map { i ->
            val b = 100 + i * 6
            IntArray(6) { k -> HeliumCore.uiGetPref(b + k, slot) }
        }
        val otaHit = hits.firstOrNull { it[4] == 28 }
        org.junit.Assert.assertNotNull("Top OTA/Voice status banner hit zone missing", otaHit)
        HeliumCore.uiTouch(0, otaHit!![0] + otaHit[2] * 0.5f, otaHit[1] + otaHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, otaHit[0] + otaHit[2] * 0.5f, otaHit[1] + otaHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        assertEquals(11, HeliumCore.uiPollAction(slot) ushr 16)
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
    @Test fun bluetoothPackagesExcludedAndBtDisconnectPausePreservesCarBluetoothAudio() {
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.bluetooth"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.google.android.bluetooth"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.samsung.android.bluetooth"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.bluetooth.avrcpcontroller"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.server.telecom"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.google.android.projection.gearhead"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.amni.drive"))
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.amniscient.map"))
        assertTrue(HeliumCore.isSystemNonMediaPkg(""))
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.spotify.music"))
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.google.android.apps.youtube.music"))
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.apple.android.music"))
        assertFalse(HeliumCore.isSystemNonMediaPkg("org.videolan.vlc"))
        assertTrue(HeliumCore.btAudioConnected(intArrayOf(2, 8), 0, false))
        assertTrue(HeliumCore.btAudioConnected(intArrayOf(2, 26), 0, false))
        assertTrue(HeliumCore.btAudioConnected(intArrayOf(2, 27), 0, false))
        assertTrue(HeliumCore.btAudioConnected(intArrayOf(2), 1, false))
        assertFalse(HeliumCore.btAudioConnected(intArrayOf(1, 2), 0, false))
        assertFalse(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, btAudioActive = true, usbAudioStreaming = false))
        assertFalse(HeliumCore.disconnectPauseBt(CarDisconnectPause.SESSION, -1, btAudioActive = true, usbAudioStreaming = false))
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, btAudioActive = false, usbAudioStreaming = false))
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, btAudioActive = true, usbAudioStreaming = true))
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.BLUETOOTH, 0x0400, btAudioActive = false, usbAudioStreaming = false))
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.NOISY, -1, btAudioActive = true, usbAudioStreaming = false))
    }
    @Test fun nativeAppWindowFlagCascadeAuthEmbedMaskTouchClampAndTileTopControlsWork() {
        assertEquals(1 or 2 or 64 or 128 or 256 or 131072 or 1024 or 2048 or 4096 or 8192 or 16384 or 32768, HeliumCore.virtualDisplayFlagTier(37, 0))
        assertEquals(1 or 2 or 8 or 64 or 128 or 256 or 1024 or 2048 or 4096 or 8192 or 16384 or 32768, HeliumCore.virtualDisplayFlagTier(36, 0))
        assertEquals(1 or 2 or 8 or 64 or 128 or 256 or 1024 or 2048 or 4096 or 8192 or 16384 or 32768, HeliumCore.virtualDisplayFlagTier(37, 1))
        assertEquals(1 or 2 or 8 or 64 or 128 or 256 or 1024 or 2048 or 8192, HeliumCore.virtualDisplayFlagTier(37, 2))
        assertEquals(1 or 2 or 8 or 64 or 128 or 256 or 8192, HeliumCore.virtualDisplayFlagTier(37, 3))
        assertEquals(1 or 2 or 8 or 64 or 256, HeliumCore.virtualDisplayFlagTier(37, 4))
        assertEquals(1 or 2 or 8, HeliumCore.virtualDisplayFlagTier(37, 5))
        assertEquals(-1, HeliumCore.virtualDisplayFlagTier(37, 7))
        assertTrue(HeliumCore.adbWifiAvailable(hasWifiAnyNet = true, activeWifi = false, wifiMgrOn = false))
        assertTrue(HeliumCore.adbWifiAvailable(hasWifiAnyNet = false, activeWifi = false, wifiMgrOn = true))
        assertFalse(HeliumCore.adbWifiAvailable(hasWifiAnyNet = false, activeWifi = false, wifiMgrOn = false))
        assertTrue(HeliumCore.adbShouldUpgradeAngel(-1, 10, 7, false, false, false))
        assertTrue(HeliumCore.adbShouldUpgradeAngel(9, 10, 7, false, true, false))
        assertFalse(HeliumCore.adbShouldUpgradeAngel(9, 10, 7, false, false, false))
        assertFalse(HeliumCore.adbShouldUpgradeAngel(10, 10, 7, true, true, true))
        assertEquals(-1, HeliumCore.adbExtractPort("482913"))
        assertEquals(41237, HeliumCore.adbExtractPort("482913:41237"))
        assertEquals(45155, HeliumCore.adbExtractPort("45155 482913"))
        assertEquals(5555, HeliumCore.adbExtractPort("5555"))
        assertTrue(HeliumCore.angelVersionUsable(7, 7))
        assertTrue(HeliumCore.angelVersionUsable(10, 7))
        assertFalse(HeliumCore.angelVersionUsable(5, 7))
        assertEquals(0, HeliumCore.embedMaskForSlots(mapReady = false, mediaReady = false))
        assertEquals(1, HeliumCore.embedMaskForSlots(mapReady = true, mediaReady = false))
        assertEquals(2, HeliumCore.embedMaskForSlots(mapReady = false, mediaReady = true))
        assertEquals(3, HeliumCore.embedMaskForSlots(mapReady = true, mediaReady = true))
        assertEquals(100f, HeliumCore.clampTouchCoord(150f, 100f, 200f, 400), 0.01f)
        assertEquals(0f, HeliumCore.clampTouchCoord(10f, 100f, 200f, 400), 0.01f)
        assertEquals(399f, HeliumCore.clampTouchCoord(999f, 100f, 200f, 400), 0.01f)
        val tok = com.amni.drive.launcher.CarApps.authToken()
        assertEquals(64, tok.length)
        assertTrue(tok.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(tok, com.amni.drive.launcher.CarApps.authToken())
        val slot = 7
        val w = 1280
        val h = 720
        val buf = java.nio.ByteBuffer.allocateDirect(w * h * 4)
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot)
        HeliumCore.uiSetText(10, "", slot)
        HeliumCore.uiOpenTile(0, slot)
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot))
        val hits = (0 until HeliumCore.uiGetPref(11, slot)).map { i ->
            val b = 100 + i * 6
            IntArray(6) { k -> HeliumCore.uiGetPref(b + k, slot) }
        }
        val backHit = hits.firstOrNull { it[4] == 54 }
        val typeHit = hits.firstOrNull { it[4] == 55 }
        org.junit.Assert.assertNotNull("Live tile BACK button (kind 54) missing", backHit)
        org.junit.Assert.assertNotNull("Live tile TYPE button (kind 55) missing", typeHit)
        HeliumCore.uiTouch(0, backHit!![0] + backHit[2] * 0.5f, backHit[1] + backHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, backHit[0] + backHit[2] * 0.5f, backHit[1] + backHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        assertEquals(23, HeliumCore.uiPollAction(slot) ushr 16)
        HeliumCore.uiTouch(0, typeHit!![0] + typeHit[2] * 0.5f, typeHit[1] + typeHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        HeliumCore.uiTouch(2, typeHit[0] + typeHit[2] * 0.5f, typeHit[1] + typeHit[3] * 0.5f, w.toFloat(), h.toFloat(), slot)
        assertEquals(24, HeliumCore.uiPollAction(slot) ushr 16)
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0)
    }
}
