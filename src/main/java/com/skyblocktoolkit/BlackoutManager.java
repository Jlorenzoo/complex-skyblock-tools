package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class BlackoutManager {
    private static boolean active = false;
    private static boolean pendingPress;
    private static boolean adjusted;

    /** Resolve taps on release so an opacity gesture never toggles the overlay off. */
    public static void updateKey(boolean down, boolean clicked, boolean gameplay) {
        if (!gameplay) {
            finishGesture();
            return;
        }
        if (clicked || down) pendingPress = true;
        if (!down && pendingPress) {
            if (!adjusted) toggle();
            finishGesture();
        }
    }

    public static boolean adjustOpacity(double scroll) {
        if (!Double.isFinite(scroll) || scroll == 0) return false;
        pendingPress = true;
        adjusted = true;
        active = true;
        var cfg = ToolkitConfig.get();
        cfg.blackoutOpacity = Math.clamp(Math.round((cfg.blackoutOpacity + scroll * .05) * 1000) / 1000.0, 0.0, 1.0);
        return true;
    }

    private static void finishGesture() {
        if (adjusted) ToolkitConfig.get().save();
        pendingPress = false;
        adjusted = false;
    }

    private BlackoutManager() {}

    public static boolean isActive() {
        return active;
    }

    public static void setActive(boolean state) {
        active = state;
    }

    public static void toggle() {
        setActive(!active);
    }

    public static void render(GuiGraphicsExtractor g, int width, int height) {
        int alpha = (int) Math.round(ToolkitConfig.get().blackoutOpacity * 255);
        if (alpha > 0) g.fill(0, 0, width, height, alpha << 24);
        if (ToolkitConfig.get().blackoutHint) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.font != null) {
                String keyName = ToolkitMod.blackoutKey != null ? ToolkitMod.blackoutKey.getTranslatedKeyMessage().getString() : "F6";
                int pct = (int) Math.round(ToolkitConfig.get().blackoutOpacity * 100);
                String msg = "AFK Blackout · Scroll (" + pct + "%) · " + keyName + " to wake";
                String clipped = ToolkitTheme.clipText(mc.font, Component.literal(msg), Math.max(40, width - 32));
                int textW = ToolkitTheme.textWidth(mc.font, clipped);
                int padL = 13;
                int padR = 7;
                int pillW = padL + textW + padR;
                int pillH = 15;
                int px = Math.max(4, (width - pillW) / 2);
                int py = Math.max(4, height - pillH - 12);
                BoosterHudOverlay.drawGlassPill(g, px, py, pillW, pillH, 0x880B0D12, 0x22FFFFFF);
                g.fill(px + 6, py + 6, px + 9, py + 9, 0x99E5254A);
                ToolkitTheme.text(g, mc.font, clipped, px + padL, py + 4, 0x88D0D5DE);
            }
        }
    }
}
