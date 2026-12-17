package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import static com.skyblocktoolkit.ChestHaulLayout.*;

/** A narrow, dark overlay with a continuous rim around the original container and its two wings. */
final class ChestHaulIntegrated {
    private static final int BODY = 0xb41d2029, EDGE_DARK = 0xff16191f, RIM = 0xff626c7c, RIM_INNER = 0xff3d4654;
    private static final int DIVIDER = 0xff414955, TEXT = 0xfff3f4f8, MUTED = 0xffc5ccdc, META = 0xffaeb9ca;
    private static final int POSITIVE = 0xffb9f2c9, NEGATIVE = 0xffffa4ae;
    private static final int[] JOIN = { 0xff242832, 0xff595c69, 0xff82828b };
    private static final int[] ICON_WELLS = { 0x29e2ac45, 0x326cbb8d, 0x2d72afc9 };
    private static final String[] LABELS = { "Shop", "Boosters", "Players" };

    private ChestHaulIntegrated() {}

    static void frame(GuiGraphicsExtractor g, Panels p, int containerHeight) {
        boolean left = p.left().visible(), right = p.right().visible();
        if (!left && !right) return;
        // Render above the existing screen chrome, touching only its outer three pixels.
        int innerLeft = p.left().x() + p.left().width(), innerRight = p.right().x();
        int x = left ? p.left().x() : innerRight;
        int end = right ? p.right().x() + p.right().width() : innerLeft;
        int top = p.top(), bottom = p.bottom();
        boolean separate = p.height() > containerHeight;
        if (left) {
            g.fill(p.left().x(), top, innerLeft, bottom, BODY);
            g.fill(p.left().x(), top + 2, p.left().x() + 1, bottom - 2, RIM_INNER);
            if (separate) strip(g, x, innerLeft, top, bottom);
            else join(g, innerLeft, top, bottom, false);
        }
        if (right) {
            g.fill(innerRight, top, end, bottom, BODY);
            g.fill(end - 1, top + 2, end, bottom - 2, RIM_INNER);
            if (separate) strip(g, innerRight, end, top, bottom);
            else join(g, innerRight, top, bottom, true);
        }
        if (separate) return;
        // When only one side fits, preserve the native frame along the other side.
        if (left != right) {
            if (left) end += 3;
            else x -= 3;
        }
        strip(g, x, end, top, bottom);
    }

    private static void join(GuiGraphicsExtractor g, int x, int top, int bottom, boolean right) {
        for (int i = 0; i < JOIN.length; i++) {
            int px = right ? x - i - 1 : x + i;
            g.fill(px, top + 3, px + 1, bottom - 3, JOIN[i]);
        }
    }

    private static void strip(GuiGraphicsExtractor g, int x, int end, int top, int bottom) {
        g.fill(x, top, end, top + 1, EDGE_DARK);
        g.fill(x, top + 1, end, top + 2, RIM);
        g.fill(x, top + 2, end, top + 3, RIM_INNER);
        g.fill(x, bottom - 3, end, bottom - 2, RIM_INNER);
        g.fill(x, bottom - 2, end, bottom - 1, 0xff4b5464);
        g.fill(x, bottom - 1, end, bottom, EDGE_DARK);
    }

    static void previewFrame(GuiGraphicsExtractor g, Rail rail, int height) {
        g.fill(rail.x(), 0, rail.x() + rail.width(), height, BODY);
        strip(g, rail.x(), rail.x() + rail.width(), 0, height);
    }

    static void header(GuiGraphicsExtractor g, Font f, Rail rail, int top, String title, ItemStack icon, String count, boolean icons) {
        int x = rail.x() + 8, end = rail.x() + rail.width() - 8;
        if (icons && rail.width() >= 82) {
            ToolkitTheme.fillRound(g, x, top + 9, 17, 17, 3, 0x27b57596);
            ToolkitTheme.outlineRound(g, x, top + 9, 17, 17, 3, 0x55b590a7);
            ToolkitTheme.drawItem(g, icon, x + 2, top + 11, 12);
            x += 22;
        }
        fit(g, f, title, x, top + 9, end - x, TEXT, .96f, true);
        fit(g, f, count, x, top + 22, end - x, MUTED, .77f);
        g.fill(rail.x() + 8, top + 36, end, top + 37, DIVIDER);
    }

