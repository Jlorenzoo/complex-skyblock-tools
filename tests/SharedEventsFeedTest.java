package com.skyblocktoolkit;

import java.time.ZoneId;

public final class SharedEventsFeedTest {
    private static void checks(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        long captured = 1_800_000_000_000L;
        long deadline = captured + 600_000L;
        String valid = """
                {"revision":1,"observedAt":%d,"events":[
                  {"name":"Citadel","phase":"UPCOMING","deadline":%d,"item":"minecraft:iron_chestplate"},
                  {"name":"Treasure Chests","phase":"ACTIVE","deadline":0},
                  {"name":"Tomb Boss","phase":"UPCOMING","deadline":%2$d},
                  {"name":"Pharaoh's Champions","phase":"UPCOMING","deadline":%2$d}
                ]}
                """.formatted(captured, deadline);
        var feed = SharedEventsFeed.parse(valid, captured);
        checks(feed != null && feed.events().size() == 3, "include both bosses and exclude treasure");
        var boss = feed.events().get(1).timer();
        var champion = feed.events().get(2).timer();
        checks(boss.key().equals(EventTimers.key("NEXT TOMB BOSS EVENT"))
                && champion.key().equals(EventTimers.key("Pharaoh’s Champions"))
                && EventTimers.key("Warzone Outpost").equals("outpost"), "one key for menu, saved and shared titles");
        var local = EventTimers.parse("Pharaoh's Champions", java.util.List.of("Next Champion: In 1h 4m"), captured, false);
        checks(local != null && local.remaining(captured) == 3840000L, "manual champion menu");
        var unknown = new EventTimers.Timer(boss.name(), EventTimers.Phase.UNKNOWN, 0);
        checks(!EventTimers.preferLocal(unknown, captured + 1000, boss, captured, captured + 1000),
                "manual scan without a countdown keeps shared timer");
        checks(!EventTimers.preferLocal(boss, captured, local, captured + 1000, captured + 1000),
                "new shared deadline replaces older local reading");
        checks(EventTimers.preferLocal(local, captured + 1000, champion, captured, captured + 1000),
                "newer manual deadline wins");
        checks(EventTimers.preferLocal(local, captured, champion, captured + 1000, deadline),
                "expired snapshot cannot replace valid observed timer");
        checks(SharedEventsFeed.parse(valid.replace("Citadel", "Next Tomb Boss Event"), captured) == null,
                "duplicate alias rejected");
        var event = feed.events().getFirst();
        checks(event.itemId().equals("minecraft:iron_chestplate"), "registry icon retained");
        checks(EventTimers.visible(EventTimers.Mode.SOON,event.timer(),captured,deadline-30_000,true), "daily deadline remains visible");
        checks(EventTimers.display(event.timer(), EventTimers.Mode.ALWAYS,captured,deadline,ZoneId.of("UTC"),true)
                .equals("Awaiting update"), "expired countdown does not imply start");
        checks(SharedEventsFeed.parse(valid.replace("UPCOMING", "INVALID"), captured) == null, "invalid phase rejected");
        checks(SharedEventsFeed.parse(valid.replace("revision\":1", "revision\":2"), captured) == null, "unknown schema rejected");
        checks(SharedEventsFeed.parse(valid, captured + EventTimers.SHARED_STALE_MS) == null, "expired data rejected");
        checks(SharedEventsFeed.parse(valid, captured - 600_000L) == null, "future scan rejected");
        var noEnd = new EventTimers.Timer("Citadel", EventTimers.Phase.ACTIVE, 0);
        checks(!EventTimers.isActive(noEnd,captured,captured + EventTimers.ACTIVE_FRESH_MS,true), "unbounded active expires");
        var end = new EventTimers.Timer("Citadel", EventTimers.Phase.ACTIVE, deadline);
        checks(EventTimers.isActive(end,captured,deadline-1,true), "known end stays active through deadline");
        checks(!EventTimers.isActive(end,captured,deadline,true), "known end expires");
        System.out.println("PASS: verified shared event payload, isolation, freshness, icons, and deadlines");
    }
}
