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
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.loader.api.FabricLoader;

/** Uploads only public shop entries read from the market UI, never player inventory or chat. */
final class PwarpObservations {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/complexify/pwarp-offers/v1");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final int MAX_BYTES = 256 * 1024, MAX_PENDING = 80, BATCH = 16;
    private static final long DUPLICATE_MS = 10 * 60_000L;
    private static final long RETENTION_MS = Duration.ofDays(7).toMillis(), QUEUE_MS = Duration.ofMinutes(15).toMillis();
    private static final class ClientInstance {
        static final PwarpObservations INSTANCE = new PwarpObservations(ENDPOINT,
            FabricLoader.getInstance().getConfigDir().resolve("complexify-observed-shops.json"));
    }

    static PwarpObservations get() { return ClientInstance.INSTANCE; }
    private final URI endpoint;
    private final Path cache;
    private final LinkedHashMap<RowKey, Seen> local = new LinkedHashMap<>();
    private final LinkedHashMap<RowKey, Report> queue = new LinkedHashMap<>();
    private boolean dirty;
    private String transferStatus = "";
    private CompletableFuture<Boolean> sending;
    private List<Report> flight = List.of();
    private long next;

    record Report(PlayerWarpShopTracker.Observation offer, long at, int attempts) {}
    record Seen(String warp, String island, String owner, String warpCommand, String species,
                String side, String unit, int quantity, int fishPerUnit, double priceEach, long observedAt) {
        Seen(Report report) {
            this(report.offer().warp(), report.offer().island(), report.offer().owner(), report.offer().warpCommand(),
                report.offer().species(), report.offer().side().name(), report.offer().unit().name(),
                report.offer().quantity(), report.offer().fishPerUnit(), report.offer().priceEach(), report.at());
        }

        Report pendingReport() {
            return new Report(new PlayerWarpShopTracker.Observation(warp, island, owner, warpCommand, species,
                PlayerWarpShopTracker.Side.valueOf(side), PlayerWarpShopTracker.Unit.valueOf(unit),
                quantity, fishPerUnit, priceEach), observedAt, 0);
        }
    }

    PwarpObservations(URI endpoint) { this(endpoint, null); }

    PwarpObservations(URI endpoint, Path cache) {
        this.endpoint = endpoint;
        this.cache = cache;
        if (cache != null) loadCache();
    }

    void collect(PlayerWarpShopTracker.Observation offer) {
        long now = System.currentTimeMillis();
        var report = new Report(offer, now, 0);
        var row = new Seen(report);
        var key = new RowKey(row);
        var prior = local.get(key);
        if (prior != null && offer.warpCommand().isBlank() && !prior.warpCommand().isBlank()) {
            row = new Seen(row.warp(), row.island(), row.owner(), prior.warpCommand(), row.species(), row.side(),
                row.unit(), row.quantity(), row.fishPerUnit(), row.priceEach(), row.observedAt());
            report = row.pendingReport();
        }
        if (prior != null && now - prior.observedAt() < DUPLICATE_MS && now >= prior.observedAt()
                && prior.priceEach() == row.priceEach() && prior.quantity() == row.quantity()
                && prior.fishPerUnit() == row.fishPerUnit() && prior.warpCommand().equals(row.warpCommand())) return;
        local.remove(key);
        local.put(key, row);
        if (local.size() > MAX_PENDING) local.pollFirstEntry();
        transferStatus = "New shop offers read here; waiting to sync.";
        queue.put(key, report);
        if (queue.size() > MAX_PENDING) queue.pollFirstEntry();
        dirty = true;
        if (queue.size() == 1 && sending == null) next = Math.max(next, now + 750);
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (sending != null && sending.isDone()) {
            if (!Boolean.TRUE.equals(sending.getNow(false))) {
                for (var report : flight) {
                    if (now - report.at() <= QUEUE_MS && queue.size() < MAX_PENDING) {
                        queue.putIfAbsent(new RowKey(new Seen(report)),
                            new Report(report.offer(), report.at(), report.attempts() + 1));
                    }
                }
                next = now + Math.min(120_000L, 20_000L * (flight.getFirst().attempts() + 1));
                transferStatus = "Shared sync failed. Locally read offers are still shown.";
            } else {
                transferStatus = queue.isEmpty() ? "Shared shop offers synced." : "Syncing more shop offers…";
            }
            flight = List.of();
            sending = null;
            dirty = true;
        }
        if (dirty) persist();
        if (sending != null || queue.isEmpty() || now < next) return;
        var batch = new ArrayList<Report>(BATCH);
        while (!queue.isEmpty() && batch.size() < BATCH) {
            var report = queue.pollFirstEntry().getValue();
            if (now - report.at() <= QUEUE_MS) batch.add(report);
            else dirty = true;
        }
        if (batch.isEmpty()) return;
        flight = List.copyOf(batch);
        var payload = payload(flight);
        sending = CompletableFuture.supplyAsync(() -> post(payload)).orTimeout(12, TimeUnit.SECONDS).exceptionally(failed -> false);
        next = now + 1_000;
    }

