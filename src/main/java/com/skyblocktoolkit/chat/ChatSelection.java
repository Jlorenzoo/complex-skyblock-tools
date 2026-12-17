package com.skyblocktoolkit.chat;

import com.skyblocktoolkit.ToolkitConfig;
import com.skyblocktoolkit.ToolkitMod;
import com.skyblocktoolkit.ToolkitTheme;
import com.skyblocktoolkit.mixin.ChatComponentAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Native chat text selection engine for Skyblock Toolkit.
 * Handles screen-to-chat coordinate translation, character metrics,
 * word/line selection gestures and clipboard copying.
 */
public class ChatSelection {
    private static final long MULTI_CLICK_INTERVAL_MS = 350L;
    private static final double MULTI_CLICK_MAX_DISTANCE = 8.0;

    private int startLine = -1;
    private int endLine = -1;
    private int startChar = 0;
    private int endChar = 0;
    private boolean dragging = false;

    private long lastClickTime = 0L;
    private double lastClickX = 0.0;
    private double lastClickY = 0.0;
    private int clickCount = 0;
    private long lastCopyTime = 0L;

    public record LineMetrics(List<Integer> codePoints, List<Style> styles, float[] cumulativeWidth) {
        public int charCount() {
            return codePoints.size();
        }

        public float widthTo(int idx) {
            return cumulativeWidth[Mth.clamp(idx, 0, codePoints.size())];
        }
    }

    public static LineMetrics buildMetrics(FormattedCharSequence content, Font font) {
        List<Integer> codePoints = new ArrayList<>();
        List<Style> styles = new ArrayList<>();
        content.accept((index, style, cp) -> {
            codePoints.add(cp);
            styles.add(style);
            return true;
        });

        float[] cumulative = new float[codePoints.size() + 1];
        for (int i = 0; i < codePoints.size(); i++) {
            float width = font.getSplitter().stringWidth(FormattedCharSequence.codepoint(codePoints.get(i), styles.get(i)));
            cumulative[i + 1] = cumulative[i] + width;
        }
        return new LineMetrics(codePoints, styles, cumulative);
    }

    public static int charIndexAtX(LineMetrics metrics, double localX) {
        int count = metrics.charCount();
        for (int i = 0; i < count; i++) {
            float mid = (metrics.cumulativeWidth()[i] + metrics.cumulativeWidth()[i + 1]) / 2.0f;
            if (localX < (double) mid) {
                return i;
            }
        }
        return count;
    }

    public boolean hasSelection() {
        return startLine >= 0 && endLine >= 0 && (startLine != endLine || startChar != endChar);
    }

    public void clear() {
        startLine = -1;
        endLine = -1;
        startChar = 0;
        endChar = 0;
        dragging = false;
    }

    public boolean isDragging() {
        return dragging;
    }

    public void stopDragging() {
        dragging = false;
    }

    public int startLine() {
        return startLine;
    }

    public int endLine() {
        return endLine;
    }

    public int startChar() {
        return startChar;
    }

    public int endChar() {
        return endChar;
    }

    public void setSelectionForTest(int startLine, int startChar, int endLine, int endChar, boolean dragging) {
        this.startLine = startLine;
        this.startChar = startChar;
        this.endLine = endLine;
        this.endChar = endChar;
        this.dragging = dragging;
    }

    /** Shifts line indices upward when new lines are prepended to trimmedMessages, clearing evicted selections. */
    public void shiftLines(int added, int maxLines) {
        shiftLines(added, maxLines, false);
    }

    public void shiftLines(int added, int maxLines, boolean prevHeadEvicted) {
        if (added <= 0) {
            return;
        }
        if (prevHeadEvicted || maxLines <= 0 || added >= maxLines || startLine < 0 || endLine < 0) {
            clear();
            return;
        }
        int nextStart = startLine + added;
        int nextEnd = endLine + added;
        int lo = Math.min(nextStart, nextEnd);
        if (lo >= maxLines) {
            clear();
            return;
        }
        if (nextStart >= maxLines) {
            nextStart = maxLines - 1;
            if (startLine >= endLine) {
                startChar = 0;
            }
        }
        if (nextEnd >= maxLines) {
            nextEnd = maxLines - 1;
            if (endLine > startLine) {
                endChar = 0;
            }
        }
        startLine = nextStart;
        endLine = nextEnd;
        if (!dragging && !hasSelection()) {
            clear();
        }
    }

