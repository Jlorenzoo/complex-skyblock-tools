package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(AbstractSliderButton.class)
abstract class MenuSliderMixin extends AbstractWidget {
    @Shadow protected double value;

    protected MenuSliderMixin(int x, int y, int w, int h, Component message) {
        super(x, y, w, h, message);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void complexify$slider(GuiGraphicsExtractor graphics, int mx, int my, float tick, CallbackInfo ci) {
        if (PackMenus.drawControl(graphics, this, value)) {
            handleCursor(graphics);
            ci.cancel();
        }
    }
}
