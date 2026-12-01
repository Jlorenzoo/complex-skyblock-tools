package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import static com.skyblocktoolkit.ToolkitAppearance.color;

/** Menu colors are independent from the HUD's semantic money/XP colors. */
public record ToolkitPalette(boolean lightMode, int panel, int sidebar, int surface, int hover, int text, int muted,
        int accent, int accentSurface, int accentTrack, int onAccent, int border, int track,
        int divider, int scrim, int shadow, int error, int moneyText, int xpText) {
    public static final ToolkitPalette DARK = new ToolkitPalette(false,
        0xFF111318, 0xFF0A0B0E, 0xFF181B22, 0xFF222630, 0xFFF4F5F7, 0xFFA2A9B8,
        0xFFFF526E, 0xFF2D121A, 0xFFE5254A, 0xFFFFFFFF, 0xFF282C37, 0xFF2C303B,
        0xFF232732, 0x52040508, 0x66000000, 0xFFFF6B81, 0xFF67C982, 0xFF9D9AEB);
    public static final ToolkitPalette LIGHT = new ToolkitPalette(true,
        0xFFFAFAFC, 0xFFF1F2F6, 0xFFE8E9F0, 0xFFDDDFE8, 0xFF1E212B, 0xFF555D6D,
        0xFFAE1939, 0xFFF6E9ED, 0xFFD51F43, 0xFFFFFFFF, 0xFFC9CEDB, 0xFFB5BBC8,
        0xFFD8DCE6, 0x280B0E16, 0x2A070B14, 0xFFA61C3A, 0xFF237142, 0xFF6550B5);
    /** Artwork crimson is structural; text accents use contrast-adjusted shades. */
    public int brand(){return 0xFFE5254A;}
    public int motif(){return lightMode?0xFFEAD8DE:0xFF3A1622;}
    public int carbon(){return lightMode?0xFFE5E6EB:0xFF14161C;}
    public int facetLight(){return lightMode?0xFFD47990:0xFF9D344E;}
    public int facetDark(){return lightMode?0xFFE9B7C4:0xFF542133;}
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
