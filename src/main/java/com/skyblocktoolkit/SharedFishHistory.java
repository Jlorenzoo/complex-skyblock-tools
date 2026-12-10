package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.fabricmc.loader.api.FabricLoader;

/** Read-only history feed, plus a no-body lease request to coordinate the existing price scanner. */
final class SharedFishHistory {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/complexify/fish-history/v1");
    static final ZoneId ZONE = ZoneId.of("Europe/Amsterdam");
    static final int MAX_DAYS = 180, MAX_BYTES = 64 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    record Snapshot(List<FishPriceHistory.Sample> samples, LocalDate day) {}
    record Lease(boolean collect, LocalDate day) {
        boolean valid(long now) { return collect && day.equals(dayOf(now)); }
    }
    private record Load(Snapshot snapshot, boolean online) {}

    private static final class Local {
        static final SharedFishHistory FEED = new SharedFishHistory(ENDPOINT,
            FabricLoader.getInstance().getConfigDir().resolve("complexify-shared-fish-history.json"));
    }

    static SharedFishHistory get() { return Local.FEED; }
    static boolean enabled() { return !FabricLoader.getInstance().isModLoaded("toolkitmenusmoke"); }
    static LocalDate dayOf(long now) { return Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate(); }

    private final URI endpoint;
    private final Path cache;
    private CompletableFuture<Load> loading;
    private Snapshot lastGood;
    private boolean online, loaded, cachePending;
    private List<FishPriceHistory.Sample> viewedSamples;
    private FishPriceHistory viewedLocal, view;
    private int viewedRevision = -1;
    private long nextRead = Long.MIN_VALUE;

    SharedFishHistory(URI endpoint, Path cache) {
        this.endpoint = endpoint;
        this.cache = cache;
    }

    // Only the client thread updates UI-visible state. HTTP and disk I/O remain off-thread.
    void tick(long clock) {
        if (loading != null && loading.isDone()) {
            var result = loading.getNow(null);
            online = result != null && result.online();
            if (result != null && result.snapshot() != null) lastGood = result.snapshot();
            loading = null;
            nextRead = cachePending ? clock : clock + (online ? 60_000 : 30_000);
            cachePending = false;
        }
        if (loading != null || clock < nextRead) return;
        // Apply the persisted snapshot without waiting for the first network request to time out.
        if (!loaded) {
            loaded = true;
            loading = CompletableFuture.supplyAsync(() -> new Load(readCache(), false))
                .orTimeout(5, TimeUnit.SECONDS).exceptionally(failure -> null);
            cachePending = true;
        } else {
            loading = CompletableFuture.supplyAsync(this::download)
                .orTimeout(12, TimeUnit.SECONDS).exceptionally(failure -> null);
        }
    }

    boolean hasDay(LocalDate day) {
        return lastGood != null && lastGood.samples().stream().anyMatch(sample -> sample.day().equals(day));
    }

    boolean canSkipClaim(LocalDate day) {
        return online && hasDay(day);
    }

    FishPriceHistory view(FishPriceHistory local) {
        var samples = lastGood == null ? List.<FishPriceHistory.Sample>of() : lastGood.samples();
        if (view == null || viewedLocal != local || viewedRevision != local.revision() || !samples.equals(viewedSamples)) {
            view = local.forDisplay(samples);
            viewedLocal = local;
            viewedRevision = local.revision();
            viewedSamples = samples;
        }
        return view;
    }

    String status() {
        if (lastGood != null && !lastGood.samples().isEmpty()) return online ? "Shared history" : "Saved shared history";
        return online || loading != null ? "Local checks" : "Offline · local checks";
    }