    public boolean isHoveringChatLines(Minecraft mc, double screenX, double screenY) {
        if (!isInChatArea(mc, screenX, screenY)) {
            return false;
        }
        ChatComponent chat = mc.gui.hud.getChat();
        List<GuiMessage.Line> lines = ((ChatComponentAccessor) chat).toolkit$getTrimmedMessages();
        if (lines.isEmpty()) {
            return false;
        }
        int scroll = ((ChatComponentAccessor) chat).toolkit$getChatScrollbarPos();
        int visibleLines = Math.min(Math.max(0, lines.size() - scroll), chat.getLinesPerPage());
        if (visibleLines <= 0) {
            return false;
        }
        double scale = mc.options.chatScale().get();
        int entryHeight = (int) (9.0 * ((Double) mc.options.chatLineSpacing().get() + 1.0));
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        double chatBottom = (double) (screenHeight - 40);
        double chatTop = chatBottom - (double) visibleLines * (double) entryHeight * scale;
        return screenY >= chatTop && screenY < chatBottom;
    }

    public int copiedCueWidth(Font font) {
        long elapsed = Util.getMillis() - lastCopyTime;
        if (lastCopyTime <= 0L || elapsed < 0L || elapsed >= 1200L) {
            return 0;
        }
        float alpha = elapsed < 800L ? 1.0f : 1.0f - (elapsed - 800L) / 400.0f;
        if (Math.round(0xF4 * alpha) < 8) {
            return 0;
        }
        return 12 + ToolkitTheme.textWidth(font, "Copied") + 6;
    }

    public int screenYToLineIndex(Minecraft mc, double screenY) {
        double scale = mc.options.chatScale().get();
        double spacing = mc.options.chatLineSpacing().get();
        int entryHeight = (int) (9.0 * (spacing + 1.0));
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int chatBottomLocal = Mth.floor((float) (screenHeight - 40) / (float) scale);
        double localY = screenY / scale;
        int displayIdx = (int) Math.floor(((double) chatBottomLocal - localY) / (double) entryHeight);
        int scroll = ((ChatComponentAccessor) mc.gui.hud.getChat()).toolkit$getChatScrollbarPos();
        return displayIdx + scroll;
    }

    public double screenXToLocalX(Minecraft mc, double screenX) {
        double scale = mc.options.chatScale().get();
        return screenX / scale - 4.0;
    }

    public boolean isInChatArea(Minecraft mc, double screenX, double screenY) {
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        if (screenY >= (double) (screenHeight - 40)) {
            return false;
        }
        double scale = mc.options.chatScale().get();
        int chatWidthScreen = (int) ((double) ChatComponent.getWidth((Double) mc.options.chatWidth().get()) * scale);
        return screenX >= 0.0 && screenX <= (double) (chatWidthScreen + 8);
    }

    private static boolean isWordChar(int codePoint) {
        return !Character.isWhitespace(codePoint) && !Character.isISOControl(codePoint);
    }

    public void onMouseClicked(Minecraft mc, Font font, double screenX, double screenY, boolean doubleClickDetected) {
        if (!isInChatArea(mc, screenX, screenY)) {
            clear();
            return;
        }

        long now = Util.getMillis();
        double dist = Math.hypot(screenX - lastClickX, screenY - lastClickY);
        if (now - lastClickTime <= MULTI_CLICK_INTERVAL_MS && dist <= MULTI_CLICK_MAX_DISTANCE) {
            clickCount++;
        } else {
            clickCount = 1;
        }
        lastClickTime = now;
        lastClickX = screenX;
        lastClickY = screenY;

        List<GuiMessage.Line> lines = ((ChatComponentAccessor) mc.gui.hud.getChat()).toolkit$getTrimmedMessages();
        int lineIdx = screenYToLineIndex(mc, screenY);
        if (lineIdx < 0 || lineIdx >= lines.size()) {
            clear();
            return;
        }

        LineMetrics metrics = buildMetrics(lines.get(lineIdx).content(), font);
        int charIdx = charIndexAtX(metrics, screenXToLocalX(mc, screenX));

        // Triple click: select full line
        if (clickCount >= 3) {
            startLine = lineIdx;
            endLine = lineIdx;
            startChar = 0;
            endChar = metrics.charCount();
            dragging = false;
            return;
        }

        // Double click: select word
        if ((clickCount == 2 || doubleClickDetected) && ToolkitConfig.get().wordSelect) {
            int left = Mth.clamp(charIdx, 0, metrics.charCount());
            int right = left;

            while (left > 0 && isWordChar(metrics.codePoints().get(left - 1))) {
                left--;
            }
            while (right < metrics.charCount() && isWordChar(metrics.codePoints().get(right))) {
                right++;
            }

            if (left != right) {
                startLine = lineIdx;
                endLine = lineIdx;
                startChar = left;
                endChar = right;
                dragging = false;
                return;
            }
        }

        // Single click: start drag anchor
        startLine = lineIdx;
        endLine = lineIdx;
        startChar = charIdx;
        endChar = charIdx;
        dragging = true;
    }

