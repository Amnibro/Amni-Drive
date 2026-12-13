package com.amni.drive.ui;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.amni.drive.Bg;
import com.amni.drive.MainActivity;
import com.amni.drive.diag.CrashReporter;
import java.io.File;
public final class CrashReportActivity extends Activity {
    public static final String EXTRA_PATH = "report_path";
    public static final String EXTRA_CRASH = "is_crash";
    private File reportFile;
    public static void openBugReporter(Context ctx) {
        try { ctx.getApplicationContext().startActivity(new Intent(ctx.getApplicationContext(), CrashReportActivity.class).putExtra(EXTRA_CRASH, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {}
    }
    private int dp(int v) { return Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    private GradientDrawable boxBg(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        boolean isCrash = getIntent().getBooleanExtra(EXTRA_CRASH, false);
        String existingPath = getIntent().getStringExtra(EXTRA_PATH);
        AmniPalette p = AmniPalette.paletteFor(AmniPreset.AMNI_DARK, null, false, 1, 1.0f, false, false);
        if (existingPath != null) { File ef = new File(existingPath); if (ef.exists()) reportFile = ef; }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        inner.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText(isCrash ? "AMNI-DRIVE CRASH CAPTURED" : "REPORT BUG - SCRUBBED LOG");
        title.setTextColor(isCrash ? p.gold : p.acc);
        title.setTypeface(Typeface.MONOSPACE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setPadding(0, 0, 0, dp(8));
        TextView info = new TextView(this);
        info.setText("Personal data (GPS, addresses, searches, emails, MACs, SSIDs, tokens) is stripped before saving or sending to " + CrashReporter.SUPPORT_EMAIL + ".");
        info.setTextColor(p.soft);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        info.setPadding(0, 0, 0, dp(10));
        TextView status = new TextView(this);
        status.setTextColor(p.acc);
        status.setTypeface(Typeface.MONOSPACE);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        status.setPadding(0, 0, 0, dp(8));
        EditText note = new EditText(this);
        note.setHint("Optional: what happened?");
        note.setHintTextColor(p.dim);
        note.setTextColor(p.ink);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        note.setMinLines(3);
        note.setGravity(Gravity.TOP | Gravity.START);
        note.setBackground(boxBg(p.panel2, p.line));
        int np = dp(10);
        note.setPadding(np, np, np, np);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, dp(10));
        TextView sendBtn = new TextView(this);
        sendBtn.setText("SEND TO " + CrashReporter.SUPPORT_EMAIL.toUpperCase());
        sendBtn.setTextColor(p.onAcc);
        sendBtn.setTypeface(Typeface.MONOSPACE);
        sendBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setBackground(boxBg(p.acc, p.acc));
        sendBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        sendBtn.setEnabled(false);
        TextView closeBtn = new TextView(this);
        closeBtn.setText(isCrash ? "REOPEN" : "CLOSE");
        closeBtn.setTextColor(isCrash ? p.acc : p.soft);
        closeBtn.setTypeface(Typeface.MONOSPACE);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(boxBg(p.panel2, isCrash ? p.acc : p.line));
        closeBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        closeBtn.setOnClickListener(v -> {
            if (isCrash) {
                CrashReporter.dismissUnsent(getApplicationContext());
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            }
            finish();
        });
        btnRow.addView(sendBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.setMarginStart(dp(8));
        btnRow.addView(closeBtn, clp);
        TextView preview = new TextView(this);
        preview.setText("Collecting and scrubbing session logs...");
        preview.setTextColor(p.soft);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        preview.setBackground(boxBg(p.panel, p.line));
        preview.setPadding(np, np, np, np);
        inner.addView(title); inner.addView(info); inner.addView(status);
        inner.addView(note, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        inner.addView(btnRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        inner.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(inner);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            } else {
                v.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(), ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            }
            return ins;
        });
        setContentView(root);
        sendBtn.setOnClickListener(v -> {
            sendBtn.setEnabled(false);
            String raw = note.getText() != null ? note.getText().toString() : "";
            String txt = raw.length() > 700 ? raw.substring(0, 700) : raw;
            Bg.io(() -> {
                File f = (!isCrash && !txt.trim().isEmpty()) ? CrashReporter.captureReport(getApplicationContext(), "BUG_REPORT", txt, null, null) : (reportFile != null ? reportFile : CrashReporter.captureReport(getApplicationContext(), "BUG_REPORT", txt, null, null));
                CrashReporter.uploadGatewaySummary(CrashReporter.buildGatewaySummary(isCrash ? "CRASH" : "BUG", null, f, txt));
                Bg.ui(() -> { CrashReporter.emailReport(this, f, isCrash, txt); finish(); });
            });
        });
        Bg.io(() -> {
            File f = reportFile != null ? reportFile : CrashReporter.captureReport(getApplicationContext(), isCrash ? "CRASH" : "BUG_REPORT", "", null, null);
            reportFile = f;
            String txt = CrashReporter.readFileText(f, 9000);
            Bg.ui(() -> { preview.setText(txt); sendBtn.setEnabled(true); });
            if (isCrash && !CrashReporter.isUploaded(getApplicationContext(), f)) {
                boolean ok = CrashReporter.uploadGatewaySummary(CrashReporter.buildGatewaySummary("CRASH", null, f, ""));
                if (ok) { CrashReporter.markUploaded(getApplicationContext(), f); Bg.ui(() -> status.setText("Scrubbed summary uploaded automatically.")); }
            } else if (isCrash) {
                Bg.ui(() -> status.setText("Scrubbed summary already uploaded."));
            }
        });
    }
}
