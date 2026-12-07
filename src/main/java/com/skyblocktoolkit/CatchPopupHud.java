package com.skyblocktoolkit;

import com.fishingpings.CatchPopupState;
import com.moneybooster.BoosterHudOverlay;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Compact HUD toast stack displaying every fish or bonus item caught with any
 * fishing rod (regular, Void Rod, Oni Rod, and enchanted rods).
 */
public final class CatchPopupHud {
    public static final CatchPopupState STATE = new CatchPopupState();

    private static final int ROW_HEIGHT = 16;
    private static final int ROW_GAP = 3;
    private static final int LEFT_PAD = 8;
    private static final int ICON_ADVANCE = 14;
    private static final int RIGHT_PAD = 6;
    private static final int COUNT_COLOR = 0xFFFFD166;
    private static final int MAX_NAME_WIDTH = 160;

    private static final Map<Long, ItemStack> ICONS = new HashMap<>();
    private static final Map<String, ItemStack> LAST_SEEN_STACKS = new HashMap<>();
    private static Object connection;
    private static Object level;
    private static boolean menuPreview;

    private CatchPopupHud() {}

    public static void connection(Object current) {
        if (current != connection) {
            connection = current;
            reset();
        }
    }

    public static void reset() {
        STATE.reset();
        ICONS.clear();
        LAST_SEEN_STACKS.clear();
        menuPreview = false;
    }

    public static void preview() {
        long now = System.currentTimeMillis();
        ICONS.clear();
        STATE.triggerPreview(now);
        menuPreview = true;
    }

    public static boolean isMenuPreviewActive() {
        if (!menuPreview) return false;
        if (!STATE.hasActive(System.currentTimeMillis())) {
            menuPreview = false;
            return false;
        }
        return true;
    }

