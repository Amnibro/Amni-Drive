package com.amni.drive.launcher;
import com.amni.drive.gate.AppCategory;
import com.amni.drive.helium.HeliumCore;
public final class AppClassifier {
    public static AppCategory classify(String packageName, int systemCategory) {
        Integer ord = HeliumCore.classifyApp(packageName, systemCategory);
        AppCategory[] vals = AppCategory.values();
        return ord != null && ord >= 0 && ord < vals.length ? vals[ord] : AppCategory.SAFE;
    }
}
