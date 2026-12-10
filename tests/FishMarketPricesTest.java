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
            long backgroundRefreshAt = menuOpenedAt + TimeUnit.HOURS.toNanos(12);
            var premature = new CountDownLatch(1);
            earlyRequest.set(premature);
            clock.set(backgroundRefreshAt - 1);
            market.refresh(false);
            check(!premature.await(150, TimeUnit.MILLISECONDS), "No background request before 12 hours");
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
        System.out.println("Fish Market ranking, refresh on open, 12-hour polling and outage recovery passed");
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