    public static void chat(Minecraft mc, String text) {
        if (mc == null || mc.player == null || mc.level == null) return;
        connection(mc.getConnection());
        if (mc.level != level) {
            level = mc.level;
            reset();
        }
        if (!ToolkitConfig.get().catchPopupHud) return;
        boolean holdingRod = isHoldingRod(mc);
        STATE.onChat(text, holdingRod, System.currentTimeMillis());
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        connection(mc.getConnection());
        if (mc.level != level) {
            level = mc.level;
            reset();
        }
        if (mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (!ToolkitConfig.get().catchPopupHud) {
            STATE.onScreenOpen();
            return;
        }
        boolean screenOpen = mc.gui != null && mc.gui.screen() != null;
        boolean holdingRod = isHoldingRod(mc);
        boolean cast = mc.player.fishing != null;
        List<CatchPopupState.InventoryItem> items = List.of();
        Map<String, ItemStack> stacksByKey = Collections.emptyMap();
        if (!screenOpen) {
            stacksByKey = new LinkedHashMap<>();
            items = snapshotInventory(mc, stacksByKey);
            if (!stacksByKey.isEmpty()) {
                LAST_SEEN_STACKS.clear();
                LAST_SEEN_STACKS.putAll(stacksByKey);
            }
        }
        var bindings = STATE.onTick(holdingRod, cast, screenOpen, items, now);
        if (!bindings.isEmpty()) {
            for (var binding : bindings) {
                ItemStack stack = stacksByKey.get(binding.itemKey());
                if (stack != null && !stack.isEmpty()) {
                    ICONS.put(binding.popupId(), stack);
                }
            }
            pruneIcons(now);
        }
    }

    private static boolean isHoldingRod(Minecraft mc) {
        if (mc.player == null) return false;
        return mc.player.getMainHandItem().is(Items.FISHING_ROD)
            || mc.player.getOffhandItem().is(Items.FISHING_ROD);
    }

    private static List<CatchPopupState.InventoryItem> snapshotInventory(Minecraft mc, Map<String, ItemStack> stacksByKey) {
        var inventory = mc.player.getInventory();
        int size = inventory.getContainerSize();
        int selected = inventory.getSelectedSlot();
        var counts = new LinkedHashMap<String, Long>();
        var meta = new LinkedHashMap<String, CatchPopupState.InventoryItem>();
        // Scan main inventory + hotbar (0..35) and offhand (40), skipping armor slots (36..39).
        int mainLimit = Math.min(36, size);
        for (int slot = 0; slot < mainLimit; slot++) {
            addSlot(inventory.getItem(slot), slot == selected, counts, meta, stacksByKey);
        }
        if (size > 40) {
            addSlot(inventory.getItem(40), true, counts, meta, stacksByKey);
        }
        var result = new ArrayList<CatchPopupState.InventoryItem>(counts.size());
        for (var entry : counts.entrySet()) {
            var m = meta.get(entry.getKey());
            result.add(new CatchPopupState.InventoryItem(
                m.key(), m.name(), m.itemId(), entry.getValue(), m.accentColor(), m.textColor()));
        }
        return result;
    }

    private static void addSlot(ItemStack stack, boolean heldSlot, Map<String, Long> counts,
                                Map<String, CatchPopupState.InventoryItem> meta,
                                Map<String, ItemStack> stacksByKey) {
        if (stack.isEmpty()) return;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String rawName = stack.getHoverName().getString();
        String clean = CatchPopupState.cleanName(rawName);
        if (clean.isEmpty()) clean = rawName.replaceAll("§.", "").strip();
        if (clean.isEmpty()) clean = "Item";
        String key;
        if (stack.is(Items.FISHING_ROD)) {
            // Bucket all fishing rods together so held-rod durability/lore/name-counter changes never false-trigger.
            key = "minecraft:fishing_rod";
        } else {
            key = itemId + "|" + clean.toLowerCase(Locale.ROOT);
        }
        counts.merge(key, (long) stack.getCount(), Long::sum);
        int accent = CatchPopupState.accentFor(itemId, clean);
        int textColor = CatchPopupState.textFor(itemId, clean);
        var fish = CurrentHaul.Fish.of(stack.getItem());
        if (fish != null) {
            var artisan = ArtisanFish.read(stack, fish);
            if (artisan != null) {
                int color = artisan.color(ToolkitPalette.DARK);
                accent = color & 0xFFFFFF;
                textColor = color;
            }
        }
        if (stack.is(Items.FISHING_ROD)) {
            if (!heldSlot || !meta.containsKey(key)) {
                meta.put(key, new CatchPopupState.InventoryItem(key, clean, itemId, 0, accent, textColor));
                stacksByKey.put(key, stack.copyWithCount(1));
            }
        } else if (!meta.containsKey(key)) {
            meta.put(key, new CatchPopupState.InventoryItem(key, clean, itemId, 0, accent, textColor));
            stacksByKey.put(key, stack.copyWithCount(1));
        }
    }

    private static void pruneIcons(long now) {
        if (ICONS.isEmpty()) return;
        var active = STATE.active(now);
        var keep = new HashSet<Long>(active.size());
        for (var entry : active) keep.add(entry.id());
        ICONS.keySet().retainAll(keep);
    }

    private static ItemStack resolveIcon(CatchPopupState.PopupEntry entry) {
        ItemStack icon = ICONS.get(entry.id());
        if (icon != null && !icon.isEmpty()) return icon;
        ItemStack seen = LAST_SEEN_STACKS.get(entry.key());
        if (seen != null && !seen.isEmpty()) return seen;
        return fallbackIcon(entry.itemId(), entry.name());
    }

    private static ItemStack fallbackIcon(String itemId, String name) {
        if (itemId != null) {
            switch (itemId) {
                case "minecraft:cod" -> { return ToolkitTheme.iconStack(Items.COD); }
                case "minecraft:cooked_cod" -> { return ToolkitTheme.iconStack(Items.COOKED_COD); }
                case "minecraft:salmon" -> { return ToolkitTheme.iconStack(Items.SALMON); }
                case "minecraft:cooked_salmon" -> { return ToolkitTheme.iconStack(Items.COOKED_SALMON); }
                case "minecraft:pufferfish" -> { return ToolkitTheme.iconStack(Items.PUFFERFISH); }
                case "minecraft:tropical_fish" -> { return ToolkitTheme.iconStack(Items.TROPICAL_FISH); }
                case "minecraft:gold_nugget" -> { return ToolkitTheme.iconStack(Items.GOLD_NUGGET); }
                case "minecraft:tripwire_hook" -> { return ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK); }
                case "minecraft:fishing_rod" -> { return ToolkitTheme.iconStack(Items.FISHING_ROD); }
                case "minecraft:enchanted_book" -> { return ToolkitTheme.iconStack(Items.ENCHANTED_BOOK); }
                case "minecraft:name_tag" -> { return ToolkitTheme.iconStack(Items.NAME_TAG); }
                case "minecraft:nautilus_shell" -> { return ToolkitTheme.iconStack(Items.NAUTILUS_SHELL); }
                case "minecraft:saddle" -> { return ToolkitTheme.iconStack(Items.SADDLE); }
                case "minecraft:bow" -> { return ToolkitTheme.iconStack(Items.BOW); }
                default -> {}
            }
        }
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.contains("gold shard")) return ToolkitTheme.iconStack(Items.GOLD_NUGGET);
        if (lower.contains("vote key")) return ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK);
        if (lower.contains("present")) return ToolkitTheme.iconStack(Items.CHEST);
        if (lower.contains("puffer")) return ToolkitTheme.iconStack(Items.PUFFERFISH);
        if (lower.contains("tropical")) return ToolkitTheme.iconStack(Items.TROPICAL_FISH);
        if (lower.contains("cooked salmon")) return ToolkitTheme.iconStack(Items.COOKED_SALMON);
        if (lower.contains("cooked cod")) return ToolkitTheme.iconStack(Items.COOKED_COD);
        if (lower.contains("salmon")) return ToolkitTheme.iconStack(Items.SALMON);
        if (lower.contains("cod")) return ToolkitTheme.iconStack(Items.COD);
        if (lower.startsWith("$")) return ToolkitTheme.iconStack(Items.EMERALD);
        return ToolkitTheme.iconStack(Items.FISHING_ROD);
    }

    public static int width(Minecraft mc) {
        Font font = mc.font;
        int w1 = pillWidth(font, "Raw Cod", "x3");
        int w2 = pillWidth(font, "Gold Shard", "x13");
        return Math.max(w1, w2);
    }

    public static int height() {
        return ROW_HEIGHT * 2 + ROW_GAP;
    }

    public static int x(Minecraft mc) {
        int sw = mc.getWindow().getGuiScaledWidth();
        int pw = width(mc);
        var cfg = ToolkitConfig.get();
        return switch (cfg.catchPopupPosition) {
            case ABOVE_HOTBAR -> Math.max(2, (sw - pw) / 2);
            case TOP_LEFT -> 12;
            case TOP_RIGHT -> Math.max(2, sw - pw - 12);
            case CUSTOM -> Math.clamp(cfg.catchPopupHudX < 0 ? (sw - pw) / 2 : cfg.catchPopupHudX,
                2, Math.max(2, sw - pw - 2));
        };
    }

    public static int y(Minecraft mc) {
        int sh = mc.getWindow().getGuiScaledHeight();
        int ph = height();
        var cfg = ToolkitConfig.get();
        return switch (cfg.catchPopupPosition) {
            case ABOVE_HOTBAR -> Math.max(4, sh - 76 - ph);
            case TOP_LEFT, TOP_RIGHT -> 16;
            case CUSTOM -> Math.clamp(cfg.catchPopupHudY < 0 ? Math.max(4, sh - 76 - ph) : cfg.catchPopupHudY,
                2, Math.max(2, sh - ph - 2));
        };
    }

    private static int pillWidth(Font font, String name, String suffix) {
        int textW = font.width(name);
        if (suffix != null && !suffix.isEmpty()) {
            textW += font.width(" " + suffix);
        }
        return LEFT_PAD + ICON_ADVANCE + textW + RIGHT_PAD;
    }

    private enum Align { LEFT, CENTER, RIGHT }

    private static Align resolveAlign(Minecraft mc, int boxX, int boxW) {
        var pos = ToolkitConfig.get().catchPopupPosition;
        if (pos == CatchPopupState.Position.TOP_LEFT) return Align.LEFT;
        if (pos == CatchPopupState.Position.TOP_RIGHT) return Align.RIGHT;
        if (pos == CatchPopupState.Position.ABOVE_HOTBAR) return Align.CENTER;
        int sw = mc.getWindow().getGuiScaledWidth();
        if (boxX < sw / 3) return Align.LEFT;
        if (boxX + boxW > (sw * 2) / 3) return Align.RIGHT;
        return Align.CENTER;
    }

    private static boolean stackUpward(Minecraft mc, int boxY, int boxH) {
        var pos = ToolkitConfig.get().catchPopupPosition;
        if (pos == CatchPopupState.Position.ABOVE_HOTBAR) return true;
        if (pos == CatchPopupState.Position.TOP_LEFT || pos == CatchPopupState.Position.TOP_RIGHT) return false;
        return boxY + boxH / 2 > mc.getWindow().getGuiScaledHeight() / 2;
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean editorPreview) {
        if (mc == null || mc.font == null) return;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int boxX = x(mc);
        int boxY = y(mc);
        int boxW = width(mc);
        int boxH = height();
        Align align = resolveAlign(mc, boxX, boxW);
        boolean upward = stackUpward(mc, boxY, boxH);

        if (editorPreview) {
            renderPreviewPill(g, mc.font, ToolkitTheme.iconStack(Items.COD), "Raw Cod", "x3",
                CatchPopupState.FISH_ACCENT, CatchPopupState.DEFAULT_TEXT,
                boxX, boxY, boxW, align, sw, sh, 1.0f, false);
            renderPreviewPill(g, mc.font, ToolkitTheme.iconStack(Items.GOLD_NUGGET), "Gold Shard", "x13",
                CatchPopupState.SPECIAL_ACCENT, CatchPopupState.SPECIAL_TEXT,
                boxX, boxY + ROW_HEIGHT + ROW_GAP, boxW, align, sw, sh, 1.0f, false);
            return;
        }

        long now = System.currentTimeMillis();
        var active = STATE.active(now);
        if (active.isEmpty()) {
            menuPreview = false;
            return;
        }
        boolean overScreen = mc.gui != null && mc.gui.screen() != null;
        int anchorBottom = boxY + boxH;
        // Render newest closest to the anchor so incoming catches always land in a predictable spot.
        int count = active.size();
        for (int i = 0; i < count; i++) {
            var entry = active.get(count - 1 - i);
            float alpha = entry.alpha(now);
            if (alpha <= 0.02f) continue;
            float slide = entry.slideProgress(now);
            int slideOffset = Math.round((1.0f - slide) * 4.0f) * (upward ? 1 : -1);
            int rowY = upward
                ? anchorBottom - ROW_HEIGHT - i * (ROW_HEIGHT + ROW_GAP) + slideOffset
                : boxY + i * (ROW_HEIGHT + ROW_GAP) + slideOffset;
            String name = clipName(mc.font, entry.name());
            String suffix = entry.countSuffix();
            ItemStack icon = resolveIcon(entry);
            renderPreviewPill(g, mc.font, icon, name, suffix, entry.accentColor(), entry.textColor(),
                boxX, rowY, boxW, align, sw, sh, alpha, overScreen);
        }
    }

    private static String clipName(Font font, String name) {
        if (font.width(name) <= MAX_NAME_WIDTH) return name;
        String ellipsis = "…";
        return font.substrByWidth(Component.literal(name),
            Math.max(12, MAX_NAME_WIDTH - font.width(ellipsis))).getString() + ellipsis;
    }

    private static void renderPreviewPill(GuiGraphicsExtractor g, Font font, ItemStack icon,
                                          String name, String suffix, int accentRgb, int textArgb,
                                          int boxX, int rowY, int boxW, Align align,
                                          int sw, int sh, float alpha, boolean overScreen) {
        int pillW = pillWidth(font, name, suffix);
        int rawX = switch (align) {
            case LEFT -> boxX;
            case RIGHT -> boxX + boxW - pillW;
            case CENTER -> boxX + (boxW - pillW) / 2;
        };
        int px = Math.clamp(rawX, 2, Math.max(2, sw - pillW - 2));
        int py = Math.clamp(rowY, 2, Math.max(2, sh - ROW_HEIGHT - 2));

        int bg = faded(overScreen ? 0xF00B0D12 : 0xCC0B0D12, alpha);
        int border = faded(overScreen ? 0x44FFFFFF : 0x30FFFFFF, alpha);
        BoosterHudOverlay.drawGlassPill(g, px, py, pillW, ROW_HEIGHT, bg, border);

        // Crisp 2px left accent bar distinguishing fish, treasure, Artisan grades, and Oni rewards.
        int accent = faded(0xFF000000 | (accentRgb & 0xFFFFFF), alpha);
        g.fill(px + 3, py + 3, px + 5, py + ROW_HEIGHT - 3, accent);

        int contentX = px + LEFT_PAD;
        if (icon != null && !icon.isEmpty() && alpha >= 0.25f) {
            g.pose().pushMatrix();
            g.pose().translate(contentX, py + 2);
            g.pose().scale(0.75f, 0.75f);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
        }
        int textX = contentX + ICON_ADVANCE;
        int textY = py + 4;
        int nameColor = faded(textArgb, alpha);
        if ((nameColor >>> 24) >= 8) {
            g.text(font, name, textX, textY, nameColor, true);
            if (suffix != null && !suffix.isEmpty()) {
                int suffixX = textX + font.width(name + " ");
                g.text(font, suffix, suffixX, textY, faded(COUNT_COLOR, alpha), true);
            }
        }
    }

    private static int faded(int argb, float alpha) {
        return (Math.clamp(Math.round(((argb >>> 24) & 0xFF) * alpha), 0, 255) << 24) | (argb & 0xFFFFFF);
    }
}
