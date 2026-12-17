package com.skyblocktoolkit;

/** One container-height frame: left tools, vanilla chest, and right tools. */
final class ChestHaulLayout {
    static final int PANEL_MAX_W = 144, PANEL_MIN_W = 28;
    static final int INTEGRATED_MAX_W = 116, INTEGRATED_MIN_W = 70, INTEGRATED_FOOTER_H = 20;
    static final int EDGE = 3, GAP = 4, PAD = 6, BUTTON_H = 16;

    record Rail(int x, int width) {
        boolean visible() { return width >= PANEL_MIN_W; }
    }

    record ActionBounds(int x, int y, int width) {
        int centerX() { return x + width / 2; }
        int centerY() { return y + BUTTON_H / 2; }
    }

    record Panels(int top, int bottom, Rail left, Rail right, int metricsY, int footerY,
                  int summaryY, int summaryHeight, ActionBounds add, ActionBounds reset) {
        int height() { return bottom - top; }
        int rowY(int row) { return metricsY + (summaryY - GAP - metricsY) * row / 3; }
    }

    static final int INVENTORY_CARD_W = 132, INVENTORY_CARD_H = 84;
    record InventoryCard(int x, int y, int width) {}

    static InventoryCard inventoryCard(int screenWidth, int screenHeight, int left, int top, int width, int height) {
        int right = left + width, bottom = top + height;
        if (screenHeight < INVENTORY_CARD_H + 2 * EDGE) return null;
        int y = Math.clamp(top, EDGE, screenHeight - INVENTORY_CARD_H - EDGE);
        int rightSpace = screenWidth - right - GAP - EDGE;
        if (rightSpace >= 62) return new InventoryCard(right + GAP, y, Math.min(INVENTORY_CARD_W, rightSpace));
        if (screenWidth >= INVENTORY_CARD_W + 2 * EDGE) {
            int x = Math.clamp(left + (width - INVENTORY_CARD_W) / 2, EDGE, screenWidth - INVENTORY_CARD_W - EDGE);
            if (bottom + GAP + INVENTORY_CARD_H <= screenHeight - EDGE) return new InventoryCard(x, bottom + GAP, INVENTORY_CARD_W);
            if (top - GAP - INVENTORY_CARD_H >= EDGE) return new InventoryCard(x, top - GAP - INVENTORY_CARD_H, INVENTORY_CARD_W);
        }
        // A shifted inventory may have the recipe book on its left. Never obscure its recipes.
        int leftSpace = left - GAP - EDGE;
        if (left <= (screenWidth - width) / 2 + 2 && leftSpace >= 62) {
            int w = Math.min(INVENTORY_CARD_W, leftSpace);
            return new InventoryCard(left - GAP - w, y, w);
        }
        return null;
    }

    private ChestHaulLayout() {}

    static Panels at(int chestLeft, int chestTop, int chestWidth, int chestHeight, int screenWidth, int screenHeight) {
        return at(chestLeft, chestTop, chestWidth, chestHeight, screenWidth, screenHeight, false);
    }

    static Panels at(int chestLeft, int chestTop, int chestWidth, int chestHeight, int screenWidth, int screenHeight, boolean integrated) {
        int chestRight = chestLeft + chestWidth;
        int maximum = integrated ? INTEGRATED_MAX_W : PANEL_MAX_W;
        int minimum = integrated ? INTEGRATED_MIN_W : PANEL_MIN_W;
        int leftWidth = Math.clamp(chestLeft - EDGE, 0, maximum);
        int rightWidth = Math.clamp(screenWidth - chestRight - EDGE, 0, maximum);
        // Keep the wings symmetric when both fit. An asymmetric viewport can still show the wider wing.
        if (Math.min(leftWidth, rightWidth) >= minimum && Math.abs(leftWidth - rightWidth) <= 16) {
            leftWidth = rightWidth = Math.min(leftWidth, rightWidth);
        }
        int top = Math.clamp(chestTop, 0, screenHeight);
        int bottom = Math.clamp(chestTop + chestHeight, top, screenHeight);
        // A hopper is only 133 pixels tall. Center full-size rails beside short grids
        // while keeping the original bounds for clipped screens and the fallback button.
        boolean clipped = top != chestTop || bottom != chestTop + chestHeight;
        if (!clipped && chestHeight < 150 && screenHeight >= 166) {
            top = Math.clamp(chestTop - (166 - chestHeight) / 2, 0, screenHeight - 166);
            bottom = top + 166;
        }
        if (leftWidth < minimum) leftWidth = 0;
        if (rightWidth < minimum) rightWidth = 0;
        if (bottom - top < 150 || integrated && clipped) leftWidth = rightWidth = 0;
        var left = new Rail(chestLeft - leftWidth, leftWidth);
        var right = new Rail(chestRight, rightWidth);
        int footerY = integrated ? bottom - 3 - INTEGRATED_FOOTER_H : bottom - PAD - BUTTON_H;
        int metricsY = top + (integrated ? Math.min(43, bottom - top - 110) : 32);
        int summaryHeight = integrated ? 34 : Math.clamp((bottom - top) / 4, 33, 48);
        int summaryY = footerY - (integrated ? 0 : GAP) - summaryHeight;

        ActionBounds add = integrated ? flush(left, footerY, false) : button(left, footerY, 62);
        if (add == null) {
            int below = chestTop + chestHeight + GAP, above = chestTop - GAP - BUTTON_H;
            int y = below + BUTTON_H <= screenHeight - EDGE ? below : above;
            int width = Math.min(104, chestWidth);
            if (y >= EDGE && width >= 62) add = new ActionBounds(chestLeft + (chestWidth - width) / 2, y, width);
        }
        ActionBounds reset = integrated ? flush(right, footerY, true) : button(right, footerY, 44);
        return new Panels(top, bottom, left, right, metricsY, footerY, summaryY, summaryHeight, add, reset);
    }

    private static ActionBounds flush(Rail rail, int y, boolean right) {
        // Only the shared outer outline and vanilla seam are excluded from the action.
        return rail.visible() ? new ActionBounds(rail.x() + (right ? 2 : 1), y, rail.width() - 3) : null;
    }

    private static ActionBounds button(Rail rail, int y, int minimumWidth) {
        return rail.width() - 2 * PAD >= minimumWidth ? new ActionBounds(rail.x() + PAD, y, rail.width() - 2 * PAD) : null;
    }
}
