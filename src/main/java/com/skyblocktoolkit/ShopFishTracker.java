package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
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
    static final String LIST_COMMAND = "shop 5";
    private static Object connection;
    private static long nextScan;
    private static AbstractContainerScreen<?> checkedScreen;
    private static AbstractContainerScreen<?> completeListingScreen;
    private record SavedSale(AbstractContainerScreen<?> screen, Slot slot, ItemStack stack,
                             ShopFishPrices fish, ShopFishPrices.SellOne sale) {}
    private static SavedSale savedSale;

    static boolean available(Minecraft mc) {
        return mc.player != null && mc.getConnection() != null && mc.getCurrentServer() != null
                && new StartupJoin(mc.getCurrentServer().ip).isComplexServer();
    }

    static void openList(Minecraft mc) {
        if (!available(mc)) return;
        nextScan = 0;
        BackgroundFishShop.beforeManualOpen(mc.getConnection());
        mc.setScreenAndShow(null);
        mc.getConnection().sendCommand(LIST_COMMAND);
    }

    static void tick(Minecraft mc) {
        if (mc.getConnection() != connection) {
            connection = mc.getConnection();
            savedSale = null;
            checkedScreen = null;
            completeListingScreen = null;
            nextScan = 0;
        }
        long now = System.currentTimeMillis();
        if (!available(mc) || now < nextScan) return;
        nextScan = now + 250;
        var screen = mc.gui.screen();
        if (savedSale != null && savedSale.screen() != screen) savedSale = null;
        if (checkedScreen != screen) checkedScreen = null;
        if (completeListingScreen != screen) completeListingScreen = null;
        if (!(screen instanceof AbstractContainerScreen<?> container)) return;
        var inventory = mc.player.getInventory();
        if (!readSellOne(container, inventory, now)) readListings(container, inventory, now);
    }

    static void readListings(AbstractContainerScreen<?> screen, Inventory inventory, long now) {
        if (!isServerShop(screen.getTitle().getString())) return;
        var config = ToolkitConfig.get();
        var items = new ArrayList<ItemStack>();
        for (var slot : screen.getMenu().slots) {
            if (slot.container != inventory) items.add(slot.getItem());
        }
        var quotes = listingQuotes(items, now);
        boolean firstComplete = false;
        if (FishPriceHistory.completeBasket(quotes)) {
            FishPriceHistory.get().observe(quotes, now);
            // A newly opened shop is a real check even if every price is unchanged.
            // Re-reading the same open screen every tick must not restamp the quotes.
            firstComplete = completeListingScreen != screen;
            completeListingScreen = screen;
        }
        if (!quotes.isEmpty()) saveManualCheck(config, screen, now, saveQuotes(config, quotes, firstComplete));
    }

    static Map<ShopFishPrices, ShopFishPrices.Quote> listingQuotes(Iterable<ItemStack> items, long now) {
        var quotes = new EnumMap<ShopFishPrices, ShopFishPrices.Quote>(ShopFishPrices.class);
        for (var stack : items) {
            var fish = fish(stack);
            if (fish == null || stack.getCount() != 1) continue;
            var quote = fish.quote(lore(stack), now);
            if (quote != null) quotes.put(fish, quote);
        }
        return quotes;
    }

    private static final List<ShopFishPrices> HISTORY_BASKET = List.of(
        ShopFishPrices.COOKED_COD, ShopFishPrices.COOKED_SALMON, ShopFishPrices.PUFFERFISH, ShopFishPrices.TROPICAL_FISH);

    static boolean saveQuotes(ToolkitConfig config, Map<ShopFishPrices, ShopFishPrices.Quote> quotes) {
        return saveQuotes(config, quotes, false);
    }

    static boolean saveQuotes(ToolkitConfig config, Map<ShopFishPrices, ShopFishPrices.Quote> quotes, boolean forceBatch) {
        boolean batch = false;
        long checkedAt = 0;
        if (FishPriceHistory.completeBasket(quotes)) {
            checkedAt = quotes.get(HISTORY_BASKET.getFirst()).observedAt();
            for (var fish : HISTORY_BASKET) {
                if (checkedAt <= 0 || quotes.get(fish).observedAt() != checkedAt) { checkedAt = 0; break; }
            }
        }
        if (checkedAt > 0) {
            var day = SharedFishHistory.dayOf(checkedAt);
            long previousStamp = -1;
            batch = forceBatch;
            for (var fish : HISTORY_BASKET) {
                var old = config.shopQuote(fish);
                var price = quotes.get(fish);
                if (old == null || !SharedFishHistory.dayOf(old.observedAt()).equals(day)
                        || old.current() != price.current() || (price.base() > 0 && old.base() != price.base())
                        || (previousStamp != -1 && old.observedAt() != previousStamp)) batch = true;
                if (old != null) {
                    previousStamp = old.observedAt();
                    // Never downgrade the stored quotes or their provenance on clock rollback.
                    if (old.observedAt() >= checkedAt) { batch = false; break; }
                }
            }
        }
        boolean changed = false;
        for (var entry : quotes.entrySet()) {
            var fish = entry.getKey();
            var price = entry.getValue();
            if (batch && HISTORY_BASKET.contains(fish)) {
                var old = config.shopQuote(fish);
                double base = price.base() > 0 || old == null ? price.base() : old.base();
                config.applyShopQuote(fish, new ShopFishPrices.Quote(base, price.current(), checkedAt));
                changed = true;
            } else if (config.shopQuote(fish) == null || price.observedAt() >= config.shopQuote(fish).observedAt()) {
                changed |= config.observeShopFish(fish, price);
            }
        }
        return changed;
    }

    static boolean readSellOne(AbstractContainerScreen<?> screen, Inventory inventory, long now) {
        var fish = ShopFishPrices.fromShopTitle(screen.getTitle().getString());
        if (fish == null) return false;
        for (var slot : screen.getMenu().slots) {
            if (slot.container == inventory) continue;
            var stack = slot.getItem();
            if (stack.isEmpty() || !ShopFishPrices.isSellOne(stack.getHoverName().getString())) continue;
            var sale = ShopFishPrices.readSellOne(lore(stack));
            if (sale == null) continue;
            var config = ToolkitConfig.get();
            saveManualCheck(config, screen, now, config.observeShopFish(fish, sale.quote(now)));
            savedSale = new SavedSale(screen, slot, stack, fish, sale);
            return true;
        }
        if (savedSale != null && savedSale.screen() == screen) savedSale = null;
        return false;
    }

    private static void saveManualCheck(ToolkitConfig config, AbstractContainerScreen<?> screen, long now, boolean pricesChanged) {
        boolean firstObservation = checkedScreen != screen;
        checkedScreen = screen;
        boolean checkChanged = (firstObservation || pricesChanged) && config.recordFishShopCheck(now);
        if (pricesChanged || checkChanged) config.save();
    }

    public static List<Component> withSalePrice(AbstractContainerScreen<?> screen, Slot slot, ItemStack stack, List<Component> lines) {
        var saved = savedSale;
        if (saved == null || saved.screen() != screen || saved.slot() != slot || saved.stack() != stack) return lines;
        var result = new ArrayList<>(lines);
        var sale = saved.sale();
        result.add(priceLine("Shop payout", sale.payout()));
        var config = ToolkitConfig.get();
        double estimate = config.shopFishPrice(saved.fish().item);
        if (sale.current() != sale.payout()) result.add(priceLine("Current rate before bonuses", sale.current()));
        if (estimate != sale.current() || sale.payout() == sale.current()) {
            String source = config.manualShopPrice(saved.fish()) != null ? "manual"
                    : config.useLiveShopPrices ? "current" : "base";
            result.add(priceLine("Estimates (" + source + ")", estimate));
        }
        return result;
    }

    private static Component priceLine(String label, double price) {
        return Component.literal(String.format(Locale.ROOT, "%s: %,.2f IGM / fish", label, price))
                .withStyle(ChatFormatting.GRAY);
    }

    private static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        return lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList();
    }

    static boolean isServerShop(String title) {
        String name = title.toLowerCase(Locale.ROOT).strip();
        return name.equals("shop") || name.equals("server shop") || name.equals("farming and food")
                || name.equals("farming & food") || ShopFishPrices.hasShopPrefix(title)
                || name.startsWith("shop > ") || name.startsWith("server shop ");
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
