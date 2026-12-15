package com.skyblocktoolkit;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.ItemLike;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Smooth TrueType menu typography, anti-aliased 9-slice surfaces, and HD vector icons. */
public final class ToolkitTheme {
    private static final Map<Item, ItemStack> ICON_CACHE = new IdentityHashMap<>();
    private static final Map<String, ItemStack> CUSTOM_ICON_CACHE = new HashMap<>();
    private static final Map<String, Identifier> ICON_TEXTURES = new HashMap<>();

    public static final Identifier UI_FONT_ID = Identifier.fromNamespaceAndPath("skyblocktoolkit", "ui");
    public static final Identifier UI_BOLD_FONT_ID = Identifier.fromNamespaceAndPath("skyblocktoolkit", "ui_bold");
    public static final Style MENU_FONT = Style.EMPTY.withFont(new FontDescription.Resource(UI_FONT_ID));
    public static final Style MENU_BOLD_FONT = Style.EMPTY.withFont(new FontDescription.Resource(UI_BOLD_FONT_ID));

    private static final Identifier ROUND_FILL = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/round_fill.png");
    private static final Identifier ROUND_OUTLINE = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/round_outline.png");
    private static final Identifier ROUND_SHADOW = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/round_shadow.png");
    private static final Identifier CIRCLE_TEX = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/circle.png");
    private static final int SLICE_TEX = 64;
    private static final int SLICE_CORNER = 20;

    /** Returns a cached display stack, or ItemStack.EMPTY before item components are bound. */
    public static ItemStack iconStack(ItemLike item) {
        if (item == null) return ItemStack.EMPTY;
        Item asItem = item.asItem();
        if (asItem == null) return ItemStack.EMPTY;
        ItemStack cached = ICON_CACHE.get(asItem);
        if (cached != null) return cached;
        try {
            ItemStack stack = new ItemStack(asItem);
            if (!stack.isEmpty()) ICON_CACHE.put(asItem, stack);
            return stack;
        } catch (NullPointerException | IllegalStateException ignored) {
            return ItemStack.EMPTY;
        }
    }

