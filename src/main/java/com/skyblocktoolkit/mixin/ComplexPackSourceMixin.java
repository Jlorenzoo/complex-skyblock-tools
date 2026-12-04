package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ComplexPackCache;
import java.net.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackDownloader;
import net.minecraft.client.resources.server.PackReloadConfig;
import net.minecraft.server.packs.DownloadQueue;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DownloadedPackSource.class)
public abstract class ComplexPackSourceMixin implements ComplexPackCache.Access {
    @Shadow @Final private static RepositorySource EMPTY_SOURCE;
    @Shadow @Final private Minecraft minecraft;
    @Shadow private RepositorySource packSource;
    @Shadow private List<Pack> loadRequestedPacks(List<PackReloadConfig.IdAndPath> requested) { throw new AssertionError(); }
    @Shadow private PackDownloader createDownloader(DownloadQueue queue, Executor executor, User user, Proxy proxy) { throw new AssertionError(); }

    @Unique private ComplexPackCache toolkit$cached;
    @Unique private String toolkit$packId;
    @Unique private UUID toolkit$adoptedId;
    @Unique private boolean toolkit$keepOnDisconnect;

    @Override
    public void toolkit$preload(Path downloads) {
        var cached = ComplexPackCache.find(downloads);
        if (cached == null) return;
        var packs = loadRequestedPacks(List.of(new PackReloadConfig.IdAndPath(cached.id(), cached.path())));
        if (packs == null || packs.isEmpty()) return;
        toolkit$cached = cached;
        toolkit$packId = packs.getFirst().getId();
        packSource = packs::forEach;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/server/DownloadedPackSource;createDownloader(Lnet/minecraft/server/packs/DownloadQueue;Ljava/util/concurrent/Executor;Lnet/minecraft/client/User;Ljava/net/Proxy;)Lnet/minecraft/client/resources/server/PackDownloader;"))
    private PackDownloader toolkit$reuseVerifiedDownload(DownloadedPackSource source,
            DownloadQueue queue, Executor executor, User user, Proxy proxy) {
        var vanilla = createDownloader(queue, executor, user, proxy);
        return (requests, finished) -> {
            var cached = toolkit$cached;
            if (cached != null && requests.size() == 1) {
                var request = requests.entrySet().iterator().next();
                if (cached.matches(request.getValue().url().toString(), request.getValue().hash()) && cached.isVerified()) {
                    finished.accept(new DownloadQueue.BatchResult(Map.of(request.getKey(), cached.path()), Set.of()));
                    return;
                }
            }
            vanilla.download(requests, result -> {
                if (toolkit$adoptedId == null && !result.failed().isEmpty()) toolkit$clearCache(true);
                finished.accept(result);
            });
        };
    }

    @Inject(method = "startReload", at = @At("HEAD"), cancellable = true)
    private void toolkit$reuseLoadedPack(PackReloadConfig.Callbacks callbacks, CallbackInfo ci) {
        if (toolkit$cached == null) return;
        var requested = callbacks.packsToLoad();
        if (toolkit$keepOnDisconnect && requested.isEmpty()) {
            toolkit$keepOnDisconnect = false;
            toolkit$adoptedId = null;
        } else if (requested.size() == 1 && toolkit$cached.path().equals(requested.getFirst().path())
                && minecraft.isGameLoadFinished()
                && minecraft.getResourceManager().listPacks().anyMatch(pack -> pack.packId().equals(toolkit$packId))) {
            toolkit$adoptedId = requested.getFirst().id();
        } else {
            toolkit$clearCache(false); // Vanilla is about to install the new pack selection.
            return;
        }
        callbacks.onSuccess();
        ci.cancel();
    }

    @Inject(method = "cleanupAfterDisconnect", at = @At("HEAD"))
    private void toolkit$retainOnDisconnect(CallbackInfo ci) {
        toolkit$keepOnDisconnect = toolkit$adoptedId != null;
    }

    @Override
    public void toolkit$leaveComplex() {
        if (toolkit$adoptedId == null) {
            toolkit$clearCache(true);
        } else {
            // Let the vanilla pack manager unload its now-managed selection.
            toolkit$clearCache(false);
            ((DownloadedPackSource) (Object) this).popAll();
        }
    }

    @Inject(method = "configureForLocalWorld", at = @At("HEAD"))
    private void toolkit$enterLocalWorld(CallbackInfo ci) {
        toolkit$leaveComplex();
    }

    @Inject(method = "popAll", at = @At("HEAD"))
    private void toolkit$serverRemovedPacks(CallbackInfo ci) {
        if (toolkit$adoptedId == null) toolkit$clearCache(true);
    }

    @Inject(method = "popPack", at = @At("HEAD"))
    private void toolkit$serverRemovedPack(UUID id, CallbackInfo ci) {
        if (toolkit$cached != null && toolkit$adoptedId == null && toolkit$cached.id().equals(id)) toolkit$clearCache(true);
    }

    @Inject(method = "onRecovery", at = @At("HEAD"))
    private void toolkit$recoverWithoutCache(CallbackInfo ci) {
        toolkit$clearCache(false);
    }

    @Unique
    private void toolkit$clearCache(boolean reload) {
        if (toolkit$cached == null) return;
        toolkit$cached = null;
        toolkit$packId = null;
        toolkit$adoptedId = null;
        toolkit$keepOnDisconnect = false;
        packSource = EMPTY_SOURCE;
        if (reload) minecraft.reloadResourcePacks();
    }
}
