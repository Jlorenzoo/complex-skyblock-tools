package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import java.net.URI;
import java.util.List;

public final class PricingSyncTest {
    public static void main(String[] args) throws Exception {
        checkShopLore();
        checkEdits();
        if (args.length > 0) {
            var endpoint = URI.create(args[0]);
            var first = new SharedPriceFeed(endpoint).exchange(new JsonObject());
            var second = new SharedPriceFeed(endpoint).exchange(new JsonObject());
            check(first.equals(second) && first.has("shop_COOKED_COD") && first.has("GOLD_SHARD"),
                    "Independent clients get the same complete public price list");
            System.out.println("PASS: live public shared prices available to independent clients");
        }
        System.out.println("PASS: fish shop lore, prices and units, rejected payout bonuses, and shared field updates");
    }

    private static void checkEdits() {
        var baseline = new JsonObject();
        baseline.addProperty("gc", 80_000_000);
        baseline.addProperty("shop_COOKED_COD", 3200);
        baseline.add("quote_COD", new ShopFishPrices.Quote(1600, 1800, 5000).toJson());
        var local = baseline.deepCopy();
        check(PricingSync.edits(local, baseline).isEmpty(), "Opening the mod doesn't publish existing values as fresh edits");
        local.addProperty("shop_COOKED_COD", 4242);
        local.add("quote_COD", new ShopFishPrices.Quote(1600, 1900, 4000).toJson());
        var edits = PricingSync.edits(local, baseline);
        check(edits.size() == 1 && edits.get("shop_COOKED_COD").getAsInt() == 4242,
                "Only changed fields are sent and old price observations stay local");
        local.add("shop_COOKED_COD", com.google.gson.JsonNull.INSTANCE);
        check(PricingSync.edits(local, baseline).get("shop_COOKED_COD").isJsonNull(), "Clearing an override is shared");
        local.add("quote_COD", new ShopFishPrices.Quote(1600, 1950, 6000).toJson());
        check(PricingSync.edits(local, baseline).has("quote_COD"), "Fresh shop observations are shared");
    }

    private static void checkShopLore() {
        long now = 1000;
        var action = ShopFishPrices.readSellOne(
                List.of("§m$2,194.45/ea§r ➜ $2,633.34/ea", "(+20% Pharaoh Bonus)"));
        check(action.quote(now).base() == 0 && action.current() == 2194.45 && action.payout() == 2633.34,
                "Sell 1 preserves the exact boosted payout and saves the pre-rank quote");
        check(ShopFishPrices.readSellOne(List.of("$2,194.45/ea")).equals(new ShopFishPrices.SellOne(2194.45, 2194.45)),
                "An unboosted Sell 1 price is both the current rate and payout");
        check(ShopFishPrices.readSellOne(List.of("$1,000/ea", "$1,000/ea ➜ $1,200/ea")) == null,
                "Conflicting payout lines are ambiguous");
        check(ShopFishPrices.readSellOne(List.of("$140,444.80/stack")) == null,
                "A stack price isn't accepted as the Sell 1 quote");
        check(ShopFishPrices.fromShopTitle("Shop ➜ Cod") == ShopFishPrices.COD
                && ShopFishPrices.fromShopTitle("Shop -> Cooked Cod") == ShopFishPrices.COOKED_COD
                && ShopFishPrices.fromShopTitle("Player Shop ➜ Cod") == null,
                "The actual title identifies the fish even when the sell control is another item");
        check(ShopFishPrices.isSellOne("§aSell 1 §7[CLICK]") && !ShopFishPrices.isSellOne("Sell 16 [CLICK]"),
                "Only the single-fish sell control is read");
        var listedCod = ShopFishPrices.COOKED_COD.quote(List.of(
                "Click to shop.", "UNBUYABLE", "SELL",
                "§m$3,625.06/ea§r ➜ $4,350.07/ea",
                "$232,003.76/stack ➜", "$278,404.51/stack", "(+20% Total Bonus)",
                "+5% Pharaoh Discount", "+15% Island Mission Streak", "✦ Dynamic Sell Value: +13%"), now);
        check(listedCod.equals(new ShopFishPrices.Quote(0, 3625.06, now)),
                "The fish list stores the per-fish price before Pharaoh and mission bonuses");
        check(ShopFishPrices.SALMON.quote(List.of("SELL", "$4,000/ea", "$256,000/stack"), now)
                        .equals(new ShopFishPrices.Quote(0, 4000, now)),
                "The fish list also accepts prices when no bonuses are active");
        check(ShopFishPrices.SALMON.quote(List.of("BUY", "$4,000/ea"), now) == null,
                "The buy section doesn't update sell prices");
        check(ShopFishPrices.hasShopPrefix("Shop ➜ Farming & Food")
                        && !ShopFishPrices.hasShopPrefix("Player Shop ➜ Farming & Food"),
                "Recognize the server's category titles");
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

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
