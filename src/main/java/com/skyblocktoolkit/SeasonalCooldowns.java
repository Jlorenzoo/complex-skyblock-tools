package com.skyblocktoolkit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Tracks independent rune timers from the Complex ability display and personal system messages. */
final class SeasonalCooldowns {
    static final String SOULMATE = "soulmate";
    static final String SHUFFLE_DECK = "shuffle deck";

    private static final String RUNE = "([a-z][a-z'’& -]{0,62}?)\\h+([ivxlcdm]{1,8})";
    private static final String TIME_PART = "(\\d{1,5})\\h*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)";
    private static final String DURATION = "(?:" + TIME_PART + "\\h*){1,3}";
    private static final String READY = "ready(?: to use)?!?";
    private static final int TEXT_FLAGS = Pattern.CASE_INSENSITIVE;
    private static final Pattern CHAT = Pattern.compile("^[^a-z0-9]*" + RUNE
            + "\\h*[┃│|]\\h*[^a-z0-9]*([^\\r\\n]+)$", TEXT_FLAGS);
    private static final Pattern CHAT_COOLDOWN = Pattern.compile("on cooldown:\\h*(" + DURATION + ")", TEXT_FLAGS);
    private static final Pattern HUD = Pattern.compile(RUNE + "[^a-z0-9]*?(?:(?:on\\h+)?cooldown\\h*:\\h*("
            + DURATION + "|" + READY + ")|(" + READY + "))(?![a-z0-9])", TEXT_FLAGS);
    private static final Pattern TIME = Pattern.compile(TIME_PART, TEXT_FLAGS);
    private static final Pattern DECORATION = Pattern.compile("(?i)§[0-9a-fk-orx]|[\\p{Co}\\p{Cf}]");
    private static final Map<String, Integer> SHUFFLE_SECONDS = Map.of(
            "i", 540, "ii", 480, "iii", 420, "iv", 360, "v", 300);

    private record Ability(String name, String tier) {
        Ability {
            name = name.toLowerCase(Locale.ROOT).replaceAll("\\h+", " ");
            tier = tier.toLowerCase(Locale.ROOT);
        }
    }

    private record Timer(long deadline, int seconds, boolean fromHud) {}

    private final Map<Ability, Timer> timers = new HashMap<>();
    private final Set<Ability> ready = new HashSet<>();

    void hud(String text, long now) {
        if (text.length() > 8192) return;
        var matches = HUD.matcher(clean(text));
        while (matches.find()) {
            var ability = new Ability(matches.group(1), matches.group(2));
            String value = matches.group(3);
            if (value == null || value.regionMatches(true, 0, "ready", 0, 5)) complete(ability);
            else observe(ability, seconds(value), now, true);
        }
    }

    void chat(String text, long now) {
        if (text.length() > 240) return;
        var match = CHAT.matcher(clean(text));
        if (!match.matches()) return;
        var ability = new Ability(match.group(1), match.group(2));
        String message = match.group(3).strip().toLowerCase(Locale.ROOT);
        var cooldown = CHAT_COOLDOWN.matcher(message);
        if (cooldown.matches()) {
            observe(ability, seconds(cooldown.group(1)), now, false);
        } else if (ability.name.equals(SOULMATE) && message.equals("you have activated your ability!")) {
            timers.put(ability, new Timer(300_000 + now, 300, false));
        } else if (ability.name.equals(SHUFFLE_DECK) && message.equals("you removed the cooldowns from your equipped runes!")) {
            Integer seconds = SHUFFLE_SECONDS.get(ability.tier);
            if (seconds != null) timers.put(ability, new Timer(now + seconds * 1000L, seconds, false));
        }
    }

    private void observe(Ability ability, int seconds, long now, boolean fromHud) {
        if (seconds < 0) return;
        if (seconds == 0) {
            complete(ability);
            return;
        }
        Timer previous = timers.get(ability);
        long deadline = now + seconds * 1000L;
        if (previous != null && previous.fromHud && !fromHud && previous.deadline > now && deadline <= previous.deadline + 2000L) return;
        if (previous != null && previous.seconds == seconds && previous.fromHud == fromHud) return;
        timers.put(ability, new Timer(deadline, seconds, fromHud));
    }

    private void complete(Ability ability) {
        if (timers.remove(ability) != null) ready.add(ability);
    }

    boolean takeAlert(long now, Predicate<String> enabled) {
        timers.entrySet().removeIf(entry -> {
            if (entry.getValue().deadline > now) return false;
            ready.add(entry.getKey());
            return true;
        });
        boolean alert = ready.stream().anyMatch(ability -> enabled.test(ability.name));
        ready.clear();
        return alert;
    }

    void reset() {
        timers.clear();
        ready.clear();
    }

    private static String clean(String text) {
        return DECORATION.matcher(text).replaceAll(" ").strip();
    }

    private static int seconds(String duration) {
        int total = 0;
        int previousUnit = Integer.MAX_VALUE;
        var parts = TIME.matcher(duration);
        while (parts.find()) {
            int unit = switch (Character.toLowerCase(parts.group(2).charAt(0))) {
                case 'h' -> 3600;
                case 'm' -> 60;
                default -> 1;
            };
            if (unit >= previousUnit) return -1;
            previousUnit = unit;
            total += Integer.parseInt(parts.group(1)) * unit;
        }
        return total < 86_400 ? total : -1;
    }
}
