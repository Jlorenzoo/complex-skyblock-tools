package com.skyblocktoolkit;

import com.skyblocktoolkit.SeasonalCooldowns.HudCard;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;

import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/** Reflows recognized Complex rune cards using the server's displayed readings. */
public final class RuneCooldownHud {
    enum Style {
        SERVER("Server cards"), CUSTOM("Custom cards"), HIDDEN("Hidden");

        final String label;

        Style(String label) { this.label = label; }

        static Style fromConfig(String value) {
            for (var style : values()) if (style.name().equals(value)) return style;
            return SERVER;
        }
    }

    static final int DEFAULT_X = 12, DEFAULT_Y = 10, DEFAULT_SIZE = 80;
    static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);
    private static final int CARD_WIDTH = 136, CARD_HEIGHT = 18, CARD_GAP = 2;
    private static final List<HudCard> PREVIEW = List.of(
        new HudCard("Shuffle Deck V", "2m 29s", false), new HudCard("Soulmate III", "2m 29s", false));

    private record VisibleCard(HudCard card, float viewY) {}

    private static final Map<Component, List<HudCard>> PARSED = new WeakHashMap<>();
    private static final Map<String, VisibleCard> VISIBLE = new HashMap<>();
    private static WeakReference<ClientLevel> frameLevel = new WeakReference<>(null);
    private static boolean replaceInFrame;

    private RuneCooldownHud() {}

    public static void beginWorldFrame(Minecraft mc) {
        VISIBLE.clear();
        if (frameLevel.get() != mc.level) {
            PARSED.clear();
            frameLevel = new WeakReference<>(mc.level);
        }
        var server = mc.getCurrentServer();
        replaceInFrame = ToolkitConfig.get().runeCooldownHudStyle != Style.SERVER
            && mc.level != null && mc.getConnection() != null && server != null && ComplexPackCache.isComplexServer(server.ip);
    }

    public static boolean replaceDisplay(Component text, Matrix4fc pose) {
        if (!replaceInFrame) return false;
        var view = RenderSystem.getModelViewStack();
        float viewY = view.m01() * pose.m30() + view.m11() * pose.m31() + view.m21() * pose.m32() + view.m31();
        return replaceCard(text, viewY);
    }

    private static boolean replaceCard(Component text, float viewY) {
        // Complex's Adorn shader subtracts 600 from view Y and projects into a clip space with W = 100.
        // A normal world-space text display must keep its vanilla rendering, even if it mentions a rune.
        if (!(viewY >= 490 && viewY <= 710)) return false;
        var cards = PARSED.computeIfAbsent(text, value -> SeasonalCooldowns.readCards(value.getString()));
        if (cards.isEmpty()) return false;
        if (ToolkitConfig.get().runeCooldownHudStyle == Style.CUSTOM) {
            float rowY = viewY;
            for (var card : cards) {
                VISIBLE.put(card.title().toLowerCase(Locale.ROOT), new VisibleCard(card, rowY));
                rowY -= 0.01f;
            }
        }
        return true;
    }

    static int clampSize(int size) {
        return Math.round(Math.clamp(size, SIZES.getFirst(), SIZES.getLast()) / 10f) * 10;
    }

    static void changeSize(int steps) {
        var config = ToolkitConfig.get();
        config.runeCooldownHudSize = clampSize(config.runeCooldownHudSize + steps * 10);
        config.runeCooldownHudStyle = Style.CUSTOM;
    }

    static void resetPosition(ToolkitConfig config) {
        config.runeCooldownHudX = DEFAULT_X;
        config.runeCooldownHudY = DEFAULT_Y;
    }

    private static float scale() { return ToolkitConfig.get().runeCooldownHudSize / 100f; }

    static int width() { return (int)Math.ceil(CARD_WIDTH * scale()); }
    private static int height(int rows) { return (int)Math.ceil((rows * (CARD_HEIGHT + CARD_GAP) - CARD_GAP) * scale()); }
    static int previewHeight() { return height(PREVIEW.size()); }

    static int x(int viewportWidth) {
        return Math.clamp(ToolkitConfig.get().runeCooldownHudX, 2, Math.max(2, viewportWidth - width() - 2));
    }

    private static int y(int viewportHeight, int rows) {
        return Math.clamp(ToolkitConfig.get().runeCooldownHudY, 2, Math.max(2, viewportHeight - height(rows) - 2));
    }

    static int previewY(int viewportHeight) { return y(viewportHeight, PREVIEW.size()); }

    static void render(GuiGraphicsExtractor graphics, Minecraft mc) {
        if (frameLevel.get() != mc.level || VISIBLE.isEmpty() || ToolkitConfig.get().runeCooldownHudStyle != Style.CUSTOM) return;
        if (mc.gui.screen() != null || mc.gui.hud.isHidden() || BlackoutManager.isActive()) return;
        renderCards(graphics, mc, VISIBLE.values().stream().sorted(Comparator.comparing(VisibleCard::viewY).reversed())
            .map(VisibleCard::card).toList());
    }

    static void preview(GuiGraphicsExtractor graphics, Minecraft mc) {
        renderCards(graphics, mc, PREVIEW);
    }

    private static void renderCards(GuiGraphicsExtractor graphics, Minecraft mc, List<HudCard> cards) {
        var palette = ToolkitTheme.palette();
        int maxRows = Math.max(1, (int)((graphics.guiHeight() - 4) / scale() + CARD_GAP) / (CARD_HEIGHT + CARD_GAP));
        int rows = Math.min(maxRows, cards.size());
        graphics.pose().pushMatrix();
        graphics.pose().translate(x(graphics.guiWidth()), y(graphics.guiHeight(), rows));
        graphics.pose().scale(scale(), scale());
        for (int i = 0; i < rows; i++) {
            var card = cards.get(i);
            int top = i * (CARD_HEIGHT + CARD_GAP);
            int statusWidth = mc.font.width(card.status());
            int titleWidth = CARD_WIDTH - statusWidth - 19;
            String title = card.title();
            if (mc.font.width(title) > titleWidth) {
                title = mc.font.plainSubstrByWidth(title, Math.max(0, titleWidth - mc.font.width("…"))) + "…";
            }
            ToolkitTheme.fillRound(graphics, 0, top, CARD_WIDTH, CARD_HEIGHT, 3, palette.panel());
            ToolkitTheme.outlineRound(graphics, 0, top, CARD_WIDTH, CARD_HEIGHT, 3, palette.border());
            graphics.fill(3, top + 5, 5, top + 13, palette.accentTrack());
            graphics.text(mc.font, title, 8, top + 5, palette.text(), false);
            graphics.text(mc.font, card.status(), CARD_WIDTH - statusWidth - 6, top + 5,
                card.ready() ? palette.moneyText() : palette.muted(), false);
        }
        graphics.pose().popMatrix();
    }
}
