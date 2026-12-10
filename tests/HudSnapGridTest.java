package com.skyblocktoolkit;

public final class HudSnapGridTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static void placement(int input, int extent, int space, int min, int max,
                                  boolean snap, int expected, int guide) {
        var result = HudSnapGrid.place(input, extent, space, min, max, snap);
        check(result.position() == expected && result.guide() == guide,
                input + " -> " + result + " rather than " + expected + " / " + guide);
    }
    public static void main(String[] args) {
        var snap = HudSnapGrid.Mode.SNAP;
        var gridOnly = snap.next();
        var free = gridOnly.next();
        check(snap.showsGrid() && snap.snaps(false) && !snap.snaps(true), "Alt temporarily bypasses snapping");
        check(gridOnly.showsGrid() && !gridOnly.snaps(false), "A visible grid can be used without magnetism");
        check(!free.showsGrid() && !free.snaps(false) && free.next() == snap, "Free placement hides all guides");
        check(HudSnapGrid.Mode.read("FREE") == free && HudSnapGrid.Mode.read("corrupt") == snap, "Saved modes and defaults");
        placement(75, 120, 640, 2, 518, true, 72, 72);
        placement(81, 120, 640, 2, 518, true, 84, 84);
        placement(78, 120, 640, 2, 518, true, 78, -1);
        placement(75, 120, 640, 2, 518, snap.snaps(true), 75, -1);
        placement(9, 120, 640, 2, 518, true, 12, 12);
        placement(507, 120, 640, 2, 518, true, 508, 628);
        placement(261, 120, 640, 2, 518, true, 260, 320);
        placement(131, 94, 355, 14, 242, true, 130, 177);
        placement(12, 94, 355, 14, 242, true, 14, -1);
        placement(255, 94, 355, 14, 242, false, 242, -1);
        placement(0, 94, 97, 2, 2, true, 2, -1);
        for (int p = -10; p < 260; p++) {
            var result = HudSnapGrid.place(p, 40, 260, 2, 218, true);
            check(result.position() >= 2 && result.position() <= 218, "No grid placement outside legal bounds");
        }
        System.out.println("PASS: optional HUD grid, screen guides, precise placement, mode persistence and resizing bounds");
    }
}
