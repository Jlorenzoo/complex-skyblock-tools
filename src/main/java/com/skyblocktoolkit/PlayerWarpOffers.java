package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Uses the same revisioned per-fish offer lists as the public Fish Market calculator. */
final class PlayerWarpOffers {
    static final PlayerWarpOffers INSTANCE = new PlayerWarpOffers(FishMarketPrices.ENDPOINT);
    static final List<String> FISH = List.of("Cod", "Salmon", "Pufferfish", "Tropical fish");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final int MAX_BYTES = 256 * 1024;
    private static final BigDecimal MAX_IGM = BigDecimal.valueOf(1e15);

    record Offer(String warp, String buyer, String stack, String box) {
        JsonObject wire() {
            var out = new JsonObject();
            out.addProperty("warp", warp);
            out.addProperty("buyer", buyer);
            out.addProperty("stack", stack);
            out.addProperty("box", box);
            return out;
        }
    }

    record Fish(List<Offer> offers, long revision) {}
    record Snapshot(List<Fish> fish, Map<PriceSettings.Item, FishMarketPrices.Quote> best) {}
    record Result(Snapshot snapshot, boolean conflict, String error) {
        boolean ok() { return snapshot != null && !conflict && error.isEmpty(); }
    }

    private final URI endpoint;
    PlayerWarpOffers(URI endpoint) { this.endpoint = endpoint; }

    CompletableFuture<Result> load() { return async(() -> request(null)); }

    CompletableFuture<Result> save(int fish, Snapshot expected, List<Offer> offers) {
        if (fish < 0 || fish >= FISH.size()) throw new IllegalArgumentException("Invalid fish");
        var body = new JsonObject();
        body.addProperty("field", Integer.toString(fish));
        body.addProperty("revision", expected.fish().get(fish).revision());
        var list = new JsonArray();
        offers.forEach(offer -> list.add(offer.wire()));
        body.add("value", list);
        return async(() -> request(body.toString()));
    }

    private static CompletableFuture<Result> async(Supplier<Result> action) {
        return CompletableFuture.supplyAsync(action).orTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .exceptionally(e -> new Result(null, false, "Could not reach the market. Try again."));
    }

    private Result request(String patch) {
        var builder = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(9))
            .header("Accept", "application/json");
        if (patch != null) {
            if (patch.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
                return new Result(null, false, "That offer list is too large.");
            builder.header("Content-Type", "application/json").method("PATCH", HttpRequest.BodyPublishers.ofString(patch));
        }
        try {
            var response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = response.body()) {
                if (response.statusCode() != 200 && response.statusCode() != 409)
                    return new Result(null, false, response.statusCode() == 400
                        ? "The market rejected those values. Check the offer and try again."
                        : "The market is unavailable. Try again.");
                byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw new IOException("Oversized market response");
                var snapshot = parse(new String(bytes, StandardCharsets.UTF_8));
                return new Result(snapshot, response.statusCode() == 409, "");
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {
            // No automatic retries or blind overwrites of a shared price list.
        }
        return new Result(null, false, patch == null ? "Could not load the market." : "Save not confirmed. Refresh before trying again.");
    }

    static Snapshot parse(String raw) {
        var object = JsonParser.parseString(raw).getAsJsonObject();
        var market = object.getAsJsonObject("market");
        var rows = market.getAsJsonArray("fish");
        var revisions = object.getAsJsonObject("revisions");
        if (rows.size() != FISH.size()) throw new IllegalArgumentException("Invalid market");
        var out = new ArrayList<Fish>();
        for (int i = 0; i < FISH.size(); i++) {
            var revision = revisions.get(Integer.toString(i));
            if (revision == null || !revision.isJsonPrimitive() || !revision.getAsJsonPrimitive().isNumber())
                throw new IllegalArgumentException("Missing revision");
            long rev = revision.getAsBigDecimal().longValueExact();
            if (rev < 0) throw new IllegalArgumentException("Invalid revision");
            var offers = new ArrayList<Offer>();
            for (var entry : rows.get(i).getAsJsonArray()) {
                var cell = entry.getAsJsonObject();
                offers.add(new Offer(wireText(cell, "warp"), wireText(cell, "buyer"), wireText(cell, "stack"), wireText(cell, "box")));
            }
            out.add(new Fish(List.copyOf(offers), rev));
        }
        return new Snapshot(List.copyOf(out), FishMarketPrices.parse(raw));
    }

    private static String wireText(JsonObject row, String name) {
        var value = row.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    static Offer input(String warp, String buyer, String stackIgm, String boxIgm) {
        warp = clean(warp);
        buyer = clean(buyer);
        String stack = toMillions(stackIgm), box = toMillions(boxIgm);
        if (!positive(stack) && !positive(box)) throw new IllegalArgumentException("Enter a stack or shulker price above zero.");
        return new Offer(warp, buyer, stack, box);
    }

    private static String clean(String value) {
        var s = value.strip();
        if (s.isEmpty() || s.length() > 160 || s.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Enter both a warp and a buyer name.");
        return s;
    }

    private static boolean positive(String wire) { return !wire.isEmpty() && new BigDecimal(wire).signum() > 0; }

    private static String toMillions(String input) {
        String s = input.strip().replace(',', '.').toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return "";
        if (!s.matches("[0-9]{0,16}(?:\\.[0-9]{1,10})?[kmb]?") || !Character.isDigit(s.charAt(0)) && s.charAt(0) != '.')
            throw new IllegalArgumentException("Use IGM amounts such as 640k or 16m.");
        try {
            int power = switch (s.charAt(s.length() - 1)) { case 'k' -> 3; case 'm' -> 6; case 'b' -> 9; default -> 0; };
            var igm = new BigDecimal(power == 0 ? s : s.substring(0, s.length() - 1)).movePointRight(power);
            if (igm.signum() < 0 || igm.compareTo(MAX_IGM) > 0)
                throw new IllegalArgumentException("That price is out of range.");
            return igm.movePointLeft(6).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Use IGM amounts such as 640k or 16m.");
        }
    }

    static String showIgm(String wire) {
        if (wire == null || wire.isBlank() || wire.length() > 64) return "";
        try {
            var input = new BigDecimal(wire.strip().replace(',', '.'));
            if (input.scale() < -20 || input.scale() > 50 || input.signum() < 0) return "";
            return input.movePointRight(6).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException ignored) { return ""; }
    }

    static String offerPrice(String wire) {
        var amount = showIgm(wire);
        return amount.isEmpty() ? "—" : CompactMoney.display(Double.parseDouble(amount));
    }

    static String offerPriceInput(String wire) {
        return showIgm(wire).isEmpty() ? "" : CompactMoney.price(igm(wire));
    }

    static double igm(String wire) {
        var amount = showIgm(wire);
        if (amount.isEmpty()) return 0;
        double value = Double.parseDouble(amount);
        return Double.isFinite(value) ? value : 0;
    }

    static int unchangedIndex(List<Offer> latest, Offer original) {
        int i = latest.indexOf(original);
        return i >= 0 && latest.lastIndexOf(original) == i ? i : -1;
    }
}
