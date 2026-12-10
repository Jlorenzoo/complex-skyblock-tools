package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Lists ranked offers from the shared Fish Market. */
final class PlayerWarpOffersScreen extends Screen {
    private static final String[] FIELD_LABELS = { "Warp name (/pw)", "Buyer (/bal)", "Per stack (IGM)", "Per shulker (IGM)" };
    private static final String[] PLACEHOLDERS = { "FishMarket", "Player name", "e.g. 460k", "e.g. 12.42m" };
    private static final int SHULKER = PriceSettings.ItemUnit.SHULKER.count;
    private static final int STACK = PriceSettings.ItemUnit.STACK.count;
    private static final int ROW_HEIGHT = 24;
    private final Screen parent;
    private final PlayerWarpOffers service;
    private final PwarpObservations observations;
    private List<PwarpObservations.Seen> remoteObserved = List.of();
    private CompletableFuture<List<PwarpObservations.Seen>> pendingObserved;
    private List<List<Listing>> listings = List.of();
    private boolean observedUnavailable;
    private long noticeUntil;
    private String notice = "";
    private int firstRow, expanded = -1;
    private int marketRows;

    private record MarketRow(int fish, Listing offer, String rank) {}

    private record Listing(int manualIndex, PlayerWarpOffers.Offer manual, MarketOfferBook.Quote quote) {
        PwarpObservations.Seen observed() { return quote == null ? null : quote.location(); }
        double equivalent() {
            if (quote != null) return quote.equivalent();
            return Math.max(PlayerWarpOffers.igm(manual.box()), PlayerWarpOffers.igm(manual.stack()) * (SHULKER / STACK));
        }

        boolean selling() { return quote != null && observed().side().equals("SELL"); }

        boolean canEstimate() {
            return !selling() && (quote == null || ObservedPwarpScreen.hasIsland(observed()) || !warpCommand().isBlank());
        }

        String warpCommand() {
            if (quote != null && !observed().warpCommand().isBlank()) return observed().warpCommand();
            return manual == null || manual.warp().isBlank() ? "" : "/pw " + manual.warp();
        }

        String balanceCommand() {
            String owner = quote == null ? manual.buyer() : observed().owner();
            return owner.isBlank() ? "" : "/bal " + owner;
        }
    }
    private final EditBox[] fields = new EditBox[4];
    private PlayerWarpOffers.Snapshot snapshot;
    private PlayerWarpOffers.Offer original;
    private CompletableFuture<PlayerWarpOffers.Result> pending;
    private boolean saving, editing, refreshRequired, error;
    private String status = "Loading shared offers…";
    private int fish, editIndex = -1;
    private long nextRead = Long.MAX_VALUE;
    private int px, py, pw, ph;
    private String[] draft;
    private Button saveButton;

    PlayerWarpOffersScreen(Screen parent, int fish) {
        this(parent, fish, PlayerWarpOffers.INSTANCE, PwarpObservations.get());
    }

    PlayerWarpOffersScreen(Screen parent, int fish, PlayerWarpOffers service, PwarpObservations observations) {
        super(Component.literal("Fish Market offers"));
        this.parent = parent;
        this.fish = Math.clamp(fish, 0, PlayerWarpOffers.FISH.size() - 1);
        this.service = service;
        this.observations = observations;
        expanded = this.fish;
    }

    @Override protected void init() {
        if (snapshot == null && pending == null && !error) requestPrices();
        build();
    }

