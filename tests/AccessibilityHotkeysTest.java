package com.skyblocktoolkit;

import com.skyblocktoolkit.AccessibilityHotkeys.Action;
import com.skyblocktoolkit.AccessibilityHotkeys.Chord;
import com.skyblocktoolkit.AccessibilityHotkeys.Tracker;

public final class AccessibilityHotkeysTest {
    public static void main(String[] args) {
        testChordParseSerializeFormat();
        testTrackerPollAndReset();
        System.out.println("PASS: AccessibilityHotkeysTest");
    }

    private static void testChordParseSerializeFormat() {
        checkEq(Chord.UNBOUND, Chord.parse(null), "Null parses to UNBOUND");
        checkEq(Chord.UNBOUND, Chord.parse(""), "Empty string parses to UNBOUND");
        checkEq(Chord.UNBOUND, Chord.parse("   "), "Blank string parses to UNBOUND");
        checkEq("", Chord.UNBOUND.serialize(), "UNBOUND serializes to empty string");
        checkFalse(Chord.UNBOUND.isBound(), "UNBOUND is not bound");
        checkEq("Unbound", Chord.format(""), "Empty formats to Unbound");

        Chord single = Chord.parse("296");
        checkEq(new Chord(0, 296), single, "Single key F7 parses");
        checkTrue(single.isBound(), "Single key is bound");
        checkEq("296", single.serialize(), "Single key serializes");
        checkEq("F7", Chord.format("296"), "Single key formats to F7");

        Chord chordShift = Chord.parse("96+340");
        checkEq(new Chord(96, 340), chordShift, "Two-key chord parses");
        checkTrue(chordShift.isBound(), "Two-key chord is bound");
        checkEq("96+340", chordShift.serialize(), "Two-key chord serializes");
        checkEq("` + LShift", Chord.format("96+340"), "Two-key chord formats with LShift");
        checkEq("` + A", Chord.format("96+65"), "Two-key chord formats with A");

        // Key name formatting coverage
        checkEq("RShift", Chord.keyName(344), "RShift keyName");
        checkEq("LCtrl", Chord.keyName(341), "LCtrl keyName");
        checkEq("RCtrl", Chord.keyName(345), "RCtrl keyName");
        checkEq("LAlt", Chord.keyName(342), "LAlt keyName");
        checkEq("RAlt", Chord.keyName(346), "RAlt keyName");
        checkEq("Space", Chord.keyName(32), "Space keyName");
        checkEq("Tab", Chord.keyName(258), "Tab keyName");
        checkEq("0", Chord.keyName(48), "Digit 0 keyName");
        checkEq("9", Chord.keyName(57), "Digit 9 keyName");
        checkEq("F1", Chord.keyName(290), "F1 keyName");
        checkEq("F25", Chord.keyName(314), "F25 keyName");
        checkEq("-", Chord.keyName(45), "Minus keyName");
        checkEq("=", Chord.keyName(61), "Equal keyName");
        checkEq("[", Chord.keyName(91), "Left bracket keyName");
        checkEq("]", Chord.keyName(93), "Right bracket keyName");
        checkEq("\\", Chord.keyName(92), "Backslash keyName");
        checkEq(";", Chord.keyName(59), "Semicolon keyName");
        checkEq("'", Chord.keyName(39), "Apostrophe keyName");
        checkEq(",", Chord.keyName(44), "Comma keyName");
        checkEq(".", Chord.keyName(46), "Period keyName");
        checkEq("/", Chord.keyName(47), "Slash keyName");
        checkEq("Key 999", Chord.keyName(999), "Fallback keyName");

        // Malformed inputs
        for (String bad : new String[]{"abc", "-1", "0", "96+", "+340", "1+2+3", "0+340", "96+0", "96+abc", "-5+65"}) {
            checkEq(Chord.UNBOUND, Chord.parse(bad), "Malformed input '" + bad + "' parses to UNBOUND");
            checkEq("Unbound", Chord.format(bad), "Malformed input '" + bad + "' formats to Unbound");
        }
    }

    private static void testTrackerPollAndReset() {
        Tracker tracker = new Tracker();
        Chord single = Chord.parse("296");
        Chord chord = Chord.parse("96+340");

        // Single key rising edge, no repeat while held
        checkFalse(tracker.poll(Action.CROUCH, single, false, false), "Single key idle");
        checkTrue(tracker.poll(Action.CROUCH, single, false, true), "Single key rising edge fires");
        checkFalse(tracker.poll(Action.CROUCH, single, false, true), "Single key held does not repeat");
        checkFalse(tracker.poll(Action.CROUCH, single, false, false), "Single key release does not fire");
        checkTrue(tracker.poll(Action.CROUCH, single, false, true), "Single key second press fires");

        // Two-key chord requires holdKey down BEFORE trigger rising edge
        checkFalse(tracker.poll(Action.SPRINT, chord, false, true), "Trigger without holdKey does not fire");
        checkFalse(tracker.poll(Action.SPRINT, chord, true, true), "Pressing holdKey after trigger does not fire");
        checkFalse(tracker.poll(Action.SPRINT, chord, true, false), "Releasing trigger while holding does not fire");
        checkTrue(tracker.poll(Action.SPRINT, chord, true, true), "Repressing trigger while holding fires");
        checkFalse(tracker.poll(Action.SPRINT, chord, true, true), "Holding both keys does not repeat");
        checkFalse(tracker.poll(Action.SPRINT, chord, true, false), "Releasing trigger resets edge");
        checkTrue(tracker.poll(Action.SPRINT, chord, true, true), "Repressing trigger again while holding fires");

        // Independent per-action tracking
        checkTrue(tracker.poll(Action.ATTACK, single, false, true), "ATTACK fires independently");
        checkFalse(tracker.poll(Action.USE, Chord.UNBOUND, true, true), "UNBOUND never fires");

        // reset() clears state across all actions
        tracker.reset();
        checkTrue(tracker.poll(Action.CROUCH, single, false, true), "CROUCH fires after reset()");
        checkTrue(tracker.poll(Action.SPRINT, chord, true, true), "SPRINT fires after reset()");
        checkTrue(tracker.poll(Action.ATTACK, single, false, true), "ATTACK fires after reset()");
    }

    private static void checkTrue(boolean condition, String msg) {
        if (!condition) throw new AssertionError(msg);
    }

    private static void checkFalse(boolean condition, String msg) {
        if (condition) throw new AssertionError(msg);
    }

    private static void checkEq(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(msg + " (expected: '" + expected + "', got: '" + actual + "')");
        }
    }
}
