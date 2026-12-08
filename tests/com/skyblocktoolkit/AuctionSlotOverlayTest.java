package com.skyblocktoolkit;

import java.util.List;

public final class AuctionSlotOverlayTest {
    public static void main(String[] args) {
        testMenuTitleDetection();
        testMarketDeltaParsing();
        testPriceOutlineColors();
        testSeasonalTierParsing();
        System.out.println("AuctionSlotOverlayTest passed.");
    }

    private static void testMenuTitleDetection() {
        check(AuctionSlotOverlay.isAuctionOrBidWars("Auction House"), "Auction House title");
        check(AuctionSlotOverlay.isAuctionOrBidWars("Bid Wars"), "Bid Wars title");
        check(AuctionSlotOverlay.isAuctionOrBidWars("§6§lAuction House §7(Page 2)"), "Formatted AH title");
        check(AuctionSlotOverlay.isAuctionOrBidWars("Bid Wars - Active"), "Bid Wars sub-title");
        check(!AuctionSlotOverlay.isAuctionOrBidWars("Large Chest"), "Normal chest not AH/BW");
        check(!AuctionSlotOverlay.isAuctionOrBidWars("Fish Shop"), "Fish shop not AH/BW");
        check(!AuctionSlotOverlay.isAuctionOrBidWars(""), "Empty title not AH/BW");
    }

