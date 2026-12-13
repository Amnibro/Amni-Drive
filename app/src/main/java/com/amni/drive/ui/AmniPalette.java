package com.amni.drive.ui;
import android.graphics.Color;
import com.amni.drive.helium.HeliumCore;
public final class AmniPalette {
    public final int bg, panel, panel2, line, line2, acc, ink, soft, dim, gold, err, onAcc, ok;
    public final boolean isLight, highContrast, largeTargets, reduceMotion;
    public final float cornerRadiusDp, fontScale;
    public AmniPalette(int bg, int panel, int panel2, int line, int line2, int acc, int ink, int soft, int dim, int gold, int err, boolean isLight, boolean highContrast, float cornerRadiusDp, float fontScale, boolean largeTargets, boolean reduceMotion, int onAcc, int ok) {
        this.bg = bg; this.panel = panel; this.panel2 = panel2; this.line = line; this.line2 = line2;
        this.acc = acc; this.ink = ink; this.soft = soft; this.dim = dim; this.gold = gold; this.err = err;
        this.isLight = isLight; this.highContrast = highContrast; this.cornerRadiusDp = cornerRadiusDp;
        this.fontScale = fontScale; this.largeTargets = largeTargets; this.reduceMotion = reduceMotion;
        this.onAcc = onAcc; this.ok = ok;
    }
    private static int mixArgb(int a, int b, float t) {
        float u = Math.max(0f, Math.min(1f, t));
        int r = Math.max(0, Math.min(255, (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * u)));
        int g = Math.max(0, Math.min(255, (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * u)));
        int bl = Math.max(0, Math.min(255, (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u)));
        return Color.argb(255, r, g, bl);
    }
    public static AmniPalette paletteFor(AmniPreset preset, Long accentOverride) { return paletteFor(preset, accentOverride, false, 1, 1.0f, false, false); }
    public static AmniPalette paletteFor(AmniPreset preset, Long accentOverride, boolean highContrast) { return paletteFor(preset, accentOverride, highContrast, 1, 1.0f, false, false); }
    public static AmniPalette paletteFor(AmniPreset preset, Long accentOverride, boolean highContrast, int cornerStyle, float fontScale, boolean largeTargets, boolean reduceMotion) {
        float radius = cornerStyle == 0 ? 6f : cornerStyle == 2 ? 24f : 16f;
        boolean hcOn = highContrast || preset == AmniPreset.HIGH_CONTRAST;
        int[] h = HeliumCore.palette(preset.ordinal(), accentOverride != null ? accentOverride.intValue() : 0, hcOn);
        if (h != null) return new AmniPalette(h[0], h[1], h[2], h[3], h[4], h[5], h[6], h[7], h[8], h[9], h[10], h[12] == 1, hcOn, radius, fontScale, largeTargets, reduceMotion, h[13], h[11]);
        int bg = (int) preset.bgHex;
        int acc = (int) (accentOverride != null ? accentOverride.longValue() : preset.accent);
        return preset.light
            ? new AmniPalette(hcOn ? Color.WHITE : bg, hcOn ? Color.WHITE : mixArgb(Color.WHITE, acc, 0.04f), hcOn ? 0xFFF0F0F0 : mixArgb(bg, acc, 0.07f), hcOn ? 0xFF111111 : mixArgb(bg, Color.BLACK, 0.22f), hcOn ? Color.BLACK : mixArgb(bg, Color.BLACK, 0.36f), acc, 0xFF0A0D12, 0xFF232934, 0xFF424B5A, 0xFFA67600, 0xFFC62D42, true, hcOn, radius, fontScale, largeTargets, reduceMotion, Color.WHITE, 0xFF0B7A4B)
            : new AmniPalette(hcOn ? Color.BLACK : bg, hcOn ? 0xFF0A0A0A : mixArgb(bg, acc, 0.06f), hcOn ? 0xFF141414 : mixArgb(bg, acc, 0.11f), hcOn ? 0xCCFFFFFF : mixArgb(bg, acc, 0.28f), hcOn ? Color.WHITE : mixArgb(bg, acc, 0.42f), acc, Color.WHITE, 0xFFDCE3EE, 0xFFAAB6C8, 0xFFFFD166, 0xFFFF5C70, false, hcOn, radius, fontScale, largeTargets, reduceMotion, 0xFF05070A, 0xFF2CE8A0);
    }
}
