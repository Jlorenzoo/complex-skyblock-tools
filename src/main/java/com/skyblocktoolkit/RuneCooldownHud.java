package com.skyblocktoolkit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.moneybooster.BoosterHudOverlay;
import com.skyblocktoolkit.SeasonalCooldowns.HudCard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Reflows recognized Complex rune cards using the server's displayed readings and tool icons. */
public final class RuneCooldownHud {
    enum Style {
        SERVER("Server cards", "Original Complex pack"),
        COMPACT("Compact bars", "Slim rows with bar"),
        DETAILED("Detailed cards", "Two-line icon cards"),
        PANEL("Unified block", "All runes in one card"),
        INLINE("Inline bar", "Matches earnings pill"),
        BADGES("Icon badges", "Horizontal icon tiles"),
        MINIMAL("Minimal text", "Clean borderless list");

        final String label;
        final String description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        boolean isCustom() { return this != SERVER; }
        boolean matchesEarningsSize() { return this == PANEL || this == INLINE; }

        static Style fromConfig(String value) {
            if (value == null) return SERVER;
            return switch (value) {
                case "CUSTOM", "HIDDEN", "COMPACT" -> COMPACT;
                case "DETAILED" -> DETAILED;
                case "PANEL" -> PANEL;
                case "INLINE" -> INLINE;
                case "BADGES" -> BADGES;
                case "MINIMAL" -> MINIMAL;
                default -> SERVER;
            };
        }
    }

