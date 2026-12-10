package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

public final class OverviewPageTest {
    public static void main(String[] args) {
        var pins = OverviewPins.read(null);
        check(new ArrayList<>(pins).equals(List.of("banks", "chefs", "haul")), "New profiles have all three default cards");
        check(OverviewPins.toggle(pins, "chefs"), "Unpin chef card");
        check(OverviewPins.toggle(pins, "bank-group:abc123"), "Pin one bank group");
        check(!OverviewPins.toggle(pins, "bank-group:../bad"), "Malformed group ID is not a pin");
        var restored = OverviewPins.read(OverviewPins.write(pins));
        check(restored.equals(pins) && !restored.contains("chefs"), "Pin selection round-trips independently");
        check(OverviewPins.read(new JsonArray()).isEmpty(), "Explicit empty pins stay empty after reopening");
        var old = JsonParser.parseString("[123, {}, \"haul\", \"unknown\", \"haul\"]");
        check(new ArrayList<>(OverviewPins.read(old)).equals(List.of("haul")), "Invalid duplicate entries ignored");
        check(OverviewPage.columns(170) == 1, "Compact screens get one readable column");
        check(OverviewPage.columns(255) == 2, "Normal settings body gets two columns");
        check(OverviewPage.columns(400) == 3, "Wide body gets three columns");
        check(OverviewPage.gridHeight(3, 170) > OverviewPage.gridHeight(3, 255), "Compact cards append scroll height");
        check(OverviewPage.gridHeight(3, 255) > OverviewPage.gridHeight(3, 400), "Wide cards fit a single row");
        check(OverviewPage.gridHeight(0, 400) > 0, "Empty state still has room for instructions");
        System.out.println("PASS: profile Overview pin persistence and responsive card layout");
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
