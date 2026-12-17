package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import static com.skyblocktoolkit.ToolkitAppearance.color;

/** Menu colors are independent from the HUD's semantic money/XP colors. */
public record ToolkitPalette(boolean lightMode, int panel, int sidebar, int surface, int hover, int text, int muted,
        int accent, int accentSurface, int accentTrack, int onAccent, int border, int track,
        int divider, int scrim, int shadow, int error, int moneyText, int xpText) {
    public static final ToolkitPalette DARK = new ToolkitPalette(false,
        0xFF101218, 0xFF0C0D12, 0xFF181A22, 0xFF222632, 0xFFF7F8FC, 0xFFACB3C5,
        0xFFFF5C78, 0xFF2B121B, 0xFFE32549, 0xFFFFFFFF, 0xFF222632, 0xFF2A2F3D,
        0xFF191C25, 0x62050609, 0x55000000, 0xFFFF6B81, 0xFF67C982, 0xFFA39FF0);
    public static final ToolkitPalette LIGHT = new ToolkitPalette(true,
        0xFFF3F5FA, 0xFFFAFBFD, 0xFFFFFFFF, 0xFFEAEEF6, 0xFF14171F, 0xFF50586B,
        0xFFBE183B, 0xFFFCEBEF, 0xFFD81E42, 0xFFFFFFFF, 0xFFE2E6EF, 0xFFC2C8D6,
        0xFFE8ECF4, 0x300B0E16, 0x22070B14, 0xFFB01938, 0xFF1A6E3E, 0xFF5B45B0);
    public int menuShade() { return 0xA3090D1A; }
    public int menuGlass() { return (panel & 0xFFFFFF) | (lightMode ? 0xE2000000 : 0xCC000000); }
    public int glassEdge() { return lightMode ? 0x88FFFFFF : 0x24FFFFFF; }
    // The text side of the island panorama stays dark in both themes.
    public int islandSky() { return 0xFF131637; }
    public int islandText() { return 0xFFFFFFFF; }
    public int islandMuted() { return 0xFFCFD2F2; }
    public int islandHighlight() { return 0xFF8DECB0; }
    public int gold() { return lightMode ? 0xFF8E5408 : 0xFFF9C667; }
    public int water() { return lightMode ? 0xFF006986 : 0xFF68CFF4; }

    /** Artwork crimson is structural. Text accents use contrast-adjusted shades. */
    public int brand(){return 0xFFE5254A;}
    public int motif(){return lightMode?0xFFEAD8DE:0xFF3A1622;}
    public int carbon(){return lightMode?0xFFE5E6EB:0xFF14161C;}
    public int facetLight(){return lightMode?0xFFD47990:0xFF9D344E;}
    public int facetDark(){return lightMode?0xFFE9B7C4:0xFF542133;}
    public int elevatedBorder(){return lightMode?0xFFE4A6B4:0xFF5A2031;}
    public int sheen(){return lightMode?0xB0FFFFFF:0x10FFFFFF;}
    public int recessed(){return lightMode?0xFFE8ECF4:0xFF0C0E13;}
    public static ToolkitPalette of(boolean light) { return light ? LIGHT : DARK; }

    static ToolkitPalette overrides(ToolkitPalette base, JsonObject values) {
        if (values.isEmpty()) return base;
        return new ToolkitPalette(base.lightMode,
                color(values, "panel", base.panel), color(values, "sidebar", base.sidebar),
                color(values, "surface", base.surface), color(values, "hover", base.hover),
                color(values, "text", base.text), color(values, "muted", base.muted),
                color(values, "accent", base.accent), color(values, "accentSurface", base.accentSurface),
                color(values, "accentTrack", base.accentTrack), color(values, "onAccent", base.onAccent),
                color(values, "border", base.border), color(values, "track", base.track),
                color(values, "divider", base.divider), color(values, "scrim", base.scrim),
                color(values, "shadow", base.shadow), color(values, "error", base.error),
                color(values, "moneyText", base.moneyText), color(values, "xpText", base.xpText));
    }
}
