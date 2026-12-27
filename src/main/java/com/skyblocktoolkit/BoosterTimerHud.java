package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import com.moneybooster.BoosterTimers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Styled renderer for the Money & XP Booster timer HUD. */
public final class BoosterTimerHud {
    public enum Style {
        CARD("Unified card", "Remaining time above a progress bar"),
        DIAL("Countdown dial", "A circular timer with the boost and time stacked beside it"),
        CLEAN("Clean text", "Borderless icon, text & slim bar"),
        COMPACT("Slim strips", "Tinted pill with progress fill"),
        PILL("Badge pill", "Compact multiplier & timer badge"),
        CLASSIC("Classic bar", "Original segmented boss bar");
        public final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) { case "DIAL" -> DIAL; case "CLEAN" -> CLEAN; case "COMPACT" -> COMPACT; case "PILL" -> PILL; case "CLASSIC" -> CLASSIC; default -> CARD; };
        }
    }

    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BORDER_GLASS = 0x26FFFFFF, COLOR_VALUE = 0xFFF5F7FB, COLOR_MUTED = 0xFF9BA3B5;
    // A clockwise ring in GUI pixels. Keep the geometry out of the render loop.
    private static final int[] DIAL_X = new int[24], DIAL_Y = new int[24];
    static {
        for (int i = 0; i < DIAL_X.length; i++) {
            double angle = i * Math.PI * 2 / DIAL_X.length;
            DIAL_X[i] = (int) Math.round(8 * Math.sin(angle));
            DIAL_Y[i] = (int) Math.round(-8 * Math.cos(angle));
        }
    }

    private static ItemStack iconFor(BoosterTimers.Type type) {
        return ToolkitTheme.iconStack(type == BoosterTimers.Type.MONEY ? Items.EMERALD : Items.EXPERIENCE_BOTTLE);
    }

    private record Parsed(String prefix, String mult, String duration, boolean ending) {}
    private static Parsed parse(String label) {
        String clean = ToolkitTheme.stripFormatting(label);
        boolean ending = clean.contains("ending");
        String core = clean.replace(" · ending", "").replace("· ending", "").trim();
        int colon = core.indexOf(':');
        String prefix = colon > 0 ? core.substring(0, colon).trim() : core;
        String dur = colon > 0 && colon + 1 < core.length() ? core.substring(colon + 1).trim() : "";
        int plus = prefix.indexOf('+');
        return new Parsed(prefix, plus >= 0 ? prefix.substring(plus).trim() : prefix, dur, ending);
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY, String label, float progress, BoosterTimers.Type type, boolean reminder) {
        var cfg = ToolkitConfig.get();
        renderStyled(g, mc, barX, barY, label, progress, type, reminder, cfg.boosterHudStyle, cfg.boosterShowIcons);
    }

    public static void renderStyled(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY, String label, float progress, BoosterTimers.Type type, boolean reminder, Style style, boolean showIcons) {
        if (style == Style.CLASSIC) { BoosterHudOverlay.renderClassicTimerBar(g, mc, barX, barY, label, progress, type, reminder); return; }
        Font font = mc.font;
        var p = parse(label);
        boolean money = type == BoosterTimers.Type.MONEY;
        int accent = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        int track = money ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK;
        int baseTw = ToolkitAppearance.hud().timerWidth();
        int w, h, x, y;
        if (style == Style.DIAL) {
            x = barX + 2;
            y = barY - 10;
            ToolkitTheme.fillRound(g, x, y, 20, 20, 10, BG_CARD);
            int steps = Math.round(progress * DIAL_X.length);
            for (int i = 0; i < DIAL_X.length; i++) {
                int dx = x + 9 + DIAL_X[i], dy = y + 9 + DIAL_Y[i];
                g.fill(dx, dy, dx + 2, dy + 2, i < steps ? accent : track);
            }
            if (showIcons) ToolkitTheme.drawItem(g, iconFor(type), x + 5, y + 5, 10);
            else ToolkitTheme.drawText(g, font, money ? "$" : "XP", x + (money ? 8 : 5), y + 6, accent, .8f, true);
            int max = Math.max(24, baseTw - 26);
            String prefix = font.plainSubstrByWidth(p.prefix(), (int) (max / .7f));
            ToolkitTheme.drawText(g, font, prefix, x + 24, y + 1, accent, .7f, true);
            String time = p.duration() + (p.ending() ? " !" : "");
            ToolkitTheme.drawText(g, font, font.plainSubstrByWidth(time, max), x + 24, y + 10, COLOR_VALUE, 1f, true);
            if (reminder) reminderOutline(g, x - 1, y - 1, 22, 22, accent);
            return;
        }
        if (style == Style.PILL) {
            int multW = (int) Math.ceil(font.width(p.mult()) * 0.78f), durW = (int) Math.ceil(font.width(p.duration()) * 0.84f);
            w = Math.max(66, 12 + (showIcons ? 12 : 0) + multW + 6 + durW); h = 16;
            x = barX + (baseTw - w) / 2; y = barY - 8;
            ToolkitTheme.fillRound(g, x, y, w, h, 4, BG_CARD);
            ToolkitTheme.outlineRound(g, x, y, w, h, 4, BORDER_GLASS);
            int tx = x + 5;
            if (showIcons) { ToolkitTheme.drawItem(g, iconFor(type), tx, y + 2, 9); tx += 11; }
            ToolkitTheme.drawText(g, font, p.mult(), tx, y + 3.5f, accent, 0.78f, false);
            ToolkitTheme.drawText(g, font, p.duration(), x + w - 5 - durW, y + 3.2f, COLOR_VALUE, 0.84f, false);
            ToolkitTheme.progressBar(g, x + 5, y + h - 3, w - 10, 2, 0, progress, track, accent);
        } else if (style == Style.CLEAN) {
            w = Math.max(108, baseTw + 4); h = 15; x = barX + (baseTw - w) / 2; y = barY - 9;
            int tx = x;
            if (showIcons) { ToolkitTheme.drawItem(g, iconFor(type), tx, y, 9); tx += 11; }
            String right = p.ending() ? p.duration() + " · ending" : p.duration();
            int rightW = (int) Math.ceil(font.width(right) * 0.80f);
            String left = font.plainSubstrByWidth(p.prefix(), (int) (Math.max(18, x + w - rightW - tx - 4) / 0.78f));
            ToolkitTheme.drawText(g, font, left, tx, y + 1.5f, accent, 0.78f, true);
            ToolkitTheme.drawText(g, font, right, x + w - rightW, y + 1.5f, COLOR_VALUE, 0.80f, true);
            ToolkitTheme.progressBar(g, x, y + 11, w, 2, 0, progress, 0x60000000 | (track & 0xFFFFFF), accent);
            if (reminder) reminderOutline(g, x - 2, y - 1, w + 4, h, accent);
            return;
        } else {
            boolean card = style == Style.CARD;
            w = Math.max(114, baseTw + 10); h = card ? 19 : 15; x = barX + (baseTw - w) / 2; y = barY - (card ? 10 : 8);
            ToolkitTheme.fillRound(g, x, y, w, h, 3, card ? BG_CARD : BG_STRIP);
            if (card) ToolkitTheme.outlineRound(g, x, y, w, h, 3, BORDER_GLASS);
            else {
                int fw = Math.clamp(Math.round((w - 4) * progress), 0, w - 4);
                if (fw > 0) ToolkitTheme.fillRound(g, x + 3, y + 1, fw, h - 2, 2, 0x2E000000 | (accent & 0xFFFFFF));
            }
            g.fill(x + 1, y + (card ? 3 : 2), x + 3, y + h - (card ? 3 : 2), accent);
            int tx = x + 6;
            if (showIcons) { ToolkitTheme.drawItem(g, iconFor(type), tx, y + 2, card ? 9 : 10); tx += card ? 11 : 12; }
            String right = p.ending() ? p.duration() + " !" : p.duration();
            float ls = card ? 0.76f : 0.78f, rs = card ? 0.80f : 0.82f;
            int rightW = (int) Math.ceil(font.width(right) * rs);
            String left = font.plainSubstrByWidth(p.prefix(), (int) (Math.max(18, x + w - 5 - rightW - tx - 4) / ls));
            ToolkitTheme.drawText(g, font, left, tx, y + (card ? 3.5f : 4f), accent, ls, false);
            ToolkitTheme.drawText(g, font, right, x + w - 5 - rightW, y + (card ? 3.2f : 3.8f), card && p.ending() ? COLOR_MUTED : COLOR_VALUE, rs, false);
            if (card) ToolkitTheme.progressBar(g, x + 6, y + h - 5, w - 12, 3, 1, progress, track, accent);
        }
        if (reminder) reminderOutline(g, x, y, w, h, accent);
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int width, int height, boolean showIcons) {
        int baseW = style == Style.PILL ? 92 : 124, barX = (baseW - 104) / 2;
        ToolkitTheme.previewStage(g, x, y, width, height, baseW, 44, 0.45f, 0.95f, () -> {
            renderStyled(g, mc, barX, 11, "Money +39%: §f0m 42s", 0.72f, BoosterTimers.Type.MONEY, false, style, showIcons);
            renderStyled(g, mc, barX, 34, "XP +150%: §f2m 10s", 0.85f, BoosterTimers.Type.XP, false, style, showIcons);
        });
    }

    private static void reminderOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
        int alpha = 28 + (int) (16 * (1 + Math.sin(System.currentTimeMillis() / 500.0)));
        g.outline(x - 1, y - 1, w + 2, h + 2, (alpha << 24) | (accent & 0xFFFFFF));
    }
}
