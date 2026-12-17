package com.skyblocktoolkit;

import com.moneybooster.BoosterStatsManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class OverviewPage {
    static final String SESSION = "session", EMPTY = "empty";
    private static final Identifier ISLAND = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/island.png");
    private static final int GAP = 7, ROW_HEIGHT = 12, SUMMARY_ROWS = 3;
    private static List<CurrentHaul.Entry> cachedHaulEntries;
    private static CurrentHaul.Contents cachedHaulTotals;
    private static final List<PinOption> DEFAULT_OPTIONS = List.of(
            new PinOption(OverviewPins.BANKS, "Gold shard banks", "Pin every tracked bank and its balance."),
            new PinOption(OverviewPins.CHEFS, "Chef timers", "Pin upcoming and ready island chefs."),
            new PinOption(OverviewPins.HAUL, "Current Haul", "Pin a compact summary of your saved fish."),
            new PinOption(OverviewPins.TREASURE, "Treasure chests", "Show the next spawn and recent discoveries."));

    record PinOption(String id, String label, String description) {}
    record Row(String label, String value, boolean warning, boolean positive, float fill) {
        Row(String label, String value, boolean warning, boolean positive) {
            this(label, value, warning, positive, -1);
        }
    }
    private record Card(String title, String value, String footer,
                        ItemStack icon, List<Row> rows, boolean warning, boolean positive) {}

    private static final float ROW_SCALE = .72f;

    record Tile(String id, String title, int left, int top, int width, int height) {
        int bottom() { return top + height; }
        int visibleTop(int scroll) { return Math.max(0, top - scroll); }
        int visibleHeight(int scroll, int viewport) {
            return Math.max(0, Math.min(viewport, bottom() - scroll) - visibleTop(scroll));
        }
    }

    private record Line(Component name, Component value, int width, int color, float fill) {}
    private record MeasuredCard(Card card, int accent, int meterWidth, int columnWidth, List<Line> lines) {}

    static int valueWidth(Font font, String value) {
        return (int) Math.ceil(font.width(ToolkitTheme.uiText(value)) * ROW_SCALE);
    }

    private final List<MeasuredCard> cards = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private final boolean compact;
    private final int height;
    private final float treasureProgress;
    private final boolean bannerVisible;
    private final String headline, subtitle, bannerTitle, bannerTarget;
    private final List<OverviewGrid.Cell> cells;

    OverviewPage(ToolkitConfig cfg, Font font, ToolkitLayout layout, long now) {
        this(cfg, font, layout, now, cfg.overviewGrid);
    }

    OverviewPage(ToolkitConfig cfg, Font font, ToolkitLayout layout, long now, OverviewGrid preferences) {
        compact = layout.compact();
        int width = layout.bodyWidth();
        int step = step(compact);
        var data = new java.util.LinkedHashMap<String, Card>();
        var heights = new java.util.LinkedHashMap<String, Integer>();
        for (var pin : pinOptions()) {
            if (!isPinned(cfg, pin.id())) continue;
            var card = card(cfg, pin, now);
            data.put(pin.id(), card);
            heights.put(pin.id(), 2 + Math.ceilDiv(Math.max(0, card.rows().size() - SUMMARY_ROWS), 4));
        }
        cells = preferences.layout(heights);
        bannerVisible = preferences.banner() != OverviewGrid.Banner.HIDDEN;
        int banner = compact ? 50 : Math.clamp(layout.viewport() - 4 * step, 68, 102);
        int start = bannerVisible ? banner + GAP : 0;
        var alerts = new java.util.LinkedHashMap<String, String>();
        var treasure = data.get(OverviewPins.TREASURE);
        if (treasure != null && treasure.positive()) alerts.put(OverviewPins.TREASURE,
                treasure.rows().isEmpty() ? "Chests spawned" : treasure.value());
        var chefs = data.get(OverviewPins.CHEFS);
        if (chefs != null && chefs.positive()) {
            int ready = (int) chefs.rows().stream().filter(Row::positive).count();
            alerts.put(OverviewPins.CHEFS, count(ready, "chef") + " ready");
        }
        var banks = data.get(OverviewPins.BANKS);
        if (banks != null && banks.warning()) {
            long low = banks.rows().stream().filter(Row::warning).count();
            alerts.put(OverviewPins.BANKS, low + (low == 1 ? " low bank" : " low banks"));
        }
        String total = BoosterStatsManager.formatMoney(BoosterStatsManager.getSessionTotalEarned());
        boolean activity = preferences.banner() == OverviewGrid.Banner.ACTIVITY && !alerts.isEmpty();
        bannerTitle = activity ? "Island activity" : "Session earnings";
        bannerTarget = activity ? alerts.keySet().iterator().next() : SESSION;
        headline = activity ? alerts.remove(bannerTarget) : total;
        subtitle = alerts.isEmpty() ? (activity ? total + " earned this session" : "View booster history")
                : String.join("  ·  ", alerts.values());
        if (bannerVisible) tiles.add(new Tile(SESSION, bannerTitle, 0, 0, width, banner));

        int bottom = start;
        if (cells.isEmpty()) {
            tiles.add(new Tile(EMPTY, "Choose pins", 0, start, width, 47));
            bottom += 47;
        }
        int colStep = (width + GAP) / 2;
        boolean narrow = columns(width) == 1;
        for (var cell : cells) {
            var c = data.get(cell.id());
            int left = narrow ? 0 : cell.x() * colStep;
            int top = narrow ? bottom : start + cell.y() * step;
            int w = narrow || cell.x() + cell.w() == 2 ? width - left : colStep - GAP;
            int h = cell.h() * step - GAP;
            tiles.add(new Tile(cell.id(), c.title(), left, top, w, h));
            int detailWidth = cell.h() == 1 && cell.w() == 2 ? w / 2 - 9 : w;
            cards.add(measure(font, c, cell.id(), detailWidth, ToolkitTheme.palette()));
            bottom = Math.max(bottom, top + h + (narrow ? GAP : 0));
        }
        height = bottom;
        treasureProgress = cycleProgress(TreasureChestTracker.STATE, now);
    }

    List<OverviewGrid.Cell> cells() { return cells; }
    String bannerTarget() { return bannerTarget; }

    static float cycleProgress(TreasureChestState state, long now) {
        if (!state.isSynced() || state.isSpawned() || now >= state.deadline()) return -1;
        return Math.clamp(1f - (state.deadline() - now) / (float) TreasureChestState.PERIOD, 0f, 1f);
    }

    int height() { return height; }
    int size() { return tiles.size(); }
    Tile tile(int index) { return tiles.get(index); }
    boolean sameLayout(OverviewPage other) { return tiles.equals(other.tiles); }

    private static MeasuredCard measure(Font f, Card card, String id, int width, ToolkitPalette p) {
        int accent = switch (id) {
            case OverviewPins.CHEFS -> p.moneyText();
            case OverviewPins.HAUL -> p.water();
            case OverviewPins.TREASURE -> p.xpText();
            default -> p.gold();
        };
        int widest = card.rows().stream().mapToInt(row -> valueWidth(f, row.value())).max().orElse(0);
        int column = Math.min((width - 24) / 2, widest);
        int space = width - column - 29;
        int meter = space >= 65 ? Math.min(46, space / 3) : 0;
        var lines = new ArrayList<Line>(card.rows().size());
        for (var row : card.rows()) {
            int labelWidth = space - (row.fill() >= 0 && meter > 0 ? meter + 5 : 0);
            var name = fit(f, row.label(), labelWidth);
            var value = fit(f, row.value(), column);
            int color = row.warning() ? p.error() : row.positive() ? p.moneyText() : p.text();
            lines.add(new Line(name, value, (int) Math.ceil(f.width(value) * ROW_SCALE), color, row.fill()));
        }
        return new MeasuredCard(card, accent, meter, column, lines);
    }

    private static Component fit(Font font, String text, int width) {
        return fit(font, text, width, ROW_SCALE);
    }

    private static Component fit(Font font, String text, int width, float scale) {
        var styled = ToolkitTheme.uiText(text);
        String clipped = ToolkitTheme.ellipsize(font, styled, width, scale);
        return clipped.equals(text) ? styled : ToolkitTheme.uiText(clipped);
    }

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

    static int step(boolean compact) { return compact ? 39 : 53; }

    static int columns(int width) { return width >= 233 ? 2 : 1; }

    private static Card card(ToolkitConfig cfg, PinOption pin, long now) {
        return switch (pin.id()) {
            case OverviewPins.BANKS -> bankCard(cfg, "Gold shard banks", BankTracker.STATE.banks());
            case OverviewPins.CHEFS -> chefCard(cfg, now);
            case OverviewPins.HAUL -> haulCard(cfg);
            case OverviewPins.TREASURE -> treasureCard(cfg, now);
            default -> {
                var group = BankTracker.groupById(pin.id().substring(OverviewPins.GROUP_PREFIX.length()));
                var banks = group == null ? List.<BankTrackerState.Bank>of()
                        : BankTracker.STATE.visible(group.islands, false, cfg.bankThreshold);
                yield bankCard(cfg, group == null ? pin.label() : group.name, banks);
            }
        };
    }

    private static Card bankCard(ToolkitConfig cfg, String title, List<BankTrackerState.Bank> banks) {
        long sum = banks.stream().mapToLong(BankTrackerState.Bank::balance).sum();
        int low = (int) banks.stream().filter(b -> BankTracker.STATE.isLow(b, cfg.bankThreshold)).count();
        var rows = bankRows(banks, cfg.bankThreshold);
        String footer = banks.isEmpty() ? "Updates from island bank chat"
                : count(banks.size(), "bank") + (low > 0 ? " · " + low + " low" : "");
        return new Card(title, banks.isEmpty() ? "No balances" : CompactMoney.display(sum) + " shards", footer,
                ToolkitTheme.iconStack(Items.GOLD_NUGGET), rows, low > 0, false);
    }

    static List<Row> bankRows(List<BankTrackerState.Bank> banks, int threshold) {
        // Keep the familiar low-balance-first order, but make every tracked bank reachable.
        return banks.stream().sorted(Comparator.comparingInt(BankTrackerState.Bank::balance)
                        .thenComparing(BankTrackerState.Bank::island, String.CASE_INSENSITIVE_ORDER))
                .map(b -> new Row(b.island(), b.balance() + "/" + b.capacity(), b.balance() < threshold, false,
                        b.capacity() > 0 ? Math.clamp((float) b.balance() / b.capacity(), 0f, 1f) : -1f)).toList();
    }

    private static Card chefCard(ToolkitConfig cfg, long now) {
        var timers = cfg.chefTimerEnabled ? ChefTimerTracker.STATE.activeTimers(now)
                : List.<ChefTimerState.IslandTimer>of();
        int ready = (int) timers.stream().filter(t -> t.isReady(now)).count();
        var next = timers.stream().filter(t -> t.isRunning(now)).findFirst().orElse(null);
        var rows = timers.stream().map(t -> new Row(t.labelPrefix(),
                t.isReady(now) ? "Ready" : ChefTimerState.formatCountdown(t.remainingMs(now)), false, t.isReady(now),
                t.isReady(now) ? 1f : 1f - t.progress(now))).toList();
        String value = ready > 0 ? ready + " ready" : next == null ? "No active timers"
                : "Next in " + ChefTimerState.formatCountdown(next.remainingMs(now));
        String footer = !cfg.chefTimerEnabled ? "Chef tracking is off"
                : timers.isEmpty() ? "Starts after an ingredient deposit"
                : count(timers.size(), "island");
        return new Card("Chef timers", value, footer,
                ToolkitTheme.iconStack(Items.CAKE), rows, false, ready > 0);
    }

    record TreasureSummary(String value, String footer, boolean spawned, List<Row> rows) {}

    private static Card treasureCard(ToolkitConfig cfg, long now) {
        // Overview keeps outstanding discoveries for the spawn cycle, independent of the short HUD timeout.
        var summary = treasureSummary(TreasureChestTracker.STATE, now, (int) (TreasureChestState.PERIOD / 1000),
                cfg.treasureInferOpens, cfg.treasureAutoSync && BackgroundTreasureMenu.isSyncingOrPending());
        return new Card("Treasure chests", summary.value(), summary.footer(),
                ToolkitTheme.iconStack(Items.CHEST), summary.rows(), false, !summary.rows().isEmpty() || (summary.spawned() && summary.value().equals("Spawned")));
    }

    static TreasureSummary treasureSummary(TreasureChestState state, long now, int seconds, boolean infer, boolean syncing) {
        boolean spawned = state.isSpawned();
        String timer = !state.isSynced() ? (syncing ? "Syncing…" : "Not synced")
                : spawned ? "Spawned" : state.timer(now).substring("Treasure · ".length()).replace(" estimated", "");
        String footer = !state.isSynced() && !syncing ? "Open /treasurechest to sync"
                : state.isEstimated() ? "Estimated next spawn"
                : spawned ? "No recent discoveries" : "Until next spawn";
        var discoveries = state.discoveries(now, seconds, infer);
        var rows = discoveries.stream().filter(chest -> chest.mostLeft() > 0).map(chest -> {
            int min = chest.fewestLeft(), max = chest.mostLeft();
            int capacity = chest.rarity().capacity;
            String remaining = min == capacity ? "Unopened" : min == max ? min + "/" + capacity + " left" : min + "–" + max + " left";
            return new Row(chest.rarity().label + " · " + chest.location(), remaining, false, min > 0);
        }).toList();
        if (!rows.isEmpty()) {
            footer = spawned || !state.isSynced() ? "Opens remaining by location" : "Next spawn " + timer;
            timer = count(rows.size(), "chest") + " found";
        } else if (!discoveries.isEmpty()) {
            footer = "All tracked chests opened";
            if (spawned) timer = "Cleared";
        }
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
        var players = totals.playerShops(cfg, FishMarketPrices.INSTANCE.state());
        var estimate = CurrentHaul.estimateSell(sell, players, cfg);
        boolean boosted = cfg.haulSellBonusEnabled(CurrentHaul.SellBonus.BOOSTER);
        double total = boosted ? estimate.netBoostedGross() : estimate.gross();
        boolean priced = totals.fish() > 0 && (!sell.partial() || sell.igm() > 0);
        String value = priced ? (sell.partial() ? "~" : "") + CompactMoney.display(total) + " IGM"
                : totals.fish() == 0 && !sell.partial() ? "No saved fish" : "Unpriced";
        var rows = new ArrayList<Row>();
        if (totals.fish() > 0) {
            rows.add(new Row("Fish tracked", CompactMoney.display(totals.fish()), false, false));
            String shops = players.unpricedFish() == totals.fish() ? "Unpriced"
                    : (players.partial() ? "~" : "") + CompactMoney.display(players.igm()) + " IGM";
            rows.add(new Row("Player shops", shops, false, !estimate.pricesMissing() && players.igm() > total));
            if (!estimate.pricesMissing() && sell.unknownBoxes() == 0) {
                double difference = players.igm() - total;
                String best = difference > 0 ? "Shops pay more" : difference < 0 ? "/sell pays more" : "Equal offers";
                rows.add(new Row(best, CompactMoney.display(Math.abs(difference)) + " IGM", false, difference != 0));
            }
        }
        if (sell.unknownBoxes() > 0) rows.add(new Row("Hidden shulkers", Long.toString(sell.unknownBoxes()), true, false));
        return new Card("Current Haul", value,
                priced ? (boosted ? "Net /sell · 15 GC deducted" : "/sell · no paid booster") : count(entries.size(), "scan") + " saved",
                ToolkitTheme.iconStack(Items.TROPICAL_FISH), List.copyOf(rows), priced && total < 0, priced && total > 0);
    }

    private static String count(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    void render(GuiGraphicsExtractor g, Font f, int index, int originX, int originY, int clipTop, int clipBottom, boolean hot) {
        Tile tile = tile(index);
        int x = originX + tile.left(), y = originY + tile.top(), w = tile.width(), h = tile.height();
        var p = ToolkitTheme.palette();
        if (tile.id().equals(SESSION)) {
            renderBanner(g, f, x, y, w, h, p, hot);
            return;
        }
        if (tile.id().equals(EMPTY)) {
            ToolkitTheme.fillRound(g, x, y, w, h, 6, hot ? p.hover() : p.surface());
            ToolkitTheme.boldLabel(g, f, "Pin your first tracker", x + 12, y + 10, w - 24, p.text(), .94f);
            text(g, f, "Choose what appears here. Your HUD stays the same.", x + 12, y + 27, w - 24, p.muted(), .75f);
            return;
        }
        int cardIndex = index - (bannerVisible ? 1 : 0);
        var cell = cells.get(cardIndex);
        MeasuredCard measured = cards.get(cardIndex);
        var c = measured.card();
        int accent = measured.accent();
        boolean minimal = cell.look() == OverviewGrid.Look.MINIMAL;
        boolean tinted = cell.look() == OverviewGrid.Look.TINTED;
        ToolkitTheme.fillRound(g, x, y, w, h, 6, hot ? p.hover() : minimal ? p.recessed() : p.surface());
        if (tinted) {
            ToolkitTheme.fillRound(g, x, y, w, h, 6, (accent & 0xFFFFFF) | 0x16000000);
            ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.divider());
        }
        boolean small = compact || cell.h() == 1;
        int badge = small ? 21 : 28;
        int inset = small ? 8 : 12;
        boolean inline = cell.h() == 1 && cell.w() == 2 && !measured.lines().isEmpty();
        int tx = x + inset + (minimal ? 2 : badge + 7), space = x + (inline ? w / 2 : w) - tx - 16;
        int valueColor = c.warning() ? p.error() : c.positive() ? p.moneyText() : p.text();
        if (!minimal) {
            ToolkitTheme.fillRound(g, x + inset, y + inset, badge, badge, 4, (accent & 0xFFFFFF) | 0x21000000);
            ToolkitTheme.drawItem(g, c.icon(), x + inset + 3, y + inset + 3, badge - 6);
        }
        ToolkitTheme.boldLabel(g, f, c.title(), tx, y + inset, space, accent, small ? .75f : .88f);
        ToolkitTheme.boldLabel(g, f, c.value(), tx, y + inset + (small ? 10 : 14), space,
                valueColor, small ? .94f : 1.22f);
        chevron(g, x + w - inset - 2, y + inset + badge / 2, hot ? p.accent() : p.muted());

        if (cell.h() == 1) {
            if (inline) {
                int count = Math.min(3, measured.lines().size());
                int pitch = compact ? 9 : ROW_HEIGHT;
                g.fill(x + w / 2, y + 5, x + w / 2 + 1, y + h - 5, p.divider());
                drawRows(g, f, measured, x + w / 2 + inset, x + w - inset - 8, y + (h - count * pitch) / 2 + 1,
                        pitch, count, clipTop, clipBottom);
            }
            if (!compact) text(g, f, c.footer(), x + inset, y + 32, (inline ? w / 2 : w) - inset * 2, p.muted(), .69f);
            return;
        }
        int top = y + (compact ? 31 : 45);
        g.fill(x + inset, top, x + w - inset, top + 1, p.divider());
        if (measured.lines().isEmpty() && !(tile.id().equals(OverviewPins.TREASURE) && treasureProgress >= 0)) {
            String hint = switch (tile.id()) {
                case OverviewPins.CHEFS -> "Configure chef alerts";
                case OverviewPins.TREASURE -> "Set up treasure tracking";
                case OverviewPins.HAUL -> {
                    var key = ToolkitMod.earningsDetailsKey;
                    yield key.isUnbound() ? "Set a chest scan key" : "Hold " + key.getTranslatedKeyMessage().getString() + " in a container";
                }
                default -> "Manage banks and alerts";
            };
            text(g, f, hint, x + inset, top + (compact ? 8 : 13), w - inset * 2, accent, .79f);
        } else if (measured.lines().isEmpty()) {
            int meterY = top + (compact ? 9 : 13);
            ToolkitTheme.progressBar(g, x + inset, meterY, w - inset * 2, 4, 2, treasureProgress, p.track(), accent);
            int pct = (int) (treasureProgress * 100);
            text(g, f, "2h cycle", x + inset, meterY + 8, w - inset * 2 - 28, p.muted(), .7f);
            text(g, f, pct + "%", x + w - inset - 18, meterY + 8, 21, accent, .7f);
        }
        int footerY = y + h - (compact ? 11 : 14);
        int rowStart = top + (compact ? 3 : 6);
        int pitch = compact ? 9 : ROW_HEIGHT;
        int limit = Math.min(measured.lines().size(), (footerY - rowStart) / pitch);
        if (cell.h() > 2 && limit > 0) {
            pitch = Math.min(pitch + 8, (footerY - rowStart) / limit);
            rowStart += (footerY - rowStart - limit * pitch) / 2 + 3;
        }
        drawRows(g, f, measured, x + inset, x + w - inset, rowStart, pitch, limit, clipTop, clipBottom);
        String footer = limit == measured.lines().size() ? c.footer() : "+" + (measured.lines().size() - limit) + " more · hover for details";
        text(g, f, footer, x + inset, footerY, w - inset * 2, c.warning() ? p.error() : p.muted(), .69f);
    }

    private static void drawRows(GuiGraphicsExtractor g, Font f, MeasuredCard measured, int left, int right,
                                 int rowStart, int pitch, int limit, int clipTop, int clipBottom) {
        var p = ToolkitTheme.palette();
        for (int i = 0; i < limit; i++) {
            int rowY = rowStart + i * pitch;
            if (rowY + 9 <= clipTop || rowY >= clipBottom) continue;
            var line = measured.lines().get(i);
            if (line.fill() >= 0 && measured.meterWidth() > 0) {
                int barX = right - measured.columnWidth() - 5 - measured.meterWidth();
                ToolkitTheme.progressBar(g, barX, rowY + 2, measured.meterWidth(), 3, 1, line.fill(),
                        p.track(), line.color() == p.error() ? p.error() : measured.accent());
            }
            ToolkitTheme.drawStyled(g, f, line.name(), left, rowY, p.muted(), ROW_SCALE, false);
            ToolkitTheme.drawStyled(g, f, line.value(), right - line.width(), rowY, line.color(), ROW_SCALE, false);
        }
    }

    private void renderBanner(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, ToolkitPalette p, boolean hot) {
        int imageWidth = Math.min(w, h * 3);
        int start = x + w - imageWidth;
        int sky = p.islandSky();
        ToolkitTheme.fillRound(g, x, y, w, h, 6, sky);
        // Keep the island's aspect ratio. Fade the sky into the numbers on the left.
        g.blit(ISLAND, start, y, x + w, y + h, 0f, 1f, 0f, 1f);
        g.pose().pushMatrix();
        g.pose().translate(start, y + h);
        g.pose().rotate((float) (-Math.PI / 2));
        g.fillGradient(0, 0, h, imageWidth / 2, sky, sky & 0xFFFFFF);
        g.pose().popMatrix();
        for (int i = 0; i < 4; i++) {
            int cut = i == 0 ? 5 : 4 - i;
            g.fill(x + w - cut, y + i, x + w, y + i + 1, p.panel());
            g.fill(x + w - cut, y + h - i - 1, x + w, y + h - i, p.panel());
        }
        if (hot) ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.accent());
        int left = x + (compact ? 10 : 15);
        int space = Math.max(12, start + imageWidth * 2 / 5 - left);
        int middle = y + h / 2;
        int header = middle - (compact ? 18 : 26);
        ToolkitTheme.drawItem(g, ToolkitTheme.iconStack(bannerTarget.equals(SESSION) ? Items.EMERALD : Items.COMPASS),
                left, header - 1, compact ? 9 : 12);
        ToolkitTheme.boldLabel(g, f, bannerTitle, left + (compact ? 12 : 16), header, space - 18,
                p.islandMuted(), compact ? .75f : .9f);
        float size = Math.min(compact ? 1.32f : 2.05f, space / (float) Math.max(1, f.width(ToolkitTheme.uiBoldText(headline))));
        ToolkitTheme.boldLabel(g, f, headline, left, middle - (compact ? 8 : 10), space, p.islandText(), size);
        text(g, f, subtitle, left, middle + (compact ? 9 : 16), space, p.islandHighlight(), compact ? .76f : .86f);
    }

    String details(int index) {
        var tile = tile(index);
        if (tile.id().equals(SESSION)) return switch (bannerTarget) {
            case OverviewPins.CHEFS -> "Open chef timer";
            case OverviewPins.TREASURE -> "Open treasure settings";
            case OverviewPins.BANKS -> "Open bank tracker";
            default -> "Open booster history";
        };
        if (tile.id().equals(EMPTY)) return null;
        int i = index - (bannerVisible ? 1 : 0);
        var rows = cards.get(i).card().rows();
        if (rows.isEmpty() || (cells.get(i).h() > 1 && rows.size() <= 3)) return null;
        var lines = new StringBuilder(tile.title());
        for (var row : rows) lines.append("\n").append(row.label()).append("   ").append(row.value());
        return lines.toString();
    }

    private static void chevron(GuiGraphicsExtractor g, int x, int y, int color) {
        ToolkitTheme.line(g, x, y - 2, x + 2, y, color);
        ToolkitTheme.line(g, x + 2, y, x, y + 2, color);
    }

    private static void text(GuiGraphicsExtractor g, Font f, String value, int x, int y,
                             int maxWidth, int color, float scale) {
        if (maxWidth < 5 || value.isBlank()) return;
        ToolkitTheme.drawStyled(g, f, fit(f, value, maxWidth, scale), x, y, color, scale, false);
    }
}
