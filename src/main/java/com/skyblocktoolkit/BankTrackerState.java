package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure per-island gold-shard bank state parsed from server chat.
 *
 * Examples handled:
 * - "[Jlo #3] JLorenzoo has deposited 266 gold shards to the bank."
 * - "[Jlo #2] ... Fisher Minion ... has withdrawn 24 shards. (Action Refill) (2,061/2,500 Shards)"
 */
public final class BankTrackerState {
    public static final int DEFAULT_CAPACITY = 2500;
    public static final int DEFAULT_THRESHOLD = 500;

    private static final Pattern SECTION_CODES = Pattern.compile("§.");
    private static final Pattern PUA_GLYPHS = Pattern.compile("[\\uE000-\\uF8FF]");
    private static final Pattern LEADING_ISLAND = Pattern.compile("^\\s*\\[([^\\]]+)\\]");
    private static final Pattern DEPOSIT = Pattern.compile(
        "(?i)has deposited\\s+([0-9,]+)\\s+(?:gold\\s+)?shards?\\s+to the bank");
    private static final Pattern WITHDRAW = Pattern.compile(
        "(?i)has withdrawn\\s+([0-9,]+)\\s+(?:gold\\s+)?shards?");
    private static final Pattern BALANCE = Pattern.compile(
        "(?i)\\(\\s*([0-9,]+)\\s*/\\s*([0-9,]+)\\s*(?:gold\\s+)?shards?\\s*\\)");

    /** Immutable snapshot of one island's bank. */
    public record Bank(String island, int balance, int capacity, long updatedAt,
                       int depositedTotal, int withdrawnTotal) {}

    private final Map<String, Bank> banks = new LinkedHashMap<>();
    private long revision;

    public long revision() {
        return revision;
    }

    public static String clean(String raw) {
        if (raw == null) return "";
        String s = SECTION_CODES.matcher(raw).replaceAll("");
        s = PUA_GLYPHS.matcher(s).replaceAll("");
        return s.replaceAll("\\s+", " ").strip();
    }

    /** First [...] segment is the island name in bank chat. */
    public static String parseIsland(String rawText) {
        String cleaned = clean(rawText);
        Matcher m = LEADING_ISLAND.matcher(cleaned);
        if (!m.find()) return "";
        String island = m.group(1).replaceAll("\\s+", " ").strip();
        if (island.isEmpty() || island.length() > 48) return "";
        String lower = island.toLowerCase(Locale.ROOT);
        // Guard against rarity/level brackets ever becoming the leading segment.
        if (lower.equals("common") || lower.equals("uncommon") || lower.equals("rare")
                || lower.equals("epic") || lower.equals("legendary") || lower.equals("mythical")
                || lower.startsWith("lvl") || lower.startsWith("level")) return "";
        return island;
    }

    private static int parseAmount(String s) {
        try {
            return Integer.parseInt(s.replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Applies one chat line. Returns true when a tracked bank changed.
     * A "(X/Y Shards)" suffix is authoritative and overrides delta math.
     */
    public boolean accept(String rawText, long now) {
        if (rawText == null || rawText.isBlank()) return false;
        String cleaned = clean(rawText);
        String island = parseIsland(cleaned);
        if (island.isEmpty()) return false;
        boolean isDeposit = DEPOSIT.matcher(cleaned).find();
        Matcher withdraw = WITHDRAW.matcher(cleaned);
        boolean isWithdraw = withdraw.find();
        if (!isDeposit && !isWithdraw) return false;

        Matcher balance = BALANCE.matcher(cleaned);
        Integer abs = null, cap = null;
        if (balance.find()) {
            abs = parseAmount(balance.group(1));
            cap = parseAmount(balance.group(2));
            if (abs != null && abs < 0) abs = null;
            if (cap != null && cap < 0) cap = null;
        }

        Bank prev = banks.get(island);
        int prevBalance = prev == null ? 0 : prev.balance();
        int prevCap = prev == null ? DEFAULT_CAPACITY : Math.max(1, prev.capacity());
        int newCap = cap == null ? prevCap : Math.max(1, cap);
        int newBalance;
        int depTotal = prev == null ? 0 : prev.depositedTotal();
        int wdTotal = prev == null ? 0 : prev.withdrawnTotal();

        if (isDeposit) {
            Matcher dm = DEPOSIT.matcher(cleaned);
            int amount = -1;
            if (dm.find()) amount = parseAmount(dm.group(1));
            if (amount < 0) return false;
            depTotal += amount;
            newBalance = abs != null ? abs : clampBalance(prevBalance + amount, newCap);
        } else {
            Matcher wm = WITHDRAW.matcher(cleaned);
            int amount = 0;
            if (wm.find()) amount = parseAmount(wm.group(1));
            if (amount < 0) return false;
            wdTotal += amount;
            newBalance = abs != null ? abs : clampBalance(prevBalance - amount, newCap);
        }
        banks.put(island, new Bank(island, newBalance, newCap, now, depTotal, wdTotal));
        revision++;
        return true;
    }

    private static int clampBalance(int value, int capacity) {
        return Math.clamp(value, 0, capacity);
    }

    public Bank bank(String island) {
        return island == null ? null : banks.get(island);
    }

    /** All tracked islands, alphabetically (case-insensitive). */
    public List<Bank> banks() {
        List<Bank> list = new ArrayList<>(banks.values());
        list.sort(Comparator.comparing(Bank::island, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(list);
    }

    /** Banks shown for a group under the threshold filter. */
    public List<Bank> visible(List<String> islandNames, boolean onlyBelow, int threshold) {
        List<Bank> out = new ArrayList<>();
        if (islandNames == null) return out;
        for (String name : islandNames) {
            Bank b = banks.get(name);
            if (b == null) continue;
            if (onlyBelow && b.balance() >= threshold) continue;
            out.add(b);
        }
        out.sort(Comparator.comparing(Bank::island, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    public boolean isLow(Bank bank, int threshold) {
        return bank != null && bank.balance() < threshold;
    }

    public void setBank(String island, int balance, int capacity, long now) {
        if (island == null || island.isBlank()) return;
        Bank prev = banks.get(island);
        int cap = capacity > 0 ? capacity : DEFAULT_CAPACITY;
        banks.put(island, new Bank(island, clampBalance(balance, cap), cap, now,
                prev == null ? 0 : prev.depositedTotal(), prev == null ? 0 : prev.withdrawnTotal()));
        revision++;
    }

    public boolean removeBank(String island) {
        if (island == null || banks.remove(island) == null) return false;
        revision++;
        return true;
    }

    public void clear() {
        banks.clear();
        revision++;
    }

    public int size() {
        return banks.size();
    }
}
