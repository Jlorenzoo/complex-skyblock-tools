package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.skyblocktoolkit.HudAnchor.HAnchor;
import com.skyblocktoolkit.HudAnchor.Pin;
import com.skyblocktoolkit.HudAnchor.VAnchor;

public final class HudAnchorTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        int w = 120, h = 36;
        int sw = 426, sh = 240;

        // 1. All 9 zones capture the expected horizontal/vertical anchors.
        Pin tl = Pin.capture(10, 12, w, h, sw, sh, 10, 12);
        check(tl.h() == HAnchor.LEFT && tl.v() == VAnchor.TOP && tl.ox() == 10 && tl.oy() == 12, "top-left capture");

        check(!HudAnchor.needsPreview(tl, 10, 12) && !HudAnchor.needsPreview(null, -1, -1),
                "Anchored and default placements skip editor measurement");
        check(HudAnchor.needsPreview(tl, 11, 12) && HudAnchor.needsPreview(null, 40, -1),
                "Legacy placement and stale pins keep preview-based alignment");
        Pin tc = Pin.capture((sw - w) / 2, 12, w, h, sw, sh, (sw - w) / 2, 12);
        check(tc.h() == HAnchor.CENTER && tc.v() == VAnchor.TOP && tc.ox() == 0 && tc.oy() == 12, "top-center capture");

        Pin tr = Pin.capture(sw - w - 10, 12, w, h, sw, sh, sw - w - 10, 12);
        check(tr.h() == HAnchor.RIGHT && tr.v() == VAnchor.TOP && tr.ox() == 10 && tr.oy() == 12, "top-right capture");

        Pin ml = Pin.capture(10, (sh - h) / 2, w, h, sw, sh, 10, (sh - h) / 2);
        check(ml.h() == HAnchor.LEFT && ml.v() == VAnchor.MIDDLE && ml.ox() == 10 && ml.oy() == 0, "middle-left capture");

        Pin cc = Pin.capture((sw - w) / 2 + 5, (sh - h) / 2 - 4, w, h, sw, sh, (sw - w) / 2 + 5, (sh - h) / 2 - 4);
        check(cc.h() == HAnchor.CENTER && cc.v() == VAnchor.MIDDLE && cc.ox() == 5 && cc.oy() == -4, "center capture");

        Pin mr = Pin.capture(sw - w - 8, (sh - h) / 2, w, h, sw, sh, sw - w - 8, (sh - h) / 2);
        check(mr.h() == HAnchor.RIGHT && mr.v() == VAnchor.MIDDLE && mr.ox() == 8 && mr.oy() == 0, "middle-right capture");

        Pin bl = Pin.capture(10, sh - h - 14, w, h, sw, sh, 10, sh - h - 14);
        check(bl.h() == HAnchor.LEFT && bl.v() == VAnchor.BOTTOM && bl.ox() == 10 && bl.oy() == 14, "bottom-left capture");

        Pin bc = Pin.capture((sw - w) / 2, sh - h - 14, w, h, sw, sh, (sw - w) / 2, sh - h - 14);
        check(bc.h() == HAnchor.CENTER && bc.v() == VAnchor.BOTTOM && bc.ox() == 0 && bc.oy() == 14, "bottom-center capture");

        Pin br = Pin.capture(sw - w - 10, sh - h - 14, w, h, sw, sh, sw - w - 10, sh - h - 14);
        check(br.h() == HAnchor.RIGHT && br.v() == VAnchor.BOTTOM && br.ox() == 10 && br.oy() == 14, "bottom-right capture");
        check("bottom-right".equals(br.label()) && "center".equals(cc.label()), "human-readable pin labels");

        // 2. Resizing larger and smaller preserves exact corner/edge margins with zero drift.
        int[] widths = { 426, 640, 960, 1280, 320, 426 };
        int[] heights = { 240, 360, 540, 720, 200, 240 };
        for (int i = 0; i < widths.length; i++) {
            int vw = widths[i], vh = heights[i];
            check(HudAnchor.resolveX(br, br.rx(), br.ry(), br.rx(), w, w, vw, 2, 12) == vw - w - 10,
                "bottom-right X sticks at " + vw + "x" + vh);
            check(HudAnchor.resolveY(br, br.rx(), br.ry(), br.ry(), h, h, vh, 2, 2) == vh - h - 14,
                "bottom-right Y sticks at " + vw + "x" + vh);

            check(HudAnchor.resolveX(bl, bl.rx(), bl.ry(), bl.rx(), w, w, vw, 2, 12) == 10,
                "bottom-left X sticks at " + vw + "x" + vh);
            check(HudAnchor.resolveY(bl, bl.rx(), bl.ry(), bl.ry(), h, h, vh, 2, 2) == vh - h - 14,
                "bottom-left Y sticks at " + vw + "x" + vh);

            check(HudAnchor.resolveX(cc, cc.rx(), cc.ry(), cc.rx(), w, w, vw, 2, 12) == (vw - w) / 2 + 5,
                "center X tracks viewport center at " + vw + "x" + vh);
            check(HudAnchor.resolveY(cc, cc.rx(), cc.ry(), cc.ry(), h, h, vh, 2, 2) == (vh - h) / 2 - 4,
                "center Y tracks viewport middle at " + vw + "x" + vh);
        }

        // 3. Odd/even viewport dimensions round-trip cleanly and tiny viewports clamp within margins.
        Pin oddBr = Pin.capture(427 - 121 - 9, 241 - 37 - 7, 121, 37, 427, 241, 427 - 121 - 9, 241 - 37 - 7);
        check(HudAnchor.resolveX(oddBr, oddBr.rx(), oddBr.ry(), oddBr.rx(), 121, 121, 961, 2, 12) == 961 - 121 - 9,
            "odd dimension bottom-right X");
        check(HudAnchor.resolveY(oddBr, oddBr.rx(), oddBr.ry(), oddBr.ry(), 37, 37, 541, 2, 2) == 541 - 37 - 7,
            "odd dimension bottom-right Y");
        check(HudAnchor.resolveX(br, br.rx(), br.ry(), br.rx(), 120, 120, 110, 2, 12) == 2,
            "tiny viewport clamps X safely to margin");
        check(HudAnchor.resolveY(br, br.rx(), br.ry(), br.ry(), 36, 36, 30, 2, 2) == 2,
            "tiny viewport clamps Y safely to margin");

        // 4. Dynamic content size changes keep the anchored corner fixed.
        check(HudAnchor.resolveX(br, br.rx(), br.ry(), br.rx(), 180, w, 960, 2, 12) == 960 - 180 - 10,
            "bottom-right expands leftward when content widens");
        check(HudAnchor.resolveY(br, br.rx(), br.ry(), br.ry(), 72, h, 540, 2, 2) == 540 - 72 - 14,
            "bottom-right expands upward when content grows taller");
        check(HudAnchor.resolveX(bl, bl.rx(), bl.ry(), bl.rx(), 80, w, 960, 2, 12) == 10,
            "bottom-left stays left-aligned when content narrows");
        check(HudAnchor.resolveY(bl, bl.rx(), bl.ry(), bl.ry(), 60, h, 540, 2, 2) == 540 - 60 - 14,
            "bottom-left expands upward when content grows taller");

        // 5. JSON round-trip and malformed JSON resilience.
        JsonObject json = br.toJson();
        Pin parsed = Pin.fromJson(json);
        check(br.equals(parsed), "Pin JSON round-trip");
        check(Pin.fromJson(null) == null, "null JSON returns null");
        JsonObject bad = new JsonObject();
        bad.addProperty("h", "INVALID");
        bad.addProperty("v", "BOTTOM");
        bad.addProperty("ox", 10);
        bad.addProperty("oy", 14);
        bad.addProperty("rx", 1);
        bad.addProperty("ry", 2);
        check(Pin.fromJson(bad) == null, "invalid enum returns null");

        // 6. Stale pin invalidation when legacy coords were edited externally.
        int fallbackX = HudAnchor.resolveX(br, 12, 16, 12, w, w, 960, 2, 12);
        int fallbackY = HudAnchor.resolveY(br, 12, 16, 16, h, h, 540, 2, 2);
        check(fallbackX == 12 && fallbackY == 16, "stale pin falls back to legacy coordinates");

        System.out.println("PASS: 9-zone HUD anchor capture, window resize preservation, dynamic size expansion, JSON round-trip and stale-pin fallback");
    }
}
