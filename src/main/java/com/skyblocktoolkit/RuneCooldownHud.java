package com.skyblocktoolkit;

import com.skyblocktoolkit.SeasonalCooldowns.HudCard;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Reflows recognized Complex rune cards using the server's displayed readings. */
public final class RuneCooldownHud {
    enum Style {
        SERVER("Server cards"), CUSTOM("Custom cards");

        final String label;

        Style(String label) { this.label = label; }

        static Style fromConfig(String value) {
            return "CUSTOM".equals(value) || "HIDDEN".equals(value) ? CUSTOM : SERVER;
        }
    }

    static final int DEFAULT_X = 12, DEFAULT_Y = 10, DEFAULT_SIZE = 80;
    static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);
    private static final int CARD_WIDTH = 136, CARD_HEIGHT = 18, CARD_GAP = 2;
    private static final List<HudCard> PREVIEW = List.of(
        new HudCard("Shuffle Deck V", "2m 29s", false), new HudCard("Soulmate III", "2m 29s", false));

    private static final int ADORN_HIDDEN_COLOR = 0x040609;
    private static final float ADORN_Y = 600, ADORN_CLIP_W = 100;
    private static final float ADORN_HALF_WIDTH = 178, SIXTEEN_NINE = 9f / 16f;
    private static final float NATIVE_ROW_SPACING = 11;
    private static final float ART_HORIZONTAL_REACH = 58, ART_VERTICAL_REACH = 9;

    private record VisibleCard(HudCard card, float viewY) {}
    private record DisplayContent(List<HudCard> cards, boolean decorative) {}
    private record CardAnchor(float x, float y, int rows) {}
    private record AdornLayer(float x, float y, Runnable submit) {
        boolean belongsTo(CardAnchor label) {
            if (Math.abs(x - label.x) > ART_HORIZONTAL_REACH) return false;
            return y <= label.y + ART_VERTICAL_REACH
                && y >= label.y - ART_VERTICAL_REACH - (label.rows - 1) * NATIVE_ROW_SPACING;
        }
    }

    private static final Map<Component, DisplayContent> PARSED = new WeakHashMap<>();
    private static final Map<String, VisibleCard> VISIBLE = new HashMap<>();
    private static final List<AdornLayer> LAYERS = new ArrayList<>();
    private static final List<CardAnchor> LABELS = new ArrayList<>();
    private static final Vector3f VIEW_POSITION = new Vector3f();
    private static WeakReference<ClientLevel> frameLevel = new WeakReference<>(null);
    private static boolean replaceInFrame, collectingLayers;
    private static float viewAspect;

    private RuneCooldownHud() {}

    public static void beginWorldFrame(Minecraft mc) {
        VISIBLE.clear();
        LAYERS.clear();
        LABELS.clear();
        collectingLayers = false;
        if (frameLevel.get() != mc.level) {
            PARSED.clear();
            frameLevel = new WeakReference<>(mc.level);
        }
        var server = mc.getCurrentServer();
        var config = ToolkitConfig.get();
        replaceInFrame = (!config.runeCooldownHudVisible || config.runeCooldownHudStyle == Style.CUSTOM)
            && mc.level != null && mc.getConnection() != null && server != null && ComplexPackCache.isComplexServer(server.ip);
        viewAspect = Math.max(1, mc.getWindow().getWidth()) / (float)Math.max(1, mc.getWindow().getHeight());
    }

    public static void beginDisplayBatch() {
        collectingLayers = replaceInFrame;
    }

    public static boolean collectingDisplayLayers() {
        return collectingLayers;
    }

    public static boolean deferDisplay(DisplayEntityRenderState state, PoseStack pose, int light, Consumer<PoseStack> submit) {
        var matrix = pose.last().pose();
        var view = RenderSystem.getModelViewStack().transformPosition(matrix.m30(), matrix.m31(), matrix.m32(), VIEW_POSITION);
        // Adorn removes the 600-unit marker before projecting the display onto the HUD.
        if (!(Math.abs(view.y - ADORN_Y) <= ADORN_CLIP_W + 10)) return false;
        List<HudCard> cards = List.of();
        if (state instanceof TextDisplayEntityRenderState text) {
            var content = PARSED.computeIfAbsent(text.textRenderState.text(), RuneCooldownHud::readDisplay);
            cards = content.cards;
            if (cards.isEmpty() && !content.decorative) return false;
        } else if (!(state instanceof ItemDisplayEntityRenderState)) {
            return false;
        }

        // The resource pack encodes Adorn's horizontal anchor in the packed sky light.
        // Use the shader's projection, then express its X coordinate in the same units as Y.
        int anchor = (light >>> 20) & 15;
        float x = view.x * SIXTEEN_NINE * viewAspect;
        if (anchor < 15) {
            float anchorViewX = (2 * anchor / 14f - 1) * ADORN_HALF_WIDTH;
            x = anchorViewX * SIXTEEN_NINE * viewAspect + view.x - anchorViewX;
        }
        if (!cards.isEmpty()) {
            LABELS.add(new CardAnchor(x, view.y, cards.size()));
            if (ToolkitConfig.get().runeCooldownHudVisible) {
                float rowY = view.y;
                for (var card : cards) {
                    VISIBLE.put(card.title().toLowerCase(Locale.ROOT), new VisibleCard(card, rowY));
                    rowY -= NATIVE_ROW_SPACING;
                }
            }
        } else {
            var snapshot = new PoseStack();
            snapshot.last().set(pose.last());
            LAYERS.add(new AdornLayer(x, view.y, () -> submit.accept(snapshot)));
        }
        return true;
    }

    private static DisplayContent readDisplay(Component text) {
        var visibleText = new StringBuilder();
        text.visit((style, contents) -> {
            var color = style.getColor();
            // Adorn uses this colour for glyphs that reserve space without drawing.
            if (color == null || color.getValue() != ADORN_HIDDEN_COLOR) visibleText.append(contents);
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        var cards = SeasonalCooldowns.readCards(visibleText.toString());
        boolean decorative = cards.isEmpty() && visibleText.codePoints().noneMatch(Character::isLetterOrDigit);
        return new DisplayContent(cards, decorative);
    }

    public static void finishDisplayBatch() {
        if (!collectingLayers) return;
        collectingLayers = false;
        try {
            // Icons, frames and bars can reach the renderer before their rune label.
            for (var layer : LAYERS) {
                if (LABELS.stream().noneMatch(layer::belongsTo)) layer.submit.run();
            }
        } finally {
            LAYERS.clear();
            LABELS.clear();
        }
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
        var config = ToolkitConfig.get();
        if (frameLevel.get() != mc.level || VISIBLE.isEmpty() || !config.runeCooldownHudVisible || config.runeCooldownHudStyle != Style.CUSTOM) return;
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
