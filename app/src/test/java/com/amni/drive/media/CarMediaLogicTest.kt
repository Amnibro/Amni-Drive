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
}
