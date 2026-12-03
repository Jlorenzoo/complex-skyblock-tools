package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** A pairing code controls access and encrypts the saved prices before they leave the client. */
final class CloudPriceSync {
    static final URI ENDPOINT = URI.create("https://skyblock-fish-market.jlorenzoo.chatgpt.site/api/complexify/prices/v1");
    private static final Base64.Encoder ENCODE = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODE = Base64.getUrlDecoder();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE_BYTES = 12;
    private static final int MAX_SEALED_BYTES = 32 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private final URI endpoint;
    private final String access;
    private final SecretKeySpec key;

    static final class ProfileNotFound extends IOException {}

    CloudPriceSync(URI endpoint, String code) throws GeneralSecurityException {
        this.endpoint = endpoint;
        byte[] secret = DECODE.decode(code);
        access = ENCODE.encodeToString(derive(secret, "complexify-price-access-v1"));
        key = new SecretKeySpec(derive(secret, "complexify-price-encryption-v1"), "AES");
    }

    static String newCode() {
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        return ENCODE.encodeToString(secret);
    }

    static boolean validCode(String code) {
        if (code.length() != 43) return false;
        try {
            return ENCODE.encodeToString(DECODE.decode(code)).equals(code);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    JsonObject exchange(String device, JsonObject local, JsonObject baseline, long now, boolean create)
            throws IOException, InterruptedException, GeneralSecurityException {
        for (int attempt = 0; attempt < 3; attempt++) {
            var response = HTTP.send(request().GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            String revision = null;
            var remote = new JsonObject();
            try (var body = response.body()) {
                if (response.statusCode() == 200) {
                    revision = response.headers().firstValue("ETag").orElse("");
                    if (!revision.matches("\"[1-9]\\d{0,14}\"")) throw new IOException("Invalid price profile revision");
                    byte[] sealed = body.readNBytes(MAX_SEALED_BYTES + 1);
                    if (sealed.length > MAX_SEALED_BYTES) throw new IOException("Price profile too large");
                    remote = open(new String(sealed, StandardCharsets.US_ASCII));
                } else if (response.statusCode() == 404) {
                    if (!create) throw new ProfileNotFound();
                } else {
                    throw new IOException("Price sync service unavailable");
                }
            }
            JsonObject merged = PricingSync.merge(device, local, baseline, remote, now);
            if (merged.equals(remote)) return merged;
            var write = request().header("Content-Type", "text/plain");
            if (revision == null) write.header("If-None-Match", "*");
            else write.header("If-Match", revision);
            var update = HTTP.send(write.PUT(HttpRequest.BodyPublishers.ofString(seal(merged))).build(),
                    HttpResponse.BodyHandlers.discarding());
            if (update.statusCode() == 204) return merged;
            if (update.statusCode() != 412) throw new IOException("Could not save price profile");
        }
        throw new IOException("Price profile changed during sync");
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + access).header("User-Agent", "Complexify Price Sync");
    }

    private String seal(JsonObject prices) throws GeneralSecurityException {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        Cipher cipher = cipher(Cipher.ENCRYPT_MODE, nonce);
        byte[] ciphertext = cipher.doFinal(prices.toString().getBytes(StandardCharsets.UTF_8));
        return ENCODE.encodeToString(ByteBuffer.allocate(nonce.length + ciphertext.length).put(nonce).put(ciphertext).array());
    }

    private JsonObject open(String sealed) throws GeneralSecurityException {
        byte[] payload = DECODE.decode(sealed);
        if (payload.length < NONCE_BYTES + 16) throw new GeneralSecurityException("Invalid price profile");
        byte[] nonce = new byte[NONCE_BYTES];
        ByteBuffer.wrap(payload).get(nonce);
        byte[] plain = cipher(Cipher.DECRYPT_MODE, nonce).doFinal(payload, NONCE_BYTES, payload.length - NONCE_BYTES);
        return JsonParser.parseString(new String(plain, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private Cipher cipher(int operation, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(operation, key, new GCMParameterSpec(128, nonce));
        return cipher;
    }

    private static byte[] derive(byte[] secret, String purpose) throws GeneralSecurityException {
        var digest = MessageDigest.getInstance("SHA-256");
        digest.update(purpose.getBytes(StandardCharsets.US_ASCII));
        return digest.digest(secret);
    }
}
