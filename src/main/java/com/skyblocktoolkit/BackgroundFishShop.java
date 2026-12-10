package com.skyblocktoolkit;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class BackgroundFishShop {
    private static final long DAILY_MS = 24 * 60 * 60 * 1000;
    private static final long RETRY_MS = 10 * 60 * 1000;
    private static final long IDLE_MS = 2000;
    private static final List<MenuType<?>> CHESTS = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2,
            MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);

    private static ClientPacketListener connection;
    private static Scan scan;
    private static long retryAt;
    private static long requestedAt, claimAt;
    private static CompletableFuture<SharedFishHistory.Lease> lease;
    private static int closingId;
    private static long closingUntil;
    private static long idleSince;
    private static Vec3 position;
    private static float yaw, pitch;

    private BackgroundFishShop() {}

    static boolean isScanning() {
        return scan != null;
    }

    static void tick(Minecraft mc) {
        long now = System.nanoTime() / 1_000_000;
        var listener = mc.getConnection();
        if (connection != listener) {
            connection = listener;
            scan = null;
            lease = null;
            closingId = 0;
            position = null;
        }
        var config = ToolkitConfig.get();
        if ((!config.dailyFishShopRefresh && scan == null) || !ShopFishTracker.available(mc)) {
            position = null;
            lease = null;
            return;
        }

        boolean idle = idle(mc, now);
        if (scan != null) {
            if (scan.items == null) {
                if (now >= scan.expiresAt) scan = null;
            } else if (mc.player.containerMenu != mc.player.inventoryMenu) {
                scan = null;
            } else if (!config.dailyFishShopRefresh || !idle || scan.ready(now)) {
                finish(true);
            }
            return;
        }

        if (BackgroundTreasureMenu.isScanning() || BackgroundEventsMenu.isScanning() || !idle || now - idleSince < IDLE_MS) return;
        long wall = System.currentTimeMillis();
        boolean localDue = due(wall, config.lastDailyFishShopRefresh, FishPriceHistory.get());
        if (!SharedFishHistory.enabled()) {
            if (localDue && (retryAt == 0 || now >= retryAt)) startScan(listener, now);
            return;
        }

        var history = SharedFishHistory.get();
        history.tick(now);
        if (lease != null && lease.isDone()) {
            var result = lease.getNow(null);
            lease = null;
            // Do not run stale grants after a pause or date rollover.
            if (mayCollect(result, now - requestedAt, wall, localDue)) {
                startScan(listener, now);
            }
            return;
        }
        if (lease != null || (claimAt != 0 && now < claimAt) || (retryAt != 0 && now < retryAt)
                || history.canSkipClaim(SharedFishHistory.dayOf(wall))) return;
        requestedAt = now;
        claimAt = now + 120_000; // Let a short lease held by another client expire before retrying.
        lease = history.claim();
    }

    static boolean mayCollect(SharedFishHistory.Lease lease, long elapsed, long wall, boolean localDue) {
        return elapsed >= 0 && elapsed <= 30_000 && (lease == null ? localDue : lease.valid(wall));
    }

    private static void startScan(ClientPacketListener listener, long now) {
        retryAt = now + RETRY_MS;
        scan = new Scan(now);
        listener.sendCommand(ShopFishTracker.LIST_COMMAND);
    }

    static boolean due(long now, long lastRefresh) {
        return lastRefresh == 0 || lastRefresh > now || now - lastRefresh >= DAILY_MS;
    }

    static boolean due(long now, long lastRefresh, FishPriceHistory history) {
        return due(now, lastRefresh) || history.needsSample(now);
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

    static void beforeManualOpen(ClientPacketListener listener) {
        if (scan == null || connection != listener) return;
        if (scan.items == null) scan = null;
        else finish(true);
    }

    private static boolean matches(ClientPacketListener listener, int id) {
        return connection == listener && scan != null && scan.items != null && scan.id == id;
    }

    private static void finish(boolean sendClose) {
        var completed = scan;
        scan = null;
        if (sendClose) {
            closingId = completed.id;
            closingUntil = System.nanoTime() / 1_000_000 + 5000;
            connection.send(new ServerboundContainerClosePacket(completed.id));
        }

        long now = System.currentTimeMillis();
        var config = ToolkitConfig.get();
        var quotes = ShopFishTracker.listingQuotes(completed.items(), now);
        if (FishPriceHistory.completeBasket(quotes)) FishPriceHistory.get().observe(quotes, now);
        boolean changed = ShopFishTracker.saveQuotes(config, quotes, true);
        if (!quotes.isEmpty()) changed |= config.recordFishShopCheck(now);
        if (quotes.size() == ShopFishPrices.values().length
                && quotes.values().stream().allMatch(quote -> quote.current() > 0)) {
            config.lastDailyFishShopRefresh = now;
            changed = true;
        }
        if (changed) config.save();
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
            int rows = CHESTS.indexOf(packet.getType()) + 1;
            String title = packet.getTitle().getString();
            if (items != null || now >= expiresAt || packet.getContainerId() <= 0 || rows == 0
                    || !ShopFishTracker.isServerShop(title) || ShopFishPrices.fromShopTitle(title) != null) return false;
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
            settleAt = now + 100;
        }

        void slot(int index, ItemStack item, long now) {
            if (index < 0 || index >= items.length) return;
            items[index] = item;
            settleAt = now + 100;
        }

        boolean ready(long now) {
            return now >= settleAt || now >= expiresAt;
        }

        List<ItemStack> items() {
            return Arrays.asList(items);
        }
    }
}
