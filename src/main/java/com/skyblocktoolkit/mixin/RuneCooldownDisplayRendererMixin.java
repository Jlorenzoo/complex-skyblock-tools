package com.skyblocktoolkit.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.skyblocktoolkit.RuneCooldownHud;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DisplayRenderer.class)
public abstract class RuneCooldownDisplayRendererMixin {
    @Shadow protected abstract void submitInner(DisplayEntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, int light, float progress);

    @Redirect(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/DisplayRenderer;submitInner(Lnet/minecraft/client/renderer/entity/state/DisplayEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V"))
    private void toolkit$collectRuneHudLayers(DisplayRenderer<?, ?, ?> renderer, DisplayEntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, int light, float progress) {
        if (RuneCooldownHud.collectingDisplayLayers() && RuneCooldownHud.deferDisplay(state, pose, light,
                snapshot -> submitInner(state, snapshot, collector, light, progress))) return;
        submitInner(state, pose, collector, light, progress);
    }
}
