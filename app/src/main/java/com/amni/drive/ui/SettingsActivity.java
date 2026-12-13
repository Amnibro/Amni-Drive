package com.amni.drive.ui;
import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.DriveController;
import com.amni.drive.helium.HeliumDashFrame;
import com.amni.drive.helium.HeliumSettings;
public final class SettingsActivity extends Activity {
    public static final String EXTRA_TAB = "tab";
    private HeliumDashFrame frame;
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        AmniDriveApp app = (AmniDriveApp) getApplication();
        int tab = HeliumSettings.tabIndexFor(getIntent().getStringExtra(EXTRA_TAB));
        HeliumDashFrame f = new HeliumDashFrame(this, new DriveController(this, app.configStore), false, false, tab);
        frame = f;
        setContentView(f);
        f.startHost();
    }
    @Override protected void onDestroy() {
        if (frame != null) frame.destroyHost();
        frame = null;
        super.onDestroy();
    }
}
