package com.amni.drive.media;
import android.graphics.Bitmap;
public final class NowPlaying {
    public final String pkg, appLabel, title, artist, album;
    public final Bitmap art;
    public final boolean playing;
    public NowPlaying(String pkg, String appLabel, String title, String artist, Bitmap art, boolean playing) { this(pkg, appLabel, title, artist, art, playing, ""); }
    public NowPlaying(String pkg, String appLabel, String title, String artist, Bitmap art, boolean playing, String album) {
        this.pkg = pkg == null ? "" : pkg; this.appLabel = appLabel == null ? "" : appLabel;
        this.title = title == null ? "" : title; this.artist = artist == null ? "" : artist;
        this.art = art; this.playing = playing; this.album = album == null ? "" : album;
    }
    public NowPlaying withPlaying(boolean nextPlaying) { return new NowPlaying(pkg, appLabel, title, artist, art, nextPlaying, album); }
    public NowPlaying withArt(Bitmap nextArt) { return new NowPlaying(pkg, appLabel, title, artist, nextArt, playing, album); }
}
