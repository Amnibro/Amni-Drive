package com.amni.drive.wire;
import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
public final class AudioCaptureGrantActivity extends Activity {
    private static final int REQ_MIC = 4101;
    private static final int REQ_PROJ = 4102;
    public static void launch(Context ctx) {
        ctx.startActivity(new Intent(ctx, AudioCaptureGrantActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) { finish(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, REQ_MIC);
        else requestProjection();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) requestProjection();
        else finish();
    }
    @SuppressWarnings("deprecation")
    private void requestProjection() {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJ);
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PROJ && resultCode == RESULT_OK && data != null) {
            Intent svc = new Intent(this, AudioCaptureService.class).setAction(AudioCaptureService.ACTION_START).putExtra(AudioCaptureService.EXTRA_CODE, resultCode).putExtra(AudioCaptureService.EXTRA_DATA, data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
            else startService(svc);
        }
        finish();
    }
}
