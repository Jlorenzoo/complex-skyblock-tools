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
        label(g, font, "Average /sell price", x + 8, y + 7, w - 16, palette.muted(), 0.79f);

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
            drawChart(g, font, days, today, signal, x + 8, y + 44, w - 16, h - 63, palette);
        }
        String footer = history.error().isEmpty() ? "Cooked cod & salmon, pufferfish, tropical fish" : history.error();
        label(g, font, footer, x + 8, y + h - 10, w - 16, palette.muted(), 0.66f);
    }

    private static void drawChart(GuiGraphicsExtractor g, Font f, List<FishPriceHistory.Sample> samples, LocalDate today,
                                  FishPriceHistory.Signal signal, int x, int y, int w, int h, ToolkitPalette palette) {
        if (h < 20) return;
        double min = samples.stream().mapToDouble(FishPriceHistory.Sample::average).min().orElse(0);
        double max = samples.stream().mapToDouble(FishPriceHistory.Sample::average).max().orElse(0);
        if (signal.baseline() > 0) {
            min = Math.min(min, signal.baseline());
            max = Math.max(max, signal.baseline());
        }
        double padding = Math.max((max - min) * .11, Math.max(max * .01, 1));
        min = Math.max(0, min - padding);
        max += padding;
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
        int dateWidth = (int) Math.ceil(f.width(end) * 0.63);
        label(g, f, end, right - dateWidth, floorY, Math.max(10, dateWidth), palette.muted(), 0.63f);
        if (signal.baseline() > 0) {
            int avgY = pointY(signal.baseline(), min, max, top, bottom);
            for (int i = left; i <= right; i += 5) g.fill(i, avgY, Math.min(i + 2, right + 1), avgY + 1, palette.track());
        }

        int lastX = 0, lastY = 0;
        LocalDate lastDay = null;
        for (var sample : samples) {
            int day = (int) ChronoUnit.DAYS.between(start, sample.day());
            int px = left + day * (right - left) / (FishPriceHistory.CHART_DAYS - 1);
            int py = pointY(sample.average(), min, max, top, bottom);
            if (lastDay != null && sample.day().equals(lastDay.plusDays(1))) {
                segment(g, lastX, lastY, px, py, palette.accent());
            }
            g.fill(px - 1, py - 1, px + 2, py + 2, palette.accent());
            lastX = px;
            lastY = py;
            lastDay = sample.day();
        }
    }

    static int pointY(double value, double min, double max, int top, int bottom) {
        if (max <= min) return (top + bottom) / 2;
        return bottom - (int) Math.round(Math.clamp((value - min) / (max - min), 0.0, 1.0) * (bottom - top));
    }

    private static void segment(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        int prior = y0;
        for (int x = x0; x <= x1; x++) {
            int next = x1 == x0 ? y1 : y0 + (y1 - y0) * (x - x0) / (x1 - x0);
            g.fill(x, Math.min(prior, next), x + 1, Math.max(prior, next) + 1, color);
            prior = next;
        }
    }

    private static void label(GuiGraphicsExtractor g, Font f, String text, int x, int y, int w, int color, float scale) {
        if (w < 8) return;
        ToolkitTheme.drawText(g, f, text, x, y, color, Math.min(scale, (float) w / Math.max(1, f.width(text))), false);
    }
}
