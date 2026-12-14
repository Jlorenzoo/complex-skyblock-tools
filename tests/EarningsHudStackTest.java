import com.moneybooster.EarningsHudStack;
import com.moneybooster.EarningsHudStack.Row;
import java.util.List;

public final class EarningsHudStackTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(EarningsHudStack.normalizeOrder(null).equals(List.of(Row.MONEY, Row.XP, Row.HARVEST)),
                "Null order falls back to default");
        check(EarningsHudStack.normalizeOrder(List.of(Row.HARVEST, Row.HARVEST)).equals(List.of(Row.HARVEST, Row.MONEY, Row.XP)),
                "Duplicate and missing rows are normalized cleanly");
        check(EarningsHudStack.parseOrder(List.of("harvest", "unknown", "money")).equals(List.of(Row.HARVEST, Row.MONEY, Row.XP)),
                "String order parses case-insensitively and ignores unknown entries");

        var movedUp = EarningsHudStack.move(EarningsHudStack.DEFAULT_ORDER, Row.HARVEST, -1);
        check(movedUp.equals(List.of(Row.MONEY, Row.HARVEST, Row.XP)), "Moving HARVEST up swaps with XP");
        var movedTop = EarningsHudStack.move(movedUp, Row.MONEY, -1);
        check(movedTop.equals(movedUp), "Moving top row up is a no-op");
        var movedDown = EarningsHudStack.move(movedUp, Row.MONEY, 1);
        check(movedDown.equals(List.of(Row.HARVEST, Row.MONEY, Row.XP)), "Moving MONEY down swaps with HARVEST");

        // Active rows pack tightly without gaps in the configured order.
        var activeFarming = movedDown.stream().filter(row -> EarningsHudStack.visible(row, true, false, true)).toList();
        check(activeFarming.equals(List.of(Row.HARVEST, Row.MONEY)),
                "Only active rows appear in configured order without gaps");
        var activeFishing = movedDown.stream().filter(row -> EarningsHudStack.visible(row, true, true, false)).toList();
        check(activeFishing.equals(List.of(Row.MONEY, Row.XP)),
                "Fishing + XP stacks directly under each other when Harvest is inactive");
        check(movedDown.stream().filter(row -> EarningsHudStack.visible(row, false, false, false)).toList().isEmpty(),
                "No active rows returns empty stack");

        // Geometry & bottom clamping.
        check(EarningsHudStack.stackHeight(0) == 0, "Empty stack height is 0");
        check(EarningsHudStack.stackHeight(1) == 11, "Single row height is 11");
        check(EarningsHudStack.stackHeight(2) == 27, "Two rows height is 27");
        check(EarningsHudStack.stackHeight(3) == 43, "Three rows height is 43");
        check(EarningsHudStack.anchorY(180, 200, 3) == 155,
                "Stack near bottom clamps so all 3 rows remain on screen");
        check(EarningsHudStack.rowY(42, 0) == 42 && EarningsHudStack.rowY(42, 1) == 58,
                "Consecutive active rows stack 16px apart");
        check(EarningsHudStack.rowX(300, 320, 80) == 238,
                "Row X clamps against right edge of screen");

        System.out.println("EarningsHudStackTest passed");
    }
}
