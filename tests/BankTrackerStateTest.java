package com.skyblocktoolkit;

public final class BankTrackerStateTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var state = new BankTrackerState();
        check(state.accept("[Jlo #3] ◆ [Pharaoh➕] JLorenzoo has deposited 266 gold shards  to the bank.", 1_000), "deposit accepted");
        var b3 = state.bank("Jlo #3");
        check(b3 != null && b3.balance() == 266, "deposit balance 266");
        check(b3.capacity() == BankTrackerState.DEFAULT_CAPACITY, "default capacity");
        check(b3.depositedTotal() == 266, "deposit total");

        check(state.accept("[Jlo #2] ◆ Jlo #2 ◆ [Common] [Lvl. 9] ￼ Tropical Fish Fisher Minion at  41, 136, -37 (Overworld) has withdrawn 24 shards. (Action Refill)  (2,061/2,500 Shards)", 2_000), "withdraw accepted");
        var b2 = state.bank("Jlo #2");
        check(b2 != null && b2.balance() == 2061, "absolute balance overrides delta");
        check(b2.capacity() == 2500, "absolute capacity");
        check(b2.withdrawnTotal() == 24, "withdraw total");

        check(state.accept("[Jlo #4] ◆ Jlo #4 ◆ [Uncommon] [Lvl. 8] ￼ Pufferfish Fisher Minion at  10, 118, -3 (Overworld) has withdrawn 21 shards. (Action Refill)  (2,479/2,500 Shards)", 3_000), "second withdraw");
        var b4 = state.bank("Jlo #4");
        check(b4 != null && b4.balance() == 2479, "second absolute balance");

        // Subsequent deposit adds on top of known balance.
        check(state.accept("[Jlo #2] JLorenzoo has deposited 500 gold shards to the bank.", 4_000), "deposit adds");
        check(state.bank("Jlo #2").balance() == 2500, "balance clamps at capacity");

        // Withdraw without absolute suffix subtracts.
        check(state.accept("[Jlo #3] Some Minion has withdrawn 66 shards.", 5_000), "delta withdraw");
        check(state.bank("Jlo #3").balance() == 200, "delta math");

        // Unrelated chat is ignored.
        check(!state.accept("◆ Holy Cultivation XV ┃ ✔ You found 1x  Gold Shard !", 6_000), "cultivation ignored");
        check(!state.accept("Just chatter", 6_000), "noise ignored");
        check(state.size() == 3, "3 islands tracked");
        check(BankTrackerState.parseIsland("[Jlo #3] ◆ x").equals("Jlo #3"), "island parse");
        check(BankTrackerState.parseIsland("no bracket").isEmpty(), "no island");

        // Threshold visibility.
        var below = state.visible(java.util.List.of("Jlo #2", "Jlo #3", "Jlo #4"), true, 500);
        check(below.size() == 1 && below.getFirst().island().equals("Jlo #3"), "only below threshold");
        check(state.isLow(state.bank("Jlo #3"), 500), "low flag");
        check(!state.isLow(state.bank("Jlo #2"), 500), "not low flag");
        var all = state.visible(java.util.List.of("Jlo #2", "Jlo #3", "Jlo #4", "Missing"), false, 500);
        check(all.size() == 3, "all visible when filter off");

        long revBefore = state.revision();
        check(state.removeBank("Jlo #4"), "removeBank removes existing island");
        check(!state.removeBank("Jlo #4"), "removeBank returns false when absent");
        check(state.revision() == revBefore + 1, "revision increments on removeBank");
        check(state.size() == 2, "2 islands remain after removal");
        state.setBank("Jlo #5", 1000, 2500, 7_000);
        check(state.revision() == revBefore + 2, "revision increments on setBank");
        state.clear();
        check(state.revision() == revBefore + 3 && state.size() == 0, "revision increments on clear");

        System.out.println("PASS: bank island parsing, deposits, minion withdrawals, removal, revision and threshold filter");
    }
}
