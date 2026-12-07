package com.skyblocktoolkit;

import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;

public record SeasonalItem(String id, String name, String subtitle, Supplier<ItemStack> iconSupplier) {
    public ItemStack icon() { return iconSupplier != null ? iconSupplier.get() : ItemStack.EMPTY; }
}
