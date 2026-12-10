package com.skyblocktoolkit;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;

/**
 * Silently opens and closes {@code /treasurechest} in the background on Complex
 * when the treasure countdown is unsynced or estimated, reading the Next Chest
 * Spawn clock lore without showing a menu to the player.
 */
public final class BackgroundTreasureMenu {
    static final String COMMAND = "treasurechest";
    private static final long SKYBLOCK_WARMUP_MS = 800L;
    private static final long FALLBACK_WARMUP_MS = 5_000L;
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final long SPAWNED_REFRESH_MS = 2 * 60 * 1000L;
    private static final long[] FAILURE_BACKOFF_MS = {15_000L, 60_000L, 180_000L};
    private static final Pattern FORMATTING = Pattern.compile("§.|[\\uE000-\\uF8FF\\p{Cf}]");
    private static final Pattern SKYBLOCK_SIDEBAR = Pattern.compile(
            "(?i)(?:skyblock|balance\\s*:|experience\\s*:|pharaoh'?s\\s+(?:realm|tomb)|owner\\s*:)");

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
    private static long skyblockSince;
    private static Scan scan;
    private static long retryAt;
    private static int failures;
    private static long lastSyncedAt;
    private static int closingId;
    private static long closingUntil;
    private static boolean pendingSync;

    private BackgroundTreasureMenu() {}

    static boolean isScanning() {
        return scan != null;
    }

    static boolean isSyncingOrPending() {
        return scan != null || pendingSync;
    }

    static boolean needsSync(boolean synced, boolean estimated, long now, long lastSync) {
        return needsSync(synced, estimated, false, now, lastSync);
    }

    static boolean needsSync(boolean synced, boolean estimated, boolean spawned, long now, long lastSync) {
        if (!synced || estimated) return true;
        long interval = spawned ? SPAWNED_REFRESH_MS : REFRESH_MS;
        return lastSync > 0 && now >= lastSync && now - lastSync >= interval;
    }

