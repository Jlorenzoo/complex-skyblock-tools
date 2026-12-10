package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class SharedEventsFeed {
    private static final URI ENDPOINT = SharedPriceFeed.ENDPOINT.resolve("/api/complexify/events/v1");
    private static final int LIMIT = 64 * 1024;
    private static final long MAX_DEADLINE = Duration.ofDays(366).toMillis();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    record Event(EventTimers.Timer timer, String itemId) {}
    record Snapshot(long observedAt, List<Event> events) {}
    private SharedEventsFeed() {}

    static Snapshot fetch() {
        var request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json").GET().build();
        try {
            var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) return null;
                var bytes = body.readNBytes(LIMIT + 1);
                return bytes.length > LIMIT ? null : parse(new String(bytes, StandardCharsets.UTF_8), System.currentTimeMillis());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.io.IOException | RuntimeException ex) {
            return null;
        }
    }

    static Snapshot parse(String body, long now) {
        try {
            var data = JsonParser.parseString(body).getAsJsonObject();
            if (integer(data.get("revision")) != 1) return null;
            long observed = integer(data.get("observedAt"));
            if (observed <= 0 || observed > now + 5 * 60_000L || now - observed >= EventTimers.SHARED_STALE_MS) return null;
            var rows = data.getAsJsonArray("events");
            if (rows.size() > EventTimers.MAX_EVENTS) return null;
            var events = new ArrayList<Event>(rows.size());
            var seen = new HashSet<String>();
            for (var raw : rows) {
                var row = raw.getAsJsonObject();
                String title = string(row.get("name"));
                if (title == null || title.length() > 96) return null;
                String name = EventTimers.name(title);
                if (name.isBlank()) return null;
                var phase = EventTimers.Phase.valueOf(string(row.get("phase")));
                long deadline = integer(row.get("deadline"));
                if (deadline != 0 && (deadline < observed - 5_000L || deadline > observed + MAX_DEADLINE)) return null;
                if ((phase == EventTimers.Phase.UPCOMING || phase == EventTimers.Phase.TIMED) && deadline == 0) return null;
                if (phase == EventTimers.Phase.UNKNOWN && deadline != 0) return null;
                var timer = new EventTimers.Timer(name, phase, deadline);
                if (isPersonal(timer.key())) continue;
                if (!seen.add(timer.key())) return null;
                String item = string(row.get("item"));
                if (item != null && !item.matches("minecraft:[a-z0-9_]{1,80}")) item = null;
                events.add(new Event(timer, item));
            }
            return new Snapshot(observed, List.copyOf(events));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    static boolean isPersonal(String id) {
        String letters = id.replaceAll("[^a-z]", "");
        return letters.equals("treasurechest") || letters.equals("treasurechests") || letters.equals("tombboss")
                || letters.equals("tombbosses") || letters.equals("pharaohschampions") || letters.equals("pharaohchampions")
                || letters.equals("pharaohschampion") || letters.equals("pharaohchampion");
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static long integer(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected an integer");
        }
        return value.getAsBigDecimal().longValueExact();
    }
}
