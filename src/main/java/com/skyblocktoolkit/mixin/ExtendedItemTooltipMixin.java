package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ExtendedItemTooltip;
import com.skyblocktoolkit.ShopFishTracker;
import com.skyblocktoolkit.ShulkerFishOverlay;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ExtendedItemTooltipMixin implements ExtendedItemTooltip.ContainerAccess {
    @Shadow protected Slot hoveredSlot;
    @Unique private final ExtendedItemTooltip toolkit$extended = new ExtendedItemTooltip();

    @Override
    public ExtendedItemTooltip toolkit$extendedTooltip() {
        return toolkit$extended;
    }

    @Override
    public Slot toolkit$extendedHoveredSlot() {
        return hoveredSlot;
    }

    @Inject(method = "onStopHovering", at = @At("HEAD"))
    private void toolkit$closeExtendedTooltip(Slot slot, CallbackInfo ci) {
        toolkit$extended.leave(slot);
    }

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true)
    private void toolkit$extendItemTooltip(ItemStack stack, CallbackInfoReturnable<List<Component>> cir) {
        if (hoveredSlot == null || hoveredSlot.getItem() != stack) return;
        var lines = cir.getReturnValue();
        var extendedLines = toolkit$extended.withDetails(hoveredSlot, stack, lines);
        var shopLines = ShopFishTracker.withSalePrice((AbstractContainerScreen<?>)(Object)this, hoveredSlot, stack, extendedLines);
        var shulkerLines = ShulkerFishOverlay.withShulkerSummary(stack, shopLines);
        if (shulkerLines != lines) cir.setReturnValue(shulkerLines);
    }
}
