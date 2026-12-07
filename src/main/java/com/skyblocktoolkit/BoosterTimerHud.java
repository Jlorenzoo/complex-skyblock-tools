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
        CARD("Unified card", "Sleek glass card with progress bar"),
        CLEAN("Clean text", "Borderless icon, text & slim bar"),
        COMPACT("Slim strips", "Tinted pill with progress fill"),
        PILL("Badge pill", "Compact multiplier & timer badge"),
        CLASSIC("Classic bar", "Original segmented boss bar");

        public final String label;
        public final String description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String value) {
            if (value == null) return CARD;
            return switch (value) {
                case "CLEAN" -> CLEAN;
                case "COMPACT" -> COMPACT;
                case "PILL" -> PILL;
                case "CLASSIC" -> CLASSIC;
                default -> CARD;
            };
        }
    }

    private static final int BG_CARD = 0xC20C0F15;
    private static final int BG_STRIP = 0xA80C0F15;
    private static final int BORDER_GLASS = 0x26FFFFFF;
    private static final int COLOR_VALUE = 0xFFF5F7FB;
    private static final int COLOR_MUTED = 0xFF9BA3B5;
    private static final int ICON_SIZE = 10;

    private static ItemStack moneyIcon, xpIcon;

    private static ItemStack iconFor(BoosterTimers.Type type) {
        if (type == BoosterTimers.Type.MONEY) {
            return moneyIcon != null ? moneyIcon : (moneyIcon = new ItemStack(Items.EMERALD));
        }
        return xpIcon != null ? xpIcon : (xpIcon = new ItemStack(Items.EXPERIENCE_BOTTLE));
    }

    private record ParsedLabel(String prefix, String multiplier, String duration, boolean ending) {}

    private static ParsedLabel parse(String label) {
        String clean = stripFormatting(label);
        boolean ending = clean.contains("ending");
        String core = clean.replace(" · ending", "").replace("· ending", "").trim();
        int colon = core.indexOf(':');
        String prefix = colon > 0 ? core.substring(0, colon).trim() : core;
        String duration = colon > 0 && colon + 1 < core.length() ? core.substring(colon + 1).trim() : "";
        int plus = prefix.indexOf('+');
        String mult = plus >= 0 ? prefix.substring(plus).trim() : prefix;
        return new ParsedLabel(prefix, mult, duration, ending);
    }

    private static String stripFormatting(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            out.append(s.charAt(i));
        }
        return out.toString();
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY,
                              String label, float progress, BoosterTimers.Type type, boolean reminder) {
        var cfg = ToolkitConfig.get();
        renderStyled(g, mc, barX, barY, label, progress, type, reminder, cfg.boosterHudStyle, cfg.boosterShowIcons);
    }

    public static void renderStyled(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY,
                                    String label, float progress, BoosterTimers.Type type, boolean reminder,
                                    Style style, boolean showIcons) {
        if (style == Style.CLASSIC) {
            BoosterHudOverlay.renderClassicTimerBar(g, mc, barX, barY, label, progress, type, reminder);
            return;
        }
        switch (style) {
            case CARD -> renderCard(g, mc.font, barX, barY, label, progress, type, reminder, showIcons);
            case CLEAN -> renderClean(g, mc.font, barX, barY, label, progress, type, reminder, showIcons);
            case COMPACT -> renderCompact(g, mc.font, barX, barY, label, progress, type, reminder, showIcons);
            case PILL -> renderPill(g, mc.font, barX, barY, label, progress, type, reminder, showIcons);
            case CLASSIC -> BoosterHudOverlay.renderClassicTimerBar(g, mc, barX, barY, label, progress, type, reminder);
        }
    }

    /** Renders a live scaled preview of Money & XP booster timers inside a settings preview stage. */
    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style,
                                          int x, int y, int width, int height, boolean showIcons) {
        int baseW = style == Style.PILL ? 92 : 124;
        int baseH = 44;
        float fit = Math.min((width - 8f) / baseW, (height - 6f) / baseH);
        fit = Math.clamp(fit, 0.45f, 0.95f);
        float drawX = x + (width - baseW * fit) / 2f;
        float drawY = y + (height - baseH * fit) / 2f;
        int barX = (baseW - 104) / 2;
        g.pose().pushMatrix();
        g.pose().translate(drawX, drawY);
        g.pose().scale(fit, fit);
        renderStyled(g, mc, barX, 11, "Money +39%: §f0m 42s", 0.72f, BoosterTimers.Type.MONEY, false, style, showIcons);
        renderStyled(g, mc, barX, 34, "XP +150%: §f2m 10s", 0.85f, BoosterTimers.Type.XP, false, style, showIcons);
        g.pose().popMatrix();
    }

    private static void renderCard(GuiGraphicsExtractor g, Font font, int barX, int barY,
                                   String label, float progress, BoosterTimers.Type type,
                                   boolean reminder, boolean showIcons) {
        var parsed = parse(label);
        boolean money = type == BoosterTimers.Type.MONEY;
        int accent = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        int track = money ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK;
        int w = Math.max(114, ToolkitAppearance.hud().timerWidth() + 10);
        int h = 19;
        int x = barX + (ToolkitAppearance.hud().timerWidth() - w) / 2;
        int y = barY - 10;

        ToolkitTheme.fillRound(g, x, y, w, h, 3, BG_CARD);
        ToolkitTheme.outlineRound(g, x, y, w, h, 3, BORDER_GLASS);
        g.fill(x + 1, y + 3, x + 3, y + h - 3, accent);

        int tx = x + 6;
        if (showIcons) {
            drawScaledItem(g, iconFor(type), tx, y + 2, 9);
            tx += 11;
        }
        String rightText = parsed.ending() ? parsed.duration() + " !" : parsed.duration();
        int rightW = (int) Math.ceil(font.width(rightText) * 0.80f);
        int leftMax = Math.max(20, x + w - 5 - rightW - tx - 4);
        String leftClipped = font.plainSubstrByWidth(parsed.prefix(), (int) (leftMax / 0.76f));
        drawScaledText(g, font, leftClipped, tx, y + 3.5f, accent, 0.76f, false);
        drawScaledText(g, font, rightText, x + w - 5 - rightW, y + 3.2f,
                parsed.ending() ? COLOR_MUTED : COLOR_VALUE, 0.80f, false);

        int bx = x + 6;
        int bw = w - 12;
        int by = y + h - 5;
        ToolkitTheme.fillRound(g, bx, by, bw, 3, 1, track);
        int fw = Math.clamp(Math.round(bw * progress), 0, bw);
        if (fw > 0) ToolkitTheme.fillRound(g, bx, by, fw, 3, 1, accent);
        drawReminderOutline(g, x, y, w, h, accent, reminder);
    }

    private static void renderClean(GuiGraphicsExtractor g, Font font, int barX, int barY,
                                    String label, float progress, BoosterTimers.Type type,
                                    boolean reminder, boolean showIcons) {
        var parsed = parse(label);
        boolean money = type == BoosterTimers.Type.MONEY;
        int accent = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        int track = 0x60000000 | ((money ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK) & 0xFFFFFF);
        int w = Math.max(108, ToolkitAppearance.hud().timerWidth() + 4);
        int x = barX + (ToolkitAppearance.hud().timerWidth() - w) / 2;
        int y = barY - 9;

        int tx = x;
        if (showIcons) {
            drawScaledItem(g, iconFor(type), tx, y, 9);
            tx += 11;
        }
        String rightText = parsed.ending() ? parsed.duration() + " · ending" : parsed.duration();
        int rightW = (int) Math.ceil(font.width(rightText) * 0.80f);
        int leftMax = Math.max(18, x + w - rightW - tx - 4);
        String leftClipped = font.plainSubstrByWidth(parsed.prefix(), (int) (leftMax / 0.78f));
        drawScaledText(g, font, leftClipped, tx, y + 1.5f, accent, 0.78f, true);
        drawScaledText(g, font, rightText, x + w - rightW, y + 1.5f, COLOR_VALUE, 0.80f, true);

        int by = y + 11;
        g.fill(x, by, x + w, by + 2, track);
        int fw = Math.clamp(Math.round(w * progress), 0, w);
        if (fw > 0) g.fill(x, by, x + fw, by + 2, accent);
        drawReminderOutline(g, x - 2, y - 1, w + 4, 15, accent, reminder);
    }

    private static void renderCompact(GuiGraphicsExtractor g, Font font, int barX, int barY,
                                      String label, float progress, BoosterTimers.Type type,
                                      boolean reminder, boolean showIcons) {
        var parsed = parse(label);
        boolean money = type == BoosterTimers.Type.MONEY;
        int accent = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        int w = Math.max(114, ToolkitAppearance.hud().timerWidth() + 10);
        int h = 15;
        int x = barX + (ToolkitAppearance.hud().timerWidth() - w) / 2;
        int y = barY - 8;

        ToolkitTheme.fillRound(g, x, y, w, h, 3, BG_STRIP);
        int fw = Math.clamp(Math.round((w - 4) * progress), 0, w - 4);
        if (fw > 0) {
            int fillTint = 0x2E000000 | (accent & 0xFFFFFF);
            ToolkitTheme.fillRound(g, x + 3, y + 1, fw, h - 2, 2, fillTint);
        }
        g.fill(x + 1, y + 2, x + 3, y + h - 2, accent);

        int tx = x + 6;
        if (showIcons) {
            drawScaledItem(g, iconFor(type), tx, y + 2, ICON_SIZE);
            tx += 12;
        }
        String rightText = parsed.ending() ? parsed.duration() + " !" : parsed.duration();
        int rightW = (int) Math.ceil(font.width(rightText) * 0.82f);
        int leftMax = Math.max(18, x + w - 5 - rightW - tx - 4);
        String leftClipped = font.plainSubstrByWidth(parsed.prefix(), (int) (leftMax / 0.78f));
        drawScaledText(g, font, leftClipped, tx, y + 4f, accent, 0.78f, false);
        drawScaledText(g, font, rightText, x + w - 5 - rightW, y + 3.8f, COLOR_VALUE, 0.82f, false);
        drawReminderOutline(g, x, y, w, h, accent, reminder);
    }

    private static void renderPill(GuiGraphicsExtractor g, Font font, int barX, int barY,
                                   String label, float progress, BoosterTimers.Type type,
                                   boolean reminder, boolean showIcons) {
        var parsed = parse(label);
        boolean money = type == BoosterTimers.Type.MONEY;
        int accent = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        int track = money ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK;

        int iconW = showIcons ? 12 : 0;
        int multW = (int) Math.ceil(font.width(parsed.multiplier()) * 0.78f);
        int durW = (int) Math.ceil(font.width(parsed.duration()) * 0.84f);
        int w = Math.max(66, 12 + iconW + multW + 6 + durW);
        int h = 16;
        int x = barX + (ToolkitAppearance.hud().timerWidth() - w) / 2;
        int y = barY - 8;

        ToolkitTheme.fillRound(g, x, y, w, h, 4, BG_CARD);
        ToolkitTheme.outlineRound(g, x, y, w, h, 4, BORDER_GLASS);

        int tx = x + 5;
        if (showIcons) {
            drawScaledItem(g, iconFor(type), tx, y + 2, 9);
            tx += 11;
        }
        drawScaledText(g, font, parsed.multiplier(), tx, y + 3.5f, accent, 0.78f, false);
        drawScaledText(g, font, parsed.duration(), x + w - 5 - durW, y + 3.2f, COLOR_VALUE, 0.84f, false);

        int bx = x + 5;
        int bw = w - 10;
        int by = y + h - 3;
        g.fill(bx, by, bx + bw, by + 2, track);
        int fw = Math.clamp(Math.round(bw * progress), 0, bw);
        if (fw > 0) g.fill(bx, by, bx + fw, by + 2, accent);
        drawReminderOutline(g, x, y, w, h, accent, reminder);
    }

    private static void drawReminderOutline(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                            int accent, boolean reminder) {
        if (!reminder) return;
        int alpha = 28 + (int) (16 * (1 + Math.sin(System.currentTimeMillis() / 500.0)));
        g.outline(x - 1, y - 1, w + 2, h + 2, (alpha << 24) | (accent & 0xFFFFFF));
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text, float x, float y,
                                       int color, float scale, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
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
}
