package com.amni.drive;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.amni.drive.helium.HeliumDashFrame;
import com.amni.drive.link.LinkDiscovery;
import com.amni.drive.link.LinkHost;
import com.amni.drive.link.LinkProto;
import com.amni.drive.link.LinkReceiver;
import com.amni.drive.ui.AmniPalette;
import com.amni.drive.ui.AmniPreset;
import java.util.HashSet;
public final class LinkActivity extends Activity {
    public static final String EXTRA_ROLE = "role";
    public static final String ROLE_PICK = "pick";
    public static final String ROLE_HOST = "host";
    public static final String ROLE_RECV = "recv";
    private LinkHost host;
    private LinkReceiver receiver;
    private LinkDiscovery discovery;
    private HeliumDashFrame dashFrame;
    private Bitmap lastFrame;
    private volatile boolean huMode = false;
    private int dp(int v) { return Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    private GradientDrawable boxBg(int fill, int stroke, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(r)); g.setColor(fill); g.setStroke(dp(1), stroke);
        return g;
    }
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        String role = getIntent() != null && getIntent().getStringExtra(EXTRA_ROLE) != null ? getIntent().getStringExtra(EXTRA_ROLE) : ROLE_PICK;
        AmniDriveApp app = (AmniDriveApp) getApplication();
        discovery = new LinkDiscovery(this);
        if (!ROLE_PICK.equals(role)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            Bg.io(() -> {
                try { huMode = app.configStore.current().huFullscreen; } catch (Throwable ignored) { huMode = true; }
                if (huMode) runOnUiThread(this::applyImmersive);
            });
        }
        if (ROLE_HOST.equals(role)) showHost(app);
        else if (ROLE_RECV.equals(role)) showRecv();
        else showPick();
    }
    @SuppressWarnings("deprecation")
    private void applyInsets(View v) {
        v.setOnApplyWindowInsetsListener((view, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(s.left, s.top, s.right, s.bottom);
            } else view.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(), ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            return ins;
        });
    }
    private void showPick() {
        AmniPalette p = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(p.bg);
        int pad = dp(22); col.setPadding(pad, pad, pad, pad); col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView h = new TextView(this);
        h.setText("AMNI LINK"); h.setTextColor(p.acc); h.setTypeface(Typeface.MONOSPACE); h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f);
        col.addView(h);
        TextView sub = new TextView(this);
        sub.setText("Stream full Helium Amni-Drive UI over Wi-Fi (port " + LinkProto.PORT + ")");
        sub.setTextColor(p.soft); sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); sub.setPadding(0, dp(7), 0, dp(18));
        col.addView(sub);
        addPickCard(col, p, "PHONE HOST", "Run Amni-Drive here and stream it to your Android head unit over Wi-Fi.", ROLE_HOST);
        addPickCard(col, p, "HEAD-UNIT RECEIVER", "Install on the dash Android unit. Discovers your phone and displays full-screen.", ROLE_RECV);
        TextView back = new TextView(this);
        back.setText("BACK"); back.setTextColor(p.acc); back.setTypeface(Typeface.MONOSPACE); back.setPadding(dp(15), dp(14), dp(15), dp(14));
        back.setOnClickListener(v -> finish());
        col.addView(back);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(p.bg); scroll.addView(col);
        applyInsets(scroll);
        setContentView(scroll);
    }
    private void addPickCard(LinearLayout col, AmniPalette p, String title, String body, String role) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setBackground(boxBg(p.panel2, p.line, 14));
        int pad = dp(15); c.setPadding(pad, pad, pad, pad);
        c.setOnClickListener(v -> startActivity(new Intent(this, LinkActivity.class).putExtra(EXTRA_ROLE, role)));
        TextView t = new TextView(this);
        t.setText(title); t.setTextColor(p.acc); t.setTypeface(Typeface.MONOSPACE); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        TextView b = new TextView(this);
        b.setText(body); b.setTextColor(p.soft); b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); b.setPadding(0, dp(4), 0, 0);
        c.addView(t); c.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        col.addView(c, lp);
    }
    private void showHost(AmniDriveApp app) {
        AmniPalette p = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(p.bg);
        TextView statusView = new TextView(this);
        statusView.setText("HOST - starting"); statusView.setTextColor(p.soft); statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); statusView.setSingleLine(true);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL); bar.setBackgroundColor(p.panel); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView lbl = new TextView(this);
        lbl.setText("AMNI LINK HOST  "); lbl.setTextColor(p.acc); lbl.setTypeface(Typeface.MONOSPACE); lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        TextView exit = new TextView(this);
        exit.setText("EXIT"); exit.setTextColor(p.acc); exit.setTypeface(Typeface.MONOSPACE); exit.setPadding(dp(10), dp(7), dp(10), dp(7));
        exit.setOnClickListener(v -> finish());
        bar.addView(lbl);
        bar.addView(statusView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(exit);
        HeliumDashFrame frame = new HeliumDashFrame(this, new DriveController(this, app.configStore), false, false, -1);
        dashFrame = frame;
        root.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(frame, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        applyInsets(root);
        setContentView(root);
        frame.startHost();
        app.tracker.acquire(this);
        LinkHost h = new LinkHost();
        h.status = s -> runOnUiThread(() -> statusView.setText(s));
        h.onClient = ok -> runOnUiThread(() -> statusView.setText(Boolean.TRUE.equals(ok) ? "LIVE" : "WAITING"));
        h.start(() -> getWindow().getDecorView().findViewById(android.R.id.content));
        host = h;
        if (discovery != null) discovery.advertise(s -> runOnUiThread(() -> statusView.setText(s)));
    }
    private void showRecv() {
        AmniPalette p = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null);
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        LinearLayout picker = new LinearLayout(this);
        picker.setOrientation(LinearLayout.VERTICAL); picker.setBackgroundColor(p.bg);
        int pad = dp(18); picker.setPadding(pad, pad, pad, pad);
        TextView statusView = new TextView(this);
        statusView.setText("RECV - searching"); statusView.setTextColor(p.soft); statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); statusView.setPadding(0, dp(4), 0, dp(10));
        LinearLayout peerList = new LinearLayout(this); peerList.setOrientation(LinearLayout.VERTICAL);
        EditText ipInput = new EditText(this);
        ipInput.setHint("IP of phone"); ipInput.setHintTextColor(p.dim); ipInput.setTextColor(p.ink);
        ipInput.setSingleLine(true); ipInput.setBackground(boxBg(p.panel2, p.line, 10)); ipInput.setPadding(dp(10), dp(10), dp(10), dp(10));
        FrameLayout liveLayer = new FrameLayout(this); liveLayer.setVisibility(View.GONE); liveLayer.setBackgroundColor(Color.BLACK);
        ImageView img = new ImageView(this); img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView liveStatus = new TextView(this);
        liveStatus.setText("LIVE"); liveStatus.setTextColor(p.acc); liveStatus.setTypeface(Typeface.MONOSPACE);
        liveStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); liveStatus.setBackgroundColor(0x88000000); liveStatus.setPadding(dp(8), dp(7), dp(8), dp(7));
        TextView liveExit = new TextView(this);
        liveExit.setText("EXIT"); liveExit.setTextColor(p.acc); liveExit.setTypeface(Typeface.MONOSPACE);
        liveExit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); liveExit.setBackgroundColor(0x88000000); liveExit.setPadding(dp(10), dp(7), dp(10), dp(7));
        liveExit.setOnClickListener(v -> finish());
        liveLayer.addView(img, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams stLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        stLp.setMargins(dp(8), dp(8), 0, 0);
        liveLayer.addView(liveStatus, stLp);
        FrameLayout.LayoutParams exLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        exLp.setMargins(0, dp(8), dp(8), 0);
        liveLayer.addView(liveExit, exLp);
        img.setOnTouchListener((v, ev) -> {
            float w = Math.max(1, v.getWidth()), h = Math.max(1, v.getHeight());
            int m = ev.getActionMasked();
            int act = m == MotionEvent.ACTION_DOWN ? LinkProto.TOUCH_DOWN : m == MotionEvent.ACTION_MOVE ? LinkProto.TOUCH_MOVE
                : (m == MotionEvent.ACTION_UP || m == MotionEvent.ACTION_POINTER_UP) ? LinkProto.TOUCH_UP : LinkProto.TOUCH_CANCEL;
            if (receiver != null) receiver.sendTouch(act, Math.max(0f, Math.min(1f, ev.getX() / w)), Math.max(0f, Math.min(1f, ev.getY() / h)));
            return true;
        });
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView connBtn = new TextView(this);
        connBtn.setText("CONNECT"); connBtn.setTextColor(p.onAcc); connBtn.setTypeface(Typeface.MONOSPACE);
        connBtn.setBackground(boxBg(p.acc, p.acc, 10)); connBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        connBtn.setOnClickListener(v -> {
            String ip = ipInput.getText() != null ? ipInput.getText().toString().trim() : "";
            if (!ip.isEmpty()) connectRecv(ip, LinkProto.PORT, statusView, liveStatus, img, liveLayer, picker);
        });
        row.addView(ipInput, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.setMarginStart(dp(8));
        row.addView(connBtn, btnLp);
        TextView title = new TextView(this);
        title.setText("AMNI LINK RECEIVER"); title.setTextColor(p.acc); title.setTypeface(Typeface.MONOSPACE); title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        picker.addView(title);
        picker.addView(statusView);
        ScrollView peerScroll = new ScrollView(this); peerScroll.addView(peerList);
        picker.addView(peerScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10); rowLp.bottomMargin = dp(10);
        picker.addView(row, rowLp);
        TextView back = new TextView(this);
        back.setText("BACK"); back.setTextColor(p.acc); back.setTypeface(Typeface.MONOSPACE); back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setOnClickListener(v -> finish());
        picker.addView(back);
        applyInsets(picker);
        root.addView(picker, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(liveLayer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        HashSet<String> seen = new HashSet<>();
        if (discovery != null) {
            discovery.browse(peer -> runOnUiThread(() -> {
                if (seen.add(peer.host)) {
                    TextView tv = new TextView(this);
                    tv.setText(peer.name + "  (" + peer.host + ":" + peer.port + ")");
                    tv.setTextColor(p.ink); tv.setTypeface(Typeface.MONOSPACE);
                    tv.setBackground(boxBg(p.panel2, p.line, 10)); tv.setPadding(dp(12), dp(12), dp(12), dp(12));
                    tv.setOnClickListener(v -> connectRecv(peer.host, peer.port, statusView, liveStatus, img, liveLayer, picker));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.bottomMargin = dp(8);
                    peerList.addView(tv, lp);
                }
            }), s -> runOnUiThread(() -> statusView.setText(s)));
        }
    }
    private void connectRecv(String ip, int port, TextView statusView, TextView liveStatus, ImageView img, View liveLayer, View picker) {
        if (receiver != null) receiver.stop();
        LinkReceiver nr = new LinkReceiver();
        nr.status = s -> runOnUiThread(() -> { statusView.setText(s); liveStatus.setText("LIVE " + s); });
        nr.onFrame = bmp -> runOnUiThread(() -> { Bitmap old = lastFrame; lastFrame = bmp; img.setImageBitmap(bmp); if (old != null) old.recycle(); });
        nr.connected = ok -> runOnUiThread(() -> { boolean c = Boolean.TRUE.equals(ok); liveLayer.setVisibility(c ? View.VISIBLE : View.GONE); picker.setVisibility(c ? View.GONE : View.VISIBLE); });
        nr.connect(ip, port);
        receiver = nr;
    }
    @SuppressWarnings("deprecation")
    private void applyImmersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) { c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(WindowInsets.Type.systemBars()); }
        } else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if (hasFocus && huMode) applyImmersive(); }
    @Override protected void onDestroy() {
        if (getApplication() instanceof AmniDriveApp) ((AmniDriveApp) getApplication()).tracker.release(this);
        if (dashFrame != null) { dashFrame.destroyHost(); dashFrame = null; }
        if (host != null) host.stop();
        if (receiver != null) receiver.stop();
        if (discovery != null) discovery.stop();
        if (lastFrame != null) { lastFrame.recycle(); lastFrame = null; }
        super.onDestroy();
    }
}
