package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/** Stages verified jars next to the active one; Fabric chooses the newer compatible candidate on launch. */
final class UpdateQueue {
    record Staged(String version, Path jar) {}
    static final String TEMP_PREFIX = ".complexify-update-";
    private static final long MIN_BYTES = 10_000, MAX_BYTES = 64L * 1024 * 1024;

    private UpdateQueue() {}

    static Staged stage(Path mods, Path download, Path active, Staged queued, String version, String minecraft)
            throws IOException {
        if (queued != null && UpdateChannel.compareVersions(version, queued.version()) <= 0) return queued;
        long bytes = Files.size(download);
        if (bytes < MIN_BYTES || bytes > MAX_BYTES || !version.equals(compatibleVersion(download, minecraft))) {
            throw new IOException("Downloaded Complexify jar did not match the requested version and Minecraft target.");
        }
        Path target = mods.resolve(UpdateChannel.jarName(version, minecraft));
        if (sameFile(target, active)) throw new IOException("Will not replace the jar Minecraft is running.");
        if (Files.exists(target) && (!Files.isRegularFile(target) || Files.isSymbolicLink(target)
                || !version.equals(compatibleVersion(target, minecraft)))) {
            throw new IOException("An unrelated file already uses the update's filename.");
        }
        // Verify before replacing anything. A failed transfer leaves the prior queued jar usable.
        Files.move(download, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (queued != null && !sameFile(queued.jar(), active) && !sameFile(queued.jar(), target)) {
            try { Files.deleteIfExists(queued.jar()); } catch (IOException ignored) {
                // Both jars are valid; Fabric picks the newer one. Startup cleanup can retry later.
            }
        }
        return new Staged(version, target);
    }

    static void cleanOlder(Path mods, Path active, String running, String minecraft) throws IOException {
        if (active == null || !Files.isDirectory(mods)) return;
        try (var stream = Files.list(mods)) {
            for (Path jar : stream.toList()) {
                String name = jar.getFileName().toString();
                if (sameFile(jar, active) || Files.isSymbolicLink(jar)) continue;
                if (name.startsWith(TEMP_PREFIX) && name.endsWith(".download")) {
                    // Ignore a temp file that a concurrent client may still be writing.
                    if (System.currentTimeMillis() - Files.getLastModifiedTime(jar).toMillis() > 10 * 60_000L)
                        try { Files.deleteIfExists(jar); } catch (IOException ignored) {}
                } else if (name.endsWith(".jar") && (name.startsWith("complexify-") || name.startsWith("skyblock-toolkit-"))) {
                    String version = compatibleVersion(jar, minecraft);
                    if (UpdateChannel.matches(name, version, minecraft) && UpdateChannel.compareVersions(version, running) <= 0)
                        try { Files.deleteIfExists(jar); } catch (IOException ignored) {}
                }
            }
        }
    }

    private static boolean sameFile(Path a, Path b) {
        if (a == null || b == null) return false;
        if (a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize())) return true;
        try { return Files.isSameFile(a, b); } catch (IOException ignored) { return false; }
    }

    private static String compatibleVersion(Path jar, String minecraft) {
        try (var zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null || entry.getSize() < 1 || entry.getSize() > 64 * 1024) return "";
            try (var reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                JsonObject metadata = JsonParser.parseReader(reader).getAsJsonObject();
                if (!"skyblocktoolkit".equals(metadata.get("id").getAsString())
                        || !VersionPredicate.parse(metadata.getAsJsonObject("depends").get("minecraft").getAsString())
                        .test(Version.parse(minecraft))) return "";
                String v = metadata.get("version").getAsString();
                return v.matches("[0-9]+(\\.[0-9]+)*") ? v : "";
            }
        } catch (Exception notAnUpdate) { return ""; }
    }
}
