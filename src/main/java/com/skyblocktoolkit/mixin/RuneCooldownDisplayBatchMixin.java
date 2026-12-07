package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.RuneCooldownHud;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class RuneCooldownDisplayBatchMixin {
    @Inject(method = "submitEntities", at = @At("HEAD"))
    private void toolkit$beginRuneHudDisplayBatch(CallbackInfo ci) {
        RuneCooldownHud.beginDisplayBatch();
    }

    @Inject(method = "submitEntities", at = @At("RETURN"))
    private void toolkit$finishRuneHudDisplayBatch(CallbackInfo ci) {
        RuneCooldownHud.finishDisplayBatch();
    }
}
