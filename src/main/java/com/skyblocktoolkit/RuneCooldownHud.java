package com.skyblocktoolkit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.moneybooster.BoosterHudOverlay;
import com.skyblocktoolkit.SeasonalCooldowns.HudCard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import org.joml.Vector3f;
import java.lang.ref.WeakReference;
import java.util.*;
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
        final String label, description;
        Style(String label, String description) { this.label = label; this.description = description; }
        boolean isCustom() { return this != SERVER; }
        boolean matchesEarningsSize() { return this == PANEL || this == INLINE; }
        static Style fromConfig(String v) {
            if (v == null) return PANEL;
            return switch (v) { case "CUSTOM", "HIDDEN", "COMPACT" -> COMPACT; case "DETAILED" -> DETAILED; case "INLINE" -> INLINE; case "BADGES" -> BADGES; case "MINIMAL" -> MINIMAL; case "SERVER" -> SERVER; default -> PANEL; };
        }
    }

    static final int DEFAULT_X = 12, DEFAULT_Y = 31, DEFAULT_SIZE = 80;
    static final List<Integer> SIZES = List.of(60, 70, 80, 90, 100, 110, 120, 130, 140, 150);

    private record ColorSpan(int start, int end, int rgb) {}
    private record StyledCard(HudCard card, int accentRgb, ItemStack icon) {}
    private static final class VisibleCard {
        final HudCard card; final float viewX, viewY; final int accentRgb;
        ItemStack icon = ItemStack.EMPTY; float iconX = Float.MAX_VALUE;
        VisibleCard(HudCard card, float x, float y, int rgb) { this.card = card; viewX = x; viewY = y; accentRgb = rgb; }
    }
    private record DisplayContent(List<HudCard> cards, List<Integer> accents, boolean decorative) {}
    private record CardAnchor(float x, float y, int rows) {}
    private record AdornLayer(float x, float y, ItemStack icon, Runnable submit) {
        boolean belongsTo(CardAnchor l) { return Math.abs(x - l.x) <= 58 && y <= l.y + 10 && y >= l.y - 16 - (l.rows - 1) * 11f; }
    }

    private static final Map<Component, DisplayContent> PARSED = new WeakHashMap<>();
    private static final Map<String, VisibleCard> VISIBLE = new HashMap<>();
    private static final Map<String, Integer> OBSERVED_MAX = new HashMap<>();
    private static final Map<String, ItemStack> EQUIPPED_ICONS = new HashMap<>(), DISPLAY_ICONS = new HashMap<>();
    private static final Map<ItemDisplayEntityRenderState, ItemStack> ITEM_STACKS = new IdentityHashMap<>();
    private static final List<AdornLayer> LAYERS = new ArrayList<>();
    private static final List<CardAnchor> LABELS = new ArrayList<>();
    private static final Vector3f VIEW_POS = new Vector3f();
    private static WeakReference<ClientLevel> frameLevel = new WeakReference<>(null);
    private static long equippedScanAt;
    private static boolean replaceInFrame, collectingLayers;
    private static float viewAspect;
    private static List<StyledCard> previewCards;

    private RuneCooldownHud() {}

    private static List<StyledCard> previewCards() {
        if (previewCards != null) return previewCards;
        ItemStack boots = ToolkitTheme.iconStack(Items.GOLDEN_BOOTS), hoe = ToolkitTheme.iconStack(Items.DIAMOND_HOE);
        var cards = List.of(
            new StyledCard(new HudCard("Shuffle Deck V", "2m 29s", false, 149, 300), 0xFFE5485A, boots),
            new StyledCard(new HudCard("Soulmate III", "Ready", true, 0, 300), 0xFFD06CE5, hoe));
        if (!boots.isEmpty()) previewCards = cards;
        return cards;
    }

    public static void beginWorldFrame(Minecraft mc) {
        VISIBLE.clear(); LAYERS.clear(); LABELS.clear(); ITEM_STACKS.clear(); collectingLayers = false;
        if (frameLevel.get() != mc.level) {
            PARSED.clear(); OBSERVED_MAX.clear(); EQUIPPED_ICONS.clear(); DISPLAY_ICONS.clear();
            equippedScanAt = 0; frameLevel = new WeakReference<>(mc.level);
        }
        var server = mc.getCurrentServer(); var cfg = ToolkitConfig.get();
        replaceInFrame = (!cfg.runeCooldownHudVisible || cfg.runeCooldownHudStyle.isCustom())
            && mc.level != null && mc.getConnection() != null && server != null && ComplexPackCache.isComplexServer(server.ip);
        viewAspect = Math.max(1, mc.getWindow().getWidth()) / (float) Math.max(1, mc.getWindow().getHeight());
    }

    public static void recordItemDisplay(ItemDisplayEntityRenderState state, Display.ItemDisplay.ItemRenderState rs) {
        if (replaceInFrame && state != null && rs != null && rs.itemStack() != null && !rs.itemStack().isEmpty())
            ITEM_STACKS.put(state, rs.itemStack().copy());
    }

    public static void beginDisplayBatch() { collectingLayers = replaceInFrame; }
    public static boolean collectingDisplayLayers() { return collectingLayers; }

    public static boolean deferDisplay(DisplayEntityRenderState state, PoseStack pose, int light, Consumer<PoseStack> submit) {
        var m = pose.last().pose();
        var view = RenderSystem.getModelViewStack().transformPosition(m.m30(), m.m31(), m.m32(), VIEW_POS);
        if (!(Math.abs(view.y - 600f) <= 110f)) return false;
        DisplayContent content = null; ItemStack icon = ItemStack.EMPTY;
        if (state instanceof TextDisplayEntityRenderState text) {
            content = PARSED.computeIfAbsent(text.textRenderState.text(), RuneCooldownHud::readDisplay);
            if (content.cards.isEmpty() && !content.decorative) return false;
        } else if (state instanceof ItemDisplayEntityRenderState itemState) {
            ItemStack cap = ITEM_STACKS.get(itemState); if (cap != null) icon = cap;
        } else return false;

        int anchor = (light >>> 20) & 15;
        float s9 = 9f / 16f, x = view.x * s9 * viewAspect;
        if (anchor < 15) { float ax = (2 * anchor / 14f - 1) * 178f; x = ax * s9 * viewAspect + view.x - ax; }
        if (content != null && !content.cards.isEmpty()) {
            LABELS.add(new CardAnchor(x, view.y, content.cards.size()));
            if (ToolkitConfig.get().runeCooldownHudVisible) {
                float rowY = view.y;
                for (int i = 0; i < content.cards.size(); i++) {
                    var card = content.cards.get(i);
                    String key = card.title().toLowerCase(Locale.ROOT);
                    if (card.remainingSeconds() > 0) OBSERVED_MAX.merge(key, card.remainingSeconds(), Math::max);
                    VISIBLE.put(key, new VisibleCard(card, x, rowY, i < content.accents.size() ? content.accents.get(i) : 0));
                    rowY -= 11f;
                }
            }
        } else {
            var snap = new PoseStack(); snap.last().set(pose.last());
            LAYERS.add(new AdornLayer(x, view.y, icon, () -> submit.accept(snap)));
        }
        return true;
    }

    private static DisplayContent readDisplay(Component text) {
        var vis = new StringBuilder(); var spans = new ArrayList<ColorSpan>();
        boolean[] hasWord = {false}; var defFont = net.minecraft.network.chat.Style.EMPTY.getFont();
        text.visit((style, s) -> {
            var col = style.getColor();
            if (col == null || col.getValue() != 0x040609) {
                int st = vis.length(); vis.append(s);
                if (col != null && !s.isBlank()) spans.add(new ColorSpan(st, vis.length(), 0xFF000000 | (col.getValue() & 0xFFFFFF)));
                if (style.getFont().equals(defFont) && s.codePoints().anyMatch(Character::isLetterOrDigit)) hasWord[0] = true;
            }
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        String raw = vis.toString(), rawLow = raw.toLowerCase(Locale.ROOT);
        var cards = SeasonalCooldowns.readCards(raw);
        var accents = new ArrayList<Integer>(cards.size());
        int from = 0;
        for (var c : cards) {
            int pos = rawLow.indexOf(c.title().toLowerCase(Locale.ROOT), from), rgb = 0;
            if (pos >= 0) {
                from = pos + c.title().length();
                for (var sp : spans) if (sp.end > pos && sp.start <= from) { rgb = sp.rgb; break; }
            }
            if (rgb == 0 && !spans.isEmpty()) rgb = spans.getFirst().rgb;
            accents.add(rgb);
        }
        return new DisplayContent(cards, accents, cards.isEmpty() && !hasWord[0]);
    }

    public static void finishDisplayBatch() {
        if (!collectingLayers) return;
        collectingLayers = false;
        try {
            for (var l : LAYERS) {
                if (LABELS.stream().noneMatch(l::belongsTo)) l.submit.run();
                else if (!l.icon.isEmpty()) attachIcon(l);
            }
        } finally { LAYERS.clear(); LABELS.clear(); }
    }

    private static void attachIcon(AdornLayer l) {
        VisibleCard best = null; float bDy = Float.MAX_VALUE, bDx = Float.MAX_VALUE;
        for (var c : VISIBLE.values()) {
            float dx = Math.abs(l.x - c.viewX);
            if (dx > 58 || l.y > c.viewY + 10 || l.y < c.viewY - 16) continue;
            float dy = Math.abs(l.y - c.viewY);
            if (dy < bDy || (Math.abs(dy - bDy) < 0.01f && dx < bDx)) { best = c; bDy = dy; bDx = dx; }
        }
        if (best != null && (best.icon.isEmpty() || l.x < best.iconX)) { best.icon = l.icon; best.iconX = l.x; }
    }

    private static ItemStack resolveLiveIcon(Minecraft mc, VisibleCard v) {
        String key = v.card.title().toLowerCase(Locale.ROOT);
        if (mc.player != null) {
            long now = System.currentTimeMillis();
            if (now - equippedScanAt > 1000L) { EQUIPPED_ICONS.clear(); equippedScanAt = now; }
            var eq = EQUIPPED_ICONS.computeIfAbsent(key, k -> findEquippedRuneItem(mc, k));
            if (!eq.isEmpty()) return eq;
        }
        if (!v.icon.isEmpty()) { DISPLAY_ICONS.put(key, v.icon); return v.icon; }
        return DISPLAY_ICONS.getOrDefault(key, ItemStack.EMPTY);
    }

    private static ItemStack findEquippedRuneItem(Minecraft mc, String full) {
        String base = full.replaceAll("\\s+[ivxlcdm]{1,8}$", "").strip();
        if (base.isEmpty()) return ItemStack.EMPTY;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            var s = mc.player.getItemBySlot(slot); if (mentionsRune(s, full, base)) return s.copy();
        }
        var inv = mc.player.getInventory();
        for (int i = 0; i < Math.min(36, inv.getContainerSize()); i++) {
            var s = inv.getItem(i); if (mentionsRune(s, full, base)) return s.copy();
        }
        return ItemStack.EMPTY;
    }

    private static boolean mentionsRune(ItemStack s, String full, String base) {
        if (s == null || s.isEmpty()) return false;
        String n = stripFormatting(s.getHoverName().getString()).toLowerCase(Locale.ROOT);
        if (n.contains(full) || n.contains(base)) return true;
        var lore = s.get(DataComponents.LORE);
        if (lore != null) for (var l : lore.lines()) {
            String p = stripFormatting(l.getString()).toLowerCase(Locale.ROOT);
            if (p.contains(full) || p.contains(base)) return true;
        }
        return false;
    }

    static Style activeCustomStyle(ToolkitConfig c) { return c.runeCooldownHudStyle.isCustom() ? c.runeCooldownHudStyle : Style.COMPACT; }
    static int clampSize(int sz) { return Math.round(Math.clamp(sz, SIZES.getFirst(), SIZES.getLast()) / 10f) * 10; }
    static void changeSize(int steps) {
        var c = ToolkitConfig.get(); c.runeCooldownHudSize = clampSize(c.runeCooldownHudSize + steps * 10);
        if (!c.runeCooldownHudStyle.isCustom()) c.runeCooldownHudStyle = Style.COMPACT;
    }
    static void resetPosition(ToolkitConfig c) { c.runeCooldownHudX = DEFAULT_X; c.runeCooldownHudY = DEFAULT_Y; c.clearHudAnchor("runeCooldown"); }
    private static float scale(Style s) { var c = ToolkitConfig.get(); return (s.matchesEarningsSize() ? c.earningsHudSize : c.runeCooldownHudSize) / 100f; }

    private static int inlineWidth(Minecraft mc, List<StyledCard> cards, boolean icons) {
        int cur = 5;
        for (int i = 0; i < cards.size(); i++) {
            var e = cards.get(i); if (i > 0) cur += 9;
            cur += icons && !e.icon.isEmpty() ? 12 : Math.round(mc.font.width(initials(e.card.title())) * 0.78f) + 3;
            cur += Math.round(mc.font.width(e.card.status()) * 0.86f);
        }
        return Math.max(40, cur + 5);
    }

    private static int baseWidth(Minecraft mc, Style s, List<StyledCard> cards, boolean icons) {
        return switch (s) {
            case COMPACT -> icons ? 150 : 136; case DETAILED -> icons ? 158 : 134; case PANEL -> icons ? 132 : 120;
            case INLINE -> inlineWidth(mc, cards, icons); case BADGES -> Math.max(1, cards.size()) * 42 - 4;
            case MINIMAL -> icons ? 134 : 122; case SERVER -> 158;
        };
    }

    private static int baseHeight(Style s, int count) {
        int r = Math.max(1, count);
        return switch (s) {
            case COMPACT -> r * 23 - 3; case DETAILED, SERVER -> r * 33 - 3; case PANEL -> r * 15 + 5;
            case INLINE -> 15; case BADGES -> 35; case MINIMAL -> r * 16 - 2;
        };
    }

    static int width() { var c = ToolkitConfig.get(); Style s = activeCustomStyle(c); return (int) Math.ceil(baseWidth(Minecraft.getInstance(), s, previewCards(), c.runeCooldownShowIcons) * scale(s)); }
    private static int height(Style s, int n) { return (int) Math.ceil(baseHeight(s, n) * scale(s)); }
    static int previewHeight() { return height(activeCustomStyle(ToolkitConfig.get()), previewCards().size()); }
    static int x(int vw) { var c = ToolkitConfig.get(); int w = width(); return HudAnchor.resolveX(c.hudAnchor("runeCooldown"), c.runeCooldownHudX, c.runeCooldownHudY, c.runeCooldownHudX, w, w, vw, 2, 12); }
    static int previewY(int vh) { var c = ToolkitConfig.get(); int h = previewHeight(); return HudAnchor.resolveY(c.hudAnchor("runeCooldown"), c.runeCooldownHudX, c.runeCooldownHudY, c.runeCooldownHudY, h, h, vh, 2, 2); }

    static void render(GuiGraphicsExtractor g, Minecraft mc) {
        var c = ToolkitConfig.get();
        if (frameLevel.get() != mc.level || VISIBLE.isEmpty() || !c.runeCooldownHudVisible || !c.runeCooldownHudStyle.isCustom()) return;
        if (mc.gui.screen() != null || mc.gui.hud.isHidden() || BlackoutManager.isActive()) return;
        var cards = VISIBLE.values().stream().sorted(Comparator.comparing((VisibleCard v) -> v.viewY).reversed())
            .map(v -> new StyledCard(v.card, v.accentRgb, c.runeCooldownShowIcons ? resolveLiveIcon(mc, v) : ItemStack.EMPTY)).toList();
        Style s = c.runeCooldownHudStyle; float sc = scale(s);
        int w = (int) Math.ceil(baseWidth(mc, s, cards, c.runeCooldownShowIcons) * sc), h = height(s, cards.size());
        int rx = HudAnchor.resolveX(c.hudAnchor("runeCooldown"), c.runeCooldownHudX, c.runeCooldownHudY, c.runeCooldownHudX, w, width(), g.guiWidth(), 2, 12);
        int ry = HudAnchor.resolveY(c.hudAnchor("runeCooldown"), c.runeCooldownHudX, c.runeCooldownHudY, c.runeCooldownHudY, h, previewHeight(), g.guiHeight(), 2, 2);
        renderAt(g, mc, cards, s, c.runeCooldownShowIcons, rx, ry, sc, g.guiHeight() - 4);
    }

    static void preview(GuiGraphicsExtractor g, Minecraft mc) {
        var c = ToolkitConfig.get(); Style s = activeCustomStyle(c);
        renderAt(g, mc, previewCards(), s, c.runeCooldownShowIcons, x(g.guiWidth()), previewY(g.guiHeight()), scale(s), g.guiHeight() - 4);
    }

    static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        var cards = previewCards();
        int bw = baseWidth(mc, style, cards, icons), bh = baseHeight(style, cards.size());
        if (bw <= 0 || bh <= 0) return;
        float fit = Math.clamp(Math.min((w - 8) / (float) bw, (h - 6) / (float) bh), 0.45f, 1.0f);
        int dx = x + Math.max(2, Math.round((w - bw * fit) / 2f));
        int dy = y + Math.max(2, Math.round((h - bh * fit) / 2f));
        renderAt(g, mc, cards, style, icons, dx, dy, fit, Integer.MAX_VALUE);
    }

    private static void renderAt(GuiGraphicsExtractor g, Minecraft mc, List<StyledCard> cards, Style s, boolean icons, int x, int y, float sc, int maxH) {
        if (cards.isEmpty()) return;
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(sc, sc);
        renderStyle(g, mc, cards, s, icons, maxH, sc);
        g.pose().popMatrix();
    }

    private static int maxRows(int n, int h, int gap, int maxH, float sc) {
        return maxH == Integer.MAX_VALUE ? n : Math.min(n, Math.max(1, ((int) (maxH / sc) + gap) / (h + gap)));
    }

    private static void renderStyle(GuiGraphicsExtractor g, Minecraft mc, List<StyledCard> cards, Style style, boolean icons, int maxH, float sc) {
        var pal = ToolkitTheme.palette();
        switch (style) {
            case COMPACT -> {
                int w = icons ? 150 : 136, rows = maxRows(cards.size(), 20, 3, maxH, sc);
                for (int i = 0; i < rows; i++) {
                    var e = cards.get(i); var c = e.card; int top = i * 23, acc = accent(e, pal); boolean hi = icons && !e.icon.isEmpty();
                    int tx = hi ? 22 : 9, sw = mc.font.width(c.status());
                    ToolkitTheme.fillRound(g, 0, top, w, 20, 3, pal.panel()); ToolkitTheme.outlineRound(g, 0, top, w, 20, 3, pal.border());
                    g.fill(3, top + 4, 5, top + 14, acc);
                    if (hi) drawScaledItem(g, e.icon, 7, top + 3, 12);
                    g.text(mc.font, clip(mc, c.title(), w - tx - sw - 10), tx, top + 5, pal.text(), false);
                    g.text(mc.font, c.status(), w - sw - 6, top + 5, c.ready() ? pal.moneyText() : pal.muted(), false);
                    drawProgressBar(g, 4, top + 17, w - 8, 2, progress(c), pal.recessed(), acc);
                }
            }
            case DETAILED -> {
                int w = icons ? 158 : 134, rows = maxRows(cards.size(), 30, 3, maxH, sc);
                for (int i = 0; i < rows; i++) {
                    var e = cards.get(i); var c = e.card; int top = i * 33, acc = accent(e, pal); boolean hi = icons && !e.icon.isEmpty();
                    int tx = hi ? 31 : 8, tw = w - tx - 6;
                    ToolkitTheme.card(g, 0, top, w, 30, 4, pal.panel(), c.ready() ? pal.moneyText() : pal.border());
                    if (hi) { ToolkitTheme.itemBadge(g, 4, top + 4, 22, false); g.item(e.icon, 7, top + 7); }
                    else g.fill(3, top + 5, 5, top + 25, acc);
                    g.text(mc.font, clip(mc, c.title(), tw), tx, top + 5, pal.text(), false);
                    ToolkitTheme.text(g, mc.font, clip(mc, c.ready() ? "Ready to use" : "Cooldown: " + c.status(), (int) (tw / 0.85f)), tx, top + 15, c.ready() ? pal.moneyText() : pal.muted(), 0.85f);
                    drawProgressBar(g, tx, top + 25, tw, 2, progress(c), pal.recessed(), acc);
                }
            }
            case PANEL -> {
                int w = icons ? 132 : 120;
                int rows = maxH == Integer.MAX_VALUE ? cards.size() : Math.min(cards.size(), Math.max(1, ((int) (maxH / sc) - 5) / 15));
                int h = rows * 15 + 5;
                ToolkitTheme.fillRound(g, 0, 0, w, h, 4, 0xB80C0F15);
                int valDefault = ToolkitAppearance.hud().readoutColorOr(0xFFF5F7FB);
                for (int i = 0; i < rows; i++) {
                    var e = cards.get(i); var c = e.card; int rt = 4 + i * 15; boolean hi = icons && !e.icon.isEmpty();
                    if (i > 0) g.fill(6, rt - 2, w - 6, rt - 1, 0x1EFFFFFF);
                    int tx = 6;
                    if (hi) { drawScaledItem(g, e.icon, tx, rt + 1, 10); tx += 13; }
                    int sw = Math.round(mc.font.width(c.status()) * 0.86f);
                    int maxTitle = Math.max(16, (int) ((w - tx - sw - 12) / 0.80f));
                    drawScaledHudText(g, mc, clip(mc, c.title(), maxTitle), tx, rt + 2.5f, 0xFFB8C0CE, 0.80f);
                    drawScaledHudText(g, mc, c.status(), w - 6 - sw, rt + 2f, c.ready() ? ToolkitTheme.MONEY_TIMER : valDefault, 0.86f);
                }
            }
            case INLINE -> {
                int w = inlineWidth(mc, cards, icons);
                ToolkitTheme.fillRound(g, 0, 0, w, 15, 3, 0xAC0C0F15);
                int valDefault = ToolkitAppearance.hud().readoutColorOr(0xFFF5F7FB), cx = 5;
                for (int i = 0; i < cards.size(); i++) {
                    var e = cards.get(i); var c = e.card;
                    if (i > 0) { g.fill(cx + 4, 4, cx + 5, 11, 0x1EFFFFFF); cx += 9; }
                    if (icons && !e.icon.isEmpty()) { drawScaledItem(g, e.icon, cx, 2, 10); cx += 12; }
                    else { String tag = initials(c.title()); drawScaledHudText(g, mc, tag, cx, 4.5f, 0xFFB8C0CE, 0.78f); cx += Math.round(mc.font.width(tag) * 0.78f) + 3; }
                    drawScaledHudText(g, mc, c.status(), cx, 4f, c.ready() ? ToolkitTheme.MONEY_TIMER : valDefault, 0.86f);
                    cx += Math.round(mc.font.width(c.status()) * 0.86f);
                }
            }
            case BADGES -> {
                for (int i = 0; i < cards.size(); i++) {
                    var e = cards.get(i); var c = e.card; int lx = i * 42, acc = accent(e, pal);
                    ToolkitTheme.card(g, lx, 0, 38, 35, 4, pal.panel(), c.ready() ? pal.moneyText() : pal.border());
                    if (icons && !e.icon.isEmpty()) g.item(e.icon, lx + 11, 3);
                    else { String tag = initials(c.title()); ToolkitTheme.fillRound(g, lx + 9, 4, 20, 14, 3, pal.recessed()); g.text(mc.font, tag, lx + (38 - mc.font.width(tag)) / 2, 7, acc, false); }
                    drawProgressBar(g, lx + 4, 21, 30, 2, progress(c), pal.recessed(), acc);
                    String lbl = c.ready() ? "Ready" : c.status().replace(" ", "");
                    ToolkitTheme.text(g, mc.font, lbl, lx + Math.max(2, (38 - Math.round(mc.font.width(lbl) * 0.78f)) / 2), 25, c.ready() ? pal.moneyText() : pal.text(), 0.78f);
                }
            }
            case MINIMAL -> {
                int w = icons ? 134 : 122, rows = maxRows(cards.size(), 14, 2, maxH, sc), bg = 0xB8000000 | (pal.panel() & 0xFFFFFF);
                for (int i = 0; i < rows; i++) {
                    var e = cards.get(i); var c = e.card; int top = i * 16; boolean hi = icons && !e.icon.isEmpty();
                    int tx = hi ? 16 : 9, sw = Math.round(mc.font.width(c.status()) * 0.9f);
                    ToolkitTheme.fillRound(g, 0, top, w, 14, 2, bg);
                    if (hi) drawScaledItem(g, e.icon, 3, top + 2, 10); else g.fill(3, top + 4, 6, top + 10, accent(e, pal));
                    ToolkitTheme.text(g, mc.font, clip(mc, c.title(), (int) ((w - tx - sw - 8) / 0.9f)), tx, top + 3, pal.text(), 0.9f);
                    ToolkitTheme.text(g, mc.font, c.status(), w - sw - 4, top + 3, c.ready() ? pal.moneyText() : pal.muted(), 0.9f);
                }
            }
            case SERVER -> {
                for (int i = 0; i < cards.size(); i++) {
                    var e = cards.get(i); var c = e.card; int top = i * 33;
                    ToolkitTheme.fillRound(g, 0, top, 158, 30, 2, 0xE62E3036); ToolkitTheme.outlineRound(g, 0, top, 158, 30, 2, 0xFF5D626E);
                    ToolkitTheme.fillRound(g, 3, top + 3, 24, 24, 2, 0xFF23252A); ToolkitTheme.outlineRound(g, 3, top + 3, 24, 24, 2, 0xFF4A4E58);
                    if (!e.icon.isEmpty()) g.item(e.icon, 7, top + 7);
                    g.text(mc.font, clip(mc, c.title(), 122), 31, top + 5, e.accentRgb != 0 ? e.accentRgb : 0xFFE5485A, false);
                    ToolkitTheme.text(g, mc.font, c.ready() ? "Ready!" : "Cooldown: " + c.status(), 31, top + 15, 0xFFD9DCE2, 0.85f);
                    drawProgressBar(g, 31, top + 25, 122, 3, progress(c), 0xFF1F2126, 0xFF7BC950);
                }
            }
        }
    }

    private static void drawScaledItem(GuiGraphicsExtractor g, ItemStack icon, int x, int y, int size) {
        if (icon == null || icon.isEmpty()) return;
        float factor = size / 16f;
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(factor, factor);
        g.item(icon, 0, 0);
        g.pose().popMatrix();
    }

    private static void drawProgressBar(GuiGraphicsExtractor g, int x, int y, int w, int h, float ratio, int track, int fill) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + h, track);
        int fw = Math.clamp(Math.round(w * ratio), 0, w);
        if (fw > 0) g.fill(x, y, x + fw, y + h, fill);
    }

    private static String stripFormatting(String text) {
        return text == null ? "" : text.replaceAll("(?i)§[0-9a-fk-orx]", "");
    }

    private static void drawScaledHudText(GuiGraphicsExtractor g, Minecraft mc, String text, float x, float y, int color, float scale) {
        g.pose().pushMatrix(); g.pose().translate(x, y); g.pose().scale(scale, scale);
        g.text(mc.font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static float progress(HudCard c) {
        if (c.ready() || c.remainingSeconds() <= 0) return 1f;
        int tot = Math.max(c.totalSeconds(), OBSERVED_MAX.getOrDefault(c.title().toLowerCase(Locale.ROOT), 0));
        return tot <= 0 ? 0.5f : Math.clamp(1f - c.remainingSeconds() / (float) Math.max(tot, c.remainingSeconds()), 0.08f, 1f);
    }

    private static int accent(StyledCard e, ToolkitPalette p) {
        if (e.card.ready()) return p.moneyText();
        int rgb = e.accentRgb;
        if (rgb != 0 && ((rgb >>> 16) & 0xFF) + ((rgb >>> 8) & 0xFF) + (rgb & 0xFF) >= 120) return rgb;
        return p.accentTrack();
    }

    private static String clip(Minecraft mc, String t, int w) {
        return w <= 0 ? "" : mc.font.width(t) <= w ? t : mc.font.plainSubstrByWidth(t, Math.max(0, w - mc.font.width("…"))) + "…";
    }

    private static String initials(String t) {
        var out = new StringBuilder(2);
        for (String p : t.split("\\s+")) if (!p.isEmpty() && Character.isLetter(p.charAt(0))) { out.append(Character.toUpperCase(p.charAt(0))); if (out.length() == 2) break; }
        return out.isEmpty() ? "R" : out.toString();
    }
}
