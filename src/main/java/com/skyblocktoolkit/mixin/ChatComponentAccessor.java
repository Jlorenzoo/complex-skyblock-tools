package com.skyblocktoolkit.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
    @Accessor("trimmedMessages")
    List<GuiMessage.Line> toolkit$getTrimmedMessages();

    @Accessor("chatScrollbarPos")
    int toolkit$getChatScrollbarPos();

    @Accessor("chatScrollbarPos")
    void toolkit$setChatScrollbarPos(int pos);

    @Accessor("newMessageSinceScroll")
    void toolkit$setNewMessageSinceScroll(boolean value);
}
