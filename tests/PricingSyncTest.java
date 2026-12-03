package com.skyblocktoolkit;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;

public final class PricingSyncTest {
    private static final String WORK = "00000000-0000-0000-0000-000000000001";
    private static final String HOME = "00000000-0000-0000-0000-000000000002";

    public static void main(String[] args) throws Exception {
        checkShopLore();
        var folder = Files.createTempDirectory("complexify-price-sync-test-");
        try {
            var work = new JsonObject();
            work.addProperty("gc", 80_000_000);
            work.addProperty("shop_COOKED_COD", 3200);
            work.addProperty("goldUnit", "piece");
            var first = PricingSync.exchange(folder, WORK, work, new JsonObject(), 1000);
            var home = work.deepCopy();
            home.addProperty("gc", 1);
            var joined = PricingSync.exchange(folder, HOME, home, new JsonObject(), 2000);
            check(first.equals(joined), "A second PC imports the first PC's saved prices");
            home.addProperty("gc", 90_000_000);
            work.addProperty("shop_COOKED_COD", 4242);
            PricingSync.exchange(folder, HOME, home, joined, 3000);
            var merged = PricingSync.exchange(folder, WORK, work, first, 3000);
            check(value(merged, "gc").getAsInt() == 90_000_000, "An unrelated incoming price survives simultaneous edits");
            check(value(merged, "shop_COOKED_COD").getAsInt() == 4242, "The local edit is preserved");
            work.add("gc", value(merged, "gc"));
            home.addProperty("shop_COOKED_COD", 4242);
            check(PricingSync.exchange(folder, HOME, home, merged, 4000).equals(merged), "Both devices converge without rewriting unchanged values");
            home.add("shop_COOKED_COD", JsonNull.INSTANCE);
            var cleared = PricingSync.exchange(folder, HOME, home, merged, 5000);
            check(value(cleared, "shop_COOKED_COD").isJsonNull(), "Clearing a manual override is itself synced");
            var afterClear = PricingSync.exchange(folder, WORK, work, merged, 6000);
            check(afterClear.equals(cleared), "Another PC receives the cleared override");
        } finally {
            try (var files = Files.walk(folder)) {
                for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
        System.out.println("PASS: fish shop lore, prices and units, rejected payout bonuses, and two-device price sync");
    }

    private static void checkShopLore() {
        long now = 1000;
        var cod = ShopFishPrices.COD.quote(List.of("◇ Original Sell Price: $1,600", "Buy Price: $9,999", "Sell Price: $1,200.01 [−25%]"), now);
        check(cod.base() == 1600 && cod.current() == 1200.01, "Explicit base and current are kept separately");
        var cooked = ShopFishPrices.COOKED_COD.quote(List.of("Sell Price: $256K/stack", "Sell Multi: +25%"), now);
        check(cooked.base() == 3200 && cooked.current() == 4000, "Stack price and demand change are normalized to one cooked cod");
        check(ShopFishPrices.COOKED_SALMON.quote(List.of("Sell Value: 140%", "Buy Price: $400"), now) == null,
                "Artisan bonuses and buy prices don't become a stock sell price");
        check(ShopFishPrices.SALMON.quote(List.of("Sell Price: $4,800", "Rank Bonus: +20%"), now).base() == 0,
                "A personal rank bonus isn't used to infer base shop price");
        check(ShopFishPrices.SALMON.quote(List.of("Sell Price: $4,800", "Sell Price: $4,000"), now) == null,
                "Conflicting price lines aren't stored");
        check(ShopFishPrices.COOKED_SALMON.command().equals("shop cooked salmon")
                && ShopFishPrices.TROPICAL_FISH.command().equals("shop tropical fish"), "Exact fish commands are preserved");
    }

    private static com.google.gson.JsonElement value(JsonObject entries, String key) {
        return entries.getAsJsonObject(key).get("value");
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
