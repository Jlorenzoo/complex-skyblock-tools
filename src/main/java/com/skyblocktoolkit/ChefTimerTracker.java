package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;

/**
 * Tracks per-island Chef menu interactions and deposit confirmations, runs
 * independent countdown timers that persist across server teleports, fires
 * completion popups/sounds, and renders the styled, scalable Chef HUD.
 */
public final class ChefTimerTracker {
    public enum Style {
        CARD("Unified card", "Sleek glass card with slim progress bars"),
        PILL("Floating pills", "Borderless rounded capsule pills"),
        COMPACT("Slim strips", "Borderless tinted rows with progress fill"),
        CLEAN("Clean text", "Borderless shadowed text & slim underline"),
        MINIMAL("Compact badge", "Tight low-footprint mini badge"),
        CLASSIC("Classic card", "Original glass card");

        public final String label, description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) {
                case "PILL" -> PILL;
                case "COMPACT" -> COMPACT;
                case "CLEAN" -> CLEAN;
                case "MINIMAL" -> MINIMAL;
                case "CLASSIC" -> CLASSIC;
                default -> CARD;
            };
        }
    }

    public enum DisplayMode {
        ALL("All islands", "Show every active island timer"),
        NEXT_ONLY("Next chef only", "Only show the soonest chef to refill");

        public final String label, description;

        DisplayMode(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public DisplayMode next() {
            return this == ALL ? NEXT_ONLY : ALL;
        }

        public static DisplayMode fromConfig(String v) {
            if (v == null) return NEXT_ONLY;
            return "ALL".equals(v) ? ALL : NEXT_ONLY;
        }
    }

    private record RenderRow(String label, String status, String extraBadge, float progress, boolean ready) {}

    public static final ChefTimerState STATE = new ChefTimerState();
    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BG_PILL = 0xA60B0E14,
            BG_MINIMAL = 0xAC0C0F15, BORDER_GLASS = 0x26FFFFFF, DIVIDER = 0x1EFFFFFF,
            COLOR_READY = 0xFFE5254A, COLOR_READY_TEXT = 0xFFFFD166, COLOR_VALUE = 0xFFF5F7FB,
            COLOR_LABEL = 0xFFD9DEE8, COLOR_MUTED = 0xFF9BA3B5, COLOR_TRACK = 0xFF231D15;
    private static final int MAX_BASE_WIDTH = 210;
    private static final List<RenderRow> PREVIEW_ALL = List.of(
            new RenderRow("Alt 1's Island", "4:12", "", 0.28f, false),
            new RenderRow("Alt 2's Island", "14:50", "", 0.98f, false));
    private static final List<RenderRow> PREVIEW_NEXT = List.of(
            new RenderRow("Alt 1's Island", "4:12", "+1", 0.28f, false));
    private static Object connection;

    private ChefTimerTracker() {}

    public static void connection(Object current) {
        if (!Objects.equals(current, connection)) {
            connection = current;
            STATE.reset();
        }
    }

    public static void clear() {
        STATE.clearTimer();
    }

    public static void observeSidebar(List<String> lines, long now) {
        STATE.observeSidebar(lines, now);
    }

    private static void syncSidebarFromClient(Minecraft mc, long now) {
        var lines = sidebarLines(mc);
        if (!lines.isEmpty()) STATE.observeSidebar(lines, now);
    }

    static List<String> sidebarLines(Minecraft mc) {
        if (mc == null || mc.level == null) return List.of();
        var scoreboard = mc.level.getScoreboard();
        if (scoreboard == null) return List.of();
        var objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return List.of();
        var scores = scoreboard.listPlayerScores(objective);
        var lines = new ArrayList<String>(scores.size());
        for (PlayerScoreEntry entry : scores) {
            if (entry.isHidden()) continue;
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            var display = entry.display();
            lines.add((display == null ? PlayerTeam.formatNameForTeam(team, entry.ownerName()) : display).getString());
        }
        return lines;
    }

    public static void chat(Minecraft mc, String text) {
        if (mc == null || text == null || text.isEmpty()) return;
        long now = System.currentTimeMillis();
        connection(ServerSession.key(mc, now));
        if (ChefTimerState.parseDepositedIngredients(text) > 0) {
            syncSidebarFromClient(mc, now);
        }
        var cfg = ToolkitConfig.get();
        var started = STATE.onChatStart(text, now, cfg.chefTimerEnabled, cfg.chefTimerSeconds);
        if (started != null && cfg.chefTimerPopup) {
            VisualAlertOverlay.triggerChefStarted(
                    started.durationSeconds(), started.lastIngredients(), started.chefLabel(), started.islandName());
        }
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        long now = System.currentTimeMillis();
        connection(ServerSession.key(mc, now));
        if (mc.player != null && mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            String title = screen.getTitle().getString();
            if (ChefTimerState.isAnyChefMenu(title)) {
                syncSidebarFromClient(mc, now);
                STATE.observeMenu(title, now);
            }
        }
        var cfg = ToolkitConfig.get();
        var ready = STATE.tickReady(now, cfg.chefTimerEnabled);
        if (!ready.isEmpty()) {
            if (cfg.chefTimerPopup || cfg.chefTimerFlash) {
                var first = ready.getFirst();
                String islandLabel = ready.size() == 1 ? first.islandName()
                        : String.join(", ", ready.stream().map(ChefTimerState.IslandTimer::labelPrefix).toList());
                VisualAlertOverlay.triggerChefDone(first.chefLabel(), first.lastIngredients(), islandLabel);
            }
            if (cfg.chefTimerSound) {
                ToolkitAudio.playChefTimer(mc);
            }
        }
    }

    private static List<RenderRow> rows(long now, boolean preview, DisplayMode mode) {
        if (preview) return mode == DisplayMode.NEXT_ONLY ? PREVIEW_NEXT : PREVIEW_ALL;
        var active = STATE.activeTimers(now);
        if (active.isEmpty()) return List.of();
        if (mode == DisplayMode.NEXT_ONLY) {
            var first = active.getFirst();
            boolean ready = first.isReady(now);
            String status = ready ? "Ready!" : ChefTimerState.formatCountdown(first.remainingMs(now));
            String extra = active.size() > 1 ? "+" + (active.size() - 1) : "";
            return List.of(new RenderRow(first.labelPrefix(), status, extra, first.progress(now), ready));
        }
        var list = new ArrayList<RenderRow>(active.size());
        for (var t : active) {
            boolean ready = t.isReady(now);
            list.add(new RenderRow(t.labelPrefix(),
                    ready ? "Ready!" : ChefTimerState.formatCountdown(t.remainingMs(now)),
                    "", t.progress(now), ready));
        }
        return list;
    }

    private static float scale() {
        return (float) ToolkitConfig.get().chefHudScale;
    }

    private static int baseWidth(Font font, List<RenderRow> rows, Style style, boolean icons) {
        if (rows.isEmpty()) return 96;
        if (font == null) return 120;
        if (style == Style.CLASSIC) {
            int maxText = 72;
            for (var r : rows) maxText = Math.max(maxText, font.width(classicLine(r)));
            return Math.clamp((icons ? 28 : 10) + maxText + 8, 104, MAX_BASE_WIDTH);
        }
        float ls = textScale(style);
        float rs = statusScale(style);
        int iconPad = !icons ? 0 : (style == Style.MINIMAL ? 11 : 13);
        int sidePad = switch (style) {
            case CARD -> 14;
            case PILL -> 16;
            case COMPACT -> 14;
            case CLEAN -> 4;
            case MINIMAL -> 12;
            default -> 14;
        };
        int minW = switch (style) {
            case MINIMAL -> 80;
            case PILL -> 84;
            case CLEAN -> 82;
            default -> 96;
        };
        int max = minW;
        for (var r : rows) {
            int lw = (int) Math.ceil(font.width(r.label()) * ls);
            int sw = (int) Math.ceil(font.width(r.status()) * rs);
            int ew = r.extraBadge().isEmpty() ? 0 : (int) Math.ceil(font.width(" " + r.extraBadge()) * (rs * 0.85f)) + 2;
            max = Math.max(max, sidePad + iconPad + lw + 8 + sw + ew);
        }
        return Math.clamp(max, minW, MAX_BASE_WIDTH);
    }

    private static int baseHeight(List<RenderRow> rows, Style style) {
        int n = rows.size();
        if (n == 0) return 0;
        return switch (style) {
            case CARD -> 6 + n * 18;
            case PILL -> n * 16 + (n - 1) * 3;
            case COMPACT -> n * 15 + (n - 1) * 2;
            case CLEAN -> n * 14 + (n - 1) * 2;
            case MINIMAL -> 4 + n * 12;
            case CLASSIC -> 4 + n * 20;
        };
    }

    private static float textScale(Style style) {
        return switch (style) {
            case MINIMAL -> 0.74f;
            case PILL, COMPACT -> 0.78f;
            case CLEAN -> 0.80f;
            default -> 0.80f;
        };
    }

    private static float statusScale(Style style) {
        return switch (style) {
            case MINIMAL -> 0.78f;
            case PILL, COMPACT -> 0.82f;
            default -> 0.84f;
        };
    }

    public static int width(Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        var list = rows(System.currentTimeMillis(), preview, cfg.chefDisplayMode);
        if (list.isEmpty()) return 0;
        float s = scale();
        int maxAllowed = mc != null ? (int) Math.min(MAX_BASE_WIDTH, (mc.getWindow().getGuiScaledWidth() - 4) / s) : MAX_BASE_WIDTH;
        return (int) Math.ceil(Math.min(maxAllowed, baseWidth(mc != null ? mc.font : null, list, cfg.chefHudStyle, cfg.chefShowIcons)) * s);
    }

    public static int height() {
        return height(true);
    }

    public static int height(boolean preview) {
        var cfg = ToolkitConfig.get();
        var list = rows(System.currentTimeMillis(), preview, cfg.chefDisplayMode);
        if (list.isEmpty()) return 0;
        return (int) Math.ceil(baseHeight(list, cfg.chefHudStyle) * scale());
    }

    public static int x(Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        int sw = mc.getWindow().getGuiScaledWidth();
        int w = width(mc, preview);
        int pw = preview ? w : width(mc, true);
        return HudAnchor.resolveX(cfg.hudAnchor("chef"), cfg.chefHudX, cfg.chefHudY, cfg.chefHudX, w, pw, sw, 2, 12);
    }

    public static int y(Minecraft mc) {
        return y(mc, true);
    }

    public static int y(Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        int sh = mc.getWindow().getGuiScaledHeight();
        int h = height(preview);
        int ph = preview ? h : height(true);
        return HudAnchor.resolveY(cfg.hudAnchor("chef"), cfg.chefHudX, cfg.chefHudY, cfg.chefHudY, h, ph, sh, 2, 2);
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        var list = rows(System.currentTimeMillis(), preview, cfg.chefDisplayMode);
        if (list.isEmpty()) return;
        float s = scale();
        int availBaseH = (int) ((mc.getWindow().getGuiScaledHeight() - 4) / s);
        while (list.size() > 1 && baseHeight(list, cfg.chefHudStyle) > availBaseH) {
            list = list.subList(0, list.size() - 1);
        }
        int maxBaseW = (int) Math.min(MAX_BASE_WIDTH, (mc.getWindow().getGuiScaledWidth() - 4) / s);
        int bw = Math.min(maxBaseW, baseWidth(mc.font, list, cfg.chefHudStyle, cfg.chefShowIcons));
        int bh = baseHeight(list, cfg.chefHudStyle);
        int scaledW = (int) Math.ceil(bw * s);
        int scaledH = (int) Math.ceil(bh * s);
        boolean legacy = !preview && HudAnchor.needsPreview(cfg.hudAnchor("chef"), cfg.chefHudX, cfg.chefHudY);
        int previewW = legacy ? width(mc, true) : scaledW;
        int previewH = legacy ? height(true) : scaledH;
        int px = HudAnchor.resolveX(cfg.hudAnchor("chef"), cfg.chefHudX, cfg.chefHudY, cfg.chefHudX, scaledW, previewW, mc.getWindow().getGuiScaledWidth(), 2, 12);
        int py = HudAnchor.resolveY(cfg.hudAnchor("chef"), cfg.chefHudX, cfg.chefHudY, cfg.chefHudY, scaledH, previewH, mc.getWindow().getGuiScaledHeight(), 2, 2);
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(s, s);
        renderStyled(g, mc.font, list, bw, cfg.chefHudStyle, cfg.chefShowIcons);
        g.pose().popMatrix();
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style,
                                          int x, int y, int w, int h, boolean icons, DisplayMode mode) {
        var list = mode == DisplayMode.NEXT_ONLY ? PREVIEW_NEXT : PREVIEW_ALL;
        int bw = baseWidth(mc.font, list, style, icons);
        int bh = baseHeight(list, style);
        ToolkitTheme.previewStage(g, x, y, w, h, Math.max(1, bw), Math.max(1, bh), 0.45f, 0.95f,
                () -> renderStyled(g, mc.font, list, bw, style, icons));
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font font, List<RenderRow> rows, int w, Style style, boolean icons) {
        ItemStack campfire = icons ? ToolkitTheme.iconStack(Items.CAMPFIRE) : ItemStack.EMPTY;
        boolean anyReady = rows.stream().anyMatch(RenderRow::ready);
        int h = baseHeight(rows, style);

        switch (style) {
            case CLASSIC -> {
                int border = anyReady ? 0xAAE5254A : BoosterHudOverlay.HUD_CARD_BORDER;
                BoosterHudOverlay.drawGlassCard(g, 0, 0, w, h, BoosterHudOverlay.HUD_GLASS_CARD, border);
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = 2 + i * 20;
                    if (i > 0) g.fill(6, ry - 1, w - 6, ry, DIVIDER);
                    if (!campfire.isEmpty()) g.item(campfire, 4, ry + 2);
                    int tx = icons ? 24 : 7;
                    int maxW = Math.max(20, w - tx - 6);
                    g.text(font, clip(font, classicLine(r), maxW), tx, ry + 3, r.ready() ? COLOR_READY_TEXT : COLOR_VALUE, true);
                    ToolkitTheme.progressBar(g, tx, ry + 15, maxW, 3, 0, r.progress(), COLOR_TRACK, r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER);
                }
            }
            case CARD -> {
                ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD);
                ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, anyReady ? 0x88E5254A : BORDER_GLASS);
                g.fill(4, 1, w - 4, 2, anyReady ? COLOR_READY : ToolkitTheme.CHEF_TIMER);
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = 4 + i * 18;
                    if (i > 0) g.fill(6, ry - 1, w - 6, ry, DIVIDER);
                    int tx = 6;
                    if (!campfire.isEmpty()) { ToolkitTheme.drawItem(g, campfire, tx, ry + 1, 10); tx += 13; }
                    drawSplitRow(g, font, r, tx, ry + 2.5f, w - tx - 6, 0.80f, 0.84f, false);
                    ToolkitTheme.progressBar(g, 6, ry + 13, w - 12, 2, 1, r.progress(), COLOR_TRACK, r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER);
                }
            }
            case PILL -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 19;
                    int accent = r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER;
                    ToolkitTheme.fillRound(g, 0, ry, w, 16, 7, BG_PILL);
                    int tx = 7;
                    if (!campfire.isEmpty()) { ToolkitTheme.drawItem(g, campfire, tx, ry + 2, 10); tx += 12; }
                    else { ToolkitTheme.fillRound(g, tx, ry + 6, 3, 3, 1, accent); tx += 6; }
                    drawSplitRow(g, font, r, tx, ry + 3.5f, w - tx - 7, 0.78f, 0.82f, false);
                    ToolkitTheme.progressBar(g, 8, ry + 13, w - 16, 2, 1, r.progress(), 0x55231D15, accent);
                }
            }
            case COMPACT -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 17;
                    int accent = r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER;
                    ToolkitTheme.fillRound(g, 0, ry, w, 15, 3, BG_STRIP);
                    int fillW = Math.clamp(Math.round((w - 4) * r.progress()), 0, w - 4);
                    if (fillW > 0) ToolkitTheme.fillRound(g, 3, ry + 1, fillW, 13, 2, 0x2A000000 | (accent & 0xFFFFFF));
                    g.fill(1, ry + 2, 3, ry + 13, accent);
                    int tx = 6;
                    if (!campfire.isEmpty()) { ToolkitTheme.drawItem(g, campfire, tx, ry + 2, 10); tx += 12; }
                    drawSplitRow(g, font, r, tx, ry + 4f, w - tx - 5, 0.78f, 0.82f, false);
                }
            }
            case CLEAN -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 16;
                    int accent = r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER;
                    int tx = 0;
                    if (!campfire.isEmpty()) { ToolkitTheme.drawItem(g, campfire, tx, ry, 10); tx += 12; }
                    drawSplitRow(g, font, r, tx, ry + 1.5f, w - tx, 0.80f, 0.84f, true);
                    ToolkitTheme.progressBar(g, 0, ry + 11, w, 2, 0, r.progress(), 0x58231D15, accent);
                }
            }
            case MINIMAL -> {
                ToolkitTheme.fillRound(g, 0, 0, w, h, 3, BG_MINIMAL);
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = 2 + i * 12;
                    int accent = r.ready() ? COLOR_READY : ToolkitTheme.CHEF_TIMER;
                    g.fill(1, ry + 1, 3, ry + 10, accent);
                    int tx = 6;
                    if (!campfire.isEmpty()) { ToolkitTheme.drawItem(g, campfire, tx, ry + 1, 8); tx += 11; }
                    drawSplitRow(g, font, r, tx, ry + 2f, w - tx - 5, 0.74f, 0.78f, false);
                }
            }
        }
    }

    private static void drawSplitRow(GuiGraphicsExtractor g, Font font, RenderRow r, int x, float y,
                                     int maxW, float labelScale, float statusScale, boolean shadow) {
        int statusW = (int) Math.ceil(font.width(r.status()) * statusScale);
        float badgeScale = statusScale * 0.85f;
        int badgeW = r.extraBadge().isEmpty() ? 0 : (int) Math.ceil(font.width(r.extraBadge()) * badgeScale) + 3;
        int rightW = statusW + badgeW;
        int labelMaxW = Math.max(12, maxW - rightW - 5);
        String label = clip(font, r.label(), (int) (labelMaxW / labelScale));
        ToolkitTheme.drawText(g, font, label, x, y, r.ready() ? COLOR_READY_TEXT : COLOR_LABEL, labelScale, shadow);
        int statusX = x + maxW - rightW;
        ToolkitTheme.drawText(g, font, r.status(), statusX, y, r.ready() ? COLOR_READY_TEXT : COLOR_VALUE, statusScale, shadow);
        if (!r.extraBadge().isEmpty()) {
            ToolkitTheme.drawText(g, font, r.extraBadge(), statusX + statusW + 3, y + 0.5f, COLOR_MUTED, badgeScale, shadow);
        }
    }

    private static String classicLine(RenderRow r) {
        String base = r.label() + " · " + r.status();
        return r.extraBadge().isEmpty() ? base : base + " (" + r.extraBadge() + ")";
    }

    private static String clip(Font font, String text, int maxW) {
        if (maxW <= 0) return "";
        if (font.width(text) <= maxW) return text;
        String ellipsis = "…";
        return font.substrByWidth(Component.literal(text), Math.max(4, maxW - font.width(ellipsis))).getString() + ellipsis;
    }
}
