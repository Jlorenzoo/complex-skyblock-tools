package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

public final class PlayerWarpShopTrackerTest {
    private static final String BEGIN = "✔ Teleporting to Jitts on da rise's Warp \"THE BEST FISH  MARKET\"...";
    private static final String ARRIVE = "✔ Teleported to \"THE BEST FISH MARKET\" on Jitts on da rise.";
    private static final String OWNER = "AvatarJacob";

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindFixtureComponents();
        var warp = verifiesArrival();
        verifiesListings(warp);
        verifiesRankedMerchant(warp);
        verifiesOwnChestshop(warp);
        verifiesShopAfterRestart();
        verifiesTransferAndSidebar();
        verifiesPublicOfferPayload(warp);
        verifiesLatestMarketQuote();
        verifiesDurableUpload(warp);
        System.out.println("PASS: confirmed /pw context, real contents, exact merchant action and unit prices");
    }

    static void bindFixtureComponents() throws Exception {
        // 26.2 binds default item components during resource loading, after its registry bootstrap.
        // On 1.21.11 they are already attached to the item.
        java.lang.reflect.Method bound, bind;
        try {
            bound = net.minecraft.core.Holder.Reference.class.getMethod("areComponentsBound");
            bind = net.minecraft.core.Holder.Reference.class.getMethod("bindComponents", net.minecraft.core.component.DataComponentMap.class);
        } catch (NoSuchMethodException previousVersion) { return; }
        for (var holder : net.minecraft.core.registries.BuiltInRegistries.ITEM.listElements().toList()) {
            if (!(Boolean) bound.invoke(holder)) bind.invoke(holder, net.minecraft.core.component.DataComponentMap.builder()
                .set(DataComponents.MAX_STACK_SIZE, 64).set(DataComponents.ITEM_NAME, Component.literal("Test item")).build());
        }
    }

    private static PlayerWarpShopTracker.Warp verifiesArrival() {
        var session = new PlayerWarpShopTracker.Session();
        session.message(ARRIVE, 100);
        check(session.warp(100) == null, "unpaired success rejected");
        session.message(BEGIN, 200);
        session.message("[VIP] AvatarJacob: " + ARRIVE, 300);
        check(session.warp(300) == null, "player message ignored");
        session.message(ARRIVE.replace("on Jitts on da rise.", "on a different island."), 400);
        session.message(ARRIVE, 500);
        check(session.warp(500) == null, "mismatched arrivals clear the attempt");
        session.message(BEGIN, 600);
        session.message("✖ Failed to teleport", 700);
        session.message(ARRIVE, 800);
        check(session.warp(800) == null, "failed attempts never arm shops");
        session.command("pwarp fishmarket", 900);
        session.message("§a" + BEGIN, 1_000);
        session.message(ARRIVE, 1_100);
        var warp = session.warp(1_100);
        check(warp != null && warp.title().equals("THE BEST FISH MARKET") && warp.island().equals("Jitts on da rise")
            && warp.command().equals("/pw fishmarket"), "the exact observed pair binds the real command");
        check(session.warp(1_100 + 5 * 60_000 + 1) == null, "old warp expires");
        session.command("/spawn", 1_200);
        check(session.warp(1_200) == null, "a different teleport invalidates the visit immediately");
        session.command("pw example", 2_000);
        session.message(BEGIN, 3_000);
        session.message(ARRIVE, 20_000);
        check(session.warp(20_000) == null, "stale pending transition cannot arm a visit");
        session.message(BEGIN, 20_100);
        session.message(ARRIVE, 20_200);
        check(session.warp(20_200).command().isEmpty(), "GUI arrivals do not invent commands");
        session.message("✔ Teleporting to spawn...", 20_300);
        check(session.warp(20_300) == null, "unrelated server teleports invalidate the visit");
        return warp;
    }

    private static void verifiesListings(PlayerWarpShopTracker.Warp warp) {
        check(OWNER.equals(PlayerWarpShopTracker.owner("§6AvatarJacob's Shop"))
            && PlayerWarpShopTracker.owner("Fish Shop") == null, "only merchant account titles accepted");

        var box = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("brown_shulker_box")));
        var contents = new ArrayList<ItemStack>();
        for (int i = 0; i < 27; i++) contents.add(new ItemStack(Items.COOKED_COD, 64));
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        lore(box, "Cooked Cod x64", "Cooked Cod x64", "and 22 more...",
            "◆ Buying: 1x for $12,000,000/each", "Market: $10.82M/ea avg",
            "Left Click to give 1x Brown Shulker Box to AvatarJacob for $12,000,000");
        var cod = PlayerWarpShopTracker.read(warp, OWNER, box).getFirst();
        check(cod.species().equals("cooked_cod") && cod.side() == PlayerWarpShopTracker.Side.BUY
            && cod.unit() == PlayerWarpShopTracker.Unit.SHULKER && cod.fishPerUnit() == 1728
            && cod.quantity() == 1 && cod.priceEach() == 12_000_000 && cod.warpCommand().equals("/pw fishmarket"),
            "known full box costs 12m per unit using real item components");

        var salmon = new ItemStack(Items.SALMON, 64);
        lore(salmon, "◆ Buying: 64x for $9,000/each", "Market: $14,000/ea avg",
            "Left Click to give 64x Salmon to AvatarJacob for $576,000");
        var raw = PlayerWarpShopTracker.read(warp, OWNER, salmon).getFirst();
        check(raw.species().equals("salmon") && raw.side() == PlayerWarpShopTracker.Side.BUY
            && raw.unit() == PlayerWarpShopTracker.Unit.FISH && raw.fishPerUnit() == 1
            && raw.quantity() == 64 && raw.priceEach() == 9000, "direct salmon price is 9k a fish, not 576k");

        var colored = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("pink_shulker_box")));
        colored.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
            List.of(new ItemStack(Items.TROPICAL_FISH, 64), new ItemStack(Items.TROPICAL_FISH, 12))));
        lore(colored, "◆ Buying: 1x for $150,000/each", "◆ Selling: 1x for $185,000.25/each",
            "Right Click to buy 1x Pink Shulker Box from AvatarJacob for $185,000.25");
        var two = PlayerWarpShopTracker.read(warp, OWNER, colored);
        check(two.size() == 2 && two.get(1).side() == PlayerWarpShopTracker.Side.SELL
            && two.get(1).priceEach() == 185000.25 && two.getFirst().fishPerUnit() == 76
            && two.getFirst().species().equals("tropical_fish"), "partial colored boxes retain exact contents and buy/sell directions");
        colored.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
            List.of(new ItemStack(Items.PUFFERFISH, 64), new ItemStack(Items.TROPICAL_FISH, 12))));
        check(PlayerWarpShopTracker.read(warp, OWNER, colored).isEmpty(), "mixed fish box rejected");
        colored.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
            List.of(new ItemStack(Items.PUFFERFISH, 64), new ItemStack(Items.DIAMOND, 12))));
        check(PlayerWarpShopTracker.read(warp, OWNER, colored).isEmpty(), "non-fish filler invalidates the box");
        colored.remove(DataComponents.CONTAINER);
        check(PlayerWarpShopTracker.read(warp, OWNER, colored).isEmpty(), "preview text alone cannot identify unknown contents");

        for (var item : List.of(Items.COD, Items.SALMON, Items.COOKED_COD, Items.COOKED_SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH)) {
            var stack = new ItemStack(item);
            lore(stack, "◆ Buying: 1x for $7,000/each");
            check(PlayerWarpShopTracker.read(warp, OWNER, stack).size() == 1, "canonical vanilla species recognized: " + item);
        }
        check(PlayerWarpShopTracker.offers(List.of("Market: $10.82M/ea avg",
            "Left Click to give 64x Salmon to AvatarJacob for $576,000"), OWNER, 64).isEmpty(), "never infer from Market or trade total");
        check(PlayerWarpShopTracker.offers(List.of("◆ Buying: 64x for $9,000/each",
            "Left Click to give 64x Salmon to SomeoneElse for $576,000"), OWNER, 64).isEmpty(), "mismatched shop owner rejected");
        check(PlayerWarpShopTracker.offers(List.of("◆ Buying: 64x for $9,000/each",
            "Left Click to give 64x Salmon to AvatarJacob for $57,600"), OWNER, 64).isEmpty(), "unit and stated total must agree");
        check(PlayerWarpShopTracker.offers(List.of("◆ Buying: 64x for $9,000/each",
            "◆ Buying: 32x for $8,000/each"), OWNER, 64).isEmpty(), "contradictory offer lines rejected");
        check(PlayerWarpShopTracker.offers(List.of("◆ Buying: 9999x for $9,000/each",
            "◆ Selling: 1x for $12M/each"), OWNER, 64).isEmpty(), "implausible batch and abbreviated currencies rejected");
    }

    private static void verifiesOwnChestshop(PlayerWarpShopTracker.Warp warp) {
        String owner = PlayerWarpShopTracker.owner("Your Chestshop", "JLorenzoo");
        check("JLorenzoo".equals(owner)
            && PlayerWarpShopTracker.owner("Your Chestshop", "invalid name") == null
            && PlayerWarpShopTracker.owner("Private Chestshop", owner) == null,
            "only the exact owner menu binds to the current account");
        var box = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
            net.minecraft.resources.Identifier.withDefaultNamespace("pink_shulker_box")));
        var contents = new ArrayList<ItemStack>();
        for (int i = 0; i < 27; i++) contents.add(new ItemStack(Items.COOKED_SALMON, 64));
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        lore(box, "Cooked Salmon x64", "and 22 more...", "✦ Buying from players: 1x for $21,000,000/each",
            "✦ Selling to players: Off", "✦ Market: $42.11K/ea avg (7d, 75 sales)", "✦ In your chest: 0x",
            "➜ Left Click: Set Buy Price (you pay)", "➜ Right Click: Set Sell Price (they pay)", "➜ Press Q: Stop Trading");
        var rows = PlayerWarpShopTracker.read(warp, owner, box, true);
        check(rows.size() == 1, "own fish menu records only the enabled offer");
        var buy = rows.getFirst();
        check(buy.owner().equals(owner) && buy.species().equals("cooked_salmon")
            && buy.unit() == PlayerWarpShopTracker.Unit.SHULKER && buy.fishPerUnit() == 1728
            && buy.quantity() == 1 && buy.priceEach() == 21_000_000 && buy.side() == PlayerWarpShopTracker.Side.BUY
            && buy.warpCommand().equals(warp.command()), "own listing records 21m per full cooked salmon shulker");
        check(PlayerWarpShopTracker.read(warp, owner, box).isEmpty(), "owner tooltip is not accepted in visitor mode");
        lore(box, "Selling to players: 1x for $22,000,000/each", "Right Click: Set Sell Price (they pay)");
        var sell = PlayerWarpShopTracker.read(warp, owner, box, true);
        check(sell.size() == 1 && sell.getFirst().side() == PlayerWarpShopTracker.Side.SELL, "owner selling is distinct from buying");
        lore(box, "Buying from players: 1x for $21,000,000/each", "Market: $42.11K/ea avg");
        check(PlayerWarpShopTracker.read(warp, owner, box, true).isEmpty(), "missing owner control fails closed");
        lore(box, "Buying from players: 1x for $21,000,000/each", "Buying from players: Off",
            "Left Click: Set Buy Price (you pay)");
        check(PlayerWarpShopTracker.read(warp, owner, box, true).isEmpty(), "disabled offer cannot be published");
    }

    private static void verifiesRankedMerchant(PlayerWarpShopTracker.Warp warp) {
        String owner = PlayerWarpShopTracker.owner("§7[§6Pharaoh+§7] §fFermentedTime's Shop");
        check("FermentedTime".equals(owner)
            && "FermentedTime".equals(PlayerWarpShopTracker.owner("[Pharaoh+]FermentedTime's Shop"))
            && "FermentedTime".equals(PlayerWarpShopTracker.owner("[Pharaoh➕] FermentedTime's Shop"))
            && PlayerWarpShopTracker.owner("[Pharaoh+] Fish Shop") == null
            && PlayerWarpShopTracker.owner("Random [Pharaoh+] FermentedTime's Shop") == null,
            "rank tags are not part of the owner; unrelated menus still do not masquerade as shops");
        var cod = new ItemStack(Items.COOKED_COD, 64);
        lore(cod, "✦ Buying: 64x for $8,000/each", "✦ Market: $6.84K/ea avg (7d, 12086 sales)",
            "➜ Left Click to give 64x Cooked Cod to [Pharaoh+] FermentedTime for $512,000",
            "➜ Shift Click to view price history.");
        var rows = PlayerWarpShopTracker.read(warp, owner, cod);
        check(rows.size()==1 && rows.getFirst().owner().equals("FermentedTime")
            && rows.getFirst().species().equals("cooked_cod") && rows.getFirst().quantity()==64
            && rows.getFirst().priceEach()==8_000 && rows.getFirst().side()==PlayerWarpShopTracker.Side.BUY,
            "the ranked-shop screenshot records 8k per cooked cod, not the 512k batch or market average");
        check(PlayerWarpShopTracker.offers(List.of("✦ Buying: 64x for $8,000/each",
            "➜ Left Click to give 64x Cooked Cod to [Pharaoh+] SomeoneElse for $512,000"), owner, 64).isEmpty(),
            "a rank tag must not bypass owner corroboration");
        check(PlayerWarpShopTracker.offers(List.of("✦ Buying: 64x for $8,000/each",
            "➜ Left Click to give 64x Cooked Cod to [Pharaoh+] FermentedTime for $520,000"), owner, 64).isEmpty(),
            "a ranked action still needs the correct total");
        check(PlayerWarpShopTracker.offers(List.of("✦ Buying: 64x for $8,000/each",
            "✧ Buying: 64x for $8K/each"), owner, 64).isEmpty(), "styled malformed duplicates don't pollute prices");
    }

    private static void verifiesShopAfterRestart() {
        String owner = PlayerWarpShopTracker.owner("[Pharaoh➕] FermentedTime's Shop");
        var cod = new ItemStack(Items.COOKED_COD, 64);
        lore(cod, "❖ Buying: 64x for $8,000/each", "❖ Market: $6.85K/ea avg (7d, 12179 sales)",
                "➜ Left Click to give 64x Cooked Cod",
                "to [Pharaoh➕] FermentedTime for $512,000",
                "➜ Shift Click to view price history.");
        var rows = PlayerWarpShopTracker.read(null, owner, cod);
        check(rows.size()==1 && rows.getFirst().priceEach()==8_000 && rows.getFirst().owner().equals("FermentedTime"),
              "screenshot offer records after restart without a fresh /pw pair");
        var record = rows.getFirst();
        check(record.island().equals(PlayerWarpShopTracker.UNKNOWN_LOCATION)
                && record.warp().equals("FermentedTime's Shop") && record.warpCommand().isBlank(),
              "unknown warp does not borrow a previous island or fabricate a copyable command");

        var service = new PwarpObservations(java.net.URI.create("https://example.invalid"));
        service.collect(record);
        var local = service.localRecent();
        check(local.size() == 1 && local.getFirst().priceEach() == 8_000,
              "capture becomes visible locally before HTTP can run");
        var wire = PwarpObservations.parse(PwarpObservations.payload(
                List.of(new PwarpObservations.Report(record, local.getFirst().observedAt(), 0))));
        check(PwarpObservations.combined(wire, local).size()==1, "local and synchronized views deduplicate");

        lore(cod, "◆ Buying: 64x for $8,000/each", "Market: $6.85K/ea avg (7d, 12179 sales)");
        check(PlayerWarpShopTracker.read(null, owner, cod).isEmpty(), "unconfirmed warp requires corroborating action");
        lore(cod, "◆ Buying: 64x for $8,000/each",
              "➜ Left Click to give 64x Cooked Cod", "to [Pharaoh➕] SomeoneElse for $512,000");
        check(PlayerWarpShopTracker.read(null, owner, cod).isEmpty(), "split action with inconsistent owner rejected");
    }

    private static void verifiesPublicOfferPayload(PlayerWarpShopTracker.Warp warp) {
        var record = new PlayerWarpShopTracker.Observation(warp.title(), warp.island(), OWNER, warp.command(),
            "salmon", PlayerWarpShopTracker.Side.BUY, PlayerWarpShopTracker.Unit.FISH,64,1,9000.0);
        String payload = PwarpObservations.payload(List.of(new PwarpObservations.Report(record, 1796912400000L,0)));
        var stored = PwarpObservations.parse(payload).getFirst();
        check(stored.island().equals("Jitts on da rise") && stored.owner().equals(OWNER)
            && stored.warpCommand().equals("/pw fishmarket") && stored.side().equals("BUY")
            && stored.quantity()==64 && stored.priceEach()==9000, "observed offer round-trips to the site without losing its unit");
        check(!payload.contains("inventory") && !payload.contains("haul") && !payload.contains("playerId"),
            "report contains only the observed public offer");
        check(PwarpObservations.parse(payload.replace("/pw fishmarket","/sell all")).getFirst().warpCommand().isBlank(),
            "never expose an unrelated command returned by the feed");
    }

    private static void verifiesTransferAndSidebar() {
        var session = new PlayerWarpShopTracker.Session();
        session.command("pw fishmarket", 100_000);
        session.message(BEGIN, 100_100);
        session.message(ARRIVE, 100_200);
        session.worldChanged(true, 100_300);
        check(session.shopLocation(OWNER, "", 100_400).command().equals("/pw fishmarket"),
            "a confirmation received before the Complex transfer keeps the island, warp title and typed command");
        String header = ChefTimerState.parseSidebarIsland(
            List.of("Jitts on da rise (Lvl. 21) #3", "Owner: [Pharaoh+] AvatarJacob"), false);
        check(session.shopLocation(OWNER, header, 700_000).title().equals("THE BEST FISH MARKET"),
            "the matching island sidebar keeps the warp usable after five minutes");
        session.worldChanged(false, 700_100);
        var island = session.shopLocation(OWNER, header, 700_200);
        check(island.island().equals("Jitts on da rise") && island.command().isBlank(),
            "a reconnect uses the current scoreboard without reusing an old warp command");
        check(ChefTimerState.parseSidebarIsland(List.of("Owner: AvatarJacob"), false).isEmpty(),
            "the owner line alone gives no island name");
        session.command("pwarp another", 701_000);
        check(session.shopLocation(OWNER, header, 701_100) == null, "travel suppresses the old island sidebar");

        var salmon = new ItemStack(Items.SALMON, 64);
        lore(salmon, "✦ Buying: 64x for $9,000/each", "✦ Selling: 64x for $10,000/each",
            "→ Left Click to give 64x Salmon\nto AvatarJacob for $576,000");
        check(PlayerWarpShopTracker.read(island, OWNER, salmon).size() == 2,
            "a corroborated split instruction permits reading both quoted sides on the named island");
    }

    private static void verifiesLatestMarketQuote() {
        var old = new PwarpObservations.Seen("GoldRush", "Island", "FermentedTime", "/pw GoldRush",
            "cooked_cod", "BUY", "FISH", 32, 1, 15000, 50);
        var box = new PwarpObservations.Seen("GoldRush", "Island", "FermentedTime", "/pw GoldRush",
            "cooked_cod", "BUY", "SHULKER", 1, 1728, 12_000_000, 75);
        var fish = new PwarpObservations.Seen("FermentedTime's Shop", "Island", "FermentedTime", "",
            "cooked_cod", "BUY", "FISH", 64, 1, 8000, 100);
        var duplicate = new PwarpObservations.Seen("FermentedTime's Shop", PlayerWarpShopTracker.UNKNOWN_LOCATION, "FermentedTime", "",
            "cooked_cod", "BUY", "FISH", 64, 1, 8000, 110);
        var rows = MarketOfferBook.latest(List.of(old, box, fish, duplicate));
        check(rows.size()==1 && rows.getFirst().fish().equals(fish) && rows.getFirst().shulker().equals(box),
            "the named warp and its island-only capture share a row with one latest quote per unit");
        check(rows.getFirst().strongest().equals(fish) && rows.getFirst().equivalent()==13_824_000
            && rows.getFirst().matches(PlayerWarpOffers.input("GoldRush", "FermentedTime", "460k", "")),
            "rank on the better current unit rate and match the previously entered warp");
        var raw = new PwarpObservations.Seen("GoldRush", "Island", "FermentedTime", "/pw GoldRush",
            "cod", "BUY", "FISH", 64, 1, 6500, 100);
        var seller = new PwarpObservations.Seen("Fishies+", "Another island", "Memes2k21", "/pw fishies",
            "cooked_cod", "SELL", "FISH", 64, 1, 6000, 105);
        var buyers = MarketOfferBook.buyerShops(List.of(old, box, fish, raw, seller));
        check(buyers.size()==1 && buyers.getFirst().size()==2
            && buyers.getFirst().stream().anyMatch(quote -> quote.location().species().equals("cod")),
            "raw and cooked rates share one warp row, and seller-only shops never enter the buyer ranking");
    }

    private static void verifiesDurableUpload(PlayerWarpShopTracker.Warp warp) throws Exception {
        var file = java.nio.file.Files.createTempFile("pwarp-test-", ".json");
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        var uploaded = new java.util.concurrent.CompletableFuture<List<PwarpObservations.Seen>>();
        server.createContext("/offers", request -> {
            try (request) {
                var offers = PwarpObservations.parse(new String(request.getRequestBody().readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8));
                var response = ("{\"accepted\":" + offers.size() + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                request.sendResponseHeaders(200, response.length);
                request.getResponseBody().write(response);
                uploaded.complete(offers);
            }
        });
        server.start();
        try {
            var endpoint = java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/offers");
            var service = new PwarpObservations(endpoint, file);
            service.collect(new PlayerWarpShopTracker.Observation(warp.title(), warp.island(), OWNER, warp.command(),
                "salmon", PlayerWarpShopTracker.Side.BUY, PlayerWarpShopTracker.Unit.FISH, 64, 1, 9000));
            service.persist();
            var resumed = new PwarpObservations(endpoint, file);
            check(resumed.localRecent().size() == 1, "captured offers remain visible after restart");
            resumed.tick();
            check(uploaded.get(5, java.util.concurrent.TimeUnit.SECONDS).equals(resumed.localRecent()),
                "a pending upload is restored and submits the same island, owner and exact offer");
        } finally {
            server.stop(0);
            java.nio.file.Files.deleteIfExists(file);
        }
    }

    private static void lore(ItemStack stack, String... lines) {
        stack.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lines).<Component>map(Component::literal).toList()));
    }

    private static void check(boolean test, String message) {
        if (!test) throw new AssertionError(message);
    }
}
