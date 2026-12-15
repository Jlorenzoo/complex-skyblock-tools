package com.skyblocktoolkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

public final class OverviewPageTest {
    public static void main(String[] args) {
        var pins = OverviewPins.read(null);
        check(new ArrayList<>(pins).equals(List.of("banks", "chefs", "haul", "treasure")), "New profiles include the treasure card");
        check(OverviewPins.toggle(pins, "chefs"), "Unpin chef card");
        check(OverviewPins.toggle(pins, "bank-group:abc123"), "Pin one bank group");
        check(!OverviewPins.toggle(pins, "bank-group:../bad"), "Malformed group ID is not a pin");
        var restored = OverviewPins.read(OverviewPins.write(pins));
        check(restored.equals(pins) && !restored.contains("chefs"), "Pin selection round-trips independently");
        check(OverviewPins.read(new JsonArray()).isEmpty(), "Explicit empty pins stay empty after reopening");
        var old = JsonParser.parseString("[123, {}, \"haul\", \"unknown\", \"haul\"]");
        check(new ArrayList<>(OverviewPins.read(old)).equals(List.of("haul")), "Invalid duplicate entries ignored");
        check(new ArrayList<>(OverviewPins.readLegacy(old)).equals(List.of("haul", "treasure")),
                "Existing profiles get the new card without losing their other pin choices");
        check(OverviewPins.readLegacy(new JsonArray()).isEmpty(), "Migration respects deliberately empty Overview");
        check(OverviewPins.toggle(pins, "treasure") && !OverviewPins.read(OverviewPins.write(pins)).contains("treasure"),
                "Unpinning Treasure chests persists");
        check(OverviewPage.columns(170) == 1, "Very narrow screens get one readable column");
        check(OverviewPage.columns(255) == 2, "Normal settings body gets two columns");
        check(OverviewPage.columns(400) == 2 && OverviewPage.columns(800) == 2,
                "Wide screens stay two columns");
        var sizes = new java.util.LinkedHashMap<String, Integer>();
        for (String id : List.of("banks", "chefs", "haul", "treasure")) sizes.put(id, 2);
        var cells = OverviewGrid.DEFAULT.layout(sizes);
        check(cells.get(1).x() == 1 && cells.get(3).y() == 2, "Two aligned columns by default");
        var large = OverviewGrid.arrange(cells, cells.getFirst().size(2, 3).restyle());
        check(large.stream().skip(1).allMatch(c -> c.y() >= 3), "Resizing repacks displaced cards");
        var shortWide = OverviewGrid.arrange(cells, cells.getFirst().size(2, 1));
        check(shortWide.get(1).y() == 1 && shortWide.get(2).y() == 1, "Widening a card leaves no blank row");
        var custom = OverviewGrid.of(OverviewGrid.Banner.HIDDEN, large);
        check(OverviewGrid.read(custom.write()).equals(custom), "Position, size, style and banner round trip");
        check(OverviewGrid.read(JsonParser.parseString("{\"cells\":[{},null]}")).equals(OverviewGrid.DEFAULT),
                "Malformed preferences do not break a profile");
        var moved = OverviewGrid.arrange(cells, cells.get(3).move(0, 0));
        check(moved.get(3).x() == 0 && moved.get(3).y() == 0 && moved.getFirst().y() == 2, "Drag swaps occupied positions");
        var bankFixtures = new ArrayList<BankTrackerState.Bank>();
        for (int i = 8; i >= 1; i--) {
            bankFixtures.add(new BankTrackerState.Bank("Island #" + i, 1000 + i * 100, 2500, 1, 0, 0));
        }
        var banks = OverviewPage.bankRows(bankFixtures, 1400);
        check(banks.size() == 8 && banks.get(0).label().equals("Island #1") && banks.get(7).label().equals("Island #8"),
                "No bank vanishes below the old three-row cutoff");
        check(banks.get(2).warning() && !banks.get(3).warning() && banks.get(7).value().equals("1800/2500"),
                "Every line keeps its own balance and threshold marker");
        check(banks.getFirst().fill() == 1100f / 2500 && banks.getLast().fill() == 1800f / 2500,
                "Meters follow the sorted banks and use their actual capacity");
        var treasure = new TreasureChestState();
        long now = 1_000_000;
        var unsynced = OverviewPage.treasureSummary(treasure, now, 120, true, false);
        check(unsynced.value().equals("Not synced") && unsynced.footer().equals("Open /treasurechest to sync"),
                "No fabricated countdown before the first sync");
        check(OverviewPage.treasureSummary(treasure, now, 120, true, true).value().equals("Syncing…"),
                "Only a pending sync shows the syncing label");
        check(OverviewPage.cycleProgress(treasure, now) < 0, "Unsynced clocks have no progress");
        treasure.sync(3600, now);
        check(OverviewPage.cycleProgress(treasure, now) == .5f, "Half a treasure cycle");
        check(OverviewPage.cycleProgress(treasure, now + 3600000) < 0, "Expired clock is hidden");
        var tile = new OverviewPage.Tile("bank", "Bank", 0, 57, 150, 71);
        check(tile.visibleHeight(0, 50) == 0 && tile.visibleHeight(128, 90) == 0, "Hidden tiles cannot be clicked");
        check(tile.visibleHeight(0, 80) == 23 && tile.visibleHeight(60, 90) == 68
                && tile.visibleTop(60) == 0 && tile.visibleTop(5) == 52, "Hit boxes stop at both viewport edges");
        treasure.sync(65, now);
        check(OverviewPage.treasureSummary(treasure, now, 120, true, false).value().equals("0:01:05"),
                "Overview shows the full countdown, including more than 30 seconds");
        var estimated = OverviewPage.treasureSummary(treasure, now + 65_000, 120, true, false);
        check(estimated.value().startsWith("~") && estimated.footer().equals("Estimated next spawn"),
                "Estimated clock never passes as verified");
        treasure.syncSpawned();
        treasure.accept("A Rare Treasure Chest was discovered in PHARAOH'S TOMB", now);
        treasure.accept("An Epic Treasure Chest was discovered in PHARAOH'S REALM", now);
        treasure.accept("Player opened the Treasure Chest and received: Gold Shards 110x", now);
        var spawned = OverviewPage.treasureSummary(treasure, now, 120, true, false);
        check(spawned.spawned() && spawned.value().equals("2 chests found") && spawned.rows().size() == 2,
                "The card shows live discoveries but not every reward message");
        check(spawned.rows().get(0).label().equals("Rare · Tomb") && spawned.rows().get(0).value().equals("2–3 left"),
                "An ambiguous open is displayed as a range");
        check(OverviewPage.treasureSummary(treasure, now, 120, false, false).rows().get(0).value().equals("Unopened"),
                "Confirmed-only mode matches the existing tracker preference");
        check(treasure.discoveryCount(now, 120) == 2 && treasure.discoveryCount(now + 120_000, 120) == 0
                && OverviewPage.treasureSummary(treasure, now + 120_000, 120, true, false).rows().isEmpty(),
                "Expired discoveries disappear from the card and layout together");
        long later = now + 420_000;
        for (int i = 0; i < 3; i++)
            treasure.accept("Player opened the Rare Treasure Chest in PHARAOH'S TOMB and received: Gold Shards 110x", later);
        var outstanding = OverviewPage.treasureSummary(treasure, later, 7200, true, false);
        check(outstanding.rows().size() == 1 && outstanding.rows().getFirst().label().equals("Epic · Realm"),
                "Only the unexhausted chest remains after the HUD timeout");
        for (int i = 0; i < 3; i++)
            treasure.accept("Player opened the Epic Treasure Chest in PHARAOH'S REALM and received: Gold Shards 110x", later);
        var cleared = OverviewPage.treasureSummary(treasure, later, 7200, true, false);
        check(cleared.rows().isEmpty() && cleared.value().equals("Cleared"), "Spent chests clear the alert");
        treasure.reset();
        check(OverviewPage.treasureSummary(treasure, now, 120, true, false).value().equals("Not synced"),
                "A new server session does not display stale treasure data");
        System.out.println("PASS: profile pins, treasure summary, all bank rows and scrollable two-column Overview");
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
