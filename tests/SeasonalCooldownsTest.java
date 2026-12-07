package com.skyblocktoolkit;

import java.util.function.Predicate;

public final class SeasonalCooldownsTest {
    public static void main(String[] args) {
        testHudCardsAndSingleChime();
        testCustomHudCardReadings();
        testHudCompletionAndExpiry();
        testChatMessagesAndPreferences();
        testConfigDefaultsAndSearch();
        System.out.println("PASS: Seasonal cooldown parsing, multi-ability tracking, same-tick deduplication, chat fallback, and search");
    }

    private static void testHudCardsAndSingleChime() {
        var cooldowns = new SeasonalCooldowns();
        long t = 10_000L;
        cooldowns.hud("§dʚ♡ɞ Soulmate I\n§7Cooldown: §f4m 6s\n\uE100", t);
        cooldowns.hud("§4♠ Shuffle Deck V\n§7Cooldown: §f4m 6s\n\uE100", t);

        Predicate<String> both = name -> name.equals(SeasonalCooldowns.SOULMATE) || name.equals(SeasonalCooldowns.SHUFFLE_DECK);
        check(!cooldowns.takeAlert(t + 245_999L, both), "No alert before 4m 6s expires");
        check(cooldowns.takeAlert(t + 246_000L, both), "One chime plays when both complete in the same tick");
        check(!cooldowns.takeAlert(t + 246_050L, both), "No duplicate chime on the next tick");

        // Completing via Ready text removes the active timer and prevents a second chime.
        cooldowns.hud("ʚ♡ɞ Soulmate I\nCooldown: 10s", t);
        cooldowns.hud("♠ Shuffle Deck V\nCooldown: 20s", t);
        cooldowns.hud("ʚ♡ɞ Soulmate I\n§a✔ Ready!", t + 10_000L);
        check(!cooldowns.takeAlert(t + 10_000L, name -> name.equals(SeasonalCooldowns.SHUFFLE_DECK)), "Disabled ability does not chime");
        cooldowns.hud("ʚ♡ɞ Soulmate I\nCooldown: 10s", t);
        cooldowns.hud("ʚ♡ɞ Soulmate I\nReady", t + 10_000L);
        check(cooldowns.takeAlert(t + 10_000L, both), "Ready label triggers chime immediately");
        check(!cooldowns.takeAlert(t + 19_999L, both), "Completed Soulmate does not re-trigger and Shuffle Deck has not expired yet");
        check(cooldowns.takeAlert(t + 20_000L, name -> name.equals(SeasonalCooldowns.SHUFFLE_DECK)), "Shuffle Deck still fires independently at 20s");
    }

    private static void testCustomHudCardReadings() {
        var cards = SeasonalCooldowns.readCards("§4♠ Shuffle Deck V\n§7Cooldown: §f2m 29s\n\uE100\n"
            + "§dʚ♡ɞ Soulmate III\n§a✔ Ready!\n\uE101");
        check(cards.size() == 2, "A single display can contain multiple rune cards");
        check(cards.getFirst().equals(new SeasonalCooldowns.HudCard("Shuffle Deck V", "2m 29s", false)),
            "Custom cards use the server's timer and tier");
        check(cards.getLast().equals(new SeasonalCooldowns.HudCard("Soulmate III", "Ready", true)),
            "Custom cards use the server's ready state");
        check(SeasonalCooldowns.readCards("Soulmate III\nCooldown: 0s").getFirst().ready(), "Zero seconds is ready");
        check(SeasonalCooldowns.readCards("Soulmate III\nCooldown: 9s 2m").isEmpty(), "Invalid durations leave the display alone");
        check(SeasonalCooldowns.readCards("Overclock IX\nCooldown: 1 hour 2 minutes 3 seconds").getFirst().status().equals("1h 2m 3s"),
            "Long server durations remain readable at compact widths");
        check(SeasonalCooldowns.readCards("Farming leaderboard").isEmpty(), "Other overlays leave the display alone");
    }

