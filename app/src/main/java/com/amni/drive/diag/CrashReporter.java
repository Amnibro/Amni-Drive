package com.amni.drive.diag;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.util.DisplayMetrics;
import android.util.Log;
import com.amni.drive.ApkFileProvider;
import com.amni.drive.BuildConfig;
import com.amni.drive.launcher.CarApps;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.ui.CrashReportActivity;
import com.amni.drive.wire.AaAudioStreamer;
import com.amni.drive.wire.AaCertStore;
import com.amni.drive.wire.AaPostTls;
import com.amni.drive.wire.WirelessAaService;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
public final class CrashReporter {
    public static final String SUPPORT_EMAIL = LogScrubber.SUPPORT_EMAIL;
    private static final String GATEWAY_URL = "https://amni-map.amni-map-gateway.workers.dev/feedback";
    private static final String PREFS = "amni_diag", KEY_UNSENT = "unsent_crash_path", KEY_UPLOADED = "uploaded_crash_path", CHANNEL_ID = "amni_crash_alerts";
    private static final int NOTIF_ID = 7747;
    private static final ArrayDeque<String> ring = new ArrayDeque<>(270);
    private static volatile boolean installed;
    public static void breadcrumb(String tag, String msg) {
        String line = Instant.now() + " [" + tag + "] " + LogScrubber.scrub(msg);
        synchronized (ring) {
            if (ring.size() >= 270) ring.removeFirst();
            ring.addLast(line);
        }
    }
    public static void install(Context appCtx) {
        if (installed) return;
        installed = true;
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                File file = captureReport(appCtx, "CRASH", "", throwable, thread.getName());
                String summary = buildGatewaySummary("CRASH", throwable, file, "");
                Thread uploader = new Thread(() -> { if (uploadGatewaySummary(summary)) markUploaded(appCtx, file); }, "amni-crash-upload");
                uploader.start();
                try { notifyAndOpenCrashUi(appCtx, file); } catch (Throwable ignored) {}
                try { uploader.join(1700L); } catch (InterruptedException ignored) {}
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(thread, throwable);
            else { Process.killProcess(Process.myPid()); System.exit(10); }
        });
    }
    public static File latestUnsent(Context ctx) {
        String path = ctx.getSharedPreferences(PREFS, 0).getString(KEY_UNSENT, null);
        if (path == null) return null;
        File f = new File(path);
        return f.exists() && f.length() > 0L ? f : null;
    }
    public static void dismissUnsent(Context ctx) { ctx.getSharedPreferences(PREFS, 0).edit().remove(KEY_UNSENT).apply(); }
    public static boolean isUploaded(Context ctx, File file) { return file.getAbsolutePath().equals(ctx.getSharedPreferences(PREFS, 0).getString(KEY_UPLOADED, null)); }
    public static void markUploaded(Context ctx, File file) { ctx.getSharedPreferences(PREFS, 0).edit().putString(KEY_UPLOADED, file.getAbsolutePath()).commit(); }
    public static String readFileText(File f, int maxChars) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), Math.max(maxChars * 4L, 16384L))];
            int n = in.read(b);
            String s = n > 0 ? new String(b, 0, n, StandardCharsets.UTF_8) : "";
            return s.length() > maxChars ? s.substring(0, maxChars) : s;
        } catch (Throwable ignored) { return ""; }
    }
    public static File captureReport(Context ctx, String kind, String userNote, Throwable throwable, String threadName) {
        File dir = new File(ctx.getFilesDir(), "crash_reports");
        dir.mkdirs();
        long ts = System.currentTimeMillis();
        File out = new File(dir, "amni-" + kind.toLowerCase() + "-" + ts + ".txt");
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        AaCertStore.CertStatus cert = null;
        try { cert = AaCertStore.status(ctx); } catch (Throwable ignored) {}
        AaPostTls.PerfStats perf = AaPostTls.perfStats.get();
        WirelessAaService.WirelessState waa = WirelessAaService.state.get();
        StringBuilder hdr = new StringBuilder();
        hdr.append("=== AMNI-DRIVE DIAGNOSTIC REPORT (PRIVACY SCRUBBED) ===\n");
        hdr.append("Kind: ").append(kind).append('\n');
        hdr.append("Time: ").append(Instant.ofEpochMilli(ts)).append('\n');
        hdr.append("Recipient: ").append(SUPPORT_EMAIL).append('\n');
        hdr.append("App: Amni-Drive v").append(BuildConfig.VERSION_NAME).append(" (build ").append(BuildConfig.VERSION_CODE).append(")\n");
        hdr.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" (").append(Build.PRODUCT).append(") Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        hdr.append("PhoneDisplay: ").append(dm.widthPixels).append('x').append(dm.heightPixels).append(" @ ").append(dm.densityDpi).append("dpi\n");
        hdr.append("State: cert=").append(cert != null ? cert.source : "n/a").append("(root=").append(cert != null ? cert.googleRootVerified : "null").append(") waa=").append(waa != null ? waa.phase : "idle").append(" audioArmed=").append(AaAudioStreamer.armed.get()).append(" audioLive=").append(AaAudioStreamer.streaming.get()).append(" shellAngel=").append(CarApps.ready.get()).append(" notifMedia=").append(MediaSessionBridge.hasAccess(ctx)).append('\n');
        if (perf != null) hdr.append("Perf: fps=").append(perf.videoFps).append(" drops=").append(perf.videoDrops).append(" unacked=").append(perf.videoUnacked).append(" avgBytes=").append(perf.avgFrameBytes).append(" touches=").append(perf.touches).append('\n');
        if (threadName != null) hdr.append("Thread: ").append(threadName).append('\n');
        StringBuilder crumbs = new StringBuilder();
        synchronized (ring) { for (String l : ring) { if (crumbs.length() > 0) crumbs.append('\n'); crumbs.append(l); } }
        String stack = "";
        if (throwable != null) { StringWriter sw = new StringWriter(); throwable.printStackTrace(new PrintWriter(sw)); stack = sw.toString(); }
        StringBuilder body = new StringBuilder();
        body.append(LogScrubber.scrub(hdr.toString()));
        if (userNote != null && !userNote.trim().isEmpty()) body.append("\n=== USER DESCRIPTION ===\n").append(LogScrubber.scrub(userNote.trim())).append('\n');
        if (!stack.trim().isEmpty()) body.append("\n=== UNCAUGHT EXCEPTION ===\n").append(LogScrubber.scrub(stack)).append('\n');
        if (crumbs.length() > 0) body.append("\n=== SESSION BREADCRUMBS ===\n").append(crumbs).append('\n');
        body.append("\n=== SESSION LOGCAT (SCRUBBED) ===\n").append(LogScrubber.scrub(dumpLogcat(1700L))).append('\n');
        try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(body.toString().getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
        File[] files = dir.listFiles();
        if (files != null && files.length > 7) {
            Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = 7; i < files.length; i++) { try { files[i].delete(); } catch (Throwable ignored) {} }
        }
        if ("CRASH".equals(kind)) ctx.getSharedPreferences(PREFS, 0).edit().putString(KEY_UNSENT, out.getAbsolutePath()).commit();
        return out;
    }
    public static String buildGatewaySummary(String kind, Throwable throwable, File file, String userNote) {
        StringBuilder top = new StringBuilder();
        if (throwable != null) {
            String msg = throwable.getMessage() == null ? "" : throwable.getMessage();
            if (msg.length() > 180) msg = msg.substring(0, 180);
            top.append(throwable.getClass().getSimpleName()).append(": ").append(msg);
            StackTraceElement[] st = throwable.getStackTrace();
            for (int i = 0; i < Math.min(7, st.length); i++) top.append("\nat ").append(st[i]);
        } else {
            String[] lines = readFileText(file, 4096).split("\n");
            for (int i = 0; i < Math.min(27, lines.length); i++) { if (i > 0) top.append('\n'); top.append(lines[i]); }
        }
        String notePart = userNote != null && !userNote.trim().isEmpty() ? "Note: " + (userNote.length() > 350 ? userNote.substring(0, 350) : userNote) + "\n" : "";
        String raw = "[AMNI-DRIVE " + kind + " v" + BuildConfig.VERSION_NAME + " " + Build.MANUFACTURER + " " + Build.MODEL + " SDK" + Build.VERSION.SDK_INT + "]\n" + notePart + top;
        String sc = LogScrubber.scrub(raw);
        return sc.length() > 1950 ? sc.substring(0, 1950) : sc;
    }
    public static boolean uploadGatewaySummary(String summary) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(GATEWAY_URL).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            String trimmed = summary.length() > 1950 ? summary.substring(0, 1950) : summary;
            byte[] payload = new JSONObject().put("version", "drv-" + BuildConfig.VERSION_NAME).put("text", trimmed).toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = conn.getOutputStream()) { out.write(payload); }
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Throwable t) { Log.w("Amni.Diag", "gateway upload failed: " + t.getMessage()); return false; } finally { if (conn != null) conn.disconnect(); }
    }
    public static void emailReport(Context ctx, File file, boolean isCrash, String userNote) {
        dismissUnsent(ctx);
        String subj = (isCrash ? "Amni-Drive v" + BuildConfig.VERSION_NAME + " Crash Log (" : "Amni-Drive v" + BuildConfig.VERSION_NAME + " Bug Report (") + Build.MODEL + ")";
        StringBuilder body = new StringBuilder();
        if (userNote != null && !userNote.trim().isEmpty()) body.append(userNote.trim()).append("\n\n");
        body.append("Attached: privacy-scrubbed Amni-Drive session log (").append(file.getName()).append(").\n");
        body.append("GPS coordinates, addresses, search queries, tokens, MACs, and personal identifiers were removed automatically.\n\n");
        body.append(readFileText(file, 12_000));
        Uri uri = null;
        try { uri = ApkFileProvider.uriForFile(ctx, file); } catch (Throwable ignored) {}
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_EMAIL, new String[] { SUPPORT_EMAIL }).putExtra(Intent.EXTRA_SUBJECT, subj).putExtra(Intent.EXTRA_TEXT, body.toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (uri != null) send.putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ctx.startActivity(Intent.createChooser(send, "Send log to " + SUPPORT_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {
            String bStr = body.length() > 7000 ? body.substring(0, 7000) : body.toString();
            try { ctx.startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + SUPPORT_EMAIL)).putExtra(Intent.EXTRA_SUBJECT, subj).putExtra(Intent.EXTRA_TEXT, bStr).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored2) {}
        }
    }
    private static void notifyAndOpenCrashUi(Context ctx, File file) {
        Intent uiIntent = new Intent(ctx, CrashReportActivity.class).putExtra(CrashReportActivity.EXTRA_PATH, file.getAbsolutePath()).putExtra(CrashReportActivity.EXTRA_CRASH, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL_ID, "Crash & Bug Reports", NotificationManager.IMPORTANCE_HIGH));
            PendingIntent pi = PendingIntent.getActivity(ctx, 77, uiIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(ctx, CHANNEL_ID).setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Amni-Drive captured a crash log").setContentText("Tap to send scrubbed report to " + SUPPORT_EMAIL).setAutoCancel(true).setContentIntent(pi).build();
            try { nm.notify(NOTIF_ID, n); } catch (Throwable ignored) {}
        }
        try { ctx.startActivity(uiIntent); } catch (Throwable ignored) {}
    }
    private static String dumpLogcat(long timeoutMs) {
        try {
            java.lang.Process proc = new ProcessBuilder("logcat", "-d", "-t", "420", "--pid=" + Process.myPid(), "-v", "time").redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            Thread r = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) out.append(line).append('\n');
                } catch (Throwable ignored) {}
            }, "amni-logcat-read");
            r.start();
            proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            r.join(500L);
            proc.destroy();
            String s = out.toString();
            return s.trim().isEmpty() ? "logcat empty" : s;
        } catch (Throwable t) { return "logcat unavailable: " + t.getMessage(); }
    }
}
