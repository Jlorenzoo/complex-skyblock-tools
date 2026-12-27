package com.skyblocktoolkit;

import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Only server menu lore sets the clock. Zero is not evidence that an event has started. */
final class EventTimers {
    static final int MAX_EVENTS = 54;
    static final long SHARED_STALE_MS = 26 * 60 * 60_000L;
    private static final long MAX_SECONDS = 366L * 86400;
    static final long SOON_MS = 60_000L, STALE_MS = 6 * 60_000L, ACTIVE_FRESH_MS = 3 * 60_000L;
    private static final Pattern STYLE = Pattern.compile("§.|[\\p{Cf}\\p{Co}]");
    private static final Pattern LEADING_SYMBOL = Pattern.compile("^[^\\p{L}\\p{N}]+");
    private static final Pattern TRAILING_SYMBOL = Pattern.compile("[^\\p{L}\\p{N})!]+$");
    private static final Pattern START = Pattern.compile(
            "^(?:(?:next (?:event|spawn|drop|rotation|wave|round)(?: in)?|(?:starts?|starting|begins?|beginning|spawns?|spawning|drops?|dropping|opens?|opening|available|unlocking|coming|launching|activates?|returns?|returning|resets?|resetting|refreshes?|refreshing) in|time (?:until|to) (?:start|spawn|drop|open)|countdown|time)\\s*:?\\s*)(.+)$");
    private static final Pattern NEXT_TOMB_BOSS = Pattern.compile(
            "^(?:the )?next (?:tomb )?boss will appear in\\s*:?\\s*(.*)$");
    private static final Pattern END = Pattern.compile(
            "^(?:(?:ends?|ending|expires?|expiring|closes?|closing|finishes?|finishing) in|(?:time )?(?:remaining|left)|time until (?:end|close))\\s*:?\\s*(.+)$");
    private static final Pattern DURATION = Pattern.compile("(\\d{1,8})\\s*(days?|hours?|minutes?|seconds?|hrs?|mins?|secs?|[dhms])\\b");
    private static final Pattern SHORT_DURATION = Pattern.compile("(\\d{1,8})([dhms])");
    private static final Pattern COLON = Pattern.compile("^(?:(\\d{1,4}):)?(\\d{1,3}):(\\d{2})$");
    private static final Pattern ACTIVE = Pattern.compile(
            "^(?:status\\s*:\\s*)?(?:(?:event is |currently )?(?:active|running|ongoing|live|in progress|now active|happening now|spawned)|(?:time\\s*:\\s*)?(?:treasure chests? )?spawned)[.!]?$");
    private static final Pattern VIEW = Pattern.compile("^click to (?:view|open) (?:the )?(.+?) menu[!.]?$");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_CLOCK = DateTimeFormatter.ofPattern("MMM d HH:mm");
    enum Mode {
        ALWAYS("Countdown"), CLOCK("Local time"), SOON("Last 60s / live"), ACTIVE("Live only"), HIDDEN("Off");
        final String label;
        Mode(String label) { this.label = label; }
        static Mode read(String name) {
            for (var mode : values()) if (mode.name().equals(name)) return mode;
            return ALWAYS;
        }
    }
    enum Phase { UPCOMING, ACTIVE, TIMED, UNKNOWN }
    record Timer(String name, Phase phase, long deadline) {
        String key() { return EventTimers.key(name); }
        long remaining(long now) { return Math.max(0, deadline - now); }
    }

    private EventTimers() {}

    static boolean menuTitle(String title) { return key(title).equals("events"); }

    static String name(String raw) {
        if (raw == null) return "";
        String clean = Normalizer.normalize(STYLE.matcher(raw).replaceAll(""), Normalizer.Form.NFKC);
        clean = TRAILING_SYMBOL.matcher(LEADING_SYMBOL.matcher(clean.strip()).replaceFirst("")).replaceFirst("");
        clean = clean.replaceAll("[\\s\\p{Z}]+", " ").strip();
        if (clean.length() > 64 || clean.codePoints().noneMatch(Character::isLetter)) return "";
        if (!clean.equals(clean.toUpperCase(Locale.ROOT))) return clean;
        var words = new ArrayList<String>();
        for (String word : clean.split(" ")) {
            words.add(word.length() > 2 ? word.substring(0, 1) + word.substring(1).toLowerCase(Locale.ROOT) : word);
        }
        return String.join(" ", words);
    }

