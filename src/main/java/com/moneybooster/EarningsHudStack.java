package com.moneybooster;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/** Pure layout logic for the unified Earnings HUD stack (money, XP/h, harvest/h). */
public final class EarningsHudStack {
    public enum Row {
        MONEY("Money / hour"),
        XP("XP / hour"),
        HARVEST("Harvest / hour");

        public final String label;

        Row(String label) {
            this.label = label;
        }
    }

    public static final int ROW_HEIGHT = 11;
    public static final int ROW_STEP = 16;
    public static final List<Row> DEFAULT_ORDER = List.of(Row.MONEY, Row.XP, Row.HARVEST);

    private EarningsHudStack() {}

    public static List<Row> normalizeOrder(List<Row> raw) {
        List<Row> result = new ArrayList<>(Row.values().length);
        EnumSet<Row> seen = EnumSet.noneOf(Row.class);
        if (raw != null) {
            for (Row row : raw) {
                if (row != null && seen.add(row)) {
                    result.add(row);
                }
            }
        }
        for (Row fallback : DEFAULT_ORDER) {
            if (seen.add(fallback)) {
                result.add(fallback);
            }
        }
        return List.copyOf(result);
    }

    public static List<Row> parseOrder(Iterable<String> names) {
        if (names == null) return DEFAULT_ORDER;
        List<Row> parsed = new ArrayList<>(Row.values().length);
        for (String name : names) {
            if (name == null) continue;
            try {
                parsed.add(Row.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {}
        }
        return normalizeOrder(parsed);
    }

    public static List<Row> move(List<Row> order, Row row, int delta) {
        List<Row> list = new ArrayList<>(normalizeOrder(order));
        int index = list.indexOf(row);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= list.size() || target == index) {
            return List.copyOf(list);
        }
        list.set(index, list.get(target));
        list.set(target, row);
        return List.copyOf(list);
    }

    public static List<Row> activeRows(List<Row> order, boolean showMoney, boolean showXp, boolean showHarvest) {
        List<Row> normalized = normalizeOrder(order);
        List<Row> active = new ArrayList<>(normalized.size());
        for (Row row : normalized) {
            boolean visible = switch (row) {
                case MONEY -> showMoney;
                case XP -> showXp;
                case HARVEST -> showHarvest;
            };
            if (visible) active.add(row);
        }
        return List.copyOf(active);
    }

    public static int stackHeight(int rowCount) {
        return rowCount <= 0 ? 0 : (rowCount - 1) * ROW_STEP + ROW_HEIGHT;
    }

    public static int anchorY(int configuredY, int screenHeight, int rowCount) {
        int height = Math.max(ROW_HEIGHT, stackHeight(rowCount));
        return Math.clamp(configuredY, 2, Math.max(2, screenHeight - height - 2));
    }

    public static int rowX(int configuredX, int screenWidth, int rowWidth) {
        return Math.clamp(configuredX, 2, Math.max(2, screenWidth - rowWidth - 2));
    }

    public static int rowY(int topY, int visibleIndex) {
        return topY + Math.max(0, visibleIndex) * ROW_STEP;
    }
}
