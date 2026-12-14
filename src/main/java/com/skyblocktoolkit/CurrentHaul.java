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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

final class CurrentHaul {
    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, HH:mm")
            .withZone(ZoneId.systemDefault());

    private static final class Local {
        static final CurrentHaul HAUL = new CurrentHaul(FabricLoader.getInstance().getConfigDir().resolve("complexify-haul.json"));
    }

    static CurrentHaul get() { return Local.HAUL; }

    enum Fish {
        COD("Cod", Items.COD, PriceSettings.Item.COD),
        COOKED_COD("Cooked cod", Items.COOKED_COD, PriceSettings.Item.COOKED_COD),
        SALMON("Salmon", Items.SALMON, PriceSettings.Item.SALMON),
        COOKED_SALMON("Cooked salmon", Items.COOKED_SALMON, PriceSettings.Item.COOKED_SALMON),
        PUFFERFISH("Pufferfish", Items.PUFFERFISH, PriceSettings.Item.PUFFERFISH),
        TROPICAL_FISH("Tropical fish", Items.TROPICAL_FISH, PriceSettings.Item.TROPICAL_FISH);

        final String label;
        final Item icon;
        final PriceSettings.Item priceKey;

        Fish(String label, Item icon, PriceSettings.Item priceKey) {
            this.label = label;
            this.icon = icon;
            this.priceKey = priceKey;
        }

        private static final Fish[] TYPES = values();

        static Fish of(Item item) {
            for (var fish : TYPES) if (fish.icon == item) return fish;
            return null;
        }
    }

    record ArtisanCount(ArtisanFish.Variant variant, long count) {
        ArtisanCount {
            if (variant == null || count <= 0) throw new IllegalArgumentException("Invalid Artisan fish count");
        }
    }

    static List<ArtisanCount> artisanCounts(Map<ArtisanFish.Variant, Long> counts) {
        return counts.entrySet().stream().map(entry -> new ArtisanCount(entry.getKey(), entry.getValue())).toList();
    }

    record Contents(long cod, long salmon, long pufferfish, long tropicalFish, long cookedCod, long cookedSalmon,
                    long unknownBoxes, List<ArtisanCount> artisan) {
        Contents {
            if (cod < 0 || salmon < 0 || pufferfish < 0 || tropicalFish < 0 || cookedCod < 0 || cookedSalmon < 0 || unknownBoxes < 0)
                throw new IllegalArgumentException("Haul counts must be nonnegative");
            artisan = artisan == null ? List.of() : List.copyOf(artisan);
        }

        Contents(long cod, long salmon, long pufferfish, long tropicalFish, long cookedCod, long cookedSalmon, long unknownBoxes) {
            this(cod, salmon, pufferfish, tropicalFish, cookedCod, cookedSalmon, unknownBoxes, List.of());
        }

        long fish() {
            return cod + salmon + pufferfish + tropicalFish + cookedCod + cookedSalmon
                    + artisan.stream().mapToLong(ArtisanCount::count).sum();
        }

        String countLabel() {
            return fish() + " fish" + (unknownBoxes == 0 ? "" : " · " + unknownBoxes
                    + (unknownBoxes == 1 ? " box skipped" : " boxes skipped"));
        }

        long count(Fish fish) {
            return switch (fish) {
                case COD -> cod;
                case SALMON -> salmon;
                case PUFFERFISH -> pufferfish;
                case TROPICAL_FISH -> tropicalFish;
                case COOKED_COD -> cookedCod;
                case COOKED_SALMON -> cookedSalmon;
            };
        }

        Contents plus(Contents other) {
            var graded = new LinkedHashMap<ArtisanFish.Variant, Long>();
            for (var entry : artisan) graded.merge(entry.variant, entry.count, Long::sum);
            for (var entry : other.artisan) graded.merge(entry.variant, entry.count, Long::sum);
            return new Contents(cod + other.cod, salmon + other.salmon, pufferfish + other.pufferfish,
                    tropicalFish + other.tropicalFish, cookedCod + other.cookedCod, cookedSalmon + other.cookedSalmon,
                    unknownBoxes + other.unknownBoxes, artisanCounts(graded));
        }

        List<FishLine> breakdown(ToolkitConfig config) {
            var rows = new ArrayList<FishLine>();
            var palette = ToolkitPalette.of(config.lightMode);
            for (var fish : Fish.values()) {
                double basePrice = config.shopFishPrice(fish.priceKey);
                long count = count(fish);
                if (count > 0) rows.add(new FishLine(fish, fish.label, count, basePrice, 0));
                for (var grade : artisan) {
                    if (grade.variant.fish() == fish)
                        rows.add(new FishLine(fish, grade.variant.label(), grade.count,
                                basePrice * grade.variant.sellPercent() / 100, grade.variant.color(palette)));
                }
            }
            return rows;
        }

        Value value(ToolkitConfig config) {
            double igm = 0;
            long unpriced = 0;
            for (var row : breakdown(config)) {
                igm += row.igm();
                if (row.unitPrice == 0) unpriced += row.count;
            }
            return new Value(igm, unpriced, unknownBoxes);
        }

        /** Apply the best listed rate per fish, regardless of the quantity or Artisan grade. */
        Value playerShops(ToolkitConfig config, FishMarketPrices.State market) {
            double igm = 0;
            long unpriced = 0;
            for (var fish : Fish.values()) {
                long count = count(fish) + artisanCount(fish);
                if (count == 0) continue;
                double unit = playerUnitPrice(fish, config, market);
                if (unit == 0) unpriced += count;
                igm += count * unit;
            }
            return new Value(igm, unpriced, unknownBoxes);
        }

        private long artisanCount(Fish fish) {
            return artisan.stream().filter(a -> a.variant.fish() == fish).mapToLong(ArtisanCount::count).sum();
        }

        private static double playerUnitPrice(Fish fish, ToolkitConfig config, FishMarketPrices.State market) {
            return switch (fish) {
                case COD, COOKED_COD -> config.playerFishIgm(PriceSettings.Item.COD, config.codPrice, market);
                case SALMON, COOKED_SALMON -> config.playerFishIgm(PriceSettings.Item.SALMON, config.salmonPrice, market);
                case PUFFERFISH -> config.playerFishIgm(fish.priceKey, config.pufferPrice, market);
                case TROPICAL_FISH -> config.playerFishIgm(fish.priceKey, config.tropicalPrice, market);
            };
        }
    }