    // The menu and collector use different titles for the same event. Keep one HUD
    // entry and one saved preference even after a manual refresh.
    static String key(String raw) {
        String id = name(raw).toLowerCase(Locale.ROOT);
        if (tombBoss(id)) return "tomb boss";
        return switch (id) {
            case "warzone outpost" -> "outpost";
            case "pharaoh’s champions", "pharaohs champions" -> "pharaoh's champions";
            default -> id;
        };
    }

    private static boolean tombBoss(String id) {
        return id.equals("tomb boss") || id.equals("tomb bosses")
                || id.equals("tomb boss event") || id.equals("next tomb boss event");
    }

    private static String loreLine(String raw) {
        if (raw == null || raw.length() > 300) return "";
        String line = Normalizer.normalize(STYLE.matcher(raw).replaceAll(""), Normalizer.Form.NFKC).strip();
        return LEADING_SYMBOL.matcher(line).replaceFirst("").replaceAll("[\\s\\p{Z}]+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean boss(String id) {
        return tombBoss(id) || id.equals("pharaoh's champions");
    }

    // An observed boss deadline is useful for hours, even without automatic /events.
    private static long timerFreshness(Timer timer, boolean shared) {
        return shared || (timer.phase() == Phase.UPCOMING && boss(timer.key())) ? SHARED_STALE_MS : STALE_MS;
    }

    static boolean preferLocal(Timer local, long checked, Timer shared, long observed, long now) {
        if (now - observed >= SHARED_STALE_MS) return true;
        boolean localUseful = useful(local, checked, now, false);
        boolean sharedUseful = useful(shared, observed, now, true);
        if (localUseful != sharedUseful) return localUseful;
        return checked >= observed && now - checked < timerFreshness(local, false);
    }

    private static boolean useful(Timer timer, long checked, long now, boolean shared) {
        if (timer.phase() == Phase.ACTIVE) return isActive(timer, checked, now, shared);
        return timer.remaining(now) > 0 && now - checked < timerFreshness(timer, shared);
    }

    static Timer parse(String title, List<String> lore, long now, boolean known) {
        String label = name(title), id = key(label);
        if (id.isEmpty() || List.of("events", "close", "back", "previous page", "next page", "refresh",
                "event calendar", "information", "go back", "settings").contains(id)) return null;
        long start = -1, end = -1;
        boolean active = false;
        boolean eventLink = false, explicitEnd = false;
        for (int i = 0; i < lore.size(); i++) {
            String line = loreLine(lore.get(i)).replaceFirst("^event (?!(?:is |calendar))", "");
            if (id.equals("pharaoh's champions") && line.startsWith("next champion:")) {
                line = "starts in " + line.substring("next champion:".length()).strip().replaceFirst("^in\\s+", "");
            }
            if (tombBoss(id)) {
                var nextBoss = NEXT_TOMB_BOSS.matcher(line);
                if (nextBoss.matches()) {
                    String duration = nextBoss.group(1).strip();
                    long seconds = seconds(duration);
                    if (i + 1 < lore.size()) {
                        String raw = lore.get(i + 1);
                        String continuation = raw == null || raw.length() > 300 ? "" :
                                Normalizer.normalize(STYLE.matcher(raw).replaceAll(""), Normalizer.Form.NFKC)
                                        .strip().replaceAll("[\\s\\p{Z}]+", " ").toLowerCase(Locale.ROOT);
                        if (continuation.matches("^(?:and\\s+)?\\d.*$")) {
                            long wrapped = seconds((duration + " " + continuation).strip());
                            if (wrapped >= 0) seconds = wrapped;
                        }
                    }
                    if (seconds > 0) start = start < 0 ? seconds : Math.min(start, seconds);
                }
            }
            var view = VIEW.matcher(line);
            if (view.matches() && key(view.group(1)).equals(id)) eventLink = true;
            if (ACTIVE.matcher(line).matches()) active = true;
            var untilEnd = END.matcher(line);
            if (untilEnd.matches()) {
                long seconds = seconds(untilEnd.group(1));
                if (seconds >= 0) {
                    end = end < 0 ? seconds : Math.min(end, seconds);
                    explicitEnd |= !(line.startsWith("time remaining") || line.startsWith("time left")
                            || line.startsWith("remaining") || line.startsWith("left"));
                }
            }
            var untilStart = START.matcher(line);
            if (untilStart.matches()) {
                long seconds = seconds(untilStart.group(1));
                if (seconds >= 0) start = start < 0 ? seconds : Math.min(start, seconds);
            }
        }
        // A bare "time remaining" is ambiguous; only an explicit end line or confirmed active status activates the row.
        if (end >= 0 && (active || explicitEnd)) {
            return new Timer(label, Phase.ACTIVE, now + end * 1000);
        }
        if (active) return new Timer(label, Phase.ACTIVE, 0);
        if (start >= 0) return new Timer(label, Phase.UPCOMING, now + start * 1000);
        if (end >= 0) return new Timer(label, Phase.TIMED, now + end * 1000);
        return (eventLink || known) ? new Timer(label, Phase.UNKNOWN, 0) : null;
    }

    static long seconds(String raw) {
        String source = raw.strip().replaceFirst("[.!]$", "");
        var clock = COLON.matcher(source);
        if (clock.matches()) {
            int m = Integer.parseInt(clock.group(2)), s = Integer.parseInt(clock.group(3));
            int h = clock.group(1) == null ? 0 : Integer.parseInt(clock.group(1));
            return s < 60 && (clock.group(1) == null || m < 60) ? h * 3600L + m * 60L + s : -1;
        }
        long total = 0;
        int position = 0, lastOrder = 4;
        var matcher = (source.matches("(?:\\d{1,8}[dhms])+")
                ? SHORT_DURATION : DURATION).matcher(source);
        while (matcher.find()) {
            String gap = source.substring(position, matcher.start()).strip();
            if ((!gap.isEmpty() && !gap.equals(",") && !gap.equals("and") && !gap.equals(", and"))
                    || position == 0 && !gap.isEmpty()) return -1;
            char unit = matcher.group(2).charAt(0);
            int order = "smhd".indexOf(unit);
            if (order < 0 || order >= lastOrder) return -1;
            lastOrder = order;
            total += Long.parseLong(matcher.group(1)) * (unit == 'd' ? 86400 : unit == 'h' ? 3600 : unit == 'm' ? 60 : 1);
            position = matcher.end();
        }
        return position > 0 && source.substring(position).isBlank() && total <= MAX_SECONDS ? total : -1;
    }

    static boolean visible(Mode mode, Timer timer, long checked, long now) {
        return visible(mode, timer, checked, now, false);
    }

    static boolean visible(Mode mode, Timer timer, long checked, long now, boolean shared) {
        if (mode == Mode.HIDDEN) return false;
        if (mode == Mode.ALWAYS || mode == Mode.CLOCK) return true;
        if (isActive(timer, checked, now, shared)) return true;
        return mode == Mode.SOON && timer.phase() == Phase.UPCOMING && now - checked < timerFreshness(timer, shared)
                && timer.remaining(now) > 0 && timer.remaining(now) <= SOON_MS;
    }

    static boolean isActive(Timer timer, long checked, long now) {
        return isActive(timer, checked, now, false);
    }

    static boolean isActive(Timer timer, long checked, long now, boolean shared) {
        return timer.phase() == Phase.ACTIVE && now - checked < (shared && timer.deadline() > 0 ? SHARED_STALE_MS : ACTIVE_FRESH_MS)
                && (timer.deadline() == 0 || timer.remaining(now) > 0);
    }

    static String display(Timer timer, Mode mode, long checked, long now, ZoneId zone) {
        return display(timer, mode, checked, now, zone, false);
    }

    static String display(Timer timer, Mode mode, long checked, long now, ZoneId zone, boolean shared) {
        if (now - checked >= timerFreshness(timer, shared)) return "Needs sync";
        if (timer.phase() == Phase.UNKNOWN) return "No timer";
        if (isActive(timer, checked, now, shared)) {
            return timer.deadline() == 0 ? "Live" : "Live · " + duration(timer.remaining(now));
        }
        if (timer.remaining(now) == 0 || timer.phase() == Phase.ACTIVE) return "Awaiting update";
        if (mode == Mode.CLOCK) {
            var end = Instant.ofEpochMilli(timer.deadline()).atZone(zone);
            var day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
            return (end.toLocalDate().equals(day) ? CLOCK : DATE_CLOCK).format(end);
        }
        return duration(timer.remaining(now));
    }

    static String duration(long millis) {
        long s = Math.max(0, (millis + 999) / 1000);
        if (s >= 86400) return (s / 86400) + "d " + (s / 3600 % 24) + "h";
        if (s >= 3600) return (s / 3600) + "h " + (s / 60 % 60) + "m";
        return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    static Map<String, Timer> merge(List<Timer> rows) {
        var result = new LinkedHashMap<String, Timer>();
        for (var timer : rows) {
            if (timer == null) continue;
            if (result.size() == MAX_EVENTS && !result.containsKey(timer.key())) continue;
            result.merge(timer.key(), timer,
                    (a, b) -> a.phase() == Phase.ACTIVE || b.phase() == Phase.UNKNOWN ? a : b);
        }
        return result;
    }
}
