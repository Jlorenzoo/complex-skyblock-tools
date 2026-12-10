package com.skyblocktoolkit;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class EventTimersTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    public static void main(String[] args) {
        long now = Instant.parse("2026-12-10T11:00:00Z").toEpochMilli();
        var zone = ZoneId.of("Europe/Amsterdam");
        check(EventTimers.menuTitle("§8Events") && !EventTimers.menuTitle("Seasonal Events")
                && !EventTimers.menuTitle("Treasure Chests"), "Only the Events menu is eligible");
        var treasure = EventTimers.parse("☠ TREASURE CHESTS ☠", List.of(
                "♦ These mysterious Treasure Chests hold", "legendary riches unlocking great powers!",
                "♦ Dropping in: 48m 24s", "➜ Click to view Treasure Chests menu!"), now, false);
        check(treasure != null && treasure.name().equals("Treasure Chests") && treasure.remaining(now) == 2_904_000L,
                "Exact screenshot format including glyphs, capitals and unit suffixes");
        check(EventTimers.display(treasure, EventTimers.Mode.ALWAYS, now, now + 24_000L, zone).equals("48:00"),
                "Countdown runs locally between server updates");
        check(EventTimers.display(treasure, EventTimers.Mode.CLOCK, now, now, zone).equals("12:48"),
                "Optional local wall clock");
        long expiry = treasure.deadline();
        check(!EventTimers.visible(EventTimers.Mode.SOON, treasure, now, now)
                && EventTimers.visible(EventTimers.Mode.SOON, treasure, expiry - 62_000, expiry - 60_000)
                && !EventTimers.visible(EventTimers.Mode.SOON, treasure, expiry - 62_000, expiry)
                && !EventTimers.visible(EventTimers.Mode.HIDDEN, treasure, now, now),
                "Individual modes honor the window and do not invent an active event at zero");
        check(EventTimers.display(treasure, EventTimers.Mode.ALWAYS, expiry - 60_000, expiry, zone).equals("Awaiting update"),
                "Expired countdown is explicitly awaiting a server update");

        var boss = EventTimers.parse("☠ Tomb Boss ☠", List.of(
                "Next Tomb Boss Event", "There is no active Tomb Boss.",
                "The next boss will appear in 3 hours and 53 minutes.",
                "Click to view the Bosses menu"), now, false);
        long bossDelay = 13_980_000L;
        check(boss != null && boss.phase() == EventTimers.Phase.UPCOMING && boss.remaining(now) == bossDelay,
                "The actual Tomb Boss wording discovers the tile and reads the countdown");
        check(EventTimers.display(boss, EventTimers.Mode.ALWAYS, now, now + 60 * 60_000, zone).equals("2h 53m")
                && EventTimers.visible(EventTimers.Mode.SOON, boss, now, now + bossDelay - 30_000)
                && EventTimers.display(boss, EventTimers.Mode.ALWAYS, now, now + bossDelay, zone).equals("Awaiting update"),
                "Local boss timer stays useful until its observed deadline, without inventing a recurrence");
        var wrapped = EventTimers.parse("Tomb Boss", List.of("The next boss will appear in 3 hours and",
                "53 minutes.", "Click to view the Bosses menu"), now, false);
        check(wrapped != null && wrapped.remaining(now) == bossDelay, "Wrapped boss tooltip");
        check(EventTimers.parse("Tomb Boss", List.of("The next boss will appear in -1 minutes."), now, false) == null
                && EventTimers.parse("Other event", List.of("The next boss will appear in 5 minutes."), now, false) == null,
                "Invalid countdowns and other tiles are not inferred as Tomb Boss");

        var active = EventTimers.parse("Anvil Rush", List.of("§aStatus: Active", "• Ends in: 1h 2m 3s"), now, false);
        check(active.phase() == EventTimers.Phase.ACTIVE && EventTimers.visible(EventTimers.Mode.ACTIVE, active, now, now)
                && !EventTimers.visible(EventTimers.Mode.ACTIVE, active, now, now + EventTimers.ACTIVE_FRESH_MS),
                "Live-only mode and stale live records");
        check(EventTimers.display(active, EventTimers.Mode.ALWAYS, now, now, zone).startsWith("Live · "),
                "Active countdown has live label");
        var plain = EventTimers.parse("Festival", List.of("Starts in: 02:15"), now, false);
        check(plain.phase() == EventTimers.Phase.UPCOMING && plain.remaining(now) == 135_000, "Colon timer");
        var nextDay = EventTimers.parse("Fishing Contest", List.of("Opens in 1 day, 2 hours and 3 minutes"), now, false);
        check(nextDay.remaining(now) == 93_780_000 && EventTimers.display(nextDay, EventTimers.Mode.CLOCK, now, now, zone).contains("11"),
                "Day-long events show the date in local clock mode");
        var unclear = EventTimers.parse("Spinner", List.of("Time remaining: 5m"), now, false);
        check(unclear.phase() == EventTimers.Phase.TIMED && !EventTimers.visible(EventTimers.Mode.ACTIVE, unclear, now, now),
                "Unlabelled remaining time stays neutral");
        check(EventTimers.parse("Horde", List.of("Status: In progress"), now, false).deadline() == 0,
                "A confirmed active event may have no deadline");
        check(EventTimers.parse("Close", List.of("Starting in: 15s"), now, false) == null
                && EventTimers.parse("Buy points", List.of("Earn 50 coins in 4m"), now, false) == null
                && EventTimers.parse("Artifact Rush", List.of("Click to view Artifact Rush menu!"), now, false).phase()
                    == EventTimers.Phase.UNKNOWN, "No navigation or description-as-timer pollution");
        check(EventTimers.seconds("2h30m") == 9000 && EventTimers.seconds("2:03:04") == 7384
                && EventTimers.seconds("2m 42 gold") < 0 && EventTimers.seconds("12:99") < 0
                && EventTimers.seconds("2h 2h") < 0 && EventTimers.seconds("9999d") < 0, "Portable and bounded time formats");
        var duplicate = EventTimers.parse("☠ TREASURE CHESTS ☠", List.of("Spawned!"), now, true);
        check(EventTimers.merge(List.of(treasure, duplicate)).size() == 1
                && EventTimers.merge(List.of(treasure, duplicate)).get(treasure.key()).phase() == EventTimers.Phase.ACTIVE,
                "One event per menu name, explicit active entry wins");
        var entries = new ArrayList<EventTimers.Timer>();
        for (int i = 0; i < 80; i++) entries.add(new EventTimers.Timer("Event " + i, EventTimers.Phase.UNKNOWN, 0));
        check(EventTimers.merge(entries).size() == EventTimers.MAX_EVENTS, "Menu-sized bounded event catalog");
        check(EventTimers.Mode.read("HIDDEN") == EventTimers.Mode.HIDDEN && EventTimers.Mode.read("unknown") == EventTimers.Mode.ALWAYS,
                "Stored per-event preferences survive and malformed values use the default");
        System.out.println("PASS: actual /events tooltip, event phases, bounded lore, per-event visibility and local time");
    }
}
