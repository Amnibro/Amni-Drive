package com.amni.drive.diag;
import android.content.Context;
import android.os.Debug;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;
public final class PerfCounters {
    public static final AtomicLong scrub = new AtomicLong(0L);
    public static final AtomicLong geoGate = new AtomicLong(0L);
    public static final AtomicLong aapCodec = new AtomicLong(0L);
    public static final AtomicLong layoutRender = new AtomicLong(0L);
    private static volatile File logFile;
    private static final AtomicLong lastFlushMs = new AtomicLong(0L);
    public static void init(Context ctx) {
        try {
            File ext = ctx.getApplicationContext().getExternalFilesDir(null);
            if (ext != null) {
                File dir = new File(ext, "aoa_probe");
                dir.mkdirs();
                logFile = new File(dir, "perf-counters.log");
            }
        } catch (Throwable ignored) {}
    }
    public static void maybeFlush() {
        long now = System.currentTimeMillis();
        long prev = lastFlushMs.get();
        if (now - prev < 10_000L || !lastFlushMs.compareAndSet(prev, now)) return;
        long pssKb = 0L;
        try { pssKb = Debug.getPss(); } catch (Throwable ignored) {}
        String line = now + " scrub=" + scrub.get() + " geoGate=" + geoGate.get() + " aapCodec=" + aapCodec.get() + " render=" + layoutRender.get() + " pssKb=" + pssKb + "\n";
        try { Log.i("AmniPerf", line.trim()); } catch (Throwable ignored) {}
        File f = logFile;
        if (f != null) {
            try (FileOutputStream fos = new FileOutputStream(f, true)) { fos.write(line.getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
        }
    }
}
