package com.amni.drive.debug;
import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import com.amni.drive.wire.AmniProjectionEngine;
public final class CarPreviewActivity extends Activity {
    private AmniProjectionEngine engine;
    private int lastW = -1, lastH = -1;
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SurfaceView sv = new SurfaceView(this);
        sv.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) {}
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                if (width == lastW && height == lastH) return;
                lastW = width; lastH = height;
                if (engine != null) engine.stop();
                AmniProjectionEngine e = new AmniProjectionEngine(CarPreviewActivity.this, width, height, 160, 30, getIntent().getIntExtra("wm", 0), getIntent().getIntExtra("hm", 0), holder.getSurface());
                engine = e;
                new Thread(e::start, "car-preview").start();
            }
            @Override public void surfaceDestroyed(SurfaceHolder holder) { if (engine != null) { engine.stop(); engine = null; } lastW = -1; lastH = -1; }
        });
        sv.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                if (engine != null) engine.injectTouch(e.getX(0), e.getY(0), a, e.getDownTime(), e.getEventTime());
            }
            return true;
        });
        setContentView(sv);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        if (kc == KeyEvent.KEYCODE_VOLUME_UP || kc == KeyEvent.KEYCODE_VOLUME_DOWN || engine == null) return super.dispatchKeyEvent(event);
        engine.dispatchKey(kc, event.getAction() == KeyEvent.ACTION_DOWN);
        return true;
    }
}
