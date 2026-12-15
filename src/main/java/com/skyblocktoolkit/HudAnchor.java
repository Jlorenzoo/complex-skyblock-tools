package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Locale;

/**
 * Anchors HUD elements to the screen edge or corner they were placed near
 * (left/center/right, top/middle/bottom) so window resizes, GUI scale changes,
 * and dynamic content changes never leave widgets drifting away from the corner
 * or edge the player pinned them to.
 */
public final class HudAnchor {
    public enum HAnchor { LEFT, CENTER, RIGHT }
    public enum VAnchor { TOP, MIDDLE, BOTTOM }

    public record Pin(HAnchor h, VAnchor v, int ox, int oy, int rx, int ry) {
        public boolean matches(int savedX, int savedY) {
            return rx == savedX && ry == savedY;
        }

        public String label() {
            if (h == HAnchor.CENTER && v == VAnchor.MIDDLE) return "center";
            String vs = switch (v) { case TOP -> "top"; case MIDDLE -> "middle"; case BOTTOM -> "bottom"; };
            String hs = switch (h) { case LEFT -> "left"; case CENTER -> "center"; case RIGHT -> "right"; };
            return vs + "-" + hs;
        }

        public static Pin capture(int x, int y, int w, int h, int screenW, int screenH, int refX, int refY) {
            int slackX = Math.max(0, screenW - w);
            HAnchor ha;
            int ox;
            if (slackX <= 0) {
                ha = HAnchor.LEFT;
                ox = x;
            } else {
                double tx = Math.clamp(x / (double) slackX, 0.0, 1.0);
                if (tx < 0.40) {
                    ha = HAnchor.LEFT;
                    ox = x;
                } else if (tx > 0.60) {
                    ha = HAnchor.RIGHT;
                    ox = screenW - (x + w);
                } else {
                    ha = HAnchor.CENTER;
                    ox = x - (screenW - w) / 2;
                }
            }

            int slackY = Math.max(0, screenH - h);
            VAnchor va;
            int oy;
            if (slackY <= 0) {
                va = VAnchor.TOP;
                oy = y;
            } else {
                double ty = Math.clamp(y / (double) slackY, 0.0, 1.0);
                if (ty < 0.40) {
                    va = VAnchor.TOP;
                    oy = y;
                } else if (ty > 0.60) {
                    va = VAnchor.BOTTOM;
                    oy = screenH - (y + h);
                } else {
                    va = VAnchor.MIDDLE;
                    oy = y - (screenH - h) / 2;
                }
            }
            return new Pin(ha, va, ox, oy, refX, refY);
        }

        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("h", h.name());
            o.addProperty("v", v.name());
            o.addProperty("ox", ox);
            o.addProperty("oy", oy);
            o.addProperty("rx", rx);
            o.addProperty("ry", ry);
            return o;
        }

        public static Pin fromJson(JsonObject o) {
            if (o == null) return null;
            if (!(o.get("h") instanceof JsonPrimitive hp && hp.isString())) return null;
            if (!(o.get("v") instanceof JsonPrimitive vp && vp.isString())) return null;
            if (!(o.get("ox") instanceof JsonPrimitive oxp && oxp.isNumber())) return null;
            if (!(o.get("oy") instanceof JsonPrimitive oyp && oyp.isNumber())) return null;
            if (!(o.get("rx") instanceof JsonPrimitive rxp && rxp.isNumber())) return null;
            if (!(o.get("ry") instanceof JsonPrimitive ryp && ryp.isNumber())) return null;
            try {
                HAnchor ha = HAnchor.valueOf(hp.getAsString().trim().toUpperCase(Locale.ROOT));
                VAnchor va = VAnchor.valueOf(vp.getAsString().trim().toUpperCase(Locale.ROOT));
                int ox = Math.clamp(oxp.getAsInt(), -10000, 10000);
                int oy = Math.clamp(oyp.getAsInt(), -10000, 10000);
                int rx = Math.clamp(rxp.getAsInt(), -10000, 10000);
                int ry = Math.clamp(ryp.getAsInt(), -10000, 10000);
                return new Pin(ha, va, ox, oy, rx, ry);
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private HudAnchor() {}

    /** Only legacy absolute coordinates infer alignment from a separate editor preview. */
    public static boolean needsPreview(Pin pin, int x, int y) {
        return (pin == null || !pin.matches(x, y)) && (x >= 0 || y >= 0);
    }

    public static int resolveX(Pin pin, int refX, int refY, int savedX, int actualW, int previewW, int screenW, int margin, int defaultRightInset) {
        int maxX = Math.max(margin, screenW - actualW - margin);
        if (pin != null && pin.matches(refX, refY)) {
            int raw = switch (pin.h()) {
                case LEFT -> pin.ox();
                case CENTER -> (screenW - actualW) / 2 + pin.ox();
                case RIGHT -> screenW - actualW - pin.ox();
            };
            return Math.clamp(raw, margin, maxX);
        }
        return x(savedX, actualW, previewW, screenW, margin, defaultRightInset);
    }

    public static int resolveY(Pin pin, int refX, int refY, int savedY, int actualH, int previewH, int screenH, int topMargin, int bottomMargin) {
        int maxY = Math.max(topMargin, screenH - actualH - bottomMargin);
        if (pin != null && pin.matches(refX, refY)) {
            int raw = switch (pin.v()) {
                case TOP -> pin.oy();
                case MIDDLE -> (screenH - actualH) / 2 + pin.oy();
                case BOTTOM -> screenH - actualH - pin.oy();
            };
            return Math.clamp(raw, topMargin, maxY);
        }
        return y(savedY, actualH, previewH, screenH, topMargin, bottomMargin);
    }

    static int x(int savedX, int actualW, int previewW, int screenW, int margin, int defaultRightInset) {
        int maxX = Math.max(margin, screenW - actualW - margin);
        if (savedX < 0) {
            return Math.clamp(screenW - actualW - defaultRightInset, margin, maxX);
        }
        int clampedPreviewX = Math.clamp(savedX, margin, Math.max(margin, screenW - previewW - margin));
        boolean alignRight = clampedPreviewX + previewW / 2.0 > screenW / 2.0;
        int raw = alignRight ? (clampedPreviewX + previewW) - actualW : clampedPreviewX;
        return Math.clamp(raw, margin, maxX);
    }

    static int y(int savedY, int actualH, int previewH, int screenH, int margin) {
        return y(savedY, actualH, previewH, screenH, margin, margin);
    }

    static int y(int savedY, int actualH, int previewH, int screenH, int topMargin, int bottomMargin) {
        int maxY = Math.max(topMargin, screenH - actualH - bottomMargin);
        int clampedPreviewY = Math.clamp(savedY, topMargin, Math.max(topMargin, screenH - previewH - bottomMargin));
        boolean alignBottom = clampedPreviewY + previewH / 2.0 > screenH / 2.0;
        int raw = alignBottom ? (clampedPreviewY + previewH) - actualH : clampedPreviewY;
        return Math.clamp(raw, topMargin, maxY);
    }
}
