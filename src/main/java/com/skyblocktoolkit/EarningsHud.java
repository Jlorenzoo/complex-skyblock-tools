package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import com.moneybooster.BoosterStatsManager;
import com.moneybooster.EarningsHudStack;
import com.moneybooster.ModConfig;
import com.moneybooster.XpTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Styled, scalable renderer for the top-left Earnings / Stats HUD (Money, XP, Harvest). */
public final class EarningsHud {
    public enum Style {
        CLEAN("Clean text", "Borderless shadowed text"),
        PANEL("Unified card", "Single sleek stat panel"),
        COMPACT("Slim strips", "Borderless tinted rows"),
        HORIZONTAL("Top bar", "Single-line stat strip"),
        CLASSIC("Classic pills", "Original glass pills");

        public final String label;
        public final String description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String value) {
            if (value == null) return CLEAN;
            return switch (value) {
                case "PANEL" -> PANEL;
                case "COMPACT" -> COMPACT;
                case "HORIZONTAL" -> HORIZONTAL;
                case "CLASSIC" -> CLASSIC;
                default -> CLEAN;
            };
        }
    }

    public record StatRow(
            EarningsHudStack.Row type,
            String shortLabel,
            String value,
            String classicLabel,
            ItemStack icon,
            int accentColor,
            boolean ready,
            boolean cropUnregistered,
            List<ItemStack> badges) {}

    public record IncomeDetail(
            ItemStack icon,
            int accentColor,
            String label,
            String value,
            String formula,
            double rate) {}

    public static final int DEFAULT_SIZE = 100;
    public static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);

    private static final int COLOR_MONEY = ToolkitTheme.MONEY_TIMER;
    private static final int COLOR_XP = ToolkitTheme.XP_TIMER;
    private static final int COLOR_HARVEST = 0xFFF2C14E;
    private static final int COLOR_BOOSTER = 0xFFFF8C42;
    private static final int COLOR_KEY = 0xFF56CCF2;
    private static final int COLOR_LABEL = 0xFFB8C0CE;
    private static final int COLOR_MUTED = 0xFF8B93A3;
    private static final int COLOR_VALUE = 0xFFF5F7FB;
    private static final int COLOR_WARN = 0xFFE5254A;
    private static final int BG_PANEL = 0xB80C0F15;
    private static final int BG_STRIP = 0xA40C0F15;
    private static final int BG_BAR = 0xAC0C0F15;
    private static final int BG_DETAIL_CLEAN = 0xE60B0E14;
    private static final int BG_DETAIL_CARD = 0xF20B0E14;
    private static final int DETAIL_SHADOW = 0x55000000;
    private static final int DIVIDER = 0x24FFFFFF;

    private static final float CLEAN_LABEL_SCALE = 0.80f;
    private static final float CLEAN_VALUE_SCALE = 0.90f;
    private static final float PANEL_LABEL_SCALE = 0.80f;
    private static final float PANEL_VALUE_SCALE = 0.88f;
    private static final float COMPACT_LABEL_SCALE = 0.80f;
    private static final float COMPACT_VALUE_SCALE = 0.88f;
    private static final float BAR_LABEL_SCALE = 0.78f;
    private static final float BAR_VALUE_SCALE = 0.86f;

    private static final int CLEAN_ROW_H = 12, CLEAN_GAP = 2;
    private static final int PANEL_PAD_X = 6, PANEL_PAD_Y = 3, PANEL_ROW_H = 11, PANEL_GAP = 2;
    private static final int COMPACT_ROW_H = 13, COMPACT_GAP = 2;
    private static final int BAR_H = 15;
    private static final int CLASSIC_ROW_H = 13, CLASSIC_GAP = 3;

    private static final int ICON_SIZE = 10;
    private static final int BADGE_SIZE = 9;
    private static final int BADGE_STEP = 10;

    private static ItemStack emeraldIcon, rodIcon, xpIcon, wheatIcon, shardIcon, keyIcon, hoeIcon, blazeIcon;
    private static List<StatRow> sampleRows;

    private EarningsHud() {}

    public static ItemStack emerald() { return emeraldIcon != null ? emeraldIcon : (emeraldIcon = new ItemStack(Items.EMERALD)); }
    public static ItemStack rod() { return rodIcon != null ? rodIcon : (rodIcon = new ItemStack(Items.FISHING_ROD)); }
    public static ItemStack xpBottle() { return xpIcon != null ? xpIcon : (xpIcon = new ItemStack(Items.EXPERIENCE_BOTTLE)); }
    public static ItemStack wheat() { return wheatIcon != null ? wheatIcon : (wheatIcon = new ItemStack(Items.WHEAT)); }
    public static ItemStack shard() { return shardIcon != null ? shardIcon : (shardIcon = new ItemStack(Items.GOLD_NUGGET)); }
    public static ItemStack key() { return keyIcon != null ? keyIcon : (keyIcon = new ItemStack(Items.TRIPWIRE_HOOK)); }
    public static ItemStack hoe() { return hoeIcon != null ? hoeIcon : (hoeIcon = new ItemStack(Items.GOLDEN_HOE)); }
    public static ItemStack blaze() { return blazeIcon != null ? blazeIcon : (blazeIcon = new ItemStack(Items.BLAZE_POWDER)); }

    public static int moneyAccent() { return COLOR_MONEY; }
    public static int boosterAccent() { return COLOR_BOOSTER; }
    public static int shardAccent() { return COLOR_HARVEST; }
    public static int keyAccent() { return COLOR_KEY; }
    public static int realmAccent() { return COLOR_HARVEST; }

    public static int clampSize(int size) {
        return Math.round(Math.clamp(size, SIZES.getFirst(), SIZES.getLast()) / 10f) * 10;
    }

    public static void changeSize(int steps) {
        var config = ToolkitConfig.get();
        config.earningsHudSize = clampSize(config.earningsHudSize + steps * 10);
    }

    public static float scale() {
        return ToolkitConfig.get().earningsHudSize / 100f;
    }

    public static StatRow cropMoneyRow(String classicLabel, boolean cropRegistered, boolean keyVisible) {
        var config = ToolkitConfig.get();
        String value = extractValue(classicLabel, "--/h");
        boolean ready = !value.startsWith("--") && !value.equalsIgnoreCase("waiting");
        List<ItemStack> badges = new ArrayList<>(3);
        if (config.includeGoldShards) badges.add(shard());
        if (keyVisible) badges.add(key());
        if (config.realmCropIncome) badges.add(hoe());
        return new StatRow(EarningsHudStack.Row.MONEY, "Money", value, classicLabel,
                emerald(), COLOR_MONEY, ready, !cropRegistered, List.copyOf(badges));
    }

    public static StatRow fishMoneyRow(String classicLabel) {
        boolean oni = classicLabel.startsWith("Oni");
        String value = extractValue(classicLabel, "--/h");
        boolean ready = !value.startsWith("--");
        return new StatRow(EarningsHudStack.Row.MONEY, oni ? "Oni" : "Fishing", value, classicLabel,
                rod(), COLOR_MONEY, ready, false, List.of());
    }

    public static StatRow xpRow(String classicLabel) {
        boolean base = classicLabel.startsWith("XP base");
        String value = extractValue(classicLabel, "--/h").replace(" XP/h", "/h");
        boolean ready = !value.startsWith("--");
        return new StatRow(EarningsHudStack.Row.XP, base ? "XP base" : "XP", value, classicLabel,
                xpBottle(), COLOR_XP, ready, false, List.of());
    }

    public static StatRow harvestRow(String classicLabel) {
        String value = extractValue(classicLabel, "--/h");
        boolean ready = !value.startsWith("--");
        return new StatRow(EarningsHudStack.Row.HARVEST, "Harvest", value, classicLabel,
                wheat(), COLOR_HARVEST, ready, false, List.of());
    }

    private static String extractValue(String fullLabel, String fallback) {
        if (fullLabel == null || fullLabel.isEmpty()) return fallback;
        int colon = fullLabel.indexOf(": ");
        return colon >= 0 && colon + 2 < fullLabel.length() ? fullLabel.substring(colon + 2).trim() : fullLabel;
    }

    private static List<StatRow> sampleRows() {
        if (sampleRows == null) {
            sampleRows = List.of(
                    new StatRow(EarningsHudStack.Row.MONEY, "Money", "~$12.4M/h", "Earning: ~$12.4M/h",
                            emerald(), COLOR_MONEY, true, false, List.of(shard())),
                    new StatRow(EarningsHudStack.Row.XP, "XP", "1.25M/h", "XP (60s): 1.25M XP/h",
                            xpBottle(), COLOR_XP, true, false, List.of()),
                    new StatRow(EarningsHudStack.Row.HARVEST, "Harvest", "480K/h", "Harvest (60s): 480K/h",
                            wheat(), COLOR_HARVEST, true, false, List.of()));
        }
        return sampleRows;
    }

    public static List<StatRow> previewRowsForEditor() {
        var order = ToolkitConfig.get().earningsHudOrder();
        List<StatRow> rows = new ArrayList<>(order.size());
        for (var row : order) {
            switch (row) {
                case MONEY -> rows.add(cropMoneyRow(BoosterStatsManager.averageLabel(),
                        BoosterHudOverlay.isCropMoneyRegistered(),
                        BoosterStatsManager.voteKeyHourlyValue(System.currentTimeMillis()) > 0));
                case XP -> rows.add(xpRow(XpTracker.averageLabel()));
                case HARVEST -> rows.add(harvestRow(CropHarvestTracker.averageLabel()));
            }
        }
        return rows;
    }

    public static int baseWidth(Font font, List<StatRow> rows, Style style, boolean showIcons) {
        if (rows.isEmpty()) return 0;
        return switch (style) {
            case CLEAN -> {
                int max = 0;
                for (var row : rows) max = Math.max(max, cleanRowWidth(font, row, showIcons));
                yield max;
            }
            case PANEL -> panelWidth(font, rows, showIcons);
            case COMPACT -> {
                int max = 0;
                for (var row : rows) max = Math.max(max, compactRowWidth(font, row, showIcons));
                yield max;
            }
            case HORIZONTAL -> horizontalWidth(font, rows, showIcons);
            case CLASSIC -> {
                int max = 0;
                for (var row : rows) max = Math.max(max, classicRowWidth(font, row, showIcons));
                yield max;
            }
        };
    }

    public static int baseHeight(List<StatRow> rows, Style style) {
        if (rows.isEmpty()) return 0;
        int n = rows.size();
        return switch (style) {
            case CLEAN -> n * CLEAN_ROW_H + (n - 1) * CLEAN_GAP;
            case PANEL -> PANEL_PAD_Y * 2 + n * PANEL_ROW_H + (n - 1) * PANEL_GAP;
            case COMPACT -> n * COMPACT_ROW_H + (n - 1) * COMPACT_GAP;
            case HORIZONTAL -> BAR_H;
            case CLASSIC -> n * CLASSIC_ROW_H + (n - 1) * CLASSIC_GAP;
        };
    }

    public static int scaledWidth(Font font, List<StatRow> rows, Style style, boolean showIcons, float renderScale) {
        return (int) Math.ceil(baseWidth(font, rows, style, showIcons) * renderScale);
    }

    public static int scaledHeight(List<StatRow> rows, Style style, float renderScale) {
        return (int) Math.ceil(baseHeight(rows, style) * renderScale);
    }

    public static int editorWidth(Minecraft mc) {
        var cfg = ToolkitConfig.get();
        return scaledWidth(mc.font, previewRowsForEditor(), cfg.earningsHudStyle, cfg.earningsShowIcons, scale());
    }

    public static int editorHeight() {
        var cfg = ToolkitConfig.get();
        return scaledHeight(previewRowsForEditor(), cfg.earningsHudStyle, scale());
    }

    public static int editorX(Minecraft mc, int viewportWidth) {
        int w = editorWidth(mc);
        return Math.clamp(ModConfig.getInstance().averageX(), 2, Math.max(2, viewportWidth - w - 2));
    }

    public static int editorY(int viewportHeight) {
        int h = editorHeight();
        return Math.clamp(ModConfig.getInstance().averageY(), 2, Math.max(2, viewportHeight - h - 2));
    }

    /** Y coordinate for the i-th row's show/hide & reorder buttons in Edit HUD mode. */
    public static int editorControlY(int topY, int rowIndex) {
        var cfg = ToolkitConfig.get();
        float s = scale();
        return switch (cfg.earningsHudStyle) {
            case HORIZONTAL -> topY + Math.max(0, rowIndex) * 12;
            case PANEL -> topY + Math.round((PANEL_PAD_Y + rowIndex * (PANEL_ROW_H + PANEL_GAP) + 1) * s);
            case CLEAN -> topY + Math.round((rowIndex * (CLEAN_ROW_H + CLEAN_GAP) + 1) * s);
            case COMPACT -> topY + Math.round((rowIndex * (COMPACT_ROW_H + COMPACT_GAP) + 1) * s);
            case CLASSIC -> topY + Math.round((rowIndex * (CLASSIC_ROW_H + CLASSIC_GAP) + 1) * s);
        };
    }

    /** Renders the live Earnings HUD stack and returns its screen bounds for detail card placement. */
    public static ScreenRectangle renderStack(GuiGraphicsExtractor g, Minecraft mc, List<StatRow> rows) {
        if (rows.isEmpty()) return null;
        var cfg = ToolkitConfig.get();
        Style style = cfg.earningsHudStyle;
        boolean showIcons = cfg.earningsShowIcons;
        float s = scale();
        int w = scaledWidth(mc.font, rows, style, showIcons, s);
        int h = scaledHeight(rows, style, s);
        int x = Math.clamp(ModConfig.getInstance().averageX(), 2, Math.max(2, g.guiWidth() - w - 2));
        int y = Math.clamp(ModConfig.getInstance().averageY(), 2, Math.max(2, g.guiHeight() - h - 2));
        renderRowsAt(g, mc.font, rows, style, showIcons, x, y, s);
        return new ScreenRectangle(x, y, w, h);
    }

    /** Renders the live preview inside the Edit HUD layout screen. */
    public static void renderEditorPreview(GuiGraphicsExtractor g, Minecraft mc, int x, int y) {
        var cfg = ToolkitConfig.get();
        renderRowsAt(g, mc.font, previewRowsForEditor(), cfg.earningsHudStyle, cfg.earningsShowIcons, x, y, scale());
    }

    /** Renders a scaled live miniature of any style inside a Settings preview card. */
    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style,
                                          int boxX, int boxY, int boxW, int boxH, boolean showIcons) {
        var rows = sampleRows();
        int bw = baseWidth(mc.font, rows, style, showIcons);
        int bh = baseHeight(rows, style);
        if (bw <= 0 || bh <= 0) return;
        float fitScale = Math.min(0.95f, Math.min((boxW - 10) / (float) bw, (boxH - 6) / (float) bh));
        fitScale = Math.max(0.45f, fitScale);
        int drawX = boxX + Math.max(2, Math.round((boxW - bw * fitScale) / 2f));
        int drawY = boxY + Math.max(2, Math.round((boxH - bh * fitScale) / 2f));
        renderRowsAt(g, mc.font, rows, style, showIcons, drawX, drawY, fitScale);
    }

    private static void renderRowsAt(GuiGraphicsExtractor g, Font font, List<StatRow> rows,
                                     Style style, boolean showIcons, int x, int y, float renderScale) {
        if (rows.isEmpty()) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(renderScale, renderScale);
        switch (style) {
            case CLEAN -> renderClean(g, font, rows, showIcons);
            case PANEL -> renderPanel(g, font, rows, showIcons);
            case COMPACT -> renderCompact(g, font, rows, showIcons);
            case HORIZONTAL -> renderHorizontal(g, font, rows, showIcons);
            case CLASSIC -> renderClassic(g, font, rows, showIcons);
        }
        g.pose().popMatrix();
    }

    // --- 1. CLEAN: Borderless shadowed typography ---

    private static int cleanRowWidth(Font font, StatRow row, boolean showIcons) {
        int left = showIcons ? 14 : 6;
        int labelW = Math.round(font.width(row.shortLabel()) * CLEAN_LABEL_SCALE);
        int valW = Math.round(font.width(row.value()) * CLEAN_VALUE_SCALE);
        int extras = extraIndicatorsWidth(row, showIcons);
        return left + labelW + 4 + valW + extras + 2;
    }

    private static void renderClean(GuiGraphicsExtractor g, Font font, List<StatRow> rows, boolean showIcons) {
        int readoutOverride = ToolkitAppearance.hud().readoutColorOr(0);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int top = i * (CLEAN_ROW_H + CLEAN_GAP);
            int textX;
            if (showIcons) {
                drawScaledItem(g, row.icon(), 0, top + 1, ICON_SIZE);
                textX = 14;
            } else {
                g.fill(0, top + 2, 2, top + 10, row.accentColor());
                textX = 6;
            }
            drawScaledText(g, font, row.shortLabel(), textX, top + 2.5f, COLOR_LABEL, CLEAN_LABEL_SCALE, true);
            int valX = textX + Math.round(font.width(row.shortLabel()) * CLEAN_LABEL_SCALE) + 4;
            int valColor = row.ready() ? (readoutOverride != 0 ? readoutOverride : row.accentColor()) : COLOR_MUTED;
            drawScaledText(g, font, row.value(), valX, top + 2f, valColor, CLEAN_VALUE_SCALE, true);
            int extraX = valX + Math.round(font.width(row.value()) * CLEAN_VALUE_SCALE) + 3;
            drawExtraIndicators(g, row, extraX, top + 1, showIcons);
        }
    }

    // --- 2. PANEL: Single sleek unified card with aligned values ---

    private static int panelWidth(Font font, List<StatRow> rows, boolean showIcons) {
        int maxLabel = 0, maxRight = 0;
        for (var row : rows) {
            int labelW = Math.round(font.width(row.shortLabel()) * PANEL_LABEL_SCALE);
            maxLabel = Math.max(maxLabel, labelW);
            int valW = Math.round(font.width(row.value()) * PANEL_VALUE_SCALE);
            maxRight = Math.max(maxRight, valW + extraIndicatorsWidth(row, showIcons));
        }
        int prefix = PANEL_PAD_X + 5 + (showIcons ? 13 : 0);
        return Math.max(96, prefix + maxLabel + 8 + maxRight + PANEL_PAD_X);
    }

    private static void renderPanel(GuiGraphicsExtractor g, Font font, List<StatRow> rows, boolean showIcons) {
        int w = panelWidth(font, rows, showIcons);
        int h = baseHeight(rows, Style.PANEL);
        ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_PANEL);
        int readoutOverride = ToolkitAppearance.hud().readoutColorOr(0);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int top = PANEL_PAD_Y + i * (PANEL_ROW_H + PANEL_GAP);
            if (i > 0) {
                g.fill(PANEL_PAD_X, top - 1, w - PANEL_PAD_X, top, DIVIDER);
            }
            g.fill(PANEL_PAD_X, top + 1, PANEL_PAD_X + 2, top + PANEL_ROW_H - 1, row.accentColor());
            int curX = PANEL_PAD_X + 5;
            if (showIcons) {
                drawScaledItem(g, row.icon(), curX, top, ICON_SIZE);
                curX += 13;
            }
            drawScaledText(g, font, row.shortLabel(), curX, top + 2f, COLOR_LABEL, PANEL_LABEL_SCALE, false);
            int extrasW = extraIndicatorsWidth(row, showIcons);
            int valW = Math.round(font.width(row.value()) * PANEL_VALUE_SCALE);
            int valX = w - PANEL_PAD_X - extrasW - valW;
            int valColor = row.ready() ? (readoutOverride != 0 ? readoutOverride : COLOR_VALUE) : COLOR_MUTED;
            drawScaledText(g, font, row.value(), valX, top + 1.5f, valColor, PANEL_VALUE_SCALE, false);
            if (extrasW > 0) {
                drawExtraIndicators(g, row, valX + valW + 3, top + 1, showIcons);
            }
        }
    }

    // --- 3. COMPACT: Borderless tinted individual strips ---

    private static int compactRowWidth(Font font, StatRow row, boolean showIcons) {
        int left = 7 + (showIcons ? 13 : 0);
        int labelW = Math.round(font.width(row.shortLabel()) * COMPACT_LABEL_SCALE);
        int valW = Math.round(font.width(row.value()) * COMPACT_VALUE_SCALE);
        return left + labelW + 4 + valW + extraIndicatorsWidth(row, showIcons) + 6;
    }

    private static void renderCompact(GuiGraphicsExtractor g, Font font, List<StatRow> rows, boolean showIcons) {
        int readoutOverride = ToolkitAppearance.hud().readoutColorOr(0);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int top = i * (COMPACT_ROW_H + COMPACT_GAP);
            int rw = compactRowWidth(font, row, showIcons);
            ToolkitTheme.fillRound(g, 0, top, rw, COMPACT_ROW_H, 3, BG_STRIP);
            g.fill(3, top + 3, 5, top + COMPACT_ROW_H - 3, row.accentColor());
            int curX = 7;
            if (showIcons) {
                drawScaledItem(g, row.icon(), curX, top + 1, ICON_SIZE);
                curX += 13;
            }
            drawScaledText(g, font, row.shortLabel(), curX, top + 3f, COLOR_LABEL, COMPACT_LABEL_SCALE, false);
            int valX = curX + Math.round(font.width(row.shortLabel()) * COMPACT_LABEL_SCALE) + 4;
            int valColor = row.ready() ? (readoutOverride != 0 ? readoutOverride : COLOR_VALUE) : COLOR_MUTED;
            drawScaledText(g, font, row.value(), valX, top + 2.5f, valColor, COMPACT_VALUE_SCALE, false);
            int extraX = valX + Math.round(font.width(row.value()) * COMPACT_VALUE_SCALE) + 3;
            drawExtraIndicators(g, row, extraX, top + 2, showIcons);
        }
    }

    // --- 4. HORIZONTAL: Single-line top bar ---

    private static int horizontalSegmentWidth(Font font, StatRow row, boolean showIcons) {
        int w = 0;
        if (showIcons) {
            w += 12;
        } else {
            w += Math.round(font.width(row.shortLabel()) * BAR_LABEL_SCALE) + 3;
        }
        w += Math.round(font.width(row.value()) * BAR_VALUE_SCALE);
        w += extraIndicatorsWidth(row, showIcons);
        return w;
    }

    private static int horizontalWidth(Font font, List<StatRow> rows, boolean showIcons) {
        int total = 10;
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) total += 9;
            total += horizontalSegmentWidth(font, rows.get(i), showIcons);
        }
        return total;
    }

    private static void renderHorizontal(GuiGraphicsExtractor g, Font font, List<StatRow> rows, boolean showIcons) {
        int w = horizontalWidth(font, rows, showIcons);
        ToolkitTheme.fillRound(g, 0, 0, w, BAR_H, 3, BG_BAR);
        int readoutOverride = ToolkitAppearance.hud().readoutColorOr(0);
        int curX = 5;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (i > 0) {
                g.fill(curX + 4, 4, curX + 5, BAR_H - 4, DIVIDER);
                curX += 9;
            }
            if (showIcons) {
                drawScaledItem(g, row.icon(), curX, 2, ICON_SIZE);
                curX += 12;
            } else {
                drawScaledText(g, font, row.shortLabel(), curX, 4.5f, COLOR_LABEL, BAR_LABEL_SCALE, false);
                curX += Math.round(font.width(row.shortLabel()) * BAR_LABEL_SCALE) + 3;
            }
            int valColor = row.ready() ? (readoutOverride != 0 ? readoutOverride : row.accentColor()) : COLOR_MUTED;
            drawScaledText(g, font, row.value(), curX, 4f, valColor, BAR_VALUE_SCALE, false);
            curX += Math.round(font.width(row.value()) * BAR_VALUE_SCALE);
            int extrasW = extraIndicatorsWidth(row, showIcons);
            if (extrasW > 0) {
                drawExtraIndicators(g, row, curX + 2, 3, showIcons);
                curX += extrasW;
            }
        }
    }

    // --- 5. CLASSIC: Original obsidian glass pills ---

    private static int classicRowWidth(Font font, StatRow row, boolean showIcons) {
        return font.width(row.classicLabel()) + extraIndicatorsWidth(row, showIcons) + 6;
    }

    private static void renderClassic(GuiGraphicsExtractor g, Font font, List<StatRow> rows, boolean showIcons) {
        int textColor = ToolkitAppearance.hud().readoutColorOr(0xFFFFFFFF);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int top = i * (CLASSIC_ROW_H + CLASSIC_GAP);
            int pw = classicRowWidth(font, row, showIcons);
            BoosterHudOverlay.drawGlassPill(g, 0, top, pw, CLASSIC_ROW_H,
                    BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
            g.text(font, row.classicLabel(), 3, top + 2, textColor, true);
            int extraX = 3 + font.width(row.classicLabel()) + 2;
            drawExtraIndicators(g, row, extraX, top + 2, showIcons);
        }
    }

    // --- Shared drawing helpers ---

    private static int extraIndicatorsWidth(StatRow row, boolean showIcons) {
        int w = 0;
        if (row.cropUnregistered()) w += 7;
        if (showIcons && !row.badges().isEmpty()) {
            w += 3 + row.badges().size() * BADGE_STEP;
        }
        return w;
    }

    private static void drawExtraIndicators(GuiGraphicsExtractor g, StatRow row, int x, int y, boolean showIcons) {
        int curX = x;
        if (row.cropUnregistered()) {
            // Crisp crimson status dot indicating crop cash is not yet registered.
            g.fill(curX + 1, y + 3, curX + 4, y + 6, COLOR_WARN);
            curX += 7;
        }
        if (showIcons) {
            for (var badge : row.badges()) {
                drawScaledItem(g, badge, curX, y, BADGE_SIZE);
                curX += BADGE_STEP;
            }
        }
    }

    private static void drawScaledItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int targetSize) {
        if (stack == null || stack.isEmpty()) return;
        float factor = targetSize / 16f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(factor, factor);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text,
                                       float x, float y, int color, float scale, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    // --- Extended income breakdown (` key) ---

    private static final float DETAIL_LABEL_SCALE = 0.80f;
    private static final float DETAIL_VALUE_SCALE = 0.86f;
    private static final float DETAIL_FORMULA_SCALE = 0.68f;
    private static final int DETAIL_PAD_X = 7;
    private static final int DETAIL_PAD_Y = 6;
    private static final int DETAIL_ROW_GAP = 5;

    private static int detailRowHeight(IncomeDetail line) {
        return line.formula().isEmpty() ? 12 : 20;
    }

    /** Renders the extended income breakdown styled to match the active Earnings HUD preset and scale. */
    public static void renderDetails(GuiGraphicsExtractor g, Font font, List<IncomeDetail> lines,
                                     int anchorX, int anchorY, ScreenRectangle stackBounds) {
        var cfg = ToolkitConfig.get();
        Style style = cfg.earningsHudStyle;
        boolean showIcons = cfg.earningsShowIcons;
        float s = scale();
        boolean shadow = style == Style.CLEAN || style == Style.CLASSIC;

        double totalRate = 0;
        for (var line : lines) totalRate += Math.max(0, line.rate());
        boolean showShare = lines.size() > 1 && totalRate > 0;

        int prefixW = DETAIL_PAD_X + 5 + (showIcons ? 13 : 0);
        int baseW = 148;
        int baseH = lines.isEmpty() ? 20 : DETAIL_PAD_Y * 2;
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            int labelW = (int) Math.ceil(font.width(line.label()) * DETAIL_LABEL_SCALE);
            int valueW = (int) Math.ceil(font.width(line.value()) * DETAIL_VALUE_SCALE);
            baseW = Math.max(baseW, prefixW + labelW + 12 + valueW + DETAIL_PAD_X);
            if (!line.formula().isEmpty()) {
                int formulaW = (int) Math.ceil(font.width(line.formula()) * DETAIL_FORMULA_SCALE);
                int shareW = showShare ? 22 : 0;
                baseW = Math.max(baseW, prefixW + formulaW + shareW + DETAIL_PAD_X);
            }
            baseH += detailRowHeight(line);
            if (i > 0) baseH += DETAIL_ROW_GAP;
        }

        int maxBaseW = Math.max(90, (int) ((g.guiWidth() - 4) / s));
        baseW = Math.min(baseW, maxBaseW);
        int scaledW = (int) Math.ceil(baseW * s);
        int scaledH = (int) Math.ceil(baseH * s);

        int left = Math.clamp(anchorX, 2, Math.max(2, g.guiWidth() - scaledW - 2));
        int below = (stackBounds != null ? stackBounds.bottom() + 3 : anchorY + 14);
        int above = (stackBounds != null ? stackBounds.top() : anchorY) - scaledH - 3;
        int lastTop = Math.max(2, g.guiHeight() - scaledH - 2);
        int top = below <= lastTop ? below : (above >= 2 ? above : lastTop);

        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(s, s);

        if (style == Style.CLASSIC) {
            BoosterHudOverlay.drawGlassCard(g, 0, 0, baseW, baseH, 0xEC0B0D12, BoosterHudOverlay.HUD_CARD_BORDER);
        } else {
            ToolkitTheme.fillRound(g, 1, 2, baseW, baseH, 4, DETAIL_SHADOW);
            ToolkitTheme.fillRound(g, 0, 0, baseW, baseH, 4, style == Style.CLEAN ? BG_DETAIL_CLEAN : BG_DETAIL_CARD);
        }

        if (lines.isEmpty()) {
            drawScaledText(g, font, "Waiting for income data", DETAIL_PAD_X, DETAIL_PAD_Y, COLOR_LABEL, DETAIL_LABEL_SCALE, shadow);
            g.pose().popMatrix();
            return;
        }

        int curY = DETAIL_PAD_Y;
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            int rowH = detailRowHeight(line);
            if (i > 0) {
                g.fill(DETAIL_PAD_X, curY - 3, baseW - DETAIL_PAD_X, curY - 2, DIVIDER);
            }
            // Left color-coded accent bar
            g.fill(DETAIL_PAD_X, curY + 1, DETAIL_PAD_X + 2, curY + rowH - 1, line.accentColor());

            int textX = DETAIL_PAD_X + 5;
            if (showIcons && !line.icon().isEmpty()) {
                drawScaledItem(g, line.icon(), textX, curY + (line.formula().isEmpty() ? 1 : 2), ICON_SIZE);
                textX += 13;
            }

            int valueW = Math.round(font.width(line.value()) * DETAIL_VALUE_SCALE);
            int valueX = baseW - DETAIL_PAD_X - valueW;
            int maxLabelW = Math.max(20, valueX - textX - 6);
            String clippedLabel = font.substrByWidth(Component.literal(line.label()), (int) (maxLabelW / DETAIL_LABEL_SCALE)).getString();
            drawScaledText(g, font, clippedLabel, textX, curY + 2f, COLOR_LABEL, DETAIL_LABEL_SCALE, shadow);
            drawScaledText(g, font, line.value(), valueX, curY + 1.5f, COLOR_VALUE, DETAIL_VALUE_SCALE, shadow);

            if (!line.formula().isEmpty()) {
                String shareText = showShare ? Math.round((line.rate() / totalRate) * 100.0) + "%" : "";
                int shareW = shareText.isEmpty() ? 0 : Math.round(font.width(shareText) * DETAIL_FORMULA_SCALE) + 6;
                int maxFormulaW = Math.max(20, baseW - DETAIL_PAD_X - textX - shareW);
                String clippedFormula = font.substrByWidth(Component.literal(line.formula()), (int) (maxFormulaW / DETAIL_FORMULA_SCALE)).getString();
                drawScaledText(g, font, clippedFormula, textX, curY + 12.5f, COLOR_MUTED, DETAIL_FORMULA_SCALE, shadow);
                if (!shareText.isEmpty()) {
                    int shareX = baseW - DETAIL_PAD_X - Math.round(font.width(shareText) * DETAIL_FORMULA_SCALE);
                    drawScaledText(g, font, shareText, shareX, curY + 12.5f, line.accentColor(), DETAIL_FORMULA_SCALE, shadow);
                }
            }
            curY += rowH + DETAIL_ROW_GAP;
        }

        g.pose().popMatrix();
    }
}
