package com.skyblocktoolkit;

import java.util.EnumMap;
import java.util.Locale;
import java.util.regex.Pattern;

/** Per-session mcMMO clocks. One ability is shared by all tools of its type. */
final class McMmoTimers {
    enum Tool { HOE, PICKAXE, SHOVEL, AXE, SWORD, FISTS }
    enum Skill {
        TERRA("Green Terra", Tool.HOE), BREAKER("Super Breaker", Tool.PICKAXE),
        DRILL("Giga Drill Breaker", Tool.SHOVEL), TREE("Tree Feller", Tool.AXE),
        SKULL("Skull Splitter", Tool.AXE), STRIKES("Serrated Strikes", Tool.SWORD),
        BERSERK("Berserk", Tool.FISTS);

        final String label;
        final Tool tool;
        Skill(String label, Tool tool) { this.label = label; this.tool = tool; }
    }

    static final int DEFAULT_ACTIVE = 22, DEFAULT_COOLDOWN = 240;
    static final int MAX_ACTIVE = 600, MAX_COOLDOWN = 3600;
    private static final Pattern NOTICE = Pattern.compile(
        "(?i)^(?:your )?([a-z ]+?) (activated|has worn off|ability is refreshed|"
        + "duration: ?(\\d{1,4})s?|length: ?(\\d{1,4})s?|- ready|- (\\d{1,4}) seconds left)$");
    private static final Pattern PREPARATION = Pattern.compile(
        "(?i)^You (ready|lower) your (hoe|pickaxe|shovel|axe|sword|fists)$");
    private static final Pattern TIRED = Pattern.compile(
        "(?i)^You are too tired to use that ability again\\. \\((\\d{1,4})s\\)$");
    private static final Pattern FORMAT = Pattern.compile("§.|\\*|(?:[!.]+$)");
    record Clock(long start, long end, long ready, boolean confirmed, boolean exactEnd, boolean exactReady) {}
    record Row(Skill skill, boolean active, long remaining, long total, boolean estimate) {
        String time() {
            long seconds = (remaining + 999) / 1000;
            return (estimate ? "~" : "") + seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60;
        }
    }

    private final EnumMap<Skill, Clock> clocks = new EnumMap<>(Skill.class);
    private final EnumMap<Skill, Integer> observed = new EnumMap<>(Skill.class);
    private final EnumMap<Skill, Integer> lengths, cooldowns;
    private Tool armed;
    private long usedAt;
    private Skill hit;
    private long hitAt;

    McMmoTimers(EnumMap<Skill, Integer> lengths, EnumMap<Skill, Integer> cooldowns) {
        this.lengths = lengths;
        this.cooldowns = cooldowns;
    }

    int length(Skill s) { return lengths.getOrDefault(s, observed.getOrDefault(s, DEFAULT_ACTIVE)); }
    int cooldown(Skill s) { return cooldowns.getOrDefault(s, DEFAULT_COOLDOWN); }
    void reset() { clocks.clear(); observed.clear(); cancelUse(); }
    void clear(Skill skill) { clocks.remove(skill); if (armed == skill.tool) cancelUse(); }
    void cancelUse() { armed = null; hit = null; }

    void use(Tool tool, long now) {
        if (armed == tool && now - usedAt < 4000) return;
        armed = tool;
        usedAt = now;
        hit = null;
    }

    boolean prepared(Tool tool, long now) {
        return tool != null && armed == tool && now - usedAt <= 4000;
    }

    void contact(Skill skill, long now) {
        if (!prepared(skill.tool, now) || hit != null) return;
        hit = skill;
        hitAt = now;
        Clock c = clocks.get(skill);
        if (c == null || now >= c.ready) start(skill, now, false);
    }

    // Only associate a nearby activation sound or Haste jump with our own recent action.
    void signal(Tool tool, long now, int hasteTicks) {
        if (tool == null || tool != armed) return;
        Skill skill = hit;
        if (skill != null) {
            if (now - hitAt > 1500) return;
        } else {
            if (!prepared(tool, now) || tool == Tool.AXE) return;
            skill = primary(tool);
        }
        if (hasteTicks > 0 && tool != Tool.PICKAXE && tool != Tool.SHOVEL) return;
        start(skill, now, true);
        if (hasteTicks > 0 && hasteTicks <= MAX_ACTIVE * 20) {
            Clock c = clocks.get(skill);
            long end = now + hasteTicks * 50L;
            clocks.put(skill, new Clock(c.start, end, end + cooldown(skill) * 1000L, true, true, false));
            observed.put(skill, (hasteTicks + 19) / 20);
        }
    }

