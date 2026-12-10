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
 * Pure state machine for the Chef Timer feature.
 * Tracks independent per-island Chef countdowns using sidebar/teleport island
 * identification, Chef menu titles, and server ingredient deposit confirmations
 * (e.g. "✔ Deposited 10 ingredients.").
 */
public final class ChefTimerState {
    public static final int MIN_DURATION_SECONDS = 1;
    public static final int MAX_DURATION_SECONDS = 86_400; // 24 hours
    public static final int DEFAULT_DURATION_SECONDS = 6 * 60 * 60; // 6 hours
    public static final long READY_DISPLAY_MS = 60_000L;
    public static final long RECENT_MENU_WINDOW_MS = 15_000L;
    public static final long DEPOSIT_DEDUP_WINDOW_MS = 500L;
    public static final long TELEPORT_HINT_GRACE_MS = 3_000L;

    public static final class IslandTimer {
        private final String islandKey;
        private final String islandName;
        private final long startedAt;
        private final long deadline;
        private final int durationSeconds;
        private final int lastIngredients;
        private final String chefLabel;
        private boolean alerted;
        private long finishedAt;

        IslandTimer(String islandKey, String islandName, long startedAt, int durationSeconds,
                    int lastIngredients, String chefLabel) {
            this.islandKey = islandKey;
            this.islandName = islandName;
            this.startedAt = startedAt;
            this.durationSeconds = durationSeconds;
            this.deadline = startedAt + durationSeconds * 1000L;
            this.lastIngredients = Math.max(0, lastIngredients);
            this.chefLabel = chefLabel == null ? "" : chefLabel;
        }

        public String islandKey() { return islandKey; }
        public String islandName() { return islandName; }
        public long startedAt() { return startedAt; }
        public long deadline() { return deadline; }
        public int durationSeconds() { return durationSeconds; }
        public int lastIngredients() { return lastIngredients; }
        public String chefLabel() { return chefLabel; }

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

        public String labelPrefix() {
            return islandName.isEmpty() ? "Chef" : islandName;
        }

        public String hudText(long now) {
            if (isReady(now)) return labelPrefix() + " · Ready!";
            if (isRunning(now)) return labelPrefix() + " · " + formatCountdown(remainingMs(now));
            return labelPrefix() + " · Idle";
        }
    }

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

