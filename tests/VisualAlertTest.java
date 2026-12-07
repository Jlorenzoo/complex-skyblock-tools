package com.skyblocktoolkit;

import com.moneybooster.BoosterManager;
import com.moneybooster.BoosterTimers;

public final class VisualAlertTest {
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        VisualAlertOverlay.reset();
        check(!VisualAlertOverlay.isActive(1000), "initially inactive");

        // 1. Coconut trigger
        VisualAlertOverlay.triggerCoconut(75, 50);
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "active after coconut trigger");
        check(VisualAlertOverlay.getTitle().contains("+75%"), "title has percentage: " + VisualAlertOverlay.getTitle());
        check(VisualAlertOverlay.getTitle().contains("Money booster"), "title mentions money booster");
        check(VisualAlertOverlay.getSubtitle().contains("Release right-click"), "subtitle has release instruction: " + VisualAlertOverlay.getSubtitle());
        check(VisualAlertOverlay.getSubtitle().contains("50%"), "subtitle has threshold");
        check(VisualAlertOverlay.getAccentColor() == (ToolkitTheme.MONEY_TIMER & 0xFFFFFF), "sage green accent color");
        check(!VisualAlertOverlay.isActive(System.currentTimeMillis() + VisualAlertOverlay.DURATION_MS + 100), "inactive after duration");

        // 2. Expiring trigger
        VisualAlertOverlay.reset();
        VisualAlertOverlay.triggerExpiring(BoosterTimers.Type.MONEY, 5);
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "active after expiring trigger");
        check(VisualAlertOverlay.getTitle().contains("Money booster ending"), "title mentions ending money booster");
        check(VisualAlertOverlay.getSubtitle().contains("5s remaining"), "subtitle has countdown: " + VisualAlertOverlay.getSubtitle());
        check(VisualAlertOverlay.getAccentColor() == (ToolkitTheme.MONEY_TIMER & 0xFFFFFF), "ending keeps money identity");

        // 3. Tick and single-trigger logic for expiring timers
        VisualAlertOverlay.reset();
        var timers = BoosterManager.timers;
        timers.reset();

        // Start a 60-second money booster at t=100000
        long start = 100000;
        timers.onChat("✔ You have gained the effect of a 50% Money Booster for 60 seconds!", start);

        // At t=110000 (50s remaining): not in warning window
        VisualAlertOverlay.tick(110000, true);
        check(!VisualAlertOverlay.isAlertedMoney(), "no alert at 50s remaining");
        check(!VisualAlertOverlay.isActive(110000), "overlay not active at 50s");

        // At t=156000 (4s remaining <= 5s): warning window entered!
        VisualAlertOverlay.tick(156000, true);
        check(VisualAlertOverlay.isAlertedMoney(), "alerted flag set when entering window");
        check(VisualAlertOverlay.isActive(156000), "overlay active at 4s remaining");
        check(VisualAlertOverlay.getTitle().contains("Money booster ending"), "triggered money ending alert");

        // Tick again at t=157000 (3s remaining): should NOT re-trigger / restart overlay
        VisualAlertOverlay.tick(157000, true);
        check(VisualAlertOverlay.isAlertedMoney(), "alerted flag remains set");

        // Re-start / renew booster (e.g. eaten new coconut, 60s remaining)
        timers.onChat("✔ You have gained the effect of a 60% Money Booster for 60 seconds!", 158000);
        VisualAlertOverlay.tick(158000, true);
        check(!VisualAlertOverlay.isAlertedMoney(), "alerted flag resets when booster renewed");

        // 4. Disabled preference ignores expiring window
        VisualAlertOverlay.reset();
        // Move to 3s before end of renewed booster (158000 + 60000 = 218000; t=215000 is 3s left)
        VisualAlertOverlay.tick(215000, false);
        check(!VisualAlertOverlay.isAlertedMoney(), "disabled setting does not alert");
        check(!VisualAlertOverlay.isActive(215000), "overlay remains inactive when setting disabled");

        // 4b. XP expiring timer respect xpEnabled flag
        VisualAlertOverlay.reset();
        timers.reset();
        timers.onChat("✔ You have gained the effect of a 100% Experience Booster for 60 seconds!", 300000);
        // At 4s remaining with xpEnabled = false: must NOT alert
        VisualAlertOverlay.tick(356000, true, false);
        check(!VisualAlertOverlay.isAlertedXp(), "XP expiring ignored when xp alert disabled");
        check(!VisualAlertOverlay.isActive(356000), "overlay inactive when xp alert disabled");

        // With xpEnabled = true: must alert
        VisualAlertOverlay.tick(356000, true, true);
        check(VisualAlertOverlay.isAlertedXp(), "XP expiring alerted when xp alert enabled");
        check(VisualAlertOverlay.isActive(356000), "overlay active for XP ending");
        check(VisualAlertOverlay.getTitle().contains("XP booster ending"), "title has XP booster ending");

        // 5. General Money and XP booster activations
        VisualAlertOverlay.reset();
        VisualAlertOverlay.triggerMoneyBooster(50, "Money booster item", 300);
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "active after money booster trigger");
        check(VisualAlertOverlay.getTitle().contains("Money booster +50%"), "title has money percentage");
        check(VisualAlertOverlay.getSubtitle().contains("Money booster item"), "subtitle mentions item source");
        check(VisualAlertOverlay.getAccentColor() == (ToolkitTheme.MONEY_TIMER & 0xFFFFFF), "sage green accent");

        VisualAlertOverlay.reset();
        VisualAlertOverlay.triggerXpBooster(150, "Experience booster item", 600);
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "active after xp booster trigger");
        check(VisualAlertOverlay.getTitle().contains("XP booster +150%"), "title has xp percentage");
        check(VisualAlertOverlay.getSubtitle().contains("Experience booster item"), "subtitle mentions xp item source");
        check(VisualAlertOverlay.getAccentColor() == 0x9D9AEB, "amethyst purple accent color");

        // 6. Preview methods
        VisualAlertOverlay.reset();
        VisualAlertOverlay.previewCoconutAlert();
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "preview coconut active");
        VisualAlertOverlay.previewExpiringAlert();
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "preview expiring active");
        VisualAlertOverlay.previewXpAlert();
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "preview xp active");
        check(VisualAlertOverlay.getAccentColor() == 0x9D9AEB, "preview xp has amethyst color");

        // 7. Chef timer start & completion popups
        VisualAlertOverlay.reset();
        VisualAlertOverlay.triggerChefStarted(900, 10, "Mythical Lvl. 9 Chef");
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "active after chef start");
        check(VisualAlertOverlay.getTitle().equals("Chef timer started"), "chef start title");
        check(VisualAlertOverlay.getSubtitle().contains("15m") && VisualAlertOverlay.getSubtitle().contains("Mythical Lvl. 9 Chef"), "chef start subtitle");
        check(VisualAlertOverlay.getAccentColor() == (ToolkitTheme.CHEF_TIMER & 0xFFFFFF), "chef amber accent");

        VisualAlertOverlay.reset();
        VisualAlertOverlay.triggerChefDone("Mythical Lvl. 9 Chef", 10);
        long chefDoneNow = System.currentTimeMillis();
        check(VisualAlertOverlay.isActive(chefDoneNow + VisualAlertOverlay.DURATION_MS + 500), "chef done popup stays visible longer than 1.8s");
        check(!VisualAlertOverlay.isActive(chefDoneNow + VisualAlertOverlay.CHEF_DONE_DURATION_MS + 100), "chef done popup expires after 5s");
        check(VisualAlertOverlay.getTitle().equals("Chef timer ready"), "chef done title");
        check(VisualAlertOverlay.getSubtitle().contains("Mythical Lvl. 9 Chef"), "chef done subtitle");

        VisualAlertOverlay.previewChefAlert();
        check(VisualAlertOverlay.isActive(System.currentTimeMillis()), "preview chef active");

        VisualAlertOverlay.reset();
        System.out.println("PASS: VisualAlertOverlay coconut hit, money & XP activation, expiring countdown, single-trigger and preview logic");
    }
}