    private void build() {
        clearWidgets();
        setFocused(null);
        Arrays.fill(fields, null);
        saveButton = null;
        pw = Math.min(492, Math.max(165, width - 18));
        ph = Math.min(270, Math.max(155, height - 14));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int inner = pw - 20;
        if (editing) {
            int w = (inner - 7) / 2, available = py + ph - 43;
            int row1 = Math.min(py + 57, available - 65), row2 = row1 + 36;
            for (int i = 0; i < fields.length; i++) {
                int column = i % 2, x = px + 10 + column * (w + 7);
                int y = i < 2 ? row1 : row2;
                int fw = column == 0 ? w : inner - w - 7;
                int idx = i;
                var field = addRenderableWidget(new EditBox(font, x + 5, y + 13, fw - 10, 15, Component.literal(FIELD_LABELS[i])));
                field.setBordered(false);
                field.setTextShadow(false);
                field.setTextColor(ToolkitTheme.palette().text());
                field.setMaxLength(i < 2 ? 160 : 32);
                field.setValue(draft[i]);
                field.setResponder(v -> draft[idx] = v);
                field.setEditable(!saving);
                fields[i] = field;
            }
            int footer = py + ph - 28, left = px + 10;
            var cancel = addRenderableWidget(ToolkitButton.action("Cancel", b -> closeEditor(), left, footer, w, 20));
            cancel.active = !saving;
            saveButton = addRenderableWidget(ToolkitButton.primaryAction(saving ? "Saving…" : "Save to Fish Market",
                b -> save(), left + w + 7, footer, inner - w - 7, 20));
            saveButton.active = !saving && !refreshRequired;
            return;
        }

        buildMarket(inner);
    }

    private void buildMarket(int inner) {
        listings = marketListings();
        var rows = new ArrayList<MarketRow>();
        for (int i = 0; i < PlayerWarpOffers.FISH.size(); i++) {
            rows.add(new MarketRow(i, null, ""));
            if (expanded == i) {
                int buyers = 0, sellers = 0;
                for (var offer : listings.get(i)) {
                    String rank = offer.selling() ? "Sell #" + (++sellers)
                        : ++buyers == 1 && offer.canEstimate() ? "Best" : "#" + buyers;
                    rows.add(new MarketRow(i, offer, rank));
                }
            }
        }
        marketRows = rows.size();
        int left = px + 10, controls = py + 41, footer = py + ph - 28, navWidth = Math.min(61, (inner - 12) / 3);
        int controlWidth = Math.min(95, (inner - 10) / 2);
        var refresh = addRenderableWidget(ToolkitButton.action("Refresh", b -> fetch(), left, controls, controlWidth, 18));
        refresh.active = pending == null && pendingObserved == null;
        refresh.setTooltip(Tooltip.create(Component.literal(statusText())));
        var add = addRenderableWidget(ToolkitButton.primaryAction("Add offer", b -> begin(-1),
            left + inner - controlWidth, controls, controlWidth, 18));
        add.active = snapshot != null && pending == null;
        add.setTooltip(Tooltip.create(Component.literal("Add a " + PlayerWarpOffers.FISH.get(fish) + " offer")));

        firstRow = Math.clamp(firstRow, 0, lastFirstRow());
        int limit = Math.min(rows.size(), firstRow + visibleRows());
        for (int i = firstRow; i < limit; i++) {
            var row = rows.get(i);
            int y = py + 64 + (i - firstRow) * ROW_HEIGHT;
            if (row.offer() == null) addFishRow(row.fish(), left, y, inner);
            else addOfferRow(row.fish(), row.offer(), row.rank(), left, y, inner);
        }

        addRenderableWidget(ToolkitButton.action("Back", b -> onClose(), left, footer, navWidth, 20));
        var previous = addRenderableWidget(ToolkitButton.action("Previous", b -> scrollRows(-visibleRows()),
            px + pw - 16 - navWidth * 2, footer, navWidth, 20));
        var next = addRenderableWidget(ToolkitButton.action("Next", b -> scrollRows(visibleRows()),
            px + pw - 10 - navWidth, footer, navWidth, 20));
        previous.active = firstRow > 0;
        next.active = firstRow < lastFirstRow();
    }

