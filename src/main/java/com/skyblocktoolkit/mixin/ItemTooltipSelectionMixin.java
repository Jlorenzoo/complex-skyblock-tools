package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ExtendedItemTooltip;
import com.skyblocktoolkit.ItemTooltipSelection;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ItemTooltipSelectionMixin extends Screen implements ItemTooltipSelection.ContainerAccess {
    @Shadow protected Slot hoveredSlot;
    @Shadow @Final protected AbstractContainerMenu menu;
    @Shadow protected abstract List<Component> getTooltipFromContainerItem(ItemStack stack);
    @Unique private final ItemTooltipSelection toolkit$tooltipSelection = new ItemTooltipSelection();

    protected ItemTooltipSelectionMixin(Component title) {
        super(title);
    }

    @Override
    public ItemTooltipSelection toolkit$getTooltipSelection() {
        return toolkit$tooltipSelection;
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void toolkit$selectableTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        boolean tabHeld = ((ExtendedItemTooltip.ContainerAccess) this).toolkit$extendedTooltip().tabHeld();
        if (!tabHeld) {
            toolkit$tooltipSelection.clear();
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            toolkit$tooltipSelection.clear();
            return;
        }
        if (toolkit$tooltipSelection.retain(hoveredSlot, mouseX, mouseY)) {
            toolkit$tooltipSelection.schedule(graphics);
            ci.cancel();
            return;
        }
        if (hoveredSlot == null || !hoveredSlot.hasItem()) {
            toolkit$tooltipSelection.clear();
            return;
        }

        ItemStack stack = hoveredSlot.getItem();
        var text = getTooltipFromContainerItem(stack);
        if (text.isEmpty()) {
            toolkit$tooltipSelection.clear();
            return;
        }
        toolkit$tooltipSelection.show(graphics, font, hoveredSlot, text, stack.getTooltipImage(),
                mouseX, mouseY, stack.get(DataComponents.TOOLTIP_STYLE));
        ci.cancel();
    }
}