    private void start(Skill skill, long now, boolean confirmed) {
        Clock old = clocks.get(skill);
        if (old != null && now < old.end && old.confirmed) return;
        long start = old != null && now < old.end && now - old.start < 1500 ? old.start : now;
        long end = start + length(skill) * 1000L;
        clocks.put(skill, new Clock(start, end, end + cooldown(skill) * 1000L, confirmed, false, false));
    }

    private static Skill primary(Tool tool) {
        return switch (tool) {
            case HOE -> Skill.TERRA;
            case PICKAXE -> Skill.BREAKER;
            case SHOVEL -> Skill.DRILL;
            case AXE -> Skill.TREE;
            case SWORD -> Skill.STRIKES;
            case FISTS -> Skill.BERSERK;
        };
    }

    private void remaining(Skill skill, long now, int seconds) {
        if (seconds > MAX_COOLDOWN) return;
        if (seconds == 0) { clear(skill); return; }
        long ready = now + seconds * 1000L;
        Clock c = clocks.get(skill);
        if (c != null && now < c.end && c.confirmed && ready > c.end) {
            clocks.put(skill, new Clock(c.start, c.end, ready, true, c.exactEnd, true));
        } else clocks.put(skill, new Clock(now, now, ready, true, false, true));
    }

    void message(String raw, long now) {
        if (raw == null || raw.length() > 160) return;
        String line = FORMAT.matcher(raw.strip()).replaceAll("").strip();
        var prep = PREPARATION.matcher(line);
        if (prep.matches()) {
            Tool tool = Tool.valueOf(prep.group(2).toUpperCase(Locale.ROOT));
            if (prep.group(1).equalsIgnoreCase("ready")) use(tool, now);
            else if (armed == tool) {
                Clock c = hit == null ? null : clocks.get(hit);
                if (c != null && !c.confirmed && c.start == hitAt) clocks.remove(hit);
                cancelUse();
            }
            return;
        }
        var tired = TIRED.matcher(line);
        if (tired.matches()) {
            if (armed != null && (now - usedAt <= 1500 || (hit != null && now - hitAt <= 1500))) {
                if (hit != null || armed != Tool.AXE)
                    remaining(hit != null ? hit : primary(armed), now, Integer.parseInt(tired.group(1)));
                cancelUse();
            }
            return;
        }
        var m = NOTICE.matcher(line);
        if (!m.matches()) return;
        for (Skill s : Skill.values()) {
            if (!s.label.equalsIgnoreCase(m.group(1))) continue;
            String event = m.group(2).toLowerCase(Locale.ROOT);
            if (event.equals("activated")) start(s, now, true);
            else if (event.equals("has worn off")) {
                Clock c = clocks.get(s);
                if (c != null && c.confirmed && c.end > c.start && now - c.start >= 1000 && now - c.start <= MAX_ACTIVE * 1000L)
                    observed.put(s, Math.round((now - c.start) / 1000f));
                if (c == null || !c.exactReady)
                    clocks.put(s, new Clock(now, now, now + cooldown(s) * 1000L, true, false, false));
                else clocks.put(s, new Clock(now, now, c.ready, true, false, true));
                if (armed == s.tool) cancelUse();
            } else if (m.group(5) != null) remaining(s, now, Integer.parseInt(m.group(5)));
            else if (m.group(3) != null || m.group(4) != null) {
                int duration = Integer.parseInt(m.group(3) != null ? m.group(3) : m.group(4));
                if (duration > 0 && duration <= MAX_ACTIVE) observed.put(s, duration);
            } else clear(s);
            return;
        }
    }

    Row display(Tool held, long now, boolean showCooldown) {
        Skill active = null, waiting = null;
        for (var entry : clocks.entrySet()) {
            Skill s = entry.getKey();
            Clock c = entry.getValue();
            if (now < c.end) {
                if (s.tool == held || active == null) active = s;
            } else if (s.tool == held && now < c.ready && showCooldown
                    && (waiting == null || c.ready < clocks.get(waiting).ready)) waiting = s;
        }
        if (active != null) {
            Clock c = clocks.get(active);
            return new Row(active, true, c.end - now, c.end - c.start, !c.exactEnd);
        }
        if (waiting == null) return null;
        Clock c = clocks.get(waiting);
        return new Row(waiting, false, c.ready - now, c.ready - c.end, !c.exactReady);
    }
}
