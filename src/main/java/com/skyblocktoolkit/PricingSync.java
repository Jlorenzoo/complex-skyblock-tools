package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleConsumer;
import java.util.regex.Pattern;

/** Syncs the Prices settings through a folder managed by the player's file-sync provider. */
final class PricingSync {
    private static final String DIRECTORY = "Complexify Prices";
    private static final long INTERVAL = 3000;
    private static final long MAX_FILE_BYTES = 64 * 1024;
    private static final Pattern DEVICE = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private record Request(CompletableFuture<JsonObject> work, int generation, JsonObject local, JsonObject baseline) {}
    private static Request pending;
    private static String status = "Checking shared folder…";
    private static long nextCheck;
    private static int generation;
    private static int revision;

    private PricingSync() {}

    static boolean validDevice(String id) { return DEVICE.matcher(id).matches(); }
    static int revision() { return revision; }
    static String status(ToolkitConfig config) { return config.priceSyncFolder.isEmpty() ? "Price sync is off" : status; }

    static boolean configure(ToolkitConfig config, String input) {
        String folder = "";
        if (!input.isBlank()) {
            try {
                Path path = Path.of(input.strip());
                if (!path.isAbsolute() || !Files.isDirectory(path) || !Files.isWritable(path)) return false;
                folder = path.normalize().toString();
            } catch (RuntimeException invalid) {
                return false;
            }
        }
        if (folder.equals(config.priceSyncFolder)) return true;
        config.priceSyncFolder = folder;
        config.priceSyncDevice = UUID.randomUUID().toString();
        config.priceSyncEntries = new JsonObject();
        nextCheck = 0;
        generation++;
        status = "Checking shared folder…";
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
        if (config.priceSyncFolder.isEmpty() || pending != null || editing || now < nextCheck) return;
        JsonObject local = snapshot(config);
        JsonObject baseline = config.priceSyncEntries;
        String folder = config.priceSyncFolder, device = config.priceSyncDevice;
        // Network-mounted folders and on-demand cloud files can block while being read.
        var work = CompletableFuture.supplyAsync(() -> {
            try {
                return exchange(Path.of(folder), device, local, baseline, now);
            } catch (IOException | RuntimeException unavailable) {
                return null;
            }
        });
        pending = new Request(work, generation, local, baseline);
    }

    private static void finish(ToolkitConfig config, Request completed, long now) {
        nextCheck = now + INTERVAL;
        JsonObject result = completed.work().getNow(null);
        if (result == null) {
            status = "Shared folder unavailable · using local prices";
            return;
        }
        status = "Prices synced to shared folder";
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
        if (!result.equals(completed.baseline()) || !incoming.isEmpty()) {
            config.priceSyncEntries = result;
            config.save();
        }
    }

    static JsonObject exchange(Path folder, String device, JsonObject local, JsonObject baseline, long now) throws IOException {
        if (!Files.isDirectory(folder)) throw new IOException("Shared folder unavailable");
        Path directory = folder.resolve(DIRECTORY);
        Files.createDirectories(directory);
        Path ownFile = directory.resolve(device + ".json");
        var merged = new JsonObject();
        try (var files = Files.newDirectoryStream(directory, "*.json")) {
            for (Path path : files) {
                String name = path.getFileName().toString();
                if (!validDevice(name.substring(0, name.length() - 5))) continue;
                var other = read(path);
                for (String key : local.keySet()) {
                    var remote = entry(other, key);
                    if (remote != null && isAfter(remote, entry(merged, key))) merged.add(key, remote);
                }
            }
        }
        for (String key : local.keySet()) {
            var previous = entry(baseline, key);
            var latest = entry(merged, key);
            if (previous != null && isAfter(previous, latest)) {
                merged.add(key, previous);
                latest = previous;
            }
            JsonElement value = local.get(key);
            if (latest == null || (previous != null && !previous.get("value").equals(value))) {
                long time = latest == null ? now : Math.max(now, latest.get("time").getAsLong() + 1);
                var edit = new JsonObject();
                edit.addProperty("time", time);
                edit.addProperty("device", device);
                edit.add("value", value);
                merged.add(key, edit);
            }
        }
        if (!merged.equals(read(ownFile))) write(ownFile, merged);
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

    private static JsonObject read(Path file) throws IOException {
        try {
            if (Files.size(file) > MAX_FILE_BYTES) return new JsonObject();
            return JsonParser.parseString(Files.readString(file)) instanceof JsonObject json ? json : new JsonObject();
        } catch (java.nio.file.NoSuchFileException | com.google.gson.JsonParseException invalid) {
            return new JsonObject();
        }
    }

    private static void write(Path file, JsonObject entries) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), ".prices-", ".tmp");
        try {
            Files.writeString(temp, entries.toString() + "\n");
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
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
