package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.ComplexPackCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ComplexPackConnectMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void toolkit$clearPackForOtherConnections(Screen parent, Minecraft minecraft, ServerAddress address,
            ServerData server, boolean quickPlay, TransferState transfer, CallbackInfo ci) {
        if (!ComplexPackCache.isComplexServer(address.getHost() + ":" + address.getPort())
                || server.getResourcePackStatus() != ServerData.ServerPackStatus.ENABLED) {
            ((ComplexPackCache.Access) minecraft.getDownloadedPackSource()).toolkit$leaveComplex();
        }
    }
}
