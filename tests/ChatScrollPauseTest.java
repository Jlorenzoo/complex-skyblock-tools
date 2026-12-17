package com.skyblocktoolkit.chat;

import java.util.ArrayList;
import java.util.List;

public final class ChatScrollPauseTest {
    private static void check(boolean value, String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }

    private static final class FakeChat implements ChatScrollPause.ScrollTarget {
        final List<Object> lines = new ArrayList<>();
        int scrollPos;
        boolean newMessageSinceScroll;
        int linesPerPage = 10;

        void seed(int count) {
            lines.clear();
            for (int i = 0; i < count; i++) {
                lines.add(new Object());
            }
        }

        /** Simulates vanilla ChatComponent.addMessageToDisplayQueue + 100-line eviction. */
        ChatScrollPause.AddedLines addVanillaMessage(int lineCount, boolean chatFocused) {
            Object prevHead = lines.isEmpty() ? null : lines.get(0);
            for (int i = 0; i < lineCount; i++) {
                if (chatFocused && scrollPos > 0) {
                    newMessageSinceScroll = true;
                    scrollChat(1);
                }
                lines.add(0, new Object());
            }
            while (lines.size() > 100) {
                lines.remove(lines.size() - 1);
            }
            return ChatScrollPause.countAddedLines(lines, prevHead);
        }

        void scrollChat(int delta) {
            scrollPos += delta;
            int max = Math.max(0, lines.size() - linesPerPage);
            if (scrollPos > max) {
                scrollPos = max;
            }
            if (scrollPos <= 0) {
                scrollPos = 0;
                newMessageSinceScroll = false;
            }
        }

        @Override
        public int scrollPos() {
            return scrollPos;
        }

        @Override
        public void setScrollPos(int pos) {
            this.scrollPos = pos;
        }

        @Override
        public void setNewMessageSinceScroll(boolean value) {
            this.newMessageSinceScroll = value;
        }

        @Override
        public int totalLines() {
            return lines.size();
        }

        @Override
        public int linesPerPage() {
            return linesPerPage;
        }
    }

    private static void testShiftLines() {
        ChatSelection sel = new ChatSelection();

        // Single-line shift within bounds.
        sel.setSelectionForTest(4, 2, 4, 9, false);
        sel.shiftLines(3, 50);
        check(sel.hasSelection() && sel.startLine() == 7 && sel.endLine() == 7 && sel.startChar() == 2 && sel.endChar() == 9,
                "single-line selection shifts up by added lines");

        // Multi-line shift within bounds (both drag directions).
        sel.setSelectionForTest(10, 5, 6, 12, false);
        sel.shiftLines(2, 100);
        check(sel.startLine() == 12 && sel.endLine() == 8 && sel.startChar() == 5 && sel.endChar() == 12,
                "multi-line selection shifts up cleanly");

        // Partial 100-line eviction when startLine > endLine (top clamped to 99, topChar reset to 0).
        sel.setSelectionForTest(98, 4, 95, 11, false);
        sel.shiftLines(3, 100);
        check(sel.hasSelection() && sel.startLine() == 99 && sel.endLine() == 98 && sel.startChar() == 0 && sel.endChar() == 11,
                "partial eviction clamps top line to 99 and preserves surviving lines");

        // Partial 100-line eviction in reverse direction (endLine > startLine).
        sel.setSelectionForTest(95, 11, 98, 4, false);
        sel.shiftLines(3, 100);
        check(sel.hasSelection() && sel.startLine() == 98 && sel.endLine() == 99 && sel.startChar() == 11 && sel.endChar() == 0,
                "reverse partial eviction clamps top endLine to 99 and clears topChar");

        // Full eviction of single-line selection at index 99.
        sel.setSelectionForTest(99, 1, 99, 8, false);
        sel.shiftLines(1, 100);
        check(!sel.hasSelection() && sel.startLine() == -1 && sel.endLine() == -1,
                "single-line pushed past 100-line cap is cleared");

        // Full eviction of multi-line selection.
        sel.setSelectionForTest(96, 1, 99, 8, false);
        sel.shiftLines(4, 100);
        check(!sel.hasSelection(), "multi-line selection pushed entirely past 100-line cap is cleared");

        // Full eviction when prevHead was evicted (e.g. >= 100 lines added at once).
        sel.setSelectionForTest(5, 1, 8, 4, false);
        sel.shiftLines(100, 100, true);
        check(!sel.hasSelection(), "selection clears when prevHead is evicted");
    }

