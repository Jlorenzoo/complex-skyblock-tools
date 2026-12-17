package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
abstract class MenuListMixin {
    @Inject(method = "extractListSeparators", at = @At("HEAD"), cancellable = true)
    private void complexify$separators(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (PackMenus.themed(Minecraft.getInstance().gui.screen())) ci.cancel();
    }

    @Inject(method = "extractListBackground", at = @At("HEAD"), cancellable = true)
    private void complexify$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (PackMenus.themed(Minecraft.getInstance().gui.screen())) ci.cancel();
    }
}