    List<Seen> localRecent() {
        long cutoff = System.currentTimeMillis() - RETENTION_MS;
        return local.values().stream().filter(row -> row.observedAt() >= cutoff).toList();
    }

    private void loadCache() {
        try (var file = Files.newInputStream(cache)) {
            byte[] data = file.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) return;
            var stored = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            long now = System.currentTimeMillis();
            for (var row : parse(stored.getAsJsonObject("local").toString())) {
                if (now - row.observedAt() <= RETENTION_MS) local.merge(new RowKey(row), row, PwarpObservations::newer);
            }
            for (var row : parse(stored.getAsJsonObject("pending").toString())) {
                if (now - row.observedAt() <= QUEUE_MS) queue.merge(new RowKey(row), row.pendingReport(),
                    (a, b) -> b.at() > a.at() ? b : a);
            }
            if (!queue.isEmpty()) transferStatus = "Saved shop offers waiting to sync.";
        } catch (IOException | RuntimeException unavailable) {
            // A missing or unreadable cache does not prevent new captures.
        }
    }

    void persist() {
        if (!dirty) return;
        dirty = false;
        if (cache == null) return;
        var pending = new LinkedHashMap<RowKey, Report>();
        for (var report : flight) pending.put(new RowKey(new Seen(report)), report);
        pending.putAll(queue);
        var stored = new JsonObject();
        stored.add("local", JsonParser.parseString(payload(localRecent().stream().map(Seen::pendingReport).toList())));
        stored.add("pending", JsonParser.parseString(payload(List.copyOf(pending.values()))));
        try {
            var target = cache.toAbsolutePath();
            Files.createDirectories(target.getParent());
            var temporary = Files.createTempFile(target.getParent(), "observed-shops-", ".tmp");
            try {
                Files.writeString(temporary, stored.toString());
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException unavailable) {
            transferStatus = "Could not save shop offers on this PC.";
        }
    }

    String status() {
        if (!ToolkitConfig.get().automaticPwarpOffers) return "Track opened fish shops is off.";
        return transferStatus.isEmpty() ? PlayerWarpShopTracker.lastShopStatus() : transferStatus;
    }

    private record RowKey(String warp, String island, String owner, String species, String side, String unit) {
        RowKey(Seen row) {
            this(row.warp().toLowerCase(java.util.Locale.ROOT), row.island().toLowerCase(java.util.Locale.ROOT),
                row.owner().toLowerCase(java.util.Locale.ROOT), row.species(), row.side(), row.unit());
        }
    }

    static List<Seen> combined(List<Seen> remote, List<Seen> local) {
        var rows = new LinkedHashMap<RowKey, Seen>();
        for (Seen row : remote) rows.merge(new RowKey(row), row, PwarpObservations::newer);
        for (Seen row : local) rows.merge(new RowKey(row), row, PwarpObservations::newer);
        return rows.values().stream().sorted(java.util.Comparator.comparingLong(Seen::observedAt).reversed()).toList();
    }

    private static Seen newer(Seen a, Seen b) {
        return b.observedAt() > a.observedAt() || b.observedAt() == a.observedAt()
            && a.warpCommand().isBlank() && !b.warpCommand().isBlank() ? b : a;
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
