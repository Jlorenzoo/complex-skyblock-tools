package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Only decorate standard menus. The game owns their widgets, input, translations and narration. */
public final class PackMenus {
    private static final Identifier DUSK = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/dusk.png");
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/logo.png");

    private PackMenus() {}

    public static boolean themed(Screen screen) {
        return (screen instanceof TitleScreen || screen instanceof PauseScreen pause && pause.showsPauseMenu()
            || screen instanceof OptionsScreen || screen instanceof OptionsSubScreen
            || screen instanceof JoinMultiplayerScreen || screen instanceof SelectWorldScreen)
            && ToolkitConfig.get().modernMenus;
    }

    static String cleanLabel(String raw) {
        String stripped = ToolkitTheme.stripFormatting(raw);
        var out = new StringBuilder(stripped.length());
        boolean prevSpace = true;
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if (c >= '\uE000' && c <= '\uF8FF') continue;
            if (Character.isWhitespace(c)) {
                if (!prevSpace) {
                    out.append(' ');
                    prevSpace = true;
                }
            } else {
                out.append(c);
                prevSpace = false;
            }
        }
        int len = out.length();
        if (len > 0 && out.charAt(len - 1) == ' ') out.setLength(len - 1);
        return out.toString();
    }

    private static String key(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    /** Reflow the stock title stack into crisp, evenly proportioned controls inside one unified card. */
    static void layoutTitle(List<? extends AbstractWidget> widgets, int width, int height) {
        int center = width / 2;
        AbstractWidget single = null, multi = null, realms = null;
        AbstractWidget language = null, options = null, quit = null, access = null;
        for (var widget : widgets) {
            // Leave room for both the copyright link and the version label on narrow windows.
            if (widget instanceof PlainTextButton && widget.getBottom() == height && widget.getX() < 184
                    && height >= 240 && widget.getRight() >= width - 4) widget.setY(height - 22);
            switch (key(widget)) {
                case "menu.singleplayer" -> single = widget;
                case "menu.multiplayer" -> multi = widget;
                case "menu.online" -> realms = widget;
                case "options.language" -> language = widget;
                case "menu.options" -> options = widget;
                case "menu.quit" -> quit = widget;
                case "options.accessibility", "accessibility.onboarding.accessibility.button" -> access = widget;
            }
        }
        if (language == null || options == null || quit == null || access == null
                || language.getWidth() != 20 || access.getWidth() != 20
                || options.getWidth() != 98 || quit.getWidth() != 98
                || options.getX() != center - 100 || quit.getX() != center + 2
                || language.getY() != options.getY() || access.getY() != options.getY() || quit.getY() != options.getY()) return;
        int bh = height >= 260 ? 24 : 20;
        int mainW = 212;
        int gap = height >= 260 ? 6 : 4;
        int rowGap = height >= 260 ? 10 : 6;
        boolean stockMain = single != null && multi != null && realms != null
                && single.getWidth() == 200 && multi.getWidth() == 200 && realms.getWidth() == 200
                && single.getX() == center - 100 && multi.getX() == center - 100 && realms.getX() == center - 100;
        if (stockMain) {
            int stackH = 4 * bh + 2 * gap + rowGap;
            int minTop = height >= 260 ? 106 : 82;
            int maxTop = Math.max(minTop, height - 34 - stackH);
            int y0 = Math.clamp((minTop + maxTop) / 2, minTop, maxTop);
            int x0 = center - mainW / 2;
            AbstractWidget[] main = {single, multi, realms};
            for (int i = 0; i < main.length; i++) {
                main[i].setX(x0);
                main[i].setY(y0 + i * (bh + gap));
                main[i].setWidth(mainW);
                main[i].setHeight(bh);
            }
            int rowY = y0 + 3 * bh + 2 * gap + rowGap;
            int sideGap = 5;
            int halfW = (mainW - 2 * bh - 3 * sideGap) / 2;
            language.setX(x0);
            language.setY(rowY);
            language.setWidth(bh);
            language.setHeight(bh);
            options.setX(x0 + bh + sideGap);
            options.setY(rowY);
            options.setWidth(halfW);
            options.setHeight(bh);
            quit.setX(options.getRight() + sideGap);
            quit.setY(rowY);
            quit.setWidth(mainW - bh - sideGap - (options.getRight() - x0 + sideGap));
            quit.setHeight(bh);
            access.setX(x0 + mainW - bh);
            access.setY(rowY);
            access.setWidth(bh);
            access.setHeight(bh);
            return;
        }
        language.setX(center - 100);
        options.setX(center - 76);
        options.setWidth(74);
        quit.setWidth(74);
        access.setX(center + 80);
    }

    /** Give tall pause menus slightly roomier 24px controls when they sit in a clean vertical stack. */
    static void layoutPause(List<? extends AbstractWidget> widgets, int width, int height) {
        if (height < 260) return;
        int center = width / 2;
        List<AbstractWidget> stack = new ArrayList<>();
        for (var w : widgets) {
            if (w.visible && !(w instanceof PlainTextButton) && !(w instanceof ToolkitButton)
                    && w.getX() >= center - 105 && w.getRight() <= center + 105 && w.getHeight() == 20) {
                stack.add(w);
            }
        }
        if (stack.size() < 2 || stack.size() > 10) return;
        stack.sort(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX));
        List<List<AbstractWidget>> rows = new ArrayList<>();
        for (var w : stack) {
            if (rows.isEmpty() || rows.getLast().getFirst().getY() != w.getY()) {
                rows.add(new ArrayList<>(List.of(w)));
            } else {
                rows.getLast().add(w);
            }
        }
        if (rows.size() > 6) return;
        int step = 30;
        int top = rows.getFirst().getFirst().getY();
        int totalH = rows.size() * step - 6;
        int maxTop = height - 28 - totalH;
        if (top > maxTop) top = maxTop;
        if (top < 44) return;
        for (int r = 0; r < rows.size(); r++) {
            int ry = top + r * step;
            for (var w : rows.get(r)) {
                w.setY(ry);
                w.setHeight(24);
            }
        }
    }

    private static String icon(String key) {
        return switch (key) {
            case "menu.singleplayer", "options.skinCustomisation" -> "profile";
            case "menu.online" -> "crown";
            case "menu.multiplayer", "menu.returnToGame" -> "play";
            case "options.language", "options.online" -> "globe";
            case "options.accessibility", "accessibility.onboarding.accessibility.button" -> "access";
            case "options.sounds" -> "audio";
            case "options.video" -> "monitor";
            case "options.controls" -> "keyboard";
            case "options.chat" -> "bubble";
            case "options.resourcepack" -> "layers";
            case "options.telemetry" -> "stats";
            case "options.credits_and_attribution" -> "heart";
            case "gui.done" -> "check";
            default -> null;
        };
    }

    /** Crop in UV space without stretching the scene. */
    public static void wallpaper(GuiGraphicsExtractor g, int w, int h) {
        float aspect = w / (float) Math.max(1, h);
        float u = Math.min(1f, aspect * 9f / 16f);
        float v = Math.min(1f, 16f / (9f * aspect));
        float left = (1 - u) * .63f;
        g.blit(DUSK, 0, 0, w, h, left, left + u, (1 - v) / 2, (1 + v) / 2);
    }

    public static void backdrop(Screen screen, GuiGraphicsExtractor g) {
        var p = ToolkitTheme.palette();
        int w = screen.width, h = screen.height;
        if (Minecraft.getInstance().level == null) wallpaper(g, w, h);
        if (!(screen instanceof TitleScreen)) g.fill(0, 0, w, h, p.menuShade());
        if (screen instanceof TitleScreen)
            g.fillGradient(0, h - 34, w, h, p.menuShade() & 0xFFFFFF, p.menuShade());
        if (screen instanceof TitleScreen || screen instanceof PauseScreen) {
            // Derive one unified floating glass frame from the centered native controls.
            int left = w, right = 0, top = h, bottom = 0;
            for (var child : screen.children()) {
                if (child instanceof Button b && b.visible && !(b instanceof PlainTextButton)
                        && !(b instanceof ToolkitButton)
                        && b.getX() >= w / 2 - 115 && b.getRight() <= w / 2 + 115) {
                    left = Math.min(left, b.getX());
                    right = Math.max(right, b.getRight());
                    top = Math.min(top, b.getY());
                    bottom = Math.max(bottom, b.getBottom());
                }
            }
            if (bottom > top && right > left) {
                int padX = 14, padY = 12;
                int x = left - padX, y = top - padY, cardW = right - left + padX * 2, height = bottom - top + padY * 2;
                ToolkitTheme.shadow(g, x, y, cardW, height, 12);
                ToolkitTheme.fillRound(g, x, y, cardW, height, 12, p.menuGlass());
                ToolkitTheme.outlineRound(g, x, y, cardW, height, 12, p.glassEdge());
            }
        }
    }

    public static boolean drawLabel(GuiGraphicsExtractor g, AbstractWidget widget) {
        var mc = Minecraft.getInstance();
        var screen = mc.gui.screen();
        if (!themed(screen)) return false;
        var message = widget.getMessage();
        boolean keepColor = !(screen instanceof TitleScreen) && !(screen instanceof PauseScreen);
        if (keepColor) {
            if (message.getStyle().getColor() != null) return false;
            for (var child : message.getSiblings()) if (child.getStyle().getColor() != null) return false;
        }
        String label = cleanLabel(message.getString());
        if (label.isBlank()) return false;
        boolean header = widget.getY() < 36;
        if (header) {
            var styled = ToolkitTheme.uiBoldText(label);
            float scale = 1.14f;
            int tw = ToolkitTheme.boldWidth(mc.font, label, scale);
            boolean screenTitle = screen.getTitle() != null && label.equals(cleanLabel(screen.getTitle().getString()));
            int cx = screenTitle ? screen.width / 2 : widget.getX() + widget.getWidth() / 2;
            int tx = cx - tw / 2;
            int ty = widget.getY() + Math.max(0, (widget.getHeight() - 10) / 2);
            ToolkitTheme.drawStyled(g, mc.font, styled, tx, ty, 0xFFF7F8FC, scale, false);
            return true;
        }
        var styled = ToolkitTheme.uiText(label);
        float scale = .94f;
        int tw = ToolkitTheme.uiWidth(mc.font, label, scale);
        int tx = widget.getWidth() > tw + 8 ? widget.getX() + (widget.getWidth() - tw) / 2 : widget.getX();
        int ty = widget.getY() + Math.max(0, (widget.getHeight() - 8) / 2);
        ToolkitTheme.drawStyled(g, mc.font, styled, tx, ty, 0xFFE4E8F2, scale, false);
        return true;
    }

    public static boolean drawControl(GuiGraphicsExtractor g, AbstractWidget widget, double progress) {
        var mc = Minecraft.getInstance();
        var screen = mc.gui.screen();
        if (!themed(screen)) return false;
        int w = widget.getWidth(), h = widget.getHeight();
        if (h < 16 || widget.getAlpha() < .99f) return false;
        String key = key(widget);
        String glyph = icon(key);
        if (widget instanceof SpriteIconButton) {
            if (glyph == null || !(screen instanceof TitleScreen) || w < 20 || w > 26) return false;
            var p = ToolkitTheme.palette();
            boolean hot = widget.isHoveredOrFocused();
            ToolkitTheme.fillRound(g, widget.getX(), widget.getY(), w, h, 6, hot ? p.hover() : p.surface());
            if (widget.isFocused()) ToolkitTheme.outlineRound(g, widget.getX(), widget.getY(), w, h, 6, p.accent());
            ToolkitTheme.navIcon(g, glyph, widget.getX() + (w - 12) / 2, widget.getY() + (h - 12) / 2, 12, hot ? p.accent() : p.text());
            return true;
        }
        // Keep custom color cues and the native scrolling renderer for long translations.
        if (w < 40) return false;
        var message = widget.getMessage();
        boolean keepColor = !(screen instanceof TitleScreen) && !(screen instanceof PauseScreen);
        if (keepColor) {
            if (widget.active && message.getStyle().getColor() != null) return false;
            for (var child : message.getSiblings()) if (child.getStyle().getColor() != null) return false;
        }
        String label = cleanLabel(message.getString());
        if (label.isBlank()) return false;
        boolean serverReturn = screen instanceof PauseScreen && "Return to Complex Gaming".equalsIgnoreCase(label);
        if (glyph == null && serverReturn) glyph = "play";
        boolean primary = widget.active && ("menu.multiplayer".equals(key) || "menu.returnToGame".equals(key)
                || serverReturn || "gui.done".equals(key) || "selectServer.select".equals(key));
        boolean slider = progress >= 0;
        var p = ToolkitTheme.palette();
        int x = widget.getX(), y = widget.getY();
        boolean hover = widget.active && widget.isHoveredOrFocused();
        if (slider) {
            float scale = .92f;
            ToolkitTheme.fillRound(g, x, y, w, h, 6, hover ? p.hover() : p.recessed());
            if (progress > 0.01) {
                int fillW = Math.max(8, (int) Math.round((w - 2) * progress));
                int fillTint = p.lightMode() ? p.accentSurface() : ((p.accentTrack() & 0xFFFFFF) | 0x36000000);
                ToolkitTheme.fillRound(g, x + 1, y + 1, fillW, h - 2, 5, fillTint);
            }
            int barW = (int) Math.round((w - 12) * progress);
            if (barW > 0) ToolkitTheme.fillRound(g, x + 6, y + h - 3, barW, 2, 1, p.accentTrack());
            if (widget.isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.accent());
            int ink = widget.active ? p.text() : p.muted();
            int split = label.indexOf(": ");
            if (split > 0 && split + 2 < label.length()) {
                String name = label.substring(0, split);
                String val = label.substring(split + 2);
                int nameW = ToolkitTheme.uiWidth(mc.font, name, scale);
                int valW = ToolkitTheme.boldWidth(mc.font, val, scale);
                if (nameW + valW + 30 <= w) {
                    int ty = y + (h - 8) / 2;
                    ToolkitTheme.drawText(g, mc.font, name, x + 10, ty, ink, scale, false);
                    ToolkitTheme.drawBoldText(g, mc.font, val, x + w - 10 - valW, ty, hover ? p.accent() : ink, scale, false);
                    return true;
                }
            }
            var text = ToolkitTheme.uiText(label);
            int textWidth = mc.font.width(text);
            float fit = Math.min(scale, (w - 14f) / Math.max(1, textWidth));
            if (fit < .74f) return false;
            ToolkitTheme.drawStyled(g, mc.font, text, x + Math.round((w - textWidth * fit) / 2), y + (h - 8) / 2, ink, fit, false);
            return true;
        }
        var text = primary ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
        int textWidth = mc.font.width(text);
        boolean leading = screen instanceof OptionsScreen && glyph != null && !primary
                && textWidth * .85f <= w - 34;
        float scale = Math.min(.94f, (w - (leading ? 34f : 14f)) / Math.max(1, textWidth));
        if (scale < .76f) return false;
        int fill = primary ? (hover ? p.accent() : p.accentTrack()) : hover ? p.hover() : widget.active ? p.surface() : p.recessed();
        int ink = primary ? p.onAccent() : widget.active ? p.text() : p.muted();
        ToolkitTheme.fillRound(g, x, y, w, h, 6, fill);
        if (widget.isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 6, primary ? p.text() : p.accent());
        int split = !primary && glyph == null && w >= 120 && (widget instanceof CycleButton || screen instanceof OptionsScreen || screen instanceof OptionsSubScreen)
                ? label.indexOf(": ") : -1;
        if (split > 0 && split + 2 < label.length()) {
            String name = label.substring(0, split);
            String val = label.substring(split + 2);
            int nameW = ToolkitTheme.uiWidth(mc.font, name, scale);
            int valW = ToolkitTheme.uiWidth(mc.font, val, scale);
            if (nameW + valW + 30 <= w) {
                int ty = y + (h - 8) / 2;
                ToolkitTheme.drawText(g, mc.font, name, x + 10, ty, ink, scale, false);
                ToolkitTheme.drawText(g, mc.font, val, x + w - 10 - valW, ty, hover ? p.accent() : p.muted(), scale, false);
                return true;
            }
        }
        int tx = leading ? x + 28 : x + Math.round((w - textWidth * scale) / 2);
        ToolkitTheme.drawStyled(g, mc.font, text, tx, y + (h - 8) / 2, ink, scale, false);
        if (glyph != null && (leading || w >= 160 && tx - x >= 24))
            ToolkitTheme.navIcon(g, glyph, x + 9, y + (h - 12) / 2, 12, primary ? ink : hover ? p.accent() : p.muted());
        return true;
    }

    static ToolkitButton launcher(int x, int y, int w, int h, Button.OnPress press) {
        return ToolkitButton.launcher(x, y, w, h, press, (g, hover) -> {
            var p = ToolkitTheme.palette();
            var font = Minecraft.getInstance().font;
            ToolkitTheme.fillRound(g, x, y, w, h, 6, hover ? p.hover() : p.panel());
            if (hover) ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.accent());
            else ToolkitTheme.outlineRound(g, x, y, w, h, 6, p.glassEdge());
            int iconSize = Math.min(12, h - 4);
            g.blit(LOGO, x + 4, y + (h - iconSize) / 2, x + 4 + iconSize, y + (h + iconSize) / 2, 0f, 1f, 0f, 1f);
            float labelScale = w < 96 ? .82f : .94f;
            int labelX = x + 19;
            ToolkitTheme.boldLabel(g, font, "Complexify", labelX, y + (h - 8) / 2, w - (labelX - x) - 14, p.text(), labelScale);
            ToolkitTheme.navIcon(g, "utils", x + w - 13, y + (h - 10) / 2, 10, hover ? p.accent() : p.muted());
        });
    }
}