    enum SellBonus {
        BOOSTER("booster", 200),
        MISSION("mission", 15),
        PHARAOH("pharaoh", 5),
        POND("pond (PvP event)", 10),
        OUTPOST("outpost (PvP event)", 10);

        final String label;
        final int percent;

        SellBonus(String name, int percent) {
            this.label = "+" + percent + "% " + name;
            this.percent = percent;
        }
    }

    static final int SELL_BOOSTER_GC = 15;

    static SellEstimate estimateSell(Value sell, Value players, ToolkitConfig config) {
        int unboostedPercent = 100;
        for (var bonus : SellBonus.values()) {
            if (bonus != SellBonus.BOOSTER && config.haulSellBonusEnabled(bonus)) unboostedPercent += bonus.percent;
        }
        int boostedPercent = unboostedPercent + SellBonus.BOOSTER.percent;
        double unboosted = sell.igm() * (unboostedPercent / 100.0);
        double boosted = sell.igm() * (boostedPercent / 100.0);
        double cost = SELL_BOOSTER_GC * config.prices.cashPerGc();
        double profit = boosted - cost - Math.max(unboosted, players.igm());
        boolean boosterEnabled = config.haulSellBonusEnabled(SellBonus.BOOSTER);
        return new SellEstimate(boosterEnabled ? boostedPercent : unboostedPercent,
                boosterEnabled ? boosted : unboosted, cost, profit, boostedPercent, boosted,
                players.igm(), sell.unpricedFish() > 0 || players.unpricedFish() > 0);
    }

    record Profit(String text, int sign) {}

    record SellEstimate(int percent, double gross, double boosterCost, double boosterProfit,
                        int boostedPercent, double boostedGross, double playerShopGross, boolean pricesMissing) {
        double netBoostedGross() { return boostedGross - boosterCost; }
        double profitVsPlayerShops() { return netBoostedGross() - playerShopGross; }

        Profit profitDisplay(Contents contents) {
            if (contents.fish() == 0)
                return new Profit(contents.unknownBoxes() == 0 ? "No haul yet" : "No visible fish", 0);
            if (pricesMissing) return new Profit("Prices missing", 0);
            // Both offers cover the same counted fish. Skipped boxes affect coverage, not prices.
            double net = profitVsPlayerShops();
            String prefix = (contents.unknownBoxes() > 0 ? "~" : "") + (net > 0 ? "+" : "");
            return new Profit(prefix + CompactMoney.display(net) + " IGM", (int) Math.signum(net));
        }
    }

    record FishLine(Fish fish, String label, long count, double unitPrice, int color) {
        double igm() { return count * unitPrice; }
    }

    record Value(double igm, long unpricedFish, long unknownBoxes) {
        boolean partial() { return unpricedFish > 0 || unknownBoxes > 0; }
        String gcOffer(PriceSettings prices) {
            if (partial()) return "Price incomplete";
            return Math.round(igm / prices.cashPerGc()) + " GC";
        }
        String display() { return (partial() ? "Partial estimate " : "Estimated value ") + CompactMoney.display(igm) + " IGM"; }
    }

    record Entry(long id, String title, long scannedAt, Contents contents) {
        String name() { return "#" + id + " " + title; }
        String time() { return TIME.format(Instant.ofEpochMilli(scannedAt)); }
    }

    private final Path path;
    private final boolean readOnly;
    private List<Entry> entries = List.of();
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
    String error() { return error; }

    Contents totals() {
        var total = new Contents(0, 0, 0, 0, 0, 0, 0);
        for (var entry : entries) total = total.plus(entry.contents);
        return total;
    }

    boolean capture(String title, Contents contents) {
        var next = new ArrayList<>(entries);
        long id = entries.stream().mapToLong(Entry::id).max().orElse(0) + 1;
        next.add(new Entry(id, title, System.currentTimeMillis(), contents));
        return save(next);
    }

    void remove(long id) {
        save(entries.stream().filter(entry -> entry.id != id).toList());
    }

    boolean reset() {
        return save(List.of());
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
