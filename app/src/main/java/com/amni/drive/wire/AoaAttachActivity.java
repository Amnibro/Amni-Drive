package com.amni.drive.wire;
import android.app.Activity;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
public final class AoaAttachActivity extends Activity {
    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UsbAccessory acc = Build.VERSION.SDK_INT >= 33 ? getIntent().getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory.class) : getIntent().getParcelableExtra(UsbManager.EXTRA_ACCESSORY);
        Log.i(AoaProbeService.TAG, "AoaAttachActivity projecting=" + CarLink.isProjecting() + " accessory=" + acc);
        AaSessionWatchService.tick(this);
        AoaProbeService.onAttach(this, acc);
        finish();
    }
}
