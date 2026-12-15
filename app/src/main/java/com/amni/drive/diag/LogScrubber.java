package com.amni.drive.diag;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public final class LogScrubber {
    public static final String SUPPORT_EMAIL = "anthony@amni-scient.com";
    private static final Pattern EMAIL_RE = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern KEYED_COORD_RE = Pattern.compile("(?i)\\b(lat|lon|lng|latitude|longitude|mlat|mlon|latE7|lonE7)\\s*([=:])\\s*[-+]?\\d+(?:\\.\\d+)?");
    private static final Pattern PAIR_COORD_RE = Pattern.compile("(?<!\\d)[-+]?\\d{1,2}\\.\\d{3,9}\\s*,\\s*[-+]?\\d{1,3}\\.\\d{3,9}(?!\\d)");
    private static final Pattern QUOTED_QUERY_RE = Pattern.compile("(?i)(Searching|Searched|Routing|Heard:|Sent)\\s+[\u201C\"'][^\u201D\"'\\n]*[\u201D\"']");
    private static final Pattern ROUTING_TO_RE = Pattern.compile("(?i)Routing to [^\\n]+");
    private static final Pattern MSG_FROM_RE = Pattern.compile("(?i)Message from [^\\n]+");
    private static final Pattern SECRET_KV_RE = Pattern.compile("(?i)\\b(q|query|search_query|term|addr|address|dest|destination|pass|token|cookie|set-cookie|authorization|bearer|apikey|api_key|ssid)\\s*([=:])\\s*(\"[^\"]*\"|'[^']*'|[^\\s&;\\n\"']+)");
    private static final Pattern WIFI_LABEL_RE = Pattern.compile("(?i)Wi-Fi:\\s*[^\\n\u00B7]+");
    private static final Pattern MAC_RE = Pattern.compile("\\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b");
    private static final Pattern IPV4_RE = Pattern.compile("\\b(?!127\\.0\\.0\\.1\\b|0\\.0\\.0\\.0\\b)(?:\\d{1,3}\\.){3}\\d{1,3}\\b");
    private static final Pattern PHONE_RE = Pattern.compile("(?<!\\d)(?:\\+?1[-.\\s]?)?\\(?\\d{3}\\)?[-.\\s]\\d{3}[-.\\s]\\d{4}(?!\\d)");
    private static final Pattern USER_PATH_RE = Pattern.compile("(?:/storage/emulated/\\d+|/sdcard)/[^\\s\"')]+");
    private static final Pattern ACC_ID_RE = Pattern.compile("(?i)\\b(sn|serial|uri)=\\S+");
    public static String scrub(String raw) {
        PerfCounters.scrub.incrementAndGet();
        PerfCounters.maybeFlush();
        if (raw == null || raw.isEmpty()) return "";
        String s = replaceEmail(raw);
        s = KEYED_COORD_RE.matcher(s).replaceAll("$1$2<COORD>");
        s = PAIR_COORD_RE.matcher(s).replaceAll("<COORD>,<COORD>");
        s = QUOTED_QUERY_RE.matcher(s).replaceAll("$1 \"<REDACTED>\"");
        s = ROUTING_TO_RE.matcher(s).replaceAll("Routing to <REDACTED>");
        s = MSG_FROM_RE.matcher(s).replaceAll("Message from <REDACTED>");
        s = SECRET_KV_RE.matcher(s).replaceAll("$1$2<REDACTED>");
        s = WIFI_LABEL_RE.matcher(s).replaceAll("Wi-Fi: <SSID>");
        s = MAC_RE.matcher(s).replaceAll("<MAC>");
        s = IPV4_RE.matcher(s).replaceAll("<IP>");
        s = PHONE_RE.matcher(s).replaceAll("<PHONE>");
        s = USER_PATH_RE.matcher(s).replaceAll("<STORAGE_PATH>");
        s = ACC_ID_RE.matcher(s).replaceAll("$1=<ID>");
        return s;
    }
    private static String replaceEmail(String in) {
        Matcher m = EMAIL_RE.matcher(in);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String g = m.group();
            m.appendReplacement(sb, Matcher.quoteReplacement(g.equalsIgnoreCase(SUPPORT_EMAIL) ? SUPPORT_EMAIL : "<EMAIL>"));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
