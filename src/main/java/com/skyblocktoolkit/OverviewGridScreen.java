package com.skyblocktoolkit;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Edit a local draft. Cancel and Escape leave both pin selection and saved geometry alone. */
final class OverviewGridScreen extends Screen {
    private final Screen parent;
    private OverviewGrid.Banner banner;
    private ToolkitLayout layout;
    private OverviewPage preview;
    private List<OverviewGrid.Cell> cells, beforeDrag;
    private int selected, scroll, step, grabX, grabY;
    private boolean resizing;

    OverviewGridScreen(Screen parent) {
        super(Component.literal("Edit grid"));
        this.parent = parent;
        banner = ToolkitConfig.get().overviewGrid.banner();
    }

    @Override protected void init() {
        int w = Math.min(484, width - 16), h = Math.min(372, height - 14);
        int x = (width - w) / 2, y = (height - h) / 2;
        boolean compact = w < 400 || h < 315;
        layout = new ToolkitLayout(x, y, w, h, x + 10, y + 44, w - 20, y + h - 30, compact);
        step = OverviewPage.step(compact);
        beforeDrag = null;
        if (cells == null) cells = new OverviewPage(ToolkitConfig.get(), font, layout,
                System.currentTimeMillis()).cells();
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        setFocused(null);
        updatePreview();
        int right = layout.x() + layout.width() - 10;
        int y = layout.y() + 8;
        addRenderableWidget(ToolkitButton.action("Banner · " + title(banner), b -> {
            var modes = OverviewGrid.Banner.values();
            banner = modes[(banner.ordinal() + 1) % modes.length];
            rebuild();
        }, right - 160, y, 104, 19));
        addRenderableWidget(ToolkitButton.action("Reset", b -> {
            banner = OverviewGrid.DEFAULT.banner();
            cells = new OverviewPage(ToolkitConfig.get(), font, layout, System.currentTimeMillis(), OverviewGrid.DEFAULT).cells();
            selected = scroll = 0;
            rebuild();
        }, right - 51, y, 51, 19));
        int unit = (layout.bodyWidth() - 16) / 5;
        int x = layout.bodyX(), footer = layout.footerY();
        if (!cells.isEmpty()) {
            var c = cells.get(selected);
            addRenderableWidget(ToolkitButton.action("Width " + c.w(), b -> change(c.size(3 - c.w(), c.h())), x, footer, unit, 20));
            addRenderableWidget(ToolkitButton.action("Height " + c.h(), b -> change(c.size(c.w(), c.h() % OverviewGrid.MAX_HEIGHT + 1)),
                    x + unit + 4, footer, unit, 20));
            addRenderableWidget(ToolkitButton.action(title(c.look()), b -> change(c.restyle()), x + (unit + 4) * 2, footer, unit, 20));
        }
        addRenderableWidget(ToolkitButton.action("Cancel", b -> onClose(), right - unit * 2 - 4, footer, unit, 20));
        addRenderableWidget(ToolkitButton.primaryAction("Save", b -> {
            var cfg = ToolkitConfig.get();
            cfg.overviewGrid = OverviewGrid.of(banner, cells);
            cfg.save();
            onClose();
        }, right - unit, footer, unit, 20));
    }

