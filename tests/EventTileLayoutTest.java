package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class EventTileLayoutTest {
    private static void check(boolean yes, String message) { if (!yes) throw new AssertionError(message); }

    public static void main(String[] args) {
        check(EventTileLayout.columns(380) == 4 && EventTileLayout.columns(700) == 4, "Four columns at normal and wide widths");
        check(EventTileLayout.columns(265) == 3 && EventTileLayout.columns(190) == 2 && EventTileLayout.columns(127) == 1,
                "The grid adapts so switches don't collide on narrow menus");
        check(EventTileLayout.cell(7, 380).row() == 1 && EventTileLayout.cell(8, 380).row() == 2,
                "An eight-event layout is two rows; extra events remain reachable");
        for (int w = 55; w <= 560; w++) {
            int columns = EventTileLayout.columns(w);
            var first = EventTileLayout.cell(0, w);
            check(first.x() == 0, "Rows start flush at the grid edge");
            for (int col = 1; col < columns; col++) {
                var a = EventTileLayout.cell(col - 1, w);
                var b = EventTileLayout.cell(col, w);
                check(a.x() + a.w() + EventTileLayout.GAP == b.x(), "Consistent gutters without overlap");
            }
            var last = EventTileLayout.cell(columns - 1, w);
            check(last.x() + last.w() == w, "Remainder pixels don't drift beyond the panel");
        }

        check(EventTileLayout.HEIGHT == 24 && Math.round(EventTileLayout.ROW_STEP * 1.25f) > EventTileLayout.HEIGHT,
                "The horizontal one-line row stays compact without overlapping the next row");
        check(EventTileLayout.embeddedTreasure(true, true) && !EventTileLayout.embeddedTreasure(true, false)
                && !EventTileLayout.embeddedTreasure(false, true),
                "Treasure joins the Events HUD only when both the master and the tile are enabled");
        var saved = EventHudPreference.DEFAULT.display(EventTimers.Mode.CLOCK).icon(false).enabled(false);
        check(saved.visibleMode() == EventTimers.Mode.HIDDEN && saved.display() == EventTimers.Mode.CLOCK,
                "Off is a visibility switch, not a destructive change to the timer mode");
        var json = new JsonObject();
        saved.write(json);
        var recovered = EventHudPreference.read(json);
        check(recovered.equals(saved) && recovered.enabled(true).visibleMode() == EventTimers.Mode.CLOCK && !recovered.icon(),
                "Saved display and icon settings are restored when the event is re-enabled");
        check(EventHudPreference.read(JsonParser.parseString("{\"mode\":\"HIDDEN\"}").getAsJsonObject()).equals(
                EventHudPreference.DEFAULT.enabled(false)), "Hidden events are not re-enabled on upgrade");
        check(EventHudPreference.read(JsonParser.parseString("{\"mode\":\"ACTIVE\"}").getAsJsonObject()).equals(
                EventHudPreference.DEFAULT.display(EventTimers.Mode.ACTIVE)), "Existing live-only events retain their mode");
        check(EventHudPreference.read(JsonParser.parseString("{\"enabled\":false,\"display\":{}}").getAsJsonObject())
                .equals(EventHudPreference.DEFAULT.enabled(false)), "Malformed fields have safe defaults");
        System.out.println("PASS: responsive four-column event tiles, independent visibility, preserved display preferences and migration");
    }
}
