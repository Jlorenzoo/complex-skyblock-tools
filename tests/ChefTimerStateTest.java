package com.skyblocktoolkit;

import java.util.List;

public final class ChefTimerStateTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        // 1. Chef menu title detection across rarities & levels
        check(ChefTimerState.isChefRootMenu("[Mythical] [Lvl. 9] Chef"), "mythical chef menu");
        check(ChefTimerState.isChefRootMenu("§c[Mythical] §e[Lvl. 9] Chef"), "formatted mythical chef menu");
        check(ChefTimerState.isChefRootMenu("[Common] [Lvl. 1] Chef"), "common chef menu");
        check(ChefTimerState.isChefRootMenu("[Uncommon] [Lvl. 5] Chef"), "uncommon chef menu");
        check(ChefTimerState.isChefRootMenu("[Rare] [Lvl. 7] Chef"), "rare chef menu");
        check(ChefTimerState.isChefRootMenu("[Epic] [Lvl. 10] Chef"), "epic chef menu");
        check(ChefTimerState.isChefRootMenu("[Legendary] [Lvl. 12] Chef"), "legendary chef menu");
        check(ChefTimerState.isChefRootMenu("[Lvl. 3] Chef"), "level-only chef menu");
        check(!ChefTimerState.isChefRootMenu("Large Chest"), "non-chef chest excluded");
        check(!ChefTimerState.isChefRootMenu("Chef Shop"), "unrelated chef title excluded");

        check(ChefTimerState.isChefKitchenMenu("Chef Kitchen"), "plain chef kitchen");
        check(ChefTimerState.isChefKitchenMenu("§nChef Kitchen"), "underlined chef kitchen");
        check(ChefTimerState.isChefKitchenMenu("Chef's Kitchen"), "possessive chef kitchen");
        check(!ChefTimerState.isChefKitchenMenu("Kitchen Chest"), "unrelated kitchen title excluded");

        check(ChefTimerState.formatChefLabel("§c[Mythical] §e[Lvl. 9] Chef").equals("Mythical Lvl. 9 Chef"),
                "chef label formatting");

        // 2. Deposit button identification
        check(ChefTimerState.isDepositItem("§eDeposit from Inventory", List.of("§e→ Click: §bDeposit all ingredients")),
                "deposit hopper recognized by name and lore");
        check(ChefTimerState.isDepositItem("Hopper", List.of("→ Click: Deposit all ingredients")),
                "deposit hopper recognized by lore");
        check(!ChefTimerState.isDepositItem("Collect Food", List.of("→ Click: Collect cooked items")),
                "non-deposit item excluded");

        // 3. Deposit chat message parsing & player-chat spoof rejection
        check(ChefTimerState.parseDepositedIngredients("✔ Deposited 10 ingredients.") == 10, "exact example");
        check(ChefTimerState.parseDepositedIngredients("§a✔ §fDeposited 10 ingredients.") == 10, "formatted example");
        check(ChefTimerState.parseDepositedIngredients("✓ Deposited 1 ingredient.") == 1, "singular ingredient");
        check(ChefTimerState.parseDepositedIngredients("✔ Deposited 1,280 ingredients!") == 1280, "comma-separated count");
        check(ChefTimerState.parseDepositedIngredients(" \uE38B ✔ Deposited 64 ingredients.") == 64, "icon prefix");
        check(ChefTimerState.parseDepositedIngredients("Chef ┃ ✔ Deposited 12 ingredients.") == 12, "chef pipe prefix");
        check(ChefTimerState.parseDepositedIngredients("✔ Deposited 0 ingredients.") == -1, "zero deposit ignored");
        check(ChefTimerState.parseDepositedIngredients("[Pharaoh] Player: ✔ Deposited 10 ingredients.") == -1, "ranked player chat rejected");
        check(ChefTimerState.parseDepositedIngredients("Player: Deposited 10 ingredients.") == -1, "player chat rejected");
        check(ChefTimerState.parseDepositedIngredients("<Player> ✔ Deposited 10 ingredients.") == -1, "angled player chat rejected");
        check(ChefTimerState.parseDepositedIngredients("Chef: Deposited 10 ingredients.") == -1, "colon prefix rejected");
        check(ChefTimerState.parseDepositedIngredients("✔ Deposited $10,000 into bank.") == -1, "bank deposit rejected");

        // 4. Custom duration parsing & formatting
        check(ChefTimerState.parseDurationSeconds("15m") == 900, "minutes unit");
        check(ChefTimerState.parseDurationSeconds("15") == 900, "plain integer defaults to minutes");
        check(ChefTimerState.parseDurationSeconds("90s") == 90, "seconds unit");
        check(ChefTimerState.parseDurationSeconds("1h 30m") == 5400, "hours and minutes");
        check(ChefTimerState.parseDurationSeconds("1h30m15s") == 5415, "compact compound duration");
        check(ChefTimerState.parseDurationSeconds("15:00") == 900, "mm:ss");
        check(ChefTimerState.parseDurationSeconds("1:30:00") == 5400, "hh:mm:ss");
        check(ChefTimerState.parseDurationSeconds("0:45") == 45, "0:45");
        check(ChefTimerState.parseDurationSeconds("0") == -1, "zero rejected");
        check(ChefTimerState.parseDurationSeconds("0s") == -1, "zero seconds rejected");
        check(ChefTimerState.parseDurationSeconds("25h") == -1, "over 24h rejected");
        check(ChefTimerState.parseDurationSeconds("1:75") == -1, "invalid seconds in colon format rejected");
        check(ChefTimerState.parseDurationSeconds("abc") == -1, "garbage rejected");
        check(ChefTimerState.parseDurationSeconds("10m foo") == -1, "trailing garbage rejected");

        check(ChefTimerState.formatDurationSetting(900).equals("15m"), "format 15m");
        check(ChefTimerState.formatDurationSetting(5400).equals("1h 30m"), "format 1h 30m");
        check(ChefTimerState.formatDurationSetting(45).equals("45s"), "format 45s");
        check(ChefTimerState.formatDurationSetting(150).equals("2m 30s"), "format 2m 30s");
        check(ChefTimerState.formatCountdown(900_000L).equals("15:00"), "countdown 15:00");
        check(ChefTimerState.formatCountdown(899_001L).equals("15:00"), "countdown ceil seconds");
        check(ChefTimerState.formatCountdown(5400_000L).equals("1:30:00"), "countdown hours");

        // 5. Full lifecycle: menu observation -> deposit chat -> countdown -> single completion alert -> ready grace -> hide
        var state = new ChefTimerState();
        check(!state.isVisible(1000), "idle initially");
        state.observeMenu("§c[Mythical] §e[Lvl. 9] Chef", 1000);
        state.observeMenu("§nChef Kitchen", 2000);

        // Disabled toggle ignores deposit
        check(!state.onChat("✔ Deposited 10 ingredients.", 2500, false, 60), "disabled timer does not start");
        check(!state.isVisible(2500), "remains idle when disabled");

        // Enabled toggle starts timer
        check(state.onChat("✔ Deposited 10 ingredients.", 3000, true, 60), "enabled timer starts on deposit");
        check(state.isRunning(3000), "running after deposit");
        check(state.lastIngredients() == 10, "ingredient count recorded");
        check(state.activeChefLabel().equals("Mythical Lvl. 9 Chef"), "chef rarity/level preserved across kitchen");
        check(state.hudText(3000).equals("Chef · 1:00"), "hud shows 1:00");

        // Duplicate delivery (e.g. chat + action bar within 500ms) ignored
        check(!state.onChat("✔ Deposited 10 ingredients.", 3200, true, 60), "duplicate within dedup window ignored");

        // Mid-countdown tick does not alert
        check(!state.tick(33_000, true), "no alert at 30s remaining");
        check(state.hudText(33_000).equals("Chef · 0:30"), "hud shows 0:30");
        check(Math.abs(state.progress(33_000) - 0.5f) < 0.01f, "half progress");

        // Completion fires once
        check(state.tick(63_000, true), "alert fires at deadline");
        check(state.isReady(63_000), "ready state active");
        check(state.hudText(63_000).equals("Chef · Ready!"), "hud shows Ready!");
        check(!state.tick(64_000, true), "alert does not re-fire");

        // Ready state clears automatically after grace period
        check(!state.tick(63_000 + ChefTimerState.READY_DISPLAY_MS, true), "ready grace expires cleanly");
        check(!state.isVisible(63_000 + ChefTimerState.READY_DISPLAY_MS), "hidden after ready grace");

        // Re-depositing restarts timer with new duration & clears old state
        state.observeMenu("[Epic] [Lvl. 4] Chef", 200_000);
        check(state.onChat("✔ Deposited 25 ingredients.", 201_000, true, 120), "second deposit starts fresh timer");
        check(state.activeChefLabel().equals("Epic Lvl. 4 Chef"), "tracks other rarities and levels");
        check(state.hudText(201_000).equals("Chef · 2:00"), "uses updated custom duration");

        // Turning timer off clears active countdown
        check(!state.tick(202_000, false), "disabling suppresses alert");
        check(!state.isVisible(202_000), "disabling clears active timer");

        // Disconnect reset clears everything
        state.observeMenu("[Legendary] [Lvl. 10] Chef", 300_000);
        state.onChat("✔ Deposited 5 ingredients.", 301_000, true, 30);
        state.reset();
        check(!state.isVisible(301_000) && state.recentChefLabel().isEmpty(), "reset clears timer and menu context");

        // 6. Sidebar island parsing & teleport chat island parsing
        check(ChefTimerState.parseSidebarIsland(List.of(
                "SKYBLOCK 10.29.26",
                "SEASON VII",
                "▪ Balance: $22.72M",
                "§c🩸 §lNEW BLOOD §c🩸 §7(Lvl. 24) #7",
                "▪ Your Rank: Admin",
                "▪ Owner: 👑 SocialIssues"
        )).equals("NEW BLOOD"), "parses Complex Skyblock sidebar island with level and rank");
        check(ChefTimerState.parseSidebarIsland(List.of(
                "SKYBLOCK",
                "Eh nah Eh nah (Lvl. 12)"
        )).equals("Eh nah Eh nah"), "parses unranked sidebar island");
        check(ChefTimerState.parseSidebarIsland(List.of(
                "SKYBLOCK",
                "▪ Owner: 👑 SocialIssues",
                "▪ Players Here: 6"
        )).equals("SocialIssues's Island"), "falls back to Owner line when level header absent");
        check(ChefTimerState.parseSidebarIsland(List.of(
                "SKYBLOCK 11.5.26",
                "▪ Balance: $632.85M",
                "☽ PHARAOH'S REALM ☾",
                "🌾 Crops Harvested: 5,072,756"
        )).isEmpty(), "Pharaoh's Realm sidebar is not mistaken for an island");

        check(ChefTimerState.parseTeleportIsland("✔ Teleporting to Eh nah Eh nah (Island Home)...").equals("Eh nah Eh nah"),
                "parses Island Home teleport chat");
        check(ChefTimerState.parseTeleportIsland("✔ Teleporting to New Eridu's Warp \"Jelly shard\"...").equals("New Eridu"),
                "parses island warp teleport chat");
        check(ChefTimerState.parseTeleportIsland("✔ Teleported to \"AngelicShop\" on urgone's Island #3.").equals("urgone's Island #3"),
                "parses Teleported on island chat");
        check(ChefTimerState.parseTeleportIsland("[Pharaoh] Player: ✔ Teleporting to Fake (Island Home)...").isEmpty(),
                "rejects player chat teleport spoof");

        // 7. Independent per-island timers survive moving islands and visiting Realm/Spawn
        state.reset();
        state.observeSidebar(List.of("SKYBLOCK", "Eh nah Eh nah (Lvl. 12) #45", "▪ Owner: PlayerA"), 400_000);
        state.observeMenu("[Mythical] [Lvl. 9] Chef", 400_500);
        var t1 = state.onChatStart("✔ Deposited 64 ingredients.", 401_000, true, 60);
        check(t1 != null && t1.islandName().equals("Eh nah Eh nah"), "first island timer tagged with island name");

        // Move to second island -> first island timer remains active!
        state.observeTeleport("✔ Teleporting to New Eridu (Island Home)...", 410_000);
        state.observeSidebar(List.of("SKYBLOCK", "New Eridu (Lvl. 18) #19", "▪ Owner: PlayerB"), 411_000);
        var t2 = state.onChatStart("✔ Deposited 72 ingredients.", 412_000, true, 90);
        check(t2 != null && t2.islandName().equals("New Eridu"), "second island timer tagged with second island name");

        // Teleport away to Pharaoh's Realm -> BOTH island timers stay alive and ordered by soonest deadline!
        state.observeSidebar(List.of("SKYBLOCK", "▪ Balance: $632M", "☽ PHARAOH'S REALM ☾"), 420_000);
        check(state.currentIslandName().isEmpty(), "leaving islands clears current island marker only");
        var active = state.activeTimers(420_000);
        check(active.size() == 2
                && active.get(0).islandName().equals("Eh nah Eh nah")
                && active.get(1).islandName().equals("New Eridu"),
                "both per-island timers survive teleporting to Realm and sort soonest-first");
        check(active.get(0).hudText(420_000).equals("Eh nah Eh nah · 0:41"), "first island countdown accurate");
        check(active.get(1).hudText(420_000).equals("New Eridu · 1:22"), "second island countdown accurate");

        // Re-depositing on Eh nah Eh nah updates only Eh nah Eh nah, keeping New Eridu intact
        state.observeSidebar(List.of("SKYBLOCK", "Eh nah Eh nah (Lvl. 12) #45"), 425_000);
        state.onChatStart("✔ Deposited 120 ingredients.", 426_000, true, 120);
        active = state.activeTimers(426_000);
        check(active.size() == 2
                && active.get(0).islandName().equals("New Eridu")
                && active.get(1).islandName().equals("Eh nah Eh nah"),
                "re-depositing refreshes that island only and re-sorts soonest-first");

        // Staggered completion: New Eridu finishes at 502_000 while Eh nah Eh nah keeps counting to 546_000
        var ready1 = state.tickReady(502_000, true);
        check(ready1.size() == 1 && ready1.getFirst().islandName().equals("New Eridu"), "only New Eridu alerts at its deadline");
        check(state.timerForIsland("New Eridu").hudText(502_000).equals("New Eridu · Ready!"), "ready island shows island name");
        check(state.timerForIsland("Eh nah Eh nah").isRunning(502_000), "other island keeps running");

        var ready2 = state.tickReady(546_000, true);
        check(ready2.size() == 1 && ready2.getFirst().islandName().equals("Eh nah Eh nah"), "second island alerts at its own deadline");

        // First island's ready grace expires at 562_000 without removing second island (still in grace until 606_000)
        state.tickReady(562_000, true);
        check(state.timerForIsland("New Eridu") == null && state.timerForIsland("Eh nah Eh nah") != null,
                "each island's ready grace expires independently");

        // 8. Chef HUD style, defaults & display mode config parsing
        check(ChefTimerState.DEFAULT_DURATION_SECONDS == 6 * 60 * 60, "default chef duration is 6 hours");
        check(ChefTimerTracker.Style.fromConfig("PILL") == ChefTimerTracker.Style.PILL, "pill style parsed");
        check(ChefTimerTracker.Style.fromConfig("MINIMAL") == ChefTimerTracker.Style.MINIMAL, "minimal style parsed");
        check(ChefTimerTracker.Style.fromConfig("unknown") == ChefTimerTracker.Style.CARD, "unknown style defaults to CARD");
        check(ChefTimerTracker.DisplayMode.fromConfig(null) == ChefTimerTracker.DisplayMode.NEXT_ONLY, "display mode defaults to NEXT_ONLY");
        check(ChefTimerTracker.DisplayMode.fromConfig("ALL") == ChefTimerTracker.DisplayMode.ALL, "ALL mode parsed");
        check(ChefTimerTracker.DisplayMode.fromConfig("NEXT_ONLY") == ChefTimerTracker.DisplayMode.NEXT_ONLY, "next-only mode parsed");
        check(ChefTimerTracker.DisplayMode.ALL.next() == ChefTimerTracker.DisplayMode.NEXT_ONLY
                && ChefTimerTracker.DisplayMode.NEXT_ONLY.next() == ChefTimerTracker.DisplayMode.ALL,
                "display mode toggles cleanly");

        System.out.println("PASS: chef menu detection, deposit parsing, spoof rejection, duration formats, per-island timers, sidebar/teleport tracking, staggered alerts, HUD modes and reset");
    }
}
