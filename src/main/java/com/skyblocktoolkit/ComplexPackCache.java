package com.skyblocktoolkit;

import com.google.common.hash.HashCode;
import com.google.common.hash.Hashing;
import com.google.common.io.MoreFiles;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/** Reuse the official vanilla pack already downloaded into this instance. */
public record ComplexPackCache(UUID id, HashCode hash, Path path) {
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");

    public interface Access {
        void toolkit$preload(Path downloads);
        void toolkit$leaveComplex();
    }

    public static boolean shouldPreload() {
        var config = ToolkitConfig.get();
        return config.startupServerPacks && isComplexServer(config.startupServer);
    }

    public static boolean isComplexServer(String address) {
        var destination = StartupJoin.Destination.fromAddress(address);
        return destination == StartupJoin.Destination.HUB || destination == StartupJoin.Destination.SKYBLOCK;
    }

    public static ComplexPackCache find(Path downloads) {
        ComplexPackCache latest = null;
        try (var log = Files.newBufferedReader(downloads.resolve("log.json"))) {
            for (String line; (line = log.readLine()) != null;) {
                var entry = readEntry(downloads, line);
                if (entry != null && Files.isRegularFile(entry.path(), LinkOption.NOFOLLOW_LINKS)) {
                    latest = entry;
                }
            }
        } catch (IOException e) {
            return null;
        }
        return latest != null && latest.isVerified() ? latest : null;
    }

    private static ComplexPackCache readEntry(Path downloads, String line) {
        try {
            var entry = JsonParser.parseString(line).getAsJsonObject();
            if (!(entry.get("file") instanceof JsonObject)) return null;
            String hash = entry.get("hash").getAsString();
            if (!SHA1.matcher(hash).matches() || !isOfficialDownload(entry.get("url").getAsString(), hash)) return null;
            UUID id = UUID.fromString(entry.get("id").getAsString());
            return new ComplexPackCache(id, HashCode.fromString(hash), downloads.resolve(id.toString()).resolve(hash));
        } catch (RuntimeException e) {
            return null; // A malformed log entry is never a cache candidate.
        }
    }

    public boolean matches(String url, HashCode requestedHash) {
        return hash.equals(requestedHash) && isOfficialDownload(url, hash.toString());
    }

    public boolean isVerified() {
        try {
            return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    && Files.size(path) <= 250L * 1024 * 1024
                    && hash.equals(MoreFiles.asByteSource(path, LinkOption.NOFOLLOW_LINKS).hash(Hashing.sha1()));
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isOfficialDownload(String url, String hash) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return "https".equals(uri.getScheme()) && "cdn.mc-complex.com".equals(uri.getHost())
                && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                && ("/vanilla_complex_pack_prod_flex_" + hash + ".zip").equals(uri.getRawPath());
    }
}
