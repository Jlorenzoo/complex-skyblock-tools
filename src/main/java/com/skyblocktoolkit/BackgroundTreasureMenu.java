package com.skyblocktoolkit;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Silently opens and closes {@code /treasurechest} in the background on Complex
 * when the treasure countdown is unsynced or estimated, reading the Next Chest
 * Spawn clock lore without showing a menu to the player.
 */
public final class BackgroundTreasureMenu {
    static final String COMMAND = "treasurechest";
    private static final long WARMUP_MS = 2_500L;
    private static final long IDLE_MS = 900L;
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final long[] FAILURE_BACKOFF_MS = {30_000L, 120_000L, 300_000L};

    private static int chestRows(MenuType<?> type) {
        if (type == MenuType.GENERIC_9x1) return 1;
        if (type == MenuType.GENERIC_9x2) return 2;
        if (type == MenuType.GENERIC_9x3) return 3;
        if (type == MenuType.GENERIC_9x4) return 4;
        if (type == MenuType.GENERIC_9x5) return 5;
        if (type == MenuType.GENERIC_9x6) return 6;
        return 0;
    }

    private static ClientPacketListener connection;
    private static long connectedAt;
    private static Scan scan;
    private static long retryAt;
    private static int failures;
    private static long lastSyncedAt;
    private static int closingId;
    private static long closingUntil;
    private static long idleSince;
    private static Vec3 position;
    private static float yaw, pitch;

    private BackgroundTreasureMenu() {}

    static boolean isScanning() {
        return scan != null;
    }

    static boolean needsSync(boolean synced, boolean estimated, long now, long lastSync) {
        if (!synced || estimated) return true;
        return lastSync > 0 && now >= lastSync && now - lastSync >= REFRESH_MS;
    }

    static boolean isTreasureTitle(String title) {
        return title != null && title.toLowerCase(Locale.ROOT).contains("treasure");
    }

    static void tick(Minecraft mc) {
        long now = System.nanoTime() / 1_000_000;
        var listener = mc.getConnection();
        if (connection != listener) {
            connection = listener;
            connectedAt = now;
            scan = null;
            closingId = 0;
            position = null;
            // Reset retry backoff on transfer (e.g. moving from Complex Hub into Skyblock).
            retryAt = 0;
            failures = 0;
        }
        var config = ToolkitConfig.get();
        if ((!config.treasureChestHud || !config.treasureAutoSync) && scan == null) {
            position = null;
            return;
        }
        if (!ShopFishTracker.available(mc)) {
            position = null;
            return;
        }

        boolean idle = idle(mc, now);
        if (scan != null) {
            if (scan.items == null) {
                if (now >= scan.expiresAt) {
                    scan = null;
                    scheduleRetry(now);
                }
            } else if (mc.player.containerMenu != mc.player.inventoryMenu) {
                scan = null;
            } else if (!config.treasureChestHud || !config.treasureAutoSync || !idle || scan.ready(now)) {
                finish(true);
            }
            return;
        }

        if (BackgroundFishShop.isScanning()) return;
        long wallNow = System.currentTimeMillis();
        if (!needsSync(TreasureChestTracker.STATE.isSynced(), TreasureChestTracker.STATE.isEstimated(), wallNow, lastSyncedAt)) {
            return;
        }
        if (idle && now - connectedAt >= WARMUP_MS && now - idleSince >= IDLE_MS
                && (retryAt == 0 || now >= retryAt)) {
            scan = new Scan(now);
            listener.sendCommand(COMMAND);
        }
    }

    private static void scheduleRetry(long now) {
        long delay = FAILURE_BACKOFF_MS[Math.min(failures, FAILURE_BACKOFF_MS.length - 1)];
        failures = Math.min(failures + 1, FAILURE_BACKOFF_MS.length);
        retryAt = now + delay;
    }

