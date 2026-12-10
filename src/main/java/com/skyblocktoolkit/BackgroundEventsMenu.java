package com.skyblocktoolkit;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.item.ItemStack;

/** Optional read-only refresh. Never clicks event items or intercepts unrelated containers. */
public final class BackgroundEventsMenu {
    private static ClientPacketListener connection;
    private static BackgroundTreasureMenu.Scan scan;
    private static long retryAt, closingUntil;
    private static int closingId;
    private static boolean issuingBackgroundCommand, iconRefreshAttempted, iconOnlyScan;
    private static long clock() { return System.nanoTime() / 1_000_000L; }
    private BackgroundEventsMenu() {}

    static boolean isScanning() { return scan != null; }

    static void tick(Minecraft mc) {
        long now = clock();
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            scan = null;
            closingId = 0;
            iconRefreshAttempted = iconOnlyScan = false;
            retryAt = now + 8_000L;
        }
        var c = ToolkitConfig.get();
        // Old profiles may already have event names but no saved icons. Backfill once per
        // connection when auto-sync is allowed, even if the player hides the overlay.
        boolean needsIcons = !iconRefreshAttempted && EventsHud.hasMissingIcons(c);
        boolean enabled = c.eventAutoSync && (c.eventHud || needsIcons || (scan != null && iconOnlyScan));
        if (!ShopFishTracker.available(mc)) { scan = null; return; }
        if (scan != null) {
            if (!scan.hasMenu()) {
                if (!enabled || scan.expired(now)) {
                    scan = null;
                    retryAt = now + 120_000L;
                }
            } else if (mc.player.containerMenu != mc.player.inventoryMenu) {
                scan = null;
                retryAt = now + 30_000L;
            } else if (!enabled || scan.ready(now)) {
                finish(true);
            }
            return;
        }
        if (!enabled || now < retryAt || (!needsIcons && !EventsHud.refreshDue(System.currentTimeMillis()))
                || BackgroundFishShop.isScanning() || BackgroundTreasureMenu.isScanning()
                || !BackgroundTreasureMenu.safeToStart(mc)) return;
        iconOnlyScan = !c.eventHud && needsIcons;
        if (needsIcons) iconRefreshAttempted = true;
        scan = new BackgroundTreasureMenu.Scan(now);
        issuingBackgroundCommand = true;
        try {
            connection.sendCommand("events");
        } finally {
            issuingBackgroundCommand = false;
        }
    }

    static void beforeManualOpen(ClientPacketListener listener) {
        if (issuingBackgroundCommand || listener == null || connection != listener) return;
        if (scan != null && scan.hasMenu()) finish(true);
        scan = null;
        retryAt = clock() + 15_000L;
    }

    public static boolean open(ClientPacketListener listener, ClientboundOpenScreenPacket packet) {
        if (connection != listener || scan == null) return false;
        closingId = 0;
        if (scan.open(packet, clock(), EventTimers::menuTitle)) return true;
        scan = null;
        retryAt = clock() + 30_000L;
        return false;
    }

    private static boolean matches(ClientPacketListener listener, int id) {
        return listener == connection && scan != null && scan.matches(id);
    }

    public static boolean content(ClientPacketListener listener, int id, List<ItemStack> items) {
        if (!matches(listener, id)) return false;
        scan.content(items, clock());
        return true;
    }

    public static boolean slot(ClientPacketListener listener, int id, int index, ItemStack item) {
        if (!matches(listener, id)) return false;
        scan.slot(index, item, clock());
        return true;
    }

    public static boolean close(ClientPacketListener listener, int id) {
        if (matches(listener, id)) {
            finish(false);
            return true;
        }
        if (listener != connection || id <= 0 || id != closingId || clock() >= closingUntil) return false;
        closingId = 0;
        return true;
    }

    private static void finish(boolean sendClose) {
        var completed = scan;
        scan = null;
        long now = clock();
        if (sendClose) {
            closingId = completed.menuId();
            closingUntil = now + 5_000L;
            connection.send(new ServerboundContainerClosePacket(closingId));
        }
        boolean success = EventsHud.accept(completed.items(), System.currentTimeMillis());
        retryAt = now + (success ? 30_000L : 120_000L);
    }
}
