package com.amni.drive.ui;
import android.content.Context;
import com.amni.drive.helium.HeliumCore;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
public final class WebAppEntry {
    public final String id, label, emoji, url;
    public final boolean desktop, drmStrict;
    public final List<String> nativePkgs;
    public WebAppEntry(String id, String label, String emoji, String url, boolean desktop, boolean drmStrict, List<String> nativePkgs) {
        this.id = id; this.label = label; this.emoji = emoji; this.url = url;
        this.desktop = desktop; this.drmStrict = drmStrict; this.nativePkgs = nativePkgs;
    }
    public static final List<WebAppEntry> CATALOG = Arrays.asList(
        new WebAppEntry("youtube", "YouTube", "YT", "https://m.youtube.com", false, false, Collections.singletonList("com.google.android.youtube")),
        new WebAppEntry("netflix", "Netflix", "NF", "", false, true, Collections.singletonList("com.netflix.mediaclient")),
        new WebAppEntry("disney", "Disney+", "D+", "", false, true, Collections.singletonList("com.disney.disneyplus")),
        new WebAppEntry("prime", "Prime Video", "PV", "", false, true, Collections.singletonList("com.amazon.avod.thirdpartyclient")),
        new WebAppEntry("max", "Max", "MX", "", false, true, Arrays.asList("com.wbd.stream", "com.hbo.hbonow")),
        new WebAppEntry("hulu", "Hulu", "HL", "", false, true, Arrays.asList("com.hulu.plus", "com.hulu.livingroomplus")),
        new WebAppEntry("appletv", "Apple TV+", "AT", "", false, true, Collections.singletonList("com.apple.atve.androidtv.appletv")),
        new WebAppEntry("peacock", "Peacock", "PK", "", false, true, Collections.singletonList("com.peacocktv.peacockandroid")),
        new WebAppEntry("paramount", "Paramount+", "P+", "", false, true, Collections.singletonList("com.cbs.app")),
        new WebAppEntry("crunchyroll", "Crunchyroll", "CR", "", false, true, Collections.singletonList("com.crunchyroll.crunchyroid")),
        new WebAppEntry("twitch", "Twitch", "TW", "https://m.twitch.tv", false, false, Collections.singletonList("tv.twitch.android.app")),
        new WebAppEntry("plex", "Plex", "PX", "https://app.plex.tv/desktop", true, false, Collections.singletonList("com.plexapp.android")),
        new WebAppEntry("tubi", "Tubi", "TB", "https://tubitv.com", false, false, Collections.singletonList("com.tubitv")),
        new WebAppEntry("pluto", "Pluto TV", "PL", "https://pluto.tv", false, false, Collections.singletonList("tv.pluto.android")),
        new WebAppEntry("amni-weather", "Amni-Weather", "WX", "https://amni-scient.com/weather/", false, false, Collections.emptyList()),
        new WebAppEntry("amni-chat", "Amni-Chat Web", "CH", "https://chat.amni-scient.com", false, false, Collections.emptyList()),
        new WebAppEntry("google", "Web Search", "WW", "https://www.google.com", false, false, Collections.emptyList())
    );
    public boolean isStreamingApp() { return !nativePkgs.isEmpty(); }
    public String findInstalledPackage(Context ctx) {
        for (String p : nativePkgs) { try { if (ctx.getPackageManager().getLaunchIntentForPackage(p) != null) return p; } catch (Throwable ignored) {} }
        return null;
    }
    public String buildSearchUrl(String query) {
        if (drmStrict) return "";
        String enc;
        try { enc = URLEncoder.encode(query.trim(), "UTF-8"); } catch (Exception ignored) { enc = query.trim(); }
        return "youtube".equals(id) ? "https://m.youtube.com/results?search_query=" + enc
            : "twitch".equals(id) ? "https://m.twitch.tv/search?term=" + enc
            : "plex".equals(id) ? "https://watch.plex.tv/search?query=" + enc
            : "tubi".equals(id) ? "https://tubitv.com/search/" + enc
            : "https://www.google.com/search?q=" + enc;
    }
    public static WebAppEntry matchPackage(String pkg) {
        Integer id = HeliumCore.webAppIdForPkg(pkg);
        if (HeliumCore.available) return id != null && id >= 0 && id < CATALOG.size() ? CATALOG.get(id) : null;
        String low = pkg == null ? "" : pkg.toLowerCase();
        if (low.contains("weather")) return byId("amni-weather");
        if (low.contains("amniscient.chat")) return byId("amni-chat");
        return null;
    }
    private static WebAppEntry byId(String id) { for (WebAppEntry e : CATALOG) if (e.id.equals(id)) return e; return null; }
}
