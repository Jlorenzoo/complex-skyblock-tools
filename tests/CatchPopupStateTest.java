package com.fishingpings;

import com.fishingpings.CatchPopupState.InventoryItem;
import com.fishingpings.CatchPopupState.Position;
import java.util.List;

public final class CatchPopupStateTest {
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    private static InventoryItem item(String id, String name, long count) {
        return new InventoryItem(id + "|" + name.toLowerCase(java.util.Locale.ROOT), name, id, count);
    }

    private static InventoryItem rod(long count) {
        return new InventoryItem("minecraft:fishing_rod", "Fishing Rod", "minecraft:fishing_rod", count);
    }

    public static void main(String[] args) {
        // 1. Name cleaning & reconciliation key normalization
        check(CatchPopupState.cleanName("§6\uE3A2 Gold Shard \uE3A2").equals("Gold Shard"), "Strips formatting and PUA glyphs");
        check(CatchPopupState.cleanName("§e♦ VOTE KEY ♦").equals("Vote Key"), "Title-cases ALL-CAPS reward labels");
        check(CatchPopupState.cleanName("§bArtisan Cod [Rare]").equals("Artisan Cod [Rare]"), "Preserves Artisan rarity bracket");
        check(CatchPopupState.cleanName("§a$1M Note").equals("$1M Note"), "Preserves leading currency symbol");
        check(CatchPopupState.reconcileKey("Gold Shards").equals("gold shard"), "Normalizes plural Gold Shards");
        check(CatchPopupState.reconcileKey("\uE3A2 Gold Shard \uE3A2").equals("gold shard"), "Matches PUA-wrapped Gold Shard");
        check(CatchPopupState.reconcileKey("♦ VOTE KEYS ♦").equals("vote key"), "Matches plural Vote Keys");

        // 2. Position preset cycling
        check(Position.ABOVE_HOTBAR.nextPreset() == Position.TOP_LEFT, "Preset cycle 1");
        check(Position.TOP_LEFT.nextPreset() == Position.TOP_RIGHT, "Preset cycle 2");
        check(Position.TOP_RIGHT.nextPreset() == Position.ABOVE_HOTBAR, "Preset cycle 3");
        check(Position.CUSTOM.nextPreset() == Position.ABOVE_HOTBAR, "Custom cycles back to default");

        // 3. Regular fishing rod: baseline, single catch (no x1), multi-entity merge (x3), and separate new reel
        var state = new CatchPopupState();
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), 1_000);
        check(state.active(1_000).isEmpty(), "Initial baseline must not emit popups");

        // Cast and reel -> single catch
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), 2_000);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), 2_100);
        var bindings = state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 6)), 2_300);
        check(bindings.size() == 1, "Binds real inventory icon for caught fish");
        var active = state.active(2_300);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod") && active.getFirst().countSuffix().isEmpty(),
            "Single catch omits x1 suffix: " + (active.isEmpty() ? "empty" : active.getFirst().displayText()));

        // Fast recast before rest of same reel's items arrive -> merges into x3
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 8)), 2_500);
        active = state.active(2_500);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod x3") && active.getFirst().countSuffix().equals("x3"),
            "Same-reel multi-entity catch merges into x3");

        // New reel -> separate catch entry (count 1, not x4)
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 8)), 3_500);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 9)), 3_700);
        active = state.active(3_700);
        check(active.size() == 2 && active.getLast().displayText().equals("Raw Cod"),
            "Subsequent reel creates a fresh popup with count 1");

        // 4. Pre-reel buffer: server deposits item 100ms BEFORE hook disappears
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 10_000);
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:pufferfish", "Pufferfish", 2)), 10_100);
        check(state.active(10_100).isEmpty(), "Buffered pre-reel item waits for reel");
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:pufferfish", "Pufferfish", 2)), 10_200);
        active = state.active(10_200);
        check(active.size() == 1 && active.getFirst().displayText().equals("Pufferfish x2"),
            "Pre-reel buffered item promotes on reel");

        // Unrelated pickup while bobber sits in water > 350ms without reeling is ignored
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 20_000);
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:dirt", "Dirt", 4)), 20_100);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:dirt", "Dirt", 4)), 21_000);
        check(state.active(21_000).isEmpty(), "Stale pre-reel pickup does not false-trigger");

        // 5. Screen open (chest/inventory) never triggers catch popups
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 30_000);
        state.onTick(true, false, false, List.of(rod(1)), 30_100);
        state.onTick(true, false, true, List.of(rod(1), item("minecraft:cod", "Raw Cod", 64)), 30_200);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 64)), 30_300);
        check(state.active(30_300).isEmpty(), "Taking fish from a chest while holding a rod never triggers catch popup");

        // 6. Held rod changes vs caught treasure Fishing Rod
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 40_000);
        state.onTick(true, false, false, List.of(rod(1)), 40_100);
        check(state.active(40_100).isEmpty(), "Unchanged rod count does not trigger");
        state.onTick(true, false, false, List.of(rod(2)), 40_200);
        active = state.active(40_200);
        check(active.size() == 1 && active.getFirst().displayText().equals("Fishing Rod"),
            "Catching a treasure Fishing Rod is detected");

        // 7. Void Rod: exact items shown without duplicate generic fallback
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 50_000);
        state.onTick(true, false, false, List.of(rod(1)), 50_100);
        state.onChat("֎ What Lurks Below IX ┃ ✔ Caught 13 items!", true, 50_150);
        state.onTick(true, false, false, List.of(
            rod(1),
            item("minecraft:cod", "Raw Cod", 8),
            item("minecraft:salmon", "Raw Salmon", 3),
            item("minecraft:pufferfish", "Pufferfish", 2)
        ), 50_250);
        state.onTick(true, false, false, List.of(
            rod(1),
            item("minecraft:cod", "Raw Cod", 8),
            item("minecraft:salmon", "Raw Salmon", 3),
            item("minecraft:pufferfish", "Pufferfish", 2)
        ), 51_000);
        active = state.active(51_000);
        check(active.size() == 3
            && active.get(0).displayText().equals("Raw Cod x8")
            && active.get(1).displayText().equals("Raw Salmon x3")
            && active.get(2).displayText().equals("Pufferfish x2"),
            "Void Rod shows each caught fish type with exact counts and no fallback");

        // Void Rod when inventory items arrive BEFORE the chat message -> still no duplicate fallback
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 55_000);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), 55_100);
        state.onChat("֎ What Lurks Below IX ┃ ✔ Caught 5 items!", true, 55_150);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), 56_000);
        active = state.active(56_000);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod x5"),
            "Pre-chat inventory gain suppresses Void Rod fallback");

        // Void Rod with full inventory (0 inventory gains) -> fallback after 600ms
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 60_000);
        state.onChat("֎ What Lurks Below IX ┃ ✔ Caught 10 items!", true, 60_100);
        state.onTick(true, false, false, List.of(rod(1)), 60_800);
        active = state.active(60_800);
        check(active.size() == 1 && active.getFirst().displayText().equals("Caught items x10"),
            "Full-inventory Void Rod falls back to Caught items x10");

        // Snapped line never triggers a catch
        state.reset();
        state.onChat("֎ What Lurks Below IX ┃ ✘ The fishing line snapped.", true, 65_000);
        check(state.active(65_000).isEmpty(), "Snapped line does not trigger catch popup");

        // 8. Oni Rod & Fishing Enchants chat rewards + bidirectional inventory reconciliation
        state.reset();
        state.onTick(true, false, false, List.of(rod(1)), 70_000);
        check(state.onChat("👹 Cursed Spirits VIII ┃ ✔ Consuming cursed energy.", true, 70_100) == 0,
            "Cursed energy consumption message is activity only, not a catch popup");
        long shardPopupId = state.onChat("👹 Cursed Spirits VIII ┃ ✔ You found 13x \uE3A2 Gold Shard \uE3A2!", true, 70_200);
        check(shardPopupId > 0, "Cursed Spirits shard reward immediately creates popup");
        check(state.onChat("👹 Cursed Spirits VIII ┃ ✔ You found 1x ♦ VOTE KEY ♦!", true, 70_250) > 0,
            "Vote Key reward creates popup");
        check(state.onChat("👹 Cursed Spirits VIII ┃ ✔ You found 1x Present!", true, 70_300) > 0,
            "Present reward creates popup");
        // Matching physical 13 Gold Shards enter inventory 150ms later -> reconciles & binds icon without duplicating!
        bindings = state.onTick(true, false, false, List.of(
            rod(1),
            item("minecraft:gold_nugget", "\uE3A2 Gold Shard \uE3A2", 13)
        ), 70_350);
        check(bindings.size() == 1 && bindings.getFirst().popupId() == shardPopupId,
            "Inventory reconciliation binds real ItemStack icon to chat popup");
        active = state.active(70_350);
        check(active.size() == 3
            && active.get(0).displayText().equals("Gold Shard x13")
            && active.get(1).displayText().equals("Vote Key")
            && active.get(2).displayText().equals("Present"),
            "Oni rewards show cleanly without double counting");

        // Reverse reconciliation: inventory arrives first, then Gold Fish chat arrives
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), 80_000);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:gold_nugget", "Gold Shard", 1)), 80_100);
        check(state.onChat("◆ Gold Fish V ┃ ✔ You found 1x \uE3A2 Gold Shard \uE3A2!", true, 80_200) == 0,
            "Chat reward matching recent inventory gain does not duplicate");
        active = state.active(80_200);
        check(active.size() == 1 && active.getFirst().displayText().equals("Gold Shard"),
            "Single Gold Shard stays count 1 after reverse reconciliation");

        // 9. Reject farming/mining enchants and player chat spoofs; allow unknown fishing enchant only when holding rod
        check(CatchPopupState.parseChatReward("◆ Holy Cultivation XVI ┃ ✔ You found 1x Gold Shard!", true) == null,
            "Farming enchant rejected even while holding rod");
        check(CatchPopupState.parseChatReward("◆ Withering Plague V ┃ ✔ You found 3x Gold Shard!", true) == null,
            "Withering Plague rejected");
        check(CatchPopupState.parseChatReward("◆ Scavenged Shards IX ┃ ✔ You found 1x Gold Shard!", true) == null,
            "Mining enchant rejected");
        check(CatchPopupState.parseChatReward("[Member] Player: 👹 Cursed Spirits VIII ┃ ✔ You found 13x Gold Shard!", true) == null,
            "Prefixed player chat spoof rejected");
        check(CatchPopupState.parseChatReward("Player: Cursed Spirits VIII ┃ ✔ You found 13x Gold Shard!", true) == null,
            "Colon player chat spoof rejected");
        check(CatchPopupState.parseChatReward("✦ Ocean's Blessing III ┃ ✔ You found 2x Nautilus Shell!", true) != null,
            "Other fishing enchant accepted while holding rod");
        check(CatchPopupState.parseChatReward("✦ Ocean's Blessing III ┃ ✔ You found 2x Nautilus Shell!", false) == null,
            "Unknown enchant rejected when not holding rod");
        check(CatchPopupState.parseChatReward("◆ Gold Fish V ┃ ✔ You found 1x Gold Shard!", false) != null,
            "Known fishing enchant accepted even right after swapping off rod");

        // 10. Fade lifecycle, expiration, and MAX_VISIBLE cap
        state.reset();
        state.triggerPreview(100_000);
        active = state.active(100_000);
        check(active.size() == 3, "Preview populates 3 sample popups");
        check(active.getFirst().alpha(100_000) == 0f, "Starts faded at t=0");
        check(active.getFirst().alpha(100_070) > 0.4f && active.getFirst().alpha(100_070) < 0.6f, "Fades in smoothly");
        check(active.getFirst().alpha(101_000) == 1f, "Full opacity in steady window");
        check(active.getFirst().alpha(102_800) > 0f && active.getFirst().alpha(102_800) < 0.6f, "Fades out smoothly near end");
        check(state.active(103_000).isEmpty(), "Expires after 3 seconds");

        // Cap at MAX_VISIBLE = 5
        state.reset();
        for (int i = 1; i <= 7; i++) {
            state.onChat("👹 Cursed Spirits VIII ┃ ✔ You found " + i + "x Item" + i + "!", true, 110_000 + i);
        }
        active = state.active(110_050);
        check(active.size() == CatchPopupState.MAX_VISIBLE
            && active.getFirst().displayText().equals("Item3 x3")
            && active.getLast().displayText().equals("Item7 x7"),
            "Caps visible stack to 5 newest catches");

        // 11. Instant catch popup from spawned world fish entity + delayed pickup reconciliation
        state.reset();
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), List.of(), 120_000);
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), List.of(), 121_000);
        // Reel in -> fish entity spawns at bobber BEFORE inventory changes!
        bindings = state.onTick(true, false, false,
            List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)),
            List.of(item("minecraft:cod", "Raw Cod", 1)),
            121_050);
        check(bindings.size() == 1, "World fish entity immediately binds icon");
        active = state.active(121_050);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod"),
            "Popup appears immediately on catch before pickup");
        // 800ms later the flying fish reaches player inventory -> reconciled, NO duplicate!
        state.onTick(true, false, false,
            List.of(rod(1), item("minecraft:cod", "Raw Cod", 6)),
            List.of(),
            121_850);
        active = state.active(121_850);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod") && active.getFirst().count() == 1,
            "Picking up the caught fish later does not duplicate popup");

        // Multi-fish catch (e.g. Marrow Chum) spawns 4 world entities immediately -> merges into x4, delayed pickup does not duplicate
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 130_000);
        state.onTick(true, false, false, List.of(rod(1)),
            List.of(item("minecraft:cod", "Raw Cod", 1), item("minecraft:cod", "Raw Cod", 3)),
            130_050);
        active = state.active(130_050);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod x4"),
            "Burst of spawned fish entities merges immediately into x4");
        // Player recasts and picks up all 4 fish 1.5s later
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 4)), List.of(), 131_500);
        active = state.active(131_500);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Cod x4"),
            "Delayed pickup after recast reconciles against world receipts");

        // Pre-reel world drop (AddEntity arrives 1 tick before hook discard) promotes immediately on reel
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 140_000);
        state.onTick(true, true, false, List.of(rod(1)), List.of(item("minecraft:salmon", "Raw Salmon", 2)), 140_050);
        check(state.active(140_050).isEmpty(), "Pre-reel world drop waits for hook discard");
        state.onTick(true, false, false, List.of(rod(1)), List.of(), 140_100);
        active = state.active(140_100);
        check(active.size() == 1 && active.getFirst().displayText().equals("Raw Salmon x2"),
            "Pre-reel world drop promotes on reel before pickup");

        // Player Q-drop decreases inventory on same tick -> ignored even during reel window
        state.reset();
        state.onTick(true, true, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 5)), List.of(), 150_000);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 4)),
            List.of(item("minecraft:cod", "Raw Cod", 1)), 150_050);
        check(state.active(150_050).isEmpty(), "Q-dropped item whose inventory count decreased is ignored");

        // Oni chat reward + world drop + delayed inventory pickup -> single popup, zero duplicates!
        state.reset();
        state.onTick(true, false, false, List.of(rod(1)), List.of(), 160_000);
        state.onChat("👹 Cursed Spirits VIII ┃ ✔ You found 10x \uE3A2 Gold Shard \uE3A2!", true, 160_100);
        state.onTick(true, false, false, List.of(rod(1)),
            List.of(item("minecraft:gold_nugget", "\uE3A2 Gold Shard \uE3A2", 10)), 160_150);
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:gold_nugget", "\uE3A2 Gold Shard \uE3A2", 10)),
            List.of(), 160_800);
        active = state.active(160_800);
        check(active.size() == 1 && active.getFirst().displayText().equals("Gold Shard x10"),
            "Chat + world drop + inventory pickup triple-reconciles without duplication");

        // Void Rod world drops suppress generic fallback even if player never picks them up (full inventory)
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 170_000);
        state.onChat("֎ What Lurks Below IX ┃ ✔ Caught 3 items!", true, 170_050);
        state.onTick(true, false, false, List.of(rod(1)),
            List.of(item("minecraft:pufferfish", "Pufferfish", 3)), 170_100);
        state.onTick(true, false, false, List.of(rod(1)), List.of(), 171_000);
        active = state.active(171_000);
        check(active.size() == 1 && active.getFirst().displayText().equals("Pufferfish x3"),
            "Void Rod world drops suppress generic Caught items fallback even when inventory is full");

        // Back-to-back Raw Cod catches 1.5s apart followed by combined pickup -> 2 popups (1 per catch), zero duplicates
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 180_000);
        state.onTick(true, false, false, List.of(rod(1)), List.of(item("minecraft:cod", "Raw Cod", 1)), 180_100);
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 180_500);
        state.onTick(true, false, false, List.of(rod(1)), List.of(item("minecraft:cod", "Raw Cod", 1)), 181_500);
        // Combined pickup of both cods at 182_000 -> reconciled cleanly!
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:cod", "Raw Cod", 2)), List.of(), 182_000);
        active = state.active(182_000);
        check(active.size() == 2
            && active.get(0).displayText().equals("Raw Cod")
            && active.get(1).displayText().equals("Raw Cod"),
            "Back-to-back catches show once each and combined delayed pickup does not duplicate");

        // World drop -> delayed Gold Fish chat -> delayed physical pickup -> single popup!
        state.reset();
        state.onTick(true, true, false, List.of(rod(1)), List.of(), 190_000);
        state.onTick(true, false, false, List.of(rod(1)), List.of(item("minecraft:gold_nugget", "Gold Shard", 1)), 190_100);
        check(state.onChat("◆ Gold Fish V ┃ ✔ You found 1x \uE3A2 Gold Shard \uE3A2!", true, 190_200) == 0,
            "Delayed Gold Fish chat reconciles against world drop without consuming pickup reservation");
        state.onTick(true, false, false, List.of(rod(1), item("minecraft:gold_nugget", "Gold Shard", 1)), List.of(), 190_900);
        active = state.active(190_900);
        check(active.size() == 1 && active.getFirst().displayText().equals("Gold Shard"),
            "Delayed pickup after world drop + delayed chat still does not duplicate");

        System.out.println("PASS: catch popup formatting, regular/Void/Oni catches, instant world drops, pre-reel buffer, triple reconciliation, spoof rejection, fade curve and stack cap");
    }
}
