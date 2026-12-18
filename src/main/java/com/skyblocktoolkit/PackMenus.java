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
        int bh = height >= 280 ? 24 : height >= 260 ? 22 : 20;
        int mainW = 204;
        int gap = 6;
        int rowGap = 10;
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

    /** Animated twilight shrine wallpaper with 16:9 cover crop and zero per-frame allocations. */
    public static void wallpaper(GuiGraphicsExtractor g, int w, int h) {
        DuskWallpaper.render(g, w, h);
    }

    public static void backdrop(Screen screen, GuiGraphicsExtractor g) {
        var p = ToolkitTheme.palette();
        int w = screen.width, h = screen.height;
        if (Minecraft.getInstance().level == null) wallpaper(g, w, h);
        int shade = (screen instanceof TitleScreen || screen instanceof PauseScreen) ? p.menuShade() : 0x78070A12;
        if (!(screen instanceof TitleScreen)) g.fill(0, 0, w, h, shade);
        if (screen instanceof TitleScreen)
            g.fillGradient(0, h - 34, w, h, 0x00070A12, 0x78070A12);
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
                int padX = 18, padY = 16;
                int x = left - padX, y = top - padY, cardW = right - left + padX * 2, height = bottom - top + padY * 2;
                ToolkitTheme.shadow(g, x, y, cardW, height, 8);
                ToolkitTheme.fillRound(g, x, y, cardW, height, 8, p.menuGlass());
                ToolkitTheme.outlineRound(g, x, y, cardW, height, 8, p.glassEdge());
                g.fill(x + 8, y + 1, x + cardW - 8, y + 2, p.lightMode() ? 0x60FFFFFF : 0x16FFFFFF);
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
            float scale = 1.04f;
            int tw = ToolkitTheme.boldWidth(mc.font, label, scale);
            boolean screenTitle = screen.getTitle() != null && label.equals(cleanLabel(screen.getTitle().getString()));
            int cx = screenTitle ? screen.width / 2 : widget.getX() + widget.getWidth() / 2;
            int tx = cx - tw / 2;
            int ty = widget.getY() + Math.max(0, (widget.getHeight() - 10) / 2);
            ToolkitTheme.drawStyled(g, mc.font, styled, tx, ty, 0xFFF7F8FC, scale, false);
            return true;
        }
        var styled = ToolkitTheme.uiText(label);
        float scale = .80f;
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
            int fill = hot ? (p.lightMode() ? 0xEAFFFFFF : 0x24FFFFFF) : (p.lightMode() ? 0xB8FFFFFF : 0x14FFFFFF);
            int rim = widget.isFocused() ? p.accent() : (p.lightMode() ? 0x2014171F : 0x14FFFFFF);
            ToolkitTheme.fillRound(g, widget.getX(), widget.getY(), w, h, 4, fill);
            ToolkitTheme.outlineRound(g, widget.getX(), widget.getY(), w, h, 4, rim);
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
            float scale = .76f;
            int baseFill = !widget.active ? (p.lightMode() ? 0x88F3F5FA : 0x6E0D1018)
                    : hover ? (p.lightMode() ? 0xF2FFFFFF : 0xC6181D2B)
                    : (p.lightMode() ? 0xD4FFFFFF : 0x9E0D1018);
            ToolkitTheme.fillRound(g, x, y, w, h, 4, baseFill);
            boolean hovered = widget.active && widget.isHovered();
            if (progress > 0.01) {
                int fillW = Math.max(8, (int) Math.round(w * progress));
                int fillTint = hovered
                        ? ((p.accentTrack() & 0xFFFFFF) | (p.lightMode() ? 0x20000000 : 0x2C000000))
                        : (p.lightMode() ? 0x1414171F : 0x18FFFFFF);
                ToolkitTheme.fillRound(g, x, y, fillW, h, 4, fillTint);
            }
            int railColor = p.lightMode() ? 0x1814171F : 0x1EFFFFFF;
            int barColor = hover ? p.accentTrack() : (p.lightMode() ? 0x6650586B : 0x66ACB3C5);
            g.fill(x + 8, y + h - 2, x + w - 8, y + h, railColor);
            int barW = (int) Math.round((w - 16) * progress);
            if (barW > 0) g.fill(x + 8, y + h - 2, x + 8 + barW, y + h, barColor);
            int rim = widget.isFocused() ? p.accent() : (p.lightMode() ? 0x1E14171F : 0x18FFFFFF);
            ToolkitTheme.outlineRound(g, x, y, w, h, 4, rim);
            int ink = widget.active ? p.text() : p.muted();
            int split = label.indexOf(": ");
            if (split > 0 && split + 2 < label.length()) {
                String name = label.substring(0, split);
                String val = label.substring(split + 2);
                int nameW = ToolkitTheme.uiWidth(mc.font, name, scale);
                int valW = ToolkitTheme.boldWidth(mc.font, val, scale);
                if (nameW + valW + 34 <= w) {
                    int ty = y + (h - 8) / 2;
                    ToolkitTheme.drawText(g, mc.font, name, x + 12, ty, ink, scale, false);
                    ToolkitTheme.drawBoldText(g, mc.font, val, x + w - 12 - valW, ty, hover ? p.accent() : ink, scale, false);
                    return true;
                }
            }
            var text = ToolkitTheme.uiText(label);
            int textWidth = mc.font.width(text);
            float fit = Math.min(scale, (w - 18f) / Math.max(1, textWidth));
            if (fit < .66f) return false;
            ToolkitTheme.drawStyled(g, mc.font, text, x + Math.round((w - textWidth * fit) / 2), y + (h - 8) / 2, ink, fit, false);
            return true;
        }
        boolean cardScreen = screen instanceof TitleScreen || screen instanceof PauseScreen;
        var text = primary ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
        int textWidth = mc.font.width(text);
        float maxScale = cardScreen ? .78f : .76f;
        boolean leading = screen instanceof OptionsScreen && glyph != null && !primary
                && textWidth * .72f <= w - 42f;
        float scale = Math.min(maxScale, (w - (leading ? 42f : 18f)) / Math.max(1, textWidth));
        if (scale < .66f) return false;
        int fill;
        int rim;
        if (primary) {
            fill = hover ? ((p.accent() & 0xFFFFFF) | 0xE6000000) : ((p.accentTrack() & 0xFFFFFF) | 0xD2000000);
            rim = widget.isFocused() ? p.text() : 0x28FFFFFF;
        } else if (cardScreen) {
            fill = !widget.active ? (p.lightMode() ? 0x78EAEFF7 : 0x0AFFFFFF)
                    : hover ? (p.lightMode() ? 0xEAFFFFFF : 0x24FFFFFF)
                    : (p.lightMode() ? 0xB8FFFFFF : 0x14FFFFFF);
            rim = widget.isFocused() ? p.accent() : (p.lightMode() ? 0x2014171F : 0x14FFFFFF);
        } else {
            fill = !widget.active ? (p.lightMode() ? 0x88F3F5FA : 0x6E0D1018)
                    : hover ? (p.lightMode() ? 0xF2FFFFFF : 0xC6181D2B)
                    : (p.lightMode() ? 0xD4FFFFFF : 0x9E0D1018);
            rim = widget.isFocused() ? p.accent() : (p.lightMode() ? 0x1E14171F : 0x18FFFFFF);
        }
        int ink = primary ? p.onAccent() : widget.active ? p.text() : p.muted();
        ToolkitTheme.fillRound(g, x, y, w, h, 4, fill);
        ToolkitTheme.outlineRound(g, x, y, w, h, 4, rim);
        int split = !primary && glyph == null && w >= 120 && (widget instanceof CycleButton || screen instanceof OptionsScreen || screen instanceof OptionsSubScreen)
                ? label.indexOf(": ") : -1;
        if (split > 0 && split + 2 < label.length()) {
            String name = label.substring(0, split);
            String val = label.substring(split + 2);
            int nameW = ToolkitTheme.uiWidth(mc.font, name, scale);
            int valW = ToolkitTheme.uiWidth(mc.font, val, scale);
            if (nameW + valW + 34 <= w) {
                int ty = y + (h - 8) / 2;
                ToolkitTheme.drawText(g, mc.font, name, x + 12, ty, ink, scale, false);
                ToolkitTheme.drawText(g, mc.font, val, x + w - 12 - valW, ty, hover ? p.accent() : p.muted(), scale, false);
                return true;
            }
        }
        int tx = leading ? x + 32 : x + Math.round((w - textWidth * scale) / 2);
        ToolkitTheme.drawStyled(g, mc.font, text, tx, y + (h - 8) / 2, ink, scale, false);
        if (glyph != null && (leading || w >= 160 && tx - x >= 28))
            ToolkitTheme.navIcon(g, glyph, x + 12, y + (h - 12) / 2, 12, primary ? ink : hover ? p.accent() : p.muted());
        return true;
    }

    static ToolkitButton launcher(int x, int y, int w, int h, Button.OnPress press) {
        return ToolkitButton.launcher(x, y, w, h, press, (g, hover) -> {
            var p = ToolkitTheme.palette();
            var font = Minecraft.getInstance().font;
            int bg = hover ? (p.lightMode() ? 0xEAFFFFFF : 0xB8181D2B)
                    : (p.lightMode() ? 0xCCFFFFFF : 0x940C0F17);
            ToolkitTheme.fillRound(g, x, y, w, h, 4, bg);
            ToolkitTheme.outlineRound(g, x, y, w, h, 4, p.glassEdge());
            int iconSize = Math.min(11, h - 6);
            int padX = 6;
            g.blit(LOGO, x + padX, y + (h - iconSize) / 2, x + padX + iconSize, y + (h + iconSize) / 2, 0f, 1f, 0f, 1f);
            float labelScale = .76f;
            int labelX = x + padX + iconSize + 4;
            ToolkitTheme.boldLabel(g, font, "Complexify", labelX, y + (h - 8) / 2, w - (labelX - x) - 18, p.text(), labelScale);
            ToolkitTheme.navIcon(g, "utils", x + w - 15, y + (h - 10) / 2, 10, hover ? p.accent() : p.muted());
        });
    }
}
