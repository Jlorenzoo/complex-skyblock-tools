package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractStringWidget.class)
abstract class MenuStringMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void complexify$label(GuiGraphicsExtractor graphics, int mx, int my, float tick, CallbackInfo ci) {
        if ((Object) this instanceof StringWidget && PackMenus.drawLabel(graphics, (AbstractWidget) (Object) this)) {
            ci.cancel();
        }
    }
}
