package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.RuneCooldownHud;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.ItemDisplayRenderer.class)
public abstract class RuneCooldownItemDisplayMixin {
    // Split literal so the 1.21.11 Screen.extractRenderState -> render port leaves this entity renderer target intact.
    private static final String EXTRACT_TARGET = "extract" + "RenderState(Lnet/minecraft/world/entity/Display$ItemDisplay;Lnet/minecraft/client/renderer/entity/state/ItemDisplayEntityRenderState;F)V";

    @Inject(method = EXTRACT_TARGET, at = @At("TAIL"))
    private void toolkit$captureRuneItemStack(Display.ItemDisplay entity, ItemDisplayEntityRenderState state, float partialTick, CallbackInfo ci) {
        RuneCooldownHud.recordItemDisplay(state, entity.itemRenderState());
    }
}
