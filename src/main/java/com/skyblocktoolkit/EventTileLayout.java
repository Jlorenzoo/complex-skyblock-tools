package com.skyblocktoolkit;

/** Pack up to four event tiles per row without losing their switches on narrow screens. */
final class EventTileLayout {
    static final int GAP = 5, MIN_WIDTH = 76, MAX_COLUMNS = 4;
    static final int HEIGHT = 24, ROW_STEP = 23; // step before the settings view's 1.25x spacing
    static final String TREASURE = "treasure chests";
    record Cell(int x, int w, int row) {}
    static boolean embeddedTreasure(boolean eventHud, boolean tileEnabled) { return eventHud && tileEnabled; }
    private EventTileLayout() {}

    static int columns(int width) {
        return Math.clamp((width + GAP) / (MIN_WIDTH + GAP), 1, MAX_COLUMNS);
    }

    static Cell cell(int index, int width) {
        int columns = columns(width);
        int column = index % columns;
        int available = width - (columns - 1) * GAP;
        int left = column * available / columns;
        int right = (column + 1) * available / columns;
        return new Cell(left + column * GAP, right - left, index / columns);
    }
}
