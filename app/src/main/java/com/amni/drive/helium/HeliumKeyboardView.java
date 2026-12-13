package com.amni.drive.helium;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
public final class HeliumKeyboardView extends View {
    public final Consumer<String> onChunk, onText, onGo;
    public final Runnable onBack, onClear, onVoice, onClose;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ByteBuffer pixelBuf;
    private Bitmap frameBmp;
    private int renderW = 0, renderH = 0;
    private boolean repeatArmed = false;
    private final Runnable repeatBksp = new Runnable() {
        @Override public void run() {
            if (!repeatArmed || getVisibility() != VISIBLE || !HeliumCore.kbdPressedIsBksp()) { repeatArmed = false; return; }
            HeliumCore.kbdBackspace();
            drainEvents();
            redrawNow();
            main.postDelayed(this, 75L);
        }
    };
    public HeliumKeyboardView(Context context, Consumer<String> onChunk, Consumer<String> onText, Runnable onBack, Runnable onClear, Consumer<String> onGo, Runnable onVoice, Runnable onClose) {
        super(context);
        this.onChunk = onChunk; this.onText = onText; this.onBack = onBack; this.onClear = onClear;
        this.onGo = onGo; this.onVoice = onVoice; this.onClose = onClose;
        setClickable(true); setFocusable(true); setVisibility(GONE);
    }
    public void syncStyle(int presetIdx, int customAcc, boolean highContrast, float fontScale) {
        HeliumCore.kbdSetStyle(presetIdx, customAcc, highContrast, fontScale);
        if (getVisibility() == VISIBLE) redrawNow();
    }
    public void open(int mode, String initial, String hint, int presetIdx, int customAcc, boolean highContrast, float fontScale) {
        HeliumCore.kbdSetStyle(presetIdx, customAcc, highContrast, fontScale);
        HeliumCore.kbdReset(mode, initial != null ? initial : "", hint != null ? hint : "Type or tap VOICE...");
        setVisibility(VISIBLE);
        bringToFront();
        redrawNow();
    }
    public void close() {
        repeatArmed = false;
        main.removeCallbacks(repeatBksp);
        setVisibility(GONE);
    }
    public boolean isOpen() { return getVisibility() == VISIBLE; }
    public String currentText() { return HeliumCore.kbdGetText(); }
    public int targetHeightPx(int parentH) {
        float d = getResources().getDisplayMetrics().density;
        int want = Math.round(295f * d);
        int cap = parentH > 0 ? Math.round(parentH * 0.45f) : want;
        return Math.max(Math.round(215f * d), Math.min(want, cap));
    }
    private void ensureBuffers(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (w != renderW || h != renderH || pixelBuf == null || frameBmp == null) {
            renderW = w; renderH = h;
            pixelBuf = ByteBuffer.allocateDirect(w * h * 4);
            if (frameBmp != null) frameBmp.recycle();
            frameBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        }
    }
    private void redrawNow() {
        if (renderW > 0 && renderH > 0 && pixelBuf != null && frameBmp != null) {
            if (HeliumCore.kbdRender(pixelBuf, renderW, renderH) >= renderW * renderH * 4) {
                pixelBuf.rewind();
                frameBmp.copyPixelsFromBuffer(pixelBuf);
            }
        }
        invalidate();
    }
    private void drainEvents() {
        int ev = HeliumCore.kbdPollEvent();
        if (ev == 0) return;
        String txt = HeliumCore.kbdGetText();
        if (ev == 1 || ev == 8) {
            String ch = HeliumCore.kbdGetChunk();
            if (onChunk != null && !ch.isEmpty()) onChunk.accept(ch);
            if (onText != null) onText.accept(txt);
        } else if (ev == 2) {
            if (onBack != null) onBack.run();
            if (onText != null) onText.accept(txt);
        } else if (ev == 3) {
            if (onClear != null) onClear.run();
            if (onText != null) onText.accept("");
        } else if (ev == 4) {
            if (onGo != null) onGo.accept(txt);
        } else if (ev == 5) {
            if (onVoice != null) onVoice.run();
        } else if (ev == 7) {
            if (onClose != null) onClose.run();
        }
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        ensureBuffers(w, h);
        redrawNow();
    }
    @Override protected void onDraw(Canvas canvas) {
        if (frameBmp == null && getWidth() > 0 && getHeight() > 0) {
            ensureBuffers(getWidth(), getHeight());
            if (pixelBuf != null && frameBmp != null && HeliumCore.kbdRender(pixelBuf, renderW, renderH) >= renderW * renderH * 4) {
                pixelBuf.rewind();
                frameBmp.copyPixelsFromBuffer(pixelBuf);
            }
        }
        if (frameBmp != null && !frameBmp.isRecycled()) canvas.drawBitmap(frameBmp, 0f, 0f, null);
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0) return false;
        int m = event.getActionMasked();
        int act = m == MotionEvent.ACTION_DOWN ? 0 : m == MotionEvent.ACTION_MOVE ? 1 : m == MotionEvent.ACTION_UP ? 2 : m == MotionEvent.ACTION_CANCEL ? 3 : -1;
        if (act < 0) return true;
        HeliumCore.kbdTouch(act, event.getX(), event.getY());
        if (act == 0 && HeliumCore.kbdPressedIsBksp()) {
            repeatArmed = true;
            main.removeCallbacks(repeatBksp);
            main.postDelayed(repeatBksp, 380L);
        } else if (act == 2 || act == 3 || !HeliumCore.kbdPressedIsBksp()) {
            repeatArmed = false;
            main.removeCallbacks(repeatBksp);
        }
        drainEvents();
        redrawNow();
        return true;
    }
    public void destroy() {
        close();
        if (frameBmp != null) { frameBmp.recycle(); frameBmp = null; }
        pixelBuf = null;
    }
}
