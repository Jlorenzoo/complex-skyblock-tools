package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import com.skyblocktoolkit.TreasureChestState.HudRow;
import com.skyblocktoolkit.TreasureChestState.Rarity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;
import java.util.regex.Pattern;

/** Tracks treasure chest spawns, rewards, and countdown timer across server teleports. */
public final class TreasureChestTracker {
    public enum Style {
        CARD("Unified card", "Sleek glass card with rarity accents"),
        CLEAN("Clean text", "Borderless shadowed telemetry"),
        COMPACT("Slim strips", "Borderless tinted rows"),
        MINIMAL("Compact badge", "Tight low-footprint summary"),
        CLASSIC("Classic card", "Original glass card");
        public final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) { case "CLEAN" -> CLEAN; case "COMPACT" -> COMPACT; case "MINIMAL" -> MINIMAL; case "CLASSIC" -> CLASSIC; default -> CARD; };
        }
    }

    public static final TreasureChestState STATE = new TreasureChestState();
    private static Object connection, listener, menu;
    private static long lastSeconds = -1;
    private static int ticks;
    private static final float REWARD_SUFFIX_SCALE = 0.72f;
    private static final int REWARD_SUFFIX_GAP = 3;
    private static final List<HudRow> PREVIEW = List.of(
        new HudRow("Treasure · 0:55:37", null, null),
        new HudRow("Rare · Realm · 1, 2 or 3 left", Rarity.RARE, null),
        new HudRow("Epic · Tomb · 1, 2 or 3 left", Rarity.EPIC, null),
        new HudRow("Legendary · Tomb · 1 or 2 left", Rarity.LEGENDARY, null),
        new HudRow("Mythical · Realm · 1 or 2 left", Rarity.MYTHIC, null),
        new HudRow("110 shards", null, "(rare/epic)"),
        new HudRow("Pharaoh Sword", null, "(all)"));
    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BORDER_GLASS = 0x26FFFFFF, DIVIDER = 0x1EFFFFFF,
        COLOR_GOLD = 0xFFF2C14E, COLOR_MYTHIC = 0xFFC084FC, COLOR_LEGENDARY = 0xFFFFA34B, COLOR_EPIC = 0xFF9AB950, COLOR_RARE = 0xFF56CCF2,
        COLOR_COMMON = 0xFFD0D5DD, COLOR_MUTED = 0xFF9BA3B5, COLOR_VALUE = 0xFFF5F7FB;
    private static final Map<Rarity, ItemStack> SHULKER_ICONS = new EnumMap<>(Rarity.class);
    private static final Map<HudRow, ItemStack> REWARD_ICONS = new IdentityHashMap<>();
    private static final LinkedHashMap<String, ItemStack> TREASURE_MENU_ITEMS = new LinkedHashMap<>();
    private static final Pattern REWARD_QUANTITY = Pattern.compile("^\\d+ shards$");
    private static final Pattern ITEM_QUANTITY = Pattern.compile("\\s+\\d+[x×]$");
    private static ItemStack chestIcon() { return ToolkitTheme.iconStack(Items.CHEST); }
    private static ItemStack shardIcon() { return ToolkitTheme.iconStack(Items.GOLD_NUGGET); }

    public static void connection(Object current) {
        if (!Objects.equals(current, connection)) {
            connection = current;
            STATE.reset();
            REWARD_ICONS.clear();
            TREASURE_MENU_ITEMS.clear();
            menu = null;
            lastSeconds = -1;
        }
    }

    public static void session(Minecraft mc) {
        if (mc == null) return;
        connection(ServerSession.key(mc));
        Object currentListener = mc.getConnection();
        if (currentListener != listener) {
            listener = currentListener;
            menu = null;
            lastSeconds = -1;
        }
    }

    public static void chat(Component message) {
        var reward = STATE.accept(message.getString(), System.currentTimeMillis());
        if (reward == null) return;
        String name = rewardName(reward.text());
        Optional<ItemStack> linked = message.visit((style, text) -> {
            if (style.getHoverEvent() instanceof HoverEvent.ShowItem hover) {
                var stack = hover.item().create();
                if (!stack.isEmpty() && rewardName(stack.getHoverName().getString()).equals(name)) {
                    return Optional.of(stack.copyWithCount(1));
                }
            }
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        REWARD_ICONS.keySet().removeIf(row -> !STATE.retainsReward(row));
        REWARD_ICONS.put(reward, linked.orElseGet(() -> TREASURE_MENU_ITEMS.getOrDefault(name, ItemStack.EMPTY)));
    }

    private static String rewardName(String text) {
        String cleaned = TreasureChestState.clean(text.replace('’', '\'')).toLowerCase(Locale.ROOT);
        String name = ITEM_QUANTITY.matcher(cleaned).replaceFirst("");
        if (REWARD_QUANTITY.matcher(name).matches() || name.equals("gold shards")) return "gold shard";
        return name;
    }

    public static void tick(Minecraft mc) {
        session(mc);
        if (++ticks % 10 != 0) return;
        long now = System.currentTimeMillis();
        if (mc.player == null) {
            menu = null;
            lastSeconds = -1;
            return;
        }
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen
                && screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("treasure")) {
            if (menu != screen) { menu = screen; lastSeconds = -1; }
            var stacks = mc.player.containerMenu.slots.stream().filter(s -> s.container != mc.player.getInventory()).map(s -> s.getItem()).toList();
            readMenu(stacks, now);
            if (REWARD_ICONS.containsValue(ItemStack.EMPTY)) readRewardItems(stacks, now);
        } else {
            menu = null;
            lastSeconds = -1;
        }
        if (REWARD_ICONS.containsValue(ItemStack.EMPTY)) readRewardItems(mc.player.getInventory().getNonEquipmentItems(), now);
    }

    static void readRewardItems(Iterable<ItemStack> stacks, long now) {
        var visible = STATE.hudRows(now, ToolkitConfig.get().treasureDetailsSeconds, true, true, true);
        var missing = new HashMap<String, List<HudRow>>();
        for (var row : visible) {
            if (row.reward() && REWARD_ICONS.get(row) == ItemStack.EMPTY) {
                missing.computeIfAbsent(rewardName(row.text()), name -> new ArrayList<>()).add(row);
            }
        }
        if (missing.isEmpty()) return;
        for (var stack : stacks) {
            if (stack.isEmpty()) continue;
            var matching = missing.remove(rewardName(stack.getHoverName().getString()));
            if (matching != null) {
                var icon = stack.copyWithCount(1);
                for (var row : matching) REWARD_ICONS.put(row, icon);
            }
            if (missing.isEmpty()) return;
        }
    }

    static boolean readBackgroundMenu(Iterable<ItemStack> stacks, long now) {
        lastSeconds = -1;
        boolean synced = readMenu(stacks, now);
        lastSeconds = -1;
        if (REWARD_ICONS.containsValue(ItemStack.EMPTY)) readRewardItems(stacks, now);
        return synced;
    }

    static boolean readMenu(Iterable<ItemStack> stacks, long now) {
        boolean synced = false;
        for (var stack : stacks) {
            if (stack.isEmpty()) continue;
            String name = rewardName(stack.getHoverName().getString());
            if (!name.equals("next chest spawn")) {
                if (stack.has(DataComponents.CUSTOM_NAME) && !TREASURE_MENU_ITEMS.containsKey(name)) {
                    if (TREASURE_MENU_ITEMS.size() == 96) TREASURE_MENU_ITEMS.pollFirstEntry();
                    TREASURE_MENU_ITEMS.put(name, stack.copyWithCount(1));
                }
                continue;
            }
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                String text = line.getString();
                if (TreasureChestState.isMenuSpawned(text)) {
                    STATE.syncSpawned();
                    lastSeconds = -1;
                    synced = true;
                    continue;
                }
                long s = TreasureChestState.menuSeconds(text);
                if (s >= 0) {
                    if (s != lastSeconds) { STATE.sync(s, now); lastSeconds = s; }
                    synced = true;
                }
            }
        }
        return synced;
    }

    public static List<String> lines(boolean preview) {
        return rows(preview).stream().map(HudRow::displayText).toList();
    }

    private static List<HudRow> rows(boolean preview) {
        var c = ToolkitConfig.get();
        if (preview) return PREVIEW;
        var list = STATE.hudRows(System.currentTimeMillis(), c.treasureDetailsSeconds, c.treasureShowChests, c.treasureInferOpens, c.treasureLastThirtySeconds);
        if (!STATE.isSynced() && c.treasureAutoSync && BackgroundTreasureMenu.isSyncingOrPending() && !list.isEmpty() && list.getFirst().timer()) {
            var updated = new ArrayList<>(list);
            updated.set(0, new HudRow("Treasure · syncing...", null, null));
            return updated;
        }
        return list;
    }

    private static List<HudRow> fittedRows(Minecraft mc, boolean preview) {
        var rows = rows(preview);
        var config = ToolkitConfig.get();
        int available = (int) ((mc.getWindow().getGuiScaledHeight() - 4) / config.treasureScale);
        int excess = baseHeight(rows, config.treasureHudStyle) - available;
        if (excess <= 0 || rows.isEmpty() || !rows.getLast().reward()) return rows;

        int firstReward = rows.size() - 1;
        while (firstReward > 0 && rows.get(firstReward - 1).reward()) firstReward--;
        int omitted = Math.min(rows.size() - firstReward, Math.ceilDiv(excess, rowHeight(config.treasureHudStyle)));
        var fitted = new ArrayList<>(rows.subList(0, firstReward));
        fitted.addAll(rows.subList(firstReward + omitted, rows.size()));
        return fitted;
    }

    public static int width(Minecraft mc, boolean preview) {
        var rows = fittedRows(mc, preview); if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get(); float s = (float) c.treasureScale;
        return (int) Math.ceil(Math.min((int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / s), baseWidth(mc.font, rows, c.treasureHudStyle, c.treasureShowIcons)) * s);
    }
    public static int height(boolean preview) {
        var rows = fittedRows(Minecraft.getInstance(), preview); if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get();
        return (int) Math.ceil(baseHeight(rows, c.treasureHudStyle) * c.treasureScale);
    }
    public static int x(Minecraft mc, boolean preview) {
        var c = ToolkitConfig.get();
        int sw = mc.getWindow().getGuiScaledWidth();
        int w = width(mc, preview);
        int pw = preview ? w : width(mc, true);
        return HudAnchor.x(c.treasureHudX, w, pw, sw, 2, 12);
    }
    public static int y(Minecraft mc, boolean preview) {
        int sh = mc.getWindow().getGuiScaledHeight();
        int h = height(preview);
        int ph = preview ? h : height(true);
        return HudAnchor.y(ToolkitConfig.get().treasureHudY, h, ph, sh, 2);
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var rows = fittedRows(mc, preview); if (rows.isEmpty()) return;
        var c = ToolkitConfig.get(); float s = (float) c.treasureScale;
        int w = Math.min((int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / s), baseWidth(mc.font, rows, c.treasureHudStyle, c.treasureShowIcons));
        g.pose().pushMatrix(); g.pose().translate(x(mc, preview), y(mc, preview)); g.pose().scale(s, s);
        renderStyled(g, mc.font, rows, w, c.treasureHudStyle, c.treasureShowIcons, c.treasureBackground);
        g.pose().popMatrix();
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        var rows = PREVIEW;
        int bw = baseWidth(mc.font, rows, style, icons), bh = baseHeight(rows, style);
        ToolkitTheme.previewStage(g, x, y, w, h, Math.max(1, bw), Math.max(1, bh), 0.35f, 0.92f, () -> renderStyled(g, mc.font, rows, bw, style, icons, true));
    }

    private static int baseWidth(Font f, List<HudRow> rows, Style style, boolean icons) {
        if (rows.isEmpty()) return 0;
        if (style == Style.CLASSIC) return rows.stream().mapToInt(row -> textWidth(f, row, 1)).max().orElse(160) + (icons ? 13 : 0);
        int ip = icons ? 13 : 0, max = style == Style.CARD ? 96 : style == Style.COMPACT ? 92 : style == Style.MINIMAL ? 82 : 80;
        for (var row : rows) {
            float sc = style == Style.MINIMAL ? (row.timer() ? 0.80f : 0.74f) : (row.timer() ? 0.88f : 0.80f);
            int pad = switch (style) { case CARD -> (row.timer() ? 12 : 16) + ip; case CLEAN -> ip + 6; case COMPACT -> ip + 14; default -> (icons ? 11 : 0) + 12; };
            max = Math.max(max, textWidth(f, row, sc) + pad);
        }
        return max;
    }

    private static int textWidth(Font font, HudRow row, float scale) {
        int text = (int) Math.ceil(font.width(row.text()) * scale);
        if (!row.reward()) return text;
        return text + REWARD_SUFFIX_GAP + (int) Math.ceil(font.width(row.suffix()) * scale * REWARD_SUFFIX_SCALE);
    }

    private static int rowHeight(Style style) {
        return switch (style) {
            case COMPACT -> 15;
            case MINIMAL -> 10;
            default -> 12;
        };
    }

    private static int baseHeight(List<HudRow> rows, Style style) {
        int n = rows.size(); if (n == 0) return 0;
        boolean timer = rows.getFirst().timer();
        return switch (style) {
            case CARD -> timer ? 21 + (n > 1 ? 4 + (n - 1) * 12 : 0) : 10 + n * 12;
            case COMPACT -> n * 15 - 2;
            case MINIMAL -> (timer ? 7 : 8) + n * 10;
            default -> n * 12;
        };
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font f, List<HudRow> rows, int w, Style style, boolean icons, boolean classicBg) {
        if (style == Style.CLASSIC) {
            if (classicBg) BoosterHudOverlay.drawGlassCard(g, -5, -4, w + 10, rows.size() * 12 + 5, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
            int tx = icons ? 13 : 0;
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (icons && !row.note()) ToolkitTheme.drawItem(g, lineIcon(row), 0, i * 12 - 1, 10);
                drawRow(g, f, row, tx, i * 12, w - tx, row.timer() ? COLOR_VALUE : row.note() ? COLOR_MUTED : COLOR_COMMON, 1, true);
            }
            return;
        }
        boolean timer = rows.getFirst().timer();
        if (style == Style.CARD) {
            int h = baseHeight(rows, style);
            ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD); ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, BORDER_GLASS);
            g.fill(4, 1, w - 4, 2, COLOR_GOLD);
            if (timer) {
                int hx = 6;
                if (icons) { ToolkitTheme.drawItem(g, chestIcon(), hx, 4, 10); hx += 13; }
                drawHeader(g, f, rows.getFirst().text(), hx, 5, w - hx - 6, 0.88f, false);
                if (rows.size() > 1) g.fill(6, 17, w - 6, 18, DIVIDER);
            }
            for (int i = timer ? 1 : 0; i < rows.size(); i++) {
                var row = rows.get(i);
                int cy = (timer ? 9 : 5) + i * 12, tx = 11;
                int span = accentSpan(rows, i, 12);
                if (span >= 0) g.fill(6, cy + 1, 8, cy + 10 + span, lineAccent(row));
                if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, cy, 10); tx += 13; }
                drawRow(g, f, row, tx, cy + 1.5f, w - tx - 5, row.note() ? COLOR_MUTED : COLOR_VALUE, 0.80f, false);
            }
            return;
        }
        if (style == Style.MINIMAL) {
            int h = baseHeight(rows, style);
            ToolkitTheme.fillRound(g, 0, 0, w, h, 3, 0xAC0C0F15);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                int top = (timer && i != 0 ? 5 : 3) + i * 10, tx = 6;
                int span = accentSpan(rows, i, 10);
                if (span >= 0) g.fill(1, top, 3, top + 8 + span, lineAccent(row));
                if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, top, 8); tx += 11; }
                if (row.timer()) drawHeader(g, f, row.text(), tx, top + 0.5f, w - tx - 4, 0.80f, false);
                else drawRow(g, f, row, tx, top, w - tx - 4, row.note() ? COLOR_MUTED : COLOR_VALUE, 0.74f, false);
            }
            return;
        }
        boolean clean = style == Style.CLEAN;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int top = i * (clean ? 12 : 15), tx = clean ? 0 : 6;
            if (!clean) {
                int span = accentSpan(rows, i, 15);
                if (span >= 0) {
                    ToolkitTheme.fillRound(g, 0, top, w, 13 + span, 3, BG_STRIP);
                    g.fill(1, top + 2, 3, top + 11 + span, lineAccent(row));
                }
            }
            if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, top + 1, 10); tx += 13; }
            int maxW = w - tx - (clean ? 0 : 5);
            if (row.timer()) drawHeader(g, f, row.text(), tx, top + (clean ? 2f : 2.5f), maxW, 0.88f, clean);
            else drawRow(g, f, row, tx, top + (clean ? 2f : 3f), maxW, row.note() ? COLOR_MUTED : clean && row.rarity() != null ? lineAccent(row) : COLOR_VALUE, 0.80f, clean);
        }
    }

    // All reward rows share one continuous border.
    private static int accentSpan(List<HudRow> rows, int index, int rowHeight) {
        if (!rows.get(index).reward()) return 0;
        if (index > 0 && rows.get(index - 1).reward()) return -1;
        return (rows.size() - index - 1) * rowHeight;
    }

    private static void drawHeader(GuiGraphicsExtractor g, Font f, String h, int x, float y, int maxW, float s, boolean shadow) {
        int sep = h.indexOf(" · ");
        if (sep > 0 && sep + 3 < h.length()) {
            String t = h.substring(0, sep), tm = h.substring(sep + 3);
            int tw = (int) Math.ceil(f.width(tm) * s), tmax = Math.max(16, maxW - tw - 6);
            int valueColor = "Spawned".equals(tm) ? ToolkitTheme.MONEY_TIMER : COLOR_VALUE;
            drawClip(g, f, t, x, y, tmax, COLOR_GOLD, s, shadow);
            ToolkitTheme.drawText(g, f, tm, x + Math.max(tmax + 4, maxW - tw), y, valueColor, s, shadow);
            return;
        }
        drawClip(g, f, h, x, y, maxW, COLOR_VALUE, s, shadow);
    }

    private static int lineAccent(HudRow row) {
        if (row.timer()) return COLOR_GOLD;
        if (row.reward() || row.note()) return COLOR_COMMON;
        return switch (row.rarity()) {
            case RARE -> COLOR_RARE;
            case EPIC -> COLOR_EPIC;
            case LEGENDARY -> COLOR_LEGENDARY;
            case MYTHIC -> COLOR_MYTHIC;
        };
    }

    static ItemStack lineIcon(HudRow row) {
        if (row.rarity() != null) {
            ItemStack cached = SHULKER_ICONS.get(row.rarity());
            if (cached != null && !cached.isEmpty()) return cached;
            String itemId = switch (row.rarity()) {
                case RARE -> "cyan_shulker_box";
                case EPIC -> "green_shulker_box";
                case LEGENDARY -> "orange_shulker_box";
                case MYTHIC -> "purple_shulker_box";
            };
            ItemStack stack = ToolkitTheme.iconStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(itemId)));
            if (!stack.isEmpty()) SHULKER_ICONS.put(row.rarity(), stack);
            return stack;
        }
        if (row.reward()) {
            var icon = REWARD_ICONS.get(row);
            if (icon != null && !icon.isEmpty()) return icon;
            if (row.text().endsWith(" shards")) return shardIcon();
        }
        return chestIcon();
    }

    private static void drawRow(GuiGraphicsExtractor g, Font f, HudRow row, int x, float y, int maxW, int color, float scale, boolean shadow) {
        if (!row.reward()) {
            drawClip(g, f, row.text(), x, y, maxW, color, scale, shadow);
            return;
        }
        float suffixScale = scale * REWARD_SUFFIX_SCALE;
        int suffixWidth = (int) Math.ceil(f.width(row.suffix()) * suffixScale);
        int itemWidth = maxW - suffixWidth - REWARD_SUFFIX_GAP;
        if (itemWidth < 16) {
            drawClip(g, f, row.text(), x, y, maxW, color, scale, shadow);
            return;
        }
        String item = f.plainSubstrByWidth(row.text(), (int) (itemWidth / scale));
        ToolkitTheme.drawText(g, f, item, x, y, color, scale, shadow);
        int suffixX = x + (int) Math.ceil(f.width(item) * scale) + REWARD_SUFFIX_GAP;
        float suffixY = y + (f.lineHeight - 2) * (scale - suffixScale);
        ToolkitTheme.drawText(g, f, row.suffix(), suffixX, suffixY, COLOR_MUTED, suffixScale, shadow);
    }

    private static void drawClip(GuiGraphicsExtractor g, Font f, String text, int x, float y, int maxW, int color, float s, boolean shadow) {
        ToolkitTheme.drawText(g, f, f.plainSubstrByWidth(text, Math.max(8, (int) (maxW / s))), x, y, color, s, shadow);
    }
}
