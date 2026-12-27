package com.skyblocktoolkit;

import java.util.EnumMap;
import static com.skyblocktoolkit.McMmoTimers.Skill.*;
import static com.skyblocktoolkit.McMmoTimers.Tool.*;

public final class McMmoTimersTest {
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    public static void main(String[] args) {
        var lengths = new EnumMap<McMmoTimers.Skill,Integer>(McMmoTimers.Skill.class);
        var cooldowns = new EnumMap<McMmoTimers.Skill,Integer>(McMmoTimers.Skill.class);
        var t = new McMmoTimers(lengths, cooldowns);
        t.message("Alex has used Green Terra!", 0);
        t.message("Super Breaker has worn off for Alex", 0);
        t.message("[Member] Alex: **GREEN TERRA ACTIVATED**", 0);
        t.message("Green Terra Duration: 9999999999999999999", 0);
        t.signal(HOE, 0, 0);
        t.contact(TERRA, 0);
        check(t.display(HOE, 0, true) == null, "No other player, sound or plain harvest");
        t.message("You ready your hoe.", 1);
        t.contact(TERRA, 2);
        t.message("You lower your Hoe.", 3);
        check(t.display(HOE, 4, true) == null, "Rejected preparation cancels a speculative timer");
        t.use(HOE, 10);
        t.contact(BREAKER, 12);
        t.contact(TERRA, 4011);
        check(t.display(HOE, 4011, true) == null, "Wrong tool or late contact");
        t.message("Green Terra Duration: 9s", 4500);
        t.use(HOE, 5000);
        t.contact(TERRA, 6000);
        t.contact(TERRA, 6800);
        check(t.display(PICKAXE, 7000, true).time().equals("~0:08"), "Estimated, once, survives switch");
        check(t.display(PICKAXE, 15000, true) == null, "Hide other cooldowns");
        check(t.display(HOE, 15000, true).time().equals("~4:00"), "Cooldown starts after active");
        check(t.display(HOE, 15000, false) == null, "Cooldown toggle");
        t.use(HOE, 16000);
        t.contact(TERRA, 16100);
        check(!t.display(HOE, 16100, true).active(), "Cooldown blocks repeat");
        t.message("You are too tired to use that ability again. (17s)", 16200);
        check(t.display(HOE, 16200, true).time().equals("0:17"), "Server correction");
        check(t.display(HOE, 33200, true) == null, "Expires");
        t.message("§a**GREEN TERRA ACTIVATED**", 34000);
        t.message("**Green Terra has worn off**", 40000);
        check(t.length(TERRA) == 6, "Learn confirmed length");
        t.message("Your Green Terra ability is refreshed!", 41000);
        check(t.display(HOE, 41000, true) == null, "Ready clears");
        t.use(PICKAXE, 42000);
        t.contact(BREAKER, 42100);
        t.signal(PICKAXE, 42200, 240);
        check(t.display(PICKAXE, 42200, true).time().equals("0:12"), "Observed Haste");
        t.message("Super Breaker - 45 seconds left", 43200);
        check(t.display(PICKAXE, 54200, true).time().equals("0:34"), "Known remaining includes active");
        t.message("Super Breaker - Ready!", 55000);
        check(t.display(PICKAXE, 55000, true) == null, "Server ready list");
        t.reset();
        check(t.length(TERRA) == 22 && t.display(HOE, 56000, true) == null, "Disconnect clears observations");
        for (var skill : McMmoTimers.Skill.values()) {
            lengths.put(skill, 7);
            cooldowns.put(skill, 90);
            t.use(skill.tool, 0);
            t.contact(skill, 500);
            check(t.display(skill.tool, 501, false).skill() == skill, "Skill-specific use");
            check(t.display(skill.tool, 7500, true).time().equals("~1:30"), "Custom recovery");
            t.clear(skill);
        }
        System.out.println("mcMMO timers passed");
    }
}