    private void addFishRow(int index, int x, int y, int width) {
        String name = PlayerWarpOffers.FISH.get(index);
        var best = best(index);
        var row = addRenderableWidget(ToolkitButton.dropdown(name,
            () -> best == null ? "—" : CompactMoney.price(best.equivalent()) + " / shulker",
            b -> toggleFish(index), x, y, width).expanded(() -> expanded == index));
        row.sprite(new ItemStack(switch (index) {
            case 0 -> Items.COD; case 1 -> Items.SALMON; case 2 -> Items.PUFFERFISH; default -> Items.TROPICAL_FISH;
        }));
        if (best != null) {
            String source = best.observed() == null ? best.warpCommand() : ObservedPwarpScreen.species(best.observed().species());
            row.setTooltip(Tooltip.create(Component.literal(source + "\n" + best.balanceCommand() + "\n"
                + CompactMoney.display(best.equivalent() / (SHULKER / STACK)) + " / stack\n"
                + (expanded == index ? "Collapse " : "Show ") + name + " offers")));
        } else row.setTooltip(Tooltip.create(Component.literal("Show " + name + " offers")));

    }

    private void addOfferRow(int index, Listing offer, String rank, int x, int y, int width) {
        var observation = offer.observed();
        String name = observation == null
            ? (offer.warpCommand().isBlank() ? "Unnamed warp" : offer.warpCommand())
            : (ObservedPwarpScreen.hasIsland(observation) ? observation.island() : observation.owner())
                + " · " + ObservedPwarpScreen.species(observation.species());
        String value = observation == null ? price(offer.manual()) : quotePrice(offer.quote());
        boolean editManual = observation != null && offer.manualIndex() >= 0;
        int commandWidth = 31, gap = 4;
        int available = width - 9;
        if (!offer.balanceCommand().isBlank()) available -= commandWidth + gap;
        if (!offer.warpCommand().isBlank()) available -= commandWidth + gap;
        if (editManual) available -= commandWidth + gap;
        var row = addRenderableWidget(ToolkitButton.setting(rank + " · " + name, () -> value, b -> {
            if (observation == null) {
                fish = index;
                begin(offer.manualIndex());
            } else Minecraft.getInstance().setScreenAndShow(new ObservedPwarpScreen(this, observations, observation, offer.quote()));
        }, x + 9, y, available));
        String owner = observation == null ? offer.manual().buyer() : observation.owner();
        row.setTooltip(Tooltip.create(Component.literal(name + "\n" + owner + " · " + value)));
        int next = x + 9 + available + gap;
        if (!offer.warpCommand().isBlank()) {
            addCopy("/pw", offer.warpCommand(), next, y, commandWidth);
            next += commandWidth + gap;
        }
        if (!offer.balanceCommand().isBlank()) {
            addCopy("/bal", offer.balanceCommand(), next, y, commandWidth);
            next += commandWidth + gap;
        }
        if (editManual) addRenderableWidget(ToolkitButton.action("Edit", b -> {
            fish = index;
            begin(offer.manualIndex());
        }, next, y, commandWidth, 20));
    }

