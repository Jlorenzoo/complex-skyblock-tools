package com.skyblocktoolkit;

import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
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
    private static final int PANEL_HEIGHT = 103;
    private static final int PANEL_MAX_WIDTH = 144;
    private static final int MIN_BUTTON_WIDTH = 66;
    private static final int EDGE = 3;

    private final AbstractContainerScreen<?> screen;
    private Button addButton;
    private Button resetButton;
    private int chestLeft, chestRight, panelTop, leftWidth, rightWidth;
    private long nextPreviewScan;
    private CurrentHaul.Contents preview;
    private boolean held;
    private boolean capturedClick;
    private boolean saved;
    private boolean confirmingReset;
    private boolean resetFailed;
    private String feedback = "";

    public ChestHaul(AbstractContainerScreen<?> screen) { this.screen = screen; }

    public void register(Minecraft client, int left, int top, int width, int height, int screenWidth, int screenHeight) {
        addButton = resetButton = null;
        capturedClick = held = confirmingReset = resetFailed = false;
        String title = screen.getTitle().getString();
        if (storageSlots(screen.getMenu()) == 0 || ShopFishTracker.isServerShop(title)
                || ShopFishPrices.fromShopTitle(title) != null) return;

        chestLeft = left;
        chestRight = left + width;
        leftWidth = Math.min(PANEL_MAX_WIDTH, left - GAP - EDGE);
        rightWidth = Math.min(PANEL_MAX_WIDTH, screenWidth - chestRight - GAP - EDGE);

        int resetHeight = rightWidth >= ToolkitTheme.textWidth(client.font, "Reset Haul") + 12
                && screenHeight >= PANEL_HEIGHT + GAP + BUTTON_HEIGHT + 2 * EDGE ? GAP + BUTTON_HEIGHT : 0;
        panelTop = Math.clamp(top, EDGE, Math.max(EDGE, screenHeight - PANEL_HEIGHT - resetHeight - EDGE));
        if (resetHeight > 0) {
            int resetWidth = Math.min(104, rightWidth);
            resetButton = ToolkitButton.action("Reset Haul", ignored -> resetHaul(),
                    chestRight + GAP + rightWidth - resetWidth, panelTop + PANEL_HEIGHT + GAP,
                    resetWidth, BUTTON_HEIGHT);
            resetButton.setTooltip(Tooltip.create(Component.literal("Clear all saved scans from Current Haul")));
        }

        int buttonWidth = 104;
        int x = left + (width - buttonWidth) / 2;
        int y = top + height + GAP;
        if (y + BUTTON_HEIGHT > screenHeight) {
            y = top - GAP - BUTTON_HEIGHT;
            if (y < 0) {
                boolean useRight = leftWidth < MIN_BUTTON_WIDTH;
                buttonWidth = Math.min(buttonWidth, useRight ? rightWidth : leftWidth);
                x = useRight ? chestRight + GAP : left - GAP - buttonWidth;
                int panelBottom = panelTop + PANEL_HEIGHT + (useRight ? resetHeight : 0);
                y = Math.min(screenHeight - BUTTON_HEIGHT - EDGE,
                        Math.max(panelBottom + GAP, top + (height - BUTTON_HEIGHT) / 2));
            }
        }

        if (buttonWidth >= MIN_BUTTON_WIDTH) {
            addButton = ToolkitMod.obsidianButton(Component.literal("Add to Haul"), ignored -> capture(),
                    x, y, buttonWidth, BUTTON_HEIGHT, () -> {
                        var colors = ToolkitTheme.palette();
                        return saved ? colors.moneyText() : !feedback.isEmpty() ? colors.error() : colors.brand();
                    });
            addButton.setTooltip(Tooltip.create(Component.literal("Scan chest & shulkers into Current Haul")));
        }
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, key) -> {
            if (screen.getFocused() instanceof EditBox || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            if (!held) {
                feedback = "";
                nextPreviewScan = 0;
                resetFailed = false;
            }
            held = true;
            return false;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((current, key) -> {
            if (!held || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            held = confirmingReset = false;
            return false;
        });
        ScreenMouseEvents.allowMouseClick(screen).register((current, click) -> {
            if (!visible(client) || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            Button target = null;
            if (resetButton != null) {
                resetButton.active = !CurrentHaul.get().entries().isEmpty();
                if (resetButton.active && resetButton.isMouseOver(click.x(), click.y())) target = resetButton;
            }
            if (target == null) confirmingReset = false;
            if (target == null && addButton != null && addButton.isMouseOver(click.x(), click.y())) target = addButton;
            if (target == null) return true;
            // A haul click must never reach vanilla's outside-of-container item actions.
            capturedClick = true;
            target.mouseClicked(click, false);
            return false;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((current, click, dx, dy) ->
                !capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ScreenMouseEvents.allowMouseRelease(screen).register((current, click) -> {
            if (!capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            capturedClick = false;
            return false;
        });
        ScreenEvents.remove(screen).register(current -> held = confirmingReset = false);
    }

    private boolean visible(Minecraft client) {
        if (!client.isWindowActive()) held = false;
        boolean visible = held && screen.getMenu().getCarried().isEmpty();
        if (!visible) confirmingReset = false;
        return visible;
    }

    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
        var client = Minecraft.getInstance();
        if (!visible(client)) return;
        long now = Util.getMillis();
        if (now >= nextPreviewScan || preview == null) {
            preview = scan(screen.getMenu());
            nextPreviewScan = now + 200;
        }
        var haul = CurrentHaul.get();
        String container = screen.getMenu() instanceof ShulkerBoxMenu ? "This shulker" : "This chest";
        panel(graphics, client.font, chestLeft - GAP - leftWidth, leftWidth, container, preview,
                preview.fish() + " fish");
        var total = haul.totals();
        panel(graphics, client.font, chestRight + GAP, rightWidth, "Current Haul", total,
                total.fish() + " fish · " + haul.entries().size() + " saved");

        if (addButton != null) {
            String label = !feedback.isEmpty() ? feedback : saved ? "Added to Haul" : "Add to Haul";
            addButton.setMessage(Component.literal(label));
            addButton.extractRenderState(graphics, mouseX, mouseY, tick);
        }
        if (resetButton != null) {
            resetButton.active = !haul.entries().isEmpty();
            String label = confirmingReset ? "Confirm" : resetFailed ? "Reset failed" : "Reset Haul";
            resetButton.setMessage(Component.literal(label));
            resetButton.extractRenderState(graphics, mouseX, mouseY, tick);
        }
    }

    private void panel(GuiGraphicsExtractor graphics, Font font, int x, int width, String title,
                       CurrentHaul.Contents contents, String count) {
        if (width <= 12) return;
        var config = ToolkitConfig.get();
        var colors = ToolkitTheme.palette();
        var sell = contents.value(config);
        var players = contents.playerShops(config, FishMarketPrices.INSTANCE.state());
        var estimate = CurrentHaul.estimateSell(sell, players, config);
        ToolkitTheme.rounded(graphics, x, panelTop, width, PANEL_HEIGHT, 5, colors.border());
        ToolkitTheme.rounded(graphics, x + 1, panelTop + 1, width - 2, PANEL_HEIGHT - 2, 4, colors.panel());
        int textX = x + 6;
        int textWidth = width - 12;
        panelText(graphics, font, title, textX, 7, textWidth, colors.accent());
        panelText(graphics, font, count, textX, 19, textWidth, colors.muted());
        graphics.fill(textX, panelTop + 29, x + width - 6, panelTop + 30, colors.divider());
        panelValue(graphics, font, "Base /sell", sell.igm(), sell.partial(), textX, 35, textWidth, colors);
        panelValue(graphics, font, "/sell · " + estimate.percent() + "%", estimate.gross(), sell.partial(),
                textX, 56, textWidth, colors);
        panelValue(graphics, font, "Player shops", players.igm(), players.partial(), textX, 77, textWidth, colors);
    }

    private void panelValue(GuiGraphicsExtractor graphics, Font font, String label, double igm, boolean partial,
                            int x, int y, int width, ToolkitPalette colors) {
        panelText(graphics, font, label, x, y, width, colors.muted());
        String value = partial && igm == 0 ? "Unpriced" : (partial ? "~" : "") + CompactMoney.display(igm) + " IGM";
        panelText(graphics, font, value, x, y + 10, width, partial ? colors.muted() : colors.text());
    }

    private void panelText(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int width, int color) {
        float scale = Math.min(ToolkitTheme.MENU_TEXT_SCALE, (float) width / font.width(text));
        ToolkitTheme.text(graphics, font, text, x, panelTop + y, color, scale);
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

    private void resetHaul() {
        if (!confirmingReset) {
            confirmingReset = true;
            resetFailed = false;
            return;
        }
        confirmingReset = false;
        resetFailed = !CurrentHaul.get().reset();
        if (!resetFailed) {
            saved = false;
            feedback = "";
        }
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
