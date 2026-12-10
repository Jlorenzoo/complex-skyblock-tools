package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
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

/** Calculates sale estimates and displays offers from the shared Fish Market. */
final class PlayerWarpOffersScreen extends Screen {
    private static final String[] FIELD_LABELS = { "Warp name (/pw)", "Buyer (/bal)", "Per stack (IGM)", "Per shulker (IGM)" };
    private static final String[] PLACEHOLDERS = { "FishMarket", "Player name", "e.g. 460k", "e.g. 12.42m" };
    private static final int SHULKER = PriceSettings.ItemUnit.SHULKER.count;
    private static final int STACK = PriceSettings.ItemUnit.STACK.count;
    private static final int ROW_HEIGHT = 24;
    private final Screen parent;
    private final PlayerWarpOffers service;
    private final PwarpObservations observations;
    private final String[] quantities = {"", "", "", ""};
    private final List<InventoryCell> visibleInventory = new ArrayList<>();
    private List<PwarpObservations.Seen> remoteObserved = List.of();
    private CompletableFuture<List<PwarpObservations.Seen>> pendingObserved;
    private List<List<Listing>> listings = List.of();
    private boolean observedUnavailable;
    private long noticeUntil;
    private String notice = "";
    private int firstRow, expanded = -1;
    private int marketRows;

    private record InventoryCell(int fish, EditBox quantity, int valueRight, int y) {}

    private record MarketRow(int fish, Listing offer) {}

    private record Listing(int manualIndex, PlayerWarpOffers.Offer manual, PwarpObservations.Seen observed) {
        double equivalent() {
            if (observed != null) return observed.priceEach() * SHULKER / observed.fishPerUnit();
            return Math.max(PlayerWarpOffers.igm(manual.box()), PlayerWarpOffers.igm(manual.stack()) * (SHULKER / STACK));
        }

        boolean selling() { return observed != null && observed.side().equals("SELL"); }

        boolean canEstimate() {
            return !selling() && (observed == null || ObservedPwarpScreen.hasIsland(observed) || !observed.warpCommand().isBlank());
        }

        String warpCommand() {
            return observed != null ? observed.warpCommand() : manual.warp().isBlank() ? "" : "/pw " + manual.warp();
        }

        String balanceCommand() {
            String owner = observed == null ? manual.buyer() : observed.owner();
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
        super(Component.literal("Fish Market calculator"));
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
        visibleInventory.clear();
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
            rows.add(new MarketRow(i, null));
            if (expanded == i) {
                for (var offer : listings.get(i)) rows.add(new MarketRow(i, offer));
            }
        }
        marketRows = rows.size();
        int left = px + 10, controls = py + 41, footer = py + ph - 28, navWidth = Math.min(61, (inner - 12) / 3);
        int controlWidth = (inner - 10) / 3;
        var refresh = addRenderableWidget(ToolkitButton.action("Refresh", b -> fetch(), left, controls, controlWidth, 18));
        refresh.active = pending == null && pendingObserved == null;
        refresh.setTooltip(Tooltip.create(Component.literal(statusText())));
        addRenderableWidget(ToolkitButton.action("Clear inventory", b -> {
            Arrays.fill(quantities, "");
            for (var cell : visibleInventory) cell.quantity().setValue("");
        }, left + controlWidth + 5, controls, controlWidth, 18));
        var add = addRenderableWidget(ToolkitButton.primaryAction("Add offer", b -> begin(-1),
            left + (controlWidth + 5) * 2, controls, inner - (controlWidth + 5) * 2, 18));
        add.active = snapshot != null && pending == null;
        add.setTooltip(Tooltip.create(Component.literal("Add a " + PlayerWarpOffers.FISH.get(fish) + " offer")));

        firstRow = Math.clamp(firstRow, 0, lastFirstRow());
        int limit = Math.min(rows.size(), firstRow + visibleRows());
        for (int i = firstRow; i < limit; i++) {
            var row = rows.get(i);
            int y = py + 78 + (i - firstRow) * ROW_HEIGHT;
            if (row.offer() == null) addInventoryRow(row.fish(), left, y, inner);
            else addOfferRow(row.fish(), row.offer(), left, y, inner);
        }

