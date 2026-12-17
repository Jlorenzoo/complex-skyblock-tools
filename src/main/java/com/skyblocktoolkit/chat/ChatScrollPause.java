package com.skyblocktoolkit.chat;

import com.moneybooster.BoosterHudOverlay;
import com.skyblocktoolkit.ToolkitConfig;
import com.skyblocktoolkit.ToolkitTheme;
import com.skyblocktoolkit.mixin.ChatComponentAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;

/**
 * Coordinates automatic chat scroll-locking while the user hovers, drags, or keeps
 * a text selection in ChatScreen, preserving manual mouse-wheel scrolling.
 */
public final class ChatScrollPause {
    public static final ChatScrollPause INSTANCE = new ChatScrollPause();

    /** Minimal abstraction over ChatComponent scroll state for unit-testable state transitions. */
    public interface ScrollTarget {
        int scrollPos();

        void setScrollPos(int pos);

        void setNewMessageSinceScroll(boolean value);

        int totalLines();

        int linesPerPage();
    }

    public record AddedLines(int added, boolean prevHeadEvicted) {}

    private boolean paused;
    private boolean manualScroll;
    private int pausedNewMessages;
    private ChatSelection activeSelection;

    private int pillX;
    private int pillY;
    private int pillW;
    private int pillH;
    private boolean pillVisible;

    public ChatScrollPause() {}

    /** Computes how many lines were prepended to {@code lines} since {@code prevHead}. */
    public static <T> AddedLines countAddedLines(List<T> lines, T prevHead) {
        int size = lines.size();
        if (size == 0) {
            return new AddedLines(0, prevHead != null);
        }
        if (prevHead == null) {
            return new AddedLines(size, false);
        }
        for (int i = 0; i < size; i++) {
            if (lines.get(i) == prevHead) {
                return new AddedLines(i, false);
            }
        }
        return new AddedLines(size, true);
    }

    public static ScrollTarget forComponent(ChatComponent chat) {
        if (chat == null) {
            return null;
        }
        return new ScrollTarget() {
            @Override
            public int scrollPos() {
                return ((ChatComponentAccessor) chat).toolkit$getChatScrollbarPos();
            }

            @Override
            public void setScrollPos(int pos) {
                ((ChatComponentAccessor) chat).toolkit$setChatScrollbarPos(pos);
            }

            @Override
            public void setNewMessageSinceScroll(boolean value) {
                ((ChatComponentAccessor) chat).toolkit$setNewMessageSinceScroll(value);
            }

            @Override
            public int totalLines() {
                return ((ChatComponentAccessor) chat).toolkit$getTrimmedMessages().size();
            }

            @Override
            public int linesPerPage() {
                return chat.getLinesPerPage();
            }
        };
    }

