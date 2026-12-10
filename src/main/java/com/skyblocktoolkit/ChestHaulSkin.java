package com.skyblocktoolkit;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Stretches only blank areas of the active vanilla container texture, by logical pixels. */
final class ChestHaulSkin {
    private static final Identifier CHEST = Identifier.fromNamespaceAndPath("minecraft", "textures/gui/container/generic_54.png");
    private static final Identifier SHULKER = Identifier.fromNamespaceAndPath("minecraft", "textures/gui/container/shulker_box.png");
    static final int TEXT = 0xff404040, MUTED = 0xff515151, PROFIT = 0xff28542c, LOSS = 0xff782127;
    static final int SEAM = 3;
    private static final int EDGE_UV = 6, ATLAS = 256, WIDTH = 176;

    enum Dock { NONE, LEFT, RIGHT }

    private ChestHaulSkin() {}

    static void wing(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean shulker, Dock dock) {
        Identifier texture = shulker ? SHULKER : CHEST;
        int sourceHeight = shulker ? 166 : 222;
        // Hide only the container's three decorative border pixels, never its title or slots.
        boolean left = dock != Dock.LEFT, right = dock != Dock.RIGHT;
        if (!left) { x -= SEAM; width += SEAM; }
        if (!right) width += SEAM;

        int leftEdge = left ? EDGE_UV : 0, rightEdge = right ? EDGE_UV : 0;
        int innerX = x + leftEdge, innerW = width - leftEdge - rightEdge;
        int innerH = height - 2 * EDGE_UV;
        slice(g, texture, innerX, y, innerW, EDGE_UV, 6, 0, 1, EDGE_UV);
        slice(g, texture, innerX, y + EDGE_UV, innerW, innerH, 6, 8, 1, 1);
        slice(g, texture, innerX, y + height - EDGE_UV, innerW, EDGE_UV, 6, sourceHeight - EDGE_UV, 1, EDGE_UV);
        if (left) edge(g, texture, x, y, height, 0, sourceHeight);
        if (right) edge(g, texture, x + width - EDGE_UV, y, height, WIDTH - EDGE_UV, sourceHeight);
    }

    private static void edge(GuiGraphicsExtractor g, Identifier texture, int x, int y, int height, int u, int sourceHeight) {
        slice(g, texture, x, y, EDGE_UV, EDGE_UV, u, 0, EDGE_UV, EDGE_UV);
        slice(g, texture, x, y + EDGE_UV, EDGE_UV, height - 2 * EDGE_UV, u, 8, EDGE_UV, 1);
        slice(g, texture, x, y + height - EDGE_UV, EDGE_UV, EDGE_UV, u, sourceHeight - EDGE_UV, EDGE_UV, EDGE_UV);
    }

    private static void slice(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h,
                              int u, int v, int uw, int vh) {
        if (w > 0 && h > 0) g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, uw, vh, ATLAS, ATLAS, 0xffffffff);
    }

    static void inset(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (w < 3 || h < 3) return;
        g.fill(x, y, x + w, y + h, 0x12000000);
        g.fill(x, y, x + w, y + 1, 0x58000000);
        g.fill(x, y + 1, x + 1, y + h - 1, 0x58000000);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0x82ffffff);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, 0x82ffffff);
    }

    static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int maxWidth, int color, float scale) {
        if (maxWidth < 6) return;
        float actual = Math.min(scale, (float) maxWidth / Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(actual, actual);
        g.text(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }
}
