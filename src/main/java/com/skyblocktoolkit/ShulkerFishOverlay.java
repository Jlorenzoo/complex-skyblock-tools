package com.skyblocktoolkit;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.lwjgl.glfw.GLFW;

/**
 * Renders tiny top-left fish/mixed/artisan badges on shulker boxes while the Earnings details key
 * (Backtick by default) is held, and summarizes shulker box contents on hover tooltips.
 */
public final class ShulkerFishOverlay {
    public static final int MAX_TOOLTIP_ROWS = 12;

    private static final int BACKDROP_FILL = 0xC40E1117;
    private static final int MIXED_RIM = 0x9956CCF2;
    private static final int STAR_OUTLINE = 0xEA090B10;
    private static final int STAR_GOLD = 0xFFFFD54F;
    private static final int STAR_CORE = 0xFFFFF8C4;
    private static final int TOOLTIP_ITEM_COLOR = 0xE6EAF0;
    private static final int TOOLTIP_COUNT_COLOR = 0x9EA5B3;
    private static final int TOOLTIP_STAR_COLOR = 0xFFD54F;

    public enum BadgeKind { NONE, SINGLE_FISH, MIXED_FISH }

    public record FishBadge(BadgeKind kind, CurrentHaul.Fish primaryFish, CurrentHaul.Fish secondaryFish, boolean hasArtisan) {
        public static final FishBadge EMPTY = new FishBadge(BadgeKind.NONE, null, null, false);
        public boolean visible() { return kind != BadgeKind.NONE; }
    }

    public record SummaryRow(String label, long count, int color, boolean artisan) {}

    public record ShulkerInfo(FishBadge badge, List<SummaryRow> summaryRows) {}

    private record ItemGroupKey(Item item, String label, ArtisanFish.Variant artisan) {}

    private static final WeakHashMap<ItemContainerContents, ShulkerInfo> CACHE = new WeakHashMap<>();

    private ShulkerFishOverlay() {}

    /** Renders tiny top-left fish badges on readable shulker boxes while the details key is held. */
    public static void render(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos) {
        Minecraft mc = Minecraft.getInstance();
        renderPreview(g, screen, leftPos, topPos, isDetailsKeyHeld(mc, screen));
    }

