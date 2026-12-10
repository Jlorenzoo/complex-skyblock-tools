package com.skyblocktoolkit;

/** HUD editor alignment in scaled GUI pixels, independent of stored HUD anchors. */
final class HudSnapGrid {
    static final int INSET = 12;
    static final int STEP = 12;
    static final int MAJOR_EVERY = 4;
    private static final int RADIUS = 3;
    static final int NO_GUIDE = -1;

    enum Mode {
        SNAP("Snap grid"), GUIDE("Grid only"), FREE("Free");
        final String label;
        Mode(String label) { this.label = label; }
        boolean showsGrid() { return this != FREE; }
        boolean snaps(boolean temporarilyFree) { return this == SNAP && !temporarilyFree; }
        Mode next() {
            return switch (this) { case SNAP -> GUIDE; case GUIDE -> FREE; case FREE -> SNAP; };
        }
        static Mode read(String value) {
            for (var mode : values()) if (mode.name().equals(value)) return mode;
            return SNAP;
        }
    }

    record Result(int position, int guide) {}

    private HudSnapGrid() {}

    static Result place(int raw, int size, int viewport, int min, int max, boolean snap) {
        int position = Math.clamp(raw, min, max);
        if (!snap || position != raw) return new Result(position, NO_GUIDE);
        int middle = (viewport - size) / 2;
        int far = viewport - INSET - size;
        // Center / safe margins take precedence over a competing grid line.
        int best = RADIUS + 1;
        int bestPosition = position, bestGuide = NO_GUIDE;
        if (eligible(raw, middle, min, max, best)) {
            best = Math.abs(raw - middle);
            bestPosition = middle;
            bestGuide = viewport / 2;
        }
        if (eligible(raw, INSET, min, max, best)) {
            best = Math.abs(raw - INSET);
            bestPosition = INSET;
            bestGuide = INSET;
        }
        if (eligible(raw, far, min, max, best)) {
            bestPosition = far;
            bestGuide = viewport - INSET;
        }
        if (bestGuide != NO_GUIDE) return new Result(bestPosition, bestGuide);

        int line = INSET + STEP * Math.floorDiv(position - INSET + STEP / 2, STEP);
        if (line >= INSET && line <= viewport - INSET && eligible(raw, line, min, max, RADIUS + 1))
            return new Result(line, line);
        return new Result(position, NO_GUIDE);
    }

    private static boolean eligible(int raw, int target, int min, int max, int distanceExclusive) {
        return target >= min && target <= max && Math.abs(raw - target) < distanceExclusive;
    }
}
