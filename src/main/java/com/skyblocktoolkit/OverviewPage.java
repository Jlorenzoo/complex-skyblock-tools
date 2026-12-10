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
    private static final int CARD_HEIGHT = 91, GAP = 7, ROW_HEIGHT = 10, SUMMARY_ROWS = 3;
    private static List<CurrentHaul.Entry> cachedHaulEntries;
    private static CurrentHaul.Contents cachedHaulTotals;
    private static final List<PinOption> DEFAULT_OPTIONS = List.of(
            new PinOption(OverviewPins.BANKS, "Gold shard banks", "Pin every tracked bank and its balance."),
            new PinOption(OverviewPins.CHEFS, "Chef timers", "Pin upcoming and ready island chefs."),
            new PinOption(OverviewPins.HAUL, "Current Haul", "Pin a compact summary of your saved fish."),
            new PinOption(OverviewPins.TREASURE, "Treasure chests", "Show the next spawn and recent discoveries."));

    record PinOption(String id, String label, String description) {}
    record Row(String label, String value, boolean warning, boolean positive) {}
    private record Card(String kicker, String title, String value, String footer,
                        ItemStack icon, List<Row> rows, boolean warning, boolean positive) {
        int height() { return cardHeight(rows.size()); }
    }
    record Grid(List<Integer> topOffsets, int height) {}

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

    static int columns(int width) { return width >= 233 ? 2 : 1; }

    static int cardHeight(int rows) { return CARD_HEIGHT + Math.max(0, rows - SUMMARY_ROWS) * ROW_HEIGHT; }

    /** Put each succeeding row below the tallest card in the previous one. */
    static Grid grid(List<Integer> heights, int width) {
        if (heights.isEmpty()) return new Grid(List.of(), 47);
        int columns = columns(width), y = 0;
        var topOffsets = new ArrayList<Integer>(heights.size());
        for (int i = 0; i < heights.size(); i += columns) {
            int rowHeight = 0;
            for (int c = i; c < Math.min(heights.size(), i + columns); c++) {
                topOffsets.add(y);
                rowHeight = Math.max(rowHeight, heights.get(c));
            }
            y += rowHeight + GAP;
        }
        return new Grid(List.copyOf(topOffsets), y - GAP);
    }

    private static List<Card> cards(ToolkitConfig cfg) {
        long now = System.currentTimeMillis();
        return pinned(cfg).stream().map(pin -> card(cfg, pin, now)).toList();
    }

    private static Grid cardGrid(List<Card> cards, int width) {
        return grid(cards.stream().map(Card::height).toList(), width);
    }

    static int height(ToolkitConfig cfg, int width) {
        return cardGrid(cards(cfg), width).height();
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, ToolkitConfig cfg, int x, int y, int width, int clipTop, int clipBottom) {
        if (width < 45) return;
        var colors = ToolkitTheme.palette();
        var cards = cards(cfg);
        var grid = cardGrid(cards, width);
        if (cards.isEmpty()) {
            ToolkitTheme.rounded(g, x, y, width, grid.height(), 5, colors.surface());
            text(g, mc.font, "Nothing pinned yet", x + 10, y + 9, width - 20, colors.text(), .9f);
            text(g, mc.font, "Choose Manage pins. Your HUD stays as it is.", x + 10, y + 25, width - 20, colors.muted(), .72f);
            return;
        }
        int columns = columns(width);
        int columnWidth = (width - (columns - 1) * GAP) / columns;
        for (int i = 0; i < cards.size(); i++) {
            var card = cards.get(i);
            int top = y + grid.topOffsets().get(i);
            if (top >= clipBottom || top + card.height() <= clipTop) continue;
            int col = i % columns;
            int edge = x + col * (columnWidth + GAP);
            int w = col + 1 == columns ? x + width - edge : columnWidth;
            renderCard(g, mc.font, card, edge, top, w, colors, clipTop, clipBottom);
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
            case OverviewPins.TREASURE -> treasureCard(cfg, now);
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
        var rows = bankRows(banks, cfg.bankThreshold);
        String footer = banks.isEmpty() ? "No balances tracked yet"
                : count(banks.size(), "bank") + (low > 0 ? " · " + low + " low" : "");
        return new Card(kicker, title, CompactMoney.display(sum) + " shards", footer,
                ToolkitTheme.iconStack(Items.GOLD_NUGGET), rows, low > 0, false);
    }

    static List<Row> bankRows(List<BankTrackerState.Bank> banks, int threshold) {
        // Keep the familiar low-balance-first order, but make every tracked bank reachable.
        return banks.stream().sorted(Comparator.comparingInt(BankTrackerState.Bank::balance)
                        .thenComparing(BankTrackerState.Bank::island, String.CASE_INSENSITIVE_ORDER))
                .map(b -> new Row(b.island(), b.balance() + "/" + b.capacity(), b.balance() < threshold, false)).toList();
    }

    private static Card chefCard(ToolkitConfig cfg, long now) {
        var timers = cfg.chefTimerEnabled ? ChefTimerTracker.STATE.activeTimers(now)
                : List.<ChefTimerState.IslandTimer>of();
        int ready = (int) timers.stream().filter(t -> t.isReady(now)).count();
        var next = timers.stream().filter(t -> t.isRunning(now)).findFirst().orElse(null);
        var rows = timers.stream().limit(SUMMARY_ROWS).map(t -> new Row(t.labelPrefix(),
                t.isReady(now) ? "Ready" : ChefTimerState.formatCountdown(t.remainingMs(now)), false, t.isReady(now))).toList();
        String value = ready > 0 ? ready + " ready" : next == null ? "No active timers"
                : "Next in " + ChefTimerState.formatCountdown(next.remainingMs(now));
        String footer = !cfg.chefTimerEnabled ? "Chef tracking is off"
                : timers.isEmpty() ? "Starts after an ingredient deposit"
                : count(timers.size(), "island");
        return new Card("Island production", "Chef timers", value, footer,
                ToolkitTheme.iconStack(Items.CLOCK), rows, false, ready > 0);
    }

    record TreasureSummary(String value, String footer, boolean spawned, List<Row> rows) {}

    static int treasureCardHeight(ToolkitConfig cfg, long now) {
        return cfg.isOverviewPinned(OverviewPins.TREASURE)
                ? cardHeight(TreasureChestTracker.STATE.discoveryCount(now, cfg.treasureDetailsSeconds)) : 0;
    }

    private static Card treasureCard(ToolkitConfig cfg, long now) {
        var summary = treasureSummary(TreasureChestTracker.STATE, now, cfg.treasureDetailsSeconds,
                cfg.treasureInferOpens, cfg.treasureAutoSync && BackgroundTreasureMenu.isSyncingOrPending());
        return new Card("Pharaoh’s Tomb & Realm", "Treasure chests", summary.value(), summary.footer(),
                ToolkitTheme.iconStack(Items.CHEST), summary.rows(), false, summary.spawned());
    }

    static TreasureSummary treasureSummary(TreasureChestState state, long now, int seconds, boolean infer, boolean syncing) {
        boolean spawned = state.isSpawned();
        String timer = !state.isSynced() ? (syncing ? "Syncing…" : "Not synced")
                : spawned ? "Spawned" : state.timer(now).substring("Treasure · ".length()).replace(" estimated", "");
        String footer = !state.isSynced() && !syncing ? "Open /treasurechest to sync"
                : state.isEstimated() ? "Estimated next spawn"
                : spawned ? "No recent discoveries" : "Until next spawn";
        var rows = state.discoveries(now, seconds, infer).stream().map(chest -> {
            int min = chest.fewestLeft(), max = chest.mostLeft();
            String remaining = min == max ? (min == 0 ? "Opened" : min + " left") : min + "–" + max + " left";
            return new Row(chest.rarity().label + " · " + chest.location(), remaining, false, min > 0);
        }).toList();
        if (spawned && !rows.isEmpty()) footer = rows.size() + (rows.size() == 1 ? " recent discovery" : " recent discoveries");
        return new TreasureSummary(timer, footer, spawned, rows);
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

    private static void renderCard(GuiGraphicsExtractor g, Font f, Card c, int x, int y, int w, ToolkitPalette colors, int clipTop, int clipBottom) {
        int height = c.height();
        ToolkitTheme.rounded(g, x, y, w, height, 5, colors.border());
        ToolkitTheme.rounded(g, x + 1, y + 1, w - 2, height - 2, 4, colors.surface());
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
            int rowY = y + 49 + i * ROW_HEIGHT;
            if (rowY + ROW_HEIGHT <= clipTop || rowY >= clipBottom) continue;
            text(g, f, row.label(), x + 8, rowY, w - n - 20, colors.text(), scale);
            text(g, f, row.value(), right - n, rowY, n, row.warning() ? colors.error() : row.positive() ? colors.moneyText() : colors.muted(), scale);
        }
        text(g, f, c.footer(), x + 8, y + height - 11, w - 16, colors.muted(), .68f);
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
