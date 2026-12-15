package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleSplashMixin {
    @Shadow private SplashRenderer splash;

    // Vanilla reinitializes a missing splash on the next init when the theme is disabled.
    @Inject(method = "init", at = @At("TAIL"))
    private void complexify$clearSplash(CallbackInfo ci) {
        if (PackMenus.themed((TitleScreen) (Object) this)) splash = null;
    }
}