    private static String title(Enum<?> value) {
        return value.name().charAt(0) + value.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private void updatePreview() {
        preview = new OverviewPage(ToolkitConfig.get(), font, layout, System.currentTimeMillis(),
                OverviewGrid.of(OverviewGrid.Banner.HIDDEN, cells));
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    private int maxScroll() { return layout.maxScroll(preview.height() + step); }

    private void change(OverviewGrid.Cell cell) {
        cells = OverviewGrid.arrange(cells, cell);
        rebuild();
        reveal();
    }

    private void reveal() {
        var tile = preview.tile(selected);
        if (tile.bottom() > scroll + layout.viewport()) scroll = tile.bottom() - layout.viewport();
        scroll = Math.clamp(scroll, 0, tile.top());
    }

    private int hit(double mx, double my) {
        int x = (int) mx - layout.bodyX(), y = (int) my - layout.bodyY();
        if (y < 0 || y >= layout.viewport()) return -1;
        for (int i = 0; i < cells.size(); i++) {
            var t = preview.tile(i);
            if (x >= t.left() && x < t.left() + t.width() && y + scroll >= t.top() && y + scroll < t.bottom()) return i;
        }
        return -1;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int index = hit(e.x(), e.y());
        if (index < 0 || e.button() != 0) return super.mouseClicked(e, doubleClick);
        selected = index;
        beforeDrag = cells;
        var tile = preview.tile(index);
        grabX = (int) e.x() - layout.bodyX() - tile.left();
        grabY = (int) e.y() - layout.bodyY() + scroll - tile.top();
        resizing = grabX >= tile.width() - 18 && grabY >= tile.height() - 18;
        setDragging(true);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (beforeDrag == null) return super.mouseDragged(e, dx, dy);
        var original = beforeDrag.get(selected);
        int column = (layout.bodyWidth() + 7) / 2;
        int x = (int) e.x() - layout.bodyX(), y = (int) e.y() - layout.bodyY() + scroll;
        int cols = Math.round((x - grabX) / (float) column);
        int rows = Math.round((y - grabY) / (float) step);
        var next = resizing ? original.size(original.w() + cols - original.x(), original.h() + rows - original.y())
                : original.move(cols, Math.min(rows, lastRow()));
        if (!next.equals(cells.get(selected))) {
            cells = OverviewGrid.arrange(beforeDrag, next);
            updatePreview();
        }
        return true;
    }

    private int lastRow() {
        return Math.min(cells.size() * OverviewGrid.MAX_HEIGHT, (scroll + layout.viewport()) / step);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (beforeDrag == null) return super.mouseReleased(e);
        beforeDrag = null;
        setDragging(false);
        rebuild();
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        scroll = Math.clamp(scroll - (int) Math.round(v * step), 0, maxScroll());
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (cells.isEmpty() || beforeDrag != null) return super.keyPressed(e);
        if (e.key() == GLFW.GLFW_KEY_LEFT_BRACKET || e.key() == GLFW.GLFW_KEY_RIGHT_BRACKET) {
            selected = Math.floorMod(selected + (e.key() == GLFW.GLFW_KEY_LEFT_BRACKET ? -1 : 1), cells.size());
            rebuild();
            reveal();
            return true;
        }
        int dx = e.key() == GLFW.GLFW_KEY_LEFT ? -1 : e.key() == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        int dy = e.key() == GLFW.GLFW_KEY_UP ? -1 : e.key() == GLFW.GLFW_KEY_DOWN ? 1 : 0;
        if (dx == 0 && dy == 0) return super.keyPressed(e);
        var c = cells.get(selected);
        change((e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? c.size(c.w() + dx, c.h() + dy)
                : c.move(c.x() + dx, Math.min(c.y() + dy, cells.size() * OverviewGrid.MAX_HEIGHT)));
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var p = ToolkitTheme.palette();
        int x = layout.x(), y = layout.y(), w = layout.width(), h = layout.height();
        g.fill(0, 0, width, height, p.scrim());
        ToolkitTheme.shadow(g, x, y, w, h, 6);
        ToolkitTheme.fillRound(g, x, y, w, h, 6, p.hubPanel());
        ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.glassBorder());
        g.fill(x + 6, y + 1, x + w - 6, y + 2, p.glassSheen());
        ToolkitTheme.boldLabel(g, font, "Edit grid", x + 11, y + 12, w - 185, p.text(), 1.08f);
        ToolkitTheme.hint(g, font, "Drag to move · Drag bottom right to resize · [ ] select · Shift + arrows resize", x + 11, y + 30, w - 22);
        int left = layout.bodyX(), top = layout.bodyY(), bottom = top + layout.viewport();
        g.enableScissor(left, top, left + layout.bodyWidth(), bottom);
        int column = (layout.bodyWidth() + 7) / 2;
        for (int row = top - scroll % step; row < bottom; row += step) {
            for (int i = 0; i < 2; i++) {
                ToolkitTheme.fillRound(g, left + i * column, row, column - 7, step - 7, 6, p.hubSurface());
                ToolkitTheme.outlineRound(g, left + i * column, row, column - 7, step - 7, 6, p.glassBorder());
            }
        }
        int hover = hit(mx, my);
        for (int i = 0; i < preview.size(); i++) {
            var t = preview.tile(i);
            if (t.visibleHeight(scroll, layout.viewport()) == 0) continue;
            preview.render(g, font, i, left, top - scroll, top, bottom, i == selected);
            if (cells.isEmpty()) continue;
            int tx = left + t.left(), ty = top - scroll + t.top();
            if (i == selected) ToolkitTheme.outlineRound(g, tx + 1, ty + 1, t.width() - 2, t.height() - 2, 6, p.accent());
            int right = tx + t.width() - 4, edge = ty + t.height() - 4;
            int color = i == selected || i == hover ? p.accent() : p.muted();
            for (int n = 3; n <= 9; n += 3) ToolkitTheme.line(g, right - n, edge, right, edge - n, color);
        }
        g.disableScissor();
        if (maxScroll() > 0) {
            int thumb = Math.max(12, layout.viewport() * layout.viewport() / (preview.height() + step));
            int ty = top + (layout.viewport() - thumb) * scroll / maxScroll();
            ToolkitTheme.fillRound(g, x + w - 6, ty, 2, thumb, 1, p.lightMode() ? 0x3614171F : 0x34FFFFFF);
        }
        super.extractRenderState(g, mx, my, tick);
    }

    @Override public void onClose() { Minecraft.getInstance().setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