    // Sidebar island header on Complex Skyblock: "🩸 NEW BLOOD 🩸 (Lvl. 24) #7"
    private static final Pattern SIDEBAR_ISLAND_LEVEL = Pattern.compile(
            "(?i)^(.+?)\\s*\\(\\s*Lvl\\.?\\s*\\d+\\s*\\)(?:\\s*#\\d+)?\\s*$");
    private static final Pattern SIDEBAR_OWNER = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}]*Owner\\s*:\\s*(.+)$");
    private static final Pattern SIDEBAR_NON_ISLAND_MARKER = Pattern.compile(
            "(?i)(?:balance|experience|crops\\s+harvested|pharaoh'?s\\s+(?:realm|tomb)|skyblock)");

    // Complex Skyblock island teleport system messages (rejecting player chat spoofs).
    private static final Pattern TELEPORT_HOME = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}\\[\\(<:]*[✔✓]?\\s*Teleporting\\s+to\\s+(.+?)\\s*\\(Island\\s+Home\\)\\.{0,3}$");
    private static final Pattern TELEPORT_WARP = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}\\[\\(<:]*[✔✓]?\\s*Teleporting\\s+to\\s+(.+?)'s\\s+Warp\\s+\"[^\"]+\"\\.{0,3}$");
    private static final Pattern TELEPORTED_ON_ISLAND = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}\\[\\(<:]*[✔✓]?\\s*Teleported\\s+to\\s+\"[^\"]+\"\\s+on\\s+(.+?)\\.?$");
    private static final Pattern TELEPORT_ISLAND = Pattern.compile(
            "(?i)^[^\\p{L}\\p{N}\\[\\(<:]*[✔✓]?\\s*Teleporting\\s+to\\s+(.+?)'s\\s+Island\\.{0,3}$");

    private static final Pattern PUA_GLYPHS = Pattern.compile("[\\uE000-\\uF8FF]");
    private static final Comparator<IslandTimer> DISPLAY_ORDER = (a, b) -> {
        if (a.alerted != b.alerted) return a.alerted ? -1 : 1;
        if (a.alerted) return Long.compare(b.finishedAt, a.finishedAt);
        return Long.compare(a.deadline, b.deadline);
    };

    private final Map<String, IslandTimer> timers = new LinkedHashMap<>();
    private String currentIslandName = "";
    private long teleportIslandAt;
    private String recentChefLabel = "";
    private long recentChefMenuAt;
    private long lastKitchenSeenAt;
    private long lastDepositChatAt;
    private int lastDepositChatCount;
    private String lastDepositIslandKey = "";

    public void reset() {
        clearTimer();
        currentIslandName = "";
        teleportIslandAt = 0;
        recentChefLabel = "";
        recentChefMenuAt = 0;
        lastKitchenSeenAt = 0;
        lastDepositChatAt = 0;
        lastDepositChatCount = 0;
        lastDepositIslandKey = "";
    }

    public void clearTimer() {
        timers.clear();
    }

    public void clearIsland(String islandName) {
        timers.remove(islandKey(islandName));
    }

    public static String clean(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("§.", "")
                .replace('\u2019', '\'')
                .replace('\u02BC', '\'')
                .replace('\u2018', '\'')
                .strip()
                .replaceAll("\\s+", " ");
    }

    public static String cleanIslandName(String raw) {
        String s = PUA_GLYPHS.matcher(clean(raw)).replaceAll("");
        s = s.replaceAll("\\s+", " ").strip();
        int start = 0;
        while (start < s.length()) {
            int cp = s.codePointAt(start);
            if (Character.isLetterOrDigit(cp)) break;
            start += Character.charCount(cp);
        }
        int end = s.length();
        while (end > start) {
            int cp = s.codePointBefore(end);
            if (Character.isLetterOrDigit(cp) || cp == '#' || cp == ')') break;
            end -= Character.charCount(cp);
        }
        return s.substring(start, end).replaceAll("\\s+", " ").strip();
    }

    public static String islandKey(String rawIslandName) {
        String clean = cleanIslandName(rawIslandName);
        return clean.isEmpty() ? "" : clean.toLowerCase(Locale.ROOT);
    }

    /**
     * Parses the current island name from Complex Skyblock sidebar lines,
     * returning empty string when not on a named island (e.g. Spawn or Pharaoh's Realm).
     */
    public static String parseSidebarIsland(List<String> lines) {
        return parseSidebarIsland(lines, true);
    }

    static String parseSidebarIsland(List<String> lines, boolean allowOwnerFallback) {
        if (lines == null || lines.isEmpty()) return "";
        String ownerFallback = "";
        for (String raw : lines) {
            if (raw == null || raw.isBlank()) continue;
            String cleaned = PUA_GLYPHS.matcher(clean(raw)).replaceAll("").replaceAll("\\s+", " ").strip();
            if (cleaned.isEmpty()) continue;
            Matcher lvl = SIDEBAR_ISLAND_LEVEL.matcher(cleaned);
            if (lvl.matches()) {
                String name = cleanIslandName(lvl.group(1));
                if (!name.isEmpty()) return name;
            }
            if (allowOwnerFallback && ownerFallback.isEmpty()) {
                Matcher owner = SIDEBAR_OWNER.matcher(cleaned);
                if (owner.matches()) {
                    String ownerName = cleanIslandName(owner.group(1));
                    if (!ownerName.isEmpty()) ownerFallback = ownerName + "'s Island";
                }
            }
        }
        return ownerFallback;
    }

    /**
     * Extracts the destination island name from a Complex Skyblock teleport chat line,
     * or empty string if not a recognized island teleport message.
     */
    public static String parseTeleportIsland(String rawText) {
        String cleaned = clean(rawText);
        if (cleaned.isEmpty()) return "";
        for (Pattern pattern : new Pattern[]{TELEPORT_HOME, TELEPORT_WARP, TELEPORTED_ON_ISLAND, TELEPORT_ISLAND}) {
            Matcher m = pattern.matcher(cleaned);
            if (m.matches()) {
                String name = cleanIslandName(m.group(1));
                if (!name.isEmpty()) return name;
            }
        }
        return "";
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

    public void observeSidebar(List<String> lines, long now) {
        if (lines == null || lines.isEmpty()) return;
        String island = parseSidebarIsland(lines);
        if (!island.isEmpty()) {
            // While a teleport chat hint is fresh and names a different island, wait for
            // the post-transfer sidebar before replacing it with the old island's sidebar.
            if (!currentIslandName.isEmpty() && teleportIslandAt > 0 && now - teleportIslandAt < TELEPORT_HINT_GRACE_MS
                    && !islandKey(island).equals(islandKey(currentIslandName))) {
                return;
            }
            currentIslandName = island;
            teleportIslandAt = 0;
            return;
        }
        // Populated non-island sidebar (e.g. Spawn or Pharaoh's Realm): clear current island
        // once any recent teleport transition settles, without disturbing active island timers.
        boolean skyblockSidebar = false;
        for (String line : lines) {
            if (line != null && SIDEBAR_NON_ISLAND_MARKER.matcher(clean(line)).find()) {
                skyblockSidebar = true;
                break;
            }
        }
        if (skyblockSidebar && (teleportIslandAt == 0 || now - teleportIslandAt >= TELEPORT_HINT_GRACE_MS)) {
            currentIslandName = "";
        }
    }

    public boolean observeTeleport(String rawText, long now) {
        String island = parseTeleportIsland(rawText);
        if (island.isEmpty()) return false;
        currentIslandName = island;
        teleportIslandAt = now;
        return true;
    }

    public void setCurrentIsland(String islandName) {
        currentIslandName = cleanIslandName(islandName);
        teleportIslandAt = 0;
    }

    public String currentIslandName() {
        return currentIslandName;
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
        return onChatStart(rawText, now, enabled, configuredSeconds) != null;
    }

    public IslandTimer onChatStart(String rawText, long now, boolean enabled, int configuredSeconds) {
        observeTeleport(rawText, now);
        if (!enabled) return null;
        int count = parseDepositedIngredients(rawText);
        if (count <= 0) return null;
        String key = islandKey(currentIslandName);
        if (lastDepositChatAt > 0 && now - lastDepositChatAt < DEPOSIT_DEDUP_WINDOW_MS
                && count == lastDepositChatCount && key.equals(lastDepositIslandKey)) {
            return null;
        }
        lastDepositChatAt = now;
        lastDepositChatCount = count;
        lastDepositIslandKey = key;
        return start(now, configuredSeconds, count, currentIslandName);
    }

    public void start(long now, int configuredSeconds, int ingredientCount) {
        start(now, configuredSeconds, ingredientCount, currentIslandName);
    }

    public IslandTimer start(long now, int configuredSeconds, int ingredientCount, String islandName) {
        int clamped = Math.clamp(configuredSeconds, MIN_DURATION_SECONDS, MAX_DURATION_SECONDS);
        boolean chefRecent = !recentChefLabel.isEmpty()
                && (now - recentChefMenuAt <= RECENT_MENU_WINDOW_MS || now - lastKitchenSeenAt <= RECENT_MENU_WINDOW_MS);
        String label = chefRecent ? recentChefLabel : "";
        String cleanIsland = cleanIslandName(islandName);
        String key = islandKey(cleanIsland);
        var timer = new IslandTimer(key, cleanIsland, now, clamped, ingredientCount, label);
        timers.put(key, timer);
        return timer;
    }

    /**
     * Advances all per-island timers. Returns true if at least one timer
     * reached zero on this tick.
     */
    public boolean tick(long now, boolean enabled) {
        return !tickReady(now, enabled).isEmpty();
    }

    /**
     * Advances all per-island timers and returns every island timer that
     * transitioned to Ready on this tick.
     */
    public List<IslandTimer> tickReady(long now, boolean enabled) {
        if (!enabled) {
            if (!timers.isEmpty()) clearTimer();
            return List.of();
        }
        List<IslandTimer> newlyReady = List.of();
        var it = timers.entrySet().iterator();
        while (it.hasNext()) {
            IslandTimer t = it.next().getValue();
            if (t.deadline > 0 && !t.alerted && now >= t.deadline) {
                t.alerted = true;
                t.finishedAt = now;
                if (newlyReady.isEmpty()) newlyReady = new ArrayList<>(2);
                newlyReady.add(t);
            } else if (t.alerted && t.finishedAt > 0 && now - t.finishedAt >= READY_DISPLAY_MS) {
                it.remove();
            }
        }
        return newlyReady;
    }

    public List<IslandTimer> activeTimers(long now) {
        if (timers.isEmpty()) return List.of();
        var visible = new ArrayList<IslandTimer>(timers.size());
        for (var t : timers.values()) {
            if (t.isVisible(now)) visible.add(t);
        }
        visible.sort(DISPLAY_ORDER);
        return visible;
    }

    public IslandTimer timerForIsland(String islandName) {
        return timers.get(islandKey(islandName));
    }

    private IslandTimer primary(long now) {
        var active = activeTimers(now);
        if (!active.isEmpty()) return active.getFirst();
        if (timers.isEmpty()) return null;
        return timers.values().iterator().next();
    }

    public boolean isRunning(long now) {
        for (var t : timers.values()) if (t.isRunning(now)) return true;
        return false;
    }

    public boolean isReady(long now) {
        for (var t : timers.values()) if (t.isReady(now)) return true;
        return false;
    }

    public boolean isVisible(long now) {
        for (var t : timers.values()) if (t.isVisible(now)) return true;
        return false;
    }

    public long remainingMs(long now) {
        var p = primary(now);
        return p == null ? 0L : p.remainingMs(now);
    }

    public float progress(long now) {
        var p = primary(now);
        return p == null ? 0.0f : p.progress(now);
    }

    public int durationSeconds() {
        var p = timers.isEmpty() ? null : timers.values().iterator().next();
        return p == null ? 0 : p.durationSeconds();
    }

    public int lastIngredients() {
        var p = timers.isEmpty() ? null : timers.values().iterator().next();
        return p == null ? 0 : p.lastIngredients();
    }

    public String activeChefLabel() {
        var p = timers.isEmpty() ? null : timers.values().iterator().next();
        return p == null ? "" : p.chefLabel();
    }

    public String recentChefLabel() { return recentChefLabel; }

    public long startedAt() {
        var p = timers.isEmpty() ? null : timers.values().iterator().next();
        return p == null ? 0L : p.startedAt();
    }

    public long deadline() {
        var p = timers.isEmpty() ? null : timers.values().iterator().next();
        return p == null ? 0L : p.deadline();
    }

    public String hudText(long now) {
        var p = primary(now);
        return p == null ? "Chef · Idle" : p.hudText(now);
    }

    public String menuStatus(long now, boolean enabled, int configuredSeconds) {
        if (!enabled) return "Chef timer is turned off";
        var active = activeTimers(now);
        if (active.isEmpty()) {
            return "Idle · Starts " + formatDurationSetting(configuredSeconds) + " per-island timer on deposit";
        }
        if (active.size() == 1) {
            var t = active.getFirst();
            if (t.isReady(now)) {
                String target = !t.islandName().isEmpty() ? t.islandName()
                        : !t.chefLabel().isEmpty() ? t.chefLabel() : "your Chef";
                return "Ready · Check " + target + "!";
            }
            String base = "Running · " + formatCountdown(t.remainingMs(now)) + " remaining";
            if (!t.islandName().isEmpty()) return base + " (" + t.islandName() + ")";
            if (!t.chefLabel().isEmpty()) return base + " (" + t.chefLabel() + ")";
            if (t.lastIngredients() > 0) {
                return base + " (" + t.lastIngredients() + (t.lastIngredients() == 1 ? " ingredient)" : " ingredients)");
            }
            return base;
        }
        long readyCount = active.stream().filter(t -> t.isReady(now)).count();
        var first = active.getFirst();
        if (readyCount > 0) {
            return readyCount + " ready · " + active.size() + " islands active (" + first.labelPrefix() + ")";
        }
        return active.size() + " islands · Next: " + first.labelPrefix() + " (" + formatCountdown(first.remainingMs(now)) + ")";
    }
}
