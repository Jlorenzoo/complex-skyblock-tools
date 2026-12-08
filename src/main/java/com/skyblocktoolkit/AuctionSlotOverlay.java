package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.lwjgl.glfw.GLFW;

/**
 * Renders Auction House / Bid Wars market price markers and seasonal item tier badges
 * on container slots, and identifies AH/BW menus so Chest Haul stays out of the way.
 */
public final class AuctionSlotOverlay {
    // Full-strength hues, but only a tiny corner glyph — visibility comes from shape, not border area.
    public static final int COLOR_BELOW_AVG = 0xFF34D36A; // Emerald green: good deal (below avg)
    public static final int COLOR_NEAR_AVG  = 0xFFF5C542; // Warm amber: near / at avg
    public static final int COLOR_ABOVE_AVG = 0xFFE5394F; // Crimson red: overpriced (above avg)
    public static final int MIN_NEUTRAL_RANGE = 5;
    public static final int MAX_NEUTRAL_RANGE = 50;
    public static final int DEFAULT_NEUTRAL_RANGE = 20;

    private static final Pattern SECTION_CODES = Pattern.compile("§.");
    private static final Pattern MARKET_DELTA = Pattern.compile(
            "(?i)\\bmarket\\s*:.*?(?:([▲▼+-])\\s*)?(\\d+(?:\\.\\d+)?)%\\s*(above|below|over|under|at)?");
    private static final Pattern MARKET_AT_AVG = Pattern.compile(
            "(?i)\\bmarket\\s*:.*\\b(?:at|exact|=)\\s*avg\\b");
    private static final Pattern TRAILING_ROMAN = Pattern.compile(
            "(?:^|\\s)(X|IX|VIII|VII|VI|V|IV|III|II|I)\\s*$");

    private static final Set<String> VANILLA_ENCHANT_PREFIXES = Set.of(
            "efficiency", "unbreaking", "fortune", "silk touch", "mending",
            "protection", "blast protection", "fire protection", "projectile protection",
            "feather falling", "thorns", "respiration", "aqua affinity", "depth strider",
            "frost walker", "soul speed", "swift sneak", "sharpness", "smite",
            "bane of arthropods", "knockback", "fire aspect", "looting", "sweeping edge",
            "power", "punch", "flame", "infinity", "lure", "luck of the sea",
            "impaling", "riptide", "loyalty", "channeling", "multishot", "piercing",
            "quick charge", "density", "breach", "wind burst", "curse of"
    );

    private record SlotInfo(Integer marketDeltaPercent, String seasonalTier) {}

    private static final WeakHashMap<ItemLore, SlotInfo> LORE_CACHE = new WeakHashMap<>();

    private AuctionSlotOverlay() {}

