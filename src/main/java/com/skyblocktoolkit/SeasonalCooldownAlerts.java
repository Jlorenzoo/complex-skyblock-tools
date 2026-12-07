package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Display;

public final class SeasonalCooldownAlerts {
    private static final SeasonalCooldowns COOLDOWNS = new SeasonalCooldowns();
    private static Object connection;

    private SeasonalCooldownAlerts() {}

    private static boolean inComplex(Minecraft mc) {
        var current = mc.getConnection();
        if (current != connection) {
            COOLDOWNS.reset();
            connection = current;
        }
        var server = mc.getCurrentServer();
        return mc.level != null && current != null && server != null && ComplexPackCache.isComplexServer(server.ip);
    }

    public static void hud(Display.TextDisplay display, Component text) {
        var mc = Minecraft.getInstance();
        if (text != null && display.level() == mc.level && inComplex(mc)) COOLDOWNS.hud(text.getString(), Util.getMillis());
    }

    static void chat(Minecraft mc, String text) {
        if (inComplex(mc)) COOLDOWNS.chat(text, Util.getMillis());
    }

    static boolean enabled(ToolkitConfig config, String ability) {
        return switch (ability) {
            case SeasonalCooldowns.SOULMATE -> config.soulmateCooldownSound;
            case SeasonalCooldowns.SHUFFLE_DECK -> config.shuffleDeckCooldownSound;
            default -> config.otherSeasonalCooldownSounds;
        };
    }

    static void tick(Minecraft mc) {
        if (inComplex(mc)) playIfReady(mc, COOLDOWNS, Util.getMillis());
    }

    static void playIfReady(Minecraft mc, SeasonalCooldowns cooldowns, long now) {
        var config = ToolkitConfig.get();
        if (cooldowns.takeAlert(now, name -> enabled(config, name))) ToolkitAudio.playSeasonalCooldown(mc);
    }
}
