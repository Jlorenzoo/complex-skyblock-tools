package com.skyblocktoolkit;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure state machine for the Chef Timer feature.
 * Detects Chef minion menus (any rarity/level), Chef Kitchen menus, and
 * server ingredient deposit confirmations (e.g. "✔ Deposited 10 ingredients.")
 * to automatically run a user-configurable countdown and completion alert.
 */
public final class ChefTimerState {
    public static final int MIN_DURATION_SECONDS = 1;
    public static final int MAX_DURATION_SECONDS = 86_400; // 24 hours
    public static final int DEFAULT_DURATION_SECONDS = 15 * 60; // 15 minutes
    public static final long READY_DISPLAY_MS = 60_000L;
    public static final long RECENT_MENU_WINDOW_MS = 15_000L;
    public static final long DEPOSIT_DEDUP_WINDOW_MS = 500L;

    // Matches "[Mythical] [Lvl. 9] Chef", "[Common] [Lvl. 1] Chef", "[Lvl. 5] Chef", etc.
    private static final Pattern CHEF_ROOT_MENU = Pattern.compile(
            "(?i)^(?:\\[[^\\]]+\\]\\s+)+Chef$");
    // Matches "Chef Kitchen" or "Chef's Kitchen" with optional surrounding symbols.
    private static final Pattern CHEF_KITCHEN_MENU = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}]*Chef(?:'s)?\\s+Kitchen[^\\p{L}\\p{N}]*$");
    // Matches system deposit messages such as "✔ Deposited 10 ingredients." while rejecting player chat.
    private static final Pattern DEPOSIT_CHAT = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}\\[\\(<:]*(?:Chef\\s*[┃│|»›]\\s*)?[✔✓]?\\s*Deposited\\s+([\\d,]+)\\s+ingredients?[.!]?$");
    private static final Pattern COLON_DURATION = Pattern.compile(
            "^(\\d+):(\\d{1,2})(?::(\\d{1,2}))?$");
    private static final Pattern UNIT_TOKEN = Pattern.compile(
            "(?i)(\\d+)\\s*(h|hr|hrs|hour|hours|m|min|mins|minute|minutes|s|sec|secs|second|seconds)");

    private long startedAt;
    private long deadline;
    private int durationSeconds;
    private int lastIngredients;
    private String activeChefLabel = "";
    private String recentChefLabel = "";
    private long recentChefMenuAt;
    private long lastKitchenSeenAt;
    private long lastDepositChatAt;
    private int lastDepositChatCount;
    private boolean alerted;
    private long finishedAt;

    public void reset() {
        clearTimer();
        recentChefLabel = "";
        recentChefMenuAt = 0;
        lastKitchenSeenAt = 0;
        lastDepositChatAt = 0;
        lastDepositChatCount = 0;
    }

    public void clearTimer() {
        startedAt = 0;
        deadline = 0;
        durationSeconds = 0;
        lastIngredients = 0;
        activeChefLabel = "";
        alerted = false;
        finishedAt = 0;
    }

    public static String clean(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("§.", "")
                .replace('\u2019', '\'')
                .strip()
                .replaceAll("\\s+", " ");
    }

    public static boolean isChefRootMenu(String rawTitle) {
        String title = clean(rawTitle);
        return !title.isEmpty() && CHEF_ROOT_MENU.matcher(title).matches();
    }

    public static boolean isChefKitchenMenu(String rawTitle) {
        String title = clean(rawTitle);
        return !title.isEmpty() && CHEF_KITCHEN_MENU.matcher(title).matches();
    }

    public static boolean isAnyChefMenu(String rawTitle) {
        return isChefRootMenu(rawTitle) || isChefKitchenMenu(rawTitle);
    }

    public static boolean isDepositItem(String rawName, List<String> loreLines) {
        String name = clean(rawName).toLowerCase(Locale.ROOT);
        if (name.contains("deposit from inventory") || name.contains("deposit all ingredients")) {
            return true;
        }
        if (loreLines != null) {
            for (String line : loreLines) {
                if (clean(line).toLowerCase(Locale.ROOT).contains("deposit all ingredients")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Formats a container title like "[Mythical] [Lvl. 9] Chef" into a readable label "Mythical Lvl. 9 Chef". */
    public static String formatChefLabel(String rawTitle) {
        String cleaned = clean(rawTitle);
        if (!CHEF_ROOT_MENU.matcher(cleaned).matches()) return "";
        return cleaned.replace("[", "").replace("]", "").replaceAll("\\s+", " ").strip();
    }

    /** Returns the positive deposited ingredient count from a system message, or -1 if not a match. */
    public static int parseDepositedIngredients(String rawText) {
        String cleaned = clean(rawText);
        if (cleaned.isEmpty()) return -1;
        Matcher m = DEPOSIT_CHAT.matcher(cleaned);
        if (!m.matches()) return -1;
        try {
            int count = Integer.parseInt(m.group(1).replace(",", ""));
            return count > 0 ? count : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Parses a user-entered duration into seconds, or returns -1 if invalid / out of bounds.
     * Supports: "15m", "1h 30m", "90s", "2m 30s", "15:00", "1:30:00", or plain minutes like "15".
     */
    public static int parseDurationSeconds(String rawInput) {
        if (rawInput == null) return -1;
        String input = rawInput.trim();
        if (input.isEmpty()) return -1;

        // Plain positive integer -> minutes (e.g. "15" = 15m)
        if (input.matches("^\\d+$")) {
            try {
                long minutes = Long.parseLong(input);
                if (minutes <= 0 || minutes > MAX_DURATION_SECONDS / 60) return -1;
                return (int) (minutes * 60L);
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        // Colon format: MM:SS or HH:MM:SS
        Matcher colon = COLON_DURATION.matcher(input);
        if (colon.matches()) {
            try {
                long a = Long.parseLong(colon.group(1));
                long b = Long.parseLong(colon.group(2));
                long total;
                if (colon.group(3) != null) {
                    long c = Long.parseLong(colon.group(3));
                    if (b >= 60 || c >= 60) return -1;
                    total = a * 3600L + b * 60L + c;
                } else {
                    if (b >= 60) return -1;
                    total = a * 60L + b;
                }
                return total >= MIN_DURATION_SECONDS && total <= MAX_DURATION_SECONDS ? (int) total : -1;
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        // Unit tokens: 1h 30m 15s, 15m, 90s, 2m30s, etc.
        Matcher m = UNIT_TOKEN.matcher(input);
        int pos = 0;
        long total = 0;
        boolean matchedAny = false;
        while (m.find()) {
            if (!input.substring(pos, m.start()).isBlank()) return -1;
            pos = m.end();
            matchedAny = true;
            try {
                long amount = Long.parseLong(m.group(1));
                char unit = Character.toLowerCase(m.group(2).charAt(0));
                long mult = unit == 'h' ? 3600L : unit == 'm' ? 60L : 1L;
                if (amount > MAX_DURATION_SECONDS) return -1;
                total += amount * mult;
                if (total > MAX_DURATION_SECONDS) return -1;
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        if (!matchedAny || !input.substring(pos).isBlank()) return -1;
        return total >= MIN_DURATION_SECONDS && total <= MAX_DURATION_SECONDS ? (int) total : -1;
    }

    /** Formats a configured duration in seconds cleanly, e.g. "15m", "1h 30m", "45s". */
    public static String formatDurationSetting(int seconds) {
        int clamped = Math.clamp(seconds, MIN_DURATION_SECONDS, MAX_DURATION_SECONDS);
        int h = clamped / 3600;
        int m = (clamped % 3600) / 60;
        int s = clamped % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append('h');
        if (m > 0) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(m).append('m');
        }
        if (s > 0 || sb.isEmpty()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(s).append('s');
        }
        return sb.toString();
    }

    /** Formats remaining milliseconds as "m:ss" or "h:mm:ss". */
    public static String formatCountdown(long remainingMs) {
        long seconds = Math.max(0L, (remainingMs + 999L) / 1000L);
        if (seconds >= 3600L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600L, (seconds % 3600L) / 60L, seconds % 60L);
        }
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    public void observeMenu(String rawTitle, long now) {
        if (isChefRootMenu(rawTitle)) {
            recentChefLabel = formatChefLabel(rawTitle);
            recentChefMenuAt = now;
        } else if (isChefKitchenMenu(rawTitle)) {
            lastKitchenSeenAt = now;
            if (!recentChefLabel.isEmpty() && now - recentChefMenuAt <= RECENT_MENU_WINDOW_MS) {
                recentChefMenuAt = now;
            }
        }
    }

    public boolean onChat(String rawText, long now, boolean enabled, int configuredSeconds) {
        if (!enabled) return false;
        int count = parseDepositedIngredients(rawText);
        if (count <= 0) return false;
        if (lastDepositChatAt > 0 && now - lastDepositChatAt < DEPOSIT_DEDUP_WINDOW_MS && count == lastDepositChatCount) {
            return false;
        }
        lastDepositChatAt = now;
        lastDepositChatCount = count;
        start(now, configuredSeconds, count);
        return true;
    }

    public void start(long now, int configuredSeconds, int ingredientCount) {
        int clamped = Math.clamp(configuredSeconds, MIN_DURATION_SECONDS, MAX_DURATION_SECONDS);
        startedAt = now;
        durationSeconds = clamped;
        deadline = now + clamped * 1000L;
        lastIngredients = Math.max(0, ingredientCount);
        boolean chefRecent = !recentChefLabel.isEmpty()
                && (now - recentChefMenuAt <= RECENT_MENU_WINDOW_MS || now - lastKitchenSeenAt <= RECENT_MENU_WINDOW_MS);
        activeChefLabel = chefRecent ? recentChefLabel : "";
        alerted = false;
        finishedAt = 0;
    }

    /**
     * Advances the timer state. Returns true on the single transition where the
     * countdown reaches zero and the user should be alerted.
     */
    public boolean tick(long now, boolean enabled) {
        if (!enabled) {
            if (deadline > 0 || finishedAt > 0) clearTimer();
            return false;
        }
        if (deadline > 0 && !alerted && now >= deadline) {
            alerted = true;
            finishedAt = now;
            return true;
        }
        if (alerted && finishedAt > 0 && now - finishedAt >= READY_DISPLAY_MS) {
            clearTimer();
        }
        return false;
    }

    public boolean isRunning(long now) {
        return deadline > 0 && !alerted && now < deadline;
    }

    public boolean isReady(long now) {
        return alerted && finishedAt > 0 && now - finishedAt < READY_DISPLAY_MS;
    }

    public boolean isVisible(long now) {
        return isRunning(now) || isReady(now);
    }

    public long remainingMs(long now) {
        return deadline > 0 && !alerted ? Math.max(0L, deadline - now) : 0L;
    }

    public float progress(long now) {
        if (isReady(now)) return 1.0f;
        if (!isRunning(now) || durationSeconds <= 0) return 0.0f;
        return Math.clamp((float) remainingMs(now) / (durationSeconds * 1000.0f), 0.0f, 1.0f);
    }

    public int durationSeconds() { return durationSeconds; }
    public int lastIngredients() { return lastIngredients; }
    public String activeChefLabel() { return activeChefLabel; }
    public String recentChefLabel() { return recentChefLabel; }
    public long startedAt() { return startedAt; }
    public long deadline() { return deadline; }

    public String hudText(long now) {
        if (isReady(now)) return "Chef · Ready!";
        if (isRunning(now)) return "Chef · " + formatCountdown(remainingMs(now));
        return "Chef · Idle";
    }

    public String menuStatus(long now, boolean enabled, int configuredSeconds) {
        if (!enabled) return "Chef timer is turned off";
        if (isReady(now)) {
            return activeChefLabel.isEmpty()
                    ? "Ready · Check your Chef!"
                    : "Ready · Check " + activeChefLabel + "!";
        }
        if (isRunning(now)) {
            String base = "Running · " + formatCountdown(remainingMs(now)) + " remaining";
            if (!activeChefLabel.isEmpty()) return base + " (" + activeChefLabel + ")";
            if (lastIngredients > 0) return base + " (" + lastIngredients + (lastIngredients == 1 ? " ingredient)" : " ingredients)");
            return base;
        }
        return "Idle · Starts " + formatDurationSetting(configuredSeconds) + " timer on ingredient deposit";
    }
}