    private void addCopy(String label, String command, int x, int y, int width) {
        var copy = addRenderableWidget(ToolkitButton.action(label, b -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(command);
            showNotice("Copied " + command);
        }, x, y, width, 20));
        copy.setTooltip(Tooltip.create(Component.literal("Copy " + command)));
    }

    private void showNotice(String message) {
        notice = message;
        noticeUntil = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
    }

    private List<List<Listing>> marketListings() {
        var rows = new ArrayList<List<Listing>>();
        for (int i = 0; i < PlayerWarpOffers.FISH.size(); i++) rows.add(new ArrayList<>());
        var quotes = MarketOfferBook.latest(PwarpObservations.combined(remoteObserved, observations.localRecent()));
        for (var quote : quotes) {
            int index = switch (quote.location().species()) {
                case "cod", "cooked_cod" -> 0;
                case "salmon", "cooked_salmon" -> 1;
                case "pufferfish" -> 2;
                default -> 3;
            };
            var manual = snapshot == null ? List.<PlayerWarpOffers.Offer>of() : snapshot.fish().get(index).offers();
            int match = -1;
            for (int i = 0; i < manual.size(); i++) {
                if (quote.matches(manual.get(i))) {
                    match = i;
                    break;
                }
            }
            rows.get(index).add(new Listing(match, match < 0 ? null : manual.get(match), quote));
        }
        if (snapshot != null) {
            for (int index = 0; index < rows.size(); index++) {
                var manual = snapshot.fish().get(index).offers();
                var row = rows.get(index);
                for (int i = 0; i < manual.size(); i++) {
                    int candidate = i;
                    if (row.stream().noneMatch(entry -> entry.manualIndex() == candidate))
                        row.add(new Listing(candidate, manual.get(candidate), null));
                }
            }
        }
        for (var row : rows) row.sort(Comparator.comparing(Listing::selling)
            .thenComparing(Comparator.comparing(Listing::canEstimate).reversed())
            .thenComparingDouble(offer -> offer.selling() ? offer.equivalent() : -offer.equivalent()));
        return rows;
    }

    private Listing best(int index) {
        for (var offer : listings.get(index)) {
            if (offer.canEstimate() && offer.equivalent() > 0) return offer;
        }
        return null;
    }

    private static String quotePrice(MarketOfferBook.Quote quote) {
        if (quote.fish() == null || quote.shulker() == null) return ObservedPwarpScreen.offerPrice(quote.strongest());
        return ObservedPwarpScreen.offerPrice(quote.fish()) + " · " + ObservedPwarpScreen.offerPrice(quote.shulker());
    }

    private String statusText() {
        if (observedUnavailable) return "Automatic offers unavailable · showing saved offers";
        return status;
    }

    private int visibleRows() { return Math.max(1, (ph - 88) / ROW_HEIGHT); }
    private int lastFirstRow() { return Math.max(0, marketRows - visibleRows()); }
    private List<PlayerWarpOffers.Offer> offers() { return snapshot == null ? List.of() : snapshot.fish().get(fish).offers(); }

    private void toggleFish(int index) {
        fish = index;
        expanded = expanded == index ? -1 : index;
        if (expanded >= 0) firstRow = Math.min(firstRow, index);
        build();
    }

    private boolean scrollRows(int steps) {
        int position = Math.clamp(firstRow + steps, 0, lastFirstRow());
        if (position == firstRow) return false;
        firstRow = position;
        build();
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (!editing && v != 0 && x >= px && x < px + pw && y >= py + 64 && y < py + ph - 28)
            return scrollRows(v < 0 ? 1 : -1);
        return super.mouseScrolled(x, y, h, v);
    }

    private static String price(PlayerWarpOffers.Offer offer) {
        if (PlayerWarpOffers.showIgm(offer.box()).isBlank() || "0".equals(PlayerWarpOffers.showIgm(offer.box())))
            return PlayerWarpOffers.offerPrice(offer.stack()) + " / stack";
        if (PlayerWarpOffers.showIgm(offer.stack()).isBlank() || "0".equals(PlayerWarpOffers.showIgm(offer.stack())))
            return PlayerWarpOffers.offerPrice(offer.box()) + " / shulker";
        return PlayerWarpOffers.offerPrice(offer.stack()) + " / " + PlayerWarpOffers.offerPrice(offer.box());
    }

    private void begin(int index) {
        if (snapshot == null || pending != null) return;
        editIndex = index;
        original = index < 0 ? null : offers().get(index);
        draft = original == null ? new String[] {"", "", "", ""} : new String[] {original.warp(), original.buyer(),
            PlayerWarpOffers.offerPriceInput(original.stack()), PlayerWarpOffers.offerPriceInput(original.box())};
        editing = true;
        refreshRequired = error = false;
        status = "Save changes to the site and mod.";
        build();
    }

    private void closeEditor() {
        if (saving) return;
        editing = refreshRequired = error = false;
        status = "Shared with the Fish Market site.";
        build();
    }

    private void fetch() {
        if (pending != null || pendingObserved != null) return;
        status = "Refreshing shared offers…";
        error = false;
        requestPrices();
        build();
    }

    private void requestPrices() {
        pending = service.load();
        if (pendingObserved == null) pendingObserved = observations.recent();
    }

    private void save() {
        if (!editing || refreshRequired || pending != null || snapshot == null) return;
        try {
            var offer = PlayerWarpOffers.input(draft[0], draft[1], draft[2], draft[3]);
            var changed = new ArrayList<>(offers());
            if (editIndex < 0) {
                if (changed.contains(offer)) {
                    status = "That offer is already on the site.";
                    error = true;
                    return;
                }
                changed.add(offer);
            } else changed.set(editIndex, offer);
            status = "Saving to the shared site…";
            saving = true;
            error = false;
            pending = service.save(fish, snapshot, changed);
            build();
        } catch (IllegalArgumentException invalid) {
            status = invalid.getMessage();
            error = true;
        }
    }

    @Override public void tick() {
        if (pendingObserved != null && pendingObserved.isDone()) {
            var recent = pendingObserved.getNow(null);
            pendingObserved = null;
            observedUnavailable = recent == null;
            if (recent != null) remoteObserved = recent;
            if (!editing) build();
        }
        if (pending == null) {
            if (!editing && snapshot != null && pendingObserved == null && System.nanoTime() >= nextRead) requestPrices();
            return;
        }
        if (!pending.isDone()) return;
        nextRead = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(1);
        var result = pending.getNow(null);
        pending = null;
        boolean wrote = saving;
        saving = false;
        if (result != null && result.snapshot() != null) {
            snapshot = result.snapshot();
            FishMarketPrices.INSTANCE.acceptEditorSnapshot(snapshot);
        }
        if (result != null && result.ok()) {
            error = false;
            status = wrote ? "Saved to Fish Market." : "Shared with the Fish Market site.";
            if (wrote) showNotice(status);
            editing = false;
        } else if (result != null && result.conflict() && wrote) {
            error = true;
            if (original == null) status = "Site changed. Review your draft, then save again.";
            else {
                editIndex = PlayerWarpOffers.unchangedIndex(offers(), original);
                refreshRequired = editIndex < 0;
                status = refreshRequired ? "This offer changed on the site. Reopen it before saving."
                    : "Site changed. Your draft is intact; save again to apply it.";
            }
        } else {
            error = true;
            status = result == null ? "Market request failed." : result.error();
        }
        build();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var p = ToolkitTheme.palette();
        g.fill(0, 0, width, height, p.scrim());
        ToolkitTheme.shadow(g, px, py, pw, ph, 7);
        ToolkitTheme.card(g, px, py, pw, ph, 7, p.panel(), p.border());
        String title = editing ? (original == null ? "Add " : "Edit ") + PlayerWarpOffers.FISH.get(fish) + " offer"
            : "Fish Market offers";
        ToolkitTheme.drawBoldText(g, font, ToolkitTheme.clipText(font, Component.literal(title), pw - 20),
            px + 10, py + 9, p.text(), .98f, false);
        String caption = editing || error ? status : System.nanoTime() < noticeUntil ? notice : statusText();
        ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(caption), pw - 20),
            px + 10, py + 25, error ? p.error() : p.muted());
        if (editing) {
            for (int i = 0; i < fields.length; i++) {
                var field = fields[i];
                if (field == null) continue;
                int x = field.getX(), y = field.getY(), w = field.getWidth();
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(FIELD_LABELS[i]), w + 6),
                    x - 5, y - 11, p.muted());
                ToolkitTheme.card(g, x - 5, y - 4, w + 10, 20, 4, p.recessed(), field.isFocused() ? p.accent() : p.border());
                if (field.getValue().isEmpty() && !field.isFocused())
                    ToolkitTheme.hint(g, font, PLACEHOLDERS[i], x, y + 2, w);
            }
        }
        super.extractRenderState(g, mx, my, tick);
    }

    @Override public void onClose() {
        if (saving) return;
        if (editing) { closeEditor(); return; }
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }
}