    /** True for Auction House (/ah) and Bid Wars (/bw) container screens. */
    public static boolean isAuctionOrBidWars(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) return false;
        String title = stripFormatting(rawTitle).trim().toLowerCase(Locale.ROOT);
        return title.contains("auction house") || title.contains("bid wars");
    }

    public static int clampNeutralRange(int range) {
        return Math.clamp(range, MIN_NEUTRAL_RANGE, MAX_NEUTRAL_RANGE);
    }

    /**
     * Parses a market comparison delta percentage from item lore lines.
     * Example: "◆ Market: $6.54M/ea avg (7d, 23 sales) ▲ 53% above avg" -> +53.
     * Returns null if no market comparison line is present.
     */
    public static Integer parseMarketDeltaPercent(List<String> loreLines) {
        if (loreLines == null || loreLines.isEmpty()) return null;
        for (String raw : loreLines) {
            if (raw == null || raw.isEmpty()) continue;
            String line = stripFormatting(raw);
            if (!line.toLowerCase(Locale.ROOT).contains("market")) continue;
            Matcher m = MARKET_DELTA.matcher(line);
            if (m.find()) {
                String signSym = m.group(1);
                double num = Double.parseDouble(m.group(2));
                String dir = m.group(3) == null ? "" : m.group(3).toLowerCase(Locale.ROOT);
                int rounded = (int) Math.round(num);
                if (rounded == 0) return 0;
                if ("below".equals(dir) || "under".equals(dir) || "▼".equals(signSym) || "-".equals(signSym)) {
                    return -rounded;
                }
                if ("above".equals(dir) || "over".equals(dir) || "▲".equals(signSym) || "+".equals(signSym)) {
                    return rounded;
                }
                if ("at".equals(dir)) return 0;
                return rounded;
            }
            if (MARKET_AT_AVG.matcher(line).find()) return 0;
        }
        return null;
    }

    /** Returns Green (below avg), Yellow (within ±neutralRange%), or Red (above avg). */
    public static int priceOutlineColor(int deltaPercent, int neutralRangePercent) {
        int range = clampNeutralRange(neutralRangePercent);
        if (deltaPercent > range) return COLOR_ABOVE_AVG;
        if (deltaPercent < -range) return COLOR_BELOW_AVG;
        return COLOR_NEAR_AVG;
    }

    /**
     * Extracts the seasonal tier Roman numeral (e.g. "II") from the first seasonal
     * ability/set-bonus lore line directly under the item name, or null if not seasonal.
     */
    public static String parseSeasonalTier(String itemName, List<String> loreLines) {
        if (loreLines == null || loreLines.isEmpty()) return null;

        boolean markedSeasonal = false;
        String firstNonBlank = null;
        for (String raw : loreLines) {
            if (raw == null) continue;
            String cleaned = stripFormatting(raw).trim();
            if (cleaned.isEmpty()) continue;
            if (firstNonBlank == null) firstNonBlank = cleaned;
            String lower = cleaned.toLowerCase(Locale.ROOT);
            if (lower.contains("crate exclusive")
                    || lower.contains("exclusive")
                    || lower.contains("seasonal sets")
                    || lower.contains("seasonal crate")
                    || lower.contains("seasonal item")) {
                markedSeasonal = true;
            }
        }
        if (!markedSeasonal || firstNonBlank == null) return null;

        // Regular enchants start with ◆ / ◇ / ✦ / • or a vanilla enchantment name.
        char firstChar = firstNonBlank.charAt(0);
        if (firstChar == '◆' || firstChar == '◇' || firstChar == '✦' || firstChar == '•' || firstChar == '❖') {
            return null;
        }
        String withoutLeadingSymbols = stripLeadingSymbols(firstNonBlank);
        if (withoutLeadingSymbols.isEmpty()) return null;
        String lowerLine = withoutLeadingSymbols.toLowerCase(Locale.ROOT);
        for (String vanilla : VANILLA_ENCHANT_PREFIXES) {
            if (lowerLine.startsWith(vanilla + " ")) return null;
        }

        Matcher m = TRAILING_ROMAN.matcher(withoutLeadingSymbols);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Renders slot price outlines and seasonal tier badges on any container screen.
     * Both overlays are Tab-only: invisible unless Tab is held, so menus stay clean.
     */
    public static void render(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos) {
        var cfg = ToolkitConfig.get();
        boolean showPrices = cfg.ahPriceOutlines;
        boolean showTiers = cfg.seasonalTierOverlay;
        if (!showPrices && !showTiers) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) return;
        if (!isTabHeld(mc, screen)) return;

        boolean inAuctionMenu = isAuctionOrBidWars(screen.getTitle().getString());
        boolean priceActive = showPrices && inAuctionMenu;
        boolean tierActive = showTiers;
        if (!priceActive && !tierActive) return;

        int neutralRange = clampNeutralRange(cfg.ahPriceNeutralRange);
        Font font = mc.font;

        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive() || !slot.hasItem()) continue;
            ItemStack stack = slot.getItem();
            SlotInfo info = analyze(stack);
            if (info == null) continue;

            int sx = leftPos + slot.x;
            int sy = topPos + slot.y;

            if (priceActive && info.marketDeltaPercent() != null) {
                drawPriceMarker(g, font, info.marketDeltaPercent(), neutralRange, sx, sy);
            }

            if (tierActive && info.seasonalTier() != null) {
                drawTierBadge(g, font, info.seasonalTier(), sx, sy);
            }
        }
    }

    /** "▼" below avg (green) · "=" near avg (amber) · "▲" above avg (red) — matches the market lore symbols. */
    public static String priceMarkerSymbol(int deltaPercent, int neutralRangePercent) {
        int range = clampNeutralRange(neutralRangePercent);
        if (deltaPercent > range) return "▲";
        if (deltaPercent < -range) return "▼";
        return "=";
    }

    /** Small corner glyph in the top-right slot corner with a dark halo so it reads over any sprite. */
    private static void drawPriceMarker(GuiGraphicsExtractor g, Font font, int deltaPercent, int neutralRangePercent, int sx, int sy) {
        String glyph = priceMarkerSymbol(deltaPercent, neutralRangePercent);
        int color = priceOutlineColor(deltaPercent, neutralRangePercent);
        float scale = 0.6f;
        float w = ToolkitTheme.boldWidth(font, glyph, scale);
        float tx = sx + 16 - w - 1;
        float ty = sy + 1;
        float offset = 0.55f;
        int halo = 0xCC080A10;
        ToolkitTheme.drawBoldText(g, font, glyph, tx - offset, ty, halo, scale, false);
        ToolkitTheme.drawBoldText(g, font, glyph, tx + offset, ty, halo, scale, false);
        ToolkitTheme.drawBoldText(g, font, glyph, tx, ty - offset, halo, scale, false);
        ToolkitTheme.drawBoldText(g, font, glyph, tx, ty + offset, halo, scale, false);
        ToolkitTheme.drawBoldText(g, font, glyph, tx, ty, color, scale, false);
    }

    /** Rounded glass chip in the top-left slot corner: dark translucent fill, tinted edge, bold numeral. */
    private static void drawTierBadge(GuiGraphicsExtractor g, Font font, String tier, int sx, int sy) {
        float scale = 0.5f;
        int textW = ToolkitTheme.boldWidth(font, tier, scale);
        int w = textW + 4;
        int h = 7;
        int bx = sx + 1;
        int by = sy + 1;
        int color = tierColor(tier);
        ToolkitTheme.fillRound(g, bx, by, w, h, 3, 0xCC0B0D14);
        ToolkitTheme.outlineRound(g, bx, by, w, h, 3, 0x80 | (color & 0x00FFFFFF));
        ToolkitTheme.drawBoldText(g, font, tier, bx + 2, by + 1.1f, color, scale, false);
    }

    private static int tierColor(String tier) {
        return switch (tier) {
            case "I" -> 0xFFE7ECF5;
            case "II" -> 0xFF6FE3F0;
            case "III" -> 0xFFFFCE5E;
            default -> 0xFFFF7A9B;
        };
    }

    private static boolean isTabHeld(Minecraft mc, AbstractContainerScreen<?> screen) {
        if (screen.getFocused() instanceof EditBox) return false;
        long handle = mc.getWindow().handle();
        return GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;
    }

    private static SlotInfo analyze(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) return null;
        SlotInfo cached = LORE_CACHE.get(lore);
        if (cached != null) return cached;

        var lines = new ArrayList<String>(lore.lines().size());
        for (var component : lore.lines()) lines.add(component.getString());
        Integer delta = parseMarketDeltaPercent(lines);
        String tier = parseSeasonalTier(stack.getHoverName().getString(), lines);
        SlotInfo info = new SlotInfo(delta, tier);
        LORE_CACHE.put(lore, info);
        return info;
    }

    private static String stripFormatting(String text) {
        return SECTION_CODES.matcher(text).replaceAll("");
    }

    private static String stripLeadingSymbols(String s) {
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) break;
            i += Character.charCount(cp);
        }
        return s.substring(i).trim();
    }
}
