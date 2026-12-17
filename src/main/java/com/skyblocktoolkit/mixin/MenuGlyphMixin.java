package com.skyblocktoolkit.mixin;

import com.mojang.blaze3d.textures.FilterMode;
import com.skyblocktoolkit.MenuFonts;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GlyphRenderState.class)
abstract class MenuGlyphMixin {
    @Shadow public abstract TextRenderable renderable();

    @ModifyArg(method = "textureSetup", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/SamplerCache;getClampToEdge(Lcom/mojang/blaze3d/textures/FilterMode;)Lcom/mojang/blaze3d/textures/GpuSampler;"), index = 0)
    private FilterMode complexify$filter(FilterMode mode) {
        return MenuFonts.smooth(renderable().textureView()) ? FilterMode.LINEAR : mode;
    }
}
