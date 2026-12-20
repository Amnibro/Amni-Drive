package com.amni.drive.ui;
public enum AmniPreset {
    AMNI_DARK("Amni", 0xFF0E131BL, 0xFFC89B4EL, false),
    AMNI_LIGHT("Amni Light", 0xFFF4F1EAL, 0xFF8A6318L, true),
    HAVEN("Haven", 0xFF191B28L, 0xFF7C5CFCL, false),
    AMNI_HAVEN("Amni Haven", 0xFF0A0A0AL, 0xFF7C5CFCL, false),
    AMNI_AI("Amni AI", 0xFF0A0A0AL, 0xFFFFB74DL, false),
    AMNI_CALC("Amni Calc", 0xFF0A0A0AL, 0xFFFF6B35L, false),
    CORE("Core", 0xFF0A0A0AL, 0xFFEF5350L, false),
    CRYPT("Crypt", 0xFF0A0A0AL, 0xFF2979FFL, false),
    EXPLORE("Explore", 0xFF0A0A0AL, 0xFF00B4FFL, false),
    HIGH_CONTRAST("High Contrast", 0xFF000000L, 0xFFFFFF00L, false),
    OLED("OLED Black", 0xFF000000L, 0xFF00E5FFL, false),
    NIGHT_RED("Night Red", 0xFF0A0000L, 0xFFFF3B30L, false),
    NIGHT_AMBER("Night Amber", 0xFF0A0700L, 0xFFFFA000L, false),
    ABYSS("Abyss", 0xFF040810L, 0xFF1A5AFFL, false),
    BLOODBORNE("Bloodborne", 0xFF0A0000L, 0xFFCC0020L, false),
    BRAID("Braid", 0xFF0B0D12L, 0xFF00FF9DL, false),
    BRAID_LIGHT("Braid Light", 0xFFF7F7F8L, 0xFF00875AL, true),
    CHAPEL("Chapel", 0xFF0E0C18L, 0xFF8A5CF0L, false),
    CRT("CRT", 0xFF080808L, 0xFFFFB000L, false),
    CYBERPUNK("Cyberpunk", 0xFF0A0A12L, 0xFFFF2D6FL, false),
    DARKSOULS("Dark Souls", 0xFF0C0A08L, 0xFFC8A84EL, false),
    DISCORD("Discord", 0xFF313338L, 0xFF5865F2L, false),
    DRACULA("Dracula", 0xFF1A1B26L, 0xFFBD93F9L, false),
    ELDENRING("Elden Ring", 0xFF08080EL, 0xFFD4A832L, false),
    FALLOUT("Fallout", 0xFF0A0E08L, 0xFF14FE17L, false),
    FFX("FFX", 0xFF080E1AL, 0xFF40A8E0L, false),
    GOSPEL("Gospel", 0xFFF5F0E8L, 0xFF8B2032L, true),
    HALO("Halo", 0xFF0D1A0DL, 0xFFD4A020L, false),
    HOLO("Holo", 0xFF000000L, 0xFF33B5E5L, false),
    ICE("Ice", 0xFF0A1520L, 0xFF00D4FFL, false),
    LOTR("LOTR", 0xFF1A1510L, 0xFFD4A844L, false),
    MATRIX("Matrix", 0xFF0A0A0AL, 0xFF00FF41L, false),
    MIDNIGHTPURPLE("Midnight", 0xFF0D0A1AL, 0xFF8A5CF6L, false),
    MINECRAFT("Minecraft", 0xFF1A1A1AL, 0xFF55BB55L, false),
    NORD("Nord", 0xFF2E3440L, 0xFF88C0D0L, false),
    SCRIPTURE("Scripture", 0xFF1A1610L, 0xFFC8A84CL, false),
    TRON("Tron", 0xFF0C141FL, 0xFF6FECFFL, false),
    WIN95("Win95", 0xFFBFBFBFL, 0xFF000080L, true),
    ZELDA("Zelda", 0xFF0A120AL, 0xFF44BB44L, false);
    public final String label;
    public final long bgHex;
    public final long accent;
    public final boolean light;
    AmniPreset(String label, long bgHex, long accent, boolean light) {
        this.label = label;
        this.bgHex = bgHex;
        this.accent = accent;
        this.light = light;
    }
}
