package com.skyblocktoolkit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ObservedPwarpScreen extends Screen {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final PwarpObservations observations;
    private final boolean detailOnly;
    private final List<MarketOfferBook.Quote> variants;
    private List<PwarpObservations.Seen> all = List.of();
    private List<PwarpObservations.Seen> remote = List.of();
    private CompletableFuture<List<PwarpObservations.Seen>> pending;
    private PwarpObservations.Seen selected;
    private boolean buying = true, loaded;
    private int page, x, y, w, h;
    private String status = "Loading public shop offers…";

    ObservedPwarpScreen(Screen parent) {
        this(parent, PwarpObservations.get());
    }

    ObservedPwarpScreen(Screen parent, PwarpObservations observations) {
        this(parent, observations, null, List.of());
    }

    ObservedPwarpScreen(Screen parent, PwarpObservations observations, PwarpObservations.Seen selected, List<MarketOfferBook.Quote> variants) {
        super(Component.literal("Observed player shops"));
        this.parent = parent;
        this.observations = observations;
        this.selected = selected;
        this.variants = variants;
        this.detailOnly = selected != null;
        if (detailOnly) status = "";
    }

    @Override protected void init() {
        if (!detailOnly) {
            if (!loaded && pending == null) pending = observations.recent();
            all = PwarpObservations.combined(remote, observations.localRecent());
        }
        build();
    }

    private List<PwarpObservations.Seen> rows() {
        return all.stream().filter(s -> s.side().equals(buying ? "BUY" : "SELL")).toList();
    }

    private int perPage() { return Math.max(1, (h - 104) / 25); }

    private void build() {
        clearWidgets();
        setFocused(null);
        w = Math.min(430, Math.max(165, width - 16)); h = Math.min(273, Math.max(155,height - 12));
        x = (width - w) / 2; y = (height - h) / 2;
        int left = x + 10, inner = w - 20, half = (inner - 6) / 2, footer = y + h - 28;
        if (selected != null) {
            var copyBal = addRenderableWidget(ToolkitButton.action("Copy /bal", b -> copy("/bal " + selected.owner()), left, y + 105, half, 20));
            copyBal.setTooltip(Tooltip.create(Component.literal("/bal " + selected.owner())));
            var copyWarp = addRenderableWidget(ToolkitButton.action("Copy /pw", b -> copy(selected.warpCommand()),
                left + half + 6, y + 105, inner - half - 6, 20));
            copyWarp.active = !selected.warpCommand().isBlank();
            copyWarp.setTooltip(Tooltip.create(Component.literal(copyWarp.active ? selected.warpCommand() : "No typed warp command was captured.")));
            addRenderableWidget(ToolkitButton.action("Back to offers", b -> closeDetail(), left, footer, inner, 20));
            return;
        }

        addRenderableWidget(ToolkitButton.pill("Shops buying", b -> { buying = true; page = 0; build(); }, left, y + 45, half, 19, buying));
        addRenderableWidget(ToolkitButton.pill("Shops selling", b -> { buying = false; page = 0; build(); }, left + half + 6, y + 45,
            inner - half - 6, 19, !buying));
        var entries = rows();
        int perPage = perPage(), pages = Math.max(1, Math.ceilDiv(entries.size(), perPage));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = page * perPage; i < Math.min(entries.size(), (page + 1) * perPage); i++) {
            var row = entries.get(i);
            String name = species(row.species()) + " · " + (hasIsland(row) ? row.island() : row.owner());
            var edit = addRenderableWidget(ToolkitButton.setting(name, () -> compactOfferPrice(row), b -> { selected = row; build(); },
                left, y + 70 + (i % perPage) * 25, inner));
            edit.setTooltip(Tooltip.create(Component.literal(row.island() + "\n" + row.warp()
                + " · " + row.owner() + "\n" + offerPrice(row))));
        }
        int unit = (inner - 12) / 4;
        addRenderableWidget(ToolkitButton.action("Back", b -> onClose(), left, footer, unit, 20));
        var refresh = addRenderableWidget(ToolkitButton.action("Refresh", b -> { status = "Refreshing…"; pending = observations.recent(); build(); },
            left + unit + 4, footer, unit, 20));
        refresh.active = pending == null;
        var prev = addRenderableWidget(ToolkitButton.action("Previous", b -> { page--; build(); }, left + 2 * (unit + 4), footer, unit, 20));
        var next = addRenderableWidget(ToolkitButton.action("Next", b -> { page++; build(); }, left + 3 * (unit + 4), footer, unit, 20));
        prev.active = page > 0;
        next.active = page + 1 < pages;
    }

    private void copy(String command) {
        if (command.isBlank()) return;
        Minecraft.getInstance().keyboardHandler.setClipboard(command);
        status = "Copied " + command;
    }

    @Override public void tick() {
        if (pending == null || !pending.isDone()) return;
        var value = pending.getNow(null);
        pending = null;
        loaded = true;
        if (value != null) {
            remote = value;
            status = observations.status();
        } else status = "Shared offers unavailable · showing locally read offers";
        all = PwarpObservations.combined(remote, observations.localRecent());
        build();
    }

    private void closeDetail() {
        if (detailOnly) {
            Minecraft.getInstance().setScreenAndShow(parent);
            return;
        }
        selected = null;
        status = observations.status();
        build();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var p = ToolkitTheme.palette();
        g.fill(0,0,width,height,p.scrim());
        ToolkitTheme.shadow(g,x,y,w,h,7);
        ToolkitTheme.card(g,x,y,w,h,7,p.panel(),p.border());
        String title = selected == null ? "Observed player shops"
            : (variants.size() > 1 ? PlayerWarpOffers.FISH.get(MarketOfferBook.fishTab(selected.species()))
            : species(selected.species())) + " · " + selected.owner();
        ToolkitTheme.drawBoldText(g,font,ToolkitTheme.clipText(font,Component.literal(title),w-20),x+10,y+9,p.text(),.98f,false);
        ToolkitTheme.hint(g,font,status,x+10,y+26,w-20);
        if (selected != null) {
            line(g, hasIsland(selected) ? "Island: " + selected.island() : "Island: unconfirmed", 47, p);
            line(g, selected.warp().equals(PlayerWarpShopTracker.shopName(selected.owner()))
                ? "Merchant: " + selected.owner() : "Warp: " + selected.warp(), 59, p);
            var quote = variants.isEmpty() ? null : variants.getFirst();
            if (variants.size() > 1) {
                for (int i = 0; i < variants.size(); i++) {
                    var variant = variants.get(i);
                    line(g, species(variant.location().species()) + " · " + rateLine(variant), 71 + 12 * i, p);
                }
            } else if (quote != null && quote.fish() != null && quote.shulker() != null) {
                line(g, offerPrice(quote.fish()) + " · " + quote.fish().quantity() + " per trade", 71, p);
                line(g, offerPrice(quote.shulker()) + " · " + quote.shulker().fishPerUnit() + " fish per box", 83, p);
                line(g, "Best rate " + offerPrice(quote.strongest()), 95, p);
            } else {
                var rate = quote == null ? selected : quote.strongest();
                line(g, (rate.side().equals("BUY") ? "They buy · " : "They sell · ") + offerPrice(rate), 71, p);
                String details = "SHULKER".equals(rate.unit()) ? rate.fishPerUnit() + " fish / box · " + rate.quantity() + " per trade"
                    : rate.quantity()+" fish per trade";
                line(g, details + " · Seen " + DATE.format(Instant.ofEpochMilli(rate.observedAt())), 83, p);
            }
        } else if (loaded && rows().isEmpty()) line(g, "No recent offers for this direction.",81,p);
        super.extractRenderState(g,mx,my,tick);
    }

    private void line(GuiGraphicsExtractor g, String text, int top, ToolkitPalette p) {
        ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(text),w-20),x+10,y+top,p.text());
    }

    static String offerPrice(PwarpObservations.Seen row) {
        return "$" + CompactMoney.price(row.priceEach()) + " / " + ("SHULKER".equals(row.unit()) ? "shulker" : "fish");
    }

    static String rateLine(MarketOfferBook.Quote quote) {
        return quote.fish() == null || quote.shulker() == null ? offerPrice(quote.strongest())
            : offerPrice(quote.fish()) + " · " + offerPrice(quote.shulker());
    }

    private static String compactOfferPrice(PwarpObservations.Seen row) {
        return CompactMoney.display(row.priceEach()) + " / " + ("SHULKER".equals(row.unit()) ? "shulker" : "fish");
    }

    static boolean hasIsland(PwarpObservations.Seen row) {
        return !PlayerWarpShopTracker.UNKNOWN_LOCATION.equals(row.island());
    }

    static String species(String id) { return switch (id) {
        case "cod" -> "Raw cod"; case "cooked_cod" -> "Cooked cod"; case "salmon" -> "Raw salmon";
        case "cooked_salmon" -> "Cooked salmon"; case "pufferfish" -> "Pufferfish"; default -> "Tropical fish";
    }; }

    @Override public void onClose() {
        if (selected != null) { closeDetail(); return; }
        Minecraft.getInstance().setScreenAndShow(parent);
    }
    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }
}
