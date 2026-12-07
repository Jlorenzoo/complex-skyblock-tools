package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Tracks Chef menu interactions and deposit confirmations, runs the countdown
 * timer, fires completion popups/sounds, and renders the draggable Chef HUD.
 */
public final class ChefTimerTracker {
    public static final ChefTimerState STATE = new ChefTimerState();
    private static final int HUD_HEIGHT = 24;
    private static final int MIN_WIDTH = 112;
    private static Object connection;

    private ChefTimerTracker() {}

    public static void connection(Object current) {
        if (current != connection) {
            connection = current;
            STATE.reset();
        }
    }

    public static void clear() {
        STATE.clearTimer();
    }

    public static void chat(Minecraft mc, String text) {
        if (mc == null || text == null || text.isEmpty()) return;
        connection(mc.getConnection());
        var cfg = ToolkitConfig.get();
        if (STATE.onChat(text, System.currentTimeMillis(), cfg.chefTimerEnabled, cfg.chefTimerSeconds)) {
            if (cfg.chefTimerPopup) {
                VisualAlertOverlay.triggerChefStarted(STATE.durationSeconds(), STATE.lastIngredients(), STATE.activeChefLabel());
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        connection(mc.getConnection());
        long now = System.currentTimeMillis();
        if (mc.player != null && mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            STATE.observeMenu(screen.getTitle().getString(), now);
        }
        var cfg = ToolkitConfig.get();
        if (STATE.tick(now, cfg.chefTimerEnabled)) {
            if (cfg.chefTimerPopup || cfg.chefTimerFlash) {
                VisualAlertOverlay.triggerChefDone(STATE.activeChefLabel(), STATE.lastIngredients());
            }
            if (cfg.chefTimerSound) {
                ToolkitAudio.playChefTimer(mc);
            }
        }
    }

    private static String displayText(boolean preview, long now) {
        return preview ? "Chef · 14:59" : STATE.hudText(now);
    }

    public static int width(Minecraft mc, boolean preview) {
        long now = System.currentTimeMillis();
        String text = displayText(preview, now);
        int textW = mc != null && mc.font != null ? mc.font.width(text) : 72;
        return Math.max(MIN_WIDTH, 28 + textW + 8);
    }

    public static int height() {
        return HUD_HEIGHT;
    }

    public static int x(Minecraft mc, boolean preview) {
        var cfg = ToolkitConfig.get();
        int sw = mc.getWindow().getGuiScaledWidth();
        int w = width(mc, preview);
        int raw = cfg.chefHudX < 0 ? sw - w - 12 : cfg.chefHudX;
        return Math.clamp(raw, 2, Math.max(2, sw - w - 2));
    }

    public static int y(Minecraft mc) {
        int sh = mc.getWindow().getGuiScaledHeight();
        return Math.clamp(ToolkitConfig.get().chefHudY, 2, Math.max(2, sh - HUD_HEIGHT - 2));
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        long now = System.currentTimeMillis();
        if (!preview && !STATE.isVisible(now)) return;
        boolean ready = !preview && STATE.isReady(now);
        String label = displayText(preview, now);
        float progress = preview ? 0.72f : STATE.progress(now);

        int x = x(mc, preview);
        int y = y(mc);
        int w = width(mc, preview);
        int border = ready ? 0xAAE5254A : BoosterHudOverlay.HUD_CARD_BORDER;

        BoosterHudOverlay.drawGlassCard(g, x, y, w, HUD_HEIGHT, BoosterHudOverlay.HUD_GLASS_CARD, border);
        ItemStack campfire = ToolkitTheme.iconStack(Items.CAMPFIRE);
        if (!campfire.isEmpty()) g.item(campfire, x + 4, y + 4);

        int textColor = ready ? 0xFFFFD166 : 0xFFF4F5F7;
        g.text(mc.font, label, x + 24, y + 5, textColor, true);

        int barX = x + 24;
        int barY = y + 17;
        int barW = Math.max(12, w - 30);
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF231D15);
        int fillW = Math.clamp(Math.round(barW * progress), 0, barW);
        int fillColor = ready ? 0xFFE5254A : ToolkitTheme.CHEF_TIMER;
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + 3, fillColor);
        }
    }
}