    private static boolean idle(Minecraft mc, long now) {
        var player = mc.player;
        var options = mc.options;
        boolean still = player.position().equals(position)
                && player.getYRot() == yaw && player.getXRot() == pitch;
        position = player.position();
        yaw = player.getYRot();
        pitch = player.getXRot();
        boolean idle = still && mc.gui.screen() == null && mc.gui.overlay() == null
                && player.containerMenu == player.inventoryMenu && player.isAlive()
                && !player.isUsingItem() && player.fishing == null
                && !options.keyAttack.isDown() && !options.keyUse.isDown()
                && !options.keyUp.isDown() && !options.keyDown.isDown()
                && !options.keyLeft.isDown() && !options.keyRight.isDown()
                && !options.keyJump.isDown() && !options.keyShift.isDown();
        if (!idle) idleSince = now;
        return idle;
    }

    public static boolean open(ClientPacketListener listener, ClientboundOpenScreenPacket packet) {
        if (connection != listener) return false;
        closingId = 0;
        if (scan == null) return false;
        long now = System.nanoTime() / 1_000_000;
        if (scan.open(packet, now)) return true;
        // An unrelated server screen supersedes the request or the hidden container.
        scan = null;
        return false;
    }

    public static boolean content(ClientPacketListener listener, int id, List<ItemStack> items) {
        if (!matches(listener, id)) return false;
        scan.content(items, System.nanoTime() / 1_000_000);
        return true;
    }

    public static boolean slot(ClientPacketListener listener, int id, int index, ItemStack item) {
        if (!matches(listener, id)) return false;
        scan.slot(index, item, System.nanoTime() / 1_000_000);
        return true;
    }

    public static boolean close(ClientPacketListener listener, int id) {
        if (matches(listener, id)) {
            finish(false);
            return true;
        }
        if (connection != listener || id <= 0 || id != closingId
                || System.nanoTime() / 1_000_000 >= closingUntil) return false;
        closingId = 0;
        return true;
    }

    private static boolean matches(ClientPacketListener listener, int id) {
        return connection == listener && scan != null && scan.items != null && scan.id == id;
    }

    private static void finish(boolean sendClose) {
        var completed = scan;
        scan = null;
        long now = System.nanoTime() / 1_000_000;
        if (sendClose) {
            closingId = completed.id;
            closingUntil = now + 5000;
            connection.send(new ServerboundContainerClosePacket(completed.id));
        }
        long wallNow = System.currentTimeMillis();
        if (TreasureChestTracker.readBackgroundMenu(completed.items(), wallNow)) {
            lastSyncedAt = wallNow;
            failures = 0;
            retryAt = now + 10_000L;
        } else {
            scheduleRetry(now);
        }
    }

    static final class Scan {
        private int id;
        private ItemStack[] items;
        private long expiresAt;
        private long settleAt = Long.MAX_VALUE;

        Scan(long now) {
            expiresAt = now + 5000;
        }

        boolean open(ClientboundOpenScreenPacket packet, long now) {
            int rows = chestRows(packet.getType());
            String title = packet.getTitle().getString();
            if (items != null || now >= expiresAt || packet.getContainerId() <= 0 || rows == 0
                    || !isTreasureTitle(title)) return false;
            id = packet.getContainerId();
            items = new ItemStack[rows * 9];
            Arrays.fill(items, ItemStack.EMPTY);
            expiresAt = now + 750;
            return true;
        }

        void content(List<ItemStack> snapshot, long now) {
            for (int i = 0; i < items.length; i++) {
                items[i] = i < snapshot.size() ? snapshot.get(i) : ItemStack.EMPTY;
            }
            settleAt = now + 75;
        }

        void slot(int index, ItemStack item, long now) {
            if (index < 0 || index >= items.length) return;
            items[index] = item;
            settleAt = now + 75;
        }

        boolean ready(long now) {
            return now >= settleAt || now >= expiresAt;
        }

        List<ItemStack> items() {
            return Arrays.asList(items);
        }
    }
}