    /** Returns a cached ItemStack with a Complex CustomModelData float (e.g. Coconut=25, Void Rod=50). */
    public static ItemStack customModelStack(ItemLike item, float cmd) {
        String key = item + ":" + cmd;
        ItemStack cached = CUSTOM_ICON_CACHE.get(key);
        if (cached != null) return cached;
        try {
            ItemStack stack = new ItemStack(item);
            if (!stack.isEmpty()) {
                stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(cmd), List.of(), List.of(), List.of()));
                CUSTOM_ICON_CACHE.put(key, stack);
            }
            return stack;
        } catch (RuntimeException ignored) {
            return iconStack(item);
        }
    }

    public static ItemStack waterPotionStack() {
        return CUSTOM_ICON_CACHE.computeIfAbsent("potion:water", k -> {
            try { return PotionContents.createItemStack(Items.POTION, Potions.WATER); }
            catch (RuntimeException ignored) { return iconStack(Items.POTION); }
        });
    }

    public static ItemStack jumpPotionStack() {
        return CUSTOM_ICON_CACHE.computeIfAbsent("potion:jump", k -> {
            try { return PotionContents.createItemStack(Items.POTION, Potions.LEAPING); }
            catch (RuntimeException ignored) { return iconStack(Items.POTION); }
        });
    }

    public static ToolkitPalette palette() {
        var menu = ToolkitAppearance.menu();
        return ToolkitConfig.get().lightMode ? menu.light() : menu.dark();
    }

    public static final int MONEY_TIMER = 0xFF67C982, MONEY_TRACK = 0xFF10291B, MONEY_HIGHLIGHT = 0xFF8DDEA3, MONEY_SHADOW = 0xFF398953;
    public static final int XP_TIMER = 0xFF9D9AEB, XP_TRACK = 0xFF201D35, XP_HIGHLIGHT = 0xFFBBB8FA, XP_SHADOW = 0xFF6C68A8;
    public static final int CHEF_TIMER = 0xFFF5A623;
    // Gameplay notifications stay neutral and translucent in either menu theme.
    public static final int ALERT_SURFACE = 0x6613171C, ALERT_TEXT = 0xFFE4E7EC, ALERT_MUTED = 0xFFC1C7D0;
    public static final float MENU_TEXT_SCALE = .88f, MENU_HELP_SCALE = .76f;

    public static Component uiText(String text) {
        return Component.literal(text == null ? "" : text).withStyle(MENU_FONT);
    }

    public static Component uiBoldText(String text) {
        return Component.literal(text == null ? "" : text).withStyle(MENU_BOLD_FONT);
    }

    public static int textWidth(Font font, String text) {
        return (int) Math.ceil(font.width(uiText(text)) * MENU_TEXT_SCALE);
    }

    public static int boldWidth(Font font, String text, float scale) {
        return Math.round(font.width(uiBoldText(text)) * scale);
    }

    public static int uiWidth(Font font, String text, float scale) {
        return Math.round(font.width(uiText(text)) * scale);
    }

    static String ellipsize(Font font, Component styled, int width, float scale) {
        if (width <= 0) return "";
        int available = (int) (width / scale);
        if (font.width(styled) * scale <= width) return styled.getString();
        int remaining = available - font.width(Component.literal("…").withStyle(styled.getStyle()));
        return remaining < 0 ? "" : font.substrByWidth(styled, remaining).getString() + "…";
    }

    static void boldLabel(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, int color, float scale) {
        drawBoldText(g, font, ellipsize(font, uiBoldText(text), width, scale), x, y, color, scale, false);
    }

    public static String clipText(Font font, Component text, int width) {
        if (width <= 0) return "";
        Component styled = Component.literal(text.getString()).withStyle(MENU_FONT);
        return font.substrByWidth(styled, (int) (width / MENU_TEXT_SCALE)).getString();
    }

    public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        drawText(g, font, text, x, y, color, MENU_TEXT_SCALE, false);
    }

    static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, float scale) {
        drawText(g, font, text, x, y, color, scale, false);
    }

    public static void drawText(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, float scale, boolean shadow) {
        drawStyled(g, font, uiText(text), x, y, color, scale, shadow);
    }

    public static void drawBoldText(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, float scale, boolean shadow) {
        drawStyled(g, font, uiBoldText(text), x, y, color, scale, shadow);
    }

    static void drawStyled(GuiGraphicsExtractor g, Font font, Component text, float x, float y, int color, float scale, boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    public static void drawItem(GuiGraphicsExtractor g, ItemStack stack, float x, float y, int size) {
        if (stack == null || stack.isEmpty()) return;
        float f = size / 16f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(f, f);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }

    public static void previewStage(GuiGraphicsExtractor g, int x, int y, int w, int h, float baseW, float baseH, float minScale, float maxScale, Runnable draw) {
        float fit = Math.clamp(Math.min((w - 8f) / baseW, (h - 6f) / baseH), minScale, maxScale);
        g.pose().pushMatrix();
        g.pose().translate(x + (w - baseW * fit) / 2f, y + (h - baseH * fit) / 2f);
        g.pose().scale(fit, fit);
        draw.run();
        g.pose().popMatrix();
    }

    public static void progressBar(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float progress, int track, int fill) {
        if (r > 0) fillRound(g, x, y, w, h, r, track); else g.fill(x, y, x + w, y + h, track);
        int fw = Math.clamp(Math.round(w * progress), 0, w);
        if (fw > 0) {
            if (r > 0) fillRound(g, x, y, fw, h, r, fill); else g.fill(x, y, x + fw, y + h, fill);
        }
    }

    public static String stripFormatting(String s) {
        if (s == null) return "";
        var out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§' && i + 1 < s.length()) { i++; continue; }
            out.append(s.charAt(i));
        }
        return out.toString();
    }

    /** Quiet helper text, aligned with its owning control rather than the section edge. */
    public static void hint(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width) {
        if (width <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(MENU_HELP_SCALE, MENU_HELP_SCALE);
        Component clipped = Component.literal(font.substrByWidth(uiText(text), (int) (width / MENU_HELP_SCALE)).getString()).withStyle(MENU_FONT);
        g.text(font, clipped, 0, 0, palette().muted(), false);
        g.pose().popMatrix();
    }

    private ToolkitTheme() {}

    /** Static, native-pixel line primitive for icons and borders. */
    public static void line(GuiGraphicsExtractor g, int x, int y, int endX, int endY, int color) {
        int dx = Math.abs(endX - x), dy = -Math.abs(endY - y), sx = x < endX ? 1 : -1, sy = y < endY ? 1 : -1, error = dx + dy;
        while (true) {
            g.fill(x, y, x + 1, y + 1, color);
            if (x == endX && y == endY) break;
            int twice = 2 * error;
            if (twice >= dy) { error += dy; x += sx; }
            if (twice <= dx) { error += dx; y += sy; }
        }
    }

    public static void brandFrame(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean compact) {
        if (!compact) g.fill(x + 138, y + 1, x + 139, y + h - 1, palette().border());
    }

    public static void brandHeader(GuiGraphicsExtractor g, int x, int y, int w, boolean compact) {
        if (compact) g.fill(x + 1, y + 32, x + w - 1, y + 33, palette().border());
    }

    public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius) {
        int shadow = palette().shadow();
        int pad = Math.max(8, radius + 4);
        blit9Slice(g, ROUND_SHADOW, x - pad, y - pad + 4, w + pad * 2, h + pad * 2, Math.max(12, radius + 6), shadow);
    }

    public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int fill, int border) {
        fillRound(g, x, y, w, h, radius, fill);
        if (w > radius * 2 + 4 && h > 4) g.fill(x + Math.max(2, radius), y + 1, x + w - Math.max(2, radius), y + 2, palette().sheen());
        outlineRound(g, x, y, w, h, radius, border);
    }

    public static void itemBadge(GuiGraphicsExtractor g, int x, int y, int size) {
        itemBadge(g, x, y, size, false);
    }

    public static void itemBadge(GuiGraphicsExtractor g, int x, int y, int size, boolean highlighted) {
        var p = palette();
        fillRound(g, x, y, size, size, 5, p.recessed());
        outlineRound(g, x, y, size, size, 5, highlighted ? p.accentTrack() : p.border());
    }

    public static void circle(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        if (size <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE_TEX, x, y, 0f, 0f, size, size, SLICE_TEX, SLICE_TEX, SLICE_TEX, SLICE_TEX, color);
    }

    public static void fillRound(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        rounded(g, x, y, w, h, radius, color);
    }

    public static void outlineRound(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.clamp(radius, 0, Math.min(w, h) / 2);
        if (r <= 1) { g.outline(x, y, w, h, color); return; }
        blit9Slice(g, ROUND_OUTLINE, x, y, w, h, r, color);
    }

    public static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.clamp(radius, 0, Math.min(w, h) / 2);
        if (r <= 1) { g.fill(x, y, x + w, y + h, color); return; }
        if (w == h && r * 2 >= w) { circle(g, x, y, w, color); return; }
        blit9Slice(g, ROUND_FILL, x, y, w, h, r, color);
    }

    private static void blit9Slice(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int r, int color) {
        int c = Math.min(r, Math.min(w, h) / 2);
        int midW = w - c * 2;
        int midH = h - c * 2;
        int tc = SLICE_CORNER;
        int tMid = SLICE_TEX - tc * 2;
        int tRight = SLICE_TEX - tc;

        // 4 anti-aliased corners
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, c, c, tc, tc, SLICE_TEX, SLICE_TEX, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - c, y, tRight, 0f, c, c, tc, tc, SLICE_TEX, SLICE_TEX, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h - c, 0f, tRight, c, c, tc, tc, SLICE_TEX, SLICE_TEX, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - c, y + h - c, tRight, tRight, c, c, tc, tc, SLICE_TEX, SLICE_TEX, color);

        // Top & bottom edges
        if (midW > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + c, y, tc, 0f, midW, c, tMid, tc, SLICE_TEX, SLICE_TEX, color);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + c, y + h - c, tc, tRight, midW, c, tMid, tc, SLICE_TEX, SLICE_TEX, color);
        }
        // Left & right edges
        if (midH > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + c, 0f, tc, c, midH, tc, tMid, SLICE_TEX, SLICE_TEX, color);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - c, y + c, tRight, tc, c, midH, tc, tMid, SLICE_TEX, SLICE_TEX, color);
        }
        // Center fill
        if (midW > 0 && midH > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + c, y + c, tc, tc, midW, midH, tMid, tMid, SLICE_TEX, SLICE_TEX, color);
        }
    }

    /** Crisp 48x48 anti-aliased vector icons for sidebar navigation, search, playback, and utility actions. */
    public static void navIcon(GuiGraphicsExtractor g, String id, int x, int y, int color) {
        navIcon(g, id, x, y, 10, color);
    }

    public static void navIcon(GuiGraphicsExtractor g, String id, int x, int y, int size, int color) {
        if (id == null) return;
        Identifier tex = ICON_TEXTURES.computeIfAbsent(id, k -> Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/icons/" + k + ".png"));
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, size, size, 48, 48, 48, 48, color);
    }
}
