package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ComplexPackCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class ComplexPackStartupMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/server/DownloadedPackSource;createRepositorySource()Lnet/minecraft/server/packs/repository/RepositorySource;"))
    private RepositorySource toolkit$loadComplexPackWithVanilla(DownloadedPackSource source, GameConfig config) {
        if (!config.quickPlay.isEnabled() && ComplexPackCache.shouldPreload()) {
            ((ComplexPackCache.Access) source).toolkit$preload(config.location.gameDirectory.toPath().resolve("downloads"));
        }
        return source.createRepositorySource();
    }
}
