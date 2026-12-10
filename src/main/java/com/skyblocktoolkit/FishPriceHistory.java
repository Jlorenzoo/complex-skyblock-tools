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
    private int revision;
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

    private FishPriceHistory(ZoneId zone) {
        this.zone = zone;
        this.path = null;
        readOnly = true;
    }

    /** Display canonical shared observations, or convert the local fallback to the same calendar. */
    FishPriceHistory forDisplay(List<Sample> samples) {
        var view = new FishPriceHistory(SharedFishHistory.ZONE);
        if (samples.isEmpty()) for (var sample : entries.values()) {
            var day = view.dayOf(sample.checkedAt());
            var canonical = new Sample(day.toString(), sample.checkedAt(), sample.cookedCod(), sample.cookedSalmon(),
                sample.pufferfish(), sample.tropicalFish());
            view.entries.merge(day, canonical, (a, b) -> a.checkedAt() >= b.checkedAt() ? a : b);
        }
        for (var sample : samples) view.entries.put(sample.day(), sample);
        if (samples.isEmpty()) view.error = error;
        trim(view.entries);
        return view;
    }

    LocalDate dayOf(long millis) { return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate(); }
    String error() { return error; }
    int revision() { return revision; }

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
            revision++;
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
            revision++;
            error = "";
            return true;
        } catch (IOException e) {
            revision++;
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

    record Comparison(LocalDate day, double cod, double salmon, double puffer, double tropical) {
        double average() { return (cod + salmon + puffer + tropical) / 4; }
    }

    record Weekday(int checks, double average) {}
    static final int WEEKDAY_DAYS = 56, MIN_WEEKDAY_CHECKS = 4;
    private static final double WEEKDAY_MIN_EDGE = 1.0; // Percentage points, not percent of a percent.

    List<Comparison> comparisons(LocalDate end, int days) {
        var result = new ArrayList<Comparison>();
        for (var sample : window(end, days)) {
            var day = sample.day();
            var prior = entries.subMap(day.minusDays(CHART_DAYS), true, day, false).values();
            if (prior.size() < MIN_BASELINE_SAMPLES) continue;
            double cod = 0, salmon = 0, puffer = 0, tropical = 0;
            for (var older : prior) {
                cod += older.cookedCod(); salmon += older.cookedSalmon();
                puffer += older.pufferfish(); tropical += older.tropicalFish();
            }
            int n = prior.size();
            result.add(new Comparison(day, change(sample.cookedCod(), cod / n), change(sample.cookedSalmon(), salmon / n),
                change(sample.pufferfish(), puffer / n), change(sample.tropicalFish(), tropical / n)));
        }
        return List.copyOf(result);
    }

    private static double change(double price, double baseline) { return 100 * (price / baseline - 1); }

    static List<Weekday> weekdaySummary(List<Comparison> comparisons) {
        var sum = new double[7];
        var count = new int[7];
        for (var point : comparisons) {
            int i = point.day().getDayOfWeek().getValue() - 1;
            sum[i] += point.average();
            count[i]++;
        }
        var result = new ArrayList<Weekday>(7);
        for (int i = 0; i < 7; i++) result.add(new Weekday(count[i], count[i] == 0 ? 0 : sum[i] / count[i]));
        return List.copyOf(result);
    }

    /** Do not nominate a day until every weekday has comparable coverage and a clear positive leader. */
    static int strongestWeekday(List<Weekday> days) {
        if (days.size() != 7 || days.stream().anyMatch(day -> day.checks() < MIN_WEEKDAY_CHECKS)) return -1;
        int best = 0;
        for (int i = 1; i < days.size(); i++) if (days.get(i).average() > days.get(best).average()) best = i;
        double lead = days.get(best).average();
        if (lead < WEEKDAY_MIN_EDGE) return -1;
        for (int i = 0; i < days.size(); i++) if (i != best && lead - days.get(i).average() < WEEKDAY_MIN_EDGE) return -1;
        return best;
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