    public static String pillLabel(int newMessages) {
        return "Chat paused \u00b7 " + newMessages + " new  \u2193";
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isManualScroll() {
        return manualScroll;
    }

    public int pausedNewMessages() {
        return pausedNewMessages;
    }

    public boolean isPillVisible() {
        return pillVisible && pausedNewMessages > 0;
    }

    public boolean isPillHovered(double mouseX, double mouseY) {
        return isPillVisible()
                && mouseX >= pillX && mouseX < pillX + pillW
                && mouseY >= pillY && mouseY < pillY + pillH;
    }

    public void attachSelection(ChatSelection selection) {
        this.activeSelection = selection;
    }

    public void updatePauseState(boolean enabled, boolean screenOpen, boolean dragging, boolean hasSelection, boolean hovering, ScrollTarget target) {
        if (!enabled || !screenOpen) {
            if (paused) {
                paused = false;
                if (!manualScroll && target != null && target.scrollPos() > 0) {
                    target.setScrollPos(0);
                    target.setNewMessageSinceScroll(false);
                }
                if (!manualScroll) {
                    pausedNewMessages = 0;
                    pillVisible = false;
                }
            }
            if (!screenOpen) {
                manualScroll = false;
                pausedNewMessages = 0;
                pillVisible = false;
            }
            return;
        }

        boolean shouldPause = dragging || hasSelection || hovering;
        if (shouldPause && !paused) {
            paused = true;
            manualScroll = target != null && target.scrollPos() > 0;
        } else if (!shouldPause && paused) {
            paused = false;
            if (!manualScroll) {
                if (target != null && target.scrollPos() > 0) {
                    target.setScrollPos(0);
                    target.setNewMessageSinceScroll(false);
                }
                pausedNewMessages = 0;
                pillVisible = false;
            }
        }
    }

    public void onLinesAdded(int added, boolean prevHeadEvicted, int prevScroll, ScrollTarget target) {
        onLinesAdded(added, prevHeadEvicted, prevScroll, target, activeSelection);
    }

    public void onLinesAdded(int added, boolean prevHeadEvicted, int prevScroll, ScrollTarget target, ChatSelection selection) {
        if (added <= 0 && !prevHeadEvicted) {
            return;
        }
        if (selection != null && target != null) {
            selection.shiftLines(added, target.totalLines(), prevHeadEvicted);
        } else if (selection != null && prevHeadEvicted) {
            selection.clear();
        }
        if (!paused || target == null || added <= 0) {
            return;
        }

        int currentScroll = target.scrollPos();
        int maxScroll = Math.max(0, target.totalLines() - target.linesPerPage());
        if (currentScroll == prevScroll) {
            int targetScroll = Math.min(prevScroll + added, maxScroll);
            if (targetScroll > currentScroll) {
                target.setScrollPos(targetScroll);
                target.setNewMessageSinceScroll(true);
            }
            if (targetScroll > 0) {
                pausedNewMessages++;
            }
        } else if (currentScroll > 0) {
            pausedNewMessages++;
        }
    }

    public void onMouseScrolled(ScrollTarget target) {
        if (target == null) {
            return;
        }
        int pos = target.scrollPos();
        if (pos > 0) {
            manualScroll = true;
        } else {
            manualScroll = false;
            pausedNewMessages = 0;
            pillVisible = false;
        }
    }

    public void onPillClicked(ScrollTarget target, ChatSelection selection) {
        if (selection != null) {
            selection.clear();
        }
        if (target != null) {
            target.setScrollPos(0);
            target.setNewMessageSinceScroll(false);
        }
        manualScroll = false;
        pausedNewMessages = 0;
        paused = false;
        pillVisible = false;
    }

    public void onScreenClosed(ScrollTarget target, ChatSelection selection) {
        if (selection != null) {
            selection.clear();
        }
        if (!manualScroll && target != null && target.scrollPos() > 0) {
            target.setScrollPos(0);
            target.setNewMessageSinceScroll(false);
        }
        if (activeSelection == selection) {
            activeSelection = null;
        }
        paused = false;
        manualScroll = false;
        pausedNewMessages = 0;
        pillVisible = false;
    }

    public void onMessagesCleared() {
        if (activeSelection != null) {
            activeSelection.clear();
        }
        paused = false;
        manualScroll = false;
        pausedNewMessages = 0;
        pillVisible = false;
    }

    public void reset() {
        activeSelection = null;
        paused = false;
        manualScroll = false;
        pausedNewMessages = 0;
        pillX = 0;
        pillY = 0;
        pillW = 0;
        pillH = 0;
        pillVisible = false;
    }

    public void renderPill(GuiGraphicsExtractor graphics, Font font, Minecraft mc, int mouseX, int mouseY, int copiedCueWidth) {
        if (!ToolkitConfig.get().chatEnabled || !ToolkitConfig.get().chatPauseOnSelect || pausedNewMessages <= 0) {
            pillVisible = false;
            return;
        }
        String label = pillLabel(pausedNewMessages);
        int textW = ToolkitTheme.textWidth(font, label);
        int w = 12 + textW + 6;
        int h = 14;
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int anchorX = copiedCueWidth > 0 ? 4 + copiedCueWidth + 4 : 4;
        int x = Math.clamp(anchorX, 4, Math.max(4, graphics.guiWidth() - w - 4));
        int y = Math.clamp(screenHeight - 31, 4, Math.max(4, graphics.guiHeight() - h - 4));
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = hovered ? 0xEC13161E : 0xE40B0D12;
        int border = hovered ? 0x90E5254A : 0x40FFFFFF;
        int dot = 0xFFFF5C78;
        BoosterHudOverlay.drawGlassPill(graphics, x, y, w, h, bg, border);
        graphics.fill(x + 5, y + 5, x + 8, y + 8, dot);
        ToolkitTheme.text(graphics, font, label, x + 11, y + 4, 0xFFF4F5F7);
        this.pillX = x;
        this.pillY = y;
        this.pillW = w;
        this.pillH = h;
        this.pillVisible = true;
    }
}
