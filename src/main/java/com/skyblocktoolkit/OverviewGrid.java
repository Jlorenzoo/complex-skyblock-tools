package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Profile preferences in grid units. Pixel coordinates never survive a GUI scale change. */
record OverviewGrid(Banner banner, Map<String, Cell> cells) {
    enum Banner { ACTIVITY, EARNINGS, HIDDEN }
    enum Look { CLASSIC, TINTED, MINIMAL }

    static final OverviewGrid DEFAULT = new OverviewGrid(Banner.ACTIVITY, Map.of());
    static final int COLUMNS = 2, MAX_HEIGHT = 4;
    OverviewGrid { cells = Map.copyOf(cells); }

    record Cell(String id, int x, int y, int w, int h, Look look) {
        Cell {
            w = Math.clamp(w, 1, COLUMNS);
            h = Math.clamp(h, 1, MAX_HEIGHT);
            x = Math.clamp(x, 0, COLUMNS - w);
            y = Math.max(0, y);
        }
        Cell move(int left, int top) { return new Cell(id, left, top, w, h, look); }
        Cell size(int width, int height) { return new Cell(id, x, y, width, height, look); }
        Cell restyle() { return new Cell(id, x, y, w, h, Look.values()[(look.ordinal() + 1) % Look.values().length]); }
        int end() { return y + h; }
    }

    /** Give the dragged widget priority. Keep unaffected positions, then fit displaced cards in vacant cells. */
    static List<Cell> arrange(List<Cell> requested, Cell dragged) {
        var occupied = new BitSet();
        var result = new LinkedHashMap<String, Cell>();
        boolean resize = dragged != null && requested.stream().anyMatch(c -> c.id.equals(dragged.id)
                && (c.w != dragged.w || c.h != dragged.h));
        if (dragged != null) place(dragged, occupied, result);
        for (var c : requested) {
            if (result.containsKey(c.id)) continue;
            if ((!resize || c.y < dragged.y) && free(c, occupied)) place(c, occupied, result);
        }
        // After resizing, close holes below the grip in visual order. A move keeps deliberate gaps.
        var order = resize ? requested.stream().sorted(java.util.Comparator.comparingInt(Cell::y)
                .thenComparingInt(Cell::x)).toList() : requested;
        for (var c : order) {
            if (result.containsKey(c.id)) continue;
            int slot = 0;
            while (true) {
                slot = occupied.nextClearBit(slot);
                var candidate = c.move(slot % COLUMNS, slot / COLUMNS);
                if (free(candidate, occupied)) {
                    place(candidate, occupied, result);
                    break;
                }
                slot++;
            }
        }
        return requested.stream().map(c -> result.get(c.id)).toList();
    }

    private static boolean free(Cell c, BitSet occupied) {
        for (int row = c.y; row < c.end(); row++) {
            int start = row * COLUMNS + c.x;
            int next = occupied.nextSetBit(start);
            if (next >= 0 && next < start + c.w) return false;
        }
        return true;
    }

    private static void place(Cell c, BitSet occupied, Map<String, Cell> result) {
        result.put(c.id, c);
        for (int row = c.y; row < c.end(); row++) {
            int start = row * COLUMNS + c.x;
            occupied.set(start, start + c.w);
        }
    }

    List<Cell> layout(Map<String, Integer> heights) {
        var requested = new ArrayList<Cell>();
        for (String id : heights.keySet()) {
            var c = cells.get(id);
            if (c != null && c.y <= heights.size() * MAX_HEIGHT) requested.add(c);
        }
        heights.forEach((id, height) -> {
            if (!cells.containsKey(id) || cells.get(id).y > heights.size() * MAX_HEIGHT)
                requested.add(new Cell(id, 0, 0, 1, height, Look.CLASSIC));
        });
        return arrange(requested, null);
    }

    static OverviewGrid of(Banner banner, List<Cell> cells) {
        var map = new LinkedHashMap<String, Cell>();
        for (var cell : cells) map.put(cell.id, cell);
        return new OverviewGrid(banner, map);
    }

    JsonObject write() {
        var json = new JsonObject();
        json.addProperty("banner", banner.name());
        var entries = new JsonArray();
        cells.values().stream().sorted(java.util.Comparator.comparing(Cell::id)).forEach(c -> {
            var obj = new JsonObject();
            obj.addProperty("id", c.id);
            obj.addProperty("x", c.x);
            obj.addProperty("y", c.y);
            obj.addProperty("w", c.w);
            obj.addProperty("h", c.h);
            obj.addProperty("look", c.look.name());
            entries.add(obj);
        });
        json.add("cells", entries);
        return json;
    }

    static OverviewGrid read(JsonElement value) {
        if (!(value instanceof JsonObject json)) return DEFAULT;
        Banner banner = Banner.ACTIVITY;
        if (json.get("banner") instanceof com.google.gson.JsonPrimitive name) {
            for (var mode : Banner.values()) if (mode.name().equals(name.getAsString())) banner = mode;
        }
        var cells = new LinkedHashMap<String, Cell>();
        if (json.get("cells") instanceof JsonArray entries) {
            for (var entry : entries) {
                if (cells.size() >= 128) break;
                if (!(entry instanceof JsonObject obj)) continue;
                try {
                    String id = obj.get("id").getAsString();
                    if (OverviewPins.valid(id)) cells.put(id, new Cell(id, obj.get("x").getAsInt(),
                            Math.clamp(obj.get("y").getAsInt(), 0, 512), obj.get("w").getAsInt(),
                            obj.get("h").getAsInt(), Look.valueOf(obj.get("look").getAsString())));
                } catch (RuntimeException ignored) {
                    // Ignore a malformed widget without discarding other layout or profile settings.
                }
            }
        }
        return new OverviewGrid(banner, cells);
    }
}
