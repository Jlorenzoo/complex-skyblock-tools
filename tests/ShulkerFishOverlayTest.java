package com.skyblocktoolkit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

public final class ShulkerFishOverlayTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        PlayerWarpShopTrackerTest.bindFixtureComponents();

        // 1. Non-shulker returns null
        check(ShulkerFishOverlay.analyze(new ItemStack(Items.COD, 16)) == null,
                "non-shulker item is ignored");

        // 2. Empty shulker has no badge and no summary rows
        ItemStack emptyBox = shulker(List.of());
        var emptyInfo = ShulkerFishOverlay.analyze(emptyBox);
        check(emptyInfo != null && !emptyInfo.badge().visible() && emptyInfo.summaryRows().isEmpty(),
                "empty shulker has no fish badge and no summary rows");

        // 3. Single fish without artisan
        ItemStack salmonBox = shulker(List.of(
                new ItemStack(Items.SALMON, 64),
                new ItemStack(Items.SALMON, 64),
                new ItemStack(Items.SALMON, 12)));
        var salmonInfo = ShulkerFishOverlay.analyze(salmonBox);
        check(salmonInfo != null
                        && salmonInfo.badge().kind() == ShulkerFishOverlay.BadgeKind.SINGLE_FISH
                        && salmonInfo.badge().primaryFish() == CurrentHaul.Fish.SALMON
                        && salmonInfo.badge().secondaryFish() == null
                        && !salmonInfo.badge().hasArtisan(),
                "single fish type without artisan selects SINGLE_FISH with no star");
        check(salmonInfo.summaryRows().size() == 1
                        && salmonInfo.summaryRows().get(0).label().equals("Salmon")
                        && salmonInfo.summaryRows().get(0).count() == 140,
                "single fish shulker aggregates total count");

        // 4. Mixed fish without artisan
        var mixedStacks = new ArrayList<ItemStack>();
        for (int i = 0; i < 18; i++) mixedStacks.add(new ItemStack(Items.COD, 64));
        mixedStacks.add(new ItemStack(Items.COD, 48)); // 1200 Cod
        for (int i = 0; i < 5; i++) mixedStacks.add(new ItemStack(Items.SALMON, 64));
        mixedStacks.add(new ItemStack(Items.SALMON, 20)); // 340 Salmon
        ItemStack mixedBox = shulker(mixedStacks);
        var mixedInfo = ShulkerFishOverlay.analyze(mixedBox);
        check(mixedInfo != null
                        && mixedInfo.badge().kind() == ShulkerFishOverlay.BadgeKind.MIXED_FISH
                        && mixedInfo.badge().primaryFish() == CurrentHaul.Fish.COD
                        && mixedInfo.badge().secondaryFish() == CurrentHaul.Fish.SALMON
                        && !mixedInfo.badge().hasArtisan(),
                "mixed fish without artisan selects MIXED_FISH ordered by abundance");
        check(mixedInfo.summaryRows().size() == 2
                        && mixedInfo.summaryRows().get(0).label().equals("Cod")
                        && mixedInfo.summaryRows().get(0).count() == 1200
                        && mixedInfo.summaryRows().get(1).label().equals("Salmon")
                        && mixedInfo.summaryRows().get(1).count() == 340,
                "mixed fish summary sorts highest count first");

        // 5. Single fish WITH artisan
        ItemStack artisanCod = artisanFish(Items.COD, "Artisan Cod [Uncommon]", 120, 12);
        ItemStack singleArtisanBox = shulker(List.of(new ItemStack(Items.COD, 64), artisanCod));
        var singleArtisanInfo = ShulkerFishOverlay.analyze(singleArtisanBox);
        check(singleArtisanInfo != null
                        && singleArtisanInfo.badge().kind() == ShulkerFishOverlay.BadgeKind.SINGLE_FISH
                        && singleArtisanInfo.badge().primaryFish() == CurrentHaul.Fish.COD
                        && singleArtisanInfo.badge().hasArtisan(),
                "single fish type with artisan sets hasArtisan star flag");
        check(singleArtisanInfo.summaryRows().size() == 2
                        && !singleArtisanInfo.summaryRows().get(0).artisan()
                        && singleArtisanInfo.summaryRows().get(1).artisan()
                        && singleArtisanInfo.summaryRows().get(1).label().equals("Artisan Cod (+20%)")
                        && singleArtisanInfo.summaryRows().get(1).count() == 12,
                "artisan fish is summarized separately with grade label");

        // 6. Mixed fish WITH artisan
        ItemStack artisanPuffer = artisanFish(Items.PUFFERFISH, "Artisan Pufferfish [Mythical]", 200, 5);
        ItemStack mixedArtisanBox = shulker(List.of(new ItemStack(Items.SALMON, 64), artisanPuffer));
        var mixedArtisanInfo = ShulkerFishOverlay.analyze(mixedArtisanBox);
        check(mixedArtisanInfo != null
                        && mixedArtisanInfo.badge().kind() == ShulkerFishOverlay.BadgeKind.MIXED_FISH
                        && mixedArtisanInfo.badge().primaryFish() == CurrentHaul.Fish.SALMON
                        && mixedArtisanInfo.badge().secondaryFish() == CurrentHaul.Fish.PUFFERFISH
                        && mixedArtisanInfo.badge().hasArtisan(),
                "mixed fish with artisan selects MIXED_FISH and sets hasArtisan");

        // 7. Non-fish shulker: no fish badge, but still summarizes items on hover
        ItemStack stoneBox = shulker(List.of(
                new ItemStack(Items.COBBLESTONE, 64),
                new ItemStack(Items.COBBLESTONE, 64),
                new ItemStack(Items.OAK_LOG, 32)));
        var stoneInfo = ShulkerFishOverlay.analyze(stoneBox);
        check(stoneInfo != null && !stoneInfo.badge().visible(),
                "non-fish shulker does not show a fish badge");
        check(stoneInfo.summaryRows().size() == 2
                        && stoneInfo.summaryRows().get(0).count() == 128
                        && stoneInfo.summaryRows().get(1).count() == 32,
                "non-fish shulker still summarizes its contents");

        // 8. Hidden container tooltip is respected
        ItemStack hiddenBox = shulker(List.of(new ItemStack(Items.COD, 64)));
        var hiddenSet = new LinkedHashSet<net.minecraft.core.component.DataComponentType<?>>();
        hiddenSet.add(DataComponents.CONTAINER);
        hiddenBox.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, hiddenSet));
        check(ShulkerFishOverlay.analyze(hiddenBox) == null,
                "shulker with hidden container tooltip is not revealed");

        // 9. Tooltip summary replaces vanilla container lines in-place and preserves custom lore
        List<Component> vanillaTooltip = List.of(
                Component.literal("Blue Shulker Box"),
                Component.translatable("item.container.item_count", Component.literal("Cod"), 64),
                Component.translatable("item.container.item_count", Component.literal("Cod"), 64),
                Component.translatable("item.container.more_items", 21),
                Component.literal("Custom server lore"));
        List<Component> summarized = ShulkerFishOverlay.withShulkerSummary(mixedBox, vanillaTooltip);
        check(summarized.size() == 4, "vanilla container lines replaced by 2 summary rows");
        check(summarized.get(0).getString().equals("Blue Shulker Box"), "title preserved first");
        check(summarized.get(1).getString().equals("Cod x1,200"), "first summary row formatted as Cod x1,200");
        check(summarized.get(2).getString().equals("Salmon x340"), "second summary row formatted as Salmon x340");
        check(summarized.get(3).getString().equals("Custom server lore"), "trailing lore preserved");

        // 10. Artisan tooltip line includes star prefix
        List<Component> artisanTip = ShulkerFishOverlay.withShulkerSummary(
                singleArtisanBox, List.of(Component.literal("Shulker Box")));
        check(artisanTip.size() == 3
                        && artisanTip.get(2).getString().equals("★ Artisan Cod (+20%) x12"),
                "artisan summary line includes star prefix and bonus");

        // 11. Many distinct types truncate cleanly
        Item[] manyItems = {
                Items.STONE, Items.DIRT, Items.OAK_PLANKS, Items.GLASS, Items.SAND,
                Items.GRAVEL, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND,
                Items.EMERALD, Items.REDSTONE, Items.LAPIS_LAZULI, Items.COPPER_INGOT
        };
        var manyStacks = new ArrayList<ItemStack>();
        for (int i = 0; i < manyItems.length; i++) manyStacks.add(new ItemStack(manyItems[i], i + 1));
        List<Component> manyTip = ShulkerFishOverlay.withShulkerSummary(
                shulker(manyStacks), List.of(Component.literal("Shulker Box")));
        check(manyTip.size() == 1 + ShulkerFishOverlay.MAX_TOOLTIP_ROWS + 1,
                "more than MAX_TOOLTIP_ROWS distinct items truncate with overflow line");
        check(manyTip.getLast().getString().equals("and 2 more..."),
                "overflow line reports remaining distinct item types");

        System.out.println("ShulkerFishOverlayTest passed");
    }

    private static ItemStack shulker(List<ItemStack> items) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return box;
    }

    private static ItemStack artisanFish(Item item, String name, int sellPercent, int count) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Artisan Good"),
                Component.literal("Sell Value: " + sellPercent + "% of normal value"))));
        return stack;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
