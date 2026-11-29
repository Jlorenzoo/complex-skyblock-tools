package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Selects individual text components without replacing the open container screen. */
public final class ItemTextCopy {
    private static final int ROW_HEIGHT = 18;
    private static final int HEADER_HEIGHT = 39;
    private static final int PADDING = 8;
    private static AbstractContainerScreen<?> openScreen;

    public interface HoveredSlotAccess {
        Slot toolkit$getHoveredItemSlot();
    }

    private final Minecraft client;
    private final AbstractContainerScreen<?> screen;
    private final List<Line> lines = new ArrayList<>();
    private int firstRow;
    private int selected;
    private int copied = -1;
    private int capturedButtons;

    private ItemTextCopy(Minecraft client, AbstractContainerScreen<?> screen) {
        this.client = client;
        this.screen = screen;
    }

    static void register(Minecraft client, AbstractContainerScreen<?> screen) {
        var picker = new ItemTextCopy(client, screen);
        // Fabric recreates the screen events on resize.
        picker.close();
        ScreenEvents.remove(screen).register(removed -> picker.close());
        ScreenEvents.afterExtract(screen).register((s, graphics, x, y, tick) -> picker.render(graphics, x, y));
        ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> picker.allowKeyPress(key));
        ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> picker.allowMouseClick(click));
        ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
            int button = 1 << click.button();
            boolean captured = (picker.capturedButtons & button) != 0;
            picker.capturedButtons &= ~button;
            return !captured && !isOpen(screen);
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) ->
                !isOpen(screen) && (picker.capturedButtons & (1 << click.button())) == 0);
        ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, dx, dy) -> picker.allowScroll(dy));
    }

    public static boolean isOpen(AbstractContainerScreen<?> screen) {
        return openScreen == screen;
    }

    private void close() {
        if (isOpen(screen)) openScreen = null;
        lines.clear();
    }

    private boolean allowKeyPress(KeyEvent event) {
        if (!isOpen(screen)) {
            if (!event.isCopy() || screen.getFocused() instanceof EditBox || !screen.getMenu().getCarried().isEmpty()) {
                return true;
            }
            Slot slot = ((HoveredSlotAccess) screen).toolkit$getHoveredItemSlot();
            if (slot == null || !slot.hasItem()) return true;
            open(slot.getItem());
            return !isOpen(screen);
        }

        switch (event.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> close();
            case GLFW.GLFW_KEY_UP -> select(selected - 1);
            case GLFW.GLFW_KEY_DOWN -> select(selected + 1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> copy(selected);
            default -> {}
        }
        return false;
    }

    private void open(ItemStack stack) {
        addLine(stack.getHoverName());
        var lore = stack.get(DataComponents.LORE);
        if (lore != null) lore.lines().forEach(this::addLine);
        if (lines.isEmpty()) return;
        firstRow = 0;
        selected = 0;
        copied = -1;
        openScreen = screen;
    }

    private void addLine(Component component) {
        String text = ChatFormatting.stripFormatting(component.getString());
        if (text.isBlank()) return;
        var preview = Component.empty();
        component.visit((style, segment) -> {
            // Retain the font for resource-pack icons while using the menu's text color.
            var fontStyle = Style.EMPTY.withFont(style.getFont()).withBold(style.isBold());
            preview.append(Component.literal(ChatFormatting.stripFormatting(segment)).withStyle(fontStyle));
            return Optional.empty();
        }, Style.EMPTY);
        lines.add(new Line(text, preview));
    }

    private void copy(int index) {
        client.keyboardHandler.setClipboard(lines.get(index).text());
        selected = index;
        copied = index;
    }

    private void select(int index) {
        selected = Math.clamp(index, 0, lines.size() - 1);
        int visibleRows = layout().rows();
        firstRow = Math.clamp(firstRow, Math.max(0, selected - visibleRows + 1), selected);
    }

    private boolean allowMouseClick(MouseButtonEvent click) {
        if (!isOpen(screen)) return true;
        capturedButtons |= 1 << click.button();
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            var bounds = layout();
            int row = bounds.rowAt(click.x(), click.y());
            if (row >= 0) copy(firstRow + row);
            else if (!bounds.contains(click.x(), click.y())) close();
        }
        return false;
    }

    private boolean allowScroll(double amount) {
        if (!isOpen(screen)) return true;
        if (amount != 0) {
            int visibleRows = layout().rows();
            int move = (int) Math.copySign(Math.ceil(Math.abs(amount)), amount);
            firstRow = Math.clamp(firstRow - move, 0, lines.size() - visibleRows);
            selected = Math.clamp(selected, firstRow, firstRow + visibleRows - 1);
        }
        return false;
    }

    private Layout layout() {
        int width = Math.min(360, screen.width - 2 * PADDING);
        int rows = Math.clamp((screen.height - HEADER_HEIGHT - 3 * PADDING) / ROW_HEIGHT, 1, Math.min(12, lines.size()));
        int height = HEADER_HEIGHT + rows * ROW_HEIGHT + PADDING;
        return new Layout((screen.width - width) / 2, (screen.height - height) / 2, width, height, rows, rows < lines.size());
    }

    private void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!isOpen(screen)) return;
        var bounds = layout();
        var palette = ToolkitTheme.palette();
        var font = client.font;
        int x = bounds.x();
        int y = bounds.y();
        int width = bounds.width();
        int height = bounds.height();
        g.nextStratum();
        g.fill(0, 0, screen.width, screen.height, palette.scrim());
        ToolkitTheme.rounded(g, x, y, width, height, 6, palette.border());
        ToolkitTheme.rounded(g, x + 1, y + 1, width - 2, height - 2, 5, palette.panel());
        g.text(font, "Copy item text", x + 12, y + 10, palette.text(), false);
        ToolkitTheme.hint(g, font, "Click a line to copy   •   Esc to close", x + 12, y + 23, width - 24);

        int activeRow = bounds.rowAt(mouseX, mouseY);
        int right = x + width - PADDING;
        int rowRight = bounds.rowRight();
        for (int row = 0; row < bounds.rows(); row++) {
            int index = firstRow + row;
            int top = y + HEADER_HEIGHT + row * ROW_HEIGHT;
            boolean active = activeRow >= 0 ? row == activeRow : index == selected;
            int fill = active ? palette.hover() : index == 0 ? palette.accentSurface() : palette.surface();
            ToolkitTheme.rounded(g, x + PADDING, top, rowRight - x - PADDING, ROW_HEIGHT - 2, 3, fill);
            String action = index == copied ? "Copied" : active ? "Copy" : "";
            int actionX = rowRight - 6 - font.width(action);
            g.text(font, action, actionX, top + 4, palette.accent(), false);
            g.enableScissor(x + PADDING, top, actionX - 4, top + ROW_HEIGHT - 2);
            g.text(font, lines.get(index).preview(), x + PADDING + 6, top + 4, palette.text(), false);
            g.disableScissor();
        }
        if (bounds.scrollable()) {
            int trackTop = y + HEADER_HEIGHT;
            int trackHeight = bounds.rows() * ROW_HEIGHT - 2;
            int thumb = Math.max(5, trackHeight * bounds.rows() / lines.size());
            int offset = (trackHeight - thumb) * firstRow / (lines.size() - bounds.rows());
            g.fill(right - 2, trackTop, right, trackTop + trackHeight, palette.track());
            g.fill(right - 2, trackTop + offset, right, trackTop + offset + thumb, palette.accent());
        }
    }

    private record Line(String text, Component preview) {}

    private record Layout(int x, int y, int width, int height, int rows, boolean scrollable) {
        int rowRight() {
            return x + width - PADDING - (scrollable ? 6 : 0);
        }

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }

        int rowAt(double mouseX, double mouseY) {
            double offset = mouseY - y - HEADER_HEIGHT;
            int row = (int) (offset / ROW_HEIGHT);
            if (mouseX < x + PADDING || mouseX >= rowRight() || offset < 0 || row >= rows
                    || offset % ROW_HEIGHT >= ROW_HEIGHT - 2) return -1;
            return row;
        }
    }
}
