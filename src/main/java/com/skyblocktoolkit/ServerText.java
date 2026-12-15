package com.skyblocktoolkit;

import java.util.regex.Pattern;

/** Shared normalization for frequent scoreboard, action bar and system messages. */
public final class ServerText {
    private static final Pattern SECTION_CODE = Pattern.compile("§.");
    private static final Pattern EXTRA_WHITESPACE = Pattern.compile("\\s+");

    private ServerText() {}

    public static String plain(String line) {
        return line.indexOf('§') < 0 ? line : SECTION_CODE.matcher(line).replaceAll("");
    }

    public static String compact(String line) {
        return EXTRA_WHITESPACE.matcher(line).replaceAll(" ");
    }
}
