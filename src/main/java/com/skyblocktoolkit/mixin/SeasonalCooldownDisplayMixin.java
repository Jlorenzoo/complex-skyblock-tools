package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.SeasonalCooldownAlerts;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Complex resource pack renders the ability cards from server text displays. */
@Mixin(Display.TextDisplay.class)
public abstract class SeasonalCooldownDisplayMixin {
    @Shadow @Final private static EntityDataAccessor<Component> DATA_TEXT_ID;

    @Inject(method = "onSyncedDataUpdated", at = @At("TAIL"))
    private void toolkit$observeAbilityText(EntityDataAccessor<?> accessor, CallbackInfo ci) {
        if (accessor != DATA_TEXT_ID) return;
        var display = (Display.TextDisplay) (Object) this;
        if (display.level() != null && display.level().isClientSide()) {
            SeasonalCooldownAlerts.hud(display, display.getEntityData().get(DATA_TEXT_ID));
        }
    }
}