    private static void testCountAddedLinesAnd100Cap() {
        FakeChat chat = new FakeChat();
        Object prevHead = null;
        chat.lines.add(0, new Object());
        var first = ChatScrollPause.countAddedLines(chat.lines, prevHead);
        check(first.added() == 1 && !first.prevHeadEvicted(), "empty -> 1 line");

        chat.seed(100);
        Object oldHead = chat.lines.get(0);
        for (int i = 0; i < 4; i++) {
            chat.lines.add(0, new Object());
            chat.lines.remove(chat.lines.size() - 1);
        }
        var partialEvict = ChatScrollPause.countAddedLines(chat.lines, oldHead);
        check(partialEvict.added() == 4 && !partialEvict.prevHeadEvicted(), "100-line cap still finds prevHead at index 4");

        Object evictedHead = chat.lines.get(0);
        for (int i = 0; i < 100; i++) {
            chat.lines.add(0, new Object());
            chat.lines.remove(chat.lines.size() - 1);
        }
        var fullEvict = ChatScrollPause.countAddedLines(chat.lines, evictedHead);
        check(fullEvict.added() == 100 && fullEvict.prevHeadEvicted(), "100-line burst marks prevHeadEvicted");
    }

    private static void testPauseLockAndNoDoubleIncrement() {
        ChatScrollPause pause = new ChatScrollPause();
        ChatSelection sel = new ChatSelection();
        FakeChat chat = new FakeChat();
        chat.seed(20); // linesPerPage = 10 -> maxScroll = 10

        // Hover at live bottom (scrollPos == 0) enters pause with manualScroll = false.
        pause.updatePauseState(true, true, false, false, true, chat);
        check(pause.isPaused() && !pause.isManualScroll(), "hover at bottom pauses without manualScroll");

        // Incoming 3-line message while scrollPos == 0: vanilla does NOT auto-advance.
        int prevScroll = chat.scrollPos();
        var added3 = chat.addVanillaMessage(3, true);
        check(chat.scrollPos() == 0, "vanilla keeps scrollPos at 0");
        pause.onLinesAdded(added3.added(), added3.prevHeadEvicted(), prevScroll, chat, sel);
        check(chat.scrollPos() == 3 && chat.newMessageSinceScroll && pause.pausedNewMessages() == 1,
                "pause lock advances scrollPos from 0 to 3 and sets newMessageSinceScroll");

        // Second incoming 2-line message while paused: prevScroll == 3, so vanilla ALREADY auto-advances to 5.
        prevScroll = chat.scrollPos();
        var added2 = chat.addVanillaMessage(2, true);
        check(chat.scrollPos() == 5, "vanilla already scrolled to 5");
        pause.onLinesAdded(added2.added(), added2.prevHeadEvicted(), prevScroll, chat, sel);
        check(chat.scrollPos() == 5 && pause.pausedNewMessages() == 2,
                "must NOT double-increment scrollPos when vanilla already scrolled");

        // Leaving pause when !manualScroll snaps back to live bottom.
        pause.updatePauseState(true, true, false, false, false, chat);
        check(!pause.isPaused() && chat.scrollPos() == 0 && !chat.newMessageSinceScroll && pause.pausedNewMessages() == 0,
                "leaving pause with !manualScroll snaps back to bottom");
    }

    private static void testBelowOnePageDoesNotLock() {
        ChatScrollPause pause = new ChatScrollPause();
        ChatSelection sel = new ChatSelection();
        FakeChat chat = new FakeChat();
        chat.seed(4); // linesPerPage = 10 -> maxScroll = 0

        pause.updatePauseState(true, true, false, false, true, chat);
        int prevScroll = chat.scrollPos();
        var added = chat.addVanillaMessage(2, true);
        pause.onLinesAdded(added.added(), added.prevHeadEvicted(), prevScroll, chat, sel);
        check(chat.scrollPos() == 0 && !chat.newMessageSinceScroll && pause.pausedNewMessages() == 0,
                "scrollPos stays 0 when total lines fit within one page");
    }

