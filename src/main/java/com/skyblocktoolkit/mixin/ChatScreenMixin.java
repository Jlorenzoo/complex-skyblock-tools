package com.skyblocktoolkit.mixin;

import com.skyblocktoolkit.BlackoutManager;
import com.skyblocktoolkit.ToolkitConfig;
import com.skyblocktoolkit.ToolkitMod;
import com.skyblocktoolkit.chat.ChatScrollPause;
import com.skyblocktoolkit.chat.ChatSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin into ChatScreen to provide native text selection, drag gestures,
 * multi-click word/line expansion, and cross-platform clipboard copying.
 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
    @Shadow
    private ChatComponent.DisplayMode displayMode;

    @Unique
    private final ChatSelection toolkit$selection = new ChatSelection();

    protected ChatScreenMixin() {
        super(null);
    }

    @Unique
    private Style toolkit$getClickableStyleAt(double screenX, double screenY) {
        Minecraft mc = Minecraft.getInstance();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        ActiveTextCollector.ClickableStyleFinder finder = new ActiveTextCollector.ClickableStyleFinder(this.getFont(), (int) screenX, (int) screenY).includeInsertions(false);
        mc.gui.hud.getChat().captureClickableText(finder, screenHeight, mc.gui.hud.getGuiTicks(), this.displayMode);
        Style style = finder.result();
        return (style != null && style.getClickEvent() != null) ? style : null;
    }

    @Unique
    private void toolkit$updatePauseState(Minecraft mc, double mouseX, double mouseY) {
        if (mc == null || mc.gui == null || mc.gui.hud == null || mc.gui.hud.getChat() == null) {
            return;
        }
        ToolkitConfig cfg = ToolkitConfig.get();
        boolean enabled = cfg.chatEnabled && cfg.chatPauseOnSelect;
        boolean hovering = toolkit$selection.isHoveringChatLines(mc, mouseX, mouseY)
                || ChatScrollPause.INSTANCE.isPillHovered(mouseX, mouseY);
        ChatScrollPause.INSTANCE.attachSelection(toolkit$selection);
        ChatScrollPause.INSTANCE.updatePauseState(
                enabled,
                true,
                toolkit$selection.isDragging(),
                toolkit$selection.hasSelection(),
                hovering,
                ChatScrollPause.forComponent(mc.gui.hud.getChat())
        );
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void toolkit$onInit(CallbackInfo ci) {
        ChatScrollPause.INSTANCE.attachSelection(toolkit$selection);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void toolkit$onRemoved(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        ChatScrollPause.ScrollTarget target = (mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.getChat() != null)
                ? ChatScrollPause.forComponent(mc.gui.hud.getChat()) : null;
        ChatScrollPause.INSTANCE.onScreenClosed(target, toolkit$selection);
    }

    @Inject(method = "mouseScrolled", at = @At("TAIL"))
    private void toolkit$onMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.getChat() != null) {
            ChatScrollPause.INSTANCE.onMouseScrolled(ChatScrollPause.forComponent(mc.gui.hud.getChat()));
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void toolkit$onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (event.button() == 0 && ChatScrollPause.INSTANCE.isPillHovered(event.x(), event.y())) {
            ChatScrollPause.ScrollTarget target = (mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.getChat() != null)
                    ? ChatScrollPause.forComponent(mc.gui.hud.getChat()) : null;
            ChatScrollPause.INSTANCE.onPillClicked(target, toolkit$selection);
            cir.setReturnValue(true);
            return;
        }
        if (!ToolkitConfig.get().chatEnabled) {
            toolkit$selection.clear();
            toolkit$updatePauseState(mc, event.x(), event.y());
            return;
        }
        if (event.button() != 0) {
            return;
        }

        if (toolkit$selection.isInChatArea(mc, event.x(), event.y())) {
            // Allow clickable links to take priority on single click if no prior selection
            if (toolkit$getClickableStyleAt(event.x(), event.y()) != null && !toolkit$selection.hasSelection()) {
                toolkit$selection.clear();
                toolkit$updatePauseState(mc, event.x(), event.y());
                return;
            }

            toolkit$selection.onMouseClicked(mc, this.getFont(), event.x(), event.y(), doubleClick);
            toolkit$updatePauseState(mc, event.x(), event.y());
            // If double or triple clicked, we consumed the click for selection
            if (toolkit$selection.hasSelection() && !toolkit$selection.isDragging()) {
                cir.setReturnValue(true);
            }
        } else {
            toolkit$selection.clear();
            toolkit$updatePauseState(mc, event.x(), event.y());
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!ToolkitConfig.get().chatEnabled) {
            toolkit$selection.clear();
            return super.mouseDragged(event, dx, dy);
        }
        if (toolkit$selection.isDragging() && event.button() == 0) {
            toolkit$selection.onMouseDragged(Minecraft.getInstance(), this.getFont(), event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0) {
            toolkit$selection.stopDragging();
            toolkit$updatePauseState(Minecraft.getInstance(), event.x(), event.y());
        }
        return super.mouseReleased(event);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void toolkit$onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (BlackoutManager.isActive() && ToolkitMod.blackoutKey != null && ToolkitMod.blackoutKey.matches(event)) {
            BlackoutManager.toggle();
            cir.setReturnValue(true);
            cir.cancel();
            return;
        }
        if (!ToolkitConfig.get().chatEnabled) {
            toolkit$selection.clear();
            return;
        }

        // Cross-platform copy detection (Ctrl+C / Cmd+C)
        if (event.isCopy() || (event.key() == 67 && event.hasControlDownWithQuirk())) {
            if (toolkit$selection.copySelection(Minecraft.getInstance(), this.getFont())) {
                cir.setReturnValue(true);
                cir.cancel();
            }
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void toolkit$onRenderHead(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (BlackoutManager.isActive()) {
            BlackoutManager.render(graphics, this.width, this.height);
            // Open chat is always interactive; the overlay preference controls passive HUD chat.
        }
        toolkit$updatePauseState(Minecraft.getInstance(), mouseX, mouseY);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void toolkit$onRender(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        Font font = this.getFont();
        toolkit$selection.render(graphics, font, mc);
        ChatScrollPause.INSTANCE.renderPill(graphics, font, mc, mouseX, mouseY, toolkit$selection.copiedCueWidth(font));
    }
}
