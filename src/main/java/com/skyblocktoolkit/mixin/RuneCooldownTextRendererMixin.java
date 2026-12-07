package com.skyblocktoolkit.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.skyblocktoolkit.RuneCooldownHud;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public abstract class RuneCooldownTextRendererMixin {
    @Inject(method = "submitInner(Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V",
        at = @At("HEAD"), cancellable = true)
    private void toolkit$replaceRuneHudText(TextDisplayEntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, int light, float progress, CallbackInfo ci) {
        if (RuneCooldownHud.replaceDisplay(state.textRenderState.text(), pose.last().pose())) ci.cancel();
    }
}
