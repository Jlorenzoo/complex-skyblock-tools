package com.skyblocktoolkit;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;

/** Local history of real, complete unboosted server-shop observations. */
final class FishPriceHistory {
    static final int CHART_DAYS = 30;
    private static final int KEEP_DAYS = 180, MIN_BASELINE_SAMPLES = 3;
    private static final double BAND = 0.05;
    private static final Gson GSON = new Gson();

    private static final class Local {
        static final FishPriceHistory HISTORY = new FishPriceHistory(
            FabricLoader.getInstance().getConfigDir().resolve("complexify-fish-history.json"), ZoneId.systemDefault());
    }

    static FishPriceHistory get() { return Local.HISTORY; }

    enum Level { HIGH, TYPICAL, LOW, LEARNING }
    record Sample(String date, long checkedAt, double cookedCod, double cookedSalmon, double pufferfish, double tropicalFish) {
        LocalDate day() { return LocalDate.parse(date); }
        double average() { return cookedCod / 4 + cookedSalmon / 4 + pufferfish / 4 + tropicalFish / 4; }
        boolean complete() {
            return checkedAt > 0 && valid(cookedCod) && valid(cookedSalmon) && valid(pufferfish) && valid(tropicalFish);
        }
        boolean samePrices(Sample other) {
            return cookedCod == other.cookedCod && cookedSalmon == other.cookedSalmon
                && pufferfish == other.pufferfish && tropicalFish == other.tropicalFish;
        }
    }

    record Signal(double baseline, int samples, double change, Level level) {}

    private final Path path;
    private final ZoneId zone;
    private final TreeMap<LocalDate, Sample> entries = new TreeMap<>();
    private boolean readOnly;
    private String error = "";

    FishPriceHistory(Path path, ZoneId zone) {
        this.path = path;
        this.zone = zone;
        if (!Files.exists(path)) return;
        try {
            List<Sample> values = GSON.fromJson(Files.readString(path), new TypeToken<List<Sample>>() {}.getType());
            if (values == null) throw new IllegalArgumentException("Invalid price history");
            for (Sample sample : values) {
                if (sample == null || !sample.complete()) throw new IllegalArgumentException("Invalid price sample");
                entries.merge(sample.day(), sample, (a, b) -> a.checkedAt() >= b.checkedAt() ? a : b);
            }
            trim(entries);
        } catch (IOException | RuntimeException e) {
            entries.clear();
            readOnly = true;
            error = "Saved history could not be read";
        }
    }

    LocalDate dayOf(long millis) { return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate(); }
    String error() { return error; }

    boolean needsSample(long now) {
        return !readOnly && !entries.containsKey(dayOf(now));
    }

    boolean observe(Map<ShopFishPrices, ShopFishPrices.Quote> quotes, long checkedAt) {
        if (checkedAt <= 0 || !completeBasket(quotes)) return false;
        Sample sample = new Sample(dayOf(checkedAt).toString(), checkedAt,
            current(quotes, ShopFishPrices.COOKED_COD), current(quotes, ShopFishPrices.COOKED_SALMON),
            current(quotes, ShopFishPrices.PUFFERFISH), current(quotes, ShopFishPrices.TROPICAL_FISH));
        return record(sample);
    }

    static boolean completeBasket(Map<ShopFishPrices, ShopFishPrices.Quote> quotes) {
        return valid(current(quotes, ShopFishPrices.COOKED_COD)) && valid(current(quotes, ShopFishPrices.COOKED_SALMON))
            && valid(current(quotes, ShopFishPrices.PUFFERFISH)) && valid(current(quotes, ShopFishPrices.TROPICAL_FISH));
    }

    private static double current(Map<ShopFishPrices, ShopFishPrices.Quote> quotes, ShopFishPrices type) {
        var quote = quotes.get(type);
        return quote == null ? 0 : quote.current();
    }

    private boolean record(Sample sample) {
        if (readOnly || !sample.complete()) return false;
        var day = sample.day();
        var previous = entries.get(day);
        if (previous != null && previous.checkedAt() >= sample.checkedAt()) return false;
        if (previous != null && previous.samePrices(sample)) {
            // Same observed prices need no disk write, but prevent a late sample from rolling them back.
            entries.put(day, sample);
            return false;
        }
        var updated = new TreeMap<>(entries);
        updated.put(day, sample);
        trim(updated);
        if (!updated.containsKey(day)) return false;
        try {
            save(updated);
            entries.clear();
            entries.putAll(updated);
            error = "";
            return true;
        } catch (IOException e) {
            error = "Price history could not be saved";
            return false;
        }
    }

    Sample latest(LocalDate asOf) {
        var last = entries.floorEntry(asOf);
        return last == null ? null : last.getValue();
    }

    List<Sample> window(LocalDate end, int days) {
        if (days < 1) return List.of();
        return new ArrayList<>(entries.subMap(end.minusDays(days - 1), true, end, true).values());
    }

    Signal signal(Sample sample) {
        var start = sample.day().minusDays(CHART_DAYS);
        var previous = entries.subMap(start, true, sample.day(), false);
        if (previous.size() < MIN_BASELINE_SAMPLES) return new Signal(0, previous.size(), 0, Level.LEARNING);
        double baseline = previous.values().stream().mapToDouble(Sample::average).average().orElse(0);
        double change = (sample.average() - baseline) / baseline;
        return new Signal(baseline, previous.size(), change,
            change > BAND ? Level.HIGH : change < -BAND ? Level.LOW : Level.TYPICAL);
    }

    private static void trim(TreeMap<LocalDate, Sample> data) {
        while (data.size() > KEEP_DAYS) data.pollFirstEntry();
    }

    private void save(TreeMap<LocalDate, Sample> data) throws IOException {
        var destination = path.toAbsolutePath();
        Files.createDirectories(destination.getParent());
        var temp = Files.createTempFile(destination.getParent(), "fish-history-", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(data.values()));
            try {
                Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static boolean valid(double price) { return Double.isFinite(price) && price > 0 && price <= 1e15; }
}
