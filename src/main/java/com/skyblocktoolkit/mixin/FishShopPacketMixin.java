package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.BackgroundFishShop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class FishShopPacketMixin {
    // Vanilla re-dispatches these handlers to the client thread before touching the UI.
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void toolkit$hideBackgroundShop(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()
                && BackgroundFishShop.open((ClientPacketListener)(Object)this, packet)) ci.cancel();
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"), cancellable = true)
    private void toolkit$readBackgroundShop(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread() && BackgroundFishShop.content(
                (ClientPacketListener)(Object)this, packet.containerId(), packet.items())) ci.cancel();
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"), cancellable = true)
    private void toolkit$updateBackgroundShop(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread() && BackgroundFishShop.slot(
                (ClientPacketListener)(Object)this, packet.getContainerId(), packet.getSlot(), packet.getItem())) ci.cancel();
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"), cancellable = true)
    private void toolkit$closeBackgroundShop(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()
                && BackgroundFishShop.close((ClientPacketListener)(Object)this, packet.getContainerId())) ci.cancel();
    }
}
