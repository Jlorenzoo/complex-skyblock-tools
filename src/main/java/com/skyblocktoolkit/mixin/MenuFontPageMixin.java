package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.MenuFonts;
import java.util.function.Supplier;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontTexture.class)
abstract class MenuFontPageMixin extends AbstractTexture {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void complexify$atlas(Supplier<String> name, GlyphRenderTypes types, boolean colored, CallbackInfo ci) {
        // GPU debug labels may be unavailable, so use the actual font stitcher's identifier.
        if (!colored) MenuFonts.register(name.get(), getTextureView());
    }
}
