package com.skyblocktoolkit;

public final class PackMenusTest {
    public static void main(String[] args) {
        checkEq("Return to Complex Gaming", PackMenus.cleanLabel("§aReturn to Complex Gaming"),
                "Legacy formatting stripped from server return button");
        checkEq("Come back soon!", PackMenus.cleanLabel("§dCome back soon!\uE001\uE002\uE003   \uE004\uE005"),
                "Legacy formatting, PUA icons, and trailing whitespace stripped");
        checkEq("", PackMenus.cleanLabel("\uE001\uE002"),
                "Pure PUA icon label cleans to empty string");
        checkEq("", PackMenus.cleanLabel("  \uE000\uF8FF \t "),
                "Whitespace and PUA bounds clean to empty string");
        checkEq("", PackMenus.cleanLabel(null),
                "Null label cleans to empty string");
        checkEq("Options...", PackMenus.cleanLabel("Options..."),
                "Standard label preserved");
        checkEq("Advancements", PackMenus.cleanLabel("Advancements"),
                "Standard short label preserved");
        checkEq("Player Reporting", PackMenus.cleanLabel("  Player\uE001   \tReporting  "),
                "Whitespace runs collapsed and trimmed");
        System.out.println("PASS: PackMenusTest cleanLabel strips formatting, PUA chars, and extra whitespace");
    }

    private static void checkEq(String expected, String actual, String msg) {
        if (!expected.equals(actual)) {
            throw new AssertionError(msg + " (expected: '" + expected + "', got: '" + actual + "')");
        }
    }
}
