package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Uploads only public shop entries read from the market UI, never player inventory or chat. */
final class PwarpObservations {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/complexify/pwarp-offers/v1");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final int MAX_BYTES = 256 * 1024, MAX_PENDING = 80, BATCH = 16;
    private static final long DUPLICATE_MS = 10 * 60_000L;
    static final PwarpObservations INSTANCE = new PwarpObservations(ENDPOINT);
    private final URI endpoint;
    private final LinkedHashMap<PlayerWarpShopTracker.Observation, Long> seen = new LinkedHashMap<>();
    private final LinkedHashMap<PlayerWarpShopTracker.Observation, Report> queue = new LinkedHashMap<>();
    private final LinkedHashMap<PlayerWarpShopTracker.Observation, Seen> local = new LinkedHashMap<>();
    private String transferStatus = "";
    private CompletableFuture<Boolean> sending;
    private List<Report> flight = List.of();
    private long next;

    record Report(PlayerWarpShopTracker.Observation offer, long at, int attempts) {}
    record Seen(String warp, String island, String owner, String warpCommand, String species,
                String side, String unit, int quantity, int fishPerUnit, double priceEach, long observedAt) {}

    PwarpObservations(URI endpoint) { this.endpoint = endpoint; }

    void collect(PlayerWarpShopTracker.Observation offer) {
        long now = System.currentTimeMillis();
        Long prior = seen.get(offer);
        if (prior != null && now - prior < DUPLICATE_MS && now >= prior) return;
        seen.remove(offer);
        if (seen.size() >= 512) seen.pollFirstEntry();
        seen.put(offer, now);
        if (local.size() >= MAX_PENDING && !local.containsKey(offer)) local.pollFirstEntry();
        local.put(offer, new Seen(offer.warp(), offer.island(), offer.owner(), offer.warpCommand(), offer.species(),
                offer.side().name(), offer.unit().name(), offer.quantity(), offer.fishPerUnit(), offer.priceEach(), now));
        transferStatus = "New shop offers read here; waiting to sync.";
        if (queue.size() >= MAX_PENDING) queue.pollFirstEntry();
        queue.put(offer, new Report(offer, now, 0));
        if (queue.size() == 1 && sending == null) next = Math.max(next, now + 750);
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (sending != null && sending.isDone()) {
            if (!Boolean.TRUE.equals(sending.getNow(false))) {
                for (var report : flight) {
                    if (report.attempts() >= 1 || now - report.at() > 900_000) {
                        seen.remove(report.offer(), report.at());
                    } else if (queue.size() < MAX_PENDING) {
                        queue.putIfAbsent(report.offer(), new Report(report.offer(), report.at(), report.attempts() + 1));
                    }
                }
                next = now + 20_000;
                transferStatus = "Shared sync failed. Locally read offers are still shown.";
            } else {
                transferStatus = queue.isEmpty() ? "Shared shop offers synced." : "Syncing more shop offers…";
            }
            flight = List.of();
            sending = null;
        }
        if (sending != null || queue.isEmpty() || now < next) return;
        var batch = new ArrayList<Report>(BATCH);
        while (!queue.isEmpty() && batch.size() < BATCH) {
            var report = queue.pollFirstEntry().getValue();
            if (now - report.at() <= 900_000) batch.add(report);
        }
        if (batch.isEmpty()) return;
        flight = List.copyOf(batch);
        var payload = payload(flight);
        sending = CompletableFuture.supplyAsync(() -> post(payload)).orTimeout(12, TimeUnit.SECONDS).exceptionally(failed -> false);
        next = now + 1_000;
    }

    List<Seen> localRecent() { return List.copyOf(local.values()); }

    String status() {
        if (!ToolkitConfig.get().automaticPwarpOffers) return "Track opened fish shops is off.";
        return transferStatus.isEmpty() ? PlayerWarpShopTracker.lastShopStatus() : transferStatus;
    }

