package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

@Mixin(Screen.class)
abstract class MenuBackdropMixin {
    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void complexify$title(GuiGraphicsExtractor graphics, float tick, CallbackInfo ci) {
        if ((Object) this instanceof TitleScreen title && PackMenus.themed(title)) {
            PackMenus.backdrop(title, graphics);
            ci.cancel();
        }
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void complexify$menu(GuiGraphicsExtractor graphics, int mx, int my, float tick, CallbackInfo ci) {
        var screen = (Screen) (Object) this;
        if (!(screen instanceof TitleScreen) && PackMenus.themed(screen)) {
            PackMenus.backdrop(screen, graphics);
            ci.cancel();
        }
    }
}