        addRenderableWidget(ToolkitButton.action("Back", b -> onClose(), left, footer, navWidth, 20));
        var previous = addRenderableWidget(ToolkitButton.action("Previous", b -> scrollRows(-visibleRows()),
            px + pw - 16 - navWidth * 2, footer, navWidth, 20));
        var next = addRenderableWidget(ToolkitButton.action("Next", b -> scrollRows(visibleRows()),
            px + pw - 10 - navWidth, footer, navWidth, 20));
        previous.active = firstRow > 0;
        next.active = firstRow < lastFirstRow();
    }

    private void addInventoryRow(int index, int x, int y, int width) {
        String name = PlayerWarpOffers.FISH.get(index);
        var best = best(index);
        int valueWidth = valueWidth(), quantityWidth = quantityWidth();
        int nameWidth = width - quantityWidth - valueWidth - 10;
        var row = addRenderableWidget(ToolkitButton.dropdown(name,
            () -> best == null ? "—" : CompactMoney.display(best.equivalent()),
            b -> toggleFish(index), x, y, nameWidth).expanded(() -> expanded == index));
        row.sprite(new ItemStack(switch (index) {
            case 0 -> Items.COD; case 1 -> Items.SALMON; case 2 -> Items.PUFFERFISH; default -> Items.TROPICAL_FISH;
        }));
        if (best != null) {
            String source = best.observed() == null ? best.warpCommand() : ObservedPwarpScreen.species(best.observed().species());
            row.setTooltip(Tooltip.create(Component.literal(source + "\n" + best.balanceCommand() + "\n"
                + CompactMoney.display(best.equivalent() / (SHULKER / STACK)) + " / stack\n"
                + (expanded == index ? "Collapse " : "Show ") + name + " offers")));
        } else row.setTooltip(Tooltip.create(Component.literal("Show " + name + " offers")));

        var quantity = addRenderableWidget(new EditBox(font, x + nameWidth + 10, y + 6, quantityWidth - 10, 12,
            Component.literal(name + " shulkers")));
        quantity.setBordered(false);
        quantity.setTextShadow(false);
        quantity.setMaxLength(12);
        quantity.setValue(quantities[index]);
        quantity.setHint(Component.literal("0"));
        quantity.setTextColor(ToolkitTheme.palette().text());
        // EditBox exposes setResponder on both targets; setFilter is absent on 26.2.
        quantity.setResponder(value -> {
            if (value.matches("[0-9]{0,8}(?:[.,][0-9]{0,3})?")) quantities[index] = value;
            else quantity.setValue(quantities[index]);
        });
        visibleInventory.add(new InventoryCell(index, quantity, x + width, y));
    }

