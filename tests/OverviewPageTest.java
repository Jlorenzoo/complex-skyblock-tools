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
        check(OverviewPage.columns(170) == 1, "Very narrow screens get one readable column");
        check(OverviewPage.columns(255) == 2, "Normal settings body gets two columns");
        check(OverviewPage.columns(400) == 2 && OverviewPage.columns(800) == 2,
                "Wide screens stay two columns");
        int standard = OverviewPage.cardHeight(3);
        int expanded = OverviewPage.cardHeight(8);
        var wide = OverviewPage.grid(List.of(standard, expanded, standard, standard), 400);
        check(wide.topOffsets().equals(List.of(0, 0, expanded + 7, expanded + 7)),
                "The next pair starts below the full bank card");
        check(wide.height() == expanded + 7 + standard, "Scroll reaches the final row");
        check(OverviewPage.grid(List.of(standard, expanded, standard, standard), 170).height() > wide.height(),
                "The narrow fallback reserves a row for each card");
        var sixteen = OverviewPage.grid(java.util.Collections.nCopies(16, standard), 400);
        check(sixteen.topOffsets().get(15) == 7 * (standard + 7), "Sixteen cards form eight rows, not a crop");
        check(OverviewPage.grid(List.of(), 400).height() > 0, "Empty state still has room for instructions");
        var bankFixtures = new ArrayList<BankTrackerState.Bank>();
        for (int i = 8; i >= 1; i--) {
            bankFixtures.add(new BankTrackerState.Bank("Island #" + i, 1000 + i * 100, 2500, 1, 0, 0));
        }
        var banks = OverviewPage.bankRows(bankFixtures, 1400);
        check(banks.size() == 8 && banks.get(0).label().equals("Island #1") && banks.get(7).label().equals("Island #8"),
                "No bank vanishes below the old three-row cutoff");
        check(banks.get(2).warning() && !banks.get(3).warning() && banks.get(7).value().equals("1800/2500"),
                "Every line keeps its own balance and threshold marker");
        System.out.println("PASS: profile pins, all bank rows and scrollable two-column Overview");
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
