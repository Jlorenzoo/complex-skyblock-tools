package com.skyblocktoolkit;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.net.URI;
import java.util.List;

public final class PricingSyncTest {
    private static final String WORK = "00000000-0000-0000-0000-000000000001";
    private static final String HOME = "00000000-0000-0000-0000-000000000002";

    public static void main(String[] args) throws Exception {
        checkShopLore();
        checkMerge();
        if (args.length > 0) checkHostedExchange(URI.create(args[0]));
        System.out.println("PASS: fish shop lore, prices and units, rejected payout bonuses, and two-device price sync");
    }

    private static void checkMerge() {
        var work = prices();
        var home = work.deepCopy();
        var first = PricingSync.merge(WORK, work, new JsonObject(), new JsonObject(), 1000);
        home.addProperty("gc", 1);
        var joined = PricingSync.merge(HOME, home, new JsonObject(), first, 2000);
        check(first.equals(joined), "A second PC imports the first PC's saved prices");
        home.addProperty("gc", 90_000_000);
        work.addProperty("shop_COOKED_COD", 4242);
        var remote = PricingSync.merge(HOME, home, joined, first, 3000);
        var merged = PricingSync.merge(WORK, work, first, remote, 3000);
        check(value(merged, "gc").getAsInt() == 90_000_000, "An unrelated incoming price survives simultaneous edits");
        check(value(merged, "shop_COOKED_COD").getAsInt() == 4242, "The local edit is preserved");
        work.add("gc", value(merged, "gc"));
        home.addProperty("shop_COOKED_COD", 4242);
        check(PricingSync.merge(HOME, home, merged, merged, 4000).equals(merged), "Both devices converge without rewriting unchanged values");
        home.add("shop_COOKED_COD", JsonNull.INSTANCE);
        var cleared = PricingSync.merge(HOME, home, merged, merged, 5000);
        check(value(cleared, "shop_COOKED_COD").isJsonNull(), "Clearing a manual override is itself synced");
        check(PricingSync.merge(WORK, work, merged, cleared, 6000).equals(cleared), "Another PC receives the cleared override");
        check(CloudPriceSync.validCode(CloudPriceSync.newCode()) && !CloudPriceSync.validCode("not a code"), "Codes are validated before pairing");
    }

    private static void checkHostedExchange(URI endpoint) throws Exception {
        String code = CloudPriceSync.newCode();
        var first = new CloudPriceSync(endpoint, code);
        var second = new CloudPriceSync(endpoint, code);
        var unknown = new CloudPriceSync(endpoint, CloudPriceSync.newCode());
        long now = System.currentTimeMillis();
        var baseline = first.exchange(WORK, prices(), new JsonObject(), now, true);
        var home = prices();
        home.addProperty("gc", 1);
        var joined = second.exchange(HOME, home, new JsonObject(), now + 1, false);
        check(joined.equals(baseline), "The hosted profile can be paired from a second client");
        home.addProperty("gc", 90_000_000);
        second.exchange(HOME, home, joined, now + 2, false);
        var synced = first.exchange(WORK, prices(), baseline, now + 3, false);
        check(value(synced, "gc").getAsInt() == 90_000_000, "An encrypted edit reaches the first client through the hosted profile");
        try {
            unknown.exchange(HOME, prices(), new JsonObject(), now, false);
            throw new AssertionError("An unrelated pairing code cannot read an existing profile");
        } catch (CloudPriceSync.ProfileNotFound expected) {}
        System.out.println("PASS: live encrypted pairing, two-way price exchange, and private access");
    }

    private static JsonObject prices() {
        var prices = new JsonObject();
        prices.addProperty("gc", 80_000_000);
        prices.addProperty("shop_COOKED_COD", 3200);
        prices.addProperty("goldUnit", "piece");
        return prices;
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
