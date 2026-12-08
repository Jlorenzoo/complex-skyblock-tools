package com.skyblocktoolkit;

import com.skyblocktoolkit.chat.ChatSelection;
import com.skyblocktoolkit.mixin.GuiTooltipAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Tracks the text laid out by the vanilla tooltip renderer for one container screen. */
public final class ItemTooltipSelection {
    private static final int PADDING = 3;
    // The vanilla tooltip retains its dark background and original text colors in either toolkit theme.
    private static final int HIGHLIGHT = 0x7AE5254A;

    public interface ContainerAccess {
        ItemTooltipSelection toolkit$getTooltipSelection();
    }

    private Tooltip tooltip;
    private Caret start;
    private Caret end;
    private boolean captured;
    private boolean keepForCopy;
    private long lastCopyTime;

    static void register(Minecraft client, AbstractContainerScreen<?> screen) {
        var selection = ((ContainerAccess) screen).toolkit$getTooltipSelection();
        var extended = ((ExtendedItemTooltip.ContainerAccess) screen).toolkit$extendedTooltip();
        selection.clear();
        selection.captured = false;
        ScreenEvents.remove(screen).register(s -> selection.clear());
        ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> {
            boolean copy = key.key() == GLFW.GLFW_KEY_C && key.hasControlDownWithQuirk() && !key.hasAltDown();
            return !copy || s.getFocused() instanceof EditBox || !extended.tabHeld() || !selection.copy(client, !key.hasShiftDown());
        });
        ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
            if (!extended.tabHeld() || !selection.press(click)) return true;
            if (s.getFocused() instanceof EditBox) s.setFocused(null);
            return false;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> !extended.tabHeld() || !selection.drag(click));
        ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> !extended.tabHeld() || !selection.release(click));
    }

    public void clear() {
        tooltip = null;
        start = end = null;
        keepForCopy = false;
    }

    public boolean retain(Slot hoveredSlot, int x, int y) {
        if (tooltip == null) return false;
        if (!tooltip.current()) {
            clear();
            return false;
        }
        if (captured || keepForCopy) return true;
        return hoveredSlot != tooltip.source && tooltip.reachable(x, y);
    }

    public void show(GuiGraphicsExtractor graphics, Font font, Slot slot, List<Component> text,
            Optional<TooltipComponent> image, int x, int y, Identifier style) {
        boolean sameItem = tooltip != null && tooltip.source == slot && tooltip.current();
        if (!sameItem || !tooltip.text.equals(text) || !tooltip.image.equals(image)
                || !Objects.equals(tooltip.style, style)) {
            int anchorX = sameItem ? tooltip.anchorX : x;
            int anchorY = sameItem ? tooltip.anchorY : y;
            clear();
            tooltip = new Tooltip(font, slot, text, image, anchorX, anchorY, style);
        }
        tooltip.hoverX = x;
        tooltip.hoverY = y;
        schedule(graphics);
    }

    public void schedule(GuiGraphicsExtractor graphics) {
        tooltip.schedule(graphics);
    }

    private boolean press(MouseButtonEvent click) {
        if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || tooltip == null) return false;
        if (!tooltip.current()) {
            clear();
            return false;
        }
        keepForCopy = false;
        start = end = null;
        int row = tooltip.rowAt(click.x(), click.y());
        if (row < 0) return false;
        start = end = tooltip.caretAt(row, click.x());
        captured = true;
        return true;
    }

    private boolean drag(MouseButtonEvent click) {
        if (!captured || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (tooltip != null && start != null) {
            int row = tooltip.nearestRow(click.y());
            end = tooltip.caretAt(row, click.x());
        }
        return true;
    }

    private boolean release(MouseButtonEvent click) {
        if (!drag(click)) return false;
        captured = false;
        keepForCopy = hasSelection() && !tooltip.reachable(click.x(), click.y());
        return true;
    }

    private boolean hasSelection() {
        return start != null && !start.equals(end);
    }

    private boolean copy(Minecraft client, boolean formatted) {
        if (!hasSelection() || tooltip == null || !tooltip.current()) return false;
        Caret first = first();
        Caret last = last();
        var result = new StringBuilder();
        for (int row = first.row(); row <= last.row(); row++) {
            if (row > first.row()) result.append('\n');
            var metrics = tooltip.rows.get(row).metrics();
            int from = row == first.row() ? first.column() : 0;
            int to = row == last.row() ? last.column() : metrics.charCount();
            if (formatted) TooltipTextFormatting.append(result, metrics, from, to);
            else for (int column = from; column < to; column++) result.appendCodePoint(metrics.codePoints().get(column));
        }
        client.keyboardHandler.setClipboard(result.toString());
        lastCopyTime = Util.getMillis();
        keepForCopy = false;
        return true;
    }

    private Caret first() {
        return start.compareTo(end) <= 0 ? start : end;
    }

    private Caret last() {
        return start.compareTo(end) <= 0 ? end : start;
    }

    private record Caret(int row, int column) implements Comparable<Caret> {
        @Override public int compareTo(Caret other) {
            return row == other.row ? Integer.compare(column, other.column) : Integer.compare(row, other.row);
        }
    }

    private final class Tooltip {
        private final Font font;
        private final Slot source;
        private final ItemStack stack;
        private final List<Component> text;
        private final Optional<TooltipComponent> image;
        private final Identifier style;
        private final int anchorX;
        private final int anchorY;
        private final List<TextRow> rows = new ArrayList<>();
        private final List<ClientTooltipComponent> components;
        private int hoverX, hoverY;
        private int x, y, width, height;
        private boolean rendered;

        Tooltip(Font font, Slot source, List<Component> text, Optional<TooltipComponent> image,
                int anchorX, int anchorY, Identifier style) {
            this.font = font;
            this.source = source;
            this.stack = source.getItem().copy();
            this.text = List.copyOf(text);
            this.image = image;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.style = style;
            var built = new ArrayList<ClientTooltipComponent>(text.size() + 1);
            for (Component line : text) {
                TextRow row = new TextRow(rows.size(), line, font);
                rows.add(row);
                built.add(row);
            }
            image.ifPresent(data -> built.add(1, ClientTooltipComponent.create(data)));
            this.components = List.copyOf(built);
        }

        boolean current() {
            return ItemStack.matches(stack, source.getItem());
        }

        void schedule(GuiGraphicsExtractor graphics) {
            rendered = false;
            // Pass a fresh mutable list each frame (matching vanilla GuiGraphics) so tooltip mods
            // that append lines (e.g. mod-name footers) do not mutate our cached components across frames.
            ((GuiTooltipAccessor) graphics).toolkit$scheduleTooltip(font, new ArrayList<>(components), anchorX, anchorY,
                    (screenWidth, screenHeight, originX, originY, tooltipWidth, tooltipHeight) -> {
                        var position = DefaultTooltipPositioner.INSTANCE.positionTooltip(
                                screenWidth, screenHeight, originX, originY, tooltipWidth, tooltipHeight);
                        x = position.x();
                        y = position.y();
                        width = tooltipWidth;
                        height = tooltipHeight;
                        rendered = true;
                        return position;
                    }, style, false);
        }

        boolean reachable(double mouseX, double mouseY) {
            if (!rendered) return false;
            if (mouseX >= x - PADDING && mouseX <= x + width + PADDING
                    && mouseY >= y - PADDING && mouseY <= y + height + PADDING) return true;
            // Let the pointer cross the short gap between the original hover point and the tooltip.
            int nearX = Math.clamp(hoverX, x, x + width);
            int nearY = Math.clamp(hoverY, y, y + height);
            return mouseX >= Math.min(hoverX, nearX) - PADDING && mouseX <= Math.max(hoverX, nearX) + PADDING
                    && mouseY >= Math.min(hoverY, nearY) - PADDING && mouseY <= Math.max(hoverY, nearY) + PADDING;
        }

        int rowAt(double mouseX, double mouseY) {
            if (!rendered || mouseX < x - PADDING || mouseX >= x + width + PADDING) return -1;
            for (TextRow row : rows) {
                if (mouseY >= row.y - 1 && mouseY < row.y + font.lineHeight) return row.index;
            }
            return -1;
        }

        int nearestRow(double mouseY) {
            for (int row = 0; row < rows.size() - 1; row++) {
                TextRow current = rows.get(row);
                TextRow next = rows.get(row + 1);
                if (mouseY < (current.y + font.lineHeight + next.y) / 2.0) return row;
            }
            return rows.size() - 1;
        }

        Caret caretAt(int row, double mouseX) {
            return new Caret(row, ChatSelection.charIndexAtX(rows.get(row).metrics(), mouseX - x));
        }
    }

    private final class TextRow implements ClientTooltipComponent {
        private final int index;
        private final Component text;
        private final Font font;
        private final ClientTooltipComponent vanilla;
        private ChatSelection.LineMetrics metrics;
        private int y;

        TextRow(int index, Component text, Font font) {
            this.index = index;
            this.text = text;
            this.font = font;
            vanilla = ClientTooltipComponent.create(text.getVisualOrderText());
        }

        ChatSelection.LineMetrics metrics() {
            if (metrics == null) metrics = ChatSelection.buildMetrics(text.getVisualOrderText(), font);
            return metrics;
        }

        @Override public int getWidth(Font font) { return vanilla.getWidth(font); }
        @Override public int getHeight(Font font) { return vanilla.getHeight(font); }

        @Override public void extractText(GuiGraphicsExtractor graphics, Font font, int x, int y) {
            this.y = y;
            if (hasSelection()) {
                Caret first = first();
                Caret last = last();
                if (index >= first.row() && index <= last.row()) {
                    var lineMetrics = metrics();
                    int from = index == first.row() ? first.column() : 0;
                    int to = index == last.row() ? last.column() : lineMetrics.charCount();
                    int left = x + (int) Math.floor(lineMetrics.widthTo(from));
                    int right = x + (int) Math.ceil(lineMetrics.widthTo(to));
                    if (to > from) graphics.fill(left, y - 1, right, y + font.lineHeight, HIGHLIGHT);
                }
            }
            vanilla.extractText(graphics, font, x, y);
            if (tooltip != null && !tooltip.rows.isEmpty() && index == tooltip.rows.size() - 1) {
                int cueY = tooltip.y >= 20 ? tooltip.y - 18 : tooltip.y + tooltip.height + 5;
                ToolkitMod.renderCopiedCue(graphics, font, tooltip.x + tooltip.width + 3, cueY, lastCopyTime, true);
            }
        }
    }
}
