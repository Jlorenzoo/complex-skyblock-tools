package com.skyblocktoolkit;

import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.lwjgl.glfw.GLFW;

public final class ChestHaul {
    public interface ContainerAccess {
        void toolkit$registerHaul(Minecraft client);
    }

    private static final int BUTTON_HEIGHT = 18;
    private static final int GAP = 4;

    private final AbstractContainerScreen<?> screen;
    private Button button;
    private boolean held;
    private boolean capturedClick;
    private boolean saved;
    private String feedback = "";

    public ChestHaul(AbstractContainerScreen<?> screen) { this.screen = screen; }

    public void register(Minecraft client, int left, int top, int width, int height, int screenWidth, int screenHeight) {
        button = null;
        capturedClick = held = false;
        if (storageSlots(screen.getMenu()) == 0) return;

        int buttonWidth = 104;
        int x = left + (width - buttonWidth) / 2;
        int y = top + height + GAP;
        if (y + BUTTON_HEIGHT > screenHeight) {
            y = top - GAP - BUTTON_HEIGHT;
            if (y < 0) {
                int outerPad = 3;
                int right = screenWidth - left - width - GAP - outerPad;
                int leftSpace = left - GAP - outerPad;
                boolean useRight = right >= leftSpace;
                buttonWidth = Math.min(buttonWidth, useRight ? right : leftSpace);
                if (buttonWidth < 66) return;
                x = useRight ? left + width + GAP : left - GAP - buttonWidth;
                y = Math.max(0, top + (height - BUTTON_HEIGHT) / 2);
            }
        }

        button = ToolkitMod.obsidianButton(Component.literal("Add to Haul"), ignored -> capture(),
                x, y, buttonWidth, BUTTON_HEIGHT,
                () -> saved ? ToolkitTheme.MONEY_TIMER : !feedback.isEmpty() ? 0xFFF59E0B : 0xFFE5254A);
        button.setTooltip(Tooltip.create(Component.literal("Scan chest & shulkers into Current Haul")));
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, key) -> {
            if (screen.getFocused() instanceof EditBox || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            if (!held) feedback = "";
            held = true;
            return false;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((current, key) -> {
            if (!held || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            held = false;
            return false;
        });
        ScreenMouseEvents.allowMouseClick(screen).register((current, click) -> {
            if (!visible(client) || !button.isMouseOver(click.x(), click.y())
                    || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            // A haul click must never reach vanilla's outside-of-container item actions.
            capturedClick = true;
            button.mouseClicked(click, false);
            return false;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((current, click, dx, dy) ->
                !capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ScreenMouseEvents.allowMouseRelease(screen).register((current, click) -> {
            if (!capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            capturedClick = false;
            return false;
        });
        ScreenEvents.remove(screen).register(current -> held = false);
    }

    private boolean visible(Minecraft client) {
        if (!client.isWindowActive()) held = false;
        return held && screen.getMenu().getCarried().isEmpty();
    }

    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
        if (button == null || !visible(Minecraft.getInstance())) return;
        String label = !feedback.isEmpty() ? feedback : saved ? "Added to Haul" : "Add to Haul";
        button.setMessage(Component.literal(label));
        button.extractRenderState(graphics, mouseX, mouseY, tick);
    }

    private void capture() {
        var haul = CurrentHaul.get();
        if (saved) return;
        var contents = scan(screen.getMenu());
        if (contents.fish() == 0 && contents.unknownBoxes() == 0) {
            feedback = "No fish found";
            return;
        }
        if (haul.capture(screen.getTitle().getString(), contents)) {
            saved = true;
            feedback = "Added to Haul";
        } else feedback = "Haul save failed";
    }

    private static int storageSlots(AbstractContainerMenu menu) {
        if (menu instanceof ChestMenu chest) return chest.getRowCount() * 9;
        return menu instanceof ShulkerBoxMenu ? 27 : 0;
    }

    static CurrentHaul.Contents scan(AbstractContainerMenu menu) {
        var counts = new FishCounts();
        for (int slot = 0; slot < storageSlots(menu); slot++) {
            var stack = menu.getSlot(slot).getItem();
            if (!(stack.getItem() instanceof BlockItem block) || !(block.getBlock() instanceof ShulkerBoxBlock)) {
                counts.add(stack, stack.getCount());
                continue;
            }
            var contents = stack.get(DataComponents.CONTAINER);
            var tooltip = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
            if (contents == null || !tooltip.shows(DataComponents.CONTAINER)) {
                counts.unknownBoxes += stack.getCount();
                continue;
            }
            var items = contents.nonEmptyItemCopyStream().iterator();
            // An empty component also represents a box whose contents were not provided.
            if (!items.hasNext()) counts.unknownBoxes += stack.getCount();
            while (items.hasNext()) {
                var item = items.next();
                counts.add(item, (long) item.getCount() * stack.getCount());
            }
        }
        return new CurrentHaul.Contents(counts.cod, counts.salmon, counts.pufferfish, counts.tropicalFish,
                counts.cookedCod, counts.cookedSalmon, counts.unknownBoxes, CurrentHaul.artisanCounts(counts.artisan));
    }

    private static final class FishCounts {
        long cod, salmon, pufferfish, tropicalFish, cookedCod, cookedSalmon, unknownBoxes;
        final LinkedHashMap<ArtisanFish.Variant, Long> artisan = new LinkedHashMap<>();

        void add(ItemStack stack, long count) {
            var fish = CurrentHaul.Fish.of(stack.getItem());
            if (fish == null) {
                if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock) unknownBoxes += count;
                return;
            }
            var variant = ArtisanFish.read(stack, fish);
            if (variant != null) {
                artisan.merge(variant, count, Long::sum);
                return;
            }
            switch (fish) {
                case COD -> cod += count;
                case SALMON -> salmon += count;
                case PUFFERFISH -> pufferfish += count;
                case TROPICAL_FISH -> tropicalFish += count;
                case COOKED_COD -> cookedCod += count;
                case COOKED_SALMON -> cookedSalmon += count;
            }
        }
    }
}
