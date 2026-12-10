package com.skyblocktoolkit;

public final class ChestHaulLayoutTest {
    public static void main(String[] args) {
        for (int chestHeight : new int[] {166, 222}) {
            int chestTop = (480 - chestHeight) / 2;
            var layout = ChestHaulLayout.at(339, chestTop, 176, chestHeight, 854, 480);
            check(layout.top() == chestTop, "both rails align to the chest top");
            check(layout.bottom() == chestTop + chestHeight, "both rails align to the chest bottom");
            check(layout.left().x() + layout.left().width() == 339, "left rail touches chest");
            check(layout.right().x() == 515, "right rail touches chest without crossing it");
            check(layout.left().width() == layout.right().width(), "centered container has equal rails");
            check(layout.rowY(3) + ChestHaulLayout.GAP == layout.summaryY(), "summary is separate and below metrics");
            check(layout.summaryY() + layout.summaryHeight() < layout.footerY(), "profit does not intersect buttons");
            check(layout.add().y() == layout.reset().y(), "actions share a footer baseline");
            check(layout.add().x() + layout.add().width() < 339, "add button leaves chest slots clear");
            check(layout.reset().x() > 515, "reset button leaves chest slots clear");
            check(layout.reset().y() + ChestHaulLayout.BUTTON_H < layout.bottom(), "actions stay inside the frame");
        }
        var compact = ChestHaulLayout.at(78, 9, 176, 222, 333, 240);
        check(compact.left().width() == compact.right().width(), "one-pixel centering difference does not skew the rails");
        check(compact.add() != null && compact.reset() != null, "actions fit the compact double chest");
        check(compact.right().x() + compact.right().width() <= 333 - ChestHaulLayout.EDGE, "rail stays in the viewport");

        var cramped = ChestHaulLayout.at(20, 20, 176, 166, 216, 240);
        check(!cramped.left().visible() && !cramped.right().visible(), "do not render unreadable side panels");
        check(cramped.add() != null && cramped.add().y() >= cramped.bottom(), "narrow screens keep the safe scan fallback");
        check(cramped.reset() == null, "no off-screen reset hitbox");
        var clipped = ChestHaulLayout.at(50, -20, 176, 166, 276, 132);
        check(!clipped.left().visible() && !clipped.right().visible(), "too-short viewports do not overlap rows");
        check(clipped.add() == null, "no scan button over a clipped chest");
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