    static final int DEFAULT_X = 12, DEFAULT_Y = 10, DEFAULT_SIZE = 80;
    static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);

    private static final int COMPACT_W = 136, COMPACT_ICON_W = 150, COMPACT_H = 20, COMPACT_GAP = 3;
    private static final int DETAILED_W = 134, DETAILED_ICON_W = 158, DETAILED_H = 30, DETAILED_GAP = 3;
    private static final int PANEL_W = 136, PANEL_ICON_W = 148, PANEL_ROW_H = 14, PANEL_PAD_Y = 3;
    private static final int INLINE_H = 13;
    private static final int BADGE_W = 38, BADGE_H = 35, BADGE_GAP = 4;
    private static final int MINIMAL_W = 122, MINIMAL_ICON_W = 134, MINIMAL_H = 14, MINIMAL_GAP = 2;
    private static final int SERVER_PREVIEW_W = 158, SERVER_PREVIEW_H = 30, SERVER_PREVIEW_GAP = 3;

    private static final int PREVIEW_SHUFFLE_ACCENT = 0xFFE5485A;
    private static final int PREVIEW_SOULMATE_ACCENT = 0xFFD06CE5;

    private static final int ADORN_HIDDEN_COLOR = 0x040609;
    private static final float ADORN_Y = 600, ADORN_CLIP_W = 100;
    private static final float ADORN_HALF_WIDTH = 178, SIXTEEN_NINE = 9f / 16f;
    private static final float NATIVE_ROW_SPACING = 11;
    private static final float ART_HORIZONTAL_REACH = 58, ART_VERTICAL_ABOVE = 10, ART_VERTICAL_BELOW = 16;

    private record ColorSpan(int start, int end, int rgb) {}
    private record StyledCard(HudCard card, int accentRgb, ItemStack icon) {}
    private static final class VisibleCard {
        final HudCard card;
        final float viewX;
        final float viewY;
        final int accentRgb;
        ItemStack icon = ItemStack.EMPTY;
        float iconX = Float.MAX_VALUE;

        VisibleCard(HudCard card, float viewX, float viewY, int accentRgb) {
            this.card = card;
            this.viewX = viewX;
            this.viewY = viewY;
            this.accentRgb = accentRgb;
        }
    }
    private record DisplayContent(List<HudCard> cards, List<Integer> accents, boolean decorative) {}
    private record CardAnchor(float x, float y, int rows) {}
    private record AdornLayer(float x, float y, ItemStack icon, Runnable submit) {
        boolean belongsTo(CardAnchor label) {
            if (Math.abs(x - label.x) > ART_HORIZONTAL_REACH) return false;
            return y <= label.y + ART_VERTICAL_ABOVE
                && y >= label.y - ART_VERTICAL_BELOW - (label.rows - 1) * NATIVE_ROW_SPACING;
        }
    }

    private static final Map<Component, DisplayContent> PARSED = new WeakHashMap<>();
    private static final Map<String, VisibleCard> VISIBLE = new HashMap<>();
    private static final Map<String, Integer> OBSERVED_MAX_SECONDS = new HashMap<>();
    private static final Map<String, ItemStack> EQUIPPED_ICONS = new HashMap<>();
    private static final Map<String, ItemStack> DISPLAY_ICONS = new HashMap<>();
    private static final Map<ItemDisplayEntityRenderState, ItemStack> ITEM_STACKS = new IdentityHashMap<>();
    private static final List<AdornLayer> LAYERS = new ArrayList<>();
    private static final List<CardAnchor> LABELS = new ArrayList<>();
    private static final Vector3f VIEW_POSITION = new Vector3f();
    private static WeakReference<ClientLevel> frameLevel = new WeakReference<>(null);
    private static long equippedScanAt;
    private static boolean replaceInFrame, collectingLayers;
    private static float viewAspect;
    private static List<StyledCard> previewCards;

    private RuneCooldownHud() {}

    private static List<StyledCard> previewCards() {
        if (previewCards == null) {
            previewCards = List.of(
                new StyledCard(new HudCard("Shuffle Deck V", "2m 29s", false, 149, 300),
                    PREVIEW_SHUFFLE_ACCENT, new ItemStack(Items.GOLDEN_BOOTS)),
                new StyledCard(new HudCard("Soulmate III", "Ready", true, 0, 300),
                    PREVIEW_SOULMATE_ACCENT, new ItemStack(Items.DIAMOND_HOE)));
        }
        return previewCards;
    }

    public static void beginWorldFrame(Minecraft mc) {
        VISIBLE.clear();
        LAYERS.clear();
        LABELS.clear();
        ITEM_STACKS.clear();
        collectingLayers = false;
        if (frameLevel.get() != mc.level) {
            PARSED.clear();
            OBSERVED_MAX_SECONDS.clear();
            EQUIPPED_ICONS.clear();
            DISPLAY_ICONS.clear();
            equippedScanAt = 0;
            frameLevel = new WeakReference<>(mc.level);
        }
        var server = mc.getCurrentServer();
        var config = ToolkitConfig.get();
        replaceInFrame = (!config.runeCooldownHudVisible || config.runeCooldownHudStyle.isCustom())
            && mc.level != null && mc.getConnection() != null && server != null && ComplexPackCache.isComplexServer(server.ip);
        viewAspect = Math.max(1, mc.getWindow().getWidth()) / (float)Math.max(1, mc.getWindow().getHeight());
    }

    public static void recordItemDisplay(ItemDisplayEntityRenderState state, Display.ItemDisplay.ItemRenderState renderState) {
        if (!replaceInFrame || state == null || renderState == null) return;
        ItemStack stack = renderState.itemStack();
        if (stack != null && !stack.isEmpty()) {
            ITEM_STACKS.put(state, stack.copy());
        }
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
        DisplayContent content = null;
        ItemStack icon = ItemStack.EMPTY;
        if (state instanceof TextDisplayEntityRenderState text) {
            content = PARSED.computeIfAbsent(text.textRenderState.text(), RuneCooldownHud::readDisplay);
            if (content.cards.isEmpty() && !content.decorative) return false;
        } else if (state instanceof ItemDisplayEntityRenderState itemState) {
            ItemStack captured = ITEM_STACKS.get(itemState);
            if (captured != null) icon = captured;
        } else {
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
        if (content != null && !content.cards.isEmpty()) {
            LABELS.add(new CardAnchor(x, view.y, content.cards.size()));
            if (ToolkitConfig.get().runeCooldownHudVisible) {
                float rowY = view.y;
                for (int i = 0; i < content.cards.size(); i++) {
                    var card = content.cards.get(i);
                    int accent = i < content.accents.size() ? content.accents.get(i) : 0;
                    String key = card.title().toLowerCase(Locale.ROOT);
                    if (card.remainingSeconds() > 0) {
                        OBSERVED_MAX_SECONDS.merge(key, card.remainingSeconds(), Math::max);
                    }
                    VISIBLE.put(key, new VisibleCard(card, x, rowY, accent));
                    rowY -= NATIVE_ROW_SPACING;
                }
            }
        } else {
            var snapshot = new PoseStack();
            snapshot.last().set(pose.last());
            LAYERS.add(new AdornLayer(x, view.y, icon, () -> submit.accept(snapshot)));
        }
        return true;
    }

    private static DisplayContent readDisplay(Component text) {
        var visibleText = new StringBuilder();
        var spans = new ArrayList<ColorSpan>();
        boolean[] hasDefaultFontWord = {false};
        var defaultFont = net.minecraft.network.chat.Style.EMPTY.getFont();
        text.visit((style, contents) -> {
            var color = style.getColor();
            // Adorn uses this colour for glyphs that reserve space without drawing.
            if (color == null || color.getValue() != ADORN_HIDDEN_COLOR) {
                int start = visibleText.length();
                visibleText.append(contents);
                if (color != null && !contents.isBlank()) {
                    spans.add(new ColorSpan(start, visibleText.length(), 0xFF000000 | (color.getValue() & 0xFFFFFF)));
                }
                // Custom bitmap fonts (such as Complex's progress-bar font) map ASCII letters to art glyphs.
                if (style.getFont().equals(defaultFont) && contents.codePoints().anyMatch(Character::isLetterOrDigit)) {
                    hasDefaultFontWord[0] = true;
                }
            }
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        String raw = visibleText.toString();
        var cards = SeasonalCooldowns.readCards(raw);
        var accents = new ArrayList<Integer>(cards.size());
        int searchFrom = 0;
        for (var card : cards) {
            int pos = raw.toLowerCase(Locale.ROOT).indexOf(card.title().toLowerCase(Locale.ROOT), searchFrom);
            int rgb = 0;
            if (pos >= 0) {
                searchFrom = pos + card.title().length();
                for (var span : spans) {
                    if (span.end > pos && span.start <= pos + card.title().length()) {
                        rgb = span.rgb;
                        break;
                    }
                }
            }
            if (rgb == 0 && !spans.isEmpty()) rgb = spans.getFirst().rgb;
            accents.add(rgb);
        }
        boolean decorative = cards.isEmpty() && !hasDefaultFontWord[0];
        return new DisplayContent(cards, accents, decorative);
    }

    public static void finishDisplayBatch() {
        if (!collectingLayers) return;
        collectingLayers = false;
        try {
            // Icons, frames and bars can reach the renderer before their rune label.
            for (var layer : LAYERS) {
                if (LABELS.stream().noneMatch(layer::belongsTo)) {
                    layer.submit.run();
                } else if (!layer.icon.isEmpty()) {
                    attachIcon(layer);
                }
            }
        } finally {
            LAYERS.clear();
            LABELS.clear();
        }
    }

    private static void attachIcon(AdornLayer layer) {
        VisibleCard best = null;
        float bestDy = Float.MAX_VALUE;
        float bestDx = Float.MAX_VALUE;
        for (var candidate : VISIBLE.values()) {
            float dx = Math.abs(layer.x - candidate.viewX);
            if (dx > ART_HORIZONTAL_REACH) continue;
            if (layer.y > candidate.viewY + ART_VERTICAL_ABOVE || layer.y < candidate.viewY - ART_VERTICAL_BELOW) continue;
            float dy = Math.abs(layer.y - candidate.viewY);
            if (dy < bestDy || (Math.abs(dy - bestDy) < 0.01f && dx < bestDx)) {
                best = candidate;
                bestDy = dy;
                bestDx = dx;
            }
        }
        // Prefer the leftmost ItemDisplay in the row (where Complex places the tool/armor slot).
        if (best != null && (best.icon.isEmpty() || layer.x < best.iconX)) {
            best.icon = layer.icon;
            best.iconX = layer.x;
        }
    }

    private static ItemStack resolveLiveIcon(Minecraft mc, VisibleCard visible) {
        String key = visible.card.title().toLowerCase(Locale.ROOT);
        // Prefer the player's real equipped/inventory item matching this rune:
        // it always has a valid GUI model and never flickers as the camera moves.
        if (mc.player != null) {
            long now = System.currentTimeMillis();
            if (now - equippedScanAt > 1000L) {
                EQUIPPED_ICONS.clear();
                equippedScanAt = now;
            }
            ItemStack equipped = EQUIPPED_ICONS.computeIfAbsent(key, k -> findEquippedRuneItem(mc, k));
            if (!equipped.isEmpty()) return equipped;
        }
        // Fallback to the native Adorn ItemDisplay icon (cached per rune to prevent camera-angle flicker).
        if (!visible.icon.isEmpty()) {
            DISPLAY_ICONS.put(key, visible.icon);
            return visible.icon;
        }
        return DISPLAY_ICONS.getOrDefault(key, ItemStack.EMPTY);
    }

    private static ItemStack findEquippedRuneItem(Minecraft mc, String runeTitleLower) {
        String baseName = runeTitleLower.replaceAll("\\s+[ivxlcdm]{1,8}$", "").strip();
        if (baseName.isEmpty()) return ItemStack.EMPTY;
        EquipmentSlot[] slots = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };
        for (var slot : slots) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (itemMentionsRune(stack, runeTitleLower, baseName)) return stack.copy();
        }
        var inv = mc.player.getInventory();
        int size = Math.min(36, inv.getContainerSize());
        for (int i = 0; i < size; i++) {
            ItemStack stack = inv.getItem(i);
            if (itemMentionsRune(stack, runeTitleLower, baseName)) return stack.copy();
        }
        return ItemStack.EMPTY;
    }

    private static boolean itemMentionsRune(ItemStack stack, String fullTitle, String baseName) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stripFormatting(stack.getHoverName().getString());
        if (name.contains(fullTitle) || name.contains(baseName)) return true;
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return false;
        for (var line : lore.lines()) {
            String plain = stripFormatting(line.getString());
            if (plain.contains(fullTitle) || plain.contains(baseName)) return true;
        }
        return false;
    }

    private static String stripFormatting(String text) {
        return text.replaceAll("(?i)§[0-9a-fk-orx]", "").toLowerCase(Locale.ROOT);
    }

    static Style activeCustomStyle(ToolkitConfig config) {
        return config.runeCooldownHudStyle.isCustom() ? config.runeCooldownHudStyle : Style.COMPACT;
    }

    static int clampSize(int size) {
        return Math.round(Math.clamp(size, SIZES.getFirst(), SIZES.getLast()) / 10f) * 10;
    }

    static void changeSize(int steps) {
        var config = ToolkitConfig.get();
        config.runeCooldownHudSize = clampSize(config.runeCooldownHudSize + steps * 10);
        if (!config.runeCooldownHudStyle.isCustom()) config.runeCooldownHudStyle = Style.COMPACT;
    }

    static void resetPosition(ToolkitConfig config) {
        config.runeCooldownHudX = DEFAULT_X;
        config.runeCooldownHudY = DEFAULT_Y;
    }

    private static float scale(Style style) {
        var cfg = ToolkitConfig.get();
        return (style.matchesEarningsSize() ? cfg.earningsHudSize : cfg.runeCooldownHudSize) / 100f;
    }

    private static int inlineWidth(Minecraft mc, List<StyledCard> cards, boolean showIcons) {
        int cur = 5;
        for (int i = 0; i < cards.size(); i++) {
            var entry = cards.get(i);
            if (i > 0) cur += 9;
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            if (hasIcon) {
                cur += 12;
            } else {
                cur += mc.font.width(initials(entry.card.title())) + 3;
            }
            cur += mc.font.width(entry.card.status());
        }
        return Math.max(44, cur + 5);
    }

    private static int baseWidth(Minecraft mc, Style style, List<StyledCard> cards, boolean showIcons) {
        return switch (style) {
            case COMPACT -> showIcons ? COMPACT_ICON_W : COMPACT_W;
            case DETAILED -> showIcons ? DETAILED_ICON_W : DETAILED_W;
            case PANEL -> showIcons ? PANEL_ICON_W : PANEL_W;
            case INLINE -> inlineWidth(mc, cards, showIcons);
            case BADGES -> Math.max(1, cards.size()) * (BADGE_W + BADGE_GAP) - BADGE_GAP;
            case MINIMAL -> showIcons ? MINIMAL_ICON_W : MINIMAL_W;
            case SERVER -> SERVER_PREVIEW_W;
        };
    }

    private static int baseHeight(Style style, int count) {
        int rows = Math.max(1, count);
        return switch (style) {
            case COMPACT -> rows * (COMPACT_H + COMPACT_GAP) - COMPACT_GAP;
            case DETAILED -> rows * (DETAILED_H + DETAILED_GAP) - DETAILED_GAP;
            case PANEL -> rows * PANEL_ROW_H + PANEL_PAD_Y * 2;
            case INLINE -> INLINE_H;
            case BADGES -> BADGE_H;
            case MINIMAL -> rows * (MINIMAL_H + MINIMAL_GAP) - MINIMAL_GAP;
            case SERVER -> rows * (SERVER_PREVIEW_H + SERVER_PREVIEW_GAP) - SERVER_PREVIEW_GAP;
        };
    }

    static int width() {
        var cfg = ToolkitConfig.get();
        Style style = activeCustomStyle(cfg);
        return (int)Math.ceil(baseWidth(Minecraft.getInstance(), style, previewCards(), cfg.runeCooldownShowIcons) * scale(style));
    }

    private static int width(Minecraft mc, Style style, List<StyledCard> cards, boolean showIcons) {
        return (int)Math.ceil(baseWidth(mc, style, cards, showIcons) * scale(style));
    }

    private static int height(Style style, int count) {
        return (int)Math.ceil(baseHeight(style, count) * scale(style));
    }

    static int previewHeight() {
        return height(activeCustomStyle(ToolkitConfig.get()), previewCards().size());
    }

    static int x(int viewportWidth) {
        return Math.clamp(ToolkitConfig.get().runeCooldownHudX, 2, Math.max(2, viewportWidth - width() - 2));
    }

    private static int x(int viewportWidth, Minecraft mc, Style style, List<StyledCard> cards, boolean showIcons) {
        return Math.clamp(ToolkitConfig.get().runeCooldownHudX, 2, Math.max(2, viewportWidth - width(mc, style, cards, showIcons) - 2));
    }

    private static int y(int viewportHeight, Style style, int count) {
        return Math.clamp(ToolkitConfig.get().runeCooldownHudY, 2, Math.max(2, viewportHeight - height(style, count) - 2));
    }

    static int previewY(int viewportHeight) {
        return y(viewportHeight, activeCustomStyle(ToolkitConfig.get()), previewCards().size());
    }

    static void render(GuiGraphicsExtractor graphics, Minecraft mc) {
        var config = ToolkitConfig.get();
        if (frameLevel.get() != mc.level || VISIBLE.isEmpty() || !config.runeCooldownHudVisible || !config.runeCooldownHudStyle.isCustom()) return;
        if (mc.gui.screen() != null || mc.gui.hud.isHidden() || BlackoutManager.isActive()) return;
        var cards = VISIBLE.values().stream()
            .sorted(Comparator.comparing((VisibleCard v) -> v.viewY).reversed())
            .map(v -> new StyledCard(v.card, v.accentRgb, config.runeCooldownShowIcons ? resolveLiveIcon(mc, v) : ItemStack.EMPTY))
            .toList();
        Style style = config.runeCooldownHudStyle;
        boolean showIcons = config.runeCooldownShowIcons;
        int drawX = x(graphics.guiWidth(), mc, style, cards, showIcons);
        int drawY = y(graphics.guiHeight(), style, cards.size());
        renderCardsAt(graphics, mc, cards, style, showIcons, drawX, drawY, scale(style), graphics.guiHeight() - 4);
    }

    static void preview(GuiGraphicsExtractor graphics, Minecraft mc) {
        var config = ToolkitConfig.get();
        Style style = activeCustomStyle(config);
        boolean showIcons = config.runeCooldownShowIcons;
        var cards = previewCards();
        renderCardsAt(graphics, mc, cards, style, showIcons,
            x(graphics.guiWidth()), previewY(graphics.guiHeight()), scale(style), graphics.guiHeight() - 4);
    }

    /** Renders a scaled live miniature of any style inside a Settings preview tile. */
    static void renderStylePreview(GuiGraphicsExtractor graphics, Minecraft mc, Style style,
                                   int boxX, int boxY, int boxW, int boxH, boolean showIcons) {
        var cards = previewCards();
        int bw = baseWidth(mc, style, cards, showIcons);
        int bh = baseHeight(style, cards.size());
        float fitScale = Math.min(1.0f, Math.min((boxW - 8) / (float)bw, (boxH - 6) / (float)bh));
        fitScale = Math.max(0.45f, fitScale);
        int drawX = boxX + Math.max(2, Math.round((boxW - bw * fitScale) / 2f));
        int drawY = boxY + Math.max(2, Math.round((boxH - bh * fitScale) / 2f));
        renderCardsAt(graphics, mc, cards, style, showIcons, drawX, drawY, fitScale, Integer.MAX_VALUE);
    }

    private static void renderCardsAt(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards,
                                      Style style, boolean showIcons, int x, int y, float renderScale, int maxViewportHeight) {
        if (cards.isEmpty()) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(renderScale, renderScale);
        switch (style) {
            case COMPACT -> renderCompact(graphics, mc, cards, showIcons, maxViewportHeight, renderScale);
            case DETAILED -> renderDetailed(graphics, mc, cards, showIcons, maxViewportHeight, renderScale);
            case PANEL -> renderPanel(graphics, mc, cards, showIcons, maxViewportHeight, renderScale);
            case INLINE -> renderInline(graphics, mc, cards, showIcons);
            case BADGES -> renderBadges(graphics, mc, cards, showIcons);
            case MINIMAL -> renderMinimal(graphics, mc, cards, showIcons, maxViewportHeight, renderScale);
            case SERVER -> renderServerPreview(graphics, mc, cards);
        }
        graphics.pose().popMatrix();
    }

    private static int maxRows(int count, int cardH, int gap, int maxViewportHeight, float renderScale) {
        if (maxViewportHeight == Integer.MAX_VALUE) return count;
        int avail = (int)(maxViewportHeight / renderScale);
        return Math.min(count, Math.max(1, (avail + gap) / (cardH + gap)));
    }

    private static void renderCompact(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards,
                                      boolean showIcons, int maxViewportHeight, float renderScale) {
        var palette = ToolkitTheme.palette();
        int w = showIcons ? COMPACT_ICON_W : COMPACT_W;
        int rows = maxRows(cards.size(), COMPACT_H, COMPACT_GAP, maxViewportHeight, renderScale);
        for (int i = 0; i < rows; i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int top = i * (COMPACT_H + COMPACT_GAP);
            int accent = resolveAccent(entry, palette);
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            int textX = hasIcon ? 22 : 9;
            int statusW = mc.font.width(card.status());
            int titleW = w - textX - statusW - 10;
            String title = clip(mc, card.title(), titleW);

            ToolkitTheme.fillRound(graphics, 0, top, w, COMPACT_H, 3, palette.panel());
            ToolkitTheme.outlineRound(graphics, 0, top, w, COMPACT_H, 3, palette.border());
            graphics.fill(3, top + 4, 5, top + 14, accent);
            if (hasIcon) drawScaledItem(graphics, entry.icon, 7, top + 3, 12);
            graphics.text(mc.font, title, textX, top + 5, palette.text(), false);
            graphics.text(mc.font, card.status(), w - statusW - 6, top + 5,
                card.ready() ? palette.moneyText() : palette.muted(), false);
            drawProgressBar(graphics, 4, top + COMPACT_H - 3, w - 8, 2, progress(card), palette.recessed(), accent);
        }
    }

    private static void renderDetailed(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards,
                                       boolean showIcons, int maxViewportHeight, float renderScale) {
        var palette = ToolkitTheme.palette();
        int w = showIcons ? DETAILED_ICON_W : DETAILED_W;
        int rows = maxRows(cards.size(), DETAILED_H, DETAILED_GAP, maxViewportHeight, renderScale);
        for (int i = 0; i < rows; i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int top = i * (DETAILED_H + DETAILED_GAP);
            int accent = resolveAccent(entry, palette);
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            int textX = hasIcon ? 31 : 8;
            int textW = w - textX - 6;

            ToolkitTheme.card(graphics, 0, top, w, DETAILED_H, 4, palette.panel(),
                card.ready() ? palette.moneyText() : palette.border());
            if (hasIcon) {
                ToolkitTheme.itemBadge(graphics, 4, top + 4, 22, false);
                graphics.item(entry.icon, 7, top + 7);
            } else {
                graphics.fill(3, top + 5, 5, top + DETAILED_H - 5, accent);
            }
            graphics.text(mc.font, clip(mc, card.title(), textW), textX, top + 5, palette.text(), false);
            String sub = card.ready() ? "Ready to use" : "Cooldown: " + card.status();
            ToolkitTheme.text(graphics, mc.font, clip(mc, sub, (int)(textW / 0.85f)), textX, top + 15,
                card.ready() ? palette.moneyText() : palette.muted(), 0.85f);
            drawProgressBar(graphics, textX, top + DETAILED_H - 5, w - textX - 6, 2, progress(card), palette.recessed(), accent);
        }
    }

    private static void renderPanel(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards,
                                    boolean showIcons, int maxViewportHeight, float renderScale) {
        var palette = ToolkitTheme.palette();
        int w = showIcons ? PANEL_ICON_W : PANEL_W;
        int availRows = maxViewportHeight == Integer.MAX_VALUE
            ? cards.size()
            : Math.min(cards.size(), Math.max(1, (int)((maxViewportHeight / renderScale) - PANEL_PAD_Y * 2) / PANEL_ROW_H));
        int h = availRows * PANEL_ROW_H + PANEL_PAD_Y * 2;
        BoosterHudOverlay.drawGlassCard(graphics, 0, 0, w, h, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
        int textColor = ToolkitAppearance.hud().readoutColorOr(0xFFFFFFFF);
        for (int i = 0; i < availRows; i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int rowTop = PANEL_PAD_Y + i * PANEL_ROW_H;
            if (i > 0) graphics.fill(5, rowTop - 1, w - 5, rowTop, 0x1AFFFFFF);
            int accent = resolveAccent(entry, palette);
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            int textX = hasIcon ? 18 : 10;
            int statusW = mc.font.width(card.status());
            int titleW = w - textX - statusW - 10;
            if (hasIcon) {
                drawScaledItem(graphics, entry.icon, 5, rowTop + 2, 10);
            } else {
                graphics.fill(5, rowTop + 3, 7, rowTop + 11, accent);
            }
            graphics.text(mc.font, clip(mc, card.title(), titleW), textX, rowTop + 3, textColor, true);
            graphics.text(mc.font, card.status(), w - statusW - 6, rowTop + 3,
                card.ready() ? ToolkitTheme.MONEY_TIMER : 0xFFB8C0CC, true);
        }
    }

    private static void renderInline(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards, boolean showIcons) {
        int w = inlineWidth(mc, cards, showIcons);
        BoosterHudOverlay.drawGlassPill(graphics, 0, 0, w, INLINE_H, BoosterHudOverlay.HUD_GLASS_BG, BoosterHudOverlay.HUD_GLASS_BORDER);
        int textColor = ToolkitAppearance.hud().readoutColorOr(0xFFFFFFFF);
        int curX = 5;
        for (int i = 0; i < cards.size(); i++) {
            var entry = cards.get(i);
            var card = entry.card;
            if (i > 0) {
                graphics.fill(curX + 4, 3, curX + 5, INLINE_H - 3, 0x44FFFFFF);
                curX += 9;
            }
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            if (hasIcon) {
                drawScaledItem(graphics, entry.icon, curX, 1, 10);
                curX += 12;
            } else {
                String tag = initials(card.title());
                graphics.text(mc.font, tag, curX, 3, 0xFFB8C0CC, true);
                curX += mc.font.width(tag) + 3;
            }
            graphics.text(mc.font, card.status(), curX, 3,
                card.ready() ? ToolkitTheme.MONEY_TIMER : textColor, true);
            curX += mc.font.width(card.status());
        }
    }

    private static void renderBadges(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards, boolean showIcons) {
        var palette = ToolkitTheme.palette();
        for (int i = 0; i < cards.size(); i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int left = i * (BADGE_W + BADGE_GAP);
            int accent = resolveAccent(entry, palette);
            boolean hasIcon = showIcons && !entry.icon.isEmpty();

            ToolkitTheme.card(graphics, left, 0, BADGE_W, BADGE_H, 4, palette.panel(),
                card.ready() ? palette.moneyText() : palette.border());
            if (hasIcon) {
                graphics.item(entry.icon, left + (BADGE_W - 16) / 2, 3);
            } else {
                String tag = initials(card.title());
                ToolkitTheme.fillRound(graphics, left + 9, 4, 20, 14, 3, palette.recessed());
                int tw = mc.font.width(tag);
                graphics.text(mc.font, tag, left + (BADGE_W - tw) / 2, 7, accent, false);
            }
            drawProgressBar(graphics, left + 4, 21, BADGE_W - 8, 2, progress(card), palette.recessed(), accent);
            String label = compactStatus(card);
            float ts = 0.78f;
            int lw = Math.round(mc.font.width(label) * ts);
            ToolkitTheme.text(graphics, mc.font, label, left + Math.max(2, (BADGE_W - lw) / 2), 25,
                card.ready() ? palette.moneyText() : palette.text(), ts);
        }
    }

    private static void renderMinimal(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards,
                                      boolean showIcons, int maxViewportHeight, float renderScale) {
        var palette = ToolkitTheme.palette();
        int w = showIcons ? MINIMAL_ICON_W : MINIMAL_W;
        int rows = maxRows(cards.size(), MINIMAL_H, MINIMAL_GAP, maxViewportHeight, renderScale);
        int bg = (0xB8 << 24) | (palette.panel() & 0x00FFFFFF);
        for (int i = 0; i < rows; i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int top = i * (MINIMAL_H + MINIMAL_GAP);
            int accent = resolveAccent(entry, palette);
            boolean hasIcon = showIcons && !entry.icon.isEmpty();
            int textX = hasIcon ? 16 : 9;
            float ts = 0.9f;
            int statusW = Math.round(mc.font.width(card.status()) * ts);
            int titleW = (int)((w - textX - statusW - 8) / ts);

            ToolkitTheme.fillRound(graphics, 0, top, w, MINIMAL_H, 2, bg);
            if (hasIcon) {
                drawScaledItem(graphics, entry.icon, 3, top + 2, 10);
            } else {
                graphics.fill(3, top + 4, 6, top + 10, accent);
            }
            ToolkitTheme.text(graphics, mc.font, clip(mc, card.title(), titleW), textX, top + 3, palette.text(), ts);
            ToolkitTheme.text(graphics, mc.font, card.status(), w - statusW - 4, top + 3,
                card.ready() ? palette.moneyText() : palette.muted(), ts);
        }
    }

    private static void renderServerPreview(GuiGraphicsExtractor graphics, Minecraft mc, List<StyledCard> cards) {
        // Miniature likeness of Complex's native Adorn server card so players can compare styles directly.
        int w = SERVER_PREVIEW_W;
        for (int i = 0; i < cards.size(); i++) {
            var entry = cards.get(i);
            var card = entry.card;
            int top = i * (SERVER_PREVIEW_H + SERVER_PREVIEW_GAP);
            ToolkitTheme.fillRound(graphics, 0, top, w, SERVER_PREVIEW_H, 2, 0xE62E3036);
            ToolkitTheme.outlineRound(graphics, 0, top, w, SERVER_PREVIEW_H, 2, 0xFF5D626E);
            ToolkitTheme.fillRound(graphics, 3, top + 3, 24, 24, 2, 0xFF23252A);
            ToolkitTheme.outlineRound(graphics, 3, top + 3, 24, 24, 2, 0xFF4A4E58);
            if (!entry.icon.isEmpty()) graphics.item(entry.icon, 7, top + 7);
            int titleColor = entry.accentRgb != 0 ? entry.accentRgb : 0xFFE5485A;
            graphics.text(mc.font, clip(mc, card.title(), w - 36), 31, top + 5, titleColor, false);
            String sub = card.ready() ? "Ready!" : "Cooldown: " + card.status();
            ToolkitTheme.text(graphics, mc.font, sub, 31, top + 15, 0xFFD9DCE2, 0.85f);
            drawProgressBar(graphics, 31, top + SERVER_PREVIEW_H - 5, w - 36, 3, progress(card), 0xFF1F2126, 0xFF7BC950);
        }
    }

    private static void drawScaledItem(GuiGraphicsExtractor graphics, ItemStack icon, int x, int y, int targetSize) {
        if (icon == null || icon.isEmpty()) return;
        float factor = targetSize / 16f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(factor, factor);
        graphics.item(icon, 0, 0);
        graphics.pose().popMatrix();
    }

    private static void drawProgressBar(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                        float ratio, int trackColor, int fillColor) {
        if (width <= 0 || height <= 0) return;
        graphics.fill(x, y, x + width, y + height, trackColor);
        int fillW = Math.clamp(Math.round(width * ratio), 0, width);
        if (fillW > 0) graphics.fill(x, y, x + fillW, y + height, fillColor);
    }

    private static float progress(HudCard card) {
        if (card.ready() || card.remainingSeconds() <= 0) return 1.0f;
        String key = card.title().toLowerCase(Locale.ROOT);
        int total = Math.max(card.totalSeconds(), OBSERVED_MAX_SECONDS.getOrDefault(key, 0));
        if (total <= 0) return 0.5f;
        return Math.clamp(1.0f - (card.remainingSeconds() / (float)Math.max(total, card.remainingSeconds())), 0.08f, 1.0f);
    }

    private static int resolveAccent(StyledCard entry, ToolkitPalette palette) {
        if (entry.card.ready()) return palette.moneyText();
        int rgb = entry.accentRgb;
        if (rgb != 0) {
            int r = (rgb >>> 16) & 0xFF, g = (rgb >>> 8) & 0xFF, b = rgb & 0xFF;
            if (r + g + b >= 120) return rgb;
        }
        return palette.accentTrack();
    }

    private static String clip(Minecraft mc, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (mc.font.width(text) <= maxWidth) return text;
        return mc.font.plainSubstrByWidth(text, Math.max(0, maxWidth - mc.font.width("…"))) + "…";
    }

    private static String compactStatus(HudCard card) {
        return card.ready() ? "Ready" : card.status().replace(" ", "");
    }

    private static String initials(String title) {
        var out = new StringBuilder(2);
        for (String part : title.split("\\s+")) {
            if (part.isEmpty()) continue;
            char c = part.charAt(0);
            if (Character.isLetter(c)) {
                out.append(Character.toUpperCase(c));
                if (out.length() == 2) break;
            }
        }
        return out.isEmpty() ? "R" : out.toString();
    }
}
