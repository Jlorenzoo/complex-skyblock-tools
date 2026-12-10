package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleConsumer;

/** Keeps the pack's price estimates in sync with the public price list. */
final class PricingSync {
    private static final long CHECK_INTERVAL_MS = 60_000;
    private static final long EDIT_CHECK_MS = 1500;
    private static final long RETRY_INTERVAL_MS = 15_000;
    private static final SharedPriceFeed FEED = new SharedPriceFeed(SharedPriceFeed.ENDPOINT);
    private record Request(CompletableFuture<JsonObject> work, JsonObject local) {}
    private static Request pending;
    private static String status = "Checking shared prices…";
    private static long nextCheck;
    private static long nextEditCheck;
    private static boolean retrying;
    private static int revision;

    private PricingSync() {}

    static int revision() { return revision; }
    static String status() { return status; }
    static void refresh() { nextCheck = nextEditCheck = 0; }

    static void start(ToolkitConfig config) {
        if (config.sharedPriceBaseline.isEmpty()) config.sharedPriceBaseline = snapshot(config);
    }

    static void tick(ToolkitConfig config, boolean editing) {
        long now = System.currentTimeMillis();
        if (editing) return;
        if (pending != null && pending.work().isDone()) {
            finish(config, pending, now);
            pending = null;
        }
        if (pending != null || now < nextEditCheck || retrying && now < nextCheck) return;
        nextEditCheck = now + EDIT_CHECK_MS;
        JsonObject local = snapshot(config);
        JsonObject changes = edits(local, config.sharedPriceBaseline);
        // The hosted collector owns published shop observations. Manual menu reads stay local.
        changes.keySet().removeIf(key -> key.startsWith("quote_"));
        if (changes.isEmpty() && now < nextCheck) return;
        var work = CompletableFuture.supplyAsync(() -> {
            try {
                return FEED.exchange(changes);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException unavailable) {
                // The last saved prices remain available during outages.
            }
            return null;
        });
        pending = new Request(work, local);
    }

    static JsonObject edits(JsonObject local, JsonObject baseline) {
        var changes = new JsonObject();
        for (String field : local.keySet()) {
            JsonElement value = local.get(field);
            JsonElement previous = baseline.get(field);
            if (value.equals(previous)) continue;
            if (field.startsWith("quote_")) {
                var observed = value instanceof JsonObject json ? ShopFishPrices.Quote.fromJson(json) : null;
                var old = previous instanceof JsonObject json ? ShopFishPrices.Quote.fromJson(json) : null;
                if (observed == null || old != null && observed.observedAt() <= old.observedAt()) continue;
            }
            changes.add(field, value);
        }
        return changes;
    }

    private static void finish(ToolkitConfig config, Request completed, long now) {
        JsonObject result = completed.work().join();
        retrying = result == null;
        nextCheck = now + (retrying ? RETRY_INTERVAL_MS : CHECK_INTERVAL_MS);
        if (retrying) {
            status = "Sync offline · using saved prices";
            return;
        }
        status = "Shared prices are up to date";
        JsonObject current = snapshot(config);
        JsonObject baseline = completed.local().deepCopy();
        JsonObject incoming = new JsonObject();
        for (String key : completed.local().keySet()) {
            JsonElement value = result.get(key);
            if (value == null) continue;
            baseline.add(key, value);
            if (key.startsWith("quote_")) {
                var remote = value instanceof JsonObject saved ? ShopFishPrices.Quote.fromJson(saved) : null;
                var cached = current.get(key) instanceof JsonObject saved ? ShopFishPrices.Quote.fromJson(saved) : null;
                if (remote != null && (cached == null || remote.observedAt() >= cached.observedAt()) && !current.get(key).equals(value)) {
                    incoming.add(key, value);
                }
                continue;
            }
            if (current.get(key).equals(completed.local().get(key)) && !current.get(key).equals(value)) incoming.add(key, value);
        }
        if (!incoming.isEmpty()) {
            apply(config, incoming);
            revision++;
        }
        if (!baseline.equals(config.sharedPriceBaseline) || !incoming.isEmpty()) {
            config.sharedPriceBaseline = baseline;
            config.save();
        }
    }

