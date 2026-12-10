package com.skyblocktoolkit;

public final class ChestHaulLayoutTest {
    public static void main(String[] args) {
        var roomy = ChestHaulLayout.at(339, 129, 176, 854, 480);
        check(roomy.top() == 129, "rails align to chest top");
        check(roomy.leftX() + roomy.leftWidth() == 339, "left rail touches chest");
        check(roomy.rightX() == 515, "right rail touches chest without crossing it");
        check(roomy.leftWidth() == roomy.rightWidth(), "even rails with symmetrical room");
        check(roomy.profitY() == 129 + ChestHaulLayout.PANEL_H + ChestHaulLayout.GAP, "profit is a separate card below haul");
        check(roomy.profitHeight() == ChestHaulLayout.PROFIT_H, "profit card has full height");

        var tight = ChestHaulLayout.at(50, 8, 176, 276, 162);
        check(tight.top() == 8, "tight layout stays anchored");
        check(tight.leftX() == ChestHaulLayout.EDGE, "left edge remains on screen");
        check(tight.rightX() + tight.rightWidth() == 276 - ChestHaulLayout.EDGE, "right edge remains on screen");
        check(tight.profitHeight() > 0 && tight.profitHeight() < ChestHaulLayout.PROFIT_H, "tight layout compacts profit card");
        check(tight.rightBottom() == 162 - ChestHaulLayout.EDGE, "compact profit stays on screen");

        var cramped = ChestHaulLayout.at(0, 0, 176, 176, 120);
        check(cramped.leftWidth() == 0 && cramped.rightWidth() == 0, "no negative side space");
        check(cramped.profitHeight() == 0, "no cut-off profit card");
        var config = ToolkitConfig.get();
        for (var bonus : CurrentHaul.SellBonus.values()) config.setHaulSellBonus(bonus, false);
        config.setHaulSellBonus(CurrentHaul.SellBonus.MISSION, true);
        config.setHaulSellBonus(CurrentHaul.SellBonus.PHARAOH, true);
        var sell = new CurrentHaul.Value(2_243_750_000.0, 0, 0);
        var players = new CurrentHaul.Value(3_250_000_000.0, 0, 0);
        config.prices.setCashPerGc(75_000_000.0);
        var estimate = CurrentHaul.estimateSell(sell, players, config);
        check(estimate.percent() == 120, "visible sale can have the booster off");
        check(estimate.boostedPercent() == 320, "net card still shows the 320% sale scenario");
        check(estimate.boosterCost() == 1_125_000_000.0, "cost is 15 GC at the saved rate");
        check(estimate.netBoostedGross() == 6_055_000_000.0, "net does not subtract the player-shop alternative");
        config.prices.setCashPerGc(80_000_000.0);
        config.setHaulSellBonus(CurrentHaul.SellBonus.BOOSTER, true);
        estimate = CurrentHaul.estimateSell(sell, players, config);
        check(estimate.percent() == 320, "the current sale and profit card match with the booster on");
        check(estimate.netBoostedGross() == 5_980_000_000.0, "net updates when the GC rate changes");
        System.out.println("PASS: chest layout and boosted profit match the configured haul scenario");
    }

    private static void check(boolean valid, String description) {
        if (!valid) throw new AssertionError(description);
    }
}
