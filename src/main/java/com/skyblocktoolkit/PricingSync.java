package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleConsumer;
import java.util.regex.Pattern;

/** Merges saved prices locally and checks the paired cloud profile in the background. */
final class PricingSync {
    private static final long CHECK_INTERVAL_MS = 60_000;
    private static final long EDIT_CHECK_MS = 1500;
    private static final long RETRY_INTERVAL_MS = 15_000;
    private static final Pattern DEVICE = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private record Result(JsonObject entries, String error) {}
    private record Request(CompletableFuture<Result> work, int generation, JsonObject local, JsonObject baseline) {}
    private static Request pending;
    private static String status = "Connecting…";
    private static long nextCheck;
    private static long nextEditCheck;
    private static boolean retrying;
    private static int generation;
    private static int revision;

    private PricingSync() {}

    static boolean validDevice(String id) { return DEVICE.matcher(id).matches(); }
    static int revision() { return revision; }
    static String status(ToolkitConfig config) { return config.priceSyncCode.isEmpty() ? "Price sync is off" : status; }

    static boolean configure(ToolkitConfig config, String input, boolean create) {
        String code = input.strip();
        if (!code.isEmpty() && !CloudPriceSync.validCode(code)) return false;
        if (code.equals(config.priceSyncCode)) return true;
        config.priceSyncCode = code;
        config.priceSyncCreatePending = create;
        config.priceSyncDevice = UUID.randomUUID().toString();
        config.priceSyncEntries = new JsonObject();
        nextCheck = nextEditCheck = 0;
        retrying = false;
        generation++;
        status = "Connecting…";
        config.save();
        return true;
    }

    static void tick(ToolkitConfig config, boolean editing) {
        long now = System.currentTimeMillis();
        if (pending != null && pending.work().isDone() && !editing) {
            var completed = pending;
            pending = null;
            if (completed.generation() == generation) finish(config, completed, now);
        }
        if (config.priceSyncCode.isEmpty() || pending != null || editing || now < nextEditCheck) return;
        if (retrying && now < nextCheck) return;
        nextEditCheck = now + EDIT_CHECK_MS;
        JsonObject local = snapshot(config);
        JsonObject baseline = config.priceSyncEntries;
        if (now < nextCheck && !hasEdits(local, baseline)) return;
        String code = config.priceSyncCode, device = config.priceSyncDevice;
        boolean create = config.priceSyncCreatePending;
        var work = CompletableFuture.supplyAsync(() -> {
            try {
                var synced = new CloudPriceSync(CloudPriceSync.ENDPOINT, code).exchange(device, local, baseline, now, create);
                return new Result(synced, null);
            } catch (CloudPriceSync.ProfileNotFound unknown) {
                return new Result(null, "Profile not found · check the pairing code");
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | GeneralSecurityException | RuntimeException unavailable) {
                // Keep saved local settings available through outages.
            }
            return new Result(null, "Sync offline · saved on this PC");
        });
        pending = new Request(work, generation, local, baseline);
    }

    private static boolean hasEdits(JsonObject local, JsonObject baseline) {
        for (String field : local.keySet()) {
            var old = entry(baseline, field);
            if (old == null || !local.get(field).equals(old.get("value"))) return true;
        }
        return false;
    }

    private static void finish(ToolkitConfig config, Request completed, long now) {
        Result response = completed.work().join();
        JsonObject result = response.entries();
        retrying = result == null;
        nextCheck = now + (retrying ? RETRY_INTERVAL_MS : CHECK_INTERVAL_MS);
        if (retrying) {
            status = response.error();
            return;
        }
        status = "Price sync is up to date";
        JsonObject current = snapshot(config);
        JsonObject incoming = new JsonObject();
        for (String key : completed.local().keySet()) {
            JsonElement value = entry(result, key).get("value");
            if (current.get(key).equals(completed.local().get(key)) && !current.get(key).equals(value)) incoming.add(key, value);
        }
        if (!incoming.isEmpty()) {
            apply(config, incoming);
            revision++;
        }
        if (config.priceSyncCreatePending || !result.equals(completed.baseline()) || !incoming.isEmpty()) {
            config.priceSyncCreatePending = false;
            config.priceSyncEntries = result;
            config.save();
        }
    }

    static JsonObject merge(String device, JsonObject local, JsonObject baseline, JsonObject remote, long now) {
        // Preserve fields written by a newer client. Existing clients only edit fields they know.
        JsonObject merged = remote.deepCopy();
        for (String field : local.keySet()) {
            var previous = entry(baseline, field);
            var latest = entry(merged, field);
            if (previous != null && isAfter(previous, latest)) {
                merged.add(field, previous);
                latest = previous;
            }
            JsonElement value = local.get(field);
            if (latest == null || (previous != null && !previous.get("value").equals(value))) {
                long time = latest == null ? now : Math.max(now, latest.get("time").getAsLong() + 1);
                var edit = new JsonObject();
                edit.addProperty("time", time);
                edit.addProperty("device", device);
                edit.add("value", value);
                merged.add(field, edit);
            }
        }
        return merged;
    }

    private static JsonObject entry(JsonObject entries, String key) {
        if (!(entries.get(key) instanceof JsonObject entry) || !entry.has("value")) return null;
        if (!(entry.get("time") instanceof JsonPrimitive time) || !time.isNumber()
                || !(entry.get("device") instanceof JsonPrimitive device) || !device.isString() || !validDevice(device.getAsString())) return null;
        try {
            long stamp = time.getAsLong();
            return stamp > 0 && stamp < 253402300800000L ? entry : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static boolean isAfter(JsonObject candidate, JsonObject current) {
        if (current == null) return true;
        int time = Long.compare(candidate.get("time").getAsLong(), current.get("time").getAsLong());
        return time != 0 ? time > 0 : candidate.get("device").getAsString().compareTo(current.get("device").getAsString()) > 0;
    }

    static JsonObject snapshot(ToolkitConfig config) {
        var values = new JsonObject();
        values.addProperty("gc", config.prices.cashPerGc());
        values.addProperty("liveFishMarket", config.liveFishPrices);
        values.addProperty("fishSource", config.fishSaleSource.name());
        values.addProperty("liveServerShop", config.useLiveShopPrices);
        values.addProperty("useShards", config.includeGoldShards);
        values.addProperty("useVoteKeys", config.includeVoteKeys);
        values.addProperty("useRealmCrops", config.realmCropIncome);
        for (var bonus : CurrentHaul.SellBonus.values()) values.addProperty("bonus_" + bonus.name(), config.haulSellBonusEnabled(bonus));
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
        config.liveFishPrices = bool(values, "liveFishMarket", config.liveFishPrices);
        config.useLiveShopPrices = bool(values, "liveServerShop", config.useLiveShopPrices);
        config.includeGoldShards = bool(values, "useShards", config.includeGoldShards);
        config.includeVoteKeys = bool(values, "useVoteKeys", config.includeVoteKeys);
        config.realmCropIncome = bool(values, "useRealmCrops", config.realmCropIncome);
        if (values.get("fishSource") instanceof JsonPrimitive source && source.isString()) {
            for (var option : ToolkitConfig.FishSaleSource.values())
                if (option.name().equals(source.getAsString())) config.fishSaleSource=option;
        }
        for (var bonus : CurrentHaul.SellBonus.values())
            config.setHaulSellBonus(bonus, bool(values, "bonus_" + bonus.name(), config.haulSellBonusEnabled(bonus)));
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
