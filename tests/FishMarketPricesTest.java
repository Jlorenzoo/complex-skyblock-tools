package com.skyblocktoolkit;

import com.skyblocktoolkit.PriceSettings.Item;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class FishMarketPricesTest {
    private static final String MARKET = """
            {"market":{"rate":"75","fish":[
              [{"warp":"Bulk","buyer":"One","box":"12.42","stack":""},
               {"warp":"Stack buyer","buyer":"Two","stack":"0,46"},
               {"warp":"Incomplete","buyer":"","box":"500"}],
              [{"warp":"Stack buyer","buyer":"Two","stack":"0.608","box":"16"},
               {"warp":"Best Salmon","buyer":"Three","stack":"0.64"}],
              [{"warp":"Puffer","buyer":"One","stack":"0.8832","box":"0"}],
              []
            ]}}
            """;

    public static void main(String[] args) throws Exception {
        var clock = new AtomicLong();
        var wallClock = new AtomicLong(1000);
        var response = new AtomicReference<>(MARKET);
        var earlyRequest = new AtomicReference<CountDownLatch>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/market", exchange -> {
            try (exchange) {
                var latch = earlyRequest.get();
                if (latch != null) latch.countDown();
                byte[] body = response.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try {
            var market = new FishMarketPrices(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/market"), clock::get, wallClock::get);
            await(market, () -> market.state().hasSnapshot());
            check(market.state().checkedAt() == 1000, "A successful response records its check time");
            var prices = market.state().quotes();
            check(prices.get(Item.COD).warp().equals("Bulk") && prices.get(Item.COD).shulkerIgm() == 12_420_000,
                    "Equal stack and shulker bids keep the first offer and exclude incomplete rows");
            check(prices.get(Item.SALMON).warp().equals("Best Salmon") && prices.get(Item.SALMON).pieceIgm() == 10_000,
                    "Higher stack rate wins and normalizes to IGM per item");
            check(prices.get(Item.PUFFERFISH).shulkerIgm() == 23_846_400 && !prices.containsKey(Item.TROPICAL_FISH),
                    "Exact decimal prices and an empty fish list are supported");

            response.set(MARKET.replace("0,46", "0,50"));
            long menuOpenedAt = TimeUnit.SECONDS.toNanos(1);
            clock.set(menuOpenedAt);
            wallClock.set(2000);
            market.refresh(true);
            await(market, () -> market.state().quotes().get(Item.COD).warp().equals("Stack buyer"));
            check(market.state().quotes().get(Item.COD).shulkerIgm() == 13_500_000, "Opening Prices applies a saved price change");

            response.set("{\"market\":{\"fish\":[[]]}}");
            long backgroundRefreshAt = menuOpenedAt + TimeUnit.MINUTES.toNanos(1);
            var premature = new CountDownLatch(1);
            earlyRequest.set(premature);
            clock.set(backgroundRefreshAt - 1);
            market.refresh(false);
            check(!premature.await(150, TimeUnit.MILLISECONDS), "No background request before one minute");
            earlyRequest.set(null);
            clock.set(backgroundRefreshAt);
            wallClock.set(3000);
            await(market, () -> market.state().unavailable());
            check(market.state().quotes().get(Item.COD).shulkerIgm() == 13_500_000, "A malformed response preserves the last market prices");

            check(market.state().checkedAt() == 2000, "A failed refresh retains the last successful check time");

            wallClock.set(4000);
            response.set("{\"market\":{\"fish\":[[],[],[],[]]}}");
            market.refresh(true);
            await(market, () -> !market.state().unavailable());
            check(market.state().quotes().isEmpty(), "A valid empty market clears previous offers");
            check(market.state().checkedAt() == 4000, "An empty but valid response still counts as a check");
        } finally {
            server.stop(0);
        }
        verifySharedEditor();
        System.out.println("Fish Market ranking, refresh on open, one-minute polling and outage recovery passed");
    }

    private static void verifySharedEditor() throws Exception {
        var website = com.google.gson.JsonParser.parseString(MARKET).getAsJsonObject();
        var cod = new com.google.gson.JsonArray();
        cod.add(PlayerWarpOffers.input("Original", "Buyer", "460k", "12.42m").wire());
        website.getAsJsonObject("market").getAsJsonArray("fish").set(0, cod);
        var revisions = new com.google.gson.JsonObject();
        for (int i = 0; i < 4; i++) revisions.addProperty(Integer.toString(i), 4);
        website.add("revisions", revisions);
        var state = new AtomicReference<>(website);
        var touched = new AtomicReference<String>();
        var club = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        club.createContext("/api/market", exchange -> {
            try (exchange) {
                int status = 200;
                if ("PATCH".equals(exchange.getRequestMethod())) {
                    var payload = com.google.gson.JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                    var field = payload.get("field").getAsString();
                    touched.set(field);
                    var current = state.get().deepCopy();
                    var rev = current.getAsJsonObject("revisions");
                    if (payload.get("revision").getAsLong() != rev.get(field).getAsLong()) status = 409;
                    else {
                        current.getAsJsonObject("market").getAsJsonArray("fish").set(Integer.parseInt(field), payload.getAsJsonArray("value"));
                        rev.addProperty(field, rev.get(field).getAsLong() + 1);
                        state.set(current);
                    }
                }
                byte[] json = state.get().toString().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, json.length);
                exchange.getResponseBody().write(json);
            }
        });
        club.start();
        try {
            var service = new PlayerWarpOffers(URI.create("http://127.0.0.1:" + club.getAddress().getPort() + "/api/market"));
            var initial = service.load().get(5, TimeUnit.SECONDS).snapshot();
            check(initial.fish().getFirst().offers().getFirst().stack().equals("0.46"), "Existing website price appears as a shared offer");
            var change = PlayerWarpOffers.input("Original", "Buyer", "640k", "16m");
            check(change.stack().equals("0.64") && change.box().equals("16"), "Exact website units are millions");
            check(PlayerWarpOffers.input("New", "Two", "600000", "").stack().equals("0.6"), "Plain IGM and optional price");
            check(PlayerWarpOffers.input("New", "Two", "0,64m", "0").stack().equals("0.64"), "Decimal comma stays exact");
            check(PlayerWarpOffers.showIgm("0.64").equals("640000"), "Website field displays as IGM in game");
            boolean rejected = false;
            try { PlayerWarpOffers.input("New", "Two", "0", ""); } catch (IllegalArgumentException none) { rejected = true; }
            check(rejected, "Require a real price");
            var saved = service.save(0, initial, java.util.List.of(change)).get(5, TimeUnit.SECONDS);
            check(saved.ok() && "0".equals(touched.get()) && saved.snapshot().fish().get(1).revision() == 4,
                    "Saving one fish updates just its website row and preserves the other fish");
            check(saved.snapshot().best().get(Item.COD).shulkerIgm() == 17_280_000, "The confirmed save immediately gives the updated best quote");
            var conflict = service.save(0, initial, initial.fish().getFirst().offers()).get(5, TimeUnit.SECONDS);
            check(conflict.conflict() && conflict.snapshot().fish().getFirst().offers().getFirst().equals(change),
                    "A stale editor receives latest values and cannot overwrite them");
            var fromBrowser = state.get().deepCopy();
            fromBrowser.getAsJsonObject("revisions").addProperty("0", 6);
            fromBrowser.getAsJsonObject("market").getAsJsonArray("fish").get(0).getAsJsonArray().get(0).getAsJsonObject()
                .addProperty("stack", "0.68");
            state.set(fromBrowser);
            var reloaded = service.load().get(5, TimeUnit.SECONDS).snapshot();
            check(reloaded.fish().getFirst().offers().getFirst().stack().equals("0.68"), "Website edits flow back to the mod");
            check(PlayerWarpOffers.unchangedIndex(reloaded.fish().getFirst().offers(), change) == -1, "Do not rebase a changed offer");
        } finally {
            club.stop(0);
        }
    }

    private static void await(FishMarketPrices market, BooleanSupplier applied) throws InterruptedException {
        long start = System.nanoTime();
        while (!applied.getAsBoolean() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            market.refresh(false);
            Thread.sleep(5);
        }
        check(applied.getAsBoolean(), "Market update reached the client");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
