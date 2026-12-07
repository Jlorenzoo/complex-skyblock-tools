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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.lwjgl.glfw.GLFW;

public final class ChestHaul {
    public enum Style {
        CARD("Unified card", "Sleek glass card with icons & accents"),
        CLEAN("Clean text", "Borderless shadowed telemetry"),
        STRIPS("Slim strips", "Tinted rows with accent bars"),
        THEMED("Complexify card", "Theme-aware card with best-payout highlight"),
        CLASSIC("Classic panel", "Original chest haul side panels");

        public final String label;
        public final String description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String value) {
            if (value == null) return CARD;
            return switch (value) {
                case "CLEAN" -> CLEAN;
                case "STRIPS" -> STRIPS;
                case "THEMED" -> THEMED;
                case "CLASSIC" -> CLASSIC;
                default -> CARD;
            };
        }
    }

    public interface ContainerAccess {
        void toolkit$registerHaul(Minecraft client);
    }

    private static final int BUTTON_HEIGHT = 18;
    private static final int GAP = 4;
    private static final int PANEL_HEIGHT = 103;
    private static final int PANEL_MAX_WIDTH = 144;
    private static final int MIN_BUTTON_WIDTH = 66;
    private static final int EDGE = 3;

    private static final int COLOR_BASE = 0xFFF2C14E;
    private static final int COLOR_BOOSTED = ToolkitTheme.MONEY_TIMER;
    private static final int COLOR_SHOPS = 0xFF56CCF2;
    private static final int COLOR_CRIMSON = 0xFFE5254A;
    private static final int COLOR_LABEL = 0xFFB8C0CE;
    private static final int COLOR_MUTED = 0xFF8B93A3;
    private static final int COLOR_VALUE = 0xFFF5F7FB;
    private static final int BG_CARD = 0xC60C0F15;
    private static final int BG_STRIP = 0xB20C0F15;
    private static final int BORDER_GLASS = 0x28FFFFFF;
    private static final int DIVIDER_GLASS = 0x1EFFFFFF;

    private static ItemStack chestIcon, shulkerIcon, haulIcon, baseIcon, boostedIcon, shopIcon;

    private static ItemStack chestIcon() { return chestIcon != null ? chestIcon : (chestIcon = new ItemStack(Items.CHEST)); }
    private static ItemStack shulkerIcon() { return shulkerIcon != null ? shulkerIcon : (shulkerIcon = new ItemStack(Items.SHULKER_BOX)); }
    private static ItemStack haulIcon() { return haulIcon != null ? haulIcon : (haulIcon = new ItemStack(Items.ENDER_CHEST)); }
    private static ItemStack baseIcon() { return baseIcon != null ? baseIcon : (baseIcon = new ItemStack(Items.GOLD_INGOT)); }
    private static ItemStack boostedIcon() { return boostedIcon != null ? boostedIcon : (boostedIcon = new ItemStack(Items.EMERALD)); }
    private static ItemStack shopIcon() { return shopIcon != null ? shopIcon : (shopIcon = new ItemStack(Items.DIAMOND)); }

    private record Metric(String label, String value, int accent, ItemStack icon, boolean partial, boolean best) {}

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
        var config = ToolkitConfig.get();
        boolean shulker = screen.getMenu() instanceof ShulkerBoxMenu;
        String container = shulker ? "This shulker" : "This chest";
        panel(graphics, client.font, chestLeft - GAP - leftWidth, panelTop, leftWidth, container,
                shulker ? shulkerIcon() : chestIcon(), preview, preview.fish() + " fish",
                config.haulOverlayStyle, config.haulOverlayShowIcons);
        var total = haul.totals();
        panel(graphics, client.font, chestRight + GAP, panelTop, rightWidth, "Current Haul",
                haulIcon(), total, total.fish() + " fish · " + haul.entries().size() + " saved",
                config.haulOverlayStyle, config.haulOverlayShowIcons);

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

    /** Renders a live scaled preview of a Chest Haul style inside a settings preview stage. */
    public static void renderStylePreview(GuiGraphicsExtractor graphics, Minecraft mc, Style style,
                                          int x, int y, int width, int height, boolean showIcons) {
        Metric[] sample = {
                new Metric("Base /sell", "24.4M IGM", COLOR_BASE, baseIcon(), false, false),
                new Metric("/sell · 320%", "78.0M IGM", COLOR_BOOSTED, boostedIcon(), false, true),
                new Metric("Player shops", "30.3M IGM", COLOR_SHOPS, shopIcon(), false, false)
        };
        int baseW = 140;
        int baseH = PANEL_HEIGHT;
        float fit = Math.min((width - 6f) / baseW, (height - 4f) / baseH);
        fit = Math.clamp(fit, 0.35f, 1.0f);
        float drawX = x + (width - baseW * fit) / 2f;
        float drawY = y + (height - baseH * fit) / 2f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(drawX, drawY);
        graphics.pose().scale(fit, fit);
        renderPanel(graphics, mc.font, 0, 0, baseW, "This chest", chestIcon(), "3242 fish", sample, style, showIcons);
        graphics.pose().popMatrix();
    }

    private static void panel(GuiGraphicsExtractor graphics, Font font, int x, int top, int width, String title,
                              ItemStack headerIcon, CurrentHaul.Contents contents, String count,
                              Style style, boolean showIcons) {
        if (width <= 12) return;
        var config = ToolkitConfig.get();
        var sell = contents.value(config);
        var players = contents.playerShops(config, FishMarketPrices.INSTANCE.state());
        var estimate = CurrentHaul.estimateSell(sell, players, config);
        boolean boostedBest = estimate.gross() > 0 && estimate.gross() >= players.igm();
        boolean shopsBest = players.igm() > 0 && players.igm() > estimate.gross();
        Metric[] metrics = {
                new Metric("Base /sell", formatIgm(sell.igm(), sell.partial()), COLOR_BASE, baseIcon(), sell.partial(), false),
                new Metric("/sell · " + estimate.percent() + "%", formatIgm(estimate.gross(), sell.partial()), COLOR_BOOSTED, boostedIcon(), sell.partial(), boostedBest),
                new Metric("Player shops", formatIgm(players.igm(), players.partial()), COLOR_SHOPS, shopIcon(), players.partial(), shopsBest)
        };
        renderPanel(graphics, font, x, top, width, title, headerIcon, count, metrics, style, showIcons);
    }

    private static String formatIgm(double igm, boolean partial) {
        return partial && igm == 0 ? "Unpriced" : (partial ? "~" : "") + CompactMoney.display(igm) + " IGM";
    }

    private static void renderPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                    ItemStack headerIcon, String count, Metric[] metrics, Style style, boolean showIcons) {
        switch (style) {
            case CARD -> renderCardPanel(g, font, x, top, width, title, headerIcon, count, metrics, showIcons);
            case CLEAN -> renderCleanPanel(g, font, x, top, width, title, headerIcon, count, metrics, showIcons);
            case STRIPS -> renderStripsPanel(g, font, x, top, width, title, headerIcon, count, metrics, showIcons);
            case THEMED -> renderThemedPanel(g, font, x, top, width, title, headerIcon, count, metrics, showIcons);
            case CLASSIC -> renderClassicPanel(g, font, x, top, width, title, count, metrics);
        }
    }

    private static void renderCardPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                        ItemStack headerIcon, String count, Metric[] metrics, boolean showIcons) {
        ToolkitTheme.fillRound(g, x, top, width, PANEL_HEIGHT, 4, BG_CARD);
        ToolkitTheme.outlineRound(g, x, top, width, PANEL_HEIGHT, 4, BORDER_GLASS);
        g.fill(x + 4, top + 1, x + width - 4, top + 2, COLOR_CRIMSON);

        int padX = 6;
        int headerX = x + padX;
        if (showIcons && width >= 88) {
            drawScaledItem(g, headerIcon, headerX, top + 6, 10);
            headerX += 13;
        }
        int headerW = Math.max(16, x + width - padX - headerX);
        drawFittedText(g, font, title, headerX, top + 6, headerW, 0xFFFF6B81, 0.85f, false);
        drawFittedText(g, font, count, headerX, top + 16, headerW, COLOR_MUTED, 0.72f, false);
        g.fill(x + padX, top + 27, x + width - padX, top + 28, DIVIDER_GLASS);

        int rowY = top + 32;
        for (var m : metrics) {
            g.fill(x + padX, rowY + 1, x + padX + 2, rowY + 18, m.accent());
            int innerX = x + padX + 5;
            if (showIcons && width >= 92) {
                drawScaledItem(g, m.icon(), innerX, rowY + 4, 10);
                innerX += 13;
            }
            int innerW = Math.max(16, x + width - padX - innerX);
            drawFittedText(g, font, m.label(), innerX, rowY + 1, innerW, COLOR_LABEL, 0.72f, false);
            int valColor = m.partial() ? COLOR_MUTED : (m.best() ? m.accent() : COLOR_VALUE);
            drawFittedText(g, font, m.value(), innerX, rowY + 10, innerW, valColor, 0.84f, false);
            rowY += 23;
        }
    }

    private static void renderCleanPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                         ItemStack headerIcon, String count, Metric[] metrics, boolean showIcons) {
        int padX = 4;
        g.fill(x + padX, top + 5, x + padX + 2, top + 24, COLOR_CRIMSON);
        int headerX = x + padX + 5;
        if (showIcons && width >= 84) {
            drawScaledItem(g, headerIcon, headerX, top + 6, 10);
            headerX += 13;
        }
        int headerW = Math.max(16, x + width - padX - headerX);
        drawFittedText(g, font, title, headerX, top + 5, headerW, 0xFFFF6B81, 0.88f, true);
        drawFittedText(g, font, count, headerX, top + 16, headerW, COLOR_LABEL, 0.74f, true);

        int rowY = top + 31;
        for (var m : metrics) {
            int innerX = x + padX;
            if (showIcons && width >= 88) {
                drawScaledItem(g, m.icon(), innerX, rowY + 4, 10);
                innerX += 13;
            }
            int innerW = Math.max(16, x + width - padX - innerX);
            drawFittedText(g, font, m.label(), innerX, rowY + 1, innerW, m.accent(), 0.74f, true);
            int valColor = m.partial() ? COLOR_MUTED : COLOR_VALUE;
            drawFittedText(g, font, m.value(), innerX, rowY + 10, innerW, valColor, 0.86f, true);
            rowY += 23;
        }
    }

    private static void renderStripsPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                          ItemStack headerIcon, String count, Metric[] metrics, boolean showIcons) {
        // Header strip
        ToolkitTheme.fillRound(g, x, top, width, 24, 3, BG_STRIP);
        g.fill(x + 1, top + 3, x + 3, top + 21, COLOR_CRIMSON);
        int headerX = x + 6;
        if (showIcons && width >= 88) {
            drawScaledItem(g, headerIcon, headerX, top + 7, 10);
            headerX += 13;
        }
        int headerW = Math.max(16, x + width - 5 - headerX);
        drawFittedText(g, font, title, headerX, top + 4, headerW, COLOR_VALUE, 0.82f, false);
        drawFittedText(g, font, count, headerX, top + 14, headerW, COLOR_MUTED, 0.70f, false);

        int rowY = top + 27;
        for (var m : metrics) {
            int rowH = 23;
            ToolkitTheme.fillRound(g, x, rowY, width, rowH, 3, BG_STRIP);
            g.fill(x + 1, rowY + 3, x + 3, rowY + rowH - 3, m.accent());
            int innerX = x + 6;
            if (showIcons && width >= 92) {
                drawScaledItem(g, m.icon(), innerX, rowY + 6, 10);
                innerX += 13;
            }
            int innerW = Math.max(16, x + width - 5 - innerX);
            drawFittedText(g, font, m.label(), innerX, rowY + 3, innerW, COLOR_LABEL, 0.72f, false);
            int valColor = m.partial() ? COLOR_MUTED : (m.best() ? m.accent() : COLOR_VALUE);
            drawFittedText(g, font, m.value(), innerX, rowY + 12, innerW, valColor, 0.84f, false);
            rowY += rowH + 3;
        }
    }

    private static void renderThemedPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                          ItemStack headerIcon, String count, Metric[] metrics, boolean showIcons) {
        var colors = ToolkitTheme.palette();
        ToolkitTheme.rounded(g, x, top, width, PANEL_HEIGHT, 5, colors.border());
        ToolkitTheme.rounded(g, x + 1, top + 1, width - 2, PANEL_HEIGHT - 2, 4, colors.panel());
        ToolkitTheme.fillRound(g, x + 3, top + 3, width - 6, 24, 3, colors.accentSurface());

        int headerX = x + 7;
        if (showIcons && width >= 88) {
            drawScaledItem(g, headerIcon, headerX, top + 10, 10);
            headerX += 13;
        }
        int headerW = Math.max(16, x + width - 7 - headerX);
        drawFittedText(g, font, title, headerX, top + 6, headerW, colors.accent(), 0.85f, false);
        drawFittedText(g, font, count, headerX, top + 16, headerW, colors.muted(), 0.72f, false);

        int rowY = top + 31;
        for (var m : metrics) {
            if (m.best() && !m.partial()) {
                ToolkitTheme.fillRound(g, x + 3, rowY, width - 6, 21, 3, colors.surface());
                g.fill(x + 4, rowY + 3, x + 6, rowY + 18, colors.moneyText());
            }
            int innerX = x + 8;
            if (showIcons && width >= 92) {
                drawScaledItem(g, m.icon(), innerX, rowY + 5, 10);
                innerX += 13;
            }
            int innerW = Math.max(16, x + width - 7 - innerX);
            drawFittedText(g, font, m.label(), innerX, rowY + 2, innerW, colors.muted(), 0.72f, false);
            int valColor = m.partial() ? colors.muted() : (m.best() ? colors.moneyText() : colors.text());
            drawFittedText(g, font, m.value(), innerX, rowY + 11, innerW, valColor, 0.84f, false);
            rowY += 23;
        }
    }

    private static void renderClassicPanel(GuiGraphicsExtractor g, Font font, int x, int top, int width, String title,
                                           String count, Metric[] metrics) {
        var colors = ToolkitTheme.palette();
        ToolkitTheme.rounded(g, x, top, width, PANEL_HEIGHT, 5, colors.border());
        ToolkitTheme.rounded(g, x + 1, top + 1, width - 2, PANEL_HEIGHT - 2, 4, colors.panel());
        int textX = x + 6;
        int textWidth = width - 12;
        drawFittedText(g, font, title, textX, top + 7, textWidth, colors.accent(), ToolkitTheme.MENU_TEXT_SCALE, false);
        drawFittedText(g, font, count, textX, top + 19, textWidth, colors.muted(), ToolkitTheme.MENU_TEXT_SCALE, false);
        g.fill(textX, top + 29, x + width - 6, top + 30, colors.divider());
        int[] ys = {35, 56, 77};
        for (int i = 0; i < metrics.length; i++) {
            var m = metrics[i];
            drawFittedText(g, font, m.label(), textX, top + ys[i], textWidth, colors.muted(), ToolkitTheme.MENU_TEXT_SCALE, false);
            drawFittedText(g, font, m.value(), textX, top + ys[i] + 10, textWidth, m.partial() ? colors.muted() : colors.text(), ToolkitTheme.MENU_TEXT_SCALE, false);
        }
    }

    private static void drawFittedText(GuiGraphicsExtractor g, Font font, String text, int x, int y,
                                       int maxWidth, int color, float baseScale, boolean shadow) {
        int rawW = Math.max(1, font.width(text));
        float scale = Math.min(baseScale, (float) maxWidth / rawW);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    private static void drawScaledItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int targetSize) {
        if (stack == null || stack.isEmpty()) return;
        float factor = targetSize / 16f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(factor, factor);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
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
