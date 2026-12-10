package com.skyblocktoolkit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class FishPriceFreshness {
    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter OLDER = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ROOT);
    private static final DateTimeFormatter PRIOR_YEAR = DateTimeFormatter.ofPattern("d MMM yy HH:mm", Locale.ROOT);

    private FishPriceFreshness() {}

    static String checked(long millis, long now) { return checked(millis, now, ZoneId.systemDefault()); }

    static String checked(long millis, long now, ZoneId zone) {
        if (millis <= 0) return "not checked";
        var check = Instant.ofEpochMilli(millis).atZone(zone);
        var current = Instant.ofEpochMilli(now).atZone(zone);
        var formatter = check.toLocalDate().equals(current.toLocalDate()) ? TODAY
                : check.getYear() == current.getYear() ? OLDER : PRIOR_YEAR;
        return formatter.format(check);
    }

    static String gcLabel(double cashPerGc) {
        if (!Double.isFinite(cashPerGc) || cashPerGc <= 0) return "";
        return "1 GC = " + CompactMoney.display(cashPerGc) + " IGM";
    }
}
