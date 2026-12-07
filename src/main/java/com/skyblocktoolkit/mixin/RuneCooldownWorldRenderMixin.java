package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.RuneCooldownHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class RuneCooldownWorldRenderMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void toolkit$beginRuneHudFrame(DeltaTracker delta, CallbackInfo ci) {
        RuneCooldownHud.beginWorldFrame(Minecraft.getInstance());
    }
}
