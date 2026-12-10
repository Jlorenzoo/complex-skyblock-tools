package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class OverviewPins {
    static final String BANKS = "banks", CHEFS = "chefs", HAUL = "haul", TREASURE = "treasure", GROUP_PREFIX = "bank-group:";
    private static final List<String> DEFAULTS = List.of(BANKS, CHEFS, HAUL, TREASURE);
    private static final int MAX_PINS = 128;

    private OverviewPins() {}

    static Set<String> read(JsonElement value) {
        if (!(value instanceof JsonArray array)) return new LinkedHashSet<>(DEFAULTS);
        var pins = new LinkedHashSet<String>();
        for (var entry : array) {
            if (pins.size() >= MAX_PINS) break;
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                String id = entry.getAsString();
                if (valid(id)) pins.add(id);
            }
        }
        return pins;
    }

    static Set<String> readLegacy(JsonElement value) {
        var pins = read(value);
        // Add the new card once, without repopulating a deliberately empty Overview.
        if (!pins.isEmpty() && pins.size() < MAX_PINS) pins.add(TREASURE);
        return pins;
    }

    static JsonArray write(Set<String> pins) {
        var array = new JsonArray();
        for (String id : pins) {
            if (array.size() >= MAX_PINS) break;
            if (valid(id)) array.add(id);
        }
        return array;
    }

    static boolean toggle(Set<String> pins, String id) {
        if (!valid(id)) return false;
        if (pins.remove(id)) return true;
        return pins.size() < MAX_PINS && pins.add(id);
    }

    static boolean valid(String id) {
        return DEFAULTS.contains(id == null ? "" : id) || id != null && id.startsWith(GROUP_PREFIX)
                && id.length() > GROUP_PREFIX.length() && id.length() <= GROUP_PREFIX.length() + 80
                && id.substring(GROUP_PREFIX.length()).matches("[A-Za-z0-9_-]+");
    }
}