    private static void testMarketDeltaParsing() {
        checkEq(53, AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "Auction Details:",
                "◆ Poster: KovacsPrime",
                "◆ Price: $10M",
                "◆ Market: $6.54M/ea avg (7d, 23 sales) ▲ 53% above avg"
        )), "Above avg delta");

        checkEq(-28, AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "◆ Market: $6.54M/ea avg (7d, 23 sales) ▼ 28% below avg"
        )), "Below avg delta");

        checkEq(-15, AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "§7◆ Market: §f$2.1M/ea avg (7d, 10 sales) §a▼ 15% below avg"
        )), "Formatted below avg delta");

        checkEq(0, AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "◆ Market: $6.54M/ea avg (7d, 23 sales) 0% at avg"
        )), "Zero percent at avg");

        checkEq(0, AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "◆ Market: $6.54M/ea avg (7d, 23 sales) at avg"
        )), "Text at avg");

        check(AuctionSlotOverlay.parseMarketDeltaPercent(List.of(
                "◆ Efficiency X",
                "◆ Fortune VII"
        )) == null, "No market line returns null");
    }

    private static void testPriceOutlineColors() {
        // Default 20% neutral range
        checkEq(AuctionSlotOverlay.COLOR_ABOVE_AVG, AuctionSlotOverlay.priceOutlineColor(53, 20), "53% above -> red");
        checkEq(AuctionSlotOverlay.COLOR_ABOVE_AVG, AuctionSlotOverlay.priceOutlineColor(21, 20), "21% above -> red");
        checkEq(AuctionSlotOverlay.COLOR_NEAR_AVG,  AuctionSlotOverlay.priceOutlineColor(20, 20), "20% boundary -> yellow");
        checkEq(AuctionSlotOverlay.COLOR_NEAR_AVG,  AuctionSlotOverlay.priceOutlineColor(0, 20),  "0% -> yellow");
        checkEq(AuctionSlotOverlay.COLOR_NEAR_AVG,  AuctionSlotOverlay.priceOutlineColor(-20, 20), "-20% boundary -> yellow");
        checkEq(AuctionSlotOverlay.COLOR_BELOW_AVG, AuctionSlotOverlay.priceOutlineColor(-21, 20), "-21% below -> green");
        checkEq(AuctionSlotOverlay.COLOR_BELOW_AVG, AuctionSlotOverlay.priceOutlineColor(-45, 20), "-45% below -> green");

        // Custom 10% neutral range
        checkEq(AuctionSlotOverlay.COLOR_ABOVE_AVG, AuctionSlotOverlay.priceOutlineColor(12, 10), "12% above with 10% range -> red");
        checkEq(AuctionSlotOverlay.COLOR_NEAR_AVG,  AuctionSlotOverlay.priceOutlineColor(10, 10), "10% with 10% range -> yellow");
        checkEq(AuctionSlotOverlay.COLOR_BELOW_AVG, AuctionSlotOverlay.priceOutlineColor(-11, 10), "-11% with 10% range -> green");

        // Behind-item rounded glow fill colors + translucent rim checks.
        checkEq(AuctionSlotOverlay.FILL_ABOVE_AVG, AuctionSlotOverlay.priceFillColor(53, 20), "53% above -> red fill");
        checkEq(AuctionSlotOverlay.FILL_NEAR_AVG,  AuctionSlotOverlay.priceFillColor(0, 20),  "0% -> amber fill");
        checkEq(AuctionSlotOverlay.FILL_NEAR_AVG,  AuctionSlotOverlay.priceFillColor(20, 20), "20% boundary -> amber fill");
        checkEq(AuctionSlotOverlay.FILL_NEAR_AVG,  AuctionSlotOverlay.priceFillColor(-20, 20), "-20% boundary -> amber fill");
        checkEq(AuctionSlotOverlay.FILL_BELOW_AVG, AuctionSlotOverlay.priceFillColor(-21, 20), "-21% below -> green fill");
        check(((AuctionSlotOverlay.FILL_NEAR_AVG >>> 24) & 0xFF) < ((AuctionSlotOverlay.FILL_BELOW_AVG >>> 24) & 0xFF),
                "Neutral fill quieter than deal fill");
        for (int c : new int[]{AuctionSlotOverlay.FILL_BELOW_AVG, AuctionSlotOverlay.FILL_NEAR_AVG, AuctionSlotOverlay.FILL_ABOVE_AVG}) {
            int alpha = (c >>> 24) & 0xFF;
            check(alpha > 0 && alpha < 0x80, "Fill glow stays translucent: " + Integer.toHexString(alpha));
        }
    }

    private static void testSeasonalTierParsing() {
        // Bone Shovel from user screenshot
        checkEq("II", AuctionSlotOverlay.parseSeasonalTier("🦴 Bone Shovel 🦴", List.of(
                "🦴 Buried Remains II",
                "◆ Efficiency X",
                "◆ Fortune VII",
                "◆ Mending I",
                "◆ Unbreaking V",
                "🦴 Bone Crate Exclusive 🦴",
                "",
                "Auction Details:",
                "◆ Category: Seasonal Sets"
        )), "Bone Shovel tier II");

        // Bone Chestplate from user screenshot (set bonus + piece ability)
        checkEq("II", AuctionSlotOverlay.parseSeasonalTier("🦴 Bone Chestplate 🦴", List.of(
                "🦴 Bone Armor II",
                "🦴 Dry Bones I",
                "◆ Blast Protection VII",
                "◆ Fire Protection VII",
                "◆ Mending I",
                "◆ Protection VII",
                "◆ Unbreaking X",
                "🦴 Bone Crate Exclusive 🦴"
        )), "Bone Chestplate set bonus tier II");

        // Regular non-seasonal enchanted tool should return null
        check(AuctionSlotOverlay.parseSeasonalTier("Diamond Pickaxe", List.of(
                "◆ Efficiency V",
                "◆ Unbreaking III",
                "◆ Mending I"
        )) == null, "Regular pickaxe returns null");

        // Non-seasonal AH item with Market line should return null
        check(AuctionSlotOverlay.parseSeasonalTier("Enchanted Book", List.of(
                "Efficiency X",
                "Auction Details:",
                "◆ Market: $1M/ea avg (7d, 5 sales) ▲ 10% above avg"
        )) == null, "Non-seasonal AH item returns null");

        // Roman numeral to compact Arabic tier number mapping
        checkEq("1", AuctionSlotOverlay.formatTierNumber("I"), "Roman I -> 1");
        checkEq("2", AuctionSlotOverlay.formatTierNumber("II"), "Roman II -> 2");
        checkEq("3", AuctionSlotOverlay.formatTierNumber("III"), "Roman III -> 3");
        checkEq("4", AuctionSlotOverlay.formatTierNumber("IV"), "Roman IV -> 4");
        checkEq("5", AuctionSlotOverlay.formatTierNumber("V"), "Roman V -> 5");
        checkEq("10", AuctionSlotOverlay.formatTierNumber("X"), "Roman X -> 10");
        check(AuctionSlotOverlay.formatTierNumber(null) == null, "Null tier -> null");
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Failed: " + msg);
    }

    private static void checkEq(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Failed " + msg + ": expected=" + expected + " actual=" + actual);
        }
    }
}
