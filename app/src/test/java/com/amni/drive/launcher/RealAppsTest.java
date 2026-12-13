package com.amni.drive.launcher;
import com.amni.drive.gate.AppCategory;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public final class RealAppsTest {
    private static AppEntry e(String pkg, AppCategory c) { return new AppEntry(pkg, pkg + ".Main", pkg, c); }
    @Test public void notInstalledIsMissingEvenWithEngine() { assertEquals(RealApps.Mode.MISSING, RealApps.decide(false, true, true)); }
    @Test public void dashInputAppsEmbedLikeAmniMap() { assertEquals(RealApps.Mode.EMBED, RealApps.decide(true, true, false)); }
    @Test public void engineRunsAnyInstalledApp() { assertEquals(RealApps.Mode.ENGINE, RealApps.decide(true, false, true)); }
    @Test public void noEngineMeansExplicitChoiceNotAutoFallback() { assertEquals(RealApps.Mode.NEEDS_ENGINE, RealApps.decide(true, false, false)); }
    @Test public void spotifyAndYoutubeMusicAreMediaByName() {
        assertTrue(RealApps.isMediaApp(e("com.spotify.music", AppCategory.SAFE), Collections.emptySet()));
        assertTrue(RealApps.isMediaApp(e("com.google.android.apps.youtube.music", AppCategory.SAFE), Collections.emptySet()));
    }
    @Test public void discoveredMediaBrowserServicesCount() {
        assertTrue(RealApps.isMediaApp(e("org.example.radio", AppCategory.SAFE), Collections.singleton("org.example.radio")));
        assertFalse(RealApps.isMediaApp(e("org.example.radio", AppCategory.SAFE), Collections.emptySet()));
    }
    @Test public void systemPlumbingIsNotAMediaApp() {
        assertFalse(RealApps.isMediaApp(e("com.android.bluetooth", AppCategory.SAFE), Collections.singleton("com.android.bluetooth")));
        assertFalse(RealApps.isMediaApp(e("com.google.android.googlequicksearchbox", AppCategory.SAFE), Collections.singleton("com.google.android.googlequicksearchbox")));
    }
    @Test public void categoryAlsoCounts() { assertTrue(RealApps.isMediaApp(e("x.y", AppCategory.VIDEO), Collections.emptySet())); }
}
