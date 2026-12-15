package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.PackMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;

@Mixin({Button.Plain.class, CycleButton.class, net.minecraft.client.gui.components.SpriteIconButton.CenteredIcon.class})
abstract class MenuButtonMixin {
    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void complexify$button(GuiGraphicsExtractor graphics, int mx, int my, float tick, CallbackInfo ci) {
        if (PackMenus.drawControl(graphics, (AbstractWidget) (Object) this, -1)) ci.cancel();
    }
}
