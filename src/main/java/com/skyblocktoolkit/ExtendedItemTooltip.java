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
import net.minecraft.world.item.component.CustomData;
import org.lwjgl.glfw.GLFW;

/** Adds an opt-in details section to a hovered container item while Tab is held. */
public final class ExtendedItemTooltip {
    private static final Pattern CRATE_STAMP = Pattern.compile(
            "(\\.?[A-Za-z0-9_]{2,24})-(\\d{10}|\\d{13})\\|"
                    + "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final DateTimeFormatter ISSUE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
            .withZone(ZoneId.systemDefault());
    private static final int MUTED_SLATE = 0x8A93A2;
    private static final int KEY_SILVER = 0xD0D6E0;
    private static final Component HINT = Component.literal("Hold ")
            .withStyle(style -> style.withColor(MUTED_SLATE))
            .append(Component.literal("Tab").withStyle(style -> style.withColor(KEY_SILVER)))
            .append(Component.literal(" · Extended tooltip").withStyle(style -> style.withColor(MUTED_SLATE)));

    public interface ContainerAccess {
        ExtendedItemTooltip toolkit$extendedTooltip();
        Slot toolkit$extendedHoveredSlot();
    }

    private boolean tabHeld;
    private boolean capturedTab;
    private CustomData cachedData;
    private Origin cachedOrigin;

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
                tooltip.tabHeld = false;
                tooltip.capturedTab = false;
                if (screen instanceof ItemTooltipSelection.ContainerAccess itemSelection) {
                    itemSelection.toolkit$getTooltipSelection().clear();
                }
                return allowed;
            });
            ScreenEvents.remove(screen).register(current -> tooltip.reset());
        });
    }

    private boolean allowTab(KeyEvent key, Slot slot) {
        if (tabHeld) return !capturedTab;
        if ((key.modifiers() & (GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) != 0
                || slot == null || !slot.hasItem()) return true;
        tabHeld = true;
        capturedTab = true;
        return false;
    }

    public boolean tabHeld() {
        return tabHeld;
    }

    public void leave(Slot slot) {}

    public List<Component> withDetails(Slot slot, ItemStack stack, List<Component> lines) {
        var origin = readOrigin(stack);
        if (origin == null || lines.isEmpty()) return lines;

        var details = tabHeld ? List.of(
                Component.literal("Extended tooltip").withStyle(style -> style.withColor(KEY_SILVER)),
                detail("Original recipient", origin.player()),
                detail("Issued", ISSUE_TIME.format(origin.issued()))) : List.of(HINT);
        var extended = new ArrayList<>(lines);
        extended.addAll(details);
        return extended;
    }

    private void reset() {
        tabHeld = false;
        capturedTab = false;
        cachedData = null;
        cachedOrigin = null;
    }

    private static Component detail(String label, String value) {
        return Component.literal(label + ": ").withStyle(style -> style.withColor(MUTED_SLATE))
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }

    private Origin readOrigin(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        if (data == cachedData) return cachedOrigin;
        cachedData = data;
        cachedOrigin = parseOrigin(data);
        return cachedOrigin;
    }

    private static Origin parseOrigin(CustomData data) {
        String stamp = data.copyTag().getCompoundOrEmpty("PublicBukkitValues").getStringOr("scrptr:dupe_uuid", "");
        var match = CRATE_STAMP.matcher(stamp);
        if (!match.matches()) return null;
        long timestamp = Long.parseLong(match.group(2));
        Instant issued = match.group(2).length() == 13 ? Instant.ofEpochMilli(timestamp) : Instant.ofEpochSecond(timestamp);
        return new Origin(match.group(1), issued);
    }

    private record Origin(String player, Instant issued) {}
}
