package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Combines the latest two trade units for each merchant, warp, fish variant and direction. */
final class MarketOfferBook {
    private static final int SHULKER = PriceSettings.ItemUnit.SHULKER.count;

    record Quote(PwarpObservations.Seen location, PwarpObservations.Seen fish, PwarpObservations.Seen shulker) {
        PwarpObservations.Seen strongest() {
            if (fish == null) return shulker;
            return shulker == null || equivalent(fish) >= equivalent(shulker) ? fish : shulker;
        }

        double equivalent() { return equivalent(strongest()); }

        private static double equivalent(PwarpObservations.Seen row) {
            return row.priceEach() * SHULKER / row.fishPerUnit();
        }

        boolean matches(PlayerWarpOffers.Offer manual) {
            return location.side().equals("BUY") && location.owner().equalsIgnoreCase(manual.buyer())
                && (normalize(location.warp()).equals(normalize(manual.warp()))
                    || !location.warpCommand().isBlank() && normalize(location.warpCommand()).equals(normalize(manual.warp())));
        }
    }

    private record IslandShop(String island, String owner) {
        IslandShop(PwarpObservations.Seen row) { this(normalize(row.island()), normalize(row.owner())); }
    }

    private record Trade(String owner, String species, String side, String unit, int quantity, int fishPerUnit, double price) {
        Trade(PwarpObservations.Seen row) {
            this(normalize(row.owner()), row.species(), row.side(), row.unit(), row.quantity(), row.fishPerUnit(), row.priceEach());
        }
    }

    private record Key(IslandShop shop, String warp, String species, String side) {}
    private record BuyerKey(IslandShop shop, String warp, int fishTab) {}

    private MarketOfferBook() {}

    static int fishTab(String species) {
        return switch (species) {
            case "cod", "cooked_cod" -> 0;
            case "salmon", "cooked_salmon" -> 1;
            case "pufferfish" -> 2;
            default -> 3;
        };
    }

    static List<List<Quote>> buyerShops(List<PwarpObservations.Seen> observations) {
        var shops = new LinkedHashMap<BuyerKey, List<Quote>>();
        for (var quote : latest(observations)) {
            var row = quote.location();
            if (!row.side().equals("BUY")) continue;
            var key = new BuyerKey(new IslandShop(row), normalize(row.warp()), fishTab(row.species()));
            shops.computeIfAbsent(key, k -> new ArrayList<>()).add(quote);
        }
        return shops.values().stream().map(List::copyOf).toList();
    }

    static List<Quote> latest(List<PwarpObservations.Seen> observations) {
        Set<Trade> knownTrades = observations.stream().filter(MarketOfferBook::hasIsland)
            .map(Trade::new).collect(Collectors.toSet());
        Map<IslandShop, Set<String>> namedWarps = observations.stream()
            .filter(row -> hasIsland(row) && !isShopTitle(row))
            .collect(Collectors.groupingBy(IslandShop::new, Collectors.mapping(row -> normalize(row.warp()), Collectors.toSet())));
        var grouped = new LinkedHashMap<Key, List<PwarpObservations.Seen>>();
        for (var row : observations) {
            if (!hasIsland(row) && knownTrades.contains(new Trade(row))) continue;
            var shop = new IslandShop(row);
            var alternatives = namedWarps.getOrDefault(shop, Set.of());
            String warp = isShopTitle(row) && alternatives.size() == 1 ? alternatives.iterator().next() : normalize(row.warp());
            grouped.computeIfAbsent(new Key(shop, warp, row.species(), row.side()), key -> new ArrayList<>()).add(row);
        }
        var result = new ArrayList<Quote>();
        for (var rows : grouped.values()) {
            PwarpObservations.Seen location = rows.getFirst(), fish = null, shulker = null;
            for (var row : rows) {
                if (location.warpCommand().isBlank() && (!row.warpCommand().isBlank() || isShopTitle(location) && !isShopTitle(row)))
                    location = row;
                if (row.unit().equals("SHULKER")) {
                    if (shulker == null || row.observedAt() > shulker.observedAt()) shulker = row;
                } else if (fish == null || row.observedAt() > fish.observedAt()) fish = row;
            }
            result.add(new Quote(location, fish, shulker));
        }
        return List.copyOf(result);
    }

    private static boolean hasIsland(PwarpObservations.Seen row) {
        return !row.island().equals(PlayerWarpShopTracker.UNKNOWN_LOCATION);
    }

    private static boolean isShopTitle(PwarpObservations.Seen row) {
        return row.warp().equalsIgnoreCase(PlayerWarpShopTracker.shopName(row.owner()));
    }

    private static String normalize(String text) {
        return text.strip().toLowerCase(Locale.ROOT).replaceFirst("^/pw +", "").replaceAll(" +", " ");
    }
}