    private record RowKey(String warp, String island, String owner, String species,
                          String side, String unit, int quantity, int fishPerUnit) {
        RowKey(Seen row) {
            this(row.warp().toLowerCase(java.util.Locale.ROOT), row.island().toLowerCase(java.util.Locale.ROOT),
                row.owner().toLowerCase(java.util.Locale.ROOT), row.species(), row.side(), row.unit(),
                row.quantity(), row.fishPerUnit());
        }
    }

    static List<Seen> combined(List<Seen> remote, List<Seen> local) {
        var rows = new LinkedHashMap<RowKey, Seen>();
        for (Seen row : remote) rows.put(new RowKey(row), row);
        for (Seen row : local) rows.merge(new RowKey(row), row, (a, b) ->
                b.observedAt() > a.observedAt() ? b : a);
        return rows.values().stream().sorted(java.util.Comparator.comparingLong(Seen::observedAt).reversed()).toList();
    }

    static String payload(List<Report> reports) {
        var array = new JsonArray();
        for (var report : reports) {
            var o = report.offer();
            var value = new JsonObject();
            value.addProperty("warp", o.warp()); value.addProperty("island", o.island());
            value.addProperty("owner", o.owner()); value.addProperty("warpCommand", o.warpCommand());
            value.addProperty("species", o.species()); value.addProperty("side", o.side().name());
            value.addProperty("unit", o.unit().name()); value.addProperty("quantity", o.quantity());
            value.addProperty("fishPerUnit", o.fishPerUnit()); value.addProperty("priceEach", o.priceEach());
            value.addProperty("observedAt", report.at());
            array.add(value);
        }
        var body = new JsonObject();
        body.add("offers", array);
        return body.toString();
    }

    private boolean post(String payload) {
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
            var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) return false;
                var data = body.readNBytes(4097);
                if (data.length > 4096) return false;
                var result = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
                return result.has("accepted") && result.get("accepted").getAsInt() > 0;
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {
            // Offers are optional. Editing the normal price list is still available.
        }
        return false;
    }

    CompletableFuture<List<Seen>> recent() {
        return CompletableFuture.supplyAsync(this::read).orTimeout(12, TimeUnit.SECONDS).exceptionally(e -> null);
    }

    private List<Seen> read() {
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(8)).header("Accept", "application/json").GET().build();
            var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) return null;
                var bytes = body.readNBytes(MAX_BYTES + 1);
                return bytes.length <= MAX_BYTES ? parse(new String(bytes, StandardCharsets.UTF_8)) : null;
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {}
        return null;
    }

    static List<Seen> parse(String json) {
        var out = new ArrayList<Seen>();
        for (var item : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("offers")) {
            if (out.size() >= 500) break;
            var o = item.getAsJsonObject();
            String warp = str(o,"warp"), island = str(o,"island"), owner = str(o,"owner"), command = str(o,"warpCommand");
            if (warp.isBlank() || island.isBlank() || !owner.matches("[A-Za-z0-9_]{3,16}")) continue;
            if (!command.matches("(?i)/pw [^/].*")) command = "";
            String species = str(o,"species"), side = str(o,"side"), unit = str(o,"unit");
            if (!List.of("cod","cooked_cod","salmon","cooked_salmon","pufferfish","tropical_fish").contains(species)
                || !List.of("BUY", "SELL").contains(side) || !List.of("FISH","SHULKER").contains(unit)) continue;
            int quantity = o.get("quantity").getAsInt(), fish = o.get("fishPerUnit").getAsInt();
            double price = o.get("priceEach").getAsDouble();
            if (!Double.isFinite(price) || price <= 0 || quantity <= 0 || fish <= 0
                || quantity > 4096 || fish > 1728 || "FISH".equals(unit) && fish != 1) continue;
            out.add(new Seen(warp,island,owner,command,species,side,unit,quantity,fish,price,o.get("observedAt").getAsLong()));
        }
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String key) {
        var value = o.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return "";
        String s = value.getAsString().strip();
        return s.length() > 120 || s.codePoints().anyMatch(cp -> Character.isISOControl(cp)
                || Character.getType(cp) == Character.FORMAT) ? "" : s;
    }
}
