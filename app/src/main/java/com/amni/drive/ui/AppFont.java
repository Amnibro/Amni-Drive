package com.amni.drive.ui;
import android.content.Context;
import android.graphics.Typeface;
import com.amni.drive.R;
import java.util.concurrent.ConcurrentHashMap;
public enum AppFont {
    ATKINSON_BOLD("Atkinson Bold", "fonts/AtkinsonHyperlegible-Bold.ttf", 0, false),
    ATKINSON("Atkinson Clean", "fonts/AtkinsonHyperlegible-Regular.ttf", 0, false),
    ARCHIVO_BOLD("Archivo Bold", null, R.font.archivo_bold, false),
    ARCHIVO("Archivo Clean", null, R.font.archivo_regular, false),
    SOURCE_SERIF("Source Serif", null, R.font.source_serif_semibold, false),
    JETBRAINS_MONO("JetBrains Mono", "fonts/JetBrainsMono-Bold.ttf", 0, false),
    SYSTEM("System Sans", null, 0, true);
    public final String label;
    public final String assetPath;
    public final int fontRes;
    public final boolean systemFallback;
    private static final ConcurrentHashMap<AppFont, Typeface> tfCache = new ConcurrentHashMap<>();
    AppFont(String label, String assetPath, int fontRes, boolean systemFallback) {
        this.label = label; this.assetPath = assetPath; this.fontRes = fontRes; this.systemFallback = systemFallback;
    }
    public static Typeface typefaceFor(Context ctx, AppFont font) {
        return tfCache.computeIfAbsent(font, f -> {
            try {
                if (f.assetPath != null) return Typeface.createFromAsset(ctx.getAssets(), f.assetPath);
                if (f.fontRes != 0) {
                    Typeface tf = ctx.getResources().getFont(f.fontRes);
                    return tf != null ? tf : Typeface.DEFAULT_BOLD;
                }
                return Typeface.SANS_SERIF;
            } catch (Throwable ignored) {
                return Typeface.DEFAULT_BOLD;
            }
        });
    }
}
