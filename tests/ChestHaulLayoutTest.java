package com.skyblocktoolkit;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

public final class ChestHaulLayoutTest {
    public static void main(String[] args) throws Exception {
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
        for (boolean integrated : new boolean[] {false, true}) {
            var hopper = ChestHaulLayout.at(78, 53, 176, 133, 333, 240, integrated);
            check(hopper.height() == 166 && hopper.add() != null && hopper.reset() != null
                    && hopper.left().x() + hopper.left().width() == 78 && hopper.right().x() == 254,
                    "short hopper screen has readable panels and both actions outside its slots");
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
        check(ChestHaul.Style.fromConfig("CARD") == ChestHaul.Style.CARD, "existing default migrates to the integrated frame");
        check(ChestHaul.Style.fromConfig("VANILLA") == ChestHaul.Style.VANILLA, "native texture style remains selectable");
        for (int h : new int[] {150, 166, 222}) {
            for (int w : new int[] {326, 333, 560, 854}) {
                int left = (w - 176) / 2;
                var frame = ChestHaulLayout.at(left, 12, 176, h, w, 320, true);
                check(frame.left().visible() && frame.right().visible(), "compact chest still has readable rails");
                check(frame.left().width() == Math.min(left - ChestHaulLayout.EDGE, ChestHaulLayout.INTEGRATED_MAX_W),
                    "integrated wings are capped at the approved width");
                check(frame.add().x() == frame.left().x() + 1
                    && frame.add().x() + frame.add().width() == left - 2
                    && frame.reset().x() == left + 176 + 2
                    && frame.reset().x() + frame.reset().width() == frame.right().x() + frame.right().width() - 1,
                    "the footer reaches both frame edges without covering the chest seam");
                check(frame.footerY() == frame.summaryY() + frame.summaryHeight()
                    && frame.footerY() + ChestHaulLayout.INTEGRATED_FOOTER_H == frame.bottom() - 3,
                    "profit and refresh sit just above the frame-flush buttons");
                int step = Math.min(22, (frame.summaryY() - frame.metricsY() - 4) / 3);
                check(step >= 16 && frame.metricsY() + 3 * step < frame.summaryY(),
                    "readable valuation rows clear the footer on both chest heights");
            }
        }
        var narrowFrame = ChestHaulLayout.at(61, 20, 176, 166, 298, 240, true);
        check(!narrowFrame.left().visible() && !narrowFrame.right().visible() && narrowFrame.add().y() >= narrowFrame.bottom(),
            "a narrow viewport still gets a scan button without unreadable wings");
        var clippedFrame = ChestHaulLayout.at(112, -5, 176, 166, 400, 240, true);
        check(!clippedFrame.left().visible() && !clippedFrame.right().visible(),
            "do not draw a frame over the content of a vertically clipped chest");
        var inventoryCard = ChestHaulLayout.inventoryCard(640, 400, 232, 117, 176, 166);
        check(inventoryCard.x() > 408 && inventoryCard.width() == ChestHaulLayout.INVENTORY_CARD_W,
                "inventory card docks beside the slots on a wide layout");
        var compactCard = ChestHaulLayout.inventoryCard(320, 240, 72, 37, 176, 166);
        check(compactCard.x() > 248 && compactCard.x() + compactCard.width() <= 317,
                "compact inventory card remains inside the viewport and off the slots");
        check(ChestHaulLayout.inventoryCard(400, 240, 176, 37, 176, 166) == null,
                "don't cover a docked recipe book when the remaining right margin is too narrow");
        var bottomCard = ChestHaulLayout.inventoryCard(250, 360, 37, 40, 176, 166);
        check(bottomCard.y() > 206, "narrow, tall inventory places the overlay below the slots");
        checkInventoryScan();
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
        check(!estimate.pricesMissing() && estimate.profitVsPlayerShops() == 2_805_000_000.0,
            "haul profit subtracts both the 15 GC potion and player-shop price");
        check(CurrentHaul.estimateSell(sell, new CurrentHaul.Value(7_000_000_000.0, 0, 0), config)
            .profitVsPlayerShops() == -945_000_000.0, "a better player offer shows a loss");
        check(CurrentHaul.estimateSell(sell, new CurrentHaul.Value(3_250_000_000.0, 1, 0), config)
            .pricesMissing(), "partial player offers cannot give a complete comparison");
        config.prices.setCashPerGc(80_000_000.0);
        config.setHaulSellBonus(CurrentHaul.SellBonus.BOOSTER, true);
        estimate = CurrentHaul.estimateSell(sell, players, config);
        check(estimate.percent() == 320, "the current sale and profit card match with the booster on");
        check(estimate.netBoostedGross() == 5_980_000_000.0, "net updates when the GC rate changes");
        var counted = new CurrentHaul.Contents(189674, 0, 0, 0, 0, 0, 1);
        var base = new CurrentHaul.Value(1_256_250_000, 0, 1);
        var shops = new CurrentHaul.Value(2_450_000_000.0, 0, 1);
        var partial = CurrentHaul.estimateSell(base, shops, config);
        check(base.partial() && shops.partial() && !partial.pricesMissing()
                && partial.profitDisplay(counted).equals(new CurrentHaul.Profit("~+370M IGM", 1))
                && counted.countLabel().equals("189674 fish · 1 box skipped"),
                "skipped shulkers still permit estimated profit on counted fish");
        check(CurrentHaul.estimateSell(base, new CurrentHaul.Value(2_820_000_000.0, 0, 1), config)
                .profitDisplay(counted).equals(new CurrentHaul.Profit("~0 IGM", 0)), "estimated break-even is priced");
        check(CurrentHaul.estimateSell(base, players, config).profitDisplay(counted)
                .equals(new CurrentHaul.Profit("~-430M IGM", -1)), "estimated loss keeps its sign");
        var missing = new CurrentHaul.Value(100, 1, 1);
        check(CurrentHaul.estimateSell(missing, shops, config).profitDisplay(counted).text().equals("Prices missing")
                && CurrentHaul.estimateSell(base, missing, config).profitDisplay(counted).text().equals("Prices missing"),
                "missing rates on either side prevent a misleading comparison");
        var onlyBoxes = new CurrentHaul.Contents(0, 0, 0, 0, 0, 0, 2);
        var unread = new CurrentHaul.Value(0, 0, 2);
        check(CurrentHaul.estimateSell(unread, unread, config).profitDisplay(onlyBoxes)
                .equals(new CurrentHaul.Profit("No visible fish", 0)), "never charge a booster for unreadable boxes alone");
        System.out.println("PASS: chest layout and boosted profit match the configured haul scenario");
    }

    private static void checkInventoryScan() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        PlayerWarpShopTrackerTest.bindFixtureComponents();
        var inventory = new Inventory(null, null);
        inventory.setItem(0, new ItemStack(Items.COD, 5));
        inventory.setItem(9, new ItemStack(Items.COOKED_SALMON, 6));
        inventory.setItem(10, new ItemStack(Items.DIAMOND, 42));
        var shulker = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace("yellow_shulker_box")));
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(
                new ItemStack(Items.PUFFERFISH, 8), new ItemStack(Items.TROPICAL_FISH, 9))));
        inventory.setItem(11, shulker);
        inventory.setItem(12, new ItemStack(Items.SHULKER_BOX));
        var offhand = new ItemStack(Items.COOKED_COD, 3);

        var carried = ChestHaul.scanInventory(inventory, offhand);
        check(carried.fish() == 31 && carried.cookedCod() == 3 && carried.cookedSalmon() == 6
                && carried.cod() == 5 && carried.pufferfish() == 8 && carried.tropicalFish() == 9
                && carried.unknownBoxes() == 1, "inventory scans hotbar, storage, offhand and readable shulkers exactly once");
        inventory.setItem(0, ItemStack.EMPTY);
        check(ChestHaul.scanInventory(inventory, offhand).fish() == 26, "a new preview sees inventory changes");
        var chest = ChestMenu.threeRows(1, inventory);
        chest.getSlot(0).set(new ItemStack(Items.SALMON, 4));
        var stored = ChestHaul.scan(chest);
        check(stored.fish() == 4 && stored.salmon() == 4 && stored.unknownBoxes() == 0,
                "a chest scan still ignores the player inventory");

        for (var menu : List.of(new HopperMenu(2, inventory), new DispenserMenu(3, inventory))) {
            int size = menu instanceof HopperMenu ? 5 : 9;
            menu.getSlot(0).set(new ItemStack(Items.COD, 5));
            menu.getSlot(1).set(new ItemStack(Items.SHULKER_BOX));
            menu.getSlot(size - 1).set(shulker.copy());
            check(ChestHaul.scan(menu).equals(new CurrentHaul.Contents(5, 0, 8, 9, 0, 0, 1)),
                    "scan includes the last storage slot and skips player fish and shulkers");
            menu.getSlot(size - 1).set(ItemStack.EMPTY);
            check(ChestHaul.scan(menu).fish() == 5, "a transferred shulker leaves the live preview");
        }
    }

    private static void check(boolean valid, String description) {
        if (!valid) throw new AssertionError(description);
    }
}
