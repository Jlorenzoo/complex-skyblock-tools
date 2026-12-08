package com.skyblocktoolkit;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

/**
 * Identifies the player's server network across Velocity/Bungee proxy transfers
 * so island/realm/spawn teleports do not look like disconnects.
 */
final class ServerSession {
    static final long NULL_SCREEN_GRACE_MS = 1_500L;

    private static String activeKey;
    private static long missingSince = -1L;

    private ServerSession() {}

    static String normalizeServer(String rawAddress) {
        if (rawAddress == null || rawAddress.isBlank()) return null;
        String host = rawAddress.trim().toLowerCase(Locale.ROOT);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) {
            String port = host.substring(colon + 1);
            if ("25565".equals(port)) host = host.substring(0, colon);
        }
        if (ComplexPackCache.isComplexServer(host)) return "complex";
        return "mp:" + host;
    }

    static boolean isDisconnectScreen(Screen screen) {
        return screen instanceof TitleScreen
                || screen instanceof DisconnectedScreen
                || screen instanceof JoinMultiplayerScreen;
    }

    /**
     * Resolves a stable session key for the current Minecraft client state.
     * Returns {@code null} only on a real disconnect; returns the previous key
     * during proxy server transfers (reconfiguration/loading screens).
     */
    static Object key(Minecraft mc) {
        return key(mc, System.currentTimeMillis());
    }

    static Object key(Minecraft mc, long now) {
        if (mc == null) {
            activeKey = null;
            missingSince = -1L;
            return null;
        }
        var server = mc.getCurrentServer();
        if (server != null && server.ip != null && !server.ip.isBlank()) {
            activeKey = normalizeServer(server.ip);
            missingSince = -1L;
            return activeKey;
        }
        var sp = mc.getSingleplayerServer();
        if (sp != null) {
            activeKey = "sp:" + sp.getWorldData().getLevelName();
            missingSince = -1L;
            return activeKey;
        }
        var conn = mc.getConnection();
        if (conn != null) {
            activeKey = "conn:" + System.identityHashCode(conn);
            missingSince = -1L;
            return activeKey;
        }
        var screen = mc.gui != null ? mc.gui.screen() : null;
        if (activeKey != null) {
            if (isDisconnectScreen(screen)) {
                activeKey = null;
                missingSince = -1L;
                return null;
            }
            // Non-null non-disconnect screens include ServerReconfigScreen,
            // LevelLoadingScreen, ProgressScreen, GenericMessageScreen, etc.
            if (screen != null) {
                missingSince = -1L;
                return activeKey;
            }
            if (missingSince < 0L) missingSince = now;
            if (now - missingSince < NULL_SCREEN_GRACE_MS) {
                return activeKey;
            }
        }
        activeKey = null;
        missingSince = -1L;
        return null;
    }
}
