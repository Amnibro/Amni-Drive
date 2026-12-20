package com.amni.drive;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.view.MotionEvent;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumLive;
import com.amni.drive.launcher.MapEmbedDensity;
import com.amni.drive.ui.AppFont;
import com.amni.drive.ui.DashWidget;
import com.amni.drive.ui.DockButtons;
import com.amni.drive.ui.NightModeSource;
import com.amni.drive.ui.PermissionGuide;
import com.amni.drive.ui.TileLayout;
import com.amni.drive.ui.UiTheme;
import com.amni.drive.ui.WebAppEntry;
import com.amni.drive.update.OtaUpdater;
import com.amni.drive.weather.WeatherNow;
import com.amni.drive.wire.AaPostTls;
import com.amni.drive.wire.CarMic;
import com.amni.drive.wire.CarSession;
import com.amni.drive.wire.PhoneAudioMute;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
public final class HeliumDriveFeaturesTest {
    private static boolean isPlainAscii(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c < 32 || c > 126) return false; }
        return true;
    }
    @Test public void touchActionCancelDoesNotFreezeMapDrag() {
        assertEquals(Integer.valueOf(MotionEvent.ACTION_DOWN), AaPostTls.mapTouchAction(0));
        assertEquals(Integer.valueOf(MotionEvent.ACTION_UP), AaPostTls.mapTouchAction(1));
        assertEquals(Integer.valueOf(MotionEvent.ACTION_MOVE), AaPostTls.mapTouchAction(2));
        assertEquals(Integer.valueOf(MotionEvent.ACTION_CANCEL), AaPostTls.mapTouchAction(3));
        assertNull(AaPostTls.mapTouchAction(5));
        assertNull(AaPostTls.mapTouchAction(6));
    }
    @Test public void autoMutePhoneOnUsbCarAudioLifecycle() {
        assertEquals(1, PhoneAudioMute.decide(true, true, false, true, 10, -1));
        assertEquals(0, PhoneAudioMute.decide(true, true, false, true, 0, 10));
        assertEquals(0, PhoneAudioMute.decide(true, true, true, true, 10, -1));
        assertEquals(2, PhoneAudioMute.decide(false, false, false, true, 0, 10));
        assertEquals(2, PhoneAudioMute.decide(true, true, false, false, 0, 10));
    }
    @Test public void narrationPolicyGuardsRingerAndRoutes() {
        assertEquals(Integer.valueOf(0), HeliumCore.narrationRoute(true, new int[] { AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }));
        assertEquals(Integer.valueOf(1), HeliumCore.narrationRoute(false, new int[] { AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }));
        assertEquals(Integer.valueOf(2), HeliumCore.narrationRoute(false, new int[] { AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }));
        assertEquals(Integer.valueOf(0), HeliumCore.narrationVerdict(true, true, false, 0, AudioManager.RINGER_MODE_SILENT));
        assertEquals(Integer.valueOf(3), HeliumCore.narrationVerdict(true, true, false, 2, AudioManager.RINGER_MODE_SILENT));
        assertEquals(Integer.valueOf(2), HeliumCore.narrationVerdict(true, false, false, 0, AudioManager.RINGER_MODE_NORMAL));
        assertEquals(Integer.valueOf(1), HeliumCore.narrationVerdict(false, true, true, 0, AudioManager.RINGER_MODE_NORMAL));
    }
    @Test public void mapEmbedDensityAndHeliumLiveStrings() {
        assertTrue(MapEmbedDensity.overlaps(800, 480, 240));
        assertTrue(MapEmbedDensity.dpi(800, 480, 240) <= 240);
        assertEquals("HEADING E · 64 MPH", HeliumLive.navLine(true, 90f, 64));
        assertEquals("No GPS fix yet", HeliumLive.navLine(false, null, null));
    }
    @Test public void carMicPayloadStripsTimestampAndCarSessionPaths() {
        byte[] frame = new byte[12];
        for (int i = 0; i < 12; i++) frame[i] = (byte) i;
        assertEquals(4, CarMic.payload(0, frame).length);
        assertEquals(12, CarMic.payload(1, frame).length);
        assertNull(CarMic.payload(2, frame));
        assertNull(CarMic.payload(0, new byte[8]));
        for (CarSession.Path row : CarSession.paths(true, true, true, true, true)) assertTrue(row.ok);
        for (CarSession.Path row : CarSession.paths(true, false, false, false, false)) if ("mic".equals(row.name) || "audio".equals(row.name)) assertFalse(row.ok);
    }
    @Test public void defaultThemeEnablesSwapFocusDockAndCarNightMode() {
        UiTheme th = new UiTheme();
        assertEquals(NightModeSource.CAR, th.nightModeSource);
        assertEquals(TileLayout.MAP_FOCUS, th.tileLayout);
        assertEquals(AppFont.ATKINSON_BOLD, th.appFont);
        assertEquals(7, AppFont.values().length);
        assertTrue((th.dockMask & DockButtons.NAV) != 0);
        assertTrue((th.dockMask & DockButtons.MEDIA) != 0);
        assertTrue((th.dockMask & DockButtons.APPS) != 0);
        assertTrue((th.dockMask & DockButtons.VOICE) != 0);
        assertTrue((th.dockMask & DockButtons.SETTINGS) != 0);
        assertEquals(0, th.dockMask & DockButtons.THEME);
        assertEquals(0, th.dockMask & DockButtons.LAYOUT);
        assertEquals(0, th.dockMask & DockButtons.SWAP);
        assertEquals(0, th.dockMask & DockButtons.FOCUS);
        assertFalse(th.focusMode);
        assertFalse(th.swapMapMedia);
    }
    @Test public void catalogsWeatherAndWidgetsUsePlainTextWithoutEmojis() {
        for (OtaUpdater.CompanionApp a : OtaUpdater.FALLBACK_CATALOG) assertTrue(a.id, isPlainAscii(a.emoji));
        for (WebAppEntry w : WebAppEntry.CATALOG) assertTrue(w.id, isPlainAscii(w.emoji));
        for (DashWidget w : DashWidget.values()) assertTrue(w.name(), isPlainAscii(w.emoji));
        for (PermissionGuide.Item it : PermissionGuide.items(34)) assertTrue(it.id.name(), isPlainAscii(it.emoji));
        int[] codes = { 0, 2, 45, 61, 71, 95, 96, 999 };
        for (int code : codes) assertTrue("wx " + code, isPlainAscii(new WeatherNow(72, code, 5, 50).emoji));
        List<OtaUpdater.CompanionApp> parsed = OtaUpdater.parseCatalogJson("{\"apps\":[{\"id\":\"t\",\"name\":\"Test\",\"packageName\":\"com.test\",\"emoji\":\"\uD83D\uDE80\",\"downloadUrl\":\"https://example.com/a.apk\"}]}");
        assertEquals("APP", parsed.get(0).emoji);
    }
}