    public void onMouseDragged(Minecraft mc, Font font, double screenX, double screenY) {
        if (!dragging) {
            return;
        }
        List<GuiMessage.Line> lines = ((ChatComponentAccessor) mc.gui.hud.getChat()).toolkit$getTrimmedMessages();
        if (lines.isEmpty()) {
            return;
        }

        int lineIdx = Mth.clamp(screenYToLineIndex(mc, screenY), 0, lines.size() - 1);
        LineMetrics metrics = buildMetrics(lines.get(lineIdx).content(), font);
        endLine = lineIdx;
        endChar = charIndexAtX(metrics, screenXToLocalX(mc, screenX));
    }

    public boolean copySelection(Minecraft mc, Font font) {
        if (!hasSelection()) {
            return false;
        }

        List<GuiMessage.Line> lines = ((ChatComponentAccessor) mc.gui.hud.getChat()).toolkit$getTrimmedMessages();
        if (lines.isEmpty()) {
            return false;
        }

        int lo = Mth.clamp(Math.min(startLine, endLine), 0, lines.size() - 1);
        int hi = Mth.clamp(Math.max(startLine, endLine), 0, lines.size() - 1);
        int topChar = startLine >= endLine ? startChar : endChar;
        int bottomChar = startLine >= endLine ? endChar : startChar;

        if (hi == lo) {
            int a = Math.min(topChar, bottomChar);
            int b = Math.max(topChar, bottomChar);
            topChar = a;
            bottomChar = b;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = hi; i >= lo; i--) {
            LineMetrics metrics = buildMetrics(lines.get(i).content(), font);
            int from = (i == hi) ? Mth.clamp(topChar, 0, metrics.charCount()) : 0;
            int to = (i == lo) ? Mth.clamp(bottomChar, 0, metrics.charCount()) : metrics.charCount();

            for (int c = from; c < to; c++) {
                sb.appendCodePoint(metrics.codePoints().get(c));
            }

            if (i > lo) {
                sb.append(lines.get(i).endOfEntry() ? "\n" : " ");
            }
        }

        if (sb.length() > 0) {
            mc.keyboardHandler.setClipboard(sb.toString());
            lastCopyTime = Util.getMillis();
            return true;
        }
        return false;
    }

    public void render(GuiGraphicsExtractor graphics, Font font, Minecraft mc) {
        if (!ToolkitConfig.get().chatEnabled) {
            return;
        }

        int screenHeight = mc.getWindow().getGuiScaledHeight();
        if (hasSelection()) {
            ChatComponent chat = mc.gui.hud.getChat();
            List<GuiMessage.Line> lines = ((ChatComponentAccessor) chat).toolkit$getTrimmedMessages();
            if (!lines.isEmpty()) {
                int scroll = ((ChatComponentAccessor) chat).toolkit$getChatScrollbarPos();
                float scale = (float) (double) mc.options.chatScale().get();
                int entryHeight = (int) (9.0 * ((Double) mc.options.chatLineSpacing().get() + 1.0));
                int chatBottomLocal = Mth.floor((float) (screenHeight - 40) / scale);
                int linesPerPage = chat.getLinesPerPage();
                int maxWidth = Mth.ceil((float) ChatComponent.getWidth((Double) mc.options.chatWidth().get()) / scale);

                int lo = Math.min(startLine, endLine);
                int hi = Math.max(startLine, endLine);
                int topChar = startLine >= endLine ? startChar : endChar;
                int bottomChar = startLine >= endLine ? endChar : startChar;

                if (hi == lo) {
                    int a = Math.min(topChar, bottomChar);
                    int b = Math.max(topChar, bottomChar);
                    topChar = a;
                    bottomChar = b;
                }

                int highlightColor = ToolkitConfig.get().highlightColor();

                graphics.pose().pushMatrix();
                graphics.pose().scale(scale, scale);
                graphics.pose().translate(4.0f, 0.0f);

                for (int idx = lo; idx <= hi; idx++) {
                    if (idx < 0 || idx >= lines.size()) {
                        continue;
                    }
                    int displayIdx = idx - scroll;
                    if (displayIdx < 0 || displayIdx >= linesPerPage) {
                        continue;
                    }

                    int entryBottom = chatBottomLocal - displayIdx * entryHeight;
                    int entryTop = entryBottom - entryHeight;

                    float xStart;
                    float xEnd;

                    LineMetrics metrics = buildMetrics(lines.get(idx).content(), font);
                    if (hi == lo) {
                        xStart = metrics.widthTo(topChar);
                        xEnd = metrics.widthTo(bottomChar);
                    } else if (idx == hi) {
                        xStart = metrics.widthTo(topChar);
                        xEnd = maxWidth + 8;
                    } else if (idx == lo) {
                        xStart = -4.0f;
                        xEnd = metrics.widthTo(bottomChar);
                    } else {
                        xStart = -4.0f;
                        xEnd = maxWidth + 8;
                    }

                    graphics.fill((int) xStart, entryTop, (int) xEnd, entryBottom, highlightColor);
                }

                graphics.pose().popMatrix();
            }
        }

        ToolkitMod.renderCopiedCue(graphics, font, 4, screenHeight - 31, lastCopyTime, false);
    }
}
