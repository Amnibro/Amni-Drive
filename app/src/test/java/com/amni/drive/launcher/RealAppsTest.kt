package com.amni.drive.launcher
import org.junit.Assert.assertEquals
import org.junit.Test
class RealAppsTest {
    @Test fun notInstalledIsMissingEvenWithEngine() = assertEquals(RealApps.Mode.MISSING, RealApps.decide(false, true, true))
    @Test fun dashInputAppsEmbedLikeAmniMap() = assertEquals(RealApps.Mode.EMBED, RealApps.decide(true, true, false))
    @Test fun engineRunsAnyInstalledApp() = assertEquals(RealApps.Mode.ENGINE, RealApps.decide(true, false, true))
    @Test fun noEngineMeansExplicitChoiceNotAutoFallback() = assertEquals(RealApps.Mode.NEEDS_ENGINE, RealApps.decide(true, false, false))
}
class RealAppsMediaTest {
    private fun e(pkg: String, c: com.amni.drive.gate.AppCategory = com.amni.drive.gate.AppCategory.SAFE) = AppEntry(pkg, "$pkg.Main", pkg, c)
    @Test fun spotifyAndYoutubeMusicAreMediaByName() {
        org.junit.Assert.assertTrue(RealApps.isMediaApp(e("com.spotify.music"), emptySet()))
        org.junit.Assert.assertTrue(RealApps.isMediaApp(e("com.google.android.apps.youtube.music"), emptySet()))
    }
    @Test fun discoveredMediaBrowserServicesCount() {
        org.junit.Assert.assertTrue(RealApps.isMediaApp(e("org.example.radio"), setOf("org.example.radio")))
        org.junit.Assert.assertFalse(RealApps.isMediaApp(e("org.example.radio"), emptySet()))
    }
    @Test fun systemPlumbingIsNotAMediaApp() {
        org.junit.Assert.assertFalse(RealApps.isMediaApp(e("com.android.bluetooth"), setOf("com.android.bluetooth")))
        org.junit.Assert.assertFalse(RealApps.isMediaApp(e("com.google.android.googlequicksearchbox"), setOf("com.google.android.googlequicksearchbox")))
    }
    @Test fun categoryAlsoCounts() {
        org.junit.Assert.assertTrue(RealApps.isMediaApp(e("x.y", com.amni.drive.gate.AppCategory.VIDEO), emptySet()))
    }
}
