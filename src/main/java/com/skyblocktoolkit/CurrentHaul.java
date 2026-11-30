package com.skyblocktoolkit;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

final class CurrentHaul {
    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, HH:mm")
            .withZone(ZoneId.systemDefault());

    private static final class Local {
        static final CurrentHaul HAUL = new CurrentHaul(FabricLoader.getInstance().getConfigDir().resolve("complexify-haul.json"));
    }

    static CurrentHaul get() { return Local.HAUL; }

    record Contents(long cod, long salmon, long pufferfish, long tropicalFish, long unknownBoxes) {
        Contents {
            if (cod < 0 || salmon < 0 || pufferfish < 0 || tropicalFish < 0 || unknownBoxes < 0)
                throw new IllegalArgumentException("Haul counts must be nonnegative");
        }

        long fish() { return cod + salmon + pufferfish + tropicalFish; }

        Contents plus(Contents other) {
            return new Contents(cod + other.cod, salmon + other.salmon, pufferfish + other.pufferfish,
                    tropicalFish + other.tropicalFish, unknownBoxes + other.unknownBoxes);
        }

        Value value(Prices prices) {
            double igm = cod * prices.cod + salmon * prices.salmon + pufferfish * prices.pufferfish
                    + tropicalFish * prices.tropicalFish;
            long unpriced = (prices.cod == 0 ? cod : 0) + (prices.salmon == 0 ? salmon : 0)
                    + (prices.pufferfish == 0 ? pufferfish : 0) + (prices.tropicalFish == 0 ? tropicalFish : 0);
            return new Value(igm, unpriced, unknownBoxes);
        }
    }

    record Prices(double cod, double salmon, double pufferfish, double tropicalFish) {
        static Prices current(ToolkitConfig config) {
            var market = FishMarketPrices.INSTANCE.state();
            return new Prices(price(config, market, PriceSettings.Item.COD, config.codPrice),
                    price(config, market, PriceSettings.Item.SALMON, config.salmonPrice),
                    price(config, market, PriceSettings.Item.PUFFERFISH, config.pufferPrice),
                    price(config, market, PriceSettings.Item.TROPICAL_FISH, config.tropicalPrice));
        }

        private static double price(ToolkitConfig config, FishMarketPrices.State market, PriceSettings.Item fish, double saved) {
            if (config.fishSaleSource == ToolkitConfig.FishSaleSource.SERVER_SHOP) return config.shopFishPrice(fish);
            var quote = config.liveFishPrices && market.hasSnapshot() ? market.quotes().get(fish) : null;
            double value = quote == null ? config.prices.inIgm(fish, saved) : quote.pieceIgm();
            return Double.isFinite(value) && value > 0 ? value : 0;
        }
    }

    record Value(double igm, long unpricedFish, long unknownBoxes) {
        boolean partial() { return unpricedFish > 0 || unknownBoxes > 0; }
        String display() { return (partial() ? "Partial estimate " : "Estimated value ") + CompactMoney.display(igm) + " IGM"; }
    }

    record Entry(long id, String title, long scannedAt, Contents contents) {
        String name() { return "#" + id + " " + title; }
        String time() { return TIME.format(Instant.ofEpochMilli(scannedAt)); }
    }

    private final Path path;
    private final boolean readOnly;
    private List<Entry> entries = List.of();
    private long pendingId;
    private String error = "";

    CurrentHaul(Path path) {
        this.path = path;
        boolean invalid = false;
        if (Files.exists(path)) {
            try {
                List<Entry> loaded = GSON.fromJson(Files.readString(path), new TypeToken<List<Entry>>() {}.getType());
                var ids = new HashSet<Long>();
                for (var entry : loaded) {
                    if (entry.id <= 0 || entry.title == null || entry.contents == null || !ids.add(entry.id))
                        throw new IllegalArgumentException("Invalid haul entry");
                }
                entries = List.copyOf(loaded);
            } catch (IOException | RuntimeException e) {
                invalid = true;
                error = "Could not read the saved haul.";
                System.err.println("[Complexify] Haul load failed: " + e.getMessage());
            }
        }
        readOnly = invalid;
    }

    List<Entry> entries() { return entries; }
    long pendingId() { return pendingId; }
    void armUpdate(long id) { pendingId = id; }
    String error() { return error; }

    Contents totals() {
        var total = new Contents(0, 0, 0, 0, 0);
        for (var entry : entries) total = total.plus(entry.contents);
        return total;
    }

    boolean capture(String title, Contents contents) {
        var next = new ArrayList<>(entries);
        long id = pendingId != 0 ? pendingId : entries.stream().mapToLong(Entry::id).max().orElse(0) + 1;
        var entry = new Entry(id, title, System.currentTimeMillis(), contents);
        if (pendingId == 0) next.add(entry);
        else next.replaceAll(previous -> previous.id == id ? entry : previous);
        if (!save(next)) return false;
        pendingId = 0;
        return true;
    }

    void remove(long id) {
        if (save(entries.stream().filter(entry -> entry.id != id).toList()) && pendingId == id) pendingId = 0;
    }

    void reset() {
        if (save(List.of())) pendingId = 0;
    }

    private boolean save(List<Entry> next) {
        if (readOnly) return false;
        Path temporary = null;
        try {
            Path folder = path.toAbsolutePath().getParent();
            Files.createDirectories(folder);
            temporary = Files.createTempFile(folder, "complexify-haul-", ".tmp");
            Files.writeString(temporary, GSON.toJson(next));
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            entries = List.copyOf(next);
            error = "";
            return true;
        } catch (IOException e) {
            error = "Could not save the haul.";
            System.err.println("[Complexify] Haul save failed: " + e.getMessage());
            return false;
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
            }
        }
    }
}
