package com.amni.drive.diag;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import com.amni.drive.BuildConfig;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
public final class ProbeLog {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US), TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US);
    private static final Pattern FILE = Pattern.compile("(probe|watch)-(\\d{8})\\.log"), STAMP = Pattern.compile("^\\d\\d:\\d\\d:\\d\\d\\.\\d{3} .*");
    private static final String[] REASONS = {"UNKNOWN", "EXIT_SELF", "SIGNALED", "LOW_MEMORY", "CRASH", "CRASH_NATIVE", "ANR", "INIT_FAILURE", "PERMISSION_CHANGE", "EXCESSIVE_RESOURCES", "USER_REQUESTED", "USER_STOPPED", "DEPENDENCY_DIED", "OTHER", "FREEZER", "PACKAGE_STATE_CHANGE", "PACKAGE_UPDATED"};
    private static final int DAYS_KEPT = 3, PERCEPTIBLE = 230;
    public static File dir(Context ctx) { return new File(ctx.getFilesDir(), "aoa_probe"); }
    public static void write(Context ctx, String kind, long nowMs, String msg) {
        File ext = null;
        try { ext = ctx.getExternalFilesDir(null); } catch (Throwable ignored) {}
        write(dir(ctx), ext != null ? new File(ext, "aoa_probe") : null, kind, nowMs, msg);
    }
    public static void write(File dir, File mirror, String kind, long nowMs, String msg) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), ZoneId.systemDefault());
        byte[] bytes = (TIME.format(t) + " " + msg + "\n").getBytes(StandardCharsets.UTF_8);
        String name = kind + "-" + DAY.format(t) + ".log";
        for (File d : new File[]{dir, mirror}) {
            if (d == null) continue;
            try {
                d.mkdirs();
                try (FileOutputStream os = new FileOutputStream(new File(d, name), true)) { os.write(bytes); }
            } catch (Throwable ignored) {}
        }
    }
    public static String tail(File dir, int maxChars) {
        try {
            File[] fs = dir.listFiles((d, n) -> FILE.matcher(n).matches());
            if (fs == null || fs.length == 0) return "no probe log yet";
            List<String> days = new ArrayList<>();
            for (File f : fs) { String d = f.getName().substring(6, 14); if (!days.contains(d)) days.add(d); }
            Collections.sort(days, Collections.reverseOrder());
            List<String> keep = days.subList(0, Math.min(DAYS_KEPT, days.size()));
            List<String[]> rows = new ArrayList<>();
            for (File f : fs) if (keep.contains(f.getName().substring(6, 14))) rows.addAll(rows(f, maxChars));
            rows.sort((a, b) -> a[0].compareTo(b[0]));
            rows = collapseTicks(rows);
            int used = 0, i = rows.size();
            while (i > 0 && used + rows.get(i - 1)[1].length() + 1 <= maxChars) { used += rows.get(i - 1)[1].length() + 1; i--; }
            StringBuilder sb = new StringBuilder();
            String day = "";
            for (String[] r : rows.subList(i, rows.size())) {
                String d = r[0].substring(0, 8);
                if (!d.equals(day)) { day = d; sb.append("-- ").append(d).append('\n'); }
                sb.append(r[1]).append('\n');
            }
            return LogScrubber.scrub(sb.toString()).trim();
        } catch (Throwable t) { return "probe log unavailable: " + t.getMessage(); }
    }
    private static List<String[]> collapseTicks(List<String[]> rows) {
        List<String[]> out = new ArrayList<>();
        String body = "", base = "";
        String[] last = null;
        int n = 0;
        for (String[] r : rows) {
            boolean w = r[1].startsWith("[W] ", 13), tick = w && (r[1].startsWith("tick ", 17) || r[1].startsWith("forced tick ", 17));
            String b = tick ? r[1].substring(17) : "";
            if (tick && b.equals(body)) { n++; last[1] = base + " (x" + n + " to " + r[1].substring(0, 12) + ")"; continue; }
            body = tick ? b : w ? "" : body;
            if (tick) { last = r; base = r[1]; n = 1; }
            out.add(r);
        }
        return out;
    }
    private static List<String[]> rows(File f, int maxChars) throws Exception {
        List<String[]> out = new ArrayList<>();
        Matcher m = FILE.matcher(f.getName());
        if (!m.matches()) return out;
        boolean watch = m.group(1).equals("watch");
        String day = m.group(2), key = day + " 00:00:00.000";
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long len = raf.length(), from = Math.max(0L, len - maxChars);
            byte[] b = new byte[(int) (len - from)];
            raf.seek(from);
            raf.readFully(b);
            String s = new String(b, StandardCharsets.UTF_8).replace("\r", "");
            for (String l : (from > 0 && s.indexOf('\n') >= 0 ? s.substring(s.indexOf('\n') + 1) : s).split("\n")) {
                if (l.isEmpty()) continue;
                boolean stamped = STAMP.matcher(l).matches();
                key = stamped ? day + " " + l.substring(0, 12) : key;
                out.add(new String[]{key, watch && stamped ? l.substring(0, 13) + "[W] " + l.substring(13) : l});
            }
        }
        return out;
    }
    public static String reasonName(int reason) { return reason >= 0 && reason < REASONS.length ? REASONS[reason] : "R" + reason; }
    public static String exitLine(int reason, int status, String proc, int importance, long pssKb, long rssKb, String desc) {
        return "exit reason=" + reasonName(reason) + " status=" + status + " proc=" + proc + " importance=" + importance + " pss=" + pssKb + "K rss=" + rssKb + "K desc=" + (desc == null ? "" : desc);
    }
    public static boolean abnormal(int reason, int importance) {
        switch (reason) {
            case 5: case 6: case 7: case 9: case 12: return true;
            case 2: case 3: case 14: return importance <= PERCEPTIBLE;
            default: return false;
        }
    }
    private static final class Exits {
        static String record(Context ctx) {
            SharedPreferences sp = ctx.getSharedPreferences("amni_diag", 0);
            long seen = sp.getLong("exit_seen_ts", 0L), newest = Math.max(seen, 1L);
            boolean first = seen == 0L;
            String why = null;
            List<ApplicationExitInfo> list = ((ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(ctx.getPackageName(), 0, 12);
            for (int i = list.size() - 1; i >= 0; i--) {
                ApplicationExitInfo e = list.get(i);
                if (e.getTimestamp() <= seen) continue;
                write(ctx, "probe", e.getTimestamp(), exitLine(e.getReason(), e.getStatus(), e.getProcessName(), e.getImportance(), e.getPss(), e.getRss(), e.getDescription()));
                newest = Math.max(newest, e.getTimestamp());
                why = !first && abnormal(e.getReason(), e.getImportance()) ? reasonName(e.getReason()) : why;
            }
            if (newest != seen) sp.edit().putLong("exit_seen_ts", newest).apply();
            return why;
        }
    }
    public static String processStart(Context ctx) {
        String why = null;
        try { why = Build.VERSION.SDK_INT >= 30 ? Exits.record(ctx) : null; } catch (Throwable ignored) {}
        write(ctx, "probe", System.currentTimeMillis(), "proc start v" + BuildConfig.VERSION_NAME + " pid=" + Process.myPid() + " sdk=" + Build.VERSION.SDK_INT);
        return why;
    }
}
