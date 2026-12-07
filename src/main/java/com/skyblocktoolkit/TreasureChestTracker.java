package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;

/** Reads only received chat and the open server menu. Never sends commands or clicks. */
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
    private static Object connection, menu;
    private static long lastSeconds = -1;
    private static int ticks;
    private static final String POSSIBLE_REWARD = "Possible:";
    private static final List<String> PREVIEW = List.of("Treasure · 0:55:37", "Epic · Tomb · 1 or 2 left",
        "Rare · Realm · 1 or 2 left", "Mythic · Realm · 1 left", "150 shards", "Possible: Epic Tomb / Rare Realm");
    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BORDER_GLASS = 0x26FFFFFF, DIVIDER = 0x1EFFFFFF,
        COLOR_GOLD = 0xFFF2C14E, COLOR_MYTHIC = 0xFFC084FC, COLOR_EPIC = 0xFFA78BFA, COLOR_RARE = 0xFF56CCF2,
        COLOR_COMMON = 0xFFD0D5DD, COLOR_MUTED = 0xFF9BA3B5, COLOR_VALUE = 0xFFF5F7FB;
    private static ItemStack chestIcon, enderChestIcon, shardIcon, poolIcon;

    private static ItemStack chestIcon() { return chestIcon != null ? chestIcon : (chestIcon = new ItemStack(Items.CHEST)); }
    private static ItemStack enderChestIcon() { return enderChestIcon != null ? enderChestIcon : (enderChestIcon = new ItemStack(Items.ENDER_CHEST)); }
    private static ItemStack shardIcon() { return shardIcon != null ? shardIcon : (shardIcon = new ItemStack(Items.GOLD_NUGGET)); }
    private static ItemStack poolIcon() { return poolIcon != null ? poolIcon : (poolIcon = new ItemStack(Items.NETHER_STAR)); }

    public static void connection(Object current) {
        if (current != connection) { connection = current; STATE.reset(); menu = null; lastSeconds = -1; }
    }
    public static void chat(String text) { STATE.accept(text, System.currentTimeMillis()); }

    public static void tick(Minecraft mc) {
        connection(mc.getConnection());
        if (++ticks % 10 != 0) return;
        if (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("treasure")) {
            menu = null; lastSeconds = -1; return;
        }
        if (menu != screen) { menu = screen; lastSeconds = -1; }
        readMenu(mc.player.containerMenu.slots.stream().filter(s -> s.container != mc.player.getInventory()).map(s -> s.getItem()).toList(), System.currentTimeMillis());
    }

    static void readMenu(Iterable<ItemStack> stacks, long now) {
        for (var stack : stacks) {
            if (!TreasureChestState.clean(stack.getHoverName().getString()).equalsIgnoreCase("Next Chest Spawn")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                long s = TreasureChestState.menuSeconds(line.getString());
                if (s >= 0 && s != lastSeconds) { STATE.sync(s, now); lastSeconds = s; }
            }
        }
    }

    public static List<String> lines(boolean preview) {
        var c = ToolkitConfig.get();
        return preview ? PREVIEW
                : STATE.lines(System.currentTimeMillis(), c.treasureDetailsSeconds, c.treasureShowChests, c.treasureInferOpens, c.treasureLastThirtySeconds);
    }

    public static int width(Minecraft mc, boolean preview) {
        var rows = lines(preview); if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get(); float s = (float) c.treasureScale;
        return (int) Math.ceil(Math.min((int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / s), baseWidth(mc.font, rows, c.treasureHudStyle, c.treasureShowIcons)) * s);
    }
    public static int height(boolean preview) {
        var rows = lines(preview); if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get();
        return (int) Math.ceil(baseHeight(rows, c.treasureHudStyle) * c.treasureScale);
    }
    public static int x(Minecraft mc, boolean preview) {
        var c = ToolkitConfig.get(); int w = width(mc, preview);
        return Math.clamp(c.treasureHudX < 0 ? mc.getWindow().getGuiScaledWidth() - w - 12 : c.treasureHudX, 2, Math.max(2, mc.getWindow().getGuiScaledWidth() - w - 2));
    }
    public static int y(Minecraft mc, boolean preview) {
        return Math.clamp(ToolkitConfig.get().treasureHudY, 2, Math.max(2, mc.getWindow().getGuiScaledHeight() - height(preview) - 2));
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var rows = lines(preview); if (rows.isEmpty()) return;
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

    private static int baseWidth(Font f, List<String> rows, Style style, boolean icons) {
        if (rows.isEmpty()) return 0;
        if (style == Style.CLASSIC) return rows.stream().mapToInt(f::width).max().orElse(160);
        int ip = icons ? 13 : 0, max = style == Style.CARD ? 96 : style == Style.COMPACT ? 92 : style == Style.MINIMAL ? 82 : 80;
        for (int i = 0; i < rows.size(); i++) {
            float sc = style == Style.MINIMAL ? (i == 0 ? 0.80f : 0.74f) : (i == 0 ? 0.88f : 0.80f);
            int pad = switch (style) { case CARD -> (i == 0 ? 12 : 16) + ip; case CLEAN -> ip + 6; case COMPACT -> ip + 14; default -> (i == 0 && icons ? 12 : 0) + 12; };
            max = Math.max(max, (int) Math.ceil(f.width(rows.get(i)) * sc) + pad);
        }
        return max;
    }

    private static int baseHeight(List<String> rows, Style style) {
        int n = rows.size(); if (n == 0) return 0;
        return switch (style) {
            case CARD -> 21 + (n > 1 ? 4 + (n - 1) * 12 : 0);
            case COMPACT -> n * 15 - 2;
            case MINIMAL -> 17 + (n > 1 ? (n - 1) * 10 : 0);
            default -> n * 12;
        };
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font f, List<String> rows, int w, Style style, boolean icons, boolean classicBg) {
        if (style == Style.CLASSIC) {
            if (classicBg) BoosterHudOverlay.drawGlassCard(g, -5, -4, w + 10, rows.size() * 12 + 5, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
            for (int i = 0; i < rows.size(); i++) g.text(f, f.plainSubstrByWidth(rows.get(i), w), 0, i * 12, i == 0 ? 0xFFF4F5F7 : 0xFFD0D5DD, true);
            return;
        }
        if (style == Style.CARD) {
            int h = baseHeight(rows, style);
            ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD); ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, BORDER_GLASS);
            g.fill(4, 1, w - 4, 2, COLOR_GOLD);
            int hx = 6; if (icons) { ToolkitTheme.drawItem(g, chestIcon(), hx, 4, 10); hx += 13; }
            drawHeader(g, f, rows.getFirst(), hx, 5, w - hx - 6, 0.88f, false);
            if (rows.size() == 1) return;
            g.fill(6, 17, w - 6, 18, DIVIDER);
            for (int i = 1; i < rows.size(); i++) {
                String line = rows.get(i); int cy = 21 + (i - 1) * 12, tx = 11;
                g.fill(6, cy + 1, 8, cy + 10, lineAccent(line));
                if (icons) { ToolkitTheme.drawItem(g, lineIcon(line), tx, cy, 10); tx += 13; }
                drawClip(g, f, line, tx, cy + 1.5f, w - tx - 5, line.startsWith(POSSIBLE_REWARD) ? COLOR_MUTED : COLOR_VALUE, 0.80f, false);
            }
            return;
        }
        if (style == Style.MINIMAL) {
            int h = baseHeight(rows, style);
            ToolkitTheme.fillRound(g, 0, 0, w, h, 3, 0xAC0C0F15); g.fill(1, 3, 3, h - 3, COLOR_GOLD);
            int hx = 6; if (icons) { ToolkitTheme.drawItem(g, chestIcon(), hx, 3, 9); hx += 11; }
            drawHeader(g, f, rows.getFirst(), hx, 3.5f, w - hx - 4, 0.80f, false);
            for (int i = 1; i < rows.size(); i++) drawClip(g, f, rows.get(i), 6, 15 + (i - 1) * 10, w - 10, lineAccent(rows.get(i)), 0.74f, false);
            return;
        }
        boolean clean = style == Style.CLEAN;
        for (int i = 0; i < rows.size(); i++) {
            String line = rows.get(i); int top = i * (clean ? 12 : 15), tx = clean ? 0 : 6;
            if (!clean) { ToolkitTheme.fillRound(g, 0, top, w, 13, 3, BG_STRIP); g.fill(1, top + 2, 3, top + 11, i == 0 ? COLOR_GOLD : lineAccent(line)); }
            if (icons) { ToolkitTheme.drawItem(g, i == 0 ? chestIcon() : lineIcon(line), tx, top + 1, 10); tx += 13; }
            int maxW = w - tx - (clean ? 0 : 5);
            if (i == 0) drawHeader(g, f, line, tx, top + (clean ? 2f : 2.5f), maxW, 0.88f, clean);
            else drawClip(g, f, line, tx, top + (clean ? 2f : 3f), maxW, clean ? lineAccent(line) : (line.startsWith(POSSIBLE_REWARD) ? COLOR_MUTED : COLOR_VALUE), 0.80f, clean);
        }
    }

    private static void drawHeader(GuiGraphicsExtractor g, Font f, String h, int x, float y, int maxW, float s, boolean shadow) {
        int sep = h.indexOf(" · ");
        if (sep > 0 && sep + 3 < h.length()) {
            String t = h.substring(0, sep), tm = h.substring(sep + 3);
            int tw = (int) Math.ceil(f.width(tm) * s), tmax = Math.max(16, maxW - tw - 6);
            drawClip(g, f, t, x, y, tmax, COLOR_GOLD, s, shadow);
            ToolkitTheme.drawText(g, f, tm, x + Math.max(tmax + 4, maxW - tw), y, COLOR_VALUE, s, shadow);
            return;
        }
        drawClip(g, f, h, x, y, maxW, COLOR_VALUE, s, shadow);
    }

    private static int lineAccent(String l) {
        String s = l.toLowerCase(Locale.ROOT);
        if (s.startsWith("mythic")) return COLOR_MYTHIC;
        if (s.startsWith("legendary") || s.contains("shard")) return COLOR_GOLD;
        if (s.startsWith("epic")) return COLOR_EPIC;
        if (s.startsWith("rare") || l.startsWith(POSSIBLE_REWARD)) return COLOR_RARE;
        return COLOR_COMMON;
    }

    private static ItemStack lineIcon(String l) {
        String s = l.toLowerCase(Locale.ROOT);
        if (s.contains("shard")) return shardIcon();
        if (l.startsWith(POSSIBLE_REWARD)) return poolIcon();
        if (s.startsWith("mythic") || s.startsWith("legendary") || s.startsWith("epic")) return enderChestIcon();
        return chestIcon();
    }

    private static void drawClip(GuiGraphicsExtractor g, Font f, String text, int x, float y, int maxW, int color, float s, boolean shadow) {
        ToolkitTheme.drawText(g, f, f.plainSubstrByWidth(text, Math.max(8, (int) (maxW / s))), x, y, color, s, shadow);
    }
}
