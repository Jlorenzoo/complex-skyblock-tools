package com.skyblocktoolkit;

import com.moneybooster.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;

/** Styled, scalable renderer for the top-left Earnings / Stats HUD (Money, XP, Harvest). */
public final class EarningsHud {
    public enum Style {
        CLEAN("Clean text", "Borderless shadowed text"),
        PANEL("Unified card", "Single sleek stat panel"),
        COMPACT("Slim strips", "Borderless tinted rows"),
        HORIZONTAL("Top bar", "Single-line stat strip"),
        CLASSIC("Classic pills", "Original glass pills");
        public final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        public static Style fromConfig(String v) {
            if (v == null) return HORIZONTAL;
            return switch (v) { case "CLEAN" -> CLEAN; case "PANEL" -> PANEL; case "COMPACT" -> COMPACT; case "CLASSIC" -> CLASSIC; default -> HORIZONTAL; };
        }
    }

    public record StatRow(EarningsHudStack.Row type, String shortLabel, String value, String classicLabel,
                          ItemStack icon, int accentColor, boolean ready, boolean cropUnregistered, List<ItemStack> badges) {}
    public record IncomeDetail(ItemStack icon, int accentColor, String label, String value, String formula, double rate) {}

    public static final int DEFAULT_SIZE = 100;
    public static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);
    private static final int COLOR_MONEY = ToolkitTheme.MONEY_TIMER, COLOR_XP = ToolkitTheme.XP_TIMER, COLOR_HARVEST = 0xFFF2C14E,
        COLOR_BOOSTER = 0xFFFF8C42, COLOR_KEY = 0xFF56CCF2, COLOR_LABEL = 0xFFB8C0CE, COLOR_MUTED = 0xFF8B93A3,
        COLOR_VALUE = 0xFFF5F7FB, COLOR_WARN = 0xFFE5254A, BG_PANEL = 0xB80C0F15, BG_STRIP = 0xA40C0F15,
        BG_BAR = 0xAC0C0F15, BG_DETAIL_CLEAN = 0xE60B0E14, BG_DETAIL_CARD = 0xF20B0E14, DETAIL_SHADOW = 0x55000000, DIVIDER = 0x24FFFFFF;

    private static List<StatRow> sampleRows;
    private EarningsHud() {}

    public static ItemStack emerald() { return ToolkitTheme.iconStack(Items.EMERALD); }
    public static ItemStack rod() { return ToolkitTheme.iconStack(Items.FISHING_ROD); }
    public static ItemStack xpBottle() { return ToolkitTheme.iconStack(Items.EXPERIENCE_BOTTLE); }
    public static ItemStack wheat() { return ToolkitTheme.iconStack(Items.WHEAT); }
    public static ItemStack shard() { return ToolkitTheme.iconStack(Items.GOLD_NUGGET); }
    public static ItemStack key() { return ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK); }
    public static ItemStack hoe() { return ToolkitTheme.iconStack(Items.GOLDEN_HOE); }
    public static ItemStack blaze() { return ToolkitTheme.iconStack(Items.BLAZE_POWDER); }

    public static int moneyAccent() { return COLOR_MONEY; }
    public static int boosterAccent() { return COLOR_BOOSTER; }
    public static int shardAccent() { return COLOR_HARVEST; }
    public static int keyAccent() { return COLOR_KEY; }
    public static int realmAccent() { return COLOR_HARVEST; }
    public static int clampSize(int size) { return Math.round(Math.clamp(size, SIZES.getFirst(), SIZES.getLast()) / 10f) * 10; }
    public static void changeSize(int steps) { var c = ToolkitConfig.get(); c.earningsHudSize = clampSize(c.earningsHudSize + steps * 10); }
    public static float scale() { return ToolkitConfig.get().earningsHudSize / 100f; }

    public static StatRow cropMoneyRow(String classicLabel, boolean cropRegistered, boolean keyVisible) {
        var c = ToolkitConfig.get();
        String val = extractValue(classicLabel, "--/h");
        var badges = new ArrayList<ItemStack>(3);
        if (c.includeGoldShards) badges.add(shard());
        if (keyVisible) badges.add(key());
        if (c.realmCropIncome) badges.add(hoe());
        return new StatRow(EarningsHudStack.Row.MONEY, "Money", val, classicLabel, emerald(), COLOR_MONEY,
            !val.startsWith("--") && !val.equalsIgnoreCase("waiting"), !cropRegistered, List.copyOf(badges));
    }

    public static StatRow fishMoneyRow(String classicLabel) {
        String val = extractValue(classicLabel, "--/h");
        return new StatRow(EarningsHudStack.Row.MONEY, classicLabel.startsWith("Oni") ? "Oni" : "Fishing", val, classicLabel, rod(), COLOR_MONEY, !val.startsWith("--"), false, List.of());
    }

    public static StatRow xpRow(String classicLabel) {
        String val = extractValue(classicLabel, "--/h").replace(" XP/h", "/h");
        return new StatRow(EarningsHudStack.Row.XP, classicLabel.startsWith("XP base") ? "XP base" : "XP", val, classicLabel, xpBottle(), COLOR_XP, !val.startsWith("--"), false, List.of());
    }

    public static StatRow harvestRow(String classicLabel) {
        String val = extractValue(classicLabel, "--/h");
        return new StatRow(EarningsHudStack.Row.HARVEST, "Harvest", val, classicLabel, wheat(), COLOR_HARVEST, !val.startsWith("--"), false, List.of());
    }

    private static String extractValue(String full, String fallback) {
        if (full == null || full.isEmpty()) return fallback;
        int colon = full.indexOf(": ");
        return colon >= 0 && colon + 2 < full.length() ? full.substring(colon + 2).trim() : full;
    }

    private static List<StatRow> sampleRows() {
        if (sampleRows != null) return sampleRows;
        ItemStack em = emerald(), xp = xpBottle(), wh = wheat(), sh = shard();
        var rows = List.of(
            new StatRow(EarningsHudStack.Row.MONEY, "Money", "~$12.4M/h", "Earning: ~$12.4M/h", em, COLOR_MONEY, true, false, List.of(sh)),
            new StatRow(EarningsHudStack.Row.XP, "XP", "1.25M/h", "XP (60s): 1.25M XP/h", xp, COLOR_XP, true, false, List.of()),
            new StatRow(EarningsHudStack.Row.HARVEST, "Harvest", "480K/h", "Harvest (60s): 480K/h", wh, COLOR_HARVEST, true, false, List.of()));
        if (!em.isEmpty()) sampleRows = rows;
        return rows;
    }

    public static List<StatRow> previewRowsForEditor() {
        var rows = new ArrayList<StatRow>(3);
        for (var row : ToolkitConfig.get().earningsHudOrder()) {
            rows.add(switch (row) {
                case MONEY -> cropMoneyRow(BoosterStatsManager.averageLabel(), BoosterHudOverlay.isCropMoneyRegistered(), BoosterStatsManager.voteKeyHourlyValue(System.currentTimeMillis()) > 0);
                case XP -> xpRow(XpTracker.averageLabel());
                case HARVEST -> harvestRow(CropHarvestTracker.averageLabel());
            });
        }
        return rows;
    }

    private record RowMetrics(Component label, Component value, int labelWidth, int valueWidth, int extras, int width) {}
    private record Layout(Font font, List<StatRow> rows, Style style, boolean icons, RowMetrics[] metrics,
                          int width, long measuredAt) {}

    // Keep gameplay and the full editor preview separate so legacy anchors cannot evict the live layout.
    private static Layout liveLayout, previewLayout;

    private static Layout measure(Layout previous, Font font, List<StatRow> rows, Style style, boolean icons) {
        long now = System.nanoTime();
        // Font providers may be replaced in-place during a resource reload.
        if (previous != null && previous.font == font && previous.style == style && previous.icons == icons
                && now - previous.measuredAt < 250_000_000L && previous.rows.equals(rows)) return previous;
        int width = 0, maxLabel = 0, maxValue = 0;
        var metrics = new RowMetrics[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            boolean classic = style == Style.CLASSIC;
            boolean horizontal = style == Style.HORIZONTAL;
            Component label = classic || (horizontal && icons) ? null : ToolkitTheme.uiText(row.shortLabel());
            Component value = classic ? Component.literal(row.classicLabel()) : ToolkitTheme.uiBoldText(row.value());
            int lw = label == null ? 0 : Math.round(font.width(label) * (horizontal ? .78f : .80f));
            int vw = Math.round(font.width(value) * (classic ? 1f : style == Style.CLEAN ? .90f : .88f));
            int extras = extrasW(row, icons);
            int rowWidth = vw + extras + switch (style) {
                case CLASSIC -> 6;
                case HORIZONTAL -> icons ? 12 : lw + 3;
                case PANEL -> 11 + (icons ? 13 : 0) + lw + 8 + 6;
                case CLEAN -> (icons ? 14 : 6) + lw + 4 + 2;
                case COMPACT -> (icons ? 20 : 7) + lw + 4 + 6;
            };
            metrics[i] = new RowMetrics(label, value, lw, vw, extras, rowWidth);
            if (horizontal) width += rowWidth + (i == 0 ? 10 : 9);
            else if (style == Style.PANEL) {
                maxLabel = Math.max(maxLabel, lw);
                maxValue = Math.max(maxValue, vw + extras);
                width = Math.max(96, 11 + (icons ? 13 : 0) + maxLabel + 8 + maxValue + 6);
            } else width = Math.max(width, rowWidth);
        }
        return new Layout(font, List.copyOf(rows), style, icons, metrics, width, now);
    }

    public static int baseWidth(Font font, List<StatRow> rows, Style style, boolean icons) {
        previewLayout = measure(previewLayout, font, rows, style, icons);
        return previewLayout.width;
    }

    public static int baseHeight(List<StatRow> rows, Style style) {
        return baseHeight(rows.size(), style);
    }

    private static int baseHeight(int n, Style style) {
        if (n == 0) return 0;
        return switch (style) {
            case CLEAN -> n * 14 - 2;
            case PANEL -> 6 + n * 13 - 2;
            case COMPACT -> n * 15 - 2;
            case HORIZONTAL -> 15;
            case CLASSIC -> n * 16 - 3;
        };
    }

    public static int scaledWidth(Font font, List<StatRow> rows, Style s, boolean icons, float sc) { return (int) Math.ceil(baseWidth(font, rows, s, icons) * sc); }
    public static int scaledHeight(List<StatRow> rows, Style s, float sc) { return (int) Math.ceil(baseHeight(rows, s) * sc); }
    public static int editorWidth(Minecraft mc) { var c = ToolkitConfig.get(); return scaledWidth(mc.font, previewRowsForEditor(), c.earningsHudStyle, c.earningsShowIcons, scale()); }
    public static int editorHeight() {
        var c = ToolkitConfig.get();
        return (int) Math.ceil(baseHeight(c.earningsHudOrder().size(), c.earningsHudStyle) * scale());
    }
    public static int editorX(Minecraft mc, int vw) {
        var mc2 = ModConfig.getInstance(); int ew = editorWidth(mc);
        return HudAnchor.resolveX(ToolkitConfig.get().hudAnchor("earnings"), mc2.averageX(), mc2.averageY(), mc2.averageX(), ew, ew, vw, 2, 12);
    }
    public static int editorY(int vh) {
        var mc2 = ModConfig.getInstance(); int eh = editorHeight();
        return HudAnchor.resolveY(ToolkitConfig.get().hudAnchor("earnings"), mc2.averageX(), mc2.averageY(), mc2.averageY(), eh, eh, vh, 2, 2);
    }

    public static int editorControlY(int topY, int i) {
        var style = ToolkitConfig.get().earningsHudStyle;
        if (style == Style.HORIZONTAL) return topY + Math.max(0, i) * 12;
        int pad = style == Style.PANEL ? 3 : 0;
        int step = switch (style) { case PANEL -> 13; case CLEAN -> 14; case COMPACT -> 15; default -> 16; };
        return topY + Math.round((pad + i * step + 1) * scale());
    }

    public static ScreenRectangle renderStack(GuiGraphicsExtractor g, Minecraft mc, List<StatRow> rows) {
        if (rows.isEmpty()) return null;
        var c = ToolkitConfig.get();
        float s = scale();
        liveLayout = measure(liveLayout, mc.font, rows, c.earningsHudStyle, c.earningsShowIcons);
        int w = (int) Math.ceil(liveLayout.width * s);
        int h = scaledHeight(rows, c.earningsHudStyle, s);
        var position = ModConfig.getInstance();
        var pin = c.hudAnchor("earnings");
        int savedX = position.averageX(), savedY = position.averageY();
        // Only legacy absolute coordinates infer alignment from the full editor preview.
        boolean pinned = pin != null && pin.matches(savedX, savedY);
        int previewW = pinned || savedX < 0 ? w : editorWidth(mc);
        int x = HudAnchor.resolveX(pin, savedX, savedY, savedX, w, previewW, g.guiWidth(), 2, 12);
        int y = HudAnchor.resolveY(pin, savedX, savedY, savedY, h, pinned ? h : editorHeight(), g.guiHeight(), 2, 2);
        renderRowsAt(g, liveLayout, x, y, s);
        return new ScreenRectangle(x, y, w, h);
    }

    public static void renderEditorPreview(GuiGraphicsExtractor g, Minecraft mc, int x, int y) {
        var c = ToolkitConfig.get();
        previewLayout = measure(previewLayout, mc.font, previewRowsForEditor(), c.earningsHudStyle, c.earningsShowIcons);
        renderRowsAt(g, previewLayout, x, y, scale());
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        var rows = sampleRows();
        var layout = measure(previewLayout, mc.font, rows, style, icons);
        previewLayout = layout;
        int bw = layout.width, bh = baseHeight(rows, style);
        if (bw <= 0 || bh <= 0) return;
        ToolkitTheme.previewStage(g, x, y, w, h, bw, bh, 0.45f, 0.95f, () -> renderRows(g, layout));
    }

    private static void renderRowsAt(GuiGraphicsExtractor g, Layout layout, int x, int y, float s) {
        if (layout.rows.isEmpty()) return;
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(s, s);
        renderRows(g, layout);
        g.pose().popMatrix();
    }

    private static void renderRows(GuiGraphicsExtractor g, Layout layout) {
        var font = layout.font;
        var rows = layout.rows;
        var style = layout.style;
        boolean icons = layout.icons;
        int override = ToolkitAppearance.hud().readoutColorOr(0);
        if (style == Style.CLASSIC) {
            int tc = override != 0 ? override : 0xFFFFFFFF;
            for (int i = 0; i < rows.size(); i++) {
                var r = rows.get(i); var m = layout.metrics[i]; int top = i * 16;
                BoosterHudOverlay.drawGlassPill(g, 0, top, m.width, 13, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
                g.text(font, m.value, 3, top + 2, tc, true);
                drawExtras(g, r, 5 + m.valueWidth, top + 2, icons);
            }
            return;
        }
        if (style == Style.HORIZONTAL) {
            ToolkitTheme.fillRound(g, 0, 0, layout.width, 15, 3, BG_BAR);
            int curX = 5;
            for (int i = 0; i < rows.size(); i++) {
                var r = rows.get(i); var m = layout.metrics[i];
                if (i > 0) { g.fill(curX + 4, 4, curX + 5, 11, DIVIDER); curX += 9; }
                if (icons) { ToolkitTheme.drawItem(g, r.icon(), curX, 2, 10); curX += 12; }
                else { ToolkitTheme.drawStyled(g, font, m.label, curX, 4.5f, COLOR_LABEL, 0.78f, false); curX += m.labelWidth + 3; }
                int vc = r.ready() ? (override != 0 ? override : r.accentColor()) : COLOR_MUTED;
                ToolkitTheme.drawStyled(g, font, m.value, curX, 4f, vc, 0.88f, true);
                curX += m.valueWidth;
                int ew = m.extras;
                if (ew > 0) { drawExtras(g, r, curX + 2, 3, icons); curX += ew; }
            }
            return;
        }
        if (style == Style.PANEL) {
            int w = layout.width;
            ToolkitTheme.fillRound(g, 0, 0, w, baseHeight(rows, style), 4, BG_PANEL);
            for (int i = 0; i < rows.size(); i++) {
                var r = rows.get(i); var m = layout.metrics[i]; int top = 3 + i * 13;
                if (i > 0) g.fill(6, top - 1, w - 6, top, DIVIDER);
                g.fill(6, top + 1, 8, top + 10, r.accentColor());
                int curX = 11;
                if (icons) { ToolkitTheme.drawItem(g, r.icon(), curX, top, 10); curX += 13; }
                ToolkitTheme.drawStyled(g, font, m.label, curX, top + 2f, COLOR_LABEL, 0.80f, false);
                int ew = m.extras, vw = m.valueWidth, vx = w - 6 - ew - vw;
                ToolkitTheme.drawStyled(g, font, m.value, vx, top + 1.5f, r.ready() ? (override != 0 ? override : COLOR_VALUE) : COLOR_MUTED, 0.88f, true);
                if (ew > 0) drawExtras(g, r, vx + vw + 3, top + 1, icons);
            }
            return;
        }
        boolean clean = style == Style.CLEAN;
        float vs = clean ? 0.90f : 0.88f;
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i); var m = layout.metrics[i]; int top = i * (clean ? 14 : 15);
            if (!clean) {
                ToolkitTheme.fillRound(g, 0, top, m.width, 13, 3, BG_STRIP);
                g.fill(3, top + 3, 5, top + 10, r.accentColor());
            }
            int tx = clean ? (icons ? 14 : 6) : (icons ? 20 : 7);
            if (icons) ToolkitTheme.drawItem(g, r.icon(), clean ? 0 : 7, top + 1, 10);
            else if (clean) g.fill(0, top + 2, 2, top + 10, r.accentColor());
            ToolkitTheme.drawStyled(g, font, m.label, tx, top + (clean ? 2.5f : 3f), COLOR_LABEL, 0.80f, clean);
            int vx = tx + m.labelWidth + 4;
            int vc = r.ready() ? (override != 0 ? override : (clean ? r.accentColor() : COLOR_VALUE)) : COLOR_MUTED;
            ToolkitTheme.drawStyled(g, font, m.value, vx, top + (clean ? 2f : 2.5f), vc, vs, true);
            drawExtras(g, r, vx + m.valueWidth + 3, top + (clean ? 1 : 2), icons);
        }
    }

    private static int extrasW(StatRow r, boolean icons) { return (r.cropUnregistered() ? 7 : 0) + (icons && !r.badges().isEmpty() ? 3 + r.badges().size() * 10 : 0); }

    private static void drawExtras(GuiGraphicsExtractor g, StatRow r, int x, int y, boolean icons) {
        if (r.cropUnregistered()) { g.fill(x + 1, y + 3, x + 4, y + 6, COLOR_WARN); x += 7; }
        if (icons) for (var b : r.badges()) { ToolkitTheme.drawItem(g, b, x, y, 9); x += 10; }
    }

    public static void renderDetails(GuiGraphicsExtractor g, Font font, List<IncomeDetail> lines, int anchorX, int anchorY, ScreenRectangle bounds) {
        var c = ToolkitConfig.get();
        Style style = c.earningsHudStyle; boolean icons = c.earningsShowIcons, shadow = style == Style.CLEAN || style == Style.CLASSIC;
        float s = scale();
        double totalRate = lines.stream().mapToDouble(l -> Math.max(0, l.rate())).sum();
        boolean showShare = lines.size() > 1 && totalRate > 0;
        int prefixW = 12 + (icons ? 13 : 0), baseW = 148, baseH = lines.isEmpty() ? 20 : 12;
        for (int i = 0; i < lines.size(); i++) {
            var l = lines.get(i);
            baseW = Math.max(baseW, prefixW + (int) Math.ceil(font.width(l.label()) * 0.80f) + 12 + (int) Math.ceil(font.width(l.value()) * 0.86f) + 7);
            if (!l.formula().isEmpty()) baseW = Math.max(baseW, prefixW + (int) Math.ceil(font.width(l.formula()) * 0.68f) + (showShare ? 22 : 0) + 7);
            baseH += (l.formula().isEmpty() ? 12 : 20) + (i > 0 ? 5 : 0);
        }
        baseW = Math.min(baseW, Math.max(90, (int) ((g.guiWidth() - 4) / s)));
        int sw = (int) Math.ceil(baseW * s), sh = (int) Math.ceil(baseH * s);
        int left = Math.clamp(anchorX, 2, Math.max(2, g.guiWidth() - sw - 2));
        int below = bounds != null ? bounds.bottom() + 3 : anchorY + 14;
        int above = (bounds != null ? bounds.top() : anchorY) - sh - 3;
        int lastTop = Math.max(2, g.guiHeight() - sh - 2);
        int top = below <= lastTop ? below : (above >= 2 ? above : lastTop);
        g.pose().pushMatrix(); g.pose().translate(left, top); g.pose().scale(s, s);
        if (style == Style.CLASSIC) BoosterHudOverlay.drawGlassCard(g, 0, 0, baseW, baseH, 0xEC0B0D12, BoosterHudOverlay.HUD_CARD_BORDER);
        else { ToolkitTheme.fillRound(g, 1, 2, baseW, baseH, 4, DETAIL_SHADOW); ToolkitTheme.fillRound(g, 0, 0, baseW, baseH, 4, style == Style.CLEAN ? BG_DETAIL_CLEAN : BG_DETAIL_CARD); }
        if (lines.isEmpty()) { ToolkitTheme.drawText(g, font, "Waiting for income data", 7, 6, COLOR_LABEL, 0.80f, shadow); g.pose().popMatrix(); return; }
        int curY = 6;
        for (int i = 0; i < lines.size(); i++) {
            var l = lines.get(i); int rh = l.formula().isEmpty() ? 12 : 20;
            if (i > 0) g.fill(7, curY - 3, baseW - 7, curY - 2, DIVIDER);
            g.fill(7, curY + 1, 9, curY + rh - 1, l.accentColor());
            int tx = 12;
            if (icons && !l.icon().isEmpty()) { ToolkitTheme.drawItem(g, l.icon(), tx, curY + (l.formula().isEmpty() ? 1 : 2), 10); tx += 13; }
            int vw = Math.round(font.width(l.value()) * 0.86f), vx = baseW - 7 - vw;
            ToolkitTheme.drawText(g, font, font.substrByWidth(Component.literal(l.label()), (int) (Math.max(20, vx - tx - 6) / 0.80f)).getString(), tx, curY + 2f, COLOR_LABEL, 0.80f, shadow);
            ToolkitTheme.drawBoldText(g, font, l.value(), vx, curY + 1.5f, COLOR_VALUE, 0.88f, true);
            if (!l.formula().isEmpty()) {
                String share = showShare ? Math.round(l.rate() / totalRate * 100.0) + "%" : "";
                int shW = share.isEmpty() ? 0 : Math.round(font.width(share) * 0.68f) + 6;
                ToolkitTheme.drawText(g, font, font.substrByWidth(Component.literal(l.formula()), (int) (Math.max(20, baseW - 7 - tx - shW) / 0.68f)).getString(), tx, curY + 12.5f, COLOR_MUTED, 0.68f, shadow);
                if (!share.isEmpty()) ToolkitTheme.drawText(g, font, share, baseW - 7 - Math.round(font.width(share) * 0.68f), curY + 12.5f, l.accentColor(), 0.68f, shadow);
            }
            curY += rh + 5;
        }
        g.pose().popMatrix();
    }
}
