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
    private static final float REWARD_SUFFIX_SCALE = 0.88f;
    private static final int REWARD_SUFFIX_GAP = 3;
    private static final String REWARD_SECTION_LABEL = "Opened";
    private static final List<HudRow> PREVIEW = List.of(
        new HudRow("Treasure · 0:55:37", null, null),
        new HudRow("Rare · Realm · 1, 2 or 3 left", Rarity.RARE, null),
        new HudRow("Epic · Tomb · 1, 2 or 3 left", Rarity.EPIC, null),
        new HudRow("Legendary · Tomb · 1 or 2 left", Rarity.LEGENDARY, null),
        new HudRow("Mythical · Realm · 1 or 2 left", Rarity.MYTHIC, null),
        new HudRow("110 shards", null, "(rare/epic)"),
        new HudRow("Pharaoh Sword", null, "(all)"));
    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BG_REWARD_GROUP = 0x7A0C0F15, BORDER_GLASS = 0x26FFFFFF, DIVIDER = 0x1EFFFFFF,
        COLOR_GOLD = 0xFFF2C14E, COLOR_MYTHIC = 0xFFC084FC, COLOR_LEGENDARY = 0xFFFFA34B, COLOR_EPIC = 0xFF9AB950, COLOR_RARE = 0xFF56CCF2,
        COLOR_COMMON = 0xFFD0D5DD, COLOR_MUTED = 0xFF9BA3B5, COLOR_VALUE = 0xFFF5F7FB,
        COLOR_REWARD_HEADER = 0xFF707A8E, COLOR_REWARD_TEXT = 0xFF8C95A6, COLOR_REWARD_SUFFIX = 0xFF646E80, COLOR_REWARD_ACCENT = 0x488C95A6;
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
        chat(message, message.getString());
    }

    static void chat(Component message, String textContent) {
        var reward = STATE.accept(textContent, System.currentTimeMillis());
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

    record RenderBlock(List<HudRow> rows, int baseWidth, int width, int height, float scale) {}
    private static final RenderBlock EMPTY_BLOCK = new RenderBlock(List.of(), 0, 0, 0, 1f);

    static RenderBlock block(Minecraft mc, boolean preview, int maxHeight) {
        var config = ToolkitConfig.get();
        var rows = rows(preview);
        if (rows.isEmpty() || maxHeight < 1) return EMPTY_BLOCK;
        float scale = (float) config.treasureScale;
        int available = (int) (maxHeight / scale);
        var style = config.treasureHudStyle;
        if (baseHeight(rows, style) > available) {
            var fitted = new ArrayList<>(rows);
            int i;
            // Keep the timer and the newest rewards on shorter screens.
            while (!fitted.isEmpty() && baseHeight(fitted, style) > available) {
                i = firstRewardIndex(fitted);
                fitted.remove(i >= 0 ? i : fitted.size() - 1);
            }
            rows = fitted;
        }
        if (rows.isEmpty()) return EMPTY_BLOCK;
        int w = Math.min((int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / scale),
                baseWidth(mc.font, rows, style, config.treasureShowIcons));
        if (w < 1) return EMPTY_BLOCK;
        return new RenderBlock(rows, w, (int) Math.ceil(w * scale), (int) Math.ceil(baseHeight(rows, style) * scale), scale);
    }

    private static RenderBlock screenBlock(Minecraft mc, boolean preview) {
        return block(mc, preview, mc.getWindow().getGuiScaledHeight() - 4);
    }

    public static int width(Minecraft mc, boolean preview) { return screenBlock(mc, preview).width(); }

    public static int height(boolean preview) { return screenBlock(Minecraft.getInstance(), preview).height(); }

    public static int x(Minecraft mc, boolean preview) {
        var c = ToolkitConfig.get();
        int sw = mc.getWindow().getGuiScaledWidth();
        int w = width(mc, preview);
        int pw = preview ? w : width(mc, true);
        return HudAnchor.resolveX(c.hudAnchor("treasure"), c.treasureHudX, c.treasureHudY, c.treasureHudX, w, pw, sw, 2, 12);
    }
    public static int y(Minecraft mc, boolean preview) {
        var c = ToolkitConfig.get();
        int sh = mc.getWindow().getGuiScaledHeight();
        int h = height(preview);
        int ph = preview ? h : height(true);
        return HudAnchor.resolveY(c.hudAnchor("treasure"), c.treasureHudX, c.treasureHudY, c.treasureHudY, h, ph, sh, 2, 2);
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var block = screenBlock(mc, preview);
        if (block.height() == 0) return;
        var cfg = ToolkitConfig.get();
        var pin = cfg.hudAnchor("treasure");
        int x = cfg.treasureHudX, y = cfg.treasureHudY;
        var editor = !preview && HudAnchor.needsPreview(pin, x, y) ? screenBlock(mc, true) : block;
        int left = HudAnchor.resolveX(pin, x, y, x, block.width(), editor.width(), g.guiWidth(), 2, 12);
        int top = HudAnchor.resolveY(pin, x, y, y, block.height(), editor.height(), g.guiHeight(), 2, 2);
        drawBlock(g, mc, block, left, top);
    }

    static void drawBlock(GuiGraphicsExtractor g, Minecraft mc, RenderBlock block, int x, int y) {
        if (block.height() == 0) return;
        var cfg = ToolkitConfig.get();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(block.scale(), block.scale());
        renderStyled(g, mc.font, block.rows(), block.baseWidth(), cfg.treasureHudStyle, cfg.treasureShowIcons, cfg.treasureBackground);
        g.pose().popMatrix();
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        var rows = PREVIEW;
        int bw = baseWidth(mc.font, rows, style, icons), bh = baseHeight(rows, style);
        ToolkitTheme.previewStage(g, x, y, w, h, Math.max(1, bw), Math.max(1, bh), 0.35f, 0.92f, () -> renderStyled(g, mc.font, rows, bw, style, icons, true));
    }

    private static int baseWidth(Font f, List<HudRow> rows, Style style, boolean icons) {
        if (rows.isEmpty()) return 0;
        int headerW = firstRewardIndex(rows) >= 0 ? (int) Math.ceil(f.width(REWARD_SECTION_LABEL) * 0.64f) + 20 : 0;
        if (style == Style.CLASSIC) {
            return Math.max(headerW, rows.stream().mapToInt(row -> textWidth(f, row, rowScale(style, row)) + (row.reward() ? (icons ? 12 : 4) : (icons ? 13 : 0))).max().orElse(160));
        }
        int max = Math.max(headerW, style == Style.CARD ? 96 : style == Style.COMPACT ? 92 : style == Style.MINIMAL ? 82 : 80);
        for (var row : rows) {
            float sc = rowScale(style, row);
            int ip = row.reward() ? (icons ? 10 : 0) : (icons ? (style == Style.MINIMAL ? 11 : 13) : 0);
            int pad = switch (style) {
                case CARD -> (row.timer() ? 12 : row.reward() ? 18 : 16) + ip;
                case CLEAN -> ip + (row.reward() ? 10 : 6);
                case COMPACT -> ip + (row.reward() ? 18 : 14);
                default -> ip + (row.reward() ? 14 : 12);
            };
            max = Math.max(max, textWidth(f, row, sc) + pad);
        }
        return max;
    }

    private static int firstRewardIndex(List<HudRow> rows) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).reward()) return i;
        return -1;
    }

    private static float rowScale(Style style, HudRow row) {
        if (row.timer()) return style == Style.CLASSIC ? 1.0f : style == Style.MINIMAL ? 0.80f : 0.88f;
        if (row.reward()) return switch (style) {
            case CLASSIC -> 0.78f;
            case MINIMAL -> 0.62f;
            default -> 0.68f;
        };
        return switch (style) {
            case CLASSIC -> 1.0f;
            case MINIMAL -> 0.76f;
            default -> 0.82f;
        };
    }

    private static int rewardRowHeight(Style style) {
        return switch (style) {
            case MINIMAL -> 8;
            case CLASSIC -> 10;
            default -> 9;
        };
    }

    private static int rowStep(Style style, HudRow row) {
        if (row.reward()) return rewardRowHeight(style);
        return switch (style) {
            case COMPACT -> 15;
            case MINIMAL -> 10;
            default -> 12;
        };
    }

    private static int rewardHeaderHeight(Style style) {
        return switch (style) {
            case MINIMAL -> 9;
            case CLEAN, CLASSIC -> 10;
            default -> 12;
        };
    }

    private static int textWidth(Font font, HudRow row, float scale) {
        int text = (int) Math.ceil(font.width(row.text()) * scale);
        if (!row.reward()) return text;
        return text + REWARD_SUFFIX_GAP + (int) Math.ceil(font.width(row.suffix()) * scale * REWARD_SUFFIX_SCALE);
    }

    private static int baseHeight(List<HudRow> rows, Style style) {
        int n = rows.size(); if (n == 0) return 0;
        boolean timer = rows.getFirst().timer();
        int firstReward = firstRewardIndex(rows);
        if (style == Style.CLASSIC) {
            int y = 0;
            for (int i = 0; i < n; i++) {
                if (i == firstReward) y += rewardHeaderHeight(style);
                y += rowStep(style, rows.get(i));
            }
            return y;
        }
        if (style == Style.CARD) {
            if (timer && n == 1) return 21;
            int y = timer ? 21 : 5;
            for (int i = timer ? 1 : 0; i < n; i++) {
                if (i == firstReward) y += rewardHeaderHeight(style);
                y += rowStep(style, rows.get(i));
            }
            return y + (timer ? 4 : 5);
        }
        if (style == Style.MINIMAL) {
            int y = 3;
            for (int i = 0; i < n; i++) {
                if (timer && i == 1) y += 2;
                if (i == firstReward) y += rewardHeaderHeight(style);
                y += rowStep(style, rows.get(i));
            }
            return y + (timer ? 2 : 5);
        }
        if (style == Style.COMPACT) {
            if (firstReward < 0) return n * 15 - 2;
            int y = firstReward * 15;
            int rewardCount = n - firstReward;
            return y + rewardHeaderHeight(style) + rewardCount * rewardRowHeight(style) + 2;
        }
        int y = 0;
        for (int i = 0; i < n; i++) {
            if (i == firstReward) y += rewardHeaderHeight(style);
            y += rowStep(style, rows.get(i));
        }
        return y;
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font f, List<HudRow> rows, int w, Style style, boolean icons, boolean classicBg) {
        int firstReward = firstRewardIndex(rows);
        if (style == Style.CLASSIC) {
            int h = baseHeight(rows, style);
            if (classicBg) BoosterHudOverlay.drawGlassCard(g, -5, -4, w + 10, h + 5, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
            int y = 0;
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (i == firstReward) {
                    if (i > 0) g.fill(0, y + 1, w, y + 2, DIVIDER);
                    ToolkitTheme.drawText(g, f, REWARD_SECTION_LABEL, 2, y + 3.5f, COLOR_REWARD_HEADER, 0.64f, true);
                    y += rewardHeaderHeight(style);
                }
                boolean reward = row.reward();
                int tx = reward ? (icons ? 12 : 3) : (icons ? 13 : 0);
                if (icons && !row.note()) ToolkitTheme.drawItem(g, lineIcon(row), reward ? 2 : 0, reward ? y : y - 1, reward ? 7 : 10);
                int color = row.timer() ? COLOR_VALUE : row.note() ? COLOR_MUTED : reward ? COLOR_REWARD_TEXT : COLOR_COMMON;
                drawRow(g, f, row, tx, reward ? y + 1f : y, w - tx, color, rowScale(style, row), true);
                y += rowStep(style, row);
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
                drawHeader(g, f, rows.getFirst().text(), hx, 5, w - hx - 6, rowScale(style, rows.getFirst()), false);
                if (rows.size() > 1) g.fill(6, 17, w - 6, 18, DIVIDER);
            }
            int y = timer ? 21 : 5;
            int rewardStep = rewardRowHeight(style);
            for (int i = timer ? 1 : 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (i == firstReward) {
                    if (i > 0) g.fill(8, y + 1, w - 8, y + 2, DIVIDER);
                    ToolkitTheme.drawText(g, f, REWARD_SECTION_LABEL, 10, y + 3.5f, COLOR_REWARD_HEADER, 0.62f, false);
                    y += rewardHeaderHeight(style);
                }
                if (row.reward()) {
                    if (i == firstReward) {
                        int span = (rows.size() - i) * rewardStep - 2;
                        g.fill(8, y + 1, 9, y + Math.max(6, span), COLOR_REWARD_ACCENT);
                    }
                    int tx = 13;
                    if (icons) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y + 1, 7); tx += 10; }
                    drawRow(g, f, row, tx, y + 1.5f, w - tx - 6, COLOR_REWARD_TEXT, rowScale(style, row), false);
                } else {
                    int tx = 11;
                    g.fill(6, y + 1, 8, y + 10, lineAccent(row));
                    if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y, 10); tx += 13; }
                    drawRow(g, f, row, tx, y + 1.5f, w - tx - 5, row.note() ? COLOR_MUTED : COLOR_VALUE, rowScale(style, row), false);
                }
                y += rowStep(style, row);
            }
            return;
        }
        if (style == Style.MINIMAL) {
            int h = baseHeight(rows, style);
            ToolkitTheme.fillRound(g, 0, 0, w, h, 3, 0xAC0C0F15);
            int y = 3;
            int rewardStep = rewardRowHeight(style);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (timer && i == 1) y += 2;
                if (i == firstReward) {
                    if (i > 0) g.fill(4, y, w - 4, y + 1, DIVIDER);
                    ToolkitTheme.drawText(g, f, REWARD_SECTION_LABEL, 6, y + 2f, COLOR_REWARD_HEADER, 0.56f, false);
                    y += rewardHeaderHeight(style);
                }
                if (row.reward()) {
                    if (i == firstReward) {
                        int span = (rows.size() - i) * rewardStep - 1;
                        g.fill(3, y + 1, 4, y + Math.max(5, span), COLOR_REWARD_ACCENT);
                    }
                    int tx = 7;
                    if (icons) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y + 0.5f, 6); tx += 9; }
                    drawRow(g, f, row, tx, y + 1f, w - tx - 4, COLOR_REWARD_TEXT, rowScale(style, row), false);
                } else {
                    int tx = 6;
                    g.fill(1, y, 3, y + 8, lineAccent(row));
                    if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y, 8); tx += 11; }
                    if (row.timer()) drawHeader(g, f, row.text(), tx, y + 0.5f, w - tx - 4, rowScale(style, row), false);
                    else drawRow(g, f, row, tx, y, w - tx - 4, row.note() ? COLOR_MUTED : COLOR_VALUE, rowScale(style, row), false);
                }
                y += rowStep(style, row);
            }
            return;
        }
        boolean clean = style == Style.CLEAN;
        int y = 0;
        int rewardStep = rewardRowHeight(style);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (i == firstReward) {
                if (!clean) {
                    int blockH = rewardHeaderHeight(style) + (rows.size() - i) * rewardStep + 2;
                    ToolkitTheme.fillRound(g, 2, y, w - 4, blockH, 3, BG_REWARD_GROUP);
                    g.fill(4, y + 3, 5, y + blockH - 3, COLOR_REWARD_ACCENT);
                    ToolkitTheme.drawText(g, f, REWARD_SECTION_LABEL, 8, y + 3f, COLOR_REWARD_HEADER, 0.62f, false);
                } else {
                    ToolkitTheme.drawText(g, f, REWARD_SECTION_LABEL, 3, y + 2f, COLOR_REWARD_HEADER, 0.64f, true);
                }
                y += rewardHeaderHeight(style);
            }
            if (row.reward()) {
                int tx = clean ? 3 : 8;
                if (icons) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y + 1, 7); tx += 10; }
                int maxW = w - tx - (clean ? 2 : 6);
                drawRow(g, f, row, tx, y + 1.5f, maxW, COLOR_REWARD_TEXT, rowScale(style, row), clean);
            } else {
                int tx = clean ? 0 : 6;
                if (!clean) {
                    ToolkitTheme.fillRound(g, 0, y, w, 13, 3, BG_STRIP);
                    g.fill(1, y + 2, 3, y + 11, lineAccent(row));
                }
                if (icons && !row.note()) { ToolkitTheme.drawItem(g, lineIcon(row), tx, y + 1, 10); tx += 13; }
                int maxW = w - tx - (clean ? 0 : 5);
                if (row.timer()) drawHeader(g, f, row.text(), tx, y + (clean ? 2f : 2.5f), maxW, rowScale(style, row), clean);
                else drawRow(g, f, row, tx, y + (clean ? 2f : 3f), maxW, row.note() ? COLOR_MUTED : clean && row.rarity() != null ? lineAccent(row) : COLOR_VALUE, rowScale(style, row), clean);
            }
            y += rowStep(style, row);
        }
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
        ToolkitTheme.drawText(g, f, row.suffix(), suffixX, suffixY, COLOR_REWARD_SUFFIX, suffixScale, shadow);
    }

    private static void drawClip(GuiGraphicsExtractor g, Font f, String text, int x, float y, int maxW, int color, float s, boolean shadow) {
        ToolkitTheme.drawText(g, f, f.plainSubstrByWidth(text, Math.max(8, (int) (maxW / s))), x, y, color, s, shadow);
    }
}