    static void renderPreview(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int leftPos, int topPos, boolean held) {
        if (!held) return;
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive() || !slot.hasItem()) continue;
            ShulkerInfo info = analyze(slot.getItem());
            if (info == null || !info.badge().visible()) continue;
            drawBadge(g, info.badge(), leftPos + slot.x, topPos + slot.y);
        }
    }

    /** Replaces vanilla's 5-slot shulker preview lines with aggregated item totals (e.g. "Salmon x340"). */
    public static List<Component> withShulkerSummary(ItemStack stack, List<Component> lines) {
        if (lines == null || lines.isEmpty()) return lines;
        ShulkerInfo info = analyze(stack);
        if (info == null || info.summaryRows().isEmpty()) return lines;

        var filtered = new ArrayList<Component>(lines.size() + info.summaryRows().size());
        int insertAt = -1;
        for (Component line : lines) {
            if (isVanillaContainerLine(line)) {
                if (insertAt < 0) insertAt = filtered.size();
                continue;
            }
            filtered.add(line);
        }
        if (insertAt < 0) insertAt = Math.min(1, filtered.size());

        var summary = buildSummaryComponents(info.summaryRows());
        filtered.addAll(insertAt, summary);
        return filtered;
    }

    public static ShulkerInfo analyze(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (!(stack.getItem() instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof ShulkerBoxBlock)) {
            return null;
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        TooltipDisplay display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (contents == null || !display.shows(DataComponents.CONTAINER)) return null;

        ShulkerInfo cached = CACHE.get(contents);
        if (cached != null) return cached;

        ShulkerInfo computed = compute(contents);
        CACHE.put(contents, computed);
        return computed;
    }

    private static ShulkerInfo compute(ItemContainerContents contents) {
        var fishCounts = new EnumMap<CurrentHaul.Fish, Long>(CurrentHaul.Fish.class);
        var grouped = new LinkedHashMap<ItemGroupKey, Long>();
        boolean hasArtisan = false;

        var it = contents.nonEmptyItemCopyStream().iterator();
        while (it.hasNext()) {
            ItemStack item = it.next();
            if (item.isEmpty()) continue;
            long count = item.getCount();
            CurrentHaul.Fish fish = CurrentHaul.Fish.of(item.getItem());
            if (fish != null) {
                fishCounts.merge(fish, count, Long::sum);
                ArtisanFish.Variant variant = ArtisanFish.read(item, fish);
                if (variant != null) {
                    hasArtisan = true;
                    grouped.merge(new ItemGroupKey(item.getItem(), variant.label(), variant), count, Long::sum);
                } else {
                    String name = item.has(DataComponents.CUSTOM_NAME) ? plainName(item) : fishDisplayName(fish);
                    grouped.merge(new ItemGroupKey(item.getItem(), name, null), count, Long::sum);
                }
            } else {
                String name = plainName(item);
                grouped.merge(new ItemGroupKey(item.getItem(), name, null), count, Long::sum);
            }
        }

        FishBadge badge = buildBadge(fishCounts, hasArtisan);
        if (grouped.isEmpty()) return new ShulkerInfo(badge, List.of());

        ToolkitPalette darkPalette = ToolkitPalette.of(false);
        var rows = new ArrayList<SummaryRow>(grouped.size());
        for (var entry : grouped.entrySet()) {
            ItemGroupKey key = entry.getKey();
            int color = key.artisan() != null ? (key.artisan().color(darkPalette) & 0x00FFFFFF) : 0;
            rows.add(new SummaryRow(key.label(), entry.getValue(), color, key.artisan() != null));
        }
        rows.sort(Comparator.comparingLong(SummaryRow::count).reversed());
        return new ShulkerInfo(badge, List.copyOf(rows));
    }

    private static FishBadge buildBadge(EnumMap<CurrentHaul.Fish, Long> fishCounts, boolean hasArtisan) {
        if (fishCounts.isEmpty()) return FishBadge.EMPTY;
        if (fishCounts.size() == 1) {
            return new FishBadge(BadgeKind.SINGLE_FISH, fishCounts.keySet().iterator().next(), null, hasArtisan);
        }
        var ranked = new ArrayList<>(fishCounts.entrySet());
        ranked.sort(Map.Entry.<CurrentHaul.Fish, Long>comparingByValue().reversed());
        return new FishBadge(BadgeKind.MIXED_FISH, ranked.get(0).getKey(), ranked.get(1).getKey(), hasArtisan);
    }

    private static List<Component> buildSummaryComponents(List<SummaryRow> rows) {
        int shown = Math.min(rows.size(), MAX_TOOLTIP_ROWS);
        var out = new ArrayList<Component>(shown + 1);
        for (int i = 0; i < shown; i++) {
            SummaryRow row = rows.get(i);
            String countText = " x" + String.format(Locale.ROOT, "%,d", row.count());
            int nameColor = row.color() != 0 ? row.color() : TOOLTIP_ITEM_COLOR;
            var line = Component.empty();
            if (row.artisan()) {
                line.append(Component.literal("★ ").withStyle(s -> s.withColor(TOOLTIP_STAR_COLOR)));
            }
            line.append(Component.literal(row.label()).withStyle(s -> s.withColor(nameColor)));
            line.append(Component.literal(countText).withStyle(s -> s.withColor(TOOLTIP_COUNT_COLOR)));
            out.add(line);
        }
        if (rows.size() > shown) {
            int more = rows.size() - shown;
            out.add(Component.literal("and " + more + " more...")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        return out;
    }

    private static boolean isVanillaContainerLine(Component line) {
        if (line.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            return "item.container.item_count".equals(key) || "item.container.more_items".equals(key);
        }
        return false;
    }

    private static void drawBadge(GuiGraphicsExtractor g, FishBadge badge, int sx, int sy) {
        if (badge.kind() == BadgeKind.SINGLE_FISH) {
            ToolkitTheme.fillRound(g, sx - 1, sy - 1, 9, 9, 2, BACKDROP_FILL);
            ToolkitTheme.drawItem(g, ToolkitTheme.iconStack(badge.primaryFish().icon), sx - 0.5f, sy - 0.5f, 8);
            if (badge.hasArtisan()) drawStar(g, sx + 5, sy - 1);
            return;
        }
        if (badge.kind() == BadgeKind.MIXED_FISH) {
            ToolkitTheme.fillRound(g, sx - 1, sy - 1, 10, 9, 2, BACKDROP_FILL);
            ToolkitTheme.outlineRound(g, sx - 1, sy - 1, 10, 9, 2, MIXED_RIM);
            if (badge.secondaryFish() != null) {
                ToolkitTheme.drawItem(g, ToolkitTheme.iconStack(badge.secondaryFish().icon), sx - 0.5f, sy - 0.5f, 6);
            }
            if (badge.primaryFish() != null) {
                ToolkitTheme.drawItem(g, ToolkitTheme.iconStack(badge.primaryFish().icon), sx + 2.5f, sy + 1.5f, 6);
            }
            if (badge.hasArtisan()) drawStar(g, sx + 6, sy - 1);
        }
    }

    /** Crisp 5x5 golden sparkle star with a dark 1px backing. */
    private static void drawStar(GuiGraphicsExtractor g, int x, int y) {
        // Dark backing cross + center diamond
        g.fill(x + 1, y, x + 4, y + 5, STAR_OUTLINE);
        g.fill(x, y + 1, x + 5, y + 4, STAR_OUTLINE);
        // Gold star rays
        g.fill(x + 2, y, x + 3, y + 5, STAR_GOLD);
        g.fill(x, y + 2, x + 5, y + 3, STAR_GOLD);
        g.fill(x + 1, y + 1, x + 4, y + 4, STAR_GOLD);
        // Bright center highlight
        g.fill(x + 2, y + 2, x + 3, y + 3, STAR_CORE);
    }

    private static boolean isDetailsKeyHeld(Minecraft mc, AbstractContainerScreen<?> screen) {
        if (mc == null || !mc.isWindowActive() || screen.getFocused() instanceof EditBox) return false;
        var key = ToolkitMod.earningsDetailsKey;
        if (key == null || key.isUnbound()) return false;
        var bound = InputConstants.getKey(key.saveString());
        long handle = mc.getWindow().handle();
        if (bound.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(handle, bound.getValue()) == GLFW.GLFW_PRESS;
        }
        if (bound.getType() == InputConstants.Type.KEYSYM) {
            return GLFW.glfwGetKey(handle, bound.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    private static String fishDisplayName(CurrentHaul.Fish fish) {
        return switch (fish) {
            case COD -> "Cod";
            case COOKED_COD -> "Cooked Cod";
            case SALMON -> "Salmon";
            case COOKED_SALMON -> "Cooked Salmon";
            case PUFFERFISH -> "Pufferfish";
            case TROPICAL_FISH -> "Tropical Fish";
        };
    }

    private static String plainName(ItemStack stack) {
        String stripped = ChatFormatting.stripFormatting(stack.getHoverName().getString());
        return stripped == null ? "" : stripped.strip();
    }
}
