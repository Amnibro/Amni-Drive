package com.amni.drive.ui
import android.content.Context
import android.content.Intent
import com.amni.drive.helium.HeliumCore
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
data class WebAppEntry(val id: String, val label: String, val emoji: String, val url: String, val pkgHint: String = "", val desktop: Boolean = false, val drmStrict: Boolean = false) {
    fun buildSearchUrl(query: String): String {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        return when (id) {
            "youtube" -> "https://m.youtube.com/results?search_query=$enc"
            "ytmusic" -> "https://music.youtube.com/search?q=$enc"
            "spotify" -> "https://open.spotify.com/search/$enc"
            "netflix" -> "https://www.netflix.com/search?q=$enc"
            "disney" -> "https://www.disneyplus.com/search?q=$enc"
            "prime" -> "https://www.amazon.com/s?k=$enc&i=instant-video"
            "max" -> "https://play.max.com/search?q=$enc"
            "hulu" -> "https://www.hulu.com/search?q=$enc"
            "twitch" -> "https://m.twitch.tv/search?term=$enc"
            "soundcloud" -> "https://m.soundcloud.com/search?q=$enc"
            else -> "https://www.google.com/search?q=$enc"
        }
    }
    companion object {
        val CATALOG = listOf(
            WebAppEntry("youtube", "YouTube", "YT", "https://m.youtube.com", "youtube"),
            WebAppEntry("ytmusic", "YT Music", "YM", "https://music.youtube.com", "youtube.music"),
            WebAppEntry("spotify", "Spotify Web", "SP", "https://open.spotify.com", "spotify", desktop = true),
            WebAppEntry("netflix", "Netflix", "NF", "https://www.netflix.com/browse", "netflix", desktop = true, drmStrict = true),
            WebAppEntry("disney", "Disney+", "D+", "https://www.disneyplus.com", "disney", desktop = true, drmStrict = true),
            WebAppEntry("prime", "Prime Video", "PV", "https://www.amazon.com/gp/video/storefront", "primevideo", desktop = true, drmStrict = true),
            WebAppEntry("max", "Max", "MX", "https://play.max.com", "wbd.stream", desktop = true, drmStrict = true),
            WebAppEntry("hulu", "Hulu", "HL", "https://www.hulu.com", "hulu", desktop = true, drmStrict = true),
            WebAppEntry("twitch", "Twitch", "TW", "https://m.twitch.tv", "twitch"),
            WebAppEntry("plex", "Plex", "PX", "https://app.plex.tv/desktop", "plex", desktop = true),
            WebAppEntry("tubi", "Tubi", "TB", "https://tubitv.com", "tubi"),
            WebAppEntry("pluto", "Pluto TV", "PL", "https://pluto.tv", "pluto"),
            WebAppEntry("soundcloud", "SoundCloud", "SC", "https://m.soundcloud.com", "soundcloud"),
            WebAppEntry("radio", "Radio Garden", "RD", "https://radio.garden", "radio"),
            WebAppEntry("amni-weather", "Amni-Weather", "WX", "https://amni-scient.com/weather/", "weather"),
            WebAppEntry("amni-chat", "Amni-Chat Web", "CH", "https://chat.amni-scient.com", "amniscient.chat"),
            WebAppEntry("google", "Web Search", "WW", "https://www.google.com", "chrome")
        )
        fun matchPackage(pkg: String): WebAppEntry? {
            HeliumCore.webAppIdForPkg(pkg)?.let { idx -> if (idx in CATALOG.indices) return CATALOG[idx] }
            val low = pkg.lowercase()
            return CATALOG.firstOrNull { it.pkgHint.isNotBlank() && low.contains(it.pkgHint) }
        }
    }
}
fun openOrInstallAmniMap(ctx: Context, scope: CoroutineScope) {
    val launch = ctx.packageManager.getLaunchIntentForPackage(CarEmbed.MAP_PKG)
    if (launch != null) { runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; return }
    val entry = OtaUpdater.state.value.apps.firstOrNull { it.app.id == "amni-map" }?.app ?: OtaUpdater.FALLBACK_CATALOG.first()
    scope.launch(Dispatchers.IO) { OtaUpdater.downloadAndInstall(ctx, entry.id, "${entry.name} ${entry.versionName}", entry.downloadUrl, entry.sha256) }
}
fun voicePlay(ctx: Context, onState: (String) -> Unit) {
    VoiceSearch.listen(ctx, onState = onState) { spoken ->
        val q = spoken?.trim().orEmpty()
        if (q.isEmpty()) return@listen
        val low = q.lowercase()
        val nav = low.startsWith("navigate to ") || low.startsWith("directions to ") || low.startsWith("go to ") || low.startsWith("drive to ")
        if (nav) {
            val dst = q.substringAfter(" to ", q).trim()
            if (dst.isNotEmpty()) CarEmbed.sendQuery(dst, submit = true, autoGo = true)
            onState("Routing to $dst")
            return@listen
        }
        val song = if (low.startsWith("play ")) q.drop(5).trim() else q
        val pkg = MediaSessionBridge.nowPlaying.value?.pkg ?: MediaBrowserHub.discoverInstalledAudioPackages(ctx).firstOrNull() ?: "com.spotify.music"
        if (!MediaSessionBridge.playSearch(pkg, song)) MediaBrowserHub.wakeAndPlay(ctx, pkg, song)
        onState("Playing $song")
    }
}