    private static void testHudCompletionAndExpiry() {
        var cooldowns = new SeasonalCooldowns();
        long t = 50_000L;
        cooldowns.hud("🌐 Overclock IX\nCooldown: 58s", t);
        cooldowns.hud("🌴 Bermuda Triangle I\nCooldown: 1m 2s", t);

        // Second HUD tick updates remaining time and keeps the timer alive until the new deadline.
        cooldowns.hud("🌐 Overclock IX\nCooldown: 57s", t + 1_200L);
        check(!cooldowns.takeAlert(t + 58_000L, name -> true), "Updated HUD countdown shifts deadline");
        check(cooldowns.takeAlert(t + 58_200L, name -> true), "Overclock IX completes at updated deadline");
        check(!cooldowns.takeAlert(t + 61_999L, name -> true), "Bermuda Triangle still on cooldown");
        check(cooldowns.takeAlert(t + 62_000L, name -> true), "Bermuda Triangle completes independently");

        // Cooldown: 0s and Cooldown: Ready complete right away; reset discards pending timers.
        cooldowns.hud("🌐 Overclock VII\nCooldown: 0s", t);
        check(!cooldowns.takeAlert(t, name -> true), "0s without prior active cooldown does not chime");
        cooldowns.hud("🌐 Overclock VII\nCooldown: 5s", t);
        cooldowns.hud("🌐 Overclock VII\nCooldown: 0s", t + 4_900L);
        check(cooldowns.takeAlert(t + 4_900L, name -> true), "0s completes an active cooldown");

        cooldowns.hud("🌐 Overclock VII\nCooldown: 30s", t);
        cooldowns.reset();
        check(!cooldowns.takeAlert(t + 60_000L, name -> true), "Reset clears pending cooldown timers");
    }

