package com.skyblocktoolkit;

import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;

public final class FishPriceHistoryTest {
    public static void main(String[] args) throws Exception {
        var path = Files.createTempDirectory("complexify-fish-history-test").resolve("history.json");
        var zone = ZoneId.of("Europe/Amsterdam");
        var history = new FishPriceHistory(path, zone);
        var day = day("2026-12-10");
        var quotes = basket(1_000);
        // Missing or base-only cooked salmon must not be substituted by raw fish or yesterday's quote.
        quotes.remove(ShopFishPrices.COOKED_SALMON);
        check(!history.observe(quotes, time("2026-12-10T09:00:00Z")), "skip missing constituent");
        quotes.put(ShopFishPrices.COOKED_SALMON, new ShopFishPrices.Quote(1_000, 0, 0));
        check(!history.observe(quotes, time("2026-12-10T09:00:00Z")), "published base is not a live check");
        check(!Files.exists(path), "no fake backfill or empty output");

        check(history.observe(basket(1_000), time("2026-12-06T09:00:00Z")), "first day saved");
        check(history.observe(basket(1_000), time("2026-12-07T09:00:00Z")), "second day saved");
        check(history.signal(history.latest(day)).level() == FishPriceHistory.Level.LEARNING, "few points don't claim high or low");
        check(history.observe(basket(1_000), time("2026-12-09T09:00:00Z")), "third day saved");
        check(history.observe(basket(2_000), time("2026-12-10T09:00:00Z")), "fourth day saved");
        check(history.latest(day).average() == 2_000, "one of each specified fish; raw excluded");
        var high = history.signal(history.latest(day));
        check(high.baseline() == 1_000 && high.samples() == 3 && high.level() == FishPriceHistory.Level.HIGH, "today not included in its prior baseline");
        check(history.window(day, 5).stream().map(FishPriceHistory.Sample::day).toList().equals(
                java.util.List.of(day("2026-12-06"), day("2026-12-07"), day("2026-12-09"), day)), "real gap remains");

        check(!history.observe(basket(2_000), time("2026-12-10T10:00:00Z")), "unchanged prices do not rewrite disk repeatedly");
        check(!history.observe(basket(700), time("2026-12-10T09:30:00Z")), "ignore older same-day observation");
        check(history.observe(basket(900), time("2026-12-10T11:00:00Z")), "replace same day with latest complete data");
        check(history.signal(history.latest(day)).level() == FishPriceHistory.Level.LOW, "10% below prior observed days");
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        long lastRefresh = time("2026-12-10T11:00:00Z");
        long nextDay = time("2026-12-10T23:15:00Z");
        check(!BackgroundFishShop.due(nextDay, lastRefresh), "legacy 24-hour schedule is unchanged");
        check(!BackgroundFishShop.due(nextDay - 30 * 60_000, lastRefresh, history), "same-day basket suppresses history-only scans");
        check(BackgroundFishShop.due(nextDay, lastRefresh, history), "start a new sample after local midnight, before 24 hours");
        check(history.observe(basket(1_020), nextDay), "Amsterdam midnight creates a new day");
        check(!BackgroundFishShop.due(nextDay + 10 * 60_000, lastRefresh, history), "complete basket prevents history-only retry");
        check(BackgroundFishShop.due(lastRefresh + 24 * 60 * 60_000, lastRefresh, history), "standard background refresh still takes precedence");
        var recovered = new FishPriceHistory(path, zone);
        check(recovered.window(day, 5).size() == 4 && recovered.latest(day).average() == 900, "reload preserves daily totals");
        check(recovered.latest(day.plusDays(1)).day().equals(day.plusDays(1)), "reload preserves local day");
        check(recovered.signal(recovered.latest(day.plusDays(1))).level() == FishPriceHistory.Level.TYPICAL, "small difference is typical");
        var chart = recovered.comparisons(day.plusDays(1), 30);
        check(chart.size() == 2 && chart.getFirst().day().equals(day), "skip days without at least three earlier checks");
        check(Math.abs(chart.getFirst().average() + 10) < 1e-8, "compare each day to earlier prices and never its own");
        var series = FishPriceHistoryPage.Series.values();
        check(series.length == 5 && series[4] == FishPriceHistoryPage.Series.AVERAGE, "four named fish with the average drawn on top");
        var distinct = new FishPriceHistory.Comparison(day, -8, 3, 5, 40);
        check(series[0].value(distinct) == -8 && series[1].value(distinct) == 3 && series[2].value(distinct) == 5
                && series[3].value(distinct) == 40 && series[4].value(distinct) == 10, "equal-weight fish percent changes");
        check(FishPriceHistoryPage.scaleEdge(java.util.List.of(distinct)) >= 40, "symmetric axis includes all four trends");
        var firstDay = day.minusDays(29);
        check(FishPriceHistoryPage.pointX(firstDay, firstDay, 20, 200) == 20
                && FishPriceHistoryPage.pointX(day, firstDay, 20, 200) == 200, "keep real dates and missing intervals");
        check(FishPriceHistoryPage.missedDays(day.minusDays(2), day)
                && !FishPriceHistoryPage.missedDays(day.minusDays(1), day), "dim only links over missed days");
        var weekdayFixture = new java.util.ArrayList<FishPriceHistory.Comparison>();
        var monday = day("2026-11-02");
        for (int i = 0; i < 28; i++) {
            double change = i % 7 == 0 ? 8 : -1;
            weekdayFixture.add(new FishPriceHistory.Comparison(monday.plusDays(i), change, change, change, change));
        }
        var weekdays = FishPriceHistory.weekdaySummary(weekdayFixture);
        check(weekdays.getFirst().checks() == 4 && weekdays.getFirst().average() == 8,
                "weekday trends collect comparable local calendar days");
        check(FishPriceHistory.strongestWeekday(weekdays) == 0, "Monday can emerge as a clear leader with adequate coverage");
        weekdayFixture.removeLast();
        check(FishPriceHistory.strongestWeekday(FishPriceHistory.weekdaySummary(weekdayFixture)) == -1,
                "no weekday recommendation under sparse coverage");
        check(FishPriceHistory.strongestWeekday(java.util.Collections.nCopies(7, new FishPriceHistory.Weekday(4, 2))) == -1,
                "do not nominate a day when every day is similar");

        Files.writeString(path, "broken");
        var corrupt = new FishPriceHistory(path, zone);
        check(!corrupt.error().isEmpty() && !corrupt.observe(basket(900), time("2026-12-11T09:00:00Z")), "corrupt file is not overwritten");
        check(Files.readString(path).equals("broken"), "original data kept for recovery");
        Files.delete(path);
        Files.delete(path.getParent());
        System.out.println("PASS: complete fish basket, local calendar, no fabricated data, trend, save & reload");
    }

    private static EnumMap<ShopFishPrices, ShopFishPrices.Quote> basket(double avg) {
        var result = new EnumMap<ShopFishPrices, ShopFishPrices.Quote>(ShopFishPrices.class);
        result.put(ShopFishPrices.COOKED_COD, new ShopFishPrices.Quote(7, avg * .7, 0));
        result.put(ShopFishPrices.COOKED_SALMON, new ShopFishPrices.Quote(7, avg * 1.3, 0));
        result.put(ShopFishPrices.PUFFERFISH, new ShopFishPrices.Quote(7, avg, 0));
        result.put(ShopFishPrices.TROPICAL_FISH, new ShopFishPrices.Quote(7, avg, 0));
        result.put(ShopFishPrices.COD, new ShopFishPrices.Quote(1, 80_000, 0));
        result.put(ShopFishPrices.SALMON, new ShopFishPrices.Quote(1, 80_000, 0));
        return result;
    }

    private static LocalDate day(String date) { return LocalDate.parse(date); }
    private static long time(String time) { return Instant.parse(time).toEpochMilli(); }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
