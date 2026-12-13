package com.amni.drive.launcher;
import android.content.pm.ApplicationInfo;
import com.amni.drive.gate.AppCategory;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public final class AppClassifierTest {
    @Test public void netflixIsVideo() { assertEquals(AppCategory.VIDEO, AppClassifier.classify("com.netflix.mediaclient", -1)); }
    @Test public void youtubeIsVideo() { assertEquals(AppCategory.VIDEO, AppClassifier.classify("com.google.android.youtube", -1)); }
    @Test public void mapsIsNav() { assertEquals(AppCategory.NAV, AppClassifier.classify("com.google.android.apps.maps", -1)); }
    @Test public void spotifyIsMedia() { assertEquals(AppCategory.MEDIA, AppClassifier.classify("com.spotify.music", -1)); }
    @Test public void youtubeMusicIsMediaNotVideo() { assertEquals(AppCategory.MEDIA, AppClassifier.classify("com.google.android.apps.youtube.music", -1)); }
    @Test public void chromeIsInteractive() { assertEquals(AppCategory.INTERACTIVE, AppClassifier.classify("com.android.chrome", -1)); }
    @Test public void systemGameCategoryClassifiesGame() { assertEquals(AppCategory.GAME, AppClassifier.classify("com.vendor.puzzler", ApplicationInfo.CATEGORY_GAME)); }
    @Test public void unknownIsSafe() { assertEquals(AppCategory.SAFE, AppClassifier.classify("com.vendor.utility", -1)); }
}
