package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ShopFishTracker {
    private static final long OPEN_TIMEOUT_MS = 5_000;
    private static Object connection;
    private static ShopFishPrices requested;
    private static long deadline;
    private static AbstractContainerScreen<?> requestedScreen;
    private static boolean requestSaved;
    private static long nextScan;
    private record SavedSale(AbstractContainerScreen<?> screen, Slot slot, ItemStack stack, Component notice) {}
    private static SavedSale savedSale;

    static boolean available(Minecraft mc) {
        return mc.player != null && mc.getConnection() != null && mc.getCurrentServer() != null
                && new StartupJoin(mc.getCurrentServer().ip).isComplexServer();
    }

    static boolean open(Minecraft mc, ShopFishPrices fish) {
        if (!available(mc)) return false;
        connection = mc.getConnection();
        requested = fish;
        requestedScreen = null;
        requestSaved = false;
        deadline = System.currentTimeMillis() + OPEN_TIMEOUT_MS;
        nextScan = 0;
        mc.setScreenAndShow(null);
        mc.getConnection().sendCommand(fish.command());
        return true;
    }

    static void tick(Minecraft mc) {
        if (mc.getConnection() != connection) {
            connection = mc.getConnection();
            requested = null;
            requestedScreen = null;
            savedSale = null;
        }
        long now = System.currentTimeMillis();
        if (!available(mc) || now < nextScan) return;
        nextScan = now + 250;
        var screen = mc.gui.screen();
        if (savedSale != null && savedSale.screen() != screen) savedSale = null;
        if (requestedScreen != null && requestedScreen != screen) {
            requested = null;
            requestedScreen = null;
        }
        if (requestedScreen == null && now > deadline) requested = null;
        if (!(screen instanceof AbstractContainerScreen<?> container)) return;
        String title = screen.getTitle().getString();
        if (readSellOne(container, mc.player.getInventory(), now)) return;
        boolean shop = isServerShop(title);
        // Item commands may open a quantity menu whose title only names the transaction.
        // Bind a requested menu only after its own slots provide the requested fish and price.
        boolean matchingRequest = requested != null && (requestedScreen == null || requestedScreen == container);
        if (!shop && !matchingRequest) return;
        var config = ToolkitConfig.get();
        boolean changed = false;
        for (var slot : container.getMenu().slots) {
            if (slot.container == mc.player.getInventory()) continue;
            var stack = slot.getItem();
            var fish = fish(stack);
            if (fish == null || (!shop && fish != requested) || stack.getCount() != 1) continue;
            var quote = fish.quote(lore(stack), now);
            if (quote == null) continue;
            boolean refreshRequested = matchingRequest && fish == requested && !requestSaved;
            boolean updated = config.observeShopFish(fish, quote, refreshRequested);
            changed |= updated;
            if (refreshRequested) {
                requestedScreen = container;
                requestSaved = true;
                mc.player.sendOverlayMessage(Component.literal("Read " + fish.commandName + " shop price"));
            }
        }
        if (changed) config.save();
    }

    static boolean readSellOne(AbstractContainerScreen<?> screen, Inventory inventory, long now) {
        var fish = ShopFishPrices.fromShopTitle(screen.getTitle().getString());
        if (fish == null) return false;
        for (var slot : screen.getMenu().slots) {
            if (slot.container == inventory) continue;
            var stack = slot.getItem();
            if (stack.isEmpty() || !ShopFishPrices.isSellOne(stack.getHoverName().getString())) continue;
            var quote = fish.quoteFromSellOne(lore(stack), now);
            if (quote == null) continue;
            var config = ToolkitConfig.get();
            boolean refreshRequested = requested == fish && !requestSaved;
            if (config.observeShopFish(fish, quote, refreshRequested)) config.save();
            if (refreshRequested) {
                requestedScreen = screen;
                requestSaved = true;
            }
            String price = String.format(Locale.ROOT, "%,.2f", quote.current());
            savedSale = new SavedSale(screen, slot, stack,
                    Component.literal("Complexify saved " + price + " IGM / fish").withStyle(ChatFormatting.GRAY));
            return true;
        }
        if (savedSale != null && savedSale.screen() == screen) savedSale = null;
        return false;
    }

    public static List<Component> withSavedPrice(AbstractContainerScreen<?> screen, Slot slot, ItemStack stack, List<Component> lines) {
        var sale = savedSale;
        if (sale == null || sale.screen() != screen || sale.slot() != slot || sale.stack() != stack) return lines;
        var result = new ArrayList<>(lines);
        result.add(sale.notice());
        return result;
    }

    private static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        return lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList();
    }

    static boolean isServerShop(String title) {
        String name = title.toLowerCase(Locale.ROOT).strip();
        return name.equals("shop") || name.equals("server shop") || name.equals("farming and food")
                || name.equals("farming & food") || name.startsWith("shop » ") || name.startsWith("shop > ")
                || name.startsWith("shop: ") || name.startsWith("shop - ") || name.startsWith("server shop ");
    }

    private static ShopFishPrices fish(ItemStack stack) {
        if (stack.is(Items.COD)) return ShopFishPrices.COD;
        if (stack.is(Items.SALMON)) return ShopFishPrices.SALMON;
        if (stack.is(Items.PUFFERFISH)) return ShopFishPrices.PUFFERFISH;
        if (stack.is(Items.TROPICAL_FISH)) return ShopFishPrices.TROPICAL_FISH;
        if (stack.is(Items.COOKED_COD)) return ShopFishPrices.COOKED_COD;
        if (stack.is(Items.COOKED_SALMON)) return ShopFishPrices.COOKED_SALMON;
        return null;
    }
}
