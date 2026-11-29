package com.skyblocktoolkit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Adds an opt-in details section to a hovered container item. */
public final class ExtendedItemTooltip {
    private static final Pattern CRATE_STAMP = Pattern.compile(
            "(\\.?[A-Za-z0-9_]{2,24})-(\\d{10}|\\d{13})\\|"
                    + "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final DateTimeFormatter ISSUE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
            .withZone(ZoneId.systemDefault());
    private static final Component HINT = Component.literal("Tab · Extended tooltip").withStyle(ChatFormatting.GRAY);

    public interface ContainerAccess {
        ExtendedItemTooltip toolkit$extendedTooltip();
        Slot toolkit$extendedHoveredSlot();
    }

    private Slot expandedSlot;
    private String expandedStamp;
    private boolean tabDown;
    private boolean capturedTab;

    static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)
                    || !(screen instanceof ContainerAccess access)) return;
            var tooltip = access.toolkit$extendedTooltip();
            tooltip.reset();
            ScreenKeyboardEvents.allowKeyPress(screen).register((current, key) -> {
                if (key.key() != GLFW.GLFW_KEY_TAB) return true;
                Slot slot = current.getFocused() instanceof EditBox || !container.getMenu().getCarried().isEmpty()
                        ? null : access.toolkit$extendedHoveredSlot();
                return tooltip.allowTab(key, slot);
            });
            ScreenKeyboardEvents.allowKeyRelease(screen).register((current, key) -> {
                if (key.key() != GLFW.GLFW_KEY_TAB) return true;
                boolean allowed = !tooltip.capturedTab;
                tooltip.tabDown = false;
                tooltip.capturedTab = false;
                return allowed;
            });
            ScreenEvents.remove(screen).register(current -> tooltip.reset());
        });
    }

    private boolean allowTab(KeyEvent key, Slot slot) {
        if (tabDown) return !capturedTab;
        tabDown = true;
        if ((key.modifiers() & (GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) != 0
                || slot == null) return true;
        var origin = readOrigin(slot.getItem());
        if (origin == null) return true;
        capturedTab = true;
        if (expanded(slot, origin)) {
            collapse();
        } else {
            expandedSlot = slot;
            expandedStamp = origin.stamp();
        }
        return false;
    }

    public void leave(Slot slot) {
        if (expandedSlot == slot) collapse();
    }

    public List<Component> withDetails(Slot slot, ItemStack stack, List<Component> lines) {
        var origin = readOrigin(stack);
        boolean expanded = expanded(slot, origin);
        if (!expanded && expandedSlot == slot) collapse();
        if (origin == null || lines.isEmpty()) return lines;

        var details = expanded ? List.of(
                Component.literal("Extended tooltip").withStyle(ChatFormatting.GRAY),
                detail("Original recipient", origin.player()),
                detail("Issued", ISSUE_TIME.format(origin.issued()))) : List.of(HINT);
        var extended = new ArrayList<>(lines);
        extended.addAll(1, details);
        return extended;
    }

    private boolean expanded(Slot slot, Origin origin) {
        return expandedSlot == slot && origin != null && origin.stamp().equals(expandedStamp);
    }

    private void collapse() {
        expandedSlot = null;
        expandedStamp = null;
    }

    private void reset() {
        collapse();
        tabDown = false;
        capturedTab = false;
    }

    private static Component detail(String label, String value) {
        return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }

    private static Origin readOrigin(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (lore == null || data == null || lore.lines().stream().noneMatch(line ->
                ChatFormatting.stripFormatting(line.getString()).toLowerCase(Locale.ROOT).contains(" crate exclusive"))) {
            return null;
        }
        String stamp = data.copyTag().getCompoundOrEmpty("PublicBukkitValues").getStringOr("scrptr:dupe_uuid", "");
        var match = CRATE_STAMP.matcher(stamp);
        if (!match.matches()) return null;
        long timestamp = Long.parseLong(match.group(2));
        Instant issued = match.group(2).length() == 13 ? Instant.ofEpochMilli(timestamp) : Instant.ofEpochSecond(timestamp);
        return new Origin(stamp, match.group(1), issued);
    }

    private record Origin(String stamp, String player, Instant issued) {}
}
