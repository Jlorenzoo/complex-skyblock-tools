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
 * Renders Auction House / Bid Wars behind-item market price glows and subtle
 * seasonal item tier numerals on container slots, and identifies AH/BW menus so Chest Haul stays out of the way.
 */
public final class AuctionSlotOverlay {
    // Soft rounded slot glow rendered behind the item sprite on Tab.
    public static final int COLOR_BELOW_AVG = 0xCC34D36A; // Crisp emerald rim: good deal (below avg)
    public static final int COLOR_NEAR_AVG  = 0x68F5C542; // Gentle warm amber rim: near / at avg
    public static final int COLOR_ABOVE_AVG = 0xA8E5394F; // Soft crimson rim: overpriced (above avg)
    public static final int FILL_BELOW_AVG  = 0x5822C55E; // Soft emerald slot glow
    public static final int FILL_NEAR_AVG   = 0x24F5C542; // Whisper-soft amber tint
    public static final int FILL_ABOVE_AVG  = 0x46E5394F; // Soft crimson slot glow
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

    /** Soft translucent slot fill rendered behind the item sprite. */
    public static int priceFillColor(int deltaPercent, int neutralRangePercent) {
        int range = clampNeutralRange(neutralRangePercent);
        if (deltaPercent > range) return FILL_ABOVE_AVG;
        if (deltaPercent < -range) return FILL_BELOW_AVG;
        return FILL_NEAR_AVG;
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
     * Renders soft rounded market price glow behind slot items while Tab is held in /ah or /bw.
     */
    public static void renderBackground(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos) {
        Minecraft mc = Minecraft.getInstance();
        renderBackgroundPreview(g, screen, leftPos, topPos, mc != null && isTabHeld(mc, screen));
    }

    static void renderBackgroundPreview(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos, boolean tabHeld) {
        var cfg = ToolkitConfig.get();
        if (!cfg.ahPriceOutlines || !tabHeld) return;
        if (!isAuctionOrBidWars(screen.getTitle().getString())) return;

        int neutralRange = clampNeutralRange(cfg.ahPriceNeutralRange);
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive() || !slot.hasItem()) continue;
            SlotInfo info = analyze(slot.getItem());
            if (info == null || info.marketDeltaPercent() == null) continue;

            int sx = leftPos + slot.x;
            int sy = topPos + slot.y;
            int delta = info.marketDeltaPercent();
            ToolkitTheme.fillRound(g, sx, sy, 16, 16, 3, priceFillColor(delta, neutralRange));
            ToolkitTheme.outlineRound(g, sx, sy, 16, 16, 4, priceOutlineColor(delta, neutralRange));
        }
    }

    /**
     * Renders subtle seasonal tier Roman numerals in the top-left slot corner while Tab is held.
     */
    public static void render(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos) {
        Minecraft mc = Minecraft.getInstance();
        renderPreview(g, screen, leftPos, topPos, mc != null && isTabHeld(mc, screen));
    }

    static void renderPreview(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos, boolean tabHeld) {
        if (!ToolkitConfig.get().seasonalTierOverlay || !tabHeld) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) return;

        Font font = mc.font;
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive() || !slot.hasItem()) continue;
            SlotInfo info = analyze(slot.getItem());
            if (info == null || info.seasonalTier() == null) continue;
            drawTierBadge(g, font, info.seasonalTier(), leftPos + slot.x, topPos + slot.y);
        }
    }

    /** Converts a parsed Roman tier ("I".."X") to a crisp Arabic numeral ("1".."10") for compact slot display. */
    public static String formatTierNumber(String roman) {
        if (roman == null) return null;
        return switch (roman) {
            case "I" -> "1";
            case "II" -> "2";
            case "III" -> "3";
            case "IV" -> "4";
            case "V" -> "5";
            case "VI" -> "6";
            case "VII" -> "7";
            case "VIII" -> "8";
            case "IX" -> "9";
            case "X" -> "10";
            default -> roman;
        };
    }

    /** Crisp white tier digit in the top-left slot corner with a solid 8-way dark outline. */
    private static void drawTierBadge(GuiGraphicsExtractor g, Font font, String tier, int sx, int sy) {
        String label = formatTierNumber(tier);
        float scale = 0.85f;
        float tx = sx + 1.0f;
        float ty = sy + 1.0f;
        float o = 0.75f * scale;
        int outline = 0xF206080E;
        drawVanillaScaled(g, font, label, tx - o, ty, outline, scale);
        drawVanillaScaled(g, font, label, tx + o, ty, outline, scale);
        drawVanillaScaled(g, font, label, tx, ty - o, outline, scale);
        drawVanillaScaled(g, font, label, tx, ty + o, outline, scale);
        drawVanillaScaled(g, font, label, tx - o, ty - o, outline, scale);
        drawVanillaScaled(g, font, label, tx + o, ty - o, outline, scale);
        drawVanillaScaled(g, font, label, tx - o, ty + o, outline, scale);
        drawVanillaScaled(g, font, label, tx + o, ty + o, outline, scale);
        drawVanillaScaled(g, font, label, tx, ty, 0xFFFFFFFF, scale);
    }

    private static void drawVanillaScaled(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, false);
        g.pose().popMatrix();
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