    private static void testChatMessagesAndPreferences() {
        var cooldowns = new SeasonalCooldowns();
        long t = 1_000L;
        cooldowns.chat("ʚ♡ɞ Soulmate I ┃ ✔ You have activated your ability!", t);
        cooldowns.chat("ʚ♡ɞ Soulmate I ┃  On cooldown: 5 minutes", t);
        check(!cooldowns.takeAlert(t + 299_999L, name -> true), "Soulmate 5m chat timer waits full 300s");
        check(cooldowns.takeAlert(t + 300_000L, name -> true), "Soulmate fires from chat activation/cooldown");

        // Shuffle Deck tiers I-V from activation message alone.
        cooldowns.chat("🂡 Shuffle Deck III ┃ ✔ You removed the cooldowns from your equipped runes!", t);
        check(!cooldowns.takeAlert(t + 419_999L, name -> true), "Shuffle Deck III waits 420s");
        check(cooldowns.takeAlert(t + 420_000L, name -> true), "Shuffle Deck III fires at 420s");

        // Other seasonal abilities from chat cooldown messages.
        cooldowns.chat("🌴 Bermuda Triangle I ┃  On cooldown: 2 minutes 51 seconds", t);
        check(!cooldowns.takeAlert(t + 170_999L, name -> true), "Bermuda Triangle waits 171s");
        check(cooldowns.takeAlert(t + 171_000L, name -> true), "Bermuda Triangle fires at 171s");

        // HUD precision wins over slightly lagging chat, unless chat starts a longer new cooldown.
        cooldowns.hud("🌐 Overclock IX\nCooldown: 20s", t);
        cooldowns.chat("🌐 Overclock IX ┃  On cooldown: 21 seconds", t + 500L);
        check(!cooldowns.takeAlert(t + 19_999L, name -> true), "HUD timer not early before 20s");
        check(cooldowns.takeAlert(t + 20_000L, name -> true), "HUD timer kept over minor chat drift");
        cooldowns.hud("🌐 Overclock IX\nCooldown: 20s", t);
        cooldowns.chat("🌐 Overclock IX ┃  On cooldown: 58 seconds", t + 1_000L);
        check(!cooldowns.takeAlert(t + 25_000L, name -> true), "New longer chat cooldown replaces shorter HUD timer");
        check(cooldowns.takeAlert(t + 59_000L, name -> true), "New chat cooldown completes at 58s");

        // Player chat cannot spoof ability messages.
        cooldowns.chat("[Pharaoh] Player: Soulmate I | On cooldown: 1 second", t);
        check(!cooldowns.takeAlert(t + 5_000L, name -> true), "Player chat is ignored");

        var cfg = ToolkitConfig.get();
        boolean oldSoulmate = cfg.soulmateCooldownSound;
        boolean oldShuffle = cfg.shuffleDeckCooldownSound;
        boolean oldOther = cfg.otherSeasonalCooldownSounds;
        try {
            cfg.soulmateCooldownSound = false;
            cfg.shuffleDeckCooldownSound = false;
            cfg.otherSeasonalCooldownSounds = false;
            check(!SeasonalCooldownAlerts.enabled(cfg, SeasonalCooldowns.SOULMATE), "Soulmate alert defaults off");
            check(!SeasonalCooldownAlerts.enabled(cfg, SeasonalCooldowns.SHUFFLE_DECK), "Shuffle Deck alert defaults off");
            check(!SeasonalCooldownAlerts.enabled(cfg, "overclock"), "Other seasonal alerts default off");
            cfg.soulmateCooldownSound = true;
            check(SeasonalCooldownAlerts.enabled(cfg, SeasonalCooldowns.SOULMATE), "Soulmate toggle enables Soulmate");
            check(!SeasonalCooldownAlerts.enabled(cfg, SeasonalCooldowns.SHUFFLE_DECK), "Soulmate toggle leaves Shuffle Deck off");
            cfg.shuffleDeckCooldownSound = true;
            check(SeasonalCooldownAlerts.enabled(cfg, SeasonalCooldowns.SHUFFLE_DECK), "Shuffle Deck toggle enables Shuffle Deck");
            cfg.otherSeasonalCooldownSounds = true;
            check(SeasonalCooldownAlerts.enabled(cfg, "bermuda triangle"), "Other toggle enables other runes");
        } finally {
            cfg.soulmateCooldownSound = oldSoulmate;
            cfg.shuffleDeckCooldownSound = oldShuffle;
            cfg.otherSeasonalCooldownSounds = oldOther;
        }
    }

    private static void testConfigDefaultsAndSearch() {
        var cfg = ToolkitConfig.get();
        check(cfg.audioChoice(ToolkitAudio.Cue.SEASONAL_COOLDOWN) == ToolkitAudio.Sample.AMETHYST,
                "Default seasonal cooldown sound is Amethyst Chime");
        var results = ToolkitSearch.find("shuffle deck");
        check(results.size() == 1 && results.getFirst().page() == 4
                        && "Cooldowns".equals(results.getFirst().section())
                        && "Shuffle Deck".equals(results.getFirst().setting()),
                "Search finds Shuffle Deck in HUD & Overlays / Cooldowns");
        check(ToolkitSearch.find("rune cooldown size").stream().anyMatch(result -> "Rune cooldown size".equals(result.setting())),
                "Search finds the rune HUD size control");
        check(ToolkitSearch.find("reposition rune").stream().anyMatch(result -> "Move rune cooldowns".equals(result.setting())),
                "Search finds the rune HUD placement shortcut");
        check(cfg.runeCooldownHudStyle == RuneCooldownHud.Style.SERVER, "Existing profiles default to server cards");
        check(RuneCooldownHud.clampSize(Integer.MIN_VALUE) == 60 && RuneCooldownHud.clampSize(Integer.MAX_VALUE) == 150,
                "Out-of-range saved sizes clamp before rounding");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
