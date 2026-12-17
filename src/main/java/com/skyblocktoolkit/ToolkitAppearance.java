package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional profile-local presentation overrides, read on the client thread. */
public final class ToolkitAppearance {
    public static final String FILE_NAME = "complexify-appearance.json";
    private static final int MAX_BYTES = 16_384;
    private static final Logger LOGGER = LoggerFactory.getLogger(ToolkitAppearance.class);

    record Menu(ToolkitPalette dark, ToolkitPalette light, int width, int height, int rightInset, int radius,
            String title, String compactTitle, String searchPlaceholder, String compactSearchPlaceholder,
            String editHudLabel, String closeLabel) {}

    public record Hud(int timerWidth, int timerHeight, int timerSpacing, float timerTextScale,
            String moneyLabel, String xpLabel, String editorHint, Integer readoutColor) {
        public Hud { timerSpacing = Math.max(timerSpacing, timerHeight + 19); }
        public int readoutColorOr(int fallback) { return readoutColor == null ? fallback : readoutColor; }
    }

    private static final Appearance DEFAULTS = parse(new JsonObject());
    private static Appearance current = DEFAULTS;
    private static String lastContents;
    private static long lastModifiedNanos = Long.MIN_VALUE;
    private static long lastSize = -1;
    private static long nextPoll = System.nanoTime();
    private static boolean readFailed;

    private record Appearance(Menu menu, Hud hud) {}

    private ToolkitAppearance() {}

    static Menu menu() { return current.menu(); }
    public static Hud hud() { return current.hud(); }

    static void tick(Path path) {
        long now = System.nanoTime();
        if (now - nextPoll < 0) return;
        nextPoll = now + TimeUnit.SECONDS.toNanos(1);
        reload(path);
    }

    static void reload(Path path) {
        if (!Files.exists(path)) {
            if (lastContents == null && lastSize == -1 && !readFailed) return;
            lastContents = null;
            lastModifiedNanos = Long.MIN_VALUE;
            lastSize = -1;
            readFailed = false;
            current = DEFAULTS;
            return;
        }
        String contents;
        try {
            long mtime = Files.getLastModifiedTime(path).to(TimeUnit.NANOSECONDS);
            long size = Files.size(path);
            if (!readFailed && lastContents != null && mtime == lastModifiedNanos && size == lastSize) return;
            try (var input = Files.newInputStream(path)) {
                byte[] bytes = input.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw new IOException("File exceeds " + MAX_BYTES + " bytes");
                contents = new String(bytes, StandardCharsets.UTF_8);
            }
            lastModifiedNanos = mtime;
            lastSize = size;
        } catch (NoSuchFileException missing) {
            lastContents = null;
            lastModifiedNanos = Long.MIN_VALUE;
            lastSize = -1;
            readFailed = false;
            current = DEFAULTS;
            return;
        } catch (IOException error) {
            if (!readFailed) LOGGER.warn("Could not read {}: {}", FILE_NAME, error.getMessage());
            readFailed = true;
            return;
        }
        readFailed = false;
        if (Objects.equals(contents, lastContents)) return;
        lastContents = contents;
        try (var reader = new JsonReader(new StringReader(contents))) {
            reader.setStrictness(Strictness.STRICT);
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Expected one JSON object");
            current = parse(root);
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Keeping the current appearance because {} is invalid: {}", FILE_NAME, error.getMessage());
        }
    }

    private static Appearance parse(JsonObject root) {
        var menu = section(root, "menu");
        var hud = section(root, "hud");
        return new Appearance(new Menu(
                ToolkitPalette.overrides(ToolkitPalette.DARK, section(menu, "dark")),
                ToolkitPalette.overrides(ToolkitPalette.LIGHT, section(menu, "light")),
                integer(menu, "width", 600, 500, 720),
                integer(menu, "height", 400, 320, 480),
                integer(menu, "rightInset", 18, 16, 28),
                integer(menu, "radius", 10, 0, 12),
                label(menu, "title", "COMPLEXIFY", 32),
                label(menu, "compactTitle", "Complexify", 32),
                label(menu, "searchPlaceholder", "Search...", 32),
                label(menu, "compactSearchPlaceholder", "Search settings...", 48),
                label(menu, "editHudLabel", "Edit HUD", 24),
                label(menu, "closeLabel", "Close", 20)),
                new Hud(integer(hud, "timerWidth", 104, 80, 160),
                        integer(hud, "timerHeight", 5, 3, 10),
                        integer(hud, "timerSpacing", 24, 24, 40),
                        decimal(hud, "timerTextScale", .75f, .6f, 1f),
                        label(hud, "moneyLabel", "Money", 16),
                        label(hud, "xpLabel", "XP", 16),
                        label(hud, "editorHint", "Drag to move · Eye to show / hide · Esc to return", 80),
                        hud.has("readoutColor") ? color(hud, "readoutColor", 0) : null));
    }

    private static JsonObject section(JsonObject object, String key) {
        return object.has(key) ? object.getAsJsonObject(key) : new JsonObject();
    }

    private static int integer(JsonObject object, String key, int fallback, int min, int max) {
        double value = number(object, key, fallback, min, max);
        if (value != Math.rint(value)) throw new IllegalArgumentException(key + " must be a whole number");
        return (int)value;
    }

    private static float decimal(JsonObject object, String key, float fallback, float min, float max) {
        return (float)number(object, key, fallback, min, max);
    }

    private static double number(JsonObject object, String key, double fallback, double min, double max) {
        if (!object.has(key)) return fallback;
        var element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        double value = element.getAsDouble();
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        }
        return value;
    }

    private static String label(JsonObject object, String key, String fallback, int max) {
        if (!object.has(key)) return fallback;
        var element = object.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be text");
        }
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > max || value.indexOf('§') >= 0
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(key + " must be plain text up to " + max + " characters");
        }
        return value;
    }

    static int color(JsonObject object, String key, int fallback) {
        if (!object.has(key)) return fallback;
        var element = object.get(key);
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            if (value.matches("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) {
                int parsed = (int)Long.parseLong(value.substring(1), 16);
                return value.length() == 7 ? parsed | 0xFF000000 : parsed;
            }
        }
        throw new IllegalArgumentException(key + " must use #RRGGBB or #AARRGGBB");
    }
}
