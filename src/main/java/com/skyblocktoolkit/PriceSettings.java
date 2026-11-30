package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import java.util.EnumSet;

/** Display units for the saved prices. Earnings are always calculated in IGM. */
public final class PriceSettings {
    public enum Item { REALM_CROPS, GOLD_SHARD, VOTE_KEY, COD, SALMON, PUFFERFISH, TROPICAL_FISH }

    private final EnumSet<Item> gcPrices = EnumSet.noneOf(Item.class);
    private double cashPerGc = 80_000_000;
    private boolean perHundredThousand;

    public double cashPerGc() { return cashPerGc; }
    public int realmBatch() { return perHundredThousand ? 100_000 : 1_000_000; }
    boolean usesGc(Item item) { return gcPrices.contains(item); }
    void setCashPerGc(double cashPerGc) { this.cashPerGc = cashPerGc; }
    void toggleRealmBatch() { perHundredThousand = !perHundredThousand; }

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
    }

    JsonObject toJson() {
        var saved = new JsonObject();
        saved.addProperty("cashPerGc", cashPerGc);
        saved.addProperty("perHundredThousand", perHundredThousand);
        var currencies = new JsonObject();
        for (Item item : gcPrices) currencies.addProperty(item.name(), true);
        saved.add("gcPrices", currencies);
        return saved;
    }
}