    CompletableFuture<Lease> claim() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return parseLease(request(true));
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException unavailable) {
                // Caller falls back to the existing local scheduler.
            }
            return null;
        }).orTimeout(12, TimeUnit.SECONDS).exceptionally(failure -> null);
    }

    private Load download() {
        try {
            var body = request(false);
            var snapshot = parseSnapshot(body);
            persist(body);
            return new Load(snapshot, true);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {
            // Keep the last good response.
        }
        return null;
    }

    private String request(boolean claim) throws IOException, InterruptedException {
        var builder = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(8))
            .header("Accept", "application/json").header("User-Agent", "Complexify Fish History");
        var request = claim ? builder.POST(HttpRequest.BodyPublishers.noBody()).build() : builder.GET().build();
        var work = HTTP.sendAsync(request, ignored -> new LimitedBody());
        try {
            var result = work.get(8, TimeUnit.SECONDS);
            if (result.statusCode() != 200) throw new IOException("Fish history unavailable");
            return new String(result.body(), StandardCharsets.UTF_8);
        } catch (ExecutionException unavailable) {
            throw new IOException("Fish history request failed", unavailable.getCause());
        } catch (TimeoutException timeout) {
            throw new IOException("Fish history request timed out", timeout);
        } finally {
            if (!work.isDone()) work.cancel(true);
        }
    }

    /** Bound decomposed chunks before the HTTP client accumulates them. */
    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> target = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription stream;
        private long bytes;
        private boolean done;
        @Override public CompletionStage<byte[]> getBody() { return target.getBody(); }
        @Override public void onSubscribe(Flow.Subscription value) {
            stream = value;
            target.onSubscribe(value);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            if (done) return;
            for (var buffer : buffers) {
                bytes += buffer.remaining();
                if (bytes > MAX_BYTES) {
                    stream.cancel();
                    onError(new IOException("Fish history response too large"));
                    return;
                }
            }
            target.onNext(buffers);
        }
        @Override public void onError(Throwable error) {
            if (!done) target.onError(error);
            done = true;
        }
        @Override public void onComplete() {
            if (!done) target.onComplete();
            done = true;
        }
    }

    private Snapshot readCache() {
        try (var file = Files.newInputStream(cache)) {
            byte[] data = file.readNBytes(MAX_BYTES + 1);
            if (data.length <= MAX_BYTES) return parseSnapshot(new String(data, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException unavailable) {
            // Local observations still work if there is no readable shared cache.
        }
        return null;
    }

    private void persist(String body) {
        try {
            if (Files.exists(cache) && Files.size(cache) == body.getBytes(StandardCharsets.UTF_8).length
                    && Files.readString(cache).equals(body)) return;
            var target = cache.toAbsolutePath();
            Files.createDirectories(target.getParent());
            var temp = Files.createTempFile(target.getParent(), "shared-fish-history-", ".tmp");
            try {
                Files.writeString(temp, body);
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException unavailable) {
            // A good live response can still be displayed if it couldn't be cached.
        }
    }

    static Snapshot parseSnapshot(String body) {
        var parsed = JsonParser.parseString(body).getAsJsonObject();
        var day = date(parsed, "day");
        var input = parsed.getAsJsonArray("samples");
        if (input.size() > MAX_DAYS) throw new IllegalArgumentException("Too many days");
        var seen = new TreeSet<LocalDate>();
        var samples = new ArrayList<FishPriceHistory.Sample>(input.size());
        for (var raw : input) {
            var row = raw.getAsJsonObject();
            var date = date(row, "date");
            long epoch = number(row, "checkedAt").getAsBigDecimal().longValueExact();
            var sample = new FishPriceHistory.Sample(date.toString(), epoch, number(row, "cookedCod").getAsDouble(),
                number(row, "cookedSalmon").getAsDouble(), number(row, "pufferfish").getAsDouble(), number(row, "tropicalFish").getAsDouble());
            if (!sample.complete() || !date.equals(dayOf(epoch)) || date.isAfter(day) || !seen.add(date))
                throw new IllegalArgumentException("Invalid or duplicate fish history date");
            samples.add(sample);
        }
        samples.sort(java.util.Comparator.comparing(FishPriceHistory.Sample::day));
        return new Snapshot(List.copyOf(samples), day);
    }

    static Lease parseLease(String body) {
        var parsed = JsonParser.parseString(body).getAsJsonObject();
        if (!(parsed.get("collect") instanceof JsonPrimitive value) || !value.isBoolean())
            throw new IllegalArgumentException("Invalid lease response");
        return new Lease(value.getAsBoolean(), date(parsed, "day"));
    }

    private static LocalDate date(JsonObject row, String name) {
        if (!(row.get(name) instanceof JsonPrimitive value) || !value.isString()
                || !value.getAsString().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
            throw new IllegalArgumentException("Invalid date");
        return LocalDate.parse(value.getAsString());
    }

    private static JsonPrimitive number(JsonObject row, String name) {
        if (!(row.get(name) instanceof JsonPrimitive value) || !value.isNumber())
            throw new IllegalArgumentException("Invalid number");
        return value;
    }
}
