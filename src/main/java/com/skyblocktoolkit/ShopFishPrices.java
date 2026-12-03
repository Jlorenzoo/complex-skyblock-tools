package com.skyblocktoolkit;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.regex.Pattern;

/** Per-fish prices from the Complex Gaming server shop. */
enum ShopFishPrices {
    COD("cod", 1600), SALMON("salmon", 4000), PUFFERFISH("pufferfish", 6000),
    TROPICAL_FISH("tropical fish", 8000), COOKED_COD("cooked cod", 3200), COOKED_SALMON("cooked salmon", 6000);

    final PriceSettings.Item item = PriceSettings.Item.valueOf(name());
    final String commandName;
    final double publishedBase;

    ShopFishPrices(String commandName, double publishedBase) {
        this.commandName = commandName;
        this.publishedBase = publishedBase;
    }

    static ShopFishPrices forItem(PriceSettings.Item item) {
        for (var fish : values()) if (fish.item == item) return fish;
        return null;
    }

    String command() { return "shop " + commandName; }

    private static final String AMOUNT = "([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]+)?)([kmb]?)";
    private static final String PRICE = "\\s*[:=]?\\s*\\$\\s*" + AMOUNT + "(?![\\d,.%])";
    private static final String SELL = "(?:sell(?:ing)? (?:price|value)|price to sell|sell(?: for)?)";
    private static final String UNIT = "(?:\\s*(?:(?:/\\s*|per )(fish|item|piece|stack)|each))?";
    private static final String PERCENT = "([+\\-−]\\d+(?:\\.\\d+)?)";
    private static final Pattern BASE = Pattern.compile("^(?:base|original|initial|default) " + SELL + PRICE + UNIT + "$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CURRENT = Pattern.compile("^(?:(?:current|dynamic) )?" + SELL + PRICE
            + UNIT + "(?:\\s*[\\[(]" + PERCENT + "%[\\])])?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHANGE = Pattern.compile("^(?:sell (?:multi(?:plier)?|price (?:change|modifier|adjustment))|(?:market|demand|price) (?:change|modifier|adjustment))\\s*:\\s*" + PERCENT + "%$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECORATION = Pattern.compile("^[^\\p{L}\\p{N}$]+|[\\s\\u200b]+$");

    record Quote(double base, double current, long observedAt) {
        JsonObject toJson() {
            var json = new JsonObject();
            json.addProperty("base", base);
            json.addProperty("current", current);
            json.addProperty("observedAt", observedAt);
            return json;
        }

        static Quote fromJson(JsonObject json) {
            try {
                double base = json.get("base").getAsDouble(), current = json.get("current").getAsDouble();
                long observedAt = json.get("observedAt").getAsLong();
                if (valid(base) && valid(current) && observedAt > 0) return new Quote(base, current, observedAt);
            } catch (RuntimeException ignored) {}
            return null;
        }
    }

    Quote quote(List<String> lore, long now) {
        double base = 0, current = 0, change = Double.NaN;
        for (String line : lore) {
            String text = DECORATION.matcher(line.replace('\u00a0',' ')).replaceAll("");
            var original = BASE.matcher(text);
            if (original.matches()) {
                double amount = amount(original.group(1), original.group(2), original.group(3));
                if (base > 0 && base != amount) return null;
                base = amount;
                continue;
            }
            var live = CURRENT.matcher(text);
            if (live.matches()) {
                double amount = amount(live.group(1), live.group(2), live.group(3));
                if (current > 0 && current != amount) return null;
                current = amount;
                if (live.group(4) != null) change = percent(live.group(4));
                continue;
            }
            var adjustment = CHANGE.matcher(text);
            if (adjustment.matches()) change = percent(adjustment.group(1));
        }
        if (base == 0 && current == 0) return null;
        if (base == 0 && change > -100 && Double.isFinite(change)) {
            double estimate = current / (1 + change / 100);
            // Rounded percentages can introduce a small error. Use the documented base when it agrees.
            if (Math.abs(estimate - publishedBase) <= publishedBase * .005) base = publishedBase;
            else if (valid(estimate)) base = Math.round(estimate * 100) / 100.0;
        }
        return new Quote(base, current, now);
    }

    private static double percent(String text) {
        return Double.parseDouble(text.replace('−','-'));
    }

    private static double amount(String digits, String suffix, String unit) {
        double value = com.fishingpings.FishingEarnings.price(digits.replace(",", "") + suffix);
        return valid(value) ? value / ("stack".equalsIgnoreCase(unit) ? PriceSettings.ItemUnit.STACK.count : 1) : 0;
    }

    private static boolean valid(double amount) {
        return amount >= 0 && Double.isFinite(amount) && amount <= 1e15;
    }
}
