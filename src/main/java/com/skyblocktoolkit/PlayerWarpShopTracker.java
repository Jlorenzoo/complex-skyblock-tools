package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** Passively reads merchant offers shown on a confirmed Complex player warp. */
final class PlayerWarpShopTracker {
    enum Side { BUY, SELL } // Merchant's point of view.
    enum Unit { FISH, SHULKER }
    record Observation(String warp, String island, String owner, String warpCommand, String species,
                       Side side, Unit unit, int quantity, int fishPerUnit, double priceEach) {}
    record Warp(String title, String island, String command) {
        Warp(String title, String island) { this(title, island, ""); }
    }
    private record Goods(String species, Unit unit, int fishPerUnit, int maxBatch) {}
    record Offer(Side side, int quantity, double priceEach) {}

    private static final long PENDING_MS = 15_000, WARP_MS = 5 * 60_000, POLL_MS = 500;
    private static final int MAX_OBSERVATIONS = 256;
    private static final Pattern START = Pattern.compile("^[✔✓] Teleporting to ([^\"]{1,80})'s Warp \"([^\"]{1,100})\"(?:\\.{3}|…)$");
    private static final Pattern SUCCESS = Pattern.compile("^[✔✓] Teleported to \"([^\"]{1,100})\" on ([^\"]{1,80})\\.$");
    private static final Pattern PW_COMMAND = Pattern.compile("^/?(?:pw|pwarp) ([A-Za-z0-9_][A-Za-z0-9_ -]{0,48})$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAVEL_COMMAND = Pattern.compile(
        "^/?(?:pw|pwarp|is|island|warp|spawn|home|back|hub|server|realm|tomb)(?: .*)?$", Pattern.CASE_INSENSITIVE);
    // Complex prefixes some account names with ranks, e.g. [Pharaoh+] FermentedTime.
    // They are decoration; only the real account name is associated with a public offer.
    private static final String RANKS = "(?:\\[[\\p{L}\\p{N}_ +＋✦✧★☆.!-]{1,28}\\] *){0,3}";
    private static final String ACCOUNT = "([A-Za-z0-9_]{3,16})";
    private static final Pattern SHOP = Pattern.compile("^" + RANKS + ACCOUNT + "'s Shop$");
    private static final String AMOUNT = "(?:[0-9]{1,15}|[0-9]{1,3}(?:,[0-9]{3}){1,4})(?:\\.[0-9]{1,2})?";
    private static final Pattern BULLET = Pattern.compile("^[◆◇♦✦✧✥❖●•▸] *");
    private static final Pattern OFFER = Pattern.compile("^(Buying|Selling): ([1-9][0-9]{0,3})x for \\$(" + AMOUNT + ")/each$");
    private static final Pattern ACTION = Pattern.compile(
        "^(?:[➜➤➡→➔▶»] *)?(?:Left|Right) Click to (give|buy|sell) ([1-9][0-9]{0,3})x (.{1,80}?) (?:to|from) "
            + RANKS + ACCOUNT + " for \\$(" + AMOUNT + ")\\.?$");
    private static final Pattern MOVING = Pattern.compile("^(?:[✔✓✖✘❌] )?(?:Teleport(?:ing|ed)|You were teleported|Teleportation)\\b.*");
    private static final Pattern FAILED = Pattern.compile("^(?:[✖✘❌] )?(?:Failed to teleport|Could not teleport|Cannot teleport|You cannot teleport|Warp not found)\\b.*");
    private static final Session SESSION = new Session();
    private static final LinkedHashMap<Observation, Boolean> PUBLISHED = new LinkedHashMap<>();
    private static Object connection, level, menu;
    private static long nextPoll;

    private PlayerWarpShopTracker() {}

    // Wire only to the non-overlay server GAME event, never to CHAT or user-supplied strings.
    static void systemMessage(Minecraft mc, String text) {
        synchronize(mc);
        if (!ShopFishTracker.available(mc)) return;
        long now = clock();
        Warp previous = SESSION.warp(now);
        SESSION.message(text, now);
        Warp arrived = SESSION.warp(now);
        if (arrived != null && arrived != previous) {
            PUBLISHED.clear();
            menu = null;
        }
    }

