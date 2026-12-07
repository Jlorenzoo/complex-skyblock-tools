package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/** Reads only received chat and the open server menu. Never sends commands or clicks. */
public final class TreasureChestTracker {
    public enum Style {
        CARD("Unified card", "Sleek glass card with rarity accents"),
        CLEAN("Clean text", "Borderless shadowed telemetry"),
        COMPACT("Slim strips", "Borderless tinted rows"),
        MINIMAL("Compact badge", "Tight low-footprint summary"),
        CLASSIC("Classic card", "Original glass card");

        public final String label;
        public final String description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String value) {
            if (value == null) return CARD;
            return switch (value) {
                case "CLEAN" -> CLEAN;
                case "COMPACT" -> COMPACT;
                case "MINIMAL" -> MINIMAL;
                case "CLASSIC" -> CLASSIC;
                default -> CARD;
            };
        }
    }

    public static final TreasureChestState STATE = new TreasureChestState();
    private static Object connection, menu;
    private static long lastSeconds = -1;
    private static int ticks;

    private static final int BG_CARD = 0xC20C0F15;
    private static final int BG_STRIP = 0xA80C0F15;
    private static final int BORDER_GLASS = 0x26FFFFFF;
    private static final int DIVIDER = 0x1EFFFFFF;
    private static final int COLOR_GOLD = 0xFFF2C14E;
    private static final int COLOR_MYTHIC = 0xFFC084FC;
    private static final int COLOR_EPIC = 0xFFA78BFA;
    private static final int COLOR_RARE = 0xFF56CCF2;
    private static final int COLOR_COMMON = 0xFFD0D5DD;
    private static final int COLOR_MUTED = 0xFF9BA3B5;
    private static final int COLOR_VALUE = 0xFFF5F7FB;

    private static final float HEADER_SCALE = 0.88f;
    private static final float ROW_SCALE = 0.80f;
    private static final float MINIMAL_SCALE = 0.74f;
    private static final int ICON_SIZE = 10;

    private static ItemStack chestIcon, enderChestIcon, shardIcon, poolIcon;

    private static ItemStack chestIcon() { return chestIcon != null ? chestIcon : (chestIcon = new ItemStack(Items.CHEST)); }
    private static ItemStack enderChestIcon() { return enderChestIcon != null ? enderChestIcon : (enderChestIcon = new ItemStack(Items.ENDER_CHEST)); }
    private static ItemStack shardIcon() { return shardIcon != null ? shardIcon : (shardIcon = new ItemStack(Items.GOLD_NUGGET)); }
    private static ItemStack poolIcon() { return poolIcon != null ? poolIcon : (poolIcon = new ItemStack(Items.NETHER_STAR)); }

    public static void connection(Object current) {
        if (current != connection) {
            connection = current;
            STATE.reset();
            menu = null;
            lastSeconds = -1;
        }
    }

    public static void chat(String text) { STATE.accept(text, System.currentTimeMillis()); }

    public static void tick(Minecraft mc) {
        connection(mc.getConnection());
        if (++ticks % 10 != 0) return;
        if (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("treasure")) {
            menu = null;
            lastSeconds = -1;
            return;
        }
        if (menu != screen) {
            menu = screen;
            lastSeconds = -1;
        }
        readMenu(mc.player.containerMenu.slots.stream()
                .filter(slot -> slot.container != mc.player.getInventory())
                .map(slot -> slot.getItem()).toList(), System.currentTimeMillis());
    }

    static void readMenu(Iterable<ItemStack> stacks, long now) {
        for (var stack : stacks) {
            if (!TreasureChestState.clean(stack.getHoverName().getString()).equalsIgnoreCase("Next Chest Spawn")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                long s = TreasureChestState.menuSeconds(line.getString());
                if (s >= 0 && s != lastSeconds) {
                    STATE.sync(s, now);
                    lastSeconds = s;
                }
            }
        }
    }

    public static List<String> lines(boolean preview) {
        var c = ToolkitConfig.get();
        return preview
                ? List.of("Treasure · 0:55:37", "Mythic · Realm · 0–1/2 observed", "Rare · Tomb · 0/2 observed", "203 shards · unassigned", "Pool: Epic / Legendary / Mythic")
                : STATE.lines(System.currentTimeMillis(), c.treasureDetailsSeconds, c.treasureShowChests, c.treasureInferOpens, c.treasureLastThirtySeconds);
    }

    private static List<String> previewCardLines() {
        return List.of("Treasure · 0:55:37", "Mythic · Realm · 0–1/2", "Rare · Tomb · 0/2", "203 shards · unassigned");
    }

    public static int width(Minecraft mc, boolean preview) {
        var rows = lines(preview);
        if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get();
        float scale = (float) c.treasureScale;
        int maxBase = (int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / scale);
        int baseW = Math.min(maxBase, baseWidth(mc.font, rows, c.treasureHudStyle, c.treasureShowIcons));
        return (int) Math.ceil(baseW * scale);
    }

    public static int height(boolean preview) {
        var rows = lines(preview);
        if (rows.isEmpty()) return 0;
        var c = ToolkitConfig.get();
        return (int) Math.ceil(baseHeight(rows, c.treasureHudStyle) * c.treasureScale);
    }

    public static int x(Minecraft mc, boolean preview) {
        var c = ToolkitConfig.get();
        int w = width(mc, preview);
        return Math.clamp(c.treasureHudX < 0 ? mc.getWindow().getGuiScaledWidth() - w - 12 : c.treasureHudX,
                2, Math.max(2, mc.getWindow().getGuiScaledWidth() - w - 2));
    }

    public static int y(Minecraft mc, boolean preview) {
        return Math.clamp(ToolkitConfig.get().treasureHudY, 2,
                Math.max(2, mc.getWindow().getGuiScaledHeight() - height(preview) - 2));
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var rows = lines(preview);
        if (rows.isEmpty()) return;
        var c = ToolkitConfig.get();
        int x = x(mc, preview);
        int y = y(mc, preview);
        float scale = (float) c.treasureScale;
        int max = (int) Math.min(300, (mc.getWindow().getGuiScaledWidth() - 4) / scale);
        int w = Math.min(max, baseWidth(mc.font, rows, c.treasureHudStyle, c.treasureShowIcons));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        renderStyled(g, mc.font, rows, w, c.treasureHudStyle, c.treasureShowIcons, c.treasureBackground);
        g.pose().popMatrix();
    }

    /** Renders a live scaled preview of a Treasure HUD style inside a settings preview stage. */
    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style,
                                          int x, int y, int width, int height, boolean showIcons) {
        var rows = previewCardLines();
        int baseW = baseWidth(mc.font, rows, style, showIcons);
        int baseH = baseHeight(rows, style);
        float fit = Math.min((width - 8f) / Math.max(1, baseW), (height - 6f) / Math.max(1, baseH));
        fit = Math.clamp(fit, 0.35f, 0.92f);
        float drawX = x + (width - baseW * fit) / 2f;
        float drawY = y + (height - baseH * fit) / 2f;
        g.pose().pushMatrix();
        g.pose().translate(drawX, drawY);
        g.pose().scale(fit, fit);
        renderStyled(g, mc.font, rows, baseW, style, showIcons, true);
        g.pose().popMatrix();
    }

    private static int baseWidth(Font font, List<String> rows, Style style, boolean showIcons) {
        if (rows.isEmpty()) return 0;
        if (style == Style.CLASSIC) {
            return rows.stream().mapToInt(font::width).max().orElse(160);
        }
        int iconPad = showIcons ? 13 : 0;
        return switch (style) {
            case CARD -> {
                int max = 96;
                for (int i = 0; i < rows.size(); i++) {
                    float s = i == 0 ? HEADER_SCALE : ROW_SCALE;
                    int extra = i == 0 ? (12 + iconPad) : (16 + iconPad);
                    max = Math.max(max, (int) Math.ceil(font.width(rows.get(i)) * s) + extra);
                }
                yield max;
            }
            case CLEAN -> {
                int max = 80;
                for (int i = 0; i < rows.size(); i++) {
                    float s = i == 0 ? HEADER_SCALE : ROW_SCALE;
                    max = Math.max(max, (int) Math.ceil(font.width(rows.get(i)) * s) + iconPad + 6);
                }
                yield max;
            }
            case COMPACT -> {
                int max = 92;
                for (int i = 0; i < rows.size(); i++) {
                    float s = i == 0 ? HEADER_SCALE : ROW_SCALE;
                    max = Math.max(max, (int) Math.ceil(font.width(rows.get(i)) * s) + iconPad + 14);
                }
                yield max;
            }
            case MINIMAL -> {
                int max = 82;
                for (int i = 0; i < rows.size(); i++) {
                    float s = i == 0 ? 0.80f : MINIMAL_SCALE;
                    max = Math.max(max, (int) Math.ceil(font.width(rows.get(i)) * s) + (i == 0 && showIcons ? 12 : 0) + 12);
                }
                yield max;
            }
            case CLASSIC -> rows.stream().mapToInt(font::width).max().orElse(160);
        };
    }

    private static int baseHeight(List<String> rows, Style style) {
        int n = rows.size();
        if (n == 0) return 0;
        return switch (style) {
            case CARD -> 8 + 13 + (n > 1 ? 4 + (n - 1) * 12 : 0);
            case CLEAN -> n * 12;
            case COMPACT -> n * 13 + (n - 1) * 2;
            case MINIMAL -> 6 + 11 + (n > 1 ? (n - 1) * 10 : 0);
            case CLASSIC -> n * 12;
        };
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font font, List<String> rows, int w,
                                     Style style, boolean showIcons, boolean classicBg) {
        switch (style) {
            case CARD -> renderCard(g, font, rows, w, showIcons);
            case CLEAN -> renderClean(g, font, rows, w, showIcons);
            case COMPACT -> renderCompact(g, font, rows, w, showIcons);
            case MINIMAL -> renderMinimal(g, font, rows, w, showIcons);
            case CLASSIC -> renderClassic(g, font, rows, w, classicBg);
        }
    }

    private static void renderCard(GuiGraphicsExtractor g, Font font, List<String> rows, int w, boolean showIcons) {
        int h = baseHeight(rows, Style.CARD);
        ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD);
        ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, BORDER_GLASS);
        g.fill(4, 1, w - 4, 2, COLOR_GOLD);

        int hx = 6;
        if (showIcons) {
            drawScaledItem(g, chestIcon(), hx, 4, ICON_SIZE);
            hx += 13;
        }
        drawHeaderText(g, font, rows.getFirst(), hx, 5, w - hx - 6, HEADER_SCALE, false);
        if (rows.size() == 1) return;

        g.fill(6, 17, w - 6, 18, DIVIDER);
        int curY = 21;
        for (int i = 1; i < rows.size(); i++) {
            String line = rows.get(i);
            int accent = lineAccent(line);
            g.fill(6, curY + 1, 8, curY + 10, accent);
            int tx = 11;
            if (showIcons) {
                drawScaledItem(g, lineIcon(line), tx, curY, ICON_SIZE);
                tx += 13;
            }
            drawClippedText(g, font, line, tx, curY + 1.5f, w - tx - 5, lineColor(line), ROW_SCALE, false);
            curY += 12;
        }
    }

    private static void renderClean(GuiGraphicsExtractor g, Font font, List<String> rows, int w, boolean showIcons) {
        for (int i = 0; i < rows.size(); i++) {
            String line = rows.get(i);
            int y = i * 12;
            int tx = 0;
            if (showIcons) {
                drawScaledItem(g, i == 0 ? chestIcon() : lineIcon(line), tx, y + 1, ICON_SIZE);
                tx += 13;
            }
            if (i == 0) {
                drawHeaderText(g, font, line, tx, y + 2, w - tx, HEADER_SCALE, true);
            } else {
                drawClippedText(g, font, line, tx, y + 2f, w - tx, lineAccent(line), ROW_SCALE, true);
            }
        }
    }

    private static void renderCompact(GuiGraphicsExtractor g, Font font, List<String> rows, int w, boolean showIcons) {
        for (int i = 0; i < rows.size(); i++) {
            String line = rows.get(i);
            int top = i * 15;
            int accent = i == 0 ? COLOR_GOLD : lineAccent(line);
            ToolkitTheme.fillRound(g, 0, top, w, 13, 3, BG_STRIP);
            g.fill(1, top + 2, 3, top + 11, accent);
            int tx = 6;
            if (showIcons) {
                drawScaledItem(g, i == 0 ? chestIcon() : lineIcon(line), tx, top + 1, ICON_SIZE);
                tx += 13;
            }
            if (i == 0) {
                drawHeaderText(g, font, line, tx, top + 2.5f, w - tx - 5, HEADER_SCALE, false);
            } else {
                drawClippedText(g, font, line, tx, top + 3f, w - tx - 5, lineColor(line), ROW_SCALE, false);
            }
        }
    }

    private static void renderMinimal(GuiGraphicsExtractor g, Font font, List<String> rows, int w, boolean showIcons) {
        int h = baseHeight(rows, Style.MINIMAL);
        ToolkitTheme.fillRound(g, 0, 0, w, h, 3, 0xAC0C0F15);
        g.fill(1, 3, 3, h - 3, COLOR_GOLD);
        int hx = 6;
        if (showIcons) {
            drawScaledItem(g, chestIcon(), hx, 3, 9);
            hx += 11;
        }
        drawHeaderText(g, font, rows.getFirst(), hx, 3.5f, w - hx - 4, 0.80f, false);
        int curY = 14;
        for (int i = 1; i < rows.size(); i++) {
            String line = rows.get(i);
            drawClippedText(g, font, line, 6, curY + 1f, w - 10, lineAccent(line), MINIMAL_SCALE, false);
            curY += 10;
        }
    }

    private static void renderClassic(GuiGraphicsExtractor g, Font font, List<String> rows, int w, boolean background) {
        if (background) {
            BoosterHudOverlay.drawGlassCard(g, -5, -4, w + 10, rows.size() * 12 + 5,
                    BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
        }
        for (int i = 0; i < rows.size(); i++) {
            g.text(font, font.plainSubstrByWidth(rows.get(i), w), 0, i * 12, i == 0 ? 0xFFF4F5F7 : 0xFFD0D5DD, true);
        }
    }

    private static void drawHeaderText(GuiGraphicsExtractor g, Font font, String header, int x, float y,
                                       int maxW, float scale, boolean shadow) {
        int sep = header.indexOf(" · ");
        if (sep > 0 && sep + 3 < header.length()) {
            String title = header.substring(0, sep);
            String timer = header.substring(sep + 3);
            int timerW = (int) Math.ceil(font.width(timer) * scale);
            int titleMax = Math.max(16, maxW - timerW - 6);
            drawClippedText(g, font, title, x, y, titleMax, COLOR_GOLD, scale, shadow);
            drawScaledText(g, font, timer, x + Math.max(titleMax + 4, maxW - timerW), y, COLOR_VALUE, scale, shadow);
            return;
        }
        drawClippedText(g, font, header, x, y, maxW, COLOR_VALUE, scale, shadow);
    }

    private static int lineAccent(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.startsWith("mythic")) return COLOR_MYTHIC;
        if (lower.startsWith("legendary")) return COLOR_GOLD;
        if (lower.startsWith("epic")) return COLOR_EPIC;
        if (lower.startsWith("rare")) return COLOR_RARE;
        if (lower.contains("shard")) return COLOR_GOLD;
        if (lower.startsWith("pool:")) return COLOR_RARE;
        return COLOR_COMMON;
    }

    private static int lineColor(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.startsWith("pool:")) return COLOR_MUTED;
        return COLOR_VALUE;
    }

    private static ItemStack lineIcon(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("shard")) return shardIcon();
        if (lower.startsWith("pool:")) return poolIcon();
        if (lower.startsWith("mythic") || lower.startsWith("legendary") || lower.startsWith("epic")) return enderChestIcon();
        return chestIcon();
    }

    private static void drawClippedText(GuiGraphicsExtractor g, Font font, String text, int x, float y,
                                        int maxW, int color, float scale, boolean shadow) {
        String clipped = font.plainSubstrByWidth(text, Math.max(8, (int) (maxW / scale)));
        drawScaledText(g, font, clipped, x, y, color, scale, shadow);
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text, float x, float y,
                                       int color, float scale, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    private static void drawScaledItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int targetSize) {
        if (stack == null || stack.isEmpty()) return;
        float factor = targetSize / 16f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(factor, factor);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }
}
