package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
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

/** Passively reads merchant offers from verified shop containers on Complex. */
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

    static final String UNKNOWN_LOCATION = "Warp not confirmed";
    private static final long PENDING_MS = 15_000, WARP_MS = 5 * 60_000, POLL_MS = 250;
    private static final Pattern START = Pattern.compile("^[✔✓] Teleporting to ([^\"]{1,80})'s Warp \"([^\"]{1,100})\"(?:\\.{3}|…)$");
    private static final Pattern SUCCESS = Pattern.compile("^[✔✓] Teleported to \"([^\"]{1,100})\" on ([^\"]{1,80})\\.$");
    private static final Pattern PW_COMMAND = Pattern.compile("^/?(?:pw|pwarp) ([A-Za-z0-9_][A-Za-z0-9_ -]{0,48})$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAVEL_COMMAND = Pattern.compile(
        "^/?(?:pw|pwarp|is|island|warp|spawn|home|back|hub|server|realm|tomb)(?: .*)?$", Pattern.CASE_INSENSITIVE);
    // Complex sends the Pharaoh rank as [Pharaoh➕]. Rank glyphs are separate from the account.
    private static final String RANKS = "(?:\\[[\\p{L}\\p{N}\\p{So}\\p{Co}_ +＋.!-]{1,28}\\] *){0,3}";
    private static final String ACCOUNT = "([A-Za-z0-9_]{3,16})";
    private static final Pattern SHOP = Pattern.compile("^" + RANKS + ACCOUNT + "'s Shop$");
    private static final String AMOUNT = "(?:[0-9]{1,15}|[0-9]{1,3}(?:,[0-9]{3}){1,4})(?:\\.[0-9]{1,2})?";
    private static final Pattern BULLET = Pattern.compile("^[\\p{So}\\p{Co}➜➤➡→➔▶»+•]{1,4} *");
    private static final Pattern OFFER = Pattern.compile("^(Buying|Selling): ([1-9][0-9]{0,3})x for \\$(" + AMOUNT + ")/each$");
    private static final Pattern ACCOUNT_NAME = Pattern.compile("^" + ACCOUNT + "$");
    private static final Pattern OWN_OFFER = Pattern.compile(
        "^(Buying from players|Selling to players): ([1-9][0-9]{0,3})x for \\$" + "(" + AMOUNT + ")/each$");
    private static final Pattern ACTION = Pattern.compile(
        "^(?:Left|Right) Click to (give|buy|sell) ([1-9][0-9]{0,3})x (.{1,80}?) (?:to|from) "
            + RANKS + ACCOUNT + " for \\$(" + AMOUNT + ")\\.?$");
    private static final Pattern MOVING = Pattern.compile("^(?:[✔✓✖✘❌] )?(?:Teleport(?:ing|ed)|You were teleported|Teleportation)\\b.*");
    private static final Pattern FAILED = Pattern.compile("^(?:[✖✘❌] )?(?:Failed to teleport|Could not teleport|Cannot teleport|You cannot teleport|Warp not found)\\b.*");
    private static final Session SESSION = new Session();
    private static LinkedHashSet<Observation> previousListings = new LinkedHashSet<>();
    private static Object network, connection, level, menu;
    private static long nextPoll;
    private static String lastShopStatus = "No player fish shop read in this session.";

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
            previousListings.clear();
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
        var currentNetwork = ServerSession.key(mc);
        var current = mc.getConnection();
        if (!Objects.equals(network, currentNetwork) || connection != current || level != mc.level) {
            SESSION.worldChanged("complex".equals(currentNetwork) && Objects.equals(network, currentNetwork), clock());
            network = currentNetwork;
            connection = current;
            level = mc.level;
            previousListings.clear();
            menu = null;
            nextPoll = 0;
            lastShopStatus = "No player fish shop read in this session.";
        }
    }

    static void tick(Minecraft mc, Consumer<Observation> sink) {
        synchronize(mc);
        long now = clock();
        if (!ShopFishTracker.available(mc) || mc.player == null
                || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !(screen.getMenu() instanceof ChestMenu chest)
                || chest != mc.player.containerMenu) {
            menu = null;
            return;
        }
        String title = screen.getTitle().getString();
        boolean own = ownShop(title);
        String owner = owner(title, mc.player.getName().getString());
        if (owner == null) return;
        if (menu != chest) {
            menu = chest;
            previousListings.clear();
            // Read already populated slots on the first tick; retry if the contents arrive later.
            nextPoll = now;
            lastShopStatus = "Opened " + owner + "'s shop; no verified fish offer yet.";
        }
        if (now < nextPoll) return;
        nextPoll = now + POLL_MS;
        String island = ChefTimerState.parseSidebarIsland(ChefTimerTracker.sidebarLines(mc), false);
        Warp warp = SESSION.shopLocation(owner, island, now);
        var current = new LinkedHashSet<Observation>();
        readListings(chest, warp, owner, own, current::add);
        if (!current.isEmpty()) {
            lastShopStatus = "Read fish offers from " + owner + "'s shop.";
            for (var observation : current) {
                if (!previousListings.contains(observation)) sink.accept(observation);
            }
        }
        previousListings = current;
    }

    static void readListings(ChestMenu chest, Warp warp, String owner, Consumer<Observation> sink) {
        readListings(chest, warp, owner, false, sink);
    }

    private static void readListings(ChestMenu chest, Warp warp, String owner, boolean own, Consumer<Observation> sink) {
        for (int i = 0; i < chest.getRowCount() * 9; i++) {
            var slot = chest.getSlot(i);
            read(warp, owner, slot.getItem(), own).forEach(sink);
        }
    }

    static String lastShopStatus() { return lastShopStatus; }

    static String owner(String title) {
        var match = SHOP.matcher(clean(title));
        return match.matches() ? match.group(1) : null;
    }

    private static boolean ownShop(String title) { return "Your Chestshop".equals(clean(title)); }

    static String owner(String title, String account) {
        if (!ownShop(title)) return owner(title);
        return account != null && ACCOUNT_NAME.matcher(account).matches() ? account : null;
    }

    static List<Observation> read(Warp warp, String owner, ItemStack stack) {
        return read(warp, owner, stack, false);
    }

    static List<Observation> read(Warp warp, String owner, ItemStack stack, boolean own) {
        if (owner == null || stack.isEmpty()) return List.of();
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        var goods = goods(stack);
        if (goods == null) return List.of();
        var lines = lore.lines().stream().flatMap(line -> line.getString().lines()).toList();
        // A sidebar identifies the island only. Without a confirmed warp, require the trade
        // instruction to corroborate the owner, quantity and unit price.
        var offers = own ? ownOffers(lines, goods.maxBatch())
            : offers(lines, owner, goods.maxBatch(), warp == null || warp.title().equals(shopName(owner)));
        if (warp == null) warp = new Warp(shopName(owner), UNKNOWN_LOCATION);
        var observations = new ArrayList<Observation>(offers.size());
        for (var offer : offers) observations.add(new Observation(warp.title(), warp.island(), owner, warp.command(), goods.species(),
            offer.side(), goods.unit(), offer.quantity(), goods.fishPerUnit(), offer.priceEach()));
        return List.copyOf(observations);
    }

    static String shopName(String owner) { return owner + "'s Shop"; }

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

    private static List<Offer> ownOffers(List<String> lore, int maxBatch) {
        var offers = new java.util.EnumMap<Side, Offer>(Side.class);
        var invalid = java.util.EnumSet.noneOf(Side.class);
        var controls = java.util.EnumSet.noneOf(Side.class);
        var off = java.util.EnumSet.noneOf(Side.class);
        for (String line : lore) {
            String text = BULLET.matcher(clean(line)).replaceFirst("");
            if (text.equals("Left Click: Set Buy Price (you pay)")) controls.add(Side.BUY);
            if (text.equals("Right Click: Set Sell Price (they pay)")) controls.add(Side.SELL);
            Side side = text.startsWith("Buying from players:") ? Side.BUY
                : text.startsWith("Selling to players:") ? Side.SELL : null;
            if (side == null) continue;
            if (text.endsWith(": Off")) { off.add(side); continue; }
            var match = OWN_OFFER.matcher(text);
            if (!match.matches()) { invalid.add(side); continue; }
            int quantity = Integer.parseInt(match.group(2));
            double price = money(match.group(3));
            if (quantity > maxBatch || price <= 0 || price > 1e12) { invalid.add(side); continue; }
            var value = new Offer(side, quantity, price);
            var prior = offers.putIfAbsent(side, value);
            if (prior != null && !prior.equals(value)) invalid.add(side);
        }
        offers.keySet().retainAll(controls);
        for (var side : invalid) offers.remove(side);
        for (var side : off) offers.remove(side);
        return List.copyOf(offers.values());
    }

    static List<Offer> offers(List<String> lore, String owner, int maxBatch) {
        return offers(lore, owner, maxBatch, false);
    }

    private static List<Offer> offers(List<String> lore, String owner, int maxBatch, boolean requireAction) {
        var offers = new java.util.EnumMap<Side, Offer>(Side.class);
        var corroborated = java.util.EnumSet.noneOf(Side.class);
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
            if (quantity > maxBatch || price <= 0 || price > 1e12) { invalid.add(side); continue; }
            var value = new Offer(side, quantity, price);
            var previous = offers.putIfAbsent(side, value);
            if (previous != null && !previous.equals(value)) invalid.add(side);
        }
        // Trade instructions are only corroboration; never treat their total as a per-unit offer.
        for (int i = 0; i < lore.size(); i++) {
            String text = BULLET.matcher(clean(lore.get(i))).replaceFirst("");
            if (text.startsWith("Left Click to ") || text.startsWith("Right Click to ")) {
                if (i + 1 < lore.size()) {
                    String continuation = clean(lore.get(i + 1));
                    if (continuation.startsWith("to ") || continuation.startsWith("from ")) text += " " + continuation;
                }
                var match = ACTION.matcher(text);
                if (!match.matches()) continue;
                Side side = "buy".equals(match.group(1)) ? Side.SELL : Side.BUY;
                var offer = offers.get(side);
                if (offer == null) continue;
                if (!owner.equalsIgnoreCase(match.group(4)) || offer.quantity() != Integer.parseInt(match.group(2))
                        || Math.abs(offer.priceEach() * offer.quantity() - money(match.group(5))) > 0.011) invalid.add(side);
                else corroborated.add(side);
            }
        }
        for (var side : invalid) offers.remove(side);
        corroborated.retainAll(offers.keySet());
        if (requireAction && corroborated.isEmpty()) return List.of();
        return List.copyOf(offers.values());
    }

    private static double money(String amount) {
        double value = Double.parseDouble(amount.replace(",", ""));
        return value > 0 && value <= 1e15 ? value : 0;
    }

    private static long clock() { return System.nanoTime() / 1_000_000; }

    private static String clean(String text) {
        return ChatFormatting.stripFormatting(text).replaceAll("[\\p{Cf}\\uFE0E\\uFE0F]", "").replaceAll("[\\p{Zs}\\t]+", " ").strip();
    }

    static final class Session {
        private Warp attempt, destination;
        private long begunAt, arrivedAt, commandAt;
        private long travelAt = Long.MIN_VALUE;
        private String typed = "";

        void clear() {
            attempt = destination = null;
            begunAt = arrivedAt = commandAt = 0;
            typed = "";
            travelAt = Long.MIN_VALUE;
        }

        void worldChanged(boolean sameNetwork, long now) {
            // Complex can confirm a warp just before the proxy replaces the client world.
            if (!sameNetwork || !recent(travelAt, now, PENDING_MS)
                    && (destination == null || !recent(arrivedAt, now, PENDING_MS))) clear();
        }

        Warp shopLocation(String owner, String sidebarIsland, long now) {
            if (recent(travelAt, now, PENDING_MS)) return null;
            boolean sidebarMatches = destination != null && !sidebarIsland.isBlank()
                && ChefTimerState.islandKey(sidebarIsland).equals(ChefTimerState.islandKey(destination.island()));
            if (sidebarMatches || warp(now) != null && (sidebarIsland.isBlank() || recent(arrivedAt, now, 5_000))) {
                return destination;
            }
            if (destination != null && !sidebarIsland.isBlank()) clear();
            return sidebarIsland.isBlank() ? null : new Warp(shopName(owner), sidebarIsland);
        }

        private static boolean recent(long then, long now, long duration) {
            return then != Long.MIN_VALUE && now >= then && now - then <= duration;
        }

        void start(Warp warp, long now) {
            clear();
            attempt = warp;
            begunAt = now;
            travelAt = now;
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
            travelAt = now;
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
                String command = recent(commandAt, now, PENDING_MS) ? typed : "";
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
            if (MOVING.matcher(cleaned).matches() || FAILED.matcher(cleaned).matches()) {
                clear();
                travelAt = now;
            }
        }
    }
}