    // Called only for a real outgoing Fabric COMMAND on Complex; never dispatches anything.
    static void outgoingCommand(String command) {
        Minecraft mc = Minecraft.getInstance();
        synchronize(mc);
        if (ShopFishTracker.available(mc)) SESSION.command(command, clock());
    }

    private static void synchronize(Minecraft mc) {
        var current = mc.getConnection();
        if (connection != current || level != mc.level) {
            var pending = connection == current ? SESSION.pending(clock()) : null;
            connection = current;
            level = mc.level;
            // Keep only an unfinished attempt across an in-session world replacement.
            SESSION.clear();
            if (pending != null) SESSION.start(pending, clock());
            PUBLISHED.clear();
            menu = null;
            nextPoll = 0;
        }
    }

    static void tick(Minecraft mc, Consumer<Observation> sink) {
        synchronize(mc);
        long now = clock();
        Warp warp = SESSION.warp(now);
        if (warp == null || !ShopFishTracker.available(mc) || mc.player == null
                || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !(screen.getMenu() instanceof ChestMenu chest)
                || chest != mc.player.containerMenu) {
            menu = null;
            return;
        }
        String owner = owner(screen.getTitle().getString());
        if (owner == null) return;
        if (menu != chest) {
            menu = chest;
            // Let the server populate its container before reading the slots.
            nextPoll = now + POLL_MS;
            return;
        }
        if (now < nextPoll) return;
        nextPoll = now + POLL_MS;
        for (int i = 0; i < chest.getRowCount() * 9; i++) {
            var slot = chest.getSlot(i);
            if (slot.container == mc.player.getInventory()) continue;
            for (var observation : read(warp, owner, slot.getItem())) {
                if (PUBLISHED.putIfAbsent(observation, Boolean.TRUE) != null) continue;
                if (PUBLISHED.size() > MAX_OBSERVATIONS) PUBLISHED.pollFirstEntry();
                sink.accept(observation);
            }
        }
    }

    static String owner(String title) {
        var match = SHOP.matcher(clean(title));
        return match.matches() ? match.group(1) : null;
    }

    static List<Observation> read(Warp warp, String owner, ItemStack stack) {
        if (warp == null || owner == null || stack.isEmpty()) return List.of();
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        var goods = goods(stack);
        if (goods == null) return List.of();
        var lines = lore.lines().stream().map(line -> line.getString()).toList();
        var offers = offers(lines, owner, goods.maxBatch());
        var observations = new ArrayList<Observation>(offers.size());
        for (var offer : offers) observations.add(new Observation(warp.title(), warp.island(), owner, warp.command(), goods.species(),
            offer.side(), goods.unit(), offer.quantity(), goods.fishPerUnit(), offer.priceEach()));
        return List.copyOf(observations);
    }