    static JsonObject snapshot(ToolkitConfig config) {
        var values = new JsonObject();
        values.addProperty("gc", config.prices.cashPerGc());
        for (var fish : ShopFishPrices.values()) {
            var manual = config.manualShopPrice(fish);
            var quote = config.shopQuote(fish);
            values.add("shop_" + fish.name(), manual == null ? JsonNull.INSTANCE : new JsonPrimitive(manual));
            values.add("quote_" + fish.name(), quote == null ? JsonNull.INSTANCE : quote.toJson());
        }
        saveQuote(values, config, PriceSettings.Item.REALM_CROPS, config.realmMoneyPerMillionCrops);
        saveQuote(values, config, PriceSettings.Item.GOLD_SHARD, config.goldShardPrice);
        saveQuote(values, config, PriceSettings.Item.VOTE_KEY, config.voteKeyPrice);
        saveQuote(values, config, PriceSettings.Item.COD, config.codPrice);
        saveQuote(values, config, PriceSettings.Item.SALMON, config.salmonPrice);
        saveQuote(values, config, PriceSettings.Item.PUFFERFISH, config.pufferPrice);
        saveQuote(values, config, PriceSettings.Item.TROPICAL_FISH, config.tropicalPrice);
        return values;
    }

    private static void saveQuote(JsonObject values, ToolkitConfig config, PriceSettings.Item item, double amount) {
        var quote = new JsonObject();
        quote.addProperty("amount", amount);
        quote.addProperty("gc", config.prices.usesGc(item));
        quote.addProperty("batch", config.prices.batchSize(item));
        values.add(item.name(), quote);
    }

    static void apply(ToolkitConfig config, JsonObject values) {
        var gc = values.get("gc");
        double rate = numeric(gc);
        if (rate > 0 && rate <= 1e12) config.prices.setCashPerGc(rate);
        for (var fish : ShopFishPrices.values()) {
            var manual = values.get("shop_" + fish.name());
            if (manual != null && manual.isJsonNull()) config.clearShopFishPrice(fish);
            else if (numeric(manual) >= 0) config.setShopFishPrice(fish.item, numeric(manual));
            var quote = values.get("quote_" + fish.name());
            if (quote != null && quote.isJsonNull()) config.applyShopQuote(fish, null);
            else if (quote instanceof JsonObject saved) {
                var observation = ShopFishPrices.Quote.fromJson(saved);
                if (observation != null) config.applyShopQuote(fish, observation);
            }
        }
        loadQuote(values, config, PriceSettings.Item.REALM_CROPS, v -> config.realmMoneyPerMillionCrops = v);
        loadQuote(values, config, PriceSettings.Item.GOLD_SHARD, v -> config.goldShardPrice = v);
        loadQuote(values, config, PriceSettings.Item.VOTE_KEY, v -> config.voteKeyPrice = v);
        loadQuote(values, config, PriceSettings.Item.COD, v -> config.codPrice = v);
        loadQuote(values, config, PriceSettings.Item.SALMON, v -> config.salmonPrice = v);
        loadQuote(values, config, PriceSettings.Item.PUFFERFISH, v -> config.pufferPrice = v);
        loadQuote(values, config, PriceSettings.Item.TROPICAL_FISH, v -> config.tropicalPrice = v);
    }

    private static void loadQuote(JsonObject values, ToolkitConfig config, PriceSettings.Item item, DoubleConsumer put) {
        if (!(values.get(item.name()) instanceof JsonObject quote)) return;
        double amount = numeric(quote.get("amount")), batch = numeric(quote.get("batch"));
        if (amount < 0 || !config.prices.restoreUnits(item, (int) batch, bool(quote, "gc", false))) return;
        put.accept(amount);
    }

    private static double numeric(JsonElement element) {
        if (!(element instanceof JsonPrimitive value) || !value.isNumber()) return -1;
        try {
            double number = value.getAsDouble();
            return number >= 0 && Double.isFinite(number) ? number : -1;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    private static boolean bool(JsonObject values, String key, boolean fallback) {
        return values.get(key) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : fallback;
    }
}
