package com.amni.drive.media;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.shell.ShellAngel;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
public final class CarMediaLogicTest {
    private static List<int[]> hitsFor(int slot) {
        int n = HeliumCore.uiGetPref(11, slot);
        List<int[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int b = 100 + i * 6;
            int[] h = new int[6];
            for (int k = 0; k < 6; k++) h[k] = HeliumCore.uiGetPref(b + k, slot);
            out.add(h);
        }
        return out;
    }
    @Test public void pickPrefersChosenWhenPlayingOrIdle() {
        assertTrue(HeliumCore.available);
        assertEquals(1, HeliumCore.mediaPick(1, 3, 0b010));
        assertEquals(1, HeliumCore.mediaPick(1, 3, 0));
    }
    @Test public void pickFollowsWhateverIsPlayingWhenChosenIsSilent() {
        assertEquals(2, HeliumCore.mediaPick(0, 3, 0b100));
        assertEquals(0, HeliumCore.mediaPick(-1, 3, 0b101));
    }
    @Test public void pickFallsBackToFirstSessionAndHandlesEmpty() {
        assertEquals(0, HeliumCore.mediaPick(-1, 2, 0));
        assertEquals(-1, HeliumCore.mediaPick(0, 0, 0));
        assertEquals(0, HeliumCore.mediaPick(7, 2, 0));
    }
    @Test public void toggleBecomesPauseWhilePlayingAndPlayOtherwise() {
        assertEquals(3, HeliumCore.mediaResolve(1, true));
        assertEquals(2, HeliumCore.mediaResolve(1, false));
        assertEquals(4, HeliumCore.mediaResolve(4, true));
        assertEquals(5, HeliumCore.mediaResolve(5, false));
    }
    @Test public void mediaKeysMapToActionsAndOthersAreIgnored() {
        assertEquals(1, HeliumCore.mediaKeyAction(85));
        assertEquals(4, HeliumCore.mediaKeyAction(87));
        assertEquals(0, HeliumCore.mediaKeyAction(24));
    }
    @Test public void disconnectPausesForNoisyUsbSessionAndAudioBluetoothOnly() {
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.NOISY, -1));
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.USB, -1));
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.SESSION, -1));
        assertTrue(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, 0x0400));
        assertFalse(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, 0x0700));
        assertFalse(HeliumCore.disconnectPause(CarDisconnectPause.BLUETOOTH, -1));
        assertFalse(HeliumCore.disconnectPause(99, 0x0400));
    }
    @Test public void wirelessAdbDiscoveryAndPortPickingWorksWithoutFalseNegative() {
        assertTrue(HeliumCore.adbIsLocalIp("127.0.0.1", "192.168.1.44"));
        assertTrue(HeliumCore.adbIsLocalIp("::1", "192.168.1.44"));
        assertTrue(HeliumCore.adbIsLocalIp("192.168.1.44", "10.0.0.5,192.168.1.44"));
        assertTrue(HeliumCore.adbIsLocalIp("fe80::1%wlan0", "fe80::1%wlan0,192.168.1.44"));
        assertFalse(HeliumCore.adbIsLocalIp("192.168.1.99", "192.168.1.44,10.0.0.5"));
        assertEquals(41237, HeliumCore.adbPickPort(41237, 5555, 39111));
        assertEquals(5555, HeliumCore.adbPickPort(-1, 5555, 39111));
        assertEquals(39111, HeliumCore.adbPickPort(-1, -1, 39111));
        assertEquals(-1, HeliumCore.adbPickPort(-1, -1, -1));
    }
    @Test public void nativeMusicAppsNeverRouteToWebAndOpenNativePlayerOrApp() {
        assertEquals(0, HeliumCore.mediaPlayFallback(true, true, true));
        assertEquals(1, HeliumCore.mediaPlayFallback(false, true, true));
        assertEquals(2, HeliumCore.mediaPlayFallback(false, false, true));
        assertEquals(3, HeliumCore.mediaPlayFallback(false, false, false));
        assertEquals(3, HeliumCore.tileOpenDecide(false, false, true, true, false, true));
        assertEquals(1, HeliumCore.tileOpenDecide(false, true, true, true, true, true));
        assertEquals(4, HeliumCore.tileOpenDecide(false, false, true, true, false, false));
        assertEquals(1, HeliumCore.tileOpenDecide(false, false, false, true, true, false));
        assertEquals(3, HeliumCore.tileOpenDecide(false, true, false, false, true, true));
        assertEquals(4, HeliumCore.tileOpenDecide(false, true, false, false, true, false));
        assertEquals(1, HeliumCore.tileOpenDecide(false, false, false, false, true, true));
        assertEquals(2, HeliumCore.tileOpenDecide(false, false, true, false, false, true));
    }
    @Test public void tappingMediaPodArtworkOpensMusicPickerWhilePlayPillStillToggles() {
        int slot = 7, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] playHit = null, pickerHit = null;
        for (int[] hit : hitsFor(slot)) {
            if (hit[4] == 24) playHit = hit;
            if (hit[4] == 52 && pickerHit == null) pickerHit = hit;
        }
        assertNotNull("Media pod PLAY pill missing", playHit);
        assertNotNull("Media pod music-picker zone missing", pickerHit);
        HeliumCore.uiTouch(0, playHit[0] + playHit[2] * 0.5f, playHit[1] + playHit[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, playHit[0] + playHit[2] * 0.5f, playHit[1] + playHit[3] * 0.5f, w, h, slot);
        assertEquals(1, HeliumCore.uiPollAction(slot) >>> 16);
        assertEquals(0, HeliumCore.uiGetPref(4, slot));
        HeliumCore.uiTouch(0, pickerHit[0] + pickerHit[2] * 0.5f, pickerHit[1] + 18f, w, h, slot);
        HeliumCore.uiTouch(2, pickerHit[0] + pickerHit[2] * 0.5f, pickerHit[1] + 18f, w, h, slot);
        assertEquals(1, HeliumCore.uiGetPref(4, slot));
        assertEquals(1, HeliumCore.uiGetPref(27, slot));
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void navDockButtonTogglesFullMapAndNativeMediaDeckRendersWithoutWeb() {
        int slot = 7, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        HeliumCore.uiSetTelemetryState(0, 72, true, true, true, false, 0, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] navBtn = null;
        for (int[] hit : hitsFor(slot)) if (hit[4] == 53) { navBtn = hit; break; }
        assertNotNull("NAV dock button (kind 53) must exist", navBtn);
        HeliumCore.uiTouch(0, navBtn[0] + navBtn[2] * 0.5f, navBtn[1] + navBtn[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, navBtn[0] + navBtn[2] * 0.5f, navBtn[1] + navBtn[3] * 0.5f, w, h, slot);
        int act1 = HeliumCore.uiPollAction(slot);
        assertEquals(22, act1 >>> 16);
        assertEquals(9, act1 & 0xFFFF);
        assertEquals(9, HeliumCore.uiGetPref(1, slot));
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] navBtn2 = null;
        for (int[] hit : hitsFor(slot)) if (hit[4] == 53) { navBtn2 = hit; break; }
        assertNotNull(navBtn2);
        HeliumCore.uiTouch(0, navBtn2[0] + navBtn2[2] * 0.5f, navBtn2[1] + navBtn2[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, navBtn2[0] + navBtn2[2] * 0.5f, navBtn2[1] + navBtn2[3] * 0.5f, w, h, slot);
        int act2 = HeliumCore.uiPollAction(slot);
        assertEquals(22, act2 >>> 16);
        assertEquals(11, act2 & 0xFFFF);
        assertEquals(11, HeliumCore.uiGetPref(1, slot));
        HeliumCore.uiSetText(10, "NATIVE_MEDIA\tSpotify", slot);
        HeliumCore.uiSetText(6, "H\tLIBRARY\nB\tLiked Songs\tSpotify\tPLAY\n", slot);
        HeliumCore.uiOpenTile(0, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        assertEquals(0, HeliumCore.uiGetPref(8, slot));
        Set<Integer> mediaHits = new HashSet<>();
        for (int[] hit : hitsFor(slot)) mediaHits.add(hit[4]);
        assertTrue(mediaHits.containsAll(Arrays.asList(22, 23, 24, 25, 33, 37)));
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void voiceIntentAndOtaBannerStateRoutePlacesToMapAndMusicToMedia() {
        assertEquals(1, HeliumCore.voiceIntentKind("Starbucks"));
        assertEquals("Starbucks", HeliumCore.voiceIntentQuery("Starbucks"));
        assertEquals(1, HeliumCore.voiceIntentKind("find nearest gas station"));
        assertEquals("nearest gas station", HeliumCore.voiceIntentQuery("find nearest gas station"));
        assertEquals(2, HeliumCore.voiceIntentKind("Navigate to Costco"));
        assertEquals("Costco", HeliumCore.voiceIntentQuery("Navigate to Costco"));
        assertEquals(3, HeliumCore.voiceIntentKind("Play Daft Punk"));
        assertEquals("Daft Punk", HeliumCore.voiceIntentQuery("Play Daft Punk"));
        assertEquals(4, HeliumCore.voiceIntentKind("play music"));
        assertEquals(5, HeliumCore.voiceIntentKind("pause music"));
        assertEquals(7, HeliumCore.voiceIntentKind("next song"));
        assertEquals(8, HeliumCore.voiceIntentKind("previous track"));
        assertEquals(2, HeliumCore.otaBannerState(false, false, true, false));
        assertEquals(2, HeliumCore.otaBannerState(true, false, false, true));
        assertEquals(1, HeliumCore.otaBannerState(false, false, false, true));
        assertEquals(0, HeliumCore.otaBannerState(false, false, false, false));
        int slot = 7, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        HeliumCore.uiSetTelemetryState(0, 72, false, false, true, false, 2, slot);
        HeliumCore.uiSetText(4, "VOICE: Listening... speak now", slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] otaHit = null;
        for (int[] hit : hitsFor(slot)) if (hit[4] == 28) { otaHit = hit; break; }
        assertNotNull("Top OTA/Voice status banner hit zone missing", otaHit);
        HeliumCore.uiTouch(0, otaHit[0] + otaHit[2] * 0.5f, otaHit[1] + otaHit[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, otaHit[0] + otaHit[2] * 0.5f, otaHit[1] + otaHit[3] * 0.5f, w, h, slot);
        assertEquals(11, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void bluetoothPackagesExcludedAndBtDisconnectPausePreservesCarBluetoothAudio() {
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.bluetooth"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.google.android.bluetooth"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.samsung.android.bluetooth"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.bluetooth.avrcpcontroller"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.android.server.telecom"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.google.android.projection.gearhead"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.amni.drive"));
        assertTrue(HeliumCore.isSystemNonMediaPkg("com.amniscient.map"));
        assertTrue(HeliumCore.isSystemNonMediaPkg(""));
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.spotify.music"));
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.google.android.apps.youtube.music"));
        assertFalse(HeliumCore.isSystemNonMediaPkg("com.apple.android.music"));
        assertFalse(HeliumCore.isSystemNonMediaPkg("org.videolan.vlc"));
        assertTrue(HeliumCore.btAudioConnected(new int[] { 2, 8 }, 0, false));
        assertTrue(HeliumCore.btAudioConnected(new int[] { 2, 26 }, 0, false));
        assertTrue(HeliumCore.btAudioConnected(new int[] { 2, 27 }, 0, false));
        assertTrue(HeliumCore.btAudioConnected(new int[] { 2 }, 1, false));
        assertFalse(HeliumCore.btAudioConnected(new int[] { 1, 2 }, 0, false));
        assertFalse(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, true, false));
        assertFalse(HeliumCore.disconnectPauseBt(CarDisconnectPause.SESSION, -1, true, false));
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, false, false));
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.USB, -1, true, true));
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.BLUETOOTH, 0x0400, false, false));
        assertTrue(HeliumCore.disconnectPauseBt(CarDisconnectPause.NOISY, -1, true, false));
    }
    @Test public void nativeAppWindowFlagCascadeAuthEmbedMaskTouchClampAndTileTopControlsWork() {
        assertEquals(1 | 2 | 64 | 128 | 256 | 131072 | 1024 | 2048 | 4096 | 8192 | 16384 | 32768, HeliumCore.virtualDisplayFlagTier(37, 0));
        assertEquals(1 | 2 | 8 | 64 | 128 | 256 | 1024 | 2048 | 4096 | 8192 | 16384 | 32768, HeliumCore.virtualDisplayFlagTier(36, 0));
        assertEquals(1 | 2 | 8 | 64 | 128 | 256 | 1024 | 2048 | 4096 | 8192 | 16384 | 32768, HeliumCore.virtualDisplayFlagTier(37, 1));
        assertEquals(1 | 2 | 8 | 64 | 128 | 256 | 1024 | 2048 | 8192, HeliumCore.virtualDisplayFlagTier(37, 2));
        assertEquals(1 | 2 | 8 | 64 | 128 | 256 | 8192, HeliumCore.virtualDisplayFlagTier(37, 3));
        assertEquals(1 | 2 | 8 | 64 | 256, HeliumCore.virtualDisplayFlagTier(37, 4));
        assertEquals(1 | 2 | 8, HeliumCore.virtualDisplayFlagTier(37, 5));
        assertEquals(-1, HeliumCore.virtualDisplayFlagTier(37, 7));
        assertTrue(HeliumCore.adbWifiAvailable(true, false, false));
        assertTrue(HeliumCore.adbWifiAvailable(false, false, true));
        assertFalse(HeliumCore.adbWifiAvailable(false, false, false));
        assertTrue(HeliumCore.adbShouldUpgradeAngel(-1, 10, 7, false, false, false));
        assertTrue(HeliumCore.adbShouldUpgradeAngel(9, 10, 7, false, true, false));
        assertFalse(HeliumCore.adbShouldUpgradeAngel(9, 10, 7, false, false, false));
        assertFalse(HeliumCore.adbShouldUpgradeAngel(10, 10, 7, true, true, true));
        assertEquals(-1, HeliumCore.adbExtractPort("482913"));
        assertEquals(41237, HeliumCore.adbExtractPort("482913:41237"));
        assertEquals(45155, HeliumCore.adbExtractPort("45155 482913"));
        assertEquals(5555, HeliumCore.adbExtractPort("5555"));
        assertTrue(HeliumCore.angelVersionUsable(7, 7));
        assertTrue(HeliumCore.angelVersionUsable(10, 7));
        assertFalse(HeliumCore.angelVersionUsable(5, 7));
        assertEquals(0, HeliumCore.embedMaskForSlots(false, false));
        assertEquals(1, HeliumCore.embedMaskForSlots(true, false));
        assertEquals(2, HeliumCore.embedMaskForSlots(false, true));
        assertEquals(3, HeliumCore.embedMaskForSlots(true, true));
        assertEquals(100f, HeliumCore.clampTouchCoord(150f, 100f, 200f, 400), 0.01f);
        assertEquals(0f, HeliumCore.clampTouchCoord(10f, 100f, 200f, 400), 0.01f);
        assertEquals(399f, HeliumCore.clampTouchCoord(999f, 100f, 200f, 400), 0.01f);
        String tok = CarApps.authToken();
        assertEquals(64, tok.length());
        for (int i = 0; i < tok.length(); i++) { char c = tok.charAt(i); assertTrue((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')); }
        assertEquals(tok, CarApps.authToken());
        int slot = 7, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        HeliumCore.uiSetText(10, "", slot);
        HeliumCore.uiOpenTile(0, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] backHit = null, typeHit = null;
        for (int[] hit : hitsFor(slot)) {
            if (hit[4] == 54 && backHit == null) backHit = hit;
            if (hit[4] == 55 && typeHit == null) typeHit = hit;
        }
        assertNotNull("Live tile BACK button (kind 54) missing", backHit);
        assertNotNull("Live tile TYPE button (kind 55) missing", typeHit);
        HeliumCore.uiTouch(0, backHit[0] + backHit[2] * 0.5f, backHit[1] + backHit[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, backHit[0] + backHit[2] * 0.5f, backHit[1] + backHit[3] * 0.5f, w, h, slot);
        assertEquals(23, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiTouch(0, typeHit[0] + typeHit[2] * 0.5f, typeHit[1] + typeHit[3] * 0.5f, w, h, slot);
        HeliumCore.uiTouch(2, typeHit[0] + typeHit[2] * 0.5f, typeHit[1] + typeHit[3] * 0.5f, w, h, slot);
        assertEquals(24, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void shellAngelApi37FlagsFlavorLaunchAndCarSurfaceOwnershipWork() {
        int[] sdks = { 31, 33, 34, 36, 37 };
        for (int sdk : sdks) {
            for (int tier = 0; tier <= 5; tier++) {
                assertEquals("ShellAngel.flagTierForSdk mismatch sdk=" + sdk + " tier=" + tier, HeliumCore.virtualDisplayFlagTier(sdk, tier), ShellAngel.flagTierForSdk(sdk, tier));
            }
            assertEquals(-1, ShellAngel.flagTierForSdk(sdk, 7));
        }
        int api37Tier0 = ShellAngel.flagTierForSdk(37, 0);
        assertEquals(196035, api37Tier0);
        assertEquals(131072, api37Tier0 & 131072);
        assertEquals(32768, api37Tier0 & 32768);
        assertEquals(0, api37Tier0 & 8);
        assertTrue((api37Tier0 & 16384) != 0);
        assertTrue(ShellAngel.VERSION >= 13);
        assertTrue(HeliumCore.adbShouldUpgradeAngel(11, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, true, false, false));
        assertFalse(HeliumCore.adbShouldUpgradeAngel(11, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, false, false, false));
        String stdSh = ShellAngel.launchSh(ShellAngel.PKG);
        String drmSh = ShellAngel.launchSh(ShellAngel.DRM_PKG);
        assertTrue(stdSh.indexOf("pm path com.amni.drive ") < stdSh.indexOf("pm path com.amni.drive.drm "));
        assertTrue(drmSh.indexOf("pm path com.amni.drive.drm ") < drmSh.indexOf("pm path com.amni.drive "));
        CarApps.SurfaceOffer phone = new CarApps.SurfaceOffer(null, 500, 400, 200, false);
        CarApps.SurfaceOffer car = new CarApps.SurfaceOffer(null, 720, 480, 240, true);
        CarApps.SurfaceOffer invalid = new CarApps.SurfaceOffer(null, 0, 0, 200, true);
        assertSame(car, CarApps.pickOwnerOffer(Arrays.asList(phone, car), s -> true));
        assertSame(car, CarApps.pickOwnerOffer(Arrays.asList(car, phone), s -> true));
        assertSame(phone, CarApps.pickOwnerOffer(Arrays.asList(phone, invalid), s -> true));
        assertSame(phone, CarApps.pickOwnerOffer(Collections.singletonList(phone), s -> true));
        assertNull(CarApps.pickOwnerOffer(Collections.singletonList(invalid), s -> true));
    }
    @Test public void mediaSessionBinderCallsAreSnapshottedBeforeUse() throws Exception {
        assertFalse(CarMediaControl.isPlaying((MediaController) null));
        for (String name : new String[] { "CarMediaControl.java", "MediaSessionBridge.java", "MediaBrowserHub.java" }) {
            String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/amni/drive/media", name)), java.nio.charset.StandardCharsets.UTF_8);
            assertFalse(name + " must snapshot getPlaybackState() before dereferencing", src.contains("getPlaybackState()."));
            assertFalse(name + " must snapshot getMetadata() before dereferencing", src.contains("getMetadata()."));
            assertFalse(name + " must snapshot getDescription() before dereferencing", src.contains("getDescription()."));
            assertFalse(name + " must snapshot getTransportControls() before dereferencing", src.contains("getTransportControls()."));
        }
    }
    @Test public void nullPlaybackStateIsNotPlayingAndADeadSessionDoesNotEscape() {
        assertFalse(CarMediaControl.isPlayingState(null));
        assertEquals(PlaybackState.STATE_NONE, CarMediaControl.stateOf(null));
        assertNull(CarMediaControl.playbackState(null));
        assertFalse(CarMediaControl.isActiveState(PlaybackState.STATE_NONE));
        assertFalse(CarMediaControl.isActiveState(PlaybackState.STATE_STOPPED));
        assertFalse(CarMediaControl.isActiveState(PlaybackState.STATE_PAUSED));
        assertFalse(CarMediaControl.isActiveState(PlaybackState.STATE_ERROR));
        assertTrue(CarMediaControl.isActiveState(PlaybackState.STATE_PLAYING));
        assertTrue(CarMediaControl.isActiveState(PlaybackState.STATE_BUFFERING));
        assertTrue(CarMediaControl.isActiveState(PlaybackState.STATE_CONNECTING));
        assertFalse(CarMediaControl.isPlaying(new CarMediaControl.PlaybackProbe(() -> null)));
        assertFalse(CarMediaControl.isPlaying(new CarMediaControl.PlaybackProbe(() -> { throw new IllegalStateException("session gone"); })));
        assertFalse(CarMediaControl.isPlaying((MediaController) null));
        assertNull(MediaSessionBridge.metadata(null));
        assertNull(MediaSessionBridge.metaString(null, MediaMetadata.METADATA_KEY_TITLE));
        MediaSessionBridge.runSessionCallback(() -> { throw new NullPointerException("PlaybackState.getState()"); });
        assertTrue(MediaSessionBridge.queueItems("com.spotify.music").isEmpty());
        assertFalse(MediaSessionBridge.canSeek("com.spotify.music"));
        assertTrue(com.amni.drive.launcher.CarApps.launchAccepted("OK Starting: Intent { cmp=com.spotify.music/.MainActivity }"));
        assertTrue(com.amni.drive.launcher.CarApps.launchAccepted("NO_TASK Starting: Intent { cmp=com.spotify.music/.MainActivity }"));
        assertTrue(com.amni.drive.launcher.CarApps.launchAccepted("Starting: Intent { cmp=com.google.android.youtube/.app.honeycomb.Shell }"));
        assertFalse(com.amni.drive.launcher.CarApps.launchAccepted("NO_TASK Error: Activity not started"));
        assertFalse(com.amni.drive.launcher.CarApps.launchAccepted(null));
        assertEquals("night_preset", com.amni.drive.ui.ThemeStore.explicitPresetKey(1, true));
        assertEquals("day_preset", com.amni.drive.ui.ThemeStore.explicitPresetKey(0, false));
        assertEquals("day_preset", com.amni.drive.ui.ThemeStore.explicitPresetKey(-1, true));
        assertEquals("night_preset", com.amni.drive.ui.ThemeStore.explicitPresetKey(-1, false));
        assertTrue(MediaSessionBridge.customActions("com.spotify.music").isEmpty());
        assertEquals(-1, MediaSessionBridge.progressPermille());
    }
}
