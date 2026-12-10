package com.skyblocktoolkit;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Scrollable-menu chart for the four-fish /sell basket, separate from HUD settings. */
final class FishPriceHistoryPage {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ROOT);
    enum Series {
        COD("Cooked cod", 0x79BFFF, 0x1762B1),
        SALMON("Cooked salmon", 0xD4A8FF, 0x7243A8),
        PUFFER("Pufferfish", 0xFFD37D, 0x8B5800),
        TROPICAL("Tropical fish", 0x66D9B3, 0x007757),
        AVERAGE("Average", 0, 0);

        final String label;
        private final int dark, light;
        Series(String label, int dark, int light) {
            this.label = label;
            this.dark = dark;
            this.light = light;
        }
        double price(FishPriceHistory.Sample sample) {
            return switch (this) {
                case COD -> sample.cookedCod();
                case SALMON -> sample.cookedSalmon();
                case PUFFER -> sample.pufferfish();
                case TROPICAL -> sample.tropicalFish();
                case AVERAGE -> sample.average();
            };
        }
        int ink(ToolkitPalette palette) {
            return this == AVERAGE ? palette.accent() : 0xA8000000 | (palette.lightMode() ? light : dark);
        }
    }

    private static final Series[] SERIES = Series.values(); // Draw the average last, over the detail.
    record Range(double min, double max) {}

    private FishPriceHistoryPage() {}

    static void render(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h) {
        if (w < 80 || h < 76) return;
        var history = FishPriceHistory.get();
        var today = history.dayOf(System.currentTimeMillis());
        var latest = history.latest(today);
        var palette = ToolkitTheme.palette();
        var font = mc.font;
        ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.panel());
        ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.border());
        g.fill(x + 8, y + 9, x + 15, y + 11, Series.AVERAGE.ink(palette));
        label(g, font, "Average /sell price", x + 19, y + 7, w - 27, palette.muted(), 0.79f);

        if (latest == null) {
            label(g, font, "No complete price check yet", x + 8, y + 23, w - 16, palette.text(), 0.94f);
            label(g, font, history.error().isEmpty() ? "Open the fish shop or enable daily checks." : history.error(),
                x + 8, y + 39, w - 16, palette.muted(), 0.72f);
            label(g, font, "Cooked cod & salmon, pufferfish, tropical fish", x + 8, y + h - 15, w - 16, palette.muted(), 0.70f);
            return;
        }

        String value = CompactMoney.display(latest.average()) + " IGM / fish";
        label(g, font, value, x + 8, y + 18, w - 16, palette.text(), 1.03f);
        var signal = history.signal(latest);
        var color = switch (signal.level()) {
            case HIGH -> palette.moneyText();
            case LOW -> palette.error();
            case LEARNING, TYPICAL -> palette.muted();
        };
        String status = switch (signal.level()) {
            case HIGH -> "High";
            case LOW -> "Low";
            case TYPICAL -> "Typical";
            case LEARNING -> "Need 3 earlier checks";
        };
        if (signal.level() != FishPriceHistory.Level.LEARNING) {
            status += String.format(Locale.ROOT, " (%+.1f%% vs 30-day avg)", signal.change() * 100);
        }
        if (!latest.day().equals(today)) status += " · " + DATE.format(latest.day());
        label(g, font, status, x + 8, y + 32, w - 16, color, 0.69f);

        var days = history.window(today, FishPriceHistory.CHART_DAYS);
        if (days.isEmpty()) {
            label(g, font, "No checks in the last 30 days", x + 8, y + 56, w - 16, palette.muted(), 0.72f);
        } else {
            drawChart(g, font, days, today, signal, x + 8, y + 44, w - 16, h - 75, palette);
        }
        int legendY = y + h - (history.error().isEmpty() ? 23 : 29);
        int column = (w - 16) / 2;
        for (int i = 0; i < SERIES.length - 1; i++) {
            var series = SERIES[i];
            int lx = x + 8 + (i % 2) * column, ly = legendY + (i / 2) * 9;
            g.fill(lx, ly + 3, lx + 7, ly + 4, series.ink(palette));
            String entry = series.label;
            if (column >= 73) entry += "  " + CompactMoney.display(series.price(latest));
            label(g, font, entry, lx + 10, ly, column - 14, palette.muted(), 0.68f);
        }
        if (!history.error().isEmpty()) {
            label(g, font, history.error(), x + 8, y + h - 9, w - 16, palette.muted(), 0.62f);
        }
    }

    private static void drawChart(GuiGraphicsExtractor g, Font f, List<FishPriceHistory.Sample> samples, LocalDate today,
                                  FishPriceHistory.Signal signal, int x, int y, int w, int h, ToolkitPalette palette) {
        if (h < 20) return;
        var range = range(samples, signal.baseline());
        double min = range.min(), max = range.max();
        int left = x + 28, right = x + w - 2, top = y + 2, bottom = y + h - 11;
        for (int i = 0; i <= 2; i++) {
            int yy = top + (bottom - top) * i / 2;
            g.fill(left, yy, right + 1, yy + 1, palette.divider());
            label(g, f, CompactMoney.display(max - (max - min) * i / 2), x, yy - 3, 26, palette.muted(), 0.60f);
        }
        int floorY = bottom + 2;
        var start = today.minusDays(FishPriceHistory.CHART_DAYS - 1);
        label(g, f, DATE.format(start), left, floorY, Math.max(10, (right - left) / 2), palette.muted(), 0.63f);
        String end = DATE.format(today);
        int dateWidth = (int) Math.ceil(f.width(ToolkitTheme.uiText(end)) * 0.63);
        label(g, f, end, right - dateWidth, floorY, Math.max(10, dateWidth), palette.muted(), 0.63f);
        if (signal.baseline() > 0) {
            int avgY = pointY(signal.baseline(), min, max, top, bottom);
            for (int i = left; i <= right; i += 5) g.fill(i, avgY, Math.min(i + 2, right + 1), avgY + 1, palette.track());
        }

        for (var series : SERIES) {
            int color = series.ink(palette);
            boolean average = series == Series.AVERAGE;
            int lastX = 0, lastY = 0;
            LocalDate lastDay = null;
            for (var sample : samples) {
                var day = sample.day();
                int px = pointX(day, start, left, right);
                int py = pointY(series.price(sample), min, max, top, bottom);
                if (connects(lastDay, day)) {
                    segment(g, lastX, lastY, px, py, color, average ? 2 : 1);
                }
                // A real observation is visible even on day one, or after a gap.
                if (average) g.fill(px - 1, py - 1, px + 2, py + 2, color);
                else g.fill(px - 1, py, px + 1, py + 1, color);
                lastX = px;
                lastY = py;
                lastDay = day;
            }
        }
    }

    static Range range(List<FishPriceHistory.Sample> samples, double baseline) {
        double min = baseline > 0 ? baseline : Double.POSITIVE_INFINITY;
        double max = Math.max(0, baseline);
        for (var sample : samples) {
            for (var series : SERIES) {
                double price = series.price(sample);
                min = Math.min(min, price);
                max = Math.max(max, price);
            }
        }
        if (!Double.isFinite(min)) return new Range(0, 1);
        double padding = Math.max((max - min) * .11, Math.max(max * .01, 1));
        return new Range(Math.max(0, min - padding), max + padding);
    }

    static int pointX(LocalDate day, LocalDate start, int left, int right) {
        return left + (int) ChronoUnit.DAYS.between(start, day) * (right - left) / (FishPriceHistory.CHART_DAYS - 1);
    }

    static boolean connects(LocalDate previous, LocalDate day) {
        return previous != null && day.equals(previous.plusDays(1));
    }

    static int pointY(double value, double min, double max, int top, int bottom) {
        if (max <= min) return (top + bottom) / 2;
        return bottom - (int) Math.round(Math.clamp((value - min) / (max - min), 0.0, 1.0) * (bottom - top));
    }

    private static void segment(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, int thickness) {
        int prior = y0;
        for (int x = x0; x <= x1; x++) {
            int next = x1 == x0 ? y1 : y0 + (y1 - y0) * (x - x0) / (x1 - x0);
            g.fill(x, Math.min(prior, next), x + 1, Math.max(prior, next) + thickness, color);
            prior = next;
        }
    }

    private static void label(GuiGraphicsExtractor g, Font f, String text, int x, int y, int w, int color, float scale) {
        if (w < 8) return;
        ToolkitTheme.drawText(g, f, text, x, y, color, Math.min(scale, (float) w / Math.max(1, f.width(ToolkitTheme.uiText(text)))), false);
    }
}