    static void row(GuiGraphicsExtractor g, Font f, Panels p, Rail rail, int i, ItemStack icon, boolean icons, String value, String boost, boolean partial) {
        int step = Math.min(22, (p.summaryY() - p.metricsY() - 4) / 3);
        int x = rail.x() + 8, end = rail.x() + rail.width() - 8, w = end - x;
        int y = p.metricsY() + i * step, h = step - 3, cy = y + h / 2;
        boolean boosted = i == 1;
        ToolkitTheme.fillRound(g, x, y, w, h, 3, boosted ? 0x2284b49b : 0x137586a3);
        if (boosted) ToolkitTheme.outlineRound(g, x, y, w, h, 3, 0x5993baa8);
        int labelX = x + 5;
        if (icons && rail.width() >= 84) {
            int well = Math.min(13, h - 2);
            ToolkitTheme.fillRound(g, x + 3, cy - well / 2, well, well, 2, ICON_WELLS[i]);
            ToolkitTheme.drawItem(g, icon, x + 4, cy - well / 2 + 1, well - 2);
            labelX = x + 19;
        }
        int valueWidth = Math.max(12, Math.min((end - labelX) / 2, (int) Math.ceil(width(f, value, false) * .96)));
        int right = end - 5;
        int leftWidth = right - valueWidth - 3 - labelX;
        if (boosted && !boost.isEmpty()) {
            fit(g, f, LABELS[i], labelX, cy - 7, leftWidth, TEXT, .88f);
            fit(g, f, boost, labelX, cy + 2, leftWidth, MUTED, .65f);
        } else {
            fit(g, f, LABELS[i], labelX, cy - 5, leftWidth, TEXT, .88f);
        }
        right(g, f, value, right, cy - 5, valueWidth, partial ? MUTED : boosted ? POSITIVE : TEXT, .96f);
    }

    static void refresh(GuiGraphicsExtractor g, Font f, Rail rail, int y, String shop, String player) {
        int x = rail.x() + 8, end = rail.x() + rail.width() - 8, w = end - x;
        fit(g, f, "Last refresh", x, y + 6, w, MUTED, .67f);
        fit(g, f, "Shop", x, y + 15, w / 3, META, .64f);
        fit(g, f, "Player", x, y + 23, w / 3, META, .64f);
        right(g, f, shop, end - 4, y + 15, 2 * w / 3 - 6, MUTED, .66f);
        right(g, f, player, end - 4, y + 23, 2 * w / 3 - 6, MUTED, .66f);
    }

    static void profit(GuiGraphicsExtractor g, Font f, Rail rail, int y, String value, String cost, int sign) {
        int x = rail.x() + 8, end = rail.x() + rail.width() - 8, w = end - x;
        g.fill(rail.x() + 2, y, rail.x() + rail.width() - 1, y + 1, DIVIDER);
        fit(g, f, "Profit vs shops", x, y + 5, w / 2 - 4, TEXT, .92f, true);
        right(g, f, value, end - 4, y + 5, w - w / 2 - 4, sign < 0 ? NEGATIVE : sign > 0 ? POSITIVE : MUTED, 1f, true);
        fit(g, f, cost, x, y + 20, w, MUTED, .72f);
    }

    static void footer(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String text, boolean add, boolean active, boolean hot) {
        int fill = !active ? 0xff252a33 : add ? (hot ? 0xff513646 : 0xff362731) : (hot ? 0xff363e4d : 0xff292f3a);
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, add ? 0xff674a5b : 0xff444e5f);
        float scale = scale(f, text, w - 8, .91f, true);
        fit(g, f, text, x + Math.round((w - width(f, text, true) * scale) / 2), y + (h - 10) / 2, w - 8,
            !active ? META : add ? 0xffffd0df : TEXT, scale, true);
    }

    static Button action(String title, Runnable click, ActionBounds bounds, boolean add, boolean docked) {
        return new FooterButton(title, click, bounds, add, docked ? INTEGRATED_FOOTER_H : BUTTON_H);
    }

    private static final class FooterButton extends Button {
        private final boolean add;

        FooterButton(String title, Runnable click, ActionBounds bounds, boolean add, int height) {
            super(bounds.x(), bounds.y(), bounds.width(), height, Component.literal(title), ignore -> click.run(), DEFAULT_NARRATION);
            this.add = add;
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
            footer(g, Minecraft.getInstance().font, getX(), getY(), getWidth(), getHeight(),
                getMessage().getString(), add, active, isHoveredOrFocused());
        }
    }

    /** Measure the same bundled typeface that the drawing code uses, never the active vanilla font. */
    private static int width(Font f, String text, boolean bold) {
        return f.width(bold ? ToolkitTheme.uiBoldText(text) : ToolkitTheme.uiText(text));
    }

    private static float scale(Font f, String text, int maxWidth, float base, boolean bold) {
        return Math.min(base, (float) Math.max(1, maxWidth) / Math.max(1, width(f, text, bold)));
    }

    private static void right(GuiGraphicsExtractor g, Font f, String value, int x, int y, int maxWidth, int color, float base) {
        right(g, f, value, x, y, maxWidth, color, base, false);
    }

    private static void right(GuiGraphicsExtractor g, Font f, String value, int x, int y, int maxWidth, int color, float base, boolean bold) {
        float s = scale(f, value, maxWidth, base, bold);
        fit(g, f, value, x - Math.round(width(f, value, bold) * s), y, maxWidth, color, s, bold);
    }

    private static void fit(GuiGraphicsExtractor g, Font f, String value, int x, int y, int maxWidth, int color, float base) {
        fit(g, f, value, x, y, maxWidth, color, base, false);
    }

    private static void fit(GuiGraphicsExtractor g, Font f, String value, int x, int y, int maxWidth, int color, float base, boolean bold) {
        if (maxWidth < 6 || value.isEmpty()) return;
        float actual = scale(f, value, maxWidth, base, bold);
        if (bold) ToolkitTheme.drawBoldText(g, f, value, x, y, color, actual, false);
        else ToolkitTheme.drawText(g, f, value, x, y, color, actual, false);
    }
}
