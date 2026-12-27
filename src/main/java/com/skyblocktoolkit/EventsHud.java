package com.skyblocktoolkit;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class EventsHud {
    enum Style {
        CARD("Card", "A single panel with aligned timers."),
        COMPACT("Compact", "A tighter list on a translucent background."),
        TEXT("Text only", "No background, just icons and timers.");
        final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        static Style read(String name) {
            for (var style : values()) if (style.name().equals(name)) return style;
            return CARD;
        }
    }
    private record Entry(EventTimers.Timer timer, ItemStack icon) {}
    private record Reading(Entry entry, long observed, boolean shared) {
        EventTimers.Timer timer() { return entry.timer(); }
        boolean active(long now) { return EventTimers.isActive(timer(), observed, now, shared); }
    }
    private record Row(String name, String value, ItemStack icon, boolean active) {}
    private static final List<Row> PREVIEW = List.of(
            new Row("Citadel", "48:24", ToolkitTheme.iconStack(Items.IRON_CHESTPLATE), false),
            new Row("Envoy", "3:10", ToolkitTheme.iconStack(Items.CHEST), false));
    private static Map<String, Entry> entries = Map.of();
    private static Map<String, Entry> sharedEntries = Map.of();
    private static long checkedAt, settleAt, sharedCheckedAt, nextSharedCheck;
    private static java.util.concurrent.CompletableFuture<SharedEventsFeed.Snapshot> sharedRequest;
    private static Object connection, manualScreen;
    private static List<ItemStack> pending = List.of(), lastManual = List.of();
    private static int ticks;

    private EventsHud() {}

    static void tick(Minecraft mc, boolean enableShared) {
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            entries = Map.of();
            checkedAt = 0;
            manualScreen = null;
            sharedRequest = null;
            sharedEntries = Map.of();
            sharedCheckedAt = 0;
            nextSharedCheck = 0;
        }
        if (enableShared && ToolkitConfig.get().eventAutoSync && ShopFishTracker.available(mc)) pollShared();
        else if (sharedRequest != null) {
            sharedRequest = null;
            nextSharedCheck = 0;
        }
        if (++ticks % 5 != 0) return;
        if (!ShopFishTracker.available(mc) || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !EventTimers.menuTitle(screen.getTitle().getString())) {
            manualScreen = null;
            return;
        }
        if (manualScreen != screen) {
            manualScreen = screen;
            pending = List.of();
            lastManual = List.of();
        }
        var snapshot = screen.getMenu().slots.stream().filter(s -> s.container != mc.player.getInventory())
                .map(s -> s.getItem()).toList();
        long now = System.currentTimeMillis();
        if (!sameItems(snapshot, pending)) {
            pending = snapshot.stream().map(ItemStack::copy).toList();
            settleAt = now + 250;
        } else if (now >= settleAt && !sameItems(pending, lastManual)) {
            lastManual = pending;
            accept(pending, now);
        }
    }

    private static void pollShared() {
        long now = System.currentTimeMillis();
        if (sharedRequest != null) {
            if (!sharedRequest.isDone()) return;
            var snapshot = sharedRequest.isCompletedExceptionally() ? null : sharedRequest.getNow(null);
            sharedRequest = null;
            if (snapshot != null && snapshot.observedAt() > sharedCheckedAt) {
                var cfg = ToolkitConfig.get();
                var next = new HashMap<String, Entry>();
                boolean changed = false;
                for (var event : snapshot.events()) {
                    var timer = event.timer();
                    var key = savedId(event.itemId());
                    var icon = key != null && BuiltInRegistries.ITEM.containsKey(key)
                            ? new ItemStack(BuiltInRegistries.ITEM.getValue(key)) : ItemStack.EMPTY;
                    next.put(timer.key(), new Entry(timer, icon));
                    if (cfg.eventCatalog.size() < EventTimers.MAX_EVENTS && !cfg.eventCatalog.containsKey(timer.key())) {
                        cfg.eventCatalog.put(timer.key(), timer.name());
                        changed = true;
                    }
                }
                sharedEntries = Map.copyOf(next);
                sharedCheckedAt = snapshot.observedAt();
                if (changed) cfg.save();
            }
        }
        if (now >= nextSharedCheck) {
            nextSharedCheck = now + 60_000L;
            sharedRequest = java.util.concurrent.CompletableFuture.supplyAsync(SharedEventsFeed::fetch);
        }
    }

    private static boolean sameItems(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    static boolean accept(Iterable<ItemStack> stacks, long now) {
        var cfg = ToolkitConfig.get();
        var parsed = new ArrayList<EventTimers.Timer>();
        var icons = new HashMap<String, ItemStack>();
        for (var stack : stacks) {
            if (stack.isEmpty()) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            String title = stack.getHoverName().getString();
            var timer = EventTimers.parse(title, lore.lines().stream().map(line -> line.getString()).toList(),
                    now, cfg.eventCatalog.containsKey(EventTimers.key(title)));
            if (timer != null) {
                parsed.add(timer);
                icons.putIfAbsent(timer.key(), stack.copyWithCount(1));
            }
        }
        if (parsed.isEmpty()) return false;
        var next = new java.util.LinkedHashMap<String, Entry>();
        boolean discovered = false;
        for (var timer : EventTimers.merge(parsed).values()) {
            next.put(timer.key(), new Entry(timer, icons.get(timer.key())));
            if (cfg.eventCatalog.size() < EventTimers.MAX_EVENTS && !cfg.eventCatalog.containsKey(timer.key())) {
                cfg.eventCatalog.put(timer.key(), timer.name());
                discovered = true;
            }
            var stack = icons.get(timer.key());
            var model = stack.get(DataComponents.ITEM_MODEL);
            discovered |= cfg.rememberEventIcon(timer.key(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    model == null ? null : model.toString());
        }
        entries = next;
        checkedAt = now;
        if (discovered) {
            cfg.save();
        }
        return true;
    }

    static ItemStack eventIcon(ToolkitConfig cfg, String id) {
        var live = entries.get(id);
        if (live != null) return live.icon();
        var key = savedId(cfg.eventItem(id));
        if (key != null && BuiltInRegistries.ITEM.containsKey(key)) {
            var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(key));
            var model = savedId(cfg.eventModel(id));
            if (!stack.isEmpty() && model != null) stack.set(DataComponents.ITEM_MODEL, model);
            return stack;
        }
        live = cfg.eventAutoSync ? sharedEntries.get(id) : null;
        if (live != null && !live.icon().isEmpty()) return live.icon();
        if (EventTileLayout.TREASURE.equals(id)) return ToolkitTheme.iconStack(Items.CHEST);
        return ItemStack.EMPTY;
    }

    static boolean hasMissingIcons(ToolkitConfig cfg) {
        return cfg.eventCatalog.keySet().stream().anyMatch(id -> !EventTileLayout.TREASURE.equals(id)
                && eventIcon(cfg, id).isEmpty());
    }

    private static Identifier savedId(String id) { return id == null ? null : Identifier.tryParse(id); }

    static boolean refreshDue(long now) {
        long age = now - checkedAt;
        if (checkedAt <= 0 || age >= 120_000L) return true;
        return age >= 30_000L && entries.values().stream().map(Entry::timer)
                .anyMatch(t -> t.deadline() > 0 && t.remaining(now) == 0);
    }

    private static int step(Style style) { return style == Style.CARD ? 15 : 12; }
    private static int contentHeight(Style style, int rows) {
        return rows * step(style) + (style == Style.CARD ? 19 : 6);
    }

    private static List<Row> rows(ToolkitConfig cfg, long now) {
        var zone = ZoneId.systemDefault();
        var rows = new ArrayList<Row>();
        var readings = new HashMap<String, Reading>();
        if (cfg.eventAutoSync) sharedEntries.forEach((key, entry) -> {
            if (!SharedEventsFeed.isPersonal(key)) readings.put(key, new Reading(entry, sharedCheckedAt, true));
        });
        entries.forEach((key, entry) -> {
            var shared = readings.get(key);
            if (shared == null || EventTimers.preferLocal(entry.timer(), checkedAt, shared.timer(), sharedCheckedAt, now)) {
                readings.put(key, new Reading(entry, checkedAt, false));
            }
        });
        readings.values().stream().sorted(Comparator
                .comparing((Reading e) -> !e.active(now))
                .thenComparingLong(e -> e.timer().deadline() == 0 ? Long.MAX_VALUE : e.timer().deadline())
                .thenComparing(e -> e.timer().key())).forEach(entry -> {
            var timer = entry.timer();
            // The Treasure tile uses the original detailed widget below, not a second countdown row.
            if (EventTileLayout.TREASURE.equals(timer.key())) return;
            var pref = cfg.eventPreference(timer.key());
            var mode = pref.visibleMode();
            if (EventTimers.visible(mode, timer, entry.observed(), now, entry.shared())) {
                rows.add(new Row(timer.name(), EventTimers.display(timer, mode, entry.observed(), now, zone, entry.shared()),
                        pref.icon() ? eventIcon(cfg, timer.key()) : ItemStack.EMPTY, entry.active(now)));
            }
        });
        if (readings.isEmpty() && !cfg.treasureInEvents()) rows.add(new Row("Events", "Open /events", ItemStack.EMPTY, false));
        return rows;
    }

    private static int widest(Font font, List<Row> rows, boolean icons) {
        int max = 122;
        for (var r : rows) max = Math.max(max,
                ToolkitTheme.uiWidth(font, r.name(), .83f) + ToolkitTheme.uiWidth(font, r.value(), .83f) + (icons ? 34 : 19));
        return Math.min(max, 260);
    }

    private record Layout(List<Row> rows, int baseWidth, int eventWidth, int eventHeight, int omitted, float scale,
                          TreasureChestTracker.RenderBlock treasure) {
        int width() { return Math.max(eventWidth, treasure == null ? 0 : treasure.width()); }
        int gap() { return eventHeight > 0 && treasure != null && treasure.height() > 0 ? 5 : 0; }
        int height() { return eventHeight + gap() + (treasure == null ? 0 : treasure.height()); }
    }

    private static Layout layout(Minecraft mc, ToolkitConfig cfg, boolean preview) {
        var style = cfg.eventHudStyle;
        var list = preview ? PREVIEW : rows(cfg, System.currentTimeMillis());
        float scale = cfg.eventHudScale / 100f;
        int height = mc.getWindow().getGuiScaledHeight() - 4;
        var treasure = cfg.treasureInEvents() ? TreasureChestTracker.block(mc, preview, height) : null;
        int reserve = treasure != null && treasure.height() > 0 ? treasure.height() + 5 : 0;
        int available = (int) ((height - reserve) / scale);
        if (list.isEmpty() || available < contentHeight(style, 1))
            return new Layout(List.of(), 0, 0, 0, 0, scale, treasure);
        int omitted = 0;
        if (contentHeight(style, list.size()) > available) {
            int fit = Math.max(1, (available - contentHeight(style, 1)) / step(style));
            omitted = contentHeight(style, fit + 1) <= available ? list.size() - fit : 0;
            list = list.subList(0, fit);
        }
        int w = Math.min((int) ((mc.getWindow().getGuiScaledWidth() - 4) / scale), widest(mc.font, list, cfg.eventIcons));
        if (w < 70) return new Layout(List.of(), 0, 0, 0, 0, scale, treasure);
        return new Layout(list, w, (int) Math.ceil(w * scale),
                (int) Math.ceil(contentHeight(style, list.size() + (omitted > 0 ? 1 : 0)) * scale), omitted, scale, treasure);
    }

    static int width(Minecraft mc) { return layout(mc, ToolkitConfig.get(), true).width(); }
    static int height(Minecraft mc) { return layout(mc, ToolkitConfig.get(), true).height(); }

    static int x(Minecraft mc) { int w = width(mc); return left(mc, w, w); }
    static int y(Minecraft mc) { int h = height(mc); return top(mc, h, h); }
    private static int left(Minecraft mc, int w, int previewW) {
        var c = ToolkitConfig.get();
        int viewport = mc.getWindow().getGuiScaledWidth();
        return HudAnchor.resolveX(c.hudAnchor("events"), c.eventHudX, c.eventHudY, c.eventHudX,
                w, previewW, viewport, 2, 12);
    }
    private static int top(Minecraft mc, int h, int previewH) {
        var c = ToolkitConfig.get();
        return HudAnchor.resolveY(c.hudAnchor("events"), c.eventHudX, c.eventHudY, c.eventHudY,
                h, previewH, mc.getWindow().getGuiScaledHeight(), 2, 150);
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        if (!preview && !ShopFishTracker.available(mc)) return;
        var cfg = ToolkitConfig.get();
        var plan = layout(mc, cfg, preview);
        if (plan.height() == 0) return;
        var edit = !preview && HudAnchor.needsPreview(cfg.hudAnchor("events"), cfg.eventHudX, cfg.eventHudY)
                ? layout(mc, cfg, true) : plan;
        int x = left(mc, plan.width(), edit.width()), y = top(mc, plan.height(), edit.height());
        if (plan.eventHeight() > 0) {
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().scale(plan.scale(), plan.scale());
            draw(g, mc.font, plan.rows(), cfg.eventHudStyle, plan.baseWidth(), cfg.eventIcons, plan.omitted());
            g.pose().popMatrix();
        }
        if (plan.treasure() != null) {
            TreasureChestTracker.drawBlock(g, mc, plan.treasure(), x, y + plan.eventHeight() + plan.gap());
        }
    }

    static void preview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        int width = widest(mc.font, PREVIEW, icons);
        ToolkitTheme.previewStage(g, x, y, w, h, width, contentHeight(style, PREVIEW.size()), .45f, .95f,
                () -> draw(g, mc.font, PREVIEW, style, width, icons, 0));
    }

    private static String clip(Font font, String text, int maxWidth, float scale) {
        if (maxWidth < 7) return "";
        if (ToolkitTheme.uiWidth(font, text, scale) <= maxWidth) return text;
        int cut = text.length();
        while (cut > 0 && ToolkitTheme.uiWidth(font, text.substring(0, cut) + "…", scale) > maxWidth) {
            cut = text.offsetByCodePoints(cut, -1);
        }
        return text.substring(0, cut) + "…";
    }

    private static void draw(GuiGraphicsExtractor g, Font f, List<Row> rows, Style style, int width, boolean icons, int omitted) {
        int h = contentHeight(style, rows.size() + (omitted > 0 ? 1 : 0));
        if (style != Style.TEXT) ToolkitTheme.rounded(g, 0, 0, width, h, 5, style == Style.CARD ? 0xD5151820 : 0xA5151820);
        int y = style == Style.CARD ? 16 : 3;
        float s = .83f;
        boolean shadow = style == Style.TEXT;
        if (style == Style.CARD) {
            ToolkitTheme.drawBoldText(g, f, "Events", 7, 4, 0xFFF4F4F7, .85f, shadow);
            g.fill(6, 13, width - 6, 14, 0x35FFFFFF);
        }
        for (var row : rows) {
            if (icons && !row.icon().isEmpty()) ToolkitTheme.drawItem(g, row.icon(), 5, y, 10);
            int tx = icons ? 19 : 6;
            String value = clip(f, row.value(), width / 2, s);
            int right = width - 6 - ToolkitTheme.uiWidth(f, value, s);
            ToolkitTheme.drawText(g, f, clip(f, row.name(), right - tx - 7, s), tx, y + 1, 0xFFF4F4F7, s, shadow);
            ToolkitTheme.drawText(g, f, value, right, y + 1, row.active() ? 0xFF91E8B4 : 0xFFC9D2E5, s, shadow);
            y += step(style);
        }
        if (omitted > 0) ToolkitTheme.drawText(g, f, "+" + omitted + " more", 6, y + 1, 0xFFC9D2E5, s, shadow);
    }
}
