package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ItemTextCopy;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ItemTextCopyMixin implements ItemTextCopy.HoveredSlotAccess {
    @Shadow protected Slot hoveredSlot;

    @Override
    public Slot toolkit$getHoveredItemSlot() {
        return hoveredSlot;
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void toolkit$hideItemTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (ItemTextCopy.isOpen((AbstractContainerScreen<?>) (Object) this)) ci.cancel();
    }
}
