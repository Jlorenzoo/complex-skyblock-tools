package com.skyblocktoolkit;

/**
 * Anchors HUD elements to the screen edge they were placed near (left/right,
 * top/bottom) so dynamic content changes never leave widgets drifting away from
 * the corner or edge the player pinned them to.
 */
final class HudAnchor {
    private HudAnchor() {}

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
        int maxY = Math.max(margin, screenH - actualH - margin);
        int clampedPreviewY = Math.clamp(savedY, margin, Math.max(margin, screenH - previewH - margin));
        boolean alignBottom = clampedPreviewY + previewH / 2.0 > screenH / 2.0;
        int raw = alignBottom ? (clampedPreviewY + previewH) - actualH : clampedPreviewY;
        return Math.clamp(raw, margin, maxY);
    }
}
