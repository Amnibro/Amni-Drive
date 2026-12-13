package com.amni.drive.ui;
import java.util.List;
public final class UiTheme {
    public final AmniPreset preset;
    public final Long accent;
    public final boolean weatherBg;
    public final int tileScale;
    public final int basemap;
    public final TileLayout tileLayout;
    public final AppLauncherShape appShape;
    public final AppFont appFont;
    public final float fontScale;
    public final boolean highContrast;
    public final boolean largeTargets;
    public final boolean reduceMotion;
    public final int cornerStyle;
    public final List<DashWidget> widgets;
    public final int widgetWidthMode;
    public final boolean widgetCompact;
    public final int dockPosition;
    public final float mapSplitRatio;
    public final float widgetRatio;
    public final boolean swapMapMedia;
    public final float carUiScale;
    public final int nightModeSource;
    public final boolean focusMode;
    public final int dockMask;
    public final AmniPreset dayPreset;
    public final AmniPreset nightPreset;
    public UiTheme() {
        this(AmniPreset.AMNI_DARK, null, true, 1, -1, TileLayout.MAP_FOCUS, AppLauncherShape.AUTO, AppFont.ATKINSON_BOLD, 1.0f, false, false, false, 1, DashWidget.DEFAULTS, 1, true, 0, 0.54f, 0.24f, false, 1.0f, NightModeSource.CAR, false, DockButtons.DEFAULT_MASK, AmniPreset.AMNI_LIGHT, AmniPreset.AMNI_DARK);
    }
    public UiTheme(AmniPreset preset, Long accent, boolean weatherBg, int tileScale, int basemap, TileLayout tileLayout, AppLauncherShape appShape, AppFont appFont, float fontScale, boolean highContrast, boolean largeTargets, boolean reduceMotion, int cornerStyle, List<DashWidget> widgets, int widgetWidthMode, boolean widgetCompact, int dockPosition, float mapSplitRatio, float widgetRatio, boolean swapMapMedia, float carUiScale, int nightModeSource, boolean focusMode, int dockMask, AmniPreset dayPreset, AmniPreset nightPreset) {
        this.preset = preset; this.accent = accent; this.weatherBg = weatherBg; this.tileScale = tileScale;
        this.basemap = basemap; this.tileLayout = tileLayout; this.appShape = appShape; this.appFont = appFont;
        this.fontScale = fontScale; this.highContrast = highContrast; this.largeTargets = largeTargets;
        this.reduceMotion = reduceMotion; this.cornerStyle = cornerStyle; this.widgets = widgets;
        this.widgetWidthMode = widgetWidthMode; this.widgetCompact = widgetCompact; this.dockPosition = dockPosition;
        this.mapSplitRatio = mapSplitRatio; this.widgetRatio = widgetRatio; this.swapMapMedia = swapMapMedia;
        this.carUiScale = carUiScale; this.nightModeSource = nightModeSource; this.focusMode = focusMode;
        this.dockMask = dockMask; this.dayPreset = dayPreset; this.nightPreset = nightPreset;
    }
    public UiTheme withTileLayout(TileLayout next) {
        return new UiTheme(preset, accent, weatherBg, tileScale, basemap, next, appShape, appFont, fontScale, highContrast, largeTargets, reduceMotion, cornerStyle, widgets, widgetWidthMode, widgetCompact, dockPosition, mapSplitRatio, widgetRatio, swapMapMedia, carUiScale, nightModeSource, focusMode, dockMask, dayPreset, nightPreset);
    }
}
