package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

final class SharedPriceFeed {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/complexify/shared-prices/v1");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final int MAX_BYTES = 16 * 1024;
    private final URI endpoint;

    SharedPriceFeed(URI endpoint) { this.endpoint = endpoint; }

    JsonObject exchange(JsonObject edits) throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 3; attempt++) {
            var latest = read(HTTP.send(request().GET().build(), HttpResponse.BodyHandlers.ofInputStream()));
            // Avoid resending a write whose response was lost or which another client already saved.
            var changes = PricingSync.edits(edits, latest.getAsJsonObject("prices"));
            if (changes.isEmpty()) return latest.getAsJsonObject("prices");
            var update = new JsonObject();
            update.add("revision", latest.get("revision"));
            update.add("edits", changes);
            var response = HTTP.send(request().header("Content-Type", "application/json")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(update.toString())).build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 409) return read(response).getAsJsonObject("prices");
            response.body().close();
        }
        throw new IOException("Shared prices changed during this edit");
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json").header("User-Agent", "Complexify Shared Prices");
    }

    private static JsonObject read(HttpResponse<java.io.InputStream> response) throws IOException {
        try (var body = response.body()) {
            if (response.statusCode() != 200) throw new IOException("Shared price request failed");
            byte[] data = body.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) throw new IOException("Shared price response too large");
            var result = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!(result.get("prices") instanceof JsonObject) || result.get("revision").getAsLong() < 1)
                throw new IOException("Invalid shared price response");
            return result;
        }
    }
}
