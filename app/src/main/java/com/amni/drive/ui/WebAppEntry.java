package com.amni.drive.ui;
import android.content.Context;
import com.amni.drive.helium.HeliumCore;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
public final class WebAppEntry {
    public final String id, label, emoji, url, pkgHint;
    public final boolean desktop, drmStrict;
    public final List<String> nativePkgs;
    public WebAppEntry(String id, String label, String emoji, String url, String pkgHint, boolean desktop, boolean drmStrict, List<String> nativePkgs) {
        this.id = id; this.label = label; this.emoji = emoji; this.url = url; this.pkgHint = pkgHint;
        this.desktop = desktop; this.drmStrict = drmStrict; this.nativePkgs = nativePkgs;
    }
    public static final List<WebAppEntry> CATALOG = Arrays.asList(
        new WebAppEntry("youtube", "YouTube", "YT", "https://m.youtube.com", "youtube", false, false, Collections.singletonList("com.google.android.youtube")),
        new WebAppEntry("netflix", "Netflix", "NF", "https://www.netflix.com/browse", "netflix", true, true, Collections.singletonList("com.netflix.mediaclient")),
        new WebAppEntry("disney", "Disney+", "D+", "https://www.disneyplus.com", "disney", true, true, Collections.singletonList("com.disney.disneyplus")),
        new WebAppEntry("prime", "Prime Video", "PV", "https://www.amazon.com/gp/video/storefront", "primevideo", true, true, Collections.singletonList("com.amazon.avod.thirdpartyclient")),
        new WebAppEntry("max", "Max", "MX", "https://play.max.com", "wbd.stream", true, true, Arrays.asList("com.wbd.stream", "com.hbo.hbonow")),
        new WebAppEntry("hulu", "Hulu", "HL", "https://www.hulu.com", "hulu", true, true, Arrays.asList("com.hulu.plus", "com.hulu.livingroomplus")),
        new WebAppEntry("appletv", "Apple TV+", "AT", "https://tv.apple.com", "atve", true, true, Collections.singletonList("com.apple.atve.androidtv.appletv")),
        new WebAppEntry("peacock", "Peacock", "PK", "https://www.peacocktv.com/watch/home", "peacock", true, true, Collections.singletonList("com.peacocktv.peacockandroid")),
        new WebAppEntry("paramount", "Paramount+", "P+", "https://www.paramountplus.com", "cbs", true, true, Collections.singletonList("com.cbs.app")),
        new WebAppEntry("crunchyroll", "Crunchyroll", "CR", "https://www.crunchyroll.com", "crunchyroll", true, true, Collections.singletonList("com.crunchyroll.crunchyroid")),
        new WebAppEntry("twitch", "Twitch", "TW", "https://m.twitch.tv", "twitch", false, false, Collections.singletonList("tv.twitch.android.app")),
        new WebAppEntry("plex", "Plex", "PX", "https://app.plex.tv/desktop", "plex", true, false, Collections.singletonList("com.plexapp.android")),
        new WebAppEntry("tubi", "Tubi", "TB", "https://tubitv.com", "tubi", false, false, Collections.singletonList("com.tubitv")),
        new WebAppEntry("pluto", "Pluto TV", "PL", "https://pluto.tv", "pluto", false, false, Collections.singletonList("tv.pluto.android")),
        new WebAppEntry("amni-weather", "Amni-Weather", "WX", "https://amni-scient.com/weather/", "weather", false, false, Collections.emptyList()),
        new WebAppEntry("amni-chat", "Amni-Chat Web", "CH", "https://chat.amni-scient.com", "amniscient.chat", false, false, Collections.emptyList()),
        new WebAppEntry("google", "Web Search", "WW", "https://www.google.com", "", false, false, Collections.emptyList())
    );
    public boolean isStreamingApp() { return !nativePkgs.isEmpty(); }
    public String findInstalledPackage(Context ctx) {
        for (String p : nativePkgs) { try { if (ctx.getPackageManager().getLaunchIntentForPackage(p) != null) return p; } catch (Throwable ignored) {} }
        return null;
    }
    public String buildSearchUrl(String query) {
        String enc;
        try { enc = URLEncoder.encode(query.trim(), "UTF-8"); } catch (Exception ignored) { enc = query.trim(); }
        return "youtube".equals(id) ? "https://m.youtube.com/results?search_query=" + enc
            : "netflix".equals(id) ? "https://www.netflix.com/search?q=" + enc
            : "disney".equals(id) ? "https://www.disneyplus.com/search?q=" + enc
            : "prime".equals(id) ? "https://www.amazon.com/s?k=" + enc + "&i=instant-video"
            : "max".equals(id) ? "https://play.max.com/search?q=" + enc
            : "hulu".equals(id) ? "https://www.hulu.com/search?q=" + enc
            : "appletv".equals(id) ? "https://tv.apple.com/search?term=" + enc
            : "peacock".equals(id) ? "https://www.peacocktv.com/watch/search?q=" + enc
            : "paramount".equals(id) ? "https://www.paramountplus.com/search/?q=" + enc
            : "crunchyroll".equals(id) ? "https://www.crunchyroll.com/search?q=" + enc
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
    public static WebAppEntry matchDrmPackage(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return null;
        if (HeliumCore.available) {
            int id = HeliumCore.drmWebIdForPkg(pkg);
            if (id >= 0 && id < CATALOG.size()) return CATALOG.get(id);
        }
        String low = pkg.toLowerCase();
        for (WebAppEntry e : CATALOG) {
            if (e.nativePkgs.contains(pkg)) return e;
            if (!e.pkgHint.isEmpty() && low.contains(e.pkgHint) && !low.contains("youtube.music")) return e;
        }
        return null;
    }
    private static WebAppEntry byId(String id) { for (WebAppEntry e : CATALOG) if (e.id.equals(id)) return e; return null; }
}
