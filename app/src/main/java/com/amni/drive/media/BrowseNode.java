package com.amni.drive.media;
import android.graphics.Bitmap;
public final class BrowseNode {
    public final String id, title, subtitle;
    public final boolean browsable, playable;
    public final Bitmap art;
    public BrowseNode(String id, String title, String subtitle, boolean browsable, boolean playable) { this(id, title, subtitle, browsable, playable, null); }
    public BrowseNode(String id, String title, String subtitle, boolean browsable, boolean playable, Bitmap art) {
        this.id = id; this.title = title; this.subtitle = subtitle; this.browsable = browsable; this.playable = playable; this.art = art;
    }
}
