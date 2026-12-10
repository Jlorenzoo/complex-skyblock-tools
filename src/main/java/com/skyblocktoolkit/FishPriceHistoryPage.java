package com.skyblocktoolkit;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Compares the four fish to their own earlier observed prices, not to the player's sell buffs. */
final class FishPriceHistoryPage {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ROOT);
    private static final Identifier STROKE = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/chart_stroke.png");
    private static final int TEXTURE = 16;
    static final int HEIGHT = 170;
    private static final String[] DAYS = { "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun" };
    enum Series {
        COD("Cooked cod", 0x79BFFF, 0x1762B1),
        SALMON("Cooked salmon", 0xD4A8FF, 0x7243A8),
        PUFFER("Pufferfish", 0xFFD37D, 0x8B5800),
        TROPICAL("Tropical fish", 0x66D9B3, 0x007757),
        AVERAGE("Average", 0, 0);

        final String label;
        private final int dark, light;
        Series(String label, int dark, int light) { this.label = label; this.dark = dark; this.light = light; }
        double value(FishPriceHistory.Comparison point) {
            return switch (this) {
                case COD -> point.cod();
                case SALMON -> point.salmon();
                case PUFFER -> point.puffer();
                case TROPICAL -> point.tropical();
                case AVERAGE -> point.average();
            };
        }
        int ink(ToolkitPalette palette) {
            return this == AVERAGE ? palette.accent() : 0xA8000000 | (palette.lightMode() ? light : dark);
        }
    }

    private static final Series[] SERIES = Series.values(); // Average last.
    private FishPriceHistoryPage() {}

    static void render(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h) {
        if (w < 100 || h < 150) return;
        var history = FishPriceHistory.get();
        String source = "Local checks";
        if (SharedFishHistory.enabled()) {
            var shared = SharedFishHistory.get();
            shared.tick(System.nanoTime() / 1_000_000);
            history = shared.view(history);
            source = shared.status();
        }
        var today = history.dayOf(System.currentTimeMillis());
        var points = history.comparisons(today, FishPriceHistory.CHART_DAYS);
        var p = ToolkitTheme.palette();
        var font = mc.font;
        ToolkitTheme.fillRound(g, x, y, w, h, 5, p.panel());
        ToolkitTheme.outlineRound(g, x, y, w, h, 5, p.border());
        g.fill(x + 8, y + 12, x + 13, y + 13, p.accent());
        label(g, font, "vs 30-day average", x + 17, y + 9, w / 2 - 9, p.muted(), .76f);
        label(g, font, source, x + 8, y + 18, w - 16, p.muted(), .59f);
        if (points.isEmpty()) {
            String hint = history.error().isEmpty()
                ? history.latest(today) == null ? "No price checks yet" : "Need 3 earlier checks"
                : history.error();
            label(g, font, hint, x + 8, y + 43, w - 16, p.text(), .84f);
        } else {
            var last = points.getLast();
            int color = last.average() < 0 ? p.error() : last.average() > 0 ? p.moneyText() : p.text();
            String latest = percent(last.average(), 1) + (last.day().equals(today) ? "" : " · " + DATE.format(last.day()));
            right(g, font, latest, x + w - 8, y + 7, w / 2 - 9, color, 1.04f);
            drawChart(g, font, points, today, x + 8, y + 29, w - 16, h - 94, p);
        }
        int legendY = y + h - 63;
        int cols = w >= 320 ? 4 : 2;
        int colW = (w - 16) / cols;
        for (int i = 0; i < 4; i++) {
            var series = SERIES[i];
            int lx = x + 8 + (i % cols) * colW, ly = legendY + (i / cols) * 9;
            g.fill(lx, ly + 3, lx + 5, ly + 4, series.ink(p));
            label(g, font, series.label, lx + 8, ly, colW - 8, p.muted(), .66f);
        }
        drawWeekdays(g, font, FishPriceHistory.weekdaySummary(history.comparisons(today, FishPriceHistory.WEEKDAY_DAYS)),
            x + 8, y + h - 42, w - 16, p);
    }

    private static void drawChart(GuiGraphicsExtractor g, Font f, List<FishPriceHistory.Comparison> points,
                                  LocalDate today, int x, int y, int w, int h, ToolkitPalette p) {
        double edge = scaleEdge(points);
        int left = x + 29, right = x + w - 3, top = y + 3, bottom = y + h - 11;
        for (int i = 0; i < 3; i++) {
            int yy = top + (bottom - top) * i / 2;
            g.fill(left, yy, right + 1, yy + 1, i == 1 ? p.track() : p.divider());
            label(g, f, percent(edge * (1 - i), 0), x, yy - 3, 26, p.muted(), .63f);
        }
        var start = today.minusDays(FishPriceHistory.CHART_DAYS - 1);
        label(g, f, DATE.format(start), left, bottom + 3, 43, p.muted(), .60f);
        right(g, f, DATE.format(today), right, bottom + 3, 43, p.muted(), .60f);
        for (var series : SERIES) {
            int ink = series.ink(p);
            boolean average = series == Series.AVERAGE;
            FishPriceHistory.Comparison previous = null;
            float priorX = 0, priorY = 0;
            for (var point : points) {
                float px = pointX(point.day(), start, left, right);
                float py = (float) (bottom - (series.value(point) + edge) / (2 * edge) * (bottom - top));
                if (previous != null) {
                    int color = missedDays(previous.day(), point.day()) ? dim(ink) : ink;
                    stroke(g, priorX, priorY, px, py, color, average ? 1.85f : 1f);
                }
                // Mark only observations, never a point on a skipped day.
                if (average || points.size() == 1 || point == points.getLast()) {
                    int size = average ? 3 : 2;
                    ToolkitTheme.circle(g, Math.round(px - size / 2f), Math.round(py - size / 2f), size, ink);
                }
                previous = point; priorX = px; priorY = py;
            }
        }
    }

    private static void drawWeekdays(GuiGraphicsExtractor g, Font f, List<FishPriceHistory.Weekday> days,
                                     int x, int y, int w, ToolkitPalette p) {
        g.fill(x, y, x + w, y + 1, p.divider());
        label(g, f, "Weekdays", x, y + 6, w / 2, p.text(), .76f);
        int best = FishPriceHistory.strongestWeekday(days);
        boolean ready = days.stream().allMatch(day -> day.checks() >= FishPriceHistory.MIN_WEEKDAY_CHECKS);
        if (best >= 0) right(g, f, DAYS[best] + " strongest so far", x + w, y + 6, w * 2 / 3, p.moneyText(), .67f);
        else right(g, f, ready ? "No clear leader" : "Building history", x + w, y + 6, w / 2, p.muted(), .67f);

        for (int i = 0; i < 7; i++) {
            int l = x + w * i / 7, r = x + w * (i + 1) / 7, center = (l + r) / 2, size = r - l - 2;
            var day = days.get(i);
            label(g, f, DAYS[i], center - (int) (width(f, DAYS[i]) * .62f / 2), y + 19, size, p.muted(), .62f);
            boolean enough = day.checks() >= FishPriceHistory.MIN_WEEKDAY_CHECKS;
            String value = enough ? percent(day.average(), 1) : "·";
            float scale = Math.min(.69f, size / (float) Math.max(1, width(f, value)));
            int color = enough && day.average() > 0 ? p.moneyText() : enough && day.average() < 0 ? p.error() : p.muted();
            label(g, f, value, center - Math.round(width(f, value) * scale / 2), y + 30, size, color, scale);
        }
    }

    static double scaleEdge(List<FishPriceHistory.Comparison> points) {
        double max = 0;
        for (var point : points) for (var s : SERIES) max = Math.max(max, Math.abs(s.value(point)));
        double wanted = Math.max(1, max * 1.05);
        double unit = Math.pow(10, Math.floor(Math.log10(wanted)));
        for (int step : new int[] {1, 2, 5, 10}) if (step * unit >= wanted) return step * unit;
        return wanted;
    }

    static float pointX(LocalDate day, LocalDate start, int left, int right) {
        return left + ChronoUnit.DAYS.between(start, day) * (right - left) / (float) (FishPriceHistory.CHART_DAYS - 1);
    }

    static boolean missedDays(LocalDate previous, LocalDate day) { return !previous.plusDays(1).equals(day); }

    private static int dim(int argb) { return (argb & 0x00ffffff) | (((argb >>> 24) * 43 / 100) << 24); }

    /** A rotated strip with tapered alpha edges, rather than a series of integer pixel steps. */
    private static void stroke(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int color, float weight) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.hypot(dx, dy);
        if (len <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x0, y0);
        g.pose().rotate((float) Math.atan2(dy, dx));
        g.pose().scale(len / TEXTURE, (weight + 1) / TEXTURE);
        g.blit(RenderPipelines.GUI_TEXTURED, STROKE, 0, -TEXTURE / 2, 0, 0,
            TEXTURE, TEXTURE, TEXTURE, TEXTURE, TEXTURE, TEXTURE, color);
        g.pose().popMatrix();
    }

    private static String percent(double number, int decimals) {
        if (Math.abs(number) < .05) return "0%";
        return String.format(Locale.ROOT, "%+." + decimals + "f%%", number);
    }

    private static int width(Font f, String text) { return f.width(ToolkitTheme.uiText(text)); }

    private static void right(GuiGraphicsExtractor g, Font f, String text, int x, int y, int w, int color, float scale) {
        float actual = Math.min(scale, (float) w / Math.max(1, width(f, text)));
        label(g, f, text, x - Math.round(width(f, text) * actual), y, w, color, actual);
    }

    private static void label(GuiGraphicsExtractor g, Font f, String text, int x, int y, int w, int color, float scale) {
        if (w < 7) return;
        ToolkitTheme.drawText(g, f, text, x, y, color, Math.min(scale, (float) w / Math.max(1, width(f, text))), false);
    }
}
