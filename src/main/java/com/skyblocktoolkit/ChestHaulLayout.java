package com.skyblocktoolkit;

/** One container-height frame: left tools, vanilla chest, and right tools. */
final class ChestHaulLayout {
    static final int PANEL_MAX_W = 144, PANEL_MIN_W = 28;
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

    private ChestHaulLayout() {}

    static Panels at(int chestLeft, int chestTop, int chestWidth, int chestHeight, int screenWidth, int screenHeight) {
        int chestRight = chestLeft + chestWidth;
        int leftWidth = Math.clamp(chestLeft - EDGE, 0, PANEL_MAX_W);
        int rightWidth = Math.clamp(screenWidth - chestRight - EDGE, 0, PANEL_MAX_W);
        // Keep the wings symmetric when both fit. An asymmetric viewport can still show the wider wing.
        if (Math.min(leftWidth, rightWidth) >= PANEL_MIN_W && Math.abs(leftWidth - rightWidth) <= 16) {
            leftWidth = rightWidth = Math.min(leftWidth, rightWidth);
        }
        int top = Math.clamp(chestTop, 0, screenHeight);
        int bottom = Math.clamp(chestTop + chestHeight, top, screenHeight);
        if (bottom - top < 150) leftWidth = rightWidth = 0;
        var left = new Rail(chestLeft - leftWidth, leftWidth);
        var right = new Rail(chestRight, rightWidth);
        int footerY = bottom - PAD - BUTTON_H;
        int metricsY = top + 32;
        int summaryHeight = Math.clamp((bottom - top) / 4, 33, 48);
        int summaryY = footerY - GAP - summaryHeight;

        ActionBounds add = button(left, footerY, 62);
        if (add == null) {
            int below = bottom + GAP, above = top - GAP - BUTTON_H;
            int y = below + BUTTON_H <= screenHeight - EDGE ? below : above;
            int width = Math.min(104, chestWidth);
            if (y >= EDGE && width >= 62) add = new ActionBounds(chestLeft + (chestWidth - width) / 2, y, width);
        }
        ActionBounds reset = button(right, footerY, 44);
        return new Panels(top, bottom, left, right, metricsY, footerY, summaryY, summaryHeight, add, reset);
    }

    private static ActionBounds button(Rail rail, int y, int minimumWidth) {
        return rail.width() - 2 * PAD >= minimumWidth ? new ActionBounds(rail.x() + PAD, y, rail.width() - 2 * PAD) : null;
    }
}
