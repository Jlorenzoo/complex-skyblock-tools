package com.skyblocktoolkit;

/** Positions the side rails against the container rather than the viewport. */
final class ChestHaulLayout {
    static final int PANEL_H = 103, PANEL_MAX_W = 144, PROFIT_H = 48;
    static final int EDGE = 3, GAP = 4, BUTTON_H = 18;

    record Panels(int top, int leftX, int leftWidth, int rightX, int rightWidth, int profitY, int profitHeight) {
        int rightBottom() {
            return profitHeight > 0 ? profitY + profitHeight : top + PANEL_H;
        }
    }

    private ChestHaulLayout() {}

    static Panels at(int chestLeft, int chestTop, int chestWidth, int screenWidth, int screenHeight) {
        int chestRight = chestLeft + chestWidth;
        int leftWidth = Math.clamp(chestLeft - EDGE, 0, PANEL_MAX_W);
        int rightWidth = Math.clamp(screenWidth - chestRight - EDGE, 0, PANEL_MAX_W);
        int top = Math.max(EDGE, chestTop);
        int profitY = top + PANEL_H + GAP;
        int profitHeight = Math.clamp(screenHeight - EDGE - profitY, 0, PROFIT_H);
        if (profitHeight < 38) profitHeight = 0;
        return new Panels(top, chestLeft - leftWidth, leftWidth, chestRight, rightWidth, profitY, profitHeight);
    }
}
