package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.chat.ChatScrollPause;
import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks incoming chat lines so selection highlights stay pinned and paused chat does not scroll away.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;

    @Shadow
    private int chatScrollbarPos;

    @Unique
    private GuiMessage.Line toolkit$prevHead;

    @Unique
    private int toolkit$prevScroll;

    @Unique
    private boolean toolkit$refreshing;

    @Inject(method = "refreshTrimmedMessages", at = @At("HEAD"))
    private void toolkit$beforeRefresh(CallbackInfo ci) {
        this.toolkit$refreshing = true;
    }

    @Inject(method = "refreshTrimmedMessages", at = @At("TAIL"))
    private void toolkit$afterRefresh(CallbackInfo ci) {
        this.toolkit$refreshing = false;
    }

    @Inject(method = "clearMessages", at = @At("TAIL"))
    private void toolkit$afterClear(boolean clearHistory, CallbackInfo ci) {
        ChatScrollPause.INSTANCE.onMessagesCleared();
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
    private void toolkit$beforeAddMessage(GuiMessage message, CallbackInfo ci) {
        if (this.toolkit$refreshing) {
            return;
        }
        this.toolkit$prevHead = this.trimmedMessages.isEmpty() ? null : this.trimmedMessages.get(0);
        this.toolkit$prevScroll = this.chatScrollbarPos;
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("TAIL"))
    private void toolkit$afterAddMessage(GuiMessage message, CallbackInfo ci) {
        if (this.toolkit$refreshing) {
            return;
        }
        ChatScrollPause.AddedLines result = ChatScrollPause.countAddedLines(this.trimmedMessages, this.toolkit$prevHead);
        this.toolkit$prevHead = null;
        if (result.added() <= 0 && !result.prevHeadEvicted()) {
            return;
        }
        ChatScrollPause.ScrollTarget target = ChatScrollPause.forComponent((ChatComponent) (Object) this);
        ChatScrollPause.INSTANCE.onLinesAdded(result.added(), result.prevHeadEvicted(), this.toolkit$prevScroll, target);
    }
}
