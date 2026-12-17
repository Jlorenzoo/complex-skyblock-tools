package com.skyblocktoolkit;

import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.lwjgl.glfw.GLFW;

import static com.skyblocktoolkit.ChestHaulLayout.*;

public final class ChestHaul {
    public enum Style {
        CARD("Integrated", "Compact translucent panels with a continuous chest frame"),
        VANILLA("Match chest", "Uses the same container texture and font as your chest"),
        CLEAN("Clean text", "Docked frame with simplified value rows"),
        STRIPS("Slim strips", "Tinted rows with accent bars"),
        THEMED("Complexify card", "Theme-aware card with best-payout highlight"),
        CLASSIC("Classic panel", "Simple solid panels with minimal row accents");
        public final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) { case "VANILLA" -> VANILLA; case "CLEAN" -> CLEAN; case "STRIPS" -> STRIPS; case "THEMED" -> THEMED; case "CLASSIC" -> CLASSIC; default -> CARD; };
        }
    }

    public interface ContainerAccess { void toolkit$registerHaul(Minecraft client); }

    private static final int COLOR_BASE = 0xFFF2C14E, COLOR_BOOSTED = ToolkitTheme.MONEY_TIMER, COLOR_SHOPS = 0xFF56CCF2;
    private static ItemStack chestIcon() { return ToolkitTheme.iconStack(Items.CHEST); }
    private static ItemStack shulkerIcon() { return ToolkitTheme.iconStack(Items.SHULKER_BOX); }
    private static ItemStack haulIcon() { return ToolkitTheme.iconStack(Items.ENDER_CHEST); }
    private static ItemStack baseIcon() { return ToolkitTheme.iconStack(Items.GOLD_INGOT); }
    private static ItemStack boostedIcon() { return ToolkitTheme.iconStack(Items.EMERALD); }
    private static ItemStack shopIcon() { return ToolkitTheme.iconStack(Items.DIAMOND); }

    private record Metric(String label, String value, int accent, ItemStack icon, boolean partial, boolean best) {}

    private final AbstractContainerScreen<?> screen;
    private Button addButton, resetButton;
    private ChestHaulLayout.Panels panels;
    private static Player hudPlayer;
    private static CurrentHaul.Contents hudPreview;
    private static long nextHudScan;
    private Style registeredStyle;
    private long nextPreviewScan;
    private CurrentHaul.Contents preview;
    private boolean held, capturedClick, saved, confirmingReset, resetFailed;
    private String feedback = "", sellChecked = "", marketChecked = "";

    public ChestHaul(AbstractContainerScreen<?> screen) { this.screen = screen; }

    public void register(Minecraft client, int left, int top, int width, int height, int screenWidth, int screenHeight) {
        addButton = resetButton = null;
        capturedClick = held = confirmingReset = resetFailed = false;
        String title = screen.getTitle().getString();
        boolean inventory = screen instanceof InventoryScreen;
        if (!inventory && (storageSlots(screen.getMenu()) == 0 || ShopFishTracker.isServerShop(title)
                || ShopFishPrices.fromShopTitle(title) != null || AuctionSlotOverlay.isAuctionOrBidWars(title))) return;

        registeredStyle = ToolkitConfig.get().haulOverlayStyle;
        panels = ChestHaulLayout.at(left, top, width, height, screenWidth, screenHeight, registeredStyle == Style.CARD);
        if (!inventory && panels.reset() != null) {
            var reset = panels.reset();
            resetButton = action("Reset", this::resetHaul, reset, false);
            resetButton.setTooltip(Tooltip.create(Component.literal("Clear all saved scans from Current Haul")));
        }
        if (!inventory && panels.add() != null) {
            var add = panels.add();
            addButton = action("Add to Haul", this::capture, add, true);
            addButton.setTooltip(Tooltip.create(Component.literal("Scan this container and its shulkers into Current Haul")));
        }
        ScreenKeyboardEvents.allowKeyPress(screen).register((cur, key) -> {
            if (screen.getFocused() instanceof EditBox || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            if (!held) { feedback = ""; nextPreviewScan = 0; resetFailed = false; }
            held = true;
            return inventory; // Don't consume keys that may be used in the vanilla recipe book.
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((cur, key) -> {
            if (!held || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            held = confirmingReset = false;
            return inventory;
        });
        ScreenEvents.remove(screen).register(cur -> held = confirmingReset = false);
        if (inventory) return; // A live inventory preview, never a saved container.
        ScreenMouseEvents.allowMouseClick(screen).register((cur, click) -> {
            if (!visible(client) || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            Button target = null;
            if (resetButton != null) {
                resetButton.active = !CurrentHaul.get().entries().isEmpty();
                if (resetButton.active && resetButton.isMouseOver(click.x(), click.y())) target = resetButton;
            }
            if (target == null) confirmingReset = false;
            if (target == null && addButton != null && addButton.isMouseOver(click.x(), click.y())) target = addButton;
            if (target == null) return true;
            capturedClick = true; target.mouseClicked(click, false); return false;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((cur, click, dx, dy) -> !capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ScreenMouseEvents.allowMouseRelease(screen).register((cur, click) -> {
            if (!capturedClick || click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
            capturedClick = false; return false;
        });
    }

    private Button action(String title, Runnable click, ActionBounds bounds, boolean add) {
        if (registeredStyle == Style.CARD) {
            return ChestHaulIntegrated.action(title, click, bounds, add, add ? panels.left().visible() : panels.right().visible());
        }
        if (registeredStyle == Style.VANILLA) {
            return Button.builder(Component.literal(title), ignore -> click.run())
                .bounds(bounds.x(), bounds.y(), bounds.width(), BUTTON_H).build();
        }
        return ToolkitButton.action(title, ignore -> click.run(), bounds.x(), bounds.y(), bounds.width(), BUTTON_H);
    }

    private boolean visible(Minecraft client) {
        if (!client.isWindowActive()) held = false;
        boolean v = held && screen.getMenu().getCarried().isEmpty();
        if (!v) confirmingReset = false;
        return v;
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick, int left, int top, int width, int height) {
        var client = Minecraft.getInstance();
        if (!visible(client)) return;
        long now = Util.getMillis();
        if (screen instanceof InventoryScreen) {
            if (client.player == null) return;
            if (now >= nextPreviewScan || preview == null) {
                preview = scanInventory(client.player.getInventory(), client.player.getOffhandItem());
                nextPreviewScan = now + 200;
            }
            var bounds = inventoryCard(screen.width, screen.height, left, top, width, height);
            if (bounds != null) renderInventoryCard(g, client.font, preview, bounds);
            return;
        }
        var haul = CurrentHaul.get(); var cfg = ToolkitConfig.get();
        var market = FishMarketPrices.INSTANCE.state();
        if (now >= nextPreviewScan || preview == null) {
            preview = scan(screen.getMenu());
            nextPreviewScan = now + 200;
            long wallTime = System.currentTimeMillis();
            sellChecked = FishPriceFreshness.checked(cfg.lastFishShopCheck(), wallTime);
            marketChecked = (cfg.liveFishPrices ? FishPriceFreshness.checked(market.checkedAt(), wallTime) : "manual");
        }
        boolean shulker = screen.getMenu() instanceof ShulkerBoxMenu;
        var total = haul.totals();
        var style = registeredStyle;
        if (style == Style.CARD) ChestHaulIntegrated.frame(g, panels, height);
        var colors = ToolkitTheme.palette();
        boolean icons = cfg.haulOverlayShowIcons;
        if (panels.left().visible()) {
            String title = shulker ? "This shulker" : "This chest";
            ItemStack icon = shulker ? shulkerIcon() : chestIcon();
            if (screen.getMenu() instanceof HopperMenu) {
                title = "This hopper";
                icon = ToolkitTheme.iconStack(Items.HOPPER);
            } else if (screen.getMenu() instanceof DispenserMenu) {
                // Droppers and dispensers share a menu. Keep the actual container name.
                title = screen.getTitle().getString();
                icon = ToolkitTheme.iconStack(title.equals(Component.translatable("container.dropper").getString())
                        ? Items.DROPPER : Items.DISPENSER);
            }
            renderRail(g, client.font, panels, panels.left(), false, title, icon,
                preview.countLabel(),
                stats(preview, cfg, market).metrics(), style, icons, shulker);
            renderPriceChecks(g, client.font, panels.left(), panels.summaryY(), panels.summaryHeight(),
                sellChecked, marketChecked, colors, style);
        }
        if (panels.right().visible()) {
            var sale = stats(total, cfg, market);
            int savedCount = haul.entries().size();
            boolean skipped = total.unknownBoxes() > 0;
            renderRail(g, client.font, panels, panels.right(), true,
                skipped ? "Current Haul (" + savedCount + ")" : "Current Haul", haulIcon(),
                total.countLabel() + (skipped ? "" : " · " + savedCount + " saved"), sale.metrics(), style, icons, shulker);
            renderProfit(g, client.font, panels, total, sale, style);
        }
        renderGcRate(g, client.font, screen.width, cfg.prices.cashPerGc(), colors, style == Style.VANILLA, shulker);
        if (addButton != null) {
            addButton.setMessage(Component.literal(!feedback.isEmpty() ? feedback : saved ? "Added" : "Add to Haul"));
            addButton.extractRenderState(g, mouseX, mouseY, tick);
        }
        if (resetButton != null) {
            resetButton.active = !haul.entries().isEmpty();
            resetButton.setMessage(Component.literal(confirmingReset ? "Confirm" : resetFailed ? "Failed" : "Reset"));
            resetButton.extractRenderState(g, mouseX, mouseY, tick);
        }
    }

    public static void renderInventoryHud(GuiGraphicsExtractor g, Minecraft client) {
        if (client.player == null || !client.isWindowActive() || client.gui.hud.isHidden()
                || !ToolkitMod.earningsDetailsHeld(client)) {
            hudPlayer = null;
            hudPreview = null;
            return;
        }
        long now = Util.getMillis();
        if (hudPlayer != client.player || hudPreview == null || now >= nextHudScan) {
            hudPlayer = client.player;
            hudPreview = scanInventory(client.player.getInventory(), client.player.getOffhandItem());
            nextHudScan = now + 200;
        }
        // Keep the shared shortcut quiet while playing if there is nothing to appraise.
        if (hudPreview.fish() == 0 && hudPreview.unknownBoxes() == 0) return;
        int w = Math.min(INVENTORY_CARD_W, g.guiWidth() - 8);
        int y = g.guiHeight() - 54 - INVENTORY_CARD_H;
        if (w >= 70 && y >= 4) {
            int x = y > g.guiHeight() / 2 + 5 ? (g.guiWidth() - w) / 2 : g.guiWidth() - w - 4;
            renderInventoryCard(g, client.font, hudPreview, new InventoryCard(x, y, w));
        }
    }

    private static void renderInventoryCard(GuiGraphicsExtractor g, Font f, CurrentHaul.Contents contents, InventoryCard card) {
        var cfg = ToolkitConfig.get();
        var colors = ToolkitTheme.palette();
        var sale = stats(contents, cfg, FishMarketPrices.INSTANCE.state());
        int x = card.x(), y = card.y(), w = card.width();
        ToolkitTheme.fillRound(g, x, y, w, INVENTORY_CARD_H, 5, colors.panel());
        ToolkitTheme.outlineRound(g, x, y, w, INVENTORY_CARD_H, 5, colors.divider());
        drawFit(g, f, "Your inventory", x + 7, y + 7, w - 14, colors.text(), .93f, false);
        drawFit(g, f, contents.countLabel(),
                x + 7, y + 19, w - 14, colors.muted(), .80f, false);
        g.fill(x + 6, y + 29, x + w - 6, y + 30, colors.divider());

        for (int i = 0; i < sale.metrics().length; i++) {
            var metric = sale.metrics()[i];
            inventoryRow(g, f, card, y + 33 + i * 11, metric.label(), metric.value(), metric.best() ? colors.moneyText() : colors.text());
        }
        if (contents.fish() != 0 || contents.unknownBoxes() != 0) {
            var profit = sale.estimate().profitDisplay(contents);
            inventoryRow(g, f, card, y + 70, "Profit vs shops", profit.text(),
                    profit.sign() == 0 ? colors.muted() : profit.sign() < 0 ? colors.error() : colors.moneyText());
        }
    }

    private static void inventoryRow(GuiGraphicsExtractor g, Font f, InventoryCard card, int y, String label, String value, int tone) {
        int left = card.x() + 7, right = card.x() + card.width() - 7;
        if (card.width() < 90) {
            if (label.equals("Base /sell")) label = "Shop";
            else if (label.startsWith("/sell · ")) label = label.substring("/sell · ".length()) + " sell";
            else if (label.equals("Player shops")) label = "Players";
        }
        int split = left + (right - left) * 51 / 100;
        String display = card.width() < 115 && value.endsWith(" IGM") ? value.substring(0, value.length() - 4) : value;
        float scale = Math.min(.85f, (float) (right - split) / Math.max(1, f.width(display)));
        drawFit(g, f, label, left, y, split - left - 3, ToolkitTheme.palette().muted(), .82f, false);
        drawFit(g, f, display, right - (int) Math.ceil(f.width(display) * scale), y, right - split, tone, scale, false);
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        Metric[] sample = {
            new Metric("Base /sell", "24.4M IGM", COLOR_BASE, baseIcon(), false, false),
            new Metric("/sell · 320%", "78.0M IGM", COLOR_BOOSTED, boostedIcon(), false, true),
            new Metric("Player shops", "30.3M IGM", COLOR_SHOPS, shopIcon(), false, false)
        };
        boolean integrated = style == Style.CARD;
        int previewWidth = integrated ? INTEGRATED_MAX_W : 140;
        var layout = ChestHaulLayout.at(143, 0, 176, 166, 462, 166, integrated);
        ToolkitTheme.previewStage(g, x, y, w, h, previewWidth, layout.height(), 0.30f, 1.0f,
            () -> {
                var rail = new Rail(0, previewWidth);
                if (integrated) ChestHaulIntegrated.previewFrame(g, rail, layout.height());
                var colors = ToolkitTheme.palette();
                renderRail(g, mc.font, layout, rail, false, "This chest", chestIcon(), "3242 fish", sample, style, icons, false);
                renderPriceChecks(g, mc.font, rail, layout.summaryY(), layout.summaryHeight(),
                    "14:32", "14:28", colors, style);
                if (integrated) {
                    ChestHaulIntegrated.footer(g, mc.font, 1, layout.footerY(), rail.width() - 2, INTEGRATED_FOOTER_H,
                        "Add to Haul", true, true, false);
                } else if (style == Style.VANILLA) {
                    ChestHaulSkin.inset(g, PAD, layout.footerY(), rail.width() - 2 * PAD, BUTTON_H);
                    ChestHaulSkin.text(g, mc.font, "Add to Haul", PAD + 5, layout.footerY() + 4,
                        rail.width() - 2 * PAD - 10, ChestHaulSkin.TEXT, 0.85f);
                } else {
                    inset(g, rail, layout.footerY(), BUTTON_H, colors.accentSurface());
                    drawFit(g, mc.font, "Add to Haul", PAD + 5, layout.footerY() + 4, rail.width() - 2 * PAD - 10, colors.accent(), 0.77f, false);
                }
            });
    }

    private record Sale(CurrentHaul.SellEstimate estimate, Metric[] metrics) {}

    private static Sale stats(CurrentHaul.Contents c, ToolkitConfig cfg, FishMarketPrices.State market) {
        var sell = c.value(cfg);
        var players = c.playerShops(cfg, market);
        var est = CurrentHaul.estimateSell(sell, players, cfg);
        return new Sale(est, new Metric[] {
            new Metric("Base /sell", fmtIgm(sell.igm(), sell), COLOR_BASE, baseIcon(), sell.partial(), false),
            new Metric("/sell · " + est.percent() + "%", fmtIgm(est.gross(), sell), COLOR_BOOSTED, boostedIcon(), sell.partial(), est.gross() > 0 && est.gross() >= players.igm()),
            new Metric("Player shops", fmtIgm(players.igm(), players), COLOR_SHOPS, shopIcon(), players.partial(), players.igm() > 0 && players.igm() > est.gross())
        });
    }

    private static void renderRail(GuiGraphicsExtractor g, Font f, Panels p, Rail rail, boolean right,
                                   String title, ItemStack icon, String count, Metric[] metrics, Style style, boolean icons, boolean shulker) {
        if (style == Style.CARD) {
            ChestHaulIntegrated.header(g, f, rail, p.top(), title, icon, count, icons);
            for (int i = 0; i < metrics.length; i++) {
                var metric = metrics[i];
                String boost = i == 1 ? metric.label().substring("/sell · ".length()) : "";
                String value = metric.value();
                if (value.endsWith(" IGM")) value = value.substring(0, value.length() - 4);
                ChestHaulIntegrated.row(g, f, p, rail, i, metric.icon(), icons, value, boost, metric.partial());
            }
            return;
        }
        if (style == Style.VANILLA) {
            renderVanillaRail(g, f, p, rail, right, title, icon, count, metrics, icons, shulker);
            return;
        }
        var colors = ToolkitTheme.palette();
        int x = rail.x(), w = rail.width(), top = p.top(), bottom = p.bottom();
        // Square along the chest itself, rounded only at the two outward corners.
        int innerX = right ? x : x + w - 5;
        int border = colors.divider();
        int fill = style == Style.CLASSIC ? colors.surface() : colors.panel();
        ToolkitTheme.fillRound(g, x, top, w, p.height(), 5, border);
        g.fill(innerX, top, innerX + 5, bottom, border);
        int panelX = right ? x : x + 1;
        ToolkitTheme.fillRound(g, panelX, top + 1, w - 1, p.height() - 2, 4, fill);
        g.fill(innerX, top + 1, innerX + 5, bottom - 1, fill);
        int seam = right ? x : x + w - 1;
        g.fill(seam, top + 6, seam + 1, bottom - 6, colors.divider());

        boolean minimal = style == Style.CLEAN;
        int headerLeft = x + PAD;
        if (!minimal) {
            ToolkitTheme.fillRound(g, headerLeft, top + 5, w - 2 * PAD, 23, 3,
                style == Style.THEMED ? colors.accentSurface() : colors.surface());
        }
        int tx = headerLeft + 4;
        if (icons && w >= 82) { ToolkitTheme.drawItem(g, icon, tx, top + 9, 12); tx += 16; }
        drawFit(g, f, title, tx, top + 8, x + w - PAD - 4 - tx, colors.accent(), 0.88f, false);
        drawFit(g, f, count, tx, top + 18, x + w - PAD - 4 - tx, colors.muted(), 0.69f, false);
        g.fill(x + PAD, top + 29, x + w - PAD, top + 30, colors.divider());

        for (int i = 0; i < metrics.length; i++) {
            var m = metrics[i];
            int y = p.rowY(i), stop = p.rowY(i + 1);
            int center = y + (stop - y - 18) / 2;
            if (style == Style.STRIPS || m.best() && style != Style.CLASSIC && !minimal) {
                ToolkitTheme.fillRound(g, x + PAD, y + 1, w - 2 * PAD, stop - y - 3, 3, colors.surface());
            }
            int labelColor = minimal ? colors.text() : colors.muted();
            int valueColor = m.partial() ? colors.muted() : m.best() ? colors.moneyText() : colors.text();
            if (style != Style.CLASSIC && !minimal) {
                int accent = colors.lightMode() ? colors.border() : m.accent();
                g.fill(x + PAD + 2, center + 1, x + PAD + 3, center + 16, accent);
            }
            int ix = x + PAD + 6;
            if (icons && w >= 94) { ToolkitTheme.drawItem(g, m.icon(), ix, center + 3, 11); ix += 14; }
            int iw = x + w - PAD - 4 - ix;
            drawFit(g, f, m.label(), ix, center, iw, labelColor, 0.73f, false);
            drawFit(g, f, m.value(), ix, center + 9, iw, valueColor, 0.89f, false);
        }
    }

    private static void renderVanillaRail(GuiGraphicsExtractor g, Font f, Panels p, Rail rail, boolean right,
                                          String title, ItemStack icon, String count, Metric[] metrics, boolean icons, boolean shulker) {
        int x = rail.x(), w = rail.width(), top = p.top();
        ChestHaulSkin.wing(g, x, top, w, p.height(), shulker, right ? ChestHaulSkin.Dock.LEFT : ChestHaulSkin.Dock.RIGHT);
        int tx = x + PAD + 2;
        if (icons && w >= 82) { ToolkitTheme.drawItem(g, icon, tx, top + 8, 12); tx += 15; }
        ChestHaulSkin.text(g, f, title, tx, top + 7, x + w - PAD - tx, ChestHaulSkin.TEXT, 1);
        ChestHaulSkin.text(g, f, count, tx, top + 19, x + w - PAD - tx, ChestHaulSkin.MUTED, 0.78f);
        int left = x + PAD, rightEdge = x + w - PAD;
        ChestHaulSkin.inset(g, left, p.metricsY() - 2, rightEdge - left, p.summaryY() - p.metricsY() - 1);
        for (int i = 0; i < metrics.length; i++) {
            var metric = metrics[i];
            int y = p.rowY(i), stop = p.rowY(i + 1);
            int center = y + (stop - y - 17) / 2;
            if (i > 0) g.fill(left + 3, y, rightEdge - 3, y + 1, 0x28000000);
            int ix = left + 6;
            if (icons && w >= 94) { ToolkitTheme.drawItem(g, metric.icon(), ix, center + 2, 11); ix += 14; }
            int available = rightEdge - 5 - ix;
            ChestHaulSkin.text(g, f, metric.label(), ix, center, available, ChestHaulSkin.MUTED, 0.76f);
            ChestHaulSkin.text(g, f, metric.value(), ix, center + 8, available, ChestHaulSkin.TEXT, 0.98f);
        }
    }

    private static void inset(GuiGraphicsExtractor g, Rail rail, int y, int height, int color) {
        ToolkitTheme.fillRound(g, rail.x() + PAD, y, rail.width() - 2 * PAD, height, 4, color);
    }

    private static void renderPriceChecks(GuiGraphicsExtractor g, Font f, Rail rail, int y, int h,
                                          String sell, String market, ToolkitPalette colors, Style style) {
        if (style == Style.CARD) {
            ChestHaulIntegrated.refresh(g, f, rail, y, sell, market);
            return;
        }
        sell = "/sell  " + sell;
        market = "/pw  " + market;
        // Keep this quieter than the valuation rows and net profit card.
        int x = rail.x() + PAD + 5, w = rail.width() - 2 * PAD - 10;
        int top = y + (h - 25) / 2;
        if (style == Style.VANILLA) {
            ChestHaulSkin.text(g, f, "Price checks", x, top, w, ChestHaulSkin.MUTED, 0.71f);
            ChestHaulSkin.text(g, f, sell, x, top + 8, w, ChestHaulSkin.MUTED, 0.71f);
            ChestHaulSkin.text(g, f, market, x, top + 17, w, ChestHaulSkin.MUTED, 0.71f);
            return;
        }
        g.fill(rail.x() + PAD, y, rail.x() + rail.width() - PAD, y + 1, colors.divider());
        drawFit(g, f, "Price checks", x, top, w, colors.muted(), 0.68f, false);
        drawFit(g, f, sell, x, top + 8, w, colors.muted(), 0.70f, false);
        drawFit(g, f, market, x, top + 17, w, colors.muted(), 0.70f, false);
    }

    private static void renderGcRate(GuiGraphicsExtractor g, Font f, int screenWidth, double rate, ToolkitPalette colors, boolean vanilla, boolean shulker) {
        String label = FishPriceFreshness.gcLabel(rate);
        if (label.isEmpty()) return;
        int textWidth = Math.min(screenWidth - 20, (int) Math.ceil(f.width(label) * 0.73));
        if (textWidth < 12) return;
        int x = screenWidth - textWidth - 15;
        if (vanilla) {
            ChestHaulSkin.wing(g, x - 5, 5, textWidth + 10, 14, shulker, ChestHaulSkin.Dock.NONE);
            ChestHaulSkin.text(g, f, label, x, 9, textWidth, ChestHaulSkin.MUTED, 0.73f);
            return;
        }
        ToolkitTheme.fillRound(g, x - 5, 5, textWidth + 10, 14, 4, (colors.panel() & 0x00FFFFFF) | 0xD8000000);
        drawFit(g, f, label, x, 9, textWidth, colors.muted(), 0.73f, false);
    }

    private static void renderProfit(GuiGraphicsExtractor g, Font f, Panels p, CurrentHaul.Contents total, Sale sale, Style style) {
        var colors = ToolkitTheme.palette();
        var rail = p.right();
        int y = p.summaryY(), h = p.summaryHeight();
        var profit = sale.estimate().profitDisplay(total);
        if (style == Style.CARD) {
            String cost = CurrentHaul.SELL_BOOSTER_GC + " GC / " + CompactMoney.display(sale.estimate().boosterCost()) + " IGM booster";
            ChestHaulIntegrated.profit(g, f, rail, y, profit.text(), cost, profit.sign());
            return;
        }
        if (style == Style.VANILLA) {
            int x = rail.x() + PAD, width = rail.width() - 2 * PAD;
            int start = y + (h - 30) / 2;
            int tone = profit.sign() == 0 ? ChestHaulSkin.MUTED : profit.sign() < 0 ? ChestHaulSkin.LOSS : ChestHaulSkin.PROFIT;
            ChestHaulSkin.inset(g, x, y, width, h);
            ChestHaulSkin.text(g, f, "Profit vs shops", x + 6, start, width - 12, ChestHaulSkin.MUTED, 0.78f);
            ChestHaulSkin.text(g, f, profit.text(),
                x + 6, start + 10, width - 12, tone, 1.12f);
            ChestHaulSkin.text(g, f, CurrentHaul.SELL_BOOSTER_GC + " GC · " + CompactMoney.display(sale.estimate().boosterCost()) + " IGM",
                x + 6, start + 23, width - 12, ChestHaulSkin.MUTED, 0.69f);
            return;
        }
        int accent = profit.sign() == 0 ? colors.muted() : profit.sign() < 0 ? colors.error() : colors.moneyText();
        inset(g, rail, y, h, colors.surface());
        g.fill(rail.x() + PAD + 2, y + 5, rail.x() + PAD + 4, y + h - 5, accent);
        int tx = rail.x() + PAD + 8, tw = rail.width() - 2 * PAD - 12;
        String label = rail.width() >= 108 ? "Profit vs shops · " + sale.estimate().boostedPercent() + "%" : "Profit vs shops";
        int start = y + (h - 29) / 2;
        drawFit(g, f, label, tx, start, tw, colors.muted(), 0.74f, false);
        drawFit(g, f, profit.text(),
            tx, start + 10, tw, accent, 1.14f, false);
        String cost = CurrentHaul.SELL_BOOSTER_GC + " GC · " + CompactMoney.display(sale.estimate().boosterCost()) + " IGM";
        drawFit(g, f, cost, tx, start + 23, tw, colors.muted(), 0.67f, false);
    }

    private static String fmtIgm(double igm, CurrentHaul.Value value) {
        if (value.partial() && igm == 0) return value.unpricedFish() > 0 ? "Unpriced" : "—";
        return (value.partial() ? "~" : "") + CompactMoney.display(igm) + " IGM";
    }

    private static void drawFit(GuiGraphicsExtractor g, Font f, String text, int x, int y, int maxW, int color, float baseScale, boolean shadow) {
        if (maxW < 6) return;
        ToolkitTheme.drawText(g, f, text, x, y, color, Math.min(baseScale, (float) maxW / Math.max(1, f.width(text))), shadow);
    }

    private void capture() {
        if (saved) return;
        var contents = scan(screen.getMenu());
        if (contents.fish() == 0 && contents.unknownBoxes() == 0) { feedback = "No fish found"; return; }
        if (CurrentHaul.get().capture(screen.getTitle().getString(), contents)) { saved = true; feedback = "Added to Haul"; }
        else feedback = "Haul save failed";
    }

    private void resetHaul() {
        if (!confirmingReset) { confirmingReset = true; resetFailed = false; return; }
        confirmingReset = false;
        resetFailed = !CurrentHaul.get().reset();
        if (!resetFailed) { saved = false; feedback = ""; }
    }

    private static int storageSlots(AbstractContainerMenu menu) {
        // Only the leading storage grid belongs to the container. Player slots follow it.
        return switch (menu) {
            case ChestMenu chest -> chest.getRowCount() * 9;
            case ShulkerBoxMenu box -> 27;
            case HopperMenu hopper -> HopperMenu.CONTAINER_SIZE;
            case DispenserMenu dispenser -> 9;
            default -> 0;
        };
    }

    static CurrentHaul.Contents scan(AbstractContainerMenu menu) {
        var counts = new FishCounts();
        for (int slot = 0, size = storageSlots(menu); slot < size; slot++) counts.scanStack(menu.getSlot(slot).getItem());
        return counts.contents();
    }

    static CurrentHaul.Contents scanInventory(Inventory inventory, ItemStack offhand) {
        var counts = new FishCounts();
        // These are the main storage and hotbar; offhand is a separate equipment slot.
        for (var stack : inventory.getNonEquipmentItems()) counts.scanStack(stack);
        counts.scanStack(offhand);
        return counts.contents();
    }

    private static final class FishCounts {
        long cod, salmon, pufferfish, tropicalFish, cookedCod, cookedSalmon, unknownBoxes;
        final LinkedHashMap<ArtisanFish.Variant, Long> artisan = new LinkedHashMap<>();
        CurrentHaul.Contents contents() {
            return new CurrentHaul.Contents(cod, salmon, pufferfish, tropicalFish, cookedCod, cookedSalmon,
                    unknownBoxes, CurrentHaul.artisanCounts(artisan));
        }
        void scanStack(ItemStack stack) {
            if (stack.isEmpty()) return;
            if (!(stack.getItem() instanceof BlockItem b) || !(b.getBlock() instanceof ShulkerBoxBlock)) {
                add(stack, stack.getCount());
                return;
            }
            var contents = stack.get(DataComponents.CONTAINER);
            var tip = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
            if (contents == null || !tip.shows(DataComponents.CONTAINER)) { unknownBoxes += stack.getCount(); return; }
            var it = contents.nonEmptyItemCopyStream().iterator();
            if (!it.hasNext()) unknownBoxes += stack.getCount();
            while (it.hasNext()) { var item = it.next(); add(item, (long) item.getCount() * stack.getCount()); }
        }
        void add(ItemStack stack, long count) {
            var fish = CurrentHaul.Fish.of(stack.getItem());
            if (fish == null) { if (stack.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock) unknownBoxes += count; return; }
            var v = ArtisanFish.read(stack, fish);
            if (v != null) { artisan.merge(v, count, Long::sum); return; }
            switch (fish) { case COD -> cod += count; case SALMON -> salmon += count; case PUFFERFISH -> pufferfish += count; case TROPICAL_FISH -> tropicalFish += count; case COOKED_COD -> cookedCod += count; case COOKED_SALMON -> cookedSalmon += count; }
        }
    }
}
