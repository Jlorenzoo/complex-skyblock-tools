package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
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

    private static String key(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    /** Fit the language and accessibility shortcuts into the existing row only on the stock title grid. */
    static void alignTitleRow(List<? extends AbstractWidget> widgets, int width, int height) {
        int center = width / 2;
        AbstractWidget language = null, options = null, quit = null, access = null;
        for (var widget : widgets) {
            // Leave room for both the copyright link and the version label on narrow windows.
            if (widget instanceof PlainTextButton && widget.getBottom() == height && widget.getX() < 184
                    && height >= 240 && widget.getRight() >= width - 4) widget.setY(height - 22);
            switch (key(widget)) {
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
        language.setX(center - 100);
        options.setX(center - 76);
        options.setWidth(74);
        quit.setWidth(74);
        access.setX(center + 80);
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
            // Derive the frame from the native grid, including demo and short-height variants.
            int top = h, bottom = 0;
            for (var child : screen.children()) {
                if (child instanceof Button b && b.visible && b.getWidth() >= 80 && !(b instanceof PlainTextButton)
                        && b.getX() >= w / 2 - 102 && b.getRight() <= w / 2 + 102
                        && !(b instanceof ToolkitButton)) {
                    top = Math.min(top, b.getY());
                    bottom = Math.max(bottom, b.getBottom());
                }
            }
            if (bottom > top) {
                int x = w / 2 - 109, y = top - 8, height = bottom - top + 16;
                ToolkitTheme.shadow(g, x, y, 218, height, 10);
                ToolkitTheme.fillRound(g, x, y, 218, height, 10, p.menuGlass());
                ToolkitTheme.outlineRound(g, x, y, 218, height, 10, p.glassEdge());
            }
        }
    }

    public static boolean drawControl(GuiGraphicsExtractor g, AbstractWidget widget, double progress) {
        var mc = Minecraft.getInstance();
        if (!themed(mc.gui.screen())) return false;
        int w = widget.getWidth(), h = widget.getHeight();
        if (h < 16 || widget.getAlpha() < .99f) return false;
        String key = key(widget);
        String glyph = icon(key);
        if (widget instanceof SpriteIconButton) {
            if (glyph == null || !(mc.gui.screen() instanceof TitleScreen) || w != 20) return false;
            var p = ToolkitTheme.palette();
            boolean hot = widget.isHoveredOrFocused();
            ToolkitTheme.fillRound(g, widget.getX(), widget.getY(), w, h, 5, hot ? p.hover() : p.surface());
            if (hot) ToolkitTheme.outlineRound(g, widget.getX(), widget.getY(), w, h, 5, p.accent());
            ToolkitTheme.navIcon(g, glyph, widget.getX() + 4, widget.getY() + (h - 12) / 2, 12, hot ? p.accent() : p.text());
            return true;
        }
        // Keep custom color cues and the native scrolling renderer for long translations.
        if (w < 40) return false;
        var message = widget.getMessage();
        if (widget.active && message.getStyle().getColor() != null) return false;
        for (var child : message.getSiblings()) if (child.getStyle().getColor() != null) return false;
        String label = message.getString();
        if (label.isBlank()) return false;
        boolean primary = widget.active && ("menu.multiplayer".equals(key) || "menu.returnToGame".equals(key)
                || "gui.done".equals(key) || "selectServer.select".equals(key));
        boolean slider = progress >= 0;
        var text = primary ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
        int textWidth = mc.font.width(text);
        boolean leading = mc.gui.screen() instanceof OptionsScreen && glyph != null && !primary && !slider
                && textWidth * .85f <= w - 30;
        float scale = Math.min(.94f, (w - (leading ? 30f : 10f)) / Math.max(1, textWidth));
        if (scale < .76f) return false;
        int x = widget.getX(), y = widget.getY();
        boolean hover = widget.active && widget.isHoveredOrFocused();
        var p = ToolkitTheme.palette();
        int fill = primary ? p.accentTrack() : hover ? p.hover() : widget.active ? p.surface() : p.recessed();
        int edge = widget.isFocused() ? p.text() : hover ? p.accent() : primary ? p.accentTrack() : p.border();
        int ink = primary ? p.onAccent() : widget.active ? p.text() : p.muted();
        ToolkitTheme.fillRound(g, x, y, w, h, 5, fill);
        ToolkitTheme.outlineRound(g, x, y, w, h, 5, edge);
        if (slider) {
            int end = x + 5 + (int) Math.round((w - 10) * progress);
            int track = y + h - 5;
            ToolkitTheme.fillRound(g, x + 5, track, w - 10, 2, 1, p.track());
            g.fill(x + 5, track, end, track + 2, p.accentTrack());
            ToolkitTheme.circle(g, end - 2, track - 1, 4, p.accent());
        }
        int tx = leading ? x + 23 : x + Math.round((w - textWidth * scale) / 2);
        ToolkitTheme.drawStyled(g, mc.font, text, tx, y + (h - 9) / 2 - (slider ? 2 : 0), ink, scale, false);
        if (glyph != null && (leading || w >= 160 && tx - x >= 22))
            ToolkitTheme.navIcon(g, glyph, x + 6, y + (h - 12) / 2, 12, primary ? ink : hover ? p.accent() : p.muted());
        return true;
    }

    static ToolkitButton launcher(int x, int y, int w, Button.OnPress press) {
        return ToolkitButton.launcher(x, y, w, press, (g, hover) -> {
            var p = ToolkitTheme.palette();
            var font = Minecraft.getInstance().font;
            ToolkitTheme.fillRound(g, x, y, w, 20, 6, hover ? p.hover() : p.panel());
            ToolkitTheme.outlineRound(g, x, y, w, 20, 6, hover ? p.accent() : p.glassEdge());
            g.blit(LOGO, x + 4, y + 2, x + 20, y + 18, 0f, 1f, 0f, 1f);
            ToolkitTheme.boldLabel(g, font, "Complexify", x + 23, y + 5, w - 39, p.text(), .94f);
            ToolkitTheme.navIcon(g, "utils", x + w - 15, y + 5, 10, hover ? p.accent() : p.muted());
        });
    }
}
