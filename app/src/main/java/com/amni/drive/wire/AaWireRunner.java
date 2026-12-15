package com.amni.drive.wire;
import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
public final class AaWireRunner {
    public static final class SessionSummary {
        public final boolean aapOk, tlsOk, postOk;
        public final int rxFrames;
        public final String notes;
        public SessionSummary(boolean aapOk, boolean tlsOk, boolean postOk, int rxFrames, String notes) {
            this.aapOk = aapOk; this.tlsOk = tlsOk; this.postOk = postOk; this.rxFrames = rxFrames; this.notes = notes;
        }
    }
    public static SessionSummary runSession(Context ctx, AaByteIo io, String label, Consumer<String> onStatus, Consumer<String> log) {
        boolean aapOk = false, tlsOk = false, postOk = false, repliedVersion = false;
        int rxFrames = 0;
        String notes = "";
        ByteArrayOutputStream seed = new ByteArrayOutputStream();
        List<byte[]> sslSeed = Collections.emptyList();
        long t0 = System.currentTimeMillis();
        while (io.isAlive() && System.currentTimeMillis() - t0 < 1_200L) {
            byte[] chunk = io.waitDrain(80);
            if (chunk.length == 0) continue;
            seed.write(chunk, 0, chunk.length);
            List<AaAapVersion.Parsed> frames = AaAapVersion.scanFrames(seed.toByteArray(), log, label + "-A");
            for (AaAapVersion.Parsed f : frames) {
                if (f.msgId == AaAapVersion.MSG_VERSION_REQUEST && !repliedVersion) {
                    int maj = f.payload.length >= 2 ? (((f.payload[0] & 0xFF) << 8) | (f.payload[1] & 0xFF)) : 1;
                    int min = f.payload.length >= 4 ? (((f.payload[2] & 0xFF) << 8) | (f.payload[3] & 0xFF)) : 1;
                    int[] cap = AaAapVersion.cappedVersionReply(maj, min);
                    byte[] rsp = AaAapVersion.versionResponse(cap[0], cap[1], AaAapVersion.STATUS_OK);
                    try { io.write(rsp); } catch (Exception ignored) {}
                    repliedVersion = true; aapOk = true;
                    log.accept(label + " TX VersionResponse hu=" + maj + "." + min + " reply=" + cap[0] + "." + cap[1] + " " + rsp.length + "B");
                    seed.reset();
                    break;
                }
            }
            List<byte[]> ssl = AaAapVersion.sslBodiesOf(frames);
            if (!ssl.isEmpty()) { sslSeed = ssl; if (repliedVersion) break; }
            if (repliedVersion && System.currentTimeMillis() - t0 > 900L) break;
        }
        onStatus.accept(label + " · AAP version");
        try {
            if (repliedVersion) {
                if (sslSeed.isEmpty()) {
                    ByteArrayOutputStream wait = new ByteArrayOutputStream();
                    long tw = System.currentTimeMillis();
                    while (io.isAlive() && System.currentTimeMillis() - tw < 2_500L) {
                        byte[] c = io.waitDrain(80);
                        if (c.length > 0) wait.write(c, 0, c.length);
                        sslSeed = AaAapVersion.sslBodiesOf(AaAapVersion.scanFrames(wait.toByteArray(), log, label + "-AAP"));
                        if (!sslSeed.isEmpty()) break;
                    }
                }
                aapOk = true;
            } else {
                AaAapVersion.NegotiateResult neg = AaAapVersion.negotiateBulk(io, log, 12_000L, seed.toByteArray());
                aapOk = neg.ok;
                if (sslSeed.isEmpty()) sslSeed = neg.sslBodies;
            }
        } catch (Exception e) { log.accept(label + " AAP negotiate error: " + e.getMessage()); }
        onStatus.accept(label + " · TLS");
        AoaSslSession ssl = null;
        try {
            ssl = AoaSslSession.fromBulk(ctx, io, log);
            tlsOk = ssl.handshakeFramedBulk(io, 12_000L, sslSeed);
            log.accept(label + " TLS ok=" + tlsOk + " aap=" + aapOk);
        } catch (Exception e) { log.accept(label + " TLS error: " + e.getMessage()); }
        if (tlsOk && ssl != null) {
            onStatus.accept(label + " · Amni-Drive Live");
            try {
                AaPostTls.Result post = AaPostTls.runLiveSession(io, ssl, log, Long.MAX_VALUE, spec -> {
                    AmniProjectionEngine eng = new AmniProjectionEngine(ctx.getApplicationContext(), spec.width, spec.height, spec.dpi, spec.fps, spec.widthMargin, spec.heightMargin, null);
                    eng.onLog = s -> log.accept(label + " proj " + s);
                    ProjectionHostService.active = eng;
                    return eng;
                });
                postOk = post.discovery || post.rxFrames > 0;
                rxFrames = post.rxFrames;
                notes = post.notes;
                ProjectionHostService.active = null;
                log.accept(label + " session end discovery=" + post.discovery + " videoCh=" + post.videoChannel + " rx=" + rxFrames + " notes=" + notes);
            } catch (Exception e) {
                ProjectionHostService.active = null;
                log.accept(label + " post-TLS error: " + e.getMessage());
            }
        }
        return new SessionSummary(aapOk, tlsOk, postOk, rxFrames, notes);
    }
}
