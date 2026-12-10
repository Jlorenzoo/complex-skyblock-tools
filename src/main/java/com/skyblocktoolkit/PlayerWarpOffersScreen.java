package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The in-game counterpart of the Fish Market website editor. Writes only on explicit Save. */
final class PlayerWarpOffersScreen extends Screen {
    private static final String[] FIELD_LABELS = { "Warp name (/pw)", "Buyer (/bal)", "Per stack (IGM)", "Per shulker (IGM)" };
    private static final String[] PLACEHOLDERS = { "FishMarket", "Player name", "e.g. 460k", "e.g. 12.42m" };
    private final Screen parent;
    private final PlayerWarpOffers service;
    private final EditBox[] fields = new EditBox[4];
    private PlayerWarpOffers.Snapshot snapshot;
    private PlayerWarpOffers.Offer original;
    private CompletableFuture<PlayerWarpOffers.Result> pending;
    private boolean saving, editing, refreshRequired, error;
    private String status = "Loading shared offers…";
    private int fish, page, editIndex = -1;
    private long nextRead = Long.MAX_VALUE;
    private int px, py, pw, ph;
    private String[] draft;
    private Button saveButton;

    PlayerWarpOffersScreen(Screen parent, int fish) { this(parent, fish, PlayerWarpOffers.INSTANCE); }

    PlayerWarpOffersScreen(Screen parent, int fish, PlayerWarpOffers service) {
        super(Component.literal("Shared player-shop offers"));
        this.parent = parent;
        this.fish = Math.clamp(fish, 0, PlayerWarpOffers.FISH.size() - 1);
        this.service = service;
    }

    @Override protected void init() {
        if (snapshot == null && pending == null && !error) pending = service.load();
        build();
    }

    private void build() {
        clearWidgets();
        setFocused(null);
        java.util.Arrays.fill(fields, null);
        saveButton = null;
        pw = Math.min(436, Math.max(100, width - 18));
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

        int tabW = (inner - 9) / PlayerWarpOffers.FISH.size();
        for (int i = 0; i < PlayerWarpOffers.FISH.size(); i++) {
            int target = i;
            var tab = addRenderableWidget(ToolkitButton.pill(PlayerWarpOffers.FISH.get(i), b -> { fish = target; page = 0; build(); },
                px + 10 + i * (tabW + 3), py + 45, tabW, 19, fish == i));
            tab.setTooltip(Tooltip.create(Component.literal(PlayerWarpOffers.FISH.get(i))));
        }

        int controlsY = py + 70;
        int reloadW = Math.min(80, (inner - 6) / 2);
        var reload = addRenderableWidget(ToolkitButton.action("Refresh", b -> fetch(), px + 10, controlsY, reloadW, 18));
        reload.active = pending == null;
        var add = addRenderableWidget(ToolkitButton.primaryAction("Add offer", b -> begin(-1), px + pw - 10 - reloadW,
            controlsY, reloadW, 18));
        add.active = snapshot != null && pending == null;

        var rows = offers();
        int perPage = perPage(), pages = Math.max(1, Math.ceilDiv(rows.size(), perPage));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * perPage; i < Math.min(rows.size(), (page + 1) * perPage); i++) {
            int index = i, yy = py + 96 + (i % perPage) * 25;
            var offer = rows.get(i);
            String warp = offer.warp().isBlank() ? "Unnamed warp" : "/pw " + offer.warp();
            var edit = addRenderableWidget(ToolkitButton.setting(warp, () -> price(offer), b -> begin(index),
                px + 10, yy, inner));
            edit.setTooltip(Tooltip.create(Component.literal(warp + "  ·  /bal " + offer.buyer()
                + "\n" + PlayerWarpOffers.offerPrice(offer.stack()) + " per stack  ·  "
                + PlayerWarpOffers.offerPrice(offer.box()) + " per shulker")));
        }
        int footer = py + ph - 28;
        int navW = Math.max(26, Math.min(60, (inner - 12) / 3));
        var back = addRenderableWidget(ToolkitButton.action("Back", b -> onClose(), px + 10, footer, navW, 20));
        var prev = addRenderableWidget(ToolkitButton.action("Previous", b -> { page--; build(); }, px + pw - 16 - navW * 2, footer, navW, 20));
        var next = addRenderableWidget(ToolkitButton.action("Next", b -> { page++; build(); }, px + pw - 10 - navW, footer, navW, 20));
        prev.active = page > 0;
        next.active = page + 1 < pages;
    }

    private int perPage() { return Math.max(1, (ph - 124) / 25); }
    private List<PlayerWarpOffers.Offer> offers() { return snapshot == null ? List.of() : snapshot.fish().get(fish).offers(); }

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
        if (pending != null) return;
        status = "Refreshing shared offers…";
        error = false;
        pending = service.load();
        build();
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
        if (pending == null) {
            if (!editing && snapshot != null && System.nanoTime() >= nextRead) pending = service.load();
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
            : "Shared player-shop offers";
        ToolkitTheme.drawBoldText(g, font, ToolkitTheme.clipText(font, Component.literal(title), pw - 20),
            px + 10, py + 9, p.text(), .98f, false);
        ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(status), pw - 20),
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
        } else if (snapshot != null) {
            int n = offers().size(), pages = Math.max(1, Math.ceilDiv(n, perPage()));
            if (n == 0) ToolkitTheme.hint(g, font, "No offers yet. Add one to the shared list.", px + 10, py + 108, pw - 20);
            else {
                String count = (page + 1) + "/" + pages;
                ToolkitTheme.text(g, font, count, px + (pw - ToolkitTheme.textWidth(font, count)) / 2, py + ph - 22, p.muted());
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