    private static void testManualScrollPreservedAndReset() {
        ChatScrollPause pause = new ChatScrollPause();
        ChatSelection sel = new ChatSelection();
        FakeChat chat = new FakeChat();
        chat.seed(30);

        // User scrolls up manually via mouse wheel, then hovers/selects.
        chat.scrollChat(6);
        pause.onMouseScrolled(chat);
        check(pause.isManualScroll(), "scrolling up sets manualScroll");

        pause.updatePauseState(true, true, false, false, true, chat);
        check(pause.isPaused() && pause.isManualScroll(), "entering pause while scrolled up preserves manualScroll");

        int prevScroll = chat.scrollPos();
        var added = chat.addVanillaMessage(1, true);
        pause.onLinesAdded(added.added(), added.prevHeadEvicted(), prevScroll, chat, sel);
        check(chat.scrollPos() == 7 && pause.pausedNewMessages() == 1, "scroll stays locked on incoming message");

        // Cursor leaves chat area: manualScroll keeps scrollPos at 7!
        pause.updatePauseState(true, true, false, false, false, chat);
        check(!pause.isPaused() && chat.scrollPos() == 7 && pause.isManualScroll(),
                "leaving pause preserves manualScroll position");

        // Scrolling back to 0 clears manualScroll and pausedNewMessages.
        chat.scrollChat(-7);
        pause.onMouseScrolled(chat);
        check(!pause.isManualScroll() && pause.pausedNewMessages() == 0 && chat.scrollPos() == 0,
                "scrolling back to 0 clears manualScroll and pausedNewMessages");
    }

    private static void testSelectionPinnedAndPillClickAndScreenClose() {
        ChatScrollPause pause = new ChatScrollPause();
        ChatSelection sel = new ChatSelection();
        FakeChat chat = new FakeChat();
        chat.seed(25);

        // User selects line 2..4 while hovering.
        sel.setSelectionForTest(4, 1, 2, 7, false);
        pause.updatePauseState(true, true, false, sel.hasSelection(), true, chat);

        int prevScroll = chat.scrollPos();
        var added = chat.addVanillaMessage(2, true);
        pause.onLinesAdded(added.added(), added.prevHeadEvicted(), prevScroll, chat, sel);
        check(sel.startLine() == 6 && sel.endLine() == 4 && chat.scrollPos() == 2 && pause.pausedNewMessages() == 1,
                "selection shifts with added lines while chat pauses");

        // Cursor leaves chat area while selection still active: stays paused!
        pause.updatePauseState(true, true, false, sel.hasSelection(), false, chat);
        check(pause.isPaused() && chat.scrollPos() == 2, "active selection keeps chat paused even after cursor leaves");

        // Clicking pill clears selection and jumps to live bottom.
        check(ChatScrollPause.pillLabel(1).equals("Chat paused \u00b7 1 new  \u2193"), "pill label format");
        pause.onPillClicked(chat, sel);
        check(!sel.hasSelection() && chat.scrollPos() == 0 && !chat.newMessageSinceScroll
                && !pause.isPaused() && !pause.isManualScroll() && pause.pausedNewMessages() == 0,
                "pill click clears selection and snaps to live bottom");

        // Screen close clears selection and resets pause state (snapping to 0 if !manualScroll).
        sel.setSelectionForTest(3, 0, 3, 5, true);
        pause.updatePauseState(true, true, true, sel.hasSelection(), true, chat);
        prevScroll = chat.scrollPos();
        var added2 = chat.addVanillaMessage(2, true);
        pause.onLinesAdded(added2.added(), added2.prevHeadEvicted(), prevScroll, chat, sel);
        check(chat.scrollPos() == 2, "paused before screen close");

        pause.onScreenClosed(chat, sel);
        check(!sel.hasSelection() && !sel.isDragging() && chat.scrollPos() == 0 && !chat.newMessageSinceScroll
                && !pause.isPaused() && !pause.isManualScroll() && pause.pausedNewMessages() == 0,
                "screen close clears selection and resets pause state");
    }

    public static void main(String[] args) {
        testShiftLines();
        testCountAddedLinesAnd100Cap();
        testPauseLockAndNoDoubleIncrement();
        testBelowOnePageDoesNotLock();
        testManualScrollPreservedAndReset();
        testSelectionPinnedAndPillClickAndScreenClose();
        System.out.println("PASS: chat scroll pause, selection shifting, 100-line eviction, manual scroll, and pill resume");
    }
}
