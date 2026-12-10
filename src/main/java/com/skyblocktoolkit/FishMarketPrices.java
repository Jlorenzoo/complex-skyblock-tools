package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.skyblocktoolkit.PriceSettings.Item;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

final class FishMarketPrices {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/market");
    static final FishMarketPrices INSTANCE = new FishMarketPrices(ENDPOINT, System::nanoTime);
    private static final long REFRESH_INTERVAL = TimeUnit.MINUTES.toNanos(1);
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;
    private static final int STACKS_PER_SHULKER = PriceSettings.ItemUnit.SHULKER.count / PriceSettings.ItemUnit.STACK.count;
    // The website's fish array uses this order.
    private static final List<Item> FISH = List.of(Item.COD, Item.SALMON, Item.PUFFERFISH, Item.TROPICAL_FISH);

    record Quote(String warp, double shulkerIgm) {
        double pieceIgm() { return shulkerIgm / PriceSettings.ItemUnit.SHULKER.count; }
    }

    record State(Map<Item, Quote> quotes, boolean unavailable, long checkedAt) {
        State(Map<Item, Quote> quotes, boolean unavailable) { this(quotes, unavailable, 0); }
        boolean hasSnapshot() { return quotes != null; }
    }

    private final URI endpoint;
    private final LongSupplier nanoTime, wallTime;
    private volatile State state = new State(null, false);
    // Only the client thread schedules refreshes.
    private CompletableFuture<Map<Item, Quote>> refresh;
    private long lastAttempt;

    FishMarketPrices(URI endpoint, LongSupplier nanoTime) {
        this(endpoint, nanoTime, System::currentTimeMillis);
    }

    FishMarketPrices(URI endpoint, LongSupplier nanoTime, LongSupplier wallTime) {
        this.endpoint = endpoint;
        this.nanoTime = nanoTime;
        this.wallTime = wallTime;
        lastAttempt = nanoTime.getAsLong() - REFRESH_INTERVAL;
    }

    State state() { return state; }

    void refresh(boolean openingMenu) {
        if (refresh != null) {
            if (!refresh.isDone()) return;
            var quotes = refresh.getNow(null);
            state = quotes == null ? new State(state.quotes(), true, state.checkedAt())
                    : new State(quotes, false, wallTime.getAsLong());
            refresh = null;
        }
        long now = nanoTime.getAsLong();
        if (!openingMenu && now - lastAttempt < REFRESH_INTERVAL) return;
        lastAttempt = now;
        refresh = CompletableFuture.supplyAsync(this::fetch);
    }

    void acceptEditorSnapshot(PlayerWarpOffers.Snapshot snapshot) {
        // Detach any older in-flight read so it can't overwrite a confirmed save.
        refresh = null;
        lastAttempt = nanoTime.getAsLong();
        state = new State(snapshot.best(), false, wallTime.getAsLong());
    }

    private Map<Item, Quote> fetch() {
        try {
            return readQuotes();
        } catch (IOException | JsonParseException | IllegalArgumentException | ArithmeticException failed) {
            return null;
        }
    }

    private Map<Item, Quote> readQuotes() throws IOException {
        var connection = (HttpURLConnection) endpoint.toURL().openConnection();
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(5_000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Market request failed");
            try (var body = connection.getInputStream()) {
                byte[] bytes = body.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (bytes.length > MAX_RESPONSE_BYTES) throw new IOException("Market response is too large");
                return parse(new String(bytes, StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
    }

    static Map<Item, Quote> parse(String json) {
        if (!(JsonParser.parseString(json) instanceof JsonObject root)
                || !(root.get("market") instanceof JsonObject market)
                || !(market.get("fish") instanceof JsonArray fish) || fish.size() != FISH.size()) {
            throw new IllegalArgumentException("Expected four fish in the market response");
        }
        var quotes = new EnumMap<Item, Quote>(Item.class);
        for (int i = 0; i < FISH.size(); i++) {
            if (!(fish.get(i) instanceof JsonArray offers)) throw new IllegalArgumentException("Expected fish offers");
            BigDecimal best = BigDecimal.ZERO;
            for (var entry : offers) {
                if (!(entry instanceof JsonObject offer)) throw new IllegalArgumentException("Expected an offer");
                String warp = field(offer, "warp");
                if (warp.isEmpty() || field(offer, "buyer").isEmpty()) continue;
                BigDecimal stack = millions(offer, "stack").multiply(BigDecimal.valueOf(STACKS_PER_SHULKER));
                BigDecimal shulker = stack.max(millions(offer, "box")).multiply(BigDecimal.valueOf(1_000_000));
                double igm = shulker.doubleValue();
                if (Double.isFinite(igm) && igm > 0 && shulker.compareTo(best) > 0) {
                    best = shulker;
                    quotes.put(FISH.get(i), new Quote(warp, igm));
                }
            }
        }
        return Map.copyOf(quotes);
    }

    private static String field(JsonObject offer, String name) {
        var value = offer.get(name);
        return value != null && value.isJsonPrimitive() ? value.getAsString().trim() : "";
    }

    private static BigDecimal millions(JsonObject offer, String name) {
        try {
            return new BigDecimal(field(offer, name).replace(',', '.')).max(BigDecimal.ZERO);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }
}
