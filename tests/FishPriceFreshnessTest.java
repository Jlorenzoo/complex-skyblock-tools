package com.skyblocktoolkit;

import java.time.Instant;
import java.time.ZoneId;

public final class FishPriceFreshnessTest {
    public static void main(String[] args) {
        long now = time("2026-12-10T09:00:00Z");
        var zone = ZoneId.of("Europe/Amsterdam");
        check(FishPriceFreshness.checked(0, now, zone).equals("not checked"));
        check(FishPriceFreshness.checked(time("2026-12-10T08:13:00Z"), now, zone).equals("09:13"));
        check(FishPriceFreshness.checked(time("2026-12-09T08:13:00Z"), now, zone).equals("9 Dec 09:13"));
        check(FishPriceFreshness.checked(time("2025-12-09T08:13:00Z"), now, zone).equals("9 Dec 25 09:13"));
        check(FishPriceFreshness.gcLabel(80_250_000).equals("1 GC = 80.25M IGM"));
        check(FishPriceFreshness.gcLabel(0).isEmpty());

        var cfg = ToolkitConfig.get();
        var cod = ShopFishPrices.COD;
        long older = now - 60_000;
        cfg.applyShopQuote(cod, new ShopFishPrices.Quote(1600, 1700, older));
        check(cfg.lastFishShopCheck() == older);
        check(!cfg.observeShopFish(cod, new ShopFishPrices.Quote(1600, 1700, now)));
        check(cfg.recordFishShopCheck(now) && cfg.lastFishShopCheck() == now);
        check(!cfg.recordFishShopCheck(older) && cfg.lastFishShopCheck() == now);
        System.out.println("PASS: local price-check times, untouched rates, and GC label");
    }

    private static long time(String s) { return Instant.parse(s).toEpochMilli(); }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
