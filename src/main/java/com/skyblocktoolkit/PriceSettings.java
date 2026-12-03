package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.EnumSet;

/** Display units for the saved prices. Earnings are always calculated in IGM. */
public final class PriceSettings {
    public enum Item { REALM_CROPS, GOLD_SHARD, VOTE_KEY, COD, SALMON, PUFFERFISH, TROPICAL_FISH, COOKED_COD, COOKED_SALMON }

    enum ItemUnit {
        PIECE(1, "Piece"),
        STACK(64, "Stack"),
        SHULKER(27 * 64, "Shulker");

        final int count;
        final String label;

        ItemUnit(int count, String label) {
            this.count = count;
            this.label = label;
        }

        ItemUnit next() {
            return switch (this) {
                case PIECE -> STACK;
                case STACK -> SHULKER;
                case SHULKER -> PIECE;
            };
        }
    }

    private final EnumSet<Item> gcPrices = EnumSet.noneOf(Item.class);
    private final EnumMap<Item, ItemUnit> itemUnits = new EnumMap<>(Item.class);
    private double cashPerGc = 80_000_000;
    private boolean perHundredThousand;

    public double cashPerGc() { return cashPerGc; }
    public int realmBatch() { return perHundredThousand ? 100_000 : 1_000_000; }
    public int batchSize(Item item) { return item == Item.REALM_CROPS ? realmBatch() : itemUnit(item).count; }
    ItemUnit itemUnit(Item item) { return itemUnits.getOrDefault(item, ItemUnit.PIECE); }
    boolean usesGc(Item item) { return gcPrices.contains(item); }
    boolean restoreUnits(Item item, int batch, boolean gc) {
        if (item == Item.REALM_CROPS) {
            if (batch != 100_000 && batch != 1_000_000) return false;
            perHundredThousand = batch == 100_000;
        } else {
            ItemUnit unit = switch (batch) {
                case 1 -> ItemUnit.PIECE;
                case 64 -> ItemUnit.STACK;
                case 1728 -> ItemUnit.SHULKER;
                default -> null;
            };
            if (unit == null) return false;
            itemUnits.put(item, unit);
        }
        if (gc) gcPrices.add(item);
        else gcPrices.remove(item);
        return true;
    }
    void setCashPerGc(double cashPerGc) { this.cashPerGc = cashPerGc; }
    void cycleBatch(Item item) {
        if (item == Item.REALM_CROPS) perHundredThousand = !perHundredThousand;
        else itemUnits.put(item, itemUnit(item).next());
    }

    public double inIgm(Item item, double amount) {
        return usesGc(item) ? amount * cashPerGc : amount;
    }

    double switchCurrency(Item item, double amount) {
        boolean gc = usesGc(item);
        double converted = gc ? amount * cashPerGc : amount / cashPerGc;
        if (!Double.isFinite(converted) || (amount > 0 && converted == 0)) return amount;
        if (gc) gcPrices.remove(item);
        else gcPrices.add(item);
        return converted;
    }

    void load(JsonObject settings) {
        if (!(settings.get("priceSettings") instanceof JsonObject saved)) return;
        if (saved.has("cashPerGc") && saved.get("cashPerGc").isJsonPrimitive()) {
            try {
                double rate = saved.get("cashPerGc").getAsDouble();
                if (Double.isFinite(rate) && rate > 0 && rate <= 1e12) cashPerGc = rate;
            } catch (NumberFormatException ignored) {}
        }
        perHundredThousand = saved.has("perHundredThousand")
                && saved.get("perHundredThousand").isJsonPrimitive()
                && saved.get("perHundredThousand").getAsBoolean();
        if (saved.get("gcPrices") instanceof JsonObject currencies) {
            for (Item item : Item.values()) {
                var enabled = currencies.get(item.name());
                if (enabled != null && enabled.isJsonPrimitive() && enabled.getAsBoolean()) gcPrices.add(item);
            }
        }
        if (saved.get("itemUnits") instanceof JsonObject units) {
            for (Item item : Item.values()) {
                if (item == Item.REALM_CROPS) continue;
                var unit = units.get(item.name());
                if (unit == null || !unit.isJsonPrimitive()) continue;
                try {
                    itemUnits.put(item, ItemUnit.valueOf(unit.getAsString()));
                } catch (IllegalArgumentException ignored) {}
            }
        }
    }

    JsonObject toJson() {
        var saved = new JsonObject();
        saved.addProperty("cashPerGc", cashPerGc);
        saved.addProperty("perHundredThousand", perHundredThousand);
        var currencies = new JsonObject();
        for (Item item : gcPrices) currencies.addProperty(item.name(), true);
        saved.add("gcPrices", currencies);
        var units = new JsonObject();
        itemUnits.forEach((item, unit) -> units.addProperty(item.name(), unit.name()));
        saved.add("itemUnits", units);
        return saved;
    }
}
