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
                  {"name":"Tomb Boss","phase":"ACTIVE","deadline":0},
                  {"name":"Pharaoh's Champions","phase":"ACTIVE","deadline":0}
                ]}
                """.formatted(captured, deadline);
        var feed = SharedEventsFeed.parse(valid, captured);
        checks(feed != null && feed.events().size() == 1, "personal observations must not come from shared feed");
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