    private static Goods goods(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock) {
            var contents = stack.get(DataComponents.CONTAINER);
            if (contents == null) return null;
            var inner = contents.nonEmptyItemCopyStream().iterator();
            String species = null;
            int count = 0, slots = 0;
            while (inner.hasNext()) {
                var fish = inner.next();
                var next = fishId(fish);
                if (next == null || species != null && !species.equals(next)
                        || ++slots > 27 || fish.getCount() < 1 || fish.getCount() > 64) return null;
                species = next;
                count += fish.getCount();
            }
            return count > 0 ? new Goods(species, Unit.SHULKER, count, 64) : null;
        }
        String species = fishId(stack);
        return species == null ? null : new Goods(species, Unit.FISH, 1, 64);
    }

    private static String fishId(ItemStack stack) {
        var fish = CurrentHaul.Fish.of(stack.getItem());
        if (fish == null || ArtisanFish.read(stack, fish) != null) return null;
        return switch (fish) {
            case COD -> "cod";
            case COOKED_COD -> "cooked_cod";
            case SALMON -> "salmon";
            case COOKED_SALMON -> "cooked_salmon";
            case PUFFERFISH -> "pufferfish";
            case TROPICAL_FISH -> "tropical_fish";
        };
    }

    static List<Offer> offers(List<String> lore, String owner, int maxBatch) {
        var offers = new java.util.EnumMap<Side, Offer>(Side.class);
        var invalid = java.util.EnumSet.noneOf(Side.class);
        for (String line : lore) {
            var text = BULLET.matcher(clean(line)).replaceFirst("");
            var match = OFFER.matcher(text);
            if (!match.matches()) {
                if (text.startsWith("Buying:")) invalid.add(Side.BUY);
                if (text.startsWith("Selling:")) invalid.add(Side.SELL);
                continue;
            }
            var side = "Buying".equals(match.group(1)) ? Side.BUY : Side.SELL;
            int quantity = Integer.parseInt(match.group(2));
            double price = money(match.group(3));
            if (quantity > maxBatch || price <= 0) { invalid.add(side); continue; }
            var value = new Offer(side, quantity, price);
            var previous = offers.putIfAbsent(side, value);
            if (previous != null && !previous.equals(value)) invalid.add(side);
        }
        // Trade instructions are only corroboration; never treat their total as a per-unit offer.
        for (String line : lore) {
            var match = ACTION.matcher(clean(line));
            if (!match.matches()) continue;
            Side side = "buy".equals(match.group(1)) ? Side.SELL : Side.BUY;
            var offer = offers.get(side);
            if (offer != null && (!owner.equalsIgnoreCase(match.group(4))
                    || offer.quantity() != Integer.parseInt(match.group(2))
                    || Math.abs(offer.priceEach() * offer.quantity() - money(match.group(5))) > 0.011))
                invalid.add(side);
        }
        for (var side : invalid) offers.remove(side);
        return List.copyOf(offers.values());
    }

    private static double money(String amount) {
        double value = Double.parseDouble(amount.replace(",", ""));
        return value > 0 && value <= 1e15 ? value : 0;
    }

    private static long clock() { return System.nanoTime() / 1_000_000; }

    private static String clean(String text) {
        return ChatFormatting.stripFormatting(text).replace('\u00a0', ' ').replaceAll("[ \\t]+", " ").strip();
    }

    static final class Session {
        private Warp attempt, destination;
        private long begunAt, arrivedAt, commandAt;
        private String typed = "";

        void clear() {
            attempt = destination = null;
            begunAt = arrivedAt = commandAt = 0;
            typed = "";
        }

        void start(Warp warp, long now) {
            clear();
            attempt = warp;
            begunAt = now;
        }

        Warp pending(long now) {
            return attempt != null && now >= begunAt && now - begunAt <= PENDING_MS ? attempt : null;
        }

        Warp warp(long now) {
            return destination != null && now >= arrivedAt && now - arrivedAt <= WARP_MS ? destination : null;
        }

        void command(String outgoing, long now) {
            String cleaned = clean(outgoing);
            if (!TRAVEL_COMMAND.matcher(cleaned).matches()) return;
            clear();
            var match = PW_COMMAND.matcher(cleaned);
            if (match.matches()) {
                typed = "/pw " + match.group(1).strip();
                commandAt = now;
            }
        }

        void message(String text, long now) {
            String cleaned = clean(text);
            var start = START.matcher(cleaned);
            if (start.matches()) {
                String command = now >= commandAt && now - commandAt <= 5_000 ? typed : "";
                start(new Warp(start.group(2).strip(), start.group(1).strip(), command), now);
                return;
            }
            var success = SUCCESS.matcher(cleaned);
            if (success.matches()) {
                var previous = pending(now);
                clear();
                var confirmed = new Warp(success.group(1).strip(), success.group(2).strip());
                if (previous != null && !confirmed.title().isEmpty() && !confirmed.island().isEmpty()
                        && previous.title().equals(confirmed.title()) && previous.island().equals(confirmed.island())) {
                    destination = new Warp(confirmed.title(), confirmed.island(), previous.command());
                    arrivedAt = now;
                }
                return;
            }
            if (MOVING.matcher(cleaned).matches() || FAILED.matcher(cleaned).matches()) clear();
        }
    }
}
