package com.skyblocktoolkit;

import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
        CARD("Unified card", "Sleek glass card with icons & accents"),
        CLEAN("Clean text", "Borderless shadowed telemetry"),
        STRIPS("Slim strips", "Tinted rows with accent bars"),
        THEMED("Complexify card", "Theme-aware card with best-payout highlight"),
        CLASSIC("Classic panel", "Original chest haul side panels");
        public final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) { case "CLEAN" -> CLEAN; case "STRIPS" -> STRIPS; case "THEMED" -> THEMED; case "CLASSIC" -> CLASSIC; default -> CARD; };
        }
    }

    public interface ContainerAccess { void toolkit$registerHaul(Minecraft client); }

    private static final int MIN_BTN_W = 66;
    private static final int COLOR_BASE = 0xFFF2C14E, COLOR_BOOSTED = ToolkitTheme.MONEY_TIMER, COLOR_SHOPS = 0xFF56CCF2,
        COLOR_CRIMSON = 0xFFE5254A, COLOR_LABEL = 0xFFB8C0CE, COLOR_MUTED = 0xFF8B93A3, COLOR_VALUE = 0xFFF5F7FB,
        BG_CARD = 0xC60C0F15, BG_STRIP = 0xB20C0F15, BORDER_GLASS = 0x28FFFFFF, DIVIDER_GLASS = 0x1EFFFFFF;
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
    private long nextPreviewScan;
    private CurrentHaul.Contents preview;
    private boolean held, capturedClick, saved, confirmingReset, resetFailed;
    private String feedback = "";

    public ChestHaul(AbstractContainerScreen<?> screen) { this.screen = screen; }

    public void register(Minecraft client, int left, int top, int width, int height, int screenWidth, int screenHeight) {
        addButton = resetButton = null;
        capturedClick = held = confirmingReset = resetFailed = false;
        String title = screen.getTitle().getString();
        if (storageSlots(screen.getMenu()) == 0 || ShopFishTracker.isServerShop(title) || ShopFishPrices.fromShopTitle(title) != null || AuctionSlotOverlay.isAuctionOrBidWars(title)) return;

        panels = ChestHaulLayout.at(left, top, width, screenWidth, screenHeight);
        int leftWidth = panels.leftWidth(), rightWidth = panels.rightWidth();
        int resetY = panels.rightBottom() + GAP;
        boolean resetFits = rightWidth >= ToolkitTheme.textWidth(client.font, "Reset Haul") + 12
                && resetY + BUTTON_H <= screenHeight - EDGE;
        if (resetFits) {
            int rw = Math.min(104, rightWidth);
            resetButton = ToolkitButton.action("Reset Haul", ignored -> resetHaul(), panels.rightX() + rightWidth - rw, resetY, rw, BUTTON_H);
            resetButton.setTooltip(Tooltip.create(Component.literal("Clear all saved scans from Current Haul")));
        }

        int bw = 104, x = left + (width - bw) / 2, y = top + height + GAP;
        if (y + BUTTON_H > screenHeight) {
            y = top - GAP - BUTTON_H;
            if (y < 0) {
                boolean useRight = leftWidth < MIN_BTN_W;
                bw = Math.min(bw, useRight ? rightWidth : leftWidth);
                x = useRight ? panels.rightX() : left - bw;
                int railBottom = useRight ? panels.rightBottom() + (resetFits ? GAP + BUTTON_H : 0) : panels.top() + PANEL_H;
                y = railBottom + GAP;
                if (y + BUTTON_H > screenHeight - EDGE) bw = 0;
            }
        }
        if (bw >= MIN_BTN_W) {
            addButton = ToolkitMod.obsidianButton(Component.literal("Add to Haul"), ignored -> capture(), x, y, bw, BUTTON_H, () -> {
                var c = ToolkitTheme.palette();
                return saved ? c.moneyText() : !feedback.isEmpty() ? c.error() : c.brand();
            });
            addButton.setTooltip(Tooltip.create(Component.literal("Scan chest & shulkers into Current Haul")));
        }
        ScreenKeyboardEvents.allowKeyPress(screen).register((cur, key) -> {
            if (screen.getFocused() instanceof EditBox || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            if (!held) { feedback = ""; nextPreviewScan = 0; resetFailed = false; }
            held = true; return false;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((cur, key) -> {
            if (!held || !ToolkitMod.earningsDetailsKey.matches(key)) return true;
            held = confirmingReset = false; return false;
        });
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
        ScreenEvents.remove(screen).register(cur -> held = confirmingReset = false);
    }

    private boolean visible(Minecraft client) {
        if (!client.isWindowActive()) held = false;
        boolean v = held && screen.getMenu().getCarried().isEmpty();
        if (!v) confirmingReset = false;
        return v;
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        var client = Minecraft.getInstance();
        if (!visible(client)) return;
        long now = Util.getMillis();
        if (now >= nextPreviewScan || preview == null) { preview = scan(screen.getMenu()); nextPreviewScan = now + 200; }
        var haul = CurrentHaul.get(); var cfg = ToolkitConfig.get();
        boolean shulker = screen.getMenu() instanceof ShulkerBoxMenu;
        panel(g, client.font, panels.leftX(), panels.top(), panels.leftWidth(), shulker ? "This shulker" : "This chest",
            shulker ? shulkerIcon() : chestIcon(), preview, preview.fish() + " fish", cfg.haulOverlayStyle, cfg.haulOverlayShowIcons, Dock.RIGHT);
        var total = haul.totals();
        var sale = panel(g, client.font, panels.rightX(), panels.top(), panels.rightWidth(), "Current Haul",
            haulIcon(), total, total.fish() + " fish · " + haul.entries().size() + " saved", cfg.haulOverlayStyle, cfg.haulOverlayShowIcons, Dock.LEFT);
        if (sale != null && panels.rightWidth() >= 24 && panels.profitHeight() > 0) {
            renderProfit(g, client.font, panels.rightX(), panels.profitY(), panels.rightWidth(), panels.profitHeight(),
                total, sale, cfg.haulOverlayStyle);
        }
        if (addButton != null) {
            addButton.setMessage(Component.literal(!feedback.isEmpty() ? feedback : saved ? "Added to Haul" : "Add to Haul"));
            addButton.extractRenderState(g, mouseX, mouseY, tick);
        }
        if (resetButton != null) {
            resetButton.active = !haul.entries().isEmpty();
            resetButton.setMessage(Component.literal(confirmingReset ? "Confirm" : resetFailed ? "Reset failed" : "Reset Haul"));
            resetButton.extractRenderState(g, mouseX, mouseY, tick);
        }
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        Metric[] sample = {
            new Metric("Base /sell", "24.4M IGM", COLOR_BASE, baseIcon(), false, false),
            new Metric("/sell · 320%", "78.0M IGM", COLOR_BOOSTED, boostedIcon(), false, true),
            new Metric("Player shops", "30.3M IGM", COLOR_SHOPS, shopIcon(), false, false)
        };
        ToolkitTheme.previewStage(g, x, y, w, h, 140, PANEL_H, 0.35f, 1.0f,
            () -> renderPanel(g, mc.font, 0, 0, 140, "This chest", chestIcon(), "3242 fish", sample, style, icons, Dock.NONE));
    }

    private enum Dock { NONE, LEFT, RIGHT }
    private record Sale(CurrentHaul.Value value, CurrentHaul.SellEstimate estimate) {}

    private static Sale panel(GuiGraphicsExtractor g, Font f, int x, int top, int w, String title, ItemStack icon, CurrentHaul.Contents c, String count, Style style, boolean icons, Dock dock) {
        if (w <= 12) return null;
        var cfg = ToolkitConfig.get();
        var sell = c.value(cfg);
        var players = c.playerShops(cfg, FishMarketPrices.INSTANCE.state());
        var est = CurrentHaul.estimateSell(sell, players, cfg);
        Metric[] metrics = {
            new Metric("Base /sell", fmtIgm(sell.igm(), sell.partial()), COLOR_BASE, baseIcon(), sell.partial(), false),
            new Metric("/sell · " + est.percent() + "%", fmtIgm(est.gross(), sell.partial()), COLOR_BOOSTED, boostedIcon(), sell.partial(), est.gross() > 0 && est.gross() >= players.igm()),
            new Metric("Player shops", fmtIgm(players.igm(), players.partial()), COLOR_SHOPS, shopIcon(), players.partial(), players.igm() > 0 && players.igm() > est.gross())
        };
        renderPanel(g, f, x, top, w, title, icon, count, metrics, style, icons, dock);
        return new Sale(sell, est);
    }

    private static void renderProfit(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h,
                                     CurrentHaul.Contents total, Sale sale, Style style) {
        var colors = ToolkitTheme.palette();
        boolean themed = style == Style.THEMED || style == Style.CLASSIC;
        boolean empty = total.fish() == 0 && !sale.value().partial();
        boolean unpriced = sale.value().partial() && sale.value().igm() == 0;
        double net = sale.estimate().netBoostedGross();
        int accent = empty || unpriced || net == 0 ? colors.muted() : net < 0 ? colors.error() : colors.moneyText();
        int bg = themed ? colors.panel() : BG_CARD;
        int edge = themed ? colors.border() : BORDER_GLASS;
        ToolkitTheme.fillRound(g, x, y, w, h, 4, bg);
        ToolkitTheme.outlineRound(g, x, y, w, h, 4, edge);
        g.fill(x + 5, y + 6, x + 7, y + h - 6, accent);
        int tx = x + 10, tw = w - 15;
        drawFit(g, f, "Net /sell profit · " + sale.estimate().boostedPercent() + "%", tx, y + 6, tw,
            themed ? colors.muted() : COLOR_LABEL, 0.72f, false);
        drawFit(g, f, empty ? "No haul yet" : unpriced ? "Unpriced" : fmtIgm(net, sale.value().partial()), tx, y + 16,
            tw, accent, 1.05f, false);
        drawFit(g, f, "Booster: " + CurrentHaul.SELL_BOOSTER_GC + " GC · " + CompactMoney.display(sale.estimate().boosterCost()) + " IGM",
            tx, y + h - 11, tw, themed ? colors.muted() : COLOR_MUTED, 0.66f, false);
    }

    private static void squareDockedCorners(GuiGraphicsExtractor g, int x, int y, int w, int h, int border, int fill, Dock dock) {
        if (dock == Dock.NONE) return;
        int start = dock == Dock.LEFT ? x : x + w - 4;
        g.fill(start, y, start + 4, y + 1, border);
        g.fill(start, y + h - 1, start + 4, y + h, border);
        int seam = dock == Dock.LEFT ? start : start + 3;
        g.fill(seam, y + 1, seam + 1, y + 4, fill);
        g.fill(seam, y + h - 4, seam + 1, y + h - 1, fill);
    }

    private static String fmtIgm(double igm, boolean partial) { return partial && igm == 0 ? "Unpriced" : (partial ? "~" : "") + CompactMoney.display(igm) + " IGM"; }

    private static void renderPanel(GuiGraphicsExtractor g, Font f, int x, int top, int w, String title, ItemStack headerIcon, String count, Metric[] metrics, Style style, boolean icons, Dock dock) {
        var colors = ToolkitTheme.palette();
        if (style == Style.CLASSIC) {
            ToolkitTheme.rounded(g, x, top, w, PANEL_H, 5, colors.border());
            ToolkitTheme.rounded(g, x + 1, top + 1, w - 2, PANEL_H - 2, 4, colors.panel());
            squareDockedCorners(g, x, top, w, PANEL_H, colors.border(), colors.panel(), dock);
            int tx = x + 6, tw = w - 12;
            drawFit(g, f, title, tx, top + 7, tw, colors.accent(), ToolkitTheme.MENU_TEXT_SCALE, false);
            drawFit(g, f, count, tx, top + 19, tw, colors.muted(), ToolkitTheme.MENU_TEXT_SCALE, false);
            g.fill(tx, top + 29, x + w - 6, top + 30, colors.divider());
            for (int i = 0; i < metrics.length; i++) {
                int ry = top + 35 + i * 21;
                drawFit(g, f, metrics[i].label(), tx, ry, tw, colors.muted(), ToolkitTheme.MENU_TEXT_SCALE, false);
                drawFit(g, f, metrics[i].value(), tx, ry + 10, tw, metrics[i].partial() ? colors.muted() : colors.text(), ToolkitTheme.MENU_TEXT_SCALE, false);
            }
            return;
        }
        boolean clean = style == Style.CLEAN, strips = style == Style.STRIPS, themed = style == Style.THEMED;
        if (style == Style.CARD) {
            ToolkitTheme.fillRound(g, x, top, w, PANEL_H, 4, BG_CARD);
            ToolkitTheme.outlineRound(g, x, top, w, PANEL_H, 4, BORDER_GLASS);
            squareDockedCorners(g, x, top, w, PANEL_H, BORDER_GLASS, BG_CARD, dock);
            g.fill(x + 4, top + 1, x + w - 4, top + 2, COLOR_CRIMSON);
            g.fill(x + 6, top + 27, x + w - 6, top + 28, DIVIDER_GLASS);
        } else if (themed) {
            ToolkitTheme.rounded(g, x, top, w, PANEL_H, 5, colors.border());
            ToolkitTheme.rounded(g, x + 1, top + 1, w - 2, PANEL_H - 2, 4, colors.panel());
            squareDockedCorners(g, x, top, w, PANEL_H, colors.border(), colors.panel(), dock);
            ToolkitTheme.fillRound(g, x + 3, top + 3, w - 6, 24, 3, colors.accentSurface());
        } else if (strips) {
            ToolkitTheme.fillRound(g, x, top, w, 24, 3, BG_STRIP);
            g.fill(x + 1, top + 3, x + 3, top + 21, COLOR_CRIMSON);
        } else {
            g.fill(x + 4, top + 5, x + 6, top + 24, COLOR_CRIMSON);
        }
        int hx = x + (themed ? 7 : clean ? 9 : 6), rightPad = themed ? 7 : strips ? 5 : clean ? 4 : 6;
        if (icons && w >= (clean ? 84 : 88)) { ToolkitTheme.drawItem(g, headerIcon, hx, top + (themed ? 10 : strips ? 7 : 6), 10); hx += 13; }
        int hw = Math.max(16, x + w - rightPad - hx);
        drawFit(g, f, title, hx, top + (strips ? 4 : clean ? 5 : 6), hw, themed ? colors.accent() : strips ? COLOR_VALUE : 0xFFFF6B81, clean ? 0.88f : strips ? 0.82f : 0.85f, clean);
        drawFit(g, f, count, hx, top + (strips ? 14 : 16), hw, themed ? colors.muted() : clean ? COLOR_LABEL : COLOR_MUTED, clean ? 0.74f : strips ? 0.70f : 0.72f, clean);

        int ry = top + (strips ? 27 : style == Style.CARD ? 32 : 31);
        for (var m : metrics) {
            if (strips) { ToolkitTheme.fillRound(g, x, ry, w, 23, 3, BG_STRIP); g.fill(x + 1, ry + 3, x + 3, ry + 20, m.accent()); }
            else if (style == Style.CARD) g.fill(x + 6, ry + 1, x + 8, ry + 18, m.accent());
            else if (themed && m.best() && !m.partial()) { ToolkitTheme.fillRound(g, x + 3, ry, w - 6, 21, 3, colors.surface()); g.fill(x + 4, ry + 3, x + 6, ry + 18, colors.moneyText()); }
            int ix = x + (style == Style.CARD ? 11 : themed ? 8 : strips ? 6 : 4);
            if (icons && w >= (clean ? 88 : 92)) { ToolkitTheme.drawItem(g, m.icon(), ix, ry + (strips ? 6 : themed ? 5 : 4), 10); ix += 13; }
            int iw = Math.max(16, x + w - rightPad - ix);
            int lc = themed ? colors.muted() : clean ? m.accent() : COLOR_LABEL;
            int vc = themed ? (m.partial() ? colors.muted() : m.best() ? colors.moneyText() : colors.text())
                : m.partial() ? COLOR_MUTED : (!clean && m.best() ? m.accent() : COLOR_VALUE);
            int ly = ry + (strips ? 3 : themed ? 2 : 1), vy = ry + (strips ? 12 : themed ? 11 : 10);
            drawFit(g, f, m.label(), ix, ly, iw, lc, clean ? 0.74f : 0.72f, clean);
            drawFit(g, f, m.value(), ix, vy, iw, vc, clean ? 0.86f : 0.84f, clean);
            ry += strips ? 26 : 23;
        }
    }

    private static void drawFit(GuiGraphicsExtractor g, Font f, String text, int x, int y, int maxW, int color, float baseScale, boolean shadow) {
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
        return menu instanceof ChestMenu c ? c.getRowCount() * 9 : menu instanceof ShulkerBoxMenu ? 27 : 0;
    }

    static CurrentHaul.Contents scan(AbstractContainerMenu menu) {
        var counts = new FishCounts();
        for (int slot = 0; slot < storageSlots(menu); slot++) {
            var stack = menu.getSlot(slot).getItem();
            if (!(stack.getItem() instanceof BlockItem b) || !(b.getBlock() instanceof ShulkerBoxBlock)) { counts.add(stack, stack.getCount()); continue; }
            var contents = stack.get(DataComponents.CONTAINER);
            var tip = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
            if (contents == null || !tip.shows(DataComponents.CONTAINER)) { counts.unknownBoxes += stack.getCount(); continue; }
            var it = contents.nonEmptyItemCopyStream().iterator();
            if (!it.hasNext()) counts.unknownBoxes += stack.getCount();
            while (it.hasNext()) { var item = it.next(); counts.add(item, (long) item.getCount() * stack.getCount()); }
        }
        return new CurrentHaul.Contents(counts.cod, counts.salmon, counts.pufferfish, counts.tropicalFish,
            counts.cookedCod, counts.cookedSalmon, counts.unknownBoxes, CurrentHaul.artisanCounts(counts.artisan));
    }

    private static final class FishCounts {
        long cod, salmon, pufferfish, tropicalFish, cookedCod, cookedSalmon, unknownBoxes;
        final LinkedHashMap<ArtisanFish.Variant, Long> artisan = new LinkedHashMap<>();
        void add(ItemStack stack, long count) {
            var fish = CurrentHaul.Fish.of(stack.getItem());
            if (fish == null) { if (stack.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock) unknownBoxes += count; return; }
            var v = ArtisanFish.read(stack, fish);
            if (v != null) { artisan.merge(v, count, Long::sum); return; }
            switch (fish) { case COD -> cod += count; case SALMON -> salmon += count; case PUFFERFISH -> pufferfish += count; case TROPICAL_FISH -> tropicalFish += count; case COOKED_COD -> cookedCod += count; case COOKED_SALMON -> cookedSalmon += count; }
        }
    }
}