    static boolean isTreasureTitle(String title) {
        if (title == null || title.isBlank()) return false;
        String clean = Normalizer.normalize(FORMATTING.matcher(title).replaceAll(""), Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        return clean.contains("treasure");
    }

    private static boolean hasTreasureClock(Iterable<ItemStack> items) {
        for (var stack : items) {
            if (stack == null || stack.isEmpty()) continue;
            String name = TreasureChestState.clean(stack.getHoverName().getString().replace('’', '\''))
                    .toLowerCase(Locale.ROOT);
            if (!name.equals("next chest spawn")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            for (var line : lore.lines()) {
                String text = line.getString();
                if (TreasureChestState.menuSeconds(text) >= 0 || TreasureChestState.isMenuSpawned(text)) return true;
            }
        }
        return false;
    }

    private static boolean hasSkyblockSidebar(Minecraft mc) {
        if (mc.level == null) return false;
        var scoreboard = mc.level.getScoreboard();
        if (scoreboard == null) return false;
        var objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return false;
        if (SKYBLOCK_SIDEBAR.matcher(FORMATTING.matcher(objective.getDisplayName().getString()).replaceAll("")).find()) {
            return true;
        }
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
            if (entry.isHidden()) continue;
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            String line = FORMATTING.matcher(PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString()).replaceAll("");
            if (SKYBLOCK_SIDEBAR.matcher(line).find()) return true;
        }
        return false;
    }

    static void tick(Minecraft mc) {
        long now = System.nanoTime() / 1_000_000;
        var listener = mc.getConnection();
        if (connection != listener) {
            connection = listener;
            connectedAt = now;
            skyblockSince = 0;
            scan = null;
            closingId = 0;
            pendingSync = false;
            // Reset retry backoff on transfer (e.g. moving from Complex Hub into Skyblock).
            retryAt = 0;
            failures = 0;
        }
        var config = ToolkitConfig.get();
        boolean enabled = config.treasureAutoSync
                && (config.treasureChestHud || config.treasureInEvents() || config.isOverviewPinned(OverviewPins.TREASURE));
        if (!enabled && scan == null) {
            pendingSync = false;
            return;
        }
        if (!ShopFishTracker.available(mc)) {
            pendingSync = false;
            return;
        }

        if (scan != null) {
            if (scan.items == null) {
                if (now >= scan.expiresAt) {
                    scan = null;
                    scheduleRetry(now);
                }
            } else if (mc.player.containerMenu != mc.player.inventoryMenu) {
                scan = null;
            } else if (!enabled || scan.ready(now)) {
                finish(true);
            }
            return;
        }

        long wallNow = System.currentTimeMillis();
        if (!needsSync(TreasureChestTracker.STATE.isSynced(), TreasureChestTracker.STATE.isEstimated(),
                TreasureChestTracker.STATE.isSpawned(), wallNow, lastSyncedAt)) {
            pendingSync = false;
            return;
        }

        if (hasSkyblockSidebar(mc)) {
            if (skyblockSince == 0) skyblockSince = now;
        }
        boolean readyWorld = (skyblockSince > 0 && now - skyblockSince >= SKYBLOCK_WARMUP_MS)
                || (now - connectedAt >= FALLBACK_WARMUP_MS);
        boolean canRetry = retryAt == 0 || now >= retryAt;
        pendingSync = failures == 0 && (canRetry || !readyWorld);

        if (BackgroundFishShop.isScanning() || BackgroundEventsMenu.isScanning() || !readyWorld || !canRetry || !safeToStart(mc)) {
            return;
        }
        scan = new Scan(now);
        listener.sendCommand(COMMAND);
    }

    private static void scheduleRetry(long now) {
        long delay = FAILURE_BACKOFF_MS[Math.min(failures, FAILURE_BACKOFF_MS.length - 1)];
        failures = Math.min(failures + 1, FAILURE_BACKOFF_MS.length);
        retryAt = now + delay;
        pendingSync = false;
    }

    /**
     * Allows running while walking/flying/looking around; only defers while a UI screen,
     * resource reload overlay, container, or active click/use interaction is in progress.
     */
    static boolean safeToStart(Minecraft mc) {
        var player = mc.player;
        var options = mc.options;
        return player != null && options != null
                && mc.gui.screen() == null && mc.gui.overlay() == null
                && player.containerMenu == player.inventoryMenu && player.isAlive()
                && !player.isUsingItem()
                && !options.keyAttack.isDown() && !options.keyUse.isDown();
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
        long now = System.nanoTime() / 1_000_000;
        scan.content(items, now);
        if (hasTreasureClock(scan.items())) {
            finish(true);
        }
        return true;
    }

    public static boolean slot(ClientPacketListener listener, int id, int index, ItemStack item) {
        if (!matches(listener, id)) return false;
        long now = System.nanoTime() / 1_000_000;
        scan.slot(index, item, now);
        if (hasTreasureClock(List.of(item))) {
            finish(true);
        }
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
            pendingSync = false;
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
            expiresAt = now + 4_000L;
        }

        boolean hasMenu() { return items != null; }
        boolean expired(long now) { return now >= expiresAt; }
        int menuId() { return id; }
        boolean matches(int containerId) { return hasMenu() && id == containerId; }

        boolean open(ClientboundOpenScreenPacket packet, long now) {
            return open(packet, now, BackgroundTreasureMenu::isTreasureTitle);
        }

        boolean open(ClientboundOpenScreenPacket packet, long now, java.util.function.Predicate<String> titleMatches) {
            int rows = chestRows(packet.getType());
            String title = packet.getTitle().getString();
            if (items != null || now >= expiresAt || packet.getContainerId() <= 0 || rows == 0
                    || !titleMatches.test(title)) return false;
            id = packet.getContainerId();
            items = new ItemStack[rows * 9];
            Arrays.fill(items, ItemStack.EMPTY);
            expiresAt = now + 1_500L;
            return true;
        }

        void content(List<ItemStack> snapshot, long now) {
            for (int i = 0; i < items.length; i++) {
                items[i] = i < snapshot.size() ? snapshot.get(i) : ItemStack.EMPTY;
            }
            settleAt = now + 250L;
        }

        void slot(int index, ItemStack item, long now) {
            if (index < 0 || index >= items.length) return;
            items[index] = item;
            settleAt = now + 250L;
        }

        boolean ready(long now) {
            return now >= settleAt || now >= expiresAt;
        }

        List<ItemStack> items() {
            return Arrays.asList(items);
        }
    }
}
