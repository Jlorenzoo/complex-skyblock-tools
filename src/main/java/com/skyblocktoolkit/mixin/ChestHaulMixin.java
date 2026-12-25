package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.AuctionSlotOverlay;
import com.skyblocktoolkit.BlackoutManager;
import com.skyblocktoolkit.ChestHaul;
import com.skyblocktoolkit.ShulkerFishOverlay;
import com.skyblocktoolkit.VisualAlertOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ChestHaulMixin implements ChestHaul.ContainerAccess {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected int imageWidth;
    @Shadow protected int imageHeight;
    @Unique private ChestHaul toolkit$haul;

    @Override public void toolkit$registerHaul(Minecraft client) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (toolkit$haul == null) toolkit$haul = new ChestHaul(screen);
        toolkit$haul.register(client, leftPos, topPos, imageWidth, imageHeight, screen.width, screen.height);
    }

    @Inject(method = "extractSlots", at = @At("HEAD"))
    private void toolkit$renderSlotBackgrounds(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        AuctionSlotOverlay.renderBackground(graphics, screen, 0, 0);
    }

    @Inject(method = "extractContents", at = @At("TAIL"))
    private void toolkit$renderHaul(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick, CallbackInfo ci) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        AuctionSlotOverlay.render(graphics, screen, leftPos, topPos);
        ShulkerFishOverlay.render(graphics, screen, leftPos, topPos);
        if (toolkit$haul != null) toolkit$haul.render(graphics, mouseX, mouseY, tick, leftPos, topPos, imageWidth, imageHeight);
        if (!BlackoutManager.isActive() && VisualAlertOverlay.isActive()) {
            VisualAlertOverlay.render(graphics, screen.width, screen.height);
        }
    }
}
