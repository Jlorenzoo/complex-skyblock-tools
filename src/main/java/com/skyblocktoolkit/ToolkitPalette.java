package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import static com.skyblocktoolkit.ToolkitAppearance.color;

/** Menu colors are independent from the HUD's semantic money/XP colors. */
public record ToolkitPalette(boolean lightMode, int panel, int sidebar, int surface, int hover, int text, int muted,
        int accent, int accentSurface, int accentTrack, int onAccent, int border, int track,
        int divider, int scrim, int shadow, int error, int moneyText, int xpText) {
    public static final ToolkitPalette DARK = new ToolkitPalette(false,
        0xFF111318, 0xFF0C0E13, 0xFF191C24, 0xFF212530, 0xFFECEFF4, 0xFF969EB0,
        0xFFFF5C78, 0xFF2B121B, 0xFFE32549, 0xFFFFFFFF, 0xFF232834, 0xFF2A2F3D,
        0xFF1C202A, 0x4405070B, 0x55000000, 0xFFFF6B81, 0xFF67C982, 0xFFA39FF0);
    public static final ToolkitPalette LIGHT = new ToolkitPalette(true,
        0xFFF7F8FB, 0xFFF1F3F8, 0xFFFFFFFF, 0xFFECEFF6, 0xFF14171F, 0xFF50586B,
        0xFFBE183B, 0xFFFCEBEF, 0xFFD81E42, 0xFFFFFFFF, 0xFFDFE4EE, 0xFFC2C8D6,
        0xFFE6EAF2, 0x260B0E16, 0x22070B14, 0xFFB01938, 0xFF1A6E3E, 0xFF5B45B0);
    public int menuShade() { return 0xBA090C14; }
    public int menuGlass() { return (panel & 0xFFFFFF) | (lightMode ? 0xD8000000 : 0x98000000); }
    public int glassEdge() { return lightMode ? 0x66FFFFFF : 0x22FFFFFF; }
    public int hubPanel() { return (panel & 0xFFFFFF) | (lightMode ? 0xEA000000 : 0xCC000000); }
    public int hubSidebar() { return (sidebar & 0xFFFFFF) | (lightMode ? 0xF0000000 : 0xD8000000); }
    public int hubSurface() { return lightMode ? 0xD8FFFFFF : 0x12FFFFFF; }
    public int hubHover() { return lightMode ? 0xF5FFFFFF : 0x1EFFFFFF; }
    public int glassBorder() { return lightMode ? 0x2214171F : 0x18FFFFFF; }
    public int glassSheen() { return lightMode ? 0x80FFFFFF : 0x14FFFFFF; }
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
    public int recessed(){return lightMode?0xFFEDF0F6:0xFF151820;}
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
