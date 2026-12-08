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
 * completion popups/sounds, and renders the draggable Chef HUD.
 */
public final class ChefTimerTracker {
    public static final ChefTimerState STATE = new ChefTimerState();
    private static final int ROW_HEIGHT = 20;
    private static final int CARD_PAD_Y = 4;
    private static final int HUD_HEIGHT = ROW_HEIGHT + CARD_PAD_Y; // 24px for single row / editor preview
    private static final int MIN_WIDTH = 112;
    private static final int MAX_WIDTH = 220;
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
        if (mc == null || mc.level == null) return;
        var scoreboard = mc.level.getScoreboard();
        if (scoreboard == null) return;
        var objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return;
        var scores = scoreboard.listPlayerScores(objective);
        if (scores.isEmpty()) return;
        var lines = new ArrayList<String>(scores.size());
        for (PlayerScoreEntry entry : scores) {
            if (entry.isHidden()) continue;
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            lines.add(PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString());
        }
        STATE.observeSidebar(lines, now);
    }

    public static void chat(Minecraft mc, String text) {
        if (mc == null || text == null || text.isEmpty()) return;
        long now = System.currentTimeMillis();
        connection(ServerSession.key(mc, now));
        if (ChefTimerState.parseDepositedIngredients(text) > 0) {
            // Read the live sidebar right now in case the deposit happened before the next 5-tick poll.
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

    private static List<ChefTimerState.IslandTimer> visibleRows(long now, boolean preview) {
        return preview ? List.of() : STATE.activeTimers(now);
    }

    public static int width(Minecraft mc, boolean preview) {
        long now = System.currentTimeMillis();
        if (preview) {
            int textW = mc != null && mc.font != null ? mc.font.width("Chef · 14:59") : 72;
            return Math.clamp(28 + textW + 8, MIN_WIDTH, MAX_WIDTH);
        }
        var rows = visibleRows(now, false);
        if (rows.isEmpty()) return MIN_WIDTH;
        int maxText = 72;
        if (mc != null && mc.font != null) {
            maxText = 0;
            for (var row : rows) {
                maxText = Math.max(maxText, mc.font.width(row.hudText(now)));
            }
        }
        return Math.clamp(28 + maxText + 8, MIN_WIDTH, MAX_WIDTH);
    }

    public static int height() {
        return HUD_HEIGHT;
    }

    public static int height(boolean preview) {
        if (preview) return HUD_HEIGHT;
        int count = Math.max(1, STATE.activeTimers(System.currentTimeMillis()).size());
        return CARD_PAD_Y + count * ROW_HEIGHT;
    }

    public static int x(Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        int sw = mc.getWindow().getGuiScaledWidth();
        int w = width(mc, preview);
        int raw = cfg.chefHudX < 0 ? sw - w - 12 : cfg.chefHudX;
        return Math.clamp(raw, 2, Math.max(2, sw - w - 2));
    }

    public static int y(Minecraft mc) {
        return y(mc, true);
    }

    public static int y(Minecraft mc, boolean preview) {
        int sh = mc.getWindow().getGuiScaledHeight();
        int h = height(preview);
        return Math.clamp(ToolkitConfig.get().chefHudY, 2, Math.max(2, sh - h - 2));
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        long now = System.currentTimeMillis();
        if (preview) {
            renderPreview(g, mc);
            return;
        }
        var rows = STATE.activeTimers(now);
        if (rows.isEmpty()) return;

        int maxRows = Math.max(1, (mc.getWindow().getGuiScaledHeight() - 8 - CARD_PAD_Y) / ROW_HEIGHT);
        if (rows.size() > maxRows) rows = rows.subList(0, maxRows);

        int w = width(mc, false);
        int h = CARD_PAD_Y + rows.size() * ROW_HEIGHT;
        int x = x(mc, false);
        int y = Math.clamp(ToolkitConfig.get().chefHudY, 2, Math.max(2, mc.getWindow().getGuiScaledHeight() - h - 2));
        boolean anyReady = rows.stream().anyMatch(r -> r.isReady(now));
        int border = anyReady ? 0xAAE5254A : BoosterHudOverlay.HUD_CARD_BORDER;

        BoosterHudOverlay.drawGlassCard(g, x, y, w, h, BoosterHudOverlay.HUD_GLASS_CARD, border);
        ItemStack campfire = ToolkitTheme.iconStack(Items.CAMPFIRE);

        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int rowY = y + 2 + i * ROW_HEIGHT;
            if (i > 0) {
                g.fill(x + 6, rowY - 1, x + w - 6, rowY, 0x1EFFFFFF);
            }
            boolean ready = row.isReady(now);
            String prefix = row.labelPrefix();
            String status = ready ? "Ready!" : ChefTimerState.formatCountdown(row.remainingMs(now));
            drawTimerRow(g, mc.font, campfire, x, rowY, w, prefix, status, row.progress(now), ready);
        }
    }

    private static void renderPreview(GuiGraphicsExtractor g, Minecraft mc) {
        int w = width(mc, true);
        int x = x(mc, true);
        int y = y(mc, true);
        BoosterHudOverlay.drawGlassCard(g, x, y, w, HUD_HEIGHT, BoosterHudOverlay.HUD_GLASS_CARD, BoosterHudOverlay.HUD_CARD_BORDER);
        ItemStack campfire = ToolkitTheme.iconStack(Items.CAMPFIRE);
        drawTimerRow(g, mc.font, campfire, x, y + 2, w, "Chef", "14:59", 0.72f, false);
    }

    private static void drawTimerRow(GuiGraphicsExtractor g, Font font, ItemStack campfire,
                                     int x, int rowY, int w, String prefix, String status,
                                     float progress, boolean ready) {
        if (!campfire.isEmpty()) g.item(campfire, x + 4, rowY + 2);

        int textX = x + 24;
        int maxTextW = Math.max(20, w - 30);
        int statusW = font.width(status);
        String sep = " · ";
        int sepW = font.width(sep);
        int maxPrefixW = maxTextW - statusW - sepW;
        int textColor = ready ? 0xFFFFD166 : 0xFFF4F5F7;

        if (maxPrefixW >= 12) {
            String shownPrefix = clip(font, prefix, maxPrefixW);
            String full = shownPrefix + sep + status;
            g.text(font, full, textX, rowY + 3, textColor, true);
        } else {
            g.text(font, clip(font, status, maxTextW), textX, rowY + 3, textColor, true);
        }

        int barX = textX;
        int barY = rowY + 15;
        int barW = Math.max(12, w - 30);
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF231D15);
        int fillW = Math.clamp(Math.round(barW * progress), 0, barW);
        int fillColor = ready ? 0xFFE5254A : ToolkitTheme.CHEF_TIMER;
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + 3, fillColor);
        }
    }

    private static String clip(Font font, String text, int maxW) {
        if (font.width(text) <= maxW) return text;
        String ellipsis = "…";
        return font.substrByWidth(Component.literal(text), Math.max(4, maxW - font.width(ellipsis))).getString() + ellipsis;
    }
}
