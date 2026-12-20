package com.amni.drive.helium;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.Surface;
import com.amni.drive.diag.PerfCounters;
import com.amni.drive.ui.AppFont;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
public final class HeliumCore {
    public static final boolean available = loadNative();
    private static volatile int loadedFontId = -1;
    private static final Object renderLock = new Object();
    private static final ConcurrentHashMap<Long, Float> textCache = new ConcurrentHashMap<>();
    private static boolean loadNative() {
        try { System.loadLibrary("amni_drive_he"); return true; } catch (Throwable ignored) {}
        String[] cands = { "build/helium-host/libamni_drive_he.so", "app/build/helium-host/libamni_drive_he.so" };
        for (String c : cands) {
            File src = new File(c);
            if (!src.exists()) continue;
            try { System.load(src.getAbsolutePath()); return true; } catch (Throwable ignored) {}
            try {
                File tmp = File.createTempFile("amni_drive_he_", ".so");
                tmp.deleteOnExit();
                try (InputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                }
                System.load(tmp.getAbsolutePath());
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }
    private static native int nativeGate(int ds, int on, int pass, int cat);
    private static native double nativeHaversine(double lat1, double lon1, double lat2, double lon2);
    private static native float nativeBearing(double lat1, double lon1, double lat2, double lon2);
    private static native int nativePaletteColor(int idx, int slot, int customAcc, int hc);
    private static native float nativeTypeMetric(float w, float h, float s, int slot);
    private static native float nativeTextDp(float sp, float userScale);
    private static native int nativeCockpitValid(float w, float h, float s, int lid, int dock, int swap);
    private static native int nativeLoadFont(byte[] fontBytes);
    private static native byte[] nativeScrub(byte[] input);
    private static native int nativeRenderRgba(ByteBuffer outDirect, int w, int h, int presetIdx, int layoutId, int dockMode, int speedMph, int tempF, int activeBtn, float rollDeg);
    private static native int nativeDrumStep(float angleDeg, float velDeg, float dt, int dragging, float[] outState);
    private static native int nativeUiInit(int presetIdx, int layoutId, int dockMode, int onboarded);
    private static native int nativeUiSetInsets(int top, int bottom);
    private static native int nativeUiSetTelemetry(int speedMph, int tempF, int btOn, int playing, int mapOk, int wirelessOn, int otaAvail);
    private static native int nativeUiSetLive(int progress, int bearing, int flags);
    private static native int nativeUiSetText(int slot, byte[] bytes);
    private static native int nativeUiTouch(int action, float x, float y, float w, float h);
    private static native int nativeUiTick(float dt);
    private static native int nativeUiRender(ByteBuffer outDirect, int w, int h);
    private static native int nativeUiPollAction();
    private static native int nativeUiGetPref(int slot);
    private static native int nativeUiSetPrefs(int presetIdx, int layoutId, int dockMode);
    private static native int nativeUiOpenSettings(int tab);
    private static native int nativeUiOpenTile(int appIdx);
    private static native byte[] nativeUiGetSearch();
    private static native float nativeNormDeg(float deg);
    private static native float nativeAngleDelta(float fromDeg, float toDeg);
    private static native int nativeCardinalIdx(float deg);
    private static native int nativeHeadingStep(int flagsIn, float held, float bearing, float speed, float compass, float enter, float exit, float gain, float jump, float[] outHeld);
    private static native int nativeMapEmbedOverlaps(int wPx, int hPx, int dpi);
    private static native int nativeMapEmbedDpi(int wPx, int hPx, int deviceDpi);
    private static native int nativePhoneTileDpi(int w, int h);
    private static native int nativeMapPaneState(int hasMap, int drawn, int onCar, int stuck);
    private static native int nativeNarrationRoute(int carAudio, int[] outputTypes);
    private static native int nativeNarrationVerdict(int enabled, int phoneUi, int carSession, int route, int ringerMode);
    private static native int nativeNarrationFocusGranted(int result);
    private static native int nativeNarrationStopOnFocus(int change);
    private static native int nativeAutoLaunchAllows(int trigger, int onCar, int onAnyCharger, int onChosenBt, int hasCarMac, int macMatches, int btClass);
    private static native int nativeIsCarAccessory(byte[] mfr, byte[] model);
    private static native int nativeMotionStep(int curState, int movingCnt, int stoppedCnt, int flags, int movingSamples, int stoppedSamples, float speedMps, float accMps, float movingThresh, float maxAcc);
    private static native int nativeClassifyApp(byte[] pkg, int sysCat);
    private static native double nativeLonToTileX(double lon, int z);
    private static native double nativeLatToTileY(double lat, int z);
    private static native double nativeTileXToLon(double x, int z);
    private static native double nativeTileYToLat(double y, int z);
    private static native int nativeTurnStage(double distM);
    private static native int nativeTurnArrowId(byte[] stepType, byte[] modifier);
    private static native double nativePointToSegDistM(double ax, double ay, double bx, double by);
    private static native byte[] nativeSanitizeName(byte[] input, int maxLen);
    private static native float nativeDialWrap(float d, int n);
    private static native int nativeMediaProgressPermille(long posMs, long durMs, long elapsedMs, float speed, int playing);
    private static native int nativeUiSetFlags(int swap, int focus, int dockMask, int hc, int customAcc, int embedFlags);
    private static native int nativeCockpitValidEx(float w, float h, float s, int lid, int dock, int swap, int focus, int dockMask);
    private static native int nativeAutoNightMode(int source, int carNight, int hasCarNight, int hasLux, int curDark, float lux);
    private static native int nativeCarDpi(int w, int h, int wm, int hm);
    private static native int nativeUiRenderInset(ByteBuffer outDirect, int w, int h, int top, int bottom);
    private static native int nativeUiSetArt(ByteBuffer buf, int w, int h);
    private static native int nativeMediaKeyAction(int keycode);
    private static native int nativeAutoPlayDecide(int enabled, int hasPkg, int playing, int sinceS);
    private static native int nativeMediaPick(int chosen, int count, int playingMask);
    private static native int nativeMediaResolve(int action, int playing);
    private static native int nativeDisconnectPause(int kind, int majorClass);
    private static native int nativeAutoMuteAction(int connected, int speakers, int btA2dp, int enabled, int curVol, int savedVol);
    private static native int nativeUiSetFontScale(float scale);
    private static native byte[] nativeAaFrameEncode(int channel, int flags, byte[] payload);
    private static native long nativeAaFrameDecodeHdr(byte[] data);
    private static native byte[] nativeAaTouchEncode(int action, float x, float y, int ptrId);
    private static native int nativeAapFrameFlags(int bulk, int encrypted, int control);
    private static native int nativeAapCappedVersion(int major, int minor);
    private static native byte[] nativeAapEncodeMsg(int channel, int flags, int msgId, byte[] body);
    private static native long nativeAapParseHdr(byte[] data, int offset);
    private static native int nativeAapMapTouchAction(int act);
    private static native int nativeAapParseMediaAck(byte[] body);
    private static native int nativeAapParseFirstVarint1(byte[] body);
    private static native int nativeAapSelectVideoCfg(int[] widths, int[] heights, int[] fps);
    private static native byte[] nativeAapBuildChannelOpen(int channelId, int priority);
    private static native byte[] nativeAapBuildSensorStart(int sensorType, int periodMs);
    private static native byte[] nativeAapBuildBtPairing(int status, int alreadyPaired);
    private static native byte[] nativeWaaEncodeFrame(int msgId, byte[] payload);
    private static native long nativeWaaDecodeHdr(byte[] data);
    private static native int nativeAaSessionNextState(int cur, int ev);
    private static native byte[] nativeTurnPhrase(byte[] stepType, byte[] modifier, byte[] road);
    private static native byte[] nativeDistText(double meters);
    private static native byte[] nativeDistSpoken(double meters);
    private static native double nativePolylineDistM(int[] coordsE6, int pointCount, double lat, double lon);
    private static native int nativeIsDrmStreamingPkg(byte[] pkg);
    private static native int nativeWebAppIdForPkg(byte[] pkg);
    private static native byte[] nativeCleanChromeUa(byte[] raw);
    private static native int nativeSettingsQueryMatch(byte[] query, byte[] hay);
    private static native int nativeUiSelect(int slot);
    private static native int nativeUiOpenTutorial();
    private static native int nativeMediaPlayFallback(int bridged, int hasPreferred, int hasInstalled);
    private static native int nativeTileOpenDecide(int isMap, int isDrm, int hasWeb, int isAudio, int engineReady, int carMode);
    private static native int nativeVoiceIntentKind(byte[] raw);
    private static native byte[] nativeVoiceIntentQuery(byte[] raw);
    private static native int nativeOtaBannerState(int downloading, int hasPending, int hasNotice, int actionable);
    private static native int nativeAapShouldOpenAudioSink(int usbAudioArmed);
    private static native int nativeAapAudioFocusReply(int usbAudioArmed, int requestedFocus);
    private static native int nativeIsSystemNonMediaPkg(byte[] pkg);
    private static native int nativeBtAudioConnected(int[] outputTypes, int profileMask, int legacyFlags);
    private static native int nativeDisconnectPauseBt(int kind, int majorClass, int btAudioActive, int usbAudioStreaming);
    private static native int nativeVirtualDisplayFlagTier(int sdk, int tier);
    private static native int nativeAngelVersionUsable(int version, int minCompat);
    private static native int nativeEmbedMaskForSlots(int mapReady, int mediaReady);
    private static native int nativeWindowRecovery(int attached, int busy, int tasks, int tried);
    private static native int nativeSlotDisplayId(int remote, int localDisplay);
    private static native int nativeVideoSendGate(int unacked, int maxUnacked, int isKey, int ackSeen, int msSinceAck);
    public static int videoSendGate(int unacked, int maxUnacked, boolean isKey, boolean ackSeen, long msSinceAck) {
        int ms = (int) Math.max(0L, Math.min(msSinceAck, 1_000_000L));
        int fallback = !ackSeen || unacked < Math.max(maxUnacked, 1) + 2 ? 0 : ms > 1500 ? (isKey ? 2 : 3) : 1;
        if (!available) return fallback;
        try { return nativeVideoSendGate(unacked, maxUnacked, isKey ? 1 : 0, ackSeen ? 1 : 0, ms); } catch (Throwable ignored) { return fallback; }
    }
    private static native float nativeClampTouchCoord(float pos, float origin, float span, int targetPx);
    private static native int nativeStoreOpen(int slot, byte[] path, byte[] pb);
    private static native byte[] nativeStoreGet(int slot, byte[] key);
    private static native int nativeStoreSet(int slot, byte[] key, byte[] val, int persist);
    private static native int nativeStoreRemove(int slot, byte[] key, int persist);
    private static native int nativeStoreImportPb(int slot, byte[] pb);
    private static native byte[] nativeSha256Hex(byte[] data);
    private static native byte[] nativeParseOtaRelease(byte[] raw);
    private static native byte[] nativeParseOtaCatalog(byte[] raw);
    private static native int[] nativeParseWeather(byte[] raw);
    private static native byte[] nativeHttpBuildResp(int code, byte[] ct, byte[] body);
    private static native byte[] nativeTileUrl(int basemap, int z, int x, int y);
    private static native byte[] nativeTileCacheName(int basemap, int z, int x, int y);
    private static native int nativePemCount(byte[] pem);
    private static native byte[] nativePemDecodeAt(byte[] pem, int idx);
    private static native byte[] nativeAapxParseDiscovery(byte[] body);
    private static native int[] nativeAapxParseSensor(byte[] body);
    private static native int[] nativeAapxParseTouch(byte[] body);
    private static native int[] nativeAapxParseKeys(byte[] body);
    private static native int[] nativeAapxParseRels(byte[] body);
    private static native int[] nativeAapxParseMediaCfg(byte[] body);
    private static native byte[] nativeAapxWaaEncodeStart(byte[] ip, int port, int status, int incStatus);
    private static native byte[] nativeAapxWaaEncodeVer(int maj, int minV, int status);
    private static native byte[] nativeAapxWaaParseStart(byte[] body);
    private static native byte[] nativeAapxWaaParseInfo(byte[] body);
    private static native int nativeAapxWaaParseVer(byte[] body);
    private static native int nativeAapxHasAudible(byte[] pcm, int len);
    private static native int nativeUiBlitSurface(Surface surface, int w, int h, int topInset, int bottomInset);
    private static native int nativeKbdSetStyle(int presetIdx, int customAcc, int hc, float fontScale);
    private static native int nativeKbdReset(int mode, byte[] initial, byte[] hint);
    private static native int nativeKbdSetText(byte[] text);
    private static native byte[] nativeKbdGetText();
    private static native byte[] nativeKbdGetChunk();
    private static native int nativeKbdPollEvent();
    private static native int nativeKbdBackspace();
    private static native int nativeKbdRender(ByteBuffer outDirect, int w, int h);
    private static native int nativeKbdTouch(int action, float x, float y);
    private static native int nativeKbdPressedIsBksp();
    private static native int nativeUiOpenPhone(int tab);
    private static native int nativeUiSetCall(int state, int muted, int speaker, int secs);
    private static native int nativeUiSetVoice(int active);
    private static native byte[] nativeUiGetDial();
    private static native byte[] nativePhoneDigits(byte[] raw);
    private static native byte[] nativePhoneFormat(byte[] raw);
    private static native int nativeContactScore(byte[] query, byte[] name);
    private static native int nativeMomentumFixGate(double curLat, double curLon, double curSpd, double curBrg, double expLat, double expLon, int hasExp, double rawLat, double rawLon, double rawSpd, double rawAcc, double dtS, double imuMps2, int hasImu, double toTurnM, int spikeStreak, double[] outD, int[] outI);
    private static byte[] utf8(String s) { return s == null ? new byte[0] : s.getBytes(StandardCharsets.UTF_8); }
    private static String fromUtf8(byte[] b) { return b == null ? null : new String(b, StandardCharsets.UTF_8); }
    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }
    public static <T> T withUiSlot(int uiSlot, Supplier<T> block) {
        synchronized (renderLock) {
            if (available) { try { nativeUiSelect(uiSlot); } catch (Throwable ignored) {} }
            return block.get();
        }
    }
    private static byte[] readFontBytes(Context ctx, AppFont font) {
        try {
            if (font.assetPath != null) { try (InputStream in = ctx.getAssets().open(font.assetPath)) { return readAll(in); } }
            if (font.fontRes != 0) { try (InputStream in = ctx.getResources().openRawResource(font.fontRes)) { return readAll(in); } }
            String[] sys = { "/system/fonts/Roboto-Medium.ttf", "/system/fonts/Roboto-Bold.ttf", "/system/fonts/Roboto-Regular.ttf", "/system/fonts/DroidSans-Bold.ttf", "/system/fonts/NotoSans-Regular.ttf" };
            for (String p : sys) {
                File f = new File(p);
                if (f.isFile() && f.canRead() && f.length() > 1024L) { try (InputStream in = new FileInputStream(f)) { return readAll(in); } }
            }
            try (InputStream in = ctx.getAssets().open("fonts/AtkinsonHyperlegible-Regular.ttf")) { return readAll(in); }
        } catch (Throwable ignored) { return null; }
    }
    public static boolean ensureFontLoaded(Context ctx) { return ensureFontLoaded(ctx, AppFont.ATKINSON_BOLD); }
    public static boolean ensureFontLoaded(Context ctx, AppFont font) {
        synchronized (renderLock) {
            if (!available) return false;
            if (loadedFontId == font.ordinal()) return true;
            byte[] bytes = readFontBytes(ctx, font);
            if (bytes == null) bytes = readFontBytes(ctx, AppFont.ATKINSON_BOLD);
            if (bytes == null) return false;
            boolean ok = false;
            try { ok = nativeLoadFont(bytes) != 0; } catch (Throwable ignored) {}
            if (ok) loadedFontId = font.ordinal();
            return ok;
        }
    }
    public static boolean loadFontRaw(byte[] bytes) {
        synchronized (renderLock) {
            if (!available || bytes == null) return false;
            try { return nativeLoadFont(bytes) != 0; } catch (Throwable ignored) { return false; }
        }
    }
    public static Integer resolveGate(int ds, boolean on, boolean pass, int cat) {
        if (!available) return null;
        try { return nativeGate(ds, on ? 1 : 0, pass ? 1 : 0, cat); } catch (Throwable ignored) { return null; }
    }
    public static Double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        if (!available) return null;
        try { return nativeHaversine(lat1, lon1, lat2, lon2); } catch (Throwable ignored) { return null; }
    }
    public static Float bearingDeg(double lat1, double lon1, double lat2, double lon2) {
        if (!available) return null;
        try { return nativeBearing(lat1, lon1, lat2, lon2); } catch (Throwable ignored) { return null; }
    }
    public static Integer paletteColor(int presetIdx, int slot, int customAcc, boolean hc) {
        if (!available) return null;
        try { return nativePaletteColor(presetIdx, slot, customAcc, hc ? 1 : 0); } catch (Throwable ignored) { return null; }
    }
    public static int[] palette(int presetIdx, int customAcc, boolean hc) {
        if (!available) return null;
        try {
            int[] out = new int[14];
            for (int i = 0; i < 14; i++) out[i] = nativePaletteColor(presetIdx, i, customAcc, hc ? 1 : 0);
            return out;
        } catch (Throwable ignored) { return null; }
    }
    public static Float textDp(float sp, float userScale) {
        if (!available) return null;
        long key = (((long) Float.floatToRawIntBits(sp)) << 32) | (Float.floatToRawIntBits(userScale) & 0xFFFFFFFFL);
        return textCache.computeIfAbsent(key, k -> { try { return nativeTextDp(sp, userScale); } catch (Throwable ignored) { return sp; } });
    }
    public static Float typeMetric(float screenW, float screenH, float userScale, int slot) {
        if (!available) return null;
        try { return nativeTypeMetric(screenW, screenH, userScale, slot); } catch (Throwable ignored) { return null; }
    }
    public static Integer validateCockpit(float screenW, float screenH, float userScale, int layoutId, int dockMode, boolean swap) {
        if (!available) return null;
        try { return nativeCockpitValid(screenW, screenH, userScale, layoutId, dockMode, swap ? 1 : 0); } catch (Throwable ignored) { return null; }
    }
    public static String scrubText(String raw) {
        PerfCounters.scrub.incrementAndGet();
        PerfCounters.maybeFlush();
        if (!available) return null;
        try { return fromUtf8(nativeScrub(utf8(raw))); } catch (Throwable ignored) { return null; }
    }
    public static int renderCockpitRgba(ByteBuffer outDirect, int w, int h, int presetIdx, int layoutId, int dockMode, int speedMph, int tempF, int activeBtn, float rollDeg) {
        synchronized (renderLock) {
            PerfCounters.layoutRender.incrementAndGet();
            if (!available || outDirect == null || !outDirect.isDirect()) return 0;
            try { return nativeRenderRgba(outDirect, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg); } catch (Throwable ignored) { return 0; }
        }
    }
    public static Bitmap renderCockpitBitmap(Context ctx, int w, int h, int presetIdx, int layoutId, int dockMode, int speedMph, int tempF, int activeBtn, float rollDeg) {
        if (!available || w <= 0 || h <= 0) return null;
        ensureFontLoaded(ctx);
        int n = w * h * 4;
        ByteBuffer buf = ByteBuffer.allocateDirect(n);
        if (renderCockpitRgba(buf, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg) < n) return null;
        buf.rewind();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.copyPixelsFromBuffer(buf);
        return bmp;
    }
    public static final class DrumStepResult {
        public final float angleDeg;
        public final float velDeg;
        public final int activeIdx;
        public DrumStepResult(float angleDeg, float velDeg, int activeIdx) { this.angleDeg = angleDeg; this.velDeg = velDeg; this.activeIdx = activeIdx; }
    }
    public static DrumStepResult drumStep(float angleDeg, float velDeg, float dt, boolean dragging) {
        if (available) {
            float[] out = new float[2];
            try { int idx = nativeDrumStep(angleDeg, velDeg, dt, dragging ? 1 : 0, out); return new DrumStepResult(out[0], out[1], idx); } catch (Throwable ignored) {}
        }
        if (dragging) return new DrumStepResult(angleDeg, velDeg, ((Math.round(angleDeg / 46f) % 4) + 4) % 4);
        float step = Math.max(0.001f, Math.min(0.05f, dt));
        float target = Math.round(angleDeg / 46f) * 46f;
        float vel = velDeg + ((target - angleDeg) * 140f - 21f * velDeg) * step;
        float ang = angleDeg + step * vel;
        if (Math.abs(target - ang) < 0.08f && Math.abs(vel) < 0.4f) { ang = target; vel = 0f; }
        return new DrumStepResult(ang, vel, ((Math.round(ang / 46f) % 4) + 4) % 4);
    }
    public static int uiSelect(int uiSlot) {
        synchronized (renderLock) { if (!available) return 0; try { return nativeUiSelect(uiSlot); } catch (Throwable ignored) { return 0; } }
    }
    public static int uiInitHeadless(int presetIdx, int layoutId, int dockMode, boolean onboarded) { return uiInitHeadless(presetIdx, layoutId, dockMode, onboarded, 0); }
    public static int uiInitHeadless(int presetIdx, int layoutId, int dockMode, boolean onboarded, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiInit(presetIdx, layoutId, dockMode, onboarded ? 1 : 0); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiInit(Context ctx, int presetIdx, int layoutId, int dockMode, boolean onboarded, int uiSlot) {
        return withUiSlot(uiSlot, () -> {
            if (!available) return 0;
            if (loadedFontId < 0) ensureFontLoaded(ctx);
            try { return nativeUiInit(presetIdx, layoutId, dockMode, onboarded ? 1 : 0); } catch (Throwable ignored) { return 0; }
        });
    }
    public static int uiSetInsets(int top, int bottom, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetInsets(top, bottom); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiSetTelemetry(int speedMph, int tempF, boolean btOn, boolean playing, boolean mapOk, boolean wirelessOn, boolean otaAvail) {
        return uiSetTelemetryState(speedMph, tempF, btOn, playing, mapOk, wirelessOn, otaAvail ? 1 : 0, 0);
    }
    public static int uiSetTelemetry(int speedMph, int tempF, boolean btOn, boolean playing, boolean mapOk, boolean wirelessOn, boolean otaAvail, int uiSlot) {
        return uiSetTelemetryState(speedMph, tempF, btOn, playing, mapOk, wirelessOn, otaAvail ? 1 : 0, uiSlot);
    }
    public static int uiSetTelemetryState(int speedMph, int tempF, boolean btOn, boolean playing, boolean mapOk, boolean wirelessOn, int otaState, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetTelemetry(speedMph, tempF, btOn ? 1 : 0, playing ? 1 : 0, mapOk ? 1 : 0, wirelessOn ? 1 : 0, otaState); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiSetLive(int progressPermille, int bearingDeg, boolean tempKnown, boolean speedKnown) { return uiSetLive(progressPermille, bearingDeg, tempKnown, speedKnown, false, 0); }
    public static int uiSetLive(int progressPermille, int bearingDeg, boolean tempKnown, boolean speedKnown, int uiSlot) { return uiSetLive(progressPermille, bearingDeg, tempKnown, speedKnown, false, uiSlot); }
    public static int uiSetLive(int progressPermille, int bearingDeg, boolean tempKnown, boolean speedKnown, boolean inMotion, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetLive(progressPermille, bearingDeg, (tempKnown ? 1 : 0) | (speedKnown ? 2 : 0) | (inMotion ? 4 : 0)); } catch (Throwable ignored) { return 0; } });
    }
    public static byte[] latin1(String text) {
        if (text == null) return new byte[0];
        String clean = text.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201C', '"').replace('\u201D', '"').replace('\u2013', '-').replace('\u2014', '-').replace("\u2026", "...").replace('\u2022', '\u00B7');
        byte[] out = new byte[clean.length()];
        for (int i = 0; i < clean.length(); i++) {
            int c = clean.charAt(i);
            out[i] = (byte) (c >= 1 && c <= 255 ? c : '?');
        }
        return out;
    }
    public static int uiSetText(int slot, String text) { return uiSetText(slot, text, 0); }
    public static int uiSetText(int slot, String text, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetText(slot, latin1(text)); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiTouch(int action, float x, float y, float w, float h) { return uiTouch(action, x, y, w, h, 0); }
    public static int uiTouch(int action, float x, float y, float w, float h, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiTouch(action, x, y, w, h); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiTick(float dt, int uiSlot) {
        return withUiSlot(uiSlot, () -> {
            PerfCounters.layoutRender.incrementAndGet();
            PerfCounters.maybeFlush();
            if (!available) return 0;
            try { return nativeUiTick(dt); } catch (Throwable ignored) { return 0; }
        });
    }
    public static int uiRender(ByteBuffer outDirect, int w, int h) { return uiRender(outDirect, w, h, 0); }
    public static int uiRender(ByteBuffer outDirect, int w, int h, int uiSlot) {
        return withUiSlot(uiSlot, () -> {
            PerfCounters.layoutRender.incrementAndGet();
            if (!available || outDirect == null || !outDirect.isDirect()) return 0;
            try { return nativeUiRender(outDirect, w, h); } catch (Throwable ignored) { return 0; }
        });
    }
    public static int uiRenderInset(ByteBuffer outDirect, int w, int h, int top, int bottom) { return uiRenderInset(outDirect, w, h, top, bottom, 0); }
    public static int uiRenderInset(ByteBuffer outDirect, int w, int h, int top, int bottom, int uiSlot) {
        return withUiSlot(uiSlot, () -> {
            PerfCounters.layoutRender.incrementAndGet();
            if (!available || outDirect == null || !outDirect.isDirect()) return 0;
            try { return nativeUiRenderInset(outDirect, w, h, top, bottom); } catch (Throwable ignored) { return 0; }
        });
    }
    public static boolean uiBlitSurface(Surface surface, int w, int h, int top, int bottom, int uiSlot) {
        return withUiSlot(uiSlot, () -> {
            PerfCounters.layoutRender.incrementAndGet();
            if (!available || surface == null || !surface.isValid()) return false;
            try { return nativeUiBlitSurface(surface, w, h, top, bottom) != 0; } catch (Throwable ignored) { return false; }
        });
    }
    public static int uiPollAction() { return uiPollAction(0); }
    public static int uiPollAction(int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiPollAction(); } catch (Throwable ignored) { return 0; } });
    }
    public static void uiSetPrefs(int presetIdx, int layoutId, int dockMode) { uiSetPrefs(presetIdx, layoutId, dockMode, 0); }
    public static void uiSetPrefs(int presetIdx, int layoutId, int dockMode, int uiSlot) {
        withUiSlot(uiSlot, () -> { if (available) { try { nativeUiSetPrefs(presetIdx, layoutId, dockMode); } catch (Throwable ignored) {} } return 0; });
    }
    public static int uiGetPref(int slot) { return uiGetPref(slot, 0); }
    public static int uiGetPref(int slot, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiGetPref(slot); } catch (Throwable ignored) { return 0; } });
    }
    public static void uiSetFlags(boolean swap, boolean focus, int dockMask, boolean hc, int customAcc, int embedFlags) { uiSetFlags(swap, focus, dockMask, hc, customAcc, embedFlags, 0); }
    public static void uiSetFlags(boolean swap, boolean focus, int dockMask, boolean hc, int customAcc, int embedFlags, int uiSlot) {
        if (!available) return;
        withUiSlot(uiSlot, () -> { try { nativeUiSetFlags(swap ? 1 : 0, focus ? 1 : 0, dockMask, hc ? 1 : 0, customAcc, embedFlags); } catch (Throwable ignored) {} return 0; });
    }
    public static int uiSetArt(ByteBuffer buf, int w, int h, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available || (buf != null && !buf.isDirect())) return 0; try { return nativeUiSetArt(buf, w, h); } catch (Throwable ignored) { return 0; } });
    }
    public static void uiSetFontScale(float scale) { uiSetFontScale(scale, 0); }
    public static void uiSetFontScale(float scale, int uiSlot) {
        if (!available) return;
        float clamped = Math.max(0.85f, Math.min(1.35f, scale));
        withUiSlot(uiSlot, () -> { try { nativeUiSetFontScale(clamped); } catch (Throwable ignored) {} return 0; });
    }
    public static int uiOpenSettings(int tab) { return uiOpenSettings(tab, 0); }
    public static int uiOpenSettings(int tab, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiOpenSettings(tab); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiOpenTile(int appIdx) { return uiOpenTile(appIdx, 0); }
    public static int uiOpenTile(int appIdx, int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiOpenTile(appIdx); } catch (Throwable ignored) { return 0; } });
    }
    public static int uiOpenTutorial(int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiOpenTutorial(); } catch (Throwable ignored) { return 0; } });
    }
    public static String uiGetSearch() { return uiGetSearch(0); }
    public static String uiGetSearch(int uiSlot) {
        return withUiSlot(uiSlot, () -> { if (!available) return ""; try { String s = fromUtf8(nativeUiGetSearch()); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } });
    }
    public static Float normDeg(float deg) { if (!available) return null; try { return nativeNormDeg(deg); } catch (Throwable ignored) { return null; } }
    public static Float angleDelta(float fromDeg, float toDeg) { if (!available) return null; try { return nativeAngleDelta(fromDeg, toDeg); } catch (Throwable ignored) { return null; } }
    public static Integer cardinalIdx(float deg) { if (!available) return null; try { return nativeCardinalIdx(deg); } catch (Throwable ignored) { return null; } }
    public static final class HeadingStepOut {
        public final Float held;
        public final boolean fromGps;
        public final boolean trusted;
        public HeadingStepOut(Float held, boolean fromGps, boolean trusted) { this.held = held; this.fromGps = fromGps; this.trusted = trusted; }
    }
    public static HeadingStepOut headingStep(Float held, boolean fromGps, boolean trusted, Float bearing, Float speed, Float compass, float enter, float exit, float gain, float jump) {
        if (!available) return null;
        int flags = (held != null ? 1 : 0) | (fromGps ? 2 : 0) | (trusted ? 4 : 0) | (bearing != null ? 8 : 0) | (speed != null ? 16 : 0) | (compass != null ? 32 : 0);
        float[] out = new float[1];
        try {
            int r = nativeHeadingStep(flags, held != null ? held : 0f, bearing != null ? bearing : 0f, speed != null ? speed : 0f, compass != null ? compass : 0f, enter, exit, gain, jump, out);
            return new HeadingStepOut((r & 1) != 0 ? out[0] : null, (r & 2) != 0, (r & 4) != 0);
        } catch (Throwable ignored) { return null; }
    }
    public static Boolean mapEmbedOverlaps(int wPx, int hPx, int dpi) { if (!available) return null; try { return nativeMapEmbedOverlaps(wPx, hPx, dpi) != 0; } catch (Throwable ignored) { return null; } }
    public static Integer mapEmbedDpi(int wPx, int hPx, int deviceDpi) { if (!available) return null; try { return nativeMapEmbedDpi(wPx, hPx, deviceDpi); } catch (Throwable ignored) { return null; } }
    public static Integer phoneTileDpi(int w, int h) { if (!available) return null; try { return nativePhoneTileDpi(w, h); } catch (Throwable ignored) { return null; } }
    public static Integer mapPaneState(boolean hasMap, boolean drawn, boolean onCar, boolean stuck) { if (!available) return null; try { return nativeMapPaneState(hasMap ? 1 : 0, drawn ? 1 : 0, onCar ? 1 : 0, stuck ? 1 : 0); } catch (Throwable ignored) { return null; } }
    public static Integer narrationRoute(boolean carAudio, int[] outputTypes) { if (!available) return null; try { return nativeNarrationRoute(carAudio ? 1 : 0, outputTypes); } catch (Throwable ignored) { return null; } }
    public static Integer narrationVerdict(boolean enabled, boolean phoneUi, boolean carSession, int route, int ringerMode) { if (!available) return null; try { return nativeNarrationVerdict(enabled ? 1 : 0, phoneUi ? 1 : 0, carSession ? 1 : 0, route, ringerMode); } catch (Throwable ignored) { return null; } }
    public static Boolean narrationFocusGranted(int result) { if (!available) return null; try { return nativeNarrationFocusGranted(result) != 0; } catch (Throwable ignored) { return null; } }
    public static Boolean narrationStopOnFocus(int change) { if (!available) return null; try { return nativeNarrationStopOnFocus(change) != 0; } catch (Throwable ignored) { return null; } }
    public static Boolean autoLaunchAllows(int trigger, boolean onCar, boolean onAnyCharger, boolean onChosenBt, boolean hasCarMac, boolean macMatches, int btClass) { if (!available) return null; try { return nativeAutoLaunchAllows(trigger, onCar ? 1 : 0, onAnyCharger ? 1 : 0, onChosenBt ? 1 : 0, hasCarMac ? 1 : 0, macMatches ? 1 : 0, btClass) != 0; } catch (Throwable ignored) { return null; } }
    public static Boolean isCarAccessory(String mfr, String model) { if (!available) return null; if (mfr == null || model == null) return false; try { return nativeIsCarAccessory(utf8(mfr), utf8(model)) != 0; } catch (Throwable ignored) { return null; } }
    public static Integer motionStep(int curState, int movingCnt, int stoppedCnt, boolean gearParked, Float speedMps, Float accMps, int movingSamples, int stoppedSamples, float movingThresh, float maxAcc) {
        if (!available) return null;
        int flags = (gearParked ? 1 : 0) | (speedMps != null ? 2 : 0) | (accMps != null ? 4 : 0);
        try { return nativeMotionStep(curState, movingCnt, stoppedCnt, flags, movingSamples, stoppedSamples, speedMps != null ? speedMps : 0f, accMps != null ? accMps : 0f, movingThresh, maxAcc); } catch (Throwable ignored) { return null; }
    }
    public static Integer classifyApp(String pkg, int sysCat) { if (!available) return null; try { return nativeClassifyApp(utf8(pkg), sysCat); } catch (Throwable ignored) { return null; } }
    public static Double lonToTileX(double lon, int z) { if (!available) return null; try { return nativeLonToTileX(lon, z); } catch (Throwable ignored) { return null; } }
    public static Double latToTileY(double lat, int z) { if (!available) return null; try { return nativeLatToTileY(lat, z); } catch (Throwable ignored) { return null; } }
    public static Double tileXToLon(double x, int z) { if (!available) return null; try { return nativeTileXToLon(x, z); } catch (Throwable ignored) { return null; } }
    public static Double tileYToLat(double y, int z) { if (!available) return null; try { return nativeTileYToLat(y, z); } catch (Throwable ignored) { return null; } }
    public static Integer turnStage(double distM) { if (!available) return null; try { return nativeTurnStage(distM); } catch (Throwable ignored) { return null; } }
    public static Integer turnArrowId(String stepType, String modifier) { if (!available) return null; try { return nativeTurnArrowId(utf8(stepType), utf8(modifier)); } catch (Throwable ignored) { return null; } }
    public static Double pointToSegDistM(double ax, double ay, double bx, double by) { if (!available) return null; try { return nativePointToSegDistM(ax, ay, bx, by); } catch (Throwable ignored) { return null; } }
    public static String sanitizeName(String raw, int maxLen) { if (!available) return null; try { return fromUtf8(nativeSanitizeName(utf8(raw), maxLen)); } catch (Throwable ignored) { return null; } }
    public static Float dialWrap(float d, int n) { if (!available) return null; try { return nativeDialWrap(d, n); } catch (Throwable ignored) { return null; } }
    public static Integer mediaProgressPermille(long posMs, long durMs, long elapsedMs, float speed, boolean playing) { if (!available) return null; try { return nativeMediaProgressPermille(posMs, durMs, elapsedMs, speed, playing ? 1 : 0); } catch (Throwable ignored) { return null; } }
    public static Integer cockpitValidEx(float w, float h, float scale, int layoutId, int dockMode, boolean swap, boolean focus, int dockMask) { if (!available) return null; try { return nativeCockpitValidEx(w, h, scale, layoutId, dockMode, swap ? 1 : 0, focus ? 1 : 0, dockMask); } catch (Throwable ignored) { return null; } }
    public static Integer autoNightMode(int source, Boolean carNight, Float lux, boolean curDark) { if (!available) return null; try { return nativeAutoNightMode(source, Boolean.TRUE.equals(carNight) ? 1 : 0, carNight != null ? 1 : 0, lux != null ? 1 : 0, curDark ? 1 : 0, lux != null ? lux : 0f); } catch (Throwable ignored) { return null; } }
    public static int mediaKeyAction(int keycode) { if (!available) return 0; try { return nativeMediaKeyAction(keycode); } catch (Throwable ignored) { return 0; } }
    public static int mediaPick(int chosen, int count, int playingMask) { if (!available) return -1; try { return nativeMediaPick(chosen, count, playingMask); } catch (Throwable ignored) { return -1; } }
    public static int mediaResolve(int action, boolean playing) { if (!available) return 0; try { return nativeMediaResolve(action, playing ? 1 : 0); } catch (Throwable ignored) { return 0; } }
    public static boolean disconnectPause(int kind, int majorClass) { if (!available) return false; try { return nativeDisconnectPause(kind, majorClass) != 0; } catch (Throwable ignored) { return false; } }
    public static int autoPlayDecide(boolean enabled, boolean hasPkg, boolean playing, int sinceS) { if (!available) return 0; try { return nativeAutoPlayDecide(enabled ? 1 : 0, hasPkg ? 1 : 0, playing ? 1 : 0, sinceS); } catch (Throwable ignored) { return 0; } }
    public static Integer carDpi(int w, int h, int wm, int hm) { if (!available) return null; try { return nativeCarDpi(w, h, wm, hm); } catch (Throwable ignored) { return null; } }
    public static Integer autoMuteAction(boolean connected, boolean speakers, boolean btA2dp, boolean enabled, int curVol, int savedVol) { if (!available) return null; try { return nativeAutoMuteAction(connected ? 1 : 0, speakers ? 1 : 0, btA2dp ? 1 : 0, enabled ? 1 : 0, curVol, savedVol); } catch (Throwable ignored) { return null; } }
    public static byte[] aaFrameEncode(int channel, int flags, byte[] payload) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAaFrameEncode(channel, flags, payload); } catch (Throwable ignored) { return null; } }
    public static Long aaFrameDecodeHdr(byte[] data) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAaFrameDecodeHdr(data); } catch (Throwable ignored) { return null; } }
    public static byte[] aaTouchEncode(int action, float x, float y, int ptrId) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAaTouchEncode(action, x, y, ptrId); } catch (Throwable ignored) { return null; } }
    public static Integer aapFrameFlags(boolean bulk, boolean encrypted, boolean control) { if (!available) return null; try { return nativeAapFrameFlags(bulk ? 1 : 0, encrypted ? 1 : 0, control ? 1 : 0); } catch (Throwable ignored) { return null; } }
    public static Integer aapCappedVersion(int major, int minor) { if (!available) return null; try { return nativeAapCappedVersion(major, minor); } catch (Throwable ignored) { return null; } }
    public static byte[] aapEncodeMsg(int channel, int flags, int msgId, byte[] body) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapEncodeMsg(channel, flags, msgId, body); } catch (Throwable ignored) { return null; } }
    public static Long aapParseHdr(byte[] data, int offset) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapParseHdr(data, offset); } catch (Throwable ignored) { return null; } }
    public static Integer aapMapTouchAction(int act) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapMapTouchAction(act); } catch (Throwable ignored) { return null; } }
    public static Integer aapParseMediaAck(byte[] body) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapParseMediaAck(body); } catch (Throwable ignored) { return null; } }
    public static Integer aapParseFirstVarint1(byte[] body) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapParseFirstVarint1(body); } catch (Throwable ignored) { return null; } }
    public static Integer aapSelectVideoCfg(int[] widths, int[] heights, int[] fps) { if (!available) return null; try { return nativeAapSelectVideoCfg(widths, heights, fps); } catch (Throwable ignored) { return null; } }
    public static byte[] aapBuildChannelOpen(int channelId, int priority) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapBuildChannelOpen(channelId, priority); } catch (Throwable ignored) { return null; } }
    public static byte[] aapBuildSensorStart(int sensorType, int periodMs) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapBuildSensorStart(sensorType, periodMs); } catch (Throwable ignored) { return null; } }
    public static byte[] aapBuildBtPairing(int status, boolean alreadyPaired) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeAapBuildBtPairing(status, alreadyPaired ? 1 : 0); } catch (Throwable ignored) { return null; } }
    public static byte[] waaEncodeFrame(int msgId, byte[] payload) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeWaaEncodeFrame(msgId, payload); } catch (Throwable ignored) { return null; } }
    public static Long waaDecodeHdr(byte[] data) { PerfCounters.aapCodec.incrementAndGet(); if (!available) return null; try { return nativeWaaDecodeHdr(data); } catch (Throwable ignored) { return null; } }
    public static Integer aaSessionNextState(int cur, int ev) { if (!available) return null; try { return nativeAaSessionNextState(cur, ev); } catch (Throwable ignored) { return null; } }
    public static String turnPhrase(String stepType, String modifier, String road) { if (!available) return null; try { return fromUtf8(nativeTurnPhrase(utf8(stepType), utf8(modifier), utf8(road))); } catch (Throwable ignored) { return null; } }
    public static String distText(double meters) { if (!available) return null; try { return fromUtf8(nativeDistText(meters)); } catch (Throwable ignored) { return null; } }
    public static String distSpoken(double meters) { if (!available) return null; try { return fromUtf8(nativeDistSpoken(meters)); } catch (Throwable ignored) { return null; } }
    public static Double polylineDistM(double[] coords, int pointCount, double lat, double lon) {
        if (!available || pointCount <= 0 || coords == null || coords.length < pointCount * 2) return null;
        int[] e6 = new int[pointCount * 2];
        for (int i = 0; i < e6.length; i++) e6[i] = (int) Math.round(coords[i] * 1_000_000.0);
        try { return nativePolylineDistM(e6, pointCount, lat, lon); } catch (Throwable ignored) { return null; }
    }
    public static Boolean isDrmStreamingPkg(String pkg) { if (!available) return null; try { return nativeIsDrmStreamingPkg(utf8(pkg)) != 0; } catch (Throwable ignored) { return null; } }
    public static Integer webAppIdForPkg(String pkg) { if (!available) return null; try { return nativeWebAppIdForPkg(utf8(pkg)); } catch (Throwable ignored) { return null; } }
    public static String cleanChromeUa(String raw) { if (!available) return null; try { return fromUtf8(nativeCleanChromeUa(utf8(raw))); } catch (Throwable ignored) { return null; } }
    public static Boolean settingsQueryMatch(String query, String hay) { if (!available) return null; try { return nativeSettingsQueryMatch(utf8(query), utf8(hay)) != 0; } catch (Throwable ignored) { return null; } }
    public static int mediaPlayFallback(boolean bridged, boolean hasPreferred, boolean hasInstalled) {
        if (!available) return bridged ? 0 : hasPreferred ? 1 : hasInstalled ? 2 : 3;
        try { return nativeMediaPlayFallback(bridged ? 1 : 0, hasPreferred ? 1 : 0, hasInstalled ? 1 : 0); } catch (Throwable ignored) { return 3; }
    }
    public static int tileOpenDecide(boolean isMap, boolean isDrm, boolean hasWeb, boolean isAudio, boolean engineReady, boolean carMode) {
        if (!available) return isMap ? 0 : engineReady ? 1 : (isDrm || isAudio) ? 4 : hasWeb ? 2 : 4;
        try { return nativeTileOpenDecide(isMap ? 1 : 0, isDrm ? 1 : 0, hasWeb ? 1 : 0, isAudio ? 1 : 0, engineReady ? 1 : 0, carMode ? 1 : 0); } catch (Throwable ignored) { return 4; }
    }
    public static int voiceIntentKind(String raw) { if (!available) return 1; try { return nativeVoiceIntentKind(utf8(raw)); } catch (Throwable ignored) { return 1; } }
    public static String voiceIntentQuery(String raw) {
        String fb = raw == null ? "" : raw.trim();
        if (!available) return fb;
        try { String s = fromUtf8(nativeVoiceIntentQuery(utf8(raw))); return s != null ? s : fb; } catch (Throwable ignored) { return fb; }
    }
    public static int otaBannerState(boolean downloading, boolean hasPending, boolean hasNotice, boolean actionable) {
        if (!available) return (downloading || hasPending || hasNotice) ? 2 : actionable ? 1 : 0;
        try { return nativeOtaBannerState(downloading ? 1 : 0, hasPending ? 1 : 0, hasNotice ? 1 : 0, actionable ? 1 : 0); } catch (Throwable ignored) { return 0; }
    }
    public static boolean aapShouldOpenAudioSink(boolean usbAudioArmed) {
        if (!available) return usbAudioArmed;
        try { return nativeAapShouldOpenAudioSink(usbAudioArmed ? 1 : 0) != 0; } catch (Throwable ignored) { return usbAudioArmed; }
    }
    public static int aapAudioFocusReply(boolean usbAudioArmed, int requestedFocus) {
        if (!available) return (!usbAudioArmed || requestedFocus <= 0 || requestedFocus == 4) ? 3 : requestedFocus == 2 ? 2 : requestedFocus == 3 ? 7 : 1;
        try { return nativeAapAudioFocusReply(usbAudioArmed ? 1 : 0, requestedFocus); } catch (Throwable ignored) { return 3; }
    }
    public static boolean isSystemNonMediaPkg(String pkg) {
        String p = pkg == null ? "" : pkg.trim();
        if (p.isEmpty()) return true;
        if (!available) {
            String l = p.toLowerCase();
            return l.contains("bluetooth") || l.contains("telecom") || l.contains("systemui") || p.equals("com.amni.drive") || p.equals("com.amniscient.map");
        }
        try { return nativeIsSystemNonMediaPkg(utf8(p)) != 0; } catch (Throwable ignored) { return false; }
    }
    public static boolean btAudioConnected(int[] outputTypes, int profileMask, boolean legacyFlags) {
        if (!available) {
            if (profileMask != 0 || legacyFlags) return true;
            if (outputTypes != null) for (int t : outputTypes) if (t == 7 || t == 8 || t == 26 || t == 27 || t == 30) return true;
            return false;
        }
        try { return nativeBtAudioConnected(outputTypes, profileMask, legacyFlags ? 1 : 0) != 0; } catch (Throwable ignored) { return profileMask != 0 || legacyFlags; }
    }
    public static boolean disconnectPauseBt(int kind, int majorClass, boolean btAudioActive, boolean usbAudioStreaming) {
        if (!available) return kind == 1 || (kind == 3 && majorClass == 1024) || ((kind == 2 || kind == 4) && (!btAudioActive || usbAudioStreaming));
        try { return nativeDisconnectPauseBt(kind, majorClass, btAudioActive ? 1 : 0, usbAudioStreaming ? 1 : 0) != 0; } catch (Throwable ignored) { return false; }
    }
    public static int virtualDisplayFlagTier(int sdk, int tier) {
        if (!available) {
            if (tier == 0) return sdk >= 37 ? 32203 : sdk >= 34 ? 64971 : sdk >= 33 ? 15819 : 459;
            if (tier == 1) return sdk >= 34 ? 64971 : sdk >= 33 ? 11723 : 459;
            if (tier == 2) return sdk >= 33 ? 11723 : 8651;
            return tier == 3 ? 8651 : tier == 4 ? 331 : tier == 5 ? 11 : -1;
        }
        try { return nativeVirtualDisplayFlagTier(sdk, tier); } catch (Throwable ignored) { return -1; }
    }
    public static boolean angelVersionUsable(int version, int minCompat) {
        if (!available) return version >= minCompat && minCompat > 0;
        try { return nativeAngelVersionUsable(version, minCompat) != 0; } catch (Throwable ignored) { return version >= minCompat && minCompat > 0; }
    }
    public static int windowRecovery(boolean attached, boolean busy, int tasks, boolean tried) {
        return available ? nativeWindowRecovery(attached ? 1 : 0, busy ? 1 : 0, tasks, tried ? 1 : 0) : 0;
    }
    public static int slotDisplayId(int remote, int localDisplay) {
        if (!available) return remote >= 0 ? remote : localDisplay >= 0 ? localDisplay : -1;
        try { return nativeSlotDisplayId(remote, localDisplay); } catch (Throwable ignored) { return remote >= 0 ? remote : localDisplay >= 0 ? localDisplay : -1; }
    }
    public static int embedMaskForSlots(boolean mapReady, boolean mediaReady) {
        if (!available) return (mapReady ? 1 : 0) | (mediaReady ? 2 : 0);
        try { return nativeEmbedMaskForSlots(mapReady ? 1 : 0, mediaReady ? 1 : 0); } catch (Throwable ignored) { return (mapReady ? 1 : 0) | (mediaReady ? 2 : 0); }
    }
    public static float clampTouchCoord(float pos, float origin, float span, int targetPx) {
        if (!available) return targetPx <= 1 ? 0f : Math.max(0f, Math.min(targetPx - 1f, span > 1f ? (pos - origin) * targetPx / span : pos - origin));
        try { return nativeClampTouchCoord(pos, origin, span, targetPx); } catch (Throwable ignored) { return 0f; }
    }
    public static synchronized int storeOpen(int slot, String path, String legacyPb) {
        if (!available) return 0;
        try { return nativeStoreOpen(slot, utf8(path), utf8(legacyPb)); } catch (Throwable ignored) { return 0; }
    }
    public static synchronized String storeGet(int slot, String key) {
        if (!available || key == null) return null;
        try { return fromUtf8(nativeStoreGet(slot, utf8(key))); } catch (Throwable ignored) { return null; }
    }
    public static synchronized boolean storeSet(int slot, String key, String val, boolean persist) {
        if (!available || key == null) return false;
        try { return nativeStoreSet(slot, utf8(key), utf8(val), persist ? 1 : 0) != 0; } catch (Throwable ignored) { return false; }
    }
    public static synchronized boolean storeRemove(int slot, String key, boolean persist) {
        if (!available || key == null) return false;
        try { return nativeStoreRemove(slot, utf8(key), persist ? 1 : 0) != 0; } catch (Throwable ignored) { return false; }
    }
    public static synchronized int storeImportPb(int slot, byte[] pb) {
        if (!available || pb == null) return 0;
        try { return nativeStoreImportPb(slot, pb); } catch (Throwable ignored) { return 0; }
    }
    public static String sha256Hex(byte[] data) { if (!available) return null; try { return fromUtf8(nativeSha256Hex(data)); } catch (Throwable ignored) { return null; } }
    public static String parseOtaRelease(String raw) { if (!available) return null; try { return fromUtf8(nativeParseOtaRelease(utf8(raw))); } catch (Throwable ignored) { return null; } }
    public static String parseOtaCatalog(String raw) { if (!available) return null; try { return fromUtf8(nativeParseOtaCatalog(utf8(raw))); } catch (Throwable ignored) { return null; } }
    public static int[] parseWeather(String raw) { if (!available) return null; try { return nativeParseWeather(utf8(raw)); } catch (Throwable ignored) { return null; } }
    public static byte[] httpBuildResp(int code, String ctype, byte[] body) { if (!available) return null; try { return nativeHttpBuildResp(code, utf8(ctype), body); } catch (Throwable ignored) { return null; } }
    public static String tileUrl(int basemap, int z, int x, int y) { if (!available) return null; try { return fromUtf8(nativeTileUrl(basemap, z, x, y)); } catch (Throwable ignored) { return null; } }
    public static String tileCacheName(int basemap, int z, int x, int y) { if (!available) return null; try { return fromUtf8(nativeTileCacheName(basemap, z, x, y)); } catch (Throwable ignored) { return null; } }
    public static int pemCount(String pem) { if (!available) return 0; try { return nativePemCount(utf8(pem)); } catch (Throwable ignored) { return 0; } }
    public static byte[] pemDecodeAt(String pem, int idx) { if (!available) return null; try { return nativePemDecodeAt(utf8(pem), idx); } catch (Throwable ignored) { return null; } }
    public static String aapxParseDiscovery(byte[] body) { if (!available) return null; try { return fromUtf8(nativeAapxParseDiscovery(body)); } catch (Throwable ignored) { return null; } }
    public static int[] aapxParseSensor(byte[] body) { if (!available) return null; try { return nativeAapxParseSensor(body); } catch (Throwable ignored) { return null; } }
    public static int[] aapxParseTouch(byte[] body) { if (!available) return null; try { return nativeAapxParseTouch(body); } catch (Throwable ignored) { return null; } }
    public static int[] aapxParseKeys(byte[] body) { if (!available) return null; try { return nativeAapxParseKeys(body); } catch (Throwable ignored) { return null; } }
    public static int[] aapxParseRels(byte[] body) { if (!available) return null; try { return nativeAapxParseRels(body); } catch (Throwable ignored) { return null; } }
    public static int[] aapxParseMediaCfg(byte[] body) { if (!available) return null; try { return nativeAapxParseMediaCfg(body); } catch (Throwable ignored) { return null; } }
    public static byte[] aapxWaaEncodeStart(String ip, int port, int status, boolean incStatus) { if (!available) return null; try { return nativeAapxWaaEncodeStart(utf8(ip), port, status, incStatus ? 1 : 0); } catch (Throwable ignored) { return null; } }
    public static byte[] aapxWaaEncodeVer(int maj, int minV, int status) { if (!available) return null; try { return nativeAapxWaaEncodeVer(maj, minV, status); } catch (Throwable ignored) { return null; } }
    public static String aapxWaaParseStart(byte[] body) { if (!available) return null; try { return fromUtf8(nativeAapxWaaParseStart(body)); } catch (Throwable ignored) { return null; } }
    public static String aapxWaaParseInfo(byte[] body) { if (!available) return null; try { return fromUtf8(nativeAapxWaaParseInfo(body)); } catch (Throwable ignored) { return null; } }
    public static int aapxWaaParseVer(byte[] body) { if (!available) return (1 << 16) | 7; try { return nativeAapxWaaParseVer(body); } catch (Throwable ignored) { return (1 << 16) | 7; } }
    public static boolean aapxHasAudible(byte[] pcm, int len) { if (!available) return false; try { return nativeAapxHasAudible(pcm, len) != 0; } catch (Throwable ignored) { return false; } }
    public static int kbdSetStyle(int presetIdx, int customAcc, boolean hc, float fontScale) { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdSetStyle(presetIdx, customAcc, hc ? 1 : 0, fontScale); } catch (Throwable ignored) { return 0; } } }
    public static int kbdReset(int mode, String initial, String hint) { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdReset(mode, latin1(initial), latin1(hint)); } catch (Throwable ignored) { return 0; } } }
    public static int kbdSetText(String text) { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdSetText(latin1(text)); } catch (Throwable ignored) { return 0; } } }
    public static String kbdGetText() { synchronized (renderLock) { if (!available) return ""; try { String s = fromUtf8(nativeKbdGetText()); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } } }
    public static String kbdGetChunk() { synchronized (renderLock) { if (!available) return ""; try { String s = fromUtf8(nativeKbdGetChunk()); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } } }
    public static int kbdPollEvent() { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdPollEvent(); } catch (Throwable ignored) { return 0; } } }
    public static int kbdBackspace() { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdBackspace(); } catch (Throwable ignored) { return 0; } } }
    public static int kbdRender(ByteBuffer outDirect, int w, int h) { synchronized (renderLock) { if (!available || outDirect == null || !outDirect.isDirect()) return 0; try { return nativeKbdRender(outDirect, w, h); } catch (Throwable ignored) { return 0; } } }
    public static int kbdTouch(int action, float x, float y) { synchronized (renderLock) { if (!available) return 0; try { return nativeKbdTouch(action, x, y); } catch (Throwable ignored) { return 0; } } }
    public static boolean kbdPressedIsBksp() { synchronized (renderLock) { if (!available) return false; try { return nativeKbdPressedIsBksp() != 0; } catch (Throwable ignored) { return false; } } }
    public static int uiOpenPhone(int tab, int uiSlot) { return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiOpenPhone(tab); } catch (Throwable ignored) { return 0; } }); }
    public static int uiSetCall(int state, boolean muted, boolean speaker, int secs, int uiSlot) { return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetCall(state, muted ? 1 : 0, speaker ? 1 : 0, secs); } catch (Throwable ignored) { return 0; } }); }
    public static int uiSetVoice(boolean active, int uiSlot) { return withUiSlot(uiSlot, () -> { if (!available) return 0; try { return nativeUiSetVoice(active ? 1 : 0); } catch (Throwable ignored) { return 0; } }); }
    public static String uiGetDial(int uiSlot) { return withUiSlot(uiSlot, () -> { if (!available) return ""; try { String s = fromUtf8(nativeUiGetDial()); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } }); }
    public static String phoneDigits(String raw) { if (!available || raw == null) return ""; try { String s = fromUtf8(nativePhoneDigits(utf8(raw))); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } }
    public static String phoneFormat(String raw) { if (!available || raw == null) return ""; try { String s = fromUtf8(nativePhoneFormat(utf8(raw))); return s == null ? "" : s; } catch (Throwable ignored) { return ""; } }
    public static int contactScore(String query, String name) { if (!available || query == null || name == null) return 0; try { return nativeContactScore(utf8(query), utf8(name)); } catch (Throwable ignored) { return 0; } }
    public static boolean momentumFixGate(double curLat, double curLon, double curSpd, double curBrg, double rawLat, double rawLon, double rawSpd, double rawAcc, double dtS, double imuMps2, boolean hasImu, int spikeStreak, double[] outD, int[] outI) {
        if (!available || outD == null || outD.length < 3 || outI == null || outI.length < 2) {
            if (outD != null && outD.length >= 3) { outD[0] = rawLat; outD[1] = rawLon; outD[2] = Math.max(0.0, rawSpd); }
            if (outI != null && outI.length >= 2) { outI[0] = 1; outI[1] = 1000; }
            return false;
        }
        try { return nativeMomentumFixGate(curLat, curLon, curSpd, curBrg, 0.0, 0.0, 0, rawLat, rawLon, rawSpd, rawAcc, dtS, imuMps2, hasImu ? 1 : 0, 0.0, spikeStreak, outD, outI) != 0; } catch (Throwable ignored) { return false; }
    }
}