    private void addOfferRow(int index, Listing offer, int x, int y, int width) {
        var observation = offer.observed();
        String name = observation == null
            ? (offer.warpCommand().isBlank() ? "Unnamed warp" : offer.warpCommand())
            : (ObservedPwarpScreen.hasIsland(observation) ? observation.island() : observation.owner())
                + " · " + ObservedPwarpScreen.species(observation.species());
        String value = observation == null ? price(offer.manual())
            : (offer.selling() ? "Sells " : "Buys ") + ObservedPwarpScreen.offerPrice(observation);
        int commandWidth = 31, gap = 4;
        int available = width - 9;
        if (!offer.balanceCommand().isBlank()) available -= commandWidth + gap;
        if (!offer.warpCommand().isBlank()) available -= commandWidth + gap;
        var row = addRenderableWidget(ToolkitButton.setting(name, () -> value, b -> {
            if (observation == null) {
                fish = index;
                begin(offer.manualIndex());
            } else Minecraft.getInstance().setScreenAndShow(new ObservedPwarpScreen(this, observations, observation));
        }, x + 9, y, available));
        String owner = observation == null ? offer.manual().buyer() : observation.owner();
        row.setTooltip(Tooltip.create(Component.literal(name + "\n" + owner + " · " + value)));
        int next = x + 9 + available + gap;
        if (!offer.warpCommand().isBlank()) {
            addCopy("/pw", offer.warpCommand(), next, y, commandWidth);
            next += commandWidth + gap;
        }
        if (!offer.balanceCommand().isBlank()) addCopy("/bal", offer.balanceCommand(), next, y, commandWidth);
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
        for (int i = 0; i < PlayerWarpOffers.FISH.size(); i++) {
            var list = new ArrayList<Listing>();
            if (snapshot != null) {
                var manual = snapshot.fish().get(i).offers();
                for (int index = 0; index < manual.size(); index++) list.add(new Listing(index, manual.get(index), null));
            }
            rows.add(list);
        }
        for (var observation : PwarpObservations.combined(remoteObserved, observations.localRecent())) {
            int index = switch (observation.species()) {
                case "cod", "cooked_cod" -> 0;
                case "salmon", "cooked_salmon" -> 1;
                case "pufferfish" -> 2;
                default -> 3;
            };
            rows.get(index).add(new Listing(-1, null, observation));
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

    private double value(int index) {
        var best = best(index);
        String quantity = quantities[index].replace(',', '.');
        return best == null || quantity.isEmpty() || quantity.equals(".") ? 0
            : Double.parseDouble(quantity) * best.equivalent();
    }

    private String total() {
        double amount = 0;
        for (int i = 0; i < quantities.length; i++) amount += value(i);
        String gc = snapshot == null || snapshot.igmPerGc() <= 0 ? ""
            : String.format(Locale.ROOT, " · %.3f GC", amount / snapshot.igmPerGc());
        return "Total " + CompactMoney.price(amount) + " IGM" + gc;
    }

    private String statusText() {
        if (observedUnavailable) return "Automatic offers unavailable · showing saved offers";
        return status;
    }

    private int quantityWidth() { return pw < 310 ? 44 : 58; }
    private int valueWidth() { return pw < 310 ? 36 : 58; }
    private int visibleRows() { return Math.max(1, (ph - 102) / ROW_HEIGHT); }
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
        if (!editing && v != 0 && x >= px && x < px + pw && y >= py + 78 && y < py + ph - 28)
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
            PlayerWarpOffers.showIgm(original.stack()), PlayerWarpOffers.showIgm(original.box())};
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
            if (!editing && snapshot != null && pendingObserved == null && System.nanoTime() >= nextRead
                    && !(getFocused() instanceof EditBox)) requestPrices();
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
            : "Fish Market calculator";
        ToolkitTheme.drawBoldText(g, font, ToolkitTheme.clipText(font, Component.literal(title), pw - 20),
            px + 10, py + 9, p.text(), .98f, false);
        String caption = editing || error ? status : System.nanoTime() < noticeUntil ? notice : total();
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
        } else {
            int right = px + pw - 10;
            ToolkitTheme.text(g, font, "Fish / best per shulker", px + 10, py + 64, p.muted());
            ToolkitTheme.text(g, font, "Shulkers", right - valueWidth() - quantityWidth() - 3, py + 64, p.muted());
            ToolkitTheme.text(g, font, "Value", right - ToolkitTheme.textWidth(font, "Value"), py + 64, p.muted());
            for (var cell : visibleInventory) {
                var input = cell.quantity();
                ToolkitTheme.card(g, input.getX() - 5, cell.y(), quantityWidth(), 20, 4,
                    p.recessed(), input.isFocused() ? p.accent() : p.border());
                String amount = ToolkitTheme.clipText(font, Component.literal(CompactMoney.display(value(cell.fish()))), valueWidth());
                ToolkitTheme.text(g, font, amount, cell.valueRight() - ToolkitTheme.textWidth(font, amount), cell.y() + 6, p.text());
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
