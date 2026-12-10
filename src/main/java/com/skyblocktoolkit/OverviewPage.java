package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class OverviewPage {
    private static final int CARD_HEIGHT = 91, GAP = 7, MAX_ROWS = 3;
    private static List<CurrentHaul.Entry> cachedHaulEntries;
    private static CurrentHaul.Contents cachedHaulTotals;
    private static final List<PinOption> DEFAULT_OPTIONS = List.of(
            new PinOption(OverviewPins.BANKS, "Gold shard banks", "Pin total shards and low balances."),
            new PinOption(OverviewPins.CHEFS, "Chef timers", "Pin upcoming and ready island chefs."),
            new PinOption(OverviewPins.HAUL, "Current Haul", "Pin a compact summary of your saved fish."));

    record PinOption(String id, String label, String description) {}
    record Row(String label, String value, boolean warning, boolean positive) {}
    private record Card(String kicker, String title, String value, String footer,
                        ItemStack icon, List<Row> rows, boolean warning, boolean positive) {}

    private OverviewPage() {}

    static List<PinOption> pinOptions() {
        var result = new ArrayList<>(DEFAULT_OPTIONS);
        for (var group : BankTracker.groups()) {
            String id = OverviewPins.GROUP_PREFIX + group.id;
            if (OverviewPins.valid(id)) {
                result.add(new PinOption(id, "Bank · " + group.name, "Pin this group without enabling its HUD."));
            }
        }
        return List.copyOf(result);
    }

    static boolean isPinned(ToolkitConfig cfg, String id) { return cfg.isOverviewPinned(id); }
    static void togglePin(ToolkitConfig cfg, String id) { cfg.toggleOverviewPin(id); }

    static int columns(int width) { return width >= 374 ? 3 : width >= 233 ? 2 : 1; }

    static int gridHeight(int count, int width) {
        if (count == 0) return 47;
        return Math.ceilDiv(count, columns(width)) * (CARD_HEIGHT + GAP) - GAP;
    }

    static int height(ToolkitConfig cfg, int width) {
        return gridHeight(pinned(cfg).size(), width);
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, ToolkitConfig cfg, int x, int y, int width) {
        if (width < 45) return;
        var colors = ToolkitTheme.palette();
        var pinned = pinned(cfg);
        if (pinned.isEmpty()) {
            ToolkitTheme.rounded(g, x, y, width, gridHeight(0, width), 5, colors.surface());
            text(g, mc.font, "Nothing pinned yet", x + 10, y + 9, width - 20, colors.text(), .9f);
            text(g, mc.font, "Choose Manage pins. Your HUD stays as it is.", x + 10, y + 25, width - 20, colors.muted(), .72f);
            return;
        }
        int columns = columns(width);
        int columnWidth = (width - (columns - 1) * GAP) / columns;
        long now = System.currentTimeMillis();
        for (int i = 0; i < pinned.size(); i++) {
            int col = i % columns;
            int edge = x + col * (columnWidth + GAP);
            int w = col + 1 == columns ? x + width - edge : columnWidth;
            var card = card(cfg, pinned.get(i), now);
            renderCard(g, mc.font, card, edge, y + i / columns * (CARD_HEIGHT + GAP), w, colors);
        }
    }

    private static List<PinOption> pinned(ToolkitConfig cfg) {
        return pinOptions().stream().filter(option -> isPinned(cfg, option.id())).toList();
    }

    private static Card card(ToolkitConfig cfg, PinOption pin, long now) {
        return switch (pin.id()) {
            case OverviewPins.BANKS -> bankCard(cfg, "Gold shard banks", BankTracker.STATE.banks(), "All tracked banks");
            case OverviewPins.CHEFS -> chefCard(cfg, now);
            case OverviewPins.HAUL -> haulCard(cfg);
            default -> {
                var group = BankTracker.groupById(pin.id().substring(OverviewPins.GROUP_PREFIX.length()));
                var banks = group == null ? List.<BankTrackerState.Bank>of()
                        : BankTracker.STATE.visible(group.islands, false, cfg.bankThreshold);
                yield bankCard(cfg, group == null ? pin.label() : group.name, banks, "Pinned bank group");
            }
        };
    }

    private static Card bankCard(ToolkitConfig cfg, String title, List<BankTrackerState.Bank> banks, String kicker) {
        long sum = banks.stream().mapToLong(BankTrackerState.Bank::balance).sum();
        int low = (int) banks.stream().filter(b -> BankTracker.STATE.isLow(b, cfg.bankThreshold)).count();
        var ordered = new ArrayList<>(banks);
        ordered.sort(Comparator.comparingInt(BankTrackerState.Bank::balance)
                .thenComparing(BankTrackerState.Bank::island, String.CASE_INSENSITIVE_ORDER));
        var rows = ordered.stream().limit(MAX_ROWS).map(b -> new Row(b.island(),
                Integer.toString(b.balance()) + "/" + b.capacity(), BankTracker.STATE.isLow(b, cfg.bankThreshold), false)).toList();
        String footer = banks.isEmpty() ? "No balances tracked yet"
                : count(banks.size(), "bank") + (low > 0 ? " · " + low + " low" : "");
        return new Card(kicker, title, CompactMoney.display(sum) + " shards", footer,
                ToolkitTheme.iconStack(Items.GOLD_NUGGET), rows, low > 0, false);
    }

    private static Card chefCard(ToolkitConfig cfg, long now) {
        var timers = cfg.chefTimerEnabled ? ChefTimerTracker.STATE.activeTimers(now)
                : List.<ChefTimerState.IslandTimer>of();
        int ready = (int) timers.stream().filter(t -> t.isReady(now)).count();
        var next = timers.stream().filter(t -> t.isRunning(now)).findFirst().orElse(null);
        var rows = timers.stream().limit(MAX_ROWS).map(t -> new Row(t.labelPrefix(),
                t.isReady(now) ? "Ready" : ChefTimerState.formatCountdown(t.remainingMs(now)), false, t.isReady(now))).toList();
        String value = ready > 0 ? ready + " ready" : next == null ? "No active timers"
                : "Next in " + ChefTimerState.formatCountdown(next.remainingMs(now));
        String footer = !cfg.chefTimerEnabled ? "Chef tracking is off"
                : timers.isEmpty() ? "Starts after an ingredient deposit"
                : count(timers.size(), "island");
        return new Card("Island production", "Chef timers", value, footer,
                ToolkitTheme.iconStack(Items.CLOCK), rows, false, ready > 0);
    }

    private static Card haulCard(ToolkitConfig cfg) {
        var haul = CurrentHaul.get();
        var entries = haul.entries();
        if (cachedHaulEntries != entries) {
            cachedHaulTotals = haul.totals();
            cachedHaulEntries = entries;
        }
        var totals = cachedHaulTotals;
        var sell = totals.value(cfg);
        // No player-shop comparison needed for this simplified payout summary.
        var estimate = CurrentHaul.estimateSell(sell, new CurrentHaul.Value(0, 0, 0), cfg);
        boolean boosted = cfg.haulSellBonusEnabled(CurrentHaul.SellBonus.BOOSTER);
        double total = boosted ? estimate.netBoostedGross() : estimate.gross();
        boolean priced = totals.fish() > 0 && (!sell.partial() || sell.igm() > 0);
        String value = priced ? (sell.partial() ? "~" : "") + CompactMoney.display(total) + " IGM"
                : totals.fish() == 0 && !sell.partial() ? "No saved fish" : "Unpriced";
        var rows = new ArrayList<Row>();
        if (totals.fish() > 0) rows.add(new Row("Fish tracked", CompactMoney.display(totals.fish()), false, false));
        if (priced) rows.add(new Row("Gross /sell", CompactMoney.display(estimate.gross()), false, false));
        if (sell.unknownBoxes() > 0) rows.add(new Row("Hidden shulkers", Long.toString(sell.unknownBoxes()), true, false));
        return new Card("Saved fish", "Current Haul", value,
                priced ? (boosted ? "Net /sell · 15 GC deducted" : "/sell · no paid booster") : count(entries.size(), "scan") + " saved",
                ToolkitTheme.iconStack(Items.ENDER_CHEST), List.copyOf(rows), priced && total < 0, priced && total > 0);
    }

    private static String count(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    private static void renderCard(GuiGraphicsExtractor g, Font f, Card c, int x, int y, int w, ToolkitPalette colors) {
        ToolkitTheme.rounded(g, x, y, w, CARD_HEIGHT, 5, colors.border());
        ToolkitTheme.rounded(g, x + 1, y + 1, w - 2, CARD_HEIGHT - 2, 4, colors.surface());
        ToolkitTheme.rounded(g, x + 7, y + 7, 17, 17, 4, colors.recessed());
        ToolkitTheme.drawItem(g, c.icon(), x + 9, y + 9, 13);
        text(g, f, c.kicker(), x + 29, y + 5, w - 36, colors.muted(), .65f);
        text(g, f, c.title(), x + 29, y + 14, w - 36, colors.text(), .88f);
        text(g, f, c.value(), x + 8, y + 29, w - 16, c.warning() ? colors.error() : c.positive() ? colors.moneyText() : colors.accent(), 1.03f);
        g.fill(x + 8, y + 44, x + w - 8, y + 45, colors.divider());
        for (int i = 0; i < c.rows().size(); i++) {
            var row = c.rows().get(i);
            int right = x + w - 8;
            float scale = .72f;
            int n = Math.min((w - 16) / 2, ToolkitTheme.uiWidth(f, row.value(), scale));
            int rowY = y + 49 + i * 10;
            text(g, f, row.label(), x + 8, rowY, w - n - 20, colors.text(), scale);
            text(g, f, row.value(), right - n, rowY, n, row.warning() ? colors.error() : row.positive() ? colors.moneyText() : colors.muted(), scale);
        }
        text(g, f, c.footer(), x + 8, y + 80, w - 16, colors.muted(), .68f);
    }

    private static void text(GuiGraphicsExtractor g, Font f, String value, int x, int y,
                             int maxWidth, int color, float scale) {
        if (maxWidth < 5 || value.isBlank()) return;
        if (ToolkitTheme.uiWidth(f, value, scale) > maxWidth) {
            String cut = value;
            while (!cut.isEmpty() && ToolkitTheme.uiWidth(f, cut + "…", scale) > maxWidth) {
                cut = cut.substring(0, cut.offsetByCodePoints(cut.length(), -1));
            }
            value = cut + "…";
        }
        ToolkitTheme.drawText(g, f, value, x, y, color, scale, false);
    }
}
